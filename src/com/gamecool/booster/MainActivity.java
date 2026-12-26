package com.gamecool.booster;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Lightweight, zero-bloat Arabic RTL main control dashboard for GameCool. */
public class MainActivity extends Activity {

    private static final int REQ_NOTIF = 501;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView statusBadge;
    private TextView tempValueTv, tempSubTv;
    private TextView thermalValueTv;
    private TextView ramValueTv, ramSubTv;
    private TextView batValueTv, batSubTv;
    private TextView chargeBanner;

    private TextView mainToggleBtn;
    private TextView overlayToggleBtn;
    private TextView feedbackTv;

    private final List<TextView> brightChips = new ArrayList<>();
    private final int[] brightChoices = {35, 45, 60};

    private TextView permOverlayStatus, permWriteStatus, permDndStatus, permNotifStatus;
    private LinearLayout gamesContainer;

    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            updateUI();
            handler.postDelayed(this, 2500L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0B1215"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(14), dp(14), dp(14), dp(26));
        scroll.addView(root);

        buildHeader(root);
        buildTelemetryCard(root);
        buildPrimaryControls(root);
        buildSettingsCard(root);
        buildPermissionsCard(root);
        buildGamesCard(root);
        buildShortcutsCard(root);
        buildHonestNote(root);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuildGamesList();
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refreshTask);
    }

    private void buildHeader(LinearLayout root) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = matchWrap();
        rlp.bottomMargin = dp(12);
        root.addView(row, rlp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(tv("مُبرّد الألعاب — GameCool", 20, true, "#F1F5F9"));
        titleCol.addView(tv("تشغيل مباشر بالزر العائم وشريط الإشعارات • بدون شيزوكو أو روت", 11, false, "#94A3B8"));
        row.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        statusBadge = tv("متوقف", 11, true, "#CBD5E1");
        statusBadge.setPadding(dp(10), dp(5), dp(10), dp(5));
        row.addView(statusBadge);
    }

    private void buildTelemetryCard(LinearLayout root) {
        LinearLayout card = makeCard();

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] t = makeMetricBox(row1, "حرارة البطارية");
        tempValueTv = t[0];
        tempSubTv = t[1];

        TextView[] th = makeMetricBox(row1, "الحالة الحرارية");
        thermalValueTv = th[0];
        th[1].setText("مراقبة حية");
        card.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = matchWrap();
        r2lp.topMargin = dp(8);
        TextView[] r = makeMetricBox(row2, "الرام المتاحة (RAM)");
        ramValueTv = r[0];
        ramSubTv = r[1];

        TextView[] b = makeMetricBox(row2, "البطارية");
        batValueTv = b[0];
        batSubTv = b[1];
        card.addView(row2, r2lp);

        chargeBanner = tv("⚠ الهاتف متصل بالشاحن — اللعب أثناء الشحن يرفع الحرارة بقوة ويبطئ الأداء.", 12, true, "#FDE68A");
        chargeBanner.setPadding(dp(10), dp(8), dp(10), dp(8));
        chargeBanner.setVisibility(View.GONE);
        GradientDrawable warnBg = new GradientDrawable();
        warnBg.setCornerRadius(dp(10));
        warnBg.setColor(Color.parseColor("#332206"));
        warnBg.setStroke(dp(1), Color.parseColor("#F59E0B"));
        chargeBanner.setBackground(warnBg);
        LinearLayout.LayoutParams wlp = matchWrap();
        wlp.topMargin = dp(10);
        card.addView(chargeBanner, wlp);

        root.addView(card, cardLp());
    }

    private void buildPrimaryControls(LinearLayout root) {
        LinearLayout card = makeCard();

        mainToggleBtn = new TextView(this);
        mainToggleBtn.setGravity(Gravity.CENTER);
        mainToggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        mainToggleBtn.setTypeface(Typeface.DEFAULT_BOLD);
        mainToggleBtn.setPadding(dp(14), dp(14), dp(14), dp(14));
        mainToggleBtn.setOnClickListener(v -> {
            if (CoolingPrefs.isCoolActive(this)) {
                sendService(GameCoolService.ACTION_STOP);
                showFeedback("تم إيقاف وضع التبريد واستعادة الإعدادات الأصلية.");
            } else {
                ensureNotifPermission();
                sendService(GameCoolService.ACTION_ENABLE_COOL);
                showFeedback("تم تفعيل وضع التبريد والعمل في الإشعارات والزر العائم.");
            }
            handler.postDelayed(this::updateUI, 250L);
        });
        card.addView(mainToggleBtn, matchWrap());

        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams slp = matchWrap();
        slp.topMargin = dp(8);

        overlayToggleBtn = makeSecondaryBtn("إظهار الزر العائم");
        overlayToggleBtn.setOnClickListener(v -> {
            if (!CoolingController.canOverlay(this)) {
                openOverlaySettings();
                return;
            }
            ensureNotifPermission();
            sendService(GameCoolService.ACTION_TOGGLE_OVERLAY);
            handler.postDelayed(this::updateUI, 250L);
        });
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        oLp.setMargins(dp(3), 0, dp(3), 0);
        subRow.addView(overlayToggleBtn, oLp);

        TextView trimBtn = makeSecondaryBtn("تفريغ الكاش الآن");
        trimBtn.setOnClickListener(v -> {
            int n = DeviceMonitor.trimCachedProcesses(this);
            showFeedback("تم إرسال طلب تفريغ العمليات المخبأة لـ " + n + " تطبيق.");
            updateUI();
        });
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dp(3), 0, dp(3), 0);
        subRow.addView(trimBtn, tLp);
        card.addView(subRow, slp);

        feedbackTv = tv("", 11, false, "#34D399");
        feedbackTv.setPadding(0, dp(8), 0, 0);
        feedbackTv.setGravity(Gravity.CENTER);
        feedbackTv.setVisibility(View.GONE);
        card.addView(feedbackTv);

        root.addView(card, cardLp());
    }

    private void buildSettingsCard(LinearLayout root) {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("إعدادات وضع التبريد التلقائي"));

        // Brightness target chips
        LinearLayout bRow = new LinearLayout(this);
        bRow.setOrientation(LinearLayout.HORIZONTAL);
        bRow.setGravity(Gravity.CENTER_VERTICAL);
        bRow.setPadding(0, dp(8), 0, dp(10));
        bRow.addView(tv("سطوع الشاشة أثناء اللعب", 12, false, "#CBD5E1"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        brightChips.clear();
        for (int pct : brightChoices) {
            TextView chip = new TextView(this);
            chip.setText(pct + "%");
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setPadding(dp(11), dp(6), dp(11), dp(6));
            final int chosen = pct;
            chip.setOnClickListener(v -> {
                CoolingPrefs.setTargetBrightnessPct(this, chosen);
                updateBrightnessChips();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.setMarginStart(dp(5));
            bRow.addView(chip, clp);
            brightChips.add(chip);
        }
        card.addView(bRow);
        updateBrightnessChips();

        card.addView(makeSwitchRow("إظهار الزر العائم فوق الألعاب تلقائياً",
                CoolingPrefs.isShowOverlayOnCool(this),
                (btn, checked) -> CoolingPrefs.setShowOverlayOnCool(this, checked)));

        card.addView(makeSwitchRow("تفعيل عدم الإزعاج (منع المنبثقات)",
                CoolingPrefs.isEnableDnd(this),
                (btn, checked) -> CoolingPrefs.setEnableDnd(this, checked)));

        card.addView(makeSwitchRow("قفل التدوير التلقائي للشاشة",
                CoolingPrefs.isLockRotation(this),
                (btn, checked) -> CoolingPrefs.setLockRotation(this, checked)));

        card.addView(makeSwitchRow("طلب تفريغ التطبيقات المخبأة عند التفعيل",
                CoolingPrefs.isTrimCache(this),
                (btn, checked) -> CoolingPrefs.setTrimCache(this, checked)));

        root.addView(card, cardLp());
    }

    private void buildPermissionsCard(LinearLayout root) {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("الصلاحيات المطلوبة (مرة واحدة فقط)"));
        card.addView(tv("اضغط على أي بند لتفعيله مباشرة من إعدادات الهاتف — بدون كمبيوتر.", 11, false, "#94A3B8"));

        permOverlayStatus = addPermissionRow(card, "العرض فوق التطبيقات (للزر العائم)", this::openOverlaySettings);
        permWriteStatus = addPermissionRow(card, "تعديل السطوع والتدوير التلقائي", this::openWriteSettings);
        permDndStatus = addPermissionRow(card, "عدم الإزعاج (لمنع إشعارات الألعاب)", this::openDndSettings);
        permNotifStatus = addPermissionRow(card, "الإشعارات (للتحكم من شريط الإشعارات)", this::ensureNotifPermission);

        root.addView(card, cardLp());
    }

    private void buildGamesCard(LinearLayout root) {
        LinearLayout card = makeCard();
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = sectionTitle("ألعابك السريعة (تُشغّل مع التبريد)");
        hdr.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView addBtn = new TextView(this);
        addBtn.setText("+ إضافة لعبة");
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        addBtn.setTypeface(Typeface.DEFAULT_BOLD);
        addBtn.setTextColor(Color.parseColor("#34D399"));
        addBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
        addBtn.setBackgroundResource(R.drawable.bg_btn_secondary);
        addBtn.setOnClickListener(v -> showAddGameDialog());
        hdr.addView(addBtn);
        card.addView(hdr);

        gamesContainer = new LinearLayout(this);
        gamesContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = matchWrap();
        glp.topMargin = dp(8);
        card.addView(gamesContainer, glp);

        root.addView(card, cardLp());
    }

    private void buildShortcutsCard(LinearLayout root) {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("اختصارات لتخفيف استهلاك النظام والحرارة"));
        card.addView(tv("أضف أيضاً زر «وضع التبريد» في لوحة الإعدادات السريعة أعلى الشاشة (بجانب Wi-Fi).", 11, false, "#94A3B8"));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp1 = matchWrap();
        lp1.topMargin = dp(8);
        addShortcut(r1, "إدارة التطبيقات (تعطيل)", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, dp(4), 0);
        addShortcut(r1, "البطارية والخلفية", Intent.ACTION_POWER_USAGE_SUMMARY, 0, dp(4));
        card.addView(r1, lp1);

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp2 = matchWrap();
        lp2.topMargin = dp(8);
        addShortcut(r2, "خيارات المطور", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, dp(4), 0);
        addShortcut(r2, "إعدادات Wi-Fi",
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? "android.settings.panel.action.WIFI" : Settings.ACTION_WIFI_SETTINGS,
                0, dp(4));
        card.addView(r2, lp2);

        root.addView(card, cardLp());
    }

    private void buildHonestNote(LinearLayout root) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        box.setBackgroundResource(R.drawable.bg_inner);
        box.addView(tv("ملاحظة تقنية صريحة", 12, true, "#F59E0B"));
        box.addView(tv("بسبب حماية نظام أندرويد، لا يمكن لأي تطبيق عادي (بدون ADB أو Shizuku أو روت) تعطيل تطبيقات النظام تلقائياً أو تغيير دقة الرسم الداخلية للألعاب. هذا التطبيق ينفّذ كل ما يسمح به النظام مباشرة بضغطة واحدة: مراقبة الحرارة، التحكم بالسطوع والتدوير، عدم الإزعاج، تفريغ العمليات المخبأة، والزر العائم + زر الإشعارات السريعة.", 11, false, "#94A3B8"));
        root.addView(box, cardLp());
    }

    private void updateUI() {
        DeviceMonitor.Snapshot s = DeviceMonitor.read(this);
        boolean active = CoolingPrefs.isCoolActive(this);

        statusBadge.setText(active ? "● يعمل الآن" : "○ متوقف");
        GradientDrawable bBg = new GradientDrawable();
        bBg.setCornerRadius(dp(99));
        if (active) {
            bBg.setColor(Color.parseColor("#0A2E23"));
            bBg.setStroke(dp(1), Color.parseColor("#10B981"));
            statusBadge.setTextColor(Color.parseColor("#34D399"));
        } else {
            bBg.setColor(Color.parseColor("#1A262D"));
            bBg.setStroke(dp(1), Color.parseColor("#334B57"));
            statusBadge.setTextColor(Color.parseColor("#94A3B8"));
        }
        statusBadge.setBackground(bBg);

        tempValueTv.setText(DeviceMonitor.formatTemp(s.tempC));
        tempValueTv.setTextColor(DeviceMonitor.tempColor(s.tempC));
        tempSubTv.setText(DeviceMonitor.tempLabel(s.tempC));

        thermalValueTv.setText(DeviceMonitor.thermalStatusLabel(s.thermalStatus));
        thermalValueTv.setTextColor(s.thermalStatus >= 3 ? Color.parseColor("#EF4444") : Color.parseColor("#F1F5F9"));

        ramValueTv.setText(DeviceMonitor.formatGb(s.ramAvailMb));
        ramSubTv.setText("من أصل " + DeviceMonitor.formatGb(s.ramTotalMb));

        batValueTv.setText(s.batteryPct + "%");
        batSubTv.setText(s.charging ? "جاري الشحن" : "بطارية");
        chargeBanner.setVisibility(s.charging ? View.VISIBLE : View.GONE);

        mainToggleBtn.setText(active ? "إيقاف التبريد واستعادة الإعدادات" : "تفعيل وضع التبريد والزر العائم");
        mainToggleBtn.setBackgroundResource(active ? R.drawable.bg_btn_danger : R.drawable.bg_btn_primary);
        mainToggleBtn.setTextColor(active ? Color.parseColor("#FCA5A5") : Color.parseColor("#04261B"));

        boolean shown = CoolingPrefs.isOverlayShown(this) && GameCoolService.isRunning;
        overlayToggleBtn.setText(shown ? "إخفاء الزر العائم" : "إظهار الزر العائم");

        updatePermBadge(permOverlayStatus, CoolingController.canOverlay(this));
        updatePermBadge(permWriteStatus, CoolingController.canWriteSettings(this));
        updatePermBadge(permDndStatus, CoolingController.canDnd(this));
        updatePermBadge(permNotifStatus, CoolingController.canNotify(this));
    }

    private void updateBrightnessChips() {
        int cur = CoolingPrefs.getTargetBrightnessPct(this);
        for (int i = 0; i < brightChips.size(); i++) {
            boolean sel = brightChoices[i] == cur;
            TextView tv = brightChips.get(i);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(8));
            if (sel) {
                bg.setColor(Color.parseColor("#10B981"));
                tv.setTextColor(Color.parseColor("#04261B"));
            } else {
                bg.setColor(Color.parseColor("#0F181D"));
                bg.setStroke(dp(1), Color.parseColor("#22353F"));
                tv.setTextColor(Color.parseColor("#CBD5E1"));
            }
            tv.setBackground(bg);
        }
    }

    private void rebuildGamesList() {
        if (gamesContainer == null) return;
        gamesContainer.removeAllViews();

        PackageManager pm = getPackageManager();
        Set<String> pkgs = new LinkedHashSet<>(CoolingPrefs.getPinnedGames(this));
        for (String known : CoolingPrefs.getKnownGamesList()) {
            if (isInstalled(pm, known)) pkgs.add(known);
        }

        if (pkgs.isEmpty()) {
            TextView empty = tv("لم يتم العثور على ألعاب معروفة مثبتة — اضغط «+ إضافة لعبة» لاختيار لعبتك من الهاتف.", 12, false, "#94A3B8");
            empty.setPadding(dp(4), dp(8), dp(4), dp(4));
            gamesContainer.addView(empty);
            return;
        }

        for (String pkg : pkgs) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence label = pm.getApplicationLabel(ai);
                Drawable icon = pm.getApplicationIcon(ai);

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackgroundResource(R.drawable.bg_inner);

                ImageView iv = new ImageView(this);
                iv.setImageDrawable(icon);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(34), dp(34));
                ilp.setMarginEnd(dp(10));
                row.addView(iv, ilp);

                LinearLayout info = new LinearLayout(this);
                info.setOrientation(LinearLayout.VERTICAL);
                info.addView(tv(label != null ? label.toString() : pkg, 13, true, "#F1F5F9"));
                info.addView(tv("تشغيل مع وضع التبريد", 10, false, "#34D399"));
                row.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView play = tv("تشغيل", 12, true, "#04261B");
                play.setPadding(dp(12), dp(6), dp(12), dp(6));
                play.setBackgroundResource(R.drawable.bg_btn_primary);
                row.addView(play);

                row.setOnClickListener(v -> launchGameWithCooling(pkg));
                row.setOnLongClickListener(v -> {
                    CoolingPrefs.removePinnedGame(this, pkg);
                    rebuildGamesList();
                    toast("تمت الإزالة من القائمة السريعة");
                    return true;
                });

                LinearLayout.LayoutParams rlp = matchWrap();
                rlp.bottomMargin = dp(6);
                gamesContainer.addView(row, rlp);
            } catch (Throwable ignored) {}
        }
    }

    private void launchGameWithCooling(String pkg) {
        ensureNotifPermission();
        sendService(GameCoolService.ACTION_ENABLE_COOL);
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
            } catch (Throwable t) {
                toast("تعذر فتح اللعبة");
            }
        } else {
            toast("اللعبة غير مثبتة أو لا يمكن فتحها");
        }
    }

    private void showAddGameDialog() {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> all = pm.getInstalledApplications(0);
        List<ApplicationInfo> launchable = new ArrayList<>();
        String self = getPackageName();

        for (ApplicationInfo ai : all) {
            if (ai.packageName.equals(self)) continue;
            if (pm.getLaunchIntentForPackage(ai.packageName) != null) {
                launchable.add(ai);
            }
        }
        Collections.sort(launchable, Comparator.comparing(a -> {
            CharSequence l = pm.getApplicationLabel(a);
            return l != null ? l.toString().toLowerCase() : a.packageName;
        }));

        if (launchable.isEmpty()) {
            toast("لا توجد تطبيقات متاحة للإضافة");
            return;
        }

        CharSequence[] names = new CharSequence[launchable.size()];
        for (int i = 0; i < launchable.size(); i++) {
            CharSequence l = pm.getApplicationLabel(launchable.get(i));
            names[i] = l != null ? l : launchable.get(i).packageName;
        }

        new AlertDialog.Builder(this)
                .setTitle("اختر لعبة لإضافتها")
                .setItems(names, (dialog, which) -> {
                    String pkg = launchable.get(which).packageName;
                    CoolingPrefs.addPinnedGame(this, pkg);
                    rebuildGamesList();
                    showFeedback("تمت إضافة " + names[which] + " للقائمة السريعة.");
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private boolean isInstalled(PackageManager pm, String pkg) {
        try {
            pm.getApplicationInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void sendService(String action) {
        Intent i = new Intent(this, GameCoolService.class);
        i.setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !GameCoolService.isRunning) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (Throwable t) {
            toast("تعذر تشغيل خدمة التبريد");
        }
    }

    private void openOverlaySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            toast("افتح إعدادات التطبيق ثم فعّل العرض فوق التطبيقات");
        }
    }

    private void openWriteSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            toast("افتح إعدادات التطبيق ثم فعّل تعديل إعدادات النظام");
        }
    }

    private void openDndSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        } catch (Throwable t) {
            toast("افتح الإعدادات ثم فعّل إذن عدم الإزعاج للتطبيق");
        }
    }

    private void ensureNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !CoolingController.canNotify(this)) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackgroundResource(R.drawable.bg_card);
        return card;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(12);
        return lp;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private TextView sectionTitle(String text) {
        TextView tv = tv(text, 14, true, "#F1F5F9");
        tv.setPadding(0, 0, 0, dp(2));
        return tv;
    }

    private TextView[] makeMetricBox(LinearLayout row, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(9), dp(10), dp(9));
        box.setBackgroundResource(R.drawable.bg_inner);

        TextView l = tv(label, 11, false, "#94A3B8");
        TextView v = tv("--", 18, true, "#F1F5F9");
        v.setPadding(0, dp(2), 0, dp(1));
        TextView s = tv(" ", 10, false, "#94A3B8");

        box.addView(l);
        box.addView(v);
        box.addView(s);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        row.addView(box, lp);
        return new TextView[]{v, s};
    }

    private View makeSwitchRow(String label, boolean initial, Switch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView t = tv(label, 12, false, "#E2E8F0");
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);
        return row;
    }

    private TextView addPermissionRow(LinearLayout parent, String label, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(9), dp(10), dp(9));
        row.setBackgroundResource(R.drawable.bg_inner);
        row.setOnClickListener(v -> onClick.run());

        TextView t = tv(label, 12, true, "#E2E8F0");
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = tv("...", 11, true, "#CBD5E1");
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        row.addView(badge);

        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(7);
        parent.addView(row, lp);
        return badge;
    }

    private void updatePermBadge(TextView badge, boolean granted) {
        if (badge == null) return;
        badge.setText(granted ? "✓ مفعّل" : "تفعيل");
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        if (granted) {
            bg.setColor(Color.parseColor("#0A2E23"));
            badge.setTextColor(Color.parseColor("#34D399"));
        } else {
            bg.setColor(Color.parseColor("#332206"));
            bg.setStroke(dp(1), Color.parseColor("#F59E0B"));
            badge.setTextColor(Color.parseColor("#FDE68A"));
        }
        badge.setBackground(bg);
    }

    private TextView makeSecondaryBtn(String text) {
        TextView tv = tv(text, 12, true, "#E2E8F0");
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(8), dp(10), dp(8), dp(10));
        tv.setBackgroundResource(R.drawable.bg_btn_secondary);
        return tv;
    }

    private void addShortcut(LinearLayout row, String label, String action, int leftMargin, int rightMargin) {
        TextView btn = makeSecondaryBtn(label);
        btn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(action));
            } catch (Throwable t) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (Throwable ignored) {}
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(leftMargin, 0, rightMargin, 0);
        row.addView(btn, lp);
    }

    private TextView tv(String text, int sp, boolean bold, String colorHex) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(Color.parseColor(colorHex));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private void showFeedback(String msg) {
        if (feedbackTv == null) return;
        feedbackTv.setText(msg);
        feedbackTv.setVisibility(View.VISIBLE);
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
