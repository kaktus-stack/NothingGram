package org.telegram.nothing.gifts;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.List;

/**
 * Static 3-column collectible gifts grid plate inside ProfileActivity
 * (no horizontal scrolling list jitter — fixed crisp tile layout).
 */
public class NothingGiftsPlateView extends LinearLayout {

    private static final int COLUMNS = 3;

    private final TextView headerTv;
    private final TextView countTv;
    private final LinearLayout grid;

    public NothingGiftsPlateView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        headerTv = new TextView(context);
        headerTv.setText(NothingLocale.tr("NOTHINGGRAM GIFTS", "ПОДАРКИ NOTHINGGRAM"));
        headerTv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        headerTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        headerTv.setTypeface(NothingTheme.getNdotFont());
        header.addView(headerTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        countTv = new TextView(context);
        countTv.setTextColor(NothingTheme.textMuted());
        countTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        countTv.setTypeface(Typeface.MONOSPACE);
        header.addView(countTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        grid = new LinearLayout(context);
        grid.setOrientation(VERTICAL);
        addView(grid, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    public void bind(long userId, List<NothingGift> gifts, Runnable onChanged) {
        setBackgroundColor(NothingTheme.isDarkMode() ? 0xFF000000 : NothingTheme.card());
        headerTv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        countTv.setTextColor(NothingTheme.textMuted());
        countTv.setText(gifts != null ? String.valueOf(gifts.size()) : "0");

        grid.removeAllViews();
        if (gifts == null || gifts.isEmpty()) {
            return;
        }
        Context ctx = getContext();
        boolean canEquip = NothingGiftManager.isSelfUser(userId);
        int total = gifts.size();
        int rows = (total + COLUMNS - 1) / COLUMNS;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(HORIZONTAL);
            for (int c = 0; c < COLUMNS; c++) {
                int idx = r * COLUMNS + c;
                if (idx >= total) {
                    View spacer = new View(ctx);
                    row.addView(spacer, LayoutHelper.createLinear(0, 1, 1f, c == 0 ? 0 : 5, 0, c == COLUMNS - 1 ? 0 : 5, 0));
                    continue;
                }
                NothingGift gift = gifts.get(idx);
                LinearLayout itemCol = new LinearLayout(ctx);
                itemCol.setOrientation(VERTICAL);
                itemCol.setGravity(Gravity.CENTER_HORIZONTAL);

                // Square aspect tile container
                FrameLayout squareWrap = new FrameLayout(ctx) {
                    @Override
                    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                        int w = MeasureSpec.getSize(widthMeasureSpec);
                        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY));
                    }
                };
                NothingGiftTileView tile = new NothingGiftTileView(ctx);
                tile.setCornerRadiusDp(18f);
                tile.setGift(gift);
                squareWrap.addView(tile, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
                itemCol.addView(squareWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                TextView label = new TextView(ctx);
                label.setText(gift.title);
                label.setTextColor(NothingTheme.textPrimary());
                label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
                label.setSingleLine(true);
                label.setGravity(Gravity.CENTER);
                label.setPadding(0, AndroidUtilities.dp(5), 0, 0);
                itemCol.addView(label, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                itemCol.setOnClickListener(v -> NothingGiftSheet.show(ctx, userId, gift, canEquip, () -> {
                    bind(userId, NothingGiftManager.getGiftsForUser(userId), onChanged);
                    if (onChanged != null) onChanged.run();
                }));

                row.addView(itemCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, c == 0 ? 0 : 5, 0, c == COLUMNS - 1 ? 0 : 5, 0));
            }
            grid.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, r == rows - 1 ? 0 : 12));
        }
    }
}
