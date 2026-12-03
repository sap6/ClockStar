package com.clockstar;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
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

    public static final int CALL_NONE = 0, CALL_AUDIO_ONLY = 1, CALL_ACTIVE = 2;
    public static final int AMPM_HIDDEN = 0, AMPM_NORMAL = 1, AMPM_SMALL = 2;
    public static final int DATE_POS_AFTER = 0, DATE_POS_BEFORE = 1, DATE_POS_BELOW = 2, DATE_POS_ABOVE = 3;
    public static final int FONT_DEFAULT = 0, FONT_REGULAR = 1, FONT_BOLD = 2, FONT_MONOSPACE = 3, FONT_SERIF = 4;
    public static final int COLOR_AUTO = 0, COLOR_DYNAMIC = 1, COLOR_WHITE = 2, COLOR_BLUE = 3, COLOR_MINT = 4, COLOR_AMBER = 5, COLOR_CORAL = 6;
    public static final int PILL_NONE = 0, PILL_SUBTLE = 1, PILL_DYNAMIC = 2, PILL_BLUE = 3, PILL_DARK = 4;
    public static final int TAP_ACTION_CLOCK = 0, TAP_ACTION_CALENDAR = 1, TAP_ACTION_SETTINGS = 2;

    public static final float DEFAULT_TEXT_SIZE_DP = 15.0f;
    public static final float MIN_TEXT_SIZE_DP = 10.0f;
    public static final float MAX_TEXT_SIZE_DP = 20.0f;
    public static final float MIN_GAP_DP = -6.0f;
    public static final float MAX_GAP_DP = 16.0f;

    public static final int STATUS_BAR_LIGHT_TEXT = 0xEDFFFFFF;
    public static final int STATUS_BAR_DARK_TEXT = 0xD91C1C1E;

    private static final String KEY_ORIG_SNAPSHOT_TAKEN = "orig_snapshot_taken";
    private static final String KEY_ORIG_CLOCK_HIDDEN = "orig_clock_hidden";
    private static final String KEY_ORIG_CLOCK_POS = "orig_clock_pos";
    private static final String KEY_TABLET_DATE_OVERRIDE = "tablet_date_override";

    private static final String TOKEN_SHOW_DATE = "slimindicator_show_date";
    private static final String TOKEN_SHOW_AMPM = "slimindicator_show_ampm";
    private static final String TOKEN_LEFT_POS = "left_clock_position";
    private static final String TOKEN_MIDDLE_POS = "middle_clock_position";
    private static final String TOKEN_RIGHT_POS = "right_clock_position";
    private static final String TOKEN_CLOCK = "clock";

    private static final SparseArray<Typeface> FONT_CACHE = new SparseArray<>(4);
    private static Typeface sBaseSecFont;

    record ClockState(
            boolean enabled,
            boolean showSec,
            boolean smallSec,
            boolean is24h,
            boolean pad12h,
            boolean showDate,
            int dateFmt,
            int datePos,
            int amPmStyle,
            int fontStyle,
            int colorMode,
            int pillStyle,
            int tapAction,
            float textSizeDp,
            float leftGapDp,
            float rightGapDp,
            boolean darkTheme,
            boolean inCall,
            int textColor,
            int chipBgColor,
            Locale locale,
            int layoutDir) {
        boolean isRtl() {
            return layoutDir == View.LAYOUT_DIRECTION_RTL;
        }

        boolean fixedWidthHours() {
            return is24h || pad12h;
        }
    }

    public record ClockSpec(
            CharSequence format24,
            CharSequence format12,
            CharSequence line2Format24,
            CharSequence line2Format12,
            CharSequence stockFormat24,
            CharSequence stockFormat12,
            String cardTime24,
            String cardTime12,
            String cardDatePattern,
            String peekDateTitle,
            boolean stacked,
            float textSizeDp,
            float line2TextSizeDp,
            int minTextWidthPx,
            int textColor,
            int chipBgColor,
            float padStartDp,
            float padEndDp,
            float startMarginDp,
            float endMarginDp) {}

    private SamsungClockPrefs() {}

    static int getInt(SharedPreferences p, String key, int def, int max) {
        int v = p.getInt(key, def);
        return (v >= 0 && v <= max) ? v : def;
    }

    static void setInt(Context c, String key, int val, int max) {
        ClockChipManager.getPrefs(c).edit().putInt(key, (val >= 0 && val <= max) ? val : 0).apply();
    }

    static void setBool(Context c, String key, boolean val) {
        ClockChipManager.getPrefs(c).edit().putBoolean(key, val).apply();
    }

    static float getDp(SharedPreferences p, String key, float def, float min, float max) {
        return clampHalfDp(p.getFloat(key, def), def, min, max);
    }

    static void setDp(Context c, String key, float v, float def, float min, float max) {
        ClockChipManager.getPrefs(c).edit().putFloat(key, clampHalfDp(v, def, min, max)).apply();
    }

    private static float clampHalfDp(float v, float def, float min, float max) {
        return Float.isNaN(v) ? def : Math.max(min, Math.min(max, Math.round(v * 2.0f) / 2.0f));
    }

    public static boolean hasWriteSecureSettings(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static int readCallState(Context c) {
        try {
            if (c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    == PackageManager.PERMISSION_GRANTED) {
                TelecomManager tm = c.getSystemService(TelecomManager.class);
                if (tm != null && tm.isInCall()) return CALL_ACTIVE;
            }
        } catch (Throwable ignored) {
        }
        try {
            ContentResolver cr = c.getContentResolver();
            if (Settings.System.getInt(cr, "mic_mode_enable", 0) == 1
                    || Settings.System.getInt(cr, "mic_mode_wificall", 0) == 1) {
                return CALL_ACTIVE;
            }
        } catch (Throwable ignored) {
        }
        try {
            AudioManager am = c.getSystemService(AudioManager.class);
            if (am != null) {
                int m = am.getMode();
                if (m == AudioManager.MODE_RINGTONE
                        || m == AudioManager.MODE_IN_CALL
                        || m == AudioManager.MODE_IN_COMMUNICATION
                        || m == AudioManager.MODE_CALL_SCREENING
                        || m == AudioManager.MODE_COMMUNICATION_REDIRECT) {
                    return CALL_AUDIO_ONLY;
                }
            }
        } catch (Throwable ignored) {
        }
        return CALL_NONE;
    }

    public static boolean isAnyCallActive(Context c) {
        return readCallState(c) != CALL_NONE;
    }

    public static boolean isLauncherIconEnabled(Context c) {
        try {
            ComponentName cn = new ComponentName(c.getPackageName(), LAUNCHER_ALIAS_CLASS);
            return c.getPackageManager().getComponentEnabledSetting(cn)
                    == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setLauncherIconEnabled(Context c, boolean enabled) {
        try {
            ComponentName cn = new ComponentName(c.getPackageName(), LAUNCHER_ALIAS_CLASS);
            int state = enabled
                    ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            c.getPackageManager().setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {
        }
    }

    public static boolean isSystemDarkTheme(Context c) {
        try {
            int night = Settings.System.getInt(c.getContentResolver(), "display_night_theme", -1);
            if (night != -1) return night == 1;
        } catch (Exception ignored) {
        }
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static ClockState readState(
            Context c, SharedPreferences p, LinkedHashSet<String> tokens, boolean inCall) {
        Configuration cfg = c.getResources().getConfiguration();
        Locale loc = cfg.getLocales().get(0);
        if (loc == null) loc = Locale.getDefault();
        boolean darkTheme = isSystemDarkTheme(c);
        boolean enabled = p.getInt(ClockChipManager.KEY_MODE, 1) != 0;
        boolean showSec = p.getBoolean(KEY_SHOW_SECONDS, true);
        boolean smallSec = p.getBoolean(KEY_SMALL_SECONDS, false);
        boolean is24h = DateFormat.is24HourFormat(c);
        boolean pad12h = p.getBoolean(KEY_LEADING_ZERO_12H, false);
        boolean showDate = isShowDateEnabled(c, p, tokens);
        int dateFmt = getQuickStarDateFormat(c);
        int datePos = getInt(p, KEY_DATE_POSITION, DATE_POS_AFTER, DATE_POS_ABOVE);
        int amPmStyle = !tokens.contains(TOKEN_SHOW_AMPM)
                ? AMPM_HIDDEN
                : (p.getBoolean(KEY_SMALL_AMPM, false) ? AMPM_SMALL : AMPM_NORMAL);
        int fontStyle = getInt(p, KEY_FONT_STYLE, FONT_DEFAULT, FONT_SERIF);
        int colorMode = getInt(p, KEY_TEXT_COLOR_MODE, COLOR_AUTO, COLOR_CORAL);
        int pillStyle = getInt(p, KEY_PILL_STYLE, PILL_NONE, PILL_DARK);
        int tapAction = getInt(p, KEY_TAP_ACTION, TAP_ACTION_CLOCK, TAP_ACTION_SETTINGS);
        float textSizeDp = getDp(p, KEY_TEXT_SIZE_DP, DEFAULT_TEXT_SIZE_DP, MIN_TEXT_SIZE_DP, MAX_TEXT_SIZE_DP);
        float leftGapDp = getDp(p, KEY_START_OFFSET_DP, 0f, MIN_GAP_DP, MAX_GAP_DP);
        float rightGapDp = getDp(p, KEY_END_OFFSET_DP, 0f, MIN_GAP_DP, MAX_GAP_DP);
        int chipBgColor = resolveChipBgColor(c, pillStyle, darkTheme);
        int textColor = resolveTextColor(c, colorMode, pillStyle, darkTheme);
        return new ClockState(
                enabled, showSec, smallSec, is24h, pad12h, showDate, dateFmt, datePos, amPmStyle,
                fontStyle, colorMode, pillStyle, tapAction, textSizeDp, leftGapDp, rightGapDp,
                darkTheme, inCall, textColor, chipBgColor, loc, cfg.getLayoutDirection());
    }

    public static boolean setAmPmStyle(Context c, int style) {
        setBool(c, KEY_SMALL_AMPM, style == AMPM_SMALL);
        return updateToken(c.getContentResolver(), TOKEN_SHOW_AMPM, style != AMPM_HIDDEN);
    }

    private static int resolveChipBgColor(Context c, int pillStyle, boolean darkTheme) {
        return switch (pillStyle) {
            case PILL_SUBTLE -> darkTheme ? 0x33FFFFFF : 0x1F000000;
            case PILL_DYNAMIC -> systemColorOrDefault(c, android.R.color.system_accent1_600, 0xFF387AFF);
            case PILL_BLUE -> 0xFF387AFF;
            case PILL_DARK -> 0xEB1C1E26;
            default -> 0;
        };
    }

    private static int resolveTextColor(Context c, int colorMode, int pillStyle, boolean darkTheme) {
        boolean onSolidPill = pillStyle == PILL_DYNAMIC || pillStyle == PILL_BLUE || pillStyle == PILL_DARK;
        boolean darkBg = onSolidPill || darkTheme;
        return switch (colorMode) {
            case COLOR_DYNAMIC -> systemColorOrDefault(
                    c,
                    darkBg ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600,
                    darkBg ? 0xFF8AB4F8 : 0xFF1E65F3);
            case COLOR_WHITE -> 0xF5FFFFFF;
            case COLOR_BLUE -> darkBg ? 0xFF6EA8FF : 0xFF1E65F3;
            case COLOR_MINT -> darkBg ? 0xFF4EE080 : 0xFF168A42;
            case COLOR_AMBER -> darkBg ? 0xFFFFC857 : 0xFFC77700;
            case COLOR_CORAL -> darkBg ? 0xFFFF7A7A : 0xFFD9383A;
            default -> onSolidPill ? 0xF5FFFFFF : (darkTheme ? STATUS_BAR_LIGHT_TEXT : STATUS_BAR_DARK_TEXT);
        };
    }

    private static int systemColorOrDefault(Context c, int resId, int fallback) {
        try {
            return c.getColor(resId);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    static LinkedHashSet<String> readBlacklistTokens(ContentResolver cr) {
        String raw = Settings.Secure.getString(cr, "icon_blacklist");
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        if (raw != null && !raw.isEmpty()) {
            for (String part : raw.split(",")) {
                String t = part.trim();
                if (!t.isEmpty()) tokens.add(t);
            }
        }
        return tokens;
    }

    private static boolean writeBlacklistTokensIfChanged(
            ContentResolver cr, LinkedHashSet<String> current, LinkedHashSet<String> updated) {
        if (current.equals(updated)) return false;
        try {
            if (!Settings.Secure.putString(cr, "icon_blacklist", String.join(",", updated))) {
                return false;
            }
            current.clear();
            current.addAll(updated);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    private static boolean isShowDateEnabled(
            Context c, SharedPreferences p, LinkedHashSet<String> tokens) {
        if (tokens.contains(TOKEN_SHOW_DATE)) return true;
        try {
            if (c.getResources().getConfiguration().smallestScreenWidthDp >= 600) {
                if (p.getInt(KEY_TABLET_DATE_OVERRIDE, -1) == 0) return false;
                return Settings.System.getInt(c.getContentResolver(), "status_bar_show_date", 0) == 1;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static boolean setShowDateEnabled(Context c, boolean enabled) {
        ClockChipManager.getPrefs(c).edit().putInt(KEY_TABLET_DATE_OVERRIDE, enabled ? 1 : 0).apply();
        if (c.getResources().getConfiguration().smallestScreenWidthDp >= 600) {
            try {
                Settings.System.putInt(c.getContentResolver(), "status_bar_show_date", enabled ? 1 : 0);
            } catch (Throwable ignored) {
            }
        }
        return updateToken(c.getContentResolver(), TOKEN_SHOW_DATE, enabled);
    }

    private static boolean updateToken(ContentResolver cr, String token, boolean present) {
        LinkedHashSet<String> current = readBlacklistTokens(cr);
        LinkedHashSet<String> updated = new LinkedHashSet<>(current);
        if (present) updated.add(token);
        else updated.remove(token);
        return writeBlacklistTokensIfChanged(cr, current, updated);
    }

    private static int getQuickStarDateFormat(Context c) {
        try {
            int fmt = Settings.Global.getInt(
                    c.getContentResolver(), "quickstar_indicator_clock_date_format", 0);
            return (fmt >= 0 && fmt <= 5) ? fmt : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    public static boolean setQuickStarDateFormat(Context c, int fmt) {
        try {
            return Settings.Global.putInt(
                    c.getContentResolver(),
                    "quickstar_indicator_clock_date_format",
                    Math.max(0, Math.min(5, fmt)));
        } catch (SecurityException e) {
            return false;
        }
    }

    static boolean isSecureStateHealthy(Context c, boolean inCall, LinkedHashSet<String> tokens) {
        if (!hasWriteSecureSettings(c)) return true;
        try {
            ContentResolver cr = c.getContentResolver();
            if (Settings.Secure.getInt(cr, "quickstar_indicator_hide_ongoing_chip", 0) != 1
                    || Settings.Secure.getInt(cr, "enable_notification_nowbar_test", 0) != 1) {
                return false;
            }
            return !inCall
                    ? (tokens.contains(TOKEN_MIDDLE_POS)
                            && tokens.contains(TOKEN_CLOCK)
                            && !tokens.contains(TOKEN_LEFT_POS)
                            && !tokens.contains(TOKEN_RIGHT_POS))
                    : (!tokens.contains(TOKEN_MIDDLE_POS)
                            && !tokens.contains(TOKEN_RIGHT_POS)
                            && !tokens.contains(TOKEN_CLOCK));
        } catch (Exception e) {
            return false;
        }
    }

    static boolean applyClockVisibilityTokens(
            ContentResolver cr, SharedPreferences p, LinkedHashSet<String> current, boolean hideStockClock) {
        LinkedHashSet<String> updated = new LinkedHashSet<>(current);
        if (!p.getBoolean(KEY_ORIG_SNAPSHOT_TAKEN, false)) {
            String origPos = "none";
            if (updated.contains(TOKEN_LEFT_POS)) origPos = TOKEN_LEFT_POS;
            else if (updated.contains(TOKEN_RIGHT_POS)) origPos = TOKEN_RIGHT_POS;
            else if (updated.contains(TOKEN_MIDDLE_POS) && !updated.contains(TOKEN_CLOCK)) {
                origPos = TOKEN_MIDDLE_POS;
            }
            p.edit()
                    .putBoolean(KEY_ORIG_SNAPSHOT_TAKEN, true)
                    .putBoolean(KEY_ORIG_CLOCK_HIDDEN,
                            updated.contains(TOKEN_CLOCK) && !updated.contains(TOKEN_MIDDLE_POS))
                    .putString(KEY_ORIG_CLOCK_POS, origPos)
                    .apply();
        }
        if (hideStockClock) {
            // middle_clock_position + clock collapses left_clock_container to GONE.
            updated.remove(TOKEN_LEFT_POS);
            updated.remove(TOKEN_RIGHT_POS);
            updated.add(TOKEN_MIDDLE_POS);
            updated.add(TOKEN_CLOCK);
        } else {
            updated.remove(TOKEN_MIDDLE_POS);
            updated.remove(TOKEN_RIGHT_POS);
            updated.remove(TOKEN_CLOCK);
            if (TOKEN_LEFT_POS.equals(p.getString(KEY_ORIG_CLOCK_POS, "none"))) {
                updated.add(TOKEN_LEFT_POS);
            } else {
                updated.remove(TOKEN_LEFT_POS);
            }
        }
        return writeBlacklistTokensIfChanged(cr, current, updated);
    }

    static boolean restoreOriginalClockState(
            ContentResolver cr, SharedPreferences p, LinkedHashSet<String> current) {
        LinkedHashSet<String> updated = new LinkedHashSet<>(current);
        if (!p.getBoolean(KEY_ORIG_SNAPSHOT_TAKEN, false)) {
            if (!updated.contains(TOKEN_MIDDLE_POS) || !updated.contains(TOKEN_CLOCK)) return false;
            updated.remove(TOKEN_MIDDLE_POS);
            updated.remove(TOKEN_CLOCK);
            return writeBlacklistTokensIfChanged(cr, current, updated);
        }

        String origPos = p.getString(KEY_ORIG_CLOCK_POS, "none");
        updated.remove(TOKEN_LEFT_POS);
        updated.remove(TOKEN_MIDDLE_POS);
        updated.remove(TOKEN_RIGHT_POS);
        if (p.getBoolean(KEY_ORIG_CLOCK_HIDDEN, false)) updated.add(TOKEN_CLOCK);
        else updated.remove(TOKEN_CLOCK);
        if (TOKEN_LEFT_POS.equals(origPos)
                || TOKEN_MIDDLE_POS.equals(origPos)
                || TOKEN_RIGHT_POS.equals(origPos)) {
            updated.add(origPos);
        }
        boolean changed = writeBlacklistTokensIfChanged(cr, current, updated);
        p.edit()
                .remove(KEY_ORIG_SNAPSHOT_TAKEN)
                .remove(KEY_ORIG_CLOCK_HIDDEN)
                .remove(KEY_ORIG_CLOCK_POS)
                .remove(KEY_TABLET_DATE_OVERRIDE)
                .apply();
        return changed;
    }

    private static String buildTimePattern(
            Locale locale, boolean is24h, boolean showAmPm, boolean withSeconds, boolean pad12h) {
        String raw = (is24h && "ko".equals(locale.getLanguage()))
                ? (withSeconds ? "a H:mm:ss" : "a H:mm")
                : DateFormat.getBestDateTimePattern(
                        locale, (is24h ? "H" : "h") + (withSeconds ? "ms" : "m"));
        raw = sanitizeTimePattern(raw, is24h, pad12h);
        return (!is24h && showAmPm) ? raw.replace('\u202f', ' ').trim() : stripUnquotedAmPm(raw);
    }

    private static String sanitizeTimePattern(String pat, boolean is24h, boolean pad12h) {
        int len = pat.length();
        StringBuilder sb = new StringBuilder(len + 2);
        boolean q = false;
        for (int i = 0; i < len; i++) {
            char c = pat.charAt(i);
            if (c == '\'') {
                q = !q;
                sb.append(c);
            } else if (!q && !is24h && (c == 'K' || c == 'h')) {
                char prev = i > 0 ? pat.charAt(i - 1) : 0;
                char next = i + 1 < len ? pat.charAt(i + 1) : 0;
                boolean single = prev != 'h' && prev != 'K' && next != 'h' && next != 'K';
                sb.append((pad12h && single) ? "hh" : "h");
            } else if (!q && c == 'K') {
                sb.append('h');
            } else if (!q && c == 'k') {
                sb.append('H');
            } else if (!q && is24h && c == 'H') {
                boolean single = (i == 0 || pat.charAt(i - 1) != 'H')
                        && (i + 1 >= len || pat.charAt(i + 1) != 'H');
                sb.append(single ? "HH" : "H");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String stripUnquotedAmPm(String pat) {
        int len = pat.length();
        StringBuilder sb = new StringBuilder(len);
        boolean q = false;
        for (int i = 0; i < len; i++) {
            char c = pat.charAt(i);
            if (c == '\'') {
                q = !q;
                sb.append(c);
            } else if (!q && c == 'a') {
                while (sb.length() > 0 && isSpaceChar(sb.charAt(sb.length() - 1))) {
                    sb.deleteCharAt(sb.length() - 1);
                }
                while (i + 1 < len && isSpaceChar(pat.charAt(i + 1))) i++;
            } else if (q || c != '\u202f') {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    private static boolean isSpaceChar(char c) {
        return Character.isWhitespace(c) || c == '\u202f' || c == '\u00a0';
    }

    private static CharSequence applyTimeSubSpans(
            String pat, boolean smallSeconds, boolean smallAmPm) {
        if (!smallSeconds && !smallAmPm) return pat;
        if (smallAmPm) {
            int len = pat.length();
            StringBuilder norm = new StringBuilder(len + 1);
            boolean q = false;
            for (int i = 0; i < len; i++) {
                char c = pat.charAt(i);
                norm.append(c);
                if (c == '\'') q = !q;
                else if (!q && c == 'a' && i + 1 < len
                        && pat.charAt(i + 1) != 'a' && Character.isLetter(pat.charAt(i + 1))) {
                    norm.append('\u200b');
                }
            }
            pat = norm.toString();
        }
        SpannableStringBuilder ssb = new SpannableStringBuilder(pat);
        boolean q = false;
        int len = pat.length();
        for (int i = 0; i < len; i++) {
            char c = pat.charAt(i);
            if (c == '\'') {
                q = !q;
            } else if (!q && ((smallSeconds && c == 's') || (smallAmPm && c == 'a'))) {
                int start = i;
                while (i + 1 < len && pat.charAt(i + 1) == c) i++;
                if (c == 's' && start > 0 && (pat.charAt(start - 1) == ':' || pat.charAt(start - 1) == '.')) {
                    start--;
                }
                ssb.setSpan(new RelativeSizeSpan(0.75f), start, i + 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            }
        }
        return ssb;
    }

    private static String buildQuickStarDatePattern(Locale locale, int fmt) {
        return switch (fmt) {
            case 1 -> DateFormat.getBestDateTimePattern(locale, "Md").trim();
            case 2 -> DateFormat.getBestDateTimePattern(locale, "MMMd").trim();
            case 3 -> DateFormat.getBestDateTimePattern(locale, "EEEd").trim();
            case 4 -> DateFormat.getBestDateTimePattern(
                    locale, "ja".equals(locale.getLanguage()) ? "EEEE" : "EEE").trim();
            case 5 -> ("ko".equals(locale.getLanguage()) || Locale.KOREA.equals(locale))
                    ? "M/d (E)"
                    : DateFormat.getBestDateTimePattern(locale, "EEE, M d").trim();
            default -> DateFormat.getBestDateTimePattern(locale, "EEE, MMM d").trim();
        };
    }

    public static String formatDatePreview(Locale locale, int fmt, Date date) {
        return DateFormat.format(buildQuickStarDatePattern(locale, fmt), date).toString();
    }

    private static SpannableStringBuilder concatSpanned(CharSequence... parts) {
        StringBuilder plain = new StringBuilder();
        for (CharSequence p : parts) plain.append(p);
        SpannableStringBuilder out = new SpannableStringBuilder(plain);
        int offset = 0;
        for (CharSequence p : parts) {
            if (p instanceof Spanned sp) {
                for (Object span : sp.getSpans(0, sp.length(), Object.class)) {
                    out.setSpan(span, offset + sp.getSpanStart(span), offset + sp.getSpanEnd(span), sp.getSpanFlags(span));
                }
            }
            offset += p.length();
        }
        return out;
    }

    private static CharSequence applyFontStyle(CharSequence text, int fontStyle) {
        if (fontStyle == FONT_DEFAULT || text.length() == 0) return text;
        SpannableStringBuilder out = concatSpanned(text);
        switch (fontStyle) {
            case FONT_REGULAR -> spanAll(out, new StyleSpan(Typeface.NORMAL, -200));
            case FONT_BOLD -> spanAll(out, new StyleSpan(Typeface.BOLD, 150));
            case FONT_MONOSPACE -> {
                spanAll(out, new TypefaceSpan("monospace"));
                spanAll(out, new StyleSpan(Typeface.NORMAL, -200));
            }
            case FONT_SERIF -> {
                spanAll(out, new TypefaceSpan("serif"));
                spanAll(out, new StyleSpan(Typeface.NORMAL, -150));
            }
            default -> {}
        }
        return out;
    }

    private static CharSequence buildInlineFormat(
            CharSequence styledTime, String datePat, int datePos, String sep, boolean isRtl, int fontStyle) {
        CharSequence combined = datePat.isEmpty()
                ? styledTime
                : (((datePos == DATE_POS_BEFORE) != isRtl)
                        ? concatSpanned(datePat, sep, styledTime)
                        : concatSpanned(styledTime, sep, datePat));
        return applyFontStyle(combined, fontStyle);
    }

    private static void spanAll(SpannableStringBuilder ssb, Object span) {
        ssb.setSpan(span, 0, ssb.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
    }

    static ClockSpec buildClockSpec(Context c, ClockState s) {
        Locale locale = s.locale();
        boolean isRtl = s.isRtl();
        boolean smallSec = s.showSec() && s.smallSec();
        boolean showAmPm = s.amPmStyle() != AMPM_HIDDEN;
        int datePos = s.showDate() ? s.datePos() : DATE_POS_AFTER;
        boolean stacked = s.showDate() && (datePos == DATE_POS_BELOW || datePos == DATE_POS_ABOVE);
        Date now = new Date();

        String cardDatePattern = DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd").trim();
        String peekTitle = DateFormat.format(cardDatePattern, now).toString();
        String cardTime24 = buildTimePattern(locale, true, false, true, false);
        String cardTime12 = buildTimePattern(locale, false, true, true, s.pad12h());
        String time24 = buildTimePattern(locale, true, false, s.showSec(), false);
        String time12 = buildTimePattern(locale, false, showAmPm, s.showSec(), s.pad12h());
        String stockTime24 = buildTimePattern(locale, true, false, false, false);
        String stockTime12 = buildTimePattern(locale, false, showAmPm, false, false);
        String datePat = s.showDate() ? buildQuickStarDatePattern(locale, s.dateFmt()) : "";

        float baseEdgeDp = (s.chipBgColor() != 0) ? 0f : -5f;
        float rawStartDp = baseEdgeDp + s.leftGapDp();
        float rawEndDp = baseEdgeDp + s.rightGapDp();
        float startMarginDp = Math.min(0f, rawStartDp);
        float padStartDp = Math.max(0f, rawStartDp);
        float endMarginDp = Math.min(0f, rawEndDp);
        float padEndDp = Math.max(0f, rawEndDp);

        CharSequence styled24 = applyTimeSubSpans(time24, smallSec, false);
        CharSequence styled12 = applyTimeSubSpans(time12, smallSec, s.amPmStyle() == AMPM_SMALL);
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        float maxTextWidthDp = Math.max(64f, 104f - (10f + padStartDp + padEndDp + startMarginDp + endMarginDp));

        TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.setTypeface(secFont(600));
        paint.setFontFeatureSettings("tnum");

        CharSequence line1Fmt24, line1Fmt12, line2Fmt24, line2Fmt12;
        float line1SizeDp, line2SizeDp;
        String sep = "  ";
        float measuredPx;

        if (stacked) {
            CharSequence styledTime24 = applyFontStyle(styled24, s.fontStyle());
            CharSequence styledTime12 = applyFontStyle(styled12, s.fontStyle());
            CharSequence styledDate = applyFontStyle(datePat, s.fontStyle());
            float timeSizeDp = Math.max(7.5f, Math.min(12.0f, Math.round(s.textSizeDp() * 0.64f * 10f) / 10f));
            float dateSizeDp = Math.max(6.0f, Math.min(9.5f, Math.round(s.textSizeDp() * 0.49f * 10f) / 10f));
            boolean dateTop = datePos == DATE_POS_ABOVE;
            line1Fmt24 = dateTop ? styledDate : styledTime24;
            line1Fmt12 = dateTop ? styledDate : styledTime12;
            line2Fmt24 = dateTop ? styledTime24 : styledDate;
            line2Fmt12 = dateTop ? styledTime12 : styledDate;
            line1SizeDp = dateTop ? dateSizeDp : timeSizeDp;
            line2SizeDp = dateTop ? timeSizeDp : dateSizeDp;

            CharSequence s1 = DateFormat.format(s.is24h() ? line1Fmt24 : line1Fmt12, now);
            CharSequence s2 = DateFormat.format(s.is24h() ? line2Fmt24 : line2Fmt12, now);
            measuredPx = Math.max(measureLinePx(paint, dm, s1, line1SizeDp), measureLinePx(paint, dm, s2, line2SizeDp));
            float measuredDp = (measuredPx / dm.density) + 2f;
            if (measuredDp > maxTextWidthDp && measuredDp > 0f) {
                float scale = maxTextWidthDp / measuredDp;
                line1SizeDp = Math.max(6.5f, (float) (Math.floor(line1SizeDp * scale * 10f) / 10f));
                line2SizeDp = Math.max(6.5f, (float) (Math.floor(line2SizeDp * scale * 10f) / 10f));
                measuredPx = Math.max(measureLinePx(paint, dm, s1, line1SizeDp), measureLinePx(paint, dm, s2, line2SizeDp));
            }
        } else {
            line1Fmt24 = buildInlineFormat(styled24, datePat, datePos, sep, isRtl, s.fontStyle());
            line1Fmt12 = buildInlineFormat(styled12, datePat, datePos, sep, isRtl, s.fontStyle());
            line2Fmt24 = "";
            line2Fmt12 = "";
            line1SizeDp = s.textSizeDp();
            line2SizeDp = 0f;

            CharSequence sample = DateFormat.format(s.is24h() ? line1Fmt24 : line1Fmt12, now);
            measuredPx = measureLinePx(paint, dm, sample, line1SizeDp);
            float measuredDp = (measuredPx / dm.density) + 2f;
            if (measuredDp > maxTextWidthDp) {
                if (s.showDate()) {
                    sep = " ";
                    line1Fmt24 = buildInlineFormat(styled24, datePat, datePos, sep, isRtl, s.fontStyle());
                    line1Fmt12 = buildInlineFormat(styled12, datePat, datePos, sep, isRtl, s.fontStyle());
                    sample = DateFormat.format(s.is24h() ? line1Fmt24 : line1Fmt12, now);
                    measuredPx = measureLinePx(paint, dm, sample, line1SizeDp);
                    measuredDp = (measuredPx / dm.density) + 2f;
                }
                if (measuredDp > maxTextWidthDp && measuredDp > 0f) {
                    line1SizeDp = Math.max(MIN_TEXT_SIZE_DP, (float) (Math.floor(line1SizeDp * (maxTextWidthDp / measuredDp) * 10f) / 10f));
                    measuredPx = measureLinePx(paint, dm, sample, line1SizeDp);
                }
            }
        }

        String stockFmt24 = datePat.isEmpty() ? stockTime24 : (isRtl ? datePat + sep + stockTime24 : stockTime24 + sep + datePat);
        String stockFmt12 = datePat.isEmpty() ? stockTime12 : (isRtl ? datePat + sep + stockTime12 : stockTime12 + sep + datePat);
        return new ClockSpec(
                line1Fmt24, line1Fmt12, line2Fmt24, line2Fmt12, stockFmt24, stockFmt12,
                cardTime24, cardTime12, cardDatePattern, peekTitle, stacked, line1SizeDp, line2SizeDp,
                (int) Math.ceil(measuredPx), s.textColor(), s.chipBgColor(),
                padStartDp, padEndDp, startMarginDp, endMarginDp);
    }

    private static float measureLinePx(TextPaint paint, DisplayMetrics dm, CharSequence text, float sizeDp) {
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, sizeDp, dm));
        return Layout.getDesiredWidth(text, paint);
    }

    public static Typeface secFont(int weight) {
        synchronized (FONT_CACHE) {
            Typeface cached = FONT_CACHE.get(weight);
            if (cached != null) return cached;
            if (sBaseSecFont == null) sBaseSecFont = Typeface.create("sec", Typeface.NORMAL);
            Typeface created = Typeface.create(sBaseSecFont, weight, false);
            FONT_CACHE.put(weight, created);
            return created;
        }
    }

    static String computeStateSignature(ClockState s) {
        Calendar cal = Calendar.getInstance();
        int h12 = cal.get(Calendar.HOUR);
        if (h12 == 0) h12 = 12;
        return new StringBuilder(96)
                .append(s.enabled() ? '1' : '0').append('|')
                .append(s.showSec() ? '1' : '0').append('|')
                .append(s.smallSec() ? '1' : '0').append('|')
                .append(s.locale().toLanguageTag()).append('|')
                .append(s.layoutDir()).append('|')
                .append(s.is24h() ? '1' : '0').append('|')
                .append(s.pad12h() ? '1' : '0').append('|')
                .append(s.showDate() ? '1' : '0').append('|')
                .append(s.dateFmt()).append('|')
                .append(s.datePos()).append('|')
                .append(s.amPmStyle()).append('|')
                .append(s.fontStyle()).append('|')
                .append(s.pillStyle()).append('|')
                .append(s.tapAction()).append('|')
                .append(Integer.toHexString(s.textColor())).append('|')
                .append(Integer.toHexString(s.chipBgColor())).append('|')
                .append(s.textSizeDp()).append('|')
                .append(s.leftGapDp()).append('|')
                .append(s.rightGapDp()).append('|')
                .append(cal.get(Calendar.YEAR)).append('-').append(cal.get(Calendar.DAY_OF_YEAR)).append('|')
                .append((!s.fixedWidthHours() && h12 >= 10) ? '1' : '0').append('|')
                .append(s.inCall() ? '1' : '0')
                .toString();
    }

    public static long computeMillisUntilNextClockBoundary(boolean fixedWidthHours) {
        Calendar now = Calendar.getInstance();
        long nowMs = now.getTimeInMillis();
        Calendar target = (Calendar) now.clone();
        int[] boundaryHours = fixedWidthHours ? new int[] {0} : new int[] {0, 1, 10, 13, 22};
        long bestDelta = Long.MAX_VALUE;
        for (int dayOffset = 0; dayOffset <= 1; dayOffset++) {
            for (int h : boundaryHours) {
                target.setTimeInMillis(nowMs);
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
