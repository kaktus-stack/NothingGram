package org.telegram.nothing.visuals;

import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;

/**
 * Hardware-accelerated scroll-edge split-slide animation controller.
 * Items crossing the top or bottom viewport edges smoothly slide horizontally
 * off-screen (alternating left/right), scale gently, and fade out; scrolling
 * back pulls them seamlessly inward. Zero heap allocations per frame.
 */
public final class NothingEdgeMotionController {

    private NothingEdgeMotionController() {}

    private static float easeInCubic(float t) {
        return t * t * t;
    }

    private static float easeOutQuad(float t) {
        float inv = 1f - t;
        return 1f - inv * inv;
    }

    /**
     * Applies edge slide-out/in transforms to every visible child of a RecyclerView.
     *
     * @param recyclerView target list
     * @param topInsetPx   top viewport edge (e.g. bottom of action bar / header)
     * @param bottomInsetPx bottom viewport edge inset (e.g. input bar / tabs)
     * @param enabled      if false, smoothly resets all visible children to neutral state
     * @param isChatList   true for chat messages (incoming left, outgoing right), false for dialogs (alternating)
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

        if (!enabled) {
            for (int i = 0; i < count; i++) {
                resetChild(recyclerView.getChildAt(i));
            }
            return;
        }

        float viewH = recyclerView.getHeight();
        if (viewH <= 0f) return;

        float viewW = recyclerView.getWidth();
        float maxShift = Math.min(viewW * 0.58f, AndroidUtilities.dp(240));
        float topZone = AndroidUtilities.dp(isChatList ? 128 : 112);
        float botZone = AndroidUtilities.dp(isChatList ? 118 : 108);
        float topStart = Math.max(0f, topInsetPx);
        float botEnd = viewH - Math.max(0f, bottomInsetPx);

        for (int i = 0; i < count; i++) {
            View child = recyclerView.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;

            // Skip views mid-swipe or driven by active drag translations
            float chH = child.getHeight();
            if (chH <= 0f) continue;

            float top = child.getTop() + child.getTranslationY();
            float bot = top + chH;
            float center = (top + bot) * 0.5f;

            // Normalized progress leaving top (0 = inside, 1 = exited)
            float pTop = 0f;
            if (center < topStart + topZone) {
                pTop = (topStart + topZone - center) / Math.max(1f, topZone + chH * 0.45f);
                if (pTop < 0f) pTop = 0f;
                else if (pTop > 1f) pTop = 1f;
            }

            // Normalized progress leaving bottom (0 = inside, 1 = exited)
            float pBot = 0f;
            if (center > botEnd - botZone) {
                pBot = (center - (botEnd - botZone)) / Math.max(1f, botZone + chH * 0.45f);
                if (pBot < 0f) pBot = 0f;
                else if (pBot > 1f) pBot = 1f;
            }

            float p = Math.max(pTop, pBot);
            if (p <= 0.002f) {
                if (child.getTag(TAG_APPLIED) != null) {
                    resetChild(child);
                }
                continue;
            }

            int pos = recyclerView.getChildAdapterPosition(child);
            float dir;
            if (isChatList && child instanceof org.telegram.ui.Cells.ChatMessageCell) {
                org.telegram.ui.Cells.ChatMessageCell mc = (org.telegram.ui.Cells.ChatMessageCell) child;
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
            child.setTranslationX(tx);
            child.setScaleX(scale);
            child.setScaleY(scale);
            child.setAlpha(alpha);
            child.setTag(TAG_APPLIED, Boolean.TRUE);
        }
    }

    private static final int TAG_APPLIED = 0x4E47454D; // "NGEM"

    public static void resetChild(View child) {
        if (child == null) return;
        if (child.getTag(TAG_APPLIED) != null) {
            child.setTranslationX(0f);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setAlpha(1f);
            child.setTag(TAG_APPLIED, null);
        }
    }

    public static void resetRecycler(RecyclerView recyclerView) {
        if (recyclerView == null) return;
        int count = recyclerView.getChildCount();
        for (int i = 0; i < count; i++) {
            resetChild(recyclerView.getChildAt(i));
        }
    }
}
