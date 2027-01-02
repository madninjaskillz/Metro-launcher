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
import org.json.JSONArray
import org.json.JSONObject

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
        _settings.value = prefs.getString("settings", null)?.let { runCatching { decodeSettings(it) }.getOrNull() }
            ?: legacySettings()
    }

    private fun legacySettings() = LauncherSettings(
        accentIndex = prefs.getInt("accent", 4),
        lightTheme = prefs.getBoolean("light", false),
        showWallpaper = prefs.getBoolean("wallpaper", false),
        taskbarEnabled = prefs.getBoolean("taskbarEnabled", true),
    )

    fun setTiles(tiles: List<PinnedTile>) {
        _tiles.value = tiles
        prefs.edit { putString("tiles", encodeTiles(tiles)) }
    }

    fun setTaskbar(packages: List<String>) {
        _taskbar.value = packages
        prefs.edit { putString("taskbar", packages.joinToString("\n")) }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit { putString("settings", encodeSettings(s).toString()) }
    }

    /** Everything Metro keeps, as one JSON document, for backups. */
    fun backup(): String = JSONObject().apply {
        put("format", "metro-backup")
        put("version", 1)
        put("tiles", tilesToJson(_tiles.value.orEmpty()))
        put("settings", encodeSettings(_settings.value))
        _taskbar.value?.let { put("taskbar", JSONArray(it)) }
    }.toString(2)

    /** Restores a [backup]. False (changing nothing) if [json] isn't a Metro backup. */
    fun restore(json: String): Boolean {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (o.optString("format") != "metro-backup") return false
        val tiles = o.optJSONArray("tiles")?.let { tilesFromJson(it) } ?: return false
        val settings = o.optJSONObject("settings")?.let { decodeSettings(it.toString()) } ?: _settings.value
        setTiles(tiles)
        o.optJSONArray("taskbar")?.let { arr -> setTaskbar((0 until arr.length()).map { arr.getString(it) }) }
        updateSettings { settings }
        return true
    }

    internal fun encodeTiles(tiles: List<PinnedTile>): String = tilesToJson(tiles).toString()

    private fun tilesToJson(tiles: List<PinnedTile>): JSONArray = JSONArray().apply {
        tiles.forEach { t ->
            put(JSONObject().apply {
                put("key", t.key)
                put("size", t.size.name)
                t.color?.let { put("color", it) }
                t.label?.let { put("label", it) }
                t.children?.let { put("children", tilesToJson(it)) }
            })
        }
    }

    private fun tilesFromJson(arr: JSONArray): List<PinnedTile> = (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val size = runCatching { TileSize.valueOf(o.getString("size")) }.getOrNull() ?: return@mapNotNull null
        PinnedTile(
            key = o.optString("key").ifBlank { return@mapNotNull null },
            size = size,
            color = if (o.has("color")) o.getLong("color") else null,
            label = if (o.has("label")) o.getString("label") else null,
            children = o.optJSONArray("children")?.let { tilesFromJson(it) },
        )
    }

    /** Reads the JSON format, and the plain "key|Size" lines the first version wrote. */
    internal fun decodeTiles(raw: String): List<PinnedTile> {
        if (raw.trimStart().startsWith("[")) return tilesFromJson(JSONArray(raw))
        return raw.split('\n').mapNotNull { line ->
            val i = line.lastIndexOf('|')
            if (i <= 0) return@mapNotNull null
            val size = runCatching { TileSize.valueOf(line.substring(i + 1)) }.getOrNull() ?: return@mapNotNull null
            PinnedTile(line.substring(0, i), size)
        }
    }

    internal fun encodeSettings(s: LauncherSettings) = JSONObject().apply {
        put("accentIndex", s.accentIndex)
        s.customAccent?.let { put("customAccent", it) }
        put("lightTheme", s.lightTheme)
        put("showWallpaper", s.showWallpaper)
        put("wallpaperDim", s.wallpaperDim.toDouble())
        put("phoneColumns", s.phoneColumns)
        put("bigScreenTileScale", s.bigScreenTileScale)
        put("tileGapDp", s.tileGapDp)
        put("tileCornerDp", s.tileCornerDp)
        put("tileOpacity", s.tileOpacity.toDouble())
        put("tileGlass", s.tileGlass)
        put("glassStyle", s.glassStyle)
        put("tileColorsFromIcons", s.tileColorsFromIcons)
        put("tileIconScale", s.tileIconScale.toDouble())
        put("appListDim", s.appListDim.toDouble())
        put("tiltGlow", s.tiltGlow)
        put("parallax", s.parallax)
        put("accentFromWallpaper", s.accentFromWallpaper)
        put("haptics", s.haptics)
        put("musicTile", s.musicTile)
        put("calendarTile", s.calendarTile)
        put("peopleTile", s.peopleTile)
        put("weatherTile", s.weatherTile)
        put("weatherUnits", s.weatherUnits)
        s.iconPack?.let { put("iconPack", it) }
        put("photoTile", s.photoTile)
        put("glassTint", s.glassTint.toDouble())
        put("glassFrost", s.glassFrost.toDouble())
        put("showTileLabels", s.showTileLabels)
        put("coloredIcons", s.coloredIcons)
        put("startMarginDp", s.startMarginDp)
        put("coverMirrorsInner", s.coverMirrorsInner)
        put("innerGridColumns", s.innerGridColumns)
        put("innerGridWidthDp", s.innerGridWidthDp)
        put("liveTiles", s.liveTiles)
        put("flipSpeed", s.flipSpeed)
        put("appListIcons", s.appListIcons)
        put("appListTextScale", s.appListTextScale.toDouble())
        put("appsPaneCollapsed", s.appsPaneCollapsed)
        put("collapsedGroups", s.collapsedGroups.joinToString(""))
        put("hiddenApps", JSONArray(s.hiddenApps.toList()))
        put("taskbarEnabled", s.taskbarEnabled)
        put("taskbarOnPhone", s.taskbarOnPhone)
        put("taskbarAutoHide", s.taskbarAutoHide)
        put("taskbarCollapsed", s.taskbarCollapsed)
        put("startMenuShowsList", s.startMenuShowsList)
        put("startMenuFullScreen", s.startMenuFullScreen)
        put("taskbarHomeButton", s.taskbarHomeButton)
        put("swipeUpSwitcher", s.swipeUpSwitcher)
        put("switcherGesture", s.switcherGesture)
        put("reserveTaskbarSpace", s.reserveTaskbarSpace)
        put("hideInFullScreen", s.hideInFullScreen)
        put("onboarded", s.onboarded)
        put("fluentIcons", s.fluentIcons)
        put("widgetOwnBackground", s.widgetOwnBackground)
        put("launchAnimation", s.launchAnimation)
        put("taskbarGlass", s.taskbarGlass)
        put("taskbarBlurDp", s.taskbarBlurDp)
        put("taskbarOpacity", s.taskbarOpacity.toDouble())
        put("taskbarIconDp", s.taskbarIconDp)
        put("taskbarShowRecents", s.taskbarShowRecents)
        put("taskbarRecentCount", s.taskbarRecentCount)
        put("taskbarCentered", s.taskbarCentered)
    }

    internal fun decodeSettings(raw: String): LauncherSettings {
        val o = JSONObject(raw)
        val d = LauncherSettings()
        fun f(name: String, def: Float) = o.optDouble(name, def.toDouble()).toFloat()
        val hidden = o.optJSONArray("hiddenApps")
        return LauncherSettings(
            accentIndex = o.optInt("accentIndex", d.accentIndex),
            customAccent = if (o.has("customAccent")) o.getLong("customAccent") else null,
            lightTheme = o.optBoolean("lightTheme", d.lightTheme),
            showWallpaper = o.optBoolean("showWallpaper", d.showWallpaper),
            wallpaperDim = f("wallpaperDim", d.wallpaperDim),
            phoneColumns = o.optInt("phoneColumns", d.phoneColumns),
            bigScreenTileScale = o.optInt("bigScreenTileScale", d.bigScreenTileScale),
            tileGapDp = o.optInt("tileGapDp", d.tileGapDp),
            tileCornerDp = o.optInt("tileCornerDp", d.tileCornerDp),
            tileOpacity = f("tileOpacity", d.tileOpacity),
            tileGlass = o.optBoolean("tileGlass", d.tileGlass),
            glassStyle = o.optInt("glassStyle", d.glassStyle),
            tileColorsFromIcons = o.optBoolean("tileColorsFromIcons", d.tileColorsFromIcons),
            tileIconScale = f("tileIconScale", d.tileIconScale),
            appListDim = f("appListDim", d.appListDim),
            tiltGlow = o.optBoolean("tiltGlow", d.tiltGlow),
            parallax = o.optBoolean("parallax", d.parallax),
            accentFromWallpaper = o.optBoolean("accentFromWallpaper", d.accentFromWallpaper),
            haptics = o.optBoolean("haptics", d.haptics),
            musicTile = o.optBoolean("musicTile", d.musicTile),
            calendarTile = o.optBoolean("calendarTile", d.calendarTile),
            peopleTile = o.optBoolean("peopleTile", d.peopleTile),
            weatherTile = o.optBoolean("weatherTile", d.weatherTile),
            weatherUnits = o.optInt("weatherUnits", d.weatherUnits),
            iconPack = o.optString("iconPack", "").ifBlank { null },
            photoTile = o.optBoolean("photoTile", d.photoTile),
            glassTint = f("glassTint", d.glassTint),
            glassFrost = f("glassFrost", d.glassFrost),
            showTileLabels = o.optBoolean("showTileLabels", d.showTileLabels),
            coloredIcons = o.optBoolean("coloredIcons", d.coloredIcons),
            startMarginDp = o.optInt("startMarginDp", d.startMarginDp),
            coverMirrorsInner = o.optBoolean("coverMirrorsInner", d.coverMirrorsInner),
            innerGridColumns = o.optInt("innerGridColumns", d.innerGridColumns),
            innerGridWidthDp = o.optInt("innerGridWidthDp", d.innerGridWidthDp),
            liveTiles = o.optBoolean("liveTiles", d.liveTiles),
            flipSpeed = o.optInt("flipSpeed", d.flipSpeed),
            appListIcons = o.optBoolean("appListIcons", d.appListIcons),
            appListTextScale = f("appListTextScale", d.appListTextScale),
            appsPaneCollapsed = o.optBoolean("appsPaneCollapsed", d.appsPaneCollapsed),
            collapsedGroups = o.optString("collapsedGroups", "").toSet(),
            hiddenApps = if (hidden == null) emptySet() else (0 until hidden.length()).map { hidden.getString(it) }.toSet(),
            taskbarEnabled = o.optBoolean("taskbarEnabled", d.taskbarEnabled),
            taskbarOnPhone = o.optBoolean("taskbarOnPhone", d.taskbarOnPhone),
            taskbarAutoHide = o.optBoolean("taskbarAutoHide", d.taskbarAutoHide),
            taskbarCollapsed = o.optBoolean("taskbarCollapsed", d.taskbarCollapsed),
            startMenuShowsList = o.optBoolean("startMenuShowsList", d.startMenuShowsList),
            startMenuFullScreen = o.optBoolean("startMenuFullScreen", d.startMenuFullScreen),
            taskbarHomeButton = o.optBoolean("taskbarHomeButton", d.taskbarHomeButton),
            swipeUpSwitcher = o.optBoolean("swipeUpSwitcher", d.swipeUpSwitcher),
            // Older settings had only the bottom swipe; switched off there means off here too.
            reserveTaskbarSpace = o.optBoolean("reserveTaskbarSpace", d.reserveTaskbarSpace),
            hideInFullScreen = o.optBoolean("hideInFullScreen", d.hideInFullScreen),
            switcherGesture = o.optInt("switcherGesture", if (o.optBoolean("swipeUpSwitcher", true)) d.switcherGesture else 0),
            onboarded = o.optBoolean("onboarded", d.onboarded),
            fluentIcons = o.optBoolean("fluentIcons", d.fluentIcons),
            widgetOwnBackground = o.optBoolean("widgetOwnBackground", d.widgetOwnBackground),
            launchAnimation = o.optInt("launchAnimation", d.launchAnimation),
            taskbarGlass = o.optBoolean("taskbarGlass", d.taskbarGlass),
            taskbarBlurDp = o.optInt("taskbarBlurDp", d.taskbarBlurDp),
            taskbarOpacity = f("taskbarOpacity", d.taskbarOpacity),
            taskbarIconDp = o.optInt("taskbarIconDp", d.taskbarIconDp),
            taskbarShowRecents = o.optBoolean("taskbarShowRecents", d.taskbarShowRecents),
            taskbarRecentCount = o.optInt("taskbarRecentCount", d.taskbarRecentCount),
            taskbarCentered = o.optBoolean("taskbarCentered", d.taskbarCentered),
        )
    }
}
