package org.telegram.nothing.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.view.View;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Core styling engine for NothingGram.
 * Provides authentic Nothing OS typography, monochrome palettes, and liquid frosted glass effects.
 */
public class NothingTheme {

    // --- Signature Nothing Colors ---
    public static final int COLOR_AMOLED_BLACK = 0xFF000000;
    public static final int COLOR_SURFACE_DARK = 0xFF121212;
    public static final int COLOR_CARD_BLACK = 0xFF121212;
    public static final int COLOR_SURFACE_ELEVATED = 0xFF1C1C1E;
    public static final int COLOR_GLASS_TINT = 0xCC1A1A1A;
    public static final int COLOR_PURE_WHITE = 0xFFFFFFFF;
    
    // Official Nothing Red accent (used for recording, badges, active toggles)
    public static final int COLOR_NOTHING_RED = 0xFFD71921;

    // Secondary text & subtle borders
    public static final int COLOR_TEXT_MUTED = 0xFF8E8E93;
    public static final int COLOR_BORDER_SUBTLE = 0x22FFFFFF;

    // --- Typefaces ---
    private static Typeface ndotTypeface;
    private static Typeface ntypeTypeface;
    private static Typeface onestTypeface;
    private static Typeface secondaryTypeface;
    private static String agslShaderCode;

    public static void init(Context context) {
        try {
            // Bundled Cyrillic + Latin NDot font
            ndotTypeface = Typeface.createFromAsset(context.getAssets(), "fonts/Ndot-55.otf");
        } catch (Exception ignored) {
            ndotTypeface = Typeface.MONOSPACE; // Fallback
        }

        try {
            // Bundled Cyrillic + Latin Geist geometric font for messages and secondary text
            secondaryTypeface = Typeface.createFromAsset(context.getAssets(), "fonts/Geist-Regular.ttf");
        } catch (Exception ignored) {
            secondaryTypeface = Typeface.SANS_SERIF;
        }

        try {
            onestTypeface = Typeface.createFromAsset(context.getAssets(), "fonts/Onest-Regular.ttf");
        } catch (Exception ignored) {}

        try {
            // Authentic NType 82 with Onest Cyrillic extension (Latin: 100% NType 82, Cyrillic: Onest geometric)
            ntypeTypeface = Typeface.createFromAsset(context.getAssets(), "fonts/NType82-Cyrillic.ttf");
        } catch (Exception ignored) {
            try {
                ntypeTypeface = Typeface.createFromAsset(context.getAssets(), "fonts/NType82-Regular.otf");
            } catch (Exception e) {
                ntypeTypeface = onestTypeface != null ? onestTypeface : secondaryTypeface;
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            loadAgslShader(context);
        }
    }

    private static void loadAgslShader(Context context) {
        try (InputStream is = context.getAssets().open("shaders/nothing_liquid_glass.agsl")) {
            byte[] buffer = new byte[is.available()];
            int read = is.read(buffer);
            if (read > 0) {
                agslShaderCode = new String(buffer, StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            agslShaderCode = null;
        }
    }

    public static Typeface getNdotFont() {
        return ndotTypeface != null ? ndotTypeface : Typeface.MONOSPACE;
    }

    public static Typeface getNtypeFont() {
        return ntypeTypeface != null ? ntypeTypeface : Typeface.SANS_SERIF;
    }

    public static Typeface getOnestFont() {
        return onestTypeface != null ? onestTypeface : getNtypeFont();
    }

    public static Typeface getSecondaryFont() {
        return secondaryTypeface != null ? secondaryTypeface : Typeface.SANS_SERIF;
    }

    /**
     * Applies Nothing's frosted liquid glass with ripple/grain noise to a View.
     */
    public static void applyLiquidGlassEffect(View targetView, float blurRadius) {
        if (targetView == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShaderCode != null) {
            try {
                // 1. Hardware blur
                RenderEffect blurEffect = RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP);
                
                // 2. Custom AGSL Shader with Nothing noise & monochrome tint
                RuntimeShader shader = new RuntimeShader(agslShaderCode);
                float w = targetView.getWidth() > 0 ? (float) targetView.getWidth() : 1080f;
                float h = targetView.getHeight() > 0 ? (float) targetView.getHeight() : 200f;
                shader.setFloatUniform("size", w, h);
                shader.setFloatUniform("noiseIntensity", 0.08f);
                shader.setFloatUniform("tintDim", 0.90f);
                shader.setFloatUniform("time", 0.0f);
                
                RenderEffect shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "compositedContent");
                RenderEffect combined = RenderEffect.createChainEffect(shaderEffect, blurEffect);

                targetView.setRenderEffect(combined);
                return;
            } catch (Throwable ignored) {}
        }

        // Fallback for hardware blur
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                RenderEffect blur = RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP);
                targetView.setRenderEffect(blur);
                targetView.setBackgroundColor(COLOR_GLASS_TINT);
            } catch (Throwable ignored) {}
        }
    }
}
