package org.telegram.nothing.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Custom unread counter badge inspired by Nothing Phone notification dots.
 * Renders in Nothing Red with NDot matrix numbers.
 */
public class NothingBadgeDrawable extends Drawable {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String countText = "0";

    public NothingBadgeDrawable() {
        bgPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
        bgPaint.setStyle(Paint.Style.FILL);

        textPaint.setColor(NothingTheme.COLOR_PURE_WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(NothingTheme.getNdotFont());
        textPaint.setTextSize(32f);
    }

    public void setCount(int count) {
        this.countText = count > 999 ? "999+" : String.valueOf(count);
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        float cx = bounds.exactCenterX();
        float cy = bounds.exactCenterY();
        float radius = Math.min(bounds.width(), bounds.height()) / 2f;

        // 1. Draw signature red circle
        canvas.drawCircle(cx, cy, radius, bgPaint);

        // 2. Draw NDot matrix number centered
        float textY = cy - ((textPaint.descent() + textPaint.ascent()) / 2);
        canvas.drawText(countText, cx, textY, textPaint);
    }

    @Override
    public void setAlpha(int alpha) {
        bgPaint.setAlpha(alpha);
        textPaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        bgPaint.setColorFilter(colorFilter);
        textPaint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
