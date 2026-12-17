package dev.metro.launcher.ui.tiles

import dev.metro.launcher.model.TileSize

data class Placement(val x: Int, val y: Int, val w: Int, val h: Int)

data class PackedGrid(val placements: List<Placement>, val rows: Int)

/**
 * Lays tiles out the Metro way: each tile, in order, takes the first free spot scanning
 * row by row, so small tiles fill the gaps beside medium ones.
 */
fun packTiles(sizes: List<TileSize>, columns: Int): PackedGrid {
    val cols = columns.coerceAtLeast(2)
    val occupied = ArrayList<BooleanArray>()
    fun row(y: Int): BooleanArray {
        while (occupied.size <= y) occupied += BooleanArray(cols)
        return occupied[y]
    }
    fun fits(x: Int, y: Int, w: Int, h: Int): Boolean {
        if (x + w > cols) return false
        for (dy in 0 until h) for (dx in 0 until w) if (row(y + dy)[x + dx]) return false
        return true
    }
    val result = ArrayList<Placement>(sizes.size)
    for (size in sizes) {
        val w = size.w.coerceAtMost(cols)
        val h = size.h
        var y = 0
        var placed: Placement? = null
        while (placed == null) {
            // Keep even-width tiles on even columns, so mediums line up as they do on the phone.
            val step = if (w % 2 == 0) 2 else 1
            var x = 0
            while (x + w <= cols) {
                if (fits(x, y, w, h)) {
                    placed = Placement(x, y, w, h)
                    break
                }
                x += step
            }
            if (placed == null) y++
        }
        for (dy in 0 until h) for (dx in 0 until w) row(placed.y + dy)[placed.x + dx] = true
        result += placed
    }
    val rows = result.maxOfOrNull { it.y + it.h } ?: 0
    return PackedGrid(result, rows)
}

/** Even column counts keep medium and wide tiles aligned. */
fun evenColumns(widthDp: Float, unitDp: Float, min: Int = 4, max: Int = 12): Int {
    val raw = (widthDp / unitDp).toInt()
    val even = raw - raw % 2
    return even.coerceIn(min, max)
}
