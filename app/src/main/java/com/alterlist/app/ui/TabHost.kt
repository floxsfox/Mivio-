package com.alterlist.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager

/** Benar bila halaman tab ini yang sedang dibuka (halaman tersimpan bisa tetap hidup di belakang). */
val LocalTabActive = compositionLocalOf { true }

/**
 * Pengganti Crossfade: tab yang sudah dibuka disimpan (tidak digambar saat tersembunyi), jadi pindah tab
 * tidak membangun halaman dari nol. Animasi pudarnya tetap sama, 220 ms.
 */
@Composable
internal fun <T> KeepAliveTabs(current: T, keep: (T) -> Boolean, modifier: Modifier, content: @Composable (T) -> Unit) {
    val alive = remember { ArrayList<T>() }
    var version by remember { mutableIntStateOf(0) }
    if (current !in alive) alive.add(current)
    // tutup keyboard saat pindah, karena kolom pencarian tidak lagi dibuang
    val focus = LocalFocusManager.current
    LaunchedEffect(current) { focus.clearFocus() }
    Box(modifier) {
        version.let { }
        alive.toList().forEach { tab ->
            key(tab) {
                val active = tab == current
                val alpha = remember { Animatable(if (alive.size == 1) 1f else 0f) }
                LaunchedEffect(active) {
                    alpha.animateTo(if (active) 1f else 0f, tween(220))
                    if (!active && !keep(tab)) {
                        alive.remove(tab)
                        version++
                    }
                }
                val visible by remember { derivedStateOf { alpha.value > 0f } }
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (active || visible) placeable.place(0, 0, if (active) 1f else 0f)
                            }
                        }
                        .graphicsLayer { this.alpha = alpha.value },
                ) {
                    CompositionLocalProvider(LocalTabActive provides active) { content(tab) }
                }
            }
        }
    }
}
