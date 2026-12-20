package com.alterlist.app.export

/** Format untuk "Unduh external". Lagu di dalam aplikasi selalu Opus. */
enum class ExportFormat(val ext: String, val label: String, val mime: String) {
    MP3("mp3", "MP3", "audio/mpeg"),
    FLAC("flac", "FLAC", "audio/flac"),
}

/** [withFx] = efek yang sedang aktif di aplikasi (Sped up, reverb, 3D/8D, dll.) ikut dibakar ke berkas hasil. */
data class ExportOptions(val format: ExportFormat = ExportFormat.MP3, val withFx: Boolean = false)
