package org.telegram.nothing.visuals;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;

import xyz.nextalone.nagram.NaConfig;

/**
 * NothingGram "Визуалы" (Visuals) Settings Screen.
 * Allows user to toggle snowfall, adjust global UI corner radii,
 * and adjust sticker sizes in chats.
 */
public class NothingVisualsActivity extends BaseFragment {

    private TextCheckCell snowflakesCell;
    private TextView radiusValueText;
    private SeekBarView radiusSeekBar;
    private View radiusPreviewBox;

    private TextView stickerValueText;
    private SeekBarView stickerSeekBar;

    private LinearLayout snowCard;
    private LinearLayout radiusCard;
    private LinearLayout stickerCard;
    private LinearLayout minCard;

    private static final int MIN_RADIUS = 0;
    private static final int MAX_RADIUS = 28;

    private static final int MIN_STICKER = 4;
    private static final int MAX_STICKER = 20;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("[ NOTHING ] ВИЗУАЛЫ");
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        actionBar.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
        scrollView.setVerticalScrollBarEnabled(false);

        LinearLayout contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(40));

        int currentRadius = NothingVisualsConfig.getCornerRadius();

        // 1. ЭФФЕКТЫ
        contentLayout.addView(createSectionHeader(context, "ЭФФЕКТЫ"));

        snowCard = new LinearLayout(context);
        snowCard.setOrientation(LinearLayout.VERTICAL);
        snowCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.COLOR_CARD_BLACK));

        snowflakesCell = new TextCheckCell(context);
        snowflakesCell.setBackgroundColor(0x00000000);
        snowflakesCell.setTextAndCheck("Снежинки в чатах", NothingVisualsConfig.isSnowflakesEnabled(), false);
        snowflakesCell.setOnClickListener(v -> {
            boolean newVal = !NothingVisualsConfig.isSnowflakesEnabled();
            NothingVisualsConfig.setSnowflakesEnabled(newVal);
            snowflakesCell.setChecked(newVal);
        });
        snowCard.addView(snowflakesCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        contentLayout.addView(snowCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView snowDesc = new TextView(context);
        snowDesc.setText("Эффект падающих матричных снежинок поверх темного фона в чатах.");
        snowDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        snowDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        snowDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(snowDesc);

        // 2. СКРУГЛЕНИЯ
        contentLayout.addView(createSectionHeader(context, "СКРУГЛЕНИЯ"));

        radiusCard = new LinearLayout(context);
        radiusCard.setOrientation(LinearLayout.VERTICAL);
        radiusCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.COLOR_CARD_BLACK));
        radiusCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(16));

        LinearLayout radiusTopRow = new LinearLayout(context);
        radiusTopRow.setOrientation(LinearLayout.HORIZONTAL);
        radiusTopRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView radiusTitle = new TextView(context);
        radiusTitle.setText("Радиус углов интерфейса");
        radiusTitle.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        radiusTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        radiusTitle.setTypeface(NothingTheme.getNdotFont());
        radiusTopRow.addView(radiusTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        radiusValueText = new TextView(context);
        radiusValueText.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        radiusValueText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        radiusValueText.setTypeface(NothingTheme.getNdotFont());
        radiusValueText.setText(currentRadius + " dp");
        radiusTopRow.addView(radiusValueText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        radiusCard.addView(radiusTopRow);

        // Preview box
        radiusPreviewBox = new View(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF r = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                p.setColor(0xFF222222);
                p.setStyle(Paint.Style.FILL);
                r.set(0, 0, getWidth(), getHeight());
                int radPx = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
                canvas.drawRoundRect(r, radPx, radPx, p);

                p.setColor(NothingTheme.COLOR_NOTHING_RED);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(AndroidUtilities.dp(1.5f));
                r.inset(AndroidUtilities.dp(1), AndroidUtilities.dp(1));
                canvas.drawRoundRect(r, radPx, radPx, p);
            }
        };
        radiusCard.addView(radiusPreviewBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 0, 10, 0, 10));

        radiusSeekBar = new SeekBarView(context);
        radiusSeekBar.setReportChanges(true);
        radiusSeekBar.setColors(0x33FFFFFF, NothingTheme.COLOR_NOTHING_RED);
        float initialRadiusProgress = (float) (currentRadius - MIN_RADIUS) / (float) (MAX_RADIUS - MIN_RADIUS);
        radiusSeekBar.setProgress(initialRadiusProgress);
        radiusSeekBar.setDelegate((stop, progress) -> {
            int newRadius = Math.round(MIN_RADIUS + progress * (MAX_RADIUS - MIN_RADIUS));
            NothingVisualsConfig.setCornerRadius(newRadius);
            radiusValueText.setText(newRadius + " dp");
            radiusPreviewBox.invalidate();
            updateAllCardsRadius(newRadius);
        });
        radiusCard.addView(radiusSeekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36));

        contentLayout.addView(radiusCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView radiusDesc = new TextView(context);
        radiusDesc.setText("0 dp — строгие острые углы Nothing OS. 16-24 dp — плавные органические скругления баблов и карточек.");
        radiusDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        radiusDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        radiusDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(radiusDesc);

        // 3. СТИКЕРЫ
        contentLayout.addView(createSectionHeader(context, "РАЗМЕР СТИКЕРОВ"));

        stickerCard = new LinearLayout(context);
        stickerCard.setOrientation(LinearLayout.VERTICAL);
        stickerCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.COLOR_CARD_BLACK));
        stickerCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(16));

        LinearLayout stickerTopRow = new LinearLayout(context);
        stickerTopRow.setOrientation(LinearLayout.HORIZONTAL);
        stickerTopRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView stickerTitle = new TextView(context);
        stickerTitle.setText("Масштаб стикеров в чате");
        stickerTitle.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        stickerTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        stickerTitle.setTypeface(NothingTheme.getNdotFont());
        stickerTopRow.addView(stickerTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        stickerValueText = new TextView(context);
        stickerValueText.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        stickerValueText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        stickerValueText.setTypeface(NothingTheme.getNdotFont());
        float currentStickerSize = NothingVisualsConfig.getStickerSize();
        stickerValueText.setText(Math.round(currentStickerSize) + " pt");
        stickerTopRow.addView(stickerValueText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        stickerCard.addView(stickerTopRow);

        stickerSeekBar = new SeekBarView(context);
        stickerSeekBar.setReportChanges(true);
        stickerSeekBar.setColors(0x33FFFFFF, NothingTheme.COLOR_NOTHING_RED);
        float initialStickerProgress = (currentStickerSize - MIN_STICKER) / (float) (MAX_STICKER - MIN_STICKER);
        stickerSeekBar.setProgress(initialStickerProgress);
        stickerSeekBar.setDelegate((stop, progress) -> {
            float newSize = MIN_STICKER + progress * (MAX_STICKER - MIN_STICKER);
            NothingVisualsConfig.setStickerSize(newSize);
            stickerValueText.setText(Math.round(newSize) + " pt");
        });
        stickerCard.addView(stickerSeekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 0, 10, 0, 0));

        contentLayout.addView(stickerCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView stickerDesc = new TextView(context);
        stickerDesc.setText("Регулирует максимальный визуальный размер отображаемых анимированных и статичных стикеров в сообщениях.");
        stickerDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        stickerDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        stickerDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(stickerDesc);

        // 4. МИНИМАЛИЗМ NOTHING
        contentLayout.addView(createSectionHeader(context, "МИНИМАЛИЗМ"));

        minCard = new LinearLayout(context);
        minCard.setOrientation(LinearLayout.VERTICAL);
        minCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.COLOR_CARD_BLACK));

        TextCheckCell storiesCell = new TextCheckCell(context);
        storiesCell.setBackgroundColor(0x00000000);
        storiesCell.setTextAndCheck("Скрыть Истории (Stories)", NaConfig.INSTANCE.getHideStoriesFromHeader().Bool(), true);
        storiesCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getHideStoriesFromHeader().Bool();
            NaConfig.INSTANCE.getHideStoriesFromHeader().setConfigBool(newVal);
            storiesCell.setChecked(newVal);
        });
        minCard.addView(storiesCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell reactionsCell = new TextCheckCell(context);
        reactionsCell.setBackgroundColor(0x00000000);
        reactionsCell.setTextAndCheck("Скрыть реакции под сообщениями", NaConfig.INSTANCE.getHideReactions().Bool(), true);
        reactionsCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getHideReactions().Bool();
            NaConfig.INSTANCE.getHideReactions().setConfigBool(newVal);
            reactionsCell.setChecked(newVal);
        });
        minCard.addView(reactionsCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell fabCell = new TextCheckCell(context);
        fabCell.setBackgroundColor(0x00000000);
        fabCell.setTextAndCheck("Скрыть кнопку создания чата (FAB)", NaConfig.INSTANCE.getDisableDialogsFloatingButton().Bool(), true);
        fabCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getDisableDialogsFloatingButton().Bool();
            NaConfig.INSTANCE.getDisableDialogsFloatingButton().setConfigBool(newVal);
            fabCell.setChecked(newVal);
        });
        minCard.addView(fabCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell blurCell = new TextCheckCell(context);
        blurCell.setBackgroundColor(0x00000000);
        blurCell.setTextAndCheck("Отключить размытие аватарок", NaConfig.INSTANCE.getDisableAvatarBlur().Bool(), true);
        blurCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getDisableAvatarBlur().Bool();
            NaConfig.INSTANCE.getDisableAvatarBlur().setConfigBool(newVal);
            blurCell.setChecked(newVal);
        });
        minCard.addView(blurCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell dividersCell = new TextCheckCell(context);
        dividersCell.setBackgroundColor(0x00000000);
        dividersCell.setTextAndCheck("Скрыть разделители списков", NaConfig.INSTANCE.getHideDividers().Bool(), false);
        dividersCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getHideDividers().Bool();
            NaConfig.INSTANCE.getHideDividers().setConfigBool(newVal);
            dividersCell.setChecked(newVal);
        });
        minCard.addView(dividersCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(minCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView minDesc = new TextView(context);
        minDesc.setText("Очистка интерфейса от лишнего визуального шума для бескомпромиссного минимализма Nothing.");
        minDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        minDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        minDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(minDesc);

        scrollView.addView(contentLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fragmentView = scrollView;
        return fragmentView;
    }

    private void updateAllCardsRadius(int radiusDp) {
        int r = AndroidUtilities.dp(radiusDp);
        if (snowCard != null) snowCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_CARD_BLACK));
        if (radiusCard != null) radiusCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_CARD_BLACK));
        if (stickerCard != null) stickerCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_CARD_BLACK));
        if (minCard != null) minCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_CARD_BLACK));
    }

    private View createSectionHeader(Context context, String title) {
        TextView tv = new TextView(context);
        tv.setText("[ " + title + " ]");
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        tv.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(12), AndroidUtilities.dp(18), AndroidUtilities.dp(4));
        return tv;
    }
}
