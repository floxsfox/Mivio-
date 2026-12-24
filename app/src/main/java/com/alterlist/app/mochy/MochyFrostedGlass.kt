// Disalin dari Mochy Music (github, berkas: ui/component/FrostedGlass.kt (cabang look/modul Mochy dibuang)). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.mochy

import androidx.compose.ui.draw.drawBehind
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.dp

// the floating chrome, the nav bar and the mini player, drawn to the figma with 131313 at 78% over the blurred app, a 2px white hairline at 5% just inside the edge and a faint shadow under it, both bars use what's here so they can't drift apart

/** How much of the chrome colour covers the blurred app. */
private const val FrostTintAlpha = 0.78f

/** The hairline is 2 real pixels on every screen, not 2dp: any thicker and it reads as a border. */
private const val ChromeOutlineWidthPx = 2f
private val ChromeOutlineColor = Color.White.copy(alpha = 0.05f)
private val ChromeOutlineStroke = Stroke(ChromeOutlineWidthPx)

/** Lifts the chrome off a light page without looking like a dark halo on a black one. */
val ChromeShadow = Shadow(radius = 6.3.dp, color = Color.Black.copy(alpha = 0.12f), spread = 2.dp)

/** The lit tab's pill in the nav bar, and the round press behind the mini player's buttons. */
val ChromeHighlightColor: Color get() = Color.White.copy(alpha = 0.1f) // [Mivio] tanpa cabang pureOutline/noGrey milik tema Mochy

// a faint grain over the glass, a dark blur only has a few shades to work with so without it the glass shows bands, this breaks them up and is too faint to see as grain
private const val FrostGrainAlpha = 0.035f
private const val FrostGrainTileSize = 64

/** A small tile of grain, half lighter and half darker pixels, repeated over the glass. Made once. */
private val FrostGrainBrush: ShaderBrush by lazy {
    val random = java.util.Random(0x6A55)
    val pixels = IntArray(FrostGrainTileSize * FrostGrainTileSize) {
        val alpha = random.nextInt(256) shl 24
        if (random.nextBoolean()) alpha or 0xFFFFFF else alpha
    }
    val tile = android.graphics.Bitmap.createBitmap(
        pixels, FrostGrainTileSize, FrostGrainTileSize, android.graphics.Bitmap.Config.ARGB_8888,
    )
    ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

// the frosted glass behind the nav bar and the mini player, the blur reads a margin of the app around the glass becuase it used to repeat the edge row and smear anything bright touching an edge across the whole bar, the parent has to clip it to its shape
// [Mivio] cabang "module glass" Mochy (shader AGSL dari modul look) dibuang karena Mivio tidak punya modul look: selalu frost bawaan Mochy.
@Composable
fun FrostedChromeGlass(
    state: GlassState,
    pureBlack: Boolean,
    accentWash: (() -> Color)?,
    modifier: Modifier = Modifier,
    // which bar this is, so a look's glass shader can draw each one its own way
    surface: ChromeSurface = ChromeSurface.NavBar,
    // the lit tab's pill for a glass that draws it, given the bar's size; read while drawing
    pill: ((Size) -> ChromePill?)? = null,
    // enables live gpu fallback blur on android 10-11 whenever blur is on
    fallbackBlur: Boolean = true,
    // lets chrome bars outside LocalAppContentObscured pause fallback captures behind the open player
    obscured: (() -> Boolean)? = null,
) {
    val color = if (pureBlack) Color.Black else GlassChromeColor
    if (com.alterlist.app.ui.Perf.level >= 3) {
        androidx.compose.foundation.layout.Box(modifier.drawBehind { drawRect(color.copy(alpha = 0.97f)) })
        return
    }
    // the grain only matters on the finer, high quality glass
    val grain = LocalBlurQuality.current == BlurQuality.HIGH
    Box(
        modifier = modifier.drawWithContent {
            drawContent()
            if (grain) drawRect(brush = FrostGrainBrush, alpha = FrostGrainAlpha)
        }
    ) {
        GlassPillBackground(
            state = state,
            blurRadius = { GlassChromeBlurRadius },
            tint = color.copy(alpha = FrostTintAlpha),
            foundationColor = color,
            accentWash = accentWash,
            // Only reaches the margin's outer edge now, too far out to show.
            tileMode = android.graphics.Shader.TileMode.CLAMP,
            bleed = true,
            fallbackBlur = fallbackBlur,
            obscured = obscured,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** the bars that share the chrome glass; [kind] is the number a look's glass shader gets for each */
enum class ChromeSurface(val kind: Float) { NavBar(0f), MiniPlayer(1f), WideBar(2f) }

// the chrome's hairline round a rounded rect kept just inside it so the parent's clip can't shave half of it off, alpha fades it for the mini player as it opens
fun DrawScope.drawChromeOutline(
    topLeft: Offset,
    size: Size,
    cornerRadius: Float,
    alpha: Float = 1f,
) {
    // a theme that draws things as lines puts its own line round the bars, square when its corners are
    val line = MochyShims.lineColor?.takeIf { MochyShims.outline > 0.dp }
    val width = if (line != null) MochyShims.outline.toPx() else ChromeOutlineWidthPx
    val half = width / 2f
    drawRoundRect(
        color = line ?: ChromeOutlineColor,
        topLeft = Offset(topLeft.x + half, topLeft.y + half),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(if (MochyShims.square) 0f else (cornerRadius - half).coerceAtLeast(0f)),
        style = if (line != null) Stroke(width) else ChromeOutlineStroke,
        alpha = alpha,
    )
}
