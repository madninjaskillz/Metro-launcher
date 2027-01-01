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
    private var wanted = 0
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

    /** Asks for a strip this tall at the bottom; 0 gives it back. */
    fun reserve(px: Int) {
        if (px == wanted) return
        wanted = px
        push()
    }

    private fun push() {
        val h = helper ?: return
        val px = wanted
        Thread {
            val code = runCatching { h.reserve(px) }.getOrDefault(-2)
            if (code != 0) {
                _error.value = runCatching { h.lastError() }.getOrNull() ?: "The helper stopped."
                _state.value = State.Failed
            } else {
                _error.value = null
            }
            Thread.sleep(600)
            report()
        }.start()
    }

    /** Fills [detail]: what was asked, what the helper's window is doing, and the insets Metro sees. */
    fun report() {
        val h = helper
        val helperSays = runCatching { h?.status() }.getOrNull() ?: "helper not connected"
        val seen = appContext?.let { ctx ->
            runCatching {
                ctx.getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.windowInsets
                    .getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
            }.getOrNull()
        }
        _detail.value = "asked ${wanted}px ($why) · $helperSays · Metro sees bottom inset ${seen}px · Android ${android.os.Build.VERSION.SDK_INT}"
    }

    /**
     * Reserves a big strip for a few seconds, even with home in front, and reports what happened
     * while it was up. Settings should visibly lift if it works.
     */
    fun test(px: Int) {
        val h = helper ?: return
        Thread {
            val code = runCatching { h.reserve(px) }.getOrDefault(-2)
            Thread.sleep(1500)
            report()
            val err = if (code != 0) runCatching { h.lastError() }.getOrNull() ?: "no reason given" else null
            _detail.value = "TEST (code $code${err?.let { ": $it" } ?: ""}) · " + _detail.value
            Thread.sleep(2500)
            runCatching { h.reserve(wanted) }
        }.start()
    }

    /** Gives the space back and stops the helper. */
    fun stop(context: Context) {
        wanted = 0
        val h = helper
        helper = null
        Thread { runCatching { h?.reserve(0) } }.start()
        runCatching { Shizuku.unbindUserService(args(context.applicationContext), connection, true) }
        if (_state.value == State.Ready || _state.value == State.Failed) _state.value = State.Starting
    }

    private fun installed(context: Context) =
        runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.isSuccess
}
