package com.kepret.tv;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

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

    public Item(String title, String group, String logo, String url, String type) {
        this.title = title == null || title.trim().isEmpty() ? "Tanpa Judul" : title.trim();
        this.group = group == null || group.trim().isEmpty() ? "Umum" : group.trim();
        this.logo = logo == null ? "" : logo.trim();
        this.url = url == null ? "" : url.trim();
        this.type = type == null ? LIVE : type;
    }

    public String encode() {
        return clean(title) + "\t" + clean(group) + "\t" + clean(logo) + "\t" + clean(url) + "\t" + clean(type);
    }

    public static Item decode(String line) {
        String[] p = line.split("\t", -1);
        if (p.length < 5) return null;
        return new Item(p[0], p[1], p[2], p[3], p[4]);
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace("\t", " ").replace("\n", " ").replace("\r", " ");
    }
}

/** Katalog contoh, parser M3U, dan pengunduh playlist. */
class Data {
    private static String poster(String seed) {
        return "https://picsum.photos/seed/" + seed + "/480/270";
    }

    static List<Item> sample() {
        List<Item> list = new ArrayList<>();
        String mux = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8";
        String sintel = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8";
        String tos = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8";
        String bbb = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4";
        String ed = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4";
        String subaru = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4";
        String tears = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4";
        String sintelMp4 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4";

        list.add(new Item("Kepret One HD", "Nasional", poster("kepret1"), mux, Item.LIVE));
        list.add(new Item("Kepret News 24", "Berita", poster("news24"), sintel, Item.LIVE));
        list.add(new Item("Kepret Sport", "Olahraga", poster("sport"), tos, Item.LIVE));
        list.add(new Item("Kepret Cinema", "Film", poster("cinema"), mux, Item.LIVE));
        list.add(new Item("Kepret Kids", "Anak", poster("kids"), bbb, Item.LIVE));
        list.add(new Item("Kepret Musik", "Musik", poster("music"), sintel, Item.LIVE));
        list.add(new Item("Kepret Alam", "Dokumenter", poster("alam"), tos, Item.LIVE));
        list.add(new Item("Kepret Daerah", "Nasional", poster("daerah"), mux, Item.LIVE));
        list.add(new Item("Kepret Dunia", "Berita", poster("dunia"), sintel, Item.LIVE));
        list.add(new Item("Kepret Bola", "Olahraga", poster("bola"), tos, Item.LIVE));
        list.add(new Item("Kepret Klasik", "Film", poster("klasik"), ed, Item.LIVE));
        list.add(new Item("Kepret Ceria", "Anak", poster("ceria"), mux, Item.LIVE));

        list.add(new Item("Big Buck Bunny", "Animasi", poster("bbb"), bbb, Item.MOVIE));
        list.add(new Item("Sintel", "Fantasi", poster("sintel"), sintelMp4, Item.MOVIE));
        list.add(new Item("Tears of Steel", "Sci-Fi", poster("tos"), tears, Item.MOVIE));
        list.add(new Item("Elephants Dream", "Animasi", poster("dream"), ed, Item.MOVIE));
        list.add(new Item("Petualangan Jalanan", "Aksi", poster("jalan"), subaru, Item.MOVIE));
        list.add(new Item("Langit Terakhir", "Drama", poster("langit"), sintel, Item.MOVIE));

        list.add(new Item("Senja di Kota S1 E1", "Drama", poster("senja"), tears, Item.SERIES));
        list.add(new Item("Senja di Kota S1 E2", "Drama", poster("senja2"), sintelMp4, Item.SERIES));
        list.add(new Item("Misi Kepret S1 E1", "Aksi", poster("misi"), subaru, Item.SERIES));
        list.add(new Item("Ruang Mimpi S1 E1", "Fantasi", poster("mimpi"), ed, Item.SERIES));
        list.add(new Item("Keluarga Ceria S1 E1", "Komedi", poster("keluarga"), bbb, Item.SERIES));
        list.add(new Item("Jejak Alam S1 E1", "Dokumenter", poster("jejak"), tos, Item.SERIES));
        return list;
    }

    static List<Item> parseM3u(String text) {
        List<Item> out = new ArrayList<>();
        if (text == null) return out;
        String title = "";
        String group = "Umum";
        String logo = "";
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("#EXTINF")) {
                group = attr(line, "group-title");
                if (group.isEmpty()) group = "Umum";
                logo = attr(line, "tvg-logo");
                int comma = line.lastIndexOf(',');
                title = comma >= 0 ? line.substring(comma + 1).trim() : "Channel";
            } else if (!line.isEmpty() && !line.startsWith("#")) {
                String g = group.toLowerCase();
                String u = line.toLowerCase();
                String type = Item.LIVE;
                if (g.contains("series") || g.contains("serial") || u.contains("/series/")) type = Item.SERIES;
                else if (g.contains("movie") || g.contains("film") || g.contains("vod") || u.contains("/movie/")) type = Item.MOVIE;
                out.add(new Item(title.isEmpty() ? "Channel" : title, group, logo, line, type));
                title = "";
                group = "Umum";
                logo = "";
                if (out.size() >= 5000) break;
            }
        }
        return out;
    }

    private static String attr(String line, String key) {
        String needle = key + "=\"";
        int start = line.indexOf(needle);
        if (start < 0) return "";
        start += needle.length();
        int end = line.indexOf('"', start);
        return end > start ? line.substring(start, end) : "";
    }

    static String fetch(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "KepretTV/1.0 (Android)");
        conn.setInstanceFollowRedirects(true);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > 8_000_000) break;
            }
        } finally {
            conn.disconnect();
        }
        return sb.toString();
    }

    static String xtreamPlaylistUrl(String server, String user, String pass) {
        String s = server.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://" + s;
        return s + "/get.php?username=" + user.trim() + "&password=" + pass.trim() + "&type=m3u_plus&output=m3u8";
    }
}
