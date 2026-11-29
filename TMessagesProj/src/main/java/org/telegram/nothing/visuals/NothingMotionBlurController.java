package org.telegram.nothing.visuals;

import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import java.util.WeakHashMap;

/**
 * Native hardware-accelerated Motion Blur & Kinetic Stretch engine (Android 12+ / API 31+).
 * Uses smoothed scroll/swipe velocity, axis-directional RenderEffect blur, subtle axis stretch,
 * and automatic frame-paced decay to crisp zero so idle UI stays sharp without GPU overhead.
 */
public final class NothingMotionBlurController {

    public static final int MODE_DIRECTIONAL = 0;
    public static final int MODE_KINETIC_STRETCH = 1;
    public static final int MODE_SOFT_RADIAL = 2;

    private static final WeakHashMap<View, BlurState> STATES = new WeakHashMap<>();

    private NothingMotionBlurController() {}

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 31;
    }

    public static void onRecyclerScrollStateChanged(RecyclerView recyclerView, int newState) {
        if (recyclerView == null || !isSupported()) return;
        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
            scheduleDecay(recyclerView);
        }
    }

    public static void onRecyclerScrolled(RecyclerView recyclerView, int dx, int dy) {
        if (recyclerView == null || !isSupported()) return;
        if (!NothingVisualsConfig.isMotionBlurEnabled() || !NothingVisualsConfig.isMotionBlurScroll()) {
            clearView(recyclerView);
            return;
        }
        onMotionDelta(recyclerView, dx, dy, false);
    }

    public static void onPagerSwiped(View targetView, int dx) {
        if (targetView == null || !isSupported()) return;
        if (!NothingVisualsConfig.isMotionBlurEnabled() || !NothingVisualsConfig.isMotionBlurSwipe()) {
            clearView(targetView);
            return;
        }
        onMotionDelta(targetView, dx, 0, true);
    }

    public static void onPopupOpening(View contentView) {
        if (contentView == null || !isSupported()) return;
        if (!NothingVisualsConfig.isMotionBlurEnabled() || !NothingVisualsConfig.isMotionBlurMenu()) {
            return;
        }
        final BlurState state = getOrCreateState(contentView);
        final float maxBlur = Math.min(28f, NothingVisualsConfig.getMotionBlurIntensity() * 0.72f);
        if (maxBlur < 0.8f) return;

        state.vx = 0f;
        state.vy = maxBlur;
        state.lastUpdateMs = SystemClock.uptimeMillis();
        state.isPopupPulse = true;
        applyEffect(contentView, state, 0.8f, maxBlur);
        scheduleDecay(contentView);
    }

    public static synchronized void clearAll() {
        if (!isSupported()) return;
        for (View v : STATES.keySet().toArray(new View[0])) {
            if (v != null) {
                clearViewInternal(v, STATES.get(v));
            }
        }
        STATES.clear();
    }

    public static synchronized void clearView(View view) {
        if (view == null || !isSupported()) return;
        BlurState state = STATES.get(view);
        clearViewInternal(view, state);
    }

    private static synchronized BlurState getOrCreateState(View view) {
        BlurState state = STATES.get(view);
        if (state == null) {
            state = new BlurState();
            STATES.put(view, state);
        }
        return state;
    }

    private static void onMotionDelta(View view, int dx, int dy, boolean isSwipe) {
        if (dx == 0 && dy == 0) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        BlurState state = getOrCreateState(view);
        long dt = state.lastUpdateMs == 0L ? 16L : Math.max(4L, Math.min(80L, now - state.lastUpdateMs));
        state.lastUpdateMs = now;
        state.isPopupPulse = false;

        // Normalize velocity to px per 16ms frame
        float normFactor = 16.0f / dt;
        float instVx = Math.abs(dx) * normFactor;
        float instVy = Math.abs(dy) * normFactor;

        // Smooth velocity via EMA to prevent micro-jitter blur spikes
        state.vx = state.vx * 0.48f + instVx * 0.52f;
        state.vy = state.vy * 0.48f + instVy * 0.52f;

        float intensity = NothingVisualsConfig.getMotionBlurIntensity();
        // Map frame velocity (roughly 2..140 px/frame) into perceptual blur radius
        float speedX = Math.max(0f, state.vx - 2.5f);
        float speedY = Math.max(0f, state.vy - 2.5f);
        float divisor = isSwipe ? 38f : 44f;

        float targetRx = Math.min(48f, (speedX / divisor) * intensity);
        float targetRy = Math.min(48f, (speedY / divisor) * intensity);

        int mode = NothingVisualsConfig.getMotionBlurMode();
        if (mode == MODE_SOFT_RADIAL) {
            float maxR = Math.max(targetRx, targetRy);
            targetRx = maxR * 0.72f;
            targetRy = maxR * 0.72f;
        } else {
            // Directional: preserve slight cross-axis softness so text stays readable in motion
            if (targetRx >= targetRy) {
                targetRy = Math.max(targetRy, targetRx * 0.14f);
            } else {
                targetRx = Math.max(targetRx, targetRy * 0.14f);
            }
        }

        if (targetRx < 0.45f && targetRy < 0.45f) {
            scheduleDecay(view);
            return;
        }

        applyEffect(view, state, targetRx, targetRy);
        scheduleDecay(view);
    }

    private static void applyEffect(View view, BlurState state, float rx, float ry) {
        if (Build.VERSION.SDK_INT < 31) return;

        float clampedRx = Math.max(0f, Math.min(48f, rx));
        float clampedRy = Math.max(0f, Math.min(48f, ry));

        if (clampedRx < 0.35f && clampedRy < 0.35f) {
            clearViewInternal(view, state);
            return;
        }

        // Throttle redundant RenderEffect updates when radius delta is imperceptible
        if (!state.active || Math.abs(clampedRx - state.lastRx) >= 0.45f || Math.abs(clampedRy - state.lastRy) >= 0.45f) {
            try {
                // RenderEffect requires > 0 radius when creating blur; 0.01f acts as zero on minor axis
                float safeRx = Math.max(0.01f, clampedRx);
                float safeRy = Math.max(0.01f, clampedRy);
                view.setRenderEffect(RenderEffect.createBlurEffect(safeRx, safeRy, Shader.TileMode.CLAMP));
                state.lastRx = clampedRx;
                state.lastRy = clampedRy;
                state.active = true;
            } catch (Throwable ignored) {
                return;
            }
        }

        // Kinetic stretch along motion axis (Mode 1 or Mode 0 with stretch > 0)
        float stretchCfg = NothingVisualsConfig.getMotionBlurStretch();
        int mode = NothingVisualsConfig.getMotionBlurMode();
        if (stretchCfg > 0.02f && mode != MODE_SOFT_RADIAL && !state.isPopupPulse) {
            float sx = 1f + Math.min(0.045f, (clampedRx / 48f) * 0.018f * stretchCfg);
            float sy = 1f + Math.min(0.045f, (clampedRy / 48f) * 0.018f * stretchCfg);
            if (Math.abs(sx - state.lastScaleX) >= 0.002f || Math.abs(sy - state.lastScaleY) >= 0.002f) {
                view.setScaleX(sx);
                view.setScaleY(sy);
                state.lastScaleX = sx;
                state.lastScaleY = sy;
            }
        } else if (state.lastScaleX != 1f || state.lastScaleY != 1f) {
            view.setScaleX(1f);
            view.setScaleY(1f);
            state.lastScaleX = 1f;
            state.lastScaleY = 1f;
        }
    }

    private static void scheduleDecay(View view) {
        final BlurState state = getOrCreateState(view);
        if (state.decayScheduled) {
            return;
        }
        state.decayScheduled = true;
        view.postOnAnimation(new Runnable() {
            @Override
            public void run() {
                if (!view.isAttachedToWindow() || !NothingVisualsConfig.isMotionBlurEnabled()) {
                    state.decayScheduled = false;
                    clearViewInternal(view, state);
                    return;
                }
                long idleMs = SystemClock.uptimeMillis() - state.lastUpdateMs;
                if (idleMs > 28L) {
                    float factor = state.isPopupPulse ? 0.68f : 0.72f;
                    state.vx *= factor;
                    state.vy *= factor;
                    float nextRx = state.lastRx * factor;
                    float nextRy = state.lastRy * factor;
                    if (nextRx < 0.35f && nextRy < 0.35f && state.vx < 1.5f && state.vy < 1.5f) {
                        state.decayScheduled = false;
                        clearViewInternal(view, state);
                        return;
                    }
                    applyEffect(view, state, nextRx, nextRy);
                }
                view.postOnAnimation(this);
            }
        });
    }

    private static void clearViewInternal(View view, BlurState state) {
        if (view != null && Build.VERSION.SDK_INT >= 31) {
            try {
                if (state == null || state.active) {
                    view.setRenderEffect(null);
                }
                if (state == null || state.lastScaleX != 1f) {
                    view.setScaleX(1f);
                }
                if (state == null || state.lastScaleY != 1f) {
                    view.setScaleY(1f);
                }
            } catch (Throwable ignored) {}
        }
        if (state != null) {
            state.vx = 0f;
            state.vy = 0f;
            state.lastRx = 0f;
            state.lastRy = 0f;
            state.lastScaleX = 1f;
            state.lastScaleY = 1f;
            state.active = false;
            state.isPopupPulse = false;
            state.decayScheduled = false;
        }
    }

    private static final class BlurState {
        float vx;
        float vy;
        float lastRx;
        float lastRy;
        float lastScaleX = 1f;
        float lastScaleY = 1f;
        long lastUpdateMs;
        boolean active;
        boolean isPopupPulse;
        boolean decayScheduled;
    }
}
