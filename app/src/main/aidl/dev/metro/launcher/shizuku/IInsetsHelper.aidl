package dev.metro.launcher.shizuku;

import android.os.Bundle;

/** Talks to Metro's helper, which runs with shell rights through Shizuku. */
interface IInsetsHelper {
    /** Shizuku's own code for "stop the service". */
    void destroy() = 16777114;

    /**
     * Tells every app task on [displayId] that this rectangle (display coordinates) is taken by a
     * navigation bar / taskbar, so apps lay out clear of it. An empty rectangle gives it back.
     * Returns how many tasks it reached, or a negative code with the reason in lastError().
     */
    int reserve(int left, int top, int right, int bottom, int displayId) = 1;

    String lastError() = 2;

    /** A one-line report for the status line. */
    String status() = 3;

    /** Closes the app the way swiping it away in recents does: removes its tasks. Returns how many. */
    int closeApp(String pkg) = 4;

    /** Retired: a JPEG preview. Kept so the numbers stay put. */
    byte[] preview(String pkg, int maxWidth) = 5;

    /** The helper's build, so Metro can tell when an old one is still running. */
    int version() = 6;

    /**
     * The app's last screen from Android's recents, as the snapshot's own graphics buffer
     * ("buffer", a HardwareBuffer), or "error" with the reason.
     */
    Bundle snapshot(String pkg) = 7;
}
