package com.kepret.tv;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kepret TV - layar utama ala KOKOTV, ringan dengan RecyclerView.
 * Video diputar langsung di area player (ExoPlayer HLS/DASH/Widevine
 * dengan header stream playlist). Klik channel yang punya beberapa
 * sumber memunculkan dialog Pilihan Sumber Siaran (mis. RCTI: V+ / R+);
 * bila sumber gagal, otomatis mencoba sumber cadangan berikutnya.
 * Logo memakai fitCenter agar tidak terpotong.
 * Semua playlist dari logs dimuat otomatis dari GitHub: TV LOKAL,
 * TV SPORT, TV MOVIE, LIVE EVENT, TV SPORT PREMIUM.
 */
public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#050A1F");
    private static final int SURFACE = Color.parseColor("#121A3D");
    private static final int CARD = Color.parseColor("#10162E");
    private static final int BORDER = Color.parseColor("#26325C");
    private static final int GOLD = Color.parseColor("#FFC400");
    private static final int YELLOW = Color.parseColor("#FFD400");
    private static final int MUTED = Color.parseColor("#9AA3B2");
    private static final int RED = Color.parseColor("#FF2E4D");

    private static final ExecutorService IMAGE_EXECUTOR = Executors.newFixedThreadPool(4);
    private static final ExecutorService PLAYLIST_EXECUTOR = Executors.newSingleThreadExecutor();

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> logoCache =
            new LruCache<String, Bitmap>(logoCacheSize()) {
                @Override protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };

    private SharedPreferences prefs;
    private EditText searchBox;
    private TextView statusText;
    private TextView emptyText;
    private TextView playerTitle;
    private TextView playerGroup;
    private TextView playerPlay;
    private ImageView playerLogo;
    private View playerFrame;
    private View playerShade;
    private PlayerView playerVideo;
    private ScrollView settingsScroll;
    private LinearLayout settingsContent;
    private RecyclerView recyclerView;
    private GridLayoutManager gridManager;
    private ItemAdapter itemAdapter;
    private ChipAdapter chipAdapter;

    private final List<Item> lokalItems = new ArrayList<>();
    private final List<Item> sportItems = new ArrayList<>();
    private final List<Item> movieItems = new ArrayList<>();
    private final List<Item> eventItems = new ArrayList<>();
    private final List<Item> premiumItems = new ArrayList<>();
    private final List<Item> allItems = new ArrayList<>();
    private final List<Item> displayed = new ArrayList<>();
    private final List<Item> history = new ArrayList<>();
    private final List<String> chips = new ArrayList<>();
    private final Set<String> favorites = new HashSet<>();
    private final Set<String> triedUrls = new HashSet<>();

    private String selectedChip = "ALL";
    private String query = "";
    private Item selectedItem;
    private Item playingItem;
    private ExoPlayer exoPlayer;
    private boolean loading;
    private boolean wasPlayingBeforePause;
    private final Runnable searchRunnable = () -> renderList(true);

    private static int logoCacheSize() {
        long max = Runtime.getRuntime().maxMemory() / 8;
        return (int) Math.max(8 * 1024 * 1024, Math.min(max, 24 * 1024 * 1024));
    }

    private static class PlaylistSource {
        final String name;
        final String url;
        final String cache;
        final String type;
        final List<Item> items;
        PlaylistSource(String name, String url, String cache, String type, List<Item> items) {
            this.name = name;
            this.url = url;
            this.cache = cache;
            this.type = type;
            this.items = items;
        }
    }

    private List<PlaylistSource> playlistSources() {
        return Arrays.asList(
                new PlaylistSource("TV LOKAL", Data.URL_LOKAL, "tv-lokal.m3u", Item.LIVE, lokalItems),
                new PlaylistSource("TV SPORT", Data.URL_SPORT, "tv-sport.m3u", Item.LIVE, sportItems),
                new PlaylistSource("TV MOVIE", Data.URL_MOVIE, "tv-movie.m3u", Item.MOVIE, movieItems),
                new PlaylistSource("LIVE EVENT", Data.URL_EVENT, "live-event.m3u", Item.LIVE, eventItems),
                new PlaylistSource("TV SPORT PREMIUM", Data.URL_PREMIUM, "tv-sport-premium.m3u", Item.LIVE, premiumItems));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("kepret_tv", MODE_PRIVATE);
        prefs.edit().remove("playlist_items").remove("playlist_name")
                .remove("playlist_url").remove("xtream_server")
                .remove("xtream_user").remove("xtream_pass").apply();
        loadFavoritesAndHistory();
        setContentView(R.layout.activity_main);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        bindViews();
        setupHeader();
        setupRecyclerViews();
        setupSearch();
        rebuildChips();
        renderList(false);
        loadPlaylists(false);
    }

    @Override protected void onResume() {
        super.onResume();
        if (exoPlayer != null && wasPlayingBeforePause) exoPlayer.play();
        if ("FAVORIT".equals(selectedChip) || "RIWAYAT".equals(selectedChip)) {
            renderList(false);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        wasPlayingBeforePause = exoPlayer != null && exoPlayer.isPlaying();
        if (exoPlayer != null) exoPlayer.pause();
    }

    @Override protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        adjustPlayerHeight();
        renderList(false);
    }

    @Override public void onBackPressed() {
        if (settingsScroll.getVisibility() == View.VISIBLE) {
            settingsScroll.setVisibility(View.GONE);
        } else if (searchBox.getVisibility() == View.VISIBLE) {
            searchBox.setText("");
            searchBox.setVisibility(View.GONE);
        } else if (!"ALL".equals(selectedChip)) {
            selectChip("ALL");
        } else {
            super.onBackPressed();
        }
    }

    private void bindViews() {
        searchBox = findViewById(R.id.searchBox);
        statusText = findViewById(R.id.statusText);
        emptyText = findViewById(R.id.emptyText);
        playerTitle = findViewById(R.id.playerTitle);
        playerGroup = findViewById(R.id.playerGroup);
        playerPlay = findViewById(R.id.playerPlay);
        playerLogo = findViewById(R.id.playerLogo);
        playerFrame = findViewById(R.id.playerFrame);
        playerShade = findViewById(R.id.playerShade);
        playerVideo = findViewById(R.id.playerVideo);
        settingsScroll = findViewById(R.id.settingsScroll);
        settingsContent = findViewById(R.id.settingsContent);
        recyclerView = findViewById(R.id.recyclerView);
        searchBox.setBackground(rounded(SURFACE, 12, BORDER, 1));
        playerFrame.setBackground(rounded(Color.BLACK, 16, BORDER, 1));
        playerPlay.setText("\u25B6  Tonton");
        playerPlay.setBackground(rounded(YELLOW, 22, Color.TRANSPARENT, 0));
        TextView sourceButton = findViewById(R.id.playerSource);
        sourceButton.setBackground(rounded(Color.parseColor("#CC121A3D"), 22, BORDER, 1));
        TextView fullscreenButton = findViewById(R.id.playerFullscreen);
        fullscreenButton.setBackground(rounded(Color.parseColor("#CC121A3D"), 22, BORDER, 1));
        View.OnClickListener playClick = v -> toggleInlinePlay();
        playerPlay.setOnClickListener(playClick);
        playerFrame.setOnClickListener(playClick);
        sourceButton.setOnClickListener(v -> {
            Item item = playingItem != null ? playingItem : selectedItem;
            if (item != null) showSourceDialog(item);
            else Toast.makeText(this, "Playlist masih dimuat...", Toast.LENGTH_SHORT).show();
        });
        fullscreenButton.setOnClickListener(v -> {
            Item item = playingItem != null ? playingItem : selectedItem;
            if (item != null) openFullscreen(item);
            else Toast.makeText(this, "Playlist masih dimuat...", Toast.LENGTH_SHORT).show();
        });
        adjustPlayerHeight();
    }

    private void adjustPlayerHeight() {
        if (playerFrame == null) return;
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        float heightDp = getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density;
        ViewGroup.LayoutParams lp = playerFrame.getLayoutParams();
        lp.height = dp(widthDp > heightDp ? 210 : 230);
        playerFrame.setLayoutParams(lp);
    }

    private void setupHeader() {
        int[] ids = {R.id.btnSearch, R.id.btnProfile, R.id.btnRefresh,
                R.id.btnSettings, R.id.btnPower};
        String[] icons = {"\uD83D\uDD0D", "\uD83D\uDC64", "\u27F3", "\u2699", "\u23FB"};
        for (int i = 0; i < ids.length; i++) {
            TextView button = findViewById(ids[i]);
            button.setText(icons[i]);
            button.setBackground(rounded(YELLOW, 10, Color.TRANSPARENT, 0));
            button.setOnFocusChangeListener((v, hasFocus) -> v.setBackground(
                    rounded(YELLOW, 10, hasFocus ? Color.WHITE : Color.TRANSPARENT, hasFocus ? 3 : 0)));
        }
        findViewById(R.id.btnSearch).setOnClickListener(v -> {
            boolean show = searchBox.getVisibility() != View.VISIBLE;
            searchBox.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) searchBox.requestFocus();
            else searchBox.setText("");
        });
        findViewById(R.id.btnProfile).setOnClickListener(v -> selectChip("FAVORIT"));
        findViewById(R.id.btnRefresh).setOnClickListener(v -> loadPlaylists(true));
        findViewById(R.id.btnSettings).setOnClickListener(v -> toggleSettings());
        findViewById(R.id.btnPower).setOnClickListener(v -> finish());
    }

    private void setupRecyclerViews() {
        RecyclerView chipRecycler = findViewById(R.id.chipRecycler);
        chipRecycler.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        chipRecycler.setHasFixedSize(true);
        chipRecycler.setItemAnimator(null);
        chipAdapter = new ChipAdapter();
        chipRecycler.setAdapter(chipAdapter);

        gridManager = new GridLayoutManager(this, spanCount());
        recyclerView.setLayoutManager(gridManager);
        recyclerView.setHasFixedSize(true);
        recyclerView.setItemAnimator(null);
        recyclerView.setItemViewCacheSize(20);
        recyclerView.getRecycledViewPool().setMaxRecycledViews(0, 30);
        int spacing = dp(6);
        recyclerView.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override public void getItemOffsets(Rect outRect, View view,
                                                 RecyclerView parent, RecyclerView.State state) {
                outRect.set(spacing, spacing, spacing, spacing);
            }
        });
        itemAdapter = new ItemAdapter();
        recyclerView.setAdapter(itemAdapter);
    }

    private void setupSearch() {
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString();
                mainHandler.removeCallbacks(searchRunnable);
                mainHandler.postDelayed(searchRunnable, 250);
            }
        });
    }

    private int spanCount() {
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        if (widthDp >= 560) return 5;
        if (widthDp >= 400) return 4;
        return 3;
    }

    // ---------- Semua playlist dari logs, otomatis dari GitHub ----------

    private void loadPlaylists(boolean force) {
        if (loading) return;
        loading = true;
        statusText.setText("Memuat semua playlist dari GitHub...");
        List<PlaylistSource> sources = playlistSources();
        PLAYLIST_EXECUTOR.execute(() -> {
            if (!force && allItems.isEmpty()) {
                boolean anyCache = false;
                List<List<Item>> cached = new ArrayList<>();
                for (PlaylistSource source : sources) {
                    List<Item> items = Data.parseM3u(readCache(source.cache), source.type, source.name);
                    cached.add(items);
                    if (!items.isEmpty()) anyCache = true;
                }
                if (anyCache) {
                    mainHandler.post(() -> {
                        for (int i = 0; i < sources.size(); i++) {
                            replaceItems(sources.get(i).items, cached.get(i));
                        }
                        mergeAll(); rebuildChips(); renderList(false);
                    });
                }
            }
            boolean anyNetwork = false;
            for (PlaylistSource source : sources) {
                try {
                    String text = Data.fetch(source.url);
                    List<Item> items = Data.parseM3u(text, source.type, source.name);
                    if (!items.isEmpty()) {
                        anyNetwork = true;
                        writeCache(source.cache, text);
                        mainHandler.post(() -> {
                            replaceItems(source.items, items);
                            mergeAll(); rebuildChips(); renderList(false);
                        });
                    }
                } catch (Exception ignored) {}
            }
            boolean success = anyNetwork;
            mainHandler.post(() -> {
                loading = false;
                if (success) {
                    prefs.edit().putLong("last_loaded", System.currentTimeMillis()).apply();
                    if (force) Toast.makeText(this,
                            "Semua playlist diperbarui dari GitHub", Toast.LENGTH_SHORT).show();
                } else if (allItems.isEmpty()) {
                    Toast.makeText(this,
                            "Gagal memuat playlist dari GitHub. Periksa koneksi lalu tekan refresh.",
                            Toast.LENGTH_LONG).show();
                }
                renderList(false);
            });
        });
    }

    private void replaceItems(List<Item> target, List<Item> source) {
        target.clear();
        target.addAll(source);
    }

    private void mergeAll() {
        allItems.clear();
        allItems.addAll(lokalItems);
        allItems.addAll(sportItems);
        allItems.addAll(movieItems);
        allItems.addAll(eventItems);
        allItems.addAll(premiumItems);
    }

    private String readCache(String name) {
        try (FileInputStream in = new FileInputStream(new File(getFilesDir(), name))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return null;
        }
    }

    private void writeCache(String name, String text) {
        try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), name))) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    // ---------- Filter, chip, grid ----------

    private void rebuildChips() {
        chips.clear();
        chips.add("ALL");
        chips.add("TV LOKAL");
        chips.add("TV SPORT");
        chips.add("TV MOVIE");
        chips.add("LIVE EVENT");
        chips.add("TV SPORT PREMIUM");
        chips.add("FAVORIT");
        if (!history.isEmpty()) chips.add("RIWAYAT");
        Set<String> groups = new LinkedHashSet<>();
        for (Item item : allItems) groups.add(item.group);
        for (String group : groups) {
            String label = group.toUpperCase(Locale.ROOT);
            if (!chips.contains(label)) chips.add(label);
        }
        if (chipAdapter != null) chipAdapter.notifyDataSetChanged();
    }

    private void selectChip(String label) {
        settingsScroll.setVisibility(View.GONE);
        selectedChip = label;
        if (playingItem == null) selectedItem = null;
        if (chipAdapter != null) chipAdapter.notifyDataSetChanged();
        renderList(true);
    }

    private void renderList(boolean scrollTop) {
        if (itemAdapter == null) return;
        displayed.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        boolean hideAdult = prefs.getBoolean("hide_adult", true);
        List<Item> source = "RIWAYAT".equals(selectedChip) ? history : allItems;
        for (Item item : source) {
            if (hideAdult && isAdult(item)) continue;
            if (!q.isEmpty() && !item.title.toLowerCase(Locale.ROOT).contains(q)
                    && !item.group.toLowerCase(Locale.ROOT).contains(q)) continue;
            if (!matchesChip(item)) continue;
            displayed.add(item);
        }
        gridManager.setSpanCount(spanCount());
        itemAdapter.notifyDataSetChanged();
        if (scrollTop) recyclerView.scrollToPosition(0);
        emptyText.setVisibility(displayed.isEmpty() ? View.VISIBLE : View.GONE);
        emptyText.setText(loading ? "Memuat semua playlist dari GitHub..."
                : "Tidak ada konten. Tekan tombol refresh untuk memuat ulang dari GitHub.");
        statusText.setText(displayed.size() + " konten \u2022 " + selectedChip
                + " \u2022 total " + allItems.size()
                + (loading ? " \u2022 memuat..." : ""));
        if (selectedItem == null && !displayed.isEmpty()) setPreview(displayed.get(0));
    }

    private boolean matchesChip(Item item) {
        switch (selectedChip) {
            case "ALL":
            case "RIWAYAT":
                return true;
            case "TV LOKAL":
            case "TV SPORT":
            case "TV MOVIE":
            case "LIVE EVENT":
            case "TV SPORT PREMIUM":
                return selectedChip.equalsIgnoreCase(item.source);
            case "FAVORIT":
                return favorites.contains(item.url);
            default:
                return item.group.equalsIgnoreCase(selectedChip);
        }
    }

    private boolean isAdult(Item item) {
        String s = (item.title + " " + item.group).toLowerCase(Locale.ROOT);
        return s.contains("adult") || s.contains("dewasa") || s.contains("18+")
                || s.contains("xxx") || s.contains("porn");
    }

    // ---------- Pilihan Sumber Siaran ----------

    /** Nama dasar channel tanpa penanda sumber/kualitas: RCTI R+ -> RCTI. */
    private String baseTitle(String title) {
        String s = title.toUpperCase(Locale.ROOT)
                .replace("(", " ").replace(")", " ").replace("[", " ").replace("]", " ")
                .replace("-", " ").replace("_", " ").replace("|", " ");
        String[] suffixes = {" R+", " V+", " FHD", " UHD", " HD", " SD", " 4K", " PLUS", " LIVE"};
        boolean changed = true;
        while (changed) {
            changed = false;
            s = s.trim();
            for (String suffix : suffixes) {
                if (s.endsWith(suffix)) {
                    s = s.substring(0, s.length() - suffix.length());
                    changed = true;
                }
            }
        }
        return s.replaceAll(" +", " ").trim();
    }

    private String sourceLabel(Item item) {
        String upper = item.title.toUpperCase(Locale.ROOT);
        String label;
        if (upper.contains("R+")) label = "R+";
        else if (upper.contains("V+")) label = "V+";
        else label = item.source.isEmpty() ? item.group : item.source;
        String format = item.url.toLowerCase(Locale.ROOT).contains(".mpd") ? "DASH" : "HLS";
        return label + " \u2022 " + item.source + " \u2022 " + format;
    }

    private List<Item> findAlternatives(Item item) {
        String base = baseTitle(item.title);
        Map<String, Item> byUrl = new LinkedHashMap<>();
        byUrl.put(item.url, item);
        for (Item candidate : allItems) {
            if (baseTitle(candidate.title).equals(base)) {
                byUrl.putIfAbsent(candidate.url, candidate);
            }
        }
        List<Item> alternatives = new ArrayList<>(byUrl.values());
        alternatives.sort(Comparator.comparing(this::sourceLabel));
        if (alternatives.size() > 12) alternatives = alternatives.subList(0, 12);
        return alternatives;
    }

    private void chooseSourceOrPlay(Item item) {
        List<Item> alternatives = findAlternatives(item);
        if (alternatives.size() > 1 && Item.LIVE.equals(item.type)) {
            showSourceDialog(item, alternatives);
        } else {
            triedUrls.clear();
            playInline(item);
        }
    }

    private void showSourceDialog(Item item) {
        showSourceDialog(item, findAlternatives(item));
    }

    private void showSourceDialog(Item item, List<Item> alternatives) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(16), dp(18), dp(12));
        content.setBackgroundColor(BG);
        TextView title = new TextView(this);
        title.setText("Pilihan Sumber Siaran");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        content.addView(title);
        TextView subtitle = new TextView(this);
        subtitle.setText(baseTitle(item.title));
        subtitle.setTextColor(GOLD);
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        content.addView(subtitle);

        ScrollView scroll = new ScrollView(this);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        content.addView(scroll);

        AlertDialog dialog = new AlertDialog.Builder(this).setView(content).create();
        for (Item alternative : alternatives) {
            boolean current = playingItem != null && playingItem.url.equals(alternative.url);
            TextView row = new TextView(this);
            row.setText(sourceLabel(alternative) + "\n" + alternative.title
                    + " \u2022 " + alternative.group);
            row.setTextColor(current ? Color.BLACK : Color.WHITE);
            row.setTextSize(15);
            row.setPadding(dp(16), dp(13), dp(16), dp(13));
            row.setBackground(rounded(current ? YELLOW : SURFACE, 12,
                    current ? Color.TRANSPARENT : BORDER, current ? 0 : 1));
            row.setClickable(true);
            row.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                triedUrls.clear();
                playInline(alternative);
            });
            rows.addView(row);
        }
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        }
        dialog.show();
    }

    // ---------- Video langsung di area player ----------

    private void setPreview(Item item) {
        selectedItem = item;
        playerTitle.setText(item.title);
        String label = Item.LIVE.equals(item.type) ? "LIVE"
                : Item.SERIES.equals(item.type) ? "SERIES" : "FILM";
        playerGroup.setText(item.group
                + (item.source.isEmpty() ? "" : " \u2022 " + item.source)
                + " \u2022 " + label);
        if (playingItem == null) {
            playerLogo.setVisibility(View.VISIBLE);
            playerLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            playerLogo.setBackground(placeholder(item.title));
            loadImage(item.logo, playerLogo);
        }
    }

    private void toggleInlinePlay() {
        if (exoPlayer != null && playingItem != null) {
            if (exoPlayer.isPlaying()) {
                exoPlayer.pause();
                playerPlay.setText("\u25B6  Tonton");
            } else {
                exoPlayer.play();
                playerPlay.setText("\u275A\u275A  Jeda");
            }
        } else if (selectedItem != null) {
            chooseSourceOrPlay(selectedItem);
        } else {
            Toast.makeText(this, "Playlist masih dimuat dari GitHub...", Toast.LENGTH_SHORT).show();
        }
    }

    private void playInline(Item item) {
        selectedItem = item;
        playingItem = item;
        triedUrls.add(item.url);
        addHistory(item);
        setPreview(item);
        releasePlayer();
        exoPlayer = KepretPlayer.create(this, item);
        playerVideo.setPlayer(exoPlayer);
        playerVideo.setVisibility(View.VISIBLE);
        playerLogo.setVisibility(View.GONE);
        playerShade.setVisibility(View.GONE);
        playerPlay.setText("\u275A\u275A  Jeda");
        playerGroup.setText("Memuat siaran " + sourceLabel(item) + "...");
        exoPlayer.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) {
                if (playingItem != item) return;
                if (state == Player.STATE_READY) {
                    playerGroup.setText(item.group + " \u2022 " + sourceLabel(item));
                } else if (state == Player.STATE_BUFFERING) {
                    playerGroup.setText("Memuat siaran " + sourceLabel(item) + "...");
                } else if (state == Player.STATE_ENDED) {
                    playerPlay.setText("\u25B6  Tonton");
                }
            }

            @Override public void onPlayerError(PlaybackException error) {
                if (playingItem == item) handleInlineError(item);
            }
        });
        exoPlayer.setPlayWhenReady(true);
        exoPlayer.prepare();
    }

    private void handleInlineError(Item failed) {
        for (Item alternative : findAlternatives(failed)) {
            if (!triedUrls.contains(alternative.url)) {
                Toast.makeText(this, "Sumber " + sourceLabel(failed)
                        + " gagal, mencoba " + sourceLabel(alternative) + "...",
                        Toast.LENGTH_LONG).show();
                playInline(alternative);
                return;
            }
        }
        Toast.makeText(this, "Gagal memutar " + failed.title
                + ". Coba pilihan sumber lain.", Toast.LENGTH_LONG).show();
        releasePlayer();
        playingItem = null;
        playerVideo.setVisibility(View.GONE);
        playerShade.setVisibility(View.VISIBLE);
        playerPlay.setText("\u25B6  Tonton");
        setPreview(failed);
    }

    private void releasePlayer() {
        if (exoPlayer != null) {
            exoPlayer.release();
            exoPlayer = null;
        }
        if (playerVideo != null) playerVideo.setPlayer(null);
    }

    private void addHistory(Item item) {
        history.removeIf(h -> h.url.equals(item.url));
        history.add(0, item);
        while (history.size() > 30) history.remove(history.size() - 1);
        saveHistory();
    }

    private void openFullscreen(Item item) {
        if (exoPlayer != null) exoPlayer.pause();
        Intent intent = new Intent(this, PlayerActivity.class);
        putItemExtras(intent, "", item);
        for (Item alternative : findAlternatives(item)) {
            if (!alternative.url.equals(item.url)) {
                putItemExtras(intent, "fallback_", alternative);
                break;
            }
        }
        startActivity(intent);
    }

    private void putItemExtras(Intent intent, String prefix, Item item) {
        intent.putExtra(prefix + "title", item.title);
        intent.putExtra(prefix + "group", item.group);
        intent.putExtra(prefix + "logo", item.logo);
        intent.putExtra(prefix + "url", item.url);
        intent.putExtra(prefix + "type", item.type);
        intent.putExtra(prefix + "source", item.source);
        intent.putExtra(prefix + "referrer", item.referrer);
        intent.putExtra(prefix + "userAgent", item.userAgent);
        intent.putExtra(prefix + "origin", item.origin);
        intent.putExtra(prefix + "licenseKey", item.licenseKey);
    }

    private void toggleFavorite(Item item, int position) {
        if (!favorites.remove(item.url)) favorites.add(item.url);
        prefs.edit().putStringSet("favorites", new HashSet<>(favorites)).apply();
        rebuildChips();
        if ("FAVORIT".equals(selectedChip)) renderList(false);
        else if (position >= 0) itemAdapter.notifyItemChanged(position);
    }

    private void loadFavoritesAndHistory() {
        favorites.addAll(prefs.getStringSet("favorites", new HashSet<>()));
        String saved = prefs.getString("history", "");
        if (saved != null && !saved.isEmpty()) {
            for (String line : saved.split("\n")) {
                Item item = Item.decode(line);
                if (item != null) history.add(item);
            }
        }
    }

    private void saveHistory() {
        StringBuilder sb = new StringBuilder();
        for (Item item : history) sb.append(item.encode()).append('\n');
        prefs.edit().putString("history", sb.toString()).apply();
    }

    // ---------- Pengaturan ----------

    private void toggleSettings() {
        if (settingsScroll.getVisibility() == View.VISIBLE) {
            settingsScroll.setVisibility(View.GONE);
        } else {
            buildSettings();
            settingsScroll.setVisibility(View.VISIBLE);
        }
    }

    private void buildSettings() {
        settingsContent.removeAllViews();
        TextView title = new TextView(this);
        title.setText("Pengaturan");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        settingsContent.addView(title);

        long last = prefs.getLong("last_loaded", 0);
        String lastText = last == 0 ? "belum pernah"
                : new SimpleDateFormat("dd MMM yyyy HH:mm", new Locale("id", "ID"))
                        .format(new Date(last));
        TextView info = new TextView(this);
        info.setText("Semua playlist dari logs dimuat otomatis dari GitHub, tanpa login "
                + "dan tanpa input manual. Video diputar langsung di area player; "
                + "klik channel untuk Pilihan Sumber Siaran.\n"
                + "TV LOKAL: " + lokalItems.size()
                + " \u2022 TV SPORT: " + sportItems.size()
                + " \u2022 TV MOVIE: " + movieItems.size()
                + "\nLIVE EVENT: " + eventItems.size()
                + " \u2022 TV SPORT PREMIUM: " + premiumItems.size()
                + "\nTerakhir dimuat: " + lastText);
        info.setTextColor(MUTED);
        info.setTextSize(14);
        info.setPadding(0, dp(10), 0, dp(16));
        settingsContent.addView(info);

        settingsContent.addView(settingButton("\u27F3  Muat ulang semua playlist dari GitHub", v -> {
            settingsScroll.setVisibility(View.GONE);
            loadPlaylists(true);
        }));
        settingsContent.addView(settingSwitch("Putar otomatis saat konten dipilih", "autoplay", true, null));
        settingsContent.addView(settingSwitch("Sembunyikan konten dewasa", "hide_adult", true,
                () -> renderList(false)));
        settingsContent.addView(settingButton("Hapus riwayat tontonan", v -> {
            history.clear();
            saveHistory();
            rebuildChips();
            Toast.makeText(this, "Riwayat dihapus", Toast.LENGTH_SHORT).show();
        }));
        settingsContent.addView(settingButton("Hapus semua favorit", v -> {
            favorites.clear();
            prefs.edit().putStringSet("favorites", new HashSet<>()).apply();
            Toast.makeText(this, "Favorit dihapus", Toast.LENGTH_SHORT).show();
        }));

        TextView about = new TextView(this);
        about.setText("Kepret TV 1.1.1 \u2022 RecyclerView \u2022 ExoPlayer \u2022 tanpa login");
        about.setTextColor(MUTED);
        about.setTextSize(13);
        about.setPadding(0, dp(18), 0, dp(24));
        settingsContent.addView(about);
    }

    private TextView settingButton(String text, View.OnClickListener listener) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(15);
        button.setPadding(dp(16), dp(14), dp(16), dp(14));
        button.setBackground(rounded(SURFACE, 12, BORDER, 1));
        button.setClickable(true);
        button.setFocusable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        button.setLayoutParams(lp);
        button.setOnClickListener(listener);
        return button;
    }

    private Switch settingSwitch(String text, String key, boolean def, Runnable onChange) {
        Switch sw = new Switch(this);
        sw.setText(text);
        sw.setTextColor(Color.WHITE);
        sw.setTextSize(15);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setPadding(dp(4), dp(12), dp(4), dp(12));
        sw.setOnCheckedChangeListener((v, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            if (onChange != null) onChange.run();
        });
        return sw;
    }

    // ---------- Gambar: cache terbatas + downsampling ----------

    private void loadImage(String url, ImageView imageView) {
        imageView.setTag(url);
        imageView.setImageDrawable(null);
        if (url == null || url.isEmpty()) return;
        Bitmap cached = logoCache.get(url);
        if (cached != null) {
            imageView.setImageBitmap(cached);
            return;
        }
        IMAGE_EXECUTOR.execute(() -> {
            if (!url.equals(imageView.getTag())) return;
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("User-Agent", "KepretTV/1.1.1");
                byte[] bytes;
                try (InputStream in = conn.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int n;
                    while ((n = in.read(buffer)) > 0) {
                        out.write(buffer, 0, n);
                        if (out.size() > 3 * 1024 * 1024) return;
                    }
                    bytes = out.toByteArray();
                } finally {
                    conn.disconnect();
                }
                Bitmap bitmap = decodeSampled(bytes, 384);
                if (bitmap == null) return;
                logoCache.put(url, bitmap);
                mainHandler.post(() -> {
                    if (url.equals(imageView.getTag())) imageView.setImageBitmap(bitmap);
                });
            } catch (Exception ignored) {}
        });
    }

    private Bitmap decodeSampled(byte[] bytes, int maxDimension) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        int sample = 1;
        while (bounds.outWidth / sample > maxDimension * 2
                || bounds.outHeight / sample > maxDimension * 2) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private GradientDrawable placeholder(String title) {
        int[][] pairs = {
                {Color.parseColor("#1D4ED8"), Color.parseColor("#0B1226")},
                {Color.parseColor("#7C2D12"), Color.parseColor("#1F0A05")},
                {Color.parseColor("#065F46"), Color.parseColor("#04150F")},
                {Color.parseColor("#6D28D9"), Color.parseColor("#150826")},
                {Color.parseColor("#9D174D"), Color.parseColor("#1D0510")}};
        int[] pair = pairs[Math.abs(title.hashCode()) % pairs.length];
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, pair);
        drawable.setCornerRadius(dp(10));
        return drawable;
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) drawable.setStroke(dp(strokeDp), strokeColor);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ---------- Adapter chip kategori ----------

    private class ChipAdapter extends RecyclerView.Adapter<ChipAdapter.Holder> {
        class Holder extends RecyclerView.ViewHolder {
            final TextView text;
            Holder(View view) {
                super(view);
                text = (TextView) view;
            }
        }

        @Override public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_chip, parent, false);
            return new Holder(view);
        }

        @Override public void onBindViewHolder(Holder holder, int position) {
            String label = chips.get(position);
            boolean active = label.equals(selectedChip);
            holder.text.setText(label);
            holder.text.setTextColor(active ? Color.BLACK : Color.WHITE);
            holder.text.setBackground(active
                    ? rounded(YELLOW, 20, Color.TRANSPARENT, 0)
                    : rounded(SURFACE, 20, BORDER, 1));
            holder.itemView.setOnClickListener(v -> selectChip(label));
            holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) v.setBackground(rounded(active ? YELLOW : SURFACE, 20, GOLD, 2));
                else v.setBackground(active ? rounded(YELLOW, 20, Color.TRANSPARENT, 0)
                        : rounded(SURFACE, 20, BORDER, 1));
            });
        }

        @Override public int getItemCount() {
            return chips.size();
        }
    }

    // ---------- Adapter grid channel/film ----------

    private class ItemAdapter extends RecyclerView.Adapter<ItemAdapter.Holder> {
        class Holder extends RecyclerView.ViewHolder {
            final ImageView logo;
            final TextView badge;
            final TextView heart;
            final TextView title;
            final TextView group;
            Holder(View view) {
                super(view);
                logo = view.findViewById(R.id.imgLogo);
                badge = view.findViewById(R.id.tvBadge);
                heart = view.findViewById(R.id.tvHeart);
                title = view.findViewById(R.id.tvTitle);
                group = view.findViewById(R.id.tvGroup);
            }
        }

        @Override public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_channel, parent, false);
            return new Holder(view);
        }

        @Override public void onBindViewHolder(Holder holder, int position) {
            Item item = displayed.get(position);
            holder.title.setText(item.title);
            holder.group.setText(item.group);
            boolean live = Item.LIVE.equals(item.type);
            holder.badge.setText(live ? "LIVE" : Item.SERIES.equals(item.type) ? "SERIES" : "FILM");
            holder.badge.setBackground(rounded(
                    live ? RED : Color.parseColor("#1D4ED8"), 6, Color.TRANSPARENT, 0));
            boolean favorite = favorites.contains(item.url);
            holder.heart.setText(favorite ? "\u2764" : "\u2661");
            holder.heart.setTextColor(favorite ? RED : MUTED);
            holder.heart.setOnClickListener(v ->
                    toggleFavorite(item, holder.getBindingAdapterPosition()));
            int pad = dp(10);
            holder.logo.setPadding(pad, pad, pad, pad);
            holder.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            holder.logo.setBackground(placeholder(item.title));
            loadImage(item.logo, holder.logo);
            holder.itemView.setContentDescription(item.title);
            holder.itemView.setBackground(cardBackground(holder.itemView.hasFocus()));
            holder.itemView.setScaleX(1f);
            holder.itemView.setScaleY(1f);
            holder.itemView.setOnClickListener(v -> {
                setPreview(item);
                chooseSourceOrPlay(item);
            });
            holder.itemView.setOnLongClickListener(v -> {
                toggleFavorite(item, holder.getBindingAdapterPosition());
                return true;
            });
            holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                v.setBackground(cardBackground(hasFocus));
                v.setScaleX(hasFocus ? 1.03f : 1f);
                v.setScaleY(hasFocus ? 1.03f : 1f);
                if (hasFocus && playingItem == null) setPreview(item);
            });
        }

        private GradientDrawable cardBackground(boolean focused) {
            return rounded(CARD, 14, focused ? GOLD : BORDER, focused ? 2 : 1);
        }

        @Override public void onViewRecycled(Holder holder) {
            holder.logo.setTag(null);
            holder.logo.setImageDrawable(null);
            super.onViewRecycled(holder);
        }

        @Override public int getItemCount() {
            return displayed.size();
        }
    }
}
