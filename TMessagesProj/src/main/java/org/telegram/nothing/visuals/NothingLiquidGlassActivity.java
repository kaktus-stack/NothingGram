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
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Interactive Liquid Glass tuning studio for NothingGram.
 * Controls transparency, edge refraction, bevel thickness, optical index (IOR) and backdrop blur.
 */
public class NothingLiquidGlassActivity extends BaseFragment {

    private interface SliderUpdate {
        void onValue(float value);
    }

    private FrameLayout livePreviewBackdrop;
    private View glassPreviewOverlay;
    private TextView previewSummaryTv;
    private TextView presetHintTv;
    private NothingSwitch chatBlurSwitch;
    private NothingSwitch liquidGlassSwitch;
    private final ArrayList<Runnable> sliderRefreshers = new ArrayList<>();

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("Liquid Glass", "Жидкое стекло"));
        actionBar.setAllowOverlayTitle(true);
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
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
                            NothingLocale.tr("Reset to balanced glass", "Настройки стекла сброшены")).show();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingSecurityConfig.getPortalSurfaceColor());
        scrollView.setVerticalScrollBarEnabled(false);
        NothingMotionBlurController.attachScrollView(scrollView);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(10), dp(14), dp(40));

        // 1. Live Interactive Preview Card
        root.addView(buildPreviewCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // 2. Presets Row (1 tap style switch)
        root.addView(createSectionLabel(context, NothingLocale.tr("Ready presets", "Готовые стили")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildPresetsCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 3. Master Switches Card
        root.addView(createSectionLabel(context, NothingLocale.tr("Engine switches", "Включение эффектов")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildMasterSwitchesCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 4. Fine Optical Sliders Card
        root.addView(createSectionLabel(context, NothingLocale.tr("Fine optics", "Тонкая настройка")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));
        root.addView(buildSlidersCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        TextView note = new TextView(context);
        note.setText(NothingLocale.tr(
                "Refraction ripples along edges require Android 13+; transparency and blur intensity apply on every device. Panels update automatically.",
                "Преломление света на гранях работает на Android 13+, а прозрачность и сила размытия действуют на любом устройстве. Изменения применяются сразу во всех чатах и меню."));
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
            private final RectF r = new RectF();
            private LinearGradient bgGrad;

            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                bgGrad = new LinearGradient(0, 0, w, h,
                        new int[]{0xFF1E112A, 0xFF7B1520, 0xFF143154, 0xFF0A0A0D},
                        new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                if (bgGrad != null) {
                    p.setShader(bgGrad);
                    r.set(0, 0, getWidth(), getHeight());
                    canvas.drawRoundRect(r, dp(16), dp(16), p);
                    p.setShader(null);
                }
                // Vivid bright sample message bubbles underneath to reveal glass transparency and refraction
                p.setColor(0xFFFFFFFF);
                r.set(dp(18), dp(16), getWidth() * 0.56f, dp(44));
                canvas.drawRoundRect(r, dp(14), dp(14), p);

                p.setColor(0xFFD71921);
                r.set(getWidth() * 0.42f, dp(52), getWidth() - dp(18), dp(84));
                canvas.drawRoundRect(r, dp(14), dp(14), p);

                p.setColor(0xFF4BA3FF);
                r.set(dp(26), dp(90), getWidth() * 0.72f, dp(116));
                canvas.drawRoundRect(r, dp(13), dp(13), p);
            }
        };
        livePreviewBackdrop.setWillNotDraw(false);
        card.addView(livePreviewBackdrop, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 134));

        // Floating glass capsule over backdrop
        FrameLayout glassWrap = new FrameLayout(context);

        glassPreviewOverlay = new View(context);
        glassWrap.addView(glassPreviewOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout glassTextBox = new LinearLayout(context);
        glassTextBox.setOrientation(LinearLayout.VERTICAL);
        glassTextBox.setGravity(Gravity.CENTER);
        glassTextBox.setPadding(dp(14), dp(10), dp(14), dp(10));

        TextView pvTitle = new TextView(context);
        pvTitle.setText(NothingLocale.tr("Liquid Glass Preview", "Пример жидкого стекла"));
        pvTitle.setTypeface(NothingTheme.getNdotFont());
        pvTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        pvTitle.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        pvTitle.setGravity(Gravity.CENTER);
        glassTextBox.addView(pvTitle);

        previewSummaryTv = new TextView(context);
        previewSummaryTv.setTypeface(NothingTheme.getSecondaryFont());
        previewSummaryTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        previewSummaryTv.setTextColor(0xE0FFFFFF);
        previewSummaryTv.setGravity(Gravity.CENTER);
        glassTextBox.addView(previewSummaryTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        glassWrap.addView(glassTextBox, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        card.addView(glassWrap, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 76, Gravity.CENTER, 22, 0, 22, 0));

        return card;
    }

    private View buildPresetsCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeSurface(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));

        presetHintTv = new TextView(context);
        presetHintTv.setTypeface(NothingTheme.getSecondaryFont());
        presetHintTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        presetHintTv.setTextColor(NothingTheme.textMuted());
        presetHintTv.setText(NothingLocale.tr("Tap a preset to quickly adjust glass clarity and edge refraction.", "Выберите готовый вариант или настройте ползунками ниже."));
        card.addView(presetHintTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 0, 4, 10));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);

        String[] names = new String[]{
                NothingLocale.tr("Crystal", "Кристалл"),
                NothingLocale.tr("Balance", "Баланс"),
                NothingLocale.tr("Frosted", "Матовое"),
                NothingLocale.tr("Smoke", "Дым")
        };

        for (int i = 0; i < names.length; i++) {
            final int presetId = i;
            TextView chip = new TextView(context);
            chip.setText(names[i]);
            chip.setTypeface(NothingTheme.getNtypeFont());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            chip.setTextColor(NothingTheme.textPrimary());
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setBackground(makeSurface(14, presetId == 0 ? 0x24D71921 : NothingSecurityConfig.getPortalPillColor(),
                    presetId == 0 ? 0x88D71921 : NothingSecurityConfig.getPortalBorderColor(false)));
            chip.setOnClickListener(v -> {
                NothingVisualsConfig.applyLiquidGlassPreset(presetId);
                syncAllUi();
            });
            row.addView(chip, LayoutHelper.createLinear(0, 38, 1f, i == 0 ? 0 : 4, 0, i == names.length - 1 ? 0 : 4, 0));
        }

        card.addView(row);
        return card;
    }

    private View buildMasterSwitchesCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeSurface(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(14), dp(8), dp(14), dp(8));

        liquidGlassSwitch = addSwitchRow(card, context,
                NothingLocale.tr("Liquid Glass effect", "Эффект жидкого стекла"),
                Build.VERSION.SDK_INT >= 33
                        ? NothingLocale.tr("Optical edge lens over chats, bottom bar and headers", "Оптическое преломление по краям панелей и вкладок")
                        : NothingLocale.tr("Requires Android 13+; blur fallback remains active", "Полный шейдер с Android 13+, базовый блюр доступен сейчас"),
                NothingBadgeHelper.KEY_LIQUID_GLASS_STUDIO,
                NothingVisualsConfig.isLiquidGlassEnabled(),
                (swView, checked) -> {
                    NothingVisualsConfig.setLiquidGlassEnabled(checked);
                    syncAllUi();
                });

        addHairline(card, context);

        chatBlurSwitch = addSwitchRow(card, context,
                NothingLocale.tr("Background blur in chats", "Размытие фона за панелями"),
                NothingLocale.tr("Softly blurs messages and wallpaper behind top and bottom bars", "Мягко размывает ленту чата и обои под верхними и нижними панелями"),
                null,
                NothingVisualsConfig.isChatBlurEnabled(),
                (swView, checked) -> {
                    NothingVisualsConfig.setChatBlurEnabled(checked);
                    syncAllUi();
                });

        return card;
    }

    private View buildSlidersCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeSurface(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(14), dp(10), dp(14), dp(14));

        addSlider(card, context,
                NothingLocale.tr("Tint opacity", "Плотность тонировки"),
                0.25f, 0.95f,
                () -> NothingVisualsConfig.getLiquidGlassAlpha(),
                v -> String.format(Locale.US, "%d%%", Math.round(v * 100f)),
                val -> {
                    NothingVisualsConfig.setLiquidGlassAlpha(val);
                    updateLivePreview();
                });

        addSlider(card, context,
                NothingLocale.tr("Backdrop blur strength", "Сила размытия фона"),
                0.30f, 2.20f,
                () -> NothingVisualsConfig.getLiquidGlassBlur(),
                v -> String.format(Locale.US, "%.2fx", v),
                val -> {
                    NothingVisualsConfig.setLiquidGlassBlur(val);
                    updateLivePreview();
                });

        addSlider(card, context,
                NothingLocale.tr("Edge refraction", "Преломление по краям"),
                0.00f, 2.20f,
                () -> NothingVisualsConfig.getLiquidGlassRefraction(),
                v -> String.format(Locale.US, "%.2fx", v),
                val -> {
                    NothingVisualsConfig.setLiquidGlassRefraction(val);
                    updateLivePreview();
                });

        addSlider(card, context,
                NothingLocale.tr("Bevel lens width", "Ширина оптической грани"),
                0.35f, 2.20f,
                () -> NothingVisualsConfig.getLiquidGlassThickness(),
                v -> String.format(Locale.US, "%.2fx", v),
                val -> {
                    NothingVisualsConfig.setLiquidGlassThickness(val);
                    updateLivePreview();
                });

        addSlider(card, context,
                NothingLocale.tr("Optical index (IOR)", "Показатель преломления"),
                1.05f, 2.20f,
                () -> NothingVisualsConfig.getLiquidGlassIndex(),
                v -> String.format(Locale.US, "%.2f", v),
                val -> {
                    NothingVisualsConfig.setLiquidGlassIndex(val);
                    updateLivePreview();
                });

        return card;
    }

    private interface FloatSupplier {
        float get();
    }

    private interface FloatFormatter {
        String format(float v);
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
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        title.setTextColor(NothingTheme.textPrimary());
        header.addView(title, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView valTv = new TextView(context);
        valTv.setText(formatter.format(getter.get()));
        valTv.setTypeface(NothingTheme.getNdotFont());
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        valTv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        header.addView(valTv);
        parent.addView(header);

        SeekBarView seekBar = new SeekBarView(context);
        seekBar.setReportChanges(true);
        seekBar.setColors(NothingTheme.isDarkMode() ? 0x33FFFFFF : 0x26000000, NothingTheme.COLOR_NOTHING_RED);
        float initProgress = Math.max(0f, Math.min(1f, (getter.get() - min) / (max - min)));
        seekBar.setProgress(initProgress);
        seekBar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            @Override
            public void onSeekBarDrag(boolean stop, float progress) {
                float val = min + progress * (max - min);
                valTv.setText(formatter.format(val));
                onUpdate.onValue(val);
            }

            @Override
            public void onSeekBarPressed(boolean pressed) {
            }
        });
        parent.addView(seekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36));

        sliderRefreshers.add(() -> {
            float cur = getter.get();
            valTv.setText(formatter.format(cur));
            seekBar.setProgress(Math.max(0f, Math.min(1f, (cur - min) / (max - min))), false);
        });
    }

    private NothingSwitch addSwitchRow(LinearLayout parent, Context context, String title, String subtitle, String badgeKey,
                                       boolean initialValue, org.telegram.nothing.ui.NothingSwitch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(context);
        t.setText(title);
        t.setTypeface(NothingTheme.getNtypeFont());
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        t.setTextColor(NothingTheme.textPrimary());
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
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
        for (int i = 0; i < sliderRefreshers.size(); i++) {
            sliderRefreshers.get(i).run();
        }
        if (liquidGlassSwitch != null) {
            liquidGlassSwitch.setChecked(NothingVisualsConfig.isLiquidGlassEnabled(), true);
        }
        if (chatBlurSwitch != null) {
            chatBlurSwitch.setChecked(NothingVisualsConfig.isChatBlurEnabled(), true);
        }
        updateLivePreview();
    }

    private void updateLivePreview() {
        boolean blurOn = NothingVisualsConfig.isChatBlurEnabled();
        boolean glassOn = NothingVisualsConfig.isLiquidGlassEnabled();
        float alpha = NothingVisualsConfig.getLiquidGlassAlpha();
        float blurMult = NothingVisualsConfig.getLiquidGlassBlur();
        float refr = NothingVisualsConfig.getLiquidGlassRefraction();
        float ior = NothingVisualsConfig.getLiquidGlassIndex();

        if (previewSummaryTv != null) {
            previewSummaryTv.setText(String.format(Locale.US,
                    NothingLocale.tr("Tint %d%% · Blur %.1fx · Refraction %.1fx · IOR %.2f",
                            "Плотность %d%% · Блюр %.1fx · Преломление %.1fx · IOR %.2f"),
                    Math.round(alpha * 100f), blurMult, refr, ior));
        }

        if (glassPreviewOverlay != null) {
            int tintA = blurOn ? Math.round(alpha * 235f) : 255;
            int fillColor = Color.argb(Math.max(30, Math.min(255, tintA)), 12, 12, 16);
            int strokeAlpha = glassOn ? Math.round(60 + Math.min(120, refr * 50)) : 48;
            int strokeColor = Color.argb(Math.min(220, strokeAlpha), 255, 255, 255);
            GradientDrawable gd = makeSurface(22, fillColor, strokeColor);
            gd.setStroke(dp(Math.max(1f, NothingVisualsConfig.getLiquidGlassThickness())), strokeColor);
            glassPreviewOverlay.setBackground(gd);
        }

        if (livePreviewBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!blurOn) {
                livePreviewBackdrop.setRenderEffect(null);
            } else {
                float pxRadius = Math.max(2f, dp(7) * blurMult);
                RenderEffect blurEffect = RenderEffect.createBlurEffect(pxRadius, pxRadius, Shader.TileMode.CLAMP);
                if (Build.VERSION.SDK_INT >= 33 && glassOn && refr > 0.05f) {
                    try {
                        String code = AndroidUtilities.readRes(R.raw.liquid_glass_shader);
                        if (!TextUtils.isEmpty(code) && livePreviewBackdrop.getWidth() > 0 && livePreviewBackdrop.getHeight() > 0) {
                            RuntimeShader rs = new RuntimeShader(code);
                            float w = livePreviewBackdrop.getWidth();
                            float h = livePreviewBackdrop.getHeight();
                            rs.setFloatUniform("size", w / 2f, h / 2f);
                            rs.setFloatUniform("offset", 0f, 0f);
                            rs.setFloatUniform("resolution", w, h);
                            rs.setFloatUniform("radius", dp(20), dp(20), dp(20), dp(20));
                            rs.setFloatUniform("thickness", Math.max(2f, dp(11) * NothingVisualsConfig.getLiquidGlassThickness()));
                            rs.setFloatUniform("refract_intensity", Math.min(1.6f, 0.75f * refr));
                            rs.setFloatUniform("refract_index", ior);
                            rs.setFloatUniform("foreground_color_premultiplied", 0f, 0f, 0f, alpha * 0.25f);
                            RenderEffect shaderEffect = RenderEffect.createRuntimeShaderEffect(rs, "img");
                            livePreviewBackdrop.setRenderEffect(RenderEffect.createChainEffect(shaderEffect, blurEffect));
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                livePreviewBackdrop.setRenderEffect(blurEffect);
            }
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
