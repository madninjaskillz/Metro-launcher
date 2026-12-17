package dev.metro.launcher.ui.theme

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * "Liquid glass": the picture behind an element bends near its rounded edges as if seen through a
 * thick lens, with a little colour fringing and bright specular highlights along the rim.
 *
 * This is a paint shader (AGSL, Android 13+) that samples Metro's own copy of the wallpaper, not a
 * blur of the live window, so it can't bring back the wallpaper smear that a live blur caused.
 */
private const val LIQUID_AGSL = """
uniform shader img;
uniform float2 size;
uniform float2 imgOrigin;
uniform float invScale;
uniform float radius;
uniform float refraction;
uniform half4 tint;
uniform float2 light;

float sdRound(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 xy) {
    float2 c = size * 0.5;
    float2 p = xy - c;
    float d = sdRound(p, c, radius);
    float2 n = normalize(float2(
        sdRound(p + float2(1.0, 0.0), c, radius) - sdRound(p - float2(1.0, 0.0), c, radius),
        sdRound(p + float2(0.0, 1.0), c, radius) - sdRound(p - float2(0.0, 1.0), c, radius)
    ) + float2(1e-4, 1e-4));
    // 0 in the flat middle, rising to 1 at the rim: the thick, curved part of the glass.
    float rim = min(size.x, size.y) * 0.28;
    float e = smoothstep(rim, 0.0, -d);
    float2 bend = -n * e * e * refraction;
    float2 at = imgOrigin + xy * invScale;
    half r = img.eval(at + bend * invScale).r;
    half g = img.eval(at + bend * invScale * 0.82).g;
    half b = img.eval(at + bend * invScale * 0.64).b;
    half3 col = mix(half3(r, g, b), tint.rgb, tint.a);
    // Light from the top left, with a softer bounce on the opposite rim.
    float key = pow(max(dot(n, light), 0.0), 3.0) * e * 0.55;
    float fill = pow(max(dot(n, -light), 0.0), 5.0) * e * 0.22;
    float sheen = (1.0 - smoothstep(0.0, size.y * 0.55, xy.y)) * 0.08;
    col += half3(key + fill + sheen);
    return half4(col, 1.0);
}
"""

/** A liquid-glass shader over [backdrop], or null before Android 13 or if the GPU refuses it. */
fun liquidShaderFor(backdrop: ImageBitmap?): Any? {
    if (backdrop == null || Build.VERSION.SDK_INT < 33) return null
    return runCatching { makeShader(backdrop) }.getOrNull()
}

@RequiresApi(33)
private fun makeShader(backdrop: ImageBitmap): RuntimeShader {
    val image = BitmapShader(backdrop.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    image.filterMode = BitmapShader.FILTER_MODE_LINEAR
    return RuntimeShader(LIQUID_AGSL).apply { setInputShader("img", image) }
}

/**
 * Fills this element with liquid glass. [imgOrigin] is where its top-left corner falls in the
 * backdrop image and [invScale] is backdrop pixels per element pixel. Returns false if it
 * couldn't (no shader), so the caller can draw its fallback.
 */
fun DrawScope.drawLiquidGlass(
    shader: Any?,
    imgOrigin: Offset,
    invScale: Float,
    radiusPx: Float,
    tint: Color,
    refractionPx: Float,
    tilt: Offset = Offset.Zero,
): Boolean {
    if (shader == null || Build.VERSION.SDK_INT < 33) return false
    return runCatching {
        val s = shader as RuntimeShader
        s.setFloatUniform("size", size.width, size.height)
        s.setFloatUniform("imgOrigin", imgOrigin.x, imgOrigin.y)
        s.setFloatUniform("invScale", invScale)
        s.setFloatUniform("radius", radiusPx.coerceAtMost(minOf(size.width, size.height) / 2f))
        s.setFloatUniform("refraction", refractionPx)
        s.setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
        // Light from the top left, swinging round as the phone tilts.
        val lx = -0.55f - tilt.x * 1.8f
        val ly = -0.85f - tilt.y * 1.8f
        val len = kotlin.math.sqrt(lx * lx + ly * ly).coerceAtLeast(0.001f)
        s.setFloatUniform("light", lx / len, ly / len)
        drawRect(ShaderBrush(s))
        true
    }.getOrDefault(false)
}

/**
 * The liquid-glass rim without refraction, for when there's no picture to bend (live wallpapers,
 * older Android): a bright edge at the top left fading to a faint one at the bottom right.
 */
fun DrawScope.drawLiquidRim(radiusPx: Float) {
    val w = 1.4f * density
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.55f),
            0.45f to Color.White.copy(alpha = 0.08f),
            1f to Color.White.copy(alpha = 0.28f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        topLeft = Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = Stroke(width = w),
    )
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent), endY = size.height * 0.5f))
}
