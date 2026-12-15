package com.kepret.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pengaturan Pemutar Kepret TV: modal gelap biru-hitam, tab Resolusi/Audio/Subtitle/Rasio Aspek. */
public final class PlayerSettings {
    private PlayerSettings() {}

    private static final int YELLOW = Color.rgb(255, 196, 0);
    private static final int PANEL = Color.rgb(7, 17, 31);
    private static final int CARD = Color.rgb(13, 27, 46);
    private static final int CARD_STROKE = Color.rgb(38, 64, 94);
    private static final String[] TAB_LABELS = {"RESOLUSI", "AUDIO", "SUBTITLE", "RASIO ASPEK"};
    private static final String[] ASPECT_LABELS = {
            "Sesuai (Fit)", "Isi Layar (Zoom)", "Regangkan (Fill)", "16:9", "4:3"
    };
    private static final int[] ASPECT_MODES = {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FILL,
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH,
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
    };

    public static void applyAspect(Activity activity, PlayerView playerView) {
        if (activity == null || playerView == null) return;
        int index = clampAspect(prefs(activity).getInt("aspect_mode", 0));
        playerView.setResizeMode(ASPECT_MODES[index]);
    }

    private static SharedPreferences prefs(Activity activity) {
        return activity.getSharedPreferences("kepret", Activity.MODE_PRIVATE);
    }

    private static int clampAspect(int index) {
        return index < 0 || index >= ASPECT_MODES.length ? 0 : index;
    }

    public static void show(Activity activity, ExoPlayer player, PlayerView playerView) {
        if (player == null) {
            Toast.makeText(activity, "Putar channel dulu untuk membuka Pengaturan Pemutar", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 18));
        root.setBackground(rounded(activity, PANEL, YELLOW, 22, 1));

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView gear = new TextView(activity);
        gear.setText("\u2699");
        gear.setTextColor(Color.rgb(17, 17, 17));
        gear.setTextSize(20);
        gear.setGravity(Gravity.CENTER);
        gear.setBackground(rounded(activity, YELLOW, YELLOW, 20, 0));
        header.addView(gear, new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 40)));
        TextView title = new TextView(activity);
        title.setText("PENGATURAN PEMUTAR");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.leftMargin = dp(activity, 12);
        header.addView(title, titleLp);
        root.addView(header);

        HorizontalScrollView tabScroll = new HorizontalScrollView(activity);
        tabScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setPadding(0, dp(activity, 14), 0, dp(activity, 6));
        tabScroll.addView(tabRow);
        root.addView(tabScroll);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout options = new LinearLayout(activity);
        options.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(options);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        AlertDialog dialog = new AlertDialog.Builder(activity).setView(root).create();
        Button close = new Button(activity);
        close.setText("Tutup");
        close.setAllCaps(false);
        close.setTextColor(Color.rgb(17, 17, 17));
        close.setTypeface(null, Typeface.BOLD);
        close.setMinWidth(0);
        close.setMinHeight(0);
        close.setBackground(rounded(activity, YELLOW, YELLOW, 14, 0));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48));
        closeLp.topMargin = dp(activity, 14);
        root.addView(close, closeLp);
        close.setOnClickListener(v -> dialog.dismiss());

        TextView[] tabs = new TextView[TAB_LABELS.length];
        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int index = i;
            TextView tab = new TextView(activity);
            tab.setText(TAB_LABELS[i]);
            tab.setTextSize(13);
            tab.setTypeface(null, Typeface.BOLD);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(activity, 8);
            tabRow.addView(tab, lp);
            tabs[i] = tab;
            tab.setOnClickListener(v -> renderTab(activity, player, playerView, options, tabs, index));
        }
        renderTab(activity, player, playerView, options, tabs, 0);

        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.show();
        if (dialog.getWindow() != null) {
            int width = (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.92f);
            int height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.78f);
            dialog.getWindow().setLayout(width, height);
        }
    }

    private static void renderTab(Activity activity, ExoPlayer player, PlayerView playerView, LinearLayout options, TextView[] tabs, int selectedTab) {
        for (int i = 0; i < tabs.length; i++) {
            boolean selected = i == selectedTab;
            tabs[i].setTextColor(selected ? Color.rgb(17, 17, 17) : Color.WHITE);
            tabs[i].setBackground(rounded(activity, selected ? YELLOW : CARD, selected ? YELLOW : CARD_STROKE, 16, 1));
        }
        options.removeAllViews();
        if (selectedTab == 3) {
            int current = clampAspect(prefs(activity).getInt("aspect_mode", 0));
            for (int i = 0; i < ASPECT_LABELS.length; i++) {
                final int index = i;
                addOption(activity, options, ASPECT_LABELS[i], i == current, v -> {
                    prefs(activity).edit().putInt("aspect_mode", index).apply();
                    applyAspect(activity, playerView);
                    Toast.makeText(activity, "Rasio Aspek: " + ASPECT_LABELS[index], Toast.LENGTH_SHORT).show();
                    renderTab(activity, player, playerView, options, tabs, selectedTab);
                });
            }
            return;
        }
        int type = selectedTab == 0 ? C.TRACK_TYPE_VIDEO : (selectedTab == 1 ? C.TRACK_TYPE_AUDIO : C.TRACK_TYPE_TEXT);
        String title = TAB_LABELS[selectedTab];
        List<TrackChoice> choices = choices(player, type);
        boolean disabled = player.getTrackSelectionParameters().disabledTrackTypes.contains(type);
        boolean hasOverride = hasOverride(player, type);
        addOption(activity, options, type == C.TRACK_TYPE_TEXT ? "Mati" : "Otomatis", type == C.TRACK_TYPE_TEXT ? disabled : (!disabled && !hasOverride), v -> {
            applyChoice(activity, player, type, null);
            Toast.makeText(activity, title + ": " + (type == C.TRACK_TYPE_TEXT ? "Mati" : "Otomatis"), Toast.LENGTH_SHORT).show();
            renderTab(activity, player, playerView, options, tabs, selectedTab);
        });
        if (choices.isEmpty()) {
            addOption(activity, options, "Tidak ada pilihan " + title.toLowerCase(Locale.ROOT) + " pada siaran ini", false, null);
            return;
        }
        for (TrackChoice choice : choices) {
            addOption(activity, options, choice.label, !disabled && choice.selected, v -> {
                applyChoice(activity, player, type, choice);
                Toast.makeText(activity, title + ": " + choice.label, Toast.LENGTH_SHORT).show();
                renderTab(activity, player, playerView, options, tabs, selectedTab);
            });
        }
    }

    private static void addOption(Activity activity, LinearLayout parent, String label, boolean selected, View.OnClickListener listener) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));
        card.setBackground(rounded(activity, CARD, selected ? YELLOW : CARD_STROKE, 14, selected ? 2 : 1));
        TextView text = new TextView(activity);
        text.setText(label);
        text.setTextColor(Color.WHITE);
        text.setTextSize(15);
        card.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView check = new TextView(activity);
        check.setText(selected ? "\u2713" : "");
        check.setTextColor(YELLOW);
        check.setTextSize(18);
        check.setTypeface(null, Typeface.BOLD);
        card.addView(check);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(activity, 10);
        parent.addView(card, lp);
        if (listener != null) card.setOnClickListener(listener);
    }

    private static GradientDrawable rounded(Activity activity, int fill, int stroke, int radiusDp, int strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(activity, radiusDp));
        if (strokeDp > 0) drawable.setStroke(dp(activity, strokeDp), stroke);
        return drawable;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static final class TrackChoice {
        final Tracks.Group group;
        final int trackIndex;
        final String label;
        final boolean selected;

        TrackChoice(Tracks.Group group, int trackIndex, String label, boolean selected) {
            this.group = group;
            this.trackIndex = trackIndex;
            this.label = label;
            this.selected = selected;
        }
    }

    private static List<TrackChoice> choices(ExoPlayer player, int type) {
        List<TrackChoice> result = new ArrayList<>();
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                Format format = group.getTrackFormat(i);
                result.add(new TrackChoice(group, i, labelFor(type, format), group.isTrackSelected(i)));
            }
        }
        return result;
    }

    private static boolean hasOverride(ExoPlayer player, int type) {
        for (TrackSelectionOverride override : player.getTrackSelectionParameters().overrides.values()) {
            if (override.getType() == type) return true;
        }
        return false;
    }

    private static void applyChoice(Activity activity, ExoPlayer player, int type, TrackChoice choice) {
        TrackSelectionParameters.Builder builder = player.getTrackSelectionParameters().buildUpon();
        if (choice == null) {
            for (TrackSelectionOverride override : new ArrayList<>(player.getTrackSelectionParameters().overrides.values())) if (override.getType() == type) builder.clearOverride(override.mediaTrackGroup);
            if (type == C.TRACK_TYPE_TEXT) builder.setTrackTypeDisabled(type, true);
            else builder.setTrackTypeDisabled(type, false);
        } else {
            builder.setTrackTypeDisabled(type, false);
            builder.setOverrideForType(new TrackSelectionOverride(choice.group.getMediaTrackGroup(), choice.trackIndex));
        }
        player.setTrackSelectionParameters(builder.build());
    }

    private static String labelFor(int type, Format format) {
        if (type == C.TRACK_TYPE_VIDEO) {
            StringBuilder label = new StringBuilder();
            if (format.height > 0) label.append(format.height).append("p");
            if (format.width > 0 && format.height > 0) label.append("  \u2022  ").append(format.width).append("x").append(format.height);
            if (format.bitrate > 0) label.append("  \u2022  ").append(String.format(Locale.US, "%.1f Mbps", format.bitrate / 1_000_000f));
            if (label.length() == 0) label.append("Video");
            return label.toString();
        }
        String language = format.language == null || format.language.isEmpty() || "und".equalsIgnoreCase(format.language)
                ? "" : new Locale(format.language).getDisplayLanguage(new Locale("id", "ID"));
        String label = format.label == null ? "" : format.label.trim();
        if (!label.isEmpty() && !language.isEmpty() && !label.equalsIgnoreCase(language)) return label + "  \u2022  " + language;
        if (!label.isEmpty()) return label;
        if (!language.isEmpty()) return language;
        return type == C.TRACK_TYPE_AUDIO ? "Audio" : "Subtitle";
    }
}
