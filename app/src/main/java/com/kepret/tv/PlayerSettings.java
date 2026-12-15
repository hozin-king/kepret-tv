package com.kepret.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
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

/** Pengaturan Pemutar Kepret TV: Resolusi, Audio, Subtitle, dan Rasio Aspek. */
public final class PlayerSettings {
    private PlayerSettings() {}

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
        int index = prefs(activity).getInt("aspect_mode", 0);
        if (index < 0 || index >= ASPECT_MODES.length) index = 0;
        playerView.setResizeMode(ASPECT_MODES[index]);
    }

    private static SharedPreferences prefs(Activity activity) {
        return activity.getSharedPreferences("kepret", Activity.MODE_PRIVATE);
    }

    public static void show(Activity activity, ExoPlayer player, PlayerView playerView) {
        if (player == null) {
            Toast.makeText(activity, "Putar channel dulu untuk membuka Pengaturan Pemutar", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] menu = {
                "Resolusi  —  " + currentLabel(player, C.TRACK_TYPE_VIDEO),
                "Audio  —  " + currentLabel(player, C.TRACK_TYPE_AUDIO),
                "Subtitle  —  " + currentLabel(player, C.TRACK_TYPE_TEXT),
                "Rasio Aspek  —  " + ASPECT_LABELS[clampAspect(prefs(activity).getInt("aspect_mode", 0))]
        };
        new AlertDialog.Builder(activity)
                .setTitle("Pengaturan Pemutar")
                .setItems(menu, (dialog, which) -> {
                    if (which == 0) showTracks(activity, player, C.TRACK_TYPE_VIDEO, "Resolusi");
                    else if (which == 1) showTracks(activity, player, C.TRACK_TYPE_AUDIO, "Audio");
                    else if (which == 2) showTracks(activity, player, C.TRACK_TYPE_TEXT, "Subtitle");
                    else showAspect(activity, player, playerView);
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private static int clampAspect(int index) {
        return index < 0 || index >= ASPECT_LABELS.length ? 0 : index;
    }

    private static void showAspect(Activity activity, ExoPlayer player, PlayerView playerView) {
        int current = clampAspect(prefs(activity).getInt("aspect_mode", 0));
        new AlertDialog.Builder(activity)
                .setTitle("Rasio Aspek")
                .setSingleChoiceItems(ASPECT_LABELS, current, (dialog, which) -> {
                    prefs(activity).edit().putInt("aspect_mode", which).apply();
                    applyAspect(activity, playerView);
                    Toast.makeText(activity, "Rasio Aspek: " + ASPECT_LABELS[which], Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Kembali", (dialog, which) -> show(activity, player, playerView))
                .show();
    }

    private static final class Choice {
        Tracks.Group group;
        int trackIndex;
        String label;
    }

    private static List<Choice> choices(ExoPlayer player, int type) {
        List<Choice> result = new ArrayList<>();
        Tracks tracks = player.getCurrentTracks();
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                Choice choice = new Choice();
                choice.group = group;
                choice.trackIndex = i;
                choice.label = label(type, group.getTrackFormat(i), result.size() + 1);
                result.add(choice);
            }
        }
        return result;
    }

    private static String label(int type, Format format, int number) {
        StringBuilder builder = new StringBuilder();
        if (type == C.TRACK_TYPE_VIDEO) {
            if (format.width > 0 && format.height > 0) {
                builder.append(format.width).append(" x ").append(format.height);
                if (format.height >= 2160) builder.append("  (4K)");
                else if (format.height >= 1080) builder.append("  (FHD)");
                else if (format.height >= 720) builder.append("  (HD)");
            } else {
                builder.append("Video ").append(number);
            }
            if (format.bitrate > 0) builder.append("  •  ").append(format.bitrate / 1000).append(" kbps");
        } else if (type == C.TRACK_TYPE_AUDIO) {
            if (format.label != null && !format.label.trim().isEmpty()) builder.append(format.label.trim());
            else if (format.language != null && !format.language.trim().isEmpty()) builder.append(languageName(format.language));
            else builder.append("Audio ").append(number);
            if (format.channelCount > 0) builder.append("  •  ").append(format.channelCount).append(" kanal");
            if (format.bitrate > 0) builder.append("  •  ").append(format.bitrate / 1000).append(" kbps");
        } else {
            if (format.label != null && !format.label.trim().isEmpty()) builder.append(format.label.trim());
            else if (format.language != null && !format.language.trim().isEmpty()) builder.append(languageName(format.language));
            else builder.append("Subtitle ").append(number);
        }
        return builder.toString();
    }

    private static String languageName(String code) {
        try {
            String name = new Locale(code).getDisplayLanguage(new Locale("id"));
            if (name != null && !name.trim().isEmpty() && !name.equalsIgnoreCase(code)) {
                return name.substring(0, 1).toUpperCase(new Locale("id")) + name.substring(1);
            }
        } catch (Exception ignored) {}
        return code.toUpperCase(Locale.US);
    }

    private static String currentLabel(ExoPlayer player, int type) {
        TrackSelectionParameters params = player.getTrackSelectionParameters();
        if (type == C.TRACK_TYPE_TEXT && params.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) return "Mati";
        Tracks tracks = player.getCurrentTracks();
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (group.isTrackSelected(i)) return label(type, group.getTrackFormat(i), i + 1);
            }
        }
        return type == C.TRACK_TYPE_TEXT ? "Mati" : "Otomatis";
    }

    private static void showTracks(Activity activity, ExoPlayer player, int type, String title) {
        List<Choice> choices = choices(player, type);
        if (choices.isEmpty()) {
            String message = type == C.TRACK_TYPE_TEXT
                    ? "Siaran ini tidak menyediakan subtitle."
                    : type == C.TRACK_TYPE_AUDIO
                    ? "Siaran ini hanya punya satu audio."
                    : "Siaran ini hanya punya satu resolusi.";
            new AlertDialog.Builder(activity)
                    .setTitle(title)
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        boolean subtitle = type == C.TRACK_TYPE_TEXT;
        List<String> labels = new ArrayList<>();
        labels.add(subtitle ? "Mati" : "Otomatis");
        int checked = 0;
        for (int i = 0; i < choices.size(); i++) {
            Choice choice = choices.get(i);
            labels.add(choice.label);
            if (choice.group.isTrackSelected(choice.trackIndex)) checked = i + 1;
        }
        if (subtitle && player.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) checked = 0;
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (dialog, which) -> {
                    TrackSelectionParameters.Builder builder = player.getTrackSelectionParameters().buildUpon();
                    if (which == 0) {
                        builder.clearOverride(type);
                        if (subtitle) builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true);
                    } else {
                        Choice choice = choices.get(which - 1);
                        if (subtitle) builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false);
                        builder.setOverrideForType(new TrackSelectionOverride(choice.group.getMediaTrackGroup(), choice.trackIndex));
                    }
                    player.setTrackSelectionParameters(builder.build());
                    Toast.makeText(activity, title + ": " + labels.get(which), Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Batal", null)
                .show();
    }
}
