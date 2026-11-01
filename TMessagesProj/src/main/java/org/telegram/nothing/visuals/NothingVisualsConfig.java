package org.telegram.nothing.visuals;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import tw.nekomimi.nekogram.NekoConfig;

/**
 * Configuration manager for NothingGram "Визуалы" (Visuals) settings.
 * Manages background falling particles, corner radii, sticker dimensions,
 * and text input animation effects.
 */
public class NothingVisualsConfig {

    private static final String PREFS_NAME = "nothing_visuals_prefs";
    private static final String KEY_SNOWFLAKES = "snowflakes_enabled";
    private static final String KEY_CHAT_PARTICLE_STYLE = "chat_particle_style";
    private static final String KEY_CHAT_PARTICLE_COUNT = "chat_particle_count";
    private static final String KEY_CHAT_PARTICLE_SPEED = "chat_particle_speed";
    private static final String KEY_CHAT_PARTICLE_SIZE = "chat_particle_size";
    private static final String KEY_CHAT_PARTICLE_ROTATION_SPEED = "chat_particle_rotation_speed";
    private static final String KEY_CHAT_PARTICLE_MATRIX_COLOR = "chat_particle_matrix_color";
    private static final String KEY_CORNER_RADIUS = "corner_radius";
    private static final String KEY_STICKER_SIZE = "sticker_size";
    private static final String KEY_FONT_CHOICE = "font_choice";

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getFontChoice() {
        return getPrefs().getInt(KEY_FONT_CHOICE, 0); // 0=NType 82 + Cyrillic, 1=Onest, 2=Geist, 3=System
    }

    public static void setFontChoice(int choice) {
        getPrefs().edit().putInt(KEY_FONT_CHOICE, choice).apply();
        AndroidUtilities.clearTypefaceCache();
        try {
            if (ApplicationLoader.applicationContext != null) {
                org.telegram.ui.ActionBar.Theme.reloadAllResources(ApplicationLoader.applicationContext);
            }
        } catch (Exception ignored) {}
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static boolean isSnowflakesEnabled() {
        return getPrefs().getBoolean(KEY_SNOWFLAKES, false);
    }

    public static void setSnowflakesEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_SNOWFLAKES, enabled).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static int getChatParticleStyle() {
        return getPrefs().getInt(KEY_CHAT_PARTICLE_STYLE, 2); // 0=Dots, 1=Sparks, 2=Snow, 3=Sakura, 4=Stars
    }

    public static void setChatParticleStyle(int style) {
        getPrefs().edit().putInt(KEY_CHAT_PARTICLE_STYLE, style).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static int getChatParticleCount() {
        return getPrefs().getInt(KEY_CHAT_PARTICLE_COUNT, 120);
    }

    public static void setChatParticleCount(int count) {
        getPrefs().edit().putInt(KEY_CHAT_PARTICLE_COUNT, count).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static float getChatParticleSpeed() {
        return getPrefs().getFloat(KEY_CHAT_PARTICLE_SPEED, 1.0f);
    }

    public static void setChatParticleSpeed(float speed) {
        getPrefs().edit().putFloat(KEY_CHAT_PARTICLE_SPEED, speed).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static float getChatParticleSize() {
        return getPrefs().getFloat(KEY_CHAT_PARTICLE_SIZE, 1.0f);
    }

    public static void setChatParticleSize(float size) {
        getPrefs().edit().putFloat(KEY_CHAT_PARTICLE_SIZE, size).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static float getChatParticleRotationSpeed() {
        return getPrefs().getFloat(KEY_CHAT_PARTICLE_ROTATION_SPEED, 1.0f);
    }

    public static void setChatParticleRotationSpeed(float speed) {
        getPrefs().edit().putFloat(KEY_CHAT_PARTICLE_ROTATION_SPEED, speed).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static int getChatMatrixColor() {
        return getPrefs().getInt(KEY_CHAT_PARTICLE_MATRIX_COLOR, 0); // 0=Green #00FF66, 1=Red #D71921, 2=White #FFFFFF
    }

    public static void setChatMatrixColor(int color) {
        getPrefs().edit().putInt(KEY_CHAT_PARTICLE_MATRIX_COLOR, color).apply();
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
