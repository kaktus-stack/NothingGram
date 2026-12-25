package org.telegram.nothing.gifts;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.List;

/**
 * Compact profile plate showing a user's NothingGram collectible gifts as animated tiles.
 */
public class NothingGiftsPlateView extends LinearLayout {

    private final TextView headerTv;
    private final TextView countTv;
    private final LinearLayout strip;
    private long userId;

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

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        strip = new LinearLayout(context);
        strip.setOrientation(HORIZONTAL);
        scroll.addView(strip);
        addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    public void bind(long userId, List<NothingGift> gifts, Runnable onChanged) {
        this.userId = userId;
        setBackgroundColor(NothingTheme.isDarkMode() ? 0xFF000000 : NothingTheme.card());
        headerTv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        countTv.setTextColor(NothingTheme.textMuted());
        countTv.setText(gifts != null ? String.valueOf(gifts.size()) : "0");

        strip.removeAllViews();
        if (gifts == null || gifts.isEmpty()) {
            return;
        }
        Context ctx = getContext();
        boolean canEquip = NothingGiftManager.isSelfUser(userId);
        for (int i = 0; i < gifts.size(); i++) {
            NothingGift gift = gifts.get(i);
            LinearLayout itemCol = new LinearLayout(ctx);
            itemCol.setOrientation(VERTICAL);
            itemCol.setGravity(Gravity.CENTER_HORIZONTAL);

            NothingGiftTileView tile = new NothingGiftTileView(ctx);
            tile.setCornerRadiusDp(18f);
            tile.setGift(gift);
            itemCol.addView(tile, LayoutHelper.createLinear(104, 104));

            TextView label = new TextView(ctx);
            label.setText(gift.title);
            label.setTextColor(NothingTheme.textPrimary());
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            label.setSingleLine(true);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, AndroidUtilities.dp(5), 0, 0);
            itemCol.addView(label, LayoutHelper.createLinear(104, LayoutHelper.WRAP_CONTENT));

            itemCol.setOnClickListener(v -> NothingGiftSheet.show(ctx, userId, gift, canEquip, () -> {
                bind(userId, NothingGiftManager.getGiftsForUser(userId), onChanged);
                if (onChanged != null) onChanged.run();
            }));

            strip.addView(itemCol, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, i == gifts.size() - 1 ? 0 : 12, 0));
        }
    }
}
