<div align="center">

<img src="docs/banner.png" alt="Mivio" width="100%">

**Pemutar musik Android untuk YouTube Music**, dibuat dengan Kotlin, Jetpack Compose, dan Media3.

<img alt="Android 10-17" src="https://img.shields.io/badge/Android-10--17-3DDC84?style=for-the-badge&logo=android&logoColor=white">
<img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
<img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack_Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white">
<a href="LICENSE"><img alt="Lisensi GPL-3.0" src="https://img.shields.io/badge/Lisensi-GPL--3.0-12B5CB?style=for-the-badge"></a>

<a href="../../releases/latest"><img alt="Unduh APK" src="https://img.shields.io/badge/Unduh_APK-rilis_terbaru-12B5CB?style=for-the-badge&logo=github&logoColor=white"></a>

</div>

## Tampilan

<p align="center">
<img src="docs/splash.png" width="30%" alt="Layar pembuka">&nbsp;
<img src="docs/masuk.png" width="30%" alt="Layar masuk">
</p>
<p align="center"><img src="docs/mode-game.png" width="55%" alt="Panel mode game"><br><sub>Mode game: panel musik melayang dan notifikasi lagu berikutnya</sub></p>

## Fitur

| | Fitur | Isi |
|:-:|---|---|
| <img src="docs/ikon-sparkle.svg" width="28" alt=""> | **Untuk Kamu + melvo** | Rekomendasi sesuai selera, Daily Mix, rak per genre. melvo, AI mini di HP, belajar dari lagu yang kamu dengar dan lewati. |
| <img src="docs/ikon-search.svg" width="28" alt=""> | **Pencarian** | Tanpa batas, lewat lirik, atau dari tautan YouTube. SoundCloud (tidak resmi): lagu penuh, artis, dan playlist. |
| <img src="docs/ikon-play.svg" width="28" alt=""> | **Now Playing** | Klasik, Layar penuh, Vinyl, Kaca, Poster, dan Imersif. Label E (eksplisit) dan SC (SoundCloud). |
| <img src="docs/ikon-lyrics.svg" width="28" alt=""> | **Lirik** | Sinkron, terjemahan, geser waktu, dan loop A-B. |
| <img src="docs/ikon-equalizer.svg" width="28" alt=""> | **Efek suara** | 3D, 8D, reverb, slowed, sped up, nada terpisah dari kecepatan, equalizer 5 pita, bass booster, profil per perangkat. |
| <img src="docs/ikon-download.svg" width="28" alt=""> | **Offline** | Unduhan, unduh otomatis lagu disukai (Wi-Fi), musik dari perangkat, cadangan pustaka. |
| <img src="docs/ikon-queue.svg" width="28" alt=""> | **Playlist** | Impor dari Spotify, Apple Music, SoundCloud, YouTube Music, atau daftar judul / CSV. |
| <img src="docs/ikon-playlist_poster.svg" width="28" alt=""> | **Editor poster** | Buat poster playlist, atur teks, simpan ke Galeri atau jadikan live wallpaper. |
| <img src="docs/ikon-music_note.svg" width="28" alt=""> | **Mini game** | Tebak musik, puzzle cover, tebak artis, dan tebak cover (aktifkan di Select feature). |

Ada juga mode game, streak harian, rekap musikmu, mode offline, serta log dan galat di Pengaturan.

## Kredit

<img src="docs/logo.png" width="56" alt="Logo Mivio" align="left">

Dibuat oleh **eliojioDev**.<br>API: **InnerTubeX** (YouTube Music) dan **NewPipeExtractor** (SoundCloud, tidak resmi).
<br clear="left">

## Build

Workflow `.github/workflows/build.yml` membangun **satu APK rilis** dan menerbitkannya ke halaman **Releases**
(tag `v<versionName>`). Versi saat ini: 4.13.1.

Build lokal: `./gradlew assembleRelease` (JDK 21, Android SDK 37).

Dukungan: Android 10 sampai 17 (API 29-37), ARM 64-bit (`arm64-v8a`) dan ARM 32-bit (`armeabi-v7a`) dalam satu APK.

## Struktur

```
app/src/main/java/com/alterlist/app/
  data/      YtMusic, ScNewPipe (SoundCloud), Library, Account, Lyrics, Translator, Recommender, LocalMusic, ...
  system/    NetworkMonitor, AudioOutputMonitor, PermissionHelper, GameOverlayService (mode game)
  importer/  PlaylistImporter (impor playlist dari Spotify, Apple Music, SoundCloud, YouTube Music, teks/CSV)
  fx/        ReverbEngine, SpatialAudioProcessor (3D/8D), EqualizerFx, AudioFx
  playback/  PlaybackService, PlayerConnection, QueueStore, FadeController
  download/  Downloader, DownloadService, Mp4Tagger (M4A), Id3Tagger (MP3)
  ui/        layar Compose
```

Lisensi: GPL-3.0. Font: Figtree (SIL OFL 1.1).
