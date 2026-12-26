package com.gamecool.booster;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;

import java.util.List;
import java.util.Locale;

/** Reads real battery temperature, charging state, RAM info, and Android thermal status. */
public final class DeviceMonitor {

    public static final class Snapshot {
        public float tempC;
        public int batteryPct;
        public boolean charging;
        public long ramAvailMb;
        public long ramTotalMb;
        public int thermalStatus; // PowerManager.THERMAL_STATUS_*
    }

    private DeviceMonitor() {}

    public static Snapshot read(Context ctx) {
        Snapshot s = new Snapshot();
        s.tempC = 0f;
        s.batteryPct = 0;
        s.charging = false;
        s.thermalStatus = 0;

        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent bat;
            if (Build.VERSION.SDK_INT >= 33) {
                bat = ctx.registerReceiver(null, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                bat = ctx.registerReceiver(null, filter);
            }
            if (bat != null) {
                int rawTemp = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                s.tempC = rawTemp / 10.0f;
                int level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) {
                    s.batteryPct = Math.round((level * 100f) / scale);
                }
                int status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                s.charging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL);
            }
        } catch (Throwable ignored) {}

        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                s.ramAvailMb = mi.availMem / (1024L * 1024L);
                s.ramTotalMb = mi.totalMem / (1024L * 1024L);
            }
        } catch (Throwable ignored) {}

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    s.thermalStatus = pm.getCurrentThermalStatus();
                }
            } catch (Throwable ignored) {}
        }

        return s;
    }

    public static String formatTemp(float tempC) {
        if (tempC <= 0f) return "--°C";
        if (tempC == (int) tempC) {
            return String.format(Locale.US, "%d°C", (int) tempC);
        }
        return String.format(Locale.US, "%.1f°C", tempC);
    }

    public static String formatGb(long mb) {
        if (mb <= 0) return "--";
        return String.format(Locale.US, "%.1f GB", mb / 1024.0);
    }

    public static int tempColor(float tempC) {
        if (tempC >= 42.0f) return Color.parseColor("#EF4444"); // Red - hot
        if (tempC >= 37.5f) return Color.parseColor("#F59E0B"); // Amber - warm
        return Color.parseColor("#10B981"); // Emerald - cool
    }

    public static String tempLabel(float tempC) {
        if (tempC <= 0f) return "غير متاح";
        if (tempC >= 43.0f) return "ساخن جداً!";
        if (tempC >= 40.0f) return "مرتفع";
        if (tempC >= 37.0f) return "دافئ";
        return "بارد وممتاز";
    }

    public static String thermalStatusLabel(int status) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "غير مدعوم";
        switch (status) {
            case PowerManager.THERMAL_STATUS_NONE:
                return "طبيعي";
            case PowerManager.THERMAL_STATUS_LIGHT:
                return "دافئ قليلاً";
            case PowerManager.THERMAL_STATUS_MODERATE:
                return "متوسط الحرارة";
            case PowerManager.THERMAL_STATUS_SEVERE:
                return "اختناق حراري!";
            case PowerManager.THERMAL_STATUS_CRITICAL:
                return "حرج — أوقف اللعب!";
            case PowerManager.THERMAL_STATUS_EMERGENCY:
            case PowerManager.THERMAL_STATUS_SHUTDOWN:
                return "طوارئ حرارية!";
            default:
                return "طبيعي";
        }
    }

    /**
     * Asks Android to drop cached background processes of non-system apps.
     * Note: Without root/ADB, Android does not allow force-stopping active foreground services.
     * Returns the count of packages signaled.
     */
    public static int trimCachedProcesses(Context ctx) {
        int signaled = 0;
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            PackageManager pm = ctx.getPackageManager();
            if (am == null || pm == null) return 0;

            String self = ctx.getPackageName();
            List<ApplicationInfo> apps = pm.getInstalledApplications(0);
            for (ApplicationInfo ai : apps) {
                if (ai == null || ai.packageName == null) continue;
                if (ai.packageName.equals(self)) continue;
                // Only request cleanup on user/updated non-core packages
                boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                boolean isUpdatedSystem = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                if (!isSystem || isUpdatedSystem) {
                    try {
                        am.killBackgroundProcesses(ai.packageName);
                        signaled++;
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
        return signaled;
    }
}
