package org.telegram.nothing.visuals;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import tw.nekomimi.nekogram.NekoConfig;

/**
 * Configuration manager for NothingGram "Визуалы" (Visuals) settings.
 * Manages Snowflakes effect, corner radii, and sticker dimensions.
 */
public class NothingVisualsConfig {

    private static final String PREFS_NAME = "nothing_visuals_prefs";
    private static final String KEY_SNOWFLAKES = "snowflakes_enabled";
    private static final String KEY_CORNER_RADIUS = "corner_radius";
    private static final String KEY_STICKER_SIZE = "sticker_size";

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isSnowflakesEnabled() {
        return getPrefs().getBoolean(KEY_SNOWFLAKES, false);
    }

    public static void setSnowflakesEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_SNOWFLAKES, enabled).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static int getCornerRadius() {
        return getPrefs().getInt(KEY_CORNER_RADIUS, SharedConfig.bubbleRadius);
    }

    public static void setCornerRadius(int radius) {
        getPrefs().edit().putInt(KEY_CORNER_RADIUS, radius).apply();
        SharedConfig.bubbleRadius = radius;
        try {
            org.telegram.messenger.MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", radius).commit();
        } catch (Exception ignored) {
        }
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static float getStickerSize() {
        return getPrefs().getFloat(KEY_STICKER_SIZE, NekoConfig.stickerSize.Float());
    }

    public static void setStickerSize(float size) {
        getPrefs().edit().putFloat(KEY_STICKER_SIZE, size).apply();
        NekoConfig.stickerSize.setConfigFloat(size);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }
}
