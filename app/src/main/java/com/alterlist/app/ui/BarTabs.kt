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

/** Ukuran asli tiap bar (tidak diskala): lebar dibatasi agar ikon tidak berjauhan, ruang kosong atas dipangkas. */
@Composable
private fun Frame(top: Int, bottom: Int, width: Int, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.widthIn(max = width.dp).clipToBounds().layout { measurable, constraints ->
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
        2 -> if (Build.VERSION.SDK_INT >= 33) Frame(34, 8, 304) { SorotBar(selected, onSelect) }
        3 -> if (Build.VERSION.SDK_INT >= 33) Frame(14, 8, 304) { PalungBar(selected, onSelect) }
        4 -> if (Build.VERSION.SDK_INT >= 33) Frame(34, 8, 304) { CairanPutihBar(selected, onSelect) }
        5 -> if (Build.VERSION.SDK_INT >= 33) Frame(34, 8, 304) { LensaBar(selected, onSelect) }
        6 -> Frame(8, 8, 360) { BubbleNavBar(selected, onSelect) }
        7 -> Frame(4, 2, 332) { GelembungKacaBar(selected, onSelect) }
        8 -> Frame(12, 22, 332) { RodaKacaBar(selected, onSelect) }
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
    val short = listOf(0, 2, 3)
    val three = remember { short.map { items[it] } }
    Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        // bar bawaan Mivio (lengkap dengan indikator cairnya), hanya berisi tiga tab
        Box(Modifier.weight(1f)) { MivioNav(three, short.indexOf(selected), { onSelect(short[it]) }) }
        Box(
            Modifier.offset(x = (-14).dp).navigationBarsPadding().size(64.dp).clip(CircleShape)
                .background(Color(0xF21A1A1C))
                .background(if (selected == 1) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                .border(1.dp, Color.White.copy(alpha = if (selected == 1) 0.55f else 0.14f), CircleShape)
                .clickable { onSelect(1) },
            contentAlignment = Alignment.Center,
        ) { Ic(R.drawable.ic_search, tint = Color.White, size = 26.dp) }
    }
}
