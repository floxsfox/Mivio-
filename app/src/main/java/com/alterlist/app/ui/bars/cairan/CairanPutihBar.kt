package com.alterlist.app.ui.bars.cairan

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

private const val CAIRAN_AGSL = """
uniform shader tex;
uniform float W, dpr, a, b;
float cap(float2 q, float2 c, float2 h) {
  float2 d = abs(q - c) - float2(max(h.x - h.y, 0.0), 0.0);
  d.x = max(d.x, 0.0);
  return length(d) - h.y;
}
float smin(float x, float y, float k) {
  float h = clamp(0.5 + 0.5*(y - x)/k, 0.0, 1.0);
  return mix(y, x, h) - k*h*(1.0 - h);
}
float blob(float2 q) {
  return smin(cap(q, float2(a, 80.0), float2(30.0, 25.0)), length(q - float2(b, 80.0)) - 15.0, 22.0);
}
float4 scene(float2 q) {
  float d = cap(q, float2(W*0.5, 80.0), float2(W*0.5 - 6.0, 32.0));
  float al = clamp(0.5 - d*dpr, 0.0, 1.0);
  float3 col = mix(float3(0.13,0.13,0.145), float3(0.07,0.07,0.08), clamp((q.y-48.0)/64.0, 0.0, 1.0));
  col += smoothstep(2.0, 0.0, -d) * (0.08 + 0.16*clamp((80.0-q.y)/40.0, 0.0, 1.0));
  float4 i = float4(tex.eval(q*dpr));
  return i + float4(col, 1.0)*al*(1.0 - i.a);
}
half4 main(float2 frag) {
  float2 q = frag / dpr;
  float4 o = scene(q);
  float d = blob(q);
  float inside = clamp(0.5 - d*dpr, 0.0, 1.0);
  if (inside > 0.0) {
    float3 col = float3(0.96 - 0.07*smoothstep(55.0, 105.0, q.y));
    col = mix(col, float3(1.0), smoothstep(3.0, 0.0, -d));
    col = mix(col, float3(0.04), float(tex.eval(q*dpr).a));
    o = mix(o, float4(col, 1.0), inside);
  }
  return half4(o);
}
"""

private val cairanIcons = listOf(
    "M3 11.5 12 3.5l9 8h-2.5V20H14v-5.5h-4V20H5.5v-8.5z",
    "M3.5 10.5a7 7 0 1 0 14 0 7 7 0 1 0-14 0M16 16l5 5",
    "M4 4v16M10 4v16M15 4.5l5 15",
    "M8 8a4 4 0 1 0 8 0 4 4 0 1 0-8 0M4.5 20c0-4 3.3-6 7.5-6s7.5 2 7.5 6"
)

private class CairanState {
    var a by mutableFloatStateOf(-1f)
    var b by mutableFloatStateOf(-1f)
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
        b = if (abs(a - b) < 0.05f) a else b + (a - b) * 0.12f
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CairanPutihBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val state = remember { CairanState() }
    val shader = remember { RuntimeShader(CAIRAN_AGSL) }
    val paint = remember { Paint().apply { this.shader = shader } }
    val pen = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val paths = remember { cairanIcons.map { PathParser().parsePathString(it).toPath().asAndroidPath() } }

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
        drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
    }
}
