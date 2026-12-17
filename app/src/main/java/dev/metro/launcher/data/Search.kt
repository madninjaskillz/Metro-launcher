package dev.metro.launcher.data

import android.Manifest
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat

/**
 * Universal search: scoring for the fuzzy match, the system settings pages it can jump to,
 * contacts, and the web.
 */
object Search {

    /**
     * How well [query] matches [label] (and, more weakly, its [keywords]). Higher is better; null
     * means no match. Prefixes beat word starts, which beat initials ("gm" for Google Maps),
     * substrings and finally letters in order with gaps ("wtsp" for WhatsApp).
     */
    fun score(query: String, label: String, keywords: String = ""): Int? {
        val q = normalize(query)
        if (q.isEmpty()) return null
        val l = normalize(label)
        if (l.isEmpty()) return null
        val words = l.split(' ').filter { it.isNotEmpty() }
        val tokens = q.split(' ').filter { it.isNotEmpty() }
        return when {
            l == q -> 1000
            l.startsWith(q) -> 900 - (l.length - q.length).coerceAtMost(99)
            words.any { it.startsWith(q) } -> 800 - (l.length - q.length).coerceAtMost(99)
            tokens.size > 1 && tokens.all { t -> words.any { it.startsWith(t) } } -> 720
            q.length >= 2 && !q.contains(' ') && initials(words).startsWith(q) -> 650
            l.contains(q) -> 600 - l.indexOf(q).coerceAtMost(99)
            keywords.isNotEmpty() && normalize(keywords).split(' ').any { it.startsWith(q) } -> 450
            q.length >= 2 -> subsequence(q.replace(" ", ""), l.replace(" ", ""))?.let { gaps -> 300 - gaps.coerceAtMost(200) }
            else -> null
        }
    }

    /** Sorts [items] by how well they match, dropping those that don't. */
    fun <T> rank(
        query: String,
        items: List<T>,
        limit: Int,
        label: (T) -> String,
        keywords: (T) -> String = { "" },
        minScore: Int = 0,
    ): List<T> =
        items.mapNotNull { item -> score(query, label(item), keywords(item))?.takeIf { it >= minScore }?.let { item to it } }
            .sortedWith(compareByDescending<Pair<T, Int>> { it.second }.thenBy { label(it.first).length })
            .take(limit)
            .map { it.first }

    private fun normalize(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    private fun initials(words: List<String>): String = words.joinToString("") { it.take(1) }

    /** The number of skipped letters if [q]'s letters appear in [s] in order, else null. */
    private fun subsequence(q: String, s: String): Int? {
        var i = 0
        var gaps = 0
        var started = false
        for (c in s) {
            if (i < q.length && c == q[i]) {
                i++
                started = true
            } else if (started && i < q.length) {
                gaps++
            }
        }
        return if (i == q.length) gaps else null
    }

    /** A system settings page search can open. A null [action] means Metro's own settings. */
    data class SettingsPage(val label: String, val keywords: String, val action: String?)

    val settingsPages = listOf(
        SettingsPage("metro settings", "launcher start tiles home theme accent taskbar backup", null),
        SettingsPage("wi-fi", "wifi wireless internet network", Settings.ACTION_WIFI_SETTINGS),
        SettingsPage("bluetooth", "headphones pair devices", Settings.ACTION_BLUETOOTH_SETTINGS),
        SettingsPage("network & internet", "mobile data sim hotspot tethering cellular", Settings.ACTION_WIRELESS_SETTINGS),
        SettingsPage("aeroplane mode", "airplane flight", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
        SettingsPage("data usage", "mobile data limit", Settings.ACTION_DATA_USAGE_SETTINGS),
        SettingsPage("vpn", "private network", Settings.ACTION_VPN_SETTINGS),
        SettingsPage("nfc", "tap pay contactless", Settings.ACTION_NFC_SETTINGS),
        SettingsPage("cast", "screen mirror chromecast", Settings.ACTION_CAST_SETTINGS),
        SettingsPage("display", "brightness screen dark theme font size timeout", Settings.ACTION_DISPLAY_SETTINGS),
        SettingsPage("sound & vibration", "volume ringtone vibrate", Settings.ACTION_SOUND_SETTINGS),
        SettingsPage("do not disturb", "dnd quiet silence focus", Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS),
        SettingsPage("battery", "power saver usage charging", Intent.ACTION_POWER_USAGE_SUMMARY),
        SettingsPage("apps", "applications installed uninstall permissions", Settings.ACTION_APPLICATION_SETTINGS),
        SettingsPage("default apps", "home launcher browser sms phone", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        SettingsPage("storage", "space files memory", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        SettingsPage("location", "gps", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        SettingsPage("security", "lock screen fingerprint face password pin", Settings.ACTION_SECURITY_SETTINGS),
        SettingsPage("privacy", "permissions", Settings.ACTION_PRIVACY_SETTINGS),
        SettingsPage("accounts", "sync google email", Settings.ACTION_SYNC_SETTINGS),
        SettingsPage("accessibility", "talkback magnify captions", Settings.ACTION_ACCESSIBILITY_SETTINGS),
        SettingsPage("date & time", "clock time zone", Settings.ACTION_DATE_SETTINGS),
        SettingsPage("language", "locale region", Settings.ACTION_LOCALE_SETTINGS),
        SettingsPage("keyboard", "input typing", Settings.ACTION_INPUT_METHOD_SETTINGS),
        SettingsPage("printing", "printer", Settings.ACTION_PRINT_SETTINGS),
        SettingsPage("developer options", "usb debugging adb", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        SettingsPage("about phone", "android version model build", Settings.ACTION_DEVICE_INFO_SETTINGS),
        SettingsPage("wallpaper", "background", Intent.ACTION_SET_WALLPAPER),
        SettingsPage("all settings", "system", Settings.ACTION_SETTINGS),
    )

    /** Opens a settings page, falling back to the main settings screen if this phone lacks it. */
    fun openSettings(context: Context, page: SettingsPage) {
        val action = page.action ?: return
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: SecurityException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    data class Contact(val id: Long, val lookupKey: String, val name: String, val photo: ImageBitmap?)

    fun canReadContacts(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Contacts whose names match [query]. Call off the main thread. */
    fun contacts(context: Context, query: String, limit: Int = 6): List<Contact> {
        if (query.isBlank() || !canReadContacts(context)) return emptyList()
        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(query.trim()))
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
        )
        val found = mutableListOf<Contact>()
        runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                while (c.moveToNext() && found.size < limit * 3) {
                    val name = c.getString(2) ?: continue
                    val photo = c.getString(3)?.let { p ->
                        runCatching {
                            context.contentResolver.openInputStream(Uri.parse(p))?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                        }.getOrNull()
                    }
                    found += Contact(c.getLong(0), c.getString(1) ?: "", name, photo)
                }
            }
        }
        // The provider matches loosely; rank by our own score so the best names come first.
        return found.sortedByDescending { score(query, it.name) ?: 0 }.take(limit)
    }

    fun openContact(context: Context, contact: Contact) {
        val uri = ContactsContract.Contacts.getLookupUri(contact.id, contact.lookupKey)
            ?: ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id)
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** "example.com" or "https://…": something to open directly rather than search for. */
    fun asUrl(query: String): Uri? = urlText(query)?.let(Uri::parse)

    /** The address [query] stands for, if it looks like one. */
    fun urlText(query: String): String? {
        val q = query.trim()
        if (q.contains(' ') || q.length < 4) return null
        if (q.startsWith("http://") || q.startsWith("https://")) return q
        return if (Regex("^[\\w-]+(\\.[\\w-]+)*\\.[a-z]{2,}(/\\S*)?$", RegexOption.IGNORE_CASE).matches(q)) "https://$q" else null
    }

    /** Searches the web with the phone's own search app, or the browser if there isn't one. */
    fun searchWeb(context: Context, query: String) {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openUrl(context, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(query)))
        }
    }

    fun openUrl(context: Context, uri: Uri) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Looks for an app to install in the phone's app store. */
    fun searchStore(context: Context, query: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(query))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            openUrl(context, Uri.parse("https://play.google.com/store/search?c=apps&q=" + Uri.encode(query)))
        }
    }
}
