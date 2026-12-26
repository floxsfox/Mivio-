package com.alterlist.app.ui.bars.bubble

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs

private data class Tab(val label: String, val path: String)

private val tabs = listOf(
    Tab("Beranda", "M3 11.5L12 3.5l9 8h-2.5V20H14v-5.5h-4V20H5.5v-8.5z"),
    Tab("Cari", "M3.5 10.5a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M16 16l5 5"),
    Tab("Pustaka", "M4 4v16M10 4v16M15 4.5l5 15"),
    Tab("Profil", "M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4.5 20c0 -4 3.3 -6 7.5 -6s7.5 2 7.5 6")
)

@Composable
private fun TabIcon(index: Int, active: Boolean) {
    val path = remember(index) { PathParser().parsePathString(tabs[index].path).toPath() }
    val color = if (active) Color.White else Color(0xFFC4C4C6)
    Canvas(Modifier.size(25.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            if (active && index == 0) drawPath(path, color)
            drawPath(path, color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// Lensa + prisma, hanya Android 13 ke atas
private const val LENS = """
uniform shader content;
uniform float2 c;
uniform float2 hs;
uniform float p;
uniform float dp;

float sd(float2 q) {
    float2 d = abs(q - c) - float2(max(hs.x - hs.y, 0.0), 0.0);
    d.x = max(d.x, 0.0);
    return length(d) - hs.y;
}

half4 main(float2 q) {
    float d = sd(q);
    if (d > 0.0) return content.eval(q);
    float2 n = normalize(float2(
        sd(q + float2(1.0, 0.0)) - sd(q - float2(1.0, 0.0)),
        sd(q + float2(0.0, 1.0)) - sd(q - float2(0.0, 1.0))) + 0.00001);
    float t = 1.0 - clamp(-d / (hs.y * 0.8), 0.0, 1.0);
    float2 disp = -n * t * t * (1.0 + 24.0 * p) * dp;
    float3 sum = float3(0.0);
    float3 total = float3(0.0);
    float a = 0.0;
    for (int i = 0; i < 12; i++) {
        float k = float(i) / 11.0;
        float3 w = clamp(1.5 - abs(4.0 * k - float3(1.0, 2.0, 3.0)), 0.0, 1.0);
        half4 m = content.eval(c + (q - c) / (1.0 + 0.1 * p) + disp * k * 1.7);
        sum += float3(m.rgb) * w;
        total += w;
        a = max(a, float(m.a));
    }
    return half4(half3(min(sum / total, float3(a))), half(a));
}
"""

@RequiresApi(33)
private class Lens {
    private val shader = RuntimeShader(LENS)
    fun effect(center: Offset, half: Size, p: Float, dp: Float): androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("c", center.x, center.y)
        shader.setFloatUniform("hs", half.width, half.height)
        shader.setFloatUniform("p", p)
        shader.setFloatUniform("dp", dp)
        return RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

@Composable
fun BubbleNavBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var dragX by remember { mutableStateOf<Float?>(null) }
    var picks by remember { mutableIntStateOf(0) }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val density = LocalDensity.current
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) Lens() else null }

    // melipat sendiri: cepat setelah memilih, lebih lama kalau dibiarkan
    LaunchedEffect(open, picks, dragX == null) {
        if (open && dragX == null) {
            delay(if (picks > 0) 900 else 4000)
            open = false
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(96.dp), Alignment.Center) {
        val barW = minOf(maxWidth - 24.dp, 312.dp)
        val tabPx = with(density) { (barW - 16.dp).toPx() } / tabs.size
        val padPx = with(density) { 8.dp.toPx() }

        val progress by animateFloatAsState(if (open) 1f else 0f, spring(0.68f, 380f), label = "buka")
        val target = dragX?.let { ((it - padPx) / tabPx - 0.5f).coerceIn(0f, tabs.lastIndex.toFloat()) }
            ?: selected.toFloat()
        val head by animateFloatAsState(target, spring(0.75f, 500f), label = "kepala")
        val tail by animateFloatAsState(target, spring(0.8f, 170f), label = "ekor")
        val press by animateFloatAsState(if (dragX != null) 1f else 0f, spring(0.6f, 400f), label = "tekan")

        // pusat, setengah ukuran, dan kekuatan lensa dalam piksel
        fun pill(height: Float): Triple<Offset, Size, Float> = with(density) {
            val stretch = minOf(abs(head - tail) * tabPx, 42.dp.toPx())
            val motion = maxOf(press, (stretch / 20.dp.toPx()).coerceIn(0f, 1f))
            val center = Offset(padPx + ((head + tail) / 2f + 0.5f) * tabPx, height / 2f)
            val half = Size(
                41.dp.toPx() + press * 9.dp.toPx() + stretch * 0.55f,
                26.dp.toPx() + press * 13.dp.toPx() - stretch * 0.08f
            )
            Triple(center, half, motion)
        }

        val width = (64.dp + (barW - 64.dp) * progress).coerceIn(64.dp, maxWidth)
        val rimColors = listOf(
            Color.White.copy(0.55f), Color.White.copy(0.12f),
            Color.White.copy(0.12f), Color.White.copy(0.85f)
        )

        // badan bar / gelembung
        Box(
            Modifier
                .size(width, 64.dp)
                .background(Color(0xF21A1A1C), CircleShape)
                .border(1.dp, Brush.linearGradient(rimColors.map { it.copy(it.alpha * (1f - progress * 0.8f).coerceIn(0f, 1f)) }), CircleShape)
        )

        if (!open) {
            Box(
                Modifier
                    .size(64.dp)
                    .clickable(onClickLabel = "Buka menu") { picks = 0; open = true }
                    .semantics { contentDescription = "Menu, ${tabs[selected].label}" },
                Alignment.Center
            ) { TabIcon(selected, true) }
        } else {
            Box(
                Modifier
                    .requiredSize(barW, 96.dp)
                    .alpha(progress.coerceIn(0f, 1f))
                    .pointerInput(tabPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var x = down.position.x
                            dragX = x
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                x = change.position.x
                                dragX = x
                                change.consume()
                            }
                            val index = ((x - padPx) / tabPx).toInt().coerceIn(0, tabs.lastIndex)
                            dragX = null
                            picks++
                            if (index != currentSelected) currentOnSelect(index)
                        }
                    }
            ) {
                // isi pill
                Canvas(Modifier.fillMaxSize()) {
                    val (c, h, _) = pill(size.height)
                    drawRoundRect(
                        Color.White.copy(0.06f),
                        Offset(c.x - h.width, c.y - h.height),
                        Size(h.width * 2, h.height * 2),
                        CornerRadius(h.height)
                    )
                }
                // ikon (dibiaskan lensa)
                Row(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (Build.VERSION.SDK_INT >= 33 && lens != null) {
                                val (c, h, motion) = pill(size.height)
                                renderEffect = lens.effect(c, h, motion, density.density)
                            }
                        }
                        .padding(horizontal = 8.dp)
                ) {
                    tabs.forEachIndexed { i, tab ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics {
                                    role = Role.Tab
                                    contentDescription = tab.label
                                    this.selected = i == currentSelected
                                    onClick { picks++; currentOnSelect(i); true }
                                },
                            Alignment.Center
                        ) { TabIcon(i, i == selected) }
                    }
                }
                // garis tepi kaca
                Canvas(Modifier.fillMaxSize()) {
                    val (c, h, _) = pill(size.height)
                    val topLeft = Offset(c.x - h.width, c.y - h.height)
                    val box = Size(h.width * 2, h.height * 2)
                    drawRoundRect(
                        Brush.linearGradient(rimColors, topLeft, Offset(topLeft.x + box.width, topLeft.y + box.height)),
                        topLeft, box, CornerRadius(h.height), style = Stroke(1.3.dp.toPx())
                    )
                }
            }
        }
    }
}

// contoh pemakaian
