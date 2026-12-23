package com.alterlist.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.alterlist.app.mochy.ChromeShadow
import com.alterlist.app.mochy.FrostedChromeGlass
import com.alterlist.app.mochy.GlassState
import com.alterlist.app.mochy.LocalGlassState
import com.alterlist.app.mochy.NavPillState
import com.alterlist.app.mochy.NavRowPadding
import com.alterlist.app.mochy.drawChromeOutline
import com.alterlist.app.mochy.navPillDrag
import com.alterlist.app.mochy.press3D
import com.alterlist.app.mochy.rememberNavPill
import kotlin.math.roundToInt

/**
 * Bar navigasi Mivio.
 *
 * Badan bar: kaca beku gelap dari Mochy (FrostedChromeGlass), garis tipis di tepi, bayangan halus, miring sedikit saat ditekan.
 * Penanda tab terpilih: lensa liquid glass (lihat LiquidLens.kt) yang meluncur dengan fisika pill Mochy (NavPill): memanjang
 * menuju tab baru, terangkat saat disentuh, dan bisa diseret. Ikon di dalam lensa dibiaskan di tepinya, bukan diberi warna.
 * Tidak ada warna sampul, cahaya neon, atau tepi warna-warni.
 */
@Composable
internal fun MivioNav(items: List<NavSpec>, selected: Int, onSelect: (Int) -> Unit) {
    val glassState = LocalGlassState.current ?: remember { GlassState() }
    val tabCount = items.size
    val pill = rememberNavPill(selected)
    val density = LocalDensity.current
    val glassPill = remember(pill, tabCount, density) {
        { bar: Size -> pill.forGlass(bar, with(density) { NavRowPadding.toPx() }, tabCount, density) }
    }
    val shape = RoundedCornerShape(50)
    // ikon tab direkam ke satu layer; lensa menggambar ulang layer itu dengan tepi yang membengkok
    val tabsLayer = rememberGraphicsLayer()
    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    Box(Modifier.navigationBarsPadding()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
                .height(64.dp)
                .press3D(maxTilt = 4f, pressedScale = 0.985f)
                .dropShadow(shape, ChromeShadow)
                .clip(shape)
                .drawWithContent {
                    drawContent()
                    drawChromeOutline(Offset.Zero, size, cornerRadius = size.height / 2f)
                },
        ) {
            FrostedChromeGlass(
                state = glassState,
                pureBlack = false,
                accentWash = null,
                modifier = Modifier.fillMaxSize(),
                pill = glassPill,
            )
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = NavRowPadding)
                    .onSizeChanged { rowSize = it }
                    .drawWithContent {
                        tabsLayer.record { this@drawWithContent.drawContent() }
                        // di bawah lensa, ikon asli dilubangi supaya hanya salinan yang dibiaskan yang terlihat (tidak dobel)
                        val g = lensRect(pill, size, tabCount, this)
                        if (g == null) {
                            drawLayer(tabsLayer)
                        } else {
                            val hole = Path().apply { addRoundRect(RoundRect(g, CornerRadius(g.height / 2f))) }
                            clipPath(hole, ClipOp.Difference) { drawLayer(tabsLayer) }
                        }
                    }
                    .navPillDrag(pill, tabCount, selected) { onSelect(it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { i, item ->
                    val on = i == selected
                    Box(
                        Modifier.weight(1f).fillMaxHeight().bounceClick { onSelect(i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Ic(
                            if (on) item.iconActive else item.icon,
                            tint = Color.White.copy(alpha = if (on) 1f else 0.72f),
                            size = 24.dp,
                        )
                    }
                }
            }
            // lensa kaca cair: mengikuti pill Mochy, digambar di atas baris ikon
            Box(Modifier.fillMaxSize().padding(horizontal = NavRowPadding)) {
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val g = lensRect(pill, Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()), tabCount, this)
                            if (g == null) {
                                layout(constraints.maxWidth, constraints.maxHeight) {}
                            } else {
                                val placeable = measurable.measure(
                                    Constraints.fixed(g.width.roundToInt().coerceAtLeast(1), g.height.roundToInt().coerceAtLeast(1)),
                                )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(g.left.roundToInt(), g.top.roundToInt())
                                }
                            }
                        }
                        .liquidLens(tabsLayer, {
                            lensRect(pill, Size(rowSize.width.toFloat(), rowSize.height.toFloat()), tabCount, density)?.topLeft ?: Offset.Zero
                        }),
                )
            }
        }
    }
}

/** Posisi lensa di dalam baris tab (px): ukuran pill Mochy, sedikit membesar saat terangkat oleh jari. Null bila pill disembunyikan. */
private fun lensRect(pill: NavPillState, rowSize: Size, tabCount: Int, density: Density): Rect? {
    val r = pill.rect(rowSize, tabCount, density) ?: return null
    val grow = pill.lift.value * with(density) { 3.dp.toPx() }
    return Rect(r.left - grow, r.top - grow, r.right + grow, r.bottom + grow)
}
