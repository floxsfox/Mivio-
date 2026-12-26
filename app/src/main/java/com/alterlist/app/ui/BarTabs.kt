package com.alterlist.app.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.R
import com.alterlist.app.ui.bars.bubble.BubbleNavBar
import com.alterlist.app.ui.bars.cairan.CairanPutihBar
import com.alterlist.app.ui.bars.gelembung.GelembungKacaBar
import com.alterlist.app.ui.bars.lensa.LensaBar
import com.alterlist.app.ui.bars.palung.PalungBar
import com.alterlist.app.ui.bars.roda.RodaKacaBar
import com.alterlist.app.ui.bars.sorot.SorotBar

/** Pilihan di Pengaturan > Visualy > Bar tab. Urutan = nilai yang disimpan. */
val BAR_STYLES =
    listOf(
        "Bawaan" to "Bar mengikuti tema aplikasi.",
        "Cari terpisah" to "Bar pendek Beranda, Koleksi, dan Kamu, dengan tombol Cari bulat di kanan.",
        "Sorot" to "Cahaya sorot yang mengikuti tab.",
        "Palung" to "Indikator di dalam ceruk.",
        "Cairan putih" to "Cairan putih yang mengalir antar tab.",
        "Lensa" to "Lensa pembesar di atas ikon.",
        "Gelembung" to "Gelembung yang bisa digeser.",
        "Gelembung kaca" to "Gelembung kaca bening.",
        "Roda kaca" to "Menu berputar seperti roda.",
    )

/** Sorot, Palung, Cairan putih, dan Lensa memakai shader yang baru ada di Android 13. */
fun barSupported(style: Int) = style !in 2..5 || Build.VERSION.SDK_INT >= 33

private const val SCALE = 0.82f

/** Mengecilkan bar secara seragam (termasuk shader) dan membuang ruang kosong atas bawahnya. */
@Composable
private fun Compact(top: Int, bottom: Int, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density * SCALE, density.fontScale)) {
        Box(
            Modifier.clipToBounds().layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                val cut = top.dp.roundToPx()
                layout(p.width, (p.height - cut - bottom.dp.roundToPx()).coerceAtLeast(0)) { p.place(0, -cut) }
            },
        ) { content() }
    }
}

/** Bar pilihan tanpa urusan navigasi. Indeks: 0 Beranda, 1 Cari, 2 Koleksi, 3 Kamu. */
@Composable
fun BarPreview(style: Int, selected: Int, onSelect: (Int) -> Unit, items: List<NavSpec>) {
    if (!barSupported(style)) return
    when (style) {
        1 -> SplitBar(items, selected, onSelect)
        2 -> if (Build.VERSION.SDK_INT >= 33) Compact(28, 10) { SorotBar(selected, onSelect) }
        3 -> if (Build.VERSION.SDK_INT >= 33) Compact(28, 10) { PalungBar(selected, onSelect) }
        4 -> if (Build.VERSION.SDK_INT >= 33) Compact(28, 10) { CairanPutihBar(selected, onSelect) }
        5 -> if (Build.VERSION.SDK_INT >= 33) Compact(28, 10) { LensaBar(selected, onSelect) }
        6 -> Compact(6, 6) { BubbleNavBar(selected, onSelect) }
        7 -> Compact(10, 2) { GelembungKacaBar(selected, onSelect) }
        8 -> Compact(10, 24) { RodaKacaBar(selected, onSelect) }
    }
}

@Composable
fun CustomNav(style: Int, items: List<NavSpec>, selected: Int, onSelect: (Int) -> Unit) {
    // saat membuka halaman di atas tab (selected = -1), sorot tetap di tab terakhir
    var last by remember { mutableIntStateOf(0) }
    LaunchedEffect(selected) { if (selected >= 0) last = selected }
    Box(Modifier.navigationBarsPadding()) {
        BarPreview(style, if (selected >= 0) selected else last, onSelect, items)
    }
}

@Composable
private fun SplitBar(items: List<NavSpec>, selected: Int, onSelect: (Int) -> Unit) {
    val glass = Color(0xF2141416)
    val edge = Color.White.copy(alpha = 0.10f)
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(224.dp).height(56.dp).clip(CircleShape).background(glass).border(1.dp, edge, CircleShape).padding(4.dp)) {
            listOf(0, 2, 3).forEach { i ->
                val on = selected == i
                val fill by animateColorAsState(if (on) Color.White.copy(alpha = 0.14f) else Color.Transparent, label = "tab")
                val tint = if (on) Color.White else Color.White.copy(alpha = 0.6f)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(fill).clickable { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Ic(if (on) items[i].iconActive else items[i].icon, tint = tint, size = 20.dp)
                    Text(items[i].label, style = T.small.copy(fontSize = 11.sp), color = tint, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(if (selected == 1) Color.White else glass)
                .border(1.dp, edge, CircleShape).clickable { onSelect(1) },
            contentAlignment = Alignment.Center,
        ) { Ic(R.drawable.ic_search, tint = if (selected == 1) Color.Black else Color.White, size = 23.dp) }
    }
}
