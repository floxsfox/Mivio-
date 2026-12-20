package com.alterlist.app.fx

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.pow

/**
 * Preset efek. [speed] dipakai gaya "tape": kecepatan dan nada turun/naik bersama (PlaybackParameters(speed, speed)),
 * sehingga hasilnya halus tanpa patah-patah seperti time-stretch murahan.
 */
enum class FxPreset(
    val label: String,
    val speed: Float,
    val mix: Float,
    val room: Float,
    val damp: Float,
    val pre: Float,
    val spatial: SpatialMode = SpatialMode.OFF,
    val depth: Float = 0.7f,
    val orbit: Float = 0.45f,
    val loudness: Float = 0f,
    val lofi: Float = 0f,
    val echo: Float = 0f,
    val muffle: Float = 0f,
) {
    NORMAL("Normal", 1f, 0f, 0.70f, 0.50f, 20f),
    SLOWED("Slowed", 0.85f, 0f, 0.70f, 0.50f, 20f),
    SLOWED_REVERB("Slowed + Reverb", 0.85f, 0.30f, 0.80f, 0.55f, 28f),
    REVERB("Reverb", 1f, 0.26f, 0.72f, 0.50f, 20f),
    SPED_UP("Sped up", 1.18f, 0f, 0.70f, 0.50f, 20f),
    SURROUND_3D("3D Surround", 1f, 0.10f, 0.60f, 0.50f, 18f, SpatialMode.WIDE_3D, 0.75f),
    CONCERT_3D("Konser 3D", 1f, 0.22f, 0.85f, 0.45f, 30f, SpatialMode.WIDE_3D, 1.0f),
    AUDIO_8D("8D Audio", 1f, 0.14f, 0.70f, 0.50f, 24f, SpatialMode.ORBIT_8D, 0.90f, 0.45f),
    SLOWED_8D("Slowed 8D", 0.88f, 0.22f, 0.80f, 0.55f, 28f, SpatialMode.ORBIT_8D, 0.90f, 0.30f),
    LONELY("Lonely", 0.90f, 0.34f, 0.85f, 0.65f, 32f, muffle = 0.30f, echo = 0.22f),
    LOFI("Lo-fi", 0.96f, 0.12f, 0.55f, 0.60f, 14f, lofi = 0.75f, muffle = 0.10f),
    LOUDNESS("Loudness", 1f, 0f, 0.70f, 0.50f, 20f, loudness = 0.70f),
}

/** Mode audio spasial: 3D = melebar + pantulan ruang, 8D = suara berputar mengelilingi kepala. */
enum class SpatialMode(val label: String) {
    OFF("Mati"),
    WIDE_3D("3D"),
    ORBIT_8D("8D"),
}

data class FxState(
    val preset: FxPreset?,
    val speed: Float,
    val mix: Float,
    val room: Float,
    val damp: Float,
    val pre: Float,
    val spatial: SpatialMode = SpatialMode.OFF,
    /** Kekuatan efek spasial 0..1. */
    val depth: Float = 0.7f,
    /** Kecepatan putaran 8D 0..1 (0 = lambat ~14 detik, 1 = cepat ~3 detik per putaran). */
    val orbit: Float = 0.45f,
    /** true = gaya kaset: nada ikut kecepatan. false = kecepatan hanya mengubah tempo, nada tetap. */
    val tape: Boolean = true,
    /** Geser nada dalam semiton (-12..+12), terpisah dari kecepatan. */
    val semitones: Float = 0f,
    /** Efek warna suara (0..1): penguat volume, lo-fi, gema, dan suara teredam. */
    val loudness: Float = 0f,
    val lofi: Float = 0f,
    val echo: Float = 0f,
    val muffle: Float = 0f,
) {
    val isNormal: Boolean
        get() =
            speed == 1f && semitones == 0f && mix <= 0.001f && spatial == SpatialMode.OFF &&
                loudness <= 0.001f && lofi <= 0.001f && echo <= 0.001f && muffle <= 0.001f

    /** Nada akhir yang dikirim ke pemutar: (nada ikut kecepatan bila [tape]) x pergeseran semiton. */
    val playbackPitch: Float
        get() {
            val shift = 2.0.pow(semitones.toDouble() / 12.0).toFloat()
            val base = if (tape) speed else 1f
            return (base * shift).coerceIn(0.25f, 4f)
        }

    /** Lama satu putaran 8D dalam detik. */
    val orbitSeconds: Float get() = 14f - 11f * orbit.coerceIn(0f, 1f)
}

/** Preset buatan pengguna: nama + seluruh pengaturan efek saat disimpan. */
data class CustomPreset(val name: String, val state: FxState)

/** Pengaturan efek global. Dibaca oleh [ReverbAudioProcessor] dan layanan pemutar (satu proses yang sama). */
object AudioFx {
    const val SPEED_MIN = 0.60f
    const val SPEED_MAX = 1.30f
    const val MIX_MAX = 0.60f
    const val SEMI_MIN = -12f
    const val SEMI_MAX = 12f

    private val _state = MutableStateFlow(fromPreset(FxPreset.NORMAL))
    val state: StateFlow<FxState> = _state.asStateFlow()

    private var prefs: SharedPreferences? = null

    private fun fromPreset(p: FxPreset) =
        FxState(p, p.speed, p.mix, p.room, p.damp, p.pre, p.spatial, p.depth, p.orbit, loudness = p.loudness, lofi = p.lofi, echo = p.echo, muffle = p.muffle)

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences("alterlist_fx", Context.MODE_PRIVATE)
        prefs = sp
        val presetName = sp.getString("preset", null)
        val preset = FxPreset.entries.firstOrNull { it.name == presetName }
        _state.value =
            if (preset != null) {
                fromPreset(preset)
            } else {
                FxState(
                    preset = null,
                    speed = sp.getFloat("speed", 1f).coerceIn(SPEED_MIN, SPEED_MAX),
                    mix = sp.getFloat("mix", 0f).coerceIn(0f, MIX_MAX),
                    room = sp.getFloat("room", 0.7f).coerceIn(0f, 1f),
                    damp = sp.getFloat("damp", 0.5f).coerceIn(0f, 1f),
                    pre = sp.getFloat("pre", 20f).coerceIn(0f, 60f),
                    spatial = SpatialMode.entries.firstOrNull { it.name == sp.getString("spatial", null) } ?: SpatialMode.OFF,
                    depth = sp.getFloat("depth", 0.7f).coerceIn(0f, 1f),
                    orbit = sp.getFloat("orbit", 0.45f).coerceIn(0f, 1f),
                    tape = sp.getBoolean("tape", true),
                    semitones = sp.getFloat("semitones", 0f).coerceIn(SEMI_MIN, SEMI_MAX),
                    loudness = sp.getFloat("loudness", 0f).coerceIn(0f, 1f),
                    lofi = sp.getFloat("lofi", 0f).coerceIn(0f, 1f),
                    echo = sp.getFloat("echo", 0f).coerceIn(0f, 1f),
                    muffle = sp.getFloat("muffle", 0f).coerceIn(0f, 1f),
                )
            }
        _custom.value = readCustom(sp.getString("customPresets", null))
    }

    fun applyPreset(p: FxPreset) {
        _state.value = fromPreset(p)
        persist()
    }

    fun setSpeed(v: Float) = custom { it.copy(speed = v.coerceIn(SPEED_MIN, SPEED_MAX)) }

    fun setMix(v: Float) = custom { it.copy(mix = v.coerceIn(0f, MIX_MAX)) }

    fun setRoom(v: Float) = custom { it.copy(room = v.coerceIn(0f, 1f)) }

    fun setDamp(v: Float) = custom { it.copy(damp = v.coerceIn(0f, 1f)) }

    fun setSpatial(mode: SpatialMode) = custom { it.copy(spatial = mode) }

    fun setDepth(v: Float) = custom { it.copy(depth = v.coerceIn(0f, 1f)) }

    fun setOrbit(v: Float) = custom { it.copy(orbit = v.coerceIn(0f, 1f)) }

    fun setPre(v: Float) = custom { it.copy(pre = v.coerceIn(0f, 60f)) }

    /** Nada ikut kecepatan (gaya kaset) atau terpisah (hanya tempo yang berubah). */
    fun setTape(on: Boolean) = custom { it.copy(tape = on) }

    /** Geser nada dalam semiton, terpisah dari kecepatan. */
    fun setSemitones(v: Float) = custom { it.copy(semitones = v.coerceIn(SEMI_MIN, SEMI_MAX)) }

    fun setLoudness(v: Float) = custom { it.copy(loudness = v.coerceIn(0f, 1f)) }

    fun setLofi(v: Float) = custom { it.copy(lofi = v.coerceIn(0f, 1f)) }

    fun setEcho(v: Float) = custom { it.copy(echo = v.coerceIn(0f, 1f)) }

    fun setMuffle(v: Float) = custom { it.copy(muffle = v.coerceIn(0f, 1f)) }

    // ---------------------------------------------------------------- preset kustom buatan pengguna

    private val _custom = MutableStateFlow<List<CustomPreset>>(emptyList())

    /** Preset yang disimpan pengguna dari pengaturan Kustom. */
    val customPresets: StateFlow<List<CustomPreset>> = _custom.asStateFlow()

    /** Simpan pengaturan saat ini sebagai preset bernama [name]. Nama yang sama menimpa yang lama. */
    fun saveCustomPreset(name: String) {
        val n = name.trim().take(24)
        if (n.isEmpty()) return
        val st = _state.value.copy(preset = null)
        _custom.update { list -> list.filterNot { it.name.equals(n, ignoreCase = true) } + CustomPreset(n, st) }
        persistCustom()
    }

    fun applyCustomPreset(p: CustomPreset) {
        _state.value = p.state.copy(preset = null)
        persist()
    }

    fun deleteCustomPreset(name: String) {
        _custom.update { list -> list.filterNot { it.name == name } }
        persistCustom()
    }

    private fun persistCustom() {
        val sp = prefs ?: return
        val arr = org.json.JSONArray()
        for (c in _custom.value) {
            val s = c.state
            arr.put(
                org.json.JSONObject()
                    .put("name", c.name)
                    .put("speed", s.speed.toDouble())
                    .put("mix", s.mix.toDouble())
                    .put("room", s.room.toDouble())
                    .put("damp", s.damp.toDouble())
                    .put("pre", s.pre.toDouble())
                    .put("spatial", s.spatial.name)
                    .put("depth", s.depth.toDouble())
                    .put("orbit", s.orbit.toDouble())
                    .put("tape", s.tape)
                    .put("semitones", s.semitones.toDouble())
                    .put("loudness", s.loudness.toDouble())
                    .put("lofi", s.lofi.toDouble())
                    .put("echo", s.echo.toDouble())
                    .put("muffle", s.muffle.toDouble()),
            )
        }
        sp.edit().putString("customPresets", arr.toString()).apply()
    }

    private fun readCustom(json: String?): List<CustomPreset> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CustomPreset(
                    o.getString("name"),
                    FxState(
                        preset = null,
                        speed = o.optDouble("speed", 1.0).toFloat().coerceIn(SPEED_MIN, SPEED_MAX),
                        mix = o.optDouble("mix", 0.0).toFloat().coerceIn(0f, MIX_MAX),
                        room = o.optDouble("room", 0.7).toFloat().coerceIn(0f, 1f),
                        damp = o.optDouble("damp", 0.5).toFloat().coerceIn(0f, 1f),
                        pre = o.optDouble("pre", 20.0).toFloat().coerceIn(0f, 60f),
                        spatial = SpatialMode.entries.firstOrNull { it.name == o.optString("spatial") } ?: SpatialMode.OFF,
                        depth = o.optDouble("depth", 0.7).toFloat().coerceIn(0f, 1f),
                        orbit = o.optDouble("orbit", 0.45).toFloat().coerceIn(0f, 1f),
                        tape = o.optBoolean("tape", true),
                        semitones = o.optDouble("semitones", 0.0).toFloat().coerceIn(SEMI_MIN, SEMI_MAX),
                        loudness = o.optDouble("loudness", 0.0).toFloat().coerceIn(0f, 1f),
                        lofi = o.optDouble("lofi", 0.0).toFloat().coerceIn(0f, 1f),
                        echo = o.optDouble("echo", 0.0).toFloat().coerceIn(0f, 1f),
                        muffle = o.optDouble("muffle", 0.0).toFloat().coerceIn(0f, 1f),
                    ),
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Kembalikan semua efek ke Normal. */
    fun reset() = applyPreset(FxPreset.NORMAL)

    private fun custom(block: (FxState) -> FxState) {
        _state.update { block(it).copy(preset = null) }
        persist()
    }

    private fun persist() {
        val sp = prefs ?: return
        val s = _state.value
        sp.edit()
            .putString("preset", s.preset?.name)
            .putFloat("speed", s.speed)
            .putFloat("mix", s.mix)
            .putFloat("room", s.room)
            .putFloat("damp", s.damp)
            .putFloat("pre", s.pre)
            .putString("spatial", s.spatial.name)
            .putFloat("depth", s.depth)
            .putFloat("orbit", s.orbit)
            .putBoolean("tape", s.tape)
            .putFloat("semitones", s.semitones)
            .putFloat("loudness", s.loudness)
            .putFloat("lofi", s.lofi)
            .putFloat("echo", s.echo)
            .putFloat("muffle", s.muffle)
            .apply()
    }
}
