package com.alterlist.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/*
 * Tepi pelangi untuk kaca bening (bar navigasi dan mini player).
 * Ini kode Mivio sendiri: Mochy tidak punya efek ini (yang bernama spectrum di Mochy adalah analisis audio).
 * Resep: garis tipis di tepi kaca dengan warna spektrum yang bergeser pelan, ditambah kilau putih di sisi atas,
 * seperti dispersi cahaya di tepi kaca sungguhan.
 */

/** Fase warna pelangi 0..1 yang berputar pelan; dibaca di fase gambar supaya tidak merekomposisi. */
@Composable
fun rememberRainbowPhase(): State<Float> =
    rememberInfiniteTransition(label = "rainbow").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "rainbowPhase",
    )

/** Gambar tepi pelangi di sekeliling persegi bersudut bulat sebesar area gambar. */
fun DrawScope.drawRainbowRim(phase: Float, cornerRadius: Float, strokeWidth: Float = 1.5.dp.toPx(), alpha: Float = 0.62f) {
    val steps = 12
    val colors = List(steps) { i -> Color.hsv(((i / steps.toFloat() + phase) % 1f) * 360f, 0.72f, 1f).copy(alpha = alpha) }
    val brush = Brush.sweepGradient(colors + colors.first(), center)
    val inset = strokeWidth / 2f
    drawRoundRect(
        brush = brush,
        topLeft = Offset(inset, inset),
        size = Size(size.width - strokeWidth, size.height - strokeWidth),
        cornerRadius = CornerRadius(cornerRadius - inset),
        style = Stroke(strokeWidth),
    )
    // kilau putih di sisi atas, memudar ke bawah
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.42f),
            0.5f to Color.Transparent,
            startY = 0f,
            endY = size.height,
        ),
        topLeft = Offset(inset, inset),
        size = Size(size.width - strokeWidth, size.height - strokeWidth),
        cornerRadius = CornerRadius(cornerRadius - inset),
        style = Stroke(strokeWidth),
    )
}
