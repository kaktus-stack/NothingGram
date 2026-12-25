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

    // Native Motion Blur configuration
    private static final String KEY_MOTION_BLUR_ENABLED = "motion_blur_enabled";
    private static final String KEY_MOTION_BLUR_INTENSITY = "motion_blur_intensity";
    private static final String KEY_MOTION_BLUR_STRETCH = "motion_blur_stretch";
    private static final String KEY_MOTION_BLUR_MODE = "motion_blur_mode"; // 0=Directional, 1=Kinetic+Stretch, 2=SoftRadial
    private static final String KEY_MOTION_BLUR_SCROLL = "motion_blur_scroll";
    private static final String KEY_MOTION_BLUR_SWIPE = "motion_blur_swipe";
    private static final String KEY_MOTION_BLUR_MENU = "motion_blur_menu";

    // Liquid Glass Tuning configuration
    private static final String KEY_LIQUID_GLASS_ALPHA = "liquid_glass_alpha";
    private static final String KEY_LIQUID_GLASS_REFRACTION = "liquid_glass_refraction";
    private static final String KEY_LIQUID_GLASS_THICKNESS = "liquid_glass_thickness";
    private static final String KEY_LIQUID_GLASS_INDEX = "liquid_glass_index";
    private static final String KEY_LIQUID_GLASS_BLUR = "liquid_glass_blur";
    private static volatile int liquidGlassGeneration = 0;

    // Edge Scroll Animation (split-slide out/in at screen top/bottom)
    private static final String KEY_EDGE_MOTION_ENABLED = "edge_motion_enabled";
    private static final String KEY_EDGE_MOTION_DIALOGS = "edge_motion_dialogs";
    private static final String KEY_EDGE_MOTION_CHATS = "edge_motion_chats";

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

    public static boolean isMotionBlurEnabled() {
        return getPrefs().getBoolean(KEY_MOTION_BLUR_ENABLED, false);
    }

    public static void setMotionBlurEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_MOTION_BLUR_ENABLED, enabled).apply();
        if (!enabled) {
            NothingMotionBlurController.clearAll();
        }
    }

    public static float getMotionBlurIntensity() {
        return getPrefs().getFloat(KEY_MOTION_BLUR_INTENSITY, 10.0f);
    }

    public static void setMotionBlurIntensity(float intensity) {
        getPrefs().edit().putFloat(KEY_MOTION_BLUR_INTENSITY, Math.max(1f, Math.min(50f, intensity))).apply();
    }

    public static float getMotionBlurStretch() {
        return getPrefs().getFloat(KEY_MOTION_BLUR_STRETCH, 1.4f);
    }

    public static void setMotionBlurStretch(float stretch) {
        getPrefs().edit().putFloat(KEY_MOTION_BLUR_STRETCH, Math.max(0f, Math.min(2.5f, stretch))).apply();
    }

    public static int getMotionBlurMode() {
        return getPrefs().getInt(KEY_MOTION_BLUR_MODE, 1); // 0=Directional, 1=Kinetic+Stretch, 2=SoftRadial
    }

    public static void setMotionBlurMode(int mode) {
        getPrefs().edit().putInt(KEY_MOTION_BLUR_MODE, Math.max(0, Math.min(2, mode))).apply();
    }

    public static boolean isMotionBlurScroll() {
        return getPrefs().getBoolean(KEY_MOTION_BLUR_SCROLL, true);
    }

    public static void setMotionBlurScroll(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_MOTION_BLUR_SCROLL, enabled).apply();
        if (!enabled) {
            NothingMotionBlurController.clearAll();
        }
    }

    public static boolean isMotionBlurSwipe() {
        return getPrefs().getBoolean(KEY_MOTION_BLUR_SWIPE, true);
    }

    public static void setMotionBlurSwipe(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_MOTION_BLUR_SWIPE, enabled).apply();
        if (!enabled) {
            NothingMotionBlurController.clearAll();
        }
    }

    public static boolean isMotionBlurMenu() {
        return getPrefs().getBoolean(KEY_MOTION_BLUR_MENU, true);
    }

    public static void setMotionBlurMenu(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_MOTION_BLUR_MENU, enabled).apply();
    }

    // --- Liquid Glass Studio Tuning ---

    public static boolean isChatBlurEnabled() {
        return org.telegram.messenger.LiteMode.isEnabledSetting(org.telegram.messenger.LiteMode.FLAG_CHAT_BLUR);
    }

    public static void setChatBlurEnabled(boolean enabled) {
        org.telegram.messenger.LiteMode.toggleFlag(org.telegram.messenger.LiteMode.FLAG_CHAT_BLUR, enabled);
        if (!enabled) {
            org.telegram.messenger.LiteMode.toggleFlag(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS, false);
        }
        notifyLiquidGlassChanged();
    }

    public static boolean isLiquidGlassEnabled() {
        return org.telegram.messenger.LiteMode.isEnabledSetting(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS);
    }

    public static void setLiquidGlassEnabled(boolean enabled) {
        if (enabled && !isChatBlurEnabled()) {
            org.telegram.messenger.LiteMode.toggleFlag(org.telegram.messenger.LiteMode.FLAG_CHAT_BLUR, true);
        }
        org.telegram.messenger.LiteMode.toggleFlag(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS, enabled);
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassAlpha() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_ALPHA, 0.72f);
    }

    public static void setLiquidGlassAlpha(float alpha) {
        float clamped = Math.max(0.25f, Math.min(0.95f, alpha));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_ALPHA, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassRefraction() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_REFRACTION, 1.00f);
    }

    public static void setLiquidGlassRefraction(float mult) {
        float clamped = Math.max(0.0f, Math.min(2.2f, mult));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_REFRACTION, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassThickness() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_THICKNESS, 1.00f);
    }

    public static void setLiquidGlassThickness(float mult) {
        float clamped = Math.max(0.35f, Math.min(2.2f, mult));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_THICKNESS, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassIndex() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_INDEX, 1.50f);
    }

    public static void setLiquidGlassIndex(float ior) {
        float clamped = Math.max(1.05f, Math.min(2.20f, ior));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_INDEX, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassBlur() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_BLUR, 1.00f);
    }

    public static void setLiquidGlassBlur(float mult) {
        float clamped = Math.max(0.30f, Math.min(2.20f, mult));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_BLUR, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static int getLiquidGlassGeneration() {
        return liquidGlassGeneration;
    }

    public static void applyLiquidGlassPreset(int preset) {
        SharedPreferences.Editor ed = getPrefs().edit();
        switch (preset) {
            case 0: // Crystal Clear
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.42f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 1.35f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 1.25f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.65f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 0.85f);
                break;
            case 2: // Frosted Matte
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.84f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 0.65f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 0.80f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.35f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 1.60f);
                break;
            case 3: // Obsidian Smoke
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.90f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 1.15f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 1.45f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.70f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 1.10f);
                break;
            case 1:
            default: // Nothing Balance
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.72f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 1.00f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 1.00f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.50f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 1.00f);
                break;
        }
        ed.apply();
        notifyLiquidGlassChanged();
    }

    public static void notifyLiquidGlassChanged() {
        liquidGlassGeneration++;
        org.telegram.utils.glass.GlassEngine.bumpSettingsGeneration();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    // --- Scroll Edge Split-Slide Motion ---

    public static boolean isEdgeMotionEnabled() {
        return getPrefs().getBoolean(KEY_EDGE_MOTION_ENABLED, false);
    }

    public static void setEdgeMotionEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_EDGE_MOTION_ENABLED, enabled).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static boolean isEdgeMotionDialogs() {
        return getPrefs().getBoolean(KEY_EDGE_MOTION_DIALOGS, true);
    }

    public static void setEdgeMotionDialogs(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_EDGE_MOTION_DIALOGS, enabled).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }

    public static boolean isEdgeMotionChats() {
        return getPrefs().getBoolean(KEY_EDGE_MOTION_CHATS, true);
    }

    public static void setEdgeMotionChats(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_EDGE_MOTION_CHATS, enabled).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
    }
}
