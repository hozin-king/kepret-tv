package com.kepret.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Player layar penuh Kepret TV (ExoPlayer): video di tengah, label kuning kategori
 * (mis. LIVE EVENT), kontrol kunci, suara, -10 detik, pause kuning besar, +10 detik,
 * layar penuh/putar, PiP, dan HQ untuk Pengaturan Pemutar (Resolusi, Audio, Subtitle,
 * Rasio Aspek). Header stream playlist dikirim, HLS/DASH/Widevine didukung, dan
 * sumber cadangan dicoba otomatis bila sumber utama gagal.
 */
public class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView playerView;
    private ProgressBar spinner;
    private LinearLayout controls;
    private LinearLayout topBar;
    private TextView playButton;
    private TextView lockButton;
    private TextView volumeButton;
    private TextView timeLabel;
    private SeekBar seekBar;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable loadWatchdog;
    private String lastError = "";
    private boolean controlsVisible = true;
    private boolean controlsLocked;
    private boolean muted;
    private boolean isLive = true;
    private boolean errorShown;
    private Item currentItem;
    private final List<Item> fallbackItems = new ArrayList<>();
    private int playbackGeneration;
    private final Set<String> triedUrls = new HashSet<>();

    private final Runnable hideControls = () -> setControlsVisible(false);
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("kepret", MODE_PRIVATE);
        currentItem = itemFromExtras("");
        String fallbacks = extra("fallbacks", "");
        if (!fallbacks.isEmpty()) {
            for (String line : fallbacks.split("\n")) {
                Item alt = Item.decode(line);
                if (alt != null && alt.url != null && !alt.url.isEmpty()) fallbackItems.add(alt);
            }
        }
        isLive = !Item.MOVIE.equals(currentItem.type);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        playerView = new PlayerView(this);
        playerView.setUseController(false);
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        PlayerSettings.applyAspect(this, playerView);
        root.addView(playerView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        spinner = new ProgressBar(this);
        FrameLayout.LayoutParams spinnerParams = new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER);
        root.addView(spinner, spinnerParams);

        topBar = buildTopBar();
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        root.addView(topBar, topParams);

        controls = buildControls();
        FrameLayout.LayoutParams controlParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(controls, controlParams);

        root.setOnClickListener(v -> {
            if (controlsLocked) return;
            setControlsVisible(!controlsVisible);
            if (controlsVisible) scheduleHide();
        });
        setContentView(root);
        startPlayback(currentItem);
        scheduleHide();
        handler.post(ticker);
    }

    private Item itemFromExtras(String prefix) {
        Item item = new Item(extra(prefix + "title", prefix.isEmpty() ? "Kepret TV" : ""), extra(prefix + "group", ""), extra(prefix + "logo", ""), extra(prefix + "url", ""), extra(prefix + "type", "LIVE"), extra(prefix + "source", "")); item.referrer = extra(prefix + "referrer", ""); item.userAgent = extra(prefix + "userAgent", ""); item.origin = extra(prefix + "origin", ""); item.licenseKey = extra(prefix + "licenseKey", ""); item.licenseType = extra(prefix + "licenseType", ""); item.manifestType = extra(prefix + "manifestType", ""); item.extraHeaders = extra(prefix + "extraHeaders", "");
        
        
        
        
        
        
        
        
        
        return item;
    }

    private String extra(String key, String fallback) {
        String value = getIntent().getStringExtra(key);
        return value == null ? fallback : value;
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(12), dp(14), dp(12));
        bar.setBackgroundColor(Color.TRANSPARENT);

        TextView back = iconButton("\u2190");
        back.setOnClickListener(v -> finish());
        bar.addView(back);

        String badgeText = currentItem.source == null || currentItem.source.isEmpty()
                ? (isLive ? "LIVE" : "FILM")
                : (currentItem.group == null || currentItem.group.isEmpty() ? currentItem.source : currentItem.source + " | " + currentItem.group).toUpperCase(Locale.ROOT);
        TextView badge = new TextView(this);
        badge.setText(badgeText);
        badge.setTextColor(Color.rgb(17, 17, 17));
        badge.setTextSize(12);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable badgeBg = new GradientDrawable(); badgeBg.setColor(Color.rgb(255, 196, 0)); badgeBg.setCornerRadius(dp(12)); badge.setBackground(badgeBg);
        badge.setPadding(dp(10), dp(3), dp(10), dp(3));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeParams.setMargins(dp(10), 0, 0, 0);
        bar.addView(badge, badgeParams);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMargins(dp(12), 0, dp(8), 0);
        TextView title = new TextView(this);
        title.setText(currentItem.title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(1);
        titles.addView(title);
        TextView group = new TextView(this);
        group.setText(currentItem.group.isEmpty() ? currentItem.source : currentItem.group + "  \u2022  " + currentItem.source);
        group.setTextColor(Color.rgb(255, 196, 0));
        group.setTextSize(13);
        group.setMaxLines(1);
        titles.addView(group);
        bar.addView(titles, titleParams);

        TextView favorite = iconButton(isFavorite() ? "\u2605" : "\u2606");
        favorite.setOnClickListener(v -> {
            toggleFavorite();
            favorite.setText(isFavorite() ? "\u2605" : "\u2606");
        });
        bar.addView(favorite);
        return bar;
    }

    private LinearLayout buildControls() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(10), dp(10), dp(14));
        GradientDrawable controlsBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.TRANSPARENT, Color.argb(204, 0, 0, 0)}); box.setBackground(controlsBg);

        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setOrientation(LinearLayout.HORIZONTAL);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);
        seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar bar) { handler.removeCallbacks(hideControls); }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (player != null && player.getDuration() > 0) {
                    player.seekTo(player.getDuration() * bar.getProgress() / 1000);
                }
                scheduleHide();
            }
        });
        seekRow.addView(seekBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        timeLabel = new TextView(this);
        timeLabel.setText(isLive ? "LIVE" : "0:00");
        timeLabel.setTextColor(Color.WHITE);
        timeLabel.setPadding(dp(10), 0, 0, 0);
        seekRow.addView(timeLabel);
        box.addView(seekRow);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, 0);

        lockButton = controlButton("\uD83D\uDD13");
        lockButton.setOnClickListener(v -> toggleLock());
        row.addView(lockButton);

        volumeButton = controlButton("\uD83D\uDD0A");
        volumeButton.setOnClickListener(v -> toggleMute());
        row.addView(volumeButton);

        TextView back10 = controlButton("\u23EE");
        back10.setOnClickListener(v -> seekBy(-10000));
        row.addView(back10);

        playButton = new TextView(this);
        playButton.setText("\u275A\u275A");
        playButton.setTextColor(Color.rgb(17, 17, 17));
        playButton.setTextSize(24);
        playButton.setTypeface(Typeface.DEFAULT_BOLD);
        playButton.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.rgb(255, 196, 0));
        playButton.setBackground(circle);
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(dp(56), dp(56));
        playParams.setMargins(dp(4), 0, dp(4), 0);
        playButton.setOnClickListener(v -> togglePlay());
        row.addView(playButton, playParams);

        TextView forward10 = controlButton("\u23ED");
        forward10.setOnClickListener(v -> seekBy(10000));
        row.addView(forward10);

        TextView rotate = controlButton("\u26F6");
        rotate.setOnClickListener(v -> toggleOrientation());
        row.addView(rotate);

        TextView pip = controlButton("PiP");
        pip.setOnClickListener(v -> enterPip());
        row.addView(pip);

        TextView quality = controlButton("HQ");
        quality.setOnClickListener(v -> PlayerSettings.show(this, player, playerView));
        row.addView(quality);

        box.addView(row);
        return box;
    }

    private TextView iconButton(String text) {
        TextView button = textButton(text);
        button.setTextSize(20);
        return button;
    }

    private TextView controlButton(String text) {
        TextView button = textButton(text);
        button.setTextSize(18);
        button.setIncludeFontPadding(false);
        button.setMaxLines(1);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1f);
        params.setMargins(dp(2), 0, dp(2), 0);
        button.setLayoutParams(params);
        return button;
    }

    private TextView textButton(String text) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setStroke(dp(1), Color.argb(51, 255, 255, 255));
        background.setColor(Color.argb(153, 0, 0, 0));
        button.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(50), dp(50));
        params.setMargins(dp(3), 0, dp(3), 0);
        button.setLayoutParams(params);
        button.setFocusable(true);
        return button;
    }

    private void toggleLock() {
        controlsLocked = !controlsLocked;
        lockButton.setText(controlsLocked ? "\uD83D\uDD12" : "\uD83D\uDD13");
        Toast.makeText(this, controlsLocked ? "Kontrol dikunci" : "Kontrol dibuka", Toast.LENGTH_SHORT).show();
        if (controlsLocked) setControlsVisible(true);
        else scheduleHide();
    }

    private void toggleMute() {
        muted = !muted;
        if (player != null) player.setVolume(muted ? 0f : 1f);
        volumeButton.setText(muted ? "\uD83D\uDD07" : "\uD83D\uDD0A");
        Toast.makeText(this, muted ? "Suara dimatikan" : "Suara dinyalakan", Toast.LENGTH_SHORT).show();
    }

    private void startPlayback(Item item) {
        currentItem = item;
        triedUrls.add(item.url + "|" + item.licenseKey);
        errorShown = false;
        spinner.setVisibility(View.VISIBLE);
        final int generation = ++playbackGeneration;
        if (player != null) player.release();
        player = KepretPlayer.create(this, item);
        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) {
                if (generation != playbackGeneration) return;
                spinner.setVisibility(state == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
                if (state == Player.STATE_READY && !isLive) restorePosition();
            }
            @Override public void onIsPlayingChanged(boolean isPlaying) {
                if (generation == playbackGeneration) {
                    playButton.setText(isPlaying ? "\u275A\u275A" : "\u25B6");
                }
            }
            @Override public void onPlayerError(PlaybackException error) {
                if (generation != playbackGeneration) return;
                lastError = error.getErrorCodeName();
                spinner.setVisibility(View.GONE);
                tryFallbackOrShowError();
            }
        });
        playerView.setPlayer(player);
        player.setVolume(muted ? 0f : 1f);
        PlayerSettings.applyAspect(this, playerView);
        player.play();
        armLoadWatchdog(item);
    }

    /** Bila 12 detik belum READY, jangan spinner selamanya: fallback / error jelas. */ belum READY, jangan spinner selamanya: fallback / error jelas. */
    private void armLoadWatchdog(Item item) {
        if (loadWatchdog != null) handler.removeCallbacks(loadWatchdog);
        final String url = item.url;
        loadWatchdog = () -> {
            if (player != null && currentItem != null && url.equals(currentItem.url)
                    && player.getPlaybackState() != Player.STATE_READY) {
                lastError = "Waktu muat habis (12 detik)";
                spinner.setVisibility(View.GONE);
                tryFallbackOrShowError();
            }
        };
        handler.postDelayed(loadWatchdog, 12000);
    }

    private void tryFallbackOrShowError() {
        if (loadWatchdog != null) handler.removeCallbacks(loadWatchdog);
        for (Item alt : fallbackItems) {
            if (!triedUrls.contains(alt.url + "|" + alt.licenseKey)) {
                Toast.makeText(this, "Sumber gagal, mencoba sumber cadangan...", Toast.LENGTH_SHORT).show();
                startPlayback(alt);
                return;
            }
        }
        if (errorShown || isFinishing()) return;
        errorShown = true;
        new AlertDialog.Builder(this)
                .setTitle("Gagal memutar")
                .setMessage("Siaran tidak bisa diputar saat ini. Server sumber mungkin sedang sibuk atau dibatasi. Coba lagi, atau coba channel lain." + (lastError.isEmpty() ? "" : "\n\nDetail: " + lastError))
                .setPositiveButton("Coba Lagi", (dialog, which) -> {
                    triedUrls.clear();
                    startPlayback(currentItem);
                })
                .setNegativeButton("Kembali", (dialog, which) -> finish())
                .show();
    }

    private void restorePosition() {
        long saved = prefs.getLong("pos_" + currentItem.url, 0);
        if (saved > 5000 && player.getDuration() > saved + 5000 && player.getCurrentPosition() < 2000) {
            player.seekTo(saved);
        }
    }

    private void savePosition() {
        if (!isLive && player != null && player.getCurrentPosition() > 0) {
            prefs.edit().putLong("pos_" + currentItem.url, player.getCurrentPosition()).apply();
        }
    }

    private void togglePlay() {
        if (player == null) return;
        if (player.isPlaying()) player.pause(); else player.play();
        scheduleHide();
    }

    private void seekBy(long deltaMs) {
        if (player == null) return;
        long target = Math.max(0, player.getCurrentPosition() + deltaMs);
        if (player.getDuration() > 0) target = Math.min(target, player.getDuration());
        player.seekTo(target);
        scheduleHide();
    }

    private void toggleOrientation() {
        int orientation = getResources().getConfiguration().orientation;
        setRequestedOrientation(orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        scheduleHide();
    }

    private void enterPip() {
        try {
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9)).build();
            enterPictureInPictureMode(params);
        } catch (Exception e) {
            Toast.makeText(this, "PiP tidak didukung di perangkat ini", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isFavorite() {
        String saved = prefs.getString("favorites", "");
        if (saved == null || saved.isEmpty()) return false;
        for (String url : saved.split("\\n")) if (url.equals(currentItem.url)) return true;
        return false;
    }

    private void toggleFavorite() {
        Set<String> favorites = new HashSet<>();
        String saved = prefs.getString("favorites", "");
        if (saved != null && !saved.isEmpty()) {
            for (String url : saved.split("\\n")) favorites.add(url);
        }
        if (favorites.contains(currentItem.url)) favorites.remove(currentItem.url);
        else favorites.add(currentItem.url);
        prefs.edit().putString("favorites", String.join("\n", favorites)).apply();
        Toast.makeText(this, isFavorite() ? "Ditambah ke favorit" : "Dihapus dari favorit", Toast.LENGTH_SHORT).show();
    }

    private void updateProgress() {
        if (player == null) return;
        long duration = player.getDuration();
        long position = player.getCurrentPosition();
        if (duration > 0) {
            seekBar.setProgress((int) (1000 * position / duration));
            timeLabel.setText(formatTime(position) + " / " + formatTime(duration));
        } else {
            seekBar.setProgress(0);
            timeLabel.setText(isLive ? "LIVE" : formatTime(position));
        }
    }

    private String formatTime(long ms) {
        long seconds = Math.max(0, ms / 1000);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        if (hours > 0) return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs);
        return String.format(Locale.US, "%d:%02d", minutes, secs);
    }

    private void setControlsVisible(boolean visible) {
        controlsVisible = visible;
        controls.setVisibility(visible ? View.VISIBLE : View.GONE);
        topBar.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void scheduleHide() {
        handler.removeCallbacks(hideControls);
        if (!controlsLocked) handler.postDelayed(hideControls, 4000);
    }

    @Override protected void onPause() {
        super.onPause();
        savePosition();
        if (player != null && !isInPictureInPictureMode()) player.pause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
