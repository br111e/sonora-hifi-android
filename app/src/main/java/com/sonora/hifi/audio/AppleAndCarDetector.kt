package com.sonora.hifi.audio

import android.Manifest
import android.annotation.SuppressLint
import android.app.UiModeManager
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.OutputDeviceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Detects real-time audio output routes, Apple EarPods/AirPods/Beats hardware,
 * and Car Audio / Android Auto / CarPlay-compatible Bluetooth head units.
 */
class AppleAndCarDetector(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _deviceStatus = MutableStateFlow(AudioDeviceStatus())
    val deviceStatus: StateFlow<AudioDeviceStatus> = _deviceStatus.asStateFlow()

    private var a2dpProxy: BluetoothA2dp? = null
    private var lastAirPodsBattery: Triple<Int?, Int?, Int?> = Triple(null, null, null)
    private var isBleScanning = false

    private val appleKeywords = listOf(
        "airpods", "earpods", "beats", "powerbeats", "solo", "studio", "apple"
    )
    private val carKeywords = listOf(
        "carplay", "car play", "carkit", "car kit", "car audio", "car_audio",
        "android auto", "pioneer", "kenwood", "alpine", "sony xav", "jvc",
        "toyota", "honda", "mazda", "bmw", "mercedes", "mbux", "idrive",
        "ford sync", "uconnect", "hyundai", "kia", "suzuki", "mitsubishi",
        "wuling", "byd", "chery", "nissan", "lexus", "audi mmi", "volkswagen"
    )

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshStatus()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshStatus()
        }
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            refreshStatus()
        }
    }

    private val bleScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val data = result?.scanRecord?.getManufacturerSpecificData(0x004C) ?: return
            // Apple Continuity Proximity Pairing (type 0x07) carries AirPods battery nibbles
            if (data.size >= 8 && data[0].toInt() == 0x07) {
                val b1 = data[6].toInt() and 0xFF
                val b2 = data[7].toInt() and 0xFF
                val leftRaw = (b1 shr 4) and 0x0F
                val rightRaw = b1 and 0x0F
                val caseRaw = (b2 shr 4) and 0x0F
                val left = if (leftRaw in 0..10) leftRaw * 10 else null
                val right = if (rightRaw in 0..10) rightRaw * 10 else null
                val caseBat = if (caseRaw in 0..10) caseRaw * 10 else null
                if (left != null || right != null || caseBat != null) {
                    lastAirPodsBattery = Triple(left, right, caseBat)
                    refreshStatus()
                }
            }
        }
    }

    fun start() {
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)

        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(UiModeManager.ACTION_ENTER_CAR_MODE)
            addAction(UiModeManager.ACTION_EXIT_CAR_MODE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(btReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(btReceiver, filter)
        }

        bindA2dpProfile()
        refreshStatus()
    }

    private fun bindA2dpProfile() {
        if (!hasBtConnectPermission()) return
        try {
            bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
                    if (profile == BluetoothProfile.A2DP) {
                        a2dpProxy = proxy as? BluetoothA2dp
                        refreshStatus()
                    }
                }

                override fun onServiceDisconnected(profile: Int) {
                    if (profile == BluetoothProfile.A2DP) {
                        a2dpProxy = null
                        refreshStatus()
                    }
                }
            }, BluetoothProfile.A2DP)
        } catch (_: SecurityException) {
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshStatus() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val isUiCarMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_CAR

        val btDevices: List<BluetoothDevice> = if (hasBtConnectPermission()) {
            try {
                a2dpProxy?.connectedDevices.orEmpty()
            } catch (_: SecurityException) {
                emptyList()
            }
        } else {
            emptyList()
        }

        // Priority: USB/Wired -> Bluetooth/BLE -> Car/Aux -> Speaker
        val wiredDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }

        val btAudioDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }

        val carAudioInfo = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_AUX_LINE ||
                it.type == AudioDeviceInfo.TYPE_BUS
        }

        val status = when {
            isUiCarMode -> {
                val activeBt = btDevices.firstOrNull()
                val btName = safeDeviceName(activeBt) ?: btAudioDevice?.productName?.toString()
                AudioDeviceStatus(
                    deviceName = btName ?: "Android Auto / Car Head Unit",
                    category = OutputDeviceCategory.ANDROID_AUTO,
                    isCarAudio = true,
                    isHiResCapable = true,
                    maxSampleRateHz = wiredDevice?.sampleRates?.maxOrNull() ?: 48000,
                    encodingLabel = "Car Projection Audio",
                    detectionMethod = "UiModeManager CAR_MODE"
                )
            }

            wiredDevice != null -> {
                val name = wiredDevice.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB-C / Wired Audio"
                val lower = name.lowercase()
                val isApple = appleKeywords.any { lower.contains(it) }
                val maxSr = wiredDevice.sampleRates.maxOrNull() ?: 48000
                val isHiRes = maxSr >= 96000 || wiredDevice.encodings.any {
                    it == AudioFormat.ENCODING_PCM_FLOAT ||
                        it == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                        it == AudioFormat.ENCODING_PCM_32BIT
                }
                AudioDeviceStatus(
                    deviceName = if (isApple) "Apple EarPods / USB-C Adapter" else name,
                    category = if (isApple) OutputDeviceCategory.APPLE_EARPODS else OutputDeviceCategory.WIRED_DAC,
                    isAppleHardware = isApple,
                    isHiResCapable = isHiRes,
                    maxSampleRateHz = maxSr,
                    encodingLabel = if (isHiRes) "PCM 24/32-bit Hi-Res" else "PCM 16/24-bit",
                    detectionMethod = "AudioDeviceInfo Wired/USB"
                )
            }

            btAudioDevice != null || btDevices.isNotEmpty() -> {
                val activeBt = btDevices.firstOrNull()
                val rawName = safeDeviceName(activeBt)
                    ?: btAudioDevice?.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: "Bluetooth Audio"
                val lower = rawName.lowercase()
                val btClass = activeBt?.bluetoothClass?.deviceClass

                val isCarByClass = btClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO
                val isCarByName = carKeywords.any { lower.contains(it) }
                val isAppleByName = appleKeywords.any { lower.contains(it) }

                if (isCarByClass || isCarByName) {
                    stopAppleBleScan()
                    AudioDeviceStatus(
                        deviceName = rawName,
                        category = OutputDeviceCategory.CAR_HEAD_UNIT,
                        isCarAudio = true,
                        isHiResCapable = false,
                        maxSampleRateHz = btAudioDevice?.sampleRates?.maxOrNull() ?: 48000,
                        encodingLabel = "Bluetooth Car A2DP",
                        detectionMethod = if (isCarByClass) "BluetoothClass CAR_AUDIO" else "Car Head Unit Name Match"
                    )
                } else if (isAppleByName) {
                    startAppleBleScanIfPermitted()
                    AudioDeviceStatus(
                        deviceName = rawName,
                        category = OutputDeviceCategory.AIRPODS,
                        isAppleHardware = true,
                        isHiResCapable = false,
                        maxSampleRateHz = btAudioDevice?.sampleRates?.maxOrNull() ?: 48000,
                        encodingLabel = "AAC / Apple Wireless",
                        detectionMethod = "Bluetooth + Apple BLE 0x004C",
                        batteryLeft = lastAirPodsBattery.first,
                        batteryRight = lastAirPodsBattery.second,
                        batteryCase = lastAirPodsBattery.third,
                        bluetoothCodecHint = "AAC 256 kbps (Android BT)"
                    )
                } else {
                    stopAppleBleScan()
                    val maxSr = btAudioDevice?.sampleRates?.maxOrNull() ?: 48000
                    AudioDeviceStatus(
                        deviceName = rawName,
                        category = OutputDeviceCategory.BLUETOOTH_HEADSET,
                        isHiResCapable = maxSr >= 96000,
                        maxSampleRateHz = maxSr,
                        encodingLabel = if (maxSr >= 96000) "LDAC / aptX HD" else "Bluetooth A2DP",
                        detectionMethod = "Bluetooth A2DP Profile"
                    )
                }
            }

            carAudioInfo != null -> {
                AudioDeviceStatus(
                    deviceName = carAudioInfo.productName?.toString() ?: "AUX / Car Bus Audio",
                    category = OutputDeviceCategory.CAR_HEAD_UNIT,
                    isCarAudio = true,
                    maxSampleRateHz = carAudioInfo.sampleRates.maxOrNull() ?: 48000,
                    encodingLabel = "Line / Car Bus",
                    detectionMethod = "AudioDeviceInfo AUX/BUS"
                )
            }

            else -> {
                stopAppleBleScan()
                val speaker = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                AudioDeviceStatus(
                    deviceName = "Speaker Perangkat",
                    category = OutputDeviceCategory.SPEAKER,
                    maxSampleRateHz = speaker?.sampleRates?.maxOrNull() ?: 48000,
                    encodingLabel = "Internal DAC",
                    detectionMethod = "Built-in Speaker"
                )
            }
        }

        _deviceStatus.value = status
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice?): String? {
        if (device == null || !hasBtConnectPermission()) return null
        return try {
            device.name?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        }
    }

    private fun hasBtConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasBtScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAppleBleScanIfPermitted() {
        if (isBleScanning || !hasBtScanPermission()) return
        val scanner = bluetoothAdapter?.bluetoothLeScanner ?: return
        try {
            val filter = ScanFilter.Builder()
                .setManufacturerData(0x004C, byteArrayOf(0x07), byteArrayOf(0xFF.toByte()))
                .build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                .build()
            scanner.startScan(listOf(filter), settings, bleScanCallback)
            isBleScanning = true
        } catch (_: Throwable) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopAppleBleScan() {
        if (!isBleScanning) return
        try {
            if (hasBtScanPermission()) {
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
            }
        } catch (_: Throwable) {
        } finally {
            isBleScanning = false
        }
    }

    fun release() {
        stopAppleBleScan()
        try { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) } catch (_: Throwable) {}
        try { context.unregisterReceiver(btReceiver) } catch (_: Throwable) {}
        try {
            a2dpProxy?.let { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        } catch (_: Throwable) {}
    }
}
