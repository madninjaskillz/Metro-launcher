package dev.metro.launcher.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.metro.launcher.ui.theme.LocalLook

/** Light vibration cues, which do nothing when haptics are turned off in settings. */
class Haptics(private val enabled: Boolean, private val feedback: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    /** A firm tick: something was picked up or a menu opened. */
    fun press() { if (enabled) feedback.performHapticFeedback(HapticFeedbackType.LongPress) }
    /** A small tick: something snapped into a new place or size. */
    fun tick() { if (enabled) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    /** A settle: a slide or swipe came to rest. */
    fun settle() { if (enabled) feedback.performHapticFeedback(HapticFeedbackType.GestureEnd) }
}

@Composable
fun rememberHaptics(): Haptics {
    val enabled = LocalLook.current.haptics
    val feedback = LocalHapticFeedback.current
    return remember(enabled, feedback) { Haptics(enabled, feedback) }
}
