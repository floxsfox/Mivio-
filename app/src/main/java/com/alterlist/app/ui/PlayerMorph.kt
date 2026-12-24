package com.alterlist.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Transisi "mini player membesar jadi Now Playing": menyimpan posisi asal dan tujuan. */
class PlayerMorph {
    var miniCoords: LayoutCoordinates? = null
    var miniArtCoords: LayoutCoordinates? = null
    var screenCoords: LayoutCoordinates? = null
    var artCoords: LayoutCoordinates? = null
    var artSize by mutableStateOf(IntSize.Zero)

    var from: Rect? = null
        private set
    var artFrom: Rect? = null
        private set

    /** Dipanggil tepat sebelum dibuka, selagi layar belakang belum diperkecil. */
    fun capture() {
        from = miniCoords?.takeIf { it.isAttached }?.boundsInRoot()
        artFrom = miniArtCoords?.takeIf { it.isAttached }?.boundsInRoot()
    }

    fun artTarget(): Rect? {
        val screen = screenCoords?.takeIf { it.isAttached } ?: return null
        val art = artCoords?.takeIf { it.isAttached } ?: return null
        return screen.localBoundingBoxOf(art, clipBounds = false)
    }

    val canFly: Boolean get() = artFrom != null && artSize != IntSize.Zero

    /** Kotak yang sedang membesar pada progres [p]. */
    fun rect(p: Float, full: Size): Rect {
        val f = from ?: Rect(0f, full.height, full.width, full.height * 2f)
        return Rect(lerp(f.left, 0f, p), lerp(f.top, 0f, p), lerp(f.right, full.width, p), lerp(f.bottom, full.height, p))
    }
}

val LocalPlayerMorph = compositionLocalOf<PlayerMorph?> { null }
val LocalMorphProgress = compositionLocalOf<() -> Float> { { 1f } }

class MorphShape(private val morph: PlayerMorph, private val p: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { lerp(32.dp.toPx(), 0f, p) }
        return Outline.Rounded(RoundRect(morph.rect(p, size), CornerRadius(radius)))
    }
}

/** Sampul yang terbang dari mini player ke posisi sampul besar. */
@Composable
fun FlyingArtwork(url: String?, morph: PlayerMorph, progress: () -> Float) {
    val size = morph.artSize
    if (!morph.canFly) return
    val density = LocalDensity.current
    Artwork(
        url,
        Modifier
            .size(with(density) { size.width.toDp() }, with(density) { size.height.toDp() })
            .graphicsLayer {
                val p = progress()
                val a = morph.artFrom
                val b = morph.artTarget()
                if (a == null || b == null || p >= 0.999f || p <= 0.001f) {
                    alpha = 0f
                } else {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = lerp(a.left, b.left, p)
                    translationY = lerp(a.top, b.top, p)
                    scaleX = lerp(a.width, b.width, p) / this.size.width
                    scaleY = lerp(a.height, b.height, p) / this.size.height
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(lerp(12.dp.toPx(), 8.dp.toPx(), p) / scaleX)
                    clip = true
                }
            },
        androidx.compose.ui.graphics.RectangleShape,
        px = 800,
    )
}

/** Menandai sampul besar sebagai tujuan terbang; disembunyikan selama terbang. */
@Composable
fun Modifier.morphArtTarget(): Modifier {
    val morph = LocalPlayerMorph.current ?: return this
    val progress = LocalMorphProgress.current
    DisposableEffect(morph) {
        onDispose {
            morph.artCoords = null
            morph.artSize = IntSize.Zero
        }
    }
    return this
        .onGloballyPositioned {
            morph.artCoords = it
            morph.artSize = it.size
        }
        .graphicsLayer { alpha = if (morph.canFly && progress() < 0.999f) 0f else 1f }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
