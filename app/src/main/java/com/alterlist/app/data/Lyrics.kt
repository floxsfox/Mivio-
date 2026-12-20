package com.alterlist.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.Json
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

/** Parser berkas LRC ("[mm:ss.xx] teks"). */
object Lrc {
    private val TIMESTAMP = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
    /** Tag waktu per kata pada LRC "enhanced": <mm:ss.xx>kata */
    private val WORD_TAG = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
    /** Penanda penyanyi ("v1:") yang disisipkan sebagian sumber sebelum kata pertama. */
    private val VOICE_TAG = Regex("""^\s*v\d+:\s*""")

    private fun millisOf(min: String, sec: String, frac: String): Long {
        val f =
            when (frac.length) {
                0 -> 0L
                1 -> frac.toLong() * 100
                2 -> frac.toLong() * 10
                else -> frac.take(3).toLong()
            }
        return (min.toLong() * 60 + sec.toLong()) * 1000 + f
    }

    /** Pisahkan tag kata dari teks. Mengembalikan teks polos dan daftar kata berwaktu (null bila tidak ada tag). */
    private fun splitWords(raw: String, lineStartMs: Long): Pair<String, List<LyricWord>?> {
        val content = raw.replace(VOICE_TAG, "")
        val tags = WORD_TAG.findAll(content).toList()
        if (tags.isEmpty()) return content to null
        val words = ArrayList<LyricWord>()
        fun add(start: Long, seg: String) {
            val word = seg.trim()
            if (word.isEmpty()) return
            // spasi di depan potongan juga menandai batas kata (sebagian sumber menulis "<t>a<t> b")
            val prev = words.lastOrNull()
            if (prev != null && seg.first().isWhitespace() && !prev.text.endsWith(" ")) {
                words[words.lastIndex] = prev.copy(text = prev.text + " ")
            }
            words.add(LyricWord(start, if (seg.last().isWhitespace()) "$word " else word))
        }
        add(lineStartMs, content.substring(0, tags[0].range.first))
        for ((k, t) in tags.withIndex()) {
            val end = if (k + 1 < tags.size) tags[k + 1].range.first else content.length
            val seg = content.substring(t.range.last + 1, end)
            val time = millisOf(t.groupValues[1], t.groupValues[2], t.groupValues[3])
            if (seg.isBlank()) {
                // tag tanpa teks = waktu selesai kata sebelumnya
                words.lastOrNull()?.let { if (it.endMs == 0L) words[words.lastIndex] = it.copy(endMs = time) }
            } else {
                add(time, seg)
            }
        }
        val plain = words.joinToString("") { it.text }.trim()
        return plain to words.takeIf { it.isNotEmpty() }
    }

    fun parse(text: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        for (raw in text.lines()) {
            val matches = TIMESTAMP.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val rawContent = raw.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val minutes = m.groupValues[1].toLong()
                val seconds = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val millis =
                    when (frac.length) {
                        0 -> 0L
                        1 -> frac.toLong() * 100
                        2 -> frac.toLong() * 10
                        else -> frac.take(3).toLong()
                    }
                val start = (minutes * 60 + seconds) * 1000 + millis
                val (content, words) = splitWords(rawContent, start)
                out.add(LyricLine(start, content, words))
            }
        }
        return out.sortedBy { it.timeMs }
    }
}

/** Ubah TTML (format lirik lrc.red) menjadi LRC "enhanced" berwaktu per kata. */
private object Ttml {
    private fun millis(value: String?): Long? {
        val parts = value?.trim()?.removeSuffix("s")?.split(":") ?: return null
        var seconds = 0.0
        for (p in parts) seconds = seconds * 60 + (p.toDoubleOrNull() ?: return null)
        return (seconds * 1000).toLong()
    }

    private fun stamp(ms: Long): String = String.format(Locale.US, "%02d:%02d.%03d", ms / 60_000, ms / 1000 % 60, ms % 1000)

    fun toLrc(xml: String): String? =
        runCatching {
            val p = android.util.Xml.newPullParser()
            p.setInput(StringReader(xml))
            val out = StringBuilder()
            val line = StringBuilder()
            var lineStart: Long? = null
            var lineEnd: Long? = null
            var skip = 0 // di dalam vokal latar / terjemahan
            var event = p.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG ->
                        when {
                            skip > 0 -> skip++
                            p.name == "p" -> {
                                line.setLength(0)
                                lineStart = millis(p.getAttributeValue(null, "begin"))
                                lineEnd = null
                            }
                            p.name == "span" && lineStart != null -> {
                                val hasRole = (0 until p.attributeCount).any { p.getAttributeName(it).endsWith("role") }
                                if (hasRole) {
                                    skip = 1
                                } else {
                                    millis(p.getAttributeValue(null, "begin"))?.let { line.append('<').append(stamp(it)).append('>') }
                                    millis(p.getAttributeValue(null, "end"))?.let { lineEnd = it }
                                }
                            }
                        }
                    XmlPullParser.TEXT -> if (skip == 0 && lineStart != null) line.append(p.text.replace('\n', ' '))
                    XmlPullParser.END_TAG ->
                        when {
                            skip > 0 -> skip--
                            p.name == "p" -> {
                                val start = lineStart
                                if (start != null && line.isNotBlank()) {
                                    out.append('[').append(stamp(start)).append(']').append(line.toString().trim())
                                    lineEnd?.let { out.append('<').append(stamp(it)).append('>') }
                                    out.append('\n')
                                }
                                lineStart = null
                            }
                        }
                }
                event = p.next()
            }
            out.toString().takeIf { it.isNotBlank() }
        }.getOrNull()
}

/**
 * Lirik dari tiga sumber gratis tanpa kunci API. Per kata: SimpMusic Lyrics (cocok per video YouTube) lalu lrc.red.
 * Per baris: LRCLIB, lalu SimpMusic. Hasil disimpan di cache supaya tidak diunduh ulang.
 */
class LyricsRepo(context: Context) {
    private val dir = File(context.cacheDir, "lyrics").apply { mkdirs() }
    private val headers = mapOf("User-Agent" to "Mivio/1.0 (aplikasi musik Android)", "Lrclib-Client" to "Mivio")

    private class Found(val rich: String?, val synced: String?, val plain: String?)

    suspend fun get(song: Song): Lyrics? {
        // ".v2" supaya cache lama (tanpa waktu per kata) diperbarui sekali
        val synced = File(dir, "${song.id}.v2.lrc")
        val plain = File(dir, "${song.id}.v2.txt")
        val none = File(dir, "${song.id}.v2.none")
        if (synced.exists()) return Lyrics(Lrc.parse(synced.readText()), true)
        if (plain.exists()) return plainLyrics(plain.readText())
        if (none.exists() && System.currentTimeMillis() - none.lastModified() < 6L * 3600_000L) return cachedOld(song)

        val found = fetchAll(song, primaryArtist(song.artist))
        val timed = listOfNotNull(found.rich, found.synced).firstOrNull { Lrc.parse(it).isNotEmpty() }
        if (timed != null) {
            synced.writeText(timed)
            return Lyrics(Lrc.parse(timed), true)
        }
        // tanpa internet / tidak ketemu: pakai cache versi lama bila ada
        cachedOld(song)?.let { return it }
        val text = found.plain
        if (!text.isNullOrBlank()) {
            plain.writeText(text)
            return plainLyrics(text)
        }
        none.writeText("")
        return null
    }

    /** Hapus semua lirik yang tersimpan (diunduh ulang saat dibutuhkan). Mengembalikan jumlah berkas. */
    fun clearCache(): Int = dir.listFiles()?.count { it.delete() } ?: 0

    private fun plainLyrics(text: String) = Lyrics(text.lines().map { LyricLine(0L, it) }, false)

    private fun cachedOld(song: Song): Lyrics? {
        val synced = File(dir, "${song.id}.lrc")
        val plain = File(dir, "${song.id}.txt")
        return when {
            synced.exists() -> Lyrics(Lrc.parse(synced.readText()), true)
            plain.exists() -> plainLyrics(plain.readText())
            else -> null
        }
    }

    private suspend fun fetchAll(song: Song, artist: String): Found =
        coroutineScope {
            val simp = async { quietly { fetchSimp(song) } }
            val red = async { quietly { fetchLrcRed(song, artist) } }
            val lib = async { quietly { fetchExact(song, artist) ?: fetchSearch(song, artist) } }
            val s = simp.await()
            val rich =
                if (s?.rich != null) {
                    red.cancel()
                    s.rich
                } else {
                    red.await()
                }
            val l = lib.await()
            Found(rich, l?.first?.takeIf { it.isNotBlank() } ?: s?.synced, l?.second?.takeIf { it.isNotBlank() } ?: s?.plain)
        }

    private suspend fun <T> quietly(block: suspend () -> T?): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun fetchSimp(song: Song): Found? {
        if (!song.isYoutube) return null
        val body = Net.getText("https://api-lyrics.simpmusic.org/v1/${enc(song.id)}", headers) ?: return null
        val data = Json.parseToJsonElement(body).at("data") as? JsonArray ?: return null
        val wanted = song.durationSeconds
        val fit =
            data.toList()
                .filter { e ->
                    val d = e.at("durationSeconds").text()?.toDoubleOrNull()
                    wanted == null || d == null || d <= 0.0 || abs(d - wanted) <= 8
                }.sortedByDescending { it.at("vote").text()?.toIntOrNull() ?: 0 }
        fun first(key: String): String? =
            fit.firstNotNullOfOrNull { e -> e.at(key).text()?.takeIf { it.isNotBlank() } }
                ?.let { if ('\n' in it) it else it.replace("\\n", "\n") }
        return Found(first("richSyncLyrics")?.takeIf { '<' in it }, first("syncedLyrics"), first("plainLyric"))
    }

    private fun cleanTitle(title: String) = title.replace(TITLE_NOISE, "").trim()

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private suspend fun fetchLrcRed(song: Song, artist: String): String? {
        val title = cleanTitle(song.title)
        val body = Net.getText("https://lrc.red/api/v1?q=${enc("$title $artist")}", headers) ?: return null
        val results = Json.parseToJsonElement(body).at("results") as? JsonArray ?: return null
        val wanted = song.durationSeconds
        val wantTitle = norm(title)
        val wantArtist = norm(artist)
        // harus cocok judul, artis, dan durasi supaya waktunya tidak meleset dari audio yang diputar
        val url =
            results.toList().firstNotNullOfOrNull { r ->
                val link = r.at("lyricsUrl").text()?.takeIf { it.startsWith("https://lrc.red/") }
                val d = r.at("duration").text()?.toDoubleOrNull()
                val t = norm(cleanTitle(r.at("track_name").text().orEmpty()))
                val a = norm(r.at("artist_name").text().orEmpty())
                val titleOk = t == wantTitle || (minOf(t.length, wantTitle.length) >= 4 && (t.startsWith(wantTitle) || wantTitle.startsWith(t)))
                val artistOk = wantArtist.isEmpty() || (a.isNotEmpty() && (a.contains(wantArtist) || wantArtist.contains(a)))
                val durationOk = wanted == null || d == null || abs(d - wanted) <= 4
                link.takeIf { r.at("timing_type").text() == "word" && titleOk && artistOk && durationOk }
            } ?: return null
        val ttml = Net.getText(url, headers) ?: return null
        return Ttml.toLrc(ttml)
    }

    private suspend fun fetchExact(song: Song, artist: String): Pair<String?, String?>? {
        val sb = StringBuilder("https://lrclib.net/api/get?track_name=${enc(song.title)}&artist_name=${enc(artist)}")
        song.album?.takeIf { it.isNotBlank() }?.let { sb.append("&album_name=").append(enc(it)) }
        song.durationSeconds?.let { sb.append("&duration=").append(it) }
        val body = Net.getText(sb.toString(), headers) ?: return null
        return extract(runCatching { Json.parseToJsonElement(body) }.getOrNull())
    }

    private suspend fun fetchSearch(song: Song, artist: String): Pair<String?, String?>? {
        val url = "https://lrclib.net/api/search?track_name=${enc(song.title)}&artist_name=${enc(artist)}"
        val body = Net.getText(url, headers) ?: return null
        val arr = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonArray ?: return null
        val wanted = song.durationSeconds
        val candidates = arr.toList()
        val best =
            candidates.firstOrNull { c ->
                val synced = c.at("syncedLyrics").text()
                val dur = c.at("duration").text()?.toDoubleOrNull()
                !synced.isNullOrBlank() && (wanted == null || dur == null || abs(dur - wanted) <= 6)
            } ?: candidates.firstOrNull { !it.at("plainLyrics").text().isNullOrBlank() }
        return extract(best)
    }

    private fun extract(e: JsonElement?): Pair<String?, String?>? {
        if (e == null) return null
        val synced = e.at("syncedLyrics").text()
        val plain = e.at("plainLyrics").text()
        if (synced.isNullOrBlank() && plain.isNullOrBlank()) return null
        return Pair(synced, plain)
    }

    private companion object {
        val TITLE_NOISE = Regex("""\s*[\(\[][^)\]]*(official|video|audio|lyrics?|lirik|visualizer|remaster|feat\.?|ft\.)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    }
}
