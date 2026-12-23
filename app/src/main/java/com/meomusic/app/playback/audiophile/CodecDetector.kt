package com.meomusic.app.playback.audiophile

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.meomusic.app.data.model.DeviceAudioInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Monitors real Android audio output routing via [AudioManager] and [AudioDeviceCallback],
 * reporting ONLY verified hardware capabilities and real decoded track parameters.
 *
 * Never fabricates LDAC 990kbps, DSEE Ultimate, or Bit-Perfect claims.
 */
class CodecDetector private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _deviceAudioInfo = MutableStateFlow(DeviceAudioInfo())
    val deviceAudioInfo: StateFlow<DeviceAudioInfo> = _deviceAudioInfo.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            updateAudioRouting()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            updateAudioRouting()
        }
    }

    init {
        registerDeviceCallback()
        updateAudioRouting()
    }

    private fun registerDeviceCallback() {
        runCatching {
            val looper = Looper.getMainLooper()
            val handler = if (looper != null) Handler(looper) else null
            audioManager?.registerAudioDeviceCallback(deviceCallback, handler)
        }
    }

    fun unregister() {
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(deviceCallback)
        }
    }

    fun updateAudioRouting() {
        val manager = audioManager ?: return
        val devices = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull() ?: return

        val activeDevice = selectPrimaryOutputDevice(devices)
        if (activeDevice == null) {
            _deviceAudioInfo.value = _deviceAudioInfo.value.copy(
                connectedDeviceName = "Loa ngoài thiết bị",
                deviceTypeLabel = "Internal Speaker",
                isBluetooth = false,
                isUsbAudio = false,
                isWiredHeadset = false,
                supportedSampleRates = "Theo hệ thống Android",
                supportedEncodings = "PCM"
            )
            return
        }

        val type = activeDevice.type
        val isUsb = isUsbDeviceType(type)
        val isWired = isWiredDeviceType(type)
        val isBt = isBluetoothDeviceType(type)

        val deviceName = resolveDeviceName(activeDevice, isUsb, isWired, isBt)
        val typeLabel = resolveDeviceTypeLabel(type)
        val sampleRatesLabel = formatSupportedSampleRates(activeDevice.sampleRates)
        val encodingsLabel = formatSupportedEncodings(activeDevice.encodings)

        _deviceAudioInfo.value = _deviceAudioInfo.value.copy(
            connectedDeviceName = deviceName,
            deviceTypeLabel = typeLabel,
            isBluetooth = isBt,
            isUsbAudio = isUsb,
            isWiredHeadset = isWired,
            supportedSampleRates = sampleRatesLabel,
            supportedEncodings = encodingsLabel
        )
    }

    fun updateActiveTrackFormat(
        codec: String,
        sampleRateHz: Int,
        bitDepth: Int,
        bitrateKbps: Int,
        isHiRes: Boolean
    ) {
        _deviceAudioInfo.value = _deviceAudioInfo.value.copy(
            activeTrackCodec = codec.trim().ifBlank { "—" },
            activeSampleRateHz = sampleRateHz.coerceAtLeast(0),
            activeBitDepth = bitDepth.coerceAtLeast(0),
            activeBitrateKbps = bitrateKbps.coerceAtLeast(0),
            isTrackHiRes = isHiRes
        )
    }

    private fun selectPrimaryOutputDevice(devices: Array<AudioDeviceInfo>): AudioDeviceInfo? {
        if (devices.isEmpty()) return null
        return devices.firstOrNull { isUsbDeviceType(it.type) }
            ?: devices.firstOrNull { isWiredDeviceType(it.type) }
            ?: devices.firstOrNull { isBluetoothLeAudioType(it.type) }
            ?: devices.firstOrNull { isBluetoothClassicType(it.type) }
            ?: devices.firstOrNull { isHdmiDeviceType(it.type) }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?: devices.firstOrNull()
    }

    private fun isUsbDeviceType(type: Int): Boolean =
        type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            type == AudioDeviceInfo.TYPE_USB_ACCESSORY

    private fun isWiredDeviceType(type: Int): Boolean =
        type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            type == AudioDeviceInfo.TYPE_LINE_DIGITAL

    private fun isBluetoothLeAudioType(type: Int): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            type == AudioDeviceInfo.TYPE_BLE_BROADCAST
        ) {
            return true
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

    private fun isBluetoothClassicType(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            type == AudioDeviceInfo.TYPE_HEARING_AID
        ) {
            return true
        }
        return false
    }

    private fun isBluetoothDeviceType(type: Int): Boolean =
        isBluetoothLeAudioType(type) || isBluetoothClassicType(type)

    private fun isHdmiDeviceType(type: Int): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            type == AudioDeviceInfo.TYPE_HDMI_EARC
        ) {
            return true
        }
        return type == AudioDeviceInfo.TYPE_HDMI || type == AudioDeviceInfo.TYPE_HDMI_ARC
    }

    private fun resolveDeviceName(
        device: AudioDeviceInfo,
        isUsb: Boolean,
        isWired: Boolean,
        isBt: Boolean
    ): String {
        val rawName = device.productName?.toString()?.trim().orEmpty()
        val isBuiltInSpeaker = device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
            device.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE

        if (isBuiltInSpeaker) {
            return "Loa ngoài thiết bị"
        }
        if (rawName.isNotBlank() && !rawName.equals(Build.MODEL, ignoreCase = true)) {
            return rawName
        }
        return when {
            isUsb -> "Thiết bị USB Audio / DAC"
            isWired -> "Tai nghe có dây 3.5mm"
            isBt -> "Tai nghe Bluetooth"
            isHdmiDeviceType(device.type) -> "Thiết bị HDMI Audio"
            else -> rawName.ifBlank { "Loa ngoài thiết bị" }
        }
    }

    private fun resolveDeviceTypeLabel(type: Int): String = when {
        isBluetoothLeAudioType(type) -> "Bluetooth LE Audio"
        type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            type == AudioDeviceInfo.TYPE_HEARING_AID -> "Bluetooth Hearing Aid"
        isUsbDeviceType(type) -> "USB Audio"
        type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired 3.5mm"
        type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            type == AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Out"
        isHdmiDeviceType(type) -> "HDMI Audio"
        else -> "Internal Speaker"
    }

    private fun formatSupportedSampleRates(rates: IntArray): String {
        val validRates = rates.filter { it > 0 }.distinct().sorted()
        if (validRates.isEmpty()) return "Theo hệ thống Android"
        val formatted = validRates.joinToString(" / ") { hz ->
            if (hz % 1000 == 0) {
                "${hz / 1000}"
            } else {
                String.format(Locale.US, "%.1f", hz / 1000.0)
            }
        }
        return "$formatted kHz"
    }

    private fun formatSupportedEncodings(encodings: IntArray): String {
        if (encodings.isEmpty()) return "PCM"
        val labels = linkedSetOf<String>()
        for (enc in encodings) {
            val label = mapEncodingLabel(enc)
            if (label != null) labels.add(label)
        }
        return if (labels.isEmpty()) "PCM" else labels.joinToString(" / ")
    }

    private fun mapEncodingLabel(encoding: Int): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED) return "PCM 24-bit"
            if (encoding == AudioFormat.ENCODING_PCM_32BIT) return "PCM 32-bit"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (encoding == AudioFormat.ENCODING_OPUS) return "Opus"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            when (encoding) {
                AudioFormat.ENCODING_DOLBY_TRUEHD -> return "TrueHD"
                AudioFormat.ENCODING_AAC_LC,
                AudioFormat.ENCODING_AAC_HE_V1,
                AudioFormat.ENCODING_AAC_HE_V2 -> return "AAC"
                AudioFormat.ENCODING_MP3 -> return "MP3"
            }
        }
        return when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> "PCM 16-bit"
            AudioFormat.ENCODING_PCM_8BIT -> "PCM 8-bit"
            AudioFormat.ENCODING_PCM_FLOAT -> "PCM Float"
            AudioFormat.ENCODING_AC3 -> "AC3"
            AudioFormat.ENCODING_E_AC3 -> "E-AC3"
            AudioFormat.ENCODING_DTS -> "DTS"
            AudioFormat.ENCODING_DTS_HD -> "DTS-HD"
            else -> null
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: CodecDetector? = null

        fun getInstance(context: Context): CodecDetector {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CodecDetector(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
