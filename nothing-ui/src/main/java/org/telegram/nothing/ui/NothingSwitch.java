package org.telegram.nothing.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

/**
 * Authentic Nothing OS pill toggle switch.
 * Off: dark AMOLED track with crisp subtle border and off-white dot.
 * On: signature Nothing Red (#D71921) track with pure white dot.
 */
public class NothingSwitch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(NothingSwitch view, boolean isChecked);
    }

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();

    private boolean checked;
    private float progress;
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;

    private static final int TRACK_OFF_DARK = 0xFF161618;
    private static final int TRACK_OFF_LIGHT = 0xFFD9D9E0;
    private static final int TRACK_ON = NothingTheme.COLOR_NOTHING_RED;
    private static final int STROKE_OFF_DARK = 0xFF444448;
    private static final int STROKE_OFF_LIGHT = 0xFFB8B8C2;
    private static final int STROKE_ON = NothingTheme.COLOR_NOTHING_RED;
    private static final int THUMB_OFF_DARK = 0xFFC7C7CC;
    private static final int THUMB_OFF_LIGHT = 0xFFFFFFFF;
    private static final int THUMB_ON = 0xFFFFFFFF;

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    public NothingSwitch(Context context) {
        super(context);
        trackPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(1.4f));
        thumbPaint.setStyle(Paint.Style.FILL);
        setClickable(true);
        setFocusable(true);
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean checked, boolean animated) {
        if (this.checked == checked && (!animated || animator == null)) {
            this.progress = checked ? 1f : 0f;
            invalidate();
            return;
        }
        this.checked = checked;
        float target = checked ? 1f : 0f;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (animated && isAttachedToWindow()) {
            animator = ValueAnimator.ofFloat(progress, target);
            animator.setDuration(190);
            animator.setInterpolator(new DecelerateInterpolator(1.6f));
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            progress = target;
            invalidate();
        }
    }

    @Override
    public boolean performClick() {
        boolean next = !checked;
        setChecked(next, true);
        try {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        } catch (Throwable ignore) {}
        if (listener != null) {
            listener.onCheckedChanged(this, next);
        }
        return true;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = Math.round(dp(48));
        int h = Math.round(dp(28));
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        float pad = dp(1.5f);
        float drawW = dp(46);
        float drawH = dp(26);
        float left = (w - drawW) / 2f + pad;
        float top = (h - drawH) / 2f + pad;
        float right = left + drawW - pad * 2f;
        float bottom = top + drawH - pad * 2f;
        float radius = (bottom - top) / 2f;

        final boolean dark = NothingTheme.isDarkMode();
        trackRect.set(left, top, right, bottom);
        trackPaint.setColor(ColorUtils.blendARGB(dark ? TRACK_OFF_DARK : TRACK_OFF_LIGHT, TRACK_ON, progress));
        strokePaint.setColor(ColorUtils.blendARGB(dark ? STROKE_OFF_DARK : STROKE_OFF_LIGHT, STROKE_ON, progress));

        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);
        canvas.drawRoundRect(trackRect, radius, radius, strokePaint);

        float thumbRadiusOff = dp(7.5f);
        float thumbRadiusOn = dp(9.0f);
        float r = thumbRadiusOff + (thumbRadiusOn - thumbRadiusOff) * progress;

        float startX = left + radius;
        float endX = right - radius;
        float cx = startX + (endX - startX) * progress;
        float cy = (top + bottom) / 2f;

        thumbPaint.setColor(ColorUtils.blendARGB(dark ? THUMB_OFF_DARK : THUMB_OFF_LIGHT, THUMB_ON, progress));
        canvas.drawCircle(cx, cy, r, thumbPaint);
    }
}
