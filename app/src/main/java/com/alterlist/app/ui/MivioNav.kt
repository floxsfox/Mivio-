package com.alterlist.app.ui

import android.view.View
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
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.alterlist.app.mochy.ChromeShadow
import com.alterlist.app.mochy.FrostedChromeGlass
import com.alterlist.app.mochy.GlassState
import com.alterlist.app.mochy.LocalGlassState
import com.alterlist.app.mochy.drawChromeOutline
import com.alterlist.app.pill.MivioPillBar
import kotlinx.coroutines.delay

/** Benar bila layar penuh (pemutar) menutupi bar navigasi; lapisan OpenGL-nya harus disembunyikan karena View selalu digambar di atas Compose. */
val LocalNavCovered = compositionLocalOf { false }

/**
 * Bar navigasi Mivio.
 *
 * Badan bar: kaca beku gelap dari Mochy (FrostedChromeGlass), garis tipis di tepi, bayangan halus.
 * Ikon dan lensa kaca aktif: lapisan OpenGL dari LiquidGlass.zip (pill/MivioPillBar): lensa meluncur, memanjang, terangkat saat
 * disentuh, dan membiaskan ikon di dalamnya. Bila OpenGL gagal di perangkat, ikon biasa dipakai.
 * Tidak ada warna sampul, cahaya neon, atau tepi warna-warni.
 */
@Composable
internal fun MivioNav(items: List<NavSpec>, selected: Int, onSelect: (Int) -> Unit) {
    val glassState = LocalGlassState.current ?: remember { GlassState() }
    val covered = LocalNavCovered.current
    var glGagal by remember { mutableStateOf(false) }
    // sembunyi setelah pemutar selesai naik, tampil kembali setelah pemutar hampir selesai turun (View selalu di atas Compose)
    var tersembunyi by remember { mutableStateOf(covered) }
    LaunchedEffect(covered) {
        delay(if (covered) 360L else 260L)
        tersembunyi = covered
    }
    val pilih by rememberUpdatedState(onSelect)
    val tabs = remember(items) { items.map { MivioPillBar.Tab(it.icon, it.iconActive) } }
    val shape = RoundedCornerShape(50)
    Box(Modifier.navigationBarsPadding()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
                .height(64.dp)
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
            )
            // Slot per tab: dipakai untuk aksesibilitas (TalkBack) dan, bila OpenGL gagal, menampilkan ikon biasa.
            Row(Modifier.fillMaxSize().padding(horizontal = MivioPillBar.PADDING.dp)) {
                items.forEachIndexed { i, item ->
                    val on = i == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                contentDescription = item.label
                                role = Role.Tab
                                onClick(label = item.label) {
                                    pilih(i)
                                    true
                                }
                            }
                            .then(if (glGagal) Modifier.bounceClick { pilih(i) } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (glGagal) {
                            Ic(
                                if (on) item.iconActive else item.icon,
                                tint = Color.White.copy(alpha = if (on) 1f else 0.72f),
                                size = 24.dp,
                            )
                        }
                    }
                }
            }
        }
        // lapisan ikon + lensa: selebar bar, setinggi 96dp, terpusat pada bar (lensa boleh keluar 16dp di atas dan bawah)
        if (!glGagal) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 24.dp)
                    .align(Alignment.TopCenter)
                    .height(80.dp),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx -> MivioPillBar(ctx) },
                    modifier = Modifier.fillMaxWidth().requiredHeight(96.dp),
                    update = { v ->
                        v.saatDipilih = { i -> pilih(i) }
                        v.saatGagal = { glGagal = true }
                        v.pasangTab(tabs)
                        v.aturAktif(selected)
                        v.visibility = if (tersembunyi) View.INVISIBLE else View.VISIBLE
                    },
                )
            }
        }
    }
}
