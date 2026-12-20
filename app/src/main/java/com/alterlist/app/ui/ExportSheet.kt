package com.alterlist.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alterlist.app.AlterApp
import com.alterlist.app.data.Song
import com.alterlist.app.export.ExportFormat
import com.alterlist.app.export.ExportOptions
import com.alterlist.app.fx.AudioFx

/** Pilihan "Unduh external": format MP3 atau FLAC, dan apakah efek aplikasi ikut dibakar ke berkas. */
@Composable
fun ExportSheet(song: Song, onDismiss: () -> Unit) {
    val app = AlterApp.instance
    val context = LocalContext.current
    val settings by app.settings.state.collectAsState()
    val fx by AudioFx.state.collectAsState()
    var format by remember { mutableStateOf(if (settings.exportFormat == 1) ExportFormat.FLAC else ExportFormat.MP3) }
    var withFx by remember { mutableStateOf(settings.exportFx) }
    val fxActive = !fx.isNormal
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AlterColors.Surface2,
        title = { Text("Unduh external", style = T.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Disimpan ke Musik/Mivio. Di dalam aplikasi, semua lagu tetap Opus.", style = T.small, color = AlterColors.Sub)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlterChip("MP3 320 kbps", format == ExportFormat.MP3, { format = ExportFormat.MP3 })
                    AlterChip("FLAC", format == ExportFormat.FLAC, { format = ExportFormat.FLAC })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Sertakan efek aplikasi", style = T.body)
                        Text(
                            if (fxActive) "Efek yang sedang aktif ikut masuk ke berkas (tanpa equalizer)." else "Belum ada efek aktif di Now Playing.",
                            style = T.small,
                            color = AlterColors.Sub,
                        )
                    }
                    AlterSwitch(withFx && fxActive) { if (fxActive) withFx = it }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    app.settings.setExportPrefs(format == ExportFormat.FLAC, withFx)
                    app.downloader.enqueue(song, external = true, options = ExportOptions(format, withFx && fxActive))
                    context.toast("Mengunduh \"${song.title}\" ke ponsel...")
                    onDismiss()
                },
            ) { Text("Unduh", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", style = T.button, color = AlterColors.Sub) } },
    )
}
