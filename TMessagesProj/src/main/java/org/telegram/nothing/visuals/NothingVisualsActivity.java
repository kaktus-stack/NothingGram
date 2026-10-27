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
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.textanim.NothingTextAnimationController;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.EditTextBoldCursor;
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
    private LinearLayout textAnimCard;

    private static final String[] PARTICLE_STYLES = new String[]{
            "Точки (Dots)",
            "Искры (Sparks)",
            "Снежинки (Snow)",
            "Сакура (Sakura)",
            "Символы (Text)"
    };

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

        // 5. ВВОД ТЕКСТА
        contentLayout.addView(createSectionHeader(context, "ВВОД ТЕКСТА"));

        textAnimCard = new LinearLayout(context);
        textAnimCard.setOrientation(LinearLayout.VERTICAL);
        textAnimCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.COLOR_CARD_BLACK));

        NothingTextAnimationController animCtrl = NothingTextAnimationController.getInstance();

        TextCheckCell textAnimMainCell = new TextCheckCell(context);
        textAnimMainCell.setBackgroundColor(0x00000000);
        textAnimMainCell.setTextAndValueAndCheck("Анимация ввода текста", "Плавный вылет букв, блюр, частицы и курсор", animCtrl.isEnabled(), true, true);
        textAnimCard.addView(textAnimMainCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout animOptionsContainer = new LinearLayout(context);
        animOptionsContainer.setOrientation(LinearLayout.VERTICAL);
        animOptionsContainer.setVisibility(animCtrl.isEnabled() ? View.VISIBLE : View.GONE);

        // Preview typing box
        EditTextBoldCursor previewInput = new EditTextBoldCursor(context);
        previewInput.setHint("Попробуйте ввести текст...");
        previewInput.setHintTextColor(0x66FFFFFF);
        previewInput.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        previewInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        previewInput.setCursorColor(NothingTheme.COLOR_NOTHING_RED);
        previewInput.setCursorWidth(AndroidUtilities.dp(2));
        previewInput.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        previewInput.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), 0xFF181818));
        previewInput.setSingleLine(false);
        previewInput.setMaxLines(3);
        LinearLayout.LayoutParams previewParams = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 10, 14, 12);
        animOptionsContainer.addView(previewInput, previewParams);

        // Subtoggles
        TextCheckCell textBlurCell = new TextCheckCell(context);
        textBlurCell.setBackgroundColor(0x00000000);
        textBlurCell.setTextAndCheck("Кинетическое размытие (Blur)", animCtrl.isBlurEnabled(), true);
        textBlurCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isBlurEnabled();
            animCtrl.setBlurEnabled(newVal);
            textBlurCell.setChecked(newVal);
        });
        animOptionsContainer.addView(textBlurCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell slideCell = new TextCheckCell(context);
        slideCell.setBackgroundColor(0x00000000);
        slideCell.setTextAndCheck("Вылет символов (Slide-in)", animCtrl.isSlideEnabled(), true);
        slideCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isSlideEnabled();
            animCtrl.setSlideEnabled(newVal);
            slideCell.setChecked(newVal);
        });
        animOptionsContainer.addView(slideCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell deleteCell = new TextCheckCell(context);
        deleteCell.setBackgroundColor(0x00000000);
        deleteCell.setTextAndCheck("Эффект стирания (Delete pulse)", animCtrl.isDeleteAnimEnabled(), true);
        deleteCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isDeleteAnimEnabled();
            animCtrl.setDeleteAnimEnabled(newVal);
            deleteCell.setChecked(newVal);
        });
        animOptionsContainer.addView(deleteCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell cursorCell = new TextCheckCell(context);
        cursorCell.setBackgroundColor(0x00000000);
        cursorCell.setTextAndCheck("Плавный курсор (Smooth cursor)", animCtrl.isCursorEnabled(), true);
        cursorCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isCursorEnabled();
            animCtrl.setCursorEnabled(newVal);
            cursorCell.setChecked(newVal);
        });
        animOptionsContainer.addView(cursorCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell liquidCursorCell = new TextCheckCell(context);
        liquidCursorCell.setBackgroundColor(0x00000000);
        liquidCursorCell.setTextAndCheck("Жидкий курсор (Liquid elastic)", animCtrl.isLiquidCursorEnabled(), true);
        liquidCursorCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isLiquidCursorEnabled();
            animCtrl.setLiquidCursorEnabled(newVal);
            liquidCursorCell.setChecked(newVal);
        });
        animOptionsContainer.addView(liquidCursorCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell particlesCell = new TextCheckCell(context);
        particlesCell.setBackgroundColor(0x00000000);
        particlesCell.setTextAndCheck("Частицы при вводе", animCtrl.isParticlesEnabled(), true);
        particlesCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isParticlesEnabled();
            animCtrl.setParticlesEnabled(newVal);
            particlesCell.setChecked(newVal);
        });
        animOptionsContainer.addView(particlesCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCell particleStyleCell = new TextCell(context);
        particleStyleCell.setBackgroundColor(0x00000000);
        int currentStyle = Math.max(0, Math.min(PARTICLE_STYLES.length - 1, animCtrl.getParticleStyle()));
        particleStyleCell.setTextAndValue("Стиль частиц", PARTICLE_STYLES[currentStyle], false);
        particleStyleCell.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle("Стиль частиц");
            builder.setItems(PARTICLE_STYLES, (dialog, which) -> {
                animCtrl.setParticleStyle(which);
                particleStyleCell.setTextAndValue("Стиль частиц", PARTICLE_STYLES[which], false);
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(builder.create());
        });
        animOptionsContainer.addView(particleStyleCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        textAnimMainCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isEnabled();
            animCtrl.setEnabled(newVal);
            textAnimMainCell.setChecked(newVal);
            animOptionsContainer.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        textAnimCard.addView(animOptionsContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        contentLayout.addView(textAnimCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView animDesc = new TextView(context);
        animDesc.setText("Встроенный нативный 120 FPS рендер анимации текста и курсора во всех полях ввода без плагинов.");
        animDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        animDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        animDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(animDesc);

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
        if (textAnimCard != null) textAnimCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_CARD_BLACK));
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
