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

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pemutar layar penuh Kepret TV: ExoPlayer HLS/DASH/Widevine dengan
 * header stream playlist (referrer/user-agent), kontrol, seek, favorit,
 * PiP, putar layar, lanjut posisi, dan fallback sumber cadangan
 * (mis. RCTI R+ gagal -> RCTI V+).
 */
public class PlayerActivity extends Activity {
    private PlayerView playerView;
    private ExoPlayer player;
    private ProgressBar buffering;
    private TextView titleView;
    private TextView groupView;
    private TextView timeView;
    private TextView playButton;
    private TextView favoriteButton;
    private SeekBar seekBar;
    private LinearLayout controls;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private String title = "Kepret TV";
    private String group = "";
    private String url = "";
    private String type = Item.LIVE;
    private boolean controlsVisible = true;
    private boolean userSeeking;
    private boolean fallbackTried;
    private boolean wasPlayingBeforePause;

    private final Runnable hideControls = () -> setControlsVisible(false);
    private final Runnable progressTick = new Runnable() {
        @Override public void run() {
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("kepret_tv", MODE_PRIVATE);
        title = value("title", "Kepret TV");
        group = value("group", "");
        url = value("url", "");
        type = value("type", Item.LIVE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildUi();
        startPlayback("");
        handler.post(progressTick);
        scheduleHideControls();
    }

    private String value(String key, String fallback) {
        String v = getIntent().getStringExtra(key);
        return v == null || v.isEmpty() ? fallback : v;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        playerView = new PlayerView(this);
        playerView.setUseController(false);
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        root.addView(playerView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buffering = new ProgressBar(this);
        FrameLayout.LayoutParams bufferingLp = new FrameLayout.LayoutParams(dp(56), dp(56));
        bufferingLp.gravity = Gravity.CENTER;
        root.addView(buffering, bufferingLp);

        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(18), dp(16), dp(18), dp(16));
        controls.setBackgroundColor(Color.parseColor("#66000000"));
        FrameLayout.LayoutParams controlsLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        controlsLp.gravity = Gravity.BOTTOM;
        root.addView(controls, controlsLp);

        titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(20);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setMaxLines(1);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        controls.addView(titleView);

        groupView = new TextView(this);
        groupView.setText(group + " \u2022 " + value("source", ""));
        groupView.setTextColor(Color.parseColor("#FFD400"));
        groupView.setTextSize(13);
        controls.addView(groupView);

        seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        controls.addView(seekBar);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar bar) { userSeeking = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                userSeeking = false;
                if (player != null && player.getDuration() > 0) {
                    player.seekTo(player.getDuration() * bar.getProgress() / 1000);
                }
            }
        });

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(row);

        playButton = controlButton("\u275A\u275A");
        playButton.setOnClickListener(v -> togglePlay());
        row.addView(playButton);

        TextView back10 = controlButton("-10");
        back10.setOnClickListener(v -> seekBy(-10000));
        row.addView(back10);

        TextView forward10 = controlButton("+10");
        forward10.setOnClickListener(v -> seekBy(10000));
        row.addView(forward10);

        timeView = new TextView(this);
        timeView.setTextColor(Color.WHITE);
        timeView.setTextSize(13);
        timeView.setPadding(dp(12), 0, dp(12), 0);
        row.addView(timeView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        favoriteButton = controlButton(isFavorite() ? "\u2764" : "\u2661");
        favoriteButton.setOnClickListener(v -> toggleFavorite());
        row.addView(favoriteButton);

        TextView pip = controlButton("PiP");
        pip.setOnClickListener(v -> enterPip());
        row.addView(pip);

        TextView rotate = controlButton("\u21BB");
        rotate.setOnClickListener(v -> toggleOrientation());
        row.addView(rotate);

        root.setOnClickListener(v -> {
            setControlsVisible(!controlsVisible);
            if (controlsVisible) scheduleHideControls();
        });
        setContentView(root);
    }

    private TextView controlButton(String text) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(16);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(14), dp(10), dp(14), dp(10));
        button.setBackground(rounded(Color.parseColor("#CC121A3D"), 20));
        button.setClickable(true);
        button.setFocusable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        button.setLayoutParams(lp);
        return button;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), Color.parseColor("#26325C"));
        return drawable;
    }

    private void startPlayback(String prefix) {
        releasePlayer();
        buffering.setVisibility(View.VISIBLE);
        String playUrl = prefix.isEmpty() ? url : value(prefix + "url", "");
        if (playUrl.isEmpty()) {
            showError();
            return;
        }
        player = KepretPlayer.create(this, playUrl,
                value(prefix + "referrer", ""), value(prefix + "userAgent", ""),
                value(prefix + "origin", ""), value(prefix + "licenseKey", ""));
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) {
                buffering.setVisibility(state == Player.STATE_BUFFERING
                        ? View.VISIBLE : View.GONE);
                if (state == Player.STATE_READY) restorePosition();
                updatePlayButton();
            }

            @Override public void onIsPlayingChanged(boolean isPlaying) {
                updatePlayButton();
            }

            @Override public void onPlayerError(PlaybackException error) {
                handleError(prefix);
            }
        });
        player.setPlayWhenReady(true);
        player.prepare();
        updatePlayButton();
    }

    private void handleError(String prefix) {
        buffering.setVisibility(View.GONE);
        if (prefix.isEmpty() && !fallbackTried
                && !value("fallback_url", "").isEmpty()) {
            fallbackTried = true;
            title = value("fallback_title", title);
            group = value("fallback_group", group);
            titleView.setText(title);
            groupView.setText(group + " \u2022 " + value("fallback_source", ""));
            Toast.makeText(this, "Sumber utama gagal, mencoba sumber cadangan "
                    + title + "...", Toast.LENGTH_LONG).show();
            startPlayback("fallback_");
            return;
        }
        showError();
    }

    private void showError() {
        buffering.setVisibility(View.GONE);
        new AlertDialog.Builder(this)
                .setTitle("Gagal memutar")
                .setMessage("Siaran " + title + " tidak dapat diputar. "
                        + "Coba lagi atau pilih sumber siaran lain.")
                .setPositiveButton("Coba Lagi", (dialog, which) -> {
                    fallbackTried = false;
                    startPlayback("");
                })
                .setNegativeButton("Kembali", (dialog, which) -> finish())
                .show();
    }

    private void restorePosition() {
        if (Item.LIVE.equals(type) || player == null) return;
        long saved = prefs.getLong("pos_" + url.hashCode(), 0);
        if (saved > 5000 && player.getCurrentPosition() < 1000) {
            player.seekTo(saved);
        }
    }

    private void savePosition() {
        if (player == null || Item.LIVE.equals(type)) return;
        prefs.edit().putLong("pos_" + url.hashCode(), player.getCurrentPosition()).apply();
    }

    private void togglePlay() {
        if (player == null) return;
        if (player.isPlaying()) player.pause();
        else player.play();
        updatePlayButton();
        scheduleHideControls();
    }

    private void updatePlayButton() {
        if (playButton != null) {
            playButton.setText(player != null && player.isPlaying() ? "\u275A\u275A" : "\u25B6");
        }
    }

    private void seekBy(long deltaMs) {
        if (player == null) return;
        long target = Math.max(0, player.getCurrentPosition() + deltaMs);
        if (player.getDuration() > 0) target = Math.min(target, player.getDuration());
        player.seekTo(target);
        scheduleHideControls();
    }

    private void updateProgress() {
        if (player == null) return;
        long duration = player.getDuration();
        long position = player.getCurrentPosition();
        if (!userSeeking && duration > 0) {
            seekBar.setProgress((int) (position * 1000 / duration));
        }
        timeView.setText(formatTime(position) + " / "
                + (duration > 0 ? formatTime(duration) : "LIVE"));
    }

    private String formatTime(long ms) {
        long totalSeconds = ms / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds);
    }

    private boolean isFavorite() {
        return prefs.getStringSet("favorites", new HashSet<>()).contains(url);
    }

    private void toggleFavorite() {
        Set<String> favorites = new HashSet<>(
                prefs.getStringSet("favorites", new HashSet<>()));
        if (!favorites.remove(url)) favorites.add(url);
        prefs.edit().putStringSet("favorites", favorites).apply();
        favoriteButton.setText(isFavorite() ? "\u2764" : "\u2661");
        scheduleHideControls();
    }

    private void enterPip() {
        try {
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9)).build();
            enterPictureInPictureMode(params);
        } catch (Exception e) {
            Toast.makeText(this, "PiP tidak didukung perangkat ini", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleOrientation() {
        int current = getResources().getConfiguration().orientation;
        setRequestedOrientation(current == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        scheduleHideControls();
    }

    private void setControlsVisible(boolean visible) {
        controlsVisible = visible;
        controls.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void scheduleHideControls() {
        handler.removeCallbacks(hideControls);
        handler.postDelayed(hideControls, 4000);
    }

    private void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
        if (playerView != null) playerView.setPlayer(null);
    }

    @Override protected void onPause() {
        super.onPause();
        savePosition();
        wasPlayingBeforePause = player != null && player.isPlaying();
        if (player != null && !isInPictureInPictureMode()) player.pause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (player != null && wasPlayingBeforePause) player.play();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        savePosition();
        releasePlayer();
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
