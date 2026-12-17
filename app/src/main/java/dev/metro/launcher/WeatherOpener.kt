package dev.metro.launcher

import android.app.Activity
import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.AppLauncher

/**
 * The built-in weather tile's "app": opens a weather app if one turns up later, otherwise a web
 * search for the weather, which most phones answer with a full forecast.
 */
class WeatherOpener : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = AppCatalog.apps.value.firstOrNull { it.packageName != packageName && Regex("weather", RegexOption.IGNORE_CASE).containsMatchIn(it.label) }
        if (app != null) {
            AppLauncher.launchKey(this, app.key)
        } else {
            runCatching {
                startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "weather").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { dev.metro.launcher.data.Search.searchWeb(this, "weather") }
        }
        finish()
    }
}
