package org.telegram.nothing.visuals;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.security.NothingSecurityConfig;
import org.telegram.nothing.settings.NothingBadgeHelper;
import org.telegram.nothing.ui.NothingSwitch;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Full-control Liquid Glass Studio:
 * - Resolution / Downscale quality (1x Ultra .. 8x Battery)
 * - Tint color presets + custom RGB + tint strength + opacity
 * - Backdrop blur radius & saturation
 * - Edge refraction, bevel width, optical index (IOR)
 * - Rim/glare style, color, brightness, width, shadow strength, and corner radius
 */
public class NothingLiquidGlassActivity extends BaseFragment {

    private interface SliderUpdate {
        void onValue(float value);
    }

    private interface FloatSupplier {
        float get();
    }

    private interface FloatFormatter {
        String format(float v);
    }

    private FrameLayout livePreviewBackdrop;
    private View glassPreviewOverlay;
    private TextView previewSummaryTv;
    private TextView previewTitleTv;
    private NothingSwitch chatBlurSwitch;
    private NothingSwitch liquidGlassSwitch;
    private final ArrayList<Runnable> refreshers = new ArrayList<>();
    private View customRgbBox;

    private static final int[] RIM_COLOR_VALUES = {
            0, 0xFFFFFFFF, 0xFFD71921, 0xFFFFC947, 0xFF4DA6FF, 0xFF28D17C, 0xFFB97CFF
    };

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("Liquid Glass", "Жидкое стекло"));
        actionBar.setAllowOverlayTitle(true);
        NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);
        actionBar.setCastShadows(false);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }

        actionBar.createMenu().addItem(1, R.drawable.msg_reset);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == 1) {
                    NothingVisualsConfig.applyLiquidGlassPreset(1);
                    syncAllUi();
                    BulletinFactory.of(NothingLiquidGlassActivity.this).createSuccessBulletin(
                            NothingLocale.tr("Reset to crisp balanced glass", "Сброшено к чёткому балансу (2x)")).show();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingSecurityConfig.getPortalSurfaceColor());
        scrollView.setVerticalScrollBarEnabled(false);
        NothingMotionBlurController.attachScrollView(scrollView);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(10), dp(14), dp(42));

        // 1. Live Interactive Preview
        root.addView(buildPreviewCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // 2. Presets
        root.addView(createSectionLabel(context, NothingLocale.tr("Presets", "Готовые стили")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildPresetsCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 3. Engine & Sharpness Quality
        root.addView(createSectionLabel(context, NothingLocale.tr("Engine & sharpness", "Движок и чёткость")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildEngineAndQualityCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 4. Glass Color & Tint
        root.addView(createSectionLabel(context, NothingLocale.tr("Color & tint", "Цвет и плотность")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildColorCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 5. Optics (Blur, Saturation, Refraction, Bevel, IOR)
        root.addView(createSectionLabel(context, NothingLocale.tr("Optics & lens", "Оптика и размытие")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildOpticsCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 6. Edge Rim, Glare, Shadow & Corner Radius
        root.addView(createSectionLabel(context, NothingLocale.tr("Rim, glare, shadow & corners", "Кромка, блики, тень и углы")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildRimCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        TextView note = new TextView(context);
        note.setText(NothingLocale.tr(
                "1x Ultra renders glass at full screen resolution without pixelation (may use slightly more GPU). 2x Sharp is recommended for 120 FPS.",
                "Режим 1x Ультра рендерит стекло в полном разрешении экрана без единого пикселя (чуть выше нагрузка на GPU). Для стабильных 120 FPS идеально 2x Чётко."));
        note.setTypeface(NothingTheme.getSecondaryFont());
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        note.setTextColor(NothingTheme.textMuted());
        note.setPadding(dp(4), 0, dp(4), 0);
        root.addView(note);

        scrollView.addView(root, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        fragmentView = scrollView;
        updateLivePreview();
        return fragmentView;
    }

    private View buildPreviewCard(Context context) {
        FrameLayout card = new FrameLayout(context);
        card.setBackground(makeSurface(22, NothingSecurityConfig.getPortalHeroColor(), NothingSecurityConfig.getPortalBorderColor(true)));
        card.setClipChildren(true);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));

        livePreviewBackdrop = new FrameLayout(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF r = new RectF();
            private LinearGradient bgGrad;

            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                bgGrad = new LinearGradient(0, 0, w, h,
                        new int[]{0xFF1A102B, 0xFF8C1420, 0xFF0E3E66, 0xFF09090C},
                        new float[]{0f, 0.34f, 0.72f, 1f}, Shader.TileMode.CLAMP);
                textP.setColor(0xFFFFFFFF);
                textP.setTextSize(dp(13));
                textP.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                if (bgGrad != null) {
                    p.setShader(bgGrad);
                    r.set(0, 0, getWidth(), getHeight());
                    canvas.drawRoundRect(r, dp(16), dp(16), p);
                    p.setShader(null);
                }
                p.setColor(0xFFFFFFFF);
                r.set(dp(14), dp(14), getWidth() * 0.54f, dp(44));
                canvas.drawRoundRect(r, dp(15), dp(15), p);
                textP.setColor(0xFF111111);
                canvas.drawText("NothingGram", dp(26), dp(34), textP);

                p.setColor(0xFFD71921);
                r.set(getWidth() * 0.40f, dp(52), getWidth() - dp(14), dp(86));
                canvas.drawRoundRect(r, dp(15), dp(15), p);
                textP.setColor(0xFFFFFFFF);
                canvas.drawText("Liquid Glass HD", getWidth() * 0.46f, dp(74), textP);

                p.setColor(0xFF39A2FF);
                r.set(dp(22), dp(94), getWidth() * 0.74f, dp(122));
                canvas.drawRoundRect(r, dp(14), dp(14), p);
            }
        };
        livePreviewBackdrop.setWillNotDraw(false);
        card.addView(livePreviewBackdrop, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 138));

        FrameLayout glassWrap = new FrameLayout(context);
        glassPreviewOverlay = new View(context);
        glassWrap.addView(glassPreviewOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout glassTextBox = new LinearLayout(context);
        glassTextBox.setOrientation(LinearLayout.VERTICAL);
        glassTextBox.setGravity(Gravity.CENTER);
        glassTextBox.setPadding(dp(14), dp(10), dp(14), dp(10));

        previewTitleTv = new TextView(context);
        previewTitleTv.setText(NothingLocale.tr("Liquid Glass Preview", "Пример жидкого стекла"));
        previewTitleTv.setTypeface(NothingTheme.getNdotFont());
        previewTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        previewTitleTv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        previewTitleTv.setGravity(Gravity.CENTER);
        glassTextBox.addView(previewTitleTv);

        previewSummaryTv = new TextView(context);
        previewSummaryTv.setTypeface(NothingTheme.getSecondaryFont());
        previewSummaryTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.2f);
        previewSummaryTv.setTextColor(0xE8FFFFFF);
        previewSummaryTv.setGravity(Gravity.CENTER);
        glassTextBox.addView(previewSummaryTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        glassWrap.addView(glassTextBox, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        card.addView(glassWrap, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 78, Gravity.CENTER, 20, 0, 20, 0));
        return card;
    }

    private View buildPresetsCard(Context context) {
        LinearLayout card = makeCard(context);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));

        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);

        String[] names = {
                NothingLocale.tr("Crystal 1x", "Кристалл 1x"),
                NothingLocale.tr("Balance 2x", "Баланс 2x"),
                NothingLocale.tr("Frosted", "Матовое"),
                NothingLocale.tr("Smoke", "Дым"),
                "Nothing Red"
        };
        for (int i = 0; i < names.length; i++) {
            final int id = i;
            TextView chip = makeChip(context, names[i], i == 0 || i == 4);
            chip.setOnClickListener(v -> {
                NothingVisualsConfig.applyLiquidGlassPreset(id);
                syncAllUi();
            });
            row.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 38, 0, 0, i == names.length - 1 ? 0 : 8, 0));
        }
        hsv.addView(row);
        card.addView(hsv);
        return card;
    }

    private View buildEngineAndQualityCard(Context context) {
        LinearLayout card = makeCard(context);
        card.setPadding(dp(14), dp(8), dp(14), dp(12));

        liquidGlassSwitch = addSwitchRow(card, context,
                NothingLocale.tr("Liquid Glass effect", "Эффект жидкого стекла"),
                Build.VERSION.SDK_INT >= 33
                        ? NothingLocale.tr("Optical edge lens over headers, bars & tabs", "Оптическое преломление по краям шапок, меню и вкладок")
                        : NothingLocale.tr("Requires Android 13+; crisp blur remains active", "Полный шейдер с Android 13+, чёткий блюр работает всегда"),
                NothingBadgeHelper.KEY_LIQUID_GLASS_STUDIO,
                NothingVisualsConfig.isLiquidGlassEnabled(),
                (sw, checked) -> {
                    NothingVisualsConfig.setLiquidGlassEnabled(checked);
                    syncAllUi();
                });

        addHairline(card, context);

        chatBlurSwitch = addSwitchRow(card, context,
                NothingLocale.tr("Background blur", "Размытие фона"),
                NothingLocale.tr("Blurs messages and photos behind floating glass", "Размывает сообщения и фото под парящим стеклом"),
                null,
                NothingVisualsConfig.isChatBlurEnabled(),
                (sw, checked) -> {
                    NothingVisualsConfig.setChatBlurEnabled(checked);
                    syncAllUi();
                });

        addHairline(card, context);

        TextView qLabel = new TextView(context);
        qLabel.setText(NothingLocale.tr("Glass resolution (sharpness)", "Чёткость буфера (убирает пиксели)"));
        qLabel.setTypeface(NothingTheme.getNtypeFont());
        qLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        qLabel.setTextColor(NothingTheme.textPrimary());
        qLabel.setPadding(0, dp(10), 0, dp(8));
        card.addView(qLabel);

        int[] qVals = {1, 2, 4, 8};
        String[] qNames = {
                NothingLocale.tr("1x Ultra", "1x Ультра"),
                NothingLocale.tr("2x Sharp", "2x Чётко"),
                NothingLocale.tr("4x Soft", "4x Баланс"),
                NothingLocale.tr("8x Eco", "8x Эконом")
        };
        LinearLayout qRow = new LinearLayout(context);
        qRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] qChips = new TextView[qVals.length];
        for (int i = 0; i < qVals.length; i++) {
            final int val = qVals[i];
            TextView c = makeChip(context, qNames[i], NothingVisualsConfig.getLiquidGlassQuality() == val);
            c.setOnClickListener(v -> {
                NothingVisualsConfig.setLiquidGlassQuality(val);
                syncAllUi();
            });
            qChips[i] = c;
            qRow.addView(c, LayoutHelper.createLinear(0, 36, 1f, i == 0 ? 0 : 4, 0, i == qVals.length - 1 ? 0 : 4, 0));
        }
        card.addView(qRow);
        refreshers.add(() -> {
            int cur = NothingVisualsConfig.getLiquidGlassQuality();
            for (int i = 0; i < qVals.length; i++) styleChip(qChips[i], cur == qVals[i]);
        });
        return card;
    }

    private View buildColorCard(Context context) {
        LinearLayout card = makeCard(context);
        card.setPadding(dp(14), dp(12), dp(14), dp(14));

        addSlider(card, context,
                NothingLocale.tr("Tint opacity", "Плотность тонировки"),
                0.00f, 0.95f,
                NothingVisualsConfig::getLiquidGlassAlpha,
                v -> String.format(Locale.US, "%d%%", Math.round(v * 100f)),
                val -> { NothingVisualsConfig.setLiquidGlassAlpha(val); updateLivePreview(); });

        TextView cLabel = new TextView(context);
        cLabel.setText(NothingLocale.tr("Glass tint color", "Цвет стекла"));
        cLabel.setTypeface(NothingTheme.getNtypeFont());
        cLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        cLabel.setTextColor(NothingTheme.textPrimary());
        cLabel.setPadding(0, dp(8), 0, dp(8));
        card.addView(cLabel);

        String[] tintNames = {
                NothingLocale.tr("Auto", "Авто"),
                NothingLocale.tr("Black", "Чёрный"),
                NothingLocale.tr("Obsidian", "Обсидиан"),
                NothingLocale.tr("Snow", "Снег"),
                "Nothing Red",
                NothingLocale.tr("Midnight", "Полночь"),
                NothingLocale.tr("Emerald", "Изумруд"),
                NothingLocale.tr("Amber", "Янтарь"),
                NothingLocale.tr("Plum", "Слива"),
                NothingLocale.tr("Teal", "Бирюза"),
                NothingLocale.tr("Custom RGB", "Свой RGB")
        };
        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout tRow = new LinearLayout(context);
        tRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] tChips = new TextView[tintNames.length];
        for (int i = 0; i < tintNames.length; i++) {
            final int mode = i;
            TextView c = makeChip(context, tintNames[i], NothingVisualsConfig.getLiquidGlassTintMode() == mode);
            c.setOnClickListener(v -> {
                NothingVisualsConfig.setLiquidGlassTintMode(mode);
                syncAllUi();
            });
            tChips[i] = c;
            tRow.addView(c, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, i == tintNames.length - 1 ? 0 : 6, 0));
        }
        hsv.addView(tRow);
        card.addView(hsv);

        LinearLayout rgbBox = new LinearLayout(context);
        rgbBox.setOrientation(LinearLayout.VERTICAL);
        rgbBox.setPadding(0, dp(8), 0, 0);
        customRgbBox = rgbBox;
        rgbBox.setVisibility(NothingVisualsConfig.getLiquidGlassTintMode() == 10 ? View.VISIBLE : View.GONE);

        addSlider(rgbBox, context, NothingLocale.tr("Red (R)", "Красный (R)"), 0f, 255f,
                () -> Color.red(NothingVisualsConfig.getLiquidGlassTintColor()),
                v -> String.valueOf(Math.round(v)),
                val -> {
                    int c = NothingVisualsConfig.getLiquidGlassTintColor();
                    NothingVisualsConfig.setLiquidGlassTintColor(Color.rgb(Math.round(val), Color.green(c), Color.blue(c)));
                    updateLivePreview();
                });
        addSlider(rgbBox, context, NothingLocale.tr("Green (G)", "Зелёный (G)"), 0f, 255f,
                () -> Color.green(NothingVisualsConfig.getLiquidGlassTintColor()),
                v -> String.valueOf(Math.round(v)),
                val -> {
                    int c = NothingVisualsConfig.getLiquidGlassTintColor();
                    NothingVisualsConfig.setLiquidGlassTintColor(Color.rgb(Color.red(c), Math.round(val), Color.blue(c)));
                    updateLivePreview();
                });
        addSlider(rgbBox, context, NothingLocale.tr("Blue (B)", "Синий (B)"), 0f, 255f,
                () -> Color.blue(NothingVisualsConfig.getLiquidGlassTintColor()),
                v -> String.valueOf(Math.round(v)),
                val -> {
                    int c = NothingVisualsConfig.getLiquidGlassTintColor();
                    NothingVisualsConfig.setLiquidGlassTintColor(Color.rgb(Color.red(c), Color.green(c), Math.round(val)));
                    updateLivePreview();
                });
        card.addView(rgbBox);

        addSlider(card, context,
                NothingLocale.tr("Tint mix strength", "Насыщенность цвета стекла"),
                0.0f, 1.0f,
                NothingVisualsConfig::getLiquidGlassTintStrength,
                v -> String.format(Locale.US, "%d%%", Math.round(v * 100f)),
                val -> { NothingVisualsConfig.setLiquidGlassTintStrength(val); updateLivePreview(); });

        refreshers.add(() -> {
            int cur = NothingVisualsConfig.getLiquidGlassTintMode();
            for (int i = 0; i < tChips.length; i++) styleChip(tChips[i], cur == i);
            if (customRgbBox != null) customRgbBox.setVisibility(cur == 10 ? View.VISIBLE : View.GONE);
        });
        return card;
    }

    private View buildOpticsCard(Context context) {
        LinearLayout card = makeCard(context);
        card.setPadding(dp(14), dp(10), dp(14), dp(14));

        addSlider(card, context,
                NothingLocale.tr("Backdrop blur radius", "Сила размытия фона"),
                0.05f, 2.50f,
                NothingVisualsConfig::getLiquidGlassBlur,
                v -> String.format(Locale.US, "%.2fx", v),
                val -> { NothingVisualsConfig.setLiquidGlassBlur(val); updateLivePreview(); });

        addSlider(card, context,
                NothingLocale.tr("Backdrop saturation", "Сочность фона под стеклом"),
                0.00f, 3.50f,
                NothingVisualsConfig::getLiquidGlassSaturation,
                v -> String.format(Locale.US, "%.2fx", v),
                val -> { NothingVisualsConfig.setLiquidGlassSaturation(val); updateLivePreview(); });

        addSlider(card, context,
                NothingLocale.tr("Edge refraction", "Преломление по краям"),
                0.00f, 2.50f,
                NothingVisualsConfig::getLiquidGlassRefraction,
                v -> String.format(Locale.US, "%.2fx", v),
                val -> { NothingVisualsConfig.setLiquidGlassRefraction(val); updateLivePreview(); });

        addSlider(card, context,
                NothingLocale.tr("Bevel lens width", "Ширина оптической грани"),
                0.30f, 2.50f,
                NothingVisualsConfig::getLiquidGlassThickness,
                v -> String.format(Locale.US, "%.2fx", v),
                val -> { NothingVisualsConfig.setLiquidGlassThickness(val); updateLivePreview(); });

        addSlider(card, context,
                NothingLocale.tr("Optical index (IOR)", "Показатель преломления (IOR)"),
                1.00f, 2.40f,
                NothingVisualsConfig::getLiquidGlassIndex,
                v -> String.format(Locale.US, "%.2f", v),
                val -> { NothingVisualsConfig.setLiquidGlassIndex(val); updateLivePreview(); });
        return card;
    }

    private View buildRimCard(Context context) {
        LinearLayout card = makeCard(context);
        card.setPadding(dp(14), dp(12), dp(14), dp(14));

        TextView sLabel = new TextView(context);
        sLabel.setText(NothingLocale.tr("Border & glare style", "Стиль кромки"));
        sLabel.setTypeface(NothingTheme.getNtypeFont());
        sLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        sLabel.setTextColor(NothingTheme.textPrimary());
        sLabel.setPadding(0, 0, 0, dp(8));
        card.addView(sLabel);

        String[] sNames = {
                NothingLocale.tr("Glare", "Блик"),
                NothingLocale.tr("Solid", "Сплошная"),
                NothingLocale.tr("Hidden", "Без рамки")
        };
        LinearLayout sRow = new LinearLayout(context);
        sRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] sChips = new TextView[sNames.length];
        for (int i = 0; i < sNames.length; i++) {
            final int st = i;
            TextView c = makeChip(context, sNames[i], NothingVisualsConfig.getLiquidGlassRimStyle() == st);
            c.setOnClickListener(v -> {
                NothingVisualsConfig.setLiquidGlassRimStyle(st);
                syncAllUi();
            });
            sChips[i] = c;
            sRow.addView(c, LayoutHelper.createLinear(0, 36, 1f, i == 0 ? 0 : 4, 0, i == sNames.length - 1 ? 0 : 4, 0));
        }
        card.addView(sRow);

        TextView rcLabel = new TextView(context);
        rcLabel.setText(NothingLocale.tr("Glare / border color", "Цвет блика и рамки"));
        rcLabel.setTypeface(NothingTheme.getNtypeFont());
        rcLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        rcLabel.setTextColor(NothingTheme.textPrimary());
        rcLabel.setPadding(0, dp(12), 0, dp(8));
        card.addView(rcLabel);

        String[] rcNames = {
                NothingLocale.tr("Auto", "Авто"),
                NothingLocale.tr("White", "Белый"),
                NothingLocale.tr("Red", "Красный"),
                NothingLocale.tr("Gold", "Золото"),
                NothingLocale.tr("Blue", "Голубой"),
                NothingLocale.tr("Emerald", "Изумруд"),
                NothingLocale.tr("Violet", "Фиолет")
        };
        HorizontalScrollView rHsv = new HorizontalScrollView(context);
        rHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout rcRow = new LinearLayout(context);
        rcRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] rcChips = new TextView[rcNames.length];
        for (int i = 0; i < rcNames.length; i++) {
            final int col = RIM_COLOR_VALUES[i];
            TextView c = makeChip(context, rcNames[i], NothingVisualsConfig.getLiquidGlassRimColor() == col);
            c.setOnClickListener(v -> {
                NothingVisualsConfig.setLiquidGlassRimColor(col);
                syncAllUi();
            });
            rcChips[i] = c;
            rcRow.addView(c, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, i == rcNames.length - 1 ? 0 : 6, 0));
        }
        rHsv.addView(rcRow);
        card.addView(rHsv);

        addSlider(card, context,
                NothingLocale.tr("Glare / border brightness", "Яркость блика и рамки"),
                0.0f, 2.0f,
                NothingVisualsConfig::getLiquidGlassRimAlpha,
                v -> String.format(Locale.US, "%d%%", Math.round(v * 100f)),
                val -> { NothingVisualsConfig.setLiquidGlassRimAlpha(val); updateLivePreview(); });

        addSlider(card, context,
                NothingLocale.tr("Border thickness", "Толщина рамки"),
                0.2f, 3.0f,
                NothingVisualsConfig::getLiquidGlassRimWidth,
                v -> String.format(Locale.US, "%.2fx", v),
                val -> { NothingVisualsConfig.setLiquidGlassRimWidth(val); updateLivePreview(); });

        addSlider(card, context,
                NothingLocale.tr("Drop shadow strength", "Сила тени под стеклом"),
                0.0f, 2.0f,
                NothingVisualsConfig::getLiquidGlassShadow,
                v -> String.format(Locale.US, "%d%%", Math.round(v * 100f)),
                val -> { NothingVisualsConfig.setLiquidGlassShadow(val); updateLivePreview(); });

        addSlider(card, context,
                NothingLocale.tr("Header capsule radius", "Скругление капсул"),
                6f, 32f,
                () -> (float) NothingVisualsConfig.getLiquidGlassRadius(),
                v -> Math.round(v) + " dp",
                val -> { NothingVisualsConfig.setLiquidGlassRadius(Math.round(val)); updateLivePreview(); });

        refreshers.add(() -> {
            int st = NothingVisualsConfig.getLiquidGlassRimStyle();
            for (int i = 0; i < sChips.length; i++) styleChip(sChips[i], st == i);
            int rc = NothingVisualsConfig.getLiquidGlassRimColor();
            for (int i = 0; i < rcChips.length; i++) styleChip(rcChips[i], rc == RIM_COLOR_VALUES[i]);
        });
        return card;
    }

    private void addSlider(LinearLayout parent, Context context, String label,
                           float min, float max, FloatSupplier getter, FloatFormatter formatter, SliderUpdate onUpdate) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(8), 0, dp(2));

        TextView title = new TextView(context);
        title.setText(label);
        title.setTypeface(NothingTheme.getNtypeFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.3f);
        title.setTextColor(NothingTheme.textPrimary());
        header.addView(title, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView valTv = new TextView(context);
        valTv.setText(formatter.format(getter.get()));
        valTv.setTypeface(NothingTheme.getNdotFont());
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.2f);
        valTv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        header.addView(valTv);
        parent.addView(header);

        SeekBarView seekBar = new SeekBarView(context);
        seekBar.setReportChanges(true);
        seekBar.setColors(NothingTheme.isDarkMode() ? 0x33FFFFFF : 0x26000000, NothingTheme.COLOR_NOTHING_RED);
        seekBar.setProgress(Math.max(0f, Math.min(1f, (getter.get() - min) / (max - min))));
        seekBar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            @Override
            public void onSeekBarDrag(boolean stop, float progress) {
                float val = min + progress * (max - min);
                valTv.setText(formatter.format(val));
                onUpdate.onValue(val);
            }

            @Override
            public void onSeekBarPressed(boolean pressed) {}
        });
        parent.addView(seekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 34));

        refreshers.add(() -> {
            float cur = getter.get();
            valTv.setText(formatter.format(cur));
            seekBar.setProgress(Math.max(0f, Math.min(1f, (cur - min) / (max - min))), false);
        });
    }

    private NothingSwitch addSwitchRow(LinearLayout parent, Context context, String title, String subtitle, String badgeKey,
                                       boolean initialValue, NothingSwitch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(context);
        t.setText(title);
        t.setTypeface(NothingTheme.getNtypeFont());
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.3f);
        t.setTextColor(NothingTheme.textPrimary());
        col.addView(NothingBadgeHelper.makeTitleRow(context, t, badgeKey));

        TextView s = new TextView(context);
        s.setText(subtitle);
        s.setTypeface(NothingTheme.getSecondaryFont());
        s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        s.setTextColor(NothingTheme.textMuted());
        col.addView(s, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(initialValue, false);
        sw.setOnCheckedChangeListener(listener);
        row.setOnClickListener(v -> sw.performClick());
        row.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        parent.addView(row);
        return sw;
    }

    private void syncAllUi() {
        for (int i = 0; i < refreshers.size(); i++) {
            refreshers.get(i).run();
        }
        if (liquidGlassSwitch != null) liquidGlassSwitch.setChecked(NothingVisualsConfig.isLiquidGlassEnabled(), true);
        if (chatBlurSwitch != null) chatBlurSwitch.setChecked(NothingVisualsConfig.isChatBlurEnabled(), true);
        updateLivePreview();
    }

    private void updateLivePreview() {
        boolean blurOn = NothingVisualsConfig.isChatBlurEnabled();
        boolean glassOn = NothingVisualsConfig.isLiquidGlassEnabled();
        float alpha = NothingVisualsConfig.getLiquidGlassAlpha();
        float blurMult = NothingVisualsConfig.getLiquidGlassBlur();
        float refr = NothingVisualsConfig.getLiquidGlassRefraction();
        float ior = NothingVisualsConfig.getLiquidGlassIndex();
        int q = NothingVisualsConfig.getLiquidGlassQuality();
        int radius = NothingVisualsConfig.getLiquidGlassRadius();
        int tintBase = NothingVisualsConfig.resolveGlassTintColor(0xFF14141A, NothingTheme.isDarkMode());
        boolean lightTint = AndroidUtilities.computePerceivedBrightness(tintBase) > 0.65f;

        if (previewTitleTv != null) previewTitleTv.setTextColor(lightTint && alpha > 0.35f ? 0xFF111114 : 0xFFFFFFFF);
        if (previewSummaryTv != null) {
            previewSummaryTv.setTextColor(lightTint && alpha > 0.35f ? 0xCC111114 : 0xE8FFFFFF);
            previewSummaryTv.setText(String.format(Locale.US,
                    "%dx · %d%% · %.1fx · IOR %.2f · R%d",
                    q, Math.round(alpha * 100f), blurMult, ior, radius));
        }

        if (glassPreviewOverlay != null) {
            int tintA = blurOn ? Math.round(alpha * 255f) : 255;
            int fillColor = Color.argb(Math.max(0, Math.min(255, tintA)),
                    Color.red(tintBase), Color.green(tintBase), Color.blue(tintBase));
            int rimStyle = NothingVisualsConfig.getLiquidGlassRimStyle();
            int strokeColor = rimStyle == 2 ? Color.TRANSPARENT
                    : NothingVisualsConfig.resolveGlassRimColor(0x58FFFFFF, true);
            GradientDrawable gd = makeSurface(radius, fillColor, strokeColor);
            gd.setStroke(rimStyle == 2 ? 0 : Math.max(1, dp(0.9f * NothingVisualsConfig.getLiquidGlassRimWidth())), strokeColor);
            glassPreviewOverlay.setBackground(gd);
        }

        if (livePreviewBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!blurOn) {
                livePreviewBackdrop.setRenderEffect(null);
            } else {
                float pxRadius = Math.max(0.8f, dp(4.5f) * blurMult);
                RenderEffect blurEffect = RenderEffect.createBlurEffect(pxRadius, pxRadius, Shader.TileMode.CLAMP);
                android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
                cm.setSaturation(NothingVisualsConfig.getLiquidGlassSaturation());
                RenderEffect satEffect = RenderEffect.createColorFilterEffect(new android.graphics.ColorMatrixColorFilter(cm));
                RenderEffect combined = RenderEffect.createChainEffect(blurEffect, satEffect);
                if (Build.VERSION.SDK_INT >= 33 && glassOn && refr > 0.05f) {
                    try {
                        String code = AndroidUtilities.readRes(R.raw.liquid_glass_shader);
                        if (!TextUtils.isEmpty(code) && livePreviewBackdrop.getWidth() > 0 && livePreviewBackdrop.getHeight() > 0) {
                            RuntimeShader rs = new RuntimeShader(code);
                            float w = livePreviewBackdrop.getWidth();
                            float h = livePreviewBackdrop.getHeight();
                            rs.setFloatUniform("center", w * 0.5f, h * 0.5f);
                            rs.setFloatUniform("size", w * 0.42f, h * 0.28f);
                            rs.setFloatUniform("radius", dp(radius), dp(radius), dp(radius), dp(radius));
                            rs.setFloatUniform("thickness", Math.max(2f, dp(10) * NothingVisualsConfig.getLiquidGlassThickness()));
                            rs.setFloatUniform("refract_intensity", Math.min(2.0f, 0.72f * refr));
                            rs.setFloatUniform("refract_index", ior);
                            rs.setFloatUniform("foreground_color_premultiplied", 0f, 0f, 0f, 0f);
                            RenderEffect shaderEffect = RenderEffect.createRuntimeShaderEffect(rs, "img");
                            livePreviewBackdrop.setRenderEffect(RenderEffect.createChainEffect(shaderEffect, combined));
                            return;
                        }
                    } catch (Throwable ignored) {}
                }
                livePreviewBackdrop.setRenderEffect(combined);
            }
        }
    }

    private LinearLayout makeCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeSurface(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        return card;
    }

    private TextView makeChip(Context context, String text, boolean active) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTypeface(NothingTheme.getNtypeFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(dp(12), 0, dp(12), 0);
        styleChip(tv, active);
        return tv;
    }

    private void styleChip(TextView tv, boolean active) {
        if (active) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(makeSurface(13, NothingTheme.COLOR_NOTHING_RED, NothingTheme.COLOR_NOTHING_RED));
        } else {
            tv.setTextColor(NothingTheme.textPrimary());
            tv.setBackground(makeSurface(13, NothingSecurityConfig.getPortalPillColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        }
    }

    private View createSectionLabel(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setPadding(dp(4), 0, dp(4), 0);
        return tv;
    }

    private void addHairline(LinearLayout parent, Context context) {
        View line = new View(context);
        line.setBackgroundColor(NothingTheme.divider());
        parent.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));
    }

    private static GradientDrawable makeSurface(int radiusDp, int fillColor, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(radiusDp));
        gd.setColor(fillColor);
        gd.setStroke(dp(1), strokeColor);
        return gd;
    }
}
