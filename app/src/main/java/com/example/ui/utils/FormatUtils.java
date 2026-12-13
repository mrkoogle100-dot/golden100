package com.example.ui.utils;

import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;

import androidx.annotation.AttrRes;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

import com.example.R;
import com.example.data.database.entity.UserSettingsEntity;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public final class FormatUtils {

    private FormatUtils() {}

    @NonNull
    public static String formatDuration(long durationMs) {
        if (durationMs < 0L) durationMs = 0L;
        long totalSec = durationMs / 1000L;
        long hours = totalSec / 3600L;
        long minutes = (totalSec % 3600L) / 60L;
        long seconds = totalSec % 60L;
        if (hours > 0L) {
            return String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds);
    }

    @NonNull
    public static String formatFileSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return String.format(Locale.getDefault(), "%.2f MB", mb);
        double gb = mb / 1024.0;
        return String.format(Locale.getDefault(), "%.2f GB", gb);
    }

    @NonNull
    public static String formatDateSeconds(long epochSeconds) {
        if (epochSeconds <= 0L) return "Unknown";
        return DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(epochSeconds * 1000L));
    }

    @NonNull
    public static String formatSpeed(float speed) {
        return String.format(Locale.US, "%.2fx", speed);
    }

    @NonNull
    public static String formatFrequencyHz(int hz) {
        if (hz >= 1000) {
            double khz = hz / 1000.0;
            if (khz == Math.floor(khz)) {
                return ((int) khz) + "kHz";
            }
            return String.format(Locale.US, "%.1fkHz", khz);
        }
        return hz + "Hz";
    }

    @ColorInt
    public static int resolveThemeColor(@NonNull Context context, @AttrRes int attr) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, tv, true)) {
            return tv.data;
        }
        return context.getColor(R.color.aurum_gold);
    }

    public static int dpToPx(@NonNull Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private static final String PREFS_APPEARANCE = "aurum_appearance_prefs";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_FONT_FAMILY = "font_family";
    private static final String KEY_FONT_SCALE = "font_scale";
    private static final String KEY_AUTO_SCAN_ON_LAUNCH = "auto_scan_on_launch";

    public static void saveAppearancePrefs(@NonNull Context context, int themeMode, int fontFamily, float fontScale) {
        float clampedScale = Math.max(0.85f, Math.min(1.25f, fontScale));
        context.getApplicationContext()
            .getSharedPreferences(PREFS_APPEARANCE, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME_MODE, themeMode)
            .putInt(KEY_FONT_FAMILY, fontFamily)
            .putFloat(KEY_FONT_SCALE, clampedScale)
            .apply();
    }

    public static void saveAutoScanPref(@NonNull Context context, boolean autoScanOnLaunch) {
        context.getApplicationContext()
            .getSharedPreferences(PREFS_APPEARANCE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_SCAN_ON_LAUNCH, autoScanOnLaunch)
            .apply();
    }

    public static boolean isAutoScanOnLaunch(@NonNull Context context) {
        return context.getApplicationContext()
            .getSharedPreferences(PREFS_APPEARANCE, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SCAN_ON_LAUNCH, true);
    }

    public static int getSavedThemeMode(@NonNull Context context) {
        return context.getApplicationContext()
            .getSharedPreferences(PREFS_APPEARANCE, Context.MODE_PRIVATE)
            .getInt(KEY_THEME_MODE, UserSettingsEntity.THEME_SUNNY_GLASS);
    }

    public static int getSavedFontFamily(@NonNull Context context) {
        return context.getApplicationContext()
            .getSharedPreferences(PREFS_APPEARANCE, Context.MODE_PRIVATE)
            .getInt(KEY_FONT_FAMILY, UserSettingsEntity.FONT_SYSTEM);
    }

    public static float getSavedFontScale(@NonNull Context context) {
        float raw = context.getApplicationContext()
            .getSharedPreferences(PREFS_APPEARANCE, Context.MODE_PRIVATE)
            .getFloat(KEY_FONT_SCALE, 1.0f);
        return Math.max(0.85f, Math.min(1.25f, raw));
    }

    public static int nightModeForTheme(int themeMode) {
        switch (themeMode) {
            case UserSettingsEntity.THEME_GOLDEN_DARK:
            case UserSettingsEntity.THEME_AMOLED_GOLD:
                return AppCompatDelegate.MODE_NIGHT_YES;
            case UserSettingsEntity.THEME_FOLLOW_SYSTEM:
                return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            case UserSettingsEntity.THEME_SUNNY_GLASS:
            default:
                return AppCompatDelegate.MODE_NIGHT_NO;
        }
    }

    public static void applyNightModeFromPrefs(@NonNull Context context) {
        int desired = nightModeForTheme(getSavedThemeMode(context));
        if (AppCompatDelegate.getDefaultNightMode() != desired) {
            AppCompatDelegate.setDefaultNightMode(desired);
        }
    }

    @NonNull
    public static Context wrapWithFontScale(@NonNull Context newBase) {
        float scale = getSavedFontScale(newBase);
        if (Math.abs(scale - 1.0f) <= 0.01f) {
            return newBase;
        }
        Configuration config = new Configuration(newBase.getResources().getConfiguration());
        config.fontScale = scale;
        return newBase.createConfigurationContext(config);
    }

    public static void applyActivityThemeAndFont(@NonNull Context activityContext) {
        int themeMode = getSavedThemeMode(activityContext);
        switch (themeMode) {
            case UserSettingsEntity.THEME_GOLDEN_DARK:
                activityContext.setTheme(R.style.Theme_AurumMusic_GoldenDark);
                break;
            case UserSettingsEntity.THEME_AMOLED_GOLD:
                activityContext.setTheme(R.style.Theme_AurumMusic_AmoledGold);
                break;
            case UserSettingsEntity.THEME_FOLLOW_SYSTEM:
                activityContext.setTheme(R.style.Theme_AurumMusic_FollowSystem);
                break;
            case UserSettingsEntity.THEME_SUNNY_GLASS:
            default:
                activityContext.setTheme(R.style.Theme_AurumMusic_SunnyGlass);
                break;
        }

        int fontFamily = getSavedFontFamily(activityContext);
        if (fontFamily == UserSettingsEntity.FONT_SERIF) {
            activityContext.getTheme().applyStyle(R.style.ThemeOverlay_Aurum_FontSerif, true);
        } else if (fontFamily == UserSettingsEntity.FONT_SANS) {
            activityContext.getTheme().applyStyle(R.style.ThemeOverlay_Aurum_FontSans, true);
        } else {
            activityContext.getTheme().applyStyle(R.style.ThemeOverlay_Aurum_FontSystem, true);
        }
    }

    public static void styleFluffyGlassTabs(@NonNull com.google.android.material.tabs.TabLayout tabLayout) {
        android.view.View firstChild = tabLayout.getChildAt(0);
        if (!(firstChild instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup strip = (android.view.ViewGroup) firstChild;
        int hMargin = dpToPx(tabLayout.getContext(), 5);
        int vMargin = dpToPx(tabLayout.getContext(), 4);
        float elev = dpToPx(tabLayout.getContext(), 2);
        for (int i = 0; i < strip.getChildCount(); i++) {
            android.view.View tab = strip.getChildAt(i);
            android.view.ViewGroup.LayoutParams lp = tab.getLayoutParams();
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams mlp = (android.view.ViewGroup.MarginLayoutParams) lp;
                mlp.setMargins(hMargin, vMargin, hMargin, vMargin);
                tab.setLayoutParams(mlp);
            }
            tab.setElevation(elev);
        }
        tabLayout.requestLayout();
    }
}
