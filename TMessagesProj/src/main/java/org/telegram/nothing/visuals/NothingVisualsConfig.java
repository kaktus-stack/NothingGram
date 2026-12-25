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
    private static final String KEY_LIQUID_GLASS_QUALITY = "liquid_glass_quality";       // 1, 2, 4, 8 (downscale factor)
    private static final String KEY_LIQUID_GLASS_SATURATION = "liquid_glass_saturation"; // 0.0 .. 3.5
    private static final String KEY_LIQUID_GLASS_TINT_MODE = "liquid_glass_tint_mode";   // 0=Auto..10=Custom RGB
    private static final String KEY_LIQUID_GLASS_TINT_COLOR = "liquid_glass_tint_color";
    private static final String KEY_LIQUID_GLASS_TINT_STRENGTH = "liquid_glass_tint_strength";
    private static final String KEY_LIQUID_GLASS_RIM_STYLE = "liquid_glass_rim_style";   // 0=Glare, 1=Solid, 2=Hidden
    private static final String KEY_LIQUID_GLASS_RIM_COLOR = "liquid_glass_rim_color";   // 0=Auto, else ARGB
    private static final String KEY_LIQUID_GLASS_RIM_ALPHA = "liquid_glass_rim_alpha";   // 0.0 .. 2.0
    private static final String KEY_LIQUID_GLASS_RIM_WIDTH = "liquid_glass_rim_width";   // 0.2 .. 3.0
    private static final String KEY_LIQUID_GLASS_SHADOW = "liquid_glass_shadow";         // 0.0 .. 2.0
    private static final String KEY_LIQUID_GLASS_RADIUS = "liquid_glass_radius";         // 6 .. 32 dp
    private static volatile int liquidGlassGeneration = 0;
    private static volatile int liquidGlassBufferGeneration = 0;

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
        return getPrefs().getFloat(KEY_LIQUID_GLASS_ALPHA, 0.58f);
    }

    public static void setLiquidGlassAlpha(float alpha) {
        float clamped = Math.max(0.0f, Math.min(0.95f, alpha));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_ALPHA, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassRefraction() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_REFRACTION, 1.00f);
    }

    public static void setLiquidGlassRefraction(float mult) {
        float clamped = Math.max(0.0f, Math.min(2.5f, mult));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_REFRACTION, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassThickness() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_THICKNESS, 1.00f);
    }

    public static void setLiquidGlassThickness(float mult) {
        float clamped = Math.max(0.30f, Math.min(2.5f, mult));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_THICKNESS, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassIndex() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_INDEX, 1.50f);
    }

    public static void setLiquidGlassIndex(float ior) {
        float clamped = Math.max(1.00f, Math.min(2.40f, ior));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_INDEX, clamped).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassBlur() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_BLUR, 0.90f);
    }

    public static void setLiquidGlassBlur(float mult) {
        float clamped = Math.max(0.05f, Math.min(2.50f, mult));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_BLUR, clamped).apply();
        liquidGlassBufferGeneration++;
        notifyLiquidGlassChanged();
    }

    public static int getLiquidGlassQuality() {
        int q = getPrefs().getInt(KEY_LIQUID_GLASS_QUALITY, 2);
        if (q != 1 && q != 2 && q != 4 && q != 8) return 2;
        return q;
    }

    public static void setLiquidGlassQuality(int downscale) {
        int q = downscale <= 1 ? 1 : (downscale <= 2 ? 2 : (downscale <= 4 ? 4 : 8));
        getPrefs().edit().putInt(KEY_LIQUID_GLASS_QUALITY, q).apply();
        liquidGlassBufferGeneration++;
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassSaturation() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_SATURATION, 1.85f);
    }

    public static void setLiquidGlassSaturation(float sat) {
        float clamped = Math.max(0.0f, Math.min(3.5f, sat));
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_SATURATION, clamped).apply();
        liquidGlassBufferGeneration++;
        notifyLiquidGlassChanged();
    }

    public static int getLiquidGlassTintMode() {
        return getPrefs().getInt(KEY_LIQUID_GLASS_TINT_MODE, 0);
    }

    public static void setLiquidGlassTintMode(int mode) {
        getPrefs().edit().putInt(KEY_LIQUID_GLASS_TINT_MODE, Math.max(0, Math.min(10, mode))).apply();
        notifyLiquidGlassChanged();
    }

    public static int getLiquidGlassTintColor() {
        return getPrefs().getInt(KEY_LIQUID_GLASS_TINT_COLOR, 0xFF141418);
    }

    public static void setLiquidGlassTintColor(int color) {
        getPrefs().edit().putInt(KEY_LIQUID_GLASS_TINT_COLOR, color | 0xFF000000).putInt(KEY_LIQUID_GLASS_TINT_MODE, 10).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassTintStrength() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_TINT_STRENGTH, 1.0f);
    }

    public static void setLiquidGlassTintStrength(float strength) {
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_TINT_STRENGTH, Math.max(0.0f, Math.min(1.0f, strength))).apply();
        notifyLiquidGlassChanged();
    }

    public static int resolveGlassTintColor(int themeBaseColor, boolean isDark) {
        int mode = getLiquidGlassTintMode();
        int custom;
        switch (mode) {
            case 1: custom = 0xFF000000; break; // Pure Black
            case 2: custom = 0xFF14141A; break; // Obsidian
            case 3: custom = 0xFFF2F4F8; break; // Snow
            case 4: custom = 0xFF4A0B10; break; // Nothing Red tint
            case 5: custom = 0xFF0D1B38; break; // Midnight
            case 6: custom = 0xFF0A2E25; break; // Emerald
            case 7: custom = 0xFF38240A; break; // Amber
            case 8: custom = 0xFF2B123C; break; // Plum
            case 9: custom = 0xFF0A2C38; break; // Teal
            case 10: custom = getLiquidGlassTintColor() | 0xFF000000; break; // Custom RGB
            case 0:
            default:
                return (isDark && (themeBaseColor & 0x00FFFFFF) == 0) ? 0xFF14141A : (themeBaseColor | 0xFF000000);
        }
        float str = getLiquidGlassTintStrength();
        int base = themeBaseColor | 0xFF000000;
        if (str >= 0.99f) return custom;
        if (str <= 0.01f) return base;
        int r = Math.round(android.graphics.Color.red(base) + (android.graphics.Color.red(custom) - android.graphics.Color.red(base)) * str);
        int g = Math.round(android.graphics.Color.green(base) + (android.graphics.Color.green(custom) - android.graphics.Color.green(base)) * str);
        int b = Math.round(android.graphics.Color.blue(base) + (android.graphics.Color.blue(custom) - android.graphics.Color.blue(base)) * str);
        return android.graphics.Color.rgb(r, g, b);
    }

    public static int getLiquidGlassRimStyle() {
        return getPrefs().getInt(KEY_LIQUID_GLASS_RIM_STYLE, 0); // 0=Glare, 1=Solid, 2=Hidden
    }

    public static void setLiquidGlassRimStyle(int style) {
        getPrefs().edit().putInt(KEY_LIQUID_GLASS_RIM_STYLE, Math.max(0, Math.min(2, style))).apply();
        notifyLiquidGlassChanged();
    }

    public static int getLiquidGlassRimColor() {
        return getPrefs().getInt(KEY_LIQUID_GLASS_RIM_COLOR, 0); // 0 = auto
    }

    public static void setLiquidGlassRimColor(int color) {
        getPrefs().edit().putInt(KEY_LIQUID_GLASS_RIM_COLOR, color).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassRimAlpha() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_RIM_ALPHA, 1.0f);
    }

    public static void setLiquidGlassRimAlpha(float mult) {
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_RIM_ALPHA, Math.max(0.0f, Math.min(2.0f, mult))).apply();
        notifyLiquidGlassChanged();
    }

    public static float getLiquidGlassRimWidth() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_RIM_WIDTH, 1.0f);
    }

    public static void setLiquidGlassRimWidth(float mult) {
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_RIM_WIDTH, Math.max(0.2f, Math.min(3.0f, mult))).apply();
        notifyLiquidGlassChanged();
    }

    public static int resolveGlassRimColor(int baseColor, boolean isDark) {
        int custom = getLiquidGlassRimColor();
        int rgb = (custom == 0) ? (baseColor & 0x00FFFFFF) : (custom & 0x00FFFFFF);
        int baseA = custom == 0 ? android.graphics.Color.alpha(baseColor) : (isDark ? 92 : 165);
        int a = Math.max(0, Math.min(255, Math.round(baseA * getLiquidGlassRimAlpha())));
        return (a << 24) | rgb;
    }

    public static float getLiquidGlassShadow() {
        return getPrefs().getFloat(KEY_LIQUID_GLASS_SHADOW, 1.0f);
    }

    public static void setLiquidGlassShadow(float mult) {
        getPrefs().edit().putFloat(KEY_LIQUID_GLASS_SHADOW, Math.max(0.0f, Math.min(2.0f, mult))).apply();
        notifyLiquidGlassChanged();
    }

    public static int getLiquidGlassRadius() {
        return getPrefs().getInt(KEY_LIQUID_GLASS_RADIUS, 24);
    }

    public static void setLiquidGlassRadius(int dpVal) {
        getPrefs().edit().putInt(KEY_LIQUID_GLASS_RADIUS, Math.max(6, Math.min(32, dpVal))).apply();
        notifyLiquidGlassChanged();
    }

    public static int getLiquidGlassGeneration() {
        return liquidGlassGeneration;
    }

    public static int getLiquidGlassBufferGeneration() {
        return liquidGlassBufferGeneration;
    }

    public static void applyLiquidGlassPreset(int preset) {
        SharedPreferences.Editor ed = getPrefs().edit();
        switch (preset) {
            case 0: // Crystal Clear (Ultra sharp 1x)
                ed.putInt(KEY_LIQUID_GLASS_QUALITY, 1);
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.28f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 1.45f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 1.25f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.72f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 0.45f);
                ed.putFloat(KEY_LIQUID_GLASS_SATURATION, 1.55f);
                ed.putInt(KEY_LIQUID_GLASS_TINT_MODE, 0);
                ed.putInt(KEY_LIQUID_GLASS_RIM_STYLE, 0);
                ed.putInt(KEY_LIQUID_GLASS_RIM_COLOR, 0);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_ALPHA, 1.35f);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_WIDTH, 1.0f);
                ed.putFloat(KEY_LIQUID_GLASS_SHADOW, 0.9f);
                ed.putInt(KEY_LIQUID_GLASS_RADIUS, 26);
                break;
            case 2: // Frosted Matte
                ed.putInt(KEY_LIQUID_GLASS_QUALITY, 2);
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.72f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 0.55f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 0.85f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.35f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 1.65f);
                ed.putFloat(KEY_LIQUID_GLASS_SATURATION, 1.25f);
                ed.putInt(KEY_LIQUID_GLASS_TINT_MODE, 0);
                ed.putInt(KEY_LIQUID_GLASS_RIM_STYLE, 0);
                ed.putInt(KEY_LIQUID_GLASS_RIM_COLOR, 0);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_ALPHA, 0.85f);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_WIDTH, 0.85f);
                ed.putFloat(KEY_LIQUID_GLASS_SHADOW, 1.0f);
                ed.putInt(KEY_LIQUID_GLASS_RADIUS, 22);
                break;
            case 3: // Obsidian Smoke
                ed.putInt(KEY_LIQUID_GLASS_QUALITY, 2);
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.82f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 1.15f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 1.35f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.68f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 1.15f);
                ed.putFloat(KEY_LIQUID_GLASS_SATURATION, 1.40f);
                ed.putInt(KEY_LIQUID_GLASS_TINT_MODE, 1);
                ed.putInt(KEY_LIQUID_GLASS_RIM_STYLE, 0);
                ed.putInt(KEY_LIQUID_GLASS_RIM_COLOR, 0);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_ALPHA, 1.0f);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_WIDTH, 1.0f);
                ed.putFloat(KEY_LIQUID_GLASS_SHADOW, 1.2f);
                ed.putInt(KEY_LIQUID_GLASS_RADIUS, 24);
                break;
            case 4: // Nothing Red Glass
                ed.putInt(KEY_LIQUID_GLASS_QUALITY, 1);
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.48f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 1.35f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 1.30f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.65f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 0.90f);
                ed.putFloat(KEY_LIQUID_GLASS_SATURATION, 1.90f);
                ed.putInt(KEY_LIQUID_GLASS_TINT_MODE, 4);
                ed.putFloat(KEY_LIQUID_GLASS_TINT_STRENGTH, 0.85f);
                ed.putInt(KEY_LIQUID_GLASS_RIM_STYLE, 0);
                ed.putInt(KEY_LIQUID_GLASS_RIM_COLOR, 0xFFD71921);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_ALPHA, 1.25f);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_WIDTH, 1.15f);
                ed.putFloat(KEY_LIQUID_GLASS_SHADOW, 1.1f);
                ed.putInt(KEY_LIQUID_GLASS_RADIUS, 26);
                break;
            case 1:
            default: // Crisp Balance (2x sharp)
                ed.putInt(KEY_LIQUID_GLASS_QUALITY, 2);
                ed.putFloat(KEY_LIQUID_GLASS_ALPHA, 0.58f);
                ed.putFloat(KEY_LIQUID_GLASS_REFRACTION, 1.00f);
                ed.putFloat(KEY_LIQUID_GLASS_THICKNESS, 1.00f);
                ed.putFloat(KEY_LIQUID_GLASS_INDEX, 1.50f);
                ed.putFloat(KEY_LIQUID_GLASS_BLUR, 0.90f);
                ed.putFloat(KEY_LIQUID_GLASS_SATURATION, 1.85f);
                ed.putInt(KEY_LIQUID_GLASS_TINT_MODE, 0);
                ed.putFloat(KEY_LIQUID_GLASS_TINT_STRENGTH, 1.0f);
                ed.putInt(KEY_LIQUID_GLASS_RIM_STYLE, 0);
                ed.putInt(KEY_LIQUID_GLASS_RIM_COLOR, 0);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_ALPHA, 1.0f);
                ed.putFloat(KEY_LIQUID_GLASS_RIM_WIDTH, 1.0f);
                ed.putFloat(KEY_LIQUID_GLASS_SHADOW, 1.0f);
                ed.putInt(KEY_LIQUID_GLASS_RADIUS, 24);
                break;
        }
        ed.apply();
        liquidGlassBufferGeneration++;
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
