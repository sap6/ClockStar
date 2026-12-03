package com.clockstar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.function.IntConsumer;
import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
    private static final int ACCENT_BLUE = 0xFF387AFF;
    private static final int DESTRUCTIVE_RED = 0xFFE53935;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final String[] DATE_POS_LABELS = {"Right of time", "Left of time", "Below time", "Above time"};
    private static final String[] AMPM_LABELS = {"Hidden", "Normal", "Small"};
    private static final String[] FONT_LABELS = {"Default", "Regular", "Bold", "Monospace", "Serif"};
    private static final String[] COLOR_LABELS = {
        "Auto", "Dynamic accent", "White", "Blue", "Mint", "Amber", "Coral"
    };
    private static final String[] PILL_LABELS = {"None", "Subtle", "Dynamic accent", "Blue", "Dark"};
    private static final String[] TAP_LABELS = {"Clock", "Calendar", "ClockStar settings"};

    private static final Uri[] OBSERVED_URIS = {
        Settings.Secure.getUriFor("icon_blacklist"),
        Settings.Secure.getUriFor("theme_customization_overlay_packages"),
        Settings.Global.getUriFor("quickstar_indicator_clock_date_format"),
        Settings.System.getUriFor("time_12_24"),
        Settings.System.getUriFor("status_bar_show_date"),
        Settings.System.getUriFor("display_night_theme"),
        Settings.System.getUriFor("mic_mode_enable"),
        Settings.System.getUriFor("mic_mode_wificall")
    };

    private float density;
    private int batteryPct = 85;
    private boolean isDark;
    private int bgPage, bgCard, bgChipIdle, bgSwitchOnBar, bgSwitchOffBar;
    private int textPrimary, textSecondary, dividerColor;
    private ColorStateList switchThumbTint, switchTrackTint;
    private LinearLayout contentColumn;
    private AlertDialog activeDialog;
    private String lastUiSig;

    private final Shizuku.OnRequestPermissionResultListener shizukuPermListener =
            (req, res) -> {
                if (req == SetupCli.SHIZUKU_REQ_CODE && res == PackageManager.PERMISSION_GRANTED) {
                    executeShizukuSetup();
                } else {
                    runOnUiThread(this::refreshUi);
                }
            };

    private final Shizuku.OnBinderReceivedListener shizukuBinderListener =
            () -> runOnUiThread(this::refreshUi);

    private final ContentObserver settingsObserver =
            new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    syncAndRefresh(false);
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 100);
        }
        try {
            Shizuku.addRequestPermissionResultListener(shizukuPermListener);
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderListener);
        } catch (Throwable ignored) {
        }
        resolveThemePalette();
        setupRootScaffold();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == 100 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            ClockChipManager.apply(this);
            refreshUi();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        density = getResources().getDisplayMetrics().density;
        batteryPct = readBatteryPercent();
        try {
            for (Uri uri : OBSERVED_URIS) {
                getContentResolver().registerContentObserver(uri, false, settingsObserver);
            }
        } catch (Exception ignored) {
        }
        syncAndRefresh(true);
    }

    private void syncAndRefresh(boolean forceRefresh) {
        if (computeIsNightUi() != isDark) {
            resolveThemePalette();
            setupRootScaffold();
            forceRefresh = true;
        }
        SharedPreferences p = ClockChipManager.getPrefs(this);
        LinkedHashSet<String> tokens = SamsungClockPrefs.readBlacklistTokens(getContentResolver());
        boolean inCall = p.getInt(ClockChipManager.KEY_MODE, 1) != 0 && SamsungClockPrefs.isAnyCallActive(this);
        SamsungClockPrefs.ClockState state = SamsungClockPrefs.readState(this, p, tokens, inCall);
        String sig = SamsungClockPrefs.computeStateSignature(state);
        if (state.enabled() && !ClockChipManager.isStateSynced(this, p, tokens, sig, inCall)) {
            ClockChipManager.apply(this);
        }
        if (forceRefresh || !sig.equals(lastUiSig)) refreshUi(state);
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            getContentResolver().unregisterContentObserver(settingsObserver);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        dismissActiveDialog();
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuPermListener);
            Shizuku.removeBinderReceivedListener(shizukuBinderListener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try {
                activeDialog.dismiss();
            } catch (Throwable ignored) {
            }
            activeDialog = null;
        }
    }

    private boolean computeIsNightUi() {
        int mask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (mask == Configuration.UI_MODE_NIGHT_YES) return true;
        if (mask == Configuration.UI_MODE_NIGHT_NO) return false;
        return SamsungClockPrefs.isSystemDarkTheme(this);
    }

    private void resolveThemePalette() {
        density = getResources().getDisplayMetrics().density;
        isDark = computeIsNightUi();
        bgPage = isDark ? 0xFF000000 : 0xFFF2F2F7;
        bgCard = isDark ? 0xFF17171A : 0xFFFCFCFE;
        bgChipIdle = isDark ? 0xFF25262C : 0xFFEAEAF0;
        bgSwitchOnBar = isDark ? 0xFF1F3156 : 0xFFD9E6FF;
        bgSwitchOffBar = isDark ? 0xFF1E1F24 : 0xFFE4E5EC;
        textPrimary = isDark ? 0xFFFAFAFC : 0xFF121216;
        textSecondary = isDark ? 0xFF90909A : 0xFF666672;
        dividerColor = isDark ? 0x1FFFFFFF : 0x14000000;
        int[][] states = {{android.R.attr.state_checked}, {-android.R.attr.state_checked}};
        switchThumbTint = new ColorStateList(states, new int[] {Color.WHITE, 0xFFEEEEF2});
        switchTrackTint = new ColorStateList(states, new int[] {ACCENT_BLUE, isDark ? 0xFF3A3B42 : 0xFFC6C7D0});
    }

    @SuppressWarnings("deprecation")
    private void setupRootScaffold() {
        if (getActionBar() != null) getActionBar().hide();
        getWindow().setStatusBarColor(bgPage);
        getWindow().setNavigationBarColor(bgPage);
        WindowInsetsController wic = getWindow().getInsetsController();
        if (wic != null) {
            int lightFlags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            wic.setSystemBarsAppearance(isDark ? 0 : lightFlags, lightFlags);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bgPage);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout outer = new FrameLayout(this);
        outer.setPadding(dp(16), dp(28), dp(16), dp(28));
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            outer.setPadding(dp(16) + bars.left, dp(20) + bars.top, dp(16) + bars.right, dp(28) + bars.bottom);
            return insets;
        });

        contentColumn = new LinearLayout(this);
        contentColumn.setOrientation(LinearLayout.VERTICAL);
        int colW = getResources().getConfiguration().screenWidthDp > 640 ? dp(600) : MATCH;
        FrameLayout.LayoutParams colLp = new FrameLayout.LayoutParams(colW, WRAP);
        colLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        outer.addView(contentColumn, colLp);
        scroll.addView(outer, new ViewGroup.LayoutParams(MATCH, WRAP));
        setContentView(scroll);
    }

    private void refreshUi() {
        SharedPreferences p = ClockChipManager.getPrefs(this);
        LinkedHashSet<String> tokens = SamsungClockPrefs.readBlacklistTokens(getContentResolver());
        boolean inCall = p.getInt(ClockChipManager.KEY_MODE, 1) != 0 && SamsungClockPrefs.isAnyCallActive(this);
        refreshUi(SamsungClockPrefs.readState(this, p, tokens, inCall));
    }

    private void refreshUi(SamsungClockPrefs.ClockState s) {
        if (contentColumn == null) return;
        lastUiSig = SamsungClockPrefs.computeStateSignature(s);
        SamsungClockPrefs.ClockSpec spec = SamsungClockPrefs.buildClockSpec(this, s);
        contentColumn.removeAllViews();

        TextView title = makeLabel("ClockStar", 30f, textPrimary, 700);
        title.setPadding(dp(8), dp(12), dp(8), dp(16));
        contentColumn.addView(title);

        if (!SetupCli.isFullSetupComplete(this)) addCard(buildSetupCard(), 16);
        addCard(buildMasterSwitchBar(s.enabled()), 12);
        addCard(buildStatusBarPreviewCard(s, spec), 16);
        addCard(buildClockDateCard(s), 14);
        addCard(buildAppearanceCard(s, spec), 14);
        addCard(buildActionCard(s), 14);
        addCard(buildUninstallCard(), 8);
    }

    private View buildSetupCard() {
        boolean hasSecure = SamsungClockPrefs.hasWriteSecureSettings(this);
        boolean hasSecret = SetupCli.isChannelLockscreenSecret(this);
        boolean hasNotif = SetupCli.areNotificationsAllowed(this);
        boolean shizukuUp = SetupCli.isShizukuAvailable();

        LinearLayout card = makeRoundedCard(bgCard, 26);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.addView(makeLabel("One-time setup required", 16.5f, textPrimary, 600));

        TextView body = makeLabel(
                "Grant status bar and lock screen visibility permissions once via Shizuku or ADB. Survives reboots and updates.",
                13f, textSecondary, 400);
        body.setPadding(0, dp(4), 0, dp(12));
        card.addView(body);

        card.addView(makeChecklistRow(hasSecure, "Status bar clock & QuickStar sync"));
        card.addView(makeChecklistRow(hasSecret, "Hide Lock Screen Now Bar card"));
        if (!hasNotif) card.addView(makeChecklistRow(false, "Notification permission"));

        TextView shizukuBtn = makePillButton(
                shizukuUp ? "Grant with Shizuku" : "Grant with Shizuku (Start Shizuku first)",
                ACCENT_BLUE, Color.WHITE);
        shizukuBtn.setAlpha(shizukuUp ? 1f : 0.65f);
        shizukuBtn.setOnClickListener(v -> onShizukuGrantClicked());
        LinearLayout.LayoutParams sLp = lp(MATCH, WRAP);
        sLp.topMargin = dp(12);
        sLp.bottomMargin = dp(8);
        card.addView(shizukuBtn, sLp);

        TextView adbBtn = makePillButton("Copy 1-line ADB setup command", bgChipIdle, textPrimary);
        adbBtn.setOnClickListener(v -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("ADB Setup", SetupCli.ADB_SETUP_CMD));
                Toast.makeText(this, "ADB setup command copied to clipboard", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(adbBtn, lp(MATCH, WRAP));
        return card;
    }

    private View makeChecklistRow(boolean ok, String label) {
        TextView tv = makeLabel((ok ? "✓  " : "•  ") + label, 13f, ok ? 0xFF34C759 : textSecondary, 500);
        tv.setPadding(0, dp(2), 0, dp(2));
        return tv;
    }

    private void onShizukuGrantClicked() {
        if (!SetupCli.isShizukuAvailable()) {
            Toast.makeText(this, "Shizuku service is not running. Start Shizuku or use the ADB command.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!SetupCli.hasShizukuPermission()) {
            SetupCli.requestShizukuPermission();
            return;
        }
        executeShizukuSetup();
    }

    private void executeShizukuSetup() {
        Context appCtx = getApplicationContext();
        new Thread(() -> {
            try {
                boolean ok = SetupCli.runShizukuSetup(appCtx);
                postUiToast(ok ? "Setup complete!" : "Permissions applied", Toast.LENGTH_SHORT, true);
            } catch (Exception e) {
                postUiToast("Shizuku setup error: " + e.getMessage(), Toast.LENGTH_LONG, false);
            }
        }).start();
    }

    private void postUiToast(String msg, int duration, boolean refresh) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, msg, duration).show();
            if (refresh) refreshUi();
        });
    }

    private View buildMasterSwitchBar(boolean enabled) {
        LinearLayout bar = makeRoundedCard(enabled ? bgSwitchOnBar : bgSwitchOffBar, 26);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(22), dp(15), dp(18), dp(15));
        bar.addView(makeLabel(enabled ? "On" : "Off", 17.5f, textPrimary, 600), lpWeight());
        Switch sw = makeStyledSwitch(enabled);
        sw.setClickable(false);
        bar.addView(sw);
        bar.setOnClickListener(v -> {
            ClockChipManager.setEnabledAndApply(this, !enabled);
            refreshUi();
        });
        return bar;
    }

    private View buildStatusBarPreviewCard(
            SamsungClockPrefs.ClockState s, SamsungClockPrefs.ClockSpec spec) {
        boolean darkSurface = s.darkTheme();
        boolean chipActive = s.enabled() && !s.inCall();

        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(18), dp(10), dp(18), dp(10));
        strip.setBackground(makeStrokeDrawable(
                darkSurface ? 0xFF131418 : 0xFFE9ECF2, 19f, darkSurface ? 0x1AFFFFFF : 0x14000000));

        int stockColor = darkSurface ? SamsungClockPrefs.STATUS_BAR_LIGHT_TEXT : SamsungClockPrefs.STATUS_BAR_DARK_TEXT;
        int fgColor = chipActive ? spec.textColor() : stockColor;
        boolean stacked = chipActive && spec.stacked();
        boolean dateTop = stacked && s.datePos() == SamsungClockPrefs.DATE_POS_ABOVE;

        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        clockBox.addView(makePreviewClock(
                chipActive ? spec.format24() : spec.stockFormat24(),
                chipActive ? spec.format12() : spec.stockFormat12(),
                chipActive ? spec.textSizeDp() : SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP,
                fgColor, chipActive && s.showSec() && !dateTop));
        if (stacked) {
            TextClock line2 = makePreviewClock(
                    spec.line2Format24(), spec.line2Format12(), spec.line2TextSizeDp(), fgColor, s.showSec() && dateTop);
            LinearLayout.LayoutParams l2Lp = lp(WRAP, WRAP);
            l2Lp.topMargin = dp(-2f);
            clockBox.addView(line2, l2Lp);
        }

        LinearLayout.LayoutParams clockLp = lp(WRAP, dp(20));
        if (chipActive && spec.chipBgColor() != 0) {
            clockBox.setBackground(makeStrokeDrawable(spec.chipBgColor(), 10f, 0));
            clockBox.setPaddingRelative(
                    dp(5f + s.effectiveLeftGapDp()), 0, dp(5f + s.effectiveRightGapDp()), 0);
        } else if (chipActive) {
            clockLp.setMarginStart(dp(s.effectiveLeftGapDp()));
            clockLp.setMarginEnd(dp(s.effectiveRightGapDp()));
        }
        strip.addView(clockBox, clockLp);
        strip.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
        strip.addView(new StatusBarIconsView(this, darkSurface, batteryPct), lp(dp(64), dp(17)));
        return strip;
    }

    private TextClock makePreviewClock(
            CharSequence fmt24, CharSequence fmt12, float sizeDp, int color, boolean tickSeconds) {
        TextClock clock = new TextClock(this);
        clock.setTypeface(SamsungClockPrefs.secFont(600));
        clock.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        clock.setTextColor(color);
        clock.setFontFeatureSettings("tnum");
        clock.setIncludeFontPadding(false);
        clock.setMaxLines(1);
        clock.setEllipsize(null);
        clock.setFormat24Hour(fmt24);
        clock.setFormat12Hour(fmt12);
        clock.setRequestedFrameRate(tickSeconds ? 1.0f : View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE);
        return clock;
    }

    private int readBatteryPercent() {
        try {
            BatteryManager bm = getSystemService(BatteryManager.class);
            if (bm != null) {
                int cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                if (cap >= 1 && cap <= 100) return cap;
            }
        } catch (Throwable ignored) {
        }
        return 85;
    }

    private View buildClockDateCard(SamsungClockPrefs.ClockState s) {
        LinearLayout card = makeRoundedCard(bgCard, 26);
        addRow(card, makePrefSwitchRow("Show seconds", s.showSec(), SamsungClockPrefs.KEY_SHOW_SECONDS));
        if (s.showSec()) {
            addRow(card, makePrefSwitchRow("Smaller seconds", s.smallSec(), SamsungClockPrefs.KEY_SMALL_SECONDS));
        }
        addRow(card, makeSwitchRow("Show date", s.showDate(), v -> {
            if (ensureWritePermissionOrWarn()) {
                applyChange(() -> SamsungClockPrefs.setShowDateEnabled(this, !s.showDate()));
            }
        }));
        if (s.showDate()) {
            Date now = new Date();
            String[] fmtLabels = new String[6];
            for (int i = 0; i < 6; i++) fmtLabels[i] = SamsungClockPrefs.formatDatePreview(s.locale(), i, now);
            addRow(card, makeValueRow("Date format", fmtLabels[s.dateFmt()], v -> {
                if (ensureWritePermissionOrWarn()) {
                    showChoiceDialog("Date format", fmtLabels, s.dateFmt(),
                            w -> SamsungClockPrefs.setQuickStarDateFormat(this, w));
                }
            }));
            addRow(card, makePrefChoiceRow("Date position", DATE_POS_LABELS, s.datePos(), SamsungClockPrefs.KEY_DATE_POSITION));
        }
        if (!s.is24h()) {
            addRow(card, makeValueRow("AM/PM", AMPM_LABELS[s.amPmStyle()], v -> {
                if (ensureWritePermissionOrWarn()) {
                    showChoiceDialog("AM/PM", AMPM_LABELS, s.amPmStyle(),
                            w -> SamsungClockPrefs.setAmPmStyle(this, w));
                }
            }));
            addRow(card, makePrefSwitchRow("Leading zero", s.pad12h(), SamsungClockPrefs.KEY_LEADING_ZERO_12H));
        }
        addRow(card, makeValueRow("Time format", s.is24h() ? "24-hour" : "12-hour", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_DATE_SETTINGS));
            } catch (Exception ignored) {
            }
        }));
        card.setAlpha(s.enabled() ? 1f : 0.6f);
        return card;
    }

    private View buildAppearanceCard(
            SamsungClockPrefs.ClockState s, SamsungClockPrefs.ClockSpec spec) {
        LinearLayout card = makeRoundedCard(bgCard, 26);
        addRow(card, makePrefChoiceRow("Font style", FONT_LABELS, s.fontStyle(), SamsungClockPrefs.KEY_FONT_STYLE));
        addRow(card, makePrefChoiceRow("Text color", COLOR_LABELS, s.colorMode(), SamsungClockPrefs.KEY_TEXT_COLOR_MODE));
        addRow(card, makePrefChoiceRow("Background pill", PILL_LABELS, s.pillStyle(), SamsungClockPrefs.KEY_PILL_STYLE));
        addRow(card, makeTextSizeStepperRow(s.textSizeDp(), spec));
        float minGap = s.minGapDp();
        addRow(card, makeGapStepperRow("Left gap", s.effectiveLeftGapDp(), minGap, SamsungClockPrefs.KEY_START_OFFSET_DP));
        addRow(card, makeGapStepperRow("Right gap", s.effectiveRightGapDp(), minGap, SamsungClockPrefs.KEY_END_OFFSET_DP));
        card.setAlpha(s.enabled() ? 1f : 0.6f);
        return card;
    }

    private View buildActionCard(SamsungClockPrefs.ClockState s) {
        LinearLayout card = makeRoundedCard(bgCard, 26);
        boolean showIcon = SamsungClockPrefs.isLauncherIconEnabled(this);
        addRow(card, makePrefChoiceRow("Tap action", TAP_LABELS, s.tapAction(), SamsungClockPrefs.KEY_TAP_ACTION));
        addRow(card, makeSwitchRow("Show app on Home screen", showIcon, v -> {
            SamsungClockPrefs.setLauncherIconEnabled(this, !showIcon);
            refreshUi();
        }));
        return card;
    }

    private View buildUninstallCard() {
        LinearLayout card = makeRoundedCard(bgCard, 26);
        TextView btn = makeLabel("Uninstall", 15.5f, DESTRUCTIVE_RED, 600);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(20), dp(16), dp(20), dp(16));
        btn.setOnClickListener(v -> {
            ClockChipManager.restoreStockAndPrepareUninstall(this);
            refreshUi();
            Uri pkgUri = Uri.parse("package:" + getPackageName());
            try {
                startActivity(new Intent(Intent.ACTION_DELETE, pkgUri));
            } catch (Exception ignored) {
                try {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri));
                } catch (Exception ignored2) {
                }
            }
        });
        card.addView(btn);
        return card;
    }

    private void applyChange(Runnable mutation) {
        mutation.run();
        ClockChipManager.apply(this);
        refreshUi();
    }

    private void showChoiceDialog(String title, String[] labels, int cur, IntConsumer onSelected) {
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, cur, (d, which) -> {
                    applyChange(() -> onSelected.accept(which));
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .setOnDismissListener(d -> {
                    if (activeDialog == d) activeDialog = null;
                })
                .show();
    }

    private boolean ensureWritePermissionOrWarn() {
        if (SamsungClockPrefs.hasWriteSecureSettings(this)) return true;
        Toast.makeText(this, "Complete the one-time Shizuku or ADB setup above first.", Toast.LENGTH_SHORT).show();
        return false;
    }

    private void addRow(LinearLayout card, View row) {
        if (card.getChildCount() > 0) {
            View line = new View(this);
            line.setBackgroundColor(dividerColor);
            LinearLayout.LayoutParams dLp = lp(MATCH, Math.max(1, dp(0.7f)));
            dLp.setMargins(dp(20), 0, dp(20), 0);
            card.addView(line, dLp);
        }
        card.addView(row);
    }

    private LinearLayout makeRow(int padEndDp, int padVertDp, String titleText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(padVertDp), dp(padEndDp), dp(padVertDp));
        row.addView(makeLabel(titleText, 16f, textPrimary, 500), lpWeight());
        return row;
    }

    private View makePrefSwitchRow(String title, boolean checked, String prefKey) {
        return makeSwitchRow(title, checked, v -> applyChange(() -> SamsungClockPrefs.setBool(this, prefKey, !checked)));
    }

    private View makeSwitchRow(String title, boolean checked, View.OnClickListener onClick) {
        LinearLayout row = makeRow(18, 15, title);
        Switch sw = makeStyledSwitch(checked);
        sw.setClickable(false);
        row.addView(sw);
        row.setOnClickListener(onClick);
        return row;
    }

    private View makePrefChoiceRow(String title, String[] labels, int cur, String prefKey) {
        return makeValueRow(title, labels[cur], v -> showChoiceDialog(
                title, labels, cur, w -> SamsungClockPrefs.setInt(this, prefKey, w, labels.length - 1)));
    }

    private View makeValueRow(String title, String value, View.OnClickListener onClick) {
        LinearLayout row = makeRow(20, 15, title);
        row.addView(makeLabel(value, 14f, ACCENT_BLUE, 500));
        row.setOnClickListener(onClick);
        return row;
    }

    private View makeTextSizeStepperRow(float stored, SamsungClockPrefs.ClockSpec spec) {
        float eff = spec.effectiveSizeDp();
        float maxFit = spec.maxFitSizeDp();
        boolean atCap = eff >= maxFit - 0.05f && maxFit < SamsungClockPrefs.MAX_TEXT_SIZE_DP - 0.05f;
        boolean modified = Math.abs(stored - SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP) >= 0.01f;
        String value = formatDpNum(eff) + " dp" + (atCap ? " (max)" : "");
        boolean canShrink = eff > SamsungClockPrefs.MIN_TEXT_SIZE_DP + 0.05f;
        boolean canGrow = eff < maxFit - 0.05f && stored < SamsungClockPrefs.MAX_TEXT_SIZE_DP - 0.01f;
        Runnable onReset = modified
                ? () -> applyChange(() -> SamsungClockPrefs.setDp(
                        this, SamsungClockPrefs.KEY_TEXT_SIZE_DP,
                        SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP, SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP,
                        SamsungClockPrefs.MIN_TEXT_SIZE_DP, SamsungClockPrefs.MAX_TEXT_SIZE_DP))
                : null;
        Runnable onMinus = () -> {
            float next = Math.max(
                    SamsungClockPrefs.MIN_TEXT_SIZE_DP,
                    (float) (Math.floor((eff - 0.05f) * 2.0f) / 2.0f));
            applyChange(() -> SamsungClockPrefs.setDp(
                    this, SamsungClockPrefs.KEY_TEXT_SIZE_DP, next,
                    SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP,
                    SamsungClockPrefs.MIN_TEXT_SIZE_DP, SamsungClockPrefs.MAX_TEXT_SIZE_DP));
        };
        Runnable onPlus = () -> applyChange(() -> SamsungClockPrefs.setDp(
                this, SamsungClockPrefs.KEY_TEXT_SIZE_DP, stored + 0.5f,
                SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP,
                SamsungClockPrefs.MIN_TEXT_SIZE_DP, SamsungClockPrefs.MAX_TEXT_SIZE_DP));
        return buildStepperRow("Text size", value, modified, onReset, canShrink, onMinus, canGrow, onPlus);
    }

    private View makeGapStepperRow(String title, float cur, float min, String prefKey) {
        boolean modified = Math.abs(cur) >= 0.01f;
        Runnable onReset = modified
                ? () -> applyChange(() -> SamsungClockPrefs.setDp(this, prefKey, 0f, 0f, min, SamsungClockPrefs.MAX_GAP_DP))
                : null;
        return buildStepperRow(
                title, formatSignedGapDp(cur), modified, onReset,
                cur > min + 0.01f, () -> applyChange(() -> SamsungClockPrefs.setDp(this, prefKey, cur - 0.5f, 0f, min, SamsungClockPrefs.MAX_GAP_DP)),
                cur < SamsungClockPrefs.MAX_GAP_DP - 0.01f, () -> applyChange(() -> SamsungClockPrefs.setDp(this, prefKey, cur + 0.5f, 0f, min, SamsungClockPrefs.MAX_GAP_DP)));
    }

    private View buildStepperRow(
            String title, String value, boolean modified, Runnable onReset,
            boolean canMinus, Runnable onMinus, boolean canPlus, Runnable onPlus) {
        LinearLayout row = makeRow(16, 11, title);
        TextView val = makeLabel(value, 13.5f, modified ? ACCENT_BLUE : textSecondary, 500);
        val.setFontFeatureSettings("tnum");
        val.setSingleLine(true);
        val.setPadding(dp(8), dp(6), dp(10), dp(6));
        if (onReset != null) val.setOnClickListener(v -> onReset.run());
        row.addView(val);

        LinearLayout.LayoutParams mLp = lp(dp(34), dp(34));
        mLp.setMarginEnd(dp(6));
        row.addView(makeStepButton("−", canMinus, onMinus), mLp);
        row.addView(makeStepButton("+", canPlus, onPlus), lp(dp(34), dp(34)));
        return row;
    }

    private TextView makeStepButton(String symbol, boolean enabledBtn, Runnable onClick) {
        TextView btn = makeLabel(symbol, 18f, textPrimary, 600);
        btn.setGravity(Gravity.CENTER);
        btn.setAlpha(enabledBtn ? 1f : 0.35f);
        btn.setBackground(makeStrokeDrawable(bgChipIdle, 17f, 0));
        if (enabledBtn) btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private static String formatDpNum(float v) {
        return Math.abs(v - Math.round(v)) < 0.01f
                ? String.valueOf(Math.round(v))
                : String.format(Locale.US, "%.1f", v);
    }

    private static String formatSignedGapDp(float v) {
        if (Math.abs(v) < 0.01f) return "0 dp";
        return (v > 0f ? "+" : "") + formatDpNum(v) + " dp";
    }

    private TextView makePillButton(String label, int bgColor, int fgColor) {
        TextView btn = makeLabel(label, 14.5f, fgColor, 600);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(16), dp(12), dp(16), dp(12));
        btn.setBackground(makeStrokeDrawable(bgColor, 22f, 0));
        return btn;
    }

    private TextView makeLabel(String text, float sp, int color, int weight) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (weight > 400) tv.setTypeface(SamsungClockPrefs.secFont(weight));
        return tv;
    }

    private Switch makeStyledSwitch(boolean checked) {
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setThumbTintList(switchThumbTint);
        sw.setTrackTintList(switchTrackTint);
        return sw;
    }

    private void addCard(View card, int bottomMarginDp) {
        LinearLayout.LayoutParams params = lp(MATCH, WRAP);
        params.bottomMargin = dp(bottomMarginDp);
        contentColumn.addView(card, params);
    }

    private LinearLayout makeRoundedCard(int color, float radiusDp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(makeStrokeDrawable(color, radiusDp, 0));
        return box;
    }

    private GradientDrawable makeStrokeDrawable(int fill, float radiusDp, int stroke) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(radiusDp));
        if (stroke != 0) bg.setStroke(Math.max(1, dp(0.8f)), stroke);
        return bg;
    }

    private static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private static LinearLayout.LayoutParams lpWeight() {
        return new LinearLayout.LayoutParams(0, WRAP, 1f);
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private float dpF(float v) {
        return v * density;
    }

    private final class StatusBarIconsView extends View {
        private final boolean lightIcons;
        private final int batteryPct;
        private final String pctStr;
        private final float textOffsetY;
        private final float[] barHeights;
        private final float[] wifiRadii;
        private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF tmpRect = new RectF();
        private final Path pillPath = new Path();

        StatusBarIconsView(Activity ctx, boolean lightIcons, int batteryPct) {
            super(ctx);
            this.lightIcons = lightIcons;
            this.batteryPct = Math.max(1, Math.min(100, batteryPct));
            this.pctStr = String.valueOf(this.batteryPct);
            this.barHeights = new float[] {dpF(3.6f), dpF(6.2f), dpF(8.8f), dpF(11.4f)};
            this.wifiRadii = new float[] {dpF(3.9f), dpF(6.7f), dpF(9.5f)};

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setStrokeWidth(dpF(1.5f));

            textPaint.setTypeface(SamsungClockPrefs.secFont(700));
            textPaint.setTextSize(dpF(10.8f));
            textPaint.setFontFeatureSettings("tnum");
            textPaint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            textOffsetY = -(fm.ascent + fm.descent) * 0.5f;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float cy = getHeight() * 0.5f;
            int iconColor = lightIcons ? 0xEDFFFFFF : 0xD91C1C1E;

            float pillW = dpF(25f);
            float pillH = dpF(13.6f);
            float pillLeft = w - pillW;
            float pillTop = cy - pillH * 0.5f;
            float pillBottom = pillTop + pillH;

            pillPath.reset();
            tmpRect.set(pillLeft, pillTop, w, pillBottom);
            pillPath.addRoundRect(tmpRect, pillH * 0.5f, pillH * 0.5f, Path.Direction.CW);

            shapePaint.setStyle(Paint.Style.FILL);
            shapePaint.setColor(lightIcons ? 0x6BFFFFFF : 0x451C1C1E);
            canvas.drawPath(pillPath, shapePaint);

            float fillRight = pillLeft + pillW * (batteryPct / 100f);
            canvas.save();
            canvas.clipPath(pillPath);
            shapePaint.setColor(lightIcons ? 0xF2FFFFFF : 0xE01C1C1E);
            canvas.drawRect(pillLeft, pillTop, fillRight, pillBottom, shapePaint);
            canvas.restore();

            float textX = pillLeft + pillW * 0.5f;
            float textY = cy + textOffsetY;
            drawClippedPct(canvas, pillLeft, pillTop, fillRight, pillBottom, textX, textY, lightIcons ? 0xEE131418 : 0xF7FFFFFF);
            drawClippedPct(canvas, fillRight, pillTop, w, pillBottom, textX, textY, lightIcons ? 0xF2FFFFFF : 0xDD1C1C1E);

            float sigRight = pillLeft - dpF(5.5f);
            float barW = dpF(1.9f);
            float barGap = dpF(1.5f);
            float baseY = cy + dpF(5.5f);
            shapePaint.setColor(iconColor);
            for (int i = 0; i < 4; i++) {
                float x1 = sigRight - (3 - i) * (barW + barGap);
                tmpRect.set(x1 - barW, baseY - barHeights[i], x1, baseY);
                canvas.drawRoundRect(tmpRect, barW * 0.5f, barW * 0.5f, shapePaint);
            }

            float wx = (sigRight - 4f * barW - 3f * barGap) - dpF(12.2f);
            float wy = baseY - dpF(0.6f);
            canvas.drawCircle(wx, wy - dpF(0.9f), dpF(1.25f), shapePaint);
            arcPaint.setColor(iconColor);
            for (float r : wifiRadii) {
                tmpRect.set(wx - r, wy - r, wx + r, wy + r);
                canvas.drawArc(tmpRect, 225f, 90f, false, arcPaint);
            }
        }

        private void drawClippedPct(Canvas c, float l, float t, float r, float b, float x, float y, int color) {
            c.save();
            c.clipRect(l, t, r, b);
            textPaint.setColor(color);
            c.drawText(pctStr, x, y, textPaint);
            c.restore();
        }
    }
}
