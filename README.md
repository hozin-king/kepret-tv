# Kepret TV

Aplikasi IPTV Android **tanpa login** dengan UI ala KOKOTV (navy gelap, aksen merah): **Beranda, Live TV, Film, Series, Favorit, Lainnya**.

[![Build & Release APK](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml/badge.svg)](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml)

## Unduh APK

Ambil APK terbaru di **[Releases](https://github.com/hozin-king/kepret-tv/releases)** — file `KepretTV-v1.0.0.apk`. Instal, buka, langsung nonton (playlist TV SPORT termuat otomatis, tanpa login).

## Playlist Ter-host di Repo Ini

| Playlist | Link langsung (raw) |
|---|---|
| TV SPORT | https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-SPORT.m3u |
| TV MOVIE | https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-MOVIE.m3u |

Di aplikasi: menu **Lainnya** → tombol *Muat Playlist TV SPORT* / *Muat Playlist TV MOVIE*, atau isi URL M3U sendiri.

## Fitur

- **Beranda** — hero banner, tile Live TV/Film/Series, Lanjut Menonton, Live TV Pilihan, Film Populer, Series Trending
- **Live TV** — kategori, badge LIVE, grid channel
- **Film & Series** — grid poster + kategori
- **Pencarian** channel, film, series
- **Favorit** — tombol hati / tekan lama kartu
- **Playlist M3U** dari URL, parser `group-title` + `tvg-logo`, deteksi Live/Film/Series otomatis
- **Tanpa login** — tidak ada akun, tidak ada Xtream Codes
- **Player** — HLS/MP4, play/pause, seek, PiP, putar layar, lanjut posisi, coba lagi saat gagal
- **Pengaturan** — putar otomatis, sembunyikan kategori dewasa, katalog contoh, hapus riwayat
- **Android TV** — Leanback launcher, grid menyesuaikan layar

## Build Sendiri

JDK 17 + Gradle 8.7:

```bash
gradle assembleDebug
```

CI `.github/workflows/build.yml` membangun APK dan menerbitkannya ke Releases setiap push ke `main`.

- Package `com.kepret.tv` · Min SDK 26 · Target SDK 34 · Versi 1.0.0
- Java murni tanpa dependensi eksternal
