package dev.metro.launcher.ui.search

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.metro.launcher.data.Search
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.AppGlyph
import dev.metro.launcher.ui.tiles.colorSquare
import dev.metro.launcher.ui.tiles.tileSquare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Pull down on the start screen to search everything at once: apps, people, settings pages and
 * the web. Enter opens the best match.
 */
@Composable
fun SearchScreen(
    apps: List<AppEntry>,
    onLaunchApp: (AppEntry) -> Unit,
    onOpenMetroSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    initialQuery: String = "",
    /** For screenshots: contacts to show without asking the phone. */
    previewContacts: List<Search.Contact>? = null,
    autoFocus: Boolean = true,
) {
    val palette = LocalMetro.current
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var contactsAllowed by remember { mutableStateOf(previewContacts != null || Search.canReadContacts(context)) }
    var contacts by remember { mutableStateOf(previewContacts.orEmpty()) }
    val askContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { contactsAllowed = it }

    val appHits = remember(query, apps) { Search.rank(query, apps, 8, { it.label }) }
    val settingHits = remember(query) { Search.rank(query, Search.settingsPages, 4, { it.label }, { it.keywords }, minScore = 400) }
    val url = remember(query) { Search.asUrl(query) }
    LaunchedEffect(query, contactsAllowed) {
        if (previewContacts != null) return@LaunchedEffect
        if (query.isBlank() || !contactsAllowed) {
            contacts = emptyList()
            return@LaunchedEffect
        }
        delay(120)
        contacts = withContext(Dispatchers.IO) { Search.contacts(context, query) }
    }

    fun done(action: () -> Unit) {
        action()
        onClose()
    }
    fun openBest() {
        val q = query.trim()
        if (q.isEmpty()) return
        when {
            appHits.isNotEmpty() -> done { onLaunchApp(appHits.first()) }
            contacts.isNotEmpty() -> done { Search.openContact(context, contacts.first()) }
            url != null -> done { Search.openUrl(context, url) }
            settingHits.isNotEmpty() -> done { openSetting(context, settingHits.first(), onOpenMetroSettings) }
            else -> done { Search.searchWeb(context, q) }
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) runCatching { focus.requestFocus() } }

    Column(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f))
            .padding(contentPadding)
            .imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = palette.accent, modifier = Modifier.size(26.dp))
            Spacer(Modifier.size(12.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("search", style = MetroType.header, color = Color.White.copy(alpha = 0.45f))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MetroType.header.copy(color = Color.White),
                    cursorBrush = SolidColor(palette.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { openBest() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Search" },
                )
            }
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable { if (query.isEmpty()) onClose() else query = "" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, if (query.isEmpty()) "Close search" else "Clear", tint = Color.White) }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(2.dp).background(palette.accent))

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (query.isBlank()) {
                item {
                    Text(
                        "Apps, people, settings and the web. Type to start; enter opens the top match.",
                        style = MetroType.body,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(16.dp),
                    )
                }
                return@LazyColumn
            }
            if (appHits.isNotEmpty()) {
                item { Section("apps") }
                items(appHits, key = { "a:" + it.key }) { app ->
                    ResultRow(app.label, onClick = { done { onLaunchApp(app) } }) {
                        Box(Modifier.size(44.dp).tileSquare(app), contentAlignment = Alignment.Center) { AppGlyph(app, 28.dp) }
                    }
                }
            }
            if (!contactsAllowed) {
                item { Section("people") }
                item {
                    ResultRow("allow contacts to search people", sub = "tap to give permission", onClick = {
                        askContacts.launch(Manifest.permission.READ_CONTACTS)
                    }) { GlyphSquare(Icons.Filled.Person, palette.accent) }
                }
            } else if (contacts.isNotEmpty()) {
                item { Section("people") }
                items(contacts, key = { "c:" + it.id }) { c ->
                    ResultRow(c.name, onClick = { done { Search.openContact(context, c) } }) {
                        val photo = c.photo
                        if (photo != null) {
                            Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(CircleShape))
                        } else {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(palette.accent), contentAlignment = Alignment.Center) {
                                Text(c.name.take(1).uppercase(), style = MetroType.item, color = Color.White)
                            }
                        }
                    }
                }
            }
            if (settingHits.isNotEmpty()) {
                item { Section("settings") }
                items(settingHits, key = { "s:" + it.label }) { page ->
                    ResultRow(page.label, onClick = { done { openSetting(context, page, onOpenMetroSettings) } }) {
                        GlyphSquare(Icons.Filled.Settings, Color(0xFF4D4D4D))
                    }
                }
            }
            item { Section("web") }
            if (url != null) {
                item {
                    ResultRow("open ${url.host ?: query.trim()}", onClick = { done { Search.openUrl(context, url) } }) {
                        GlyphSquare(Icons.AutoMirrored.Filled.ArrowForward, palette.accent)
                    }
                }
            }
            item {
                ResultRow("search the web for \u201c${query.trim()}\u201d", onClick = { done { Search.searchWeb(context, query.trim()) } }) {
                    GlyphSquare(Icons.Filled.Search, palette.accent)
                }
            }
            item {
                ResultRow("find \u201c${query.trim()}\u201d in the store", onClick = { done { Search.searchStore(context, query.trim()) } }) {
                    GlyphSquare(Icons.Filled.ShoppingCart, palette.accent)
                }
            }
        }
    }
}

private fun openSetting(context: android.content.Context, page: Search.SettingsPage, onOpenMetroSettings: () -> Unit) {
    if (page.action == null) onOpenMetroSettings() else Search.openSettings(context, page)
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MetroType.body,
        color = LocalMetro.current.accent,
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun GlyphSquare(icon: ImageVector, color: Color) {
    Box(Modifier.size(44.dp).colorSquare(color), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ResultRow(title: String, sub: String? = null, onClick: () -> Unit, leading: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = MetroType.item, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MetroType.caption, color = Color.White.copy(alpha = 0.6f))
        }
    }
}
