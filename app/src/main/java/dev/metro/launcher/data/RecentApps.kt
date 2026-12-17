package dev.metro.launcher.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Recently used apps, newest first. Android does not let a third-party launcher read the
 * real task list, so this is built from two sources the user can grant: the taskbar
 * accessibility service (which sees the app in front) and usage access (history).
 */
object RecentApps {
    private const val MAX = 24
    private lateinit var prefs: SharedPreferences

    private val _packages = MutableStateFlow<List<String>>(emptyList())
    val packages: StateFlow<List<String>> = _packages.asStateFlow()

    /** The app currently in front, as last seen by the accessibility service. */
    val foreground = MutableStateFlow<String?>(null)

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("metro_recents", Context.MODE_PRIVATE)
        _packages.value = prefs.getString("list", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    }

    fun noteForeground(pkg: String) {
        foreground.value = pkg
        save(listOf(pkg) + _packages.value.filter { it != pkg })
    }

    fun remove(pkg: String) = save(_packages.value.filter { it != pkg })

    fun clear() = save(emptyList())

    /** Merges usage history in behind anything the accessibility service already saw. */
    fun seedFromUsageStats(context: Context) {
        if (!Permissions.hasUsageAccess(context)) return
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 3L * 24 * 60 * 60 * 1000, now) ?: return
        val lastSeen = HashMap<String, Long>()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) lastSeen[event.packageName] = event.timeStamp
        }
        val fromUsage = lastSeen.entries.sortedByDescending { it.value }.map { it.key }
            .filter { it != context.packageName && AppCatalog.byPackage(it) != null }
        val current = _packages.value
        save(if (current.isEmpty()) fromUsage else current + fromUsage.filter { it !in current })
    }

    private fun save(list: List<String>) {
        val trimmed = list.take(MAX)
        _packages.value = trimmed
        if (::prefs.isInitialized) prefs.edit { putString("list", trimmed.joinToString("\n")) }
    }
}
