package org.telegram.nothing.gifts;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.Components.LayoutHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Collectible detail BottomSheet for a NothingGram Gift.
 * Displays a large live-animated preview with smoke glow, moving pattern / orbiting echoes,
 * full rarity criteria, #000000 issue serial, and equip/unequip button on own profile.
 */
public class NothingGiftSheet {

    private NothingGiftSheet() {}

    public static void show(Context context, long ownerUserId, NothingGift gift, boolean canEquip, Runnable onChanged) {
        if (context == null || gift == null) return;

        BottomSheet sheet = new BottomSheet(context, false);
        sheet.setBackgroundColor(NothingTheme.bg());

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(14), AndroidUtilities.dp(20), AndroidUtilities.dp(22));
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        // Handle bar
        View handle = new View(context);
        GradientDrawable hBg = new GradientDrawable();
        hBg.setColor(NothingTheme.borderSubtle());
        hBg.setCornerRadius(AndroidUtilities.dp(2));
        handle.setBackground(hBg);
        root.addView(handle, LayoutHelper.createLinear(38, 4, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        // Large live animated preview card
        NothingGiftTileView preview = new NothingGiftTileView(context);
        preview.setCornerRadiusDp(26f);
        preview.setShowIssuePill(true);
        preview.setShowEquippedDot(false);
        preview.setGift(gift);
        root.addView(preview, LayoutHelper.createLinear(220, 220, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        // Title
        TextView titleTv = new TextView(context);
        titleTv.setText(gift.title);
        titleTv.setTextColor(NothingTheme.textPrimary());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        titleTv.setTypeface(NothingTheme.getNdotFont());
        titleTv.setGravity(Gravity.CENTER);
        root.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        // Rarity pill + #000000 issue serial
        LinearLayout badgesRow = new LinearLayout(context);
        badgesRow.setOrientation(LinearLayout.HORIZONTAL);
        badgesRow.setGravity(Gravity.CENTER);

        TextView rarityPill = new TextView(context);
        rarityPill.setText(gift.getRarityLabel());
        rarityPill.setTextColor(gift.getRarityColor());
        rarityPill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        rarityPill.setTypeface(Typeface.DEFAULT_BOLD);
        rarityPill.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(10), AndroidUtilities.dp(4));
        GradientDrawable rBg = new GradientDrawable();
        rBg.setColor((gift.getRarityColor() & 0x00FFFFFF) | 0x24000000);
        rBg.setStroke(AndroidUtilities.dp(1), (gift.getRarityColor() & 0x00FFFFFF) | 0x80000000);
        rBg.setCornerRadius(AndroidUtilities.dp(20));
        rarityPill.setBackground(rBg);
        badgesRow.addView(rarityPill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));

        TextView serialPill = new TextView(context);
        serialPill.setText(gift.formattedIssue());
        serialPill.setTextColor(NothingTheme.textPrimary());
        serialPill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        serialPill.setTypeface(Typeface.MONOSPACE);
        serialPill.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(10), AndroidUtilities.dp(4));
        GradientDrawable sBg = new GradientDrawable();
        sBg.setColor(NothingTheme.card());
        sBg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
        sBg.setCornerRadius(AndroidUtilities.dp(20));
        serialPill.setBackground(sBg);
        badgesRow.addView(serialPill);
        root.addView(badgesRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        if (!TextUtils.isEmpty(gift.description)) {
            TextView descTv = new TextView(context);
            descTv.setText(gift.description);
            descTv.setTextColor(NothingTheme.textMuted());
            descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            descTv.setGravity(Gravity.CENTER);
            root.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 16));
        }

        // Criteria card
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(NothingTheme.card());
        cardBg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
        cardBg.setCornerRadius(AndroidUtilities.dp(18));
        card.setBackground(cardBg);
        card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));

        addAttrRow(card, context, NothingLocale.tr("Issue", "Выпуск"), gift.formattedIssue(), Color.TRANSPARENT, false);
        addAttrRow(card, context, NothingLocale.tr("Glow smoke", "Свечение"), gift.getGlowLabel(), gift.getGlowColor(), true);
        addAttrRow(card, context, NothingLocale.tr("Background", "Фон"), gift.getBgLabel(),
                gift.isTransparentBg() ? Color.TRANSPARENT : gift.getBgGradientColors()[0], !gift.isTransparentBg());
        addAttrRow(card, context, NothingLocale.tr("Pattern", "Узор фона"), gift.getPatternLabel(), Color.TRANSPARENT, false);
        if (!TextUtils.isEmpty(gift.fromName)) {
            addAttrRow(card, context, NothingLocale.tr("From", "От кого"), gift.fromName, Color.TRANSPARENT, false);
        }
        if (gift.dateSec > 0) {
            String dateStr = new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(gift.dateSec * 1000L));
            addAttrRow(card, context, NothingLocale.tr("Date", "Дата"), dateStr, Color.TRANSPARENT, false);
        }
        root.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        // Equip / Unequip button (only for owner)
        if (canEquip) {
            TextView eqBtn = new TextView(context);
            eqBtn.setText(gift.equipped
                    ? NothingLocale.tr("Remove from avatar orbit", "Снять с орбиты аватарки")
                    : NothingLocale.tr("Wear on avatar orbit", "Носить на орбите аватарки"));
            eqBtn.setTextColor(gift.equipped ? NothingTheme.textPrimary() : 0xFFFFFFFF);
            eqBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            eqBtn.setTypeface(Typeface.DEFAULT_BOLD);
            eqBtn.setGravity(Gravity.CENTER);
            eqBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
            GradientDrawable bBg = new GradientDrawable();
            bBg.setCornerRadius(AndroidUtilities.dp(14));
            if (gift.equipped) {
                bBg.setColor(NothingTheme.card());
                bBg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
            } else {
                bBg.setColor(NothingTheme.COLOR_NOTHING_RED);
            }
            eqBtn.setBackground(bBg);
            eqBtn.setOnClickListener(v -> {
                NothingGiftManager.toggleEquipLocal(ownerUserId, gift);
                if (onChanged != null) onChanged.run();
                sheet.dismiss();
            });
            root.addView(eqBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));
        }

        scroll.addView(root);
        sheet.setCustomView(scroll);
        sheet.show();
    }

    private static void addAttrRow(LinearLayout parent, Context ctx, String label, String value, int swatchColor, boolean showSwatch) {
        if (parent.getChildCount() > 0) {
            View div = new View(ctx);
            div.setBackgroundColor(NothingTheme.divider());
            parent.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 0));
        }
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, AndroidUtilities.dp(11), 0, AndroidUtilities.dp(11));

        TextView k = new TextView(ctx);
        k.setText(label);
        k.setTextColor(NothingTheme.textMuted());
        k.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        row.addView(k, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        if (showSwatch) {
            View dot = new View(ctx);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(swatchColor);
            d.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
            dot.setBackground(d);
            row.addView(dot, LayoutHelper.createLinear(12, 12, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        }

        TextView v = new TextView(ctx);
        v.setText(value);
        v.setTextColor(NothingTheme.textPrimary());
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(v, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }
}
