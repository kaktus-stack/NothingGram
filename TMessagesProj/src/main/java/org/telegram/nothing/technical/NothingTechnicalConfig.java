package org.telegram.nothing.technical;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;

/**
 * Technical configuration preferences for NothingGram.
 * Controls navigation gestures (swipe back modes) and voluntary logging.
 */
public class NothingTechnicalConfig {

    private static final String PREFS_NAME = "nothing_technical_config";
    private static final String KEY_SWIPE_BACK_MODE = "swipe_back_mode";
    private static final String KEY_VOLUNTARY_LOGGING = "voluntary_logging";

    public static final int SWIPE_BACK_DISABLED = 0;
    public static final int SWIPE_BACK_EDGE = 1;
    public static final int SWIPE_BACK_FULL = 2;

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getSwipeBackMode() {
        return getPrefs().getInt(KEY_SWIPE_BACK_MODE, SWIPE_BACK_EDGE);
    }

    public static void setSwipeBackMode(int mode) {
        getPrefs().edit().putInt(KEY_SWIPE_BACK_MODE, mode).apply();
    }

    public static boolean isSwipeBackEnabled() {
        return getSwipeBackMode() != SWIPE_BACK_DISABLED;
    }

    public static boolean isSwipeBackAllowedAt(float x) {
        int mode = getSwipeBackMode();
        if (mode == SWIPE_BACK_DISABLED) {
            return false;
        }
        if (mode == SWIPE_BACK_EDGE) {
            // Allows gesture only when finger touches near the left screen bezel (within 36 dp)
            return x <= AndroidUtilities.dp(36);
        }
        return true;
    }

    public static boolean isVoluntaryLoggingEnabled() {
        return getPrefs().getBoolean(KEY_VOLUNTARY_LOGGING, true);
    }

    public static void setVoluntaryLoggingEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_VOLUNTARY_LOGGING, enabled).apply();
        BuildVars.LOGS_ENABLED = enabled;
    }
}
