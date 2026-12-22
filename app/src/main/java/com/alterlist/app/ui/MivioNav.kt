package com.alterlist.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.alterlist.app.mochy.ChromeShadow
import com.alterlist.app.mochy.FrostedChromeGlass
import com.alterlist.app.mochy.GlassState
import com.alterlist.app.mochy.LocalGlassState
import com.alterlist.app.mochy.NavRowPadding
import com.alterlist.app.mochy.drawChromeOutline
import com.alterlist.app.mochy.navHighlight
import com.alterlist.app.mochy.navPillDrag
import com.alterlist.app.mochy.press3D
import com.alterlist.app.mochy.rememberNavPill

/**
 * Bar navigasi Mivio: pill kaca gelap dari Mochy.
 *
 * Susunannya mengikuti AppNavigationBar Mochy (ui/component/AppNavigation.kt): kaca beku gelap (FrostedChromeGlass), garis tipis di tepi,
 * bayangan halus, pill yang menyorot tab terpilih dan bisa diseret, dan miring sedikit saat ditekan (press3D).
 * Tidak ada lagi warna sampul album di sini: cahaya, tepi berputar, dan penanda berwarna sampul versi lama dihapus.
 * Ikon saja tanpa teks, seperti di Mochy.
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
    val rainbow = rememberRainbowPhase()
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
                    // tepi pelangi tipis seperti dispersi cahaya di tepi kaca bening (kode Mivio, lihat RainbowGlass.kt)
                    drawRainbowRim(rainbow.value, size.height / 2f)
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
                    .navHighlight(pill, tabCount)
                    .navPillDrag(pill, tabCount, selected) { onSelect(it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { i, item ->
                    val on = i == selected
                    Box(
                        Modifier.weight(1f).fillMaxHeight().bounceClick { onSelect(i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) {
                            // cahaya neon di belakang ikon aktif, dan bayangan cyan/magenta tipis di tepi ikon (dispersi warna)
                            val glow = AlterColors.Red
                            Canvas(Modifier.size(52.dp)) {
                                drawCircle(
                                    Brush.radialGradient(listOf(glow.copy(alpha = 0.38f), Color.Transparent)),
                                    radius = size.minDimension / 2f,
                                )
                            }
                            Ic(item.iconActive, Modifier.offset(x = (-1).dp), tint = Color(0xFF00E5FF).copy(alpha = 0.55f), size = 24.dp)
                            Ic(item.iconActive, Modifier.offset(x = 1.dp), tint = Color(0xFFFF3DCB).copy(alpha = 0.40f), size = 24.dp)
                        }
                        Ic(
                            if (on) item.iconActive else item.icon,
                            tint = Color.White.copy(alpha = if (on) 1f else 0.7f),
                            size = 24.dp,
                        )
                    }
                }
            }
        }
    }
}
