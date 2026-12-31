package dev.metro.launcher

import android.app.Application
import android.net.Uri
import dev.metro.launcher.data.LauncherImport
import dev.metro.launcher.data.buildTileModels
import dev.metro.launcher.ui.ImportPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.AppLauncher
import dev.metro.launcher.data.DefaultTiles
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.LiveTileHub
import dev.metro.launcher.data.RecentPhotos
import dev.metro.launcher.data.Permissions
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.LauncherSettings
import dev.metro.launcher.model.PermissionState
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.model.TileSize
import dev.metro.launcher.ui.LauncherUi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Launcher state. It lives in a ViewModel, outside the UI, so rotating or unfolding the
 * phone swaps the layout without losing edit mode, search text or settings.
 */
class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val editingKey = MutableStateFlow<String?>(null)
    private val query = MutableStateFlow("")
    private val showSettings = MutableStateFlow(false)
    private val permissions = MutableStateFlow(PermissionState())

    /** Fired when the home button is pressed while the launcher is already open. */
    val homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val tiles: StateFlow<List<TileModel>> = combine(
        LauncherStore.tiles, AppCatalog.apps, AppCatalog.loaded, LiveTileHub.data,
    ) { pins, apps, loaded, live ->
        if (pins == null) {
            if (loaded) LauncherStore.setTiles(DefaultTiles.build(getApplication(), apps))
            return@combine emptyList()
        }
        buildTileModels(pins, apps, loaded, live)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val customisingKey = MutableStateFlow<String?>(null)
    private val openDrawerKey = MutableStateFlow<String?>(null)
    private val appsSlideOpen = MutableStateFlow(false)
    private val importPreview = MutableStateFlow<ImportPreview?>(null)

    private data class Chrome(val editing: String?, val query: String, val settingsOpen: Boolean, val perms: PermissionState, val slide: Boolean)
    private data class Dialogs(val customising: String?, val import: ImportPreview?, val drawer: String?)

    private val chrome = combine(editingKey, query, showSettings, permissions, appsSlideOpen) { e, q, s, p, sl -> Chrome(e, q, s, p, sl) }
    private val dialogs = combine(customisingKey, importPreview, openDrawerKey) { c, i, d -> Dialogs(c, i, d) }

    val ui: StateFlow<LauncherUi> = combine(tiles, AppCatalog.apps, chrome, LauncherStore.settings, dialogs) { t, a, c, s, d ->
        LauncherUi(
            tiles = t,
            apps = a.filter { it.packageName !in s.hiddenApps && it.key !in s.hiddenApps },
            editingKey = c.editing,
            query = c.query,
            showSettings = c.settingsOpen,
            settings = s,
            permissions = c.perms,
            customisingKey = d.customising,
            importPreview = d.import,
            hiddenApps = a.filter { it.key in s.hiddenApps },
            openDrawerKey = d.drawer,
            appsSlideOpen = c.slide,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherUi())

    fun refreshPermissions() {
        permissions.value = Permissions.state(getApplication())
    }

    fun slideApps(open: Boolean) { appsSlideOpen.value = open }

    /** Generation counter for the tiles' entrance animation; bumped when home comes to the front. */
    val entrance = MutableStateFlow(0)
    fun playEntrance() {
        AppLauncher.exit.value = null
        entrance.value++
    }

    fun onHome() {
        appsSlideOpen.value = false
        editingKey.value = null
        openDrawerKey.value = null
        showSettings.value = false
        query.value = ""
        viewModelScope.launch { homePressed.emit(Unit) }
    }

    /** Tapping a tile's name: always the app itself, even when the tile shows a notification or photo. */
    fun openTileApp(tile: TileModel) {
        if (tile.isDrawer || tile.widgetId != null) return openTile(tile)
        openDrawerKey.value = null
        leaveThen(tile.key) { AppLauncher.launchKey(getApplication(), tile.key) }
    }

    fun openTile(tile: TileModel) {
        if (tile.isDrawer) {
            openDrawerKey.value = if (openDrawerKey.value == tile.key) null else tile.key
        } else {
            openDrawerKey.value = null
            if (tile.widgetId != null) return
            leaveThen(tile.key) {
                // A tile showing a notification opens that notification, like tapping it in the shade.
                if (!LiveTileHub.open(getApplication(), tile.key) &&
                    !RecentPhotos.open(getApplication(), tile.key, tile.app?.packageName)
                ) AppLauncher.launchKey(getApplication(), tile.key)
            }
        }
    }

    fun openChild(tile: TileModel) = leaveThen(tile.key) {
        if (!LiveTileHub.open(getApplication(), tile.key)) AppLauncher.launchKey(getApplication(), tile.key)
    }

    /**
     * Opens something from a tile. With the turnstile animation the tiles swing away first, the
     * tapped one last, and the app opens as they go; the others open at once.
     */
    private fun leaveThen(key: String, open: () -> Unit) {
        AppLauncher.launchingKey = key
        if (LauncherStore.settings.value.launchAnimation != 0) return open()
        val token = key to ((AppLauncher.exit.value?.second ?: 0) + 1)
        AppLauncher.exit.value = token
        viewModelScope.launch {
            kotlinx.coroutines.delay(210)
            AppLauncher.launchingKey = key
            open()
            // If nothing opened (or home stayed in front), bring the tiles back.
            kotlinx.coroutines.delay(900)
            if (AppLauncher.exit.value == token) AppLauncher.exit.value = null
        }
    }

    /** Puts a start tile into a drawer, making a new drawer in its place when [drawerKey] is null. */
    fun addToDrawer(tileKey: String, drawerKey: String?) {
        val list = pins().toMutableList()
        val index = list.indexOfFirst { it.key == tileKey }
        if (index < 0 || list[index].isDrawer) return
        val tile = list[index]
        if (drawerKey == null) {
            list[index] = PinnedTile(PinnedTile.newDrawerKey(), TileSize.Medium, children = listOf(tile))
        } else {
            val d = list.indexOfFirst { it.key == drawerKey }
            if (d < 0) return
            list[d] = list[d].copy(children = list[d].children.orEmpty() + tile)
            list.removeAt(index)
        }
        LauncherStore.setTiles(list)
        customisingKey.value = null
        editingKey.value = null
    }

    /**
     * Dropping [dragged] onto [target] by drag: into it if it's a drawer, otherwise the two make a
     * new drawer where the target was.
     */
    fun groupTiles(dragged: String, target: String) {
        val list = pins().toMutableList()
        val d = list.indexOfFirst { it.key == dragged }
        val t = list.indexOfFirst { it.key == target }
        if (d < 0 || t < 0 || d == t || list[d].isDrawer) return
        val moving = list[d]
        val into = list[t]
        list[t] = if (into.isDrawer) into.copy(children = into.children.orEmpty() + moving)
        else PinnedTile(PinnedTile.newDrawerKey(), TileSize.Medium, children = listOf(into, moving))
        list.removeAt(d)
        LauncherStore.setTiles(list)
        editingKey.value = null
        openDrawerKey.value = null
    }

    /** Takes a tile out of a drawer and puts it back on start, just after the drawer. Empty drawers go away. */
    fun removeFromDrawer(drawerKey: String, childKey: String) {
        val list = pins().toMutableList()
        val d = list.indexOfFirst { it.key == drawerKey }
        if (d < 0) return
        val drawer = list[d]
        val child = drawer.children.orEmpty().firstOrNull { it.key == childKey } ?: return
        val rest = drawer.children.orEmpty() - child
        if (rest.isEmpty()) {
            list[d] = child
            customisingKey.value = null
        } else {
            list[d] = drawer.copy(children = rest)
            list.add(d + 1, child)
        }
        LauncherStore.setTiles(list)
    }

    /** Empties a drawer: its tiles go back on start where the drawer was. */
    fun ungroup(drawerKey: String) {
        val list = pins().toMutableList()
        val d = list.indexOfFirst { it.key == drawerKey }
        if (d < 0) return
        val kids = list[d].children.orEmpty()
        list.removeAt(d)
        list.addAll(d, kids)
        LauncherStore.setTiles(list)
        customisingKey.value = null
        editingKey.value = null
        if (openDrawerKey.value == drawerKey) openDrawerKey.value = null
    }
    fun launch(app: AppEntry) {
        AppLauncher.launchingKey = app.key
        AppLauncher.launchKey(getApplication(), app.key)
    }
    fun launchSideBySide(app: AppEntry) = AppLauncher.launchKey(getApplication(), app.key, adjacent = true)

    fun startEdit(key: String) {
        editingKey.value = key
        openDrawerKey.value = null
    }
    fun exitEdit() { editingKey.value = null }

    private fun pins(): List<PinnedTile> = LauncherStore.tiles.value.orEmpty()

    fun moveTile(from: Int, to: Int) {
        val list = pins().toMutableList()
        if (from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
        LauncherStore.setTiles(list)
    }

    fun resizeTile(key: String) {
        LauncherStore.setTiles(pins().map { if (it.key == key) it.copy(size = it.size.next()) else it })
    }

    fun unpinTile(key: String) {
        // Unpinning a drawer keeps its tiles: they go back on start.
        if (pins().firstOrNull { it.key == key }?.isDrawer == true) return ungroup(key)
        LauncherStore.setTiles(pins().filterNot { it.key == key })
        dev.metro.launcher.data.Widgets.idOf(key)?.let { dev.metro.launcher.data.Widgets.delete(getApplication(), it) }
        editingKey.value = null
    }

    /** Puts a bound (and set up) widget on start, at the end. */
    fun pinWidget(id: Int, size: TileSize) {
        LauncherStore.setTiles(pins() + PinnedTile(dev.metro.launcher.data.Widgets.keyOf(id), size))
    }

    fun pin(app: AppEntry) {
        if (pins().any { it.key == app.key }) return
        LauncherStore.setTiles(pins() + PinnedTile(app.key, TileSize.Medium))
    }

    fun pinToTaskbar(app: AppEntry) {
        val current = LauncherStore.taskbar.value ?: defaultTaskbar()
        if (app.packageName !in current) LauncherStore.setTaskbar(current + app.packageName)
    }

    private fun defaultTaskbar(): List<String> = tiles.value.mapNotNull { it.app?.packageName }.distinct().take(5)

    fun customise(key: String?) { customisingKey.value = key }

    private fun updatePin(key: String, transform: (PinnedTile) -> PinnedTile) =
        LauncherStore.setTiles(pins().map { if (it.key == key) transform(it) else it })

    fun setTileColor(key: String, color: Long?) = updatePin(key) { it.copy(color = color) }
    fun setTileLabel(key: String, label: String?) = updatePin(key) { it.copy(label = label) }
    fun setTileSize(key: String, size: TileSize) = updatePin(key) { it.copy(size = size) }

    fun hide(app: AppEntry) = LauncherStore.updateSettings { it.copy(hiddenApps = it.hiddenApps + app.key) }
    fun unhide(key: String) = LauncherStore.updateSettings { it.copy(hiddenApps = it.hiddenApps - key) }

    fun toggleGroup(letter: Char) = LauncherStore.updateSettings {
        it.copy(collapsedGroups = if (letter in it.collapsedGroups) it.collapsedGroups - letter else it.collapsedGroups + letter)
    }
    fun setCollapsedGroups(groups: Set<Char>) = LauncherStore.updateSettings { it.copy(collapsedGroups = groups) }
    fun setAppsPaneCollapsed(collapsed: Boolean) = LauncherStore.updateSettings { it.copy(appsPaneCollapsed = collapsed) }

    /** Reads a backup file from another launcher and shows what was found before changing anything. */
    fun importFrom(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                    val result = LauncherImport.parse(bytes, AppCatalog.apps.value, app.cacheDir)
                    ImportPreview(result.tiles, result.detail, null)
                }.getOrElse { ImportPreview(emptyList(), "", it.message ?: "Couldn't read that file") }
            }
            importPreview.value = preview
        }
    }

    fun applyImport(replace: Boolean) {
        val found = importPreview.value?.tiles.orEmpty()
        LauncherStore.setTiles(if (replace) found else pins() + found.filter { f -> pins().none { it.key == f.key } })
        importPreview.value = null
        showSettings.value = false
    }

    fun dismissImport() { importPreview.value = null }

    fun setQuery(q: String) { query.value = q }
    fun openSettings() { showSettings.value = true }
    fun closeSettings() { showSettings.value = false }
    fun changeSettings(transform: (LauncherSettings) -> LauncherSettings) = LauncherStore.updateSettings(transform)
}
