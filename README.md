# Kepret TV

Aplikasi IPTV Android **tanpa login**, ringan dan tidak lag dengan **RecyclerView**, UI ala KOKOTV: latar hitam kebiruan, logo emas **KEPRET TV**, tombol kuning kotak membulat (cari/profil/refresh/pengaturan/power), chip kategori horizontal (**ALL** kuning aktif), area player hitam besar, grid kartu gelap membulat (5 kolom di landscape), tanpa navigasi bawah.

[![Build & Release APK](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml/badge.svg)](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml)

## Unduh APK

Ambil APK terbaru di **[Releases](https://github.com/hozin-king/kepret-tv/releases/tag/v1.1.0)** — file `KepretTV-v1.1.0.apk`. Instal, buka, langsung nonton.

## Semua Playlist dari Logs, Otomatis

Semua playlist dari logs diunduh dan di-host di repo ini oleh workflow `update-playlists.yml` (berjalan otomatis setiap hari), lalu dimuat **otomatis** oleh aplikasi dari GitHub setiap dibuka — bukan katalog contoh, bukan input manual, tanpa login:

| Playlist | File di repo | Link langsung (raw) |
|---|---|---|
| TV LOKAL | `TV-LOKAL.m3u` | https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-LOKAL.m3u |
| TV SPORT | `TV-SPORT.m3u` | https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-SPORT.m3u |
| TV MOVIE | `TV-MOVIE.m3u` | https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-MOVIE.m3u |
| LIVE EVENT | `LIVE-EVENT.m3u` | https://raw.githubusercontent.com/hozin-king/kepret-tv/main/LIVE-EVENT.m3u |
| TV SPORT PREMIUM | `TV-SPORT-PREMIUM.m3u` | https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-SPORT-PREMIUM.m3u |

Cache lokal ditampilkan lebih dulu agar instan, lalu diperbarui dari GitHub di latar belakang. Tombol refresh kuning memuat ulang semuanya.

## Fitur

- **RecyclerView** — grid channel/film + chip kategori dengan view recycling; hanya kartu yang terlihat yang dibuat, jadi ringan dan tidak lag walau playlist ribuan item
- **Logo efisien** — thread pool terbatas, cache LRU terbatas memori, downsampling bitmap
- **Chip kategori** — ALL, TV LOKAL, TV SPORT, TV MOVIE, LIVE EVENT, TV SPORT PREMIUM, FAVORIT, RIWAYAT, lalu grup dari playlist
- **Area player** — pratinjau konten terpilih, tombol Tonton; fokus D-pad Android TV memperbarui pratinjau
- **Pencarian** channel/film dengan debounce
- **Favorit & riwayat** — tombol hati / tekan lama kartu
- **Tanpa login** — tidak ada akun, tidak ada Xtream Codes, tidak ada katalog contoh
- **Player** — HLS/MP4, play/pause, seek, PiP, putar layar, lanjut posisi, coba lagi saat gagal
- **Pengaturan** — muat ulang semua playlist, putar otomatis, sembunyikan konten dewasa, hapus riwayat/favorit
- **Android TV** — Leanback launcher, grid menyesuaikan lebar layar
- **Logo Kepret TV** dibuat ulang sebagai vector drawable (`ic_kepret_logo.xml`)

## Build Sendiri

JDK 17 + Gradle 8.7:

```bash
gradle assembleDebug
```

CI `.github/workflows/build.yml` membangun APK dan menerbitkannya ke Releases setiap push ke `main`. Workflow `.github/workflows/update-playlists.yml` mengunduh semua playlist dari logs dan meng-commit-nya ke repo setiap hari.

- Package `com.kepret.tv` · Min SDK 26 · Target SDK 34 · Versi 1.1.0
- Java + AndroidX RecyclerView 1.3.2
