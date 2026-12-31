package dev.metro.launcher.shizuku;

/** Talks to Metro's helper, which runs with shell rights through Shizuku. */
interface IInsetsHelper {
    /** Shizuku's own code for "stop the service". */
    void destroy() = 16777114;

    /**
     * Reserves a strip this tall (in px) along the bottom of the screen, which apps treat like a
     * navigation bar or taskbar and stay clear of. 0 gives the space back. Returns 0 when it worked,
     * otherwise a negative code, with the reason in lastError().
     */
    int reserve(int bottomPx) = 1;

    String lastError() = 2;

    /** A one-line report of the helper's window, for the status line. */
    String status() = 3;
}
