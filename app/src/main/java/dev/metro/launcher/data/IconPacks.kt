package dev.metro.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Installed icon packs, in the format most launchers share: the pack declares one of a few
 * well-known actions and maps apps to its drawables in an appfilter.xml. Metro ships no icons of
 * its own; this lets you use a pack you've installed, such as a Metro-style one.
 */
object IconPacks {
    data class Pack(val packageName: String, val label: String)

    /** Packs installed on this phone, for settings. */
    val installed = MutableStateFlow<List<Pack>>(emptyList())

    private val actions = listOf(
        "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.anddoes.launcher.THEME", "com.teslacoilsw.launcher.THEME",
    )

    fun refreshInstalled(context: Context) {
        val pm = context.packageManager
        installed.value = actions.flatMap { pm.queryIntentActivities(Intent(it), 0) }
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .map { Pack(it.packageName, pm.getApplicationLabel(it).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    /** A loaded pack: its icons by full component name, and by package as a fallback. */
    class Loaded(private val res: Resources, private val pkg: String, private val map: Map<String, String>) {
        private val byPackage = map.entries.associate { (k, v) -> k.substringBefore('/') to v }

        fun icon(component: ComponentName, sizePx: Int): Bitmap? {
            val name = map["${component.packageName}/${component.className}"] ?: byPackage[component.packageName] ?: return null
            val id = res.getIdentifier(name, "drawable", pkg).takeIf { it != 0 }
                ?: res.getIdentifier(name, "mipmap", pkg).takeIf { it != 0 } ?: return null
            return runCatching { res.getDrawable(id, null).toBitmap(sizePx, sizePx) }.getOrNull()
        }
    }

    fun load(context: Context, packageName: String): Loaded? = runCatching {
        val res = context.packageManager.getResourcesForApplication(packageName)
        val parser: XmlPullParser = res.getIdentifier("appfilter", "xml", packageName).takeIf { it != 0 }
            ?.let { res.getXml(it) }
            ?: XmlPullParserFactory.newInstance().newPullParser().apply {
                setInput(res.assets.open("appfilter.xml"), "UTF-8")
            }
        val map = HashMap<String, String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val comp = parser.getAttributeValue(null, "component") ?: continue
            val drawable = parser.getAttributeValue(null, "drawable") ?: continue
            // "ComponentInfo{pkg/cls}", where cls may be short (".Main").
            val inner = comp.substringAfter('{', "").substringBefore('}')
            val pkg = inner.substringBefore('/', "")
            var cls = inner.substringAfter('/', "")
            if (pkg.isEmpty() || cls.isEmpty()) continue
            if (cls.startsWith(".")) cls = pkg + cls
            map.putIfAbsent("$pkg/$cls", drawable)
        }
        Loaded(res, packageName, map)
    }.getOrNull()
}
