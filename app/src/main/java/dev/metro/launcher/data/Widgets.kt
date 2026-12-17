package dev.metro.launcher.data

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.ceil

/** Android widgets shown inside tiles. Each widget tile's key is "widget:<id>". */
object Widgets {
    private const val HOST_ID = 0x4D45 // "ME"
    const val PREFIX = "widget:"

    @Volatile private var host: AppWidgetHost? = null

    /** Packages that offer widgets, so the app list can offer "add widget" for them. */
    val providerPackages = MutableStateFlow<Set<String>>(emptySet())

    fun host(context: Context): AppWidgetHost =
        host ?: synchronized(this) { host ?: AppWidgetHost(context.applicationContext, HOST_ID).also { host = it } }

    fun manager(context: Context): AppWidgetManager = AppWidgetManager.getInstance(context)

    fun idOf(key: String): Int? = if (key.startsWith(PREFIX)) key.removePrefix(PREFIX).toIntOrNull() else null
    fun keyOf(id: Int) = PREFIX + id

    fun providers(context: Context, packageName: String? = null): List<AppWidgetProviderInfo> =
        runCatching { manager(context).installedProviders }.getOrDefault(emptyList())
            .filter { packageName == null || it.provider.packageName == packageName }
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }

    fun refresh(context: Context) {
        providerPackages.value = providers(context).map { it.provider.packageName }.toSet()
    }

    fun info(context: Context, id: Int): AppWidgetProviderInfo? = runCatching { manager(context).getAppWidgetInfo(id) }.getOrNull()

    fun delete(context: Context, id: Int) {
        runCatching { host(context).deleteAppWidgetId(id) }
    }

    /** True when the widget can skip its setup screen (it has sensible defaults). */
    fun configureOptional(info: AppWidgetProviderInfo): Boolean =
        Build.VERSION.SDK_INT >= 28 && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0

    /** The tile size, in grid cells, that fits the widget's own minimum (or suggested) size. */
    fun cells(info: AppWidgetProviderInfo, density: Float, columns: Int): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0 && info.targetCellHeight > 0) {
            return cellsFrom(info.targetCellWidth, info.targetCellHeight, columns)
        }
        val wDp = info.minWidth / density
        val hDp = info.minHeight / density
        return cellsFromDp(wDp, hDp, columns)
    }

    /** A stock launcher's cell is about one and a half of Metro's small grid steps. */
    internal fun cellsFrom(w: Int, h: Int, columns: Int): Pair<Int, Int> =
        ceil(w * 1.5).toInt().coerceIn(2, columns) to ceil(h * 1.5).toInt().coerceIn(1, 8)

    /** Sizes in dp, against a Metro grid step of about 65dp (a 6-column phone). */
    internal fun cellsFromDp(wDp: Float, hDp: Float, columns: Int): Pair<Int, Int> =
        ceil(wDp / 65f).toInt().coerceIn(2, columns) to ceil(hDp / 65f).toInt().coerceIn(1, 8)
}
