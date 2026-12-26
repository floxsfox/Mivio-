package com.alterlist.app.ui.bars.roda

import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Typeface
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

// Pemakaian:
// var menu by remember { mutableIntStateOf(0) }   // 0..3
// RodaKacaBar(menu, { menu = it }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())

private const val RODA_TOP = 60f
private const val RODA_R = 190f
private const val RODA_STEP = 0.34f   // jarak sudut antar ikon
private const val RODA_PX = 65f       // geseran per satu ikon

private val rodaNames = listOf("Beranda", "Cari", "Pustaka", "Profil")
private val rodaPaths = listOf(
    "M3 11.5L12 3.5l9 8h-2.5V20H14v-5.5h-4V20H5.5v-8.5z",
    "M3.5 10.5a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M16 16l5 5",
    "M4 4v16M10 4v16M15 4.5l5 15",
    "M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4.5 20c0 -4 3.3 -6 7.5 -6s7.5 2 7.5 6"
)

private fun rodaMod(i: Int) = ((i % 4) + 4) % 4
private fun rodaWrap(d: Float) = ((d + 2f) % 4f + 4f) % 4f - 2f

private const val RODA_SHADER = """
uniform shader icons;
uniform float2 size;
uniform float2 hs;
uniform float p;
uniform float dp;

float cap(float2 q, float2 m, float2 h) {
    float2 d = abs(q - m) - float2(max(h.x - h.y, 0.0), 0.0);
    d.x = max(d.x, 0.0);
    return length(d) - h.y;
}

float4 scene(float2 q) {
    float2 r = float2(abs(q.x - size.x * 0.5), 250.0 - q.y);
    float2 sc = float2(sin(0.66), cos(0.66));
    float d = (sc.y * r.x > sc.x * r.y ? length(r - sc * 190.0) : abs(length(r) - 190.0)) - 32.0;
    float a = clamp(0.5 - d * dp, 0.0, 1.0);
    float3 col = mix(float3(0.105, 0.105, 0.115), float3(0.082, 0.082, 0.09), clamp((190.0 - length(r)) / 64.0 + 0.5, 0.0, 1.0));
    col += smoothstep(-2.0, 0.0, d) * (0.07 + 0.12 * step(190.0, length(r)));
    float4 b = float4(col, 1.0) * a;
    float4 i = float4(icons.eval(q * dp));
    return i + b * (1.0 - i.a);
}

float3 spectrum(float x) {
    return clamp(1.5 - abs(4.0 * x - float3(1.0, 2.0, 3.0)), 0.0, 1.0);
}

half4 main(float2 frag) {
    float2 q = frag / dp;
    float2 c = float2(size.x * 0.5, 60.0);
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
        col += 0.05 * clamp((q.y - c.y) / (2.0 * hs.y) + 0.5, 0.0, 1.0);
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
private class RodaKacaLensa {
    private val shader = RuntimeShader(RODA_SHADER)
    fun effect(w: Float, hx: Float, hy: Float, p: Float, dp: Float):
        androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("size", w, 170f)
        shader.setFloatUniform("hs", hx, hy)
        shader.setFloatUniform("p", p)
        shader.setFloatUniform("dp", dp)
        return RenderEffect.createRuntimeShaderEffect(shader, "icons").asComposeRenderEffect()
    }
}

// Cadangan Android 12 ke bawah: busur dan lensa tanpa pembiasan
private fun DrawScope.rodaFallback(w: Float, hx: Float, hy: Float) {
    val sweep = 0.66f * 180f / PI.toFloat()
    drawArc(
        Color(0xFF18181A), 270f - sweep, sweep * 2, false,
        Offset(w / 2 - RODA_R, RODA_TOP), Size(RODA_R * 2, RODA_R * 2),
        style = Stroke(64f, cap = StrokeCap.Round)
    )
    val topLeft = Offset(w / 2 - hx, RODA_TOP - hy)
    drawRoundRect(Color(0xFF242427), topLeft, Size(hx * 2, hy * 2), CornerRadius(hy))
    drawRoundRect(Color.White.copy(0.6f), topLeft, Size(hx * 2, hy * 2), CornerRadius(hy), style = Stroke(1.3f))
}

@Composable
fun RodaKacaBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) RodaKacaLensa() else null }
    val icons = remember { rodaPaths.map { PathParser().parsePathString(it).toPath() } }
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 13f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    var rot by remember { mutableFloatStateOf(selected.toFloat()) }
    var to by remember { mutableIntStateOf(selected) }
    var down by remember { mutableStateOf(false) }
    var p by remember { mutableFloatStateOf(0f) }
    var stretch by remember { mutableFloatStateOf(0f) }

    fun go(target: Int) {
        to = target
        if (rodaMod(target) != currentSelected) currentOnSelect(rodaMod(target))
    }

    // kalau menu diganti dari luar, putar lewat jalan terpendek
    LaunchedEffect(selected) {
        if (rodaMod(to) != selected) to += rodaWrap((selected - rodaMod(to)).toFloat()).roundToInt()
    }

    LaunchedEffect(to, down) {
        var last = withFrameNanos { it }
        var v = 0f
        var old = rot
        var notch = rot.roundToInt()
        do {
            val now = withFrameNanos { it }
            val f = min((now - last) / 16_666_667f, 3f).coerceAtLeast(0.01f)
            last = now
            if (!down) {
                v += (to - rot) * 0.09f * f
                v *= 0.72f.pow(f)
                rot += v * f
            }
            stretch = min(abs(rot - old) / f * 90f, 20f)
            old = rot
            val goal = min(1f, stretch / 10f + if (down) 0.55f else 0f)
            p += (goal - p) * (1f - 0.85f.pow(f))
            if (rot.roundToInt() != notch) {
                notch = rot.roundToInt()
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } while (down || abs(to - rot) > 0.002f || abs(v) > 0.001f || p > 0.005f)
        rot = to.toFloat()
        p = 0f
        stretch = 0f
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(170.dp), Alignment.Center) {
        val width = minOf(maxWidth - 20.dp, 312.dp)
        val w = width.value
        fun halfW() = 34f + p * 6f + stretch * 0.9f
        fun halfH() = 34f + p * 6f - stretch * 0.25f

        Box(
            Modifier
                .requiredSize(width, 170.dp)
                .semantics {
                    contentDescription = "Menu, ${rodaNames[rodaMod(to)]}"
                    customActions = listOf(
                        CustomAccessibilityAction("Menu berikutnya") { go(to + 1); true },
                        CustomAccessibilityAction("Menu sebelumnya") { go(to - 1); true }
                    )
                }
                .pointerInput(w) {
                    awaitEachGesture {
                        val first = awaitFirstDown()
                        down = true
                        val startX = first.position.x / density
                        val startRot = rot
                        var lastX = startX
                        var lastTime = first.uptimeMillis
                        var speed = 0f
                        var moved = 0f
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            if (!change.pressed) {
                                if (change.uptimeMillis - lastTime > 80) speed = 0f
                                break
                            }
                            val x = change.position.x / density
                            val dt = (change.uptimeMillis - lastTime).coerceAtLeast(1) / 16.67f
                            speed = speed * 0.4f + ((lastX - x) / RODA_PX / dt) * 0.6f
                            lastX = x
                            lastTime = change.uptimeMillis
                            moved = max(moved, abs(x - startX))
                            rot = startRot - (x - startX) / RODA_PX
                            change.consume()
                        }
                        down = false
                        if (moved < 8f) {
                            val k = ((startX - w / 2) / RODA_PX).roundToInt().coerceIn(-2, 2)
                            go(rot.roundToInt() + k)
                        } else {
                            go((rot + speed.coerceIn(-0.25f, 0.25f) * 5f).roundToInt())
                        }
                    }
                }
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= 33 && lens != null) {
                            renderEffect = lens.effect(w, halfW(), halfH(), p, density)
                        }
                    }
            ) {
                // hampir transparan supaya shader menggambar seluruh area
                drawRect(Color(0x01000000))
                scale(density, pivot = Offset.Zero) {
                    if (lens == null) rodaFallback(w, halfW(), halfH())
                    icons.forEachIndexed { i, path ->
                        val dasar = rodaWrap(i - rot)
                        // salinan harus ke dua arah: kalau hanya ke kanan, ikon ujung kiri muncul-hilang saat roda memantul
                        for (putaran in -1..1) {
                            val k = dasar + putaran * 4f
                            if (abs(k) >= 2.3f) continue
                            val a = k * RODA_STEP
                            val near = max(0f, 1f - abs(k))
                            val alpha = ((2.3f - abs(k)) * 2.2f).coerceIn(0f, 1f)
                            val color = if (near > 0.5f) Color.White else Color(0xFFB8B8BC)
                            val cx = w / 2 + sin(a) * RODA_R
                            val cy = RODA_TOP + RODA_R - cos(a) * RODA_R
                            val zoom = (1f + near * 0.12f) * 25f / 24f
                            withTransform({
                                translate(cx, cy)
                                rotate(a * 180f / PI.toFloat(), Offset.Zero)
                                scale(zoom, zoom, Offset.Zero)
                                translate(-12f, -12f)
                            }) {
                                if (near > 0.5f && i == 0) drawPath(path, color, alpha)
                                drawPath(path, color, alpha, Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                    }
                    val n = rot.roundToInt()
                    textPaint.alpha = (max(0f, 1f - abs(rot - n) * 2.5f) * 255).toInt()
                    drawIntoCanvas {
                        it.nativeCanvas.drawText(rodaNames[rodaMod(n)], w / 2, RODA_TOP + 66f, textPaint)
                    }
                }
            }
        }
    }
}
