package com.kepret.tv;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider;
import androidx.media3.exoplayer.drm.FrameworkMediaDrm;
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback;
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pembuat ExoPlayer: HLS/DASH, Widevine/ClearKey, header playlist diteruskan
 *  ke manifest, segment, dan lisensi. */
class KepretPlayer {
    static final String DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

    static ExoPlayer create(Context context, Item item) {
        Map<String, String> headers = new HashMap<>();
        String ua = item.userAgent == null || item.userAgent.trim().isEmpty()
                ? DEFAULT_UA : item.userAgent.trim();
        String ref = item.referrer == null ? "" : item.referrer.trim();
        String org = item.origin == null ? "" : item.origin.trim();
        String lowerUrl = item.url == null ? "" : item.url.toLowerCase(Locale.ROOT);
        if (ref.isEmpty() && (lowerUrl.contains("rctiplus") || lowerUrl.contains("r-plus"))) {
            ref = "https://www.rctiplus.com/";
        }
        if (item.extraHeaders != null) {
            for (String line : item.extraHeaders.split("\n")) {
                int colon = line.indexOf(':');
                if (colon > 0) headers.put(line.substring(0, colon).trim(),
                        line.substring(colon + 1).trim());
            }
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
                .setConnectTimeoutMs(8000)
                .setReadTimeoutMs(15000);

        DefaultMediaSourceFactory mediaSourceFactory = new DefaultMediaSourceFactory(context)
                .setDataSourceFactory(httpFactory);
        DrmSessionManagerProvider drmProvider = drmProvider(item, httpFactory);
        if (drmProvider != null) mediaSourceFactory.setDrmSessionManagerProvider(drmProvider);

        ExoPlayer player = new ExoPlayer.Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .build();
        player.setMediaItem(mediaItem(item));
        player.prepare();
        return player;
    }

    private static DrmSessionManagerProvider drmProvider(Item item,
            DefaultHttpDataSource.Factory httpFactory) {
        String key = item.licenseKey == null ? "" : item.licenseKey.trim();
        if (key.isEmpty()) return null;
        String type = item.licenseType == null ? "" : item.licenseType.trim().toLowerCase(Locale.ROOT);
        boolean clearKey = type.contains("clearkey") || (!key.startsWith("http")
                && (key.startsWith("{") || key.matches("(?i)[0-9a-f]{32}:[0-9a-f]{32}.*")));
        if (clearKey) {
            String response = clearKeyResponse(key);
            if (response == null) return null;
            final byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            return mediaItem -> new androidx.media3.exoplayer.drm.DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(true)
                    .build(new LocalMediaDrmCallback(bytes));
        }
        String licenseUrl = key;
        Map<String, String> licenseHeaders = new HashMap<>();
        int pipe = key.indexOf('|');
        if (pipe > 0) {
            licenseUrl = key.substring(0, pipe);
            for (String pair : key.substring(pipe + 1).split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) licenseHeaders.put(pair.substring(0, eq).trim(),
                        pair.substring(eq + 1).trim());
            }
        }
        final String finalLicenseUrl = licenseUrl;
        return mediaItem -> {
            HttpMediaDrmCallback callback = new HttpMediaDrmCallback(finalLicenseUrl, httpFactory);
            for (Map.Entry<String, String> e : licenseHeaders.entrySet()) {
                callback.setKeyRequestProperty(e.getKey(), e.getValue());
            }
            return new androidx.media3.exoplayer.drm.DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(true)
                    .build(callback);
        };
    }

    /** Ubah format Kodi ClearKey (hex kid:key, peta hex, atau JSON) menjadi
     *  respons lisensi ClearKey JSON yang dimengerti MediaDrm. */
    private static String clearKeyResponse(String key) {
        String k = key.trim();
        if (k.startsWith("{") && k.contains("\"keys\"")) return k;
        StringBuilder keys = new StringBuilder();
        Matcher hexPair = Pattern.compile("(?i)([0-9a-f]{32})\\s*[:\"]\\s*:\\s*\"?([0-9a-f]{32})")
                .matcher(k);
        while (hexPair.find()) {
            if (keys.length() > 0) keys.append(',');
            keys.append("{\"kty\":\"oct\",\"kid\":\"")
                    .append(b64Url(hexToBytes(hexPair.group(1))))
                    .append("\",\"k\":\"")
                    .append(b64Url(hexToBytes(hexPair.group(2))))
                    .append("\"}");
        }
        if (keys.length() == 0) return null;
        return "{\"keys\":[" + keys + "],\"type\":\"temporary\"}";
    }

    private static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static String b64Url(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static MediaItem mediaItem(Item item) {
        String url = item.url == null ? "" : item.url.trim();
        MediaItem.Builder builder = new MediaItem.Builder().setUri(Uri.parse(url));
        String manifest = item.manifestType == null ? "" : item.manifestType.trim().toLowerCase(Locale.ROOT);
        String lower = url.toLowerCase(Locale.ROOT);
        if (manifest.contains("mpd") || manifest.contains("dash") || lower.contains(".mpd")) {
            builder.setMimeType(MimeTypes.APPLICATION_MPD);
        } else if (manifest.contains("hls") || manifest.contains("m3u8") || lower.contains(".m3u8")) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        String key = item.licenseKey == null ? "" : item.licenseKey.trim();
        String type = item.licenseType == null ? "" : item.licenseType.trim().toLowerCase(Locale.ROOT);
        boolean clearKey = type.contains("clearkey") || (!key.startsWith("http") && !key.isEmpty());
        if (!key.isEmpty()) {
            UUID uuid = clearKey ? C.CLEARKEY_UUID : C.WIDEVINE_UUID;
            MediaItem.DrmConfiguration.Builder drm =
                    new MediaItem.DrmConfiguration.Builder(uuid).setMultiSession(true);
            if (!clearKey) {
                // Format Kodi: license_url|Header=Nilai&Header2=Nilai2
                String licenseUrl = key;
                int pipe = key.indexOf('|');
                if (pipe > 0) licenseUrl = key.substring(0, pipe);
                drm.setLicenseUri(licenseUrl);
            }
            builder.setDrmConfiguration(drm.build());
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
