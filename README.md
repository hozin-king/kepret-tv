# Kepret TV

Aplikasi IPTV Android lengkap dengan UI modern: **Beranda, Live TV, Film, Series, Favorit, dan Akun/Playlist**.

[![Build & Release APK](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml/badge.svg)](https://github.com/hozin-king/kepret-tv/actions/workflows/build.yml)

## Unduh APK

Ambil APK terbaru di halaman **[Releases](https://github.com/hozin-king/kepret-tv/releases)** — file `KepretTV-v1.0.0.apk`.

## Fitur

- **Beranda** — hero banner, statistik katalog, Lanjut Menonton (riwayat), Live TV Pilihan, Film Populer, Series Trending
- **Live TV** — kategori (Nasional, Berita, Olahraga, Film, Anak, Musik, Dokumenter, dll), badge LIVE, grid channel
- **Film & Series** — grid poster, kategori, pencarian
- **Pencarian** — cari channel, film, dan series sekaligus
- **Favorit** — tombol \u2764 atau tekan lama kartu; tersimpan permanen
- **Playlist M3U** — muat playlist dari URL (parser `group-title`, `tvg-logo`, deteksi Live/Film/Series otomatis)
- **Xtream Codes** — masuk dengan server + username + password, playlist dimuat otomatis
- **Player** — HLS/MP4, play/pause, seek bar, waktu, buffering, favorit, Picture-in-Picture (PiP), putar layar, lanjut posisi VOD, coba lagi saat stream gagal
- **Pengaturan** — putar otomatis, sembunyikan kategori dewasa, katalog contoh, hapus riwayat
- **Android TV** — mendukung Leanback launcher, layout grid menyesuaikan lebar layar
- Katalog contoh bawaan agar aplikasi langsung bisa dicoba tanpa playlist

## Cara Pakai

1. Unduh dan instal APK dari Releases.
2. Buka **Kepret TV**, jelajahi katalog contoh di Beranda.
3. Untuk kontenmu sendiri: buka menu **Akun**, lalu:
   - **M3U**: isi nama + URL playlist, tekan *Muat Playlist M3U*, atau
   - **Xtream Codes**: isi server, username, password, tekan *Masuk & Muat*.
4. Tekan kartu untuk menonton; tekan \u2764 / tekan lama untuk favorit.

> Kepret TV adalah pemutar IPTV. Aplikasi ini tidak menyediakan konten berhak cipta — gunakan hanya playlist/sumber yang legal dan kamu miliki haknya.

## Build Sendiri

Butuh JDK 17 dan Gradle 8.7 (atau Android Studio):

```bash
gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

CI di `.github/workflows/build.yml` membangun APK dan menerbitkannya ke GitHub Releases setiap push ke `main`.

## Struktur

```
app/src/main/java/com/kepret/tv/
  MainActivity.java    # UI: beranda, live, film, series, favorit, akun, pencarian
  PlayerActivity.java  # pemutar video + PiP
  Item.java            # model, katalog contoh, parser M3U, Xtream Codes
```

- Package: `com.kepret.tv` · Min SDK 26 · Target SDK 34 · Versi 1.0.0
- Java murni tanpa dependensi eksternal (ringan, build cepat)
