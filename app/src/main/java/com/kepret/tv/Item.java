package com.kepret.tv;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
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
    /** Header stream dari playlist (#EXTVLCOPT), mis. RCTI R+ butuh referrer rctiplus. */
    public String referrer = "";
    public String userAgent = "";
    public String origin = "";
    /** URL lisensi Widevine dari #KODIPROP bila ada. */
    public String licenseKey = "";
    public String licenseType = "";
    public String manifestType = "";
    /** Header tambahan "Nama: nilai" dipisah newline. */
    public String extraHeaders = "";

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
                + clean(url) + "\t" + clean(type) + "\t" + clean(source) + "\t"
                + clean(referrer) + "\t" + clean(userAgent) + "\t" + clean(origin)
                + "\t" + clean(licenseKey) + "\t" + clean(licenseType)
                + "\t" + clean(manifestType) + "\t" + (extraHeaders == null ? "" : extraHeaders.replace("\t"," ").replace("\r"," ").replace("\n","\\n"));
    }

    public static Item decode(String line) {
        String[] p = line.split("\t", -1);
        if (p.length < 5) return null;
        Item item = new Item(p[0], p[1], p[2], p[3], p[4], p.length > 5 ? p[5] : "");
        if (p.length > 6) item.referrer = p[6];
        if (p.length > 7) item.userAgent = p[7];
        if (p.length > 8) item.origin = p[8];
        if (p.length > 9) item.licenseKey = p[9];
        if (p.length > 10) item.licenseType = p[10];
        if (p.length > 11) item.manifestType = p[11];
        if (p.length > 12) item.extraHeaders = p[12].replace("\\n", "\n");
        return item;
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
 * Header stream (#EXTVLCOPT http-referrer/http-user-agent/http-origin,
 * #KODIPROP license_key, dan format pipa URL|Referer=...) ikut dibaca
 * agar channel seperti RCTI R+ bisa diputar.
 */
class Data {
    private static final String RAW =
            "https://raw.githubusercontent.com/hozin-king/kepret-tv/main/";
    static final String URL_LOKAL = RAW + "TV-LOKAL.m3u";
    static final String URL_SPORT = RAW + "TV-SPORT.m3u";
    static final String URL_MOVIE = RAW + "TV-MOVIE.m3u";
    static final String URL_EVENT = RAW + "LIVE-EVENT.m3u";
    static final String URL_PREMIUM = RAW + "TV-SPORT-PREMIUM.m3u";

    static String fetch(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "KepretTV/1.1.1");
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

    static List<Item> parseM3u(String text, String forcedType, String source) {
        List<Item> out = new ArrayList<>();
        if (text == null) return out;
        String title = null, group = "Umum", logo = "";
        String referrer = "", userAgent = "", origin = "", licenseKey = "";
        String licenseType = "", manifestType = "", extraHeaders = "";
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            // Beberapa playlist menempel dua direktif dalam satu baris.
            line = line.replace(" #KODIPROP:", "\n#KODIPROP:")
                    .replace(" #EXTVLCOPT:", "\n#EXTVLCOPT:");
            for (String part : line.split("\n")) {
            line = part.trim();
            if (line.startsWith("#EXTINF")) {
                group = attr(line, "group-title");
                if (group.isEmpty()) group = "Umum";
                logo = attr(line, "tvg-logo");
                // Jangan reset props di sini: sebagian playlist menaruh
                // #KODIPROP/#EXTVLCOPT sebelum #EXTINF untuk channel ini.
                // Props sesudah EXTINF tetap boleh menimpa/menambahnya,
                // lalu semuanya dibersihkan setelah URL channel terbaca.
                int quote = line.lastIndexOf('"');
                int comma = line.indexOf(',', Math.max(quote, 0));
                if (comma < 0) comma = line.lastIndexOf(',');
                title = comma >= 0 ? line.substring(comma + 1).trim() : "Tanpa Judul";
            } else if (line.startsWith("#EXTVLCOPT:")) {
                String opt = line.substring("#EXTVLCOPT:".length());
                int eq = opt.indexOf('=');
                if (eq > 0) {
                    String key = opt.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                    String value = opt.substring(eq + 1).trim();
                    value = unquote(value);
                    if (key.equals("http-referrer") || key.equals("http-referer")) referrer = value;
                    else if (key.equals("http-user-agent")) userAgent = value;
                    else if (key.equals("http-origin")) origin = value;
                    else if (key.equals("http-header")) {
                        int colon = value.indexOf(':');
                        if (colon > 0) {
                            String hn = value.substring(0, colon).trim();
                            String hv = value.substring(colon + 1).trim();
                            if (hn.equalsIgnoreCase("referer") || hn.equalsIgnoreCase("referrer")) referrer = hv;
                            else if (hn.equalsIgnoreCase("origin")) origin = hv;
                            else if (hn.equalsIgnoreCase("user-agent")) userAgent = hv;
                            else extraHeaders = addHeader(extraHeaders, hn, hv);
                        }
                    }
                }
            } else if (line.startsWith("#KODIPROP:")) {
                String prop = line.substring("#KODIPROP:".length());
                int eq = prop.indexOf('=');
                if (eq > 0) {
                    String key = prop.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                    String value = unquote(prop.substring(eq + 1).trim());
                    if (key.endsWith("license_key")) licenseKey = value;
                    else if (key.endsWith("license_type")) licenseType = value;
                    else if (key.endsWith("manifest_type") || key.equals("mimetype")) manifestType = value;
                    else if (key.endsWith("stream_headers")) {
                        for (String pair : value.split("&")) {
                            int e2 = pair.indexOf('=');
                            if (e2 <= 0) continue;
                            String hn = pair.substring(0, e2).trim();
                            String hv = decode(pair.substring(e2 + 1).trim());
                            if (hn.equalsIgnoreCase("referer") || hn.equalsIgnoreCase("referrer")) referrer = hv;
                            else if (hn.equalsIgnoreCase("origin")) origin = hv;
                            else if (hn.equalsIgnoreCase("user-agent")) userAgent = hv;
                            else if (!hn.isEmpty() && !hv.isEmpty()) extraHeaders = addHeader(extraHeaders, hn, hv);
                        }
                    }
                }
            } else if (!line.startsWith("#") && title != null) {
                String url = line;
                // Format pipa: https://.../index.m3u8|Referer=...&User-Agent=...
                int pipe = url.indexOf('|');
                if (pipe > 0) {
                    String headers = url.substring(pipe + 1);
                    url = url.substring(0, pipe);
                    for (String pair : headers.split("&")) {
                        int eq = pair.indexOf('=');
                        if (eq <= 0) continue;
                        String key = pair.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                        String value = decode(pair.substring(eq + 1).trim());
                        if (key.equals("referer") || key.equals("referrer")) referrer = value;
                        else if (key.equals("user-agent")) userAgent = value;
                        else if (key.equals("origin")) origin = value;
                        else extraHeaders = addHeader(extraHeaders, pair.substring(0, eq).trim(), value);
                    }
                }
                String type = detectType(title, group);
                if (forcedType != null && !Item.SERIES.equals(type)) type = forcedType;
                Item item = new Item(title, group, logo, url, type, source);
                item.referrer = referrer;
                item.userAgent = userAgent;
                item.origin = origin;
                item.licenseKey = licenseKey;
                item.licenseType = licenseType;
                item.manifestType = manifestType;
                item.extraHeaders = extraHeaders;
                out.add(item);
                title = null;
                group = "Umum";
                logo = "";
                referrer = "";
                userAgent = "";
                origin = "";
                licenseKey = "";
                licenseType = "";
                manifestType = "";
                extraHeaders = "";
                if (out.size() >= 8000) break;
            }
            }
        }
        return out;
    }

    private static String unquote(String value) {
        String v = value == null ? "" : value.trim();
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) return v.substring(1, v.length() - 1).trim();
        return v;
    }

    private static String addHeader(String existing, String name, String value) {
        if (name == null || name.trim().isEmpty() || value == null || value.trim().isEmpty()) return existing;
        String line = name.trim() + ": " + value.trim();
        if (existing == null || existing.isEmpty()) return line;
        for (String old : existing.split("\n")) if (old.equals(line)) return existing;
        return existing + "\n" + line;
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return value;
        }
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
        if (g.contains("series") || g.contains("serial")
                || t.matches(".*s[0-9]{1,2}e[0-9]{1,3}.*")) {
            return Item.SERIES;
        }
        if (g.contains("movie") || g.contains("film") || g.contains("bioskop")) {
            return Item.MOVIE;
        }
        return Item.LIVE;
    }
}
