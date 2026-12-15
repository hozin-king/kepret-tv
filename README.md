# Kepret TV

Aplikasi IPTV Android **tanpa login**, ringan dan tidak lag dengan **RecyclerView**, UI ala KOKOTV: latar hitam kebiruan, logo emas **KEPRET TV**, tombol kuning kotak membulat (cari/profil/refresh/pengaturan/power), chip kategori horizontal (**ALL** kuning aktif), area player hitam besar, grid kartu gelap membulat (5 kolom di landscape), tanpa navigasi bawah.

[![Build & Release APK](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml/badge.svg)](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml)

## Unduh APK

Ambil APK terbaru di **[Releases](https://github.com/hozin-king/kepret-tv/releases/tag/v1.1.2)** — file `KepretTV-v1.1.2.apk`. Instal, buka, langsung nonton.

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

- **UI player ala tangkapan layar KOKOTV** — video di tengah area player, label kuning kategori (mis. **LIVE EVENT**), kontrol bawah: kunci, suara, sebelumnya, **pause kuning besar**, berikutnya, layar penuh, **PiP**, **HQ**; grid 5 kolom, kartu aktif berbingkai kuning
- **Pengaturan Pemutar** — tombol **HQ** membuka pilihan **Resolusi**, **Audio**, **Subtitle**, dan **Rasio Aspek** (Sesuai/Isi Layar/Regangkan/16:9/4:3), di player inline maupun layar penuh
- **Video langsung di area player** — klik channel, siaran diputar di player atas (ExoPlayer), tombol **Sumber** untuk Pilihan Sumber Siaran
- **Pilihan Sumber Siaran** — klik channel yang punya beberapa sumber memunculkan dialog pilihan, mis. RCTI: **V+** / **R+**; sumber yang gagal otomatis mencoba sumber cadangan berikutnya
- **Pemutaran diperbaiki** — header stream playlist (`#EXTVLCOPT` referrer/user-agent/origin, format pipa) dibaca, ExoPlayer mendukung HLS + DASH + Widevine, jadi RCTI R+ dan RCTI V+ bisa diputar
- **Logo tidak terpotong** — logo kartu dan area player memakai `fitCenter`
- **RecyclerView** — grid channel/film + chip kategori dengan view recycling, ringan dan tidak lag
- **Chip kategori** — ALL, TV LOKAL, TV SPORT, TV MOVIE, LIVE EVENT, TV SPORT PREMIUM, FAVORIT, RIWAYAT, lalu grup dari playlist
- **Pencarian** channel/film dengan debounce, **favorit & riwayat**
- **Tanpa login** — tidak ada akun, tidak ada Xtream Codes, tidak ada katalog contoh
- **Player layar penuh** — label kuning, kunci, suara, seek, pause kuning besar, PiP, HQ, lanjut posisi, coba lagi saat gagal
- **Android TV** — Leanback launcher, grid menyesuaikan lebar layar

## Build Sendiri

JDK 17 + Gradle 8.7:

```bash
gradle assembleDebug
```

CI `.github/workflows/build.yml` membangun APK dan menerbitkannya ke Releases setiap push ke `main`. Workflow `.github/workflows/update-playlists.yml` mengunduh semua playlist dari logs dan meng-commit-nya ke repo setiap hari.

- Package `com.kepret.tv` · Min SDK 26 · Target SDK 34 · Versi 1.1.2
- Java + AndroidX RecyclerView 1.3.2 + Media3 ExoPlayer 1.4.1
