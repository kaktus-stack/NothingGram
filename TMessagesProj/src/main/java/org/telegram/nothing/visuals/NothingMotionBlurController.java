package org.telegram.nothing.visuals;

import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.ScrollView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.WeakHashMap;

/**
 * Native hardware-accelerated Motion Blur & Kinetic Stretch engine (Android 12+ / API 31+).
 * Uses smoothed scroll/swipe velocity, axis-directional RenderEffect blur, subtle axis stretch,
 * and strict zero-blur recovery on stop so idle text/UI stays razor-sharp without residual blur.
 */
public final class NothingMotionBlurController {

    public static final int MODE_DIRECTIONAL = 0;
    public static final int MODE_KINETIC_STRETCH = 1;
    public static final int MODE_SOFT_RADIAL = 2;

    private static final float MIN_ACTIVE_RADIUS = 0.85f;
    private static final WeakHashMap<View, BlurState> STATES = new WeakHashMap<>();
    private static final ThreadLocal<float[]> NATIVE_PARAMS = ThreadLocal.withInitial(() -> new float[6]);
    private static volatile boolean nativeAvailable = true;

    private static native void nativeComputeMotionBlur(
            float instVx,
            float instVy,
            float prevVx,
            float prevVy,
            float intensity,
            float stretchCfg,
            int mode,
            boolean isSwipe,
            boolean isPopupPulse,
            float minRadius,
            float[] outParams
    );

    private NothingMotionBlurController() {}

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 31;
    }

    public static void attachScrollView(ScrollView scrollView) {
        if (scrollView == null || !isSupported() || Build.VERSION.SDK_INT < 23) return;
        scrollView.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            if (!NothingVisualsConfig.isMotionBlurEnabled() || !NothingVisualsConfig.isMotionBlurScroll()) {
                View target = scrollView.getChildCount() > 0 ? scrollView.getChildAt(0) : scrollView;
                clearView(target);
                return;
            }
            View target = scrollView.getChildCount() > 0 ? scrollView.getChildAt(0) : scrollView;
            onMotionDelta(target, scrollX - oldScrollX, scrollY - oldScrollY, false);
        });
    }

    public static void onRecyclerScrollStateChanged(RecyclerView recyclerView, int newState) {
        if (recyclerView == null || !isSupported()) return;
        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
            BlurState state = getOrCreateState(recyclerView);
            state.forceClearing = true;
            scheduleDecay(recyclerView);
        }
    }

    public static void onMotionDeltaExternal(View view, int dx, int dy) {
        if (view == null || !isSupported()) return;
        if (!NothingVisualsConfig.isMotionBlurEnabled() || !NothingVisualsConfig.isMotionBlurScroll()) {
            clearView(view);
            return;
        }
        onMotionDelta(view, dx, dy, false);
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
        if (dx == 0) {
            BlurState state = getOrCreateState(targetView);
            state.forceClearing = true;
            scheduleDecay(targetView);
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
        final float maxBlur = Math.min(26f, NothingVisualsConfig.getMotionBlurIntensity() * 0.7f);
        if (maxBlur < MIN_ACTIVE_RADIUS) return;

        state.vx = 0f;
        state.vy = maxBlur;
        state.lastUpdateMs = SystemClock.uptimeMillis();
        state.isPopupPulse = true;
        state.forceClearing = false;
        applyEffect(contentView, state, 0f, maxBlur);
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

        // Normalize velocity to px per 16ms frame
        float normFactor = 16.0f / dt;
        float instVx = Math.abs(dx) * normFactor;
        float instVy = Math.abs(dy) * normFactor;

        // If movement is tiny slow creep at end of fling, don't reset decay timer
        if (instVx < 2.2f && instVy < 2.2f) {
            if (state.active) {
                scheduleDecay(view);
            }
            return;
        }

        state.lastUpdateMs = now;
        state.isPopupPulse = false;
        state.forceClearing = false;

        float intensity = NothingVisualsConfig.getMotionBlurIntensity();
        float stretchCfg = NothingVisualsConfig.getMotionBlurStretch();
        int mode = NothingVisualsConfig.getMotionBlurMode();
        float targetRx;
        float targetRy;

        if (nativeAvailable) {
            try {
                float[] out = NATIVE_PARAMS.get();
                nativeComputeMotionBlur(instVx, instVy, state.vx, state.vy, intensity, stretchCfg, mode, isSwipe, state.isPopupPulse, MIN_ACTIVE_RADIUS, out);
                state.vx = out[0];
                state.vy = out[1];
                targetRx = out[2];
                targetRy = out[3];
            } catch (UnsatisfiedLinkError ignored) {
                nativeAvailable = false;
                state.vx = state.vx * 0.45f + instVx * 0.55f;
                state.vy = state.vy * 0.45f + instVy * 0.55f;
                float speedX = Math.max(0f, state.vx - 2.2f);
                float speedY = Math.max(0f, state.vy - 2.2f);
                float divisor = isSwipe ? 30f : 34f;
                targetRx = Math.min(48f, (speedX / divisor) * intensity);
                targetRy = Math.min(48f, (speedY / divisor) * intensity);
                if (mode == MODE_SOFT_RADIAL) {
                    float maxR = Math.max(targetRx, targetRy);
                    targetRx = maxR * 0.72f;
                    targetRy = maxR * 0.72f;
                } else if (targetRx >= targetRy) {
                    targetRy = targetRy >= MIN_ACTIVE_RADIUS ? targetRy : 0f;
                } else {
                    targetRx = targetRx >= MIN_ACTIVE_RADIUS ? targetRx : 0f;
                }
            }
        } else {
            state.vx = state.vx * 0.45f + instVx * 0.55f;
            state.vy = state.vy * 0.45f + instVy * 0.55f;
            float speedX = Math.max(0f, state.vx - 2.2f);
            float speedY = Math.max(0f, state.vy - 2.2f);
            float divisor = isSwipe ? 30f : 34f;
            targetRx = Math.min(48f, (speedX / divisor) * intensity);
            targetRy = Math.min(48f, (speedY / divisor) * intensity);
            if (mode == MODE_SOFT_RADIAL) {
                float maxR = Math.max(targetRx, targetRy);
                targetRx = maxR * 0.72f;
                targetRy = maxR * 0.72f;
            } else if (targetRx >= targetRy) {
                targetRy = targetRy >= MIN_ACTIVE_RADIUS ? targetRy : 0f;
            } else {
                targetRx = targetRx >= MIN_ACTIVE_RADIUS ? targetRx : 0f;
            }
        }

        if (targetRx < MIN_ACTIVE_RADIUS && targetRy < MIN_ACTIVE_RADIUS) {
            if (state.active) {
                scheduleDecay(view);
            }
            return;
        }

        applyEffect(view, state, targetRx, targetRy);
        scheduleDecay(view);
    }

    private static void applyEffect(View view, BlurState state, float rx, float ry) {
        if (Build.VERSION.SDK_INT < 31) return;

        float clampedRx = Math.max(0f, Math.min(48f, rx));
        float clampedRy = Math.max(0f, Math.min(48f, ry));

        if (clampedRx < MIN_ACTIVE_RADIUS && clampedRy < MIN_ACTIVE_RADIUS) {
            clearViewInternal(view, state);
            return;
        }

        float safeRx = clampedRx >= MIN_ACTIVE_RADIUS ? clampedRx : 0f;
        float safeRy = clampedRy >= MIN_ACTIVE_RADIUS ? clampedRy : 0f;

        // Throttle redundant RenderEffect updates when radius delta is imperceptible
        if (!state.active || Math.abs(safeRx - state.lastRx) >= 0.5f || Math.abs(safeRy - state.lastRy) >= 0.5f) {
            try {
                view.setRenderEffect(RenderEffect.createBlurEffect(safeRx, safeRy, Shader.TileMode.CLAMP));
                state.lastRx = safeRx;
                state.lastRy = safeRy;
                state.active = true;
            } catch (Throwable ignored) {
                return;
            }
        }

        // Kinetic stretch along active motion axis
        float stretchCfg = NothingVisualsConfig.getMotionBlurStretch();
        int mode = NothingVisualsConfig.getMotionBlurMode();
        if (stretchCfg > 0.02f && mode != MODE_SOFT_RADIAL && !state.isPopupPulse) {
            float sx = 1f + Math.min(0.045f, (safeRx / 48f) * 0.018f * stretchCfg);
            float sy = 1f + Math.min(0.045f, (safeRy / 48f) * 0.018f * stretchCfg);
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
                if (state.forceClearing || idleMs > 22L) {
                    float factor = state.forceClearing ? 0.45f : (state.isPopupPulse ? 0.62f : 0.60f);
                    state.vx *= factor;
                    state.vy *= factor;
                    float nextRx = state.lastRx * factor;
                    float nextRy = state.lastRy * factor;
                    if (nextRx < MIN_ACTIVE_RADIUS && nextRy < MIN_ACTIVE_RADIUS) {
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
            boolean needInvalidate = false;
            try {
                if (state == null || state.active) {
                    view.setRenderEffect(null);
                    needInvalidate = true;
                }
                if (state == null || state.lastScaleX != 1f || view.getScaleX() != 1f) {
                    view.setScaleX(1f);
                    needInvalidate = true;
                }
                if (state == null || state.lastScaleY != 1f || view.getScaleY() != 1f) {
                    view.setScaleY(1f);
                    needInvalidate = true;
                }
                if (needInvalidate) {
                    view.invalidate();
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
            state.forceClearing = false;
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
        boolean forceClearing;
        boolean decayScheduled;
    }
}
