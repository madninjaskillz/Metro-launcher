package dev.metro.launcher

import android.app.Application
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.RecentApps

class MetroApp : Application() {
    companion object {
        const val CRASH_PREFS = "metro_crash"
    }

    override fun onCreate() {
        super.onCreate()
        // Keep the last crash, so settings can show what took the taskbar down.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val where = error.stackTrace.firstOrNull { it.className.startsWith("dev.metro") }
                getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).edit()
                    .putString(
                        "last",
                        "${java.text.DateFormat.getDateTimeInstance().format(java.util.Date())} · ${BuildConfig.VERSION_NAME} · " +
                            "${error.javaClass.simpleName}: ${error.message}" + (where?.let { " at ${it.fileName}:${it.lineNumber}" } ?: ""),
                    ).commit()
            }
            previous?.uncaughtException(thread, error)
        }
        LauncherStore.init(this)
        RecentApps.init(this)
        AppCatalog.start(this)
    }
}
