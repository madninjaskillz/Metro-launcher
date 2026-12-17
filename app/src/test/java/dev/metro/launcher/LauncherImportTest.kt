package dev.metro.launcher

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.metro.launcher.data.LauncherImport
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.LauncherSettings
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileSize
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class LauncherImportTest {
    private val apps = listOf(
        AppEntry("com.whatsapp/com.whatsapp.Main", "com.whatsapp", "WhatsApp"),
        AppEntry("com.android.chrome/com.google.android.apps.chrome.Main", "com.android.chrome", "Chrome"),
        AppEntry("com.spotify.music/com.spotify.music.MainActivity", "com.spotify.music", "Spotify"),
        AppEntry("org.example.notes/.Notes", "org.example.notes", "Notes"),
    )
    private val tmp: File = Files.createTempDirectory("imp").toFile()

    @Test
    fun readsJsonTilesWithSizesColoursAndOrder() {
        val json = """
            {"version": 3, "tiles": [
              {"packageName": "com.spotify.music", "size": "wide", "color": "#1DB954", "position": 2},
              {"packageName": "com.whatsapp", "tileSize": 0, "position": 0, "title": "Chats"},
              {"packageName": "com.not.installed", "size": "medium", "position": 1},
              {"packageName": "com.android.chrome", "width": 2, "height": 2, "position": 1}
            ], "drawer": [{"packageName": "org.example.notes"}]}
        """.trimIndent()
        val result = LauncherImport.parse(json.toByteArray(), apps, tmp)
        assertEquals(
            listOf(
                PinnedTile(apps[0].key, TileSize.Small, null, "Chats"),
                PinnedTile(apps[1].key, TileSize.Medium),
                PinnedTile(apps[2].key, TileSize.Wide, 0xFF1DB954L.toInt().toLong()),
            ),
            result.tiles,
        )
    }

    @Test
    fun readsSqliteDatabaseInsideZip() {
        val db = File(tmp, "launcher.db")
        SQLiteDatabase.openOrCreateDatabase(db, null).use {
            it.execSQL("CREATE TABLE tiles (_id INTEGER, intent TEXT, spanX INTEGER, spanY INTEGER, cellX INTEGER, cellY INTEGER)")
            it.execSQL("INSERT INTO tiles VALUES (1, '#Intent;component=org.example.notes/.Notes;end', 4, 2, 0, 1)")
            it.execSQL("INSERT INTO tiles VALUES (2, '#Intent;component=com.whatsapp/com.whatsapp.Main;end', 1, 1, 0, 0)")
        }
        val zipped = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("data/launcher.db"))
                z.write(db.readBytes())
                z.closeEntry()
            }
        }.toByteArray()
        val result = LauncherImport.parse(zipped, apps, tmp)
        assertEquals(listOf(apps[0].key to TileSize.Small, apps[3].key to TileSize.Wide), result.tiles.map { it.key to it.size })
    }

    @Test
    fun readsJsonDrawers() {
        val json = """
            {"tiles": [
              {"packageName": "com.whatsapp", "size": "medium", "position": 0},
              {"type": "folder", "title": "Media", "size": "wide", "position": 1, "items": [
                {"packageName": "com.spotify.music", "size": "small"},
                {"packageName": "com.android.chrome", "size": "small"}
              ]}
            ]}
        """.trimIndent()
        val tiles = LauncherImport.parse(json.toByteArray(), apps, tmp).tiles
        assertEquals(2, tiles.size)
        assertEquals(apps[0].key, tiles[0].key)
        val drawer = tiles[1]
        assertEquals("Media", drawer.label)
        assertEquals(TileSize.Wide, drawer.size)
        assertEquals(listOf(apps[2].key, apps[1].key), drawer.children!!.map { it.key })
    }

    @Test
    fun readsSqliteDrawersByParentId() {
        val db = File(tmp, "drawers.db")
        SQLiteDatabase.openOrCreateDatabase(db, null).use {
            it.execSQL("CREATE TABLE items (_id INTEGER, title TEXT, package TEXT, size TEXT, parent_id INTEGER, position INTEGER)")
            it.execSQL("INSERT INTO items VALUES (1, 'Notes', 'org.example.notes', 'medium', -1, 0)")
            it.execSQL("INSERT INTO items VALUES (2, 'Fun', NULL, 'medium', -1, 1)")
            it.execSQL("INSERT INTO items VALUES (3, 'Spotify', 'com.spotify.music', 'small', 2, 0)")
            it.execSQL("INSERT INTO items VALUES (4, 'WhatsApp', 'com.whatsapp', 'small', 2, 1)")
        }
        val tiles = LauncherImport.parse(db.readBytes(), apps, tmp).tiles
        assertEquals(2, tiles.size)
        assertEquals(apps[3].key, tiles[0].key)
        assertEquals("Fun", tiles[1].label)
        assertEquals(listOf(apps[2].key, apps[0].key), tiles[1].children!!.map { it.key })
    }

    @Test
    fun fallsBackToPackageNamesInText() {
        val result = LauncherImport.parse("pinned=com.android.chrome;com.whatsapp;com.unknown.app".toByteArray(), apps, tmp)
        assertEquals(listOf(apps[1].key, apps[0].key), result.tiles.map { it.key })
    }

    @Test
    fun settingsAndTilesRoundTrip() {
        val s = LauncherSettings(customAccent = 0xFF112233L, tileCornerDp = 8, hiddenApps = setOf("a/.B"), collapsedGroups = setOf('a', '#'))
        assertEquals(s, LauncherStore.decodeSettings(LauncherStore.encodeSettings(s).toString()))
        val tiles = listOf(
            PinnedTile("a/.B", TileSize.Wide, 0xFFFF0000L, "Hi"),
            PinnedTile("drawer:x", TileSize.Medium, label = "Box", children = listOf(PinnedTile("c/.D", TileSize.Small))),
        )
        assertEquals(tiles, LauncherStore.decodeTiles(LauncherStore.encodeTiles(tiles)))
    }
}
