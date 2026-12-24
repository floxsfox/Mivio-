package com.alterlist.app.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alterlist.app.AlterApp
import com.alterlist.app.data.AccountMode

/** Tab "Kamu": tiket 3D berisi profil, streak, dan ringkasan aktivitas mendengarkan. */
@Composable
fun YouScreen(padding: PaddingValues) {
    val app = AlterApp.instance
    val context = LocalContext.current
    val account by app.account.state.collectAsState()
    val lib by app.library.data.collectAsState()
    var editing by remember { mutableStateOf(false) }
    val name = account.name.ifBlank { "Tamu" }
    val plays = remember(lib.stats) { lib.stats.values.sumOf { it.count } }
    val topArtist =
        remember(lib.stats) {
            lib.stats.values.groupBy { it.song.artist }.mapValues { e -> e.value.sumOf { it.count } }.maxByOrNull { it.value }?.key
        }
    val ui = LocalUi.current
    val cardNumber = remember(name) { "MIVIO-" + (name.hashCode().toLong() and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0') }
    LazyColumn(
        contentPadding =
            PaddingValues(
                top = padding.calculateTopPadding() + 14.dp,
                bottom = padding.calculateBottomPadding() + 28.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Kamu", style = T.screen, color = Color.White, modifier = Modifier.weight(1f))
                IconBtn(com.alterlist.app.R.drawable.ic_settings, { ui.navigate(Route.Settings) }, tint = Color.White)
            }
        }
        item {
            // kartu 3D dari source kiriman pengguna (card/MivioCard.kt): kartu menebal, miring mengikuti sentuhan dan giroskop,
            // ketuk untuk membalik. Latar MIVIO bergerak ada di belakangnya.
            com.alterlist.app.card.MivioCardStage(
                avatar = { mod -> ProfileAvatar(account.photo, name, 85.dp, mod) },
                name = name,
                date = "${lib.streak} hari beruntun",
                userId = cardNumber,
            )
        }
        item {
            Text(
                "Apa yang ingin kamu lakukan?",
                style = T.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionTile("Pengaturan", com.alterlist.app.R.drawable.ic_settings, Modifier.weight(1f)) { ui.navigate(Route.Settings) }
                ActionTile("Statistik", com.alterlist.app.R.drawable.ic_chart, Modifier.weight(1f)) { ui.navigate(Route.Stats) }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionTile("Rekap musikmu", com.alterlist.app.R.drawable.ic_history, Modifier.weight(1f)) { ui.navigate(Route.Story) }
                ActionTile("Edit profil", com.alterlist.app.R.drawable.ic_user, Modifier.weight(1f)) { editing = true }
            }
        }
        item { StreakCard(Modifier.padding(horizontal = 20.dp)) }
        item {
            Text(
                "Aktivitasmu",
                style = T.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Lagu diputar", plays.toString(), Modifier.weight(1f))
                StatTile("Disukai", lib.liked.size.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Diunduh", lib.downloads.size.toString(), Modifier.weight(1f))
                StatTile("Playlist", lib.playlists.size.toString(), Modifier.weight(1f))
            }
        }
        if (topArtist != null) item { StatTile("Artis paling sering kamu putar", topArtist, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) }
    }
    if (editing) {
        Dialog(onDismissRequest = { editing = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            ProfileSetupScreen(
                title = "Edit profil",
                subtitle = "Ubah nama dan foto yang tampil di tiketmu.",
                confirmLabel = "Simpan",
                initialName = account.name,
                initialPhoto = account.photo,
                onBack = { editing = false },
                onDone = { n, p ->
                    app.account.updateProfile(n, p, context)
                    editing = false
                },
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF141416)).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, style = T.screen.copy(fontSize = 24.sp), color = Color.White, maxLines = 1)
        Text(label, style = T.small, color = AlterColors.Sub, maxLines = 2)
    }
}

/** Ubin aksi gaya layar profil Mochy: ikon di kiri atas, label di kiri bawah. */
@Composable
private fun ActionTile(label: String, icon: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(112.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF141416))
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Ic(icon, tint = Color.White, size = 26.dp)
        Text(label, style = T.title, color = Color.White, maxLines = 1)
    }
}

/** Tiket berlubang dengan dua lekukan di garis sobekan. */
private class TicketShape(private val corner: Float, private val notch: Float, private val at: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val base = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner))) }
        val x = size.width * at
        val holes =
            Path().apply {
                addOval(Rect(Offset(x - notch, -notch), Size(notch * 2, notch * 2)))
                addOval(Rect(Offset(x - notch, size.height - notch), Size(notch * 2, notch * 2)))
            }
        return Outline.Generic(Path.combine(PathOperation.Difference, base, holes))
    }
}

/** Kemiringan ponsel (derajat), relatif terhadap posisi saat layar dibuka; dipakai untuk efek 3D tiket. */
@Composable
private fun rememberDeviceTilt(): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var base: Offset? = null
        var smooth = Offset.Zero
        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    val cur = Offset(e.values[0], e.values[1])
                    val b = base ?: cur.also { base = it }
                    val d = cur - b
                    val target = Offset((d.y * 2.4f).coerceIn(-12f, 12f), (-d.x * 2.4f).coerceIn(-12f, 12f))
                    smooth += (target - smooth) * 0.12f
                    tilt.value = smooth
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
        sensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sm.unregisterListener(listener) }
    }
    return tilt
}

/**
 * Tiket anggota 3D versi Mivio. Miring mengikuti jari dan kemiringan ponsel; foto, nama, dan angka streak bergeser
 * pada kedalaman berbeda (paralaks), kilau holografik bergeser mengikuti sudut. Ketuk untuk membalik ke sisi belakang.
 */
@Composable
private fun MivioTicket(
    name: String,
    photo: String?,
    tag: String,
    streak: Int,
    best: Int,
    plays: Int,
    liked: Int,
    onEdit: () -> Unit,
) {
    val density = LocalDensity.current.density
    var flipped by remember { mutableStateOf(false) }
    val flip by animateFloatAsState(if (flipped) 180f else 0f, spring(dampingRatio = 0.72f, stiffness = 120f), label = "ticketFlip")
    var dragging by remember { mutableStateOf(false) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val spec = if (dragging) snap<Float>() else spring<Float>(dampingRatio = 0.55f, stiffness = 90f)
    val tiltX by animateFloatAsState(dragX, spec, label = "tiltX")
    val tiltY by animateFloatAsState(dragY, spec, label = "tiltY")
    val device by rememberDeviceTilt()
    val number = remember(name) { "MIVIO-" + (name.hashCode().toLong() and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0') }

    Box(
        Modifier
            .fillMaxWidth()
            .height(216.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = { flipped = !flipped }) }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        dragging = false
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragCancel = {
                        dragging = false
                        dragX = 0f
                        dragY = 0f
                    },
                ) { change, amount ->
                    change.consume()
                    dragY = (dragY + amount.x * 0.22f).coerceIn(-26f, 26f)
                    dragX = (dragX - amount.y * 0.22f).coerceIn(-20f, 20f)
                }
            }
            .graphicsLayer {
                rotationX = tiltX + device.x
                rotationY = flip + tiltY + device.y
                cameraDistance = 16f * density
            },
    ) {
        val showBack = flip > 90f
        val shape = TicketShape(corner = 56f, notch = 26f, at = 0.70f)
        // sheen holografik bergeser mengikuti sudut
        val sheen = (0.5f + (tiltY + device.y) / 70f).coerceIn(0f, 1f)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { shadowElevation = 22f * density; this.shape = shape; clip = true }
                .background(Brush.verticalGradient(listOf(Color(0xFF2B2B30), Color(0xFF0E0E10)))),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                // kilau diagonal
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                        start = Offset(w * (sheen - 0.45f), 0f),
                        end = Offset(w * (sheen + 0.45f), h),
                    ),
                )
                // serat pelangi tipis seperti kertas hologram
                drawRect(
                    Brush.sweepGradient(
                        listOf(Color(0x30FF6B9D), Color(0x3058A9FF), Color(0x3066FFC2), Color(0x30FFD36B), Color(0x30FF6B9D)),
                        center = Offset(w * sheen, h * 0.4f),
                    ),
                    alpha = 0.55f,
                )
                // garis sobekan putus-putus
                val x = w * 0.70f
                drawLine(
                    Color.White.copy(alpha = 0.28f),
                    Offset(x, 30.dp.toPx()),
                    Offset(x, h - 30.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx())),
                )
                drawRoundRect(
                    Color.White.copy(alpha = 0.14f),
                    Offset(1.dp.toPx(), 1.dp.toPx()),
                    Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                    CornerRadius(28.dp.toPx()),
                    style = Stroke(1.dp.toPx()),
                )
            }
            if (!showBack) {
                // paralaks: tiap lapisan bergeser berbeda terhadap sudut
                val px = tiltY + device.y
                val py = tiltX + device.x
                Row(Modifier.fillMaxSize().padding(start = 22.dp, top = 20.dp, bottom = 20.dp)) {
                    Column(Modifier.weight(0.70f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        Text("MIVIO  •  $tag", style = T.tiny.copy(fontWeight = FontWeight.Bold, letterSpacing = 2.sp), color = Color.White.copy(alpha = 0.6f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProfileAvatar(
                                photo,
                                name,
                                74.dp,
                                Modifier.graphicsLayer {
                                    translationX = px * 1.4f * density
                                    translationY = -py * 1.4f * density
                                },
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(
                                Modifier.graphicsLayer {
                                    translationX = px * 0.7f * density
                                    translationY = -py * 0.7f * density
                                },
                            ) {
                                Text(name, style = T.screen.copy(fontSize = 21.sp), color = Color.White, maxLines = 1)
                                Text(number, style = T.tiny.copy(letterSpacing = 1.sp), color = Color.White.copy(alpha = 0.55f))
                            }
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).bounceClick(onClick = onEdit).padding(horizontal = 14.dp, vertical = 7.dp),
                        ) { Text("Edit profil", style = T.small.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
                    }
                    Column(
                        Modifier.weight(0.30f).fillMaxHeight().graphicsLayer {
                            translationX = px * 1.0f * density
                            translationY = -py * 1.0f * density
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(streak.toString(), style = T.screen.copy(fontSize = 44.sp), color = Color.White)
                        Text(if (streak == 1) "hari beruntun" else "hari beruntun", style = T.tiny, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
                    }
                }
            } else {
                // sisi belakang dicerminkan supaya terbaca setelah tiket dibalik
                Column(
                    Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }.padding(horizontal = 26.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("RINGKASAN", style = T.tiny.copy(fontWeight = FontWeight.Bold, letterSpacing = 2.sp), color = Color.White.copy(alpha = 0.6f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        BackStat("Diputar", plays.toString())
                        BackStat("Disukai", liked.toString())
                        BackStat("Streak terbaik", best.toString())
                    }
                    // kode batang dari nomor anggota
                    Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                        var seed = number.hashCode().toLong() and 0x7FFFFFFFL
                        var x = 0f
                        while (x < size.width) {
                            seed = (seed * 1103515245L + 12345L) and 0x7FFFFFFFL
                            val bar = 1.5f + (seed % 4).toFloat() * 1.2f
                            drawRect(Color.White.copy(alpha = 0.85f), Offset(x, 0f), Size(bar.dp.toPx() * 0.6f, size.height))
                            x += bar.dp.toPx() * 0.6f + (1.5f + (seed / 7 % 3).toFloat()).dp.toPx()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackStat(label: String, value: String) {
    Column {
        Text(value, style = T.screen.copy(fontSize = 26.sp), color = Color.White)
        Text(label, style = T.tiny, color = Color.White.copy(alpha = 0.6f))
    }
}
