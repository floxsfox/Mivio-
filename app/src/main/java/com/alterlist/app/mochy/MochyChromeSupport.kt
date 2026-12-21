// Disalin dari Mochy Music (github, berkas: ui/utils/AnimateOnChange.kt; MainActivity.kt (LocalGlassState); constants/PreferenceKeys.kt (BlurQuality)). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.mochy

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch

/** Kualitas blur kaca (di Mochy dipilih di Appearance; di Mivio dipilih otomatis lewat DefaultBlurQuality). */
enum class BlurQuality { LOW, HIGH }

/** Kaca Mochy yang aktif di atas pohon UI; null berarti bar membuat GlassState sendiri. */
val LocalGlassState = staticCompositionLocalOf<GlassState?> { null }

/** eases to [target] the way animateFloatAsState does, but starts nothing until the target first changes, so a list row mounts without a coroutine per animation */
@Composable
fun animateFloatOnChange(target: Float, spec: AnimationSpec<Float>): State<Float> {
    val animatable = remember { Animatable(target) }
    val scope = rememberCoroutineScope()
    val lastTarget = remember { mutableFloatStateOf(target) }
    SideEffect {
        if (lastTarget.floatValue != target) {
            lastTarget.floatValue = target
            scope.launch { animatable.animateTo(target, spec) }
        }
    }
    return animatable.asState()
}

