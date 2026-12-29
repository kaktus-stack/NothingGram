package org.telegram.nothing.visuals.textanim;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.nothing.hooks.NothingHookManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;

import dalvik.system.InMemoryDexClassLoader;

/**
 * Built-in native controller for Text Input Animations in NothingGram.
 * Loads Dalvik bytecode from assets in-memory and controls ART hooks
 * without needing any external plugins or Python runtime.
 */
public class NothingTextAnimationController {
    private static final String TAG = "NothingTextAnim";
    private static final String PREFS_NAME = "nothing_text_animation_prefs";

    private static volatile NothingTextAnimationController instance;
    private Class<?> coreClass;
    private boolean isLoaded = false;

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

    private NothingTextAnimationController() {}

    private SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isRuntimeHookSafe() {
        // Pine 0.3.0 ART hooks on Android 17+ (API 37+) corrupt receiver objects or SIGSEGV in View.draw.
        return android.os.Build.VERSION.SDK_INT < 37;
    }

    public synchronized void init() {
        if (!isRuntimeHookSafe() || !isEnabled()) {
            return;
        }
        start();
    }

    public synchronized void start() {
        if (!isRuntimeHookSafe()) {
            Log.w(TAG, "TextAnimationCore disabled on Android 17+ (API " + android.os.Build.VERSION.SDK_INT + ") due to Pine ART incompatibility.");
            return;
        }
        if (isLoaded && coreClass != null) {
            syncSettings();
            return;
        }
        try {
            ApplicationLoader.postInitApplication();
            Context context = ApplicationLoader.applicationContext;
            NothingHookManager.init(context);
            InputStream is = context.getAssets().open("nothing/text_animation.dex");
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = is.read(buf)) != -1) {
                baos.write(buf, 0, r);
            }
            is.close();
            byte[] dexBytes = baos.toByteArray();
            ByteBuffer buffer = ByteBuffer.wrap(dexBytes);
            ClassLoader classLoader = new InMemoryDexClassLoader(
                    new ByteBuffer[]{buffer},
                    NothingTextAnimationController.class.getClassLoader()
            );
            coreClass = classLoader.loadClass("com.textanimation.TextAnimationCore");
            Method startMethod = coreClass.getMethod("start");
            startMethod.invoke(null);
            isLoaded = true;
            Log.i(TAG, "Native TextAnimationCore initialized and hooks installed from assets.");
            syncSettings();
        } catch (Throwable t) {
            Log.e(TAG, "Failed to initialize native TextAnimationCore", t);
        }
    }

    public synchronized void unload() {
        if (!isLoaded || coreClass == null) {
            return;
        }
        try {
            Method unloadMethod = coreClass.getMethod("unload");
            unloadMethod.invoke(null);
            isLoaded = false;
            Log.i(TAG, "Native TextAnimationCore unloaded.");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to unload TextAnimationCore", t);
        }
    }

    public synchronized void syncSettings() {
        if (!isLoaded || coreClass == null) {
            return;
        }
        try {
            JSONObject json = new JSONObject();
            json.put("enabled", isEnabled());
            json.put("duration", getDuration());
            json.put("blur_enabled", isBlurEnabled());
            json.put("blur_duration", getDuration());
            json.put("blur_radius", getBlurRadius());
            json.put("blur_text_delay", 20);
            json.put("slide_enabled", isSlideEnabled());
            json.put("slide_dist", getSlideDist());
            json.put("scale_enabled", isScaleEnabled());
            json.put("scale_start", (double) getScaleStart());
            json.put("rotate_enabled", isRotateEnabled());
            json.put("rotate_angle", getRotateAngle());
            json.put("delete_anim_enabled", isDeleteAnimEnabled());
            json.put("particle_style", getParticleStyle());
            json.put("particle_count", isParticlesEnabled() ? getParticleCount() : 0);
            json.put("particle_speed", getParticleSpeed());
            json.put("particle_spread", getParticleSpread());
            json.put("particle_size", getParticleSize());
            json.put("cursor_enabled", isCursorEnabled());
            json.put("cursor_speed", getCursorSpeed());
            json.put("cursor_width", getCursorWidth());
            json.put("liquid_cursor_enabled", isLiquidCursorEnabled());

            Method updateMethod = coreClass.getMethod("updateSettings", String.class);
            updateMethod.invoke(null, json.toString());
        } catch (Throwable t) {
            Log.e(TAG, "Failed to sync TextAnimation settings", t);
        }
    }

    public boolean isEnabled() {
        return isRuntimeHookSafe() && getPrefs().getBoolean("enabled", false);
    }

    public void setEnabled(boolean enabled) {
        if (enabled && !isRuntimeHookSafe()) {
            Log.w(TAG, "Ignoring TextAnimation enable on Android 17+ (API " + android.os.Build.VERSION.SDK_INT + ").");
            getPrefs().edit().putBoolean("enabled", false).apply();
            return;
        }
        getPrefs().edit().putBoolean("enabled", enabled).apply();
        if (enabled) {
            start();
        } else {
            unload();
        }
    }

    public boolean isBlurEnabled() {
        return getPrefs().getBoolean("blur_enabled", true);
    }

    public void setBlurEnabled(boolean val) {
        getPrefs().edit().putBoolean("blur_enabled", val).apply();
        syncSettings();
    }

    public boolean isSlideEnabled() {
        return getPrefs().getBoolean("slide_enabled", true);
    }

    public void setSlideEnabled(boolean val) {
        getPrefs().edit().putBoolean("slide_enabled", val).apply();
        syncSettings();
    }

    public boolean isDeleteAnimEnabled() {
        return getPrefs().getBoolean("delete_anim_enabled", true);
    }

    public void setDeleteAnimEnabled(boolean val) {
        getPrefs().edit().putBoolean("delete_anim_enabled", val).apply();
        syncSettings();
    }

    public boolean isParticlesEnabled() {
        return getPrefs().getBoolean("particles_enabled", true);
    }

    public void setParticlesEnabled(boolean val) {
        getPrefs().edit().putBoolean("particles_enabled", val).apply();
        syncSettings();
    }

    public int getParticleStyle() {
        return getPrefs().getInt("particle_style", 0);
    }

    public void setParticleStyle(int style) {
        getPrefs().edit().putInt("particle_style", style).apply();
        syncSettings();
    }

    public boolean isCursorEnabled() {
        return getPrefs().getBoolean("cursor_enabled", true);
    }

    public void setCursorEnabled(boolean val) {
        getPrefs().edit().putBoolean("cursor_enabled", val).apply();
        syncSettings();
    }

    public boolean isLiquidCursorEnabled() {
        return getPrefs().getBoolean("liquid_cursor_enabled", false);
    }

    public void setLiquidCursorEnabled(boolean val) {
        getPrefs().edit().putBoolean("liquid_cursor_enabled", val).apply();
        syncSettings();
    }

    public boolean isScaleEnabled() {
        return getPrefs().getBoolean("scale_enabled", false);
    }

    public void setScaleEnabled(boolean val) {
        getPrefs().edit().putBoolean("scale_enabled", val).apply();
        syncSettings();
    }

    public boolean isRotateEnabled() {
        return getPrefs().getBoolean("rotate_enabled", false);
    }

    public void setRotateEnabled(boolean val) {
        getPrefs().edit().putBoolean("rotate_enabled", val).apply();
        syncSettings();
    }

    public int getDuration() {
        return getPrefs().getInt("duration", 300);
    }

    public void setDuration(int val) {
        getPrefs().edit().putInt("duration", val).apply();
        syncSettings();
    }

    public int getSlideDist() {
        return getPrefs().getInt("slide_dist", 20);
    }

    public void setSlideDist(int val) {
        getPrefs().edit().putInt("slide_dist", val).apply();
        syncSettings();
    }

    public int getBlurRadius() {
        return getPrefs().getInt("blur_radius", 10);
    }

    public void setBlurRadius(int val) {
        getPrefs().edit().putInt("blur_radius", val).apply();
        syncSettings();
    }

    public int getParticleCount() {
        return getPrefs().getInt("particle_count", 6);
    }

    public void setParticleCount(int val) {
        getPrefs().edit().putInt("particle_count", val).apply();
        syncSettings();
    }

    public float getScaleStart() {
        return getPrefs().getFloat("scale_start", 0.0f);
    }

    public void setScaleStart(float val) {
        getPrefs().edit().putFloat("scale_start", val).apply();
        syncSettings();
    }

    public int getRotateAngle() {
        return getPrefs().getInt("rotate_angle", -15);
    }

    public void setRotateAngle(int val) {
        getPrefs().edit().putInt("rotate_angle", val).apply();
        syncSettings();
    }

    public int getParticleSpeed() {
        return getPrefs().getInt("particle_speed", 50);
    }

    public void setParticleSpeed(int val) {
        getPrefs().edit().putInt("particle_speed", val).apply();
        syncSettings();
    }

    public int getParticleSpread() {
        return getPrefs().getInt("particle_spread", 50);
    }

    public void setParticleSpread(int val) {
        getPrefs().edit().putInt("particle_spread", val).apply();
        syncSettings();
    }

    public int getParticleSize() {
        return getPrefs().getInt("particle_size", 50);
    }

    public void setParticleSize(int val) {
        getPrefs().edit().putInt("particle_size", val).apply();
        syncSettings();
    }

    public int getCursorSpeed() {
        return getPrefs().getInt("cursor_speed", 25);
    }

    public void setCursorSpeed(int val) {
        getPrefs().edit().putInt("cursor_speed", val).apply();
        syncSettings();
    }

    public int getCursorWidth() {
        return getPrefs().getInt("cursor_width", 5);
    }

    public void setCursorWidth(int val) {
        getPrefs().edit().putInt("cursor_width", val).apply();
        syncSettings();
    }
}
