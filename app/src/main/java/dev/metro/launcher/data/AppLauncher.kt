package dev.metro.launcher.data

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

object AppLauncher {
    /**
     * Set by the home screen while it's in front: the animation that shrinks it into the start
     * button as an app opens. Null elsewhere (taskbar, start menu), where the system's is used.
     */
    @Volatile var homeTransition: (() -> ActivityOptions)? = null

    /** Where each tile and app-list row is on screen, in window pixels, so an app can open from it. */
    val bounds = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Rect>()

    /** The tile or row being opened right now, for the launch animation. */
    @Volatile var launchingKey: String? = null

    /**
     * Windows Phone style: the tiles swing away like a turnstile before the app opens. Holds the
     * tapped tile's key (it leaves last) and a counter, or null when nothing is leaving.
     */
    val exit = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, Int>?>(null)

    /** Options for opening an app from the home screen, or null for the system default. */
    fun homeOptions(): ActivityOptions? = runCatching { homeTransition?.invoke() }.getOrNull()

    fun launchKey(context: Context, key: String, adjacent: Boolean = false) {
        val cn = ComponentName.unflattenFromString(key) ?: return
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
        start(context, intent, adjacent)
    }

    fun launchPackage(context: Context, pkg: String, adjacent: Boolean = false) {
        val key = AppCatalog.byPackage(pkg)?.key
        if (key != null) return launchKey(context, key, adjacent)
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return
        start(context, intent, adjacent)
    }

    private fun start(context: Context, intent: Intent, requestedAdjacent: Boolean) {
        // Side by side only makes sense next to another app. Next to Metro (home or the switcher),
        // the app ends up in half the screen with an empty half of wallpaper beside it.
        val adjacent = requestedAdjacent && RecentApps.foreground.value != null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        // Side by side: on large screens (Android 12L+) this opens the app next to the current one.
        if (adjacent) intent.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        try {
            context.startActivity(intent, if (adjacent) null else homeOptions()?.toBundle())
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Can't open that app", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(context, "Can't open that app", Toast.LENGTH_SHORT).show()
        }
    }

    fun openSettings(context: Context, intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun appInfo(context: Context, pkg: String) =
        openSettings(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)))

    fun uninstall(context: Context, pkg: String) =
        openSettings(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)))

    /** Third-party apps can only ask Android to stop an app's background processes; the task itself stays. */
    fun close(context: Context, pkg: String) {
        RecentApps.remove(pkg)
        val am = context.getSystemService(ActivityManager::class.java)
        // With the Shizuku helper the app is closed the way recents does it; otherwise only its background process can go.
        Thread {
            if (!dev.metro.launcher.shizuku.ShizukuBridge.closeApp(pkg)) am?.killBackgroundProcesses(pkg)
        }.start()
    }
}
