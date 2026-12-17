package dev.metro.launcher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dev.metro.launcher.model.LauncherSettings
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Pinned tiles, taskbar pins and settings, persisted in SharedPreferences and shared by the launcher and its services. */
object LauncherStore {
    private lateinit var prefs: SharedPreferences

    private val _tiles = MutableStateFlow<List<PinnedTile>?>(null)
    /** Null until the user has a start screen; the launcher then fills in defaults. */
    val tiles: StateFlow<List<PinnedTile>?> = _tiles.asStateFlow()

    private val _taskbar = MutableStateFlow<List<String>?>(null)
    /** Packages pinned to the taskbar. Null means "use the first few tiles". */
    val taskbar: StateFlow<List<String>?> = _taskbar.asStateFlow()

    private val _settings = MutableStateFlow(LauncherSettings())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("metro", Context.MODE_PRIVATE)
        _tiles.value = prefs.getString("tiles", null)?.let(::decodeTiles)
        _taskbar.value = prefs.getString("taskbar", null)?.split('\n')?.filter { it.isNotBlank() }
        _settings.value = LauncherSettings(
            accentIndex = prefs.getInt("accent", 4),
            lightTheme = prefs.getBoolean("light", false),
            showWallpaper = prefs.getBoolean("wallpaper", false),
            denseTiles = prefs.getBoolean("dense", true),
            taskbarEnabled = prefs.getBoolean("taskbarEnabled", true),
        )
    }

    fun setTiles(tiles: List<PinnedTile>) {
        _tiles.value = tiles
        prefs.edit { putString("tiles", tiles.joinToString("\n") { "${it.key}|${it.size.name}" }) }
    }

    fun setTaskbar(packages: List<String>) {
        _taskbar.value = packages
        prefs.edit { putString("taskbar", packages.joinToString("\n")) }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit {
            putInt("accent", s.accentIndex)
            putBoolean("light", s.lightTheme)
            putBoolean("wallpaper", s.showWallpaper)
            putBoolean("dense", s.denseTiles)
            putBoolean("taskbarEnabled", s.taskbarEnabled)
        }
    }

    internal fun decodeTiles(raw: String): List<PinnedTile> = raw.split('\n').mapNotNull { line ->
        val i = line.lastIndexOf('|')
        if (i <= 0) return@mapNotNull null
        val size = runCatching { TileSize.valueOf(line.substring(i + 1)) }.getOrNull() ?: return@mapNotNull null
        PinnedTile(line.substring(0, i), size)
    }
}
