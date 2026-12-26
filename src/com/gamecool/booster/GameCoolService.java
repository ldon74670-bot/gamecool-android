package com.gamecool.booster;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.service.quicksettings.TileService;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Lightweight foreground service providing:
 * 1) Persistent notification with live temp, RAM, and quick control buttons.
 * 2) Draggable floating temperature pill & expandable mini cooling panel over any game.
 */
public class GameCoolService extends Service {

    public static final String ACTION_START = "com.gamecool.booster.ACTION_START";
    public static final String ACTION_ENABLE_COOL = "com.gamecool.booster.ACTION_ENABLE_COOL";
    public static final String ACTION_TOGGLE_COOL = "com.gamecool.booster.ACTION_TOGGLE_COOL";
    public static final String ACTION_TOGGLE_OVERLAY = "com.gamecool.booster.ACTION_TOGGLE_OVERLAY";
    public static final String ACTION_SHOW_OVERLAY = "com.gamecool.booster.ACTION_SHOW_OVERLAY";
    public static final String ACTION_HIDE_OVERLAY = "com.gamecool.booster.ACTION_HIDE_OVERLAY";
    public static final String ACTION_STOP = "com.gamecool.booster.ACTION_STOP";

    private static final String CHANNEL_ID = "gamecool_live_channel";
    private static final int NOTIF_ID = 4101;
    private static final long REFRESH_MS = 3000L;

    public static volatile boolean isRunning = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windowManager;
    private NotificationManager notifManager;

    private View pillView;
    private TextView pillTempText;
    private TextView pillDot;
    private WindowManager.LayoutParams pillParams;

    private View panelView;
    private WindowManager.LayoutParams panelParams;
    private TextView panelTempValue;
    private TextView panelRamValue;
    private TextView panelThermalValue;
    private TextView panelChargeWarn;
    private TextView panelCoolBtn;
    private TextView panelBrightLabel;
    private TextView panelDndBtn;
    private TextView panelTrimMsg;

    private boolean screenOn = true;
    private boolean panelExpanded = false;
    private int touchSlop;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isRunning) return;
            updateTelemetry();
            if (screenOn) {
                handler.postDelayed(this, REFRESH_MS);
            }
        }
    };

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                screenOn = false;
                handler.removeCallbacks(tickRunnable);
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                screenOn = true;
                handler.removeCallbacks(tickRunnable);
                handler.post(tickRunnable);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        isRunning = true;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        notifManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

        createNotificationChannel();
        startForegroundSafe(buildNotification(DeviceMonitor.read(this)));

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenReceiver, filter);
        }

        handler.post(tickRunnable);
        syncTile();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (action == null) action = ACTION_START;

        switch (action) {
            case ACTION_STOP:
                CoolingController.restoreDefaults(this);
                hidePanel();
                removePill();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                return START_NOT_STICKY;

            case ACTION_ENABLE_COOL:
                CoolingController.enableCooling(this);
                if (CoolingPrefs.isShowOverlayOnCool(this) && CoolingController.canOverlay(this)) {
                    ensurePill();
                }
                break;

            case ACTION_TOGGLE_COOL:
                if (CoolingPrefs.isCoolActive(this)) {
                    CoolingController.restoreDefaults(this);
                } else {
                    CoolingController.enableCooling(this);
                    if (CoolingPrefs.isShowOverlayOnCool(this) && CoolingController.canOverlay(this)) {
                        ensurePill();
                    }
                }
                break;

            case ACTION_SHOW_OVERLAY:
                if (CoolingController.canOverlay(this)) {
                    ensurePill();
                } else {
                    toast("فعّل إذن «العرض فوق التطبيقات» أولاً");
                }
                break;

            case ACTION_HIDE_OVERLAY:
                hidePanel();
                removePill();
                break;

            case ACTION_TOGGLE_OVERLAY:
                if (pillView != null) {
                    hidePanel();
                    removePill();
                } else if (CoolingController.canOverlay(this)) {
                    ensurePill();
                } else {
                    toast("فعّل إذن «العرض فوق التطبيقات» أولاً");
                }
                break;

            case ACTION_START:
            default:
                if (CoolingPrefs.isShowOverlayOnCool(this) && CoolingController.canOverlay(this)) {
                    ensurePill();
                }
                break;
        }

        updateTelemetry();
        syncTile();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        handler.removeCallbacks(tickRunnable);
        try { unregisterReceiver(screenReceiver); } catch (Throwable ignored) {}
        hidePanel();
        removePill();
        CoolingPrefs.setOverlayShown(this, false);
        syncTile();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startForegroundSafe(Notification notif) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && notifManager != null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription(getString(R.string.notif_channel_desc));
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            notifManager.createNotificationChannel(ch);
        }
    }

    private PendingIntent serviceActionPi(String action, int reqCode) {
        Intent i = new Intent(this, GameCoolService.class);
        i.setAction(action);
        return PendingIntent.getService(
                this,
                reqCode,
                i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private Notification buildNotification(DeviceMonitor.Snapshot s) {
        boolean cool = CoolingPrefs.isCoolActive(this);
        String tempStr = DeviceMonitor.formatTemp(s.tempC);
        String ramStr = DeviceMonitor.formatGb(s.ramAvailMb);
        String title = (cool ? "وضع التبريد مفعّل • " : "مُبرّد الألعاب • ") + tempStr;
        String text = "RAM متاح: " + ramStr + " • " + DeviceMonitor.thermalStatusLabel(s.thermalStatus)
                + (s.charging ? " • يشحن!" : "");

        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(
                this, 100, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String coolActionLabel = cool ? "إيقاف التبريد" : "تفعيل التبريد";
        String overlayLabel = (pillView != null) ? "إخفاء الزر" : "الزر العائم";

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_cool)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(contentPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setColor(DeviceMonitor.tempColor(s.tempC))
                .addAction(new Notification.Action.Builder(
                        (android.graphics.drawable.Icon) null, coolActionLabel, serviceActionPi(ACTION_TOGGLE_COOL, 101)).build())
                .addAction(new Notification.Action.Builder(
                        (android.graphics.drawable.Icon) null, overlayLabel, serviceActionPi(ACTION_TOGGLE_OVERLAY, 102)).build())
                .addAction(new Notification.Action.Builder(
                        (android.graphics.drawable.Icon) null, "إغلاق", serviceActionPi(ACTION_STOP, 103)).build())
                .build();
    }

    private void updateTelemetry() {
        DeviceMonitor.Snapshot s = DeviceMonitor.read(this);

        if (notifManager != null) {
            try {
                notifManager.notify(NOTIF_ID, buildNotification(s));
            } catch (Throwable ignored) {}
        }

        int tColor = DeviceMonitor.tempColor(s.tempC);
        String tStr = DeviceMonitor.formatTemp(s.tempC);

        if (pillView != null && pillTempText != null && pillDot != null) {
            pillTempText.setText(tStr);
            pillDot.setTextColor(tColor);
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setShape(GradientDrawable.RECTANGLE);
            pillBg.setCornerRadius(dp(20));
            pillBg.setColor(Color.parseColor("#E60E171C"));
            pillBg.setStroke(dp(1), CoolingPrefs.isCoolActive(this) ? tColor : Color.parseColor("#334B57"));
            pillView.setBackground(pillBg);
        }

        if (panelExpanded && panelView != null) {
            panelTempValue.setText(tStr);
            panelTempValue.setTextColor(tColor);
            panelRamValue.setText(DeviceMonitor.formatGb(s.ramAvailMb));
            panelThermalValue.setText(DeviceMonitor.thermalStatusLabel(s.thermalStatus));
            panelThermalValue.setTextColor(s.thermalStatus >= 3 ? Color.parseColor("#EF4444") : Color.parseColor("#E2E8F0"));
            panelChargeWarn.setVisibility(s.charging ? View.VISIBLE : View.GONE);

            boolean cool = CoolingPrefs.isCoolActive(this);
            panelCoolBtn.setText(cool ? "إيقاف التبريد واستعادة الإعدادات" : "تفعيل وضع التبريد والألعاب");
            GradientDrawable coolBg = new GradientDrawable();
            coolBg.setCornerRadius(dp(10));
            coolBg.setColor(cool ? Color.parseColor("#2A1519") : Color.parseColor("#10B981"));
            if (cool) coolBg.setStroke(dp(1), Color.parseColor("#EF4444"));
            panelCoolBtn.setBackground(coolBg);
            panelCoolBtn.setTextColor(cool ? Color.parseColor("#FCA5A5") : Color.parseColor("#04261B"));

            panelBrightLabel.setText(CoolingController.getCurrentBrightnessPct(this) + "%");
            boolean dndOn = CoolingController.isDndOn(this);
            panelDndBtn.setText(dndOn ? "عدم الإزعاج: يعمل" : "عدم الإزعاج: متوقف");
            panelDndBtn.setTextColor(dndOn ? Color.parseColor("#34D399") : Color.parseColor("#CBD5E1"));
        }
    }

    private void ensurePill() {
        if (pillView != null || windowManager == null) return;
        if (!CoolingController.canOverlay(this)) return;

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(11), dp(7), dp(11), dp(7));
        pill.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        pillDot = new TextView(this);
        pillDot.setText("●");
        pillDot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        pillDot.setPadding(0, 0, dp(5), 0);

        pillTempText = new TextView(this);
        pillTempText.setText("--°C");
        pillTempText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pillTempText.setTypeface(Typeface.DEFAULT_BOLD);
        pillTempText.setTextColor(Color.parseColor("#F1F5F9"));

        pill.addView(pillDot);
        pill.addView(pillTempText);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        pillParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        // Use LEFT (not START) so drag rawX math matches visually on RTL phones.
        pillParams.gravity = Gravity.TOP | Gravity.LEFT;
        pillParams.x = dm.widthPixels - dp(86);
        pillParams.y = Math.round(dm.heightPixels * 0.28f);

        pill.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float downRawX, downRawY;
            private boolean dragged;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = pillParams.x;
                        startY = pillParams.y;
                        downRawX = e.getRawX();
                        downRawY = e.getRawY();
                        dragged = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downRawX;
                        float dy = e.getRawY() - downRawY;
                        if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                            dragged = true;
                        }
                        if (dragged) {
                            DisplayMetrics m = getResources().getDisplayMetrics();
                            pillParams.x = Math.max(0, Math.min(m.widthPixels - v.getWidth(), Math.round(startX + dx)));
                            pillParams.y = Math.max(dp(24), Math.min(m.heightPixels - v.getHeight() - dp(24), Math.round(startY + dy)));
                            try { windowManager.updateViewLayout(pillView, pillParams); } catch (Throwable ignored) {}
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!dragged) {
                            togglePanel();
                        } else {
                            // Snap smoothly to nearest left/right screen edge.
                            DisplayMetrics m = getResources().getDisplayMetrics();
                            int mid = m.widthPixels / 2;
                            if (pillParams.x + (v.getWidth() / 2) >= mid) {
                                pillParams.x = Math.max(0, m.widthPixels - v.getWidth() - dp(4));
                            } else {
                                pillParams.x = dp(4);
                            }
                            try { windowManager.updateViewLayout(pillView, pillParams); } catch (Throwable ignored) {}
                        }
                        return true;
                }
                return false;
            }
        });

        try {
            windowManager.addView(pill, pillParams);
            pillView = pill;
            CoolingPrefs.setOverlayShown(this, true);
        } catch (Throwable t) {
            pillView = null;
            toast("تعذر إظهار الزر العائم");
        }
    }

    private void removePill() {
        if (pillView != null && windowManager != null) {
            try { windowManager.removeView(pillView); } catch (Throwable ignored) {}
        }
        pillView = null;
        CoolingPrefs.setOverlayShown(this, false);
    }

    private void togglePanel() {
        if (panelExpanded) {
            hidePanel();
        } else {
            showPanel();
        }
    }

    private void showPanel() {
        if (panelView != null || windowManager == null) return;
        if (!CoolingController.canOverlay(this)) return;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.setBackgroundResource(R.drawable.bg_overlay_panel);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("مُبرّد الألعاب السريع");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#F1F5F9"));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, titleLp);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        closeBtn.setTextColor(Color.parseColor("#94A3B8"));
        closeBtn.setPadding(dp(8), dp(2), dp(8), dp(2));
        closeBtn.setOnClickListener(v -> hidePanel());
        header.addView(closeBtn);
        root.addView(header);

        // Metrics Row
        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        metrics.setPadding(0, dp(10), 0, dp(8));

        panelTempValue = makeMiniMetric(metrics, "الحرارة");
        panelRamValue = makeMiniMetric(metrics, "RAM متاح");
        panelThermalValue = makeMiniMetric(metrics, "المعالج");
        root.addView(metrics);

        // Charging warning
        panelChargeWarn = new TextView(this);
        panelChargeWarn.setText("⚠ الهاتف يشحن الآن — الشحن يرفع الحرارة بسرعة!");
        panelChargeWarn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        panelChargeWarn.setTextColor(Color.parseColor("#FDE68A"));
        panelChargeWarn.setPadding(dp(8), dp(5), dp(8), dp(5));
        panelChargeWarn.setVisibility(View.GONE);
        GradientDrawable warnBg = new GradientDrawable();
        warnBg.setCornerRadius(dp(8));
        warnBg.setColor(Color.parseColor("#332206"));
        panelChargeWarn.setBackground(warnBg);
        LinearLayout.LayoutParams warnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        warnLp.bottomMargin = dp(8);
        root.addView(panelChargeWarn, warnLp);

        // Primary Cool Toggle
        panelCoolBtn = new TextView(this);
        panelCoolBtn.setGravity(Gravity.CENTER);
        panelCoolBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        panelCoolBtn.setTypeface(Typeface.DEFAULT_BOLD);
        panelCoolBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        panelCoolBtn.setOnClickListener(v -> {
            if (CoolingPrefs.isCoolActive(this)) {
                CoolingController.restoreDefaults(this);
            } else {
                CoolingController.enableCooling(this);
            }
            updateTelemetry();
            syncTile();
        });
        LinearLayout.LayoutParams coolLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        coolLp.bottomMargin = dp(8);
        root.addView(panelCoolBtn, coolLp);

        // Brightness row
        LinearLayout brightRow = new LinearLayout(this);
        brightRow.setOrientation(LinearLayout.HORIZONTAL);
        brightRow.setGravity(Gravity.CENTER_VERTICAL);
        brightRow.setPadding(dp(8), dp(6), dp(8), dp(6));
        brightRow.setBackgroundResource(R.drawable.bg_inner);

        TextView brightTitle = new TextView(this);
        brightTitle.setText("السطوع");
        brightTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        brightTitle.setTextColor(Color.parseColor("#CBD5E1"));
        brightRow.addView(brightTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView minusBtn = makeChipBtn("−10%");
        minusBtn.setOnClickListener(v -> {
            if (!CoolingController.adjustBrightnessPct(this, -10)) {
                toast("فعّل إذن تعديل السطوع");
            }
            updateTelemetry();
        });
        brightRow.addView(minusBtn);

        panelBrightLabel = new TextView(this);
        panelBrightLabel.setText("45%");
        panelBrightLabel.setGravity(Gravity.CENTER);
        panelBrightLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        panelBrightLabel.setTypeface(Typeface.DEFAULT_BOLD);
        panelBrightLabel.setTextColor(Color.parseColor("#F1F5F9"));
        panelBrightLabel.setPadding(dp(10), 0, dp(10), 0);
        brightRow.addView(panelBrightLabel);

        TextView plusBtn = makeChipBtn("+10%");
        plusBtn.setOnClickListener(v -> {
            if (!CoolingController.adjustBrightnessPct(this, 10)) {
                toast("فعّل إذن تعديل السطوع");
            }
            updateTelemetry();
        });
        brightRow.addView(plusBtn);

        LinearLayout.LayoutParams brightLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brightLp.bottomMargin = dp(8);
        root.addView(brightRow, brightLp);

        // Quick action row: DND + Trim Cache
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        panelDndBtn = makeSmallActionBtn("عدم الإزعاج");
        panelDndBtn.setOnClickListener(v -> {
            if (!CoolingController.canDnd(this)) {
                toast("فعّل إذن عدم الإزعاج من التطبيق");
                return;
            }
            CoolingController.toggleDnd(this);
            updateTelemetry();
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        a1.setMargins(dp(3), 0, dp(3), 0);
        actions.addView(panelDndBtn, a1);

        TextView trimBtn = makeSmallActionBtn("تنظيف الكاش");
        trimBtn.setOnClickListener(v -> {
            int n = DeviceMonitor.trimCachedProcesses(this);
            panelTrimMsg.setText("تم طلب تفريغ العمليات المخبأة (" + n + ")");
            panelTrimMsg.setVisibility(View.VISIBLE);
            updateTelemetry();
        });
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        a2.setMargins(dp(3), 0, dp(3), 0);
        actions.addView(trimBtn, a2);
        root.addView(actions);

        panelTrimMsg = new TextView(this);
        panelTrimMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        panelTrimMsg.setTextColor(Color.parseColor("#34D399"));
        panelTrimMsg.setGravity(Gravity.CENTER);
        panelTrimMsg.setPadding(0, dp(5), 0, 0);
        panelTrimMsg.setVisibility(View.GONE);
        root.addView(panelTrimMsg);

        // Footer shortcuts
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(8), 0, 0);

        TextView appsBtn = makeFooterBtn("التطبيقات");
        appsBtn.setOnClickListener(v -> {
            hidePanel();
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable ignored) {}
        });
        footer.addView(appsBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView openBtn = makeFooterBtn("فتح الواجهة");
        openBtn.setOnClickListener(v -> {
            hidePanel();
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        });
        footer.addView(openBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView hideBtn = makeFooterBtn("إخفاء الزر");
        hideBtn.setTextColor(Color.parseColor("#FCA5A5"));
        hideBtn.setOnClickListener(v -> {
            hidePanel();
            removePill();
            updateTelemetry();
        });
        footer.addView(hideBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(footer);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int width = Math.min(dp(296), Math.max(dp(240), dm.widthPixels - dp(28)));

        panelParams = new WindowManager.LayoutParams(
                width,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.CENTER;

        try {
            windowManager.addView(root, panelParams);
            panelView = root;
            panelExpanded = true;
            updateTelemetry();
        } catch (Throwable t) {
            panelView = null;
            panelExpanded = false;
        }
    }

    private void hidePanel() {
        if (panelView != null && windowManager != null) {
            try { windowManager.removeView(panelView); } catch (Throwable ignored) {}
        }
        panelView = null;
        panelExpanded = false;
    }

    private TextView makeMiniMetric(LinearLayout parent, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(4), dp(6), dp(4), dp(6));
        box.setBackgroundResource(R.drawable.bg_inner);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        l.setTextColor(Color.parseColor("#94A3B8"));
        l.setGravity(Gravity.CENTER);

        TextView val = new TextView(this);
        val.setText("--");
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        val.setTextColor(Color.parseColor("#F1F5F9"));
        val.setGravity(Gravity.CENTER);

        box.addView(l);
        box.addView(val);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(box, lp);
        return val;
    }

    private TextView makeChipBtn(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        tv.setPadding(dp(9), dp(5), dp(9), dp(5));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        bg.setColor(Color.parseColor("#1D303A"));
        bg.setStroke(dp(1), Color.parseColor("#2F4B59"));
        tv.setBackground(bg);
        return tv;
    }

    private TextView makeSmallActionBtn(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(Color.parseColor("#CBD5E1"));
        tv.setPadding(dp(6), dp(8), dp(6), dp(8));
        tv.setBackgroundResource(R.drawable.bg_btn_secondary);
        return tv;
    }

    private TextView makeFooterBtn(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTextColor(Color.parseColor("#94A3B8"));
        tv.setPadding(dp(4), dp(6), dp(4), dp(2));
        return tv;
    }

    private void syncTile() {
        try {
            TileService.requestListeningState(this, new ComponentName(this, CoolingTileService.class));
        } catch (Throwable ignored) {}
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void toast(String msg) {
        handler.post(() -> Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show());
    }
}
