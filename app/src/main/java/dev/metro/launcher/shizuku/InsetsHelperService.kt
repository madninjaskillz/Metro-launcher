package dev.metro.launcher.shizuku

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Runs in its own process with shell rights, started through Shizuku. Its one job: add an
 * invisible window along the bottom of the screen that says "I'm a navigation bar this tall".
 * Apps then lay themselves out above it, the way they do for Android's own taskbar, and Metro
 * draws its taskbar over that strip.
 *
 * Android only lets the system UI add such windows (the check is in DisplayPolicy, which wants
 * STATUS_BAR_SERVICE); the shell user has that permission, a normal app doesn't. The fields used
 * are hidden, so they're reached by reflection and may differ on some phones.
 */
class InsetsHelperService : IInsetsHelper.Stub {
    private val context: Context?
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var height = 0
    @Volatile private var error: String? = null
    private val owner = android.os.Binder()

    /** Shizuku uses this one when it can hand over a Context (Shizuku 13 and later). */
    constructor(context: Context) : super() {
        this.context = context
        allowHidden()
    }

    constructor() : super() {
        context = null
        allowHidden()
    }

    private fun allowHidden() {
        if (Build.VERSION.SDK_INT >= 28) {
            runCatching { org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L") }
        }
    }

    override fun destroy() {
        main.post {
            remove()
            exitProcess(0)
        }
    }

    override fun lastError(): String? = error

    override fun status(): String {
        val v = view ?: return "no window (asked for ${height}px)"
        var out = "window ${height}px"
        val done = CountDownLatch(1)
        main.post {
            out = "window ${height}px, attached=${v.isAttachedToWindow}, shown=${v.isShown}, " +
                "drawn=${v.width}x${v.height}, display=${v.display?.displayId}, " +
                "insets seen=${v.rootWindowInsets?.getInsets(WindowInsets.Type.navigationBars())?.bottom}"
            done.countDown()
        }
        if (!done.await(2, TimeUnit.SECONDS)) out += ", main thread stuck"
        return out
    }

    override fun reserve(bottomPx: Int): Int {
        // Windows belong to the main thread; binder calls arrive on others.
        // If the helper's main thread never runs the request, say so rather than "worked".
        var result = -3
        error = "the helper's main thread didn't respond"
        val done = CountDownLatch(1)
        main.post {
            result = try {
                apply(bottomPx.coerceIn(0, 2000))
                error = null
                0
            } catch (t: Throwable) {
                val root = generateSequence(t) { it.cause }.last()
                error = "${root.javaClass.simpleName}: ${root.message}"
                remove()
                -1
            }
            done.countDown()
        }
        done.await(3, TimeUnit.SECONDS)
        return result
    }

    private fun apply(px: Int) {
        if (px == height && (px == 0) == (view == null)) return
        if (px == 0) return remove()
        val ctx = context ?: error("Shizuku didn't provide a context")
        val wm = ctx.getSystemService(WindowManager::class.java)
        val lp = params(px)
        val v = view
        if (v == null) {
            val nv = View(ctx)
            wm.addView(nv, lp)
            view = nv
        } else {
            wm.updateViewLayout(v, lp)
        }
        height = px
    }

    @SuppressLint("WrongConstant")
    private fun params(px: Int): WindowManager.LayoutParams {
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            px,
            TYPE_NAVIGATION_BAR_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.BOTTOM
        lp.title = "MetroTaskbarSpace"
        // Sit on the very bottom, not above the real navigation bar.
        lp.fitInsetsTypes = 0
        // What the real taskbar provides: a navigation-bar inset plus a "tappable element" one.
        val provider = Class.forName("android.view.InsetsFrameProvider")
        // (owner, index, type) since Android 14; pick it by shape in case a newer Android renamed things.
        val make = provider.declaredConstructors.firstOrNull { c ->
            val p = c.parameterTypes
            p.size == 3 && !p[0].isPrimitive && p[1] == Int::class.javaPrimitiveType && p[2] == Int::class.javaPrimitiveType
        }?.also { it.isAccessible = true }
            ?: error("no InsetsFrameProvider(owner, index, type) here; it has " +
                provider.declaredConstructors.joinToString { c -> c.parameterTypes.joinToString(",", "(", ")") { it.simpleName } })
        val providers = java.lang.reflect.Array.newInstance(provider, 2)
        java.lang.reflect.Array.set(providers, 0, make.newInstance(owner, 0, WindowInsets.Type.navigationBars()))
        java.lang.reflect.Array.set(providers, 1, make.newInstance(owner, 0, WindowInsets.Type.tappableElement()))
        WindowManager.LayoutParams::class.java.getField("providedInsets").set(lp, providers)
        return lp
    }

    private companion object {
        /** WindowManager.LayoutParams.TYPE_NAVIGATION_BAR_PANEL, hidden from the SDK. */
        const val TYPE_NAVIGATION_BAR_PANEL = 2024
    }

    private fun remove() {
        val v = view ?: return
        view = null
        height = 0
        runCatching { context?.getSystemService(WindowManager::class.java)?.removeView(v) }
    }
}
