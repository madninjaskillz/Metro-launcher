package dev.metro.launcher.data

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.metro.launcher.service.TileNotificationListener
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Calendar

/** What music apps are playing, from their media sessions (needs notification access). */
object NowPlaying {
    data class Track(
        val packageName: String,
        val title: String,
        val artist: String?,
        val art: ImageBitmap?,
        val playing: Boolean,
    )

    /** By package. */
    val tracks = MutableStateFlow<Map<String, Track>>(emptyMap())

    private val main = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = publish()
    }
    private var listening = false
    private val artCache = HashMap<Any, ImageBitmap>()

    fun start(context: Context) {
        if (listening || !Permissions.hasNotificationAccess(context)) return
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return
        val listener = ComponentName(context, TileNotificationListener::class.java)
        runCatching {
            manager.addOnActiveSessionsChangedListener({ update(it.orEmpty()) }, listener, main)
            update(manager.getActiveSessions(listener))
            listening = true
        }
    }

    private fun update(list: List<MediaController>) {
        controllers.forEach { runCatching { it.unregisterCallback(callback) } }
        controllers = list
        list.forEach { runCatching { it.registerCallback(callback, main) } }
        publish()
    }

    private fun publish() {
        val out = LinkedHashMap<String, Track>()
        controllers.forEach { c ->
            val meta = c.metadata ?: return@forEach
            val title = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: meta.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: return@forEach
            val artist = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            val bmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val art = bmp?.let { b -> artCache.getOrPut(b) { scaled(b, 360).asImageBitmap() } }
            if (artCache.size > 12) artCache.keys.firstOrNull()?.let(artCache::remove)
            val state = c.playbackState?.state
            val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            // Keep the first session per app, or a playing one over a paused one.
            val existing = out[c.packageName]
            if (existing == null || (!existing.playing && playing)) out[c.packageName] = Track(c.packageName, title, artist, art, playing)
        }
        tracks.value = out
    }

    fun toggle(packageName: String) {
        val c = controllers.firstOrNull { it.packageName == packageName } ?: return
        val state = c.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) c.transportControls.pause() else c.transportControls.play()
    }

    fun next(packageName: String) {
        controllers.firstOrNull { it.packageName == packageName }?.transportControls?.skipToNext()
    }
}

/** The next event from the phone's calendars, for the calendar app's tile. */
object Agenda {
    data class Event(val title: String, val begin: Long, val end: Long, val allDay: Boolean, val location: String?)

    val next = MutableStateFlow<Event?>(null)
    val calendarPackages = MutableStateFlow<Set<String>>(emptySet())

    fun refresh(context: Context) {
        calendarPackages.value = packagesFor(context, Intent.CATEGORY_APP_CALENDAR) +
            setOf("com.google.android.calendar", "com.samsung.android.calendar", "com.android.calendar")
        if (!Permissions.has(context, Manifest.permission.READ_CALENDAR)) {
            next.value = null
            return
        }
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - 24L * 3600_000)
            ContentUris.appendId(it, now + 8L * 24 * 3600_000)
        }.build()
        val events = mutableListOf<Event>()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
                ),
                "${CalendarContract.Instances.END} > ? AND ${CalendarContract.Instances.VISIBLE} = 1",
                arrayOf(now.toString()),
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext() && events.size < 40) {
                    events += Event(c.getString(0) ?: "(no title)", c.getLong(1), c.getLong(2), c.getInt(3) == 1, c.getString(4)?.takeIf { it.isNotBlank() })
                }
            }
        }
        next.value = pick(events, now)
    }

    /** The event to show: the next timed one, or an all-day event when there's no timed one today. */
    fun pick(events: List<Event>, now: Long): Event? {
        val timed = events.firstOrNull { !it.allDay && it.end > now }
        val allDay = events.firstOrNull { it.allDay && it.end > now }
        return when {
            timed == null -> allDay
            allDay != null && !sameDay(timed.begin, now) && allDay.begin <= now -> allDay
            else -> timed
        }
    }

    /** "now", "2:30 PM", "tomorrow 9:00", "Fri 9:00" or "today" for an all-day event. */
    fun whenText(event: Event, now: Long, time: (Long) -> String): String {
        if (event.allDay) {
            // All-day events are stored in UTC midnight; judge them by date, not instant.
            return if (event.begin <= now) "today" else dayName(event.begin, now, utc = true)
        }
        if (event.begin <= now) return "now"
        val minutes = (event.begin - now) / 60_000
        if (minutes < 60) return "in $minutes min"
        return when {
            sameDay(event.begin, now) -> time(event.begin)
            else -> dayName(event.begin, now) + " " + time(event.begin)
        }
    }

    private fun dayName(at: Long, now: Long, utc: Boolean = false): String {
        val cal = if (utc) Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")) else Calendar.getInstance()
        cal.timeInMillis = at
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val dayDiff = (cal.get(Calendar.YEAR) - today.get(Calendar.YEAR)) * 366 + cal.get(Calendar.DAY_OF_YEAR) - today.get(Calendar.DAY_OF_YEAR)
        return if (dayDiff == 1) "tomorrow" else cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, java.util.Locale.getDefault()).orEmpty().lowercase()
    }

    private fun sameDay(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    fun isCalendar(packageName: String?, label: String?, packages: Set<String> = calendarPackages.value) =
        packageName != null && packageName in packages || label != null && Regex("calendar|agenda", RegexOption.IGNORE_CASE).containsMatchIn(label)
}

/** Contact photos for the contacts app's tile: favourites first. */
object PeoplePhotos {
    val photos = MutableStateFlow<List<ImageBitmap>>(emptyList())
    val contactPackages = MutableStateFlow<Set<String>>(emptySet())

    fun refresh(context: Context) {
        contactPackages.value = packagesFor(context, Intent.CATEGORY_APP_CONTACTS) +
            setOf("com.google.android.contacts", "com.samsung.android.app.contacts", "com.android.contacts")
        if (!Permissions.has(context, Manifest.permission.READ_CONTACTS)) {
            photos.value = emptyList()
            return
        }
        if (photos.value.isNotEmpty()) return
        val found = mutableListOf<ImageBitmap>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI),
                "${ContactsContract.Contacts.PHOTO_THUMBNAIL_URI} IS NOT NULL",
                null,
                "${ContactsContract.Contacts.STARRED} DESC, ${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC",
            )?.use { c ->
                while (c.moveToNext() && found.size < 30) {
                    val uri = Uri.parse(c.getString(0) ?: continue)
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()?.let { found += it.asImageBitmap() }
                }
            }
        }
        photos.value = found
    }

    fun isPeople(packageName: String?, label: String?, packages: Set<String> = contactPackages.value) =
        packageName != null && packageName in packages || label != null && Regex("^(contacts|people)$", RegexOption.IGNORE_CASE).matches(label.trim())
}

private fun packagesFor(context: Context, category: String): Set<String> = runCatching {
    context.packageManager.queryIntentActivities(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category), 0)
        .map { it.activityInfo.packageName }.toSet()
}.getOrDefault(emptySet())

private fun scaled(b: Bitmap, max: Int): Bitmap {
    val big = maxOf(b.width, b.height)
    if (big <= max) return b
    val f = max.toFloat() / big
    return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
}
