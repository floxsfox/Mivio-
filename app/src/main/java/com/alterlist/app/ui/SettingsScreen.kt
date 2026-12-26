package com.alterlist.app.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.system.AppLog
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.mochy.LocalGlassState
import com.alterlist.app.mochy.SearchColors
import com.alterlist.app.data.AccountMode
import com.alterlist.app.data.Backup
import com.alterlist.app.data.DeviceProfile
import com.alterlist.app.data.UiStyle
import com.alterlist.app.data.GameDetect
import com.alterlist.app.data.SOUNDCLOUD_API_DEFAULT
import com.alterlist.app.system.GameDetector
import com.alterlist.app.system.GameModeController
import com.alterlist.app.data.LinkHandler
import com.alterlist.app.data.TRANSLATE_LANGS
import com.alterlist.app.system.PermissionHelper
import kotlinx.coroutines.launch
import java.io.File

private enum class Section(val title: String, @DrawableRes val icon: Int) {
    VISUALY("Visualy", R.drawable.ic_sparkle),
    NOWPLAYING("Now Playing", R.drawable.ic_album), // sub-halaman Visualy, tidak tampil di daftar utama
    BARTAB("Bar tab", R.drawable.ic_sparkle), // sub-halaman Visualy
    PLAYBACK("Pemutaran", R.drawable.ic_play),
    SOURCES("Sumber musik", R.drawable.ic_music_note),
    AUDIO("Audio", R.drawable.ic_sliders),
    GAME("Mode game", R.drawable.ic_gamepad),
    DYNAMIC("Dynamic bar", R.drawable.ic_music_note),
    IMPORT("Impor playlist", R.drawable.ic_plus),
    LYRICS("Lirik", R.drawable.ic_music_note),
    LOCAL("Musik di perangkat", R.drawable.ic_phone),
    RECO("Rekomendasi", R.drawable.ic_sparkle),
    DOWNLOADS("Unduhan dan penyimpanan", R.drawable.ic_download),
    DATA("Data", R.drawable.ic_history),
    DEBUG("Fitur debug", R.drawable.ic_equalizer),
    LOG("Log dan galat", R.drawable.ic_queue),
    SELECT("Select feature", R.drawable.ic_sparkle),
    ABOUT("Tentang", R.drawable.ic_info),
}

/** Pengaturan dikelompokkan per kategori: halaman utama berisi daftar kategori, tiap kategori membuka halamannya sendiri. */
@Composable
fun SettingsScreen(padding: PaddingValues, onBack: () -> Unit, onLogin: () -> Unit) {
    val app = AlterApp.instance
    val ui = LocalUi.current
    val context = LocalContext.current
    val account by app.account.state.collectAsState()
    val lib by app.library.data.collectAsState()
    val scope = rememberCoroutineScope()
    val st by app.settings.state.collectAsState()
    val output by app.audioOutput.active.collectAsState()
    val local by app.localMusic.state.collectAsState()
    var section by rememberSaveable { mutableStateOf<Section?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var linkOpen by remember { mutableStateOf(false) }
    var audioGranted by remember { mutableStateOf(PermissionHelper.hasAudioAccess(context)) }
    var scIdOpen by remember { mutableStateOf(false) }
    var scBaseOpen by remember { mutableStateOf(false) }
    var gamePickerOpen by remember { mutableStateOf(false) }
    var overlayOk by remember { mutableStateOf(GameDetector.hasOverlayPermission(context)) }
    var usageOk by remember { mutableStateOf(GameDetector.hasUsageAccess(context)) }
    // Layar izin dibuka lewat launcher supaya status diperbarui begitu pengguna kembali ke Mivio
    val overlayLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            overlayOk = GameDetector.hasOverlayPermission(context)
            usageOk = GameDetector.hasUsageAccess(context)
            GameModeController.sync(context)
            com.alterlist.app.system.DynamicBarController.sync(context)
            com.alterlist.app.system.LockLyricsController.sync(context)
        }
    val usageLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            overlayOk = GameDetector.hasOverlayPermission(context)
            usageOk = GameDetector.hasUsageAccess(context)
            GameModeController.sync(context)
            com.alterlist.app.system.DynamicBarController.sync(context)
        }
    var logOpen by remember { mutableStateOf(false) }
    var logTick by remember { mutableStateOf(0) }
    val logExportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AppLog.exportTo(context, uri) }
                    context.toast(if (ok) "Log tersimpan" else "Gagal menyimpan log")
                }
            }
        }
    var confirmSignOut by remember { mutableStateOf(false) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var editProfile by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var perfOpen by remember { mutableStateOf(false) }
    var confirmClearStats by remember { mutableStateOf(false) }
    var cacheTick by remember { mutableStateOf(0) }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            audioGranted = granted
            if (granted) scope.launch { app.localMusic.refresh() }
        }
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok = Backup.exportTo(context, app.library, uri)
                    context.toast(if (ok) "Cadangan tersimpan" else "Gagal menyimpan")
                }
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    val n = Backup.restore(context, app.library, uri)
                    context.toast(if (n != null) "Dipulihkan ($n item)" else "Berkas tidak valid")
                }
            }
        }

    val parent = if (section == Section.NOWPLAYING || section == Section.BARTAB) Section.VISUALY else null
    BackHandler(enabled = section != null) { section = parent }
    BackHandler(enabled = profileOpen) { profileOpen = false }
    val current = section

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                RoundBack { if (current != null) section = parent else if (profileOpen) profileOpen = false else onBack() }
                if (!profileOpen) {
                    Text(current?.title ?: "Pengaturan", style = T.screen.copy(fontSize = 34.sp), modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
                }
            }
        }

        val name = account.name.ifBlank { if (account.mode == AccountMode.GOOGLE) "Akun Google" else "Tamu" }
        if (current == null && profileOpen) {
            // ------------------------------------------------ halaman profil
            item {
                Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ProfileAvatar(account.photo, name, 120.dp)
                    Text(name, style = T.screen.copy(fontSize = 28.sp), modifier = Modifier.padding(top = 16.dp))
                    Text(if (account.mode == AccountMode.GOOGLE) account.email else "Profil lokal di perangkat ini", style = T.small, color = AlterColors.Sub)
                    Text("Ubah foto", style = T.button, modifier = Modifier.padding(top = 14.dp).clip(CircleShape).background(GroupBg).clickable { editProfile = true }.padding(horizontal = 24.dp, vertical = 10.dp))
                }
            }
            item {
                Group {
                    GroupRow(R.drawable.ic_user, "Ubah nama") { editProfile = true }
                    GroupRow(R.drawable.ic_chart, "Lihat statistik") { ui.navigate(Route.Stats) }
                }
            }
            item {
                Group {
                    if (account.mode == AccountMode.GOOGLE) {
                        GroupRow(R.drawable.ic_arrow_up, "Keluar", tint = Color(0xFFFF453A)) { confirmSignOut = true }
                    } else {
                        GroupRow(R.drawable.ic_user, "Masuk dengan Google", onClick = onLogin)
                    }
                }
            }
        } else if (current == null) {
            // ------------------------------------------------ halaman utama gaya kelompok kartu
            item {
                androidx.compose.foundation.text.BasicTextField(
                    query, { query = it }, singleLine = true, textStyle = T.title.copy(color = Color.White),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    decorationBox = { field ->
                        Row(Modifier.clip(CircleShape).background(GroupBg).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ic(R.drawable.ic_search, tint = AlterColors.Sub, size = 20.dp)
                            Spacer(Modifier.width(12.dp))
                            Box { if (query.isEmpty()) Text("Cari di pengaturan", style = T.title, color = AlterColors.Sub); field() }
                        }
                    },
                )
            }
            if (query.isBlank()) {
                item { Text("Akun Mivio", style = T.small, color = AlterColors.Sub, modifier = Modifier.padding(start = 32.dp, top = 12.dp)) }
                item {
                    Group {
                        Row(Modifier.fillMaxWidth().clickable { profileOpen = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            ProfileAvatar(account.photo, name, 48.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(name, style = T.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub)
                        }
                        GroupRow(R.drawable.ic_arrow_up, "Cadangkan sekarang") { exportLauncher.launch("mivio-cadangan.json") }
                        GroupRow(R.drawable.ic_download, "Pulihkan dari berkas") { importLauncher.launch(arrayOf("application/json", "*/*")) }
                    }
                }
            }
            val groups = listOf(
                listOf(Section.PLAYBACK, Section.LYRICS, Section.AUDIO),
                listOf(Section.VISUALY, Section.DYNAMIC, Section.GAME),
                listOf(Section.SOURCES, Section.IMPORT, Section.LOCAL, Section.RECO),
                listOf(Section.DOWNLOADS, Section.DATA, Section.DEBUG),
                listOf(Section.SELECT),
            )
            if ("Performa".contains(query.trim(), ignoreCase = true)) {
                item(key = "perf") { Group { GroupRow(R.drawable.ic_equalizer, "Performa: " + Perf.names[Perf.level]) { perfOpen = true } } }
            }
            groups.forEach { g ->
                val shown = g.filter { it.title.contains(query.trim(), ignoreCase = true) }
                if (shown.isNotEmpty()) {
                    item(key = "g" + g.first().name) { Group { shown.forEach { sec -> GroupRow(sec.icon, sec.title) { section = sec } } } }
                }
            }
        } else {
            when (current) {
                Section.VISUALY -> {
                    item {
                        SettingRow(
                            "Now Playing",
                            value = NP_STYLES[st.debugNpStyle.coerceIn(0, NP_STYLES.lastIndex)].first,
                            onClick = { section = Section.NOWPLAYING },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow(
                            "Bar tab",
                            value = BAR_STYLES[st.barTab].first,
                            onClick = { section = Section.BARTAB },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item { SettingsHeader("Tema aplikasi") }
                    item {
                        Text(
                            "Pilih tampilan aplikasi. Perubahan langsung berlaku di seluruh aplikasi tanpa perlu membuka ulang.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    UiStyle.entries.forEach { style ->
                        item(key = "visualy_" + style.key) {
                            StyleCard(style, selected = st.uiStyle == style.key) { app.settings.setUiStyle(style) }
                        }
                    }
                }
                Section.BARTAB -> {
                    BAR_STYLES.forEachIndexed { i, style ->
                        item(key = "bar_$i") {
                            var preview by remember { mutableIntStateOf(0) }
                            val items = listOf(NavSpec("Beranda", R.drawable.ic_home, R.drawable.ic_home_fill), NavSpec("Cari", R.drawable.ic_search, R.drawable.ic_search_fill), NavSpec("Koleksi", R.drawable.ic_library, R.drawable.ic_library_fill), NavSpec("Kamu", R.drawable.ic_user, R.drawable.ic_user))
                            val supported = barSupported(i)
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(20.dp)).background(Color(0xFF141416)),
                            ) {
                                Column(Modifier.fillMaxWidth().clickable(enabled = supported) { app.settings.setBarTab(i) }.padding(16.dp)) {
                                    Text(style.first + if (st.barTab == i) "  •  Dipakai" else "", style = T.title, color = Color.White)
                                    Text(if (supported) style.second else "Butuh Android 13 atau lebih baru.", style = T.small, color = AlterColors.Sub)
                                }
                                if (i != 0) {
                                    // Halaman ini ikut direkam kaca latar (glassRoot). Bar "Cari terpisah" punya kaca sendiri,
                                    // jadi di pratinjau ia tidak boleh membaca rekaman itu: menggambar dirinya sendiri = crash.
                                    CompositionLocalProvider(LocalGlassState provides null) {
                                        Box(Modifier.consumeWindowInsets(WindowInsets.navigationBars)) {
                                            BarPreview(i, preview, { preview = it }, items)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Section.NOWPLAYING -> {
                    item {
                        Text(
                            "Pilih tampilan layar pemutar. Langsung berlaku.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    NP_STYLES.forEachIndexed { i, p ->
                        item(key = "nowplaying_$i") {
                            NowPlayingStyleCard(i, p.first, p.second, selected = st.debugNpStyle == i) { app.settings.setDebugNpStyle(i) }
                        }
                    }
                }
                Section.SELECT -> {
                    item { SettingRow("Mini game") { AlterSwitch(st.miniGames) { app.settings.setMiniGames(it) } } }
                    item { SettingRow("Data aplikasi", onClick = { startPrank(); ui.openPlayer() }) {} }
                }
                Section.PLAYBACK -> {
                    item { SettingRow("Putar otomatis") { AlterSwitch(lib.autoplay) { app.library.setAutoplay(it) } } }
                    item { SettingRow("Sesi pribadi") { AlterSwitch(lib.privateSession) { app.library.setPrivateSession(it) } } }
                    item { SettingRow("Lewati bagian hening") { AlterSwitch(st.skipSilence) { app.settings.setSkipSilence(it) } } }
                    item {
                        ChipSetting("Fade antar lagu") {
                            listOf(0 to "Mati", 2000 to "2 dtk", 4000 to "4 dtk", 6000 to "6 dtk", 8000 to "8 dtk").forEach { (ms, label) ->
                                AlterChip(label, st.fadeMs == ms, { app.settings.setFadeMs(ms) })
                            }
                        }
                    }
                    item { SettingRow("Putar dari tautan", onClick = { linkOpen = true }) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) } }
                }
                Section.SOURCES -> {
                    item { SettingsHeader("Sumber lagu") }
                    item {
                        SettingRow("YouTube Music (InnerTubeX)") {
                            AlterSwitch(st.useYoutube) { on ->
                                if (!app.settings.setUseYoutube(on)) context.toast("Minimal satu sumber harus aktif")
                            }
                        }
                    }
                    item {
                        SettingRow("SoundCloud (NewPipeExtractor)") {
                            AlterSwitch(st.useSoundcloud) { on ->
                                if (!app.settings.setUseSoundcloud(on)) context.toast("Minimal satu sumber harus aktif")
                            }
                        }
                    }
                    item {
                        Text(
                            "Pencarian menampilkan hasil dari semua sumber yang aktif (lagu, artis, dan playlist SoundCloud juga bisa dicari). Lagu SoundCloud bertanda SC dan diputar penuh (bukan cuplikan) lewat NewPipeExtractor, tidak resmi seperti InnerTubeX untuk YouTube Music. Lagu eksplisit bertanda E. Beranda dan rekomendasi memakai YouTube Music, jadi kosong bila YouTube Music dimatikan. Semua lagu YouTube Music dan SoundCloud bisa diunduh.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                Section.GAME -> {
                    item {
                        SettingRow("Aktifkan mode game") {
                            AlterSwitch(st.gameMode) { on ->
                                app.settings.setGameMode(on)
                                GameModeController.sync(context)
                                if (on && !GameModeController.permissionsReady(context)) context.toast("Lengkapi izin di bawah dulu supaya panel bisa muncul")
                            }
                        }
                    }
                    item {
                        Text(
                            "Saat game berjalan, tepi kiri layar diberi pemicu kecil. Geser pemicu ke kanan untuk membuka panel musik (lagu, playlist, efek suara, pencarian) di atas game, tanpa membuka Mivio.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item { SettingsHeader("Izin") }
                    item {
                        SettingRow(
                            "Tampil di atas aplikasi lain",
                            value = if (overlayOk) "Aktif" else "Belum",
                            onClick = {
                                overlayLauncher.launch(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:" + context.packageName),
                                    ),
                                )
                            },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow(
                            "Akses penggunaan aplikasi",
                            value = if (usageOk) "Aktif" else if (st.gameDetect == GameDetect.ALWAYS) "Tidak perlu" else "Belum",
                            onClick = { usageLauncher.launch(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item {
                        Text(
                            "Akses penggunaan dipakai untuk tahu game mana yang sedang terbuka. Cari Mivio di daftarnya lalu aktifkan.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item { SettingsHeader("Deteksi game") }
                    item {
                        ChipSetting("Cara mengenali game") {
                            AlterChip("Otomatis", st.gameDetect == GameDetect.AUTO, { app.settings.setGameDetect(GameDetect.AUTO); GameModeController.sync(context) })
                            AlterChip("Manual", st.gameDetect == GameDetect.MANUAL, { app.settings.setGameDetect(GameDetect.MANUAL); GameModeController.sync(context) })
                            AlterChip("Selalu tampil", st.gameDetect == GameDetect.ALWAYS, { app.settings.setGameDetect(GameDetect.ALWAYS); GameModeController.sync(context) })
                        }
                    }
                    item {
                        SettingRow("Pilih game manual", value = "${st.gameApps.size} dipilih", onClick = { gamePickerOpen = true }) {
                            Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub)
                        }
                    }
                    item {
                        Text(
                            "Otomatis: memakai kategori game dari sistem, daftar game populer, dan game pilihanmu. Manual: hanya game pilihanmu. Selalu tampil: pemicu ada di semua aplikasi kecuali Mivio. Android tidak membuka status \"mode game\" bawaan tiap merek ponsel, jadi pengenalan memakai cara-cara ini.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item { SettingsHeader("Tampilan") }
                    item {
                        ChipSetting("Posisi pemicu di tepi kiri") {
                            listOf(0.2f to "Atas", 0.5f to "Tengah", 0.8f to "Bawah").forEach { (y, label) ->
                                AlterChip(label, kotlin.math.abs(st.gameTriggerY - y) < 0.08f, { app.settings.setGameTriggerY(y) })
                            }
                        }
                    }
                    item { SettingRow("Notifikasi lagu berikutnya") { AlterSwitch(st.gameSongNotif) { app.settings.setGameSongNotif(it) } } }
                    item {
                        Text(
                            "Saat lagu berganti di dalam game, sebuah bola (cover lagu) jatuh dari atas layar, memanjang menjadi pil kecil berisi judul lagu, lalu kembali menjadi bola dan terlempar ke atas. Tidak menghalangi sentuhan ke game.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                Section.AUDIO -> {
                    item { SettingRow("Efek suara, 3D dan 8D", onClick = { ui.fxOpen = true }) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) } }
                    item {
                        SettingRow("Perangkat audio", value = output.name, onClick = { ui.outputOpen = true }) {
                            Ic(outputIcon(output.kind), tint = if (output.isBluetooth) Color(0xFF6FB6FF) else AlterColors.Sub)
                        }
                    }
                    item { SettingRow("Notifikasi perangkat audio") { AlterSwitch(st.outputToast) { app.settings.setOutputToast(it) } } }
                    item { SettingsHeader("Profil otomatis") }
                    item {
                        ChipSetting("Bluetooth") {
                            DeviceProfile.options.forEach { (v, label) -> AlterChip(label, st.profileBluetooth == v, { app.settings.setProfileBluetooth(v) }) }
                        }
                    }
                    item {
                        ChipSetting("Headset berkabel") {
                            DeviceProfile.options.forEach { (v, label) -> AlterChip(label, st.profileWired == v, { app.settings.setProfileWired(v) }) }
                        }
                    }
                    item {
                        ChipSetting("Speaker ponsel") {
                            DeviceProfile.options.forEach { (v, label) -> AlterChip(label, st.profilePhone == v, { app.settings.setProfilePhone(v) }) }
                        }
                    }
                }
                Section.DYNAMIC -> {
                    item {
                        SettingRow("Aktifkan dynamic bar") {
                            AlterSwitch(st.dynamicBar) { on ->
                                app.settings.setDynamicBar(on)
                                if (on && !overlayOk) {
                                    context.toast("Beri izin \"Tampil di atas aplikasi lain\" dulu supaya dynamic bar bisa muncul")
                                    overlayLauncher.launch(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:" + context.packageName),
                                        ),
                                    )
                                }
                                com.alterlist.app.system.DynamicBarController.sync(context)
                            }
                        }
                    }
                    item {
                        Text(
                            "Pil musik kecil melingkari kamera depan: cover dan visualizer berwarna sesuai cover album. Ketuk untuk membuka kontrol (acak, sebelumnya, putar, berikutnya, ulang / ulang 1 lagu). Terbuka sendiri sebentar saat lagu berganti. Tersembunyi saat Mivio terbuka dan saat layar landscape.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item {
                        SettingRow(
                            "Tampil di atas aplikasi lain",
                            value = if (overlayOk) "Aktif" else "Belum",
                            onClick = {
                                overlayLauncher.launch(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:" + context.packageName),
                                    ),
                                )
                            },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item {
                        ChipSetting("Bentuk kamera") {
                            AlterChip("Otomatis", st.dynamicBarCamera == "auto", { app.settings.setDynamicBarCamera("auto") })
                            AlterChip("Tompel", st.dynamicBarCamera == "tompel", { app.settings.setDynamicBarCamera("tompel") })
                            AlterChip("Menyatu", st.dynamicBarCamera == "menyatu", { app.settings.setDynamicBarCamera("menyatu") })
                        }
                    }
                    item {
                        Text(
                            "Otomatis membaca kamera dari sistem. Tompel = kamera berupa lubang bulat yang tidak menyatu dengan tepi atas (pil melingkarinya). Menyatu = poni atau kamera yang menyatu dengan tepi (pil menempel di tepi atas). Pilih manual bila ponselmu tidak melaporkan posisi kamera.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                Section.IMPORT -> {
                    item { SettingRow("Impor playlist sekarang", onClick = { ui.importOpen = true }) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) } }
                    item {
                        Text(
                            "Tempel tautan playlist publik dari Spotify, Apple Music, SoundCloud, atau YouTube Music. Tiap lagu dicari di YouTube Music lalu disimpan sebagai playlist di Koleksi. Daftar judul lagu (satu per baris) atau berkas CSV dari Exportify juga bisa.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    item { SettingsHeader("SoundCloud") }
                    item {
                        SettingRow(
                            "Client ID API",
                            value = if (st.soundcloudClientId.isBlank()) "Otomatis" else st.soundcloudClientId.take(6) + "..." + st.soundcloudClientId.takeLast(4),
                            onClick = { scIdOpen = true },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow(
                            "Alamat API",
                            value = st.soundcloudApiBase.removePrefix("https://"),
                            onClick = { scBaseOpen = true },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow(
                            "Kembalikan ke bawaan",
                            onClick = {
                                app.settings.setSoundcloudClientId("")
                                app.settings.setSoundcloudApiBase(SOUNDCLOUD_API_DEFAULT)
                                context.toast("API SoundCloud dikembalikan ke bawaan")
                            },
                        ) { Ic(R.drawable.ic_refresh, tint = AlterColors.Sub) }
                    }
                    item {
                        Text(
                            "Dipakai untuk impor playlist, pencarian artis dan playlist SoundCloud, serta sebagai cadangan bila NewPipeExtractor gagal menemukan Client ID. Kosongkan Client ID agar dicari otomatis dari situs SoundCloud. Kalau muncul pesan ID ditolak, tempel Client ID milikmu di sini. Alamat API bisa diganti bila SoundCloud memindahkannya.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
                Section.LYRICS -> {
                    item {
                        ChipSetting("Terjemahan") {
                            AlterChip("Mati", st.translateLang.isEmpty(), { app.settings.setTranslateLang("") })
                            TRANSLATE_LANGS.forEach { l -> AlterChip(l.label, st.translateLang == l.code, { app.settings.setTranslateLang(l.code) }) }
                        }
                    }
                    item {
                        ChipSetting("Geser waktu lirik") {
                            listOf(-1000 to "-1,0", -500 to "-0,5", 0 to "0", 500 to "+0,5", 1000 to "+1,0").forEach { (ms, label) ->
                                AlterChip(label, st.lyricOffsetMs == ms, { app.settings.setLyricOffsetMs(ms) })
                            }
                        }
                    }
                    item { SettingsHeader("Layar kunci") }
                    item {
                        SettingRow("Lirik di layar kunci") {
                            AlterSwitch(st.lockLyrics) { on ->
                                app.settings.setLockLyrics(on)
                                if (on && !overlayOk) {
                                    context.toast("Beri izin \"Tampil di atas aplikasi lain\" dulu supaya lirik bisa muncul di layar kunci")
                                    overlayLauncher.launch(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:" + context.packageName),
                                        ),
                                    )
                                }
                                com.alterlist.app.system.LockLyricsController.sync(context)
                            }
                        }
                    }
                    item {
                        ChipSetting("Gaya layar kunci") {
                            AlterChip("Vinyl", st.lockStyle == 0, { app.settings.setLockStyle(0) })
                            AlterChip("Vinyl Sun", st.lockStyle == 1, { app.settings.setLockStyle(1) })
                        }
                    }
                    item {
                        Text(
                            "Saat layar mati dan lagu sedang diputar, lirik tampil landscape bersama vinyl di atas layar kunci. Geser lengan jarum untuk melompat, geser ke atas untuk membuka kunci. Perlu izin \"Tampil di atas aplikasi lain\" (" + (if (overlayOk) "sudah aktif" else "belum aktif") + "). Sebagian HP membatasi aplikasi membuka halaman dari latar belakang, jadi hasilnya bisa berbeda antar merek.",
                            style = T.tiny,
                            color = AlterColors.Muted,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        )
                    }
                }
                Section.LOCAL -> {
                    item {
                        SettingRow("Pindai ulang", value = "${local.songs.size} lagu", onClick = {
                            scope.launch { app.localMusic.refresh() }
                            context.toast("Memindai...")
                        }) { Ic(R.drawable.ic_refresh, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow(
                            "Izin akses musik",
                            value = if (audioGranted) "Diizinkan" else "Belum",
                            onClick = if (audioGranted) null else ({ permissionLauncher.launch(PermissionHelper.audioPermission()) }),
                        ) { Ic(if (audioGranted) R.drawable.ic_check else R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item {
                        ChipSetting("Abaikan audio pendek") {
                            listOf(0 to "Semua", 10 to "< 10 dtk", 20 to "< 20 dtk", 30 to "< 30 dtk", 60 to "< 1 mnt").forEach { (sec, label) ->
                                AlterChip(label, st.localMinSeconds == sec, {
                                    app.settings.setLocalMinSeconds(sec)
                                    scope.launch { app.localMusic.refresh() }
                                })
                            }
                        }
                    }
                    item { SettingRow("Buka musik di perangkat", onClick = { ui.navigate(Route.Local) }) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) } }
                }
                Section.RECO -> {
                    item {
                        SettingRow("Genre favorit", value = if (lib.tastePicks.isEmpty()) "Belum dipilih" else "${lib.tastePicks.size} dipilih", onClick = { pickerOpen = true }) {
                            Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub)
                        }
                    }
                    item { SettingRow("Rekap musikmu", onClick = { ui.navigate(Route.Stats) }) { Ic(R.drawable.ic_chart, tint = AlterColors.Sub) } }
                    item { SettingRow("Atur ulang rekomendasi", onClick = { confirmClearStats = true }) {} }
                }
                Section.DOWNLOADS -> {
                    item {
                        SettingRow(
                            "Unduhan",
                            value = "${lib.downloads.size} lagu • ${formatBytes(lib.downloads.sumOf { it.bytes })}",
                            onClick = { ui.navigate(Route.Downloads) },
                        ) { Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub) }
                    }
                    item { SettingRow("Unduh otomatis lagu disukai (Wi-Fi)") { AlterSwitch(st.autoDownloadLiked) { app.settings.setAutoDownloadLiked(it) } } }
                    item {
                        val cacheBytes =
                            remember(cacheTick) {
                                (File(context.cacheDir, "lyrics").listFiles()?.sumOf { it.length() } ?: 0L) + app.translator.cacheBytes()
                            }
                        SettingRow("Cache lirik dan terjemahan", value = formatBytes(cacheBytes), onClick = {
                            File(context.cacheDir, "lyrics").listFiles()?.forEach { it.delete() }
                            app.translator.clearCache()
                            cacheTick++
                            context.toast("Cache dibersihkan")
                        }) { Ic(R.drawable.ic_trash, tint = AlterColors.Sub) }
                    }
                }
                Section.DATA -> {
                    item {
                        SettingRow("Hapus riwayat putar", value = "${lib.recent.size}", onClick = {
                            app.library.clearRecent()
                            context.toast("Dihapus")
                        }) {}
                    }
                    item {
                        SettingRow("Hapus riwayat pencarian", value = "${lib.searches.size}", onClick = {
                            app.library.clearSearches()
                            context.toast("Dihapus")
                        }) {}
                    }
                    item { SettingRow("Cadangkan pustaka", onClick = { exportLauncher.launch("alterlist-cadangan.json") }) { Ic(R.drawable.ic_arrow_up, tint = AlterColors.Sub) } }
                    item { SettingRow("Pulihkan pustaka", onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) { Ic(R.drawable.ic_download, tint = AlterColors.Sub) } }
                }
                Section.DEBUG -> {
                    item {
                        Text(
                            "Fitur yang masih dalam percobaan. Bisa berubah, tidak stabil, atau dihapus sewaktu-waktu.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item { SettingRow("Info audio di Now Playing") { AlterSwitch(st.audioInfo) { app.settings.setAudioInfo(it) } } }
                    item {
                        SettingRow("Bersihkan cache lirik") {
                            AlterChip("Bersihkan", false, { context.toast("${app.lyrics.clearCache()} berkas lirik dihapus") })
                        }
                    }
                    item { SettingRow("Visual nada") { AlterSwitch(st.debugNoteVisual) { app.settings.setDebugNoteVisual(it) } } }
                    item {
                        Text(
                            "Cincin 12 nada (Do, Re, Mi, Fa, Sol, La, Si beserta kruisnya) yang menyala sesuai nada yang terdengar di lagu. Di Now Playing, ketuk sampul: sampul, Wave Candy, lalu Visual nada.",
                            style = T.tiny,
                            color = AlterColors.Muted,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        )
                    }
                }
                Section.LOG -> {
                    item {
                        Text(
                            "Berisi crash, galat, dan jejak ringkas pemutaran (pergantian lagu, SoundCloud, notifikasi game, memori). Disimpan hanya di perangkat ini. Kalau aplikasi tiba-tiba berhenti, buka bagian ini lalu unduh atau salin log dan kirim ke pengembang.",
                            style = T.small,
                            color = AlterColors.Sub,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item {
                        val summary = remember(logTick) { "${AppLog.sizeBytes() / 1024} KB, ${AppLog.crashCount()} crash, ${AppLog.errorCount()} galat" }
                        SettingRow("Ringkasan", value = summary) {}
                    }
                    item {
                        SettingRow("Lihat log", onClick = {
                            logTick++
                            logOpen = true
                        }) { Ic(R.drawable.ic_queue, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow("Unduh log (.txt)", onClick = {
                            logExportLauncher.launch("alterlist-log-${java.time.LocalDate.now()}.txt")
                        }) { Ic(R.drawable.ic_download, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow("Salin log", onClick = {
                            val text = AppLog.readTail(150_000)
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Log Mivio", text))
                            context.toast("Log disalin (bagian terakhir)")
                        }) { Ic(R.drawable.ic_share, tint = AlterColors.Sub) }
                    }
                    item {
                        SettingRow("Hapus log", onClick = {
                            AppLog.clear()
                            logTick++
                            context.toast("Log dihapus")
                        }) { Ic(R.drawable.ic_trash, tint = AlterColors.Sub) }
                    }
                }
                Section.ABOUT -> {
                    item { SettingRow("Tentang Mivio", onClick = { ui.navigate(Route.About) }) { Ic(R.drawable.ic_info, tint = AlterColors.Sub) } }
                    item { SettingRow("Developer", onClick = { ui.navigate(Route.Developer) }) { Ic(R.drawable.ic_user, tint = AlterColors.Sub) } }
                }
            }
        }
    }

    if (logOpen) {
        val logText = remember(logTick) { AppLog.readTail(60_000).ifBlank { "(log kosong)" } }
        BottomSheetDialog({ logOpen = false }) {
            val logScroll = rememberScrollState()
            androidx.compose.runtime.LaunchedEffect(logText) {
                kotlinx.coroutines.delay(80)
                logScroll.scrollTo(logScroll.maxValue)
            }
            Text("Log (bagian terakhir)", style = T.title, color = androidx.compose.ui.graphics.Color.White, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
            Box(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(logScroll).padding(horizontal = 16.dp, vertical = 4.dp)) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(
                        logText,
                        style =
                            androidx.compose.ui.text.TextStyle(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                            ),
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (pickerOpen) {
        BottomSheetDialog({ pickerOpen = false }) {
            Column(Modifier.heightIn(max = 600.dp).verticalScroll(rememberScrollState())) {
                TastePickerCard(
                    initial = lib.tastePicks,
                    onSave = {
                        app.library.setTastePicks(it)
                        pickerOpen = false
                        context.toast("Disimpan")
                    },
                    title = "Genre favorit",
                )
            }
        }
    }
    if (linkOpen) {
        TextInputDialog(
            title = "Putar dari tautan",
            initial = "",
            confirmLabel = "Putar",
            placeholder = "Tempel tautan YouTube",
            onDismiss = { linkOpen = false },
            onConfirm = { text ->
                linkOpen = false
                scope.launch {
                    val ok = LinkHandler.play(app, text)
                    if (!ok) context.toast("Tautan tidak dikenali")
                }
            },
        )
    }
    if (scIdOpen) {
        TextInputDialog(
            title = "Client ID SoundCloud",
            initial = st.soundcloudClientId,
            confirmLabel = "Simpan",
            placeholder = "Kosong = otomatis",
            onDismiss = { scIdOpen = false },
            onConfirm = { v ->
                scIdOpen = false
                app.settings.setSoundcloudClientId(v)
            },
        )
    }
    if (scBaseOpen) {
        TextInputDialog(
            title = "Alamat API SoundCloud",
            initial = st.soundcloudApiBase,
            confirmLabel = "Simpan",
            placeholder = SOUNDCLOUD_API_DEFAULT,
            onDismiss = { scBaseOpen = false },
            onConfirm = { v ->
                scBaseOpen = false
                app.settings.setSoundcloudApiBase(v)
            },
        )
    }
    if (gamePickerOpen) {
        GameAppPickerDialog(
            selected = st.gameApps,
            onDismiss = { gamePickerOpen = false },
            onSave = {
                gamePickerOpen = false
                app.settings.setGameApps(it)
            },
        )
    }
    if (perfOpen) PerfDialog { perfOpen = false }
    if (editProfile) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { editProfile = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ProfileSetupScreen(
                title = "Edit profil",
                subtitle = "Ubah nama dan foto profilmu.",
                confirmLabel = "Simpan",
                initialName = account.name,
                initialPhoto = account.photo,
                onBack = { editProfile = false },
                onDone = { n, p ->
                    app.account.updateProfile(n, p, context)
                    editProfile = false
                },
            )
        }
    }
    if (confirmSignOut) {
        ConfirmDialog(
            title = "Keluar dari akun?",
            message = "Kamu akan kembali menjadi tamu.",
            confirmLabel = "Keluar",
            onDismiss = { confirmSignOut = false },
            onConfirm = {
                confirmSignOut = false
                app.account.signOut()
                app.yt.setAccount(null)
            },
        )
    }
    if (confirmClearStats) {
        ConfirmDialog(
            title = "Atur ulang rekomendasi?",
            message = "Statistik putar dihapus.",
            confirmLabel = "Atur ulang",
            onDismiss = { confirmClearStats = false },
            onConfirm = {
                confirmClearStats = false
                app.library.clearStats()
                app.recommender.clear()
            },
        )
    }
}

@Composable
private fun SettingsHeader(text: String) {
    Text(
        text,
        style = T.title.copy(fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
        color = Color.White,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 8.dp),
    )
}

/** Lima tampilan Now Playing: nama + penjelasan singkat beserta sumber inspirasinya. */
private val NP_STYLES =
    listOf(
        "Klasik" to "Tampilan asli: sampul persegi di tengah dengan latar warna sampul.",
        "Layar penuh" to "Sampul memenuhi seluruh layar, kontrol di atas bayangan gelap. Terinspirasi tes desain layar penuh YouTube Music dan gaya Apple Music.",
        "Vinyl" to "Sampul menjadi label piringan hitam yang berputar saat lagu jalan, dengan lengan jarum. Terinspirasi desain player vinyl di Dribbble/Behance dan usulan di komunitas Spotify.",
        "Kaca" to "Sampul diburamkan jadi latar dan sampul asli dibingkai panel kaca. Terinspirasi Apple Music dan konsep Spotify bergaya kaca.",
        "Poster" to "Gaya Poster dari Mochy: sampul bulat besar dari pojok kiri atas, lirik besar di bawahnya, judul di baris bawah. Tanpa lirik, visualizer mengelilingi sampul.",
        "Imersif" to "Sampul penuh yang melebur ke warna lagu, lirik mini di bawah artis, dan kartu lagu berikutnya.",
    )

/** Kartu pilihan gaya Now Playing dengan gambaran kecil tata letaknya. */
@Composable
private fun NowPlayingStyleCard(style: Int, name: String, description: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(shape)
            .background(SearchColors.Field)
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.85f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 54.dp, height = 96.dp).clip(RoundedCornerShape(10.dp))) {
            val w = size.width
            val h = size.height
            val art = Color.White.copy(alpha = 0.38f)
            val line = Color.White.copy(alpha = 0.75f)
            val round = CornerRadius(3.dp.toPx())
            drawRect(Color(0xFF0C0C0E))
            when (style) {
                0 -> drawRoundRect(art, Offset(w * 0.14f, h * 0.13f), Size(w * 0.72f, w * 0.72f), round)
                1 -> drawRect(Color.White.copy(alpha = 0.26f), Offset.Zero, Size(w, h * 0.66f))
                2 -> {
                    val c = Offset(w * 0.5f, h * 0.34f)
                    drawCircle(Color(0xFF2A2A2E), w * 0.40f, c)
                    drawCircle(Color.White.copy(alpha = 0.16f), w * 0.29f, c, style = Stroke(1.dp.toPx()))
                    drawCircle(art, w * 0.16f, c)
                }
                3 -> {
                    drawRect(Color.White.copy(alpha = 0.12f))
                    drawRoundRect(Color.White.copy(alpha = 0.14f), Offset(w * 0.10f, h * 0.10f), Size(w * 0.80f, w * 0.80f), round)
                    drawRoundRect(art, Offset(w * 0.20f, h * 0.10f + w * 0.10f), Size(w * 0.60f, w * 0.60f), round)
                }
                else -> drawCircle(art, w * 1.05f, Offset(w * 0.12f, -h * 0.08f))
            }
            drawRoundRect(line, Offset(w * 0.14f, h * 0.66f), Size(w * 0.52f, 3.dp.toPx()), round)
            drawRoundRect(art, Offset(w * 0.14f, h * 0.72f), Size(w * 0.34f, 2.dp.toPx()), round)
            drawRoundRect(art, Offset(w * 0.14f, h * 0.80f), Size(w * 0.72f, 2.dp.toPx()), round)
            drawCircle(line, 5.dp.toPx(), Offset(w * 0.5f, h * 0.90f))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = T.title)
            Spacer(Modifier.size(4.dp))
            Text(description, style = T.tiny, color = AlterColors.Sub)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(20.dp).border(2.dp, Color.White.copy(alpha = if (selected) 1f else 0.35f), CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GroupBg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = T.title, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, style = T.small, color = AlterColors.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
            Spacer(Modifier.width(8.dp))
        }
        trailing()
    }
}

@Composable
private fun ChipSetting(title: String, chips: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GroupBg)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(title, style = T.title)
        Spacer(Modifier.size(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

private val GroupBg = Color(0xFF1A1D20)

@Composable
private fun RoundBack(onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(GroupBg), contentAlignment = Alignment.Center) {
        IconBtn(R.drawable.ic_chevron_left, onClick)
    }
}

@Composable
private fun Group(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp)).background(GroupBg),
        content = content,
    )
}

@Composable
private fun GroupRow(@DrawableRes icon: Int, title: String, tint: Color = Color.White, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF7C838C)), contentAlignment = Alignment.Center) {
            Ic(icon, tint = Color.White, size = 18.dp)
        }
        Spacer(Modifier.width(14.dp))
        Text(title, style = T.title, color = tint, modifier = Modifier.weight(1f))
        Ic(R.drawable.ic_chevron_right, tint = AlterColors.Sub)
    }
}
