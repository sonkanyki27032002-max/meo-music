package com.meomusic.app.playback.audiophile

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import androidx.media3.common.util.UnstableApi
import com.meomusic.app.data.model.EqPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Thread-safe audiophile DSP engine attached to the active ExoPlayer audio session.
 *
 * - Owns the real-time pass-through [PcmAudioProcessor] for live VU Meter & 16-band spectrum.
 * - Drives a genuine 10-band EQ (`31..16000 Hz`) via Android's [DynamicsProcessing] on API 28+,
 *   falling back to hardware [Equalizer] with log-frequency interpolation on API 26-27 or when
 *   [DynamicsProcessing] is unavailable on a device.
 * - Drives hardware [BassBoost] (0..1000) and supports Pure Audio Mode which bypasses all DSP.
 */
@UnstableApi
class AudiophileEngine private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val effectLock = Any()

    val pcmAudioProcessor: PcmAudioProcessor = PcmAudioProcessor()
    val vuLevels: StateFlow<Pair<Float, Float>> = pcmAudioProcessor.vuLevels
    val spectrumBands: StateFlow<List<Float>> = pcmAudioProcessor.spectrumBands

    private var dynamicsProcessing: DynamicsProcessing? = null
    private var androidEqualizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private val _currentAudioSessionId = MutableStateFlow(0)
    val currentAudioSessionId: StateFlow<Int> = _currentAudioSessionId.asStateFlow()

    private val _currentPreset = MutableStateFlow(EqPreset.SONY_SIGNATURE)
    val currentPreset: StateFlow<EqPreset> = _currentPreset.asStateFlow()

    private val _currentBands = MutableStateFlow(normalizeBands(EqPreset.SONY_SIGNATURE.bands))
    val currentBands: StateFlow<List<Float>> = _currentBands.asStateFlow()

    private val _isEqEnabled = MutableStateFlow(true)
    val isEqEnabled: StateFlow<Boolean> = _isEqEnabled.asStateFlow()

    private val _bassBoostStrength = MutableStateFlow(0)
    val bassBoostStrength: StateFlow<Int> = _bassBoostStrength.asStateFlow()

    private val _isPureAudioMode = MutableStateFlow(false)
    val isPureAudioMode: StateFlow<Boolean> = _isPureAudioMode.asStateFlow()

    private val _eqBackendLabel = MutableStateFlow("Chưa gắn Audio Session")
    val eqBackendLabel: StateFlow<String> = _eqBackendLabel.asStateFlow()

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        synchronized(effectLock) {
            if (_currentAudioSessionId.value == audioSessionId &&
                (dynamicsProcessing != null || androidEqualizer != null)
            ) {
                applyAllEffectsLocked()
                return
            }

            releaseEffectsLocked()
            _currentAudioSessionId.value = audioSessionId

            var eqAttached = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                eqAttached = runCatching {
                    val config = DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2,      // Stereo channels
                        true,   // preEqInUse
                        BAND_COUNT,
                        false,  // mbcInUse
                        0,
                        false,  // postEqInUse
                        0,
                        false   // limiterInUse
                    ).build()
                    val dp = DynamicsProcessing(0, audioSessionId, config)
                    dynamicsProcessing = dp
                    true
                }.getOrElse {
                    runCatching { dynamicsProcessing?.release() }
                    dynamicsProcessing = null
                    false
                }
            }

            if (!eqAttached) {
                runCatching {
                    androidEqualizer = Equalizer(0, audioSessionId)
                }.onFailure {
                    runCatching { androidEqualizer?.release() }
                    androidEqualizer = null
                }
            }

            runCatching {
                bassBoost = BassBoost(0, audioSessionId)
            }.onFailure {
                runCatching { bassBoost?.release() }
                bassBoost = null
            }

            applyAllEffectsLocked()
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        _isEqEnabled.value = enabled
        synchronized(effectLock) {
            applyEqStateLocked()
            updateBackendLabelLocked()
        }
    }

    fun applyPreset(preset: EqPreset) {
        val normalized = normalizeBands(preset.bands)
        _currentPreset.value = preset.copy(bands = normalized)
        _currentBands.value = normalized
        synchronized(effectLock) {
            applyBandsLocked(normalized)
        }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until BAND_COUNT) return
        val clamped = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        val updated = _currentBands.value.toMutableList()
        while (updated.size < BAND_COUNT) updated.add(0f)
        updated[bandIndex] = clamped

        _currentBands.value = updated
        _currentPreset.value = EqPreset(
            id = "custom",
            name = "Tùy chỉnh (Custom)",
            bands = updated,
            isCustom = true
        )

        synchronized(effectLock) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dynamicsProcessing != null) {
                runCatching {
                    dynamicsProcessing?.setPreEqBandAllChannelsTo(
                        bandIndex,
                        DynamicsProcessing.EqBand(true, BAND_FREQUENCIES_HZ[bandIndex], clamped)
                    )
                }
            } else {
                applyBandsLocked(updated)
            }
        }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _bassBoostStrength.value = clamped
        synchronized(effectLock) {
            applyBassBoostLocked()
        }
    }

    fun setPureAudioMode(enabled: Boolean) {
        _isPureAudioMode.value = enabled
        synchronized(effectLock) {
            applyEqStateLocked()
            applyBassBoostLocked()
            updateBackendLabelLocked()
        }
    }

    fun restoreState(
        eqEnabled: Boolean,
        presetId: String,
        bands: List<Float>,
        bassBoost: Int,
        pureAudio: Boolean
    ) {
        val matchedPreset = EqPreset.DEFAULT_PRESETS.firstOrNull { it.id == presetId }
        val normalizedBands = when {
            bands.isNotEmpty() -> normalizeBands(bands)
            matchedPreset != null -> normalizeBands(matchedPreset.bands)
            else -> normalizeBands(EqPreset.FLAT.bands)
        }
        val resolvedPreset = if (matchedPreset != null && normalizedBands == normalizeBands(matchedPreset.bands)) {
            matchedPreset
        } else {
            EqPreset(
                id = presetId.ifBlank { "custom" },
                name = matchedPreset?.name ?: "Tùy chỉnh (Custom)",
                bands = normalizedBands,
                isCustom = matchedPreset == null || normalizedBands != normalizeBands(matchedPreset.bands)
            )
        }

        _isEqEnabled.value = eqEnabled
        _currentPreset.value = resolvedPreset
        _currentBands.value = normalizedBands
        _bassBoostStrength.value = bassBoost.coerceIn(0, 1000)
        _isPureAudioMode.value = pureAudio

        synchronized(effectLock) {
            applyAllEffectsLocked()
        }
    }

    fun map10BandsToTargetFreqs(
        bands10: List<Float>,
        targetCenterFreqsHz: List<Float>
    ): List<Float> = Companion.map10BandsToTargetFreqs(bands10, targetCenterFreqsHz)

    fun release() {
        synchronized(effectLock) {
            releaseEffectsLocked()
            _currentAudioSessionId.value = 0
            _eqBackendLabel.value = "Chưa gắn Audio Session"
        }
        pcmAudioProcessor.resetLevels()
    }

    private fun releaseEffectsLocked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
            dynamicsProcessing = null
        }
        runCatching { androidEqualizer?.release() }
        androidEqualizer = null

        runCatching { bassBoost?.release() }
        bassBoost = null
    }

    private fun applyAllEffectsLocked() {
        applyBandsLocked(_currentBands.value)
        applyEqStateLocked()
        applyBassBoostLocked()
        updateBackendLabelLocked()
    }

    private fun applyEqStateLocked() {
        val effectiveEnabled = _isEqEnabled.value && !_isPureAudioMode.value
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.enabled = effectiveEnabled }
        }
        runCatching { androidEqualizer?.enabled = effectiveEnabled }
    }

    private fun applyBandsLocked(bands: List<Float>) {
        val normalized = normalizeBands(bands)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dynamicsProcessing != null) {
            runCatching {
                val eq = DynamicsProcessing.Eq(true, true, BAND_COUNT)
                for (i in 0 until BAND_COUNT) {
                    eq.setBand(
                        i,
                        DynamicsProcessing.EqBand(true, BAND_FREQUENCIES_HZ[i], normalized[i])
                    )
                }
                dynamicsProcessing?.setPreEqAllChannelsTo(eq)
            }
            return
        }

        val eq = androidEqualizer ?: return
        runCatching {
            val numBands = eq.numberOfBands.toInt()
            if (numBands <= 0) return@runCatching
            val levelRange = eq.bandLevelRange
            val minLevel = levelRange[0].toInt()
            val maxLevel = levelRange[1].toInt()

            val targetFreqsHz = (0 until numBands).map { idx ->
                (eq.getCenterFreq(idx.toShort()) / 1000f).coerceAtLeast(1f)
            }
            val mappedGainsDb = Companion.map10BandsToTargetFreqs(normalized, targetFreqsHz)

            for (i in 0 until numBands) {
                val millibels = (mappedGainsDb[i] * 100f)
                    .roundToInt()
                    .coerceIn(minLevel, maxLevel)
                    .toShort()
                eq.setBandLevel(i.toShort(), millibels)
            }
        }
    }

    private fun applyBassBoostLocked() {
        val bb = bassBoost ?: return
        val strength = _bassBoostStrength.value.coerceIn(0, 1000)
        val shouldEnable = !_isPureAudioMode.value && strength > 0
        runCatching {
            if (bb.strengthSupported) {
                bb.setStrength(strength.toShort())
            }
            bb.enabled = shouldEnable
        }
    }

    private fun updateBackendLabelLocked() {
        val sessionId = _currentAudioSessionId.value
        val label = when {
            sessionId <= 0 -> "Chưa gắn Audio Session"
            _isPureAudioMode.value -> "Pure Audio (Bypass DSP)"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dynamicsProcessing != null -> {
                if (_isEqEnabled.value) {
                    "DynamicsProcessing 10-band"
                } else {
                    "DynamicsProcessing 10-band (Đang tắt)"
                }
            }
            androidEqualizer != null -> {
                val bands = runCatching { androidEqualizer?.numberOfBands?.toInt() ?: 5 }.getOrDefault(5)
                if (_isEqEnabled.value) {
                    "Android Equalizer ($bands-band)"
                } else {
                    "Android Equalizer ($bands-band • Đang tắt)"
                }
            }
            else -> "Không hỗ trợ EQ phần cứng"
        }
        _eqBackendLabel.value = label
    }

    private fun normalizeBands(bands: List<Float>): List<Float> =
        List(BAND_COUNT) { idx ->
            bands.getOrElse(idx) { 0f }.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }

    companion object {
        const val BAND_COUNT = 10
        const val MIN_GAIN_DB = -10f
        const val MAX_GAIN_DB = 10f

        val BAND_FREQUENCIES_HZ: List<Float> = listOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )

        @Volatile
        private var INSTANCE: AudiophileEngine? = null

        fun getInstance(context: Context): AudiophileEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AudiophileEngine(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        /**
         * Pure log-frequency interpolation mapping our 10 UI EQ bands (`31..16000 Hz`) onto any
         * hardware Equalizer's actual center frequencies (in Hz).
         */
        fun map10BandsToTargetFreqs(
            bands10: List<Float>,
            targetCenterFreqsHz: List<Float>
        ): List<Float> {
            if (targetCenterFreqsHz.isEmpty()) return emptyList()
            if (bands10.isEmpty()) return List(targetCenterFreqsHz.size) { 0f }

            val gains = List(BAND_COUNT) { idx -> bands10.getOrElse(idx) { 0f } }
            val firstFreq = BAND_FREQUENCIES_HZ.first()
            val lastFreq = BAND_FREQUENCIES_HZ.last()

            return targetCenterFreqsHz.map { rawTargetHz ->
                val targetHz = rawTargetHz.coerceAtLeast(1f)
                when {
                    targetHz <= firstFreq -> gains.first()
                    targetHz >= lastFreq -> gains.last()
                    else -> {
                        var upperIdx = 1
                        while (upperIdx < BAND_COUNT - 1 && BAND_FREQUENCIES_HZ[upperIdx] < targetHz) {
                            upperIdx++
                        }
                        val lowerIdx = upperIdx - 1
                        val fLow = BAND_FREQUENCIES_HZ[lowerIdx]
                        val fHigh = BAND_FREQUENCIES_HZ[upperIdx]
                        val denom = ln(fHigh) - ln(fLow)
                        val t = if (denom > 0f) ((ln(targetHz) - ln(fLow)) / denom).coerceIn(0f, 1f) else 0f
                        gains[lowerIdx] * (1f - t) + gains[upperIdx] * t
                    }
                }
            }
        }
    }
}
