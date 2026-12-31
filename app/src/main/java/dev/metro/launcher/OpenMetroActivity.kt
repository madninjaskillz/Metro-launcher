package dev.metro.launcher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.metro.launcher.data.Permissions

/**
 * What Metro's icon in other launchers, and "Open" after installing an update, start.
 *
 * Started directly, the home screen would run as an ordinary app in a task of its own, beside
 * the real home. Some phones (seen on an Honor foldable) then lay every app opened from it out
 * in half the screen. So when Metro is already the home app this just goes home, like pressing
 * the home button; otherwise it opens Metro normally so it can be set up.
 */
class OpenMetroActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = if (Permissions.isDefaultHome(this)) {
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName)
        } else {
            Intent(this, MainActivity::class.java)
        }
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
