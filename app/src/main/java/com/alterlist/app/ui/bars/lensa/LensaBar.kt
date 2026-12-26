package com.alterlist.app.ui.bars.lensa

import android.graphics.*
import android.graphics.Canvas as AndroidCanvas
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

private const val LENSA_AGSL = """
uniform shader tex;
uniform float W, dpr, a, b, p;
float cap(float2 q, float2 c, float2 h) {
  float2 d = abs(q - c) - float2(max(h.x - h.y, 0.0), 0.0);
  d.x = max(d.x, 0.0);
  return length(d) - h.y;
}
float blob(float2 q) {
  float s = min(abs(a - b), 40.0);
  return cap(q, float2(a, 80.0), float2(36.0 + p*5.0 + s*0.6, 42.0 + p*3.0 - s*0.18));
}
float4 scene(float2 q) {
  float d = cap(q, float2(W*0.5, 80.0), float2(W*0.5 - 6.0, 32.0));
  float al = clamp(0.5 - d*dpr, 0.0, 1.0);
  float3 col = mix(float3(0.13,0.13,0.145), float3(0.07,0.07,0.08), clamp((q.y-48.0)/64.0, 0.0, 1.0));
  col += smoothstep(2.0, 0.0, -d) * (0.08 + 0.16*clamp((80.0-q.y)/40.0, 0.0, 1.0));
  float4 i = float4(tex.eval(q*dpr));
  return i + float4(col, 1.0)*al*(1.0 - i.a);
}
float3 spec(float x) { return clamp(1.5 - abs(4.0*x - float3(1.0,2.0,3.0)), 0.0, 1.0); }
half4 main(float2 frag) {
  float2 q = frag / dpr;
  float4 o = scene(q);
  float d = blob(q);
  float inside = clamp(0.5 - d*dpr, 0.0, 1.0);
  if (inside > 0.0) {
    float2 n = normalize(float2(blob(q+float2(0.5,0.0)) - blob(q-float2(0.5,0.0)),
                                blob(q+float2(0.0,0.5)) - blob(q-float2(0.0,0.5))) + 0.00001);
    float h = max(dot(n, normalize(float2(0.7,0.7))), 0.0);
    float g = max(dot(n, normalize(float2(-0.7,-0.7))), 0.0);
    float st = min(abs(a - b), 40.0);
    float hx = 36.0 + p*5.0 + st*0.6;
    float hy = 42.0 + p*3.0 - st*0.18;
    float w = hx - hy + sqrt(max(hy*hy - 1024.0, 1.0));
    float x = q.x - a;
    float y = q.y - 80.0;
    float ay = abs(y);
    float u = clamp(x/w, -1.0, 1.0);
    float Y = 32.0 - 7.0*p*(1.0 - u*u);
    float3 col = float3(0.0);
    for (int i = 0; i < 3; i++) {
      float z = 1.14 + 0.025*float(i - 1);
      float sy = ay/z + (32.0 - Y/z)*pow(ay/Y, 4.0);
      float4 sm = scene(float2(a + x/z, 80.0 + sign(y)*sy));
      float3 c = sm.rgb + float3(0.022,0.022,0.03)*(1.0 - sm.a);
      if (i == 0) col.r = c.r; else if (i == 1) col.g = c.g; else col.b = c.b;
    }
    col += 0.3*p*smoothstep(1.7, 0.0, abs(ay - Y)) * (y < 0.0 ? 1.0 : 0.65);
    col += (1.0 - smoothstep(0.4, 1.8, -d)) * (0.16 + 0.7*h*h + 0.55*g*g*g);
    col = mix(col, spec(fract(atan(n.y, n.x)/3.1416 + q.x*0.006)), smoothstep(7.0, 1.0, -d)*(0.08 + 0.25*p));
    o = mix(o, float4(col, 1.0), inside);
  }
  return half4(o);
}
"""

private val lensaIcons = listOf(
    "M3 11.5 12 3.5l9 8h-2.5V20H14v-5.5h-4V20H5.5v-8.5z",
    "M3.5 10.5a7 7 0 1 0 14 0 7 7 0 1 0-14 0M16 16l5 5",
    "M4 4v16M10 4v16M15 4.5l5 15",
    "M8 8a4 4 0 1 0 8 0 4 4 0 1 0-8 0M4.5 20c0-4 3.3-6 7.5-6s7.5 2 7.5 6"
)

private class LensaState {
    var a by mutableFloatStateOf(-1f)
    var b by mutableFloatStateOf(-1f)
    var p by mutableFloatStateOf(0f)
    var width by mutableFloatStateOf(0f)
    var va = 0f
    var drag: Float? = null
    var bitmap: Bitmap? = null
    var texture: BitmapShader? = null
    val slot get() = (width - 32f) / 4f
    fun center(i: Int) = 16f + slot * (i + 0.5f)

    fun step(selected: Int) {
        val to = drag ?: center(selected)
        if (a < 0f) { a = to; b = to }
        va = (va + (to - a) * 0.13f) * 0.68f
        a = if (abs(va) < 0.01f && abs(to - a) < 0.05f) to else a + va
        b = if (abs(a - b) < 0.05f) a else b + (a - b) * 0.22f
        val target = if (drag != null) 1f else min(1f, abs(va) / 9f)
        p = if (abs(target - p) < 0.003f) target else p + (target - p) * 0.15f
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun LensaBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val state = remember { LensaState() }
    val shader = remember { RuntimeShader(LENSA_AGSL) }
    val paint = remember { Paint().apply { this.shader = shader } }
    val pen = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val paths = remember { lensaIcons.map { PathParser().parsePathString(it).toPath().asAndroidPath() } }

    // langkah tetap 60 fps, jadi kecepatan sama di layar 90/120 Hz
    LaunchedEffect(Unit) {
        var last = 0L
        var acc = 0f
        while (true) withFrameNanos { now ->
            if (last != 0L) acc += min((now - last) / 1e9f, 0.1f)
            last = now
            while (acc >= 1f / 60f) {
                if (state.width > 0f) state.step(current)
                acc -= 1f / 60f
            }
        }
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(130.dp)
            .onSizeChanged { state.width = it.width / density }
            .pointerInput(Unit) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    var picked = current
                    while (change.pressed) {
                        val x = change.position.x / density
                        state.drag = x.coerceIn(state.center(0), state.center(3))
                        val i = ((x - 16f) / state.slot).toInt().coerceIn(0, 3)
                        if (i != picked) {
                            picked = i
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            select(i)
                        }
                        change.consume()
                        change = awaitPointerEvent().changes.firstOrNull { it.id == change.id } ?: break
                    }
                    state.drag = null
                }
            }
    ) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 0 || h <= 0 || state.a < 0f) return@Canvas
        var bmp = state.bitmap
        if (bmp == null || bmp.width != w || bmp.height != h) {
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            state.bitmap = bmp
            state.texture = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        bmp.eraseColor(0)
        val c = AndroidCanvas(bmp)
        c.scale(density, density)
        paths.forEachIndexed { i, path ->
            val x = state.center(i)
            val near = (1f - abs(state.a - x) / state.slot).coerceAtLeast(0f)
            c.save()
            c.translate(x, 80f)
            c.scale(1f + near * 0.12f, 1f + near * 0.12f)
            c.translate(-12f, -12f)
            pen.color = if (near > 0.5f) Color.WHITE else Color.rgb(157, 158, 168)
            if (near > 0.5f && i == 0) {
                pen.style = Paint.Style.FILL
                c.drawPath(path, pen)
            }
            pen.style = Paint.Style.STROKE
            c.drawPath(path, pen)
            c.restore()
        }
        shader.setInputShader("tex", state.texture!!)
        shader.setFloatUniform("W", state.width)
        shader.setFloatUniform("dpr", density)
        shader.setFloatUniform("a", state.a)
        shader.setFloatUniform("b", state.b)
        shader.setFloatUniform("p", state.p)
        drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
    }
}
