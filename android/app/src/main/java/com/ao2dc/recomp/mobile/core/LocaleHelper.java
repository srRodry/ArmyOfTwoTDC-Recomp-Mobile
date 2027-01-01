package com.ao2dc.recomp.mobile.core;

import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

/**
 * Runtime PT-BR / EN language switcher backed by AppCompatDelegate per-app locales.
 */
public final class LocaleHelper {
    private LocaleHelper() {}

    public static void applySavedLocale(Context context) {
        String lang = new AppPrefs(context).getLanguage();
        applyLocale(lang);
    }

    public static void applyLocale(String lang) {
        if ("pt-BR".equalsIgnoreCase(lang) || "pt".equalsIgnoreCase(lang)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("pt-BR"));
        } else if ("en".equalsIgnoreCase(lang)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"));
        } else {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList());
        }
    }

    public static String toggleLanguage(Context context) {
        AppPrefs prefs = new AppPrefs(context);
        String current = prefs.getLanguage();
        String next;
        if ("pt-BR".equalsIgnoreCase(current)) {
            next = "en";
        } else if ("en".equalsIgnoreCase(current)) {
            next = "pt-BR";
        } else {
            // Auto -> switch away from current system language
            String sys = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
            next = "pt".equalsIgnoreCase(sys) ? "en" : "pt-BR";
        }
        prefs.setLanguage(next);
        applyLocale(next);
        return next;
    }
}
