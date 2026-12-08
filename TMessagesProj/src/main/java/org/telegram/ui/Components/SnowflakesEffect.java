/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.PhotoViewer;

/**
 * NothingGram Native C++ Particle Engine with Pre-Rendered Sprite Atlases.
 * Physics & lifecycle run in native C++ (nothing_particles.cpp) with O(1) swap-erase
 * and zero per-frame allocations. Each snowflake/petal/leaf/matrix digit is rendered
 * ONCE into an offscreen Bitmap sprite and composited as a single textured quad.
 */
public class SnowflakesEffect {

    public static final int STYLE_SNOWFLAKES = 0;
    public static final int STYLE_SAKURA = 1;
    public static final int STYLE_MATRIX = 2;
    public static final int STYLE_RAIN = 3;
    public static final int STYLE_LEAVES = 4;

    private static final int MAX_PARTICLES_CAP = 320;
    private static final int STRIDE = 6; // x, y, alpha, scale, rotDeg, variant

    private static final int[] LEAF_COLORS = {
            0xFFC62828, // Crimson Red
            0xFFEF6C00, // Deep Amber
            0xFFE65100, // Rust Orange
            0xFFFFD54F, // Autumn Yellow
            0xFF8F0000  // Dark Burgundy
    };

    // Shared pre-rendered sprite atlases across views (zero duplicate textures)
    private static volatile float cachedSpriteDensity = -1f;
    private static Bitmap snowSprite;
    private static Bitmap sakuraSprite;
    private static Bitmap[] matrixGlyphSprites;
    private static Bitmap[] leafSprites;
    private static int snowSpriteHalf;
    private static int sakuraSpriteHalf;
    private static int matrixSpriteHalf;
    private static int leafSpriteHalf;

    private static native long nativeCreate();

    private static native void nativeDestroy(long ptr);

    private static native int nativeStepAndPack(
            long ptr,
            int width,
            int height,
            int statusBarH,
            int viewType,
            int style,
            int maxCount,
            float density,
            float speedMult,
            float sizeMult,
            float rotSpeedMult,
            float dtMs,
            float[] outPacked
    );

    private long nativePtr;
    private final float[] packedBuffer = new float[MAX_PARTICLES_CAP * STRIDE];
    private final float[] rainLines = new float[MAX_PARTICLES_CAP * 4];
    private final Matrix drawMatrix = new Matrix();
    private final Paint spritePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint rainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int colorKey = Theme.key_actionBarDefaultTitle;
    private int forcedColor;
    private int color = 0xFFFFFFFF;
    private int lastFilterColor = 0;
    private long lastColorCheckMs = 0;

    private final int viewType;
    private final int maxCount;
    private final int particleStyle;
    private final float speedMult;
    private final float sizeMult;
    private final float rotationSpeedMult;

    private long lastAnimationTime;

    public SnowflakesEffect(int viewType) {
        this.viewType = viewType;
        this.particleStyle = NothingVisualsConfig.getChatParticleStyle();
        this.speedMult = NothingVisualsConfig.getChatParticleSpeed();
        this.sizeMult = NothingVisualsConfig.getChatParticleSize();
        this.rotationSpeedMult = NothingVisualsConfig.getChatParticleRotationSpeed();
        int cfgCount = NothingVisualsConfig.getChatParticleCount();
        this.maxCount = Math.min(MAX_PARTICLES_CAP, viewType == 0 ? 90 : Math.max(10, cfgCount));

        rainPaint.setStyle(Paint.Style.STROKE);
        rainPaint.setStrokeCap(Paint.Cap.ROUND);
        rainPaint.setColor(0x8080D4FF);

        try {
            nativePtr = nativeCreate();
        } catch (Throwable ignored) {
            nativePtr = 0;
        }

        ensureSpritesReady();
        updateColors();
    }

    public int getParticleStyle() {
        return particleStyle;
    }

    public boolean shouldRecreate() {
        return this.particleStyle != NothingVisualsConfig.getChatParticleStyle()
                || Math.abs(this.speedMult - NothingVisualsConfig.getChatParticleSpeed()) > 0.05f
                || Math.abs(this.sizeMult - NothingVisualsConfig.getChatParticleSize()) > 0.05f
                || Math.abs(this.rotationSpeedMult - NothingVisualsConfig.getChatParticleRotationSpeed()) > 0.05f
                || (viewType != 0 && this.maxCount != Math.min(MAX_PARTICLES_CAP, Math.max(10, NothingVisualsConfig.getChatParticleCount())));
    }

    public void setForcedColor(int forcedColor) {
        this.forcedColor = forcedColor;
        lastColorCheckMs = 0;
        updateColors();
    }

    public void setColorKey(int key) {
        colorKey = key;
        lastColorCheckMs = 0;
        updateColors();
    }

    public void updateColors() {
        int targetColor;
        if (forcedColor != 0) {
            targetColor = forcedColor;
        } else {
            targetColor = Theme.getColor(colorKey) & 0xffe6e6e6;
            if (targetColor == 0) {
                targetColor = 0xFFFFFFFF;
            }
        }
        this.color = targetColor;
    }

    public void recycle() {
        long ptr = nativePtr;
        nativePtr = 0;
        if (ptr != 0) {
            try {
                nativeDestroy(ptr);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void finalize() throws Throwable {
        recycle();
        super.finalize();
    }

    private static synchronized void ensureSpritesReady() {
        float d = AndroidUtilities.density;
        if (cachedSpriteDensity != d) {
            cachedSpriteDensity = d;
            snowSprite = null;
            sakuraSprite = null;
            matrixGlyphSprites = null;
            leafSprites = null;
        }

        if (snowSprite == null) {
            // Render a single high-detail 6-arm snowflake ONCE into one cached bitmap
            int half = Math.max(18, dp(9f));
            int dim = half * 2;
            snowSpriteHalf = half;
            Bitmap bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFFFFFFF);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Math.max(1.6f, dp(1.25f)));
            float arm = dp(6.0f);
            float branchOffset = arm * 0.6f;
            float branchLen = arm * 0.35f;
            c.translate(half, half);
            for (int i = 0; i < 3; i++) {
                c.drawLine(-arm, 0, arm, 0, p);
                c.drawLine(branchOffset, 0, branchOffset + branchLen * 0.5f, branchLen * 0.866f, p);
                c.drawLine(branchOffset, 0, branchOffset + branchLen * 0.5f, -branchLen * 0.866f, p);
                c.drawLine(-branchOffset, 0, -branchOffset - branchLen * 0.5f, branchLen * 0.866f, p);
                c.drawLine(-branchOffset, 0, -branchOffset - branchLen * 0.5f, -branchLen * 0.866f, p);
                c.rotate(60f);
            }
            snowSprite = bmp;
        }

        if (sakuraSprite == null) {
            int half = Math.max(14, dp(7.5f));
            int dim = half * 2;
            sakuraSpriteHalf = half;
            Bitmap bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFB7C5);
            float r = dp(5.8f);
            c.drawOval(half - r, half - r * 0.48f, half + r, half + r * 0.48f, p);
            sakuraSprite = bmp;
        }

        if (matrixGlyphSprites == null) {
            int half = Math.max(16, dp(8.5f));
            int dim = half * 2;
            matrixSpriteHalf = half;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFFFFFFF);
            p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(dp(12f));
            Paint.FontMetrics fm = p.getFontMetrics();
            float baselineY = half - (fm.ascent + fm.descent) * 0.5f;
            Bitmap[] arr = new Bitmap[10];
            for (int digit = 0; digit < 10; digit++) {
                Bitmap bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                c.drawText(Integer.toString(digit), half, baselineY, p);
                arr[digit] = bmp;
            }
            matrixGlyphSprites = arr;
        }

        if (leafSprites == null) {
            int half = Math.max(18, dp(10f));
            int dim = half * 2;
            leafSpriteHalf = half;
            Path leafPath = new Path();
            leafPath.moveTo(0, -dp(8.0f));
            leafPath.cubicTo(dp(6.0f), -dp(4.0f), dp(6.0f), dp(4.0f), 0, dp(8.0f));
            leafPath.cubicTo(-dp(6.0f), dp(4.0f), -dp(6.0f), -dp(4.0f), 0, -dp(8.0f));
            leafPath.close();

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL);
            Bitmap[] arr = new Bitmap[LEAF_COLORS.length];
            for (int i = 0; i < LEAF_COLORS.length; i++) {
                Bitmap bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                c.translate(half, half);
                p.setColor(LEAF_COLORS[i]);
                c.drawPath(leafPath, p);
                arr[i] = bmp;
            }
            leafSprites = arr;
        }
    }

    private void syncPaintFilter(int tintColor) {
        if (tintColor == 0) {
            if (lastFilterColor != 0) {
                spritePaint.setColorFilter(null);
                lastFilterColor = 0;
            }
            return;
        }
        if (lastFilterColor != tintColor) {
            spritePaint.setColorFilter(new PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN));
            lastFilterColor = tintColor;
        }
    }

    public void onDraw(View parent, Canvas canvas) {
        if (parent == null || canvas == null || !LiteMode.isEnabled(LiteMode.FLAG_CHAT_BACKGROUND)) {
            return;
        }
        // Auto-pause completely when PhotoViewer/video fullscreen is open or window is hidden
        if (parent.getWindowVisibility() != View.VISIBLE || !parent.isAttachedToWindow()) {
            lastAnimationTime = 0;
            return;
        }
        if (PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible()) {
            lastAnimationTime = 0;
            return;
        }
        if (nativePtr == 0) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastColorCheckMs > 300L) {
            lastColorCheckMs = now;
            updateColors();
        }

        float dtMs = lastAnimationTime == 0 ? 16.0f : Math.min(25.0f, Math.max(0.0f, (float) (now - lastAnimationTime)));
        lastAnimationTime = now;

        int w = parent.getMeasuredWidth();
        int h = parent.getMeasuredHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        int count = nativeStepAndPack(
                nativePtr, w, h, AndroidUtilities.statusBarHeight,
                viewType, particleStyle, maxCount,
                AndroidUtilities.density, speedMult, sizeMult, rotationSpeedMult,
                dtMs, packedBuffer
        );

        ensureSpritesReady();

        if (particleStyle == STYLE_RAIN) {
            rainPaint.setStrokeWidth(dp(1.2f) * Math.max(0.75f, sizeMult));
            int rainLenBase = dp(14.0f);
            float dxBase = dp(2.5f);
            int lineFloats = 0;
            for (int i = 0; i < count; i++) {
                int base = i * STRIDE;
                float alpha = packedBuffer[base + 2];
                if (alpha <= 0.03f) continue;
                float x = packedBuffer[base];
                float y = packedBuffer[base + 1];
                float scale = packedBuffer[base + 3];
                float len = rainLenBase * scale * speedMult;
                float dx = scale * dxBase;
                rainLines[lineFloats++] = x;
                rainLines[lineFloats++] = y;
                rainLines[lineFloats++] = x - dx;
                rainLines[lineFloats++] = y + len;
            }
            if (lineFloats > 0) {
                rainPaint.setAlpha(155);
                canvas.drawLines(rainLines, 0, lineFloats, rainPaint);
            }
            parent.postInvalidateOnAnimation();
            return;
        }

        if (particleStyle == STYLE_MATRIX) {
            int colorChoice = NothingVisualsConfig.getChatMatrixColor();
            int matrixColor = colorChoice == 1
                    ? org.telegram.nothing.ui.NothingTheme.COLOR_NOTHING_RED
                    : (colorChoice == 2 ? 0xFFFFFFFF : 0xFF00FF66);
            syncPaintFilter(matrixColor);
            Bitmap[] glyphs = matrixGlyphSprites;
            float half = matrixSpriteHalf;
            for (int i = 0; i < count; i++) {
                int base = i * STRIDE;
                float alpha = packedBuffer[base + 2];
                if (alpha <= 0.02f) continue;
                float x = packedBuffer[base];
                float y = packedBuffer[base + 1];
                float scale = Math.max(0.55f, packedBuffer[base + 3]);
                int variant = ((int) packedBuffer[base + 5]) % glyphs.length;
                drawMatrix.setTranslate(-half, -half);
                drawMatrix.postScale(scale, scale);
                drawMatrix.postTranslate(x, y);
                spritePaint.setAlpha((int) (255f * alpha));
                canvas.drawBitmap(glyphs[variant], drawMatrix, spritePaint);
            }
        } else if (particleStyle == STYLE_SAKURA) {
            syncPaintFilter(0);
            Bitmap sprite = sakuraSprite;
            float half = sakuraSpriteHalf;
            for (int i = 0; i < count; i++) {
                int base = i * STRIDE;
                float alpha = packedBuffer[base + 2];
                if (alpha <= 0.02f) continue;
                float x = packedBuffer[base];
                float y = packedBuffer[base + 1];
                float scale = packedBuffer[base + 3];
                float rot = packedBuffer[base + 4];
                drawMatrix.setTranslate(-half, -half);
                drawMatrix.postRotate(rot);
                drawMatrix.postScale(scale, scale);
                drawMatrix.postTranslate(x, y);
                spritePaint.setAlpha((int) (255f * alpha));
                canvas.drawBitmap(sprite, drawMatrix, spritePaint);
            }
        } else if (particleStyle == STYLE_LEAVES) {
            syncPaintFilter(0);
            Bitmap[] leaves = leafSprites;
            float half = leafSpriteHalf;
            for (int i = 0; i < count; i++) {
                int base = i * STRIDE;
                float alpha = packedBuffer[base + 2];
                if (alpha <= 0.02f) continue;
                float x = packedBuffer[base];
                float y = packedBuffer[base + 1];
                float scale = packedBuffer[base + 3] * 0.85f;
                float rot = packedBuffer[base + 4];
                int variant = ((int) packedBuffer[base + 5]) % leaves.length;
                drawMatrix.setTranslate(-half, -half);
                drawMatrix.postRotate(rot);
                drawMatrix.postScale(scale, scale);
                drawMatrix.postTranslate(x, y);
                spritePaint.setAlpha((int) (255f * alpha));
                canvas.drawBitmap(leaves[variant], drawMatrix, spritePaint);
            }
        } else {
            // Snowflakes: 1 single cached Bitmap quad per flake instead of 15 lines
            syncPaintFilter(color);
            Bitmap sprite = snowSprite;
            float half = snowSpriteHalf;
            for (int i = 0; i < count; i++) {
                int base = i * STRIDE;
                float alpha = packedBuffer[base + 2];
                if (alpha <= 0.02f) continue;
                float x = packedBuffer[base];
                float y = packedBuffer[base + 1];
                float scale = packedBuffer[base + 3] * 0.85f;
                float rot = packedBuffer[base + 4];
                drawMatrix.setTranslate(-half, -half);
                drawMatrix.postRotate(rot);
                drawMatrix.postScale(scale, scale);
                drawMatrix.postTranslate(x, y);
                spritePaint.setAlpha((int) (255f * alpha));
                canvas.drawBitmap(sprite, drawMatrix, spritePaint);
            }
        }

        parent.postInvalidateOnAnimation();
    }
}
