package org.telegram.nothing.visuals.textanim;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.Log;

import org.telegram.messenger.ApplicationLoader;

/**
 * Pure native controller for 120 FPS Typing Animations in NothingGram.
 * Zero Pine/ART hooks, zero external DEX blobs — works safely on Android 8 through Android 17+ / ColorOS 17.
 * All hot fields are volatile primitives so EditTextBoldCursor.onDraw() reads them with zero allocation.
 */
public class NothingTextAnimationController {
    private static final String TAG = "NothingTextAnim";
    private static final String PREFS_NAME = "nothing_text_animation_prefs";
    private static final int COLOR_NOTHING_RED = 0xFFD71921;

    private static volatile NothingTextAnimationController instance;

    // Hot cached config fields read directly on UI draw path
    public volatile boolean enabled = false;
    public volatile int duration = 300;
    public volatile boolean blurEnabled = true;
    public volatile int blurRadius = 10;
    public volatile boolean slideEnabled = true;
    public volatile int slideDist = 20;
    public volatile boolean scaleEnabled = false;
    public volatile float scaleStart = 0.0f;
    public volatile boolean rotateEnabled = false;
    public volatile int rotateAngle = -15;
    public volatile boolean deleteAnimEnabled = true;
    public volatile boolean particlesEnabled = true;
    public volatile int particleStyle = 0; // 0=Dots, 1=Sparks, 2=Snow, 3=Sakura, 4=Symbols, 5=Glyphs, 6=Embers
    public volatile int particleCount = 6;
    public volatile int particleSpeed = 50;
    public volatile int particleSpread = 50;
    public volatile int particleSize = 50;
    public volatile boolean cursorEnabled = true;
    public volatile int cursorSpeed = 25;
    public volatile int cursorWidth = 5;
    public volatile boolean liquidCursorEnabled = false;

    private volatile boolean cacheLoaded = false;

    public static NothingTextAnimationController getInstance() {
        if (instance == null) {
            synchronized (NothingTextAnimationController.class) {
                if (instance == null) {
                    instance = new NothingTextAnimationController();
                }
            }
        }
        return instance;
    }

    private NothingTextAnimationController() {
        loadCacheIfPossible();
    }

    /** Native Canvas engine has zero Pine/ART runtime hooks — safe on every Android version including API 37+. */
    public static boolean isRuntimeHookSafe() {
        return true;
    }

    public static int getAccentColor() {
        return COLOR_NOTHING_RED;
    }

    private SharedPreferences getPrefs() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) return null;
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private void loadCacheIfPossible() {
        SharedPreferences p = getPrefs();
        if (p == null) return;
        enabled = p.getBoolean("enabled", false);
        duration = clamp(p.getInt("duration", 300), 100, 800);
        blurEnabled = p.getBoolean("blur_enabled", true);
        blurRadius = clamp(p.getInt("blur_radius", 10), 2, 30);
        slideEnabled = p.getBoolean("slide_enabled", true);
        slideDist = clamp(p.getInt("slide_dist", 20), 5, 50);
        scaleEnabled = p.getBoolean("scale_enabled", false);
        scaleStart = clampF(p.getFloat("scale_start", 0.0f), 0.0f, 1.5f);
        rotateEnabled = p.getBoolean("rotate_enabled", false);
        rotateAngle = clamp(p.getInt("rotate_angle", -15), -45, 45);
        deleteAnimEnabled = p.getBoolean("delete_anim_enabled", true);
        particlesEnabled = p.getBoolean("particles_enabled", true);
        particleStyle = clamp(p.getInt("particle_style", 0), 0, 6);
        particleCount = clamp(p.getInt("particle_count", 6), 1, 20);
        particleSpeed = clamp(p.getInt("particle_speed", 50), 10, 100);
        particleSpread = clamp(p.getInt("particle_spread", 50), 10, 100);
        particleSize = clamp(p.getInt("particle_size", 50), 10, 100);
        cursorEnabled = p.getBoolean("cursor_enabled", true);
        cursorSpeed = clamp(p.getInt("cursor_speed", 25), 10, 50);
        cursorWidth = clamp(p.getInt("cursor_width", 5), 1, 10);
        liquidCursorEnabled = p.getBoolean("liquid_cursor_enabled", false);
        cacheLoaded = true;
    }

    private void ensureLoaded() {
        if (!cacheLoaded) {
            loadCacheIfPossible();
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static float clampF(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public synchronized void init() {
        loadCacheIfPossible();
        if (enabled) {
            Log.i(TAG, "Native NothingTextAnimator active (no Pine hooks).");
        }
    }

    public synchronized void start() {
        loadCacheIfPossible();
        Log.i(TAG, "Native NothingTextAnimator ready.");
    }

    public synchronized void unload() {
        // Pure View-local animator stops automatically when disabled or detached.
    }

    public synchronized void syncSettings() {
        loadCacheIfPossible();
    }

    public void applyPreset(String preset) {
        SharedPreferences p = getPrefs();
        if (p == null || preset == null) return;
        SharedPreferences.Editor e = p.edit();
        e.putBoolean("enabled", true);
        if ("nothing".equals(preset)) {
            e.putInt("duration", 240);
            e.putBoolean("blur_enabled", false);
            e.putInt("blur_radius", 6);
            e.putBoolean("slide_enabled", true);
            e.putInt("slide_dist", 16);
            e.putBoolean("scale_enabled", true);
            e.putFloat("scale_start", 0.72f);
            e.putBoolean("rotate_enabled", false);
            e.putInt("rotate_angle", 0);
            e.putBoolean("delete_anim_enabled", true);
            e.putBoolean("particles_enabled", true);
            e.putInt("particle_style", 5); // Glyphs
            e.putInt("particle_count", 6);
            e.putInt("particle_speed", 60);
            e.putInt("particle_spread", 55);
            e.putInt("particle_size", 55);
            e.putBoolean("cursor_enabled", true);
            e.putInt("cursor_speed", 34);
            e.putInt("cursor_width", 3);
            e.putBoolean("liquid_cursor_enabled", true);
        } else if ("silk".equals(preset)) {
            e.putInt("duration", 340);
            e.putBoolean("blur_enabled", true);
            e.putInt("blur_radius", 12);
            e.putBoolean("slide_enabled", true);
            e.putInt("slide_dist", 12);
            e.putBoolean("scale_enabled", true);
            e.putFloat("scale_start", 0.85f);
            e.putBoolean("rotate_enabled", false);
            e.putInt("rotate_angle", 0);
            e.putBoolean("delete_anim_enabled", true);
            e.putBoolean("particles_enabled", false);
            e.putBoolean("cursor_enabled", true);
            e.putInt("cursor_speed", 28);
            e.putInt("cursor_width", 3);
            e.putBoolean("liquid_cursor_enabled", true);
        } else if ("sakura".equals(preset)) {
            e.putInt("duration", 420);
            e.putBoolean("blur_enabled", true);
            e.putInt("blur_radius", 8);
            e.putBoolean("slide_enabled", true);
            e.putInt("slide_dist", 18);
            e.putBoolean("scale_enabled", true);
            e.putFloat("scale_start", 0.7f);
            e.putBoolean("rotate_enabled", true);
            e.putInt("rotate_angle", -14);
            e.putBoolean("delete_anim_enabled", true);
            e.putBoolean("particles_enabled", true);
            e.putInt("particle_style", 3); // Sakura
            e.putInt("particle_count", 7);
            e.putInt("particle_speed", 45);
            e.putInt("particle_spread", 70);
            e.putInt("particle_size", 65);
            e.putBoolean("cursor_enabled", true);
            e.putInt("cursor_speed", 24);
            e.putInt("cursor_width", 3);
            e.putBoolean("liquid_cursor_enabled", false);
        } else if ("turbo".equals(preset)) {
            e.putInt("duration", 160);
            e.putBoolean("blur_enabled", false);
            e.putInt("blur_radius", 4);
            e.putBoolean("slide_enabled", true);
            e.putInt("slide_dist", 10);
            e.putBoolean("scale_enabled", true);
            e.putFloat("scale_start", 0.8f);
            e.putBoolean("rotate_enabled", false);
            e.putInt("rotate_angle", 0);
            e.putBoolean("delete_anim_enabled", true);
            e.putBoolean("particles_enabled", true);
            e.putInt("particle_style", 1); // Sparks
            e.putInt("particle_count", 8);
            e.putInt("particle_speed", 85);
            e.putInt("particle_spread", 65);
            e.putInt("particle_size", 50);
            e.putBoolean("cursor_enabled", true);
            e.putInt("cursor_speed", 46);
            e.putInt("cursor_width", 3);
            e.putBoolean("liquid_cursor_enabled", true);
        }
        e.apply();
        loadCacheIfPossible();
    }

    public boolean isEnabled() {
        ensureLoaded();
        return enabled;
    }

    public void setEnabled(boolean val) {
        enabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("enabled", val).apply();
    }

    public boolean isBlurEnabled() {
        ensureLoaded();
        return blurEnabled;
    }

    public void setBlurEnabled(boolean val) {
        blurEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("blur_enabled", val).apply();
    }

    public boolean isSlideEnabled() {
        ensureLoaded();
        return slideEnabled;
    }

    public void setSlideEnabled(boolean val) {
        slideEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("slide_enabled", val).apply();
    }

    public boolean isDeleteAnimEnabled() {
        ensureLoaded();
        return deleteAnimEnabled;
    }

    public void setDeleteAnimEnabled(boolean val) {
        deleteAnimEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("delete_anim_enabled", val).apply();
    }

    public boolean isParticlesEnabled() {
        ensureLoaded();
        return particlesEnabled;
    }

    public void setParticlesEnabled(boolean val) {
        particlesEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("particles_enabled", val).apply();
    }

    public int getParticleStyle() {
        ensureLoaded();
        return particleStyle;
    }

    public void setParticleStyle(int style) {
        particleStyle = clamp(style, 0, 6);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("particle_style", particleStyle).apply();
    }

    public boolean isCursorEnabled() {
        ensureLoaded();
        return cursorEnabled;
    }

    public void setCursorEnabled(boolean val) {
        cursorEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("cursor_enabled", val).apply();
    }

    public boolean isLiquidCursorEnabled() {
        ensureLoaded();
        return liquidCursorEnabled;
    }

    public void setLiquidCursorEnabled(boolean val) {
        liquidCursorEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("liquid_cursor_enabled", val).apply();
    }

    public boolean isScaleEnabled() {
        ensureLoaded();
        return scaleEnabled;
    }

    public void setScaleEnabled(boolean val) {
        scaleEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("scale_enabled", val).apply();
    }

    public boolean isRotateEnabled() {
        ensureLoaded();
        return rotateEnabled;
    }

    public void setRotateEnabled(boolean val) {
        rotateEnabled = val;
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putBoolean("rotate_enabled", val).apply();
    }

    public int getDuration() {
        ensureLoaded();
        return duration;
    }

    public void setDuration(int val) {
        duration = clamp(val, 100, 800);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("duration", duration).apply();
    }

    public int getSlideDist() {
        ensureLoaded();
        return slideDist;
    }

    public void setSlideDist(int val) {
        slideDist = clamp(val, 5, 50);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("slide_dist", slideDist).apply();
    }

    public int getBlurRadius() {
        ensureLoaded();
        return blurRadius;
    }

    public void setBlurRadius(int val) {
        blurRadius = clamp(val, 2, 30);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("blur_radius", blurRadius).apply();
    }

    public int getParticleCount() {
        ensureLoaded();
        return particleCount;
    }

    public void setParticleCount(int val) {
        particleCount = clamp(val, 1, 20);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("particle_count", particleCount).apply();
    }

    public float getScaleStart() {
        ensureLoaded();
        return scaleStart;
    }

    public void setScaleStart(float val) {
        scaleStart = clampF(val, 0.0f, 1.5f);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putFloat("scale_start", scaleStart).apply();
    }

    public int getRotateAngle() {
        ensureLoaded();
        return rotateAngle;
    }

    public void setRotateAngle(int val) {
        rotateAngle = clamp(val, -45, 45);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("rotate_angle", rotateAngle).apply();
    }

    public int getParticleSpeed() {
        ensureLoaded();
        return particleSpeed;
    }

    public void setParticleSpeed(int val) {
        particleSpeed = clamp(val, 10, 100);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("particle_speed", particleSpeed).apply();
    }

    public int getParticleSpread() {
        ensureLoaded();
        return particleSpread;
    }

    public void setParticleSpread(int val) {
        particleSpread = clamp(val, 10, 100);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("particle_spread", particleSpread).apply();
    }

    public int getParticleSize() {
        ensureLoaded();
        return particleSize;
    }

    public void setParticleSize(int val) {
        particleSize = clamp(val, 10, 100);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("particle_size", particleSize).apply();
    }

    public int getCursorSpeed() {
        ensureLoaded();
        return cursorSpeed;
    }

    public void setCursorSpeed(int val) {
        cursorSpeed = clamp(val, 10, 50);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("cursor_speed", cursorSpeed).apply();
    }

    public int getCursorWidth() {
        ensureLoaded();
        return cursorWidth;
    }

    public void setCursorWidth(int val) {
        cursorWidth = clamp(val, 1, 10);
        SharedPreferences p = getPrefs();
        if (p != null) p.edit().putInt("cursor_width", cursorWidth).apply();
    }

    public static int mixColor(int c1, int c2, float t) {
        if (t <= 0f) return c1;
        if (t >= 1f) return c2;
        int a = (int) (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t);
        int r = (int) (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t);
        int g = (int) (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t);
        int b = (int) (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t);
        return Color.argb(a, r, g, b);
    }
}
