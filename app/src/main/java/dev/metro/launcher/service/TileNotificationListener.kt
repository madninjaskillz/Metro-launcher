package dev.metro.launcher.service

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import dev.metro.launcher.data.LiveTileHub
import dev.metro.launcher.model.LiveItem
import dev.metro.launcher.model.LiveTileData

/**
 * Feeds live tiles. Every time a notification is posted or removed, the active set is
 * regrouped by app into a count plus the newest few items, which tiles flip through.
 */
class TileNotificationListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private val imageCache = LruCache<String, ImageBitmap>(48)
    private val rebuildRunnable = Runnable { rebuild() }

    override fun onListenerConnected() {
        LiveTileHub.connected.value = true
        LiveTileHub.cancel = { key -> runCatching { cancelNotification(key) } }
        rebuild()
    }

    override fun onListenerDisconnected() {
        LiveTileHub.connected.value = false
        LiveTileHub.cancel = null
        LiveTileHub.notifications = emptyMap()
        LiveTileHub.data.value = emptyMap()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = scheduleRebuild()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = scheduleRebuild()

    /** Coalesces bursts (a chat app posting several messages at once) into one update. */
    private fun scheduleRebuild() {
        main.removeCallbacks(rebuildRunnable)
        main.postDelayed(rebuildRunnable, 150)
    }

    private fun rebuild() {
        val active = try {
            activeNotifications
        } catch (e: SecurityException) {
            return
        } ?: return
        val iconPx = (160 * resources.displayMetrics.density).toInt()
        val relevant = active.filter { it.packageName != packageName && isRelevant(it) }
        LiveTileHub.notifications = relevant.associate { it.key to it.notification }
        LiveTileHub.data.value = relevant
            .groupBy { it.packageName }
            .mapValues { (_, list) ->
                val newest = list.sortedByDescending { it.postTime }
                val counted = newest.filterNot { isMedia(it.notification) }
                LiveTileData(
                    count = counted.sumOf { it.notification.number.coerceAtLeast(1) },
                    items = newest.take(5).mapNotNull { toItem(it, iconPx) },
                )
            }
    }

    private fun isMedia(n: Notification) = n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)

    private fun isRelevant(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (n.visibility == Notification.VISIBILITY_SECRET) return false
        // Ongoing notifications (downloads, navigation, foreground services) are noise, except now-playing music.
        if (sbn.isOngoing && !isMedia(n)) return false
        return true
    }

    private fun toItem(sbn: StatusBarNotification, iconPx: Int): LiveItem? {
        val n = sbn.notification
        val extras = n.extras
        val messaging = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val last = messaging?.messages?.lastOrNull()
        val title = (messaging?.conversationTitle ?: last?.person?.name ?: extras.getCharSequence(Notification.EXTRA_TITLE))
            ?.toString().orEmpty()
        val text = when {
            last != null && messaging.conversationTitle != null && last.person?.name != null -> "${last.person?.name}: ${last.text}"
            last != null -> last.text?.toString().orEmpty()
            else -> (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
                ?.toString().orEmpty()
        }
        if (title.isBlank() && text.isBlank()) return null
        val cacheKey = "${sbn.key}@${sbn.postTime}"
        val image = imageCache.get(cacheKey) ?: runCatching {
            n.getLargeIcon()?.loadDrawable(this)?.toBitmap(iconPx, iconPx)?.asImageBitmap()
        }.getOrNull()?.also { imageCache.put(cacheKey, it) }
        val backdrop = imageCache.get("$cacheKey#bg") ?: runCatching { bigPicture(n) }.getOrNull()
            ?.let { scaleDown(it, 512).asImageBitmap() }
            ?.also { imageCache.put("$cacheKey#bg", it) }
        return LiveItem(title.trim(), text.trim(), sbn.postTime, image, sbn.key, backdrop ?: image)
    }

    /** The photo in a "big picture" notification, if it has one. */
    private fun bigPicture(n: Notification): android.graphics.Bitmap? {
        val extras = n.extras
        @Suppress("DEPRECATION")
        (extras.get(Notification.EXTRA_PICTURE) as? android.graphics.Bitmap)?.let { return it }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            extras.getParcelable(Notification.EXTRA_PICTURE_ICON, android.graphics.drawable.Icon::class.java)
                ?.loadDrawable(this)?.let { d ->
                    val w = d.intrinsicWidth.coerceIn(1, 1024)
                    val h = d.intrinsicHeight.coerceIn(1, 1024)
                    return d.toBitmap(w, h)
                }
        }
        return null
    }

    private fun scaleDown(b: android.graphics.Bitmap, max: Int): android.graphics.Bitmap {
        val s = max.toFloat() / maxOf(b.width, b.height)
        return if (s >= 1f) b else android.graphics.Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }
}
