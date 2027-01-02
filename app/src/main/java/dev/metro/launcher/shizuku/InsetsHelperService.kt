package dev.metro.launcher.shizuku

import android.content.Context
import android.graphics.Rect
import android.os.Binder
import android.os.Build
import android.view.WindowInsets
import kotlin.system.exitProcess

/**
 * Runs in its own process with shell rights, started through Shizuku.
 *
 * Its one job: tell Android that the strip along the bottom where Metro draws its taskbar is
 * taken, so apps lay themselves out above it, as they do for Android's own taskbar. It does
 * this the way Android's desktop mode does for its taskbar: it adds a "local insets source" to
 * each app task through the window organizer (WindowContainerTransaction.addInsetsSource),
 * which needs MANAGE_ACTIVITY_TASKS, a permission the shell user has.
 *
 * (Adding a window of its own, the first attempt, can't work from a shell process: Android
 * refuses to open a window session for a process it didn't start.)
 *
 * The sources are tied to [owner], so if this process dies Android removes them by itself, and
 * apps get their space back.
 */
class InsetsHelperService : IInsetsHelper.Stub {
    private val owner = Binder()
    @Volatile private var error: String? = null
    @Volatile private var lastReport = "nothing reserved yet"
    private var current = Rect()
    private val reached = HashSet<Any>()

    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : super() { allowHidden() }
    constructor() : super() { allowHidden() }

    private fun allowHidden() {
        if (Build.VERSION.SDK_INT >= 28) {
            runCatching { org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L") }
        }
    }

    override fun destroy() {
        runCatching { apply(Rect(), -1) }
        exitProcess(0)
    }

    override fun lastError(): String? = error

    override fun status(): String = lastReport

    @Synchronized
    override fun reserve(left: Int, top: Int, right: Int, bottom: Int, displayId: Int): Int = try {
        val n = apply(Rect(left, top, right, bottom), displayId)
        error = null
        n
    } catch (t: Throwable) {
        val root = generateSequence(t) { it.cause }.last()
        error = "${t.javaClass.simpleName}: ${t.message}" +
            (if (root !== t) " / ${root.javaClass.simpleName}: ${root.message}" else "") +
            " / phone has ${signatures ?: "?"}"
        lastReport = "failed"
        -1
    }

    @Volatile private var signatures: String? = null

    private val types = intArrayOf(WindowInsets.Type.navigationBars(), WindowInsets.Type.tappableElement())

    private fun apply(rect: Rect, displayId: Int): Int {
        val atm = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!
        val organizer = atm.javaClass.getMethod("getWindowOrganizerController").invoke(atm)!!
        val wctClass = Class.forName("android.window.WindowContainerTransaction")
        val wct = wctClass.getConstructor().newInstance()
        val add = wctClass.methods.filter { it.name == "addInsetsSource" }.maxByOrNull { it.parameterCount }
            ?: error("no addInsetsSource on this Android")
        val remove = wctClass.methods.firstOrNull { it.name == "removeInsetsSource" }
            ?: error("no removeInsetsSource on this Android")
        signatures = "${signature(add)}; ${signature(remove)}"

        @Suppress("UNCHECKED_CAST")
        val tasks = atm.javaClass.getMethod("getAllRootTaskInfos").invoke(atm) as List<Any>
        var count = 0
        var skipped = 0
        val now = HashSet<Any>()
        for (info in tasks) {
            val token = field(info, "token") ?: continue
            val display = field(info, "displayId") as? Int ?: 0
            // Home and recents keep the whole screen; so do other displays.
            val type = activityType(info)
            val wanted = !rect.isEmpty && (displayId < 0 || display == displayId) && type != HOME && type != RECENTS
            if (wanted) {
                for (t in types) add.invoke(wct, *args(add.parameterTypes, token, t, rect))
                now += tokenKey(token)
                count++
            } else if (tokenKey(token) in reached) {
                for (t in types) remove.invoke(wct, *args(remove.parameterTypes, token, t, current))
            } else {
                skipped++
            }
        }
        organizer.javaClass.getMethod("applyTransaction", wctClass).invoke(organizer, wct)
        reached.clear()
        reached.addAll(now)
        current = Rect(rect)
        lastReport = if (rect.isEmpty) "space given back" else "reserved ${rect.height()}px on $count of ${tasks.size} tasks via ${signatures}"
        return count
    }

    /**
     * Arguments for whichever addInsetsSource / removeInsetsSource this Android has, filled in by
     * type since the signature changes between versions: token, owner, then ints (index, type,
     * flags), and the strip either as a Rect in display coordinates or as Insets from the bottom
     * of the task.
     */
    private fun args(p: Array<Class<*>>, token: Any, type: Int, rect: Rect): Array<Any?> {
        var ints = 0
        return Array(p.size) { i ->
            val c = p[i]
            when {
                c == Int::class.javaPrimitiveType -> when (ints++) { 0 -> 0; 1 -> type; else -> 0 }
                c == Boolean::class.javaPrimitiveType -> false
                c == android.os.IBinder::class.java -> owner
                c.name == "android.window.WindowContainerToken" -> token
                c == android.graphics.Insets::class.java -> android.graphics.Insets.of(0, 0, 0, rect.height())
                c == Rect::class.java -> Rect(rect)
                else -> null // bounding rects and anything newer: none
            }
        }
    }

    private fun signature(m: java.lang.reflect.Method) = m.parameterTypes.joinToString(", ", "${m.name}(", ")") { it.simpleName }

    // ---- Task switcher: closing apps and their last screen ----

    private fun atm(): Any = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!

    /** Android's recent tasks whose app is [pkg], newest first. */
    private fun taskIdsFor(pkg: String): List<Int> {
        val atm = atm()
        val m = atm.javaClass.methods.first { it.name == "getRecentTasks" }
        val user = android.os.Process.myUid() / 100000
        val slice = m.invoke(atm, 50, 0x0002, user)!!
        @Suppress("UNCHECKED_CAST")
        val list = slice.javaClass.getMethod("getList").invoke(slice) as List<Any>
        return list.filter { info ->
            listOf("baseActivity", "topActivity", "origActivity", "realActivity").any { f ->
                (field(info, f) as? android.content.ComponentName)?.packageName == pkg
            } || (field(info, "baseIntent") as? android.content.Intent)?.component?.packageName == pkg
        }.mapNotNull { (field(it, "taskId") as? Int) ?: (field(it, "persistentId") as? Int) }
    }

    override fun closeApp(pkg: String): Int = try {
        val atm = atm()
        val remove = atm.javaClass.getMethod("removeTask", Int::class.javaPrimitiveType)
        var n = 0
        for (id in taskIdsFor(pkg)) if (remove.invoke(atm, id) == true) n++
        error = null
        n
    } catch (t: Throwable) {
        error = "close: ${t.javaClass.simpleName}: ${t.message}"
        -1
    }

    override fun preview(pkg: String, maxWidth: Int): ByteArray? = null

    override fun version(): Int = dev.metro.launcher.BuildConfig.VERSION_CODE

    override fun snapshot(pkg: String): android.os.Bundle = android.os.Bundle().apply {
        try {
            val atm = atm()
            val ids = taskIdsFor(pkg)
            val id = ids.firstOrNull() ?: run {
                putString("error", "no recent task for $pkg")
                return@apply
            }
            var shot: Any? = callByType(atm, "getTaskSnapshot", id)
            // Then the small copy Android keeps on disk.
            if (shot == null || bufferOf(shot) == null) shot = callByType(atm, "getTaskSnapshot", id, lowRes = true)
            // Not in the cache yet (a freshly opened app): ask Android to take one.
            if (shot == null || bufferOf(shot) == null) shot = callByType(atm, "takeTaskSnapshot", id)
            val buffer = shot?.let { bufferOf(it) }
            if (buffer == null) putString("error", "no snapshot for task $id") else {
                putParcelable("buffer", buffer)
                putString("space", runCatching {
                    (shot!!.javaClass.getMethod("getColorSpace").invoke(shot) as android.graphics.ColorSpace?)?.name
                }.getOrNull())
            }
        } catch (t: Throwable) {
            val root = generateSequence(t) { it.cause }.last()
            putString("error", "${root.javaClass.simpleName}: ${root.message}")
        }
    }

    private fun bufferOf(shot: Any) =
        runCatching { shot.javaClass.getMethod("getHardwareBuffer").invoke(shot) as android.hardware.HardwareBuffer? }.getOrNull()

    /** Calls [name] with the task id first and harmless defaults (false, 0) for whatever else this Android asks for. */
    private fun callByType(target: Any, name: String, id: Int, lowRes: Boolean = false): Any? {
        val m = target.javaClass.methods.filter { it.name == name }.minByOrNull { it.parameterCount } ?: return null
        var first = true
        val a = Array<Any?>(m.parameterCount) { i ->
            when (m.parameterTypes[i]) {
                Int::class.javaPrimitiveType -> if (first) { first = false; id } else 0
                Boolean::class.javaPrimitiveType -> lowRes
                else -> null
            }
        }
        return m.invoke(target, *a)
    }

    private fun tokenKey(token: Any): Any = runCatching { token.javaClass.getMethod("asBinder").invoke(token) }.getOrNull() ?: token

    private fun activityType(info: Any): Int =
        (field(info, "topActivityType") as? Int)
            ?: runCatching { info.javaClass.getMethod("getActivityType").invoke(info) as Int }.getOrDefault(0)

    private fun field(o: Any, name: String): Any? {
        var c: Class<*>? = o.javaClass
        while (c != null) {
            runCatching { return c.getDeclaredField(name).also { it.isAccessible = true }.get(o) }
            c = c.superclass
        }
        return null
    }

    private companion object {
        const val HOME = 2
        const val RECENTS = 3
    }
}
