package com.alterlist.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.alterlist.app.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Foto profil bulat: berkas lokal (tamu), alamat foto (Google), atau huruf pertama nama. */
@Composable
fun ProfileAvatar(photo: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(AlterColors.Surface3), contentAlignment = Alignment.Center) {
        if (!photo.isNullOrBlank()) {
            AsyncImage(
                model = if (photo.startsWith("/")) File(photo) else photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                name.trim().take(1).uppercase().ifEmpty { "?" },
                style = T.screen.copy(fontSize = (size.value * 0.42f).sp),
                color = Color.White,
            )
        }
    }
}

/** Salin foto pilihan ke penyimpanan aplikasi (dikecilkan, JPEG). Mengembalikan jalur berkas, atau null bila gagal. */
private fun saveProfilePhoto(context: Context, uri: Uri): String? =
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) sample *= 2
        val bitmap =
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
        // potong jadi persegi di tengah
        val side = minOf(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        val target = Bitmap.createScaledBitmap(square, minOf(side, 640), minOf(side, 640), true)
        val out = File(context.filesDir, "profil_${System.currentTimeMillis()}.jpg")
        out.outputStream().use { target.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        out.absolutePath
    }.getOrNull()

/**
 * Layar isi profil: nama dan foto. Dipakai saat "Buat tamu" (awal masuk) dan saat mengedit profil di tab Kamu.
 * [onDone] menerima nama dan jalur foto (null = tanpa foto).
 */
@Composable
fun ProfileSetupScreen(
    title: String,
    subtitle: String,
    confirmLabel: String,
    initialName: String = "",
    initialPhoto: String? = null,
    onBack: () -> Unit,
    onDone: (String, String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    var photo by remember { mutableStateOf(initialPhoto) }
    BackHandler(onBack = onBack)
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) scope.launch { photo = withContext(Dispatchers.IO) { saveProfilePhoto(context, uri) } ?: photo }
        }
    Box(Modifier.fillMaxSize().background(AlterColors.Bg)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = T.screen, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, style = T.body, color = AlterColors.Sub, textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))
            Box(contentAlignment = Alignment.BottomEnd) {
                ProfileAvatar(photo, name, 132.dp, Modifier.bounceClick { picker.launch("image/*") })
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color.White).bounceClick { picker.launch("image/*") },
                    contentAlignment = Alignment.Center,
                ) { Ic(R.drawable.ic_plus, tint = Color.Black, size = 22.dp) }
            }
            Spacer(Modifier.height(10.dp))
            Text(if (photo == null) "Ketuk untuk memilih foto (boleh dilewati)" else "Ketuk untuk mengganti foto", style = T.small, color = AlterColors.Muted)
            Spacer(Modifier.height(28.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AlterColors.Surface2).padding(horizontal = 18.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    singleLine = true,
                    textStyle = T.title.copy(color = Color.White, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Color.White),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (name.isEmpty()) Text("Nama kamu", style = T.title, color = AlterColors.Muted)
                            inner()
                        }
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
            val ready = name.isNotBlank()
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp))
                    .background(if (ready) Color.White else AlterColors.Surface3)
                    .bounceClick(enabled = ready) { onDone(name.trim(), photo) },
                contentAlignment = Alignment.Center,
            ) {
                Text(confirmLabel, style = T.button, color = if (ready) Color.Black else AlterColors.Muted)
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(44.dp).bounceClick(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("Kembali", style = T.button, color = AlterColors.Sub)
            }
        }
    }
}
