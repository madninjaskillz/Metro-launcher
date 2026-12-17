package dev.metro.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileSize

/** Builds a first-run start screen from the phone's default apps, then fills up with small tiles. */
object DefaultTiles {
    fun build(context: Context, apps: List<AppEntry>): List<PinnedTile> {
        val pm = context.packageManager
        fun pkgFor(intent: Intent): String? =
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.takeIf { it != "android" }
        fun category(cat: String) = Intent(Intent.ACTION_MAIN).addCategory(cat)

        val wanted = listOf(
            Intent(Intent.ACTION_DIAL) to TileSize.Medium,
            category(Intent.CATEGORY_APP_MESSAGING) to TileSize.Medium,
            category(Intent.CATEGORY_APP_EMAIL) to TileSize.Wide,
            category(Intent.CATEGORY_APP_CALENDAR) to TileSize.Wide,
            category(Intent.CATEGORY_APP_BROWSER) to TileSize.Medium,
            Intent(MediaStore.ACTION_IMAGE_CAPTURE) to TileSize.Small,
            category(Intent.CATEGORY_APP_MUSIC) to TileSize.Small,
            category(Intent.CATEGORY_APP_MAPS) to TileSize.Small,
            category(Intent.CATEGORY_APP_GALLERY) to TileSize.Wide,
        )
        val result = mutableListOf<PinnedTile>()
        for ((intent, size) in wanted) {
            val pkg = pkgFor(intent) ?: continue
            val app = apps.firstOrNull { it.packageName == pkg } ?: continue
            if (result.none { it.key == app.key }) result += PinnedTile(app.key, size)
        }
        for (app in apps) {
            if (result.size >= 14) break
            if (result.none { it.key == app.key }) result += PinnedTile(app.key, TileSize.Small)
        }
        return result
    }
}
