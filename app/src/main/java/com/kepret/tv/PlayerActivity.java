package com.kepret.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import android.widget.VideoView;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Pemutar Kepret TV: HLS/MP4, kontrol, seek, favorit, PiP, putar layar, lanjut posisi. */
public class PlayerActivity extends Activity {
    private VideoView video;
    private ProgressBar buffering;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private TextView playBtn;
    private TextView timeText;
    private TextView favBtn;
    private SeekBar seekBar;
    private String title = "";
    private String url = "";
    private String type = Item.LIVE;
    private boolean controlsVisible = true;
    private boolean seeking = false;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("kepret_tv", MODE_PRIVATE);
        title = getIntent().getStringExtra("title");
        String group = getIntent().getStringExtra("group");
        url = getIntent().getStringExtra("url");
        type = getIntent().getStringExtra("type");
        if (title == null) title = "Kepret TV";
        if (url == null) url = "";
        if (type == null) type = Item.LIVE;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new VideoView(this);
        FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        vlp.gravity = Gravity.CENTER;
        video.setLayoutParams(vlp);
        root.addView(video);

        buffering = new ProgressBar(this);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(56), dp(56));
        plp.gravity = Gravity.CENTER;
        buffering.setLayoutParams(plp);
        root.addView(buffering);

        playBtn = text("\u25B6", 30, Color.WHITE, true);
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setBackground(circle(Color.argb(170, 255, 107, 0)));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(72), dp(72));
        blp.gravity = Gravity.CENTER;
        playBtn.setLayoutParams(blp);
        playBtn.setVisibility(View.GONE);
        playBtn.setOnClickListener(v -> togglePlay());
        root.addView(playBtn);

        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.argb(150, 0, 0, 0));
        topBar.setPadding(dp(8), dp(10), dp(8), dp(10));
        TextView back = text("\u2190", 24, Color.WHITE, true);
        back.setPadding(dp(10), dp(4), dp(10), dp(4));
        back.setOnClickListener(v -> finish());
        topBar.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView titleView = text(title, 17, Color.WHITE, true);
        titleView.setSingleLine(true);
        titles.addView(titleView);
        titles.addView(text((group == null ? "" : group) + (type.equals(Item.LIVE) ? " \u00B7 \u25CF LIVE" : ""), 12, Color.parseColor("#FFB37A"), false));
        topBar.addView(titles);
        favBtn = text(isFavorite() ? "\u2764" : "\u2661", 24, Color.WHITE, false);
        favBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        favBtn.setOnClickListener(v -> toggleFavorite());
        topBar.addView(favBtn);
        TextView pip = text("PiP", 15, Color.WHITE, true);
        pip.setPadding(dp(10), dp(6), dp(10), dp(6));
        pip.setOnClickListener(v -> enterPip());
        topBar.addView(pip);
        TextView rotate = text("\u26F6", 22, Color.WHITE, true);
        rotate.setPadding(dp(10), dp(4), dp(10), dp(4));
        rotate.setOnClickListener(v -> toggleOrientation());
        topBar.addView(rotate);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.TOP;
        topBar.setLayoutParams(tlp);
        root.addView(topBar);

        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setBackgroundColor(Color.argb(150, 0, 0, 0));
        bottomBar.setPadding(dp(16), dp(8), dp(16), dp(14));
        seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {}
            public void onStartTrackingTouch(SeekBar sb) { seeking = true; }
            public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                int duration = video.getDuration();
                if (duration > 0) video.seekTo(duration * sb.getProgress() / 1000);
            }
        });
        bottomBar.addView(seekBar);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView smallPlay = text("\u23EF Play/Pause", 15, Color.WHITE, true);
        smallPlay.setPadding(dp(4), dp(6), dp(14), dp(6));
        smallPlay.setOnClickListener(v -> togglePlay());
        row.addView(smallPlay);
        timeText = text("00:00 / 00:00", 13, Color.WHITE, false);
        timeText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(timeText);
        row.addView(text("Kepret TV", 13, Color.parseColor("#FF6B00"), true));
        bottomBar.addView(row);
        FrameLayout.LayoutParams botlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        botlp.gravity = Gravity.BOTTOM;
        bottomBar.setLayoutParams(botlp);
        root.addView(bottomBar);

        root.setOnClickListener(v -> setControlsVisible(!controlsVisible));
        setContentView(root);
        startPlayback();
    }

    private void startPlayback() {
        buffering.setVisibility(View.VISIBLE);
        video.setVideoURI(Uri.parse(url));
        video.setOnPreparedListener(mp -> {
            buffering.setVisibility(View.GONE);
            mp.setOnInfoListener((player, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) buffering.setVisibility(View.VISIBLE);
                if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) buffering.setVisibility(View.GONE);
                return true;
            });
            if (!type.equals(Item.LIVE)) {
                int saved = prefs.getInt("pos_" + url.hashCode(), 0);
                if (saved > 5000 && saved < video.getDuration() - 5000) video.seekTo(saved);
            }
            if (prefs.getBoolean("autoplay", true)) video.start();
            updatePlayButton();
        });
        video.setOnCompletionListener(mp -> {
            prefs.edit().remove("pos_" + url.hashCode()).apply();
            updatePlayButton();
        });
        video.setOnErrorListener((mp, what, extra) -> {
            buffering.setVisibility(View.GONE);
            new AlertDialog.Builder(this)
                    .setTitle("Gagal memutar")
                    .setMessage("Stream tidak dapat diputar. Periksa koneksi atau playlist kamu, lalu coba lagi.")
                    .setPositiveButton("Coba Lagi", (d, w) -> startPlayback())
                    .setNegativeButton("Kembali", (d, w) -> finish())
                    .show();
            return true;
        });
        video.requestFocus();
    }

    private void togglePlay() {
        if (video.isPlaying()) video.pause();
        else video.start();
        updatePlayButton();
    }

    private void updatePlayButton() {
        boolean playing = video.isPlaying();
        playBtn.setText(playing ? "\u23F8" : "\u25B6");
        playBtn.setVisibility(playing ? View.GONE : View.VISIBLE);
    }

    private void setControlsVisible(boolean visible) {
        controlsVisible = visible;
        topBar.setVisibility(visible ? View.VISIBLE : View.GONE);
        bottomBar.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!video.isPlaying()) playBtn.setVisibility(View.VISIBLE);
    }

    private void updateProgress() {
        try {
            int duration = video.getDuration();
            int position = video.getCurrentPosition();
            if (duration > 0 && !seeking) seekBar.setProgress(position * 1000 / duration);
            seekBar.setEnabled(duration > 0 && !type.equals(Item.LIVE));
            timeText.setText(format(position) + " / " + (type.equals(Item.LIVE) ? "LIVE" : format(Math.max(duration, 0))));
        } catch (Exception ignored) {}
    }

    private String format(int ms) {
        int total = ms / 1000;
        int h = total / 3600;
        int m = (total % 3600) / 60;
        int s = total % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    private boolean isFavorite() {
        return prefs.getStringSet("favorites", new HashSet<>()).contains(url);
    }

    private void toggleFavorite() {
        Set<String> favs = new HashSet<>(prefs.getStringSet("favorites", new HashSet<>()));
        if (favs.contains(url)) {
            favs.remove(url);
            Toast.makeText(this, "Dihapus dari favorit", Toast.LENGTH_SHORT).show();
        } else {
            favs.add(url);
            Toast.makeText(this, "Ditambah ke favorit", Toast.LENGTH_SHORT).show();
        }
        prefs.edit().putStringSet("favorites", favs).apply();
        favBtn.setText(isFavorite() ? "\u2764" : "\u2661");
    }

    private void enterPip() {
        try {
            enterPictureInPictureMode(new PictureInPictureParams.Builder().build());
        } catch (Exception e) {
            Toast.makeText(this, "PiP tidak didukung di perangkat ini", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleOrientation() {
        int current = getResources().getConfiguration().orientation;
        if (current == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        if (!type.equals(Item.LIVE) && video != null) {
            try { prefs.edit().putInt("pos_" + url.hashCode(), video.getCurrentPosition()).apply(); } catch (Exception ignored) {}
        }
        if (!isInPictureInPictureMode() && video != null && video.isPlaying()) video.pause();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(size);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
