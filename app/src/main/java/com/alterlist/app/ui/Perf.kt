package com.alterlist.app.ui

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import com.alterlist.app.AlterApp
import kotlin.math.*

/** Level optimalisasi: 0 mati, 1 rendah ... 4 maks. */
object Perf {
    val names = listOf("Mati", "Low", "Medium", "High", "Max")
    var level by mutableIntStateOf(0)
        private set

    fun load(c: Context) { level = c.getSharedPreferences("mivio_perf", 0).getInt("level", 0) }

    fun set(c: Context, v: Int) {
        level = v
        c.getSharedPreferences("mivio_perf", 0).edit().putInt("level", v).apply()
    }

    /** Saran sesuai RAM ponsel. */
    fun suggested(c: Context): Int {
        val m = android.app.ActivityManager.MemoryInfo()
        c.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(m)
        val gb = m.totalMem / 1_073_741_824.0
        return if (gb < 3.5) 4 else if (gb < 4.5) 3 else if (gb < 6.5) 2 else if (gb < 8.5) 1 else 0
    }
}

/** Bola dunia titik-titik yang berputar. */
@Composable
fun Globe(modifier: Modifier) {
    val level = Perf.level
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(level) {
        if (level >= 4) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    // lat, lon, radius lat, radius lon (perkiraan benua)
    val dots = remember(level) {
        val land = listOf(
            floatArrayOf(50f, -100f, 22f, 35f), floatArrayOf(-15f, -60f, 30f, 18f), floatArrayOf(5f, 20f, 30f, 22f),
            floatArrayOf(52f, 20f, 14f, 30f), floatArrayOf(45f, 90f, 28f, 50f), floatArrayOf(-25f, 134f, 13f, 20f),
        )
        val n = if (level == 0) 900 else 500
        List(n) { i ->
            val y = 1f - 2f * (i + .5f) / n
            val lat = asin(y) * 180f / PI.toFloat()
            val a = i * 2.39996f
            val lon = (a * 180f / PI.toFloat()) % 360f - 180f
            val isLand = land.any { l -> ((lat - l[0]) / l[2]).pow(2) + ((lon - l[1]) / l[3]).pow(2) < 1f }
            Triple(y, lon * PI.toFloat() / 180f, isLand)
        }
    }
    Canvas(modifier) {
        val r = size.minDimension * 0.42f
        for ((y, lon, isLand) in dots) {
            val q = sqrt(1f - y * y)
            val a = lon + time * 0.7f
            val z = q * cos(a)
            if (z < 0f) continue
            drawCircle(
                Color.White.copy(alpha = if (isLand) 0.35f + z * 0.65f else 0.08f + z * 0.12f),
                (if (isLand) 1.5f else 0.9f) * density,
                Offset(center.x + q * sin(a) * r, center.y - y * r),
            )
        }
        drawCircle(Color.White.copy(alpha = 0.25f), r, style = Stroke(density))
    }
}

@Composable
fun PerfDialog(onDismiss: () -> Unit) {
    val c = LocalContext.current
    fun pick(v: Int) {
        Perf.set(c, v)
        (c as? com.alterlist.app.MainActivity)?.aturRefreshRate()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("Selesai") } },
        dismissButton = { TextButton({ pick(Perf.suggested(c)) }) { Text("Sesuaikan ponsel") } },
        title = { Text("Optimalkan aplikasi") },
        text = {
            Column {
                Perf.names.forEachIndexed { i, n ->
                    val desc = listOf("Semua efek aktif", "Titik bola dunia dikurangi", "+ carousel tidak geser sendiri", "+ blur kaca mati", "+ 60Hz, bola diam")[i]
                    Row(Modifier.fillMaxWidth().clickable { pick(i) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(Perf.level == i, { pick(i) })
                        Column { Text(n); Text(desc, fontSize = 12.sp, color = Color.Gray) }
                    }
                }
            }
        },
    )
}
