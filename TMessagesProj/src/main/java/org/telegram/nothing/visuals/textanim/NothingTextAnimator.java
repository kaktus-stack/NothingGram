package org.telegram.nothing.visuals.textanim;

import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.Editable;
import android.text.Layout;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.widget.EditText;

import org.telegram.messenger.AndroidUtilities;

import java.util.Random;

/**
 * High-performance 120 FPS pure-Canvas typing animation engine embedded directly in EditTextBoldCursor.
 * Zero Pine / ART hooks, zero Editable span mutations, fixed pre-allocated object pools (zero GC churn).
 *
 * Features:
 *  - Incoming character clip-out & pop-in (fade + cached BlurMaskFilter + slide + scale + rotate)
 *  - Outgoing delete ghost glyphs + Nothing Red backspace pulse ring
 *  - 7 particle styles: Dots, Sparks, Snowflakes, Sakura, Symbols (actual char!), Glyphs (+/o Nothing OS), Embers
 *  - Spring-damped Smooth Cursor & velocity-stretched Elastic Liquid Cursor
 */
public final class NothingTextAnimator {

    private static final int MAX_CHARS = 48;
    private static final int MAX_GHOSTS = 24;
    private static final int MAX_PULSES = 8;
    private static final int MAX_PARTICLES = 160;
    private static final int BLUR_BUCKETS = 12;

    private static final BlurMaskFilter[] BLUR_CACHE = new BlurMaskFilter[BLUR_BUCKETS + 1];
    private static final Random RNG = new Random();

    private final CharAnim[] charPool = new CharAnim[MAX_CHARS];
    private final DeleteGhost[] ghostPool = new DeleteGhost[MAX_GHOSTS];
    private final DeletePulse[] pulsePool = new DeletePulse[MAX_PULSES];
    private final Particle[] particlePool = new Particle[MAX_PARTICLES];
    private int charCursor = 0;
    private int ghostCursor = 0;
    private int pulseCursor = 0;
    private int particleCursor = 0;

    private final TextPaint glyphPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint effectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();
    private final Path tmpPath = new Path();
    private final char[] pendingDelChars = new char[12];
    private int pendingDelLen = 0;
    private int pendingDelStart = 0;
    private float pendingDelX = 0f;
    private float pendingDelY = 0f;
    private float pendingDelBaseline = 0f;
    private float pendingDelLineH = 0f;
    private int pendingDelColor = 0xFFFFFFFF;
    private float pendingDelTextSize = 0f;
    private boolean hasPendingDelete = false;
    private int delSeed = 0;

    // Smooth / Elastic Liquid Cursor state
    private boolean cursorInitialized = false;
    private float smoothCurX = 0f;
    private float smoothCurY = 0f;
    private float smoothCurH = 0f;
    private float tailCurX = 0f;
    private float tailCurY = 0f;
    private long lastCursorTimeMs = 0L;
    private long lastFrameTimeMs = 0L;

    // Pre-recorded spawn requests resolved safely on draw once Layout updates
    private final int[] pendingSpawnIdx = new int[16];
    private final int[] pendingSpawnLen = new int[16];
    private int pendingSpawnCount = 0;

    private boolean hasActiveAnims = false;
    private boolean hasClampedChars = false;

    private final TextWatcher watcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            if (!NothingTextAnimationController.getInstance().isEnabled()) return;
            if (count <= 0 || count > 12 || s == null || host == null) {
                hasPendingDelete = false;
                return;
            }
            if (start < 0 || start + count > s.length()) {
                hasPendingDelete = false;
                return;
            }
            Layout layout = host.getLayout();
            if (layout == null || layout.getLineCount() == 0) {
                hasPendingDelete = false;
                return;
            }
            int safeStart = Math.min(start, layout.getText().length());
            int line = layout.getLineForOffset(safeStart);
            if (line < 0 || line >= layout.getLineCount()) {
                hasPendingDelete = false;
                return;
            }
            pendingDelLen = Math.min(count, pendingDelChars.length);
            for (int i = 0; i < pendingDelLen; i++) {
                pendingDelChars[i] = s.charAt(start + i);
            }
            pendingDelStart = start;
            pendingDelX = layout.getPrimaryHorizontal(safeStart);
            pendingDelY = layout.getLineTop(line);
            pendingDelBaseline = layout.getLineBaseline(line);
            pendingDelLineH = Math.max(AndroidUtilities.dp(12), layout.getLineBottom(line) - layout.getLineTop(line));
            pendingDelColor = host.getCurrentTextColor();
            pendingDelTextSize = host.getTextSize();
            hasPendingDelete = true;
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            NothingTextAnimationController ctrl = NothingTextAnimationController.getInstance();
            if (!ctrl.isEnabled() || host == null || s == null) {
                hasPendingDelete = false;
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (hasPendingDelete && before > 0) {
                hasPendingDelete = false;
                handleDelete(ctrl, now);
            } else {
                hasPendingDelete = false;
            }

            // Ignore massive paste / initial populate to keep chats instantaneous
            if (count > 0 && count <= 16 && !(before == 0 && start == 0 && count == s.length() && count > 2)) {
                int i = start;
                int end = Math.min(start + count, s.length());
                while (i < end) {
                    int charLen = 1;
                    char c = s.charAt(i);
                    if (Character.isHighSurrogate(c) && i + 1 < end && Character.isLowSurrogate(s.charAt(i + 1))) {
                        charLen = 2;
                    }
                    CharAnim ca = charPool[charCursor];
                    charCursor = (charCursor + 1) % MAX_CHARS;
                    ca.active = true;
                    ca.start = i;
                    ca.len = charLen;
                    ca.birthMs = now;
                    ca.durationMs = Math.max(80, ctrl.duration);
                    ca.seed = (++delSeed);
                    ca.spawnedParticles = false;
                    ca.c0 = c;
                    ca.c1 = charLen == 2 ? s.charAt(i + 1) : 0;

                    if (pendingSpawnCount < pendingSpawnIdx.length) {
                        pendingSpawnIdx[pendingSpawnCount] = i;
                        pendingSpawnLen[pendingSpawnCount] = charLen;
                        pendingSpawnCount++;
                    }
                    i += charLen;
                }
                hasActiveAnims = true;
                host.postInvalidateOnAnimation();
            }
        }

        @Override
        public void afterTextChanged(Editable s) {
        }
    };

    private EditText host;

    public NothingTextAnimator(EditText host) {
        this.host = host;
        for (int i = 0; i < MAX_CHARS; i++) charPool[i] = new CharAnim();
        for (int i = 0; i < MAX_GHOSTS; i++) ghostPool[i] = new DeleteGhost();
        for (int i = 0; i < MAX_PULSES; i++) pulsePool[i] = new DeletePulse();
        for (int i = 0; i < MAX_PARTICLES; i++) particlePool[i] = new Particle();
        cursorPaint.setStyle(Paint.Style.FILL);
    }

    public TextWatcher getWatcher() {
        return watcher;
    }

    public void onDetached() {
        for (int i = 0; i < MAX_CHARS; i++) charPool[i].active = false;
        for (int i = 0; i < MAX_GHOSTS; i++) ghostPool[i].active = false;
        for (int i = 0; i < MAX_PULSES; i++) pulsePool[i].active = false;
        for (int i = 0; i < MAX_PARTICLES; i++) particlePool[i].active = false;
        pendingSpawnCount = 0;
        hasPendingDelete = false;
        hasActiveAnims = false;
        cursorInitialized = false;
        lastCursorTimeMs = 0L;
        lastFrameTimeMs = 0L;
    }

    private void handleDelete(NothingTextAnimationController ctrl, long now) {
        float px = pendingDelX;
        float py = pendingDelY + pendingDelLineH * 0.5f;
        if (ctrl.deleteAnimEnabled) {
            DeletePulse p = pulsePool[pulseCursor];
            pulseCursor = (pulseCursor + 1) % MAX_PULSES;
            p.active = true;
            p.x = px;
            p.y = py;
            p.birthMs = now;
            p.durationMs = 280;
            p.maxR = Math.max(AndroidUtilities.dp(14), pendingDelLineH * 0.85f);

            int ghosts = Math.min(pendingDelLen, 4);
            for (int i = 0; i < ghosts; i++) {
                char c = pendingDelChars[i];
                if (c == '\n' || c == '\r' || c == ' ') continue;
                DeleteGhost g = ghostPool[ghostCursor];
                ghostCursor = (ghostCursor + 1) % MAX_GHOSTS;
                g.active = true;
                g.c = c;
                g.x = pendingDelX + i * pendingDelTextSize * 0.45f;
                g.baseline = pendingDelBaseline;
                g.lineH = pendingDelLineH;
                g.textSize = pendingDelTextSize;
                g.color = pendingDelColor;
                g.birthMs = now;
                g.durationMs = Math.max(160, Math.min(340, ctrl.duration));
                g.driftX = (RNG.nextFloat() - 0.5f) * AndroidUtilities.dp(12);
                g.rot = (RNG.nextFloat() - 0.5f) * 32f;
            }
            hasActiveAnims = true;
        }
        if (ctrl.particlesEnabled && ctrl.particleCount > 0) {
            char sample = pendingDelChars[0];
            spawnParticles(ctrl, px, py, sample, true, pendingDelColor, now);
            hasActiveAnims = true;
        }
        if (host != null) host.postInvalidateOnAnimation();
    }

    private void spawnParticles(NothingTextAnimationController ctrl, float x, float y, char glyph, boolean isDelete, int textColor, long now) {
        int style = ctrl.particleStyle;
        int count = Math.max(1, Math.min(isDelete ? 10 : 20, ctrl.particleCount));
        if (pendingSpawnCount > 3 && count > 4) {
            count = Math.max(3, count / 2); // gentle throttling on ultra-fast typing bursts
        }
        float speedNorm = ctrl.particleSpeed / 100f;
        float spreadNorm = ctrl.particleSpread / 100f;
        float sizeNorm = ctrl.particleSize / 100f;
        float baseVel = AndroidUtilities.dp(55 + 150 * speedNorm);
        float baseSz = AndroidUtilities.dp(1.8f + 4.2f * sizeNorm);
        int accent = NothingTextAnimationController.getAccentColor();

        for (int i = 0; i < count; i++) {
            Particle p = particlePool[particleCursor];
            particleCursor = (particleCursor + 1) % MAX_PARTICLES;
            p.active = true;
            p.style = style;
            p.glyph = (glyph == '\n' || glyph == '\r' || glyph == ' ') ? '*' : glyph;
            p.birthMs = now;

            float spreadRad = (float) (Math.PI * (0.4 + 1.6 * spreadNorm));
            float angle;
            if (style == 2 || style == 3) {
                // Snow / Sakura float outward & downward gently
                angle = (float) (-Math.PI * 0.5 + (RNG.nextFloat() - 0.5f) * spreadRad);
            } else if (style == 6) {
                // Embers rise upward
                angle = (float) (-Math.PI * 0.5 + (RNG.nextFloat() - 0.5f) * spreadRad * 0.65f);
            } else {
                angle = (float) (RNG.nextFloat() * Math.PI * 2.0);
            }

            float v = baseVel * (0.42f + RNG.nextFloat() * 0.78f);
            p.x = x + (RNG.nextFloat() - 0.5f) * AndroidUtilities.dp(6);
            p.y = y + (RNG.nextFloat() - 0.5f) * AndroidUtilities.dp(6);
            p.vx = (float) Math.cos(angle) * v;
            p.vy = (float) Math.sin(angle) * v - (style == 6 ? AndroidUtilities.dp(55) : AndroidUtilities.dp(20));
            p.size = baseSz * (0.65f + RNG.nextFloat() * 0.75f);
            p.rot = RNG.nextFloat() * 360f;
            p.vrot = (RNG.nextFloat() - 0.5f) * 340f;
            p.lifeMs = (style == 2 || style == 3 || style == 6)
                    ? (520 + RNG.nextInt(420))
                    : (300 + RNG.nextInt(280));
            p.phase = RNG.nextFloat() * 6.283f;

            if (isDelete) {
                p.color = (i % 2 == 0) ? accent : NothingTextAnimationController.mixColor(textColor, accent, 0.45f);
            } else if (style == 1) {
                p.color = (i % 3 == 0) ? 0xFFFFFFFF : (i % 2 == 0 ? 0xFFFFD54F : accent);
            } else if (style == 2) {
                p.color = NothingTextAnimationController.mixColor(0xFFFFFFFF, 0xFFBEE3F8, RNG.nextFloat() * 0.45f);
            } else if (style == 3) {
                p.color = NothingTextAnimationController.mixColor(0xFFFFB7C5, 0xFFFF80AB, RNG.nextFloat());
            } else if (style == 5) {
                p.color = (i % 3 == 0) ? accent : textColor;
            } else if (style == 6) {
                p.color = NothingTextAnimationController.mixColor(0xFFFFB300, 0xFFD71921, RNG.nextFloat());
            } else {
                p.color = (i % 3 == 0) ? accent : textColor;
            }
        }
    }

    /**
     * Called inside canvas.save() RIGHT BEFORE super.onDraw(canvas) (with canvas NOT yet shifted by topPadding).
     * Uses clipOutRect so static glyphs for currently animating chars are hidden cleanly without mutating Editable spans.
     */
    public boolean beforeSuperDraw(Canvas canvas, int textOriginX, int textOriginY) {
        hasClampedChars = false;
        NothingTextAnimationController ctrl = NothingTextAnimationController.getInstance();
        if (!ctrl.enabled || !hasActiveAnims || host == null) return false;
        Layout layout = host.getLayout();
        if (layout == null || layout.getLineCount() == 0) return false;
        CharSequence text = layout.getText();
        int textLen = text.length();
        long now = SystemClock.uptimeMillis();
        boolean any = false;

        for (int i = 0; i < MAX_CHARS; i++) {
            CharAnim ca = charPool[i];
            if (!ca.active) continue;
            float p = (now - ca.birthMs) / (float) ca.durationMs;
            if (p >= 1f || ca.start < 0 || ca.start + ca.len > textLen) {
                ca.active = false;
                continue;
            }
            // Verify char didn't shift due to later edit
            if (text.charAt(ca.start) != ca.c0) {
                ca.active = false;
                continue;
            }
            int line = layout.getLineForOffset(ca.start);
            if (line < 0 || line >= layout.getLineCount()) continue;
            float x0 = layout.getPrimaryHorizontal(ca.start);
            float x1 = layout.getPrimaryHorizontal(Math.min(textLen, ca.start + ca.len));
            float left = Math.min(x0, x1);
            float right = Math.max(x0, x1);
            if (right - left < 1f) {
                right = left + host.getPaint().measureText(text, ca.start, ca.start + ca.len);
            }
            float l = textOriginX + left - AndroidUtilities.dp(1);
            float r = textOriginX + right + AndroidUtilities.dp(1);
            float t = textOriginY + layout.getLineTop(line);
            float b = textOriginY + layout.getLineBottom(line);
            if (Build.VERSION.SDK_INT >= 26) {
                canvas.clipOutRect(l, t, r, b);
                any = true;
            }
        }
        hasClampedChars = any;
        return any;
    }

    /**
     * Called AFTER super.onDraw(canvas) & canvas.restore(). Draws animated incoming glyphs,
     * delete ghosts, backspace pulse rings, and particle bursts.
     */
    public void afterSuperDraw(Canvas canvas, int textOriginX, int textOriginY) {
        NothingTextAnimationController ctrl = NothingTextAnimationController.getInstance();
        if (!ctrl.enabled || host == null) return;
        if (!hasActiveAnims && pendingSpawnCount == 0) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastFrameTimeMs == 0L ? 0.016f : Math.max(0.001f, Math.min(0.05f, (now - lastFrameTimeMs) * 0.001f));
        lastFrameTimeMs = now;

        Layout layout = host.getLayout();
        CharSequence text = layout != null ? layout.getText() : null;
        int textLen = text != null ? text.length() : 0;
        int textColor = host.getCurrentTextColor();
        boolean stillAnimating = false;

        // 1. Incoming animated glyphs
        if (layout != null && text != null && textLen > 0) {
            glyphPaint.set(host.getPaint());
            float slidePx = ctrl.slideEnabled ? AndroidUtilities.dp(ctrl.slideDist) : 0f;
            float baseScaleStart = ctrl.scaleEnabled ? ctrl.scaleStart : 1f;
            float baseRot = ctrl.rotateEnabled ? ctrl.rotateAngle : 0f;
            int baseAlpha = Color.alpha(textColor);

            for (int i = 0; i < MAX_CHARS; i++) {
                CharAnim ca = charPool[i];
                if (!ca.active) continue;
                float raw = (now - ca.birthMs) / (float) ca.durationMs;
                if (raw >= 1f || ca.start < 0 || ca.start + ca.len > textLen || text.charAt(ca.start) != ca.c0) {
                    ca.active = false;
                    continue;
                }
                stillAnimating = true;
                int line = layout.getLineForOffset(ca.start);
                if (line < 0 || line >= layout.getLineCount()) continue;
                float x0 = layout.getPrimaryHorizontal(ca.start);
                float x1 = layout.getPrimaryHorizontal(Math.min(textLen, ca.start + ca.len));
                float left = Math.min(x0, x1);
                float right = Math.max(x0, x1);
                float w = right - left;
                if (w < 1f) {
                    w = glyphPaint.measureText(text, ca.start, ca.start + ca.len);
                    right = left + w;
                }
                float top = layout.getLineTop(line);
                float bot = layout.getLineBottom(line);
                float baseline = layout.getLineBaseline(line);

                if (!ca.spawnedParticles) {
                    ca.spawnedParticles = true;
                    if (ctrl.particlesEnabled && ctrl.particleCount > 0) {
                        spawnParticles(ctrl,
                                textOriginX + left + w * 0.5f,
                                textOriginY + (top + bot) * 0.5f,
                                ca.c0, false, textColor, now);
                    }
                }

                float ease = easeOutCubic(raw);
                float spring = ctrl.scaleEnabled ? easeOutBack(raw, 1.15f) : ease;
                float inv = 1f - ease;

                float cx = textOriginX + left + w * 0.5f;
                float cy = textOriginY + (top + bot) * 0.5f;
                float dy = inv * slidePx;
                float sc = baseScaleStart + (1f - baseScaleStart) * spring;
                float sign = (ca.seed & 1) == 0 ? 1f : -1f;
                float rot = inv * baseRot * sign;

                glyphPaint.setColor(textColor);
                glyphPaint.setAlpha(Math.max(0, Math.min(255, (int) (baseAlpha * easeOutQuad(Math.min(1f, raw * 1.35f))))));
                if (ctrl.blurEnabled && raw < 0.85f && Build.VERSION.SDK_INT >= 28) {
                    float br = ctrl.blurRadius * inv * inv;
                    glyphPaint.setMaskFilter(getCachedBlur(br));
                } else {
                    glyphPaint.setMaskFilter(null);
                }

                canvas.save();
                canvas.translate(cx, cy + dy);
                if (Math.abs(rot) > 0.1f) canvas.rotate(rot);
                if (Math.abs(sc - 1f) > 0.005f) canvas.scale(sc, sc);
                canvas.drawText(text, ca.start, ca.start + ca.len, -w * 0.5f, (baseline - (top + bot) * 0.5f), glyphPaint);
                canvas.restore();
            }
            glyphPaint.setMaskFilter(null);
        }
        pendingSpawnCount = 0;

        // 2. Delete pulse rings (Nothing Red subtle ripple)
        for (int i = 0; i < MAX_PULSES; i++) {
            DeletePulse dp = pulsePool[i];
            if (!dp.active) continue;
            float t = (now - dp.birthMs) / (float) dp.durationMs;
            if (t >= 1f) {
                dp.active = false;
                continue;
            }
            stillAnimating = true;
            float e = easeOutCubic(t);
            effectPaint.setStyle(Paint.Style.STROKE);
            effectPaint.setStrokeWidth(AndroidUtilities.dp(1.6f) * (1f - t * 0.65f));
            effectPaint.setColor(NothingTextAnimationController.getAccentColor());
            effectPaint.setAlpha((int) (145 * (1f - e)));
            canvas.drawCircle(textOriginX + dp.x, textOriginY + dp.y, dp.maxR * (0.2f + 0.8f * e), effectPaint);
        }

        // 3. Delete ghost glyphs
        for (int i = 0; i < MAX_GHOSTS; i++) {
            DeleteGhost g = ghostPool[i];
            if (!g.active) continue;
            float t = (now - g.birthMs) / (float) g.durationMs;
            if (t >= 1f) {
                g.active = false;
                continue;
            }
            stillAnimating = true;
            float e = easeOutCubic(t);
            glyphPaint.set(host.getPaint());
            glyphPaint.setTextSize(g.textSize);
            glyphPaint.setColor(NothingTextAnimationController.mixColor(g.color, NothingTextAnimationController.getAccentColor(), e * 0.5f));
            glyphPaint.setAlpha((int) (Color.alpha(g.color) * (1f - e)));
            glyphPaint.setMaskFilter(Build.VERSION.SDK_INT >= 28 && t > 0.25f ? getCachedBlur(t * 7f) : null);

            float gw = glyphPaint.measureText(String.valueOf(g.c));
            float gx = textOriginX + g.x + gw * 0.5f + g.driftX * e;
            float gy = textOriginY + g.baseline - g.lineH * 0.35f - AndroidUtilities.dp(10) * e;
            float sc = 1f - 0.55f * e;

            canvas.save();
            canvas.translate(gx, gy);
            canvas.rotate(g.rot * e);
            canvas.scale(sc, sc);
            canvas.drawText(String.valueOf(g.c), -gw * 0.5f, g.lineH * 0.35f, glyphPaint);
            canvas.restore();
        }
        glyphPaint.setMaskFilter(null);

        // 4. Particles (7 styles, dt-based physics)
        effectPaint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < MAX_PARTICLES; i++) {
            Particle pt = particlePool[i];
            if (!pt.active) continue;
            float life = (now - pt.birthMs) / (float) pt.lifeMs;
            if (life >= 1f) {
                pt.active = false;
                continue;
            }
            stillAnimating = true;
            float drag = pt.style == 1 ? 0.90f : (pt.style == 2 || pt.style == 3 ? 0.95f : 0.93f);
            pt.vx *= (float) Math.pow(drag, dt * 60f);
            pt.vy *= (float) Math.pow(drag, dt * 60f);
            if (pt.style == 2) {
                pt.vx += (float) Math.sin(life * 8f + pt.phase) * AndroidUtilities.dp(24) * dt;
                pt.vy += AndroidUtilities.dp(75) * dt;
            } else if (pt.style == 3) {
                pt.vx += (float) Math.sin(life * 10f + pt.phase) * AndroidUtilities.dp(45) * dt;
                pt.vy += AndroidUtilities.dp(65) * dt;
            } else if (pt.style == 6) {
                pt.vx += (float) Math.sin(life * 12f + pt.phase) * AndroidUtilities.dp(32) * dt;
                pt.vy -= AndroidUtilities.dp(90) * dt; // embers rise
            } else {
                pt.vy += AndroidUtilities.dp(210) * dt;
            }
            pt.x += pt.vx * dt;
            pt.y += pt.vy * dt;
            pt.rot += pt.vrot * dt;

            float alphaF = life < 0.15f ? (life / 0.15f) : (1f - (life - 0.15f) / 0.85f);
            if (pt.style == 6) {
                alphaF *= (0.65f + 0.35f * (float) Math.sin(now * 0.03f + pt.phase));
            }
            int alpha = Math.max(0, Math.min(255, (int) (255 * alphaF)));
            float sc = pt.style == 1 ? (1f - life * 0.5f) : (1f - life * 0.65f);
            float sz = pt.size * Math.max(0.15f, sc);

            effectPaint.setColor(pt.color);
            effectPaint.setAlpha(alpha);
            switch (pt.style) {
                case 1: { // Sparks — velocity-aligned streak
                    float ang = (float) Math.atan2(pt.vy, pt.vx);
                    float len = Math.max(sz * 1.6f, Math.min(AndroidUtilities.dp(14), (float) Math.hypot(pt.vx, pt.vy) * 0.045f));
                    effectPaint.setStyle(Paint.Style.STROKE);
                    effectPaint.setStrokeCap(Paint.Cap.ROUND);
                    effectPaint.setStrokeWidth(Math.max(1f, sz * 0.65f));
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate((float) Math.toDegrees(ang));
                    canvas.drawLine(-len * 0.5f, 0f, len * 0.5f, 0f, effectPaint);
                    canvas.restore();
                    effectPaint.setStyle(Paint.Style.FILL);
                    break;
                }
                case 2: { // Snowflakes — 6-point crystal
                    effectPaint.setStyle(Paint.Style.STROKE);
                    effectPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dp(0.8f)));
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate(pt.rot);
                    for (int k = 0; k < 3; k++) {
                        canvas.drawLine(-sz, 0f, sz, 0f, effectPaint);
                        canvas.rotate(60f);
                    }
                    canvas.restore();
                    effectPaint.setStyle(Paint.Style.FILL);
                    break;
                }
                case 3: { // Sakura — curved petal
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate(pt.rot);
                    tmpPath.reset();
                    tmpPath.moveTo(0f, -sz);
                    tmpPath.quadTo(sz * 0.9f, -sz * 0.1f, 0f, sz);
                    tmpPath.quadTo(-sz * 0.9f, -sz * 0.1f, 0f, -sz);
                    canvas.drawPath(tmpPath, effectPaint);
                    canvas.restore();
                    break;
                }
                case 4: { // Symbols — flings actual typed/deleted char!
                    glyphPaint.set(host.getPaint());
                    glyphPaint.setTextSize(Math.max(AndroidUtilities.dp(9), sz * 3.1f));
                    glyphPaint.setColor(pt.color);
                    glyphPaint.setAlpha(alpha);
                    glyphPaint.setMaskFilter(null);
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate(pt.rot);
                    canvas.drawText(String.valueOf(pt.glyph), -sz * 0.8f, sz * 0.8f, glyphPaint);
                    canvas.restore();
                    break;
                }
                case 5: { // Glyphs — Nothing OS dot-matrix crosses & hollow rings
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate(pt.rot * 0.5f);
                    if ((i & 1) == 0) {
                        effectPaint.setStyle(Paint.Style.STROKE);
                        effectPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dp(1.1f)));
                        canvas.drawCircle(0f, 0f, sz * 0.95f, effectPaint);
                    } else {
                        effectPaint.setStyle(Paint.Style.STROKE);
                        effectPaint.setStrokeCap(Paint.Cap.SQUARE);
                        effectPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dp(1.2f)));
                        canvas.drawLine(-sz, 0f, sz, 0f, effectPaint);
                        canvas.drawLine(0f, -sz, 0f, sz, effectPaint);
                    }
                    canvas.restore();
                    effectPaint.setStyle(Paint.Style.FILL);
                    break;
                }
                case 6: { // Embers — glowing rising sparks
                    effectPaint.setColor(pt.color);
                    effectPaint.setAlpha((int) (alpha * 0.35f));
                    canvas.drawCircle(pt.x, pt.y, sz * 1.9f, effectPaint);
                    effectPaint.setAlpha(alpha);
                    canvas.drawCircle(pt.x, pt.y, sz * 0.72f, effectPaint);
                    break;
                }
                default: // Dots
                    canvas.drawCircle(pt.x, pt.y, sz * 0.82f, effectPaint);
                    break;
            }
        }

        hasActiveAnims = stillAnimating;
        if (stillAnimating) {
            host.postInvalidateOnAnimation();
        } else {
            lastFrameTimeMs = 0L;
        }
    }

    /**
     * Intercepts EditTextBoldCursor.drawCursor() to render spring-damped Smooth or Elastic Liquid Cursor.
     * Returns true if handled natively, false to fall back to stock GradientDrawable.draw().
     */
    public boolean drawCursor(Canvas canvas, GradientDrawable drawable, int cursorColor) {
        NothingTextAnimationController ctrl = NothingTextAnimationController.getInstance();
        if (!ctrl.enabled || !ctrl.cursorEnabled || host == null || drawable == null) {
            cursorInitialized = false;
            return false;
        }
        Rect b = drawable.getBounds();
        float targetX = b.left;
        float targetY = b.top;
        float targetH = Math.max(AndroidUtilities.dp(10), b.height());
        float curW = Math.max(AndroidUtilities.dp(1.5f), AndroidUtilities.dp(ctrl.cursorWidth * 0.55f + 0.6f));

        long now = SystemClock.uptimeMillis();
        if (!cursorInitialized || Math.hypot(targetX - smoothCurX, targetY - smoothCurY) > AndroidUtilities.dp(220)) {
            cursorInitialized = true;
            smoothCurX = tailCurX = targetX;
            smoothCurY = tailCurY = targetY;
            smoothCurH = targetH;
            lastCursorTimeMs = now;
        }

        float dt = Math.max(0.001f, Math.min(0.05f, (now - lastCursorTimeMs) * 0.001f));
        lastCursorTimeMs = now;

        // Exponential spring responsiveness from cursorSpeed (10..50)
        float headRate = 10f + (ctrl.cursorSpeed / 50f) * 28f;
        float tailRate = ctrl.liquidCursorEnabled ? headRate * 0.44f : headRate;
        float headK = 1f - (float) Math.exp(-headRate * dt);
        float tailK = 1f - (float) Math.exp(-tailRate * dt);

        smoothCurX += (targetX - smoothCurX) * headK;
        smoothCurY += (targetY - smoothCurY) * headK;
        smoothCurH += (targetH - smoothCurH) * headK;
        tailCurX += (targetX - tailCurX) * tailK;
        tailCurY += (targetY - tailCurY) * tailK;

        int color = cursorColor;
        if (color == 0 && drawable.getColor() != null) {
            color = drawable.getColor().getDefaultColor();
        }
        if (color == 0) {
            color = host.getCurrentTextColor();
        }
        cursorPaint.setColor(color);
        int drAlpha = drawable.getAlpha();
        if (drAlpha < 255) {
            cursorPaint.setAlpha(drAlpha);
        }

        float stretch = Math.abs(smoothCurX - tailCurX);
        if (ctrl.liquidCursorEnabled && Math.abs(smoothCurY - tailCurY) < AndroidUtilities.dp(6) && stretch > AndroidUtilities.dp(1.2f)) {
            // Elastic liquid capsule connecting tail -> head, slightly thinned by stretch!
            float left = Math.min(smoothCurX, tailCurX);
            float right = Math.max(smoothCurX, tailCurX) + curW;
            float thin = Math.min(0.36f, stretch / AndroidUtilities.dp(65));
            float insetY = smoothCurH * thin * 0.5f;
            tmpRect.set(left, smoothCurY + insetY, right, smoothCurY + smoothCurH - insetY);
            float rad = Math.min(tmpRect.height(), tmpRect.width()) * 0.5f;
            canvas.drawRoundRect(tmpRect, rad, rad, cursorPaint);
        } else {
            tmpRect.set(smoothCurX, smoothCurY, smoothCurX + curW, smoothCurY + smoothCurH);
            canvas.drawRoundRect(tmpRect, curW * 0.5f, curW * 0.5f, cursorPaint);
        }

        boolean moving = Math.abs(targetX - smoothCurX) > 0.35f
                || Math.abs(targetY - smoothCurY) > 0.35f
                || Math.abs(targetX - tailCurX) > 0.35f
                || Math.abs(targetY - tailCurY) > 0.35f;
        if (moving) {
            host.postInvalidateOnAnimation();
        }
        return true;
    }

    private static BlurMaskFilter getCachedBlur(float radius) {
        if (radius < 0.8f) return null;
        int bucket = Math.max(1, Math.min(BLUR_BUCKETS, Math.round(radius / 1.8f)));
        BlurMaskFilter cached = BLUR_CACHE[bucket];
        if (cached == null) {
            cached = new BlurMaskFilter(bucket * 1.8f, BlurMaskFilter.Blur.NORMAL);
            BLUR_CACHE[bucket] = cached;
        }
        return cached;
    }

    private static float easeOutQuad(float t) {
        float inv = 1f - t;
        return 1f - inv * inv;
    }

    private static float easeOutCubic(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    private static float easeOutBack(float t, float s) {
        float f = t - 1f;
        return 1f + (s + 1f) * f * f * f + s * f * f;
    }

    private static final class CharAnim {
        boolean active;
        int start;
        int len;
        char c0;
        char c1;
        long birthMs;
        int durationMs;
        int seed;
        boolean spawnedParticles;
    }

    private static final class DeleteGhost {
        boolean active;
        char c;
        float x;
        float baseline;
        float lineH;
        float textSize;
        int color;
        long birthMs;
        int durationMs;
        float driftX;
        float rot;
    }

    private static final class DeletePulse {
        boolean active;
        float x;
        float y;
        float maxR;
        long birthMs;
        int durationMs;
    }

    private static final class Particle {
        boolean active;
        int style;
        char glyph;
        float x, y;
        float vx, vy;
        float size;
        float rot, vrot;
        float phase;
        int color;
        long birthMs;
        int lifeMs;
    }
}
