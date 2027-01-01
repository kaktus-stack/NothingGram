package org.telegram.nothing.visuals.textanim;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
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
 * Pure-Canvas 120 FPS typing animation engine embedded directly in EditTextBoldCursor.
 * - Zero Pine / ART hooks (safe on Android 8..17+ / ColorOS 17)
 * - Prefix/suffix diffing so IME composing updates (Gboard/Yandex/Nothing) never double/ghost whole words
 * - Exact text vertical offset sync with TextView.onDraw() so clipOutRect aligns pixel-for-pixel
 * - Pre-baked radial/anamorphic glow sprite bitmaps + additive blending for volumetric Embers, Glyphs, and Sparks
 */
public final class NothingTextAnimator {

    private static final int MAX_CHARS = 48;
    private static final int MAX_GHOSTS = 20;
    private static final int MAX_PULSES = 8;
    private static final int MAX_PARTICLES = 160;
    private static final int BLUR_BUCKETS = 12;
    private static final int MAX_PENDING_DEL = 64;

    private static final BlurMaskFilter[] BLUR_CACHE = new BlurMaskFilter[BLUR_BUCKETS + 1];
    private static final Random RNG = new Random();
    private static final PorterDuffXfermode ADD_MODE = new PorterDuffXfermode(PorterDuff.Mode.ADD);

    // Pre-baked optical glow sprites (allocated once lazily, zero GC during typing)
    private static Bitmap emberGlowBmp;
    private static Bitmap glyphHaloWhiteBmp;
    private static Bitmap glyphHaloRedBmp;
    private static Bitmap sparkFlareBmp;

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
    private final Paint spritePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();
    private final Path tmpPath = new Path();

    // Full pre-edit snapshot buffer for exact prefix/suffix diffing against IME composing replacements
    private final char[] pendingDelChars = new char[MAX_PENDING_DEL];
    private int pendingDelLen = 0;
    private int pendingDelStart = 0;
    private boolean hasPendingDelete = false;
    private float pendingDelBaseX = 0f;
    private float pendingDelBaseY = 0f;
    private float pendingDelBaseline = 0f;
    private float pendingDelLineH = 0f;
    private float pendingDelCharW = 0f;
    private int pendingDelColor = 0xFFFFFFFF;
    private float pendingDelTextSize = 0f;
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

    private boolean hasActiveAnims = false;

    private final TextWatcher watcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            if (!NothingTextAnimationController.getInstance().isEnabled()) {
                hasPendingDelete = false;
                return;
            }
            if (count <= 0 || count > MAX_PENDING_DEL || s == null || host == null) {
                hasPendingDelete = false;
                return;
            }
            if (start < 0 || start + count > s.length()) {
                hasPendingDelete = false;
                return;
            }
            pendingDelLen = count;
            for (int i = 0; i < count; i++) {
                pendingDelChars[i] = s.charAt(start + i);
            }
            pendingDelStart = start;
            pendingDelColor = host.getCurrentTextColor();
            pendingDelTextSize = host.getTextSize();
            pendingDelCharW = Math.max(AndroidUtilities.dp(6), pendingDelTextSize * 0.52f);
            pendingDelBaseX = 0f;
            pendingDelBaseY = 0f;
            pendingDelBaseline = pendingDelTextSize;
            pendingDelLineH = Math.max(AndroidUtilities.dp(14), pendingDelTextSize * 1.25f);

            Layout layout = host.getLayout();
            if (layout != null && layout.getLineCount() > 0) {
                int safeStart = Math.min(start, layout.getText().length());
                int line = layout.getLineForOffset(safeStart);
                if (line >= 0 && line < layout.getLineCount()) {
                    pendingDelBaseX = layout.getPrimaryHorizontal(safeStart);
                    pendingDelBaseY = layout.getLineTop(line);
                    pendingDelBaseline = layout.getLineBaseline(line);
                    pendingDelLineH = Math.max(AndroidUtilities.dp(12), layout.getLineBottom(line) - layout.getLineTop(line));
                }
            }
            hasPendingDelete = true;
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            NothingTextAnimationController ctrl = NothingTextAnimationController.getInstance();
            if (!ctrl.isEnabled() || host == null || s == null) {
                hasPendingDelete = false;
                return;
            }
            // Skip massive paste / initial populate bursts
            if (before > MAX_PENDING_DEL || count > MAX_PENDING_DEL) {
                hasPendingDelete = false;
                return;
            }
            if (before == 0 && start == 0 && count == s.length() && count > 2) {
                hasPendingDelete = false;
                return;
            }

            // Compute exact common prefix & suffix so IME composing updates (e.g. "прив" -> "приве")
            // animate ONLY the newly added/removed letter instead of doubling the whole word!
            int oldLen = (hasPendingDelete && pendingDelStart == start && pendingDelLen == before) ? before : 0;
            boolean canDiff = (hasPendingDelete && pendingDelStart == start && pendingDelLen == before);
            int prefix = 0;
            int suffix = 0;
            if (canDiff && start + count <= s.length()) {
                int minLen = Math.min(oldLen, count);
                while (prefix < minLen && pendingDelChars[prefix] == s.charAt(start + prefix)) {
                    prefix++;
                }
                int maxSuffix = minLen - prefix;
                while (suffix < maxSuffix
                        && pendingDelChars[oldLen - 1 - suffix] == s.charAt(start + count - 1 - suffix)) {
                    suffix++;
                }
                // Avoid splitting surrogate pairs
                if (prefix > 0 && prefix < minLen
                        && Character.isHighSurrogate(s.charAt(start + prefix - 1))) {
                    prefix--;
                }
                if (suffix > 0 && (oldLen - suffix) < oldLen
                        && Character.isLowSurrogate(pendingDelChars[oldLen - suffix])) {
                    suffix--;
                }
            }

            long now = SystemClock.uptimeMillis();
            int delStartOff = prefix;
            int delLenDiff = canDiff ? (oldLen - prefix - suffix) : 0;
            int addStart = start + prefix;
            int addEnd = start + count - suffix;
            int addLenDiff = Math.max(0, addEnd - addStart);

            // Handle truly deleted characters only (not IME unchanged prefix/suffix!)
            if (delLenDiff > 0 && delLenDiff <= 8) {
                handleDelete(ctrl, delStartOff, delLenDiff, now);
            }
            hasPendingDelete = false;

            // Handle truly added characters only
            if (addLenDiff > 0 && addLenDiff <= 12 && addEnd <= s.length()) {
                // Cancel any older active CharAnim at overlapping/shifted positions so glyphs never double
                for (int k = 0; k < MAX_CHARS; k++) {
                    CharAnim old = charPool[k];
                    if (old.active && old.start >= addStart && old.start < addStart + Math.max(delLenDiff, 1)) {
                        old.active = false;
                    }
                }
                int i = addStart;
                while (i < addEnd) {
                    int charLen = 1;
                    char c = s.charAt(i);
                    if (Character.isHighSurrogate(c) && i + 1 < addEnd && Character.isLowSurrogate(s.charAt(i + 1))) {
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

    private final EditText host;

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
        hasPendingDelete = false;
        hasActiveAnims = false;
        cursorInitialized = false;
        lastCursorTimeMs = 0L;
        lastFrameTimeMs = 0L;
    }

    private void handleDelete(NothingTextAnimationController ctrl, int delStartOff, int delLen, long now) {
        float px = pendingDelBaseX + delStartOff * pendingDelCharW;
        // Prefer exact horizontal measure for prefix width when available
        if (delStartOff > 0 && delStartOff <= pendingDelLen && host != null) {
            px = pendingDelBaseX + host.getPaint().measureText(pendingDelChars, 0, delStartOff);
        }
        float py = pendingDelBaseY + pendingDelLineH * 0.5f;

        if (ctrl.deleteAnimEnabled) {
            DeletePulse p = pulsePool[pulseCursor];
            pulseCursor = (pulseCursor + 1) % MAX_PULSES;
            p.active = true;
            p.x = px;
            p.y = py;
            p.birthMs = now;
            p.durationMs = 280;
            p.maxR = Math.max(AndroidUtilities.dp(14), pendingDelLineH * 0.85f);

            int ghosts = Math.min(delLen, 3);
            for (int i = 0; i < ghosts; i++) {
                int idx = delStartOff + i;
                if (idx < 0 || idx >= pendingDelLen) continue;
                char c = pendingDelChars[idx];
                if (c == '\n' || c == '\r' || c == ' ') continue;
                DeleteGhost g = ghostPool[ghostCursor];
                ghostCursor = (ghostCursor + 1) % MAX_GHOSTS;
                g.active = true;
                g.c = c;
                g.x = px + i * pendingDelCharW * 0.85f;
                g.baseline = pendingDelBaseline;
                g.lineH = pendingDelLineH;
                g.textSize = pendingDelTextSize;
                g.color = pendingDelColor;
                g.birthMs = now;
                g.durationMs = Math.max(150, Math.min(300, ctrl.duration));
                g.driftX = (RNG.nextFloat() - 0.5f) * AndroidUtilities.dp(12);
                g.rot = (RNG.nextFloat() - 0.5f) * 28f;
            }
            hasActiveAnims = true;
        }
        if (ctrl.particlesEnabled && ctrl.particleCount > 0) {
            char sample = (delStartOff >= 0 && delStartOff < pendingDelLen) ? pendingDelChars[delStartOff] : '*';
            spawnParticles(ctrl, px, py, sample, true, pendingDelColor, now);
            hasActiveAnims = true;
        }
        if (host != null) host.postInvalidateOnAnimation();
    }

    private void spawnParticles(NothingTextAnimationController ctrl, float x, float y, char glyph, boolean isDelete, int textColor, long now) {
        int style = ctrl.particleStyle;
        int count = Math.max(1, Math.min(isDelete ? 10 : 20, ctrl.particleCount));
        float speedNorm = ctrl.particleSpeed / 100f;
        float spreadNorm = ctrl.particleSpread / 100f;
        float sizeNorm = ctrl.particleSize / 100f;
        float baseVel = AndroidUtilities.dp(50 + 145 * speedNorm);
        float baseSz = AndroidUtilities.dp(2.0f + 4.4f * sizeNorm);
        int accent = NothingTextAnimationController.getAccentColor();

        for (int i = 0; i < count; i++) {
            Particle p = particlePool[particleCursor];
            particleCursor = (particleCursor + 1) % MAX_PARTICLES;
            p.active = true;
            p.style = style;
            p.variant = RNG.nextInt(3);
            p.glyph = (glyph == '\n' || glyph == '\r' || glyph == ' ') ? '*' : glyph;
            p.birthMs = now;

            float spreadRad = (float) (Math.PI * (0.4 + 1.6 * spreadNorm));
            float angle;
            if (style == 2 || style == 3) {
                angle = (float) (-Math.PI * 0.5 + (RNG.nextFloat() - 0.5f) * spreadRad);
            } else if (style == 6) {
                angle = (float) (-Math.PI * 0.5 + (RNG.nextFloat() - 0.5f) * spreadRad * 0.7f);
            } else if (style == 5) {
                // Nothing Glyph segments pop crisply along clean radial / horizontal angles
                angle = (float) (-Math.PI * 0.5 + (RNG.nextFloat() - 0.5f) * spreadRad);
            } else {
                angle = (float) (RNG.nextFloat() * Math.PI * 2.0);
            }

            float v = baseVel * (0.40f + RNG.nextFloat() * 0.80f);
            p.x = x + (RNG.nextFloat() - 0.5f) * AndroidUtilities.dp(8);
            p.y = y + (RNG.nextFloat() - 0.5f) * AndroidUtilities.dp(8);
            p.px = p.x;
            p.py = p.y;
            p.vx = (float) Math.cos(angle) * v;
            p.vy = (float) Math.sin(angle) * v - (style == 6 ? AndroidUtilities.dp(65) : AndroidUtilities.dp(18));
            p.size = baseSz * (0.65f + RNG.nextFloat() * 0.85f);
            p.rot = style == 5 ? ((RNG.nextInt(4) * 45f) + (RNG.nextFloat() - 0.5f) * 14f) : (RNG.nextFloat() * 360f);
            p.vrot = style == 5 ? (RNG.nextFloat() - 0.5f) * 90f : (RNG.nextFloat() - 0.5f) * 320f;
            p.lifeMs = (style == 2 || style == 3 || style == 6)
                    ? (560 + RNG.nextInt(480))
                    : (style == 5 ? (340 + RNG.nextInt(260)) : (300 + RNG.nextInt(280)));
            p.phase = RNG.nextFloat() * 6.283f;
            p.isRed = isDelete || (style == 5 && i % 3 == 0);

            if (isDelete) {
                p.color = (i % 2 == 0) ? accent : NothingTextAnimationController.mixColor(textColor, accent, 0.45f);
            } else if (style == 1) {
                p.color = (i % 3 == 0) ? 0xFFFFFFFF : (i % 2 == 0 ? 0xFFFFD54F : 0xFFFF6D00);
            } else if (style == 2) {
                p.color = NothingTextAnimationController.mixColor(0xFFFFFFFF, 0xFFBEE3F8, RNG.nextFloat() * 0.45f);
            } else if (style == 3) {
                p.color = NothingTextAnimationController.mixColor(0xFFFFB7C5, 0xFFFF80AB, RNG.nextFloat());
            } else if (style == 5) {
                p.color = p.isRed ? accent : 0xFFFFFFFF;
            } else if (style == 6) {
                p.color = 0xFFFFAE33;
            } else {
                p.color = (i % 3 == 0) ? accent : textColor;
            }
        }
    }

    /**
     * Called inside canvas.save() RIGHT BEFORE super.onDraw(canvas) (with canvas NOT yet shifted by topPadding).
     * Uses exact textOriginX/textOriginY matching TextView.onDraw() + clipOutRect so static glyphs never double.
     */
    public boolean beforeSuperDraw(Canvas canvas, int textOriginX, int textOriginY) {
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
            if (p >= 1f || ca.start < 0 || ca.start + ca.len > textLen || text.charAt(ca.start) != ca.c0) {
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
            float l = textOriginX + left - 0.5f;
            float r = textOriginX + right + 0.5f;
            float t = textOriginY + layout.getLineTop(line) - AndroidUtilities.dp(1.5f);
            float b = textOriginY + layout.getLineBottom(line) + AndroidUtilities.dp(1.5f);
            if (Build.VERSION.SDK_INT >= 26) {
                canvas.clipOutRect(l, t, r, b);
                any = true;
            }
        }
        return any;
    }

    /**
     * Called AFTER super.onDraw(canvas) & canvas.restore(). Draws animated incoming glyphs,
     * delete ghosts, backspace pulse rings, and volumetric glow-rendered particle bursts.
     */
    public void afterSuperDraw(Canvas canvas, int textOriginX, int textOriginY) {
        NothingTextAnimationController ctrl = NothingTextAnimationController.getInstance();
        if (!ctrl.enabled || host == null) return;
        if (!hasActiveAnims) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastFrameTimeMs == 0L ? 0.016f : Math.max(0.001f, Math.min(0.05f, (now - lastFrameTimeMs) * 0.001f));
        lastFrameTimeMs = now;

        Layout layout = host.getLayout();
        CharSequence text = layout != null ? layout.getText() : null;
        int textLen = text != null ? text.length() : 0;
        int textColor = host.getCurrentTextColor();
        boolean darkBg = Color.luminance(textColor) > 0.35f;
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
                glyphPaint.setAlpha(Math.max(0, Math.min(255, (int) (baseAlpha * easeOutQuad(Math.min(1f, raw * 1.4f))))));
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

        // 2. Delete pulse rings (Nothing Red optical halo ripple)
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
            effectPaint.setAlpha((int) (140 * (1f - e)));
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
            glyphPaint.setColor(NothingTextAnimationController.mixColor(g.color, NothingTextAnimationController.getAccentColor(), e * 0.55f));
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

        // 4. Volumetric particles (pre-baked radial glow sprites + additive blending for Sparks, Glyphs, Embers)
        ensureSprites();
        effectPaint.setStyle(Paint.Style.FILL);
        spritePaint.setXfermode(darkBg ? ADD_MODE : null);

        for (int i = 0; i < MAX_PARTICLES; i++) {
            Particle pt = particlePool[i];
            if (!pt.active) continue;
            float life = (now - pt.birthMs) / (float) pt.lifeMs;
            if (life >= 1f) {
                pt.active = false;
                continue;
            }
            stillAnimating = true;
            pt.px = pt.x;
            pt.py = pt.y;
            float drag = pt.style == 1 ? 0.90f : (pt.style == 2 || pt.style == 3 ? 0.95f : (pt.style == 6 ? 0.94f : 0.92f));
            pt.vx *= (float) Math.pow(drag, dt * 60f);
            pt.vy *= (float) Math.pow(drag, dt * 60f);
            if (pt.style == 2) {
                pt.vx += (float) Math.sin(life * 8f + pt.phase) * AndroidUtilities.dp(24) * dt;
                pt.vy += AndroidUtilities.dp(75) * dt;
            } else if (pt.style == 3) {
                pt.vx += (float) Math.sin(life * 10f + pt.phase) * AndroidUtilities.dp(45) * dt;
                pt.vy += AndroidUtilities.dp(65) * dt;
            } else if (pt.style == 6) {
                // Realistic rising thermal curl turbulence
                float tSec = (now * 0.004f) + pt.phase;
                pt.vx += (float) (Math.sin(tSec * 2.3f) + 0.5f * Math.cos(tSec * 4.7f)) * AndroidUtilities.dp(42) * dt;
                pt.vy -= AndroidUtilities.dp(105) * dt;
            } else if (pt.style == 5) {
                // Floating optical Glyph modules gently decelerate in zero-g
                pt.vy += AndroidUtilities.dp(14) * dt;
            } else {
                pt.vy += AndroidUtilities.dp(200) * dt;
            }
            pt.x += pt.vx * dt;
            pt.y += pt.vy * dt;
            pt.rot += pt.vrot * dt;

            float alphaF = life < 0.12f ? (life / 0.12f) : (1f - (life - 0.12f) / 0.88f);
            if (pt.style == 5) {
                // Authentic Nothing OS LED power-on flash -> steady phosphor hold -> smooth decay
                alphaF = life < 0.08f ? (life / 0.08f) : (float) Math.pow(1f - (life - 0.08f) / 0.92f, 1.35);
            } else if (pt.style == 6) {
                float flicker = 0.72f + 0.28f * (float) Math.sin(now * 0.036f + pt.phase * 3.1f)
                        * (float) Math.cos(now * 0.019f + pt.phase);
                alphaF *= flicker;
            }
            int alpha = Math.max(0, Math.min(255, (int) (255 * alphaF)));
            float sc = pt.style == 1 ? (1f - life * 0.45f) : (pt.style == 5 ? (0.85f + 0.25f * easeOutCubic(Math.min(1f, life * 4f))) : (1f - life * 0.55f));
            float sz = pt.size * Math.max(0.18f, sc);

            switch (pt.style) {
                case 1: { // Sparks — volumetric anamorphic flare sprite + hot white streak core
                    float ang = (float) Math.atan2(pt.vy, pt.vx);
                    float speed = (float) Math.hypot(pt.vx, pt.vy);
                    float stretch = Math.max(sz * 2.8f, Math.min(AndroidUtilities.dp(24), speed * 0.085f));
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate((float) Math.toDegrees(ang));
                    spritePaint.setAlpha(alpha);
                    tmpRect.set(-stretch, -sz * 1.9f, stretch, sz * 1.9f);
                    canvas.drawBitmap(sparkFlareBmp, null, tmpRect, spritePaint);
                    effectPaint.setColor(0xFFFFFFFF);
                    effectPaint.setAlpha(alpha);
                    tmpRect.set(-stretch * 0.42f, -Math.max(1f, sz * 0.26f), stretch * 0.42f, Math.max(1f, sz * 0.26f));
                    canvas.drawRoundRect(tmpRect, sz * 0.3f, sz * 0.3f, effectPaint);
                    canvas.restore();
                    break;
                }
                case 2: { // Snowflakes — luminous crystal
                    spritePaint.setAlpha((int) (alpha * 0.45f));
                    tmpRect.set(pt.x - sz * 2.2f, pt.y - sz * 2.2f, pt.x + sz * 2.2f, pt.y + sz * 2.2f);
                    canvas.drawBitmap(glyphHaloWhiteBmp, null, tmpRect, spritePaint);
                    effectPaint.setColor(pt.color);
                    effectPaint.setAlpha(alpha);
                    effectPaint.setStyle(Paint.Style.STROKE);
                    effectPaint.setStrokeCap(Paint.Cap.ROUND);
                    effectPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dp(0.85f)));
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
                case 3: { // Sakura — shaded curved petal
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate(pt.rot);
                    effectPaint.setColor(pt.color);
                    effectPaint.setAlpha(alpha);
                    tmpPath.reset();
                    tmpPath.moveTo(0f, -sz * 1.1f);
                    tmpPath.quadTo(sz * 0.95f, -sz * 0.1f, 0f, sz * 1.1f);
                    tmpPath.quadTo(-sz * 0.95f, -sz * 0.1f, 0f, -sz * 1.1f);
                    canvas.drawPath(tmpPath, effectPaint);
                    effectPaint.setColor(0xFFFFFFFF);
                    effectPaint.setAlpha((int) (alpha * 0.45f));
                    canvas.drawCircle(-sz * 0.15f, -sz * 0.2f, sz * 0.24f, effectPaint);
                    canvas.restore();
                    break;
                }
                case 4: { // Symbols — flings actual typed/deleted char with crisp glow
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
                case 5: { // Glyphs — authentic Nothing Phone optical LED strips, matrix clusters & REC dots
                    Bitmap halo = pt.isRed ? glyphHaloRedBmp : glyphHaloWhiteBmp;
                    int ledCore = pt.isRed ? 0xFFFF3A42 : 0xFFFFFFFF;
                    int ledHot = pt.isRed ? 0xFFFFC5C8 : 0xFFFFFFFF;
                    canvas.save();
                    canvas.translate(pt.x, pt.y);
                    canvas.rotate(pt.rot);
                    if (pt.variant == 0) {
                        // Sleek glowing Nothing Glyph LED capsule bar
                        float barLen = sz * 2.4f;
                        float barH = Math.max(AndroidUtilities.dp(1.8f), sz * 0.62f);
                        spritePaint.setAlpha((int) (alpha * 0.82f));
                        tmpRect.set(-barLen * 1.45f, -barH * 3.6f, barLen * 1.45f, barH * 3.6f);
                        canvas.drawBitmap(halo, null, tmpRect, spritePaint);

                        effectPaint.setColor(ledCore);
                        effectPaint.setAlpha(alpha);
                        tmpRect.set(-barLen * 0.5f, -barH * 0.5f, barLen * 0.5f, barH * 0.5f);
                        canvas.drawRoundRect(tmpRect, barH * 0.5f, barH * 0.5f, effectPaint);

                        // Inner filament specular highlight
                        effectPaint.setColor(ledHot);
                        effectPaint.setAlpha((int) (alpha * 0.92f));
                        tmpRect.set(-barLen * 0.36f, -barH * 0.22f, barLen * 0.36f, barH * 0.22f);
                        canvas.drawRoundRect(tmpRect, barH * 0.25f, barH * 0.25f, effectPaint);
                    } else if (pt.variant == 1) {
                        // Glowing 2x2 / 3-dot Glyph Matrix optical cluster
                        float step = Math.max(AndroidUtilities.dp(2.4f), sz * 0.95f);
                        float dr = Math.max(AndroidUtilities.dp(0.8f), sz * 0.28f);
                        spritePaint.setAlpha((int) (alpha * 0.72f));
                        tmpRect.set(-sz * 2.4f, -sz * 2.4f, sz * 2.4f, sz * 2.4f);
                        canvas.drawBitmap(halo, null, tmpRect, spritePaint);

                        effectPaint.setColor(ledCore);
                        for (int gy = -1; gy <= 1; gy += 2) {
                            for (int gx = -1; gx <= 1; gx += 2) {
                                int dotA = (int) (alpha * (0.55f + 0.45f * Math.sin(now * 0.025f + pt.phase + gx + gy)));
                                effectPaint.setAlpha(Math.max(0, Math.min(255, dotA)));
                                canvas.drawCircle(gx * step * 0.5f, gy * step * 0.5f, dr, effectPaint);
                            }
                        }
                    } else {
                        // Nothing signature glowing REC dot + precision optical bloom
                        float rOuter = sz * 2.8f;
                        spritePaint.setAlpha((int) (alpha * 0.88f));
                        tmpRect.set(-rOuter, -rOuter, rOuter, rOuter);
                        canvas.drawBitmap(halo, null, tmpRect, spritePaint);

                        effectPaint.setStyle(Paint.Style.STROKE);
                        effectPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dp(0.9f)));
                        effectPaint.setColor(ledCore);
                        effectPaint.setAlpha((int) (alpha * 0.75f));
                        canvas.drawCircle(0f, 0f, sz * 0.95f, effectPaint);

                        effectPaint.setStyle(Paint.Style.FILL);
                        effectPaint.setColor(ledHot);
                        effectPaint.setAlpha(alpha);
                        canvas.drawCircle(0f, 0f, Math.max(AndroidUtilities.dp(1.1f), sz * 0.46f), effectPaint);
                    }
                    canvas.restore();
                    break;
                }
                case 6: { // Embers — blackbody incandescent glowing embers + motion trail + additive bloom
                    // Cooling curve: white-yellow (0) -> orange (0.35) -> fiery crimson (0.7) -> dark coal (1.0)
                    int tempCol;
                    if (life < 0.30f) {
                        tempCol = NothingTextAnimationController.mixColor(0xFFFFF6C8, 0xFFFF9800, life / 0.30f);
                    } else if (life < 0.70f) {
                        tempCol = NothingTextAnimationController.mixColor(0xFFFF9800, 0xFFD71921, (life - 0.30f) / 0.40f);
                    } else {
                        tempCol = NothingTextAnimationController.mixColor(0xFFD71921, 0xFF5A0A0A, (life - 0.70f) / 0.30f);
                    }

                    // Volumetric heat trail behind ember
                    float tailDx = -pt.vx * 0.055f;
                    float tailDy = -pt.vy * 0.055f;
                    effectPaint.setStyle(Paint.Style.STROKE);
                    effectPaint.setStrokeCap(Paint.Cap.ROUND);
                    effectPaint.setStrokeWidth(Math.max(AndroidUtilities.dp(1.2f), sz * 0.85f));
                    effectPaint.setColor(tempCol);
                    effectPaint.setAlpha((int) (alpha * 0.42f));
                    canvas.drawLine(pt.x, pt.y, pt.x + tailDx, pt.y + tailDy, effectPaint);
                    effectPaint.setStyle(Paint.Style.FILL);

                    // Outer additive incandescent bloom sprite
                    float haloR = sz * 3.5f;
                    spritePaint.setAlpha((int) (alpha * 0.90f));
                    tmpRect.set(pt.x - haloR, pt.y - haloR, pt.x + haloR, pt.y + haloR);
                    canvas.drawBitmap(emberGlowBmp, null, tmpRect, spritePaint);

                    // Inner hot incandescent core
                    effectPaint.setColor(tempCol);
                    effectPaint.setAlpha(alpha);
                    canvas.drawCircle(pt.x, pt.y, Math.max(AndroidUtilities.dp(1.0f), sz * 0.56f), effectPaint);

                    if (life < 0.55f) {
                        effectPaint.setColor(0xFFFFF8D6);
                        effectPaint.setAlpha((int) (alpha * (1f - life / 0.55f)));
                        canvas.drawCircle(pt.x, pt.y, Math.max(0.8f, sz * 0.28f), effectPaint);
                    }
                    break;
                }
                default: { // Dots — subtle glowing dot
                    if (darkBg) {
                        spritePaint.setAlpha((int) (alpha * 0.45f));
                        tmpRect.set(pt.x - sz * 2.0f, pt.y - sz * 2.0f, pt.x + sz * 2.0f, pt.y + sz * 2.0f);
                        canvas.drawBitmap(pt.color == NothingTextAnimationController.getAccentColor() ? glyphHaloRedBmp : glyphHaloWhiteBmp, null, tmpRect, spritePaint);
                    }
                    effectPaint.setColor(pt.color);
                    effectPaint.setAlpha(alpha);
                    canvas.drawCircle(pt.x, pt.y, sz * 0.80f, effectPaint);
                    break;
                }
            }
        }
        spritePaint.setXfermode(null);

        hasActiveAnims = stillAnimating;
        if (stillAnimating) {
            host.postInvalidateOnAnimation();
        } else {
            lastFrameTimeMs = 0L;
        }
    }

    /**
     * Intercepts EditTextBoldCursor.drawCursor() to render spring-damped Smooth or Elastic Liquid Cursor.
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

        float headRate = 10f + (ctrl.cursorSpeed / 50f) * 28f;
        float tailRate = ctrl.liquidCursorEnabled ? headRate * 0.42f : headRate;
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

    private static synchronized void ensureSprites() {
        if (emberGlowBmp == null) {
            emberGlowBmp = makeRadialSprite(64,
                    new int[]{0xFFFFF8D6, 0xFFFFB733, 0xCCFF5E00, 0x55D71921, 0x00000000},
                    new float[]{0f, 0.16f, 0.38f, 0.68f, 1f});
        }
        if (glyphHaloWhiteBmp == null) {
            glyphHaloWhiteBmp = makeRadialSprite(64,
                    new int[]{0xEEFFFFFF, 0x88FFFFFF, 0x26FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.22f, 0.56f, 1f});
        }
        if (glyphHaloRedBmp == null) {
            glyphHaloRedBmp = makeRadialSprite(64,
                    new int[]{0xFFFF5A5F, 0x99D71921, 0x30D71921, 0x00D71921},
                    new float[]{0f, 0.24f, 0.58f, 1f});
        }
        if (sparkFlareBmp == null) {
            Bitmap b = Bitmap.createBitmap(96, 32, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            // Wide soft anamorphic horizontal streak
            p.setShader(new LinearGradient(0f, 16f, 96f, 16f,
                    new int[]{0x00FF7700, 0xAAFFD54F, 0xFFFFFFFF, 0xAAFFD54F, 0x00FF7700},
                    new float[]{0f, 0.28f, 0.5f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(2f, 11f, 94f, 21f), 5f, 5f, p);
            // Bright central pinpoint bloom
            p.setShader(new RadialGradient(48f, 16f, 15f,
                    new int[]{0xFFFFFFFF, 0xBBFFE082, 0x33FF6D00, 0x00000000},
                    new float[]{0f, 0.30f, 0.65f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(48f, 16f, 15f, p);
            sparkFlareBmp = b;
        }
    }

    private static Bitmap makeRadialSprite(int sz, int[] colors, float[] stops) {
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = sz * 0.5f;
        p.setShader(new RadialGradient(r, r, r, colors, stops, Shader.TileMode.CLAMP));
        c.drawCircle(r, r, r, p);
        return b;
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
        int variant;
        boolean isRed;
        char glyph;
        float x, y, px, py;
        float vx, vy;
        float size;
        float rot, vrot;
        float phase;
        int color;
        long birthMs;
        int lifeMs;
    }
}
