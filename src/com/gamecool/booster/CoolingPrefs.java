package com.gamecool.booster;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Stores user cooling presets, pinned games, and pre-gaming setting snapshots. */
public final class CoolingPrefs {
    private static final String PREF_NAME = "gamecool_prefs";

    private static final String K_COOL_ACTIVE = "cool_active";
    private static final String K_OVERLAY_SHOWN = "overlay_shown";
    private static final String K_TARGET_BRIGHTNESS_PCT = "target_brightness_pct";
    private static final String K_ENABLE_DND = "enable_dnd";
    private static final String K_LOCK_ROTATION = "lock_rotation";
    private static final String K_TRIM_CACHE = "trim_cache";
    private static final String K_SHOW_OVERLAY_ON_COOL = "show_overlay_on_cool";
    private static final String K_PINNED_GAMES = "pinned_games";

    private static final String K_HAS_SNAPSHOT = "has_snapshot";
    private static final String K_SNAP_BRIGHTNESS = "snap_brightness";
    private static final String K_SNAP_BRIGHTNESS_MODE = "snap_brightness_mode";
    private static final String K_SNAP_ROTATION = "snap_rotation";
    private static final String K_SNAP_DND = "snap_dnd";

    public static final String[] KNOWN_GAMES = {
            "com.tencent.ig",
            "com.pubg.krmobile",
            "com.activision.callofduty.shooter",
            "com.dts.freefireth",
            "com.dts.freefiremax",
            "jp.konami.pesam",
            "com.miHoYo.GenshinImpact",
            "com.mobile.legends",
            "com.supercell.brawlstars",
            "com.mojang.minecraftpe"
    };

    private CoolingPrefs() {}

    private static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isCoolActive(Context ctx) {
        return sp(ctx).getBoolean(K_COOL_ACTIVE, false);
    }

    public static void setCoolActive(Context ctx, boolean active) {
        sp(ctx).edit().putBoolean(K_COOL_ACTIVE, active).apply();
    }

    public static boolean isOverlayShown(Context ctx) {
        return sp(ctx).getBoolean(K_OVERLAY_SHOWN, false);
    }

    public static void setOverlayShown(Context ctx, boolean shown) {
        sp(ctx).edit().putBoolean(K_OVERLAY_SHOWN, shown).apply();
    }

    public static int getTargetBrightnessPct(Context ctx) {
        int val = sp(ctx).getInt(K_TARGET_BRIGHTNESS_PCT, 45);
        return Math.max(15, Math.min(100, val));
    }

    public static void setTargetBrightnessPct(Context ctx, int pct) {
        sp(ctx).edit().putInt(K_TARGET_BRIGHTNESS_PCT, Math.max(15, Math.min(100, pct))).apply();
    }

    public static boolean isEnableDnd(Context ctx) {
        return sp(ctx).getBoolean(K_ENABLE_DND, true);
    }

    public static void setEnableDnd(Context ctx, boolean val) {
        sp(ctx).edit().putBoolean(K_ENABLE_DND, val).apply();
    }

    public static boolean isLockRotation(Context ctx) {
        return sp(ctx).getBoolean(K_LOCK_ROTATION, true);
    }

    public static void setLockRotation(Context ctx, boolean val) {
        sp(ctx).edit().putBoolean(K_LOCK_ROTATION, val).apply();
    }

    public static boolean isTrimCache(Context ctx) {
        return sp(ctx).getBoolean(K_TRIM_CACHE, true);
    }

    public static void setTrimCache(Context ctx, boolean val) {
        sp(ctx).edit().putBoolean(K_TRIM_CACHE, val).apply();
    }

    public static boolean isShowOverlayOnCool(Context ctx) {
        return sp(ctx).getBoolean(K_SHOW_OVERLAY_ON_COOL, true);
    }

    public static void setShowOverlayOnCool(Context ctx, boolean val) {
        sp(ctx).edit().putBoolean(K_SHOW_OVERLAY_ON_COOL, val).apply();
    }

    public static boolean hasSnapshot(Context ctx) {
        return sp(ctx).getBoolean(K_HAS_SNAPSHOT, false);
    }

    public static void saveSnapshot(Context ctx, int brightness, int brightnessMode, int autoRotate, int dndFilter) {
        sp(ctx).edit()
                .putBoolean(K_HAS_SNAPSHOT, true)
                .putInt(K_SNAP_BRIGHTNESS, brightness)
                .putInt(K_SNAP_BRIGHTNESS_MODE, brightnessMode)
                .putInt(K_SNAP_ROTATION, autoRotate)
                .putInt(K_SNAP_DND, dndFilter)
                .apply();
    }

    public static int getSnapBrightness(Context ctx, int fallback) {
        return sp(ctx).getInt(K_SNAP_BRIGHTNESS, fallback);
    }

    public static int getSnapBrightnessMode(Context ctx, int fallback) {
        return sp(ctx).getInt(K_SNAP_BRIGHTNESS_MODE, fallback);
    }

    public static int getSnapRotation(Context ctx, int fallback) {
        return sp(ctx).getInt(K_SNAP_ROTATION, fallback);
    }

    public static int getSnapDnd(Context ctx, int fallback) {
        return sp(ctx).getInt(K_SNAP_DND, fallback);
    }

    public static void clearSnapshot(Context ctx) {
        sp(ctx).edit().putBoolean(K_HAS_SNAPSHOT, false).apply();
    }

    public static List<String> getPinnedGames(Context ctx) {
        String raw = sp(ctx).getString(K_PINNED_GAMES, "");
        List<String> list = new ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            for (String item : raw.split(",")) {
                String s = item.trim();
                if (!s.isEmpty() && !list.contains(s)) list.add(s);
            }
        }
        return list;
    }

    public static void addPinnedGame(Context ctx, String pkg) {
        Set<String> set = new LinkedHashSet<>(getPinnedGames(ctx));
        set.add(pkg);
        savePinned(ctx, set);
    }

    public static void removePinnedGame(Context ctx, String pkg) {
        Set<String> set = new LinkedHashSet<>(getPinnedGames(ctx));
        set.remove(pkg);
        savePinned(ctx, set);
    }

    private static void savePinned(Context ctx, Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        sp(ctx).edit().putString(K_PINNED_GAMES, sb.toString()).apply();
    }

    public static List<String> getKnownGamesList() {
        return Arrays.asList(KNOWN_GAMES);
    }
}
