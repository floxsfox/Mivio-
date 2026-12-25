package com.alterlist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.PRANK_ID
import com.alterlist.app.data.Song

fun startPrank() {
    val app = AlterApp.instance
    val base = "android.resource://${app.packageName}/"
    val song = Song(id = PRANK_ID, title = "𐋅ቹ𐌋ረ ፕꝊ 𐋅ቹ𐌋ረ ", thumbnail = base + R.drawable.prank_face, uri = base + R.raw.prank)
    app.player.playSongs(List(30) { song })
}

/** Now Playing khusus: latar hitam, tombol jeda mati. Ganti lagu apa pun untuk keluar dari prank. */
@Composable
fun PrankScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, null) {}
            .statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth()) { IconBtn(R.drawable.ic_close, onClose, tint = Color.DarkGray) }
        Image(painterResource(R.drawable.prank_face), null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
        Text("𐋅ቹ𐌋ረ ፕꝊ 𐋅ቹ𐌋ረ ", style = T.screen, color = Color.White)
        Spacer(Modifier.height(28.dp))
        Box(Modifier.size(72.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Ic(R.drawable.ic_pause, tint = Color.Black, size = 34.dp)
        }
        Spacer(Modifier.height(24.dp))
    }
}
