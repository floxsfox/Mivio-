package com.alterlist.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SweepGradientShader
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.AlterApp
import kotlinx.coroutines.launch

/**
 * Bar bawah gaya Mivio: kaca melayang dengan cahaya berwarna dari sampul lagu, tepi bercahaya yang berputar pelan,
 * dan indikator "cair" yang meregang saat berpindah tab (tepi depan menyusul lebih cepat dari tepi belakang).
 */
@Composable
internal fun MivioNav(items: List<NavSpec>, selected: Int, onSelect: (Int) -> Unit) {
    val app = AlterApp.instance
    val player by app.player.state.collectAsState()
    val song = player.current
    val palette = rememberCoverPalette(song?.let { overlayArt(it) })
    // warna cahaya mengikuti sampul; sebelum ada lagu dipakai perak dingin
    val c1 = if (song != null) palette.primary else Color(0xFFC3C8D2)
    val c2 = if (song != null) palette.secondary else Color(0xFF8E97A8)

    val spin by rememberInfiniteTransition(label = "mivioRim").animateFloat(
        0f,
        360f,
        infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "spin",
    )

    val n = items.size.coerceAtLeast(1)
    val startEdge = remember { Animatable(selected.coerceAtLeast(0).toFloat()) }
    val endEdge = remember { Animatable(selected.coerceAtLeast(0) + 1f) }
    LaunchedEffect(selected) {
        if (selected < 0) return@LaunchedEffect
        val t = selected.toFloat()
        val right = t >= startEdge.value
        val fast = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)
        val slow = spring<Float>(dampingRatio = 0.9f, stiffness = 190f)
        launch { startEdge.animateTo(t, if (right) slow else fast) }
        launch { endEdge.animateTo(t + 1f, if (right) fast else slow) }
    }

    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
        val capsule = RoundedCornerShape(36.dp)
        Box(Modifier.fillMaxWidth().height(66.dp)) {
            // cahaya berwarna di belakang kaca, menjalar keluar dari tepi bawah
            Canvas(Modifier.matchParentSize()) {
                val a = 0.40f
                val r1 = size.width * 0.42f
                val p1 = Offset(size.width * 0.28f, size.height)
                drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = a), Color.Transparent), center = p1, radius = r1), r1, p1)
                val r2 = size.width * 0.40f
                val p2 = Offset(size.width * 0.74f, size.height)
                drawCircle(Brush.radialGradient(listOf(c2.copy(alpha = a), Color.Transparent), center = p2, radius = r2), r2, p2)
            }
            // badan kaca
            Box(Modifier.matchParentSize().glassPanel(capsule, strength = 1.1f))
            // tepi bercahaya yang berputar
            Canvas(Modifier.matchParentSize()) {
                val sw = 1.6.dp.toPx()
                val colors = listOf(c1.copy(alpha = 0.95f), Color.White.copy(alpha = 0.10f), c2.copy(alpha = 0.95f), Color.White.copy(alpha = 0.10f), c1.copy(alpha = 0.95f))
                val brush =
                    object : ShaderBrush() {
                        override fun createShader(size: Size): Shader {
                            val shader = SweepGradientShader(Offset(size.width / 2f, size.height / 2f), colors, null)
                            val m = android.graphics.Matrix()
                            m.setRotate(spin, size.width / 2f, size.height / 2f)
                            shader.setLocalMatrix(m)
                            return shader
                        }
                    }
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(sw / 2f, sw / 2f),
                    size = Size(size.width - sw, size.height - sw),
                    cornerRadius = CornerRadius(size.height / 2f),
                    style = Stroke(sw),
                )
            }
            // indikator cair
            Canvas(Modifier.matchParentSize()) {
                val slot = size.width / n
                val s = startEdge.value
                val e = endEdge.value
                val stretch = (e - s - 1f).coerceAtLeast(0f)
                val pad = 6.dp.toPx()
                val inset = 7.dp.toPx() + stretch * 3.dp.toPx()
                val left = s * slot + pad
                val right = e * slot - pad
                if (right > left) {
                    val top = inset
                    val bottom = size.height - inset
                    val tl = Offset(left, top)
                    val sz = Size(right - left, bottom - top)
                    val r = CornerRadius((bottom - top) / 2f)
                    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.08f)), startY = top, endY = bottom), tl, sz, r)
                    drawRoundRect(Brush.horizontalGradient(listOf(c1.copy(alpha = 0.32f), c2.copy(alpha = 0.32f)), startX = left, endX = right), tl, sz, r)
                    drawRoundRect(Color.White.copy(alpha = 0.40f), tl, sz, r, style = Stroke(1.dp.toPx()))
                }
            }
            // ikon dan label
            Row(Modifier.matchParentSize()) {
                items.forEachIndexed { i, item ->
                    val on = i == selected
                    Column(
                        Modifier.weight(1f).fillMaxHeight().bounceClick { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Ic(if (on) item.iconActive else item.icon, tint = if (on) Color.White else AlterColors.Sub, size = 24.dp)
                        Text(
                            item.label,
                            style = T.tiny.copy(fontSize = 10.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                            color = if (on) Color.White else AlterColors.Sub,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
