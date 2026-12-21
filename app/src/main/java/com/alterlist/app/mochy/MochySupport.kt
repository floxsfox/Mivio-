// Disalin dari Mochy Music (github, berkas: ui/player/styles/StyleKit.kt, AlternatePlayerStyles.kt, ui/player/LyricsGlowLine.kt, LyricsInterludeDots.kt). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.mochy

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.ui.Figtree

// ===== [Mivio] titik sambung (bukan kode Mochy) =====

/** Dari Mochy ui/player/LyricsInterludeDots.kt: jeda lebih pendek dari ini hanya napas antar baris, bukan interlude. */
const val MinInterludeGapMs = 4_000L

/** Font gaya Poster: Mochy memakai Inter, di Mivio dipakai Figtree bawaan aplikasi. */
val MochyFont: FontFamily get() = Figtree

/** Pengganti LookTheme.noBlur dan AppMotion.elementBlur milik Mochy (pengaturan Mochy yang tidak ada di Mivio): blur selalu boleh. */
object MochyShims {
    const val noBlur = false
    const val elementBlur = true

    // pengganti LookTheme/LookShapes Mochy (tema "look" modul Mochy tidak ada di Mivio): tanpa garis tema, sudut bulat
    val lineColor: Color? get() = null
    val outline: Dp get() = 0.dp
    val square: Boolean get() = false
}

// ===== Asli dari Mochy =====

internal class StyleTrack(val title: String, val artist: String, val album: String, val artwork: String?)

// the two tones every alternate style is built from, the played part and the darker remaining part with the playhead between them, both the cover's hue held quiet so big flat areas stay easy on the eye
@Immutable
data class StyleTones(
    val played: Color,
    val remaining: Color,
    val ink: Color,
    val inkSoft: Color,
    val chip: Color,
)


// the playback position on every frame for the parts of a style that move with it, read it only inside draw, layout or graphics layer blocks which re-run each frame without recomposing
@Stable
class LivePosition internal constructor(private val read: () -> Long, private val tick: () -> Long) {
    private var readAt = Long.MIN_VALUE
    private var value = 0L

    // ms into the song, reading it subscribes the caller's phase to the frame tick, read from the player once per tick so every part drawn in one frame moves from the same moment
    fun positionMs(): Long {
        val now = tick()
        if (now != readAt) {
            readAt = now
            value = read()
        }
        return value
    }

    /** The same clock moved by [shiftMs], so lyrics can run early or late without touching the rest. */
    fun shifted(shiftMs: () -> Long) = LivePosition(read = { read() + shiftMs() }, tick = tick)
}


// sizes that follow the screen, a share of its short side held between sensible bounds so the styles and the editor look the same on a small phone and a big one
@Immutable
class Responsive(val shortSideDp: Float) {
    fun dp(fraction: Float, min: Dp, max: Dp): Dp = (shortSideDp * fraction).dp.coerceIn(min, max)
    fun sp(fraction: Float, min: Float, max: Float): androidx.compose.ui.unit.TextUnit =
        (shortSideDp * fraction).coerceIn(min, max).sp
}

@Composable
fun rememberResponsive(): Responsive {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val short = minOf(configuration.screenWidthDp, configuration.screenHeightDp).toFloat()
    return remember(short) { Responsive(short) }
}


// scripts whose letters are separate shapes, joined scripts like arabic would tear mid stroke so their words move whole
internal fun splitsIntoLetters(text: String, start: Int, end: Int): Boolean {
    var i = start
    while (i < end) {
        val cp = text.codePointAt(i)
        when (Character.UnicodeScript.of(cp)) {
            Character.UnicodeScript.LATIN,
            Character.UnicodeScript.GREEK,
            Character.UnicodeScript.CYRILLIC,
            Character.UnicodeScript.ARMENIAN,
            Character.UnicodeScript.GEORGIAN,
            Character.UnicodeScript.HANGUL,
            Character.UnicodeScript.COMMON,
            Character.UnicodeScript.INHERITED -> Unit
            else -> return false
        }
        i += Character.charCount(cp)
    }
    return true
}

// the words a line is drawn as for per word motion, each chinese or japanese character counts as its own word

private const val SyllableGlyphWeight = 3

internal fun sungLength(text: String, start: Int = 0, end: Int = text.length): Int {
    var n = 0
    var i = start
    while (i < end) {
        val cp = text.codePointAt(i)
        n += if (isSyllableGlyph(cp)) SyllableGlyphWeight else 1
        i += Character.charCount(cp)
    }
    return n.coerceAtLeast(1)
}

private fun isSyllableGlyph(codePoint: Int): Boolean = when (Character.UnicodeScript.of(codePoint)) {
    Character.UnicodeScript.HAN,
    Character.UnicodeScript.HIRAGANA,
    Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.HANGUL -> true
    else -> false
}

