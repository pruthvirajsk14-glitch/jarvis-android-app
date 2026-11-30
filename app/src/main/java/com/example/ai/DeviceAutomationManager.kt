package com.example.ai

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import com.example.data.PendingActionRequest
import java.net.URLEncoder
import java.util.UUID

data class InstalledAppShortcut(
    val appName: String,
    val packageName: String
)

class DeviceAutomationManager(private val context: Context) {

    fun listInstalledApps(limit: Int = 24): List<InstalledAppShortcut> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isBlank()) null else InstalledAppShortcut(label, pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase() }
            .take(limit)
    }

    fun executeAction(action: PendingActionRequest): Result<String> {
        return try {
            when (action.actionType.uppercase()) {
                "GOOGLE_SEARCH" -> {
                    val url = "https://www.google.com/search?q=${URLEncoder.encode(action.argument, "UTF-8")}"
                    launchUrl(url)
                    Result.success("Opened Google Search for \"${action.argument}\"")
                }
                "OPEN_YOUTUBE" -> {
                    val query = action.argument.trim()
                    val url = if (query.isBlank()) {
                        "https://www.youtube.com"
                    } else {
                        "https://www.youtube.com/results?search_query=${URLEncoder.encode(query, "UTF-8")}"
                    }
                    launchUrl(url)
                    Result.success(if (query.isBlank()) "Opened YouTube" else "Searched YouTube for \"$query\"")
                }
                "OPEN_CHROME" -> {
                    if (!launchPackage("com.android.chrome")) {
                        launchUrl("https://www.google.com")
                    }
                    Result.success("Opened Web Browser")
                }
                "OPEN_WHATSAPP" -> {
                    if (!launchPackage("com.whatsapp")) {
                        launchUrl("https://web.whatsapp.com")
                    }
                    Result.success("Opened WhatsApp")
                }
                "OPEN_SPOTIFY" -> {
                    val query = action.argument.trim()
                    if (query.isBlank() && launchPackage("com.spotify.music")) {
                        Result.success("Opened Spotify")
                    } else {
                        val url = if (query.isBlank()) {
                            "https://open.spotify.com"
                        } else {
                            "https://open.spotify.com/search/${URLEncoder.encode(query, "UTF-8")}"
                        }
                        launchUrl(url)
                        Result.success("Opened Spotify")
                    }
                }
                "OPEN_APP" -> {
                    val target = action.argument.trim()
                    val apps = listInstalledApps(100)
                    val match = apps.firstOrNull {
                        it.appName.equals(target, ignoreCase = true) ||
                            it.appName.contains(target, ignoreCase = true) ||
                            it.packageName.equals(target, ignoreCase = true)
                    }
                    if (match != null && launchPackage(match.packageName)) {
                        Result.success("Launched ${match.appName}")
                    } else {
                        Result.failure(IllegalStateException("App '$target' is not installed on this device"))
                    }
                }
                "OPEN_SETTINGS" -> {
                    val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    Result.success("Opened Android System Settings")
                }
                "MEDIA_CONTROL" -> {
                    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val keyCode = when (action.argument.lowercase()) {
                        "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                        "prev", "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                        "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                        "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
                        else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    }
                    val now = SystemClock.uptimeMillis()
                    audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
                    audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
                    Result.success("Sent media command: ${action.argument}")
                }
                else -> Result.failure(IllegalArgumentException("Unsupported automation action: ${action.actionType}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildConfirmationRequest(actionType: String, argument: String): PendingActionRequest {
        val cleanArg = argument.trim()
        val (title, desc) = when (actionType.uppercase()) {
            "GOOGLE_SEARCH" -> "Search Google" to "Open browser and search Google for \"$cleanArg\"?"
            "OPEN_YOUTUBE" -> "Open YouTube" to if (cleanArg.isBlank()) "Launch YouTube?" else "Search YouTube for \"$cleanArg\"?"
            "OPEN_CHROME" -> "Open Browser" to "Launch Chrome / default web browser?"
            "OPEN_WHATSAPP" -> "Open WhatsApp" to "Launch WhatsApp on this device?"
            "OPEN_SPOTIFY" -> "Open Spotify" to if (cleanArg.isBlank()) "Launch Spotify?" else "Search Spotify for \"$cleanArg\"?"
            "OPEN_APP" -> "Launch Application" to "Open installed app \"$cleanArg\"?"
            "OPEN_SETTINGS" -> "Open Device Settings" to "Open Android system settings?"
            "MEDIA_CONTROL" -> "Media Control" to "Send media playback command ($cleanArg)?"
            else -> "Device Operation" to "Authorize operation $actionType ($cleanArg)?"
        }
        return PendingActionRequest(
            id = UUID.randomUUID().toString(),
            title = title,
            description = desc,
            actionType = actionType.uppercase(),
            argument = cleanArg
        )
    }

    fun launchPackage(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }

    fun launchUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
