package dev.metro.launcher.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.AlarmClock
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import dev.metro.launcher.R

/**
 * Windows-style glyphs for the everyday apps (phone, messages, mail, camera and so on), from
 * Microsoft's open-source Fluent UI System Icons (MIT licence, see third_party/). Apps are matched
 * by what they do, using Android's app categories, then by well-known package names and labels.
 * Branded apps (chat, social, banking...) keep their own icons.
 */
object FluentIcons {
    /** Android's own "this is the X app" categories. */
    private val categories = listOf(
        Intent.CATEGORY_APP_BROWSER to R.drawable.fluent_globe,
        Intent.CATEGORY_APP_EMAIL to R.drawable.fluent_mail,
        Intent.CATEGORY_APP_MESSAGING to R.drawable.fluent_chat,
        Intent.CATEGORY_APP_CALENDAR to R.drawable.fluent_calendar_ltr,
        Intent.CATEGORY_APP_CONTACTS to R.drawable.fluent_people,
        Intent.CATEGORY_APP_GALLERY to R.drawable.fluent_image,
        Intent.CATEGORY_APP_MAPS to R.drawable.fluent_map,
        Intent.CATEGORY_APP_MUSIC to R.drawable.fluent_music_note_2,
        Intent.CATEGORY_APP_CALCULATOR to R.drawable.fluent_calculator,
        Intent.CATEGORY_APP_MARKET to R.drawable.fluent_shopping_bag,
        Intent.CATEGORY_APP_FILES to R.drawable.fluent_folder,
        Intent.CATEGORY_APP_FITNESS to R.drawable.fluent_heart_pulse,
        "android.intent.category.APP_WEATHER" to R.drawable.fluent_weather_partly_cloudy_day,
    )

    /** Well-known system apps, for phones whose apps don't declare a category. */
    private val packages = mapOf(
        "com.android.settings" to R.drawable.fluent_settings,
        "com.google.android.dialer" to R.drawable.fluent_call,
        "com.samsung.android.dialer" to R.drawable.fluent_call,
        "com.android.dialer" to R.drawable.fluent_call,
        "com.google.android.apps.messaging" to R.drawable.fluent_chat,
        "com.samsung.android.messaging" to R.drawable.fluent_chat,
        "com.google.android.gm" to R.drawable.fluent_mail,
        "com.samsung.android.email.provider" to R.drawable.fluent_mail,
        "com.google.android.GoogleCamera" to R.drawable.fluent_camera,
        "com.sec.android.app.camera" to R.drawable.fluent_camera,
        "com.google.android.apps.photos" to R.drawable.fluent_image,
        "com.sec.android.gallery3d" to R.drawable.fluent_image,
        "com.google.android.calendar" to R.drawable.fluent_calendar_ltr,
        "com.samsung.android.calendar" to R.drawable.fluent_calendar_ltr,
        "com.google.android.deskclock" to R.drawable.fluent_clock_alarm,
        "com.sec.android.app.clockpackage" to R.drawable.fluent_clock_alarm,
        "com.google.android.contacts" to R.drawable.fluent_people,
        "com.samsung.android.app.contacts" to R.drawable.fluent_people,
        "com.google.android.calculator" to R.drawable.fluent_calculator,
        "com.sec.android.app.popupcalculator" to R.drawable.fluent_calculator,
        "com.android.vending" to R.drawable.fluent_shopping_bag,
        "com.sec.android.app.samsungapps" to R.drawable.fluent_shopping_bag,
        "com.google.android.apps.maps" to R.drawable.fluent_map,
        "com.google.android.apps.youtube.music" to R.drawable.fluent_music_note_2,
        "com.google.android.youtube" to R.drawable.fluent_video,
        "com.google.android.apps.nbu.files" to R.drawable.fluent_folder,
        "com.sec.android.app.myfiles" to R.drawable.fluent_folder,
        "com.google.android.apps.docs" to R.drawable.fluent_cloud,
        "com.google.android.keep" to R.drawable.fluent_note,
        "com.samsung.android.app.notes" to R.drawable.fluent_note,
        "com.google.android.apps.walletnfcrel" to R.drawable.fluent_wallet,
        "com.samsung.android.spay" to R.drawable.fluent_wallet,
        "com.google.android.apps.recorder" to R.drawable.fluent_mic,
        "com.sec.android.app.voicenote" to R.drawable.fluent_mic,
        "com.google.android.apps.translate" to R.drawable.fluent_translate,
        "com.google.android.googlequicksearchbox" to R.drawable.fluent_search,
        "com.google.android.apps.magazines" to R.drawable.fluent_news,
        "com.google.android.apps.books" to R.drawable.fluent_book,
        "com.google.android.play.games" to R.drawable.fluent_games,
        "com.google.android.apps.podcasts" to R.drawable.fluent_headphones,
        "com.google.android.apps.fitness" to R.drawable.fluent_heart_pulse,
        "com.sec.android.app.shealth" to R.drawable.fluent_heart_pulse,
        "com.google.android.apps.chromecast.app" to R.drawable.fluent_home,
        "com.google.ar.lens" to R.drawable.fluent_scan_camera,
        "com.google.android.apps.weather" to R.drawable.fluent_weather_partly_cloudy_day,
        "com.sec.android.daemonapp" to R.drawable.fluent_weather_partly_cloudy_day,
        "com.android.chrome" to R.drawable.fluent_globe,
        "com.sec.android.app.sbrowser" to R.drawable.fluent_globe,
    )

    /** Last resort: plain names a system app might have. */
    private val labels = listOf(
        Regex("^(phone|dialer)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_call,
        Regex("^(messages|messaging|sms)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_chat,
        Regex("^camera$", RegexOption.IGNORE_CASE) to R.drawable.fluent_camera,
        Regex("^(gallery|photos)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_image,
        Regex("^(clock|alarm)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_clock_alarm,
        Regex("^settings$", RegexOption.IGNORE_CASE) to R.drawable.fluent_settings,
        Regex("^(files|my files|file manager)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_folder,
        Regex("^(notes|memo)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_note,
        Regex("^(recorder|voice recorder|sound recorder)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_mic,
        Regex("^weather$", RegexOption.IGNORE_CASE) to R.drawable.fluent_weather_partly_cloudy_day,
        Regex("^(calculator)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_calculator,
        Regex("^(contacts|people)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_people,
        Regex("^(calendar)$", RegexOption.IGNORE_CASE) to R.drawable.fluent_calendar_ltr,
    )

    /** Which glyph each package gets, from what the phone says its apps are for. */
    fun byPackage(context: Context): Map<String, Int> {
        val pm = context.packageManager
        val out = HashMap<String, Int>()
        fun resolve(intent: Intent, res: Int) {
            runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull()?.forEach {
                out.putIfAbsent(it.activityInfo.packageName, res)
            }
        }
        resolve(Intent(Intent.ACTION_DIAL), R.drawable.fluent_call)
        resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), R.drawable.fluent_camera)
        resolve(Intent(AlarmClock.ACTION_SHOW_ALARMS), R.drawable.fluent_clock_alarm)
        categories.forEach { (category, res) -> resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category), res) }
        // Named packages are more exact than categories (a browser can also claim to be a mail app).
        out.putAll(packages)
        return out
    }

    fun forApp(map: Map<String, Int>, packageName: String, label: String): Int? =
        map[packageName] ?: labels.firstOrNull { it.first.matches(label.trim()) }?.second

    /** The glyph drawn white, sized to sit like an app's own themed glyph. */
    fun render(context: Context, res: Int, size: Int): Bitmap? {
        val d = ContextCompat.getDrawable(context, res) ?: return null
        val bmp = createBitmap(size, size)
        val inset = (size * 0.2f).toInt()
        d.setBounds(inset, inset, size - inset, size - inset)
        d.draw(android.graphics.Canvas(bmp))
        return bmp
    }
}
