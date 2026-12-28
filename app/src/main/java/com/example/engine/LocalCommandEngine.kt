package com.example.engine

import android.media.AudioManager
import android.provider.Settings
import com.example.data.local.VaultRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class CommandExecutionResult(
    val responseText: String,
    val actionTag: String,
    val success: Boolean = true,
)

class LocalCommandEngine(
    private val deviceController: DeviceController,
    private val repository: VaultRepository,
) {
    suspend fun execute(
        rawInput: String,
        bridgeUrlProvider: () -> String,
        languageMode: String = "AUTO",
    ): CommandExecutionResult {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)
        if (lower.isEmpty()) {
            return CommandExecutionResult("Say or type a command to control your phone locally.", "EMPTY", false)
        }

        val hindiHint = languageMode == "HI" || listOf(
            "jalao", "band", "karo", "badhao", "kam", "kitni", "kholo", "likho",
            "samay", "tarikh", "namaste", "yaad", "chup", "baje", "awaz", "mera", "kya",
        ).any { lower.contains(it) }

        // 1. Flashlight / Torch
        if (lower.containsAny("torch", "flashlight", "flash light", "light")) {
            val turnOff = lower.containsAny("off", "band", "close", "stop")
            val turnOn = lower.containsAny("on", "jalao", "start", "open", "chalu")
            val (ok, msg) = when {
                turnOff -> deviceController.setTorch(false)
                turnOn -> deviceController.setTorch(true)
                else -> deviceController.toggleTorch()
            }
            val reply = if (hindiHint && ok) {
                if (deviceController.torchOn.value) "Torch on kar diya hai." else "Torch band kar diya hai."
            } else msg
            return CommandExecutionResult(reply, "TORCH", ok)
        }

        // 2. Private Note / Reminder
        val notePrefixes = listOf(
            "note likho ", "note save ", "add note ", "save note ", "note: ", "note ",
            "yaad dila ", "yaad dilao ", "remind me to ", "remind me ", "reminder ",
        )
        for (prefix in notePrefixes) {
            if (lower.startsWith(prefix)) {
                val content = text.substring(prefix.length).trim()
                if (content.isNotEmpty()) {
                    val isReminder = prefix.contains("remind") || prefix.contains("yaad")
                    repository.addNote(
                        title = if (isReminder) "Reminder" else "Quick Note",
                        content = content,
                        isReminder = isReminder,
                    )
                    val reply = if (hindiHint) {
                        "Local Vault mein save kar diya: \"$content\""
                    } else {
                        "Saved locally to Vault: \"$content\""
                    }
                    return CommandExecutionResult(reply, if (isReminder) "REMINDER" else "NOTE", true)
                }
            }
        }

        // 3. Volume & Ringer Mode
        if (lower.containsAny("silent", "mute", "chup", "quiet")) {
            val (ok, msg) = deviceController.setRingerMode(RingerModeState.SILENT)
            return CommandExecutionResult(msg, "AUDIO", ok)
        }
        if (lower.containsAny("vibrate", "vibration")) {
            val (ok, msg) = deviceController.setRingerMode(RingerModeState.VIBRATE)
            val reply = if (hindiHint && ok) "Phone vibrate mode par set ho gaya." else msg
            return CommandExecutionResult(reply, "AUDIO", ok)
        }
        if (lower.containsAny("unmute", "normal mode", "ring mode") || lower == "ring") {
            val (ok, msg) = deviceController.setRingerMode(RingerModeState.NORMAL)
            val reply = if (hindiHint && ok) "Phone normal ring mode par hai." else msg
            return CommandExecutionResult(reply, "AUDIO", ok)
        }
        if (lower.containsAny("volume", "awaz", "sound")) {
            val numberMatch = Regex("""(\d{1,3})""").find(lower)
            if (numberMatch != null && !lower.contains("settings")) {
                val target = numberMatch.groupValues[1].toInt().coerceIn(0, 100)
                val actual = deviceController.setStreamVolumePercent(AudioManager.STREAM_MUSIC, target)
                val reply = if (hindiHint) "Media volume $actual% set kar diya." else "Media volume set to $actual%."
                return CommandExecutionResult(reply, "VOLUME", true)
            }
            if (lower.containsAny("up", "badhao", "tej", "increase", "max", "full", "high")) {
                val target = if (lower.containsAny("max", "full")) 100 else null
                val actual = if (target != null) {
                    deviceController.setStreamVolumePercent(AudioManager.STREAM_MUSIC, target)
                } else {
                    deviceController.adjustMediaVolume(+20)
                }
                val reply = if (hindiHint) "Volume badha kar $actual% kar diya." else "Media volume raised to $actual%."
                return CommandExecutionResult(reply, "VOLUME", true)
            }
            if (lower.containsAny("down", "kam", "low", "decrease", "ghatao")) {
                val actual = deviceController.adjustMediaVolume(-20)
                val reply = if (hindiHint) "Volume kam karke $actual% kar diya." else "Media volume lowered to $actual%."
                return CommandExecutionResult(reply, "VOLUME", true)
            }
            if (lower.contains("setting")) {
                deviceController.openSettings(Settings.ACTION_SOUND_SETTINGS)
                return CommandExecutionResult("Opened Sound settings.", "SETTINGS", true)
            }
            val snap = deviceController.refreshSnapshot()
            return CommandExecutionResult(
                "Media volume is ${snap.mediaVolumePercent}%, Ring is ${snap.ringVolumePercent}% (${snap.ringerMode.label}).",
                "VOLUME",
                true,
            )
        }

        // 4. Battery & Storage Telemetry
        if (lower.containsAny("battery", "charge", "charging")) {
            val snap = deviceController.refreshSnapshot()
            val chargeText = if (snap.isCharging) "charging" else "not charging"
            val reply = if (hindiHint) {
                "Battery ${snap.batteryPercent}% hai ($chargeText, ${"%.1f".format(snap.batteryTempC)}°C)."
            } else {
                "Battery is at ${snap.batteryPercent}% ($chargeText, ${"%.1f".format(snap.batteryTempC)}°C)."
            }
            return CommandExecutionResult(reply, "BATTERY", true)
        }
        if (lower.containsAny("storage", "space", "memory")) {
            val snap = deviceController.refreshSnapshot()
            val reply = if (hindiHint) {
                "${"%.1f".format(snap.storageFreeGb)} GB khaali hai (total ${"%.1f".format(snap.storageTotalGb)} GB)."
            } else {
                "${"%.1f".format(snap.storageFreeGb)} GB free out of ${"%.1f".format(snap.storageTotalGb)} GB local storage."
            }
            return CommandExecutionResult(reply, "STORAGE", true)
        }

        // 5. Time & Date
        if (lower.containsAny("time", "samay", "kitne baje") && !lower.contains("timer")) {
            val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val reply = if (hindiHint) "Abhi $now baj rahe hain." else "It is $now."
            return CommandExecutionResult(reply, "TIME", true)
        }
        if (lower.containsAny("date", "tarikh", "today", "aaj kya")) {
            val today = SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault()).format(Date())
            val reply = if (hindiHint) "Aaj $today hai." else "Today is $today."
            return CommandExecutionResult(reply, "DATE", true)
        }

        // 6. Alarm & Timer
        if (lower.contains("timer")) {
            val minsMatch = Regex("""(\d+)\s*(min|minute|minutes|m\b)""").find(lower)
            val secsMatch = Regex("""(\d+)\s*(sec|second|seconds|s\b)""").find(lower)
            val totalSecs = when {
                minsMatch != null -> minsMatch.groupValues[1].toInt() * 60
                secsMatch != null -> secsMatch.groupValues[1].toInt()
                else -> Regex("""(\d+)""").find(lower)?.groupValues?.get(1)?.toInt()?.times(60) ?: 60
            }
            val ok = deviceController.setTimer(totalSecs, "VaultAssist Timer")
            return CommandExecutionResult(
                if (ok) "Opening Clock timer for ${formatDuration(totalSecs)}." else "Could not open timer app.",
                "TIMER",
                ok,
            )
        }
        if (lower.contains("alarm")) {
            val match = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""").find(lower)
            if (match != null) {
                var hour = match.groupValues[1].toInt().coerceIn(0, 23)
                val minute = match.groupValues[2].ifEmpty { "0" }.toInt().coerceIn(0, 59)
                val ampm = match.groupValues[3]
                if (ampm == "pm" && hour in 1..11) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                val ok = deviceController.setAlarm(hour, minute)
                val label = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
                return CommandExecutionResult(
                    if (ok) "Opening Clock to set alarm for $label." else "Could not open Clock app.",
                    "ALARM",
                    ok,
                )
            }
            val ok = deviceController.launchBuiltInAction("clock").first
            return CommandExecutionResult("Opened Clock alarms.", "ALARM", ok)
        }

        // 7. Local Settings Panels
        val settingsMap = listOf(
            listOf("wifi", "wi-fi", "internet") to (Settings.ACTION_WIFI_SETTINGS to "Wi-Fi settings"),
            listOf("bluetooth", "bt") to (Settings.ACTION_BLUETOOTH_SETTINGS to "Bluetooth settings"),
            listOf("hotspot", "tether") to (Settings.ACTION_WIRELESS_SETTINGS to "Wireless & Hotspot settings"),
            listOf("display", "brightness", "screen") to (Settings.ACTION_DISPLAY_SETTINGS to "Display settings"),
            listOf("location", "gps") to (Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Location settings"),
            listOf("battery saver", "power") to (Settings.ACTION_BATTERY_SAVER_SETTINGS to "Battery settings"),
            listOf("dnd", "do not disturb") to (Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS to "DND policy settings"),
        )
        for ((keywords, actionPair) in settingsMap) {
            if (keywords.any { lower.contains(it) }) {
                deviceController.openSettings(actionPair.first)
                return CommandExecutionResult("Opened ${actionPair.second}.", "SETTINGS", true)
            }
        }

        // 8. PC Bridge / Local IP
        if (lower.containsAny("pc link", "bridge", "ip", "computer", "laptop")) {
            val snap = deviceController.refreshSnapshot()
            val url = bridgeUrlProvider()
            return CommandExecutionResult(
                "Local Wi-Fi IP: ${snap.localIpAddress}. Bridge URL: $url (stays 100% on your home Wi-Fi).",
                "PC_LAN",
                true,
            )
        }

        // 9. Quick Math Calculator (safe parser, zero eval)
        val mathCandidate = lower
            .removePrefix("calculate ")
            .removePrefix("calc ")
            .removePrefix("what is ")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("times", "*")
            .replace("multiply by", "*")
            .replace("x", "*")
            .replace("divided by", "/")
            .trim()
        val mathResult = trySimpleMath(mathCandidate)
        if (mathResult != null) {
            val formatted = if (abs(mathResult - mathResult.toLong()) < 1e-9) {
                mathResult.toLong().toString()
            } else {
                "%.4f".format(mathResult).trimEnd('0').trimEnd('.')
            }
            return CommandExecutionResult("$mathCandidate = $formatted", "CALC", true)
        }

        // 10. Open Built-in Actions or Installed Apps
        if (lower.containsAny("open ", "kholo", "launch ", "start ")) {
            val target = lower
                .replace("open ", "")
                .replace("launch ", "")
                .replace("start ", "")
                .replace("kholo", "")
                .trim()
            val builtIn = mapOf(
                "camera" to "camera",
                "clock" to "clock",
                "alarm" to "clock",
                "phone" to "phone",
                "dialer" to "phone",
                "call" to "phone",
                "messages" to "messages",
                "sms" to "messages",
                "browser" to "browser",
                "calculator" to "calculator",
                "calc" to "calculator",
                "contacts" to "contacts",
                "settings" to "settings",
            )
            builtIn.entries.firstOrNull { target.contains(it.key) }?.let { (_, key) ->
                val (ok, msg) = deviceController.launchBuiltInAction(key)
                return CommandExecutionResult(msg, "LAUNCH", ok)
            }
            val apps = deviceController.getLaunchableApps()
            val matchedApp = apps.firstOrNull { it.label.lowercase(Locale.ROOT) == target }
                ?: apps.firstOrNull { it.label.lowercase(Locale.ROOT).contains(target) && target.length >= 2 }
            if (matchedApp != null) {
                val ok = deviceController.launchAppByPackage(matchedApp.packageName)
                return CommandExecutionResult(
                    if (ok) "Opening ${matchedApp.label}." else "Could not open ${matchedApp.label}.",
                    "LAUNCH",
                    ok,
                )
            }
            return CommandExecutionResult("Couldn't find an app matching \"$target\" on this phone.", "LAUNCH", false)
        }

        // 11. Greeting / Privacy / Help
        if (lower.containsAny("hello", "hi", "hey", "namaste", "assalam", "salaam")) {
            val reply = if (hindiHint) {
                "Namaste! Main aapka 100% private local assistant hoon. Kuchh bhi phone se bahar nahi jaata. Boliye kya control karna hai?"
            } else {
                "Hello! VaultAssist is running 100% locally on your device — nothing leaves your phone. How can I help?"
            }
            return CommandExecutionResult(reply, "HELLO", true)
        }
        if (lower.containsAny("help", "kya kar sakte", "commands", "privacy", "cloud")) {
            return CommandExecutionResult(
                "All commands run locally with zero cloud calls. Try: \"torch on\", \"volume 60\", \"silent\", \"battery\", \"storage\", \"note likho buy milk\", \"alarm 7 am\", \"open camera\", or \"pc link\".",
                "HELP",
                true,
            )
        }

        return CommandExecutionResult(
            "Local command not recognized: \"$text\". Try \"torch on\", \"battery\", \"volume 50\", \"note likho ...\", or \"help\".",
            "UNKNOWN",
            false,
        )
    }

    private fun String.containsAny(vararg words: String): Boolean = words.any { this.contains(it) }

    private fun formatDuration(totalSeconds: Int): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return when {
            m > 0 && s > 0 -> "${m}m ${s}s"
            m > 0 -> "$m min"
            else -> "$s sec"
        }
    }

    private fun trySimpleMath(expr: String): Double? {
        val match = Regex("""^(-?\d+(?:\.\d+)?)\s*([+\-*/])\s*(-?\d+(?:\.\d+)?)$""").matchEntire(expr)
            ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        return when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else null
            else -> null
        }
    }
}
