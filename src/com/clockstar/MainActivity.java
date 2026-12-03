package com.clockstar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextPaint;
import android.text.TextUtils;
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
import java.util.Locale;
import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
    private static final int ACCENT_BLUE = 0xFF387AFF;
    private static final int DESTRUCTIVE_RED = 0xFFE53935;

    private static final Uri[] OBSERVED_URIS = {
        Settings.Secure.getUriFor("icon_blacklist"),
        Settings.Global.getUriFor("quickstar_indicator_clock_date_format"),
        Settings.System.getUriFor("time_12_24"),
        Settings.System.getUriFor("status_bar_show_date"),
        Settings.System.getUriFor("display_night_theme"),
        Settings.System.getUriFor("mic_mode_enable"),
        Settings.System.getUriFor("mic_mode_wificall")
    };

    private interface GapSetter {
        void set(float dpVal);
    }

    private boolean isDark;
    private int bgPage;
    private int bgCard;
    private int bgChipIdle;
    private int bgSwitchOnBar;
    private int bgSwitchOffBar;
    private int textPrimary;
    private int textSecondary;
    private int dividerColor;
    private LinearLayout contentColumn;

    private final Shizuku.OnRequestPermissionResultListener shizukuPermListener =
            (requestCode, grantResult) -> {
                if (requestCode == SetupCli.SHIZUKU_REQ_CODE
                        && grantResult == PackageManager.PERMISSION_GRANTED) {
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
                    ClockChipManager.apply(MainActivity.this);
                    refreshUi();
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
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            ClockChipManager.apply(this);
            refreshUi();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            for (Uri uri : OBSERVED_URIS) {
                getContentResolver().registerContentObserver(uri, false, settingsObserver);
            }
        } catch (Exception ignored) {
        }
        if (computeIsNightUi() != isDark) {
            resolveThemePalette();
            setupRootScaffold();
        }
        ClockChipManager.apply(this);
        refreshUi();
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
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuPermListener);
            Shizuku.removeBinderReceivedListener(shizukuBinderListener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private boolean computeIsNightUi() {
        int mask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (mask == Configuration.UI_MODE_NIGHT_YES) return true;
        if (mask == Configuration.UI_MODE_NIGHT_NO) return false;
        return SamsungClockPrefs.isSystemDarkTheme(this);
    }

    private void resolveThemePalette() {
        isDark = computeIsNightUi();
        if (isDark) {
            bgPage = 0xFF000000;
            bgCard = 0xFF17171A;
            bgChipIdle = 0xFF25262C;
            bgSwitchOnBar = 0xFF1F3156;
            bgSwitchOffBar = 0xFF1E1F24;
            textPrimary = 0xFFFAFAFC;
            textSecondary = 0xFF90909A;
            dividerColor = 0x1FFFFFFF;
        } else {
            bgPage = 0xFFF2F2F7;
            bgCard = 0xFFFCFCFE;
            bgChipIdle = 0xFFEAEAF0;
            bgSwitchOnBar = 0xFFD9E6FF;
            bgSwitchOffBar = 0xFFE4E5EC;
            textPrimary = 0xFF121216;
            textSecondary = 0xFF666672;
            dividerColor = 0x14000000;
        }
    }

    @SuppressWarnings("deprecation")
    private void setupRootScaffold() {
        if (getActionBar() != null) getActionBar().hide();
        getWindow().setStatusBarColor(bgPage);
        getWindow().setNavigationBarColor(bgPage);
        WindowInsetsController wic = getWindow().getInsetsController();
        if (wic != null) {
            int lightFlags =
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            wic.setSystemBarsAppearance(isDark ? 0 : lightFlags, lightFlags);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bgPage);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout outerWrapper = new FrameLayout(this);
        outerWrapper.setPadding(dp(16), dp(28), dp(16), dp(28));
        scroll.setOnApplyWindowInsetsListener(
                (v, insets) -> {
                    Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                    outerWrapper.setPadding(
                            dp(16) + bars.left,
                            dp(20) + bars.top,
                            dp(16) + bars.right,
                            dp(28) + bars.bottom);
                    return insets;
                });

        contentColumn = new LinearLayout(this);
        contentColumn.setOrientation(LinearLayout.VERTICAL);

        int colWidth =
                getResources().getConfiguration().screenWidthDp > 640
                        ? dp(600)
                        : ViewGroup.LayoutParams.MATCH_PARENT;
        FrameLayout.LayoutParams colLp =
                new FrameLayout.LayoutParams(colWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        colLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        outerWrapper.addView(contentColumn, colLp);
        scroll.addView(
                outerWrapper,
                new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    private void refreshUi() {
        if (contentColumn == null) return;
        contentColumn.removeAllViews();
        boolean enabled = ClockChipManager.isEnabled(this);

        TextView title = makeLabel("ClockStar", 30f, textPrimary, 700);
        title.setPadding(dp(8), dp(12), dp(8), dp(16));
        contentColumn.addView(title);

        if (!SetupCli.isFullSetupComplete(this)) {
            addCardWithMargin(buildSetupCard(), 16);
        }
        addCardWithMargin(buildMasterSwitchBar(enabled), 12);
        addCardWithMargin(buildStatusBarPreviewCard(enabled), 16);
        addCardWithMargin(buildSamsungClockDateCard(enabled), 14);
        addCardWithMargin(buildGapCard(enabled), 14);
        addCardWithMargin(buildHomeIconCard(), 14);
        addCardWithMargin(buildUninstallCard(), 8);
    }

    private View buildSetupCard() {
        boolean hasSecure = SamsungClockPrefs.hasWriteSecureSettings(this);
        boolean hasSecret = SetupCli.isChannelLockscreenSecret(this);
        boolean hasNotif = SetupCli.areNotificationsAllowed(this);
        boolean shizukuUp = SetupCli.isShizukuAvailable();

        LinearLayout card = makeRoundedCard(bgCard, 26);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.addView(makeLabel("One-time setup required", 16.5f, textPrimary, 600));

        TextView body =
                makeLabel(
                        "Grant status bar and lock screen visibility permissions once via Shizuku or ADB. Survives reboots and updates.",
                        13f,
                        textSecondary,
                        400);
        body.setPadding(0, dp(4), 0, dp(12));
        card.addView(body);

        card.addView(makeChecklistRow(hasSecure, "Status bar clock & QuickStar sync"));
        card.addView(makeChecklistRow(hasSecret, "Hide Lock Screen Now Bar card"));
        if (!hasNotif) {
            card.addView(makeChecklistRow(false, "Notification permission"));
        }

        TextView shizukuBtn =
                makePillButton(
                        shizukuUp
                                ? "Grant with Shizuku"
                                : "Grant with Shizuku (Start Shizuku first)",
                        ACCENT_BLUE,
                        Color.WHITE);
        shizukuBtn.setAlpha(shizukuUp ? 1.0f : 0.65f);
        shizukuBtn.setOnClickListener(v -> onShizukuGrantClicked());
        LinearLayout.LayoutParams sLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(12);
        sLp.bottomMargin = dp(8);
        card.addView(shizukuBtn, sLp);

        TextView adbBtn = makePillButton("Copy 1-line ADB setup command", bgChipIdle, textPrimary);
        adbBtn.setOnClickListener(
                v -> {
                    ClipboardManager cm = getSystemService(ClipboardManager.class);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("ADB Setup", SetupCli.ADB_SETUP_CMD));
                        Toast.makeText(
                                        this,
                                        "ADB setup command copied to clipboard",
                                        Toast.LENGTH_SHORT)
                                .show();
                    }
                });
        card.addView(
                adbBtn,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private View makeChecklistRow(boolean ok, String label) {
        TextView tv =
                makeLabel(
                        (ok ? "✓  " : "•  ") + label,
                        13f,
                        ok ? 0xFF34C759 : textSecondary,
                        500);
        tv.setPadding(0, dp(2), 0, dp(2));
        return tv;
    }

    private void onShizukuGrantClicked() {
        if (!SetupCli.isShizukuAvailable()) {
            Toast.makeText(
                            this,
                            "Shizuku service is not running. Start Shizuku or use the ADB command.",
                            Toast.LENGTH_LONG)
                    .show();
            return;
        }
        if (!SetupCli.hasShizukuPermission()) {
            SetupCli.requestShizukuPermission();
            return;
        }
        executeShizukuSetup();
    }

    private void executeShizukuSetup() {
        final Context appCtx = getApplicationContext();
        new Thread(
                        () -> {
                            try {
                                boolean ok = SetupCli.runShizukuSetup(appCtx);
                                runOnUiThread(
                                        () -> {
                                            if (isFinishing() || isDestroyed()) return;
                                            Toast.makeText(
                                                            this,
                                                            ok
                                                                    ? "Setup complete!"
                                                                    : "Permissions applied",
                                                            Toast.LENGTH_SHORT)
                                                    .show();
                                            refreshUi();
                                        });
                            } catch (Exception e) {
                                runOnUiThread(
                                        () -> {
                                            if (isFinishing() || isDestroyed()) return;
                                            Toast.makeText(
                                                            this,
                                                            "Shizuku setup error: "
                                                                    + e.getMessage(),
                                                            Toast.LENGTH_LONG)
                                                    .show();
                                        });
                            }
                        })
                .start();
    }

    private View buildMasterSwitchBar(boolean enabled) {
        LinearLayout bar = makeRoundedCard(enabled ? bgSwitchOnBar : bgSwitchOffBar, 26);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(22), dp(15), dp(18), dp(15));

        bar.addView(
                makeLabel(enabled ? "On" : "Off", 17.5f, textPrimary, 600),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = makeStyledSwitch(enabled);
        sw.setClickable(false);
        bar.addView(sw);

        bar.setOnClickListener(
                v -> {
                    ClockChipManager.setEnabledAndApply(this, !enabled);
                    refreshUi();
                });
        return bar;
    }

    private View buildStatusBarPreviewCard(boolean enabled) {
        SamsungClockPrefs.ClockSpec spec = SamsungClockPrefs.buildClockSpec(this);
        boolean darkSurface = SamsungClockPrefs.isSystemDarkTheme(this);
        boolean chipActive = enabled && !SamsungClockPrefs.isAnyCallActive(this);
        boolean tickSeconds = chipActive && SamsungClockPrefs.isShowSecondsEnabled(this);

        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(18), dp(10), dp(18), dp(10));

        GradientDrawable stripBg = new GradientDrawable();
        stripBg.setColor(darkSurface ? 0xFF131418 : 0xFFE9ECF2);
        stripBg.setCornerRadius(dp(19));
        stripBg.setStroke(Math.max(1, dp(0.8f)), darkSurface ? 0x1AFFFFFF : 0x14000000);
        strip.setBackground(stripBg);

        boolean useStacked = chipActive && spec.stacked;
        int stockColor =
                darkSurface
                        ? SamsungClockPrefs.STATUS_BAR_LIGHT_TEXT
                        : SamsungClockPrefs.STATUS_BAR_DARK_TEXT;
        TextClock previewClock = new TextClock(this);
        previewClock.setFormat24Hour(chipActive ? spec.format24 : spec.stockFormat24);
        previewClock.setFormat12Hour(chipActive ? spec.format12 : spec.stockFormat12);
        previewClock.setTextSize(
                TypedValue.COMPLEX_UNIT_DIP,
                chipActive ? spec.textSizeDp : SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP);
        previewClock.setTextColor(chipActive ? spec.textColor : stockColor);
        previewClock.setTypeface(secFont(600));
        previewClock.setFontFeatureSettings("tnum");
        previewClock.setIncludeFontPadding(false);
        previewClock.setSingleLine(!useStacked);
        if (useStacked) {
            previewClock.setMaxLines(2);
            previewClock.setLineSpacing(0f, 0.86f);
        }
        previewClock.setEllipsize(null);
        previewClock.setRequestedFrameRate(
                tickSeconds ? 1.0f : View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE);

        LinearLayout.LayoutParams clockLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (chipActive && spec.chipBgColor != 0) {
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor(spec.chipBgColor);
            pillBg.setCornerRadius(dp(99));
            previewClock.setBackground(pillBg);
            int pStart = dp(Math.max(2f, 5f + SamsungClockPrefs.getLeftGapDp(this)));
            int pEnd = dp(Math.max(2f, 5f + SamsungClockPrefs.getRightGapDp(this)));
            previewClock.setPaddingRelative(pStart, dp(2), pEnd, dp(2));
        } else if (chipActive) {
            clockLp.setMarginStart(dp(SamsungClockPrefs.getLeftGapDp(this)));
        }
        strip.addView(previewClock, clockLp);
        strip.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
        strip.addView(
                new StatusBarIconsView(this, darkSurface, readBatteryPercent()),
                new LinearLayout.LayoutParams(dp(64), dp(17)));
        return strip;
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

    private View buildSamsungClockDateCard(boolean enabled) {
        LinearLayout card = makeRoundedCard(bgCard, 26);
        boolean showSec = SamsungClockPrefs.isShowSecondsEnabled(this);
        boolean smallSec = SamsungClockPrefs.isSmallSecondsEnabled(this);
        boolean showDate = SamsungClockPrefs.isShowDateEnabled(this);
        int dateFmt = SamsungClockPrefs.getQuickStarDateFormat(this);
        int datePos = SamsungClockPrefs.getDatePosition(this);
        boolean is24h = SamsungClockPrefs.is24Hour(this);
        int amPmStyle = SamsungClockPrefs.getAmPmStyle(this);
        boolean pad12h = SamsungClockPrefs.isLeadingZero12hEnabled(this);
        Locale locale = SamsungClockPrefs.activeLocale(this);

        card.addView(
                makeSwitchRow(
                        "Show seconds",
                        "",
                        showSec,
                        true,
                        v -> {
                            SamsungClockPrefs.setShowSecondsEnabled(this, !showSec);
                            ClockChipManager.apply(this);
                            refreshUi();
                        }));
        card.addView(makeDivider());

        if (showSec) {
            card.addView(
                    makeSwitchRow(
                            "Smaller seconds",
                            "",
                            smallSec,
                            true,
                            v -> {
                                SamsungClockPrefs.setSmallSecondsEnabled(this, !smallSec);
                                ClockChipManager.apply(this);
                                refreshUi();
                            }));
            card.addView(makeDivider());
        }

        card.addView(
                makeSwitchRow(
                        "Show date",
                        "",
                        showDate,
                        true,
                        v -> {
                            if (!ensureWritePermissionOrWarn()) return;
                            SamsungClockPrefs.setShowDateEnabled(this, !showDate);
                            ClockChipManager.apply(this);
                            refreshUi();
                        }));
        card.addView(makeDivider());

        if (showDate) {
            card.addView(
                    makeValueRow(
                            "Date format",
                            SamsungClockPrefs.formatDatePreview(locale, dateFmt, new Date()),
                            true,
                            v -> {
                                if (ensureWritePermissionOrWarn()) {
                                    showDateFormatDialog(locale, dateFmt);
                                }
                            }));
            card.addView(makeDivider());

            String[] posLabels = {
                "Right of time", "Left of time", "Below time (2 lines)", "Above time (2 lines)"
            };
            card.addView(
                    makeValueRow(
                            "Date position",
                            posLabels[datePos],
                            true,
                            v ->
                                    showChoiceDialog(
                                            "Date position",
                                            posLabels,
                                            datePos,
                                            which -> SamsungClockPrefs.setDatePosition(this, which))));
            card.addView(makeDivider());
        }

        if (!is24h) {
            String[] amPmLabels = {"Hidden", "Normal", "Small"};
            card.addView(
                    makeValueRow(
                            "AM/PM",
                            amPmLabels[amPmStyle],
                            true,
                            v -> {
                                if (!ensureWritePermissionOrWarn()) return;
                                showChoiceDialog(
                                        "AM/PM",
                                        amPmLabels,
                                        amPmStyle,
                                        which -> SamsungClockPrefs.setAmPmStyle(this, which));
                            }));
            card.addView(makeDivider());

            card.addView(
                    makeSwitchRow(
                            "Leading zero",
                            "",
                            pad12h,
                            true,
                            v -> {
                                SamsungClockPrefs.setLeadingZero12hEnabled(this, !pad12h);
                                ClockChipManager.apply(this);
                                refreshUi();
                            }));
            card.addView(makeDivider());
        }

        card.addView(
                makeValueRow(
                        "Time format",
                        is24h ? "24-hour" : "12-hour",
                        true,
                        v -> {
                            try {
                                startActivity(new Intent(Settings.ACTION_DATE_SETTINGS));
                            } catch (Exception ignored) {
                            }
                        }));
        card.setAlpha(enabled ? 1.0f : 0.6f);
        return card;
    }

    private void showDateFormatDialog(Locale locale, int currentFmt) {
        Date now = new Date();
        String[] labels = new String[6];
        for (int i = 0; i < 6; i++) {
            labels[i] = SamsungClockPrefs.formatDatePreview(locale, i, now);
        }
        showChoiceDialog(
                "Date format",
                labels,
                currentFmt,
                which -> SamsungClockPrefs.setQuickStarDateFormat(this, which));
    }

    private void showChoiceDialog(
            String title,
            String[] labels,
            int currentIdx,
            java.util.function.IntConsumer onSelected) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(
                        labels,
                        currentIdx,
                        (dialog, which) -> {
                            onSelected.accept(which);
                            ClockChipManager.apply(this);
                            refreshUi();
                            dialog.dismiss();
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private View buildGapCard(boolean enabled) {
        LinearLayout card = makeRoundedCard(bgCard, 26);
        int fontStyle = SamsungClockPrefs.getFontStyle(this);
        int colorMode = SamsungClockPrefs.getTextColorMode(this);
        int pillStyle = SamsungClockPrefs.getPillStyle(this);
        float sizeDp = SamsungClockPrefs.getTextSizeDp(this);
        float leftDp = SamsungClockPrefs.getLeftGapDp(this);
        float rightDp = SamsungClockPrefs.getRightGapDp(this);

        String[] fontLabels = {"Default", "Regular", "Bold", "Monospace", "Serif"};
        card.addView(
                makeValueRow(
                        "Font style",
                        fontLabels[fontStyle],
                        true,
                        v ->
                                showChoiceDialog(
                                        "Font style",
                                        fontLabels,
                                        fontStyle,
                                        which -> SamsungClockPrefs.setFontStyle(this, which))));
        card.addView(makeDivider());

        String[] colorLabels = {
            "Auto", "Dynamic accent", "White", "Blue", "Mint", "Amber", "Coral"
        };
        card.addView(
                makeValueRow(
                        "Text color",
                        colorLabels[colorMode],
                        true,
                        v ->
                                showChoiceDialog(
                                        "Text color",
                                        colorLabels,
                                        colorMode,
                                        which ->
                                                SamsungClockPrefs.setTextColorMode(this, which))));
        card.addView(makeDivider());

        String[] pillLabels = {"None", "Subtle", "Dynamic accent", "Blue", "Dark"};
        card.addView(
                makeValueRow(
                        "Background pill",
                        pillLabels[pillStyle],
                        true,
                        v ->
                                showChoiceDialog(
                                        "Background pill",
                                        pillLabels,
                                        pillStyle,
                                        which -> SamsungClockPrefs.setPillStyle(this, which))));
        card.addView(makeDivider());

        card.addView(
                makeStepperRow(
                        "Text size",
                        formatSizeDp(sizeDp),
                        sizeDp,
                        SamsungClockPrefs.DEFAULT_TEXT_SIZE_DP,
                        SamsungClockPrefs.MIN_TEXT_SIZE_DP,
                        SamsungClockPrefs.MAX_TEXT_SIZE_DP,
                        v -> SamsungClockPrefs.setTextSizeDp(this, v)));
        card.addView(makeDivider());
        card.addView(
                makeStepperRow(
                        "Left gap",
                        formatGapDp(leftDp),
                        leftDp,
                        0.0f,
                        SamsungClockPrefs.MIN_GAP_DP,
                        SamsungClockPrefs.MAX_GAP_DP,
                        v -> SamsungClockPrefs.setLeftGapDp(this, v)));
        card.addView(makeDivider());
        card.addView(
                makeStepperRow(
                        "Right gap",
                        formatGapDp(rightDp),
                        rightDp,
                        0.0f,
                        SamsungClockPrefs.MIN_GAP_DP,
                        SamsungClockPrefs.MAX_GAP_DP,
                        v -> SamsungClockPrefs.setRightGapDp(this, v)));
        card.setAlpha(enabled ? 1.0f : 0.6f);
        return card;
    }

    private View buildHomeIconCard() {
        LinearLayout card = makeRoundedCard(bgCard, 26);
        int tapAction = SamsungClockPrefs.getTapAction(this);
        boolean showIcon = SamsungClockPrefs.isLauncherIconEnabled(this);

        String[] tapLabels = {"Clock", "Calendar", "ClockStar settings"};
        card.addView(
                makeValueRow(
                        "Tap action",
                        tapLabels[tapAction],
                        true,
                        v ->
                                showChoiceDialog(
                                        "Tap action",
                                        tapLabels,
                                        tapAction,
                                        which -> SamsungClockPrefs.setTapAction(this, which))));
        card.addView(makeDivider());

        card.addView(
                makeSwitchRow(
                        "Show app on Home screen",
                        "",
                        showIcon,
                        true,
                        v -> {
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
        btn.setOnClickListener(
                v -> {
                    ClockChipManager.restoreStockAndPrepareUninstall(this);
                    refreshUi();
                    Uri pkgUri = Uri.parse("package:" + getPackageName());
                    try {
                        startActivity(new Intent(Intent.ACTION_DELETE, pkgUri));
                    } catch (Exception ignored) {
                        try {
                            startActivity(
                                    new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri));
                        } catch (Exception ignored2) {
                        }
                    }
                });
        card.addView(btn);
        return card;
    }

    private boolean ensureWritePermissionOrWarn() {
        if (SamsungClockPrefs.hasWriteSecureSettings(this)) return true;
        Toast.makeText(
                        this,
                        "Complete the one-time Shizuku or ADB setup above first.",
                        Toast.LENGTH_SHORT)
                .show();
        return false;
    }

    private View makeSwitchRow(
            String titleText,
            String summaryText,
            boolean checked,
            boolean rowEnabled,
            View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(15), dp(18), dp(15));
        row.setAlpha(rowEnabled ? 1.0f : 0.45f);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(makeLabel(titleText, 16f, textPrimary, 500));

        if (!TextUtils.isEmpty(summaryText)) {
            TextView s = makeLabel(summaryText, 12.5f, textSecondary, 400);
            s.setPadding(0, dp(2), dp(8), 0);
            textCol.addView(s);
        }

        row.addView(
                textCol,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = makeStyledSwitch(checked);
        sw.setClickable(false);
        row.addView(sw);
        if (rowEnabled) row.setOnClickListener(onClick);
        return row;
    }

    private View makeValueRow(
            String titleText, String valueText, boolean rowEnabled, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(15), dp(20), dp(15));
        row.setAlpha(rowEnabled ? 1.0f : 0.42f);

        row.addView(
                makeLabel(titleText, 16f, textPrimary, 500),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(makeLabel(valueText, 14f, ACCENT_BLUE, 500));
        if (rowEnabled) row.setOnClickListener(onClick);
        return row;
    }

    private View makeStepperRow(
            String titleText,
            String valueText,
            float curDp,
            float defaultDp,
            float minDp,
            float maxDp,
            GapSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(11), dp(16), dp(11));

        row.addView(
                makeLabel(titleText, 16f, textPrimary, 500),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean modified = Math.abs(curDp - defaultDp) >= 0.01f;
        TextView val =
                makeLabel(valueText, 13.5f, modified ? ACCENT_BLUE : textSecondary, 500);
        val.setFontFeatureSettings("tnum");
        val.setPadding(dp(8), dp(6), dp(10), dp(6));
        if (modified) {
            val.setOnClickListener(v -> applyGapChange(setter, defaultDp));
        }
        row.addView(val);

        boolean canDec = curDp > minDp + 0.01f;
        boolean canInc = curDp < maxDp - 0.01f;
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        mLp.setMarginEnd(dp(6));
        row.addView(
                makeStepButton("−", canDec, () -> applyGapChange(setter, curDp - 0.5f)), mLp);
        row.addView(
                makeStepButton("+", canInc, () -> applyGapChange(setter, curDp + 0.5f)),
                new LinearLayout.LayoutParams(dp(34), dp(34)));
        return row;
    }

    private void applyGapChange(GapSetter setter, float nextDp) {
        setter.set(nextDp);
        ClockChipManager.apply(this);
        refreshUi();
    }

    private TextView makeStepButton(String symbol, boolean enabledBtn, Runnable onClick) {
        TextView btn = makeLabel(symbol, 18f, textPrimary, 600);
        btn.setGravity(Gravity.CENTER);
        btn.setAlpha(enabledBtn ? 1.0f : 0.35f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgChipIdle);
        bg.setCornerRadius(dp(17));
        btn.setBackground(bg);
        if (enabledBtn) {
            btn.setOnClickListener(v -> onClick.run());
        }
        return btn;
    }

    private static String formatSizeDp(float v) {
        String num =
                (Math.abs(v - Math.round(v)) < 0.01f)
                        ? String.valueOf(Math.round(v))
                        : String.format(Locale.US, "%.1f", v);
        return num + " dp";
    }

    private static String formatGapDp(float v) {
        if (Math.abs(v) < 0.01f) return "0 dp";
        String num =
                (Math.abs(v - Math.round(v)) < 0.01f)
                        ? String.valueOf(Math.round(v))
                        : String.format(Locale.US, "%.1f", v);
        return (v > 0f ? "+" : "") + num + " dp";
    }

    private TextView makePillButton(String label, int bgColor, int fgColor) {
        TextView btn = makeLabel(label, 14.5f, fgColor, 600);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(22));
        btn.setBackground(bg);
        return btn;
    }

    private TextView makeLabel(String text, float sp, int color, int weight) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (weight > 400) tv.setTypeface(secFont(weight));
        return tv;
    }

    private Switch makeStyledSwitch(boolean checked) {
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        int[][] states = {{android.R.attr.state_checked}, {-android.R.attr.state_checked}};
        sw.setThumbTintList(new ColorStateList(states, new int[] {Color.WHITE, 0xFFEEEEF2}));
        sw.setTrackTintList(
                new ColorStateList(
                        states, new int[] {ACCENT_BLUE, isDark ? 0xFF3A3B42 : 0xFFC6C7D0}));
        return sw;
    }

    private void addCardWithMargin(View card, int bottomMarginDp) {
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(bottomMarginDp);
        contentColumn.addView(card, lp);
    }

    private LinearLayout makeRoundedCard(int color, float radiusDp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radiusDp));
        box.setBackground(bg);
        return box;
    }

    private View makeDivider() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), 0, dp(20), 0);
        View line = new View(this);
        line.setBackgroundColor(dividerColor);
        wrap.addView(
                line,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.7f))));
        return wrap;
    }

    private Typeface secFont(int weight) {
        return SamsungClockPrefs.secFont(weight);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private final class StatusBarIconsView extends View {
        private final boolean lightIcons;
        private final int batteryPct;
        private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF tmpRect = new RectF();
        private final Path pillPath = new Path();

        StatusBarIconsView(Activity ctx, boolean lightIcons, int batteryPct) {
            super(ctx);
            this.lightIcons = lightIcons;
            this.batteryPct = Math.max(1, Math.min(100, batteryPct));

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setStrokeWidth(dpF(1.5f));

            textPaint.setTypeface(secFont(700));
            textPaint.setTextSize(dpF(10.8f));
            textPaint.setFontFeatureSettings("tnum");
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float cy = getHeight() * 0.5f;
            int iconColor = lightIcons ? 0xEDFFFFFF : 0xD91C1C1E;

            float pillW = dpF(25.0f);
            float pillH = dpF(13.6f);
            float pillLeft = w - pillW;
            float pillTop = cy - pillH * 0.5f;
            float pillBottom = pillTop + pillH;
            float pillRadius = pillH * 0.5f;

            pillPath.reset();
            tmpRect.set(pillLeft, pillTop, w, pillBottom);
            pillPath.addRoundRect(tmpRect, pillRadius, pillRadius, Path.Direction.CW);

            shapePaint.setStyle(Paint.Style.FILL);
            shapePaint.setColor(lightIcons ? 0x6BFFFFFF : 0x451C1C1E);
            canvas.drawPath(pillPath, shapePaint);

            float fillRight = pillLeft + pillW * (batteryPct / 100f);
            canvas.save();
            canvas.clipPath(pillPath);
            shapePaint.setColor(lightIcons ? 0xF2FFFFFF : 0xE01C1C1E);
            canvas.drawRect(pillLeft, pillTop, fillRight, pillBottom, shapePaint);
            canvas.restore();

            String pctStr = String.valueOf(batteryPct);
            float textX = pillLeft + pillW * 0.5f;
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float textY = cy - (fm.ascent + fm.descent) * 0.5f;

            canvas.save();
            canvas.clipRect(pillLeft, pillTop, fillRight, pillBottom);
            textPaint.setColor(lightIcons ? 0xEE131418 : 0xF7FFFFFF);
            canvas.drawText(pctStr, textX, textY, textPaint);
            canvas.restore();

            canvas.save();
            canvas.clipRect(fillRight, pillTop, w, pillBottom);
            textPaint.setColor(lightIcons ? 0xF2FFFFFF : 0xDD1C1C1E);
            canvas.drawText(pctStr, textX, textY, textPaint);
            canvas.restore();

            float sigRight = pillLeft - dpF(5.5f);
            float barW = dpF(1.9f);
            float barGap = dpF(1.5f);
            float baseY = cy + dpF(5.5f);
            float[] barHeights = {dpF(3.6f), dpF(6.2f), dpF(8.8f), dpF(11.4f)};
            shapePaint.setColor(iconColor);
            for (int i = 0; i < 4; i++) {
                float x1 = sigRight - (3 - i) * (barW + barGap);
                tmpRect.set(x1 - barW, baseY - barHeights[i], x1, baseY);
                canvas.drawRoundRect(tmpRect, barW * 0.5f, barW * 0.5f, shapePaint);
            }

            float sigLeft = sigRight - 4f * barW - 3f * barGap;
            float wx = sigLeft - dpF(12.2f);
            float wy = baseY - dpF(0.6f);
            canvas.drawCircle(wx, wy - dpF(0.9f), dpF(1.25f), shapePaint);
            arcPaint.setColor(iconColor);
            for (float r : new float[] {dpF(3.9f), dpF(6.7f), dpF(9.5f)}) {
                tmpRect.set(wx - r, wy - r, wx + r, wy + r);
                canvas.drawArc(tmpRect, 225f, 90f, false, arcPaint);
            }
        }
    }
}
