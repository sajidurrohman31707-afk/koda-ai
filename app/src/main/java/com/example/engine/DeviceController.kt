package com.example.engine

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.roundToInt

enum class RingerModeState(val label: String) {
    NORMAL("Ring"),
    VIBRATE("Vibrate"),
    SILENT("Silent"),
}

data class LaunchableApp(
    val label: String,
    val packageName: String,
)

data class DeviceSnapshot(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val storageUsedGb: Float = 0f,
    val storageTotalGb: Float = 1f,
    val storageFreeGb: Float = 0f,
    val mediaVolumePercent: Int = 0,
    val ringVolumePercent: Int = 0,
    val alarmVolumePercent: Int = 0,
    val ringerMode: RingerModeState = RingerModeState.NORMAL,
    val torchAvailable: Boolean = false,
    val torchOn: Boolean = false,
    val hasDndPolicyAccess: Boolean = false,
    val wifiConnected: Boolean = false,
    val localIpAddress: String = "Not connected",
    val deviceModel: String = Build.MODEL,
    val androidVersion: String = Build.VERSION.RELEASE ?: "?",
)

class DeviceController(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var torchCameraId: String? = null
    private val _torchOn = MutableStateFlow(false)
    val torchOn: StateFlow<Boolean> = _torchOn.asStateFlow()

    private val _snapshot = MutableStateFlow(DeviceSnapshot())
    val snapshot: StateFlow<DeviceSnapshot> = _snapshot.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                _torchOn.value = enabled
                refreshSnapshot()
            }
        }
    }

    init {
        findTorchCamera()
        try {
            cameraManager?.registerTorchCallback(torchCallback, null)
        } catch (_: Exception) {
        }
        refreshSnapshot()
    }

    fun release() {
        try {
            cameraManager?.unregisterTorchCallback(torchCallback)
        } catch (_: Exception) {
        }
    }

    private fun findTorchCamera() {
        val cm = cameraManager ?: return
        try {
            torchCameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            torchCameraId = null
        }
    }

    fun refreshSnapshot(): DeviceSnapshot {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPercent = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.totalBytes.toDouble()
        val availBytes = stat.availableBytes.toDouble()
        val gb = 1024.0 * 1024.0 * 1024.0
        val totalGb = (totalBytes / gb).toFloat().coerceAtLeast(1f)
        val freeGb = (availBytes / gb).toFloat()
        val usedGb = (totalGb - freeGb).coerceAtLeast(0f)

        val ringerMode = when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> RingerModeState.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> RingerModeState.VIBRATE
            else -> RingerModeState.NORMAL
        }

        val network = connectivityManager.activeNetwork
        val caps = network?.let { connectivityManager.getNetworkCapabilities(it) }
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true

        val updated = DeviceSnapshot(
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            batteryTempC = tempTenths / 10f,
            storageUsedGb = usedGb,
            storageTotalGb = totalGb,
            storageFreeGb = freeGb,
            mediaVolumePercent = streamPercent(AudioManager.STREAM_MUSIC),
            ringVolumePercent = streamPercent(AudioManager.STREAM_RING),
            alarmVolumePercent = streamPercent(AudioManager.STREAM_ALARM),
            ringerMode = ringerMode,
            torchAvailable = torchCameraId != null,
            torchOn = _torchOn.value,
            hasDndPolicyAccess = notificationManager.isNotificationPolicyAccessGranted,
            wifiConnected = wifiConnected,
            localIpAddress = getLocalIpAddress(),
        )
        _snapshot.value = updated
        return updated
    }

    private fun streamPercent(stream: Int): Int {
        val max = audioManager.getStreamMaxVolume(stream).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(stream)
        return ((cur * 100f) / max).roundToInt()
    }

    fun setStreamVolumePercent(stream: Int, percent: Int): Int {
        val clamped = percent.coerceIn(0, 100)
        val max = audioManager.getStreamMaxVolume(stream).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
        try {
            audioManager.setStreamVolume(stream, target, 0)
        } catch (_: SecurityException) {
            // Device policy / DND restricted this stream
        }
        refreshSnapshot()
        return streamPercent(stream)
    }

    fun adjustMediaVolume(deltaPercent: Int): Int {
        val current = streamPercent(AudioManager.STREAM_MUSIC)
        return setStreamVolumePercent(AudioManager.STREAM_MUSIC, current + deltaPercent)
    }

    fun setRingerMode(mode: RingerModeState): Pair<Boolean, String> {
        return try {
            when (mode) {
                RingerModeState.NORMAL -> {
                    audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    refreshSnapshot()
                    true to "Sound mode set to Ring."
                }
                RingerModeState.VIBRATE -> {
                    audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    refreshSnapshot()
                    true to "Sound mode set to Vibrate."
                }
                RingerModeState.SILENT -> {
                    if (!notificationManager.isNotificationPolicyAccessGranted) {
                        openDndSettings()
                        false to "Grant Do Not Disturb access in Settings to enable Silent mode."
                    } else {
                        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                        refreshSnapshot()
                        true to "Sound mode set to Silent."
                    }
                }
            }
        } catch (_: SecurityException) {
            false to "System policy blocked changing ringer mode."
        }
    }

    fun setTorch(enabled: Boolean): Pair<Boolean, String> {
        val id = torchCameraId
        val cm = cameraManager
        if (id == null || cm == null) {
            return false to "No flashlight hardware detected on this device."
        }
        return try {
            cm.setTorchMode(id, enabled)
            _torchOn.value = enabled
            refreshSnapshot()
            true to if (enabled) "Flashlight turned ON." else "Flashlight turned OFF."
        } catch (e: Exception) {
            false to "Flashlight unavailable: ${e.message ?: "hardware busy"}"
        }
    }

    fun toggleTorch(): Pair<Boolean, String> = setTorch(!_torchOn.value)

    fun copyToClipboard(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun openSettings(action: String): Boolean {
        return try {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openDndSettings(): Boolean = openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun setAlarm(hour24: Int, minute: Int, message: String = "VaultAssist Alarm"): Boolean {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour24.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun setTimer(seconds: Int, message: String = "VaultAssist Timer"): Boolean {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchBuiltInAction(target: String): Pair<Boolean, String> {
        val intent = when (target) {
            "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "clock" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            "phone" -> Intent(Intent.ACTION_DIAL)
            "messages" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
            "browser" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
            "calculator" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
            "contacts" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS)
            "settings" -> Intent(Settings.ACTION_SETTINGS)
            else -> return false to "Unknown quick action."
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            context.startActivity(intent)
            true to "Opened ${target.replaceFirstChar { it.uppercase() }}."
        } catch (_: Exception) {
            false to "No compatible app found for $target on this device."
        }
    }

    fun getLaunchableApps(): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }
        return activities
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim()
                if (label.isEmpty()) null else LaunchableApp(label = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun launchAppByPackage(packageName: String): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getLocalIpAddress(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses.toList()
                for (addr in addrs) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val priority = when {
                            ni.name.startsWith("wlan") -> 1
                            ni.name.startsWith("ap") -> 2
                            ni.name.startsWith("eth") -> 3
                            else -> 4
                        }
                        addr.hostAddress?.let { candidates.add(priority to it) }
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second ?: "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }
}
