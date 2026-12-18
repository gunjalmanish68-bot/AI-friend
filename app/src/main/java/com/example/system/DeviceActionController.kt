package com.example.system

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.model.DeviceTelemetry
import java.util.Locale

class DeviceActionController(private val context: Context) {

    private var flashlightOn = false

    fun readDeviceTelemetry(activeThreatCount: Int, lastScanTimeMillis: Long, syncStatus: String): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val networkLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        val micGranted = hasPermission(Manifest.permission.RECORD_AUDIO)
        val callGranted = hasPermission(Manifest.permission.CALL_PHONE) && hasPermission(Manifest.permission.READ_PHONE_STATE)
        val contactsGranted = hasPermission(Manifest.permission.READ_CONTACTS)
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else true
        val bluetoothGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
        } else true
        val writeSettingsGranted = Settings.System.canWrite(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndAccessGranted = nm?.isNotificationPolicyAccessGranted == true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOptIgnored = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        val callScreeningHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        } else false

        val usageAccessGranted = isUsageAccessGranted()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am?.canScheduleExactAlarms() == true
        } else true

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempC = tempTenths / 10f,
            networkStatus = networkLabel,
            activeShieldCount = activeThreatCount,
            lastScanTimeMillis = lastScanTimeMillis,
            syncStatus = syncStatus,
            micGranted = micGranted,
            callGranted = callGranted,
            contactsGranted = contactsGranted,
            notificationsGranted = notificationsGranted,
            bluetoothGranted = bluetoothGranted,
            writeSettingsGranted = writeSettingsGranted,
            dndAccessGranted = dndAccessGranted,
            batteryOptIgnored = batteryOptIgnored,
            callScreeningRoleHeld = callScreeningHeld,
            usageAccessGranted = usageAccessGranted,
            exactAlarmGranted = exactAlarmGranted
        )
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun isUsageAccessGranted(): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun getInstalledAppLabels(): List<String> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        return resolved.mapNotNull { it.loadLabel(pm)?.toString() }.distinct().sorted()
    }

    fun openApp(appQuery: String): Pair<Boolean, String> {
        val query = appQuery.trim().lowercase(Locale.getDefault())
        if (query.isBlank()) return false to "Please specify which app to open."
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm)?.toString()?.lowercase(Locale.getDefault()) == query
        } ?: apps.firstOrNull {
            it.loadLabel(pm)?.toString()?.lowercase(Locale.getDefault())?.contains(query) == true ||
                it.activityInfo.packageName.lowercase(Locale.getDefault()).contains(query)
        }
        return if (match != null) {
            val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true to "Opening ${match.loadLabel(pm)}."
            } else {
                false to "Unable to launch ${match.loadLabel(pm)}."
            }
        } else {
            false to "Could not find an installed app matching \"$appQuery\"."
        }
    }

    fun resolveContactNumber(nameOrNumber: String): String {
        val cleaned = nameOrNumber.trim()
        if (cleaned.isBlank()) return ""
        val digitsOnly = cleaned.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 6 && cleaned.none { it.isLetter() }) {
            return digitsOnly
        }
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) {
            return digitsOnly
        }
        return try {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                uri,
                projection,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$cleaned%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(1)?.trim().orEmpty()
                } else digitsOnly
            } ?: digitsOnly
        } catch (_: Exception) {
            digitsOnly
        }
    }

    fun placeCall(target: String): Pair<Boolean, String> {
        val resolved = resolveContactNumber(target)
        if (resolved.isBlank()) {
            return false to "No phone number found for \"$target\". Grant Contacts permission or provide a number."
        }
        return try {
            val canCallDirectly = hasPermission(Manifest.permission.CALL_PHONE)
            val action = if (canCallDirectly) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, Uri.parse("tel:${Uri.encode(resolved)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            if (canCallDirectly) {
                true to "Calling $target ($resolved)."
            } else {
                true to "Opening dialer for $target ($resolved). Grant Phone permission for direct calls."
            }
        } catch (e: Exception) {
            false to "Failed to initiate call: ${e.localizedMessage}"
        }
    }

    fun sendSms(target: String, messageBody: String): Pair<Boolean, String> {
        val resolved = resolveContactNumber(target).ifBlank { target }
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(resolved)}")).apply {
                putExtra("sms_body", messageBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Prepared message to $target."
        } catch (e: Exception) {
            false to "Could not open Messages app: ${e.localizedMessage}"
        }
    }

    fun openWebSearch(query: String): Pair<Boolean, String> {
        return try {
            val url = "https://www.google.com/search?q=${Uri.encode(query)}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Searching the web for \"$query\"."
        } catch (e: Exception) {
            false to "Could not open browser for search."
        }
    }

    fun navigateGoogleMaps(destination: String): Pair<Boolean, String> {
        return try {
            val navUri = Uri.parse("google.navigation:q=${Uri.encode(destination)}")
            val mapsIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapsIntent)
            } else {
                val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(destination)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(geoIntent)
            }
            true to "Starting navigation to $destination."
        } catch (e: Exception) {
            false to "Unable to open maps navigation: ${e.localizedMessage}"
        }
    }

    fun toggleFlashlight(mode: String): Pair<Boolean, String> {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return false to "Camera service unavailable."
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false to "No flashlight hardware detected on this device."

            val targetState = when (mode.lowercase(Locale.getDefault())) {
                "on", "enable", "true" -> true
                "off", "disable", "false" -> false
                else -> !flashlightOn
            }
            cm.setTorchMode(cameraId, targetState)
            flashlightOn = targetState
            true to if (targetState) "Flashlight turned on." else "Flashlight turned off."
        } catch (e: Exception) {
            false to "Could not toggle flashlight: ${e.localizedMessage}"
        }
    }

    fun setBrightness(percent: Int, directionHint: String): Pair<Boolean, String> {
        if (!Settings.System.canWrite(context)) {
            openWriteSettings()
            return false to "Modify System Settings permission is required to adjust screen brightness. Opening settings."
        }
        return try {
            val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val newBrightness = when {
                percent in 0..100 -> (percent * 255) / 100
                directionHint.contains("up", ignoreCase = true) || directionHint.contains("max", ignoreCase = true) ->
                    (current + 55).coerceAtMost(255)
                directionHint.contains("down", ignoreCase = true) || directionHint.contains("dim", ignoreCase = true) ->
                    (current - 55).coerceAtLeast(15)
                else -> 180
            }
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, newBrightness)
            val pct = (newBrightness * 100) / 255
            true to "Screen brightness set to $pct%."
        } catch (e: Exception) {
            false to "Failed to adjust brightness: ${e.localizedMessage}"
        }
    }

    fun adjustVolume(percent: Int, directionHint: String): Pair<Boolean, String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false to "Audio service unavailable."
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return when {
            directionHint.contains("mute", ignoreCase = true) || percent == 0 -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                true to "Media volume muted."
            }
            percent in 1..100 -> {
                val target = ((percent / 100f) * maxVol).toInt().coerceIn(0, maxVol)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                true to "Volume set to $percent%."
            }
            directionHint.contains("up", ignoreCase = true) -> {
                val target = (current + 2).coerceAtMost(maxVol)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                true to "Volume increased."
            }
            directionHint.contains("down", ignoreCase = true) -> {
                val target = (current - 2).coerceAtLeast(0)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                true to "Volume decreased."
            }
            else -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
                true to "Showing volume controls."
            }
        }
    }

    fun setRingerMode(mode: String): Pair<Boolean, String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false to "Audio service unavailable."
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val target = when (mode.lowercase(Locale.getDefault())) {
            "silent", "mute" -> AudioManager.RINGER_MODE_SILENT
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        if (target == AudioManager.RINGER_MODE_SILENT && nm?.isNotificationPolicyAccessGranted != true) {
            openDndSettings()
            return false to "Do Not Disturb access is required for silent mode. Opening settings."
        }
        return try {
            am.ringerMode = target
            true to "Ringer mode set to ${mode.lowercase(Locale.getDefault())}."
        } catch (e: Exception) {
            false to "Unable to update ringer mode: ${e.localizedMessage}"
        }
    }

    fun toggleDnd(mode: String): Pair<Boolean, String> {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false to "Notification service unavailable."
        if (!nm.isNotificationPolicyAccessGranted) {
            openDndSettings()
            return false to "Do Not Disturb access is required. Opening DND settings."
        }
        val enable = mode.lowercase(Locale.getDefault()) in listOf("on", "enable", "true", "dnd")
        nm.setInterruptionFilter(
            if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return true to if (enable) "Do Not Disturb enabled." else "Do Not Disturb disabled."
    }

    fun controlMedia(command: String): Pair<Boolean, String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false to "Audio service unavailable."
        val keyCode = when (command.lowercase(Locale.getDefault())) {
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return true to "Sent media ${command.ifBlank { "play/pause" }} command."
    }

    fun setSystemAlarm(hour24: Int, minute: Int, label: String): Pair<Boolean, String> {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour24.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Zyro Alarm" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to String.format(Locale.getDefault(), "Setting alarm for %02d:%02d.", hour24, minute)
        } catch (e: Exception) {
            false to "Unable to open Clock alarm: ${e.localizedMessage}"
        }
    }

    fun setSystemTimer(minutes: Int, label: String): Pair<Boolean, String> {
        val secs = (minutes.coerceAtLeast(1)) * 60
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, secs)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Zyro Timer" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Setting timer for $minutes minute(s)."
        } catch (e: Exception) {
            false to "Unable to open Clock timer: ${e.localizedMessage}"
        }
    }

    fun buildDiagnosticsReport(telemetry: DeviceTelemetry): String {
        val stat = StatFs(Environment.getDataDirectory().path)
        val availGb = (stat.availableBytes / (1024.0 * 1024.0 * 1024.0))
        val totalGb = (stat.totalBytes / (1024.0 * 1024.0 * 1024.0))
        val runtime = Runtime.getRuntime()
        val usedMemMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        return String.format(
            Locale.getDefault(),
            "Diagnostics: Battery %d%% (%s, %.1f°C) • Network: %s • Storage free: %.1f / %.1f GB • App heap: %d MB • Active threats: %d • Permissions: %d/%d granted.",
            telemetry.batteryPercent,
            if (telemetry.isCharging) "Charging" else "Discharging",
            telemetry.batteryTempC,
            telemetry.networkStatus,
            availGb,
            totalGb,
            usedMemMb,
            telemetry.activeShieldCount,
            telemetry.grantedPermissionsCount,
            telemetry.totalPermissionsCount
        )
    }

    fun openWriteSettings() = launchSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS, withPackageUri = true)
    fun openDndSettings() = launchSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    fun requestBatteryExemption() = launchSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, withPackageUri = true)
    fun openVoiceAssistantSettings() = launchSettings(Settings.ACTION_VOICE_INPUT_SETTINGS)
    fun openUsageAccessSettings() = launchSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    fun openSecuritySettings() = launchSettings(Settings.ACTION_SECURITY_SETTINGS)
    fun openAccessibilitySettings() = launchSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    fun openDeviceAdminSettings() = launchSettings("android.settings.DEVICE_ADMIN_SETTINGS")
    fun openDeveloperSettings() = launchSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            launchSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, withPackageUri = true)
        }
    }

    fun openAppDetails(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            launchSettings(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
        }
    }

    fun openDefaultSmsApp() {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_MESSAGING)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            sendSms("", "")
        }
    }

    fun openDefaultEmailApp() {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_EMAIL)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun launchSettings(action: String, withPackageUri: Boolean = false) {
        try {
            val intent = if (withPackageUri) {
                Intent(action, Uri.parse("package:${context.packageName}"))
            } else {
                Intent(action)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { context.startActivity(fallback) }
        }
    }
}
