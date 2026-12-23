package com.meomusic.app.playback.audiophile

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pass-through Media3 [BaseAudioProcessor] that observes raw linear PCM samples without altering
 * a single bit of audio output, computing real-time Left/Right RMS VU levels and 16 logarithmic
 * frequency-energy spectrum bands throttled to ~28 Hz for smooth, zero-jank Compose rendering.
 */
@UnstableApi
class PcmAudioProcessor : BaseAudioProcessor() {

    private val _vuLevels = MutableStateFlow(0f to 0f)
    val vuLevels: StateFlow<Pair<Float, Float>> = _vuLevels.asStateFlow()

    private val _spectrumBands = MutableStateFlow(List(BAND_COUNT) { 0f })
    val spectrumBands: StateFlow<List<Float>> = _spectrumBands.asStateFlow()

    @Volatile
    private var lastEmitNanos: Long = 0L

    // Pre-allocated scratch buffers to avoid GC churn on the ExoPlayer audio thread
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val smoothedBands = FloatArray(BAND_COUNT)
    private var smoothedLeft = 0f
    private var smoothedRight = 0f

    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }

    // Logarithmic bin ranges covering FFT bins 1..63 (DC bin 0 excluded) into 16 bands
    private val bandBinStarts = intArrayOf(1, 2, 3, 4, 5, 7, 9, 11, 14, 17, 21, 26, 32, 39, 47, 55)
    private val bandBinEnds = intArrayOf(1, 2, 3, 4, 6, 8, 10, 13, 16, 20, 25, 31, 38, 46, 54, 63)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (!Util.isEncodingLinearPcm(inputAudioFormat.encoding)) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        // Bit-exact pass-through: copy untouched bytes straight to output buffer
        val outBuffer = replaceOutputBuffer(remaining)
        outBuffer.put(inputBuffer)
        outBuffer.flip()

        val nowNanos = System.nanoTime()
        if (nowNanos - lastEmitNanos < THROTTLE_NANOS) {
            return
        }
        lastEmitNanos = nowNanos

        analyzePcmBuffer(outBuffer, remaining)
    }

    override fun onFlush() {
        resetLevels()
    }

    override fun onReset() {
        resetLevels()
    }

    fun resetLevels() {
        lastEmitNanos = 0L
        smoothedLeft = 0f
        smoothedRight = 0f
        smoothedBands.fill(0f)
        _vuLevels.value = 0f to 0f
        _spectrumBands.value = List(BAND_COUNT) { 0f }
    }

    private fun analyzePcmBuffer(buffer: ByteBuffer, byteCount: Int) {
        val format = inputAudioFormat
        val channels = format.channelCount
        val encoding = format.encoding
        if (channels <= 0) return

        val bytesPerSample = bytesPerSampleForEncoding(encoding)
        if (bytesPerSample <= 0) return

        val frameStrideBytes = bytesPerSample * channels
        val totalFrames = byteCount / frameStrideBytes
        if (totalFrames <= 0) return

        val rmsFrames = totalFrames.coerceAtMost(MAX_RMS_FRAMES)
        val frameStep = (totalFrames / rmsFrames).coerceAtLeast(1)

        var sumSqLeft = 0.0
        var sumSqRight = 0.0
        var countedFrames = 0

        var frameIndex = 0
        while (frameIndex < totalFrames && countedFrames < rmsFrames) {
            val frameOffset = frameIndex * frameStrideBytes
            val leftSample = readNormalizedSample(buffer, frameOffset, encoding)
            val rightSample = if (channels >= 2) {
                readNormalizedSample(buffer, frameOffset + bytesPerSample, encoding)
            } else {
                leftSample
            }

            sumSqLeft += (leftSample * leftSample).toDouble()
            sumSqRight += (rightSample * rightSample).toDouble()
            countedFrames++
            frameIndex += frameStep
        }

        val rmsLeft = if (countedFrames > 0) sqrt(sumSqLeft / countedFrames).toFloat() else 0f
        val rmsRight = if (countedFrames > 0) sqrt(sumSqRight / countedFrames).toFloat() else 0f

        val targetLeft = rmsToVuLevel(rmsLeft)
        val targetRight = rmsToVuLevel(rmsRight)

        smoothedLeft = smoothValue(smoothedLeft, targetLeft)
        smoothedRight = smoothValue(smoothedRight, targetRight)
        _vuLevels.value = smoothedLeft to smoothedRight

        // Populate mono-mixed windowed time-domain samples for 128-point Radix-2 FFT
        val fftFrames = totalFrames.coerceAtMost(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            if (i < fftFrames) {
                val frameOffset = i * frameStrideBytes
                val l = readNormalizedSample(buffer, frameOffset, encoding)
                val r = if (channels >= 2) {
                    readNormalizedSample(buffer, frameOffset + bytesPerSample, encoding)
                } else {
                    l
                }
                fftReal[i] = ((l + r) * 0.5f) * hannWindow[i]
            } else {
                fftReal[i] = 0f
            }
            fftImag[i] = 0f
        }

        computeRadix2Fft(fftReal, fftImag)

        val resultBands = ArrayList<Float>(BAND_COUNT)
        val normScale = 2.0f / FFT_SIZE
        for (band in 0 until BAND_COUNT) {
            val startBin = bandBinStarts[band]
            val endBin = bandBinEnds[band]
            var energySum = 0f
            val binCount = (endBin - startBin + 1).coerceAtLeast(1)
            for (bin in startBin..endBin) {
                val re = fftReal[bin]
                val im = fftImag[bin]
                val mag = sqrt(re * re + im * im) * normScale
                energySum += mag
            }
            val avgMag = energySum / binCount
            // Logarithmic perceptual scaling into 0f..1f
            val targetLevel = (ln(1f + avgMag * 28f) / ln(1f + 28f)).coerceIn(0f, 1f)
            val smoothed = smoothValue(smoothedBands[band], targetLevel)
            smoothedBands[band] = smoothed
            resultBands.add(smoothed)
        }
        _spectrumBands.value = resultBands
    }

    private fun rmsToVuLevel(rms: Float): Float {
        if (rms <= 1e-5f) return 0f
        val db = 20f * log10(rms)
        return ((db - VU_FLOOR_DB) / -VU_FLOOR_DB).coerceIn(0f, 1f)
    }

    private fun smoothValue(current: Float, target: Float): Float {
        val alpha = if (target > current) ATTACK_ALPHA else DECAY_ALPHA
        val next = current + (target - current) * alpha
        return if (next < 0.002f) 0f else next.coerceIn(0f, 1f)
    }

    private fun bytesPerSampleForEncoding(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_8BIT -> 1
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
        else -> 0
    }

    private fun readNormalizedSample(buffer: ByteBuffer, offset: Int, encoding: Int): Float {
        return when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val lo = buffer.get(offset).toInt() and 0xFF
                val hi = buffer.get(offset + 1).toInt()
                ((hi shl 8) or lo).toFloat() / 32768f
            }
            C.ENCODING_PCM_16BIT_BIG_ENDIAN -> {
                val hi = buffer.get(offset).toInt()
                val lo = buffer.get(offset + 1).toInt() and 0xFF
                ((hi shl 8) or lo).toFloat() / 32768f
            }
            C.ENCODING_PCM_FLOAT -> {
                buffer.getFloat(offset).coerceIn(-1f, 1f)
            }
            C.ENCODING_PCM_24BIT -> {
                val b0 = buffer.get(offset).toInt() and 0xFF
                val b1 = buffer.get(offset + 1).toInt() and 0xFF
                val b2 = buffer.get(offset + 2).toInt() // sign-extended MSB
                ((b2 shl 16) or (b1 shl 8) or b0).toFloat() / 8388608f
            }
            C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                val b0 = buffer.get(offset).toInt() // sign-extended MSB
                val b1 = buffer.get(offset + 1).toInt() and 0xFF
                val b2 = buffer.get(offset + 2).toInt() and 0xFF
                ((b0 shl 16) or (b1 shl 8) or b2).toFloat() / 8388608f
            }
            C.ENCODING_PCM_32BIT -> {
                val b0 = buffer.get(offset).toInt() and 0xFF
                val b1 = buffer.get(offset + 1).toInt() and 0xFF
                val b2 = buffer.get(offset + 2).toInt() and 0xFF
                val b3 = buffer.get(offset + 3).toInt()
                ((b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0).toFloat() / 2147483648f
            }
            C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
                val b0 = buffer.get(offset).toInt()
                val b1 = buffer.get(offset + 1).toInt() and 0xFF
                val b2 = buffer.get(offset + 2).toInt() and 0xFF
                val b3 = buffer.get(offset + 3).toInt() and 0xFF
                ((b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3).toFloat() / 2147483648f
            }
            C.ENCODING_PCM_8BIT -> {
                ((buffer.get(offset).toInt() and 0xFF) - 128).toFloat() / 128f
            }
            else -> 0f
        }
    }

    /**
     * In-place iterative Radix-2 Cooley-Tukey FFT on [FFT_SIZE] samples.
     */
    private fun computeRadix2Fft(real: FloatArray, imag: FloatArray) {
        val n = FFT_SIZE
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tmpR = real[i]
                real[i] = real[j]
                real[j] = tmpR
                val tmpI = imag[i]
                imag[i] = imag[j]
                imag[j] = tmpI
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angleStep = -2.0 * PI / len
            val wStepR = cos(angleStep).toFloat()
            val wStepI = sin(angleStep).toFloat()

            var start = 0
            while (start < n) {
                var wR = 1f
                var wI = 0f
                for (k in 0 until halfLen) {
                    val evenIdx = start + k
                    val oddIdx = evenIdx + halfLen
                    val tR = wR * real[oddIdx] - wI * imag[oddIdx]
                    val tI = wR * imag[oddIdx] + wI * real[oddIdx]

                    real[oddIdx] = real[evenIdx] - tR
                    imag[oddIdx] = imag[evenIdx] - tI
                    real[evenIdx] += tR
                    imag[evenIdx] += tI

                    val nextWR = wR * wStepR - wI * wStepI
                    wI = wR * wStepI + wI * wStepR
                    wR = nextWR
                }
                start += len
            }
            len = len shl 1
        }
    }

    companion object {
        const val BAND_COUNT = 16
        private const val FFT_SIZE = 128
        private const val MAX_RMS_FRAMES = 512
        private const val THROTTLE_NANOS = 35_000_000L // ~28.5 Hz
        private const val VU_FLOOR_DB = -60f
        private const val ATTACK_ALPHA = 0.65f
        private const val DECAY_ALPHA = 0.25f
    }
}
