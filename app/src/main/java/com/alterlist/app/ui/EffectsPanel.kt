package com.alterlist.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.fx.AudioFx
import com.alterlist.app.fx.FxPreset
import com.alterlist.app.fx.SpatialMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private enum class FxTab(val label: String) { PRESET("Preset"), SPATIAL("3D & 8D"), REVERB("Reverb & Tempo"), COLOR("Efek lain"), EQ("Equalizer") }

private class PresetStyle(val icon: Int, val tagline: String, val a: Color, val b: Color)

private fun styleOf(p: FxPreset): PresetStyle =
    when (p) {
        FxPreset.NORMAL -> PresetStyle(R.drawable.ic_music_note, "Suara asli, tanpa efek", Color(0xFF3A3A3F), Color(0xFF232326))
        FxPreset.SLOWED -> PresetStyle(R.drawable.ic_timer, "Lebih pelan dan dalam", Color(0xFF2B4C7E), Color(0xFF162338))
        FxPreset.SLOWED_REVERB -> PresetStyle(R.drawable.ic_wave, "Pelan dengan ruang luas", Color(0xFF5A3E8F), Color(0xFF241A3C))
        FxPreset.REVERB -> PresetStyle(R.drawable.ic_wave, "Gema lembut seperti aula", Color(0xFF7A3E7A), Color(0xFF301A30))
        FxPreset.SPED_UP -> PresetStyle(R.drawable.ic_next, "Lebih cepat dan ceria", Color(0xFFB5651D), Color(0xFF3F250A))
        FxPreset.SURROUND_3D -> PresetStyle(R.drawable.ic_cube, "Suara melebar ke samping", Color(0xFF117A74), Color(0xFF08312F))
        FxPreset.CONCERT_3D -> PresetStyle(R.drawable.ic_cube, "Seperti duduk di aula konser", Color(0xFF1B6E9C), Color(0xFF0A2A3D))
        FxPreset.AUDIO_8D -> PresetStyle(R.drawable.ic_orbit, "Suara berputar di kepalamu", Color(0xFFC2410C), Color(0xFF3A1505))
        FxPreset.SLOWED_8D -> PresetStyle(R.drawable.ic_orbit, "Pelan, berputar, berreverb", Color(0xFF9D2B6B), Color(0xFF330C22))
        FxPreset.LONELY -> PresetStyle(R.drawable.ic_wave, "Sepi, teredam, bergema jauh", Color(0xFF3F5C7A), Color(0xFF16222E))
        FxPreset.LOFI -> PresetStyle(R.drawable.ic_music_note, "Kasar hangat seperti kaset tua", Color(0xFF8A6A3C), Color(0xFF2E2310))
        FxPreset.LOUDNESS -> PresetStyle(R.drawable.ic_next, "Lebih tebal dan keras", Color(0xFF9C2F2F), Color(0xFF331010))
    }

/**
 * Panel efek suara (menu "Kustom"): preset siap pakai, audio spasial 3D dan 8D dengan pratinjau animasi,
 * reverb dan tempo, serta equalizer 5 pita. Semua bekerja di lagu YouTube, unduhan, maupun musik lokal.
 */
@Composable
fun EffectsSheet(onDismiss: () -> Unit) {
    val fx by AudioFx.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(FxTab.PRESET) }
    var naming by androidx.compose.runtime.remember { mutableStateOf(false) }
    if (naming) {
        SavePresetDialog(onDismiss = { naming = false }) { name ->
            AudioFx.saveCustomPreset(name)
            naming = false
            tab = FxTab.PRESET
        }
    }
    BottomSheetDialog(onDismiss) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Efek suara", style = T.hero)
                Text(
                    if (fx.isNormal) "Mati" else (fx.preset?.label ?: "Kustom"),
                    style = T.small,
                    color = if (fx.isNormal) AlterColors.Sub else AlterColors.RedSoft,
                )
            }
            if (!fx.isNormal) {
                Text(
                    "Simpan",
                    style = T.small.copy(fontWeight = FontWeight.Bold),
                    color = AlterColors.OnAccent,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(AlterColors.Red).bounceClick { naming = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "Reset",
                style = T.small.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(AlterColors.Surface3).bounceClick { AudioFx.reset() }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.width(6.dp))
            IconBtn(R.drawable.ic_close, onDismiss)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FxTab.entries.forEach { t -> AlterChip(t.label, tab == t, { tab = t }) }
        }
        Crossfade(targetState = tab, label = "fxTab") { current ->
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                when (current) {
                    FxTab.PRESET -> {
                        PresetGrid(fx.preset)
                        CustomPresetSection(fx) { naming = true }
                    }
                    FxTab.SPATIAL -> SpatialTab(fx.spatial, fx.depth, fx.orbit, fx.orbitSeconds)
                    FxTab.REVERB -> ReverbTab()
                    FxTab.COLOR -> ColorTab()
                    FxTab.EQ -> EqualizerContent()
                }
            }
        }
    }
}

@Composable
private fun PresetGrid(selected: FxPreset?) {
    FxPreset.entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { p -> PresetCard(p, p == selected, Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun PresetCard(p: FxPreset, selected: Boolean, modifier: Modifier) {
    val st = styleOf(p)
    // kartu netral gelap tanpa gradasi warna-warni: terpilih ditandai garis putih tipis dan permukaan sedikit lebih terang
    val border by animateColorAsState(if (selected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.06f), label = "presetBorder")
    val fill by animateColorAsState(if (selected) Color(0xFF212125) else Color(0xFF151517), label = "presetFill")
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .height(104.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, border, shape)
            .bounceClick { AudioFx.applyPreset(p) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(st.icon, tint = if (selected) Color.White else Color(0xFFB4B4BA), size = 22.dp)
            Spacer(Modifier.weight(1f))
            if (selected) Ic(R.drawable.ic_check, tint = Color.White, size = 18.dp)
        }
        Spacer(Modifier.weight(1f))
        Text(p.label, style = T.title.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
        Text(st.tagline, style = T.tiny, color = Color(0xFF8E8E94), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun SpatialTab(mode: SpatialMode, depth: Float, orbit: Float, orbitSeconds: Float) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SpatialMode.entries.forEach { m ->
            val on = m == mode
            val icon =
                when (m) {
                    SpatialMode.OFF -> R.drawable.ic_music_note
                    SpatialMode.WIDE_3D -> R.drawable.ic_cube
                    SpatialMode.ORBIT_8D -> R.drawable.ic_orbit
                }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) AlterColors.Red else AlterColors.Surface3)
                    .bounceClick { AudioFx.setSpatial(m) }
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Ic(icon, tint = Color.White, size = 26.dp)
                Spacer(Modifier.height(6.dp))
                Text(if (m == SpatialMode.OFF) "Mati" else m.label, style = T.title.copy(fontWeight = FontWeight.Bold), color = Color.White)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    SpatialStage(mode, depth, orbitSeconds, Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF151518)))
    if (mode != SpatialMode.OFF) {
        Spacer(Modifier.height(8.dp))
        EffectSlider("Kekuatan efek", "${(depth * 100).toInt()}%", depth) { AudioFx.setDepth(it) }
        if (mode == SpatialMode.ORBIT_8D) {
            EffectSlider("Kecepatan putar", "%.1f detik / putaran".format(orbitSeconds), orbit) { AudioFx.setOrbit(it) }
        }
    }
}

/** Pratinjau animasi: kepala di tengah, titik sumber suara berputar (8D) atau gelombang melebar (3D). */
@Composable
private fun SpatialStage(mode: SpatialMode, depth: Float, orbitSeconds: Float, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "stage")
    val millis = (orbitSeconds * 1000f).toInt().coerceAtLeast(1500)
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "angle")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "pulse")
    val accent = AlterColors.Red
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = min(size.width, size.height) / 2f * 0.80f
        drawCircle(Color.White.copy(alpha = 0.07f), r, c, style = Stroke(2f))
        drawCircle(Color.White.copy(alpha = 0.05f), r * 0.62f, c, style = Stroke(2f))
        // kepala + telinga
        drawCircle(Color(0xFF34343A), r * 0.20f, c)
        drawCircle(Color(0xFF4A4A52), r * 0.055f, Offset(c.x - r * 0.21f, c.y))
        drawCircle(Color(0xFF4A4A52), r * 0.055f, Offset(c.x + r * 0.21f, c.y))
        when (mode) {
            SpatialMode.ORBIT_8D -> {
                val rad = (angle - 90f) * PI.toFloat() / 180f
                val px = c.x + cos(rad) * r
                val py = c.y + sin(rad) * r * 0.62f
                drawOval(
                    Color.White.copy(alpha = 0.10f),
                    topLeft = Offset(c.x - r, c.y - r * 0.62f),
                    size = Size(r * 2f, r * 1.24f),
                    style = Stroke(2f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), Color.Transparent), center = Offset(px, py), radius = r * 0.30f),
                    r * 0.30f,
                    Offset(px, py),
                )
                drawCircle(accent, r * 0.075f, Offset(px, py))
            }
            SpatialMode.WIDE_3D -> {
                for (i in 0..2) {
                    val k = ((pulse + i / 3f) % 1f)
                    val rr = r * (0.35f + 0.55f * k * (0.5f + 0.5f * depth))
                    val a = (1f - k) * 0.55f
                    val stroke = Stroke(width = 5f, cap = StrokeCap.Round)
                    drawArc(accent.copy(alpha = a), -48f, 96f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2f, rr * 2f), style = stroke)
                    drawArc(accent.copy(alpha = a), 132f, 96f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2f, rr * 2f), style = stroke)
                }
            }
            SpatialMode.OFF -> {
                drawCircle(Color.White.copy(alpha = 0.55f), r * 0.07f, Offset(c.x - r * 0.45f, c.y))
                drawCircle(Color.White.copy(alpha = 0.55f), r * 0.07f, Offset(c.x + r * 0.45f, c.y))
            }
        }
    }
}

private fun pct(v: Float) = "${(v * 100).toInt()}%"

/** Efek warna suara tambahan; semuanya 0 = mati. */
@Composable
private fun ColorTab() {
    val fx by AudioFx.state.collectAsState()
    Text(
        "Efek warna suara. Bisa digabung dengan preset, reverb, dan 3D/8D.",
        style = T.small,
        color = AlterColors.Sub,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    EffectSlider("Loudness (lebih tebal dan keras)", pct(fx.loudness), fx.loudness) { AudioFx.setLoudness(it) }
    EffectSlider("Lo-fi (kasar seperti kaset tua)", pct(fx.lofi), fx.lofi) { AudioFx.setLofi(it) }
    EffectSlider("Echo (gema berulang)", pct(fx.echo), fx.echo) { AudioFx.setEcho(it) }
    EffectSlider("Muffled (teredam, dari balik dinding)", pct(fx.muffle), fx.muffle) { AudioFx.setMuffle(it) }
}

private fun summaryOf(s: com.alterlist.app.fx.FxState): String {
    val parts = ArrayList<String>()
    if (s.speed != 1f) parts.add("%.2fx".format(s.speed))
    if (s.semitones != 0f) parts.add("%+d nada".format(s.semitones.toInt()))
    if (s.mix > 0.001f) parts.add("reverb ${(s.mix / AudioFx.MIX_MAX * 100).toInt()}%")
    if (s.spatial != SpatialMode.OFF) parts.add("3D/8D")
    if (s.loudness > 0.001f) parts.add("loudness ${pct(s.loudness)}")
    if (s.lofi > 0.001f) parts.add("lo-fi ${pct(s.lofi)}")
    if (s.echo > 0.001f) parts.add("echo ${pct(s.echo)}")
    if (s.muffle > 0.001f) parts.add("muffled ${pct(s.muffle)}")
    return if (parts.isEmpty()) "Tanpa efek" else parts.joinToString(" \u2022 ")
}

/** Daftar preset buatan pengguna di bawah preset bawaan, dengan tombol simpan pengaturan saat ini. */
@Composable
private fun CustomPresetSection(fx: com.alterlist.app.fx.FxState, onSaveRequest: () -> Unit) {
    val list by AudioFx.customPresets.collectAsState()
    Spacer(Modifier.height(16.dp))
    Text("Preset kustom", style = T.title)
    Text(
        if (list.isEmpty()) "Atur sendiri di tab lain, lalu simpan di sini." else "Ketuk untuk memakai, silang untuk menghapus.",
        style = T.small,
        color = AlterColors.Sub,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    list.forEach { c ->
        val selected = fx.preset == null && fx.copy(preset = null) == c.state.copy(preset = null)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) AlterColors.Red.copy(alpha = 0.18f) else AlterColors.Surface2)
                .bounceClick { AudioFx.applyCustomPreset(c) }
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(c.name, style = T.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                Text(summaryOf(c.state), style = T.tiny, color = AlterColors.Sub, maxLines = 1)
            }
            if (selected) Ic(R.drawable.ic_check, tint = AlterColors.Red, size = 20.dp)
            IconBtn(R.drawable.ic_close, { AudioFx.deleteCustomPreset(c.name) })
        }
    }
    if (!fx.isNormal) {
        Spacer(Modifier.height(6.dp))
        Text(
            "+ Simpan pengaturan sekarang",
            style = T.small.copy(fontWeight = FontWeight.Bold),
            color = AlterColors.Red,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(AlterColors.Surface3).bounceClick(onClick = onSaveRequest).padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun SavePresetDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by androidx.compose.runtime.remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AlterColors.Surface2,
        title = { Text("Simpan preset kustom", style = T.title) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                singleLine = true,
                placeholder = { Text("Nama preset", style = T.body, color = AlterColors.Muted) },
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Simpan", style = T.button) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Batal", style = T.button, color = AlterColors.Sub) }
        },
    )
}

@Composable
private fun ReverbTab() {
    val fx by AudioFx.state.collectAsState()
    val span = AudioFx.SPEED_MAX - AudioFx.SPEED_MIN
    EffectSlider("Kecepatan", "%.2fx".format(fx.speed), (fx.speed - AudioFx.SPEED_MIN) / span) { AudioFx.setSpeed(AudioFx.SPEED_MIN + it * span) }
    EffectSlider("Reverb (campuran)", "${(fx.mix / AudioFx.MIX_MAX * 100).toInt()}%", fx.mix / AudioFx.MIX_MAX) { AudioFx.setMix(it * AudioFx.MIX_MAX) }
    EffectSlider("Ukuran ruang", "${(fx.room * 100).toInt()}%", fx.room) { AudioFx.setRoom(it) }
    EffectSlider("Peredam nada tinggi", "${(fx.damp * 100).toInt()}%", fx.damp) { AudioFx.setDamp(it) }
    EffectSlider("Pre-delay", "${fx.pre.toInt()} ms", fx.pre / 60f) { AudioFx.setPre(it * 60f) }

    // Slowed terpisah: nada diatur sendiri, tidak harus ikut kecepatan
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Nada ikut kecepatan", style = T.body)
            Text(
                if (fx.tape) "Gaya kaset: makin pelan, nadanya makin rendah" else "Hanya tempo yang berubah, nada tetap",
                style = T.small,
                color = AlterColors.Sub,
            )
        }
        Spacer(Modifier.width(12.dp))
        AlterSwitch(fx.tape) { AudioFx.setTape(it) }
    }
    val semi = fx.semitones.toInt()
    val semiSpan = AudioFx.SEMI_MAX - AudioFx.SEMI_MIN
    EffectSlider(
        "Nada (pitch)",
        when {
            semi > 0 -> "+$semi semiton"
            semi < 0 -> "$semi semiton"
            else -> "Normal"
        },
        (fx.semitones - AudioFx.SEMI_MIN) / semiSpan,
    ) { AudioFx.setSemitones(Math.round(AudioFx.SEMI_MIN + it * semiSpan).toFloat()) }
}

/** Slider efek: [value] 0..1. */
@Composable
internal fun EffectSlider(label: String, valueText: String, value: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = T.body, modifier = Modifier.weight(1f))
            Text(valueText, style = T.small, color = AlterColors.Sub)
        }
        SeekBar(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            onValueChangeFinished = {},
            modifier = Modifier.fillMaxWidth(),
            activeColor = AlterColors.Red,
        )
    }
}
