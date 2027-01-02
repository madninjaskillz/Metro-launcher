package dev.metro.launcher.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import dev.metro.launcher.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

/**
 * Metro's side of the Shizuku helper: works out whether Shizuku is there, running and allowed,
 * starts the helper, and passes on how much room the taskbar needs.
 */
object ShizukuBridge {
    enum class State { NotInstalled, NotRunning, NeedsPermission, Starting, Ready, Failed }

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST = 4712

    private val _state = MutableStateFlow(State.NotRunning)
    val state: StateFlow<State> = _state.asStateFlow()
    private val _detail = MutableStateFlow("")
    /** What the helper and Metro see, for diagnosing from one screenshot. */
    val detail: StateFlow<String> = _detail.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Why Metro is asking for the amount it is, from the taskbar. */
    @Volatile var why: String = ""

    private var helper: IInsetsHelper? = null
    private var wanted = android.graphics.Rect()
    private var wantedDisplay = 0
    private var listening = false
    private var appContext: Context? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val h = binder?.takeIf { it.pingBinder() }?.let { IInsetsHelper.Stub.asInterface(it) } ?: return
            helper = h
            _state.value = State.Ready
            push()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            helper = null
            if (_state.value == State.Ready) _state.value = State.Starting
        }
    }

    private fun args(context: Context) = Shizuku.UserServiceArgs(ComponentName(context.packageName, InsetsHelperService::class.java.name))
        .daemon(false)
        .processNameSuffix("taskbar_space")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    /** Checks Shizuku again and, when everything is in place, starts the helper. */
    fun refresh(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!listening) {
            listening = true
            Shizuku.addBinderReceivedListenerSticky { appContext?.let { refresh(it) } }
            Shizuku.addBinderDeadListener {
                helper = null
                _state.value = State.NotRunning
            }
            Shizuku.addRequestPermissionResultListener { _, _ -> appContext?.let { refresh(it) } }
        }
        _state.value = when {
            !installed(ctx) -> State.NotInstalled
            !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> State.NotRunning
            runCatching { Shizuku.isPreV11() }.getOrDefault(true) -> State.NotRunning
            runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED) != PackageManager.PERMISSION_GRANTED ->
                State.NeedsPermission
            helper != null -> State.Ready
            else -> {
                runCatching { Shizuku.bindUserService(args(ctx), connection) }
                    .onFailure { _error.value = it.message }
                State.Starting
            }
        }
    }

    fun requestPermission() {
        runCatching { Shizuku.requestPermission(REQUEST) }
    }

    /** True when the helper is up and its last request went through. */
    fun working() = _state.value == State.Ready && _error.value == null

    /** Asks for this strip (display coordinates) to be kept clear; an empty one gives it back. */
    fun reserve(rect: android.graphics.Rect, displayId: Int) {
        if (rect == wanted && displayId == wantedDisplay) return
        wanted = android.graphics.Rect(rect)
        wantedDisplay = displayId
        push()
    }

    /** Sends the same request again, so newly opened apps get it too. */
    fun touch() = push()

    private fun push() {
        val h = helper ?: return
        val r = android.graphics.Rect(wanted)
        val d = wantedDisplay
        Thread {
            val code = runCatching { h.reserve(r.left, r.top, r.right, r.bottom, d) }.getOrDefault(-2)
            if (code < 0) {
                _error.value = runCatching { h.lastError() }.getOrNull() ?: "The helper stopped."
                _state.value = State.Failed
            } else {
                _error.value = null
                if (_state.value == State.Failed) _state.value = State.Ready
            }
            report()
        }.start()
    }

    /** Fills [detail]: what was asked, what the helper's window is doing, and the insets Metro sees. */
    fun report() {
        val h = helper
        val helperSays = runCatching { h?.status() }.getOrNull() ?: "helper not connected"
        _detail.value = "asked ${wanted.height()}px ($why) · $helperSays · Android ${android.os.Build.VERSION.SDK_INT}"
    }

    /**
     * Reserves a big strip for a few seconds, even with home in front, and reports what happened
     * while it was up. Settings should visibly lift if it works.
     */
    fun test(px: Int) {
        val h = helper ?: return
        val ctx = appContext ?: return
        Thread {
            val b = ctx.getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.bounds
            val code = runCatching { h.reserve(b.left, b.bottom - px, b.right, b.bottom, -1) }.getOrDefault(-2)
            val err = if (code < 0) runCatching { h.lastError() }.getOrNull() ?: "no reason given" else null
            Thread.sleep(1500)
            report()
            _detail.value = "TEST (code $code${err?.let { ": $it" } ?: ""}) · " + _detail.value
            // Long enough to switch to an app and look: Metro's own screens always keep the whole screen.
            Thread.sleep(15000)
            val r = wanted
            runCatching { h.reserve(r.left, r.top, r.right, r.bottom, wantedDisplay) }
        }.start()
    }

    /** Closes [pkg] for real (removes its tasks, as recents does). False if the helper can't. Call off the main thread. */
    fun closeApp(pkg: String): Boolean {
        val h = helper ?: run { switcherReport = "close: helper not running"; return false }
        val n = runCatching { h.closeApp(pkg) }.getOrDefault(-2)
        switcherReport = when {
            n > 0 -> "close: ended $n task(s) of $pkg"
            n == 0 -> "close: no task found for $pkg"
            else -> "close: ${runCatching { h.lastError() }.getOrNull() ?: "helper stopped"}"
        }
        return n > 0
    }

    /** Last result of a switcher request, shown in settings. */
    @Volatile var switcherReport: String = "not used yet"

    /** The app's last screen from Android's recents, or null. Call off the main thread. */
    fun preview(pkg: String): android.graphics.Bitmap? {
        val h = helper ?: run { switcherReport = "preview: helper not running"; return null }
        return try {
            val b = h.snapshot(pkg)
            b.classLoader = android.hardware.HardwareBuffer::class.java.classLoader
            @Suppress("DEPRECATION")
            val buffer = b.getParcelable<android.hardware.HardwareBuffer>("buffer")
            if (buffer == null) {
                switcherReport = "preview: ${b.getString("error") ?: "nothing returned (old helper? restart Shizuku)"}"
                null
            } else {
                val space = b.getString("space")?.let { n ->
                    android.graphics.ColorSpace.Named.entries.firstOrNull { it.name == n }?.let { android.graphics.ColorSpace.get(it) }
                }
                val bmp = android.graphics.Bitmap.wrapHardwareBuffer(buffer, space)
                buffer.close()
                switcherReport = if (bmp != null) "preview: ok (${bmp.width}×${bmp.height})" else "preview: couldn't read the buffer"
                bmp
            }
        } catch (t: Throwable) {
            switcherReport = "preview: ${t.javaClass.simpleName}: ${t.message}"
            null
        }
    }

    /** Checks the running helper is this build's. */
    fun helperVersion(): Int = runCatching { helper?.version() ?: -1 }.getOrDefault(-1)

    /** Whether the helper is connected, so switcher extras can be offered. */
    fun helperReady() = helper != null

    /** Gives the space back and stops the helper. */
    fun stop(context: Context) {
        wanted = android.graphics.Rect()
        val h = helper
        helper = null
        Thread { runCatching { h?.reserve(0, 0, 0, 0, -1) } }.start()
        runCatching { Shizuku.unbindUserService(args(context.applicationContext), connection, true) }
        if (_state.value == State.Ready || _state.value == State.Failed) _state.value = State.Starting
    }

    private fun installed(context: Context) =
        runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.isSuccess
}
