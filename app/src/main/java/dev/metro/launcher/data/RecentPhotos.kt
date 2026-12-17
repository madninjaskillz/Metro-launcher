package dev.metro.launcher.data

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap

/** Photos from the past week, for the photos app's live tile. */
object RecentPhotos {
    /** Newest first, at most [MAX]. Empty without photo permission. */
    val photos = MutableStateFlow<List<Uri>>(emptyList())

    /** Packages of gallery apps, whose tiles show the photos. */
    val galleryPackages = MutableStateFlow<Set<String>>(emptySet())

    /** The photo each tile is showing right now, by tile key, so a tap opens it. */
    val shown = ConcurrentHashMap<String, Uri>()

    private const val MAX = 60
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    // Common gallery apps that don't all declare the gallery category.
    private val knownGalleries = setOf(
        "com.google.android.apps.photos", "com.sec.android.gallery3d", "com.android.gallery3d",
        "com.miui.gallery", "com.oneplus.gallery", "com.coloros.gallery3d", "com.oppo.gallery3d",
        "com.vivo.gallery", "com.huawei.photos", "com.motorola.gallery", "com.simplemobiletools.gallery.pro",
        "org.fossify.gallery", "com.asus.gallery", "com.sonyericsson.album", "com.nothing.gallery",
    )

    /** Re-reads the gallery apps and the past week's photos. Call off the main thread. */
    fun refresh(context: Context) {
        val gallery = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
        galleryPackages.value = knownGalleries +
            context.packageManager.queryIntentActivities(gallery, 0).map { it.activityInfo.packageName }
        if (!Permissions.hasPhotos(context)) {
            photos.value = emptyList()
            return
        }
        val since = System.currentTimeMillis() - WEEK_MS
        val found = mutableListOf<Uri>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                // Screenshots aren't the kind of photo this tile is for.
                "(${MediaStore.Images.Media.DATE_TAKEN} >= ? OR ${MediaStore.Images.Media.DATE_ADDED} >= ?) AND " +
                    "(${MediaStore.Images.Media.RELATIVE_PATH} IS NULL OR ${MediaStore.Images.Media.RELATIVE_PATH} NOT LIKE ?)",
                arrayOf(since.toString(), (since / 1000).toString(), "%Screenshots%"),
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { c ->
                val id = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (c.moveToNext() && found.size < MAX) {
                    found += ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(id))
                }
            }
        }
        photos.value = found
    }

    /** Opens the photo [tileKey] is showing in that tile's gallery app. False when there's none. */
    fun open(context: Context, tileKey: String, packageName: String?): Boolean {
        val uri = shown[tileKey] ?: return false
        val view = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(Intent(view).setPackage(packageName))
            true
        } catch (_: ActivityNotFoundException) {
            // That app can't open a single photo; any viewer will do.
            runCatching { context.startActivity(view) }.isSuccess
        }
    }
}
