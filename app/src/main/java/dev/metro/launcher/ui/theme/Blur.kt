package dev.metro.launcher.ui.theme

/**
 * One horizontal and one vertical box-blur pass of [r] pixels over ARGB [px], in place. Three
 * passes look close to a Gaussian blur. Done on the CPU on purpose: a live GPU blur over the
 * see-through home window smeared the wallpaper on some phones.
 */
fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
    if (r <= 0) return
    val out = IntArray(px.size)
    fun pass(len: Int, lines: Int, at: (line: Int, i: Int) -> Int) {
        for (line in 0 until lines) {
            for (i in 0 until len) {
                var a = 0; var rr = 0; var g = 0; var b = 0; var n = 0
                for (k in -r..r) {
                    val c = px[at(line, (i + k).coerceIn(0, len - 1))]
                    a += c ushr 24; rr += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
                }
                out[at(line, i)] = ((a / n) shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
        out.copyInto(px)
    }
    pass(w, h) { y, x -> y * w + x }
    pass(h, w) { x, y -> y * w + x }
}
