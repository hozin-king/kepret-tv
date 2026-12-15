package com.kepret.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kepret TV - aplikasi IPTV Android.
 * Beranda, Live TV, Film, Series, Favorit, Lainnya/Playlist (M3U & Xtream Codes),
 * pencarian, kategori, riwayat tontonan, dan pengaturan.
 */
public class MainActivity extends Activity {
    static final int BG = Color.parseColor("#070B24");
    static final int SURFACE = Color.parseColor("#121A3D");
    static final int SURFACE2 = Color.parseColor("#222233");
    static final int ACCENT = Color.parseColor("#FF2E4D");
    static final int PURPLE = Color.parseColor("#1D4ED8");
    static final int TEXT = Color.WHITE;
    static final int MUTED = Color.parseColor("#A7A7B8");

    private SharedPreferences prefs;
    private List<Item> items = new ArrayList<>();
    private Set<String> favorites = new HashSet<>();
    private String tab = "home";
    private String category = "Semua";
    private String query = "";
    private LinearLayout content;
    private EditText searchBox;
    private final Map<String, TextView> navViews = new HashMap<>();
    private final Map<String, Bitmap> imageCache = new HashMap<>();
    private final ExecutorService imagePool = Executors.newFixedThreadPool(4);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("kepret_tv", MODE_PRIVATE);
        loadItems();
        favorites = new HashSet<>(prefs.getStringSet("favorites", new HashSet<>()));
        setContentView(buildRoot()); if (!prefs.getBoolean("sport_tried", false) && prefs.getString("playlist_items", "").isEmpty()) { prefs.edit().putBoolean("sport_tried", true).apply(); loadPlaylist("https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-SPORT.m3u", "TV SPORT", "M3U"); }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null) render();
    }

    private void loadItems() {
        items = new ArrayList<>();
        String saved = prefs.getString("playlist_items", "");
        if (saved != null && !saved.isEmpty()) {
            for (String line : saved.split("\n")) {
                Item item = Item.decode(line);
                if (item != null) items.add(item);
            }
        }
        if (items.isEmpty()) items = Data.sample();
    }

    private View buildRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(12), dp(12), dp(8));
        TextView logo = text("\u25B6 KEPRET TV", 23, ACCENT, true);
        logo.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(logo);
        TextView searchBtn = text("\uD83D\uDD0D", 20, TEXT, false);
        searchBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        searchBtn.setOnClickListener(v -> {
            searchBox.setVisibility(searchBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            if (searchBox.getVisibility() == View.VISIBLE) searchBox.requestFocus();
            else { searchBox.setText(""); query = ""; render(); }
        });
        top.addView(searchBtn);
        root.addView(top);

        searchBox = input("Cari channel, film, series...", false);
        searchBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(dp(16), dp(2), dp(16), dp(8));
        searchBox.setLayoutParams(sp);
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { query = s.toString().trim().toLowerCase(); render(); }
        });
        root.addView(searchBox);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.parseColor("#12121E"));
        nav.setPadding(dp(4), dp(6), dp(4), dp(8));
        addNav(nav, "home", "\uD83C\uDFE0\nBeranda");
        addNav(nav, "live", "\uD83D\uDCFA\nLive TV");
        addNav(nav, "movie", "\uD83C\uDFAC\nFilm");
        addNav(nav, "series", "\uD83D\uDCFD\nSeries");
        addNav(nav, "fav", "\u2764\nFavorit");
        addNav(nav, "account", "\uD83D\uDC64\nLainnya");
        root.addView(nav);
        return root;
    }

    private void addNav(LinearLayout nav, String id, String label) {
        TextView tv = text(label, 12, MUTED, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(2), dp(6), dp(2), dp(6));
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        tv.setOnClickListener(v -> { tab = id; category = "Semua"; render(); });
        navViews.put(id, tv);
        nav.addView(tv);
    }

    private void render() {
        for (Map.Entry<String, TextView> e : navViews.entrySet()) {
            boolean active = e.getKey().equals(tab);
            e.getValue().setTextColor(active ? ACCENT : MUTED);
            e.getValue().setBackground(active ? rounded(SURFACE2, 12) : null);
        }
        content.removeAllViews();
        if (!query.isEmpty() && !tab.equals("account")) { renderSearch(); return; }
        switch (tab) {
            case "live": renderCatalog("Live TV", Item.LIVE); break;
            case "movie": renderCatalog("Film", Item.MOVIE); break;
            case "series": renderCatalog("Series", Item.SERIES); break;
            case "fav": renderFavorites(); break;
            case "account": renderAccount(); break;
            default: renderHome(); break;
        }
    }

    private void renderHome() {
        Item featured = items.isEmpty() ? null : items.get(0);
        if (featured != null) content.addView(hero(featured));
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(0, dp(14), 0, dp(4));
        stats.addView(statBox(countType(Item.LIVE) + "", "Live TV", "live"));
        stats.addView(statBox(countType(Item.MOVIE) + "", "Film", "movie"));
        stats.addView(statBox(countType(Item.SERIES) + "", "Series", "series"));
        content.addView(stats);
        List<Item> history = historyItems();
        if (!history.isEmpty()) section("Lanjut Menonton", history, "home");
        section("Live TV Pilihan", filterType(Item.LIVE), "live");
        section("Film Populer", filterType(Item.MOVIE), "movie");
        section("Series Trending", filterType(Item.SERIES), "series");
        TextView note = text("Tekan lama kartu untuk favorit. Tambahkan playlist M3U / Xtream Codes milikmu di menu Lainnya.", 12, MUTED, false);
        note.setPadding(0, dp(16), 0, 0);
        content.addView(note);
    }

    private View hero(Item item) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(gradient(PURPLE, ACCENT));
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setAlpha(0.55f);
        loadImage(img, item.logo);
        frame.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(18), dp(18), dp(18));
        box.setGravity(Gravity.BOTTOM);
        box.addView(text("Selamat datang di Kepret TV", 24, TEXT, true));
        TextView sub = text(item.title + " \u00B7 " + item.group + " \u00B7 Streaming langsung dari playlist kamu", 13, Color.parseColor("#EDEDF5"), false);
        sub.setPadding(0, dp(4), 0, dp(12));
        box.addView(sub);
        Button play = button("\u25B6  Tonton Sekarang");
        play.setOnClickListener(v -> play(item));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(190), ViewGroup.LayoutParams.WRAP_CONTENT);
        play.setLayoutParams(bp);
        box.addView(play);
        frame.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));
        frame.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));
        return frame;
    }

    private View statBox(String value, String label, String targetTab) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(rounded(SURFACE, 14));
        box.setPadding(dp(8), dp(12), dp(8), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(dp(4), 0, dp(4), 0);
        box.setLayoutParams(lp);
        box.addView(text(value, 20, ACCENT, true));
        box.addView(text(label, 12, MUTED, false));
        box.setOnClickListener(v -> { tab = targetTab; category = "Semua"; render(); });
        return box;
    }

    private void section(String title, List<Item> list, String targetTab) {
        if (list.isEmpty()) return;
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(18), 0, dp(8));
        TextView t = text(title, 18, TEXT, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        header.addView(t);
        TextView more = text("Lihat semua \u203A", 13, ACCENT, true);
        more.setOnClickListener(v -> { tab = targetTab; category = "Semua"; render(); });
        header.addView(more);
        content.addView(header);
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int max = Math.min(list.size(), 15);
        for (int i = 0; i < max; i++) {
            View card = card(list.get(i), 150);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(10), 0);
            card.setLayoutParams(lp);
            row.addView(card);
        }
        hsv.addView(row);
        content.addView(hsv);
    }

    private void renderCatalog(String title, String type) {
        List<Item> all = filterType(type);
        content.addView(text(title, 24, TEXT, true));
        TextView count = text(all.size() + " konten \u00B7 " + prefs.getString("playlist_name", "Katalog Contoh"), 13, MUTED, false);
        count.setPadding(0, dp(2), 0, dp(10));
        content.addView(count);
        Set<String> cats = new LinkedHashSet<>();
        cats.add("Semua");
        for (Item item : all) cats.add(item.group);
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String cat : cats) row.addView(chip(cat));
        hsv.addView(row);
        content.addView(hsv);
        List<Item> shown = new ArrayList<>();
        for (Item item : all) if (category.equals("Semua") || item.group.equals(category)) shown.add(item);
        if (shown.isEmpty()) empty("Belum ada konten di kategori ini.\nTambahkan playlist di menu Lainnya.");
        else grid(shown);
    }

    private View chip(String label) {
        boolean active = label.equals(category);
        TextView tv = text(label, 13, active ? TEXT : MUTED, true);
        tv.setBackground(rounded(active ? ACCENT : SURFACE, 20));
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(8), dp(12));
        tv.setLayoutParams(lp);
        tv.setOnClickListener(v -> { category = label; render(); });
        return tv;
    }

    private void renderFavorites() {
        content.addView(text("Favorit Saya", 24, TEXT, true));
        List<Item> favs = new ArrayList<>();
        for (Item item : visibleItems()) if (favorites.contains(item.url)) favs.add(item);
        TextView count = text(favs.size() + " konten favorit", 13, MUTED, false);
        count.setPadding(0, dp(2), 0, dp(10));
        content.addView(count);
        if (favs.isEmpty()) empty("Belum ada favorit.\nTekan \u2764 atau tekan lama kartu untuk menambahkan.");
        else grid(favs);
    }

    private void renderSearch() {
        content.addView(text("Hasil Pencarian", 24, TEXT, true));
        List<Item> results = new ArrayList<>();
        for (Item item : visibleItems()) {
            if (item.title.toLowerCase().contains(query) || item.group.toLowerCase().contains(query)) results.add(item);
        }
        TextView count = text(results.size() + " hasil untuk \"" + query + "\"", 13, MUTED, false);
        count.setPadding(0, dp(2), 0, dp(10));
        content.addView(count);
        if (results.isEmpty()) empty("Tidak ditemukan. Coba kata kunci lain.");
        else grid(results);
    }

    private void grid(List<Item> list) {
        int screenDp = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
        int cols = screenDp >= 900 ? 5 : screenDp >= 600 ? 4 : 3;
        int cardWidth = (screenDp - 32 - (cols - 1) * 10) / cols;
        int max = Math.min(list.size(), 300);
        for (int i = 0; i < max; i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, dp(10));
            for (int j = 0; j < cols; j++) {
                if (i + j < max) {
                    View card = card(list.get(i + j), cardWidth);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                    if (j > 0) lp.setMargins(dp(10), 0, 0, 0);
                    card.setLayoutParams(lp);
                    row.addView(card);
                } else {
                    View spacer = new View(this);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1);
                    if (j > 0) lp.setMargins(dp(10), 0, 0, 0);
                    spacer.setLayoutParams(lp);
                    row.addView(spacer);
                }
            }
            content.addView(row);
        }
        if (list.size() > max) {
            TextView note = text("Menampilkan " + max + " dari " + list.size() + ". Gunakan pencarian/kategori untuk mempersempit.", 12, MUTED, false);
            content.addView(note);
        }
    }

    private View card(Item item, int widthDp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rounded(SURFACE, 14));
        box.setPadding(dp(6), dp(6), dp(6), dp(8));
        box.setFocusable(true);
        FrameLayout posterWrap = new FrameLayout(this);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(gradient(PURPLE, SURFACE2));
        loadImage(img, item.logo);
        posterWrap.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(Math.max(60, widthDp * 9 / 16))));
        String badgeText = item.type.equals(Item.LIVE) ? "\u25CF LIVE" : item.type.equals(Item.MOVIE) ? "FILM" : "SERIES";
        TextView badge = text(badgeText, 10, TEXT, true);
        badge.setBackground(rounded(item.type.equals(Item.LIVE) ? Color.parseColor("#DC2626") : PURPLE, 8));
        badge.setPadding(dp(6), dp(2), dp(6), dp(2));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.setMargins(dp(6), dp(6), 0, 0);
        badge.setLayoutParams(blp);
        posterWrap.addView(badge);
        box.addView(posterWrap);
        TextView title = text(item.title, 14, TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(dp(2), dp(7), dp(2), 0);
        box.addView(title);
        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView sub = text(item.group, 12, MUTED, false);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        subRow.addView(sub);
        boolean fav = favorites.contains(item.url);
        TextView heart = text(fav ? "\u2764" : "\u2661", 18, fav ? Color.parseColor("#F43F5E") : MUTED, false);
        heart.setPadding(dp(8), dp(2), dp(4), dp(2));
        heart.setOnClickListener(v -> toggleFavorite(item));
        subRow.addView(heart);
        box.addView(subRow);
        box.setOnClickListener(v -> play(item));
        box.setOnLongClickListener(v -> { toggleFavorite(item); return true; });
        return box;
    }

    private void renderAccount() {
        content.addView(text("Playlist & Pengaturan", 24, TEXT, true));
        LinearLayout status = panel();
        status.addView(text(prefs.getString("playlist_name", "Katalog Contoh"), 18, TEXT, true));
        status.addView(text("Mode: " + prefs.getString("playlist_mode", "Contoh") + " \u00B7 " + items.size() + " konten", 13, MUTED, false));
        status.addView(text("Live " + countType(Item.LIVE) + " \u00B7 Film " + countType(Item.MOVIE) + " \u00B7 Series " + countType(Item.SERIES), 13, MUTED, false));
        content.addView(status);

        content.addView(sectionLabel("Tambah Playlist M3U"));
        LinearLayout m3uPanel = panel();
        EditText m3uName = input("Nama playlist (mis. Playlist Saya)", false);
        EditText m3uUrl = input("URL M3U (https://.../playlist.m3u)", false);
        m3uName.setText(prefs.getString("m3u_name", ""));
        m3uUrl.setText(prefs.getString("m3u_url", ""));
        m3uPanel.addView(m3uName);
        m3uPanel.addView(m3uUrl);
        Button loadM3u = button("Muat Playlist M3U");
        loadM3u.setOnClickListener(v -> {
            String url = m3uUrl.getText().toString().trim();
            if (url.isEmpty()) { toast("Isi URL M3U dulu"); return; }
            String name = m3uName.getText().toString().trim();
            prefs.edit().putString("m3u_name", name).putString("m3u_url", url).apply();
            loadPlaylist(url, name.isEmpty() ? "Playlist M3U" : name, "M3U");
        });
        m3uPanel.addView(loadM3u); Button sportBtn = button("Muat Playlist TV SPORT"); sportBtn.setOnClickListener(v -> loadPlaylist("https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-SPORT.m3u", "TV SPORT", "M3U")); m3uPanel.addView(sportBtn); Button movieBtn = button("Muat Playlist TV MOVIE"); movieBtn.setOnClickListener(v -> loadPlaylist("https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-MOVIE.m3u", "TV MOVIE", "M3U")); m3uPanel.addView(movieBtn);
        content.addView(m3uPanel);

        // Tanpa login
        LinearLayout xtPanel = panel();
        EditText server = input("Server (http://host:port)", false);
        EditText user = input("Username", false);
        EditText pass = input("Password", true);
        server.setText(prefs.getString("xt_server", ""));
        user.setText(prefs.getString("xt_user", ""));
        pass.setText(prefs.getString("xt_pass", ""));
        xtPanel.addView(server);
        xtPanel.addView(user);
        xtPanel.addView(pass);
        Button loadXt = button("Masuk & Muat Xtream Codes");
        loadXt.setOnClickListener(v -> {
            if (server.getText().toString().trim().isEmpty() || user.getText().toString().trim().isEmpty()) {
                toast("Isi server dan username dulu");
                return;
            }
            prefs.edit().putString("xt_server", server.getText().toString().trim())
                    .putString("xt_user", user.getText().toString().trim())
                    .putString("xt_pass", pass.getText().toString()).apply();
            String url = Data.xtreamPlaylistUrl(server.getText().toString(), user.getText().toString(), pass.getText().toString());
            loadPlaylist(url, "Xtream: " + user.getText().toString().trim(), "Xtream Codes");
        });
        xtPanel.addView(loadXt);
        // login dihapus

        content.addView(sectionLabel("Pengaturan"));
        LinearLayout setPanel = panel();
        Switch autoplay = new Switch(this);
        autoplay.setText("Putar otomatis saat membuka player");
        autoplay.setTextColor(TEXT);
        autoplay.setChecked(prefs.getBoolean("autoplay", true));
        autoplay.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean("autoplay", checked).apply());
        setPanel.addView(autoplay);
        Switch hideAdult = new Switch(this);
        hideAdult.setText("Sembunyikan kategori dewasa (18+/adult)");
        hideAdult.setTextColor(TEXT);
        hideAdult.setChecked(prefs.getBoolean("hide_adult", true));
        hideAdult.setOnCheckedChangeListener((v, checked) -> { prefs.edit().putBoolean("hide_adult", checked).apply(); render(); });
        setPanel.addView(hideAdult);
        Button sampleBtn = button("Pakai Katalog Contoh");
        sampleBtn.setOnClickListener(v -> {
            items = Data.sample();
            prefs.edit().remove("playlist_items").putString("playlist_name", "Katalog Contoh").putString("playlist_mode", "Contoh").apply();
            tab = "home";
            render();
            toast("Katalog contoh aktif");
        });
        setPanel.addView(sampleBtn);
        Button clearHistory = button("Hapus Riwayat Tontonan");
        clearHistory.setOnClickListener(v -> { prefs.edit().remove("history").apply(); toast("Riwayat dihapus"); });
        setPanel.addView(clearHistory);
        content.addView(setPanel);

        LinearLayout about = panel();
        about.addView(text("Tentang Kepret TV", 16, TEXT, true));
        about.addView(text("Versi 1.0.0 \u00B7 Player IPTV untuk playlist M3U & Xtream Codes milikmu sendiri. Kepret TV tidak menyediakan konten berhak cipta; gunakan hanya sumber yang legal.", 13, MUTED, false));
        content.addView(about);
    }

    private void loadPlaylist(String url, String name, String mode) {
        toast("Memuat playlist...");
        new Thread(() -> {
            try {
                List<Item> parsed = Data.parseM3u(Data.fetch(url));
                runOnUiThread(() -> {
                    if (parsed.isEmpty()) { toast("Playlist kosong / format tidak dikenal"); return; }
                    items = parsed;
                    StringBuilder sb = new StringBuilder();
                    for (Item item : items) sb.append(item.encode()).append("\n");
                    prefs.edit().putString("playlist_items", sb.toString())
                            .putString("playlist_name", name)
                            .putString("playlist_mode", mode).apply();
                    tab = "home";
                    category = "Semua";
                    query = "";
                    render();
                    toast("Berhasil memuat " + items.size() + " konten");
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal memuat playlist: " + e.getMessage()));
            }
        }).start();
    }

    private List<Item> visibleItems() {
        boolean hideAdult = prefs.getBoolean("hide_adult", true);
        List<Item> out = new ArrayList<>();
        for (Item item : items) {
            String g = item.group.toLowerCase();
            if (hideAdult && (g.contains("adult") || g.contains("xxx") || g.contains("18+"))) continue;
            out.add(item);
        }
        return out;
    }

    private List<Item> filterType(String type) {
        List<Item> out = new ArrayList<>();
        for (Item item : visibleItems()) if (item.type.equals(type)) out.add(item);
        return out;
    }

    private int countType(String type) { return filterType(type).size(); }

    private List<Item> historyItems() {
        List<Item> out = new ArrayList<>();
        String saved = prefs.getString("history", "");
        if (saved != null && !saved.isEmpty()) {
            for (String line : saved.split("\n")) {
                Item item = Item.decode(line);
                if (item != null) out.add(item);
            }
        }
        return out;
    }

    private void toggleFavorite(Item item) {
        if (favorites.contains(item.url)) {
            favorites.remove(item.url);
            toast("Dihapus dari favorit");
        } else {
            favorites.add(item.url);
            toast("Ditambah ke favorit");
        }
        prefs.edit().putStringSet("favorites", new HashSet<>(favorites)).apply();
        render();
    }

    private void play(Item item) {
        List<Item> history = historyItems();
        history.removeIf(h -> h.url.equals(item.url));
        history.add(0, item);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(history.size(), 20); i++) sb.append(history.get(i).encode()).append("\n");
        prefs.edit().putString("history", sb.toString()).apply();
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("title", item.title);
        intent.putExtra("group", item.group);
        intent.putExtra("logo", item.logo);
        intent.putExtra("url", item.url);
        intent.putExtra("type", item.type);
        startActivity(intent);
    }

    private void loadImage(ImageView img, String url) {
        if (url == null || url.isEmpty()) return;
        img.setTag(url);
        Bitmap cached = imageCache.get(url);
        if (cached != null) { img.setImageBitmap(cached); return; }
        imagePool.execute(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "KepretTV/1.0");
                try (InputStream in = conn.getInputStream()) {
                    Bitmap bmp = BitmapFactory.decodeStream(in);
                    if (bmp != null) {
                        synchronized (imageCache) { imageCache.put(url, bmp); }
                        runOnUiThread(() -> { if (url.equals(img.getTag())) img.setImageBitmap(bmp); });
                    }
                }
            } catch (Exception ignored) {}
        });
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rounded(SURFACE, 16));
        panel.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, dp(4));
        panel.setLayoutParams(lp);
        return panel;
    }

    private TextView sectionLabel(String label) {
        TextView tv = text(label, 17, TEXT, true);
        tv.setPadding(0, dp(18), 0, 0);
        return tv;
    }

    private void empty(String message) {
        TextView tv = text(message, 15, MUTED, false);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(20), dp(48), dp(20), dp(48));
        content.addView(tv);
    }

    private EditText input(String hint, boolean password) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(MUTED);
        et.setTextColor(TEXT);
        et.setTextSize(15);
        et.setSingleLine(true);
        et.setBackground(rounded(SURFACE2, 12));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (password) et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        et.setLayoutParams(lp);
        return et;
    }

    private Button button(String label) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(TEXT);
        btn.setTextSize(15);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setAllCaps(false);
        btn.setBackground(gradient(PURPLE, ACCENT));
        btn.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(7), 0, dp(7));
        btn.setLayoutParams(lp);
        return btn;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(size);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable gradient(int start, int end) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{start, end});
        d.setCornerRadius(dp(14));
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
