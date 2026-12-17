package dev.metro.launcher.ui.widgets

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.metro.launcher.data.Widgets
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One widget on offer: what it's called, which app it's from, a picture, and its tile size. */
data class WidgetChoice(
    val info: AppWidgetProviderInfo?,
    val appLabel: String,
    val label: String,
    val preview: ImageBitmap?,
    val cells: Pair<Int, Int>,
)

/** Lists the phone's widgets, grouped by app, to put one on start. */
@Composable
fun WidgetPicker(
    packageName: String?,
    columns: Int,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    /** For screenshots: choices to show instead of the phone's. */
    preview: List<WidgetChoice>? = null,
) {
    val context = LocalContext.current
    val palette = LocalMetro.current
    androidx.activity.compose.BackHandler(onBack = onClose)
    var choices by remember { mutableStateOf(preview) }
    LaunchedEffect(packageName) {
        if (preview != null) return@LaunchedEffect
        choices = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val density = context.resources.displayMetrics
            Widgets.providers(context, packageName).map { info ->
                val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() }
                    .getOrDefault(info.provider.packageName)
                val picture = runCatching {
                    (info.loadPreviewImage(context, density.densityDpi) ?: info.loadIcon(context, density.densityDpi))
                        ?.let { d ->
                            val w = d.intrinsicWidth.takeIf { it > 0 } ?: 200
                            val h = d.intrinsicHeight.takeIf { it > 0 } ?: 200
                            val f = minOf(1f, 360f / maxOf(w, h))
                            d.toBitmap((w * f).toInt().coerceAtLeast(1), (h * f).toInt().coerceAtLeast(1)).asImageBitmap()
                        }
                }.getOrNull()
                WidgetChoice(info, app, info.loadLabel(pm) ?: app, picture, Widgets.cells(info, density.density, columns))
            }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, WidgetChoice::appLabel).thenBy { it.label })
        }
    }
    Column(modifier.fillMaxSize().background(palette.background).padding(contentPadding)) {
        Text("WIDGETS", style = MetroType.body, color = palette.foreground, modifier = Modifier.padding(start = 16.dp, top = 16.dp))
        Text(
            "add a widget",
            style = MetroType.pivot.copy(fontSize = MetroType.pivot.fontSize * 0.8f),
            color = palette.foreground,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
        )
        val list = choices
        when {
            list == null -> Text("loading…", style = MetroType.body, color = palette.subtle, modifier = Modifier.padding(16.dp))
            list.isEmpty() -> Text(
                if (packageName != null) "This app has no widgets." else "No widgets found.",
                style = MetroType.body, color = palette.subtle, modifier = Modifier.padding(16.dp),
            )
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                list.groupBy { it.appLabel }.forEach { (app, group) ->
                    item(key = "h:$app") {
                        Text(
                            app.lowercase(),
                            style = MetroType.item,
                            color = palette.accent,
                            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(group, key = { "w:" + (it.info?.provider?.flattenToString() ?: (app + it.label)) }) { choice ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = choice.info != null) { choice.info?.let(onPick) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(96.dp).background(palette.chrome), contentAlignment = Alignment.Center) {
                                choice.preview?.let {
                                    Image(it, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                                }
                            }
                            Spacer(Modifier.size(14.dp))
                            Column(Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text(choice.label, style = MetroType.item, color = palette.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${choice.cells.first} × ${choice.cells.second} tile",
                                    style = MetroType.caption, color = palette.subtle,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
