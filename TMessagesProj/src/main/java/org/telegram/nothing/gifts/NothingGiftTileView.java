package org.telegram.nothing.gifts;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;

/**
 * Animated collectible gift tile view.
 * Renders:
 *  - Base background gradient OR rare dashed transparent card
 *  - Multi-layered drifting smoke glow aura (nothing_red / black / silver / gold)
 *  - Animated background patterns (lightning, stars, dots, diamonds, hearts, snow, none)
 *  - Mega-rare "echo" mode: mini duplicate copies of the gift orbiting around the centerpiece
 *  - 6-digit issue serial pill (#000000) and equipped indicator dot
 *
 * Designed for zero object allocations inside onDraw().
 */
public class NothingGiftTileView extends View {

    private NothingGift gift;
    private boolean showIssuePill = true;
    private boolean showEquippedDot = true;
    private float cornerRadiusDp = 18f;
    private boolean animate = true;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smokePaint2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint patternPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF cardRect = new RectF();
    private final RectF drawRect = new RectF();
    private final RectF pillRect = new RectF();
    private final Path clipPath = new Path();
    private final Path symbolPath = new Path();

    private int lastW, lastH;
    private String lastBgKey = "";
    private String lastGlowKey = "";
    private int glowColor = 0xFFD71921;
    private int glowRimColor = 0xFFFF4B55;
    private int patternColor = 0xFFFFFFFF;
    private final DashPathEffect rareDash = new DashPathEffect(new float[]{10f, 8f}, 0f);

    public NothingGiftTileView(Context context) {
        super(context);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(AndroidUtilities.dpf2(1.2f));
        patternPaint.setStyle(Paint.Style.FILL);
        pillPaint.setColor(0xB8000000);
        pillTextPaint.setColor(0xFFFFFFFF);
        pillTextPaint.setTypeface(Typeface.MONOSPACE);
        pillTextPaint.setTextAlign(Paint.Align.CENTER);
        dotPaint.setColor(0xFFD71921);
        checkerPaint.setColor(0x14FFFFFF);
    }

    public void setGift(NothingGift gift) {
        this.gift = gift;
        this.lastBgKey = "";
        this.lastGlowKey = "";
        invalidate();
    }

    public NothingGift getGift() {
        return gift;
    }

    public void setShowIssuePill(boolean show) {
        this.showIssuePill = show;
        invalidate();
    }

    public void setShowEquippedDot(boolean show) {
        this.showEquippedDot = show;
        invalidate();
    }

    public void setCornerRadiusDp(float dp) {
        this.cornerRadiusDp = dp;
        lastW = 0;
        invalidate();
    }

    public void setAnimate(boolean animate) {
        this.animate = animate;
        if (animate) invalidate();
    }

    private void rebuildShadersIfNeeded(int w, int h) {
        if (gift == null || w <= 0 || h <= 0) return;
        float rad = AndroidUtilities.dpf2(cornerRadiusDp);
        if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            float inset = AndroidUtilities.dpf2(1f);
            cardRect.set(inset, inset, w - inset, h - inset);
            clipPath.reset();
            clipPath.addRoundRect(cardRect, rad, rad, Path.Direction.CW);
            lastBgKey = "";
            lastGlowKey = "";
        }
        if (!gift.bg.equals(lastBgKey)) {
            lastBgKey = gift.bg;
            if (!gift.isTransparentBg()) {
                int[] cols = gift.getBgGradientColors();
                bgPaint.setShader(new LinearGradient(0, 0, w, h, cols[0], cols[1], Shader.TileMode.CLAMP));
            } else {
                bgPaint.setShader(null);
                bgPaint.setColor(Color.TRANSPARENT);
            }
            patternColor = gift.isLightBg() ? 0xFF1A1D24 : 0xFFFFFFFF;
        }
        if (!gift.glow.equals(lastGlowKey)) {
            lastGlowKey = gift.glow;
            glowColor = gift.getGlowColor();
            glowRimColor = gift.getGlowRimColor();
            float baseR = Math.min(w, h) * 0.48f;
            if (NothingGift.GLOW_BLACK.equals(gift.glow)) {
                smokePaint.setShader(new RadialGradient(
                        0, 0, baseR,
                        new int[]{0xE6050507, 0x99121318, 0x44424552, 0x00000000},
                        new float[]{0f, 0.45f, 0.78f, 1f},
                        Shader.TileMode.CLAMP
                ));
                smokePaint2.setShader(new RadialGradient(
                        0, 0, baseR * 0.85f,
                        new int[]{0xAA262830, 0x555E6270, 0x00000000},
                        new float[]{0f, 0.6f, 1f},
                        Shader.TileMode.CLAMP
                ));
            } else {
                int cMid = (glowColor & 0x00FFFFFF) | 0x99000000;
                int cOuter = (glowColor & 0x00FFFFFF) | 0x26000000;
                int cZero = glowColor & 0x00FFFFFF;
                smokePaint.setShader(new RadialGradient(
                        0, 0, baseR,
                        new int[]{cMid, cOuter, cZero},
                        new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP
                ));
                int rMid = (glowRimColor & 0x00FFFFFF) | 0x66000000;
                int rZero = glowRimColor & 0x00FFFFFF;
                smokePaint2.setShader(new RadialGradient(
                        0, 0, baseR * 0.75f,
                        new int[]{rMid, rZero},
                        new float[]{0f, 1f},
                        Shader.TileMode.CLAMP
                ));
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (gift == null) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        rebuildShadersIfNeeded(w, h);
        float t = animate ? (SystemClock.uptimeMillis() % 600000L) / 1000f : 1.2f;
        float cx = w * 0.5f;
        float cy = h * 0.48f;
        float minDim = Math.min(w, h);
        float rad = AndroidUtilities.dpf2(cornerRadiusDp);

        canvas.save();
        canvas.clipPath(clipPath);

        // 1. Background (or rare transparent subtle checkerboard)
        if (gift.isTransparentBg()) {
            float cell = Math.max(8f, minDim * 0.08f);
            checkerPaint.setColor(0x12FFFFFF);
            int cols = (int) Math.ceil(w / cell);
            int rows = (int) Math.ceil(h / cell);
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    if (((r + c) & 1) == 0) {
                        canvas.drawRect(c * cell, r * cell, (c + 1) * cell, (r + 1) * cell, checkerPaint);
                    }
                }
            }
        } else {
            canvas.drawRoundRect(cardRect, rad, rad, bgPaint);
        }

        // 2. Layered drifting smoke glow aura behind gift
        float driftX1 = (float) Math.sin(t * 1.15f) * minDim * 0.08f;
        float driftY1 = (float) Math.cos(t * 0.9f) * minDim * 0.06f;
        float pulse1 = 1.0f + (float) Math.sin(t * 1.8f) * 0.12f;
        canvas.save();
        canvas.translate(cx + driftX1, cy + driftY1);
        canvas.scale(pulse1, pulse1 * 0.92f);
        float sr = minDim * 0.52f;
        canvas.drawCircle(0, 0, sr, smokePaint);
        canvas.restore();

        float driftX2 = (float) Math.cos(t * 1.45f) * minDim * 0.10f;
        float driftY2 = (float) Math.sin(t * 1.1f) * minDim * 0.08f;
        float pulse2 = 0.94f + (float) Math.cos(t * 2.1f) * 0.14f;
        canvas.save();
        canvas.translate(cx + driftX2, cy + driftY2);
        canvas.scale(pulse2, pulse2);
        canvas.drawCircle(0, 0, sr * 0.8f, smokePaint2);
        canvas.restore();

        Bitmap bmp = NothingGiftArt.getBitmap(gift.giftType);

        // 3. Moving background pattern (or mega-rare echo back arc)
        if (gift.isEchoPattern() && bmp != null) {
            drawEchoDuplicates(canvas, bmp, cx, cy, minDim, t, false);
        } else if (!gift.isNoPattern()) {
            drawMovingPattern(canvas, gift.pattern, cx, cy, minDim, t);
        }

        // 4. Centerpiece gift artwork with gentle breathing float
        if (bmp != null) {
            float floatY = (float) Math.sin(t * 2.0f) * minDim * 0.025f;
            float baseScale = 0.62f;
            float aspect = bmp.getWidth() / (float) Math.max(1, bmp.getHeight());
            float gw, gh;
            if (aspect >= 1f) {
                gw = minDim * baseScale * 1.08f;
                gh = gw / aspect;
            } else {
                gh = minDim * baseScale * 1.08f;
                gw = gh * aspect;
            }
            bmpPaint.setAlpha(255);
            drawRect.set(cx - gw / 2f, cy + floatY - gh / 2f, cx + gw / 2f, cy + floatY + gh / 2f);
            canvas.drawBitmap(bmp, null, drawRect, bmpPaint);
        }

        // 5. Mega-rare echo front arc (orbits in front of centerpiece!)
        if (gift.isEchoPattern() && bmp != null) {
            drawEchoDuplicates(canvas, bmp, cx, cy, minDim, t, true);
        }

        canvas.restore();

        // 6. Card border (dashed rim for rare transparent background)
        if (gift.isTransparentBg()) {
            borderPaint.setPathEffect(rareDash);
            borderPaint.setColor((glowRimColor & 0x00FFFFFF) | 0x99000000);
        } else {
            borderPaint.setPathEffect(null);
            borderPaint.setColor((glowRimColor & 0x00FFFFFF) | 0x44000000);
        }
        canvas.drawRoundRect(cardRect, rad, rad, borderPaint);
        borderPaint.setPathEffect(null);

        // 7. 6-digit issue pill (#000000)
        if (showIssuePill && minDim >= AndroidUtilities.dp(72)) {
            String issue = gift.formattedIssue();
            float textSize = Math.max(AndroidUtilities.dpf2(8.5f), Math.min(AndroidUtilities.dpf2(13f), minDim * 0.095f));
            pillTextPaint.setTextSize(textSize);
            float tw = pillTextPaint.measureText(issue);
            float padX = textSize * 0.65f;
            float pillH = textSize * 1.65f;
            float margin = minDim * 0.07f;
            pillRect.set(margin, h - margin - pillH, margin + tw + padX * 2f, h - margin);
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint);
            float baseline = pillRect.centerY() - (pillTextPaint.descent() + pillTextPaint.ascent()) * 0.5f;
            canvas.drawText(issue, pillRect.centerX(), baseline, pillTextPaint);
        }

        // 8. Equipped red indicator dot
        if (showEquippedDot && gift.equipped && minDim >= AndroidUtilities.dp(56)) {
            float r = Math.max(AndroidUtilities.dpf2(3.5f), minDim * 0.042f);
            float m = minDim * 0.11f;
            dotPaint.setColor(0xFF000000);
            canvas.drawCircle(w - m, m, r + AndroidUtilities.dpf2(1.5f), dotPaint);
            dotPaint.setColor(0xFFD71921);
            canvas.drawCircle(w - m, m, r, dotPaint);
        }

        if (animate && isAttachedToWindow() && getVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }

    private void drawEchoDuplicates(Canvas canvas, Bitmap bmp, float cx, float cy, float minDim, float t, boolean frontPass) {
        int count = 4;
        float rx = minDim * 0.36f;
        float ry = minDim * 0.18f;
        float miniBase = minDim * 0.19f;
        float aspect = bmp.getWidth() / (float) Math.max(1, bmp.getHeight());
        for (int i = 0; i < count; i++) {
            float angle = t * 1.35f + i * (float) (Math.PI * 2.0 / count);
            float sinA = (float) Math.sin(angle);
            boolean isFront = sinA >= 0f;
            if (isFront != frontPass) continue;
            float px = cx + (float) Math.cos(angle) * rx;
            float py = cy + sinA * ry;
            float depth = 0.62f + (sinA + 1f) * 0.25f;
            float mw, mh;
            if (aspect >= 1f) {
                mw = miniBase * depth * 1.1f;
                mh = mw / aspect;
            } else {
                mh = miniBase * depth * 1.1f;
                mw = mh * aspect;
            }
            bmpPaint.setAlpha(isFront ? 235 : 130);
            drawRect.set(px - mw / 2f, py - mh / 2f, px + mw / 2f, py + mh / 2f);
            canvas.drawBitmap(bmp, null, drawRect, bmpPaint);
        }
        bmpPaint.setAlpha(255);
    }

    private void drawMovingPattern(Canvas canvas, String pattern, float cx, float cy, float minDim, float t) {
        int count = 7;
        float orbitBase = minDim * 0.34f;
        float symSize = Math.max(6f, minDim * 0.068f);

        for (int i = 0; i < count; i++) {
            float phase = i * 0.8976f;
            float ang = t * (0.45f + (i % 3) * 0.14f) + phase;
            float rad = orbitBase * (0.82f + (i % 2) * 0.26f) + (float) Math.sin(t * 1.7f + phase) * minDim * 0.04f;
            float px = cx + (float) Math.cos(ang) * rad;
            float py = cy + (float) Math.sin(ang) * rad;
            float twinkle = 0.35f + 0.45f * (0.5f + 0.5f * (float) Math.sin(t * 3.1f + phase * 2f));
            int alpha = (int) (twinkle * 210);
            int baseCol = (i % 3 == 0 && !NothingGift.GLOW_BLACK.equals(gift.glow)) ? glowRimColor : patternColor;
            patternPaint.setColor((baseCol & 0x00FFFFFF) | (alpha << 24));

            canvas.save();
            canvas.translate(px, py);
            if (NothingGift.PATTERN_LIGHTNING.equals(pattern)) {
                canvas.rotate(-12f + (float) Math.sin(t * 2f + phase) * 14f);
                symbolPath.reset();
                float s = symSize * 0.72f;
                symbolPath.moveTo(s * 0.2f, -s);
                symbolPath.lineTo(-s * 0.48f, s * 0.08f);
                symbolPath.lineTo(s * 0.05f, s * 0.08f);
                symbolPath.lineTo(-s * 0.22f, s);
                symbolPath.lineTo(s * 0.5f, -s * 0.12f);
                symbolPath.lineTo(-s * 0.04f, -s * 0.12f);
                symbolPath.close();
                canvas.drawPath(symbolPath, patternPaint);
            } else if (NothingGift.PATTERN_STARS.equals(pattern)) {
                canvas.rotate(t * 30f + i * 25f);
                symbolPath.reset();
                float s = symSize * 0.68f;
                float k = s * 0.26f;
                symbolPath.moveTo(0, -s);
                symbolPath.lineTo(k, -k);
                symbolPath.lineTo(s, 0);
                symbolPath.lineTo(k, k);
                symbolPath.lineTo(0, s);
                symbolPath.lineTo(-k, k);
                symbolPath.lineTo(-s, 0);
                symbolPath.lineTo(-k, -k);
                symbolPath.close();
                canvas.drawPath(symbolPath, patternPaint);
            } else if (NothingGift.PATTERN_DIAMONDS.equals(pattern)) {
                canvas.rotate(45f + t * 22f + i * 18f);
                float s = symSize * 0.42f;
                canvas.drawRoundRect(-s, -s, s, s, s * 0.22f, s * 0.22f, patternPaint);
            } else if (NothingGift.PATTERN_HEARTS.equals(pattern)) {
                float s = symSize * 0.58f;
                symbolPath.reset();
                symbolPath.moveTo(0, s * 0.7f);
                symbolPath.cubicTo(-s * 1.15f, s * 0.05f, -s * 0.9f, -s * 0.95f, 0, -s * 0.22f);
                symbolPath.cubicTo(s * 0.9f, -s * 0.95f, s * 1.15f, s * 0.05f, 0, s * 0.7f);
                canvas.drawPath(symbolPath, patternPaint);
            } else if (NothingGift.PATTERN_SNOW.equals(pattern)) {
                float s = symSize * 0.56f;
                patternPaint.setStyle(Paint.Style.STROKE);
                patternPaint.setStrokeWidth(Math.max(1.5f, s * 0.22f));
                patternPaint.setStrokeCap(Paint.Cap.ROUND);
                for (int k = 0; k < 3; k++) {
                    canvas.save();
                    canvas.rotate(k * 60f + t * 24f + i * 12f);
                    canvas.drawLine(0, -s, 0, s, patternPaint);
                    canvas.restore();
                }
                patternPaint.setStyle(Paint.Style.FILL);
            } else {
                // dot-matrix default
                canvas.drawCircle(0, 0, symSize * 0.28f, patternPaint);
            }
            canvas.restore();
        }
    }
}
