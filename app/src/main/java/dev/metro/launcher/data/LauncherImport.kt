package dev.metro.launcher.data

import android.database.sqlite.SQLiteDatabase
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileSize
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Reads a start-screen layout out of another launcher's backup file, aimed at Launcher 10.
 *
 * Launcher 10 doesn't publish its backup format, so this reads it the forgiving way: it opens
 * zip archives, SQLite databases, JSON and XML, looks for records that name an installed app,
 * and picks up a size, colour, name and position from fields with telling names. Only apps
 * that are installed on this phone are imported.
 */
object LauncherImport {
    data class Result(val tiles: List<PinnedTile>, val detail: String)

    private data class Record(
        val pkg: String,
        val component: String?,
        val size: TileSize?,
        val color: Long?,
        val label: String?,
        val order: Long?,
        val seen: Int,
        /** Set for a drawer (folder of tiles). */
        val children: List<Record>? = null,
    )

    private val tokenRegex = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+(?:/[A-Za-z0-9_.$]+)?")

    fun parse(bytes: ByteArray, apps: List<AppEntry>, cacheDir: File): Result {
        val ctx = Ctx(apps)
        collect(bytes, ctx, cacheDir, depth = 0)
        return ctx.toResult()
    }

    private class Ctx(val apps: List<AppEntry>) {
        val packages = apps.map { it.packageName }.toHashSet()
        val keys = apps.map { it.key }.toHashSet()
        val records = ArrayList<Record>()
        val textHits = LinkedHashSet<String>()
        val formats = LinkedHashSet<String>()

        fun toResult(): Result {
            var chosen = records.toList()
            // If some records carry a tile size, the rest are probably the app drawer: keep only tiles.
            if (chosen.any { it.size != null && it.children == null }) chosen = chosen.filter { it.size != null || it.children != null }
            val tiles = toTiles(chosen, LinkedHashSet())
            val result = if (tiles.isEmpty()) {
                // Last resort: installed package names in the order they appear in the file.
                val seen = LinkedHashSet<String>()
                textHits.mapNotNull { pkg ->
                    val key = apps.firstOrNull { it.packageName == pkg }?.key ?: return@mapNotNull null
                    if (seen.add(key)) PinnedTile(key, TileSize.Medium) else null
                }
            } else tiles
            return Result(result, formats.joinToString(", ").ifEmpty { "unknown" })
        }

        private fun toTiles(list: List<Record>, used: MutableSet<String>): List<PinnedTile> {
            val ordered = if (list.any { it.order != null }) {
                list.sortedWith(compareBy<Record> { it.order ?: Long.MAX_VALUE }.thenBy { it.seen })
            } else list
            return ordered.mapNotNull { r ->
                if (r.children != null) {
                    val kids = toTiles(r.children, used)
                    if (kids.isEmpty()) return@mapNotNull null
                    return@mapNotNull PinnedTile(PinnedTile.newDrawerKey(), r.size ?: TileSize.Medium, r.color, r.label, kids)
                }
                val key = r.component?.takeIf { it in keys } ?: apps.firstOrNull { it.packageName == r.pkg }?.key ?: return@mapNotNull null
                if (!used.add(key)) return@mapNotNull null
                PinnedTile(key, r.size ?: TileSize.Medium, r.color, r.label?.takeIf { l -> apps.none { it.key == key && it.label == l } })
            }
        }
    }

    private fun collect(bytes: ByteArray, ctx: Ctx, cacheDir: File, depth: Int) {
        if (depth > 3 || bytes.isEmpty()) return
        when {
            bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> {
                ctx.formats += "zip"
                ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (!entry.isDirectory && entry.size < 32L * 1024 * 1024) collect(zip.readBytes(), ctx, cacheDir, depth + 1)
                    }
                }
            }
            String(bytes, 0, minOf(16, bytes.size), Charsets.ISO_8859_1).startsWith("SQLite format 3") -> {
                ctx.formats += "database"
                readSqlite(bytes, ctx, cacheDir)
            }
            else -> {
                val text = bytes.toString(Charsets.UTF_8)
                scanText(text, ctx)
                val trimmed = text.trimStart()
                when {
                    trimmed.startsWith("{") || trimmed.startsWith("[") -> {
                        ctx.formats += "json"
                        runCatching { walkJson(if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed), ctx) }
                    }
                    trimmed.startsWith("<") -> {
                        ctx.formats += "xml"
                        // Settings-style XML often holds JSON in its values; unescape and look for it.
                        val unescaped = text.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
                        Regex(">\\s*([\\[{].*?[\\]}])\\s*</", RegexOption.DOT_MATCHES_ALL).findAll(unescaped).forEach { m ->
                            runCatching { walkJson(parseJson(m.groupValues[1]), ctx) }
                        }
                    }
                }
            }
        }
    }

    private fun parseJson(s: String): Any = s.trim().let { if (it.startsWith("{")) JSONObject(it) else JSONArray(it) }

    private fun scanText(text: String, ctx: Ctx) {
        tokenRegex.findAll(text).forEach { m ->
            val pkg = m.value.substringBefore('/')
            if (pkg in ctx.packages) ctx.textHits += pkg
        }
    }

    private val folderArrayHints = listOf("children", "items", "apps", "tiles", "contents", "content", "folder", "drawer", "list", "entries")

    private fun walkJson(node: Any?, ctx: Ctx, inArray: Boolean = false) {
        when (node) {
            is JSONObject -> {
                val map = HashMap<String, Any?>()
                node.keys().forEach { k -> map[k] = node.opt(k) }
                if (addRecord(map, ctx)) return
                if (inArray && addFolder(map, ctx)) return
                map.values.forEach { walkJson(it, ctx) }
            }
            is JSONArray -> for (i in 0 until node.length()) walkJson(node.opt(i), ctx, inArray = true)
            is String -> {
                val t = node.trim()
                if ((t.startsWith("{") || t.startsWith("[")) && t.length > 2) runCatching { walkJson(parseJson(t), ctx, inArray) }
            }
        }
    }

    /**
     * A drawer looks like a tile (it sits in a list beside other tiles and has a name, size or
     * position, or says it is a folder) that holds its own list of tiles.
     */
    private fun addFolder(map: Map<String, Any?>, ctx: Ctx): Boolean {
        val lower = map.mapKeys { it.key.lowercase() }
        val typeSaysFolder = lower.entries.any { (k, v) ->
            (k == "type" || k == "itemtype" || k == "kind") && v is String && v.lowercase() in setOf("folder", "drawer", "group") ||
                (k == "isfolder" || k == "isdrawer" || k == "isgroup") && (v == true || v == 1 || v == 1L || v == "true")
        }
        val looksLikeTile = typeSaysFolder || labelOf(lower) != null || sizeOf(lower) != null || orderOf(lower) != null
        if (!looksLikeTile) return false
        val arrays = lower.entries.mapNotNull { (k, v) ->
            val arr = when (v) {
                is JSONArray -> v
                is String -> v.trim().takeIf { it.startsWith("[") }?.let { runCatching { JSONArray(it) }.getOrNull() }
                else -> null
            } ?: return@mapNotNull null
            k to arr
        }.sortedByDescending { (k, _) -> folderArrayHints.any { k.contains(it) } }
        for ((_, arr) in arrays) {
            val saved = ArrayList(ctx.records)
            ctx.records.clear()
            walkJson(arr, ctx)
            val kids = ArrayList(ctx.records)
            ctx.records.clear()
            ctx.records.addAll(saved)
            if (kids.isNotEmpty()) {
                ctx.records += Record("", null, sizeOf(lower), colorOf(lower), labelOf(lower), orderOf(lower), ctx.records.size, kids)
                return true
            }
        }
        return false
    }

    private fun readSqlite(bytes: ByteArray, ctx: Ctx, cacheDir: File) {
        val file = File.createTempFile("import", ".db", cacheDir)
        try {
            file.writeBytes(bytes)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                for (table in tables) {
                    if (table.startsWith("sqlite_") || table == "android_metadata") continue
                    runCatching {
                        val rows = ArrayList<Map<String, Any?>>()
                        db.rawQuery("SELECT * FROM \"${table.replace("\"", "")}\"", null).use { c ->
                            while (c.moveToNext()) {
                                val map = HashMap<String, Any?>()
                                for (i in 0 until c.columnCount) {
                                    map[c.getColumnName(i)] = when (c.getType(i)) {
                                        android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                        android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                                        android.database.Cursor.FIELD_TYPE_STRING -> c.getString(i)
                                        else -> null
                                    }
                                }
                                rows += map
                            }
                        }
                        readRows(rows, ctx)
                    }
                }
            }
        } finally {
            file.delete()
        }
    }

    private val parentColumns = listOf(
        "container", "parent", "parentid", "parent_id", "folderid", "folder_id", "folder",
        "drawerid", "drawer_id", "drawer", "groupid", "group_id", "group", "containerid", "container_id",
    )

    /**
     * Rows of one table. Launcher databases usually mark a tile inside a drawer with a column
     * pointing at the drawer's row id, so rows are grouped by that before becoming tiles.
     */
    private fun readRows(rows: List<Map<String, Any?>>, ctx: Ctx) {
        if (rows.isEmpty()) return
        val sample = rows.first().keys.associateBy { it.lowercase() }
        val idCol = listOf("_id", "id", "rowid", "itemid", "item_id").firstNotNullOfOrNull { sample[it] }
        val parentCol = parentColumns.firstNotNullOfOrNull { sample[it] }
        if (idCol == null || parentCol == null) {
            rows.forEach { row ->
                if (!addRecord(row, ctx)) row.values.forEach { v ->
                    if (v is String) {
                        scanText(v, ctx)
                        walkJson(v, ctx)
                    }
                }
            }
            return
        }
        val ids = rows.mapNotNull { num(it[idCol]) }.toSet()
        // Group each row's records under its parent id (null = straight on the start screen).
        val byParent = LinkedHashMap<Long?, MutableList<Record>>()
        val folderRows = HashMap<Long, Map<String, Any?>>()
        val saved = ArrayList(ctx.records)
        for (row in rows) {
            val parent = num(row[parentCol])?.takeIf { it in ids && it != num(row[idCol]) }
            ctx.records.clear()
            if (addRecord(row, ctx)) {
                byParent.getOrPut(parent) { mutableListOf() } += ctx.records
            } else {
                num(row[idCol])?.let { folderRows[it] = row }
                byParent.getOrPut(parent) { mutableListOf() }
            }
        }
        ctx.records.clear()
        ctx.records.addAll(saved)
        // Rows that other rows point at, and that aren't apps themselves, are drawers.
        val folders = folderRows.filterKeys { (byParent[it]?.isNotEmpty()) == true }
        val folderRecords = folders.map { (id, row) ->
            val lower = row.mapKeys { it.key.lowercase() }
            id to Record("", null, sizeOf(lower), colorOf(lower), labelOf(lower), orderOf(lower), 0, byParent[id].orEmpty())
        }.toMap()
        val topParents = byParent.keys.filter { it == null || it !in folderRecords }
        val top = topParents.flatMap { byParent[it].orEmpty() } + folderRecords.values
        top.forEachIndexed { i, r -> ctx.records += r.copy(seen = ctx.records.size + i) }
    }

    /** Turns one object or row into a tile if it names an installed app. */
    private fun addRecord(map: Map<String, Any?>, ctx: Ctx): Boolean {
        var pkg: String? = null
        var component: String? = null
        // Prefer fields whose name says they hold the app.
        val ordered = map.entries.sortedByDescending { (k, _) -> k.lowercase().let { it.contains("package") || it.contains("component") || it.contains("intent") || it == "pkg" || it == "app" } }
        for ((_, v) in ordered) {
            if (v !is String) continue
            if (v in ctx.packages) { pkg = v; break }
            val hit = tokenRegex.findAll(v).firstOrNull { it.value.substringBefore('/') in ctx.packages } ?: continue
            pkg = hit.value.substringBefore('/')
            if ('/' in hit.value) component = expandComponent(hit.value)
            break
        }
        if (pkg == null) return false
        // Values that are themselves JSON (nested objects) mean this is a container, not a tile.
        if (map.values.count { it is JSONObject || it is JSONArray } > 1) return false

        val lower = map.mapKeys { it.key.lowercase() }
        val record = Record(
            pkg = pkg,
            component = component,
            size = sizeOf(lower),
            color = colorOf(lower),
            label = labelOf(lower),
            order = orderOf(lower),
            seen = ctx.records.size,
        )
        ctx.records += record
        return true
    }

    private fun expandComponent(c: String): String {
        val pkg = c.substringBefore('/')
        val cls = c.substringAfter('/')
        return if (cls.startsWith(".")) "$pkg/$pkg$cls" else c
    }

    private fun num(v: Any?): Long? = when (v) {
        is Number -> v.toLong()
        is String -> v.trim().toLongOrNull()
        else -> null
    }

    private fun sizeOf(m: Map<String, Any?>): TileSize? {
        val named = m.entries.firstOrNull { (k, _) -> k == "size" || k.endsWith("size") || k == "tiletype" || k == "type" }?.value
        when (val v = named) {
            is String -> when (v.trim().lowercase()) {
                "small", "s", "mini", "tiny" -> return TileSize.Small
                "medium", "m", "normal", "default", "square" -> return TileSize.Medium
                "wide", "w" -> return TileSize.Wide
                "large", "l", "big", "xl", "extralarge" -> return TileSize.Large
                "tall", "t", "vertical", "portrait" -> return TileSize.Tall
                else -> {
                    v.trim().toIntOrNull()?.let { return sizeFromIndex(it) }
                    runCatching { TileSize.valueOf(v.trim()) }.getOrNull()?.let { return it }
                }
            }
            is Number -> return sizeFromIndex(v.toInt())
        }
        val w = num(m["spanx"] ?: m["width"] ?: m["colspan"] ?: m["w"] ?: m["cols"])
        val h = num(m["spany"] ?: m["height"] ?: m["rowspan"] ?: m["h"] ?: m["rows"])
        // Exact spans: keep the backup's own width and height.
        if (w != null && h != null && w in 1..TileSize.MAX && h in 1..TileSize.MAX) return TileSize.of(w.toInt(), h.toInt())
        return null
    }

    private fun sizeFromIndex(i: Int) = when (i) {
        0 -> TileSize.Small
        1 -> TileSize.Medium
        2 -> TileSize.Wide
        3 -> TileSize.Large
        else -> null
    }

    private fun colorOf(m: Map<String, Any?>): Long? {
        val v = m.entries.firstOrNull { (k, _) -> k.contains("color") || k.contains("colour") || k == "background" || k == "bg" }?.value
        return when (v) {
            is Number -> v.toLong().toInt().toLong().takeIf { it != 0L }
            is String -> {
                val hex = v.trim().removePrefix("#")
                when (hex.length) {
                    6 -> hex.toLongOrNull(16)?.let { (0xFF000000L or it).toInt().toLong() }
                    8 -> hex.toLongOrNull(16)?.toInt()?.toLong()
                    else -> v.trim().toLongOrNull()?.toInt()?.toLong()?.takeIf { it != 0L }
                }
            }
            else -> null
        }
    }

    private fun labelOf(m: Map<String, Any?>): String? {
        for (k in listOf("customtitle", "customlabel", "title", "label", "name", "tilename")) {
            val v = m[k] as? String ?: continue
            if (v.isNotBlank() && !tokenRegex.matches(v.trim())) return v.trim()
        }
        return null
    }

    private fun orderOf(m: Map<String, Any?>): Long? {
        for (k in listOf("position", "index", "order", "pos", "sortorder", "sort", "rank")) num(m[k])?.let { return it }
        val y = num(m["row"] ?: m["y"] ?: m["celly"] ?: m["top"])
        val x = num(m["column"] ?: m["col"] ?: m["x"] ?: m["cellx"] ?: m["left"])
        return if (y != null && x != null) y * 1000 + x else null
    }
}
