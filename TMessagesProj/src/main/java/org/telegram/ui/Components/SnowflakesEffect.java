/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;

/**
 * NothingGram Enhanced Particle Engine.
 * Supports 5 procedural 120 FPS particle modes ported from Custom Snow:
 * 0: Snowflakes (6-arm branched geometric stars with rotation)
 * 1: Sakura (pink rotating petals with sinusoidal wind sway)
 * 2: Matrix (falling code characters 0-9 cycling dynamically)
 * 3: Rain (angled translucent falling streaks)
 * 4: Autumn Leaves (5 seasonal tones with cubic bezier path)
 */
public class SnowflakesEffect {

    public static final int STYLE_SNOWFLAKES = 0;
    public static final int STYLE_SAKURA = 1;
    public static final int STYLE_MATRIX = 2;
    public static final int STYLE_RAIN = 3;
    public static final int STYLE_LEAVES = 4;

    private static final int[] LEAF_COLORS = {
            0xFFC62828, // Crimson Red
            0xFFEF6C00, // Deep Amber
            0xFFE65100, // Rust Orange
            0xFFFFD54F, // Autumn Yellow
            0xFF8F0000  // Dark Burgundy
    };

    private static final Path leafPath = new Path();
    static {
        leafPath.moveTo(0, -dp(8.0f));
        leafPath.cubicTo(dp(6.0f), -dp(4.0f), dp(6.0f), dp(4.0f), 0, dp(8.0f));
        leafPath.cubicTo(-dp(6.0f), dp(4.0f), -dp(6.0f), -dp(4.0f), 0, -dp(8.0f));
        leafPath.close();
    }

    private final Paint snowflakePaint;
    private final Paint sakuraPaint;
    private final Paint matrixPaint;
    private final Paint rainPaint;
    private final Paint leafPaint;

    private int colorKey = Theme.key_actionBarDefaultTitle;
    private int forcedColor;
    private final int viewType;
    private final int maxCount;
    private final int particleStyle;
    private final float speedMult;
    private final float sizeMult;
    private final float rotationSpeedMult;

    private long lastAnimationTime;

    private class Particle {
        float x;
        float y;
        float vx;
        float vy;
        float velocity;
        float alpha;
        float lifeTime;
        float currentTime;
        float scale;
        int type;
        int seed;

        public void draw(Canvas canvas) {
            float a = Utilities.clamp01(alpha);
            switch (particleStyle) {
                case STYLE_SAKURA: {
                    sakuraPaint.setColor(0xFFFFB7C5);
                    sakuraPaint.setAlpha((int) (255 * a));
                    float radius = scale * dp(5.5f);
                    float rot = (Math.abs(seed % 360) + 0.5f * y * rotationSpeedMult) % 360;
                    canvas.save();
                    canvas.translate(x, y);
                    canvas.rotate(rot);
                    canvas.drawOval(-radius, -radius * 0.45f, radius, radius * 0.45f, sakuraPaint);
                    canvas.restore();
                    break;
                }
                case STYLE_MATRIX: {
                    int matrixColor;
                    int colorChoice = org.telegram.nothing.visuals.NothingVisualsConfig.getChatMatrixColor();
                    if (colorChoice == 1) {
                        matrixColor = org.telegram.nothing.ui.NothingTheme.COLOR_NOTHING_RED;
                    } else if (colorChoice == 2) {
                        matrixColor = 0xFFFFFFFF;
                    } else {
                        matrixColor = 0xFF00FF66;
                    }
                    matrixPaint.setColor(matrixColor);
                    matrixPaint.setAlpha((int) (255 * a));
                    matrixPaint.setTextSize(dp(11.0f) * Math.max(0.6f, scale));
                    char ch = (char) ('0' + Math.abs(seed + (int) (y * speedMult / 30.0f)) % 10);
                    canvas.drawText(String.valueOf(ch), x, y, matrixPaint);
                    break;
                }
                case STYLE_RAIN: {
                    rainPaint.setColor(0x8080D4FF);
                    rainPaint.setAlpha((int) (255 * a));
                    rainPaint.setStrokeWidth(dp(1.2f) * Math.max(0.7f, scale));
                    float len = dp(14.0f) * scale * speedMult;
                    float dx = scale * dp(2.5f);
                    canvas.drawLine(x, y, x - dx, y + len, rainPaint);
                    break;
                }
                case STYLE_LEAVES: {
                    int c = LEAF_COLORS[Math.abs(seed) % LEAF_COLORS.length];
                    leafPaint.setColor(c);
                    leafPaint.setAlpha((int) (255 * a));
                    float rot = (Math.abs(seed % 360) + 0.6f * y * rotationSpeedMult) % 360;
                    canvas.save();
                    canvas.translate(x, y);
                    canvas.scale(scale * 0.85f, scale * 0.85f);
                    canvas.rotate(rot);
                    canvas.drawPath(leafPath, leafPaint);
                    canvas.restore();
                    break;
                }
                case STYLE_SNOWFLAKES:
                default: {
                    snowflakePaint.setColor(color);
                    snowflakePaint.setAlpha((int) (255 * a));
                    snowflakePaint.setStrokeWidth(dp(1.0f) * Math.max(0.6f, scale));
                    float size = scale * dp(4.5f);
                    float rot = (Math.abs(seed % 360) + 0.4f * y * rotationSpeedMult) % 360;
                    canvas.save();
                    canvas.translate(x, y);
                    canvas.rotate(rot);
                    for (int i = 0; i < 3; i++) {
                        canvas.drawLine(-size, 0, size, 0, snowflakePaint);
                        float branchOffset = size * 0.6f;
                        float branchLen = size * 0.35f;
                        canvas.drawLine(branchOffset, 0, branchOffset + branchLen * 0.5f, branchLen * 0.866f, snowflakePaint);
                        canvas.drawLine(branchOffset, 0, branchOffset + branchLen * 0.5f, -branchLen * 0.866f, snowflakePaint);
                        canvas.drawLine(-branchOffset, 0, -branchOffset - branchLen * 0.5f, branchLen * 0.866f, snowflakePaint);
                        canvas.drawLine(-branchOffset, 0, -branchOffset - branchLen * 0.5f, -branchLen * 0.866f, snowflakePaint);
                        canvas.rotate(60.0f);
                    }
                    canvas.restore();
                    break;
                }
            }
        }
    }

    private final ArrayList<Particle> particles = new ArrayList<>();
    private final ArrayList<Particle> freeParticles = new ArrayList<>();

    private int color = 0xFFFFFFFF;

    public SnowflakesEffect(int viewType) {
        this.viewType = viewType;
        this.particleStyle = org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleStyle();
        this.speedMult = org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleSpeed();
        this.sizeMult = org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleSize();
        this.rotationSpeedMult = org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleRotationSpeed();
        this.maxCount = viewType == 0 ? 100 : org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleCount();

        snowflakePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        snowflakePaint.setStrokeCap(Paint.Cap.ROUND);
        snowflakePaint.setStyle(Paint.Style.STROKE);
        snowflakePaint.setColor(0xFFFFFFFF);

        sakuraPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sakuraPaint.setStyle(Paint.Style.FILL);
        sakuraPaint.setColor(0xFFFFB7C5);

        matrixPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        matrixPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        matrixPaint.setTextAlign(Paint.Align.CENTER);

        rainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rainPaint.setStyle(Paint.Style.STROKE);
        rainPaint.setStrokeCap(Paint.Cap.ROUND);

        leafPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        leafPaint.setStyle(Paint.Style.FILL);

        updateColors();

        for (int a = 0; a < 20; a++) {
            freeParticles.add(new Particle());
        }
    }

    public int getParticleStyle() {
        return particleStyle;
    }

    public boolean shouldRecreate() {
        return this.particleStyle != org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleStyle()
                || Math.abs(this.speedMult - org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleSpeed()) > 0.05f
                || Math.abs(this.sizeMult - org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleSize()) > 0.05f
                || Math.abs(this.rotationSpeedMult - org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleRotationSpeed()) > 0.05f
                || this.maxCount != org.telegram.nothing.visuals.NothingVisualsConfig.getChatParticleCount();
    }

    public void setForcedColor(int forcedColor) {
        this.forcedColor = forcedColor;
        updateColors();
    }

    public void setColorKey(int key) {
        colorKey = key;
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
        if (snowflakePaint != null) {
            snowflakePaint.setColor(targetColor);
        }
    }

    private void updateParticles(long dt) {
        int count = particles.size();
        for (int a = 0; a < count; a++) {
            Particle particle = particles.get(a);
            if (particle.currentTime >= particle.lifeTime) {
                if (freeParticles.size() < 40) {
                    freeParticles.add(particle);
                }
                particles.remove(a);
                a--;
                count--;
                continue;
            }
            if (viewType == 0) {
                if (particle.currentTime < 200.0f) {
                    particle.alpha = AndroidUtilities.accelerateInterpolator.getInterpolation(particle.currentTime / 200.0f);
                } else {
                    particle.alpha = 1.0f - AndroidUtilities.decelerateInterpolator.getInterpolation((particle.currentTime - 200.0f) / (particle.lifeTime - 200.0f));
                }
            } else {
                if (particle.currentTime < 200.0f) {
                    particle.alpha = AndroidUtilities.accelerateInterpolator.getInterpolation(particle.currentTime / 200.0f);
                } else if (particle.lifeTime - particle.currentTime < 2000) {
                    particle.alpha = AndroidUtilities.decelerateInterpolator.getInterpolation((particle.lifeTime - particle.currentTime) / 2000);
                }
            }
            particle.x += particle.vx * particle.velocity * dt / 500.0f;
            if (particleStyle == STYLE_SAKURA || particleStyle == STYLE_LEAVES) {
                particle.x += (float) Math.sin(particle.currentTime / 250.0f) * dpf2(0.8f);
            }
            particle.y += particle.vy * particle.velocity * dt / 500.0f;
            particle.currentTime += dt;
        }
    }

    public void onDraw(View parent, Canvas canvas) {
        if (parent == null || canvas == null || !LiteMode.isEnabled(LiteMode.FLAG_CHAT_BACKGROUND)) {
            return;
        }
        updateColors(); // cheap (cached), follows theme switches: owners never call it

        final int count = particles.size();
        for (int a = 0; a < count; a++) {
            Particle particle = particles.get(a);
            particle.draw(canvas);
        }

        int createPerFrame = viewType == 0 ? 1 : 10;
        if (particles.size() < maxCount) {
            for (int i = 0; i < createPerFrame; i++) {
                if (particles.size() < maxCount && Utilities.random.nextFloat() > 0.7f) {
                    int statusBarHeight = AndroidUtilities.statusBarHeight;
                    float cx = Utilities.random.nextFloat() * parent.getMeasuredWidth();
                    float cy;
                    if (viewType == 0) {
                        cy = statusBarHeight + Utilities.random.nextFloat() * (parent.getMeasuredHeight() - dp(20) - statusBarHeight);
                    } else {
                        cy = Utilities.random.nextFloat() * (parent.getMeasuredHeight());
                    }

                    int angle = Utilities.random.nextInt(40) - 20 + 90;
                    float vx = (float) Math.cos(Math.PI / 180.0 * angle);
                    float vy = (float) Math.sin(Math.PI / 180.0 * angle);

                    Particle newParticle;
                    if (!freeParticles.isEmpty()) {
                        newParticle = freeParticles.get(0);
                        freeParticles.remove(0);
                    } else {
                        newParticle = new Particle();
                    }
                    newParticle.x = cx;
                    newParticle.y = cy;

                    newParticle.vx = vx;
                    newParticle.vy = vy;

                    newParticle.alpha = 0.0f;
                    newParticle.currentTime = 0;

                    newParticle.scale = Utilities.random.nextFloat() * 1.2f * sizeMult;
                    newParticle.type = Utilities.random.nextInt(2);
                    newParticle.seed = Utilities.random.nextInt();

                    if (viewType == 0) {
                        newParticle.lifeTime = 2000 + Utilities.random.nextInt(100);
                    } else {
                        newParticle.lifeTime = 3000 + Utilities.random.nextInt(2000);
                    }
                    newParticle.velocity = (20.0f + Utilities.random.nextFloat() * 4.0f) * speedMult;
                    particles.add(newParticle);
                }
            }
        }

        long newTime = System.currentTimeMillis();
        long dt = Math.min(17, newTime - lastAnimationTime);
        updateParticles(dt);
        lastAnimationTime = newTime;
        parent.invalidate();
    }
}
