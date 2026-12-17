package dev.metro.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import dev.metro.launcher.data.AppCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconColorTest {
    private fun icon(background: Int, glyph: Int): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        c.drawCircle(32f, 32f, 30f, Paint().apply { color = background })
        c.drawRect(24f, 24f, 40f, 40f, Paint().apply { color = glyph })
        return bmp
    }

    @Test
    fun picksTheIconsMainHue() {
        val color = AppCatalog.mainColor(icon(0xFF1E88E5.toInt(), Color.WHITE))
        assertNotNull(color)
        val hsv = FloatArray(3)
        Color.colorToHSV(color!!, hsv)
        assertTrue("hue ${hsv[0]} s ${hsv[1]} v ${hsv[2]} should be blue", hsv[0] in 195f..225f)
        // Dark enough for white text.
        assertTrue(hsv[2] <= 0.79f)
    }

    @Test
    fun greyIconsHaveNoColour() {
        assertNull(AppCatalog.mainColor(icon(0xFF9E9E9E.toInt(), Color.WHITE)))
    }

    @Test
    fun aSmallColouredDetailDoesNotWin() {
        // A big red disc with a small green square: red wins.
        val color = AppCatalog.mainColor(icon(0xFFE53935.toInt(), 0xFF43A047.toInt()))!!
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        assertEquals(0f, minOf(hsv[0], 360f - hsv[0]), 15f)
    }
}
