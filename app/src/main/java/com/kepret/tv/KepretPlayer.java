package com.kepret.tv;

import android.content.Context;
import android.net.Uri;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pembuat ExoPlayer bersama untuk area player dan layar penuh.
 * Mendukung HLS, DASH, Widevine, dan header stream dari playlist
 * (referrer/user-agent/origin) seperti yang dibutuhkan RCTI R+.
 */
class KepretPlayer {
    static final String DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

    static ExoPlayer create(Context context, Item item) {
        return create(context, item.url, item.referrer, item.userAgent,
                item.origin, item.licenseKey);
    }

    static ExoPlayer create(Context context, String url, String referrer,
                            String userAgent, String origin, String licenseKey) {
        Map<String, String> headers = new HashMap<>();
        String ua = userAgent == null || userAgent.trim().isEmpty()
                ? DEFAULT_UA : userAgent.trim();
        String ref = referrer == null ? "" : referrer.trim();
        String org = origin == null ? "" : origin.trim();
        // Cadangan khusus RCTI+ bila header playlist hilang.
        String lowerUrl = url == null ? "" : url.toLowerCase(Locale.ROOT);
        if (ref.isEmpty() && (lowerUrl.contains("rctiplus") || lowerUrl.contains("r-plus"))) {
            ref = "https://www.rctiplus.com/";
        }
        if (!ref.isEmpty()) {
            headers.put("Referer", ref);
            if (org.isEmpty()) org = originOf(ref);
        }
        if (!org.isEmpty()) headers.put("Origin", org);

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setDefaultRequestProperties(headers)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(30000);
        // Lisensi Widevine harus memakai UA/header yang sama dengan manifest,
        // kalau tidak proxy lisensi (mis. Vision+) menolak permintaan lisensi.
        DefaultDrmSessionManagerProvider drmProvider = new DefaultDrmSessionManagerProvider();
        drmProvider.setDrmHttpDataSourceFactory(httpFactory);
        DefaultMediaSourceFactory mediaSourceFactory = new DefaultMediaSourceFactory(context)
                .setDataSourceFactory(httpFactory)
                .setDrmSessionManagerProvider(drmProvider);
        ExoPlayer player = new ExoPlayer.Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .build();
        player.setMediaItem(mediaItem(url, licenseKey));
        // WAJIB: tanpa prepare() player tetap IDLE, play() tidak memutar apa pun
        // (area player hitam / spinner selamanya). Ini bug utama v1.1.3.
        player.prepare();
        return player;
    }

    private static MediaItem mediaItem(String url, String licenseKey) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(Uri.parse(url));
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains(".mpd")) builder.setMimeType(MimeTypes.APPLICATION_MPD);
        else if (lower.contains(".m3u8")) builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        if (licenseKey != null && licenseKey.trim().startsWith("http")) {
            builder.setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                    .setLicenseUri(licenseKey.trim())
                    .setMultiSession(true)
                    .build());
        }
        return builder.build();
    }

    private static String originOf(String url) {
        try {
            Uri uri = Uri.parse(url);
            if (uri.getScheme() == null || uri.getHost() == null) return "";
            return uri.getScheme() + "://" + uri.getHost();
        } catch (Exception e) {
            return "";
        }
    }
}
