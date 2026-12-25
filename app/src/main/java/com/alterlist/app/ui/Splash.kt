package com.alterlist.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Benar bila animasi pembuka sudah selesai; logo di header Beranda disembunyikan sampai logo splash mendarat di sana. */
val LocalSplashDone = compositionLocalOf { true }

/**
 * Animasi pembuka: logo Alterlist muncul membal, gelombang cahaya merah menyebar dari belakangnya,
 * lalu teks transparan "by Riyan Saputra" menyusul di bawah. Setelah selesai layar memudar dan [onDone] dipanggil.
 */
@Composable
fun LaunchSplash(toCorner: Boolean, onDone: () -> Unit) {
    val logoScale = remember { Animatable(0.5f) }
    val logoAlpha = remember { Animatable(0f) }
    val wave = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val credit = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val fly = remember { Animatable(0f) }
    val density = LocalDensity.current
    var box by remember { mutableStateOf(IntSize.Zero) }
    // tujuan: posisi logo di header Beranda (30dp, 16dp dari kiri, sejajar tengah baris header)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val targetX = with(density) { (16.dp + 15.dp).toPx() }
    val targetY = with(density) { (statusTop + 36.dp).toPx() }
    val targetScale = 30f / 112f

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { logoAlpha.animateTo(1f, tween(420)) }
            launch { logoScale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 170f)) }
            launch { glow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
            launch {
                delay(260)
                wave.animateTo(1f, tween(1200, easing = FastOutSlowInEasing))
            }
            launch {
                delay(950)
                credit.animateTo(0.5f, tween(750))
            }
        }
        delay(500)
        // logo terbang ke pojok kiri atas sambil latar memudar, lalu mendarat di header Beranda
        coroutineScope {
            // belum masuk akun: tidak ada header Beranda, jadi logo cukup memudar biasa
            if (toCorner) {
                launch { fly.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
            } else {
                launch { logoAlpha.animateTo(0f, tween(560)) }
            }
            launch { fade.animateTo(0f, tween(560)) }
            launch { credit.animateTo(0f, tween(240)) }
        }
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(AlterColors.Bg))
        Canvas(Modifier.size(320.dp).graphicsLayer { alpha = fade.value }) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val base = size.minDimension / 2f
            // cahaya lembut di belakang logo
            drawCircle(
                brush = Brush.radialGradient(listOf(AlterColors.Red.copy(alpha = 0.34f * glow.value), Color.Transparent), center = c, radius = base * 0.9f),
                radius = base * 0.9f,
                center = c,
            )
            // gelombang menyebar
            val w = wave.value
            if (w > 0f && w < 1f) {
                val r = base * (0.25f + 0.75f * w)
                drawCircle(AlterColors.Red.copy(alpha = 0.55f * (1f - w)), radius = r, center = c, style = Stroke(width = 2.5.dp.toPx()))
                drawCircle(AlterColors.RedSoft.copy(alpha = 0.25f * (1f - w)), radius = r * 0.78f, center = c, style = Stroke(width = 1.5.dp.toPx()))
            }
        }
        Image(
            painterResource(R.drawable.logo_mark),
            contentDescription = null,
            modifier =
                Modifier.size(112.dp).graphicsLayer {
                    val f = fly.value
                    val s = logoScale.value * (1f + (targetScale - 1f) * f)
                    scaleX = s
                    scaleY = s
                    alpha = logoAlpha.value
                    translationX = (targetX - box.width / 2f) * f
                    translationY = (targetY - box.height / 2f) * f
                },
        )
        Text(
            "by Riyan Saputra",
            style = T.small.copy(letterSpacing = 1.4.sp),
            color = Color.White,
            modifier =
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 44.dp).graphicsLayer { alpha = credit.value },
        )
    }
}
