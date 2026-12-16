package com.kepret.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.Rational;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Layar utama Kepret TV ala tangkapan layar KOKOTV: header logo emas KEPRET TV,
 * tombol kuning kotak membulat (cari/profil/refresh/pengaturan/power), chip kategori
 * horizontal (ALL kuning aktif), area player hitam besar dengan video langsung diputar
 * di tengah, label kuning kategori (mis. LIVE EVENT), kontrol bawah (kunci, suara,
 * sebelumnya, pause kuning besar, berikutnya, layar penuh, PiP, HQ), lalu grid
 * RecyclerView 5 kolom kartu gelap membulat, kartu aktif berbingkai kuning.
 * Tanpa navigasi bawah. Logo fitCenter agar tidak terpotong. Klik channel yang punya
 * beberapa sumber memunculkan dialog Pilihan Sumber Siaran (mis. RCTI V+/R+); tombol
 * HQ membuka Pengaturan Pemutar (Resolusi, Audio, Subtitle, Rasio Aspek).
 * Semua playlist dari logs dimuat otomatis dari GitHub, tanpa login.
 */
public class MainActivity extends Activity {
    private static final String[][] SOURCES = {{"TV LOKAL", "https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-LOKAL.m3u"}, {"TV SPORT", "https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-SPORT.m3u"}, {"TV MOVIE", "https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-MOVIE.m3u"}, {"LIVE EVENT", "https://raw.githubusercontent.com/hozin-king/kepret-tv/main/LIVE-EVENT.m3u"}, {"TV SPORT PREMIUM", "https://raw.githubusercontent.com/hozin-king/kepret-tv/main/TV-SPORT-PREMIUM.m3u"}};     private static final int YELLOW = Color.rgb(255, 196, 0);
    private static final int DARK_CARD = Color.rgb(16, 24, 52);
    private static final int TEXT_DIM = Color.rgb(142, 155, 184);

    private final List<Item> allItems = new ArrayList<>();
    private final List<Item> displayed = new ArrayList<>();
    private final List<String> categories = new ArrayList<>();
    private final Set<String> favorites = new LinkedHashSet<>();
    private final List<String> history = new ArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable inlineWatchdog;
    private int inlineGeneration;
    private final ExecutorService network = Executors.newFixedThreadPool(3);
    private final ExecutorService logoPool = Executors.newFixedThreadPool(4);
    private final LruCache<String, Bitmap> logoCache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    private RecyclerView chipList;
    private RecyclerView gridList;
    private ChipAdapter chipAdapter;
    private ItemAdapter itemAdapter;
    private TextView statusText;
    private View searchBar;
    private EditText searchInput;
    private View playerFrame;
    private PlayerView playerVideo;
    private ImageView playerLogo;
    private TextView playerBadge;
    private TextView playerTitle;
    private TextView playerGroup;
    private Button btnLock;
    private Button btnVolume;
    private Button btnPrev;
    private Button btnPlayPause;
    private Button btnNext;
    private Button playerFullscreen;
    private Button btnPip;
    private Button btnQuality;
    private Button playerSource;
    private SharedPreferences prefs;

    private String selectedCategory = "ALL";     private String selectedSource = "TV LOKAL";     private View controlsOverlay;     private final Runnable hideControlsRunnable = () -> { if (controlsOverlay != null) controlsOverlay.setVisibility(View.GONE); };
    private String query = "";
    private Item selectedItem;
    private Item playingItem;
    private List<Item> currentAlternatives = new ArrayList<>();
    private final Set<String> triedUrls = new LinkedHashSet<>();
    private ExoPlayer exoPlayer;
    private boolean controlsLocked;
    private boolean muted;
    private Runnable pendingSearch;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("kepret", MODE_PRIVATE);
        loadFavorites();
        loadHistory();

        chipList = findViewById(R.id.chipList);
        gridList = findViewById(R.id.gridList);
        statusText = findViewById(R.id.statusText);
        searchBar = findViewById(R.id.searchBar);
        searchInput = findViewById(R.id.searchInput);
        playerFrame = findViewById(R.id.playerFrame);
        playerVideo = findViewById(R.id.playerVideo);
        playerLogo = findViewById(R.id.playerLogo);
        playerBadge = findViewById(R.id.playerBadge); controlsOverlay = findViewById(R.id.controlsOverlay);
        playerTitle = findViewById(R.id.playerTitle);
        playerGroup = findViewById(R.id.playerGroup);
        btnLock = findViewById(R.id.btnLock);
        btnVolume = findViewById(R.id.btnVolume);
        btnPrev = findViewById(R.id.btnPrev);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnNext = findViewById(R.id.btnNext);
        playerFullscreen = findViewById(R.id.playerFullscreen);
        btnPip = findViewById(R.id.btnPip);
        btnQuality = findViewById(R.id.btnQuality);
        playerSource = findViewById(R.id.playerSource); updateSourceSelectorLabel(); showControlsTemporarily();

        setHeaderIcons();
        setPlayerIcons();
        setupLists();
        setupActions();
        PlayerSettings.applyAspect(this, playerVideo);
        loadCachedPlaylists();
        refreshPlaylists();
    }

    private void setHeaderIcons() {
        ((Button) findViewById(R.id.btnSearch)).setText("\uD83D\uDD0D");
        ((Button) findViewById(R.id.btnProfile)).setText("\uD83D\uDC64");
        ((Button) findViewById(R.id.btnRefresh)).setText("\u21BB");
        ((Button) findViewById(R.id.btnSettings)).setText("\u2699");
        ((Button) findViewById(R.id.btnPower)).setText("\u23FB");
    }

    private void setPlayerIcons() {
        btnLock.setText("\uD83D\uDD13");
        btnVolume.setText("\uD83D\uDD0A");
        btnPrev.setText("\u23EE");
        btnPlayPause.setText("\u25B6");
        btnNext.setText("\u23ED");
        playerFullscreen.setText("\u26F6");
    }

    private void setupLists() {
        chipAdapter = new ChipAdapter();
        chipList.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        chipList.setAdapter(chipAdapter);
        chipList.setHasFixedSize(true);

        itemAdapter = new ItemAdapter();
        gridList.setLayoutManager(new GridLayoutManager(this, gridColumns()));
        gridList.setAdapter(itemAdapter);
        gridList.setHasFixedSize(true);
        gridList.setItemViewCacheSize(20);
        gridList.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override public void getItemOffsets(Rect outRect, View view, RecyclerView parent, RecyclerView.State state) {
                int gap = dp(6);
                outRect.set(gap, gap, gap, gap);
            }
        });
    }

    private int gridColumns() {
        int widthDp = getResources().getConfiguration().screenWidthDp;
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) return Math.max(5, widthDp / 110);
        return 5;
        // portrait selalu 5 kolom
    }

    private void setupActions() {
        findViewById(R.id.btnSearch).setOnClickListener(v -> {
            boolean show = searchBar.getVisibility() != View.VISIBLE;
            searchBar.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) searchInput.requestFocus();
            else { searchInput.setText(""); query = ""; render(); }
        });
        findViewById(R.id.btnSearchClose).setOnClickListener(v -> {
            searchBar.setVisibility(View.GONE);
            searchInput.setText("");
            query = "";
            render();
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (pendingSearch != null) mainHandler.removeCallbacks(pendingSearch);
                String text = s.toString();
                pendingSearch = () -> { query = text.trim().toLowerCase(Locale.ROOT); render(); };
                mainHandler.postDelayed(pendingSearch, 250);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        findViewById(R.id.btnRefresh).setOnClickListener(v -> {
            toast("Memuat ulang semua playlist dari GitHub...");
            refreshPlaylists();
        });
        findViewById(R.id.btnProfile).setOnClickListener(v -> showProfile());
        findViewById(R.id.btnSettings).setOnClickListener(v -> showSettings());
        findViewById(R.id.btnPower).setOnClickListener(v -> finish());
        playerFrame.setOnClickListener(v -> { if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE) { mainHandler.removeCallbacks(hideControlsRunnable); controlsOverlay.setVisibility(View.GONE); } else showControlsTemporarily(); });
        btnPlayPause.setOnClickListener(v -> toggleInlinePlayback());
        btnPrev.setOnClickListener(v -> playRelative(-1));
        btnNext.setOnClickListener(v -> playRelative(1));
        btnLock.setOnClickListener(v -> toggleLock());
        btnVolume.setOnClickListener(v -> toggleMute());
        btnPip.setOnClickListener(v -> enterPip());
        btnQuality.setOnClickListener(v -> PlayerSettings.show(this, exoPlayer, playerVideo));
        playerSource.setOnClickListener(v -> {
            Item item = playingItem != null ? playingItem : selectedItem;
            updateSourceSelectorLabel();
            showSourceSelector();
        });
        playerFullscreen.setOnClickListener(v -> openFullscreen());
    }

    private void toggleLock() {
        controlsLocked = !controlsLocked;
        btnLock.setText(controlsLocked ? "\uD83D\uDD12" : "\uD83D\uDD13");
        boolean enabled = !controlsLocked;
        btnVolume.setEnabled(enabled);
        btnPrev.setEnabled(enabled);
        btnPlayPause.setEnabled(enabled);
        btnNext.setEnabled(enabled);
        playerFullscreen.setEnabled(enabled);
        btnPip.setEnabled(enabled);
        btnQuality.setEnabled(enabled);
        // pemilih SUMBER tetap aktif saat kontrol dikunci
        toast(controlsLocked ? "Kontrol dikunci" : "Kontrol dibuka");
    }

    private void toggleMute() {
        muted = !muted;
        if (exoPlayer != null) exoPlayer.setVolume(muted ? 0f : 1f);
        btnVolume.setText(muted ? "\uD83D\uDD07" : "\uD83D\uDD0A");
        toast(muted ? "Suara dimatikan" : "Suara dinyalakan");
    }

    private void playRelative(int delta) {
        if (displayed.isEmpty()) { toast("Belum ada channel"); return; }
        Item current = playingItem != null ? playingItem : selectedItem;
        int index = current == null ? -1 : displayed.indexOf(current);
        int next = index < 0 ? 0 : (index + delta + displayed.size()) % displayed.size();
        Item item = displayed.get(next);
        gridList.smoothScrollToPosition(next);
        playInline(item);
    }

    private void enterPip() {
        if (playingItem == null || exoPlayer == null) { toast("Putar channel dulu untuk PiP"); return; }
        try {
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9)).build();
            enterPictureInPictureMode(params);
        } catch (Exception e) {
            toast("PiP tidak didukung di perangkat ini");
        }
    }

    @Override public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
    }

    // ---- Playlist otomatis dari GitHub ----

    private void loadCachedPlaylists() {
        List<Item> cached = new ArrayList<>();
        for (String[] source : SOURCES) {
            String text = prefs.getString("playlist_" + source[0], null);
            if (text != null) cached.addAll(Data.parseM3u(text, "TV MOVIE".equals(source[0]) ? Item.MOVIE : Item.LIVE, source[0]));
        }
        if (!cached.isEmpty()) {
            allItems.clear();
            allItems.addAll(cached);
            statusText.setText(allItems.size() + " channel & film (cache) \u2022 memperbarui dari GitHub...");
            rebuildCategories();
            render();
        }
    }

    private void refreshPlaylists() {
        network.execute(() -> {
            List<Item> fresh = new ArrayList<>();
            int ok = 0;
            for (String[] source : SOURCES) {
                try {
                    String text = download(source[1]);
                    if (text != null && text.contains("#EXTINF")) {
                        prefs.edit().putString("playlist_" + source[0], text).apply();
                        fresh.addAll(Data.parseM3u(text, "TV MOVIE".equals(source[0]) ? Item.MOVIE : Item.LIVE, source[0]));
                        ok++;
                    }
                } catch (Exception ignored) {}
            }
            int loaded = ok;
            mainHandler.post(() -> {
                if (!fresh.isEmpty()) {
                    allItems.clear();
                    allItems.addAll(fresh);
                    rebuildCategories();
                    render();
                    statusText.setText(allItems.size() + " channel & film dari " + loaded + " playlist GitHub \u2022 tanpa login");
                } else if (allItems.isEmpty()) {
                    statusText.setText("Gagal memuat playlist dari GitHub. Periksa internet lalu tekan refresh.");
                } else {
                    statusText.setText(allItems.size() + " channel & film (cache) \u2022 GitHub tidak terjangkau");
                }
            });
        });
    }

    private String download(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "KepretTV/1.1.3");
        try (InputStream in = connection.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) builder.append(line).append('\n');
            return builder.toString();
        } finally {
            connection.disconnect();
        }
    }

    private void rebuildCategories() {
        categories.clear();
        categories.add("ALL");
        // Nama playlist tidak lagi menjadi chip kategori; dipilih lewat pemilih SUMBER.
        categories.add("FAVORIT");
        // Chip hanya ALL, FAVORIT, lalu grup playlist terpilih.
        Set<String> groups = new LinkedHashSet<>();
        for (Item item : allItems) if (selectedSource.equals(item.source) && !item.group.isEmpty()) groups.add(item.group);
        for (String group : groups) if (!categories.contains(group)) categories.add(group);
        if (!categories.contains(selectedCategory)) selectedCategory = "ALL";
        chipAdapter.notifyDataSetChanged();
    }

    private void render() {
        displayed.clear();
        for (Item item : allItems) {
            if (!matchesCategory(item)) continue;
            if (!query.isEmpty() && !item.title.toLowerCase(Locale.ROOT).contains(query)
                    && !item.group.toLowerCase(Locale.ROOT).contains(query)) continue;
            displayed.add(item);
        }
        itemAdapter.notifyDataSetChanged();
        if (displayed.isEmpty() && !allItems.isEmpty()) {
            statusText.setText("Tidak ada hasil untuk kategori/pencarian ini.");
        } else if (!allItems.isEmpty()) {
            statusText.setText(displayed.size() + " dari " + allItems.size() + " channel & film \u2022 " + selectedCategory);
        }
    }

    private boolean matchesCategory(Item item) {
        if ("ALL".equals(selectedCategory)) return selectedSource.equals(item.source);
        if ("FAVORIT".equals(selectedCategory)) return favorites.contains(item.url);
        if (!selectedSource.equals(item.source)) return false;
        for (String[] source : SOURCES) {
            if (source[0].equals(selectedCategory)) return source[0].equals(item.source);
        }
        return selectedCategory.equals(item.group);
    }

    // ---- Player inline di area player ----

    private void chooseSourceOrPlay(Item item) {
        selectedItem = item;
        List<Item> alternatives = alternativesFor(item);
        playInline(item); // langsung putar sumber utama, cadangan otomatis saat gagal
        // tanpa dialog Pilihan Sumber Siaran
    }

    private List<Item> alternativesFor(Item item) {
        String base = baseName(item.title);
        Map<String, Item> byKey = new LinkedHashMap<>();
        byKey.put(sourceKey(item), item);
        for (Item other : allItems) {
            if (!Item.MOVIE.equals(other.type) && !Item.SERIES.equals(other.type)
                    && base.equals(baseName(other.title))) {
                byKey.putIfAbsent(sourceKey(other), other);
            }
        }
        List<Item> result = new ArrayList<>(byKey.values());
        // Sumber yang dipilih pengguna tetap pertama; cadangan diurutkan dari
        // yang paling mungkin jalan: HLS tanpa DRM, HLS, DASH tanpa DRM, DASH DRM.
        result.sort((a, b) -> {
            if (a == item) return -1;
            if (b == item) return 1;
            int byRank = Integer.compare(sourceRank(a), sourceRank(b));
            return byRank != 0 ? byRank : a.title.compareToIgnoreCase(b.title);
        });
        if (result.size() > 12) return new ArrayList<>(result.subList(0, 12));
        return result;
    }

    private String sourceKey(Item item) {
        return item.url + "|" + item.licenseKey + "|" + item.referrer + "|" + item.userAgent;
    }

    private int sourceRank(Item item) {
        String url = item.url == null ? "" : item.url.toLowerCase(Locale.ROOT);
        String manifest = item.manifestType == null ? "" : item.manifestType.toLowerCase(Locale.ROOT);
        boolean dash = manifest.contains("mpd") || manifest.contains("dash") || url.contains(".mpd");
        boolean drm = item.licenseKey != null && !item.licenseKey.trim().isEmpty();
        if (!dash && !drm) return 0;
        if (!dash) return 1;
        if (!drm) return 2;
        return 3;
    }

    private String baseName(String title) {
        String name = title == null ? "" : title.trim().toUpperCase(Locale.ROOT);
        name = name.replaceAll("[^A-Z0-9+ ]", " ").replaceAll("\\s+", " ").trim();
        Set<String> suffixes = new LinkedHashSet<>(Arrays.asList("R+", "V+", "HD", "FHD", "UHD", "4K", "SD", "PLUS", "LIVE", "VD", "OXY", "OXYGEN", "TV"));
        String[] parts = name.split(" ");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (suffixes.contains(part)) continue;
            if (builder.length() > 0) builder.append(' ');
            builder.append(part);
        }
        return builder.length() == 0 ? name : builder.toString();
    }

    private String sourceLabel(Item item) {
        String title = item.title == null ? "" : item.title.toUpperCase(Locale.ROOT);
        if (title.endsWith(" R+")) return "R+";
        if (title.endsWith(" V+")) return "V+";
        String url = item.url == null ? "" : item.url.toLowerCase(Locale.ROOT);
        if (url.contains("rctiplus") || url.contains("r-plus")) return "R+";
        if (url.contains("visionplus") || url.endsWith(".mpd")) return "V+";
        return item.source;
    }

    private String streamKind(Item item) {
        String url = item.url == null ? "" : item.url.toLowerCase(Locale.ROOT);
        if (url.contains(".mpd")) return "DASH";
        if (url.contains(".m3u8")) return "HLS";
        return "STREAM";
    }

    private void updateSourceSelectorLabel() { if (playerSource != null) playerSource.setText("SUMBER: " + selectedSource + "  \u25BE"); } private void showControlsTemporarily() { if (controlsOverlay == null) return; controlsOverlay.setVisibility(View.VISIBLE); mainHandler.removeCallbacks(hideControlsRunnable); mainHandler.postDelayed(hideControlsRunnable, 3500); } private void showSourceSelector() { LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(20), dp(18), dp(20), dp(18)); GradientDrawable bg = new GradientDrawable(); bg.setColor(Color.rgb(7, 17, 31)); bg.setCornerRadius(dp(22)); bg.setStroke(dp(1), Color.rgb(255, 196, 0)); root.setBackground(bg); TextView title = new TextView(this); title.setText("SUMBER"); title.setTextColor(Color.rgb(255, 196, 0)); title.setTextSize(18); title.setTypeface(null, android.graphics.Typeface.BOLD); root.addView(title); AlertDialog dialog = new AlertDialog.Builder(this).setView(root).create(); for (String[] source : SOURCES) { String name = source[0]; Button option = new Button(this); option.setText(name); option.setAllCaps(false); option.setTextColor(Color.WHITE); option.setMinWidth(0); option.setMinHeight(0); GradientDrawable card = new GradientDrawable(); card.setColor(Color.rgb(13, 27, 46)); card.setCornerRadius(dp(14)); card.setStroke(dp(name.equals(selectedSource) ? 2 : 1), name.equals(selectedSource) ? Color.rgb(255, 196, 0) : Color.rgb(38, 64, 94)); option.setBackground(card); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)); lp.topMargin = dp(10); option.setLayoutParams(lp); option.setOnClickListener(v -> { selectedSource = name; selectedCategory = "ALL"; updateSourceSelectorLabel(); rebuildCategories(); render(); dialog.dismiss(); }); root.addView(option); } if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); dialog.show(); } private void showSourceChooser(Item item) { playInline(item); if (true) return;
        playInline(item);
    }

    private void removedSourceDialog(Item item, List<Item> alternatives) { playInline(item); if (true) return;
        selectedItem = item;
        if (alternatives.size() <= 1) { playInline(item); return; }
        // dialog sumber per channel dihapus
        for (int i = 0; i < 0; i++) {
            //
            //
                    //
        }
        //
                //
                //
                //
                //
    }

    private void playInline(Item item) {
        selectedItem = item;
        playingItem = item;
        currentAlternatives = alternativesFor(item);
        triedUrls.clear();
        triedUrls.add(item.url);
        startInline(item);
        addHistory(item);
        itemAdapter.notifyDataSetChanged();
    }

    private void startInline(Item item) {
        updatePlayerUi(item, true);
        final int generation = ++inlineGeneration;
        if (exoPlayer != null) exoPlayer.release();
        exoPlayer = KepretPlayer.create(this, item);
        exoPlayer.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException error) {
                if (generation == inlineGeneration) tryNextSource();
            }
            @Override public void onIsPlayingChanged(boolean isPlaying) {
                if (generation == inlineGeneration) {
                    btnPlayPause.setText(isPlaying ? "\u275A\u275A" : "\u25B6");
                }
            }
        });
        playerVideo.setPlayer(exoPlayer);
        exoPlayer.setVolume(muted ? 0f : 1f);
        PlayerSettings.applyAspect(this, playerVideo);
        playerVideo.setVisibility(View.VISIBLE);
        playerLogo.setVisibility(View.GONE);
        exoPlayer.play();
        btnPlayPause.setText("\u275A\u275A");
        armInlineWatchdog(item);
    }

    /** Bila 12 detik belum READY, anggap sumber macet: coba cadangan, jangan hitam selamanya. */ belum READY, anggap sumber macet: coba cadangan, jangan hitam selamanya. */
    private void armInlineWatchdog(Item item) {
        if (inlineWatchdog != null) mainHandler.removeCallbacks(inlineWatchdog);
        final String url = item.url;
        inlineWatchdog = () -> {
            if (exoPlayer != null && playingItem != null && url.equals(playingItem.url)
                    && exoPlayer.getPlaybackState() != Player.STATE_READY) {
                toast("Sumber macet, mencoba sumber lain...");
                tryNextSource();
            }
        };
        mainHandler.postDelayed(inlineWatchdog, 12000);
    }

    private void tryNextSource() {
        if (inlineWatchdog != null) mainHandler.removeCallbacks(inlineWatchdog);
        for (Item alt : currentAlternatives) {
            if (!triedUrls.contains(alt.url)) {
                triedUrls.add(alt.url);
                playingItem = alt;
                selectedItem = alt;
                toast("Sumber gagal, mencoba " + sourceLabel(alt) + "...");
                startInline(alt);
                itemAdapter.notifyDataSetChanged();
                return;
            }
        }
        toast("Semua sumber gagal diputar. Coba channel lain atau coba lagi nanti.");
        btnPlayPause.setText("\u25B6");
    }

    private void toggleInlinePlayback() {
        if (controlsLocked) return;
        if (exoPlayer == null || playingItem == null) {
            if (selectedItem != null) chooseSourceOrPlay(selectedItem);
            // tanpa toast placeholder
            return;
        }
        if (exoPlayer.isPlaying()) {
            exoPlayer.pause();
            btnPlayPause.setText("\u25B6");
        } else {
            exoPlayer.play();
            btnPlayPause.setText("\u275A\u275A");
        }
    }

    private void openFullscreen() {
        Item item = playingItem != null ? playingItem : selectedItem;
        if (item == null) { toast("Pilih channel dulu"); return; }
        if (exoPlayer != null) exoPlayer.pause();
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("title", item.title);
        intent.putExtra("group", item.group);
        intent.putExtra("url", item.url);
        intent.putExtra("logo", item.logo);
        intent.putExtra("source", item.source);
        intent.putExtra("referrer", item.referrer);
        intent.putExtra("userAgent", item.userAgent);
        intent.putExtra("origin", item.origin);
        intent.putExtra("licenseKey", item.licenseKey);
        intent.putExtra("licenseType", item.licenseType);
        intent.putExtra("manifestType", item.manifestType);
        intent.putExtra("extraHeaders", item.extraHeaders);
        StringBuilder fallbacks = new StringBuilder();
        for (Item alt : alternativesFor(item)) {
            if (!sourceKey(alt).equals(sourceKey(item))) {
                if (fallbacks.length() > 0) fallbacks.append("\n");
                fallbacks.append(alt.encode());
            }
        }
        intent.putExtra("fallbacks", fallbacks.toString());
        startActivity(intent);
    }

    private void updatePlayerUi(Item item, boolean playing) {
        playerTitle.setText(item.title);
        String meta = item.group.isEmpty() ? item.source : item.group + "  \u2022  " + item.source;
        playerGroup.setText(meta + "  \u2022  " + sourceLabel(item));
        String badge = item.source == null || item.source.isEmpty()
                ? (!Item.MOVIE.equals(item.type) ? "LIVE" : "FILM")
                : (item.group == null || item.group.isEmpty() ? item.source : item.source + " | " + item.group).toUpperCase(Locale.ROOT);
        playerBadge.setText(badge); playerBadge.setVisibility(View.VISIBLE); showControlsTemporarily();
        btnPlayPause.setText(playing ? "\u275A\u275A" : "\u25B6");
    }

    private void setPreview(Item item) {
        selectedItem = item;
        updatePlayerUi(item, false);
        playerVideo.setVisibility(View.VISIBLE);
        playerLogo.setVisibility(View.GONE);
        playerLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        playerLogo.setImageResource(R.drawable.ic_kepret_logo);
        loadLogo(item.logo, playerLogo);
        itemAdapter.notifyDataSetChanged();
    }

    @Override protected void onPause() {
        super.onPause();
        if (exoPlayer != null && !isInPictureInPictureMode()) exoPlayer.pause();
    }

    @Override protected void onResume() {
        super.onResume();
        PlayerSettings.applyAspect(this, playerVideo);
    }

    @Override protected void onDestroy() {
        if (exoPlayer != null) { exoPlayer.release(); exoPlayer = null; }
        network.shutdownNow();
        logoPool.shutdownNow();
        super.onDestroy();
    }

    // ---- Dialog profil & pengaturan ----

    private void showProfile() {
        String message = "Tanpa login \u2022 langsung nonton\n\n"
                + allItems.size() + " channel & film dari " + SOURCES.length + " playlist GitHub\n"
                + favorites.size() + " favorit \u2022 " + history.size() + " riwayat";
        //
                new AlertDialog.Builder(this).setTitle("Profil Kepret TV")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showSettings() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box);

        TextView about = new TextView(this);
        about.setText("Kepret TV 1.1.3\nUI player ala KOKOTV: video di tengah, label kuning, kontrol kunci/suara/sebelumnya/pause kuning besar/berikutnya/layar penuh/PiP/HQ, kartu aktif berbingkai kuning. HQ membuka Pengaturan Pemutar: Resolusi, Audio, Subtitle, Rasio Aspek. Video langsung di area player, tanpa dialog sumber per channel, cadangan otomatis, RCTI R+ diperbaiki, logo tidak terpotong, RecyclerView ringan, semua playlist dari logs otomatis dari GitHub, tanpa login.");
        about.setTextSize(15);
        box.addView(about);

        Switch autoplay = new Switch(this);
        autoplay.setText("Putar otomatis channel pertama");
        autoplay.setChecked(prefs.getBoolean("autoplay_first", false));
        autoplay.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean("autoplay_first", checked).apply());
        box.addView(autoplay);

        Button playerSettings = new Button(this);
        playerSettings.setText("Pengaturan Pemutar (Resolusi, Audio, Subtitle, Rasio Aspek)");
        playerSettings.setOnClickListener(v -> PlayerSettings.show(this, exoPlayer, playerVideo));
        box.addView(playerSettings);

        Button clearHistory = new Button(this);
        clearHistory.setText("Hapus riwayat");
        clearHistory.setOnClickListener(v -> {
            history.clear();
            saveHistory();
            rebuildCategories();
            render();
            toast("Riwayat dihapus");
        });
        box.addView(clearHistory);

        //
                new AlertDialog.Builder(this).setTitle("Pengaturan")
                .setView(scroll)
                .setPositiveButton("Tutup", null)
                .show();
    }

    private void showItemMenu(Item item) {
        boolean favorite = favorites.contains(item.url);
        String[] options = {
                "Tonton di area player",
                // tanpa dialog sumber per channel
                "Layar penuh",
                favorite ? "Hapus dari favorit" : "Tambah ke favorit"
        };
        //
                new AlertDialog.Builder(this).setTitle(item.title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) playInline(item);
                    else if (which == 1) { selectedItem = item; playingItem = item; openFullscreen(); }
                    else if (which == 99) { }
                    else {
                        if (favorite) favorites.remove(item.url); else favorites.add(item.url);
                        saveFavorites();
                        render();
                        toast(favorite ? "Dihapus dari favorit" : "Ditambah ke favorit");
                    }
                })
                .show();
    }

    // ---- Favorit & riwayat ----

    private void loadFavorites() {
        favorites.clear();
        String saved = prefs.getString("favorites", "");
        if (saved != null && !saved.isEmpty()) favorites.addAll(Arrays.asList(saved.split("\\n")));
    }

    private void saveFavorites() {
        prefs.edit().putString("favorites", String.join("\n", favorites)).apply();
    }

    private void loadHistory() {
        history.clear();
        String saved = prefs.getString("history", "");
        if (saved != null && !saved.isEmpty()) history.addAll(Arrays.asList(saved.split("\\n")));
    }

    private void saveHistory() {
        prefs.edit().putString("history", String.join("\n", history)).apply();
    }

    private void addHistory(Item item) {
        history.remove(item.url);
        history.add(0, item.url);
        while (history.size() > 60) history.remove(history.size() - 1);
        saveHistory();
    }

    // ---- Logo: cache terbatas, downsampling, tidak terpotong ----

    private void loadLogo(String address, ImageView target) {
        target.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (address == null || address.isEmpty()) {
            target.setTag(null);
            target.setImageResource(R.drawable.ic_kepret_logo);
            return;
        }
        target.setTag(address);
        Bitmap cached = logoCache.get(address);
        if (cached != null) { target.setImageBitmap(cached); return; }
        target.setImageResource(R.drawable.ic_kepret_logo);
        logoPool.execute(() -> {
            Bitmap bitmap = downloadBitmap(address);
            if (bitmap == null) return;
            logoCache.put(address, bitmap);
            mainHandler.post(() -> {
                if (address.equals(target.getTag())) {
                    target.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    target.setImageBitmap(bitmap);
                }
            });
        });
    }

    private Bitmap downloadBitmap(String address) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "KepretTV/1.1.3");
            try (InputStream in = connection.getInputStream()) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                byte[] data = readAll(in);
                BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, 320, 200);
                return BitmapFactory.decodeByteArray(data, 0, data.length, options);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        return out.toByteArray();
    }

    private int sampleSize(int width, int height, int maxWidth, int maxHeight) {
        int sample = 1;
        while (width / (sample * 2) >= maxWidth && height / (sample * 2) >= maxHeight) sample *= 2;
        return sample;
    }

    // ---- Adapter RecyclerView ----

    private class ChipAdapter extends RecyclerView.Adapter<ChipAdapter.Holder> {
        class Holder extends RecyclerView.ViewHolder {
            final TextView label;
            Holder(View view) { super(view); label = view.findViewById(R.id.tvChip); }
        }
        @Override public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chip, parent, false);
            return new Holder(view);
        }
        @Override public void onBindViewHolder(Holder holder, int position) {
            String category = categories.get(position);
            boolean active = category.equals(selectedCategory);
            holder.label.setVisibility(View.VISIBLE);
            holder.label.setAlpha(1f);
            holder.label.setText(category);
            holder.label.setTextColor(active ? Color.rgb(17, 17, 17) : Color.WHITE);
            holder.label.setBackground(chipBackground(active));
            holder.itemView.setOnClickListener(v -> {
                selectedCategory = category;
                notifyDataSetChanged();
                render();
                gridList.scrollToPosition(0);
            });
        }
        @Override public int getItemCount() { return categories.size(); }
    }

    private GradientDrawable chipBackground(boolean active) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(20));
        drawable.setColor(active ? YELLOW : Color.rgb(23, 32, 66));
        if (!active) drawable.setStroke(dp(1), Color.rgb(52, 66, 110));
        return drawable;
    }

    private class ItemAdapter extends RecyclerView.Adapter<ItemAdapter.Holder> {
        class Holder extends RecyclerView.ViewHolder {
            final ImageView logo;
            final TextView title;
            final TextView group;
            Holder(View view) {
                super(view);
                logo = view.findViewById(R.id.imgLogo);
                title = view.findViewById(R.id.tvTitle);
                group = view.findViewById(R.id.tvGroup);
            }
        }
        @Override public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_channel, parent, false);
            return new Holder(view);
        }
        @Override public void onBindViewHolder(Holder holder, int position) {
            Item item = displayed.get(position);
            holder.title.setText(item.title);
            String meta = item.group.isEmpty() ? item.source : item.group;
            holder.group.setText(meta);
            holder.group.setTextColor(TEXT_DIM);
            boolean active = (playingItem != null && item.url.equals(playingItem.url))
                    || (playingItem == null && selectedItem != null && item.url.equals(selectedItem.url));
            holder.itemView.setBackground(cardBackground(holder.itemView.isFocused() || active));
            holder.itemView.setOnFocusChangeListener((v, hasFocus) ->
                    v.setBackground(cardBackground(hasFocus || active)));
            loadLogo(item.logo, holder.logo);
            holder.itemView.setOnClickListener(v -> chooseSourceOrPlay(item));
            holder.itemView.setOnLongClickListener(v -> { showItemMenu(item); return true; });
        }
        @Override public int getItemCount() { return displayed.size(); }
    }

    private GradientDrawable cardBackground(boolean highlighted) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(14));
        drawable.setColor(DARK_CARD);
        drawable.setStroke(highlighted ? dp(3) : dp(1), highlighted ? YELLOW : Color.rgb(35, 47, 88));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
