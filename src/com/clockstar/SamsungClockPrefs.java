package com.clockstar;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.icu.text.DateTimePatternGenerator;
import android.media.AudioManager;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.format.DateFormat;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.DisplayMetrics;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.View;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;

public final class SamsungClockPrefs {
    public static final String KEY_SHOW_SECONDS = "show_seconds";
    public static final String KEY_SMALL_SECONDS = "small_seconds";
    public static final String KEY_SMALL_AMPM = "small_ampm";
    public static final String KEY_LEADING_ZERO_12H = "leading_zero_12h";
    public static final String KEY_DATE_POSITION = "date_position";
    public static final String KEY_FONT_STYLE = "clock_font_style";
    public static final String KEY_TEXT_COLOR_MODE = "clock_text_color_mode";
    public static final String KEY_PILL_STYLE = "clock_pill_style";
    public static final String KEY_TAP_ACTION = "tap_action";
    public static final String KEY_TEXT_SIZE_DP = "clock_text_size_dp";
    public static final String KEY_START_OFFSET_DP = "start_offset_dp";
    public static final String KEY_END_OFFSET_DP = "end_offset_dp";
    public static final String KEY_LAST_SIGNATURE = "last_applied_sig";
    public static final String KEY_CALL_SETTLE_RETRIES = "call_settle_retries";
    public static final String LAUNCHER_ALIAS_CLASS = "com.clockstar.LauncherAlias";

    public static final int AMPM_HIDDEN = 0;
    public static final int AMPM_NORMAL = 1;
    public static final int AMPM_SMALL = 2;

    public static final int DATE_POS_AFTER = 0;
    public static final int DATE_POS_BEFORE = 1;
    public static final int DATE_POS_BELOW = 2;
    public static final int DATE_POS_ABOVE = 3;

    public static final int FONT_DEFAULT = 0;
    public static final int FONT_REGULAR = 1;
    public static final int FONT_BOLD = 2;
    public static final int FONT_MONOSPACE = 3;
    public static final int FONT_SERIF = 4;

    public static final int COLOR_AUTO = 0;
    public static final int COLOR_DYNAMIC = 1;
    public static final int COLOR_WHITE = 2;
    public static final int COLOR_BLUE = 3;
    public static final int COLOR_MINT = 4;
    public static final int COLOR_AMBER = 5;
    public static final int COLOR_CORAL = 6;

    public static final int PILL_NONE = 0;
    public static final int PILL_SUBTLE = 1;
    public static final int PILL_DYNAMIC = 2;
    public static final int PILL_BLUE = 3;
    public static final int PILL_DARK = 4;

    public static final int TAP_ACTION_CLOCK = 0;
    public static final int TAP_ACTION_CALENDAR = 1;
    public static final int TAP_ACTION_SETTINGS = 2;

    public static final float DEFAULT_TEXT_SIZE_DP = 15.0f;
    public static final float MIN_TEXT_SIZE_DP = 10.0f;
    public static final float MAX_TEXT_SIZE_DP = 20.0f;
    public static final float MIN_GAP_DP = -6.0f;
    public static final float MAX_GAP_DP = 16.0f;

    private static final String KEY_ORIG_SNAPSHOT_TAKEN = "orig_snapshot_taken";
    private static final String KEY_ORIG_CLOCK_HIDDEN = "orig_clock_hidden";
    private static final String KEY_ORIG_CLOCK_POS = "orig_clock_pos";
    private static final String KEY_TABLET_DATE_OVERRIDE = "tablet_date_override";

    private static final SparseArray<Typeface> FONT_CACHE = new SparseArray<>(4);
    private static Typeface sBaseSecFont;

    public static final int STATUS_BAR_LIGHT_TEXT = 0xEDFFFFFF;
    public static final int STATUS_BAR_DARK_TEXT = 0xD91C1C1E;

    private static final float BASE_SEAMLESS_START_DP = -5.0f;
    private static final float BASE_SEAMLESS_END_DP = -5.0f;
    private static final float CUSTOM_CHIP_SIDE_PAD_TOTAL_DP = 10.0f;
    private static final float MAX_USABLE_CHIP_DP = 104.0f;

    private static final String TOKEN_SHOW_DATE = "slimindicator_show_date";
    private static final String TOKEN_SHOW_AMPM = "slimindicator_show_ampm";
    private static final String TOKEN_LEFT_POS = "left_clock_position";
    private static final String TOKEN_MIDDLE_POS = "middle_clock_position";
    private static final String TOKEN_RIGHT_POS = "right_clock_position";
    private static final String TOKEN_CLOCK = "clock";

    public static final class ClockSpec {
        public final CharSequence format24;
        public final CharSequence format12;
        public final CharSequence stockFormat24;
        public final CharSequence stockFormat12;
        public final String cardTime24;
        public final String cardTime12;
        public final String cardDatePattern;
        public final String peekDateTitle;
        public final boolean stacked;
        public final float textSizeDp;
        public final int minTextWidthPx;
        public final int textColor;
        public final int chipBgColor;
        public final float padStartDp;
        public final float padEndDp;
        public final float startMarginDp;
        public final float endMarginDp;

        public ClockSpec(
                CharSequence format24,
                CharSequence format12,
                CharSequence stockFormat24,
                CharSequence stockFormat12,
                String cardTime24,
                String cardTime12,
                String cardDatePattern,
                String peekDateTitle,
                boolean stacked,
                float textSizeDp,
                int minTextWidthPx,
                int textColor,
                int chipBgColor,
                float padStartDp,
                float padEndDp,
                float startMarginDp,
                float endMarginDp) {
            this.format24 = format24;
            this.format12 = format12;
            this.stockFormat24 = stockFormat24;
            this.stockFormat12 = stockFormat12;
            this.cardTime24 = cardTime24;
            this.cardTime12 = cardTime12;
            this.cardDatePattern = cardDatePattern;
            this.peekDateTitle = peekDateTitle;
            this.stacked = stacked;
            this.textSizeDp = textSizeDp;
            this.minTextWidthPx = minTextWidthPx;
            this.textColor = textColor;
            this.chipBgColor = chipBgColor;
            this.padStartDp = padStartDp;
            this.padEndDp = padEndDp;
            this.startMarginDp = startMarginDp;
            this.endMarginDp = endMarginDp;
        }
    }

    private SamsungClockPrefs() {}

    public static boolean hasWriteSecureSettings(Context context) {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isTelecomInCall(Context context) {
        try {
            if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    == PackageManager.PERMISSION_GRANTED) {
                TelecomManager tm = context.getSystemService(TelecomManager.class);
                return tm != null && tm.isInCall();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean isSamsungCallMicModeActive(Context context) {
        try {
            ContentResolver cr = context.getContentResolver();
            return Settings.System.getInt(cr, "mic_mode_enable", 0) == 1
                    || Settings.System.getInt(cr, "mic_mode_wificall", 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isAudioInCallMode(Context context) {
        try {
            AudioManager am = context.getSystemService(AudioManager.class);
            if (am == null) return false;
            int m = am.getMode();
            return m == AudioManager.MODE_RINGTONE
                    || m == AudioManager.MODE_IN_CALL
                    || m == AudioManager.MODE_IN_COMMUNICATION
                    || m == AudioManager.MODE_CALL_SCREENING
                    || m == AudioManager.MODE_COMMUNICATION_REDIRECT;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isAnyCallActive(Context context) {
        return isTelecomInCall(context)
                || isSamsungCallMicModeActive(context)
                || isAudioInCallMode(context);
    }

    public static boolean isOnlyAudioCallModeTearDown(Context context) {
        return !isTelecomInCall(context)
                && !isSamsungCallMicModeActive(context)
                && isAudioInCallMode(context);
    }

    public static boolean isLauncherIconEnabled(Context context) {
        try {
            ComponentName cn = new ComponentName(context.getPackageName(), LAUNCHER_ALIAS_CLASS);
            return context.getPackageManager().getComponentEnabledSetting(cn)
                    == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setLauncherIconEnabled(Context context, boolean enabled) {
        try {
            ComponentName cn = new ComponentName(context.getPackageName(), LAUNCHER_ALIAS_CLASS);
            int state =
                    enabled
                            ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            context.getPackageManager()
                    .setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {
        }
    }

    public static boolean is24Hour(Context context) {
        return DateFormat.is24HourFormat(context);
    }

    public static boolean isSystemDarkTheme(Context context) {
        try {
            int night =
                    Settings.System.getInt(context.getContentResolver(), "display_night_theme", -1);
            if (night != -1) return night == 1;
        } catch (Exception ignored) {
        }
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int getFontStyle(Context context) {
        int v = ClockChipManager.getPrefs(context).getInt(KEY_FONT_STYLE, FONT_DEFAULT);
        return (v >= FONT_DEFAULT && v <= FONT_SERIF) ? v : FONT_DEFAULT;
    }

    public static void setFontStyle(Context context, int style) {
        int clamped = (style >= FONT_DEFAULT && style <= FONT_SERIF) ? style : FONT_DEFAULT;
        ClockChipManager.getPrefs(context).edit().putInt(KEY_FONT_STYLE, clamped).apply();
    }

    public static int getTextColorMode(Context context) {
        int v = ClockChipManager.getPrefs(context).getInt(KEY_TEXT_COLOR_MODE, COLOR_AUTO);
        return (v >= COLOR_AUTO && v <= COLOR_CORAL) ? v : COLOR_AUTO;
    }

    public static void setTextColorMode(Context context, int mode) {
        int clamped = (mode >= COLOR_AUTO && mode <= COLOR_CORAL) ? mode : COLOR_AUTO;
        ClockChipManager.getPrefs(context).edit().putInt(KEY_TEXT_COLOR_MODE, clamped).apply();
    }

    public static int getPillStyle(Context context) {
        int v = ClockChipManager.getPrefs(context).getInt(KEY_PILL_STYLE, PILL_NONE);
        return (v >= PILL_NONE && v <= PILL_DARK) ? v : PILL_NONE;
    }

    public static void setPillStyle(Context context, int style) {
        int clamped = (style >= PILL_NONE && style <= PILL_DARK) ? style : PILL_NONE;
        ClockChipManager.getPrefs(context).edit().putInt(KEY_PILL_STYLE, clamped).apply();
    }

    public static int getTapAction(Context context) {
        int v = ClockChipManager.getPrefs(context).getInt(KEY_TAP_ACTION, TAP_ACTION_CLOCK);
        return (v >= TAP_ACTION_CLOCK && v <= TAP_ACTION_SETTINGS) ? v : TAP_ACTION_CLOCK;
    }

    public static void setTapAction(Context context, int action) {
        int clamped =
                (action >= TAP_ACTION_CLOCK && action <= TAP_ACTION_SETTINGS)
                        ? action
                        : TAP_ACTION_CLOCK;
        ClockChipManager.getPrefs(context).edit().putInt(KEY_TAP_ACTION, clamped).apply();
    }

    public static int resolveChipBgColor(Context context, int pillStyle) {
        switch (pillStyle) {
            case PILL_SUBTLE:
                return isSystemDarkTheme(context) ? 0x33FFFFFF : 0x1F000000;
            case PILL_DYNAMIC:
                try {
                    return context.getColor(android.R.color.system_accent1_600);
                } catch (Throwable ignored) {
                    return 0xFF387AFF;
                }
            case PILL_BLUE:
                return 0xFF387AFF;
            case PILL_DARK:
                return 0xEB1C1E26;
            case PILL_NONE:
            default:
                return 0x00000000;
        }
    }

    public static int resolveTextColor(Context context) {
        return resolveTextColor(context, getPillStyle(context));
    }

    public static int resolveTextColor(Context context, int pillStyle) {
        boolean onSolidPill =
                pillStyle == PILL_DYNAMIC || pillStyle == PILL_BLUE || pillStyle == PILL_DARK;
        boolean darkBg = onSolidPill || isSystemDarkTheme(context);
        switch (getTextColorMode(context)) {
            case COLOR_DYNAMIC:
                try {
                    return context.getColor(
                            darkBg
                                    ? android.R.color.system_accent1_200
                                    : android.R.color.system_accent1_600);
                } catch (Throwable ignored) {
                    return darkBg ? 0xFF8AB4F8 : 0xFF1E65F3;
                }
            case COLOR_WHITE:
                return 0xF5FFFFFF;
            case COLOR_BLUE:
                return darkBg ? 0xFF6EA8FF : 0xFF1E65F3;
            case COLOR_MINT:
                return darkBg ? 0xFF4EE080 : 0xFF168A42;
            case COLOR_AMBER:
                return darkBg ? 0xFFFFC857 : 0xFFC77700;
            case COLOR_CORAL:
                return darkBg ? 0xFFFF7A7A : 0xFFD9383A;
            case COLOR_AUTO:
            default:
                if (onSolidPill) return 0xF5FFFFFF;
                return isSystemDarkTheme(context) ? STATUS_BAR_LIGHT_TEXT : STATUS_BAR_DARK_TEXT;
        }
    }

    public static boolean isShowSecondsEnabled(Context context) {
        return ClockChipManager.getPrefs(context).getBoolean(KEY_SHOW_SECONDS, true);
    }

    public static void setShowSecondsEnabled(Context context, boolean enabled) {
        ClockChipManager.getPrefs(context).edit().putBoolean(KEY_SHOW_SECONDS, enabled).apply();
    }

    public static boolean isSmallSecondsEnabled(Context context) {
        return ClockChipManager.getPrefs(context).getBoolean(KEY_SMALL_SECONDS, false);
    }

    public static void setSmallSecondsEnabled(Context context, boolean enabled) {
        ClockChipManager.getPrefs(context).edit().putBoolean(KEY_SMALL_SECONDS, enabled).apply();
    }

    public static boolean isLeadingZero12hEnabled(Context context) {
        return ClockChipManager.getPrefs(context).getBoolean(KEY_LEADING_ZERO_12H, false);
    }

    public static void setLeadingZero12hEnabled(Context context, boolean enabled) {
        ClockChipManager.getPrefs(context).edit().putBoolean(KEY_LEADING_ZERO_12H, enabled).apply();
    }

    public static int getAmPmStyle(Context context) {
        if (!isShowAmPmEnabled(context)) return AMPM_HIDDEN;
        return ClockChipManager.getPrefs(context).getBoolean(KEY_SMALL_AMPM, false)
                ? AMPM_SMALL
                : AMPM_NORMAL;
    }

    public static boolean setAmPmStyle(Context context, int style) {
        ClockChipManager.getPrefs(context)
                .edit()
                .putBoolean(KEY_SMALL_AMPM, style == AMPM_SMALL)
                .apply();
        return setShowAmPmEnabled(context, style != AMPM_HIDDEN);
    }

    public static float getTextSizeDp(Context context) {
        return clampTextSizeDp(
                ClockChipManager.getPrefs(context)
                        .getFloat(KEY_TEXT_SIZE_DP, DEFAULT_TEXT_SIZE_DP));
    }

    public static void setTextSizeDp(Context context, float dpVal) {
        ClockChipManager.getPrefs(context)
                .edit()
                .putFloat(KEY_TEXT_SIZE_DP, clampTextSizeDp(dpVal))
                .apply();
    }

    private static float clampTextSizeDp(float v) {
        if (Float.isNaN(v)) return DEFAULT_TEXT_SIZE_DP;
        return Math.max(
                MIN_TEXT_SIZE_DP, Math.min(MAX_TEXT_SIZE_DP, Math.round(v * 2.0f) / 2.0f));
    }

    public static float getLeftGapDp(Context context) {
        return clampGapDp(
                ClockChipManager.getPrefs(context).getFloat(KEY_START_OFFSET_DP, 0.0f));
    }

    public static float getRightGapDp(Context context) {
        return clampGapDp(ClockChipManager.getPrefs(context).getFloat(KEY_END_OFFSET_DP, 0.0f));
    }

    public static void setLeftGapDp(Context context, float dpVal) {
        ClockChipManager.getPrefs(context)
                .edit()
                .putFloat(KEY_START_OFFSET_DP, clampGapDp(dpVal))
                .apply();
    }

    public static void setRightGapDp(Context context, float dpVal) {
        ClockChipManager.getPrefs(context)
                .edit()
                .putFloat(KEY_END_OFFSET_DP, clampGapDp(dpVal))
                .apply();
    }

    private static float clampGapDp(float v) {
        if (Float.isNaN(v)) return 0.0f;
        return Math.max(MIN_GAP_DP, Math.min(MAX_GAP_DP, Math.round(v * 2.0f) / 2.0f));
    }

    private static LinkedHashSet<String> readBlacklistTokens(ContentResolver cr) {
        String raw = Settings.Secure.getString(cr, "icon_blacklist");
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        if (raw != null && !raw.isEmpty()) {
            for (String part : raw.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) tokens.add(trimmed);
            }
        }
        return tokens;
    }

    private static boolean writeBlacklistTokensIfChanged(
            ContentResolver cr, LinkedHashSet<String> before, LinkedHashSet<String> after) {
        if (before.equals(after)) return false;
        try {
            return Settings.Secure.putString(
                    cr, "icon_blacklist", String.join(",", new ArrayList<>(after)));
        } catch (SecurityException e) {
            return false;
        }
    }

    public static boolean isShowDateEnabled(Context context) {
        ContentResolver cr = context.getContentResolver();
        if (readBlacklistTokens(cr).contains(TOKEN_SHOW_DATE)) return true;
        try {
            if (context.getResources().getConfiguration().smallestScreenWidthDp >= 600) {
                if (ClockChipManager.getPrefs(context).getInt(KEY_TABLET_DATE_OVERRIDE, -1) == 0) {
                    return false;
                }
                return Settings.System.getInt(cr, "status_bar_show_date", 0) == 1;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static boolean setShowDateEnabled(Context context, boolean enabled) {
        ClockChipManager.getPrefs(context)
                .edit()
                .putInt(KEY_TABLET_DATE_OVERRIDE, enabled ? 1 : 0)
                .apply();
        if (context.getResources().getConfiguration().smallestScreenWidthDp >= 600) {
            try {
                Settings.System.putInt(
                        context.getContentResolver(), "status_bar_show_date", enabled ? 1 : 0);
            } catch (Throwable ignored) {
            }
        }
        return updateToken(context.getContentResolver(), TOKEN_SHOW_DATE, enabled);
    }

    public static boolean isShowAmPmEnabled(Context context) {
        return readBlacklistTokens(context.getContentResolver()).contains(TOKEN_SHOW_AMPM);
    }

    public static boolean setShowAmPmEnabled(Context context, boolean enabled) {
        return updateToken(context.getContentResolver(), TOKEN_SHOW_AMPM, enabled);
    }

    private static boolean updateToken(ContentResolver cr, String token, boolean present) {
        LinkedHashSet<String> before = readBlacklistTokens(cr);
        LinkedHashSet<String> after = new LinkedHashSet<>(before);
        if (present) after.add(token);
        else after.remove(token);
        return writeBlacklistTokensIfChanged(cr, before, after);
    }

    public static int getQuickStarDateFormat(Context context) {
        try {
            int fmt =
                    Settings.Global.getInt(
                            context.getContentResolver(), "quickstar_indicator_clock_date_format", 0);
            return (fmt >= 0 && fmt <= 5) ? fmt : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    public static boolean setQuickStarDateFormat(Context context, int formatIndex) {
        try {
            return Settings.Global.putInt(
                    context.getContentResolver(),
                    "quickstar_indicator_clock_date_format",
                    Math.max(0, Math.min(5, formatIndex)));
        } catch (SecurityException e) {
            return false;
        }
    }

    public static boolean isSecureStateHealthy(Context context, boolean inCall) {
        if (!hasWriteSecureSettings(context)) return true;
        try {
            ContentResolver cr = context.getContentResolver();
            if (Settings.Secure.getInt(cr, "quickstar_indicator_hide_ongoing_chip", 0) != 1) {
                return false;
            }
            if (Settings.Secure.getInt(cr, "enable_notification_nowbar_test", 0) != 1) {
                return false;
            }
            LinkedHashSet<String> tokens = readBlacklistTokens(cr);
            if (!inCall) {
                return tokens.contains(TOKEN_MIDDLE_POS)
                        && tokens.contains(TOKEN_CLOCK)
                        && !tokens.contains(TOKEN_LEFT_POS)
                        && !tokens.contains(TOKEN_RIGHT_POS);
            }
            return !tokens.contains(TOKEN_MIDDLE_POS)
                    && !tokens.contains(TOKEN_RIGHT_POS)
                    && !tokens.contains(TOKEN_CLOCK);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean applyClockVisibilityTokens(Context context, boolean hideStockClock) {
        ContentResolver cr = context.getContentResolver();
        LinkedHashSet<String> before = readBlacklistTokens(cr);
        LinkedHashSet<String> tokens = new LinkedHashSet<>(before);
        snapshotOriginalClockStateIfNeeded(context, tokens);
        if (hideStockClock) {
            // Combining middle_clock_position + clock collapses left_clock_container to GONE so
            // OngoingActivityChip aligns flush with Samsung's left status bar clock origin.
            tokens.remove(TOKEN_LEFT_POS);
            tokens.remove(TOKEN_RIGHT_POS);
            tokens.add(TOKEN_MIDDLE_POS);
            tokens.add(TOKEN_CLOCK);
        } else {
            // During active calls, re-enable Samsung's left stock clock so it stays left of ongoing_call_chip.
            tokens.remove(TOKEN_MIDDLE_POS);
            tokens.remove(TOKEN_RIGHT_POS);
            tokens.remove(TOKEN_CLOCK);
            String origPos =
                    ClockChipManager.getPrefs(context).getString(KEY_ORIG_CLOCK_POS, "none");
            if (TOKEN_LEFT_POS.equals(origPos)) tokens.add(TOKEN_LEFT_POS);
            else tokens.remove(TOKEN_LEFT_POS);
        }
        return writeBlacklistTokensIfChanged(cr, before, tokens);
    }

    private static void snapshotOriginalClockStateIfNeeded(
            Context context, LinkedHashSet<String> tokens) {
        SharedPreferences prefs = ClockChipManager.getPrefs(context);
        if (prefs.getBoolean(KEY_ORIG_SNAPSHOT_TAKEN, false)) return;
        String origPos = "none";
        if (tokens.contains(TOKEN_LEFT_POS)) origPos = TOKEN_LEFT_POS;
        else if (tokens.contains(TOKEN_RIGHT_POS)) origPos = TOKEN_RIGHT_POS;
        else if (tokens.contains(TOKEN_MIDDLE_POS) && !tokens.contains(TOKEN_CLOCK)) {
            origPos = TOKEN_MIDDLE_POS;
        }
        boolean origHidden = tokens.contains(TOKEN_CLOCK) && !tokens.contains(TOKEN_MIDDLE_POS);
        prefs.edit()
                .putBoolean(KEY_ORIG_SNAPSHOT_TAKEN, true)
                .putBoolean(KEY_ORIG_CLOCK_HIDDEN, origHidden)
                .putString(KEY_ORIG_CLOCK_POS, origPos)
                .apply();
    }

    public static boolean restoreOriginalClockState(Context context) {
        ContentResolver cr = context.getContentResolver();
        SharedPreferences prefs = ClockChipManager.getPrefs(context);
        LinkedHashSet<String> before = readBlacklistTokens(cr);
        LinkedHashSet<String> tokens = new LinkedHashSet<>(before);

        if (!prefs.getBoolean(KEY_ORIG_SNAPSHOT_TAKEN, false)) {
            if (tokens.contains(TOKEN_MIDDLE_POS) && tokens.contains(TOKEN_CLOCK)) {
                tokens.remove(TOKEN_MIDDLE_POS);
                tokens.remove(TOKEN_CLOCK);
                return writeBlacklistTokensIfChanged(cr, before, tokens);
            }
            return false;
        }

        boolean origHidden = prefs.getBoolean(KEY_ORIG_CLOCK_HIDDEN, false);
        String origPos = prefs.getString(KEY_ORIG_CLOCK_POS, "none");

        tokens.remove(TOKEN_LEFT_POS);
        tokens.remove(TOKEN_MIDDLE_POS);
        tokens.remove(TOKEN_RIGHT_POS);
        if (origHidden) tokens.add(TOKEN_CLOCK);
        else tokens.remove(TOKEN_CLOCK);

        if (TOKEN_LEFT_POS.equals(origPos)
                || TOKEN_MIDDLE_POS.equals(origPos)
                || TOKEN_RIGHT_POS.equals(origPos)) {
            tokens.add(origPos);
        }
        boolean changed = writeBlacklistTokensIfChanged(cr, before, tokens);
        prefs.edit()
                .remove(KEY_ORIG_SNAPSHOT_TAKEN)
                .remove(KEY_ORIG_CLOCK_HIDDEN)
                .remove(KEY_ORIG_CLOCK_POS)
                .remove(KEY_TABLET_DATE_OVERRIDE)
                .apply();
        return changed;
    }

    public static String buildTimePattern(
            Locale locale, boolean is24Hour, boolean showAmPm, boolean withSeconds) {
        return buildTimePattern(locale, is24Hour, showAmPm, withSeconds, false);
    }

    public static String buildTimePattern(
            Locale locale,
            boolean is24Hour,
            boolean showAmPm,
            boolean withSeconds,
            boolean pad12Hour) {
        String raw;
        if (is24Hour && "ko".equals(locale.getLanguage())) {
            raw = withSeconds ? "a H:mm:ss" : "a H:mm";
        } else {
            String skeleton = (is24Hour ? "H" : "h") + (withSeconds ? "ms" : "m");
            raw = DateTimePatternGenerator.getInstance(locale).getBestPattern(skeleton);
        }
        raw = sanitizeTimePatternForTextClock(raw, is24Hour, pad12Hour);
        return (!is24Hour && showAmPm) ? raw.replace('\u202f', ' ').trim() : stripUnquotedAmPm(raw);
    }

    private static String sanitizeTimePatternForTextClock(
            String pattern, boolean is24Hour, boolean pad12Hour) {
        StringBuilder sb = new StringBuilder(pattern.length() + 2);
        boolean inQuote = false;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                inQuote = !inQuote;
                sb.append(c);
            } else if (!inQuote && (c == 'K' || c == 'h') && !is24Hour) {
                boolean single =
                        (i == 0 || (pattern.charAt(i - 1) != 'h' && pattern.charAt(i - 1) != 'K'))
                                && (i + 1 >= pattern.length()
                                        || (pattern.charAt(i + 1) != 'h'
                                                && pattern.charAt(i + 1) != 'K'));
                sb.append((pad12Hour && single) ? "hh" : "h");
            } else if (!inQuote && c == 'K') {
                sb.append('h');
            } else if (!inQuote && c == 'k') {
                sb.append('H');
            } else if (!inQuote && is24Hour && c == 'H') {
                boolean singleH =
                        (i == 0 || pattern.charAt(i - 1) != 'H')
                                && (i + 1 >= pattern.length() || pattern.charAt(i + 1) != 'H');
                sb.append(singleH ? "HH" : "H");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String stripUnquotedAmPm(String pattern) {
        StringBuilder sb = new StringBuilder(pattern.length());
        boolean inQuote = false;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                inQuote = !inQuote;
                sb.append(c);
            } else if (!inQuote && c == 'a') {
                while (sb.length() > 0 && isSpaceChar(sb.charAt(sb.length() - 1))) {
                    sb.deleteCharAt(sb.length() - 1);
                }
                while (i + 1 < pattern.length() && isSpaceChar(pattern.charAt(i + 1))) {
                    i++;
                }
            } else if (inQuote || c != '\u202f') {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    private static CharSequence applyTimeSubSpans(
            String pattern, boolean smallSeconds, boolean smallAmPm) {
        if (!smallSeconds && !smallAmPm) return pattern;
        if (smallAmPm) {
            StringBuilder norm = new StringBuilder(pattern.length() + 1);
            boolean q = false;
            for (int i = 0; i < pattern.length(); i++) {
                char ch = pattern.charAt(i);
                norm.append(ch);
                if (ch == '\'') {
                    q = !q;
                } else if (!q
                        && ch == 'a'
                        && i + 1 < pattern.length()
                        && pattern.charAt(i + 1) != 'a'
                        && Character.isLetter(pattern.charAt(i + 1))) {
                    norm.append('\u200b');
                }
            }
            pattern = norm.toString();
        }
        SpannableStringBuilder ssb = new SpannableStringBuilder(pattern);
        boolean inQuote = false;
        int len = pattern.length();
        for (int i = 0; i < len; i++) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                inQuote = !inQuote;
            } else if (!inQuote && smallSeconds && c == 's') {
                int start = i;
                while (i + 1 < len && pattern.charAt(i + 1) == 's') i++;
                int end = i + 1;
                if (start > 0
                        && (pattern.charAt(start - 1) == ':' || pattern.charAt(start - 1) == '.')) {
                    start--;
                }
                ssb.setSpan(
                        new RelativeSizeSpan(0.75f),
                        start,
                        end,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            } else if (!inQuote && smallAmPm && c == 'a') {
                int start = i;
                while (i + 1 < len && pattern.charAt(i + 1) == 'a') i++;
                ssb.setSpan(
                        new RelativeSizeSpan(0.75f),
                        start,
                        i + 1,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            }
        }
        return ssb;
    }

    private static boolean isSpaceChar(char c) {
        return Character.isWhitespace(c) || c == '\u202f' || c == '\u00a0';
    }

    public static String buildQuickStarDatePattern(Locale locale, int quickStarDateFormat) {
        switch (quickStarDateFormat) {
            case 1:
                return DateFormat.getBestDateTimePattern(locale, "Md").trim();
            case 2:
                return DateFormat.getBestDateTimePattern(locale, "MMMd").trim();
            case 3:
                return DateFormat.getBestDateTimePattern(locale, "EEEd").trim();
            case 4:
                return DateFormat.getBestDateTimePattern(
                                locale, "ja".equals(locale.getLanguage()) ? "EEEE" : "EEE")
                        .trim();
            case 5:
                return ("ko".equals(locale.getLanguage()) || Locale.KOREA.equals(locale))
                        ? "M/d (E)"
                        : DateFormat.getBestDateTimePattern(locale, "EEE, M d").trim();
            case 0:
            default:
                return DateFormat.getBestDateTimePattern(locale, "EEE, MMM d").trim();
        }
    }

    public static String formatDatePreview(Locale locale, int quickStarDateFormat, Date date) {
        return DateFormat.format(buildQuickStarDatePattern(locale, quickStarDateFormat), date)
                .toString();
    }

    public static int getDatePosition(Context context) {
        int pos = ClockChipManager.getPrefs(context).getInt(KEY_DATE_POSITION, DATE_POS_AFTER);
        return (pos >= DATE_POS_AFTER && pos <= DATE_POS_ABOVE) ? pos : DATE_POS_AFTER;
    }

    public static void setDatePosition(Context context, int pos) {
        int clamped = (pos >= DATE_POS_AFTER && pos <= DATE_POS_ABOVE) ? pos : DATE_POS_AFTER;
        ClockChipManager.getPrefs(context).edit().putInt(KEY_DATE_POSITION, clamped).apply();
    }

    private static String combineTimeAndDatePattern(
            String timePattern, String datePattern, String sep, boolean isRtl) {
        if (datePattern.isEmpty()) return timePattern;
        return isRtl ? (datePattern + sep + timePattern) : (timePattern + sep + datePattern);
    }

    private static SpannableStringBuilder concatSpanned(CharSequence... parts) {
        StringBuilder plain = new StringBuilder();
        for (CharSequence p : parts) plain.append(p);
        SpannableStringBuilder out = new SpannableStringBuilder(plain.toString());
        int offset = 0;
        for (CharSequence p : parts) {
            if (p instanceof Spanned sp) {
                Object[] spans = sp.getSpans(0, sp.length(), Object.class);
                for (Object span : spans) {
                    out.setSpan(
                            span,
                            offset + sp.getSpanStart(span),
                            offset + sp.getSpanEnd(span),
                            sp.getSpanFlags(span));
                }
            }
            offset += p.length();
        }
        return out;
    }

    private static CharSequence combineStyledTimeAndDate(
            CharSequence styledTime,
            String datePattern,
            int datePos,
            String inlineSep,
            boolean isRtl) {
        if (datePattern.isEmpty()) return styledTime;
        if (datePos == DATE_POS_BELOW || datePos == DATE_POS_ABOVE) {
            SpannableStringBuilder scaledDate = new SpannableStringBuilder(datePattern);
            scaledDate.setSpan(
                    new RelativeSizeSpan(0.76f),
                    0,
                    scaledDate.length(),
                    Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            return datePos == DATE_POS_BELOW
                    ? concatSpanned(styledTime, "\n", scaledDate)
                    : concatSpanned(scaledDate, "\n", styledTime);
        }
        boolean dateFirst = (datePos == DATE_POS_BEFORE) != isRtl;
        return dateFirst
                ? concatSpanned(datePattern, inlineSep, styledTime)
                : concatSpanned(styledTime, inlineSep, datePattern);
    }

    private static CharSequence applyFontStyleSpans(CharSequence seq, int fontStyle) {
        if (fontStyle == FONT_DEFAULT || seq.length() == 0) return seq;
        SpannableStringBuilder out = concatSpanned(seq);
        int len = out.length();
        switch (fontStyle) {
            case FONT_REGULAR:
                out.setSpan(
                        new StyleSpan(Typeface.NORMAL, -200),
                        0,
                        len,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                break;
            case FONT_BOLD:
                out.setSpan(
                        new StyleSpan(Typeface.BOLD, 150),
                        0,
                        len,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                break;
            case FONT_MONOSPACE:
                out.setSpan(
                        new TypefaceSpan("monospace"),
                        0,
                        len,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                out.setSpan(
                        new StyleSpan(Typeface.NORMAL, -200),
                        0,
                        len,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                break;
            case FONT_SERIF:
                out.setSpan(
                        new TypefaceSpan("serif"),
                        0,
                        len,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                out.setSpan(
                        new StyleSpan(Typeface.NORMAL, -150),
                        0,
                        len,
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                break;
            default:
                break;
        }
        return out;
    }

    public static ClockSpec buildClockSpec(Context context) {
        Locale locale = activeLocale(context);
        boolean isRtl =
                context.getResources().getConfiguration().getLayoutDirection()
                        == View.LAYOUT_DIRECTION_RTL;
        boolean is24h = is24Hour(context);
        boolean showSec = isShowSecondsEnabled(context);
        boolean smallSec = showSec && isSmallSecondsEnabled(context);
        int amPmStyle = getAmPmStyle(context);
        boolean showAmPm = amPmStyle != AMPM_HIDDEN;
        boolean smallAmPm = amPmStyle == AMPM_SMALL;
        boolean pad12h = isLeadingZero12hEnabled(context);
        boolean showDate = isShowDateEnabled(context);
        int dateFmt = getQuickStarDateFormat(context);
        int datePos = showDate ? getDatePosition(context) : DATE_POS_AFTER;
        boolean stacked =
                showDate && (datePos == DATE_POS_BELOW || datePos == DATE_POS_ABOVE);
        int fontStyle = getFontStyle(context);
        int pillStyle = getPillStyle(context);
        int chipBgColor = resolveChipBgColor(context, pillStyle);
        int textColor = resolveTextColor(context, pillStyle);
        Date now = new Date();

        String cardDatePattern = DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd").trim();
        String peekTitle = DateFormat.format(cardDatePattern, now).toString();
        String cardTime24 = buildTimePattern(locale, true, false, true, false);
        String cardTime12 = buildTimePattern(locale, false, true, true, pad12h);
        String time24 = buildTimePattern(locale, true, false, showSec, false);
        String time12 = buildTimePattern(locale, false, showAmPm, showSec, pad12h);
        String stockTime24 = buildTimePattern(locale, true, false, false, false);
        String stockTime12 = buildTimePattern(locale, false, showAmPm, false, false);
        String datePattern = showDate ? buildQuickStarDatePattern(locale, dateFmt) : "";

        float baseStartDp = (chipBgColor != 0) ? 0.0f : BASE_SEAMLESS_START_DP;
        float baseEndDp = (chipBgColor != 0) ? 0.0f : BASE_SEAMLESS_END_DP;
        float rawStartDp = baseStartDp + getLeftGapDp(context);
        float rawEndDp = baseEndDp + getRightGapDp(context);
        float startMarginDp = Math.min(0f, rawStartDp);
        float padStartDp = Math.max(0f, rawStartDp);
        float endMarginDp = Math.min(0f, rawEndDp);
        float padEndDp = Math.max(0f, rawEndDp);

        CharSequence styled24 = applyTimeSubSpans(time24, smallSec, false);
        CharSequence styled12 = applyTimeSubSpans(time12, smallSec, smallAmPm);

        String sep = "  ";
        CharSequence fmt24 =
                applyFontStyleSpans(
                        combineStyledTimeAndDate(styled24, datePattern, datePos, sep, isRtl),
                        fontStyle);
        CharSequence fmt12 =
                applyFontStyleSpans(
                        combineStyledTimeAndDate(styled12, datePattern, datePos, sep, isRtl),
                        fontStyle);
        CharSequence sampleText = DateFormat.format(is24h ? fmt24 : fmt12, now);

        float density = context.getResources().getDisplayMetrics().density;
        float baseSizeDp = getTextSizeDp(context);
        float textSizeDp =
                stacked
                        ? Math.max(9.0f, Math.round(baseSizeDp * 0.78f * 10f) / 10f)
                        : baseSizeDp;
        float minFloorDp = stacked ? 8.5f : MIN_TEXT_SIZE_DP;
        float measuredPx = measureTextPx(context, sampleText, textSizeDp);
        float extraDp =
                CUSTOM_CHIP_SIDE_PAD_TOTAL_DP
                        + padStartDp
                        + padEndDp
                        + startMarginDp
                        + endMarginDp;
        float maxTextWidthDp = Math.max(64.0f, MAX_USABLE_CHIP_DP - extraDp);
        float measuredDp = (measuredPx / density) + 2.0f;
        if (measuredDp > maxTextWidthDp) {
            if (showDate && !stacked) {
                sep = " ";
                fmt24 =
                        applyFontStyleSpans(
                                combineStyledTimeAndDate(
                                        styled24, datePattern, datePos, sep, isRtl),
                                fontStyle);
                fmt12 =
                        applyFontStyleSpans(
                                combineStyledTimeAndDate(
                                        styled12, datePattern, datePos, sep, isRtl),
                                fontStyle);
                sampleText = DateFormat.format(is24h ? fmt24 : fmt12, now);
                measuredPx = measureTextPx(context, sampleText, textSizeDp);
                measuredDp = (measuredPx / density) + 2.0f;
            }
            if (measuredDp > maxTextWidthDp && measuredDp > 0f) {
                float scaled = textSizeDp * (maxTextWidthDp / measuredDp);
                textSizeDp = Math.max(minFloorDp, (float) (Math.floor(scaled * 10f) / 10f));
                measuredPx = measureTextPx(context, sampleText, textSizeDp);
            }
        }

        return new ClockSpec(
                fmt24,
                fmt12,
                combineTimeAndDatePattern(stockTime24, datePattern, sep, isRtl),
                combineTimeAndDatePattern(stockTime12, datePattern, sep, isRtl),
                cardTime24,
                cardTime12,
                cardDatePattern,
                peekTitle,
                stacked,
                textSizeDp,
                (int) Math.ceil(measuredPx),
                textColor,
                chipBgColor,
                padStartDp,
                padEndDp,
                startMarginDp,
                endMarginDp);
    }

    public static Typeface secFont(int weight) {
        synchronized (FONT_CACHE) {
            Typeface cached = FONT_CACHE.get(weight);
            if (cached != null) return cached;
            if (sBaseSecFont == null) {
                sBaseSecFont = Typeface.create("sec", Typeface.NORMAL);
            }
            Typeface created = Typeface.create(sBaseSecFont, weight, false);
            FONT_CACHE.put(weight, created);
            return created;
        }
    }

    private static float measureTextPx(Context context, CharSequence text, float textSizeDp) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, textSizeDp, dm));
        paint.setTypeface(secFont(600));
        paint.setFontFeatureSettings("tnum");
        return Layout.getDesiredWidth(text, paint);
    }

    public static Locale activeLocale(Context context) {
        Locale loc = context.getResources().getConfiguration().getLocales().get(0);
        return loc != null ? loc : Locale.getDefault();
    }

    public static String computeStateSignature(Context context) {
        Calendar cal = Calendar.getInstance();
        int h12 = cal.get(Calendar.HOUR);
        if (h12 == 0) h12 = 12;
        boolean is24h = is24Hour(context);
        int pillStyle = getPillStyle(context);
        return (ClockChipManager.isEnabled(context) ? 1 : 0)
                + "|"
                + (isShowSecondsEnabled(context) ? 1 : 0)
                + "|"
                + (isSmallSecondsEnabled(context) ? 1 : 0)
                + "|"
                + activeLocale(context).toLanguageTag()
                + "|"
                + context.getResources().getConfiguration().getLayoutDirection()
                + "|"
                + (is24h ? 1 : 0)
                + "|"
                + (isLeadingZero12hEnabled(context) ? 1 : 0)
                + "|"
                + (isShowDateEnabled(context) ? 1 : 0)
                + "|"
                + getQuickStarDateFormat(context)
                + "|"
                + getDatePosition(context)
                + "|"
                + getAmPmStyle(context)
                + "|"
                + getFontStyle(context)
                + "|"
                + pillStyle
                + "|"
                + getTapAction(context)
                + "|"
                + Integer.toHexString(resolveTextColor(context, pillStyle))
                + "|"
                + Integer.toHexString(resolveChipBgColor(context, pillStyle))
                + "|"
                + getTextSizeDp(context)
                + "|"
                + getLeftGapDp(context)
                + "|"
                + getRightGapDp(context)
                + "|"
                + cal.get(Calendar.YEAR)
                + "-"
                + cal.get(Calendar.DAY_OF_YEAR)
                + "|"
                + ((!is24h && h12 >= 10) ? 1 : 0)
                + "|"
                + (isAnyCallActive(context) ? 1 : 0);
    }

    public static long computeMillisUntilNextClockBoundary(boolean is24Hour) {
        Calendar now = Calendar.getInstance();
        long nowMs = now.getTimeInMillis();
        int[] boundaryHours = is24Hour ? new int[] {0} : new int[] {0, 1, 10, 13, 22};
        long bestDelta = Long.MAX_VALUE;
        for (int dayOffset = 0; dayOffset <= 1; dayOffset++) {
            for (int h : boundaryHours) {
                Calendar target = (Calendar) now.clone();
                target.add(Calendar.DAY_OF_YEAR, dayOffset);
                target.set(Calendar.HOUR_OF_DAY, h);
                target.set(Calendar.MINUTE, 0);
                target.set(Calendar.SECOND, 0);
                target.set(Calendar.MILLISECOND, 250);
                long delta = target.getTimeInMillis() - nowMs;
                if (delta > 1000L && delta < bestDelta) bestDelta = delta;
            }
        }
        return bestDelta == Long.MAX_VALUE ? 3600_000L : bestDelta;
    }
}
