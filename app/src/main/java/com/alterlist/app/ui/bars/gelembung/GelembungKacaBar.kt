package com.alterlist.app.ui.bars.gelembung

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Pemakaian:
// var tab by remember { mutableIntStateOf(0) }
// GelembungKacaBar(tab, { tab = it }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())

private const val TOP = 56f   // posisi atas bar di dalam area 140dp
private const val PAD = 30f
private val labels = listOf("Beranda", "Cari", "Pustaka", "Profil")
private val paths = listOf(
    "M3 11.5L12 3.5l9 8h-2.5V20H14v-5.5h-4V20H5.5v-8.5z",
    "M3.5 10.5a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M16 16l5 5",
    "M4 4v16M10 4v16M15 4.5l5 15",
    "M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4.5 20c0 -4 3.3 -6 7.5 -6s7.5 2 7.5 6"
)

// Bar berlekuk + bola lensa prisma (Android 13+). Semua hitungan dalam dp.
private const val SHADER = """
uniform shader icons;
uniform float2 size;
uniform float2 c;
uniform float2 hs;
uniform float p;
uniform float dp;

float cap(float2 q, float2 m, float2 h) {
    float2 d = abs(q - m) - float2(max(h.x - h.y, 0.0), 0.0);
    d.x = max(d.x, 0.0);
    return length(d) - h.y;
}

float4 scene(float2 q) {
    float bar = cap(q, float2(size.x * 0.5, 88.0), float2(size.x * 0.5 - 1.0, 32.0));
    float hole = length(q - float2(c.x, 56.0)) - 37.0;
    float k = 10.0;
    float h = clamp(0.5 - 0.5 * (bar + hole) / k, 0.0, 1.0);
    float d = mix(bar, -hole, h) + k * h * (1.0 - h);
    float a = clamp(0.5 - d * dp, 0.0, 1.0);
    float3 col = mix(float3(0.105, 0.105, 0.115), float3(0.082, 0.082, 0.09), clamp((q.y - 56.0) / 64.0, 0.0, 1.0));
    col += smoothstep(-2.0, 0.0, d) * (0.07 + 0.12 * clamp((88.0 - q.y) / 32.0, 0.0, 1.0));
    float4 b = float4(col, 1.0) * a;
    float4 i = float4(icons.eval(q * dp));
    return i + b * (1.0 - i.a);
}

float3 spectrum(float x) {
    return clamp(1.5 - abs(4.0 * x - float3(1.0, 2.0, 3.0)), 0.0, 1.0);
}

half4 main(float2 frag) {
    float2 q = frag / dp;
    float d = cap(q, c, hs);
    float inside = clamp(0.5 - d * dp, 0.0, 1.0);
    float4 o = scene(q);
    if (inside > 0.0) {
        float2 nm = normalize(float2(
            cap(q + float2(0.5, 0.0), c, hs) - cap(q - float2(0.5, 0.0), c, hs),
            cap(q + float2(0.0, 0.5), c, hs) - cap(q - float2(0.0, 0.5), c, hs)) + 0.00001);
        float t = 1.0 - clamp(-d / (hs.y * 0.8), 0.0, 1.0);
        float nz = sqrt(max(1.0 - t * t, 0.02));
        float2 disp = -nm * t * t * (3.0 + 25.0 * p);
        float3 acc = float3(0.0);
        float3 ws = float3(0.0);
        for (int i = 0; i < 16; i++) {
            float wl = float(i) / 15.0;
            float3 w = spectrum(wl);
            float4 m = scene(c + (q - c) / (1.08 + 0.08 * p) + disp * wl * 1.7);
            acc += (m.rgb + float3(0.1, 0.1, 0.11) * (1.0 - m.a)) * w;
            ws += w;
        }
        float3 col = acc / ws * (1.0 + pow(1.0 - nz, 5.0));
        col += 0.06 * clamp((q.y - c.y) / (2.0 * hs.y) + 0.5, 0.0, 1.0);
        float a1 = max(dot(nm, normalize(float2(0.75, 0.65))), 0.0);
        float a2 = max(dot(nm, normalize(float2(-0.75, -0.65))), 0.0);
        col += smoothstep(-1.6, -0.4, d) * (0.18 + 0.75 * a1 * a1 + 0.55 * a2 * a2 * a2);
        float lip = (1.0 - smoothstep(1.0, 6.0, -d)) * (0.1 + 0.3 * p);
        float3 hue = spectrum(fract((atan(nm.y, nm.x) / 6.283 + c.x * 0.004) * 2.0));
        col = mix(col, hue, lip * (1.0 - nz));
        o = mix(o, float4(clamp(col, 0.0, 1.0), 1.0), inside);
    }
    return half4(o);
}
"""

@RequiresApi(33)
private class GelembungKacaLensa {
    private val shader = RuntimeShader(SHADER)
    fun effect(w: Float, x: Float, hx: Float, hy: Float, p: Float, dp: Float):
        androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("size", w, 140f)
        shader.setFloatUniform("c", x, TOP + 2f)
        shader.setFloatUniform("hs", hx, hy)
        shader.setFloatUniform("p", p)
        shader.setFloatUniform("dp", dp)
        return RenderEffect.createRuntimeShaderEffect(shader, "icons").asComposeRenderEffect()
    }
}

// Tampilan cadangan untuk Android 12 ke bawah (tanpa pembiasan)
private fun DrawScope.fallback(w: Float, x: Float, hx: Float, hy: Float) {
    val bar = Path().apply { addRoundRect(RoundRect(1f, TOP, w - 1f, TOP + 64f, CornerRadius(32f))) }
    val hole = Path().apply { addOval(Rect(Offset(x, TOP), 37f)) }
    drawPath(Path.combine(PathOperation.Difference, bar, hole), Color(0xFF18181A))
    val topLeft = Offset(x - hx, TOP + 2f - hy)
    val ball = Size(hx * 2, hy * 2)
    drawRoundRect(Color(0xFF222225), topLeft, ball, CornerRadius(hy))
    drawRoundRect(
        Brush.linearGradient(
            listOf(Color.White.copy(0.6f), Color.White.copy(0.1f), Color.White.copy(0.85f)),
            topLeft, Offset(topLeft.x + ball.width, topLeft.y + ball.height)
        ),
        topLeft, ball, CornerRadius(hy), style = Stroke(1.3f)
    )
}

@Composable
fun GelembungKacaBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) GelembungKacaLensa() else null }
    val icons = remember { paths.map { PathParser().parsePathString(it).toPath() } }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    BoxWithConstraints(modifier.fillMaxWidth().height(140.dp), Alignment.Center) {
        val width = minOf(maxWidth - 20.dp, 312.dp)
        val w = width.value
        val tw = (w - PAD * 2) / 4f
        fun center(i: Int) = PAD + tw * (i + 0.5f)

        var dragX by remember { mutableStateOf<Float?>(null) }
        var x by remember(w) { mutableFloatStateOf(center(selected)) }
        var tail by remember(w) { mutableFloatStateOf(center(selected)) }
        var p by remember { mutableFloatStateOf(0f) }
        val target = dragX?.coerceIn(center(0), center(3)) ?: center(selected)
        val to by rememberUpdatedState(target)
        val down by rememberUpdatedState(dragX != null)

        // gerakan sama seperti versi HTML, disesuaikan dengan refresh rate layar
        LaunchedEffect(w) {
            snapshotFlow { down || abs(to - x) > 0.05f }.collect { moving ->
            if (!moving) return@collect
            var last = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                val f = min((now - last) / 16_666_667f, 3f)
                last = now
                fun ease(a: Float) = 1f - (1f - a).pow(f)
                val old = x
                x += (to - x) * ease(if (down) 0.34f else 0.18f)
                tail += (x - tail) * ease(0.17f)
                val speed = abs(x - old) / max(f, 0.01f)
                p += (min(1f, speed / 3f + if (down) 0.6f else 0f) - p) * ease(0.15f)
            } while (down || abs(to - x) > 0.05f || abs(x - tail) > 0.05f || p > 0.005f)
            x = to
            tail = to
            p = 0f
            }
        }

        fun ballX() = (x + tail) / 2f
        fun stretch() = min(abs(x - tail), 40f)
        fun halfW() = 29f + p * 5f + stretch() * 0.6f
        fun halfH() = 29f + p * 5f - stretch() * 0.14f

        Box(
            Modifier
                .requiredSize(width, 140.dp)
                .pointerInput(w) {
                    awaitEachGesture {
                        val first = awaitFirstDown()
                        if (first.position.y < 40.dp.toPx()) return@awaitEachGesture
                        var at = first.position.x / density
                        dragX = at
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            if (!change.pressed) break
                            at = change.position.x / density
                            dragX = at
                            change.consume()
                        }
                        val index = ((at - PAD) / tw).toInt().coerceIn(0, 3)
                        dragX = null
                        if (index != currentSelected) currentOnSelect(index)
                    }
                }
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= 33 && lens != null) {
                            renderEffect = lens.effect(w, ballX(), halfW(), halfH(), p, density)
                        }
                    }
            ) {
                // hampir transparan supaya shader menggambar seluruh area
                drawRect(Color(0x01000000))
                scale(density, pivot = Offset.Zero) {
                    if (lens == null) fallback(w, ballX(), halfW(), halfH())
                    icons.forEachIndexed { i, path ->
                        val n = max(0f, 1f - abs(ballX() - center(i)) / tw)
                        val lift = n * n * (3f - 2f * n)
                        val active = i == selected
                        val color = if (active) Color.White else Color(0xFFC4C4C6)
                        translate(center(i) - 12.5f, TOP + 32f - 30f * lift - 12.5f) {
                            scale(25f / 24f, pivot = Offset.Zero) {
                                if (active && i == 0) drawPath(path, color)
                                drawPath(path, color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                    }
                }
            }
            // area aksesibilitas untuk tiap tab
            Row(Modifier.fillMaxSize().padding(start = PAD.dp, end = PAD.dp, top = 40.dp)) {
                labels.forEachIndexed { i, label ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics {
                            role = Role.Tab
                            contentDescription = label
                            this.selected = i == currentSelected
                            onClick { currentOnSelect(i); true }
                        }
                    )
                }
            }
        }
    }
}
