package com.gamecool.booster;

import android.Manifest;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;

/** Applies and restores real non-root Android gaming & cooling controls safely. */
public final class CoolingController {

    public static final class ApplyResult {
        public boolean brightnessApplied;
        public boolean rotationLocked;
        public boolean dndApplied;
        public int trimmedCount;
    }

    private CoolingController() {}

    public static boolean canOverlay(Context ctx) {
        return Settings.canDrawOverlays(ctx);
    }

    public static boolean canWriteSettings(Context ctx) {
        return Settings.System.canWrite(ctx);
    }

    public static boolean canDnd(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    public static boolean canNotify(Context ctx) {
        if (Build.VERSION.SDK_INT >= 33) {
            return ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static ApplyResult enableCooling(Context ctx) {
        ApplyResult res = new ApplyResult();
        ContentResolver cr = ctx.getContentResolver();
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);

        // Save user's original settings ONCE so repeated toggles never overwrite them.
        if (!CoolingPrefs.hasSnapshot(ctx)) {
            int curBright = readSystemInt(cr, Settings.System.SCREEN_BRIGHTNESS, 150);
            int curMode = readSystemInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
            int curRot = readSystemInt(cr, Settings.System.ACCELEROMETER_ROTATION, 1);
            int curDnd = NotificationManager.INTERRUPTION_FILTER_ALL;
            if (nm != null && canDnd(ctx)) {
                try { curDnd = nm.getCurrentInterruptionFilter(); } catch (Throwable ignored) {}
            }
            CoolingPrefs.saveSnapshot(ctx, curBright, curMode, curRot, curDnd);
        }

        if (canWriteSettings(ctx)) {
            try {
                int targetPct = CoolingPrefs.getTargetBrightnessPct(ctx);
                int targetRaw = Math.max(10, Math.min(255, Math.round((targetPct / 100f) * 255f)));
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, targetRaw);
                res.brightnessApplied = true;
            } catch (Throwable ignored) {}

            if (CoolingPrefs.isLockRotation(ctx)) {
                try {
                    Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0);
                    res.rotationLocked = true;
                } catch (Throwable ignored) {}
            }
        }

        if (CoolingPrefs.isEnableDnd(ctx) && canDnd(ctx) && nm != null) {
            try {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                res.dndApplied = true;
            } catch (Throwable ignored) {}
        }

        if (CoolingPrefs.isTrimCache(ctx)) {
            res.trimmedCount = DeviceMonitor.trimCachedProcesses(ctx);
        }

        CoolingPrefs.setCoolActive(ctx, true);
        return res;
    }

    public static void restoreDefaults(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);

        if (CoolingPrefs.hasSnapshot(ctx)) {
            if (canWriteSettings(ctx)) {
                try {
                    int mode = CoolingPrefs.getSnapBrightnessMode(ctx,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
                    int bright = CoolingPrefs.getSnapBrightness(ctx, 150);
                    int rot = CoolingPrefs.getSnapRotation(ctx, 1);
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS,
                            Math.max(10, Math.min(255, bright)));
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, mode);
                    Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, rot);
                } catch (Throwable ignored) {}
            }
            if (canDnd(ctx) && nm != null) {
                try {
                    int filter = CoolingPrefs.getSnapDnd(ctx, NotificationManager.INTERRUPTION_FILTER_ALL);
                    nm.setInterruptionFilter(filter);
                } catch (Throwable ignored) {}
            }
            CoolingPrefs.clearSnapshot(ctx);
        }

        CoolingPrefs.setCoolActive(ctx, false);
    }

    public static int getCurrentBrightnessPct(Context ctx) {
        int raw = readSystemInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return Math.max(1, Math.min(100, Math.round((raw * 100f) / 255f)));
    }

    public static boolean adjustBrightnessPct(Context ctx, int deltaPct) {
        if (!canWriteSettings(ctx)) return false;
        try {
            ContentResolver cr = ctx.getContentResolver();
            int nextPct = Math.max(10, Math.min(100, getCurrentBrightnessPct(ctx) + deltaPct));
            int raw = Math.max(10, Math.min(255, Math.round((nextPct / 100f) * 255f)));
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, raw);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean toggleDnd(Context ctx) {
        if (!canDnd(ctx)) return false;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return false;
        try {
            int cur = nm.getCurrentInterruptionFilter();
            if (cur == NotificationManager.INTERRUPTION_FILTER_ALL) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                return true;
            } else {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isDndOn(Context ctx) {
        if (!canDnd(ctx)) return false;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return false;
        try {
            return nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int readSystemInt(ContentResolver cr, String key, int fallback) {
        try {
            return Settings.System.getInt(cr, key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
