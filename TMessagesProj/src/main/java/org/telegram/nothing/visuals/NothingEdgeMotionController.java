package org.telegram.nothing.visuals;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Cells.DialogCell;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Hardware-accelerated scroll-edge split-slide animation controller.
 * - Uses pure RenderNode translation on DialogCell (setEdgeTranslationX) so swipe-to-archive/mute
 *   backgrounds never appear and hidden archive clipping stays intact like stock Telegram.
 * - Skips hidden archive rows completely.
 * - Smoothly damps top/bottom edge motion to 0 at list boundaries and settles all visible rows
 *   straight back to tx=0, scale=1, alpha=1 on SCROLL_STATE_IDLE so fast flings never leave
 *   crooked rows behind.
 * - Preserves subtle tactile haptic ticks when rows cross the edge threshold during scrolling.
 */
public final class NothingEdgeMotionController {

    private static final int TAG_APPLIED = 0x4E47454D;        // "NGEM"
    private static final int TAG_HAPTIC_CROSSED = 0x4E474548; // "NGEH"
    private static final int TAG_SETTLE_ANIM = 0x4E474553;    // "NGES"
    private static final int TAG_WATCHDOG = 0x4E474557;       // "NGEW"
    private static final float HAPTIC_ENTER_THRESHOLD = 0.42f;
    private static final float HAPTIC_RESET_THRESHOLD = 0.28f;
    private static final long HAPTIC_COOLDOWN_MS = 65L;
    private static final DecelerateInterpolator SETTLE_EASE = new DecelerateInterpolator(1.6f);

    private static long lastHapticUptimeMs = 0L;

    private NothingEdgeMotionController() {}

    private static float easeInCubic(float t) {
        return t * t * t;
    }

    private static float easeOutQuad(float t) {
        float inv = 1f - t;
        return 1f - inv * inv;
    }

    private static float getEdgeTx(View child) {
        if (child instanceof DialogCell) {
            return ((DialogCell) child).getEdgeTranslationX();
        }
        return child.getTranslationX();
    }

    private static void applyTx(View child, float tx) {
        if (child instanceof DialogCell) {
            ((DialogCell) child).setEdgeTranslationX(tx);
        } else {
            child.setTranslationX(tx);
        }
    }

    private static void cancelSettle(View child) {
        if (child == null) return;
        Object tag = child.getTag(TAG_SETTLE_ANIM);
        if (tag instanceof ValueAnimator) {
            child.setTag(TAG_SETTLE_ANIM, null);
            ((ValueAnimator) tag).cancel();
        }
    }

    private static boolean isDirty(View child) {
        return child.getTag(TAG_APPLIED) != null
                || getEdgeTx(child) != 0f
                || child.getScaleX() != 1f
                || child.getScaleY() != 1f
                || child.getAlpha() != 1f;
    }

    /**
     * Applies edge slide-out/in transforms to every visible child of a RecyclerView.
     */
    public static void applyToRecycler(
            RecyclerView recyclerView,
            float topInsetPx,
            float bottomInsetPx,
            boolean enabled,
            boolean isChatList
    ) {
        if (recyclerView == null) return;
        int count = recyclerView.getChildCount();
        if (count == 0) return;

        if (!enabled
                || recyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE
                || recyclerView.getWindowVisibility() != View.VISIBLE
                || !recyclerView.isShown()) {
            resetRecycler(recyclerView);
            return;
        }

        float viewH = recyclerView.getHeight();
        if (viewH <= 0f) return;

        float viewW = recyclerView.getWidth();
        float maxShift = Math.min(viewW * 0.56f, AndroidUtilities.dp(220));
        float topZone = AndroidUtilities.dp(isChatList ? 102 : 88);
        float botZone = AndroidUtilities.dp(isChatList ? 94 : 84);
        float topStart = Math.max(0f, topInsetPx);
        float botEnd = viewH - Math.max(0f, bottomInsetPx);

        boolean canUp = recyclerView.canScrollVertically(-1);
        boolean canDown = recyclerView.canScrollVertically(1);

        float topFactor = canUp ? 1f : 0f;
        float botFactor = canDown ? 1f : 0f;

        RecyclerView.LayoutManager lm = recyclerView.getLayoutManager();
        RecyclerView.Adapter<?> adapter = recyclerView.getAdapter();
        if (lm instanceof LinearLayoutManager && adapter != null && adapter.getItemCount() > 0) {
            LinearLayoutManager llm = (LinearLayoutManager) lm;
            int itemCount = adapter.getItemCount();
            boolean reversed = llm.getReverseLayout();

            if (canUp) {
                int topPos = reversed ? itemCount - 1 : 0;
                View topBoundary = llm.findViewByPosition(topPos);
                if (!isChatList && topBoundary instanceof DialogCell && ((DialogCell) topBoundary).isHiddenArchiveRow() && topPos + 1 < itemCount) {
                    topBoundary = llm.findViewByPosition(topPos + 1);
                }
                if (topBoundary != null) {
                    float distTop = Math.max(0f, topStart - (topBoundary.getTop() + topBoundary.getTranslationY()));
                    topFactor = Math.max(0f, Math.min(1f, distTop / Math.max(1f, topZone)));
                }
            }

            if (canDown) {
                int botPos = reversed ? 0 : itemCount - 1;
                View botBoundary = llm.findViewByPosition(botPos);
                if (botBoundary != null) {
                    float distBot = Math.max(0f, (botBoundary.getBottom() + botBoundary.getTranslationY()) - botEnd);
                    botFactor = Math.max(0f, Math.min(1f, distBot / Math.max(1f, botZone)));
                }
            }
        }

        boolean allowHaptic = recyclerView.getScrollState() != RecyclerView.SCROLL_STATE_IDLE
                && !NekoConfig.disableVibration.Bool();
        boolean triggeredHapticThisFrame = false;
        boolean shiftedAny = false;

        for (int i = 0; i < count; i++) {
            View child = recyclerView.getChildAt(i);
            if (child == null) continue;
            if (child.getVisibility() != View.VISIBLE) {
                resetChild(child);
                continue;
            }

            cancelSettle(child);

            // Never shift hidden archive row or a row actively being swiped by the user
            if (child instanceof DialogCell) {
                DialogCell dc = (DialogCell) child;
                if (dc.isHiddenArchiveRow() || dc.getTranslationX() != 0f) {
                    if (isDirty(child)) {
                        resetChild(child);
                    }
                    continue;
                }
            }

            float chH = child.getHeight();
            if (chH <= 0f) continue;

            float top = child.getTop() + child.getTranslationY();
            float bot = top + chH;
            float center = (top + bot) * 0.5f;

            // Normalized progress leaving top (0 = inside, 1 = exited), damped cleanly at top edge
            float pTop = 0f;
            if (topFactor > 0.01f && center < topStart + topZone) {
                pTop = (topStart + topZone - center) / Math.max(1f, topZone + chH * 0.45f);
                if (pTop < 0f) pTop = 0f;
                else if (pTop > 1f) pTop = 1f;
                pTop *= topFactor;
            }

            // Normalized progress leaving bottom (0 = inside, 1 = exited), damped cleanly at bottom edge
            float pBot = 0f;
            if (botFactor > 0.01f && center > botEnd - botZone) {
                pBot = (center - (botEnd - botZone)) / Math.max(1f, botZone + chH * 0.45f);
                if (pBot < 0f) pBot = 0f;
                else if (pBot > 1f) pBot = 1f;
                pBot *= botFactor;
            }

            float p = Math.max(pTop, pBot);

            // Subtle tactile tick when a row crosses the edge threshold during scroll
            boolean wasCrossed = child.getTag(TAG_HAPTIC_CROSSED) != null;
            if (p >= HAPTIC_ENTER_THRESHOLD) {
                if (!wasCrossed) {
                    child.setTag(TAG_HAPTIC_CROSSED, Boolean.TRUE);
                    if (allowHaptic && !triggeredHapticThisFrame) {
                        long now = SystemClock.uptimeMillis();
                        if (now - lastHapticUptimeMs >= HAPTIC_COOLDOWN_MS) {
                            lastHapticUptimeMs = now;
                            triggeredHapticThisFrame = true;
                            try {
                                recyclerView.performHapticFeedback(
                                        HapticFeedbackConstants.KEYBOARD_TAP,
                                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                                );
                            } catch (Exception ignore) {}
                        }
                    }
                }
            } else if (wasCrossed && p <= HAPTIC_RESET_THRESHOLD) {
                child.setTag(TAG_HAPTIC_CROSSED, null);
            }

            if (p <= 0.002f) {
                if (isDirty(child)) {
                    resetChild(child);
                }
                continue;
            }

            int pos = recyclerView.getChildAdapterPosition(child);
            float dir;
            if (isChatList && child instanceof ChatMessageCell) {
                ChatMessageCell mc = (ChatMessageCell) child;
                dir = mc.getMessageObject() != null && mc.getMessageObject().isOutOwner() ? 1f : -1f;
            } else {
                dir = (pos & 1) == 0 ? -1f : 1f;
            }

            float eased = easeInCubic(p) * 0.65f + p * 0.35f;
            float tx = dir * maxShift * eased;
            float scale = 1f - 0.10f * easeOutQuad(p);
            float alpha = Math.max(0.08f, 1f - p * 0.88f);

            child.setPivotX(dir > 0f ? child.getWidth() * 0.85f : child.getWidth() * 0.15f);
            child.setPivotY(chH * 0.5f);
            applyTx(child, tx);
            child.setScaleX(scale);
            child.setScaleY(scale);
            child.setAlpha(alpha);
            child.setTag(TAG_APPLIED, Boolean.TRUE);
            shiftedAny = true;
        }

        if (shiftedAny) {
            Object existing = recyclerView.getTag(TAG_WATCHDOG);
            Runnable watchdog;
            if (existing instanceof Runnable) {
                watchdog = (Runnable) existing;
                recyclerView.removeCallbacks(watchdog);
            } else {
                final Runnable[] self = new Runnable[1];
                self[0] = () -> {
                    if (!recyclerView.isAttachedToWindow()
                            || recyclerView.getWindowVisibility() != View.VISIBLE
                            || recyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                        resetRecycler(recyclerView);
                    } else {
                        recyclerView.postDelayed(self[0], 140L);
                    }
                };
                watchdog = self[0];
                recyclerView.setTag(TAG_WATCHDOG, watchdog);
            }
            recyclerView.postDelayed(watchdog, 200L);
        }
    }

    /**
     * Smoothly snaps every visible row back to neutral (tx=0, scale=1, alpha=1) when scrolling
     * comes to rest, eliminating crooked leftover rows after fast flings.
     */
    public static void settleRecycler(RecyclerView recyclerView) {
        if (recyclerView == null) return;
        if (recyclerView.getWindowVisibility() != View.VISIBLE
                || !recyclerView.isShown()
                || !ValueAnimator.areAnimatorsEnabled()) {
            resetRecycler(recyclerView);
            return;
        }
        Object existing = recyclerView.getTag(TAG_WATCHDOG);
        if (existing instanceof Runnable) {
            recyclerView.removeCallbacks((Runnable) existing);
        }
        int count = recyclerView.getChildCount();
        for (int i = 0; i < count; i++) {
            final View child = recyclerView.getChildAt(i);
            if (child == null) continue;
            cancelSettle(child);
            child.setTag(TAG_HAPTIC_CROSSED, null);

            if (child instanceof DialogCell && ((DialogCell) child).getTranslationX() != 0f) {
                // Active manual swipe-to-archive/mute — leave swipe translation untouched
                continue;
            }

            final float startTx = getEdgeTx(child);
            final float startScaleX = child.getScaleX();
            final float startScaleY = child.getScaleY();
            final float startAlpha = child.getAlpha();

            if (Math.abs(startTx) < 0.5f
                    && Math.abs(startScaleX - 1f) < 0.004f
                    && Math.abs(startScaleY - 1f) < 0.004f
                    && Math.abs(startAlpha - 1f) < 0.004f) {
                resetChild(child);
                continue;
            }

            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(165L);
            anim.setInterpolator(SETTLE_EASE);
            anim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                float inv = 1f - f;
                applyTx(child, startTx * inv);
                child.setScaleX(startScaleX + (1f - startScaleX) * f);
                child.setScaleY(startScaleY + (1f - startScaleY) * f);
                child.setAlpha(startAlpha + (1f - startAlpha) * f);
            });
            anim.addListener(new AnimatorListenerAdapter() {
                private boolean cancelled = false;

                @Override
                public void onAnimationCancel(Animator animation) {
                    cancelled = true;
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    if (child.getTag(TAG_SETTLE_ANIM) == anim) {
                        child.setTag(TAG_SETTLE_ANIM, null);
                    }
                    if (!cancelled) {
                        applyTx(child, 0f);
                        child.setScaleX(1f);
                        child.setScaleY(1f);
                        child.setAlpha(1f);
                        child.setTag(TAG_APPLIED, null);
                    }
                }
            });
            child.setTag(TAG_SETTLE_ANIM, anim);
            anim.start();
        }
    }

    public static void resetChild(View child) {
        if (child == null) return;
        cancelSettle(child);
        if (isDirty(child)) {
            applyTx(child, 0f);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setAlpha(1f);
            child.setTag(TAG_APPLIED, null);
            child.invalidate();
        }
        if (child.getTag(TAG_HAPTIC_CROSSED) != null) {
            child.setTag(TAG_HAPTIC_CROSSED, null);
        }
    }

    public static void resetRecycler(RecyclerView recyclerView) {
        if (recyclerView == null) return;
        Object existing = recyclerView.getTag(TAG_WATCHDOG);
        if (existing instanceof Runnable) {
            recyclerView.removeCallbacks((Runnable) existing);
        }
        int count = recyclerView.getChildCount();
        for (int i = 0; i < count; i++) {
            resetChild(recyclerView.getChildAt(i));
        }
    }
}
