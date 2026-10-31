package org.telegram.nothing;

import org.telegram.messenger.LocaleController;
import java.util.Locale;

public class NothingLocale {

    public static boolean isRussian() {
        try {
            Locale l = LocaleController.getInstance().getCurrentLocale();
            if (l != null && l.getLanguage() != null) {
                String lang = l.getLanguage().toLowerCase();
                return lang.startsWith("ru") || lang.startsWith("be") || lang.startsWith("uk");
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /**
     * Translates string: returns Russian version if user has Russian/Slavic locale,
     * otherwise returns English version.
     */
    public static String tr(String en, String ru) {
        return isRussian() ? ru : en;
    }
}
