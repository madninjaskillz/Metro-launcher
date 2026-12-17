package dev.metro.launcher

import android.app.Application
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.RecentApps

class MetroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        LauncherStore.init(this)
        RecentApps.init(this)
        AppCatalog.start(this)
    }
}
