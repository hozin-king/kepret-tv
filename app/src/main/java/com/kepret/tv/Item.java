package com.kepret.tv;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Satu konten Kepret TV: channel live, film, atau series. */
public class Item {
    public static final String LIVE = "live";
    public static final String MOVIE = "movie";
    public static final String SERIES = "series";

    public String title;
    public String group;
    public String logo;
    public String url;
    public String type;
    /** Playlist asal: TV LOKAL, TV SPORT, TV MOVIE, LIVE EVENT, TV SPORT PREMIUM. */
    public String source;

    public Item(String title, String group, String logo, String url, String type) {
        this(title, group, logo, url, type, "");
    }

    public Item(String title, String group, String logo, String url, String type, String source) {
        this.title = title == null || title.trim().isEmpty() ? "Tanpa Judul" : title.trim();
        this.group = group == null || group.trim().isEmpty() ? "Umum" : group.trim();
        this.logo = logo == null ? "" : logo.trim();
        this.url = url == null ? "" : url.trim();
        this.type = type == null ? LIVE : type;
        this.source = source == null ? "" : source.trim();
    }

    public String encode() {
        return clean(title) + "\t" + clean(group) + "\t" + clean(logo) + "\t"
                + clean(url) + "\t" + clean(type) + "\t" + clean(source);
    }

    public static Item decode(String line) {
        String[] p = line.split("\t", -1);
        if (p.length < 5) return null;
        return new Item(p[0], p[1], p[2], p[3], p[4], p.length > 5 ? p[5] : "");
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace("\t", " ").replace("\n", " ").replace("\r", " ");
    }
}

/**
 * Parser dan pengunduh playlist M3U Kepret TV.
 * Semua playlist dari logs diunduh dan di-host di repo ini oleh workflow
 * update-playlists.yml, lalu dimuat otomatis dari GitHub:
 * TV LOKAL, TV SPORT, TV MOVIE, LIVE EVENT, TV SPORT PREMIUM.
 * Bukan katalog contoh dan bukan input manual.
 */
class Data {
    private static final String RAW =
            "https://raw.githubusercontent.com/hozin-king/kepret-tv/main/";
    static final String URL_LOKAL = RAW + "TV-LOKAL.m3u";
    static final String URL_SPORT = RAW + "TV-SPORT.m3u";
    static final String URL_MOVIE = RAW + "TV-MOVIE.m3u";
    static final String URL_EVENT = RAW + "LIVE-EVENT.m3u";
    static final String URL_PREMIUM = RAW + "TV-SPORT-PREMIUM.m3u";

    /** Unduh teks playlist. Dipanggil dari thread latar. */
    static String fetch(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "KepretTV/1.1.0");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        } finally {
            conn.disconnect();
        }
        return sb.toString();
    }

    /**
     * Parse M3U. forcedType memaksa tipe semua item (MOVIE untuk TV MOVIE,
     * LIVE untuk lainnya); series di TV MOVIE tetap SERIES.
     */
    static List<Item> parseM3u(String text, String forcedType, String source) {
        List<Item> out = new ArrayList<>();
        if (text == null) return out;
        String title = null, group = "Umum", logo = "";
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF")) {
                group = attr(line, "group-title");
                if (group.isEmpty()) group = "Umum";
                logo = attr(line, "tvg-logo");
                int quote = line.lastIndexOf('"');
                int comma = line.indexOf(',', Math.max(quote, 0));
                if (comma < 0) comma = line.lastIndexOf(',');
                title = comma >= 0 ? line.substring(comma + 1).trim() : "Tanpa Judul";
            } else if (!line.startsWith("#") && title != null) {
                String type = detectType(title, group);
                if (forcedType != null && !Item.SERIES.equals(type)) type = forcedType;
                out.add(new Item(title, group, logo, line, type, source));
                title = null;
                logo = "";
                if (out.size() >= 8000) break;
            }
        }
        return out;
    }

    private static String attr(String line, String name) {
        String key = name + "=\"";
        int start = line.indexOf(key);
        if (start < 0) return "";
        start += key.length();
        int end = line.indexOf('"', start);
        return end > start ? line.substring(start, end).trim() : "";
    }

    private static String detectType(String title, String group) {
        String g = group.toLowerCase(Locale.ROOT);
        String t = title.toLowerCase(Locale.ROOT);
        if (g.contains("series") || g.contains("serial") || t.matches(".*s\\d{1,2}e\\d{1,3}.*")) {
            return Item.SERIES;
        }
        if (g.contains("movie") || g.contains("film") || g.contains("bioskop")) {
            return Item.MOVIE;
        }
        return Item.LIVE;
    }
}
