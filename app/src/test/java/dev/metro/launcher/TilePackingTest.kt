package dev.metro.launcher

import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileSize
import dev.metro.launcher.ui.tiles.Placement
import dev.metro.launcher.ui.tiles.evenColumns
import dev.metro.launcher.ui.tiles.packTiles
import org.junit.Assert.assertEquals
import org.junit.Test

class TilePackingTest {
    @Test
    fun smallTilesFillTheGapBesideAMedium() {
        val grid = packTiles(listOf(TileSize.Medium, TileSize.Small, TileSize.Small, TileSize.Small, TileSize.Small), 4)
        assertEquals(Placement(0, 0, 2, 2), grid.placements[0])
        assertEquals(Placement(2, 0, 1, 1), grid.placements[1])
        assertEquals(Placement(3, 0, 1, 1), grid.placements[2])
        assertEquals(Placement(2, 1, 1, 1), grid.placements[3])
        assertEquals(Placement(3, 1, 1, 1), grid.placements[4])
        assertEquals(2, grid.rows)
    }

    @Test
    fun wideTileStartsANewRowWhenItDoesNotFit() {
        val grid = packTiles(listOf(TileSize.Medium, TileSize.Wide), 4)
        assertEquals(Placement(0, 2, 4, 2), grid.placements[1])
        assertEquals(4, grid.rows)
    }

    @Test
    fun wideTileIsClampedToNarrowGrids() {
        val grid = packTiles(listOf(TileSize.Wide), 2)
        assertEquals(Placement(0, 0, 2, 2), grid.placements[0])
    }

    @Test
    fun oddAndTallSizesPack() {
        val grid = packTiles(listOf(TileSize.Tall, TileSize.of(3, 1), TileSize.Small), 6)
        assertEquals(Placement(0, 0, 2, 4), grid.placements[0])
        assertEquals(Placement(2, 0, 3, 1), grid.placements[1])
        assertEquals(Placement(5, 0, 1, 1), grid.placements[2])
    }

    @Test
    fun sizesReadPresetsAndCustom() {
        assertEquals(TileSize.Wide, TileSize.valueOf("Wide"))
        assertEquals(TileSize.Large, TileSize.valueOf("large"))
        assertEquals(TileSize(3, 2), TileSize.valueOf("3x2"))
        assertEquals("3x2", TileSize(3, 2).name)
        assertEquals("Tall", TileSize(2, 4).name)
        assertEquals(TileSize.Large, TileSize.Wide.next())
    }

    @Test
    fun columnCountsAreEven() {
        assertEquals(4, evenColumns(360f, 84f))
        assertEquals(8, evenColumns(700f, 84f))
        assertEquals(12, evenColumns(3000f, 84f))
    }

    @Test
    fun tilesRoundTripThroughStorageFormat() {
        val tiles = LauncherStore.decodeTiles("com.a/.Main|Medium\ncom.b/com.b.Home|Wide\nbad line\ncom.c/.X|Huge")
        assertEquals(listOf(PinnedTile("com.a/.Main", TileSize.Medium), PinnedTile("com.b/com.b.Home", TileSize.Wide)), tiles)
    }
}
