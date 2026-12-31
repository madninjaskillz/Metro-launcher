package dev.metro.launcher.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import kotlin.math.abs

/**
 * Swipe up from the bottom to open Metro's task switcher.
 *
 * With gesture navigation the system owns the very bottom edge, and the swipe-up-and-hold for
 * recents belongs to the phone's own launcher, which stops working once another home app is
 * the default. Apps can't take that edge over, so this puts a thin invisible strip just above
 * it. A swipe up that starts on the strip opens the switcher. Anything else (a tap, a sideways
 * swipe, a press and hold) is played back to the app underneath as the same gesture, so the
 * strip doesn't eat touches meant for the app.
 */
class SwipeStrip(
    private val service: AccessibilityService,
    private val onSwipeUp: () -> Unit,
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val density = service.resources.displayMetrics.density
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var replaying = false

    /** Set when the system refuses to play gestures back: the strip then stays away for good. */
    var broken = false
        private set

    /** Which edge the strip sits on. */
    enum class Edge { Bottom, Left, Right }

    private var edge = Edge.Right

    fun update(show: Boolean, edge: Edge) {
        if (edge != this.edge) {
            detach()
            this.edge = edge
        }
        // The bottom strip is only needed (and only placed right) with gesture navigation.
        val wanted = show && !broken && (edge != Edge.Bottom || gestureNavigation())
        if (wanted) attach() else detach()
    }

    fun detach() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        params = null
    }

    private var navCheckedAt = 0L
    private var gestures = false

    private fun gestureNavigation(): Boolean {
        // Asked often, so the answer is kept for a few seconds.
        val now = SystemClock.elapsedRealtime()
        if (now - navCheckedAt < 5_000 && navCheckedAt != 0L) return gestures
        navCheckedAt = now
        // 2 = gesture navigation (Settings.Secure.NAVIGATION_MODE, hidden from the SDK).
        val mode = runCatching { Settings.Secure.getInt(service.contentResolver, "navigation_mode") }.getOrNull()
        gestures = if (mode != null) mode == 2 else bottomGestureInset() > 0
        return gestures
    }

    private fun bottomGestureInset(): Int =
        wm.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom

    /** Where the strip goes: centred, a little narrower than the screen, sitting on the system's edge. */
    private fun layout(): WindowManager.LayoutParams = if (edge == Edge.Bottom) bottomLayout() else sideLayout()

    /** A slim strip on the side, a little below the middle, where a thumb rests. */
    private fun sideLayout(): WindowManager.LayoutParams {
        val bounds = wm.currentWindowMetrics.bounds
        return WindowManager.LayoutParams(
            (SIDE_WIDTH_DP * density).toInt(),
            (SIDE_HEIGHT_DP * density).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or if (edge == Edge.Left) Gravity.START else Gravity.END
            y = (bounds.height() * 0.58f).toInt() - (SIDE_HEIGHT_DP * density / 2).toInt()
            title = "Metro switcher edge"
        }
    }

    private fun bottomLayout(): WindowManager.LayoutParams {
        val bounds = wm.currentWindowMetrics.bounds
        val width = (bounds.width() * STRIP_WIDTH).toInt()
        val nav = wm.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.navigationBars()).bottom
        val edge = maxOf(bottomGestureInset(), nav)
        return WindowManager.LayoutParams(
            width,
            (STRIP_HEIGHT_DP * density).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = edge
            title = "Metro swipe strip"
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attach() {
        val lp = layout()
        val existing = view
        if (existing != null) {
            val old = params
            if (old != null && (old.width != lp.width || old.y != lp.y || old.height != lp.height)) {
                params = lp
                runCatching { wm.updateViewLayout(existing, lp) }
            }
            return
        }
        val v = if (edge == Edge.Bottom) View(service) else EdgeHandle(service, edge == Edge.Left, density)
        v.setOnTouchListener(Tracker(v))
        // Ask Android to leave this bit of the edge to us rather than its back swipe (it allows
        // up to 200dp of each side edge). The rest of the edge still goes back as usual.
        v.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            view.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, view.width, view.height))
        }
        runCatching { wm.addView(v, lp) }.onSuccess {
            view = v
            params = lp
        }
    }

    /** Stops the strip taking touches for a moment, so a played-back gesture reaches the app. */
    private fun setTouchable(touchable: Boolean) {
        val v = view ?: return
        val lp = params ?: return
        lp.flags = if (touchable) {
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        runCatching { wm.updateViewLayout(v, lp) }
    }

    private inner class Tracker(private val v: View) : View.OnTouchListener {
        private val points = ArrayList<Triple<Float, Float, Long>>()
        private var triggered = false
        private var start = 0L

        override fun onTouch(view: View, e: MotionEvent): Boolean {
            if (replaying) return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    points.clear()
                    triggered = false
                    start = SystemClock.uptimeMillis()
                    points += Triple(e.rawX, e.rawY, 0L)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (triggered) return true
                    points += Triple(e.rawX, e.rawY, e.eventTime - start)
                    val dx = e.rawX - points.first().first
                    val dy = e.rawY - points.first().second
                    val fired = when (edge) {
                        Edge.Bottom -> -dy > TRIGGER_DP * density && -dy > abs(dx) * 1.5f
                        // Inwards from the side.
                        Edge.Left -> dx > TRIGGER_DP * density && dx > abs(dy) * 1.5f
                        Edge.Right -> -dx > TRIGGER_DP * density && -dx > abs(dy) * 1.5f
                    }
                    if (fired) {
                        triggered = true
                        v.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                        onSwipeUp()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!triggered) {
                        points += Triple(e.rawX, e.rawY, e.eventTime - start)
                        replay(points.toList())
                    }
                    points.clear()
                }
                MotionEvent.ACTION_CANCEL -> points.clear()
            }
            return true
        }
    }

    /** Plays a touch the strip caught back to whatever is underneath, with its own path and timing. */
    private fun replay(points: List<Triple<Float, Float, Long>>) {
        if (points.isEmpty()) return
        val path = Path().apply {
            moveTo(points.first().first, points.first().second)
            // Keep the path short: a few dozen points is plenty for a tap, flick or hold.
            val step = maxOf(1, points.size / 40)
            for (i in 1 until points.size step step) lineTo(points[i].first, points[i].second)
            if (points.size > 1) lineTo(points.last().first, points.last().second)
        }
        val duration = points.last().third.coerceIn(1L, GestureDescription.getMaxGestureDuration())
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
            .build()
        replaying = true
        setTouchable(false)
        val done = {
            replaying = false
            setTouchable(true)
        }
        val accepted = service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = done()
                override fun onCancelled(gestureDescription: GestureDescription?) = done()
            },
            null,
        )
        if (!accepted) {
            // No permission to play gestures back: never sit over apps eating their taps.
            replaying = false
            broken = true
            detach()
        }
    }

    companion object {
        const val STRIP_HEIGHT_DP = 18f
        const val STRIP_WIDTH = 0.7f
        const val TRIGGER_DP = 28f
        const val SIDE_WIDTH_DP = 16f
        const val SIDE_HEIGHT_DP = 150f
    }
}

/** The side strip, with a faint pill so you can find it. */
private class EdgeHandle(context: android.content.Context, private val left: Boolean, private val density: Float) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(90, 255, 255, 255)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val w = 4 * density
        val h = height * 0.4f
        val x = if (left) 3 * density else width - 3 * density - w
        val y = (height - h) / 2
        canvas.drawRoundRect(x, y, x + w, y + h, w / 2, w / 2, paint)
    }
}
