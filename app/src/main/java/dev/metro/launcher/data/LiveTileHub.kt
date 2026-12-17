package dev.metro.launcher.data

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import dev.metro.launcher.model.LiveTileData
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap

/** Live tile content per package, written by the notification listener and read by the start screen. */
object LiveTileHub {
    val data = MutableStateFlow<Map<String, LiveTileData>>(emptyMap())
    val connected = MutableStateFlow(false)

    /** The notification each tile is showing right now, by tile key, so a tap opens what you see. */
    val shown = ConcurrentHashMap<String, String>()

    /** Tap targets of current notifications, by notification key. Written by the listener. */
    @Volatile var notifications: Map<String, Notification> = emptyMap()

    /** Dismisses a notification; set while the listener is connected. */
    @Volatile var cancel: ((String) -> Unit)? = null

    /**
     * Opens the notification [tileKey] is showing, as if it had been tapped in the shade: fires its
     * content intent and clears it if it's meant to clear on tap. False when there's nothing to open.
     */
    fun open(context: Context, tileKey: String): Boolean {
        val key = shown[tileKey] ?: return false
        val n = notifications[key] ?: return false
        val intent = n.contentIntent ?: return false
        val sent = runCatching {
            intent.send(context, 0, null, null, null, null, launchOptions())
        }.isSuccess
        if (sent && n.flags and Notification.FLAG_AUTO_CANCEL != 0) cancel?.invoke(key)
        return sent
    }

    /** Lets the app behind the notification open from the home screen on Android 14 and later. */
    private fun launchOptions() = (AppLauncher.homeOptions() ?: ActivityOptions.makeBasic()).apply {
        when {
            Build.VERSION.SDK_INT >= 36 ->
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE)
            Build.VERSION.SDK_INT >= 34 ->
                @Suppress("DEPRECATION")
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }
    }.toBundle()
}
