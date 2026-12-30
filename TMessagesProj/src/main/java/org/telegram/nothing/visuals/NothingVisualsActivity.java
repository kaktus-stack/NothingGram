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
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.textanim.NothingTextAnimationController;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;

import xyz.nextalone.nagram.NaConfig;

/**
 * NothingGram "Визуалы" (Visuals) Settings Screen.
 * Complete visual control over chat falling particles, text animations,
 * smooth and liquid cursors, corner radii, and minimalism toggles.
 * Styled with AMOLED #000000, Nothing Red #D71921, and NDot 55 typography.
 */
public class NothingVisualsActivity extends BaseFragment {

    private LinearLayout snowCard;
    private LinearLayout motionBlurCard;
    private LinearLayout textAnimCard;
    private LinearLayout fontCard;
    private LinearLayout radiusCard;
    private LinearLayout stickerCard;
    private LinearLayout minCard;

    private View radiusPreviewBox;
    private Runnable typingRunnable;
    private boolean typingActive = true;

    private static String[] getTextParticleStyles() {
        if (NothingLocale.isRussian()) {
            return new String[]{"⚫ Точки", "✨ Искры", "❄️ Снег", "🌸 Сакура", "🔤 Символы", "◉ Глифы", "🔥 Угли"};
        } else {
            return new String[]{"⚫ Dots", "✨ Sparks", "❄️ Snow", "🌸 Sakura", "🔤 Symbols", "◉ Glyphs", "🔥 Embers"};
        }
    }

    private static final int MIN_RADIUS = 0;
    private static final int MAX_RADIUS = 28;

    private static final int MIN_STICKER = 4;
    private static final int MAX_STICKER = 20;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("Visuals & effects", "Внешний вид и эффекты"));
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingTheme.bg());
        scrollView.setVerticalScrollBarEnabled(false);
        NothingMotionBlurController.attachScrollView(scrollView);

        LinearLayout contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(40));

        int currentRadius = NothingVisualsConfig.getCornerRadius();

        // Quick wide chocolate card linking straight into Liquid Glass Studio
        LinearLayout glassEntry = new LinearLayout(context);
        glassEntry.setOrientation(LinearLayout.HORIZONTAL);
        glassEntry.setGravity(Gravity.CENTER_VERTICAL);
        glassEntry.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        android.graphics.drawable.GradientDrawable glassGd = new android.graphics.drawable.GradientDrawable();
        glassGd.setCornerRadius(AndroidUtilities.dp(20));
        glassGd.setColor(NothingTheme.card());
        glassGd.setStroke(AndroidUtilities.dp(1), 0x66D71921);
        glassEntry.setBackground(glassGd);
        glassEntry.setOnClickListener(v -> presentFragment(new NothingLiquidGlassActivity()));

        LinearLayout glassCol = new LinearLayout(context);
        glassCol.setOrientation(LinearLayout.VERTICAL);
        TextView glassTitle = new TextView(context);
        glassTitle.setText(NothingLocale.tr("Liquid Glass tuning", "Настройки жидкого стекла"));
        glassTitle.setTypeface(NothingTheme.getNtypeFont());
        glassTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        glassTitle.setTextColor(NothingTheme.textPrimary());
        glassCol.addView(org.telegram.nothing.settings.NothingBadgeHelper.makeTitleRow(context, glassTitle,
                org.telegram.nothing.settings.NothingBadgeHelper.KEY_LIQUID_GLASS_STUDIO));

        TextView glassSub = new TextView(context);
        glassSub.setText(NothingLocale.tr("Customize transparency, blur strength, bevel and refraction", "Прозрачность панелей, сила размытия, грани и преломление"));
        glassSub.setTypeface(NothingTheme.getSecondaryFont());
        glassSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        glassSub.setTextColor(NothingTheme.textMuted());
        glassCol.addView(glassSub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
        glassEntry.addView(glassCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 10, 0));

        TextView glassVal = new TextView(context);
        glassVal.setText(NothingLocale.tr("Open", "Открыть"));
        glassVal.setTypeface(NothingTheme.getNtypeFont());
        glassVal.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        glassVal.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        glassEntry.addView(glassVal);

        contentLayout.addView(glassEntry, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        // Compact AMOLED + Bottom Tabs card so everything visual lives cleanly under Visuals
        LinearLayout quickVisCard = new LinearLayout(context);
        quickVisCard.setOrientation(LinearLayout.VERTICAL);
        quickVisCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));

        TextCheckCell amoledCell = new TextCheckCell(context);
        amoledCell.setBackgroundColor(0x00000000);
        amoledCell.setTextAndCheck(
                NothingLocale.tr("Pure AMOLED black (#000000)", "Чистый чёрный AMOLED #000000"),
                org.telegram.nothing.security.NothingSecurityConfig.isPureAmoledPortal(),
                true);
        amoledCell.setOnClickListener(v -> {
            boolean nv = !org.telegram.nothing.security.NothingSecurityConfig.isPureAmoledPortal();
            org.telegram.nothing.security.NothingSecurityConfig.setPureAmoledPortal(nv);
            amoledCell.setChecked(nv);
        });
        quickVisCard.addView(amoledCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        org.telegram.ui.Cells.TextCell tabsCell = new org.telegram.ui.Cells.TextCell(context);
        tabsCell.setBackgroundColor(0x00000000);
        tabsCell.setTextAndValue(
                NothingLocale.tr("Bottom navigation tabs", "Нижняя панель вкладок"),
                String.valueOf(tw.nekomimi.nekogram.helpers.MainTabsHelper.getFragmentsCount()),
                true);
        tabsCell.setOnClickListener(v -> presentFragment(new org.telegram.nothing.settings.NothingBottomTabsActivity()));
        quickVisCard.addView(tabsCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        org.telegram.ui.Cells.TextCell extAppearCell = new org.telegram.ui.Cells.TextCell(context);
        extAppearCell.setBackgroundColor(0x00000000);
        extAppearCell.setTextAndValue(
                NothingLocale.tr("Detailed appearance", "Детали оформления чатов"),
                "",
                false);
        extAppearCell.setOnClickListener(v -> presentFragment(new app.exteraless.settings.OpenExteraAppearanceActivity()));
        quickVisCard.addView(extAppearCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(quickVisCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 0, 14, 12));

        // ==========================================
        // 1. ФОНОВЫЕ ЧАСТИЦЫ В ЧАТАХ (Falling Chat Particles)
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("Chat background particles", "Частицы на фоне чатов")));

        snowCard = new LinearLayout(context);
        snowCard.setOrientation(LinearLayout.VERTICAL);
        snowCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));

        TextCheckCell snowMasterCell = new TextCheckCell(context);
        snowMasterCell.setBackgroundColor(0x00000000);
        snowMasterCell.setTextAndCheck(NothingLocale.tr("Particles behind chats", "Анимированные частицы в чатах"), NothingVisualsConfig.isSnowflakesEnabled(), true);
        snowCard.addView(snowMasterCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout snowOptionsContainer = new LinearLayout(context);
        snowOptionsContainer.setOrientation(LinearLayout.VERTICAL);
        snowOptionsContainer.setVisibility(NothingVisualsConfig.isSnowflakesEnabled() ? View.VISIBLE : View.GONE);

        final String[] particleModes = NothingLocale.isRussian()
                ? new String[]{"❄️ Снег", "🌸 Сакура", "🟢 Матрица", "🌧️ Дождь", "🍁 Листопад"}
                : new String[]{"❄️ Snow", "🌸 Sakura", "🟢 Matrix", "🌧️ Rain", "🍁 Leaves"};
        final int curParticleMode = Math.max(0, Math.min(particleModes.length - 1, NothingVisualsConfig.getChatParticleStyle()));
        final TextView particleModeSub = (TextView) createCardSubheader(context, NothingLocale.tr("Style: ", "Стиль частиц: ") + particleModes[curParticleMode]);
        snowOptionsContainer.addView(particleModeSub);

        final LinearLayout matrixColorContainer = new LinearLayout(context);
        matrixColorContainer.setOrientation(LinearLayout.VERTICAL);
        matrixColorContainer.setVisibility(curParticleMode == 2 ? View.VISIBLE : View.GONE);

        snowOptionsContainer.addView(createSegmentedPillSelector(
                context,
                particleModes,
                curParticleMode,
                index -> {
                    NothingVisualsConfig.setChatParticleStyle(index);
                    particleModeSub.setText(NothingLocale.tr("Style: ", "Стиль частиц: ") + particleModes[index]);
                    matrixColorContainer.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
                }
        ));

        // Matrix color selector
        final String[] matrixColors = NothingLocale.isRussian()
                ? new String[]{"🟢 Зелёный", "🔴 Красный", "⚪ Белый"}
                : new String[]{"🟢 Green", "🔴 Red", "⚪ White"};
        final int curMatrixColor = Math.max(0, Math.min(matrixColors.length - 1, NothingVisualsConfig.getChatMatrixColor()));
        final TextView matrixColorSub = (TextView) createCardSubheader(context, NothingLocale.tr("Color: ", "Цвет: ") + matrixColors[curMatrixColor]);
        matrixColorContainer.addView(matrixColorSub);
        matrixColorContainer.addView(createSegmentedPillSelector(
                context,
                matrixColors,
                curMatrixColor,
                index -> {
                    NothingVisualsConfig.setChatMatrixColor(index);
                    matrixColorSub.setText(NothingLocale.tr("Color: ", "Цвет: ") + matrixColors[index]);
                }
        ));
        snowOptionsContainer.addView(matrixColorContainer);

        // Particle count slider
        snowOptionsContainer.addView(createSliderRow(
                context,
                NothingLocale.tr("Particle count", "Количество частиц"),
                20, 300,
                NothingVisualsConfig.getChatParticleCount(),
                NothingLocale.tr("pcs", "шт"),
                true,
                val -> NothingVisualsConfig.setChatParticleCount(Math.round(val))
        ));

        // Particle falling speed slider
        snowOptionsContainer.addView(createSliderRow(
                context,
                NothingLocale.tr("Fall speed", "Скорость падения"),
                0.2f, 3.0f,
                NothingVisualsConfig.getChatParticleSpeed(),
                "x",
                false,
                val -> NothingVisualsConfig.setChatParticleSpeed(val)
        ));

        // Particle size slider
        snowOptionsContainer.addView(createSliderRow(
                context,
                NothingLocale.tr("Particle size", "Размер частиц"),
                0.5f, 2.5f,
                NothingVisualsConfig.getChatParticleSize(),
                "x",
                false,
                val -> NothingVisualsConfig.setChatParticleSize(val)
        ));

        // Particle rotation speed slider
        snowOptionsContainer.addView(createSliderRow(
                context,
                NothingLocale.tr("Rotation speed", "Скорость вращения"),
                0.2f, 3.0f,
                NothingVisualsConfig.getChatParticleRotationSpeed(),
                "x",
                false,
                val -> NothingVisualsConfig.setChatParticleRotationSpeed(val)
        ));

        snowMasterCell.setOnClickListener(v -> {
            boolean newVal = !NothingVisualsConfig.isSnowflakesEnabled();
            NothingVisualsConfig.setSnowflakesEnabled(newVal);
            snowMasterCell.setChecked(newVal);
            snowOptionsContainer.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        snowCard.addView(snowOptionsContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        contentLayout.addView(snowCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView snowDesc = new TextView(context);
        snowDesc.setText(NothingLocale.tr(
                "Smooth falling effects over chat wallpapers: snowflakes, sakura petals, matrix rain, raindrops and autumn leaves.",
                "Плавные фоновые эффекты в чатах: снежинки, лепестки сакуры, матрица, капли дождя и осенний листопад."));
        snowDesc.setTextColor(NothingTheme.textMuted());
        snowDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        snowDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(snowDesc);

        // ==========================================
        // 1.5. РАЗМЫТИЕ В ДВИЖЕНИИ
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("Motion blur", "Размытие в движении")));

        motionBlurCard = new LinearLayout(context);
        motionBlurCard.setOrientation(LinearLayout.VERTICAL);
        motionBlurCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));

        TextCheckCell blurMasterCell = new TextCheckCell(context);
        blurMasterCell.setBackgroundColor(0x00000000);
        blurMasterCell.setTextAndCheck(
                NothingLocale.tr("Motion blur effect", "Смазывание при движении"),
                NothingVisualsConfig.isMotionBlurEnabled() && NothingMotionBlurController.isSupported(),
                true
        );
        motionBlurCard.addView(blurMasterCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout blurOptionsContainer = new LinearLayout(context);
        blurOptionsContainer.setOrientation(LinearLayout.VERTICAL);
        blurOptionsContainer.setVisibility((NothingVisualsConfig.isMotionBlurEnabled() && NothingMotionBlurController.isSupported()) ? View.VISIBLE : View.GONE);

        if (!NothingMotionBlurController.isSupported()) {
            TextView apiWarn = new TextView(context);
            apiWarn.setText(NothingLocale.tr("Available starting from Android 12.", "Работает на телефонах с Android 12 и выше."));
            apiWarn.setTextColor(NothingTheme.COLOR_NOTHING_RED);
            apiWarn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            apiWarn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
            motionBlurCard.addView(apiWarn);
            blurMasterCell.setEnabled(false);
        } else {
            final String[] blurModes = NothingLocale.isRussian()
                    ? new String[]{"Направленный", "Плавное вытяжение", "Мягкий"}
                    : new String[]{"Directional", "Elastic pull", "Soft radial"};
            final int curBlurMode = Math.max(0, Math.min(blurModes.length - 1, NothingVisualsConfig.getMotionBlurMode()));
            final TextView blurModeSub = (TextView) createCardSubheader(context, NothingLocale.tr("Style: ", "Вид смазывания: ") + blurModes[curBlurMode]);
            blurOptionsContainer.addView(blurModeSub);

            blurOptionsContainer.addView(createSegmentedPillSelector(
                    context,
                    blurModes,
                    curBlurMode,
                    index -> {
                        NothingVisualsConfig.setMotionBlurMode(index);
                        blurModeSub.setText(NothingLocale.tr("Style: ", "Вид смазывания: ") + blurModes[index]);
                    }
            ));

            blurOptionsContainer.addView(createSliderRow(
                    context,
                    NothingLocale.tr("Blur intensity", "Сила эффекта"),
                    1, 50,
                    NothingVisualsConfig.getMotionBlurIntensity(),
                    "",
                    true,
                    val -> NothingVisualsConfig.setMotionBlurIntensity(val)
            ));

            blurOptionsContainer.addView(createSliderRow(
                    context,
                    NothingLocale.tr("Stretch strength", "Растяжение по скорости"),
                    0.0f, 2.5f,
                    NothingVisualsConfig.getMotionBlurStretch(),
                    "x",
                    false,
                    val -> NothingVisualsConfig.setMotionBlurStretch(val)
            ));

            blurOptionsContainer.addView(createCardDivider(context));
            blurOptionsContainer.addView(createCardSubheader(context, NothingLocale.tr("Where to apply", "Где работает эффект")));

            TextCheckCell blurScrollCell = new TextCheckCell(context);
            blurScrollCell.setBackgroundColor(0x00000000);
            blurScrollCell.setTextAndCheck(NothingLocale.tr("Scroll (chats & message lists)", "Скролл (списки чатов и сообщений)"), NothingVisualsConfig.isMotionBlurScroll(), true);
            blurScrollCell.setOnClickListener(v -> {
                boolean nv = !NothingVisualsConfig.isMotionBlurScroll();
                NothingVisualsConfig.setMotionBlurScroll(nv);
                blurScrollCell.setChecked(nv);
            });
            blurOptionsContainer.addView(blurScrollCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextCheckCell blurSwipeCell = new TextCheckCell(context);
            blurSwipeCell.setBackgroundColor(0x00000000);
            blurSwipeCell.setTextAndCheck(NothingLocale.tr("Swipes (tabs, folders, viewer)", "Свайпы (папки, вкладки, просмотр)"), NothingVisualsConfig.isMotionBlurSwipe(), true);
            blurSwipeCell.setOnClickListener(v -> {
                boolean nv = !NothingVisualsConfig.isMotionBlurSwipe();
                NothingVisualsConfig.setMotionBlurSwipe(nv);
                blurSwipeCell.setChecked(nv);
            });
            blurOptionsContainer.addView(blurSwipeCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextCheckCell blurMenuCell = new TextCheckCell(context);
            blurMenuCell.setBackgroundColor(0x00000000);
            blurMenuCell.setTextAndCheck(NothingLocale.tr("Popup menus", "Всплывающие меню"), NothingVisualsConfig.isMotionBlurMenu(), false);
            blurMenuCell.setOnClickListener(v -> {
                boolean nv = !NothingVisualsConfig.isMotionBlurMenu();
                NothingVisualsConfig.setMotionBlurMenu(nv);
                blurMenuCell.setChecked(nv);
            });
            blurOptionsContainer.addView(blurMenuCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            blurMasterCell.setOnClickListener(v -> {
                boolean nv = !NothingVisualsConfig.isMotionBlurEnabled();
                NothingVisualsConfig.setMotionBlurEnabled(nv);
                blurMasterCell.setChecked(nv);
                blurOptionsContainer.setVisibility(nv ? View.VISIBLE : View.GONE);
            });
        }

        motionBlurCard.addView(blurOptionsContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        contentLayout.addView(motionBlurCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView blurDesc = new TextView(context);
        blurDesc.setText(NothingLocale.tr("Adds subtle motion smearing while scrolling or swiping quickly, sharpening instantly on stop.", "Добавляет мягкое смазывание во время быстрых свайпов и прокрутки и мгновенно возвращает чёткость при остановке."));
        blurDesc.setTextColor(NothingTheme.textMuted());
        blurDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        blurDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(blurDesc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // ==========================================
        // 1.7. АНИМАЦИЯ КРАЁВ ПРИ ПРОКРУТКЕ (Split-Slide Edge Motion)
        // ==========================================
        TextView edgeSectionTv = new TextView(context);
        edgeSectionTv.setText("[ " + NothingLocale.tr("Scroll edge motion", "Выезд карточек у краёв") + " ]");
        edgeSectionTv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        edgeSectionTv.setTypeface(NothingTheme.getNdotFont());
        edgeSectionTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        View edgeSectionRow = org.telegram.nothing.settings.NothingBadgeHelper.makeTitleRow(
                context, edgeSectionTv, org.telegram.nothing.settings.NothingBadgeHelper.KEY_EDGE_MOTION);
        edgeSectionRow.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(12), AndroidUtilities.dp(18), AndroidUtilities.dp(4));
        contentLayout.addView(edgeSectionRow);

        LinearLayout edgeCard = new LinearLayout(context);
        edgeCard.setOrientation(LinearLayout.VERTICAL);
        edgeCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));

        TextCheckCell edgeMasterCell = new TextCheckCell(context);
        edgeMasterCell.setBackgroundColor(0x00000000);
        edgeMasterCell.setTextAndCheck(
                NothingLocale.tr("Slide rows out at top & bottom", "Разъезд элементов за края экрана"),
                NothingVisualsConfig.isEdgeMotionEnabled(),
                true
        );
        edgeCard.addView(edgeMasterCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout edgeOptions = new LinearLayout(context);
        edgeOptions.setOrientation(LinearLayout.VERTICAL);
        edgeOptions.setVisibility(NothingVisualsConfig.isEdgeMotionEnabled() ? View.VISIBLE : View.GONE);

        TextCheckCell edgeDialogsCell = new TextCheckCell(context);
        edgeDialogsCell.setBackgroundColor(0x00000000);
        edgeDialogsCell.setTextAndCheck(
                NothingLocale.tr("Chat list", "Список чатов"),
                NothingVisualsConfig.isEdgeMotionDialogs(),
                true
        );
        edgeDialogsCell.setOnClickListener(v -> {
            boolean nv = !NothingVisualsConfig.isEdgeMotionDialogs();
            NothingVisualsConfig.setEdgeMotionDialogs(nv);
            edgeDialogsCell.setChecked(nv);
        });
        edgeOptions.addView(edgeDialogsCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell edgeChatsCell = new TextCheckCell(context);
        edgeChatsCell.setBackgroundColor(0x00000000);
        edgeChatsCell.setTextAndCheck(
                NothingLocale.tr("Messages inside chats", "Сообщения в чатах"),
                NothingVisualsConfig.isEdgeMotionChats(),
                false
        );
        edgeChatsCell.setOnClickListener(v -> {
            boolean nv = !NothingVisualsConfig.isEdgeMotionChats();
            NothingVisualsConfig.setEdgeMotionChats(nv);
            edgeChatsCell.setChecked(nv);
        });
        edgeOptions.addView(edgeChatsCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        edgeMasterCell.setOnClickListener(v -> {
            boolean nv = !NothingVisualsConfig.isEdgeMotionEnabled();
            NothingVisualsConfig.setEdgeMotionEnabled(nv);
            edgeMasterCell.setChecked(nv);
            edgeOptions.setVisibility(nv ? View.VISIBLE : View.GONE);
        });

        edgeCard.addView(edgeOptions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        contentLayout.addView(edgeCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView edgeDesc = new TextView(context);
        edgeDesc.setText(NothingLocale.tr(
                "Items smoothly part outward to the sides as they leave the top or bottom edge, and glide back in when scrolling reverse.",
                "Чаты и сообщения мягко разъезжаются в стороны у верхнего и нижнего краёв экрана и возвращаются при обратном скролле."));
        edgeDesc.setTextColor(NothingTheme.textMuted());
        edgeDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        edgeDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(edgeDesc);

        // ==========================================
        // 2. ВВОД ТЕКСТА
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("Typing animations", "Анимация ввода текста")));

        textAnimCard = new LinearLayout(context);
        textAnimCard.setOrientation(LinearLayout.VERTICAL);
        textAnimCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));

        NothingTextAnimationController animCtrl = NothingTextAnimationController.getInstance();

        TextCheckCell textAnimMainCell = new TextCheckCell(context);
        textAnimMainCell.setBackgroundColor(0x00000000);
        textAnimMainCell.setTextAndCheck(NothingLocale.tr("Text input animation", "Анимация набора текста"), animCtrl.isEnabled(), true);
        textAnimCard.addView(textAnimMainCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout animOptionsContainer = new LinearLayout(context);
        animOptionsContainer.setOrientation(LinearLayout.VERTICAL);
        animOptionsContainer.setVisibility(animCtrl.isEnabled() ? View.VISIBLE : View.GONE);

        // Live interactive preview
        LinearLayout previewCard = new LinearLayout(context);
        previewCard.setOrientation(LinearLayout.VERTICAL);
        previewCard.setBackground(makeRoundedBorder(AndroidUtilities.dp(12), NothingTheme.elevated(), NothingTheme.borderSubtle()));
        previewCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        TextView previewTitle = new TextView(context);
        previewTitle.setText(NothingLocale.tr("Live typing preview", "Проверка в реальном времени"));
        previewTitle.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        previewTitle.setTypeface(NothingTheme.getNdotFont());
        previewTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        previewCard.addView(previewTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        EditTextBoldCursor previewInput = new EditTextBoldCursor(context);
        previewInput.setHint(NothingLocale.tr("Tap to type or watch demo...", "Нажмите для ввода или смотрите демо..."));
        previewInput.setHintTextColor(NothingTheme.textMuted());
        previewInput.setTextColor(NothingTheme.textPrimary());
        previewInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        previewInput.setCursorColor(NothingTheme.COLOR_NOTHING_RED);
        previewInput.setCursorWidth(AndroidUtilities.dp(2));
        previewInput.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        previewInput.setBackground(makeRoundedBorder(AndroidUtilities.dp(8), NothingTheme.card(), NothingTheme.borderSubtle()));
        previewInput.setSingleLine(false);
        previewInput.setMaxLines(3);
        previewCard.addView(previewInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView previewSub = new TextView(context);
        previewSub.setText(NothingLocale.tr("Characters animate in real-time as you tweak sliders.", "Символы анимируются в реальном времени при изменении ползунков."));
        previewSub.setTextColor(NothingTheme.textMuted());
        previewSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        previewSub.setPadding(0, AndroidUtilities.dp(6), 0, 0);
        previewCard.addView(previewSub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        animOptionsContainer.addView(previewCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 10, 14, 10));

        // Start typing demo loop
        startTypingDemo(previewInput);

        // --- QUICK 1-TAP PRESETS ---
        animOptionsContainer.addView(createCardSubheader(context, NothingLocale.tr("Quick presets", "Быстрые пресеты")));
        final String[] presetLabels = {"Nothing", "Silk", "Sakura", "Turbo"};
        final String[] presetKeys = {"nothing", "silk", "sakura", "turbo"};
        animOptionsContainer.addView(createSegmentedPillSelector(
                context,
                presetLabels,
                -1,
                index -> {
                    animCtrl.applyPreset(presetKeys[index]);
                    android.widget.Toast.makeText(
                            context,
                            NothingLocale.tr("Preset applied: ", "Применён пресет: ") + presetLabels[index],
                            android.widget.Toast.LENGTH_SHORT
                    ).show();
                    presentFragment(new NothingVisualsActivity(), true);
                }
        ));

        // --- SUB-HEADER: ПАРАМЕТРЫ СИМВОЛОВ ---
        animOptionsContainer.addView(createCardSubheader(context, NothingLocale.tr("Letter appearance", "Появление букв")));

        // Duration slider
        animOptionsContainer.addView(createSliderRow(
                context,
                NothingLocale.tr("Appearance duration", "Длительность появления"),
                100, 800,
                animCtrl.getDuration(),
                NothingLocale.tr("ms", "мс"),
                true,
                val -> animCtrl.setDuration(Math.round(val))
        ));

        // Blur switch & slider
        TextCheckCell textBlurCell = new TextCheckCell(context);
        textBlurCell.setBackgroundColor(0x00000000);
        textBlurCell.setTextAndCheck(NothingLocale.tr("Soft fade-in blur", "Мягкое размытие букв"), animCtrl.isBlurEnabled(), true);
        animOptionsContainer.addView(textBlurCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View blurSlider = createSliderRow(
                context,
                NothingLocale.tr("Blur radius", "Сила размытия"),
                2, 30,
                animCtrl.getBlurRadius(),
                "px",
                true,
                val -> animCtrl.setBlurRadius(Math.round(val))
        );
        blurSlider.setVisibility(animCtrl.isBlurEnabled() ? View.VISIBLE : View.GONE);
        animOptionsContainer.addView(blurSlider);

        textBlurCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isBlurEnabled();
            animCtrl.setBlurEnabled(newVal);
            textBlurCell.setChecked(newVal);
            blurSlider.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        // Slide switch & slider
        TextCheckCell slideCell = new TextCheckCell(context);
        slideCell.setBackgroundColor(0x00000000);
        slideCell.setTextAndCheck(NothingLocale.tr("Slide on appearance", "Плавный сдвиг при появлении"), animCtrl.isSlideEnabled(), true);
        animOptionsContainer.addView(slideCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View slideSlider = createSliderRow(
                context,
                NothingLocale.tr("Slide distance", "Дистанция вылета"),
                5, 50,
                animCtrl.getSlideDist(),
                "dp",
                true,
                val -> animCtrl.setSlideDist(Math.round(val))
        );
        slideSlider.setVisibility(animCtrl.isSlideEnabled() ? View.VISIBLE : View.GONE);
        animOptionsContainer.addView(slideSlider);

        slideCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isSlideEnabled();
            animCtrl.setSlideEnabled(newVal);
            slideCell.setChecked(newVal);
            slideSlider.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        // Scale switch & slider
        TextCheckCell scaleCell = new TextCheckCell(context);
        scaleCell.setBackgroundColor(0x00000000);
        scaleCell.setTextAndCheck(NothingLocale.tr("Character scaling", "Масштабирование символов (Scale)"), animCtrl.isScaleEnabled(), true);
        animOptionsContainer.addView(scaleCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View scaleSlider = createSliderRow(
                context,
                NothingLocale.tr("Start scale", "Начальный масштаб"),
                0, 150,
                animCtrl.getScaleStart() * 100f,
                "%",
                true,
                val -> animCtrl.setScaleStart(val / 100f)
        );
        scaleSlider.setVisibility(animCtrl.isScaleEnabled() ? View.VISIBLE : View.GONE);
        animOptionsContainer.addView(scaleSlider);

        scaleCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isScaleEnabled();
            animCtrl.setScaleEnabled(newVal);
            scaleCell.setChecked(newVal);
            scaleSlider.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        // Rotate switch & slider
        TextCheckCell rotateCell = new TextCheckCell(context);
        rotateCell.setBackgroundColor(0x00000000);
        rotateCell.setTextAndCheck(NothingLocale.tr("Character rotation", "Лёгкий поворот букв"), animCtrl.isRotateEnabled(), true);
        animOptionsContainer.addView(rotateCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View rotateSlider = createSliderRow(
                context,
                NothingLocale.tr("Rotation angle", "Угол поворота"),
                -45, 45,
                animCtrl.getRotateAngle(),
                "°",
                true,
                val -> animCtrl.setRotateAngle(Math.round(val))
        );
        rotateSlider.setVisibility(animCtrl.isRotateEnabled() ? View.VISIBLE : View.GONE);
        animOptionsContainer.addView(rotateSlider);

        rotateCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isRotateEnabled();
            animCtrl.setRotateEnabled(newVal);
            rotateCell.setChecked(newVal);
            rotateSlider.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        animOptionsContainer.addView(createCardDivider(context));

        // --- SUB-HEADER: ЧАСТИЦЫ ПРИ ВВОДЕ И УДАЛЕНИИ ---
        animOptionsContainer.addView(createCardSubheader(context, NothingLocale.tr("Typing & deletion particles", "Частицы при вводе и удалении")));

        TextCheckCell deleteCell = new TextCheckCell(context);
        deleteCell.setBackgroundColor(0x00000000);
        deleteCell.setTextAndCheck(NothingLocale.tr("Backspace pulse animation", "Пульсация при удалении"), animCtrl.isDeleteAnimEnabled(), true);
        deleteCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isDeleteAnimEnabled();
            animCtrl.setDeleteAnimEnabled(newVal);
            deleteCell.setChecked(newVal);
        });
        animOptionsContainer.addView(deleteCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell particlesCell = new TextCheckCell(context);
        particlesCell.setBackgroundColor(0x00000000);
        particlesCell.setTextAndCheck(NothingLocale.tr("Particle splash on typing & deleting", "Всплеск частиц при наборе и удалении"), animCtrl.isParticlesEnabled(), true);
        animOptionsContainer.addView(particlesCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout particleDetails = new LinearLayout(context);
        particleDetails.setOrientation(LinearLayout.VERTICAL);
        particleDetails.setVisibility(animCtrl.isParticlesEnabled() ? View.VISIBLE : View.GONE);

        final String[] styles = getTextParticleStyles();
        final int curParticleStyle = Math.max(0, Math.min(styles.length - 1, animCtrl.getParticleStyle()));
        final TextView particleSub = (TextView) createCardSubheader(context, NothingLocale.tr("Style: ", "Стиль: ") + styles[curParticleStyle]);
        particleDetails.addView(particleSub);
        particleDetails.addView(createSegmentedPillSelector(
                context,
                styles,
                curParticleStyle,
                index -> {
                    animCtrl.setParticleStyle(index);
                    particleSub.setText(NothingLocale.tr("Style: ", "Стиль: ") + styles[index]);
                }
        ));

        particleDetails.addView(createSliderRow(
                context,
                NothingLocale.tr("Particle count", "Количество частиц"),
                1, 20,
                animCtrl.getParticleCount(),
                NothingLocale.tr("pcs", "шт"),
                true,
                val -> animCtrl.setParticleCount(Math.round(val))
        ));

        particleDetails.addView(createSliderRow(
                context,
                NothingLocale.tr("Spread speed", "Скорость разлёта"),
                10, 100,
                animCtrl.getParticleSpeed(),
                "%",
                true,
                val -> animCtrl.setParticleSpeed(Math.round(val))
        ));

        particleDetails.addView(createSliderRow(
                context,
                NothingLocale.tr("Particle size", "Размер частиц"),
                10, 100,
                animCtrl.getParticleSize(),
                "%",
                true,
                val -> animCtrl.setParticleSize(Math.round(val))
        ));

        particleDetails.addView(createSliderRow(
                context,
                NothingLocale.tr("Spread radius", "Радиус разлёта"),
                10, 100,
                animCtrl.getParticleSpread(),
                "%",
                true,
                val -> animCtrl.setParticleSpread(Math.round(val))
        ));

        particlesCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isParticlesEnabled();
            animCtrl.setParticlesEnabled(newVal);
            particlesCell.setChecked(newVal);
            particleDetails.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        animOptionsContainer.addView(particleDetails, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        animOptionsContainer.addView(createCardDivider(context));

        // --- SUB-HEADER: КУРСОР И КАРЕТКА ---
        animOptionsContainer.addView(createCardSubheader(context, NothingLocale.tr("Cursor behavior", "Курсор при наборе")));

        TextCheckCell cursorCell = new TextCheckCell(context);
        cursorCell.setBackgroundColor(0x00000000);
        cursorCell.setTextAndCheck(NothingLocale.tr("Smooth cursor", "Плавное движение курсора"), animCtrl.isCursorEnabled(), true);
        animOptionsContainer.addView(cursorCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout cursorDetails = new LinearLayout(context);
        cursorDetails.setOrientation(LinearLayout.VERTICAL);
        cursorDetails.setVisibility(animCtrl.isCursorEnabled() ? View.VISIBLE : View.GONE);

        cursorDetails.addView(createSliderRow(
                context,
                NothingLocale.tr("Cursor speed", "Скорость курсора"),
                10, 50,
                animCtrl.getCursorSpeed(),
                "",
                true,
                val -> animCtrl.setCursorSpeed(Math.round(val))
        ));

        cursorDetails.addView(createSliderRow(
                context,
                NothingLocale.tr("Cursor thickness", "Толщина курсора"),
                1, 10,
                animCtrl.getCursorWidth(),
                "dp",
                true,
                val -> animCtrl.setCursorWidth(Math.round(val))
        ));

        TextCheckCell liquidCursorCell = new TextCheckCell(context);
        liquidCursorCell.setBackgroundColor(0x00000000);
        liquidCursorCell.setTextAndCheck(NothingLocale.tr("Elastic liquid cursor", "Эластичный жидкий курсор"), animCtrl.isLiquidCursorEnabled(), true);
        liquidCursorCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isLiquidCursorEnabled();
            animCtrl.setLiquidCursorEnabled(newVal);
            liquidCursorCell.setChecked(newVal);
        });
        cursorDetails.addView(liquidCursorCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        cursorCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isCursorEnabled();
            animCtrl.setCursorEnabled(newVal);
            cursorCell.setChecked(newVal);
            cursorDetails.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        animOptionsContainer.addView(cursorDetails, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        textAnimMainCell.setOnClickListener(v -> {
            boolean newVal = !animCtrl.isEnabled();
            animCtrl.setEnabled(newVal);
            textAnimMainCell.setChecked(newVal);
            animOptionsContainer.setVisibility(newVal ? View.VISIBLE : View.GONE);
        });

        textAnimCard.addView(animOptionsContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        contentLayout.addView(textAnimCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView animDesc = new TextView(context);
        animDesc.setText(NothingLocale.tr("Smooth letter entrance effects and cursor motion inside all message input fields.", "Плавное появление букв и мягкое скольжение курсора во всех полях ввода."));
        animDesc.setTextColor(NothingTheme.textMuted());
        animDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        animDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(animDesc);

        // ==========================================
        // 3. ТИПОГРАФИКА И ШРИФТЫ
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("App font", "Шрифт приложения")));

        fontCard = new LinearLayout(context);
        fontCard.setOrientation(LinearLayout.VERTICAL);
        fontCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));

        final String[] FONT_CHOICES = new String[]{
                "NType 82",
                "Onest",
                "Geist",
                NothingLocale.tr("System", "Системный")
        };

        final int curFont = Math.max(0, Math.min(FONT_CHOICES.length - 1, NothingVisualsConfig.getFontChoice()));
        final TextView fontSubheader = (TextView) createCardSubheader(context, NothingLocale.tr("Active font: ", "Выбран шрифт: ") + FONT_CHOICES[curFont]);
        fontCard.addView(fontSubheader);

        final TextView fontPreviewText = new TextView(context);
        fontPreviewText.setText(NothingLocale.tr("NothingGram — smooth and clean.\nThe quick brown fox jumps over the lazy dog.", "NothingGram — плавно и стильно.\nСъешь же ещё этих мягких французских булок, ёжик."));
        fontPreviewText.setTextColor(NothingTheme.textPrimary());
        fontPreviewText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        fontPreviewText.setTypeface(tw.nekomimi.nekogram.helpers.TypefaceHelper.getChosenPrimaryFont());
        fontPreviewText.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        fontCard.addView(createSegmentedPillSelector(
                context,
                FONT_CHOICES,
                curFont,
                index -> {
                    NothingVisualsConfig.setFontChoice(index);
                    fontSubheader.setText(NothingLocale.tr("Active font: ", "Выбран шрифт: ") + FONT_CHOICES[index]);
                    fontPreviewText.setTypeface(tw.nekomimi.nekogram.helpers.TypefaceHelper.getChosenPrimaryFont());
                }
        ));

        fontCard.addView(fontPreviewText);

        contentLayout.addView(fontCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView fontDesc = new TextView(context);
        fontDesc.setText(NothingLocale.tr("NType 82 with harmonized Cyrillic support, Onest, Geist or system default. NDot 55 with lowercase letters is used for headers.", "Фирменный NType 82 с доработанной кириллицей, Onest, Geist или системный шрифт. Точечный NDot 55 с прописными и строчными буквами используется в заголовках."));
        fontDesc.setTextColor(NothingTheme.textMuted());
        fontDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        fontDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(fontDesc);

        // ==========================================
        // 4. СКРУГЛЕНИЯ
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("Corner radius", "Скругление углов")));

        radiusCard = new LinearLayout(context);
        radiusCard.setOrientation(LinearLayout.VERTICAL);
        radiusCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));
        radiusCard.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(10));

        radiusPreviewBox = new View(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF r = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                p.setColor(NothingTheme.elevated());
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
        radiusCard.addView(radiusPreviewBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 16, 10, 16, 4));

        radiusCard.addView(createSliderRow(
                context,
                NothingLocale.tr("Interface corner radius", "Радиус углов интерфейса"),
                MIN_RADIUS, MAX_RADIUS,
                currentRadius,
                "dp",
                true,
                val -> {
                    int newRadius = Math.round(val);
                    NothingVisualsConfig.setCornerRadius(newRadius);
                    if (radiusPreviewBox != null) {
                        radiusPreviewBox.invalidate();
                    }
                    updateAllCardsRadius(newRadius);
                }
        ));

        contentLayout.addView(radiusCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView radiusDesc = new TextView(context);
        radiusDesc.setText(NothingLocale.tr("0 dp for sharp corners, 16-24 dp for softer cards and message bubbles.", "0 dp — строгие прямые углы, 16–24 dp — мягкие скруглённые карточки и сообщения."));
        radiusDesc.setTextColor(NothingTheme.textMuted());
        radiusDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        radiusDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(radiusDesc);

        // ==========================================
        // 5. РАЗМЕР СТИКЕРОВ
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("Sticker size", "Размер стикеров")));

        stickerCard = new LinearLayout(context);
        stickerCard.setOrientation(LinearLayout.VERTICAL);
        stickerCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));
        stickerCard.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(10));

        stickerCard.addView(createSliderRow(
                context,
                NothingLocale.tr("Sticker scale in chat", "Масштаб стикеров в чате"),
                MIN_STICKER, MAX_STICKER,
                NothingVisualsConfig.getStickerSize(),
                "pt",
                true,
                val -> NothingVisualsConfig.setStickerSize(val)
        ));

        contentLayout.addView(stickerCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView stickerDesc = new TextView(context);
        stickerDesc.setText(NothingLocale.tr("Adjusts how large stickers appear inside conversations.", "Меняет размер анимированных и обычных стикеров в переписке."));
        stickerDesc.setTextColor(NothingTheme.textMuted());
        stickerDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        stickerDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(stickerDesc);

        // ==========================================
        // 6. ЧИСТЫЙ ИНТЕРФЕЙС
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("Minimalism", "Чистый интерфейс")));

        minCard = new LinearLayout(context);
        minCard.setOrientation(LinearLayout.VERTICAL);
        minCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(currentRadius), NothingTheme.card()));

        TextCheckCell storiesCell = new TextCheckCell(context);
        storiesCell.setBackgroundColor(0x00000000);
        storiesCell.setTextAndCheck(NothingLocale.tr("Hide Stories", "Скрыть Истории сверху"), NaConfig.INSTANCE.getHideStoriesFromHeader().Bool(), true);
        storiesCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getHideStoriesFromHeader().Bool();
            NaConfig.INSTANCE.getHideStoriesFromHeader().setConfigBool(newVal);
            storiesCell.setChecked(newVal);
        });
        minCard.addView(storiesCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell reactionsCell = new TextCheckCell(context);
        reactionsCell.setBackgroundColor(0x00000000);
        reactionsCell.setTextAndCheck(NothingLocale.tr("Hide message reactions", "Скрыть реакции под сообщениями"), NaConfig.INSTANCE.getHideReactions().Bool(), true);
        reactionsCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getHideReactions().Bool();
            NaConfig.INSTANCE.getHideReactions().setConfigBool(newVal);
            reactionsCell.setChecked(newVal);
        });
        minCard.addView(reactionsCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell fabCell = new TextCheckCell(context);
        fabCell.setBackgroundColor(0x00000000);
        fabCell.setTextAndCheck(NothingLocale.tr("Hide compose button", "Скрыть круглую кнопку нового чата"), NaConfig.INSTANCE.getDisableDialogsFloatingButton().Bool(), true);
        fabCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getDisableDialogsFloatingButton().Bool();
            NaConfig.INSTANCE.getDisableDialogsFloatingButton().setConfigBool(newVal);
            fabCell.setChecked(newVal);
        });
        minCard.addView(fabCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell blurCell = new TextCheckCell(context);
        blurCell.setBackgroundColor(0x00000000);
        blurCell.setTextAndCheck(NothingLocale.tr("Disable avatar blur", "Убрать размытие аватарок в профиле"), NaConfig.INSTANCE.getDisableAvatarBlur().Bool(), true);
        blurCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getDisableAvatarBlur().Bool();
            NaConfig.INSTANCE.getDisableAvatarBlur().setConfigBool(newVal);
            blurCell.setChecked(newVal);
        });
        minCard.addView(blurCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell dividersCell = new TextCheckCell(context);
        dividersCell.setBackgroundColor(0x00000000);
        dividersCell.setTextAndCheck(NothingLocale.tr("Hide list dividers", "Скрыть полоски между строками"), NaConfig.INSTANCE.getHideDividers().Bool(), true);
        dividersCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getHideDividers().Bool();
            NaConfig.INSTANCE.getHideDividers().setConfigBool(newVal);
            dividersCell.setChecked(newVal);
        });
        minCard.addView(dividersCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCheckCell ownAvatarCell = new TextCheckCell(context);
        ownAvatarCell.setBackgroundColor(0x00000000);
        ownAvatarCell.setTextAndCheck(
                NothingLocale.tr("Show my avatar in chats", "Показывать мою аватарку в чатах"),
                org.telegram.nothing.gifts.NothingGiftManager.isShowOwnAvatarInChats(),
                false);
        ownAvatarCell.setOnClickListener(v -> {
            boolean newVal = !org.telegram.nothing.gifts.NothingGiftManager.isShowOwnAvatarInChats();
            org.telegram.nothing.gifts.NothingGiftManager.setShowOwnAvatarInChats(newVal);
            ownAvatarCell.setChecked(newVal);
        });
        minCard.addView(ownAvatarCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(minCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 12));

        TextView minDesc = new TextView(context);
        minDesc.setText(NothingLocale.tr("Clean interface from visual clutter for uncompromising Nothing minimalism.", "Очистка интерфейса от лишнего визуального шума для бескомпромиссного минимализма Nothing."));
        minDesc.setTextColor(NothingTheme.textMuted());
        minDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        minDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(minDesc);

        scrollView.addView(contentLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fragmentView = scrollView;
        return fragmentView;
    }

    private void startTypingDemo(EditTextBoldCursor edit) {
        final String[] samplePhrases = new String[]{
                "NothingGram — pure aesthetics.",
                "Плавный ввод текста 120 FPS.",
                "AMOLED Black & NDot typography.",
                "120 FPS нативный движок."
        };
        final int[] state = new int[]{0, 0, 0}; // phraseIdx, charIdx, isDeleting (0=typing, 1=deleting)

        typingRunnable = new Runnable() {
            @Override
            public void run() {
                if (!typingActive || edit == null) {
                    return;
                }
                if (edit.isFocused()) {
                    // Manual typing detected - pause simulation and retry in 3 seconds
                    AndroidUtilities.runOnUIThread(this, 3000);
                    return;
                }
                try {
                    String currPhrase = samplePhrases[state[0]];
                    if (state[2] == 0) {
                        // Typing forward
                        if (state[1] < currPhrase.length()) {
                            char c = currPhrase.charAt(state[1]);
                            state[1]++;
                            edit.append(String.valueOf(c));
                            AndroidUtilities.runOnUIThread(this, 75);
                        } else {
                            state[2] = 1; // Switch to deleting
                            AndroidUtilities.runOnUIThread(this, 1800);
                        }
                    } else {
                        // Deleting backward with delete particles
                        android.text.Editable editable = edit.getText();
                        int len = editable != null ? editable.length() : 0;
                        if (len > 0) {
                            editable.delete(len - 1, len);
                            state[1] = Math.max(0, state[1] - 1);
                            AndroidUtilities.runOnUIThread(this, 35);
                        } else {
                            state[2] = 0; // Switch to next phrase
                            state[1] = 0;
                            state[0] = (state[0] + 1) % samplePhrases.length;
                            AndroidUtilities.runOnUIThread(this, 500);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        AndroidUtilities.runOnUIThread(typingRunnable, 500);
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        typingActive = false;
        if (typingRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(typingRunnable);
            typingRunnable = null;
        }
    }

    private interface OnPillSelectedListener {
        void onSelected(int index);
    }

    private View createSegmentedPillSelector(Context context, String[] items, int selectedIndex, OnPillSelectedListener listener) {
        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hsv.setClipToPadding(false);
        hsv.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(6), AndroidUtilities.dp(16), AndroidUtilities.dp(10));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);

        final View[] pills = new View[items.length];
        final TextView[] textViews = new TextView[items.length];
        final int[] currentIndex = new int[]{selectedIndex};

        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            FrameLayout pill = new FrameLayout(context);
            pill.setClickable(true);
            pill.setFocusable(true);

            TextView tv = new TextView(context);
            tv.setText(items[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            tv.setTypeface(NothingTheme.getNdotFont());
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(8));

            pill.addView(tv, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

            pill.setOnClickListener(v -> {
                if (currentIndex[0] == idx) return;
                currentIndex[0] = idx;
                for (int k = 0; k < items.length; k++) {
                    updatePillStyle(pills[k], textViews[k], k == idx);
                }
                listener.onSelected(idx);
            });

            pills[i] = pill;
            textViews[i] = tv;
            updatePillStyle(pill, tv, i == selectedIndex);

            LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
            if (i > 0) {
                lp.leftMargin = AndroidUtilities.dp(8);
            }
            container.addView(pill, lp);
        }

        hsv.addView(container, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return hsv;
    }

    private void updatePillStyle(View pill, TextView tv, boolean isSelected) {
        if (isSelected) {
            pill.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), NothingTheme.COLOR_NOTHING_RED));
            tv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        } else {
            pill.setBackground(makeRoundedBorder(AndroidUtilities.dp(14), NothingTheme.pillBg(), NothingTheme.borderSubtle()));
            tv.setTextColor(NothingTheme.textSecondary());
        }
    }

    private android.graphics.drawable.GradientDrawable makeRoundedBorder(int radPx, int fill, int stroke) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radPx);
        d.setStroke(AndroidUtilities.dp(1), stroke);
        return d;
    }

    private interface OnSliderChangeListener {
        void onChange(float value);
    }

    private View createSliderRow(Context context, String title, float min, float max, float current, String unit, boolean isInteger, OnSliderChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        topRow.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView valueView = new TextView(context);
        valueView.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        valueView.setTypeface(NothingTheme.getNdotFont());
        if (isInteger) {
            valueView.setText(Math.round(current) + (unit.isEmpty() ? "" : " " + unit));
        } else {
            valueView.setText(String.format(java.util.Locale.US, "%.1f%s", current, unit.isEmpty() ? "" : " " + unit));
        }
        topRow.addView(valueView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        row.addView(topRow);

        SeekBarView seekBar = new SeekBarView(context);
        seekBar.setReportChanges(true);
        seekBar.setColors(NothingTheme.isDarkMode() ? 0x33FFFFFF : 0x26000000, NothingTheme.COLOR_NOTHING_RED);
        float progress = (current - min) / (max - min);
        seekBar.setProgress(progress);
        seekBar.setDelegate((stop, p) -> {
            float val = min + p * (max - min);
            if (isInteger) {
                int intVal = Math.round(val);
                valueView.setText(intVal + (unit.isEmpty() ? "" : " " + unit));
                listener.onChange(intVal);
            } else {
                valueView.setText(String.format(java.util.Locale.US, "%.1f%s", val, unit.isEmpty() ? "" : " " + unit));
                listener.onChange(val);
            }
        });
        row.addView(seekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 34, 0, 4, 0, 0));
        return row;
    }

    private View createCardSubheader(Context context, String title) {
        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(4));
        return tv;
    }

    private View createCardDivider(Context context) {
        View v = new View(context);
        v.setBackgroundColor(NothingTheme.divider());
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1);
        lp.leftMargin = AndroidUtilities.dp(16);
        lp.rightMargin = AndroidUtilities.dp(16);
        lp.topMargin = AndroidUtilities.dp(6);
        lp.bottomMargin = AndroidUtilities.dp(6);
        v.setLayoutParams(lp);
        return v;
    }

    private void updateAllCardsRadius(int radiusDp) {
        int r = AndroidUtilities.dp(radiusDp);
        if (snowCard != null) snowCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        if (motionBlurCard != null) motionBlurCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        if (radiusCard != null) radiusCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        if (stickerCard != null) stickerCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        if (minCard != null) minCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        if (textAnimCard != null) textAnimCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        if (fontCard != null) fontCard.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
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
