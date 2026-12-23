package com.alterlist.app.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Liquid glass: lensa kaca cair yang MEMBELOKKAN isi di belakangnya (refraksi), bukan memburamkan atau mewarnainya.
 *
 * Resepnya dipelajari dari proyek Kyant0/AndroidLiquidGlass (Apache License 2.0, Copyright 2025 Kyant),
 * https://github.com/Kyant0/AndroidLiquidGlass : jarak bertanda (SDF) ke tepi persegi bulat, lalu titik sampel
 * digeser sepanjang gradien SDF dengan kurva lingkaran (circleMap), sehingga isi hanya melengkung di pinggir
 * lensa dan tetap tajam di tengahnya. Kilau tepi (highlight) memakai gradien SDF yang sama.
 * Dua shader di bawah ini disalin dari proyek itu (tanpa varian dispersi warna supaya tidak ada pinggiran warna-warni).
 *
 * Android 13+ memakai AGSL; di bawahnya lensa menjadi kaca bening polos dengan tepi bercahaya (tanpa pembiasan).
 */

private const val ROUNDED_RECT_SDF = """
float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}"""

private const val LENS_AGSL = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

$ROUNDED_RECT_SDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}"""

private const val HIGHLIGHT_AGSL = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;

$ROUNDED_RECT_SDF

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    return color * intensity;
}"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LensShaders(val refraction: RuntimeShader, val highlight: RuntimeShader)

/** Null bila AGSL ditolak perangkat (jatuh ke kaca bening polos). */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createLensShaders(): LensShaders? =
    runCatching { LensShaders(RuntimeShader(LENS_AGSL), RuntimeShader(HIGHLIGHT_AGSL)) }.getOrNull()

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lensEffect(shader: RuntimeShader, w: Float, h: Float, radius: Float, refractionHeight: Float, refractionAmount: Float): androidx.compose.ui.graphics.RenderEffect {
    shader.setFloatUniform("size", w, h)
    shader.setFloatUniform("offset", 0f, 0f)
    shader.setFloatUniform("cornerRadii", radius, radius, radius, radius)
    shader.setFloatUniform("refractionHeight", refractionHeight)
    // negatif: titik sampel ditarik ke dalam, jadi isi tampak membulat dan sedikit membesar di tepi lensa
    shader.setFloatUniform("refractionAmount", -refractionAmount)
    shader.setFloatUniform("depthEffect", 0f)
    return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
}

private class LensCache {
    var w = -1f
    var h = -1f
    var refractionHeight = -1f
}

/**
 * Menggambar lensa kaca cair di atas elemen ini. [source] adalah layer berisi hal yang dibiaskan (mis. ikon tab) dalam
 * koordinatnya sendiri, dan [sourceOffset] posisi lensa ini di dalam layer itu (dibaca saat menggambar, jadi aman dianimasikan).
 * Bentuknya kapsul. Isi layer digambar ulang di dalam lensa dengan tepi yang membengkok, ditambah selaput tipis putih
 * dan kilau di tepi.
 */
@Composable
internal fun Modifier.liquidLens(
    source: GraphicsLayer,
    sourceOffset: () -> Offset,
    refractionHeight: Dp = 16.dp,
    refractionAmount: Dp = 18.dp,
): Modifier {
    val lensLayer = rememberGraphicsLayer()
    val shaders = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createLensShaders() else null }
    val cache = remember { LensCache() }
    return this.drawWithContent {
        val w = size.width
        val h = size.height
        if (w < 2f || h < 2f) return@drawWithContent
        val radius = minOf(w, h) / 2f
        val o = sourceOffset()
        lensLayer.record { translate(-o.x, -o.y) { drawLayer(source) } }
        if (shaders != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val rh = refractionHeight.toPx()
            // efek dibuat ulang hanya saat ukuran lensa berubah (angkat/turun saat disentuh), bukan setiap frame geser
            if (cache.w != w || cache.h != h || cache.refractionHeight != rh) {
                cache.w = w
                cache.h = h
                cache.refractionHeight = rh
                lensLayer.renderEffect = lensEffect(shaders.refraction, w, h, radius, rh, refractionAmount.toPx())
            }
        }
        val capsule = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(radius))) }
        clipPath(capsule) {
            drawLayer(lensLayer)
            // selaput kaca: sangat tipis, hanya agar lensa terbaca sebagai benda bening
            drawRect(Color.White.copy(alpha = 0.05f))
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent), startY = 0f, endY = h * 0.65f))
        }
        // kilau tepi: terang di sisi yang menghadap cahaya (kiri atas dan kanan bawah), memudar di sisi lain
        val rim = 1.3.dp.toPx()
        if (shaders != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hl = shaders.highlight
            hl.setFloatUniform("size", w, h)
            hl.setFloatUniform("cornerRadii", radius, radius, radius, radius)
            hl.setColorUniform("color", android.graphics.Color.argb(205, 255, 255, 255))
            hl.setFloatUniform("angle", (Math.PI / 4.0).toFloat())
            hl.setFloatUniform("falloff", 1.5f)
            drawRoundRect(
                brush = ShaderBrush(hl),
                topLeft = Offset(rim / 2f, rim / 2f),
                size = Size(w - rim, h - rim),
                cornerRadius = CornerRadius(radius - rim / 2f),
                style = Stroke(rim),
            )
        } else {
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.35f))),
                topLeft = Offset(rim / 2f, rim / 2f),
                size = Size(w - rim, h - rim),
                cornerRadius = CornerRadius(radius - rim / 2f),
                style = Stroke(rim),
            )
        }
    }
}
