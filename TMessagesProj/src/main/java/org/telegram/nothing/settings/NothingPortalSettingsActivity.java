package org.telegram.nothing.settings;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ai.NothingAiSettingsActivity;
import org.telegram.nothing.ai.NothingMascotChatActivity;
import org.telegram.nothing.convenience.NothingConvenienceActivity;
import org.telegram.nothing.convenience.NothingConvenienceConfig;
import org.telegram.nothing.device.NothingDeviceManager;
import org.telegram.nothing.player.NothingMusicTabFragment;
import org.telegram.nothing.plugins.NothingPluginManager;
import org.telegram.nothing.plugins.ui.NothingPluginBuilderActivity;
import org.telegram.nothing.plugins.ui.NothingPluginConsoleActivity;
import org.telegram.nothing.plugins.ui.NothingPluginDocsActivity;
import org.telegram.nothing.plugins.ui.NothingPluginsActivity;
import org.telegram.nothing.security.NothingPrivacyHelper;
import org.telegram.nothing.security.NothingSecurityConfig;
import org.telegram.nothing.security.NothingVaultManager;
import org.telegram.nothing.ssh.NothingSshActivity;
import org.telegram.nothing.ssh.NothingSshConfig;
import org.telegram.nothing.technical.NothingTechnicalActivity;
import org.telegram.nothing.ui.NothingSwitch;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.updates.NothingUpdateController;
import org.telegram.nothing.visuals.NothingLiquidGlassActivity;
import org.telegram.nothing.visuals.NothingMotionBlurController;
import org.telegram.nothing.visuals.NothingVisualsActivity;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.Locale;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.general.GeneralConfig;
import app.exteraless.icons.IconPacksConfig;
import app.exteraless.icons.IconShapeHelper;
import app.exteraless.player.PlayerSheet;
import app.exteraless.settings.OpenExteraAppearanceActivity;
import app.exteraless.settings.OpenExteraAyuMomentsActivity;
import app.exteraless.settings.OpenExteraChatsActivity;
import app.exteraless.settings.OpenExteraCloudActivity;
import app.exteraless.settings.OpenExteraGeneralActivity;
import app.exteraless.settings.OpenExteraGlyphActivity;
import app.exteraless.settings.OpenExteraOtherActivity;
import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.helpers.MainTabsHelper;
import tw.nekomimi.nekogram.helpers.SettingsHelper;
import tw.nekomimi.nekogram.helpers.SettingsSearchResult;
import tw.nekomimi.nekogram.llm.LlmConfig;
import tw.nekomimi.nekogram.settings.GhostModeActivity;
import xyz.nextalone.nagram.NaConfig;

/**
 * NothingGram Settings Hub — "Chocolate Bar" layout.
 * One generous wide block per row, natural human copy, clean version header,
 * dedicated AI Assistant slab, and instant AMOLED / Carbon switching.
 */
public class NothingPortalSettingsActivity extends BaseFragment {

    private static final int MENU_SEARCH = 1;
    private static final int MENU_CLOUD = 2;

    private ScrollView scrollView;
    private EditText searchInput;
    private ImageView searchClearBtn;
    private LinearLayout portalBodyLayout;
    private LinearLayout searchResultsLayout;

    // Themeable containers for live Pure AMOLED <-> Carbon switching
    private View rootContainerView;
    private FrameLayout heroCardView;
    private LinearLayout searchBarView;
    private final ArrayList<View> defaultChocolateCards = new ArrayList<>();
    private final ArrayList<View> accentChocolateCards = new ArrayList<>();
    private final ArrayList<View> neutralPills = new ArrayList<>();

    // Live values refreshed on resume & toggle
    private TextView liquidGlassValue;
    private TextView visualsValue;
    private TextView tabsValue;
    private TextView musicValue;
    private TextView aiModelValue;
    private TextView privacyValue;
    private TextView pluginsValue;
    private TextView autoReplyValue;
    private TextView glyphValue;
    private TextView sshValue;
    private TextView speedValue;

    private NothingSwitch pureAmoledSwitch;
    private NothingSwitch systemCameraSwitch;
    private NothingSwitch videoGesturesSwitch;
    private NothingSwitch peekEverywhereSwitch;
    private NothingSwitch ghostHeaderSwitch;

    private ArrayList<SettingsSearchResult> cachedSearchResults;
    private PortalRadarView radarBackdrop;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("NothingGram Settings", "Настройки NothingGram"));
        actionBar.setAllowOverlayTitle(true);
        actionBar.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
        actionBar.setItemsColor(NothingTheme.COLOR_PURE_WHITE, false);
        actionBar.setTitleColor(NothingTheme.COLOR_PURE_WHITE);
        actionBar.setCastShadows(false);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_SEARCH, R.drawable.outline_header_search);
        menu.addItem(MENU_CLOUD, R.drawable.cloud_sync);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_CLOUD) {
                    presentFragment(new OpenExteraCloudActivity());
                } else if (id == MENU_SEARCH && searchInput != null) {
                    if (scrollView != null) {
                        scrollView.smoothScrollTo(0, 0);
                    }
                    searchInput.requestFocus();
                    AndroidUtilities.showKeyboard(searchInput);
                }
            }
        });

        FrameLayout rootContainer = new FrameLayout(context);
        rootContainerView = rootContainer;
        rootContainer.setBackgroundColor(NothingSecurityConfig.getPortalSurfaceColor());

        scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingSecurityConfig.getPortalSurfaceColor());
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        NothingMotionBlurController.attachScrollView(scrollView);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(10), dp(12), dp(42));

        // 1. Clean Hero Version Card (Logo + Version only)
        content.addView(buildHeroVersionCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // 2. Search Bar
        content.addView(buildSearchBar(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // 3. Inline Search Results Container
        searchResultsLayout = new LinearLayout(context);
        searchResultsLayout.setOrientation(LinearLayout.VERTICAL);
        searchResultsLayout.setVisibility(View.GONE);
        content.addView(searchResultsLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // 4. Main Chocolate-Bar Body (Wide 1-block-per-row slabs)
        portalBodyLayout = new LinearLayout(context);
        portalBodyLayout.setOrientation(LinearLayout.VERTICAL);
        defaultChocolateCards.clear();
        accentChocolateCards.clear();
        neutralPills.clear();

        // --- SECTION A: ВНЕШНИЙ ВИД И ЭКРАН ---
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("Look and display", "Внешний вид и экран")));

        // Wide Slab 1: Liquid Glass Studio (NEW 0.1.9)
        TextView[] lgVal = new TextView[1];
        portalBodyLayout.addView(createChocolateSlab(
                context,
                R.drawable.msg_theme,
                true,
                NothingLocale.tr("Liquid Glass", "Жидкое стекло (Liquid Glass)"),
                NothingLocale.tr("Adjust panel transparency, edge refraction, thickness and backdrop blur", "Настройка прозрачности панелей, силы размытия и преломления краёв"),
                NothingBadgeHelper.KEY_LIQUID_GLASS_STUDIO,
                lgVal,
                v -> presentFragment(new NothingLiquidGlassActivity()),
                null),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        liquidGlassValue = lgVal[0];

        // Wide Slab 2: Visuals, Fonts & Particles
        TextView[] visVal = new TextView[1];
        portalBodyLayout.addView(createChocolateSlab(
                context,
                R.drawable.msg_palette,
                false,
                NothingLocale.tr("Visuals, fonts & effects", "Внешний вид, шрифты и эффекты"),
                NothingLocale.tr("Chat background animations, text effects, corner radius, stickers & fonts", "Анимации на фоне чатов, скругления углов, размер стикеров и выбор шрифта"),
                NothingBadgeHelper.KEY_UPDATED_FONTS,
                visVal,
                v -> presentFragment(new NothingVisualsActivity()),
                null),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        visualsValue = visVal[0];

        // Wide Slab 3: Pure AMOLED #000000 toggle
        pureAmoledSwitch = createChocolateToggleSlab(
                context,
                R.drawable.msg_round_file_s,
                NothingLocale.tr("Pure AMOLED black surface", "Чистый чёрный фон AMOLED #000000"),
                NothingLocale.tr("True deep black cards or soft charcoal surface for comfortable reading", "Глубокий чёрный фон экранов настроек вместо тёмно-серых подложек"),
                NothingSecurityConfig.isPureAmoledPortal(),
                (swView, checked) -> {
                    NothingSecurityConfig.setPureAmoledPortal(checked);
                    applyPortalSurfaceTheme();
                });

        // Wide Slab 4: Bottom Tabs Editor
        TextView[] tabVal = new TextView[1];
        portalBodyLayout.addView(createChocolateSlab(
                context,
                R.drawable.msg_list,
                false,
                NothingLocale.tr("Bottom navigation tabs", "Нижняя панель вкладок"),
                NothingLocale.tr("Choose visible bottom tabs and their order (Chats & Settings stay pinned)", "Убирайте ненужные вкладки и меняйте порядок (кроме Чатов и Настроек)"),
                null,
                tabVal,
                v -> presentFragment(new NothingBottomTabsActivity()),
                null),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        tabsValue = tabVal[0];

        // Wide Slab 5: Music Tab & Player Style (wide block with two clear quick actions)
        portalBodyLayout.addView(buildMusicChocolateCard(context),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // --- SECTION B: ПОМОЩНИК И ИИ (Dedicated wide slab!) ---
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("Assistant & AI", "Помощник и ИИ")));
        portalBodyLayout.addView(buildAssistantChocolateCard(context),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // --- SECTION C: ПРИВАТНОСТЬ И УДОБСТВО ---
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("Privacy & daily controls", "Приватность и удобство")));

        TextView[] privVal = new TextView[1];
        portalBodyLayout.addView(createChocolateSlab(
                context,
                R.drawable.ayu_ghost,
                true,
                NothingLocale.tr("Privacy & Hidden Vault", "Приватность и Скрытый Сейф"),
                NothingLocale.tr("Ghost mode (read & stay invisible), passcodes and hidden chats vault", "Режим призрака (читать без галочек), защита чатов и Скрытый Сейф"),
                null,
                privVal,
                v -> NothingPrivacyHelper.showPrivacyQuickSheet(this, this::refreshPortalTelemetry),
                v -> {
                    presentFragment(new GhostModeActivity());
                    return true;
                }),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        privacyValue = privVal[0];

        portalBodyLayout.addView(buildQuickTogglesChocolateGroup(context),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // --- SECTION D: ПЛАГИНЫ И ИНСТРУМЕНТЫ ---
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("Extensions & tools", "Расширения и инструменты")));

        portalBodyLayout.addView(buildPluginsChocolateCard(context),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        TextView[] autoVal = new TextView[1];
        portalBodyLayout.addView(createChocolateSlab(
                context,
                R.drawable.deproko_baseline_send_24,
                false,
                NothingLocale.tr("Auto-reply & chat tools", "Автоответчик и удобство"),
                NothingLocale.tr("Automatic replies while away, quick actions and messaging helpers", "Автоответы на сообщения, быстрые сценарии и помощники в чатах"),
                null,
                autoVal,
                v -> presentFragment(new NothingConvenienceActivity()),
                null),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        autoReplyValue = autoVal[0];

        TextView[] glyphVal = new TextView[1];
        portalBodyLayout.addView(createChocolateSlab(
                context,
                R.drawable.deproko_baseline_lamp_filled_24,
                false,
                NothingLocale.tr("Device badge & Glyph lights", "Модель устройства и Glyph"),
                NothingLocale.tr("Device label in your profile and rear Glyph LED light patterns", "Отображение модели в профиле и световые эффекты задней панели"),
                null,
                glyphVal,
                v -> presentFragment(new OpenExteraGlyphActivity()),
                null),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        glyphValue = glyphVal[0];

        TextView[] sshVal = new TextView[1];
        portalBodyLayout.addView(createChocolateSlab(
                context,
                R.drawable.baseline_code_24,
                false,
                NothingLocale.tr("SSH server terminal", "Удалённый SSH-терминал"),
                NothingLocale.tr("Saved servers and interactive SSH terminal right inside Telegram", "Сохранённые серверы и удобный SSH-клиент прямо в приложении"),
                null,
                sshVal,
                v -> presentFragment(new NothingSshActivity()),
                null),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));
        sshValue = sshVal[0];

        // --- SECTION E: ЧАТЫ, СКОРОСТЬ И ОБЛАКО ---
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("Behavior & backup", "Поведение и бэкап")));
        portalBodyLayout.addView(buildBehaviorAndSystemCard(context),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        content.addView(portalBodyLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        scrollView.addView(content, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        rootContainer.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        fragmentView = rootContainer;
        applyPortalSurfaceTheme();
        refreshPortalTelemetry();
        return fragmentView;
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (searchInput != null && !TextUtils.isEmpty(searchInput.getText())) {
            if (invoked) {
                searchInput.setText("");
                AndroidUtilities.hideKeyboard(searchInput);
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshPortalTelemetry();
        if (radarBackdrop != null) {
            radarBackdrop.startPulse();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (radarBackdrop != null) {
            radarBackdrop.stopPulse();
        }
    }

    private View buildHeroVersionCard(Context context) {
        FrameLayout card = new FrameLayout(context);
        heroCardView = card;
        card.setBackground(createSurfaceDrawable(24, NothingSecurityConfig.getPortalHeroColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setClipChildren(true);

        radarBackdrop = new PortalRadarView(context);
        card.addView(radarBackdrop, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(18), dp(18), dp(18));

        final Path[] shapePath = new Path[]{null};
        ImageView logo = new ImageView(context) {
            @Override
            public void draw(Canvas canvas) {
                if (shapePath[0] == null) {
                    shapePath[0] = IconShapeHelper.getFinalIconShapePath(62, 62, 16);
                }
                canvas.save();
                canvas.clipPath(shapePath[0]);
                super.draw(canvas);
                canvas.restore();
            }
        };
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
        logo.setImageResource(R.drawable.nothing_icon_foreground);
        logo.setOnClickListener(v -> NothingUpdateController.checkVersion(getParentActivity(), true));
        logo.setOnLongClickListener(v -> {
            IconPacksConfig.toggleSystemIconShape();
            IconShapeHelper.invalidate();
            shapePath[0] = null;
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            v.invalidate();
            return true;
        });
        row.addView(logo, LayoutHelper.createLinear(62, 62, Gravity.CENTER_VERTICAL, 0, 0, 16, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView heroTitle = new TextView(context);
        heroTitle.setText("NothingGram");
        heroTitle.setTypeface(NothingTheme.getNdotFont());
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        heroTitle.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        heroTitle.setSingleLine(true);
        col.addView(heroTitle);

        TextView heroVersion = new TextView(context);
        heroVersion.setText(NothingLocale.tr("Version ", "Версия ") + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
        heroVersion.setTypeface(NothingTheme.getNtypeFont());
        heroVersion.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        heroVersion.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        heroVersion.setSingleLine(true);
        col.addView(heroVersion, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        TextView heroSub = new TextView(context);
        heroSub.setText(NothingLocale.tr(
                "Tap the logo to check for updates",
                "Нажмите на логотип для проверки обновлений"));
        heroSub.setTypeface(NothingTheme.getSecondaryFont());
        heroSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        heroSub.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        col.addView(heroSub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        card.addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return card;
    }

    private View buildSearchBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        searchBarView = bar;
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(4), dp(10), dp(4));
        bar.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalSearchColor(), NothingSecurityConfig.getPortalBorderColor(false)));

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.outline_header_search);
        icon.setColorFilter(NothingTheme.COLOR_TEXT_MUTED, PorterDuff.Mode.SRC_IN);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        bar.addView(icon, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        searchInput = new EditText(context);
        searchInput.setBackground(null);
        searchInput.setHint(NothingLocale.tr("Search settings, visuals or features...", "Поиск настроек, эффектов или разделов..."));
        searchInput.setHintTextColor(0xFF707078);
        searchInput.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        searchInput.setTypeface(NothingTheme.getNtypeFont());
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                filterPortalSearch(s == null ? "" : s.toString());
            }
        });
        bar.addView(searchInput, LayoutHelper.createLinear(0, 42, 1f));

        searchClearBtn = new ImageView(context);
        searchClearBtn.setImageResource(R.drawable.msg_close);
        searchClearBtn.setVisibility(View.GONE);
        searchClearBtn.setColorFilter(NothingTheme.COLOR_NOTHING_RED, PorterDuff.Mode.SRC_IN);
        searchClearBtn.setOnClickListener(v -> {
            if (searchInput != null) {
                searchInput.setText("");
                AndroidUtilities.hideKeyboard(searchInput);
            }
        });
        bar.addView(searchClearBtn, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 4, 0, 4, 0));

        return bar;
    }

    /**
     * Wide full-width "Chocolate Bar" card: 1 block per row, spacious padding, clear title,
     * friendly natural description and current status.
     */
    private View createChocolateSlab(
            Context context,
            int iconRes,
            boolean accentBorder,
            String title,
            String description,
            String badgeKey,
            TextView[] valueRef,
            View.OnClickListener onClick,
            View.OnLongClickListener onLongClick) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(accentBorder)));
        if (accentBorder) {
            accentChocolateCards.add(card);
        } else {
            defaultChocolateCards.add(card);
        }
        applyBounceTouch(card);
        card.setOnClickListener(onClick);
        if (onLongClick != null) {
            card.setOnLongClickListener(onLongClick);
        }

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, accentBorder ? 0x24D71921 : 0xFF1A1A1F,
                accentBorder ? 0x66D71921 : 0x22FFFFFF));
        ImageView iv = new ImageView(context);
        iv.setImageResource(iconRes);
        iv.setColorFilter(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        topRow.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(context);
        titleTv.setText(title);
        titleTv.setTypeface(NothingTheme.getNtypeFont());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        titleTv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(NothingBadgeHelper.makeTitleRow(context, titleTv, badgeKey));

        TextView descTv = new TextView(context);
        descTv.setText(description);
        descTv.setTypeface(NothingTheme.getSecondaryFont());
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.2f);
        descTv.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        descTv.setMaxLines(2);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        topRow.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        if (valueRef != null) {
            TextView valTv = new TextView(context);
            valTv.setTypeface(NothingTheme.getNtypeFont());
            valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
            valTv.setTextColor(accentBorder ? NothingTheme.COLOR_NOTHING_RED : 0xFFB0B0B8);
            valTv.setPadding(dp(10), dp(4), 0, dp(4));
            valTv.setSingleLine(true);
            valTv.setEllipsize(TextUtils.TruncateAt.END);
            topRow.addView(valTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
            valueRef[0] = valTv;
        }

        card.addView(topRow);
        return card;
    }

    private NothingSwitch createChocolateToggleSlab(
            Context context,
            int iconRes,
            String title,
            String description,
            boolean initialChecked,
            NothingSwitch.OnCheckedChangeListener listener) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultChocolateCards.add(card);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, 0xFF1A1A1F, 0x22FFFFFF));
        ImageView iv = new ImageView(context);
        iv.setImageResource(iconRes);
        iv.setColorFilter(NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        card.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(context);
        titleTv.setText(title);
        titleTv.setTypeface(NothingTheme.getNtypeFont());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        titleTv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        textCol.addView(titleTv);

        TextView descTv = new TextView(context);
        descTv.setText(description);
        descTv.setTypeface(NothingTheme.getSecondaryFont());
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.2f);
        descTv.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        descTv.setMaxLines(2);
        textCol.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        card.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(initialChecked, false);
        sw.setOnCheckedChangeListener((view, isChecked) -> {
            listener.onCheckedChanged(view, isChecked);
            refreshPortalTelemetry();
        });
        card.setOnClickListener(v -> sw.performClick());
        card.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        portalBodyLayout.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        return sw;
    }

    private View buildMusicChocolateCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultChocolateCards.add(card);
        card.setOnClickListener(v -> presentFragment(new NothingMusicTabFragment()));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, 0xFF1A1A1F, 0x22FFFFFF));
        ImageView iv = new ImageView(context);
        iv.setImageResource(R.drawable.msg_media);
        iv.setColorFilter(NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        top.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("Music library & player look", "Музыка с телефона и вид плеера"));
        title.setTypeface(NothingTheme.getNtypeFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        title.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        textCol.addView(title);

        TextView desc = new TextView(context);
        desc.setText(NothingLocale.tr("Play local audio files from your device and customize the Nothing player look", "Проигрывание локальных аудиофайлов и настройка стиля плеера Nothing"));
        desc.setTypeface(NothingTheme.getSecondaryFont());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.2f);
        desc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        textCol.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        top.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        musicValue = new TextView(context);
        musicValue.setTypeface(NothingTheme.getNtypeFont());
        musicValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        musicValue.setTextColor(0xFFB0B0B8);
        top.addView(musicValue, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));

        card.addView(top);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);

        actions.addView(createChipButton(context, NothingLocale.tr("Open library", "Открыть музыку"), true,
                v -> presentFragment(new NothingMusicTabFragment())),
                LayoutHelper.createLinear(0, 38, 1f, 0, 0, 6, 0));
        actions.addView(createChipButton(context, NothingLocale.tr("Player design", "Стиль плеера"), false,
                v -> PlayerSheet.openStyleEditor(this)),
                LayoutHelper.createLinear(0, 38, 1f));

        card.addView(actions);
        return card;
    }

    private View buildAssistantChocolateCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(true)));
        accentChocolateCards.add(card);
        card.setOnClickListener(v -> presentFragment(new NothingMascotChatActivity()));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout mascotFrame = new FrameLayout(context);
        mascotFrame.setBackground(createSurfaceDrawable(16, 0x20D71921, 0x66D71921));
        ImageView mascot = new ImageView(context);
        mascot.setImageResource(R.drawable.nothing_mascot_palitra);
        mascot.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mascotFrame.addView(mascot, LayoutHelper.createFrame(44, 48, Gravity.CENTER));
        top.addView(mascotFrame, LayoutHelper.createLinear(56, 56, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("Palitra AI Assistant", "Помощник Палитра"));
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        title.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        textCol.addView(title);

        TextView desc = new TextView(context);
        desc.setText(NothingLocale.tr(
                "Ask anything about client features, find the right option fast, or get help with messages",
                "Подскажет где находится нужная настройка, объяснит возможности и поможет с текстом"));
        desc.setTypeface(NothingTheme.getSecondaryFont());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.2f);
        desc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        textCol.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        aiModelValue = new TextView(context);
        aiModelValue.setTypeface(NothingTheme.getNtypeFont());
        aiModelValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        aiModelValue.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        textCol.addView(aiModelValue, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));

        top.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        card.addView(top);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);

        actions.addView(createChipButton(context, NothingLocale.tr("Open assistant", "Открыть чат"), true,
                v -> presentFragment(new NothingMascotChatActivity())),
                LayoutHelper.createLinear(0, 38, 1f, 0, 0, 6, 0));
        actions.addView(createChipButton(context, NothingLocale.tr("Model & API keys", "Модель и ключи"), false,
                v -> presentFragment(new NothingAiSettingsActivity())),
                LayoutHelper.createLinear(0, 38, 1f));

        card.addView(actions);
        return card;
    }

    private View buildQuickTogglesChocolateGroup(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultChocolateCards.add(card);
        card.setPadding(dp(16), dp(8), dp(16), dp(8));

        systemCameraSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("System camera in gallery picker", "Системная камера при выборе фото"),
                NothingLocale.tr("Opens your phone's default camera app directly from the photo grid", "Открывает родную камеру телефона вместо встроенного превью"),
                NothingSecurityConfig.isSystemCameraInPicker(),
                (swView, checked) -> NothingSecurityConfig.setSystemCameraInPicker(checked));

        addCardHairline(card, context);

        videoGesturesSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Video player swipes & controls", "Свайпы и управление в видео"),
                NothingLocale.tr("Swipe edges for brightness/volume, horizontal seek, screen lock and 1:1 round crop", "Регулировка яркости и громкости по краям, перемотка и режим кружка"),
                NothingSecurityConfig.isVideoGesturesEnabled(),
                (swView, checked) -> NothingSecurityConfig.setVideoGesturesEnabled(checked));

        addCardHairline(card, context);

        peekEverywhereSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Preview chats without reading", "Просмотр чатов без галочек"),
                NothingLocale.tr("Press and hold any chat row to read messages privately", "Удерживайте любой чат для быстрого просмотра без пометки о прочтении"),
                NothingSecurityConfig.isPeekAndPopEverywhere(),
                (swView, checked) -> NothingSecurityConfig.setPeekAndPopEverywhere(checked));

        addCardHairline(card, context);

        ghostHeaderSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Stealth button in chat list bar", "Кнопка невидимки в шапке"),
                NothingLocale.tr("Tap or hold at the top of chats to toggle stealth mode or Vault", "Быстрый доступ к режиму призрака и Сейфу прямо с главного экрана"),
                NothingSecurityConfig.isGhostStatusInHeader(),
                (swView, checked) -> {
                    NothingSecurityConfig.setGhostStatusInHeader(checked);
                    org.telegram.messenger.NotificationCenter.getGlobalInstance()
                            .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                });

        return card;
    }

    private View buildPluginsChocolateCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultChocolateCards.add(card);
        card.setOnClickListener(v -> presentFragment(new NothingPluginsActivity()));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, 0xFF1A1A1F, 0x22FFFFFF));
        ImageView iv = new ImageView(context);
        iv.setImageResource(R.drawable.msg_plugins);
        iv.setColorFilter(NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        top.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("Plugins & extensions", "Плагины и дополнения"));
        title.setTypeface(NothingTheme.getNtypeFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        title.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        col.addView(title);

        TextView desc = new TextView(context);
        desc.setText(NothingLocale.tr("Install custom modules, create scripts, read guides and inspect logs", "Готовые модули, конструктор дополнений, консоль и справка"));
        desc.setTypeface(NothingTheme.getSecondaryFont());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.2f);
        desc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        col.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        top.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        pluginsValue = new TextView(context);
        pluginsValue.setTypeface(NothingTheme.getNtypeFont());
        pluginsValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        pluginsValue.setTextColor(0xFFB0B0B8);
        top.addView(pluginsValue, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));

        card.addView(top);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, 0);
        row.addView(createChipButton(context, NothingLocale.tr("Create", "Создать"), true,
                v -> presentFragment(new NothingPluginBuilderActivity(this::refreshPortalTelemetry))),
                LayoutHelper.createLinear(0, 38, 1f, 0, 0, 6, 0));
        row.addView(createChipButton(context, NothingLocale.tr("Console", "Журнал"), false,
                v -> presentFragment(new NothingPluginConsoleActivity())),
                LayoutHelper.createLinear(0, 38, 1f, 0, 0, 6, 0));
        row.addView(createChipButton(context, NothingLocale.tr("Guide", "Справка"), false,
                v -> presentFragment(new NothingPluginDocsActivity())),
                LayoutHelper.createLinear(0, 38, 1f));

        card.addView(row);
        return card;
    }

    private View buildBehaviorAndSystemCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultChocolateCards.add(card);
        card.setPadding(dp(16), dp(6), dp(16), dp(6));

        speedValue = addSubsystemRow(card, context, R.drawable.msg_speed,
                NothingLocale.tr("Download speed & system behavior", "Скорость загрузки и система"), null, "",
                v -> presentFragment(new NothingTechnicalActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_discussion,
                LocaleController.getString(R.string.OpenExteraChats), null, NothingLocale.tr("Chats", "Чаты"),
                v -> presentFragment(new OpenExteraChatsActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_theme,
                LocaleController.getString(R.string.OpenExteraAppearance), null, NothingLocale.tr("Details", "Детали"),
                v -> presentFragment(new OpenExteraAppearanceActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.ayu_ghost,
                NothingLocale.tr("Message history & deleted logs", "История сообщений и удаления"), null, NothingLocale.tr("History", "История"),
                v -> presentFragment(new OpenExteraAyuMomentsActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_settings_old,
                LocaleController.getString(R.string.OpenExteraGeneral), null, NothingLocale.tr("General", "Общее"),
                v -> presentFragment(new OpenExteraGeneralActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_fave,
                LocaleController.getString(R.string.OpenExteraOther), null, NothingLocale.tr("Other", "Прочее"),
                v -> presentFragment(new OpenExteraOtherActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.cloud_sync,
                NothingLocale.tr("Cloud settings backup", "Облачная копия настроек"), null, NothingLocale.tr("Sync", "Бэкап"),
                v -> presentFragment(new OpenExteraCloudActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_channel,
                LocaleController.getString(R.string.ProfileChannel), null, "@NothingGram_off",
                v -> getMessagesController().openByUserName("NothingGram_off", this, 1));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_help,
                NothingLocale.tr("Check for updates", "Проверить обновления"), null, "v" + BuildConfig.VERSION_NAME,
                v -> NothingUpdateController.checkVersion(getParentActivity(), true));

        return card;
    }

    private NothingSwitch addQuickSwitchRow(LinearLayout parent, Context context, String title, String subtitle,
                                            boolean initialValue, NothingSwitch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(11), dp(2), dp(11));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTypeface(NothingTheme.getNtypeFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        titleView.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        textCol.addView(titleView);

        TextView subView = new TextView(context);
        subView.setText(subtitle);
        subView.setTypeface(NothingTheme.getSecondaryFont());
        subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        subView.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        textCol.addView(subView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        row.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(initialValue, false);
        sw.setOnCheckedChangeListener((view, isChecked) -> {
            listener.onCheckedChanged(view, isChecked);
            refreshPortalTelemetry();
        });
        row.setOnClickListener(v -> sw.performClick());
        row.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return sw;
    }

    private TextView createChipButton(Context context, String text, boolean accent, View.OnClickListener onClick) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setTypeface(NothingTheme.getNtypeFont());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        btn.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        btn.setBackground(createSurfaceDrawable(14, accent ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalPillColor(),
                accent ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalBorderColor(false)));
        if (!accent) {
            neutralPills.add(btn);
        }
        btn.setPadding(dp(8), 0, dp(8), 0);
        applyBounceTouch(btn);
        btn.setOnClickListener(onClick);
        return btn;
    }

    private TextView addSubsystemRow(LinearLayout parent, Context context, int iconRes, String title, String newFeatureKey, String value, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(12), dp(2), dp(12));
        applyBounceTouch(row);
        row.setOnClickListener(onClick);

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setColorFilter(NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        row.addView(icon, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTypeface(NothingTheme.getNtypeFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        titleView.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(NothingBadgeHelper.makeTitleRow(context, titleView, newFeatureKey),
                LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 10, 0));

        TextView valueView = new TextView(context);
        valueView.setText(value);
        valueView.setTypeface(NothingTheme.getNtypeFont());
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        valueView.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        row.addView(valueView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return valueView;
    }

    private void filterPortalSearch(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        if (searchClearBtn != null) {
            searchClearBtn.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (q.isEmpty()) {
            if (searchResultsLayout != null) {
                searchResultsLayout.setVisibility(View.GONE);
                searchResultsLayout.removeAllViews();
            }
            if (portalBodyLayout != null) {
                portalBodyLayout.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (portalBodyLayout != null) {
            portalBodyLayout.setVisibility(View.GONE);
        }
        if (searchResultsLayout == null || getParentActivity() == null) {
            return;
        }
        searchResultsLayout.setVisibility(View.VISIBLE);
        searchResultsLayout.removeAllViews();

        if (cachedSearchResults == null) {
            cachedSearchResults = SettingsHelper.onCreateSearchArray(fragment -> AndroidUtilities.runOnUIThread(() -> {
                try {
                    presentFragment(fragment);
                } catch (Exception ignore) {
                }
            }));
        }

        String lower = q.toLowerCase(Locale.getDefault());
        Context context = getParentActivity();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(16), dp(8), dp(16), dp(8));

        int matched = 0;
        for (int i = 0; i < cachedSearchResults.size(); i++) {
            SettingsSearchResult item = cachedSearchResults.get(i);
            if (item == null || item.searchTitle == null) {
                continue;
            }
            String titleL = item.searchTitle.toLowerCase(Locale.getDefault());
            String p2 = item.path2 != null ? item.path2.toLowerCase(Locale.getDefault()) : "";
            if (!titleL.contains(lower) && !p2.contains(lower)) {
                continue;
            }
            if (matched > 0) {
                addCardHairline(card, context);
            }
            String subtitle = item.path2 != null ? item.path2 : NothingLocale.tr("Settings", "Настройки");
            addSubsystemRow(card, context, item.iconResId != 0 ? item.iconResId : R.drawable.msg_settings_old,
                    item.searchTitle, null, subtitle, v -> {
                        AndroidUtilities.hideKeyboard(searchInput);
                        if (item.openRunnable != null) {
                            item.openRunnable.run();
                        }
                    });
            matched++;
            if (matched >= 32) {
                break;
            }
        }

        if (matched == 0) {
            TextView empty = new TextView(context);
            empty.setText(NothingLocale.tr("No settings matched \"" + q + "\"", "Ничего не найдено: \"" + q + "\""));
            empty.setTypeface(NothingTheme.getNtypeFont());
            empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            empty.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(22), dp(12), dp(22));
            card.addView(empty);
        }
        searchResultsLayout.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void refreshPortalTelemetry() {
        boolean ghostActive = NekoConfig.isGhostModeActive();
        int hiddenCount = NothingVaultManager.getHiddenCount();
        boolean md3Nothing = NothingSecurityConfig.isNothingMd3PlayerStyle();

        if (liquidGlassValue != null) {
            boolean lg = NothingVisualsConfig.isLiquidGlassEnabled();
            int pct = Math.round(NothingVisualsConfig.getLiquidGlassAlpha() * 100f);
            liquidGlassValue.setText(lg ? (pct + "%") : NothingLocale.tr("Off", "Выкл."));
        }
        if (visualsValue != null) {
            boolean snow = NothingVisualsConfig.isSnowflakesEnabled();
            visualsValue.setText(snow ? NothingLocale.tr("Effects on", "Эффекты") : NothingLocale.tr("Clean", "Чисто"));
        }
        if (tabsValue != null) {
            int cnt = MainTabsHelper.getFragmentsCount();
            tabsValue.setText(cnt + " " + NothingLocale.tr("tabs", "вкл."));
        }
        if (musicValue != null) {
            musicValue.setText(md3Nothing ? "Nothing" : NothingLocale.tr("Album", "Обложка"));
        }
        if (aiModelValue != null) {
            int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
            aiModelValue.setText(NothingLocale.tr("Model: ", "Модель: ") + LlmConfig.getEffectiveModelName(preset));
        }
        if (privacyValue != null) {
            String g = ghostActive ? NothingLocale.tr("Ghost on", "Призрак вкл.") : NothingLocale.tr("Visible", "Обычный");
            privacyValue.setText(hiddenCount > 0 ? (g + " · " + hiddenCount) : g);
        }
        if (pluginsValue != null) {
            int count = NothingPluginManager.getInstance().getInstalledPlugins().size();
            pluginsValue.setText(String.valueOf(count));
        }
        if (autoReplyValue != null) {
            autoReplyValue.setText(NothingConvenienceConfig.isAutoResponderEnabled()
                    ? NothingLocale.tr("Active", "Включён")
                    : NothingLocale.tr("Off", "Выкл."));
        }
        if (glyphValue != null) {
            glyphValue.setText(NothingDeviceManager.getModelDisplayName(NothingDeviceManager.getInstance().getEffectiveModel()));
        }
        if (sshValue != null) {
            int hosts = NothingSshConfig.getProfilesCount();
            sshValue.setText(hosts > 0 ? (hosts + " " + NothingLocale.tr("hosts", "серв.")) : NothingLocale.tr("Terminal", "Клиент"));
        }
        if (speedValue != null) {
            int dl = GeneralConfig.INSTANCE.downloadSpeedBoost();
            speedValue.setText(dl == 2 ? NothingLocale.tr("Ultra", "Макс.") : (dl == 1 ? NothingLocale.tr("Fast", "Быстро") : NothingLocale.tr("Normal", "Обычн.")));
        }

        if (pureAmoledSwitch != null) {
            pureAmoledSwitch.setChecked(NothingSecurityConfig.isPureAmoledPortal(), false);
        }
        if (systemCameraSwitch != null) {
            systemCameraSwitch.setChecked(NothingSecurityConfig.isSystemCameraInPicker(), false);
        }
        if (videoGesturesSwitch != null) {
            videoGesturesSwitch.setChecked(NothingSecurityConfig.isVideoGesturesEnabled(), false);
        }
        if (peekEverywhereSwitch != null) {
            peekEverywhereSwitch.setChecked(NothingSecurityConfig.isPeekAndPopEverywhere(), false);
        }
        if (ghostHeaderSwitch != null) {
            ghostHeaderSwitch.setChecked(NothingSecurityConfig.isGhostStatusInHeader(), false);
        }
    }

    private void applyPortalSurfaceTheme() {
        int bgSurface = NothingSecurityConfig.getPortalSurfaceColor();
        int cardFill = NothingSecurityConfig.getPortalCardColor();
        int borderDefault = NothingSecurityConfig.getPortalBorderColor(false);
        int borderAccent = NothingSecurityConfig.getPortalBorderColor(true);
        int pillFill = NothingSecurityConfig.getPortalPillColor();

        if (rootContainerView != null) {
            rootContainerView.setBackgroundColor(bgSurface);
        }
        if (scrollView != null) {
            scrollView.setBackgroundColor(bgSurface);
        }
        if (heroCardView != null) {
            heroCardView.setBackground(createSurfaceDrawable(24, NothingSecurityConfig.getPortalHeroColor(), borderDefault));
        }
        if (searchBarView != null) {
            searchBarView.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalSearchColor(), borderDefault));
        }
        for (int i = 0; i < defaultChocolateCards.size(); i++) {
            defaultChocolateCards.get(i).setBackground(createSurfaceDrawable(20, cardFill, borderDefault));
        }
        for (int i = 0; i < accentChocolateCards.size(); i++) {
            accentChocolateCards.get(i).setBackground(createSurfaceDrawable(20, cardFill, borderAccent));
        }
        for (int i = 0; i < neutralPills.size(); i++) {
            neutralPills.get(i).setBackground(createSurfaceDrawable(14, pillFill, borderDefault));
        }
    }

    private View createSectionLabel(Context context, String label) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setPadding(dp(4), dp(2), dp(4), dp(6));
        return tv;
    }

    private void addCardHairline(LinearLayout parent, Context context) {
        View line = new View(context);
        line.setBackgroundColor(0x16FFFFFF);
        parent.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));
    }

    private static GradientDrawable createSurfaceDrawable(int radiusDp, int fillColor, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(radiusDp));
        gd.setColor(fillColor);
        gd.setStroke(dp(1), strokeColor);
        return gd;
    }

    @SuppressLint("ClickableViewAccessibility")
    private static void applyBounceTouch(View target) {
        target.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(85)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(135)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
            }
            return false;
        });
    }

    /**
     * Subtle animated Nothing OS dot-matrix pulse drawn inside the Hero version header.
     */
    private static class PortalRadarView extends View {
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator pulseAnim;
        private float phase;

        PortalRadarView(Context context) {
            super(context);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(1));
        }

        void startPulse() {
            if (pulseAnim != null) {
                return;
            }
            pulseAnim = ValueAnimator.ofFloat(0f, 1f);
            pulseAnim.setDuration(4200);
            pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnim.setInterpolator(new LinearInterpolator());
            pulseAnim.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            pulseAnim.start();
        }

        void stopPulse() {
            if (pulseAnim != null) {
                pulseAnim.cancel();
                pulseAnim = null;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startPulse();
        }

        @Override
        protected void onDetachedFromWindow() {
            stopPulse();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            int step = dp(16);
            float cx = w * 0.85f;
            float cy = h * 0.35f;
            float maxR = Math.max(w, h) * 0.9f;
            float waveR = phase * maxR;

            for (int x = step / 2; x < w; x += step) {
                for (int y = step / 2; y < h; y += step) {
                    float dx = x - cx;
                    float dy = y - cy;
                    float dist = (float) Math.sqrt(dx * dx + dy * dy);
                    float band = Math.max(0f, 1f - Math.abs(dist - waveR) / dp(42));
                    if (band > 0.05f) {
                        dotPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
                        dotPaint.setAlpha((int) (18 + 52 * band));
                    } else {
                        dotPaint.setColor(0xFFFFFFFF);
                        dotPaint.setAlpha(12);
                    }
                    canvas.drawCircle(x, y, dp(1.1f), dotPaint);
                }
            }
            ringPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
            ringPaint.setAlpha((int) (24 * (1f - phase)));
            canvas.drawCircle(cx, cy, waveR, ringPaint);
        }
    }
}
