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
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ai.NothingAiSettingsActivity;
import org.telegram.nothing.ai.NothingMascotChatActivity;
import org.telegram.nothing.convenience.NothingConvenienceActivity;
import org.telegram.nothing.convenience.NothingConvenienceConfig;
import org.telegram.nothing.device.NothingDeviceManager;
import org.telegram.nothing.gifts.NothingGiftManager;
import org.telegram.nothing.gifts.NothingGiftsActivity;
import org.telegram.nothing.newyear.NothingNewYearConfig;
import org.telegram.nothing.newyear.NothingNewYearGameActivity;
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
import org.telegram.nothing.technical.NothingLogsActivity;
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
import tw.nekomimi.nekogram.helpers.SettingsHelper;
import tw.nekomimi.nekogram.helpers.SettingsSearchResult;
import tw.nekomimi.nekogram.llm.LlmConfig;
import tw.nekomimi.nekogram.settings.GhostModeActivity;
import xyz.nextalone.nagram.NaConfig;

/**
 * NothingGram Settings Hub — clean alternating Bento Grid (2 -> 1 -> 2 -> 1...),
 * every NothingGram category directly reachable as a tile (nothing hidden!),
 * edge-safe scroll animation (last row always settles 100% cleanly at bottom!),
 * smart built-in RU/EN keyword search across all NothingGram + Telegram/extera settings,
 * and ONLY Telegram channel + GitHub links at the bottom.
 */
public class NothingPortalSettingsActivity extends BaseFragment {

    private static final int MENU_SEARCH = 1;
    private static final int MENU_CLOUD = 2;
    private static final String GITHUB_URL = "https://github.com/kaktus-stack/NothingGram";
    private View nyCardView;

    public static NothingPortalSettingsActivity createOpenNyCode() {
        return new NothingPortalSettingsActivity();
    }

    private static final class BentoSlot {
        final View view;
        final View rowAnchor;
        final int dirX;
        final float enterY;
        final int orderIndex;
        float enterProgress = 0f;

        BentoSlot(View view, View rowAnchor, int dirX, float enterY, int orderIndex) {
            this.view = view;
            this.rowAnchor = rowAnchor;
            this.dirX = dirX;
            this.enterY = enterY;
            this.orderIndex = orderIndex;
        }
    }

    private static final class NgSearchEntry {
        final int iconRes;
        final String title;
        final String section;
        final String keywords;
        final Runnable open;

        NgSearchEntry(int iconRes, String title, String section, String keywords, Runnable open) {
            this.iconRes = iconRes;
            this.title = title;
            this.section = section;
            this.keywords = keywords.toLowerCase(Locale.ROOT);
            this.open = open;
        }
    }

    private ScrollView scrollView;
    private EditText searchInput;
    private ImageView searchClearBtn;
    private LinearLayout portalBodyLayout;
    private LinearLayout searchResultsLayout;

    private View rootContainerView;
    private FrameLayout heroCardView;
    private LinearLayout searchBarView;
    private final ArrayList<View> defaultCards = new ArrayList<>();
    private final ArrayList<View> accentCards = new ArrayList<>();
    private final ArrayList<View> neutralPills = new ArrayList<>();
    private final ArrayList<BentoSlot> bentoSlots = new ArrayList<>();
    private ValueAnimator entranceAnimator;
    private boolean entrancePlayed = false;

    private TextView visualsValue;
    private TextView giftsValue;
    private TextView aiModelValue;
    private TextView privacyValue;
    private TextView musicValue;
    private TextView techValue;
    private TextView glyphValue;
    private TextView pluginsValue;
    private TextView autoReplyValue;
    private TextView sshValue;

    private NothingSwitch systemCameraSwitch;
    private NothingSwitch peekEverywhereSwitch;
    private NothingSwitch ghostHeaderSwitch;

    private ArrayList<SettingsSearchResult> cachedSearchResults;
    private ArrayList<NgSearchEntry> ngSearchEntries;
    private PortalRadarView radarBackdrop;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("NothingGram Settings", "Настройки NothingGram"));
        actionBar.setAllowOverlayTitle(true);
        NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);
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
                    if (scrollView != null) scrollView.smoothScrollTo(0, 0);
                    searchInput.requestFocus();
                    AndroidUtilities.showKeyboard(searchInput);
                }
            }
        });

        FrameLayout rootContainer = new FrameLayout(context);
        rootContainerView = rootContainer;
        rootContainer.setBackgroundColor(NothingSecurityConfig.getPortalSurfaceColor());
        rootContainer.setClipChildren(false);

        scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingSecurityConfig.getPortalSurfaceColor());
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        scrollView.setClipChildren(false);
        scrollView.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            updateBentoEdgeTransforms();
            if (NothingVisualsConfig.isMotionBlurEnabled() && NothingVisualsConfig.isMotionBlurScroll()) {
                View target = scrollView.getChildCount() > 0 ? scrollView.getChildAt(0) : scrollView;
                NothingMotionBlurController.onMotionDeltaExternal(target, sx - osx, sy - osy);
            }
        });

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(10), dp(12), dp(42));
        content.setClipChildren(false);

        defaultCards.clear();
        accentCards.clear();
        neutralPills.clear();
        bentoSlots.clear();
        entrancePlayed = false;

        int order = 0;

        // Hero
        View heroCard = buildHeroVersionCard(context);
        content.addView(heroCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 9));
        bentoSlots.add(new BentoSlot(heroCard, heroCard, 0, -dp(76), order++));

        // Smart Search Bar
        View searchBar = buildSearchBar(context);
        content.addView(searchBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 11));
        bentoSlots.add(new BentoSlot(searchBar, searchBar, 1, -dp(32), order++));

        // New Year 2026->2027 Laptop Code Card (active through Jan 7, 2027 inclusive)
        if (NothingNewYearConfig.isEventActive()) {
            nyCardView = buildNewYearLaptopCard(context);
            content.addView(nyCardView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 11));
            bentoSlots.add(new BentoSlot(nyCardView, nyCardView, -1, -dp(18), order++));
        }

        searchResultsLayout = new LinearLayout(context);
        searchResultsLayout.setOrientation(LinearLayout.VERTICAL);
        searchResultsLayout.setVisibility(View.GONE);
        content.addView(searchResultsLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Strict alternating Bento Grid: 2 -> 1 -> 2 -> 1 -> 2 -> 1 -> 2 -> 1
        portalBodyLayout = new LinearLayout(context);
        portalBodyLayout.setOrientation(LinearLayout.VERTICAL);
        portalBodyLayout.setClipChildren(false);

        // ROW 1 [2]: Visuals (unified!) | Gifts
        TextView[] visVal = new TextView[1];
        TextView[] gVal = new TextView[1];
        View tileVisuals = createCompactTile(context, R.drawable.msg_palette, true,
                NothingLocale.tr("Visuals", "Визуалы"),
                NothingLocale.tr("Glass, AMOLED, fonts, tabs, effects, own avatar", "Стекло, AMOLED, шрифты, вкладки, эффекты, аватар"),
                NothingBadgeHelper.KEY_LIQUID_GLASS_STUDIO, visVal,
                v -> presentFragment(new NothingVisualsActivity()));
        visualsValue = visVal[0];

        View tileGifts = createCompactTile(context, R.drawable.msg_gift_premium, true,
                NothingLocale.tr("Gifts", "Подарки"),
                NothingLocale.tr("Collectibles, 3D orbit (2 slots), Larp Award", "Плиточки, 3D-орбита (2 слота), Ларп Авард"),
                NothingBadgeHelper.KEY_NOTHING_GIFTS, gVal,
                v -> presentFragment(new NothingGiftsActivity()));
        giftsValue = gVal[0];
        order = addPairRow(context, portalBodyLayout, tileVisuals, tileGifts, order);

        // ROW 2 [1]: Palitra AI Assistant
        View wideAi = buildAssistantWideCard(context);
        order = addWideRow(portalBodyLayout, wideAi, -1, order);

        // ROW 3 [2]: Privacy & Vault | Music & Player
        TextView[] privVal = new TextView[1];
        TextView[] musVal = new TextView[1];
        View tilePrivacy = createCompactTile(context, R.drawable.ayu_ghost, false,
                NothingLocale.tr("Privacy & Vault", "Приватность и Сейф"),
                NothingLocale.tr("Ghost mode & hidden chats", "Призрак и скрытые чаты"),
                null, privVal,
                v -> NothingPrivacyHelper.showPrivacyQuickSheet(this, this::refreshPortalTelemetry));
        tilePrivacy.setOnLongClickListener(v -> {
            presentFragment(new GhostModeActivity());
            return true;
        });
        privacyValue = privVal[0];

        View tileMusic = createCompactTile(context, R.drawable.msg_media, false,
                NothingLocale.tr("Music & player", "Музыка и плеер"),
                NothingLocale.tr("Local tracks & style (hold)", "Треки · удерживайте для стиля"),
                null, musVal,
                v -> presentFragment(new NothingMusicTabFragment()));
        tileMusic.setOnLongClickListener(v -> {
            PlayerSheet.openStyleEditor(this);
            return true;
        });
        musicValue = musVal[0];
        order = addPairRow(context, portalBodyLayout, tilePrivacy, tileMusic, order);

        // ROW 4 [1]: Technical & System (wide slab with direct chips: Speed / Logs / Backup / Chats)
        View wideTech = buildTechnicalWideCard(context);
        order = addWideRow(portalBodyLayout, wideTech, 1, order);

        // ROW 5 [2]: Nothing & Glyph | Plugins
        TextView[] glyphVal = new TextView[1];
        TextView[] plugVal = new TextView[1];
        View tileGlyph = createCompactTile(context, R.drawable.deproko_baseline_lamp_filled_24, false,
                NothingLocale.tr("Nothing & Glyph", "Нафинги и Glyph"),
                NothingLocale.tr("Device badge & LED lights", "Модель, бейдж и подсветка"),
                null, glyphVal,
                v -> presentFragment(new OpenExteraGlyphActivity()));
        glyphValue = glyphVal[0];

        View tilePlugins = createCompactTile(context, R.drawable.msg_plugins, false,
                NothingLocale.tr("Plugins", "Плагины"),
                NothingLocale.tr("Modules, builder, console", "Модули, конструктор, логи"),
                null, plugVal,
                v -> presentFragment(new NothingPluginsActivity()));
        pluginsValue = plugVal[0];
        order = addPairRow(context, portalBodyLayout, tileGlyph, tilePlugins, order);

        // ROW 6 [1]: Quick Daily Toggles (System Camera / Preview without reading / Ghost button)
        View wideQuick = buildQuickTogglesWideCard(context);
        order = addWideRow(portalBodyLayout, wideQuick, -1, order);

        // ROW 7 [2]: Auto-reply | SSH Terminal
        TextView[] autoVal = new TextView[1];
        TextView[] sshVal = new TextView[1];
        View tileAuto = createCompactTile(context, R.drawable.deproko_baseline_send_24, false,
                NothingLocale.tr("Auto-reply", "Автоответчик"),
                NothingLocale.tr("Away replies & chat tools", "Автоответы и сценарии"),
                null, autoVal,
                v -> presentFragment(new NothingConvenienceActivity()));
        autoReplyValue = autoVal[0];

        View tileSsh = createCompactTile(context, R.drawable.baseline_code_24, false,
                NothingLocale.tr("SSH Terminal", "SSH-терминал"),
                NothingLocale.tr("Saved servers & shell", "Сохранённые серверы"),
                null, sshVal,
                v -> presentFragment(new NothingSshActivity()));
        sshValue = sshVal[0];
        order = addPairRow(context, portalBodyLayout, tileAuto, tileSsh, order);

        // ROW 8 [1]: Links ONLY — Telegram Channel & GitHub!
        View wideLinks = buildLinksCard(context);
        addWideRow(portalBodyLayout, wideLinks, 1, order);

        content.addView(portalBodyLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        scrollView.addView(content, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        rootContainer.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        fragmentView = rootContainer;
        applyPortalSurfaceTheme();
        refreshPortalTelemetry();

        prepareEntranceHidden();
        scrollView.post(this::startEntranceAnimation);
        return fragmentView;
    }

    private View buildNewYearLaptopCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), 0x88D71921));
        accentCards.add(card);

        LinearLayout head = new LinearLayout(context);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ng_ny_laptop_icon);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        head.addView(icon, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(context);
        title.setText("Новый год у Кактуса · 31.12");
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        title.setTextColor(NothingTheme.textPrimary());
        textCol.addView(title);

        TextView sub = new TextView(context);
        sub.setText("Новогодний квест и подарок · до 7 января");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        sub.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        textCol.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        head.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        card.addView(head, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 11));

        TextView actionBtn = new TextView(context);
        actionBtn.setText("Прийти к Кактусу на Новый год →");
        actionBtn.setTypeface(NothingTheme.getNdotFont());
        actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.8f);
        actionBtn.setTextColor(android.graphics.Color.WHITE);
        actionBtn.setGravity(Gravity.CENTER);
        actionBtn.setPadding(dp(14), 0, dp(14), 0);
        actionBtn.setBackground(createSurfaceDrawable(15, NothingTheme.COLOR_NOTHING_RED, NothingTheme.COLOR_NOTHING_RED));
        actionBtn.setOnClickListener(v -> {
            if (getParentActivity() != null) {
                getParentActivity().startActivity(new android.content.Intent(getParentActivity(), NothingNewYearGameActivity.class));
            }
        });
        card.setOnClickListener(v -> actionBtn.performClick());
        card.addView(actionBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));
        return card;
    }

    private View buildAssistantWideCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(13));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(true)));
        accentCards.add(card);
        card.setOnClickListener(v -> presentFragment(new NothingMascotChatActivity()));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout mascotFrame = new FrameLayout(context);
        mascotFrame.setBackground(createSurfaceDrawable(15, 0x20D71921, 0x66D71921));
        ImageView mascot = new ImageView(context);
        mascot.setImageResource(R.drawable.nothing_mascot_palitra);
        mascot.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mascotFrame.addView(mascot, LayoutHelper.createFrame(40, 44, Gravity.CENTER));
        top.addView(mascotFrame, LayoutHelper.createLinear(50, 50, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("Palitra AI Assistant", "Палитра ИИ-помощник"));
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.5f);
        title.setTextColor(NothingTheme.textPrimary());
        col.addView(title);

        aiModelValue = new TextView(context);
        aiModelValue.setTypeface(NothingTheme.getNtypeFont());
        aiModelValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        aiModelValue.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        col.addView(aiModelValue, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        top.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        card.addView(top);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, 0);
        actions.addView(createChipButton(context, NothingLocale.tr("Open chat", "Открыть чат"), true,
                v -> presentFragment(new NothingMascotChatActivity())), LayoutHelper.createLinear(0, 36, 1f, 0, 0, 5, 0));
        actions.addView(createChipButton(context, NothingLocale.tr("Model & keys", "Модель и ключи"), false,
                v -> presentFragment(new NothingAiSettingsActivity())), LayoutHelper.createLinear(0, 36, 1f, 5, 0, 0, 0));
        card.addView(actions);
        return card;
    }

    private View buildTechnicalWideCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(13));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);
        card.setOnClickListener(v -> presentFragment(new NothingTechnicalActivity()));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, NothingTheme.pillBg(), NothingTheme.borderSubtle()));
        ImageView iv = new ImageView(context);
        iv.setImageResource(R.drawable.msg_speed);
        iv.setColorFilter(NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        top.addView(iconBox, LayoutHelper.createLinear(42, 42, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("Technical & system", "Техничка и система"));
        title.setTypeface(NothingTheme.getNtypeFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        title.setTextColor(NothingTheme.textPrimary());
        col.addView(title);

        TextView desc = new TextView(context);
        desc.setText(NothingLocale.tr("Speed boost, logs, cloud backup, chats & history", "Скорость, логи, облачный бэкап, чаты и история"));
        desc.setTypeface(NothingTheme.getSecondaryFont());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.8f);
        desc.setTextColor(NothingTheme.textMuted());
        col.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        top.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        techValue = new TextView(context);
        techValue.setTypeface(NothingTheme.getNtypeFont());
        techValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.8f);
        techValue.setTextColor(NothingTheme.textMuted());
        top.addView(techValue);
        card.addView(top);

        LinearLayout row1 = new LinearLayout(context);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(10), 0, 0);
        row1.addView(createChipButton(context, NothingLocale.tr("Speed", "Скорость"), true,
                v -> presentFragment(new NothingTechnicalActivity())), LayoutHelper.createLinear(0, 36, 1f, 0, 0, 4, 0));
        row1.addView(createChipButton(context, NothingLocale.tr("Logs", "Логи"), false,
                v -> presentFragment(new NothingLogsActivity())), LayoutHelper.createLinear(0, 36, 1f, 4, 0, 4, 0));
        row1.addView(createChipButton(context, NothingLocale.tr("Backup", "Бэкап"), false,
                v -> presentFragment(new OpenExteraCloudActivity())), LayoutHelper.createLinear(0, 36, 1f, 4, 0, 0, 0));
        card.addView(row1);

        LinearLayout row2 = new LinearLayout(context);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(7), 0, 0);
        row2.addView(createChipButton(context, NothingLocale.tr("Chats", "Чаты"), false,
                v -> presentFragment(new OpenExteraChatsActivity())), LayoutHelper.createLinear(0, 34, 1f, 0, 0, 4, 0));
        row2.addView(createChipButton(context, NothingLocale.tr("History", "История"), false,
                v -> presentFragment(new OpenExteraAyuMomentsActivity())), LayoutHelper.createLinear(0, 34, 1f, 4, 0, 4, 0));
        row2.addView(createChipButton(context, NothingLocale.tr("General", "Общее"), false,
                v -> presentFragment(new OpenExteraGeneralActivity())), LayoutHelper.createLinear(0, 34, 1f, 4, 0, 4, 0));
        row2.addView(createChipButton(context, NothingLocale.tr("Other", "Прочее"), false,
                v -> presentFragment(new OpenExteraOtherActivity())), LayoutHelper.createLinear(0, 34, 1f, 4, 0, 0, 0));
        card.addView(row2);
        return card;
    }

    private View buildQuickTogglesWideCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);
        card.setPadding(dp(16), dp(6), dp(16), dp(6));

        systemCameraSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("System camera in gallery picker", "Системная камера при выборе фото"),
                NothingSecurityConfig.isSystemCameraInPicker(),
                (sw, c) -> NothingSecurityConfig.setSystemCameraInPicker(c));
        addCardHairline(card, context);

        peekEverywhereSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Preview chats without reading", "Просмотр чатов без галочек"),
                NothingSecurityConfig.isPeekAndPopEverywhere(),
                (sw, c) -> NothingSecurityConfig.setPeekAndPopEverywhere(c));
        addCardHairline(card, context);

        ghostHeaderSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Stealth button in chat list bar", "Кнопка невидимки в шапке"),
                NothingSecurityConfig.isGhostStatusInHeader(),
                (sw, c) -> {
                    NothingSecurityConfig.setGhostStatusInHeader(c);
                    org.telegram.messenger.NotificationCenter.getGlobalInstance()
                            .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                });
        return card;
    }

    private NothingSwitch addQuickSwitchRow(LinearLayout parent, Context context, String title,
                                            boolean initialValue, NothingSwitch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(11), dp(2), dp(11));

        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTypeface(NothingTheme.getNtypeFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        tv.setTextColor(NothingTheme.textPrimary());
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(initialValue, false);
        sw.setOnCheckedChangeListener((view, checked) -> {
            listener.onCheckedChanged(view, checked);
            refreshPortalTelemetry();
        });
        row.setOnClickListener(v -> sw.performClick());
        row.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return sw;
    }

    private View buildLinksCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);

        card.addView(createChipButton(context, "Telegram · @NothingGram_off", true,
                v -> getMessagesController().openByUserName("NothingGram_off", this, 1)),
                LayoutHelper.createLinear(0, 44, 1f, 0, 0, 5, 0));

        card.addView(createChipButton(context, "GitHub", false,
                v -> Browser.openUrl(getParentActivity(), GITHUB_URL)),
                LayoutHelper.createLinear(0, 44, 1f, 5, 0, 0, 0));
        return card;
    }

    private int addPairRow(Context context, LinearLayout parent, View left, View right, int order) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.addView(left, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, 0, 0, 5, 0));
        row.addView(right, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, 5, 0, 0, 0));
        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 9));
        bentoSlots.add(new BentoSlot(left, row, -1, 0f, order));
        bentoSlots.add(new BentoSlot(right, row, 1, 0f, order));
        return order + 1;
    }

    private int addWideRow(LinearLayout parent, View card, int dirX, int order) {
        parent.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 9));
        bentoSlots.add(new BentoSlot(card, card, dirX, dp(16), order));
        return order + 1;
    }

    private void prepareEntranceHidden() {
        int sw = Math.max(dp(320), AndroidUtilities.displaySize.x);
        for (int i = 0; i < bentoSlots.size(); i++) {
            BentoSlot s = bentoSlots.get(i);
            s.enterProgress = 0f;
            float dx = s.dirX == 0 ? 0f : s.dirX * (sw * 0.90f);
            s.view.setTranslationX(dx);
            s.view.setTranslationY(s.enterY);
            s.view.setScaleX(0.90f);
            s.view.setScaleY(0.90f);
            s.view.setAlpha(0f);
        }
    }

    private void startEntranceAnimation() {
        if (entrancePlayed || fragmentView == null) return;
        entrancePlayed = true;
        if (entranceAnimator != null) entranceAnimator.cancel();
        entranceAnimator = ValueAnimator.ofFloat(0f, 1f);
        entranceAnimator.setDuration(680);
        entranceAnimator.setStartDelay(40);
        entranceAnimator.setInterpolator(new LinearInterpolator());
        final OvershootInterpolator ease = new OvershootInterpolator(0.68f);
        entranceAnimator.addUpdateListener(anim -> {
            float raw = (float) anim.getAnimatedValue();
            for (int i = 0; i < bentoSlots.size(); i++) {
                BentoSlot s = bentoSlots.get(i);
                float delay = Math.min(0.42f, s.orderIndex * 0.052f);
                float local = (raw - delay) / Math.max(0.2f, 1f - delay);
                if (local < 0f) local = 0f;
                else if (local > 1f) local = 1f;
                s.enterProgress = ease.getInterpolation(local);
            }
            updateBentoEdgeTransforms();
        });
        entranceAnimator.start();
    }

    private void updateBentoEdgeTransforms() {
        if (scrollView == null || scrollView.getChildCount() == 0) return;
        final int viewH = scrollView.getHeight();
        final int viewW = Math.max(scrollView.getWidth(), AndroidUtilities.displaySize.x);
        if (viewH <= 0 || viewW <= 0) return;

        final int scrollY = scrollView.getScrollY();
        final int contentH = scrollView.getChildAt(0).getHeight();
        final int maxScrollY = Math.max(0, contentH - viewH);
        final float maxShift = viewW * 0.85f;
        final float topZone = dp(92);
        final float botZone = dp(96);

        // Smoothly damp edge exit to 0 when at top (scrollY=0) or bottom (scrollY=maxScrollY),
        // or when content fits without scrolling — guarantees the LAST ROW always lands 100% cleanly!
        final float topFactor = maxScrollY <= 0 ? 0f : Math.max(0f, Math.min(1f, scrollY / topZone));
        final float botFactor = maxScrollY <= 0 ? 0f : Math.max(0f, Math.min(1f, (maxScrollY - scrollY) / botZone));

        boolean searching = searchResultsLayout != null && searchResultsLayout.getVisibility() == View.VISIBLE;

        for (int i = 0; i < bentoSlots.size(); i++) {
            BentoSlot s = bentoSlots.get(i);
            if (searching && s.rowAnchor != heroCardView && s.rowAnchor != searchBarView) continue;

            float rowTop = getTopRelativeToScrollContent(s.rowAnchor) - scrollY;
            float rowH = Math.max(1f, s.rowAnchor.getHeight());
            float rowCenter = rowTop + rowH * 0.5f;

            float pTop = 0f;
            if (s.orderIndex >= 2 && topFactor > 0.01f && rowCenter < topZone) {
                pTop = (topZone - rowCenter) / Math.max(1f, topZone + rowH * 0.55f);
                pTop = Math.max(0f, Math.min(1f, pTop)) * topFactor;
            }
            float pBot = 0f;
            if (s.orderIndex >= 2 && botFactor > 0.01f && rowCenter > viewH - botZone) {
                pBot = (rowCenter - (viewH - botZone)) / Math.max(1f, botZone + rowH * 0.55f);
                pBot = Math.max(0f, Math.min(1f, pBot)) * botFactor;
            }

            float scrollP = Math.max(pTop, pBot);
            float scrollCurve = scrollP * scrollP * 0.55f + scrollP * 0.45f;
            float enterRemain = Math.max(0f, 1f - s.enterProgress);

            if (s.dirX == 0) {
                s.view.setTranslationX(0f);
                s.view.setTranslationY(s.enterY * enterRemain);
                s.view.setAlpha(Math.max(0f, Math.min(1f, s.enterProgress)));
                float sc = 0.90f + 0.10f * s.enterProgress;
                s.view.setScaleX(sc);
                s.view.setScaleY(sc);
                continue;
            }

            float tx = s.dirX * maxShift * (enterRemain < 0f ? enterRemain * 0.16f : (enterRemain + (s.enterProgress > 0.25f ? scrollCurve : 0f)));
            float ty = s.enterY * Math.max(0f, enterRemain);
            float edgeFade = Math.max(0f, 1f - Math.max(0f, enterRemain) * 1.15f - scrollP * 0.90f);
            float scale = Math.max(0.85f, 1f - Math.max(0f, enterRemain) * 0.10f - scrollCurve * 0.07f);

            s.view.setTranslationX(tx);
            s.view.setTranslationY(ty);
            s.view.setAlpha(Math.min(1f, edgeFade));
            s.view.setScaleX(scale);
            s.view.setScaleY(scale);
        }
    }

    private float getTopRelativeToScrollContent(View v) {
        if (scrollView == null || scrollView.getChildCount() == 0) return 0f;
        View rootContent = scrollView.getChildAt(0);
        float y = 0f;
        View cur = v;
        while (cur != null && cur != rootContent) {
            y += cur.getTop();
            if (cur.getParent() instanceof View) cur = (View) cur.getParent();
            else break;
        }
        return y;
    }

    private void ensureSearchIndex() {
        if (ngSearchEntries == null) {
            ngSearchEntries = new ArrayList<>();
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_theme, "Жидкое стекло (Liquid Glass)", "Визуалы",
                    "liquid glass стекло прозрачность блюр размытие цвет rgb преломление ior блик рамка пиксели чёткость уши тень капсула",
                    () -> presentFragment(new NothingLiquidGlassActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_palette, "Визуалы и эффекты", "Визуалы",
                    "visuals визуалы оформление внешний вид частицы снег сакура матрица дождь листопад motion blur размытие в движении углы скругление стикеры минимализм",
                    () -> presentFragment(new NothingVisualsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_round_file_s, "Чистый чёрный AMOLED #000000", "Визуалы",
                    "amoled амолед черный чёрный тема фон dark carbon карбон",
                    () -> presentFragment(new NothingVisualsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_palette, "Шрифты (NType 82, NDot 55, Onest, Geist)", "Визуалы",
                    "font шрифт типографика ntype ndot onest geist кириллица",
                    () -> presentFragment(new NothingVisualsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_list, "Нижняя панель вкладок", "Визуалы",
                    "tabs вкладки нижняя панель меню навигация порядок скрыть",
                    () -> presentFragment(new NothingBottomTabsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_palette, "Анимация краёв при прокрутке", "Визуалы",
                    "edge motion выезд разъезд края скролл прокрутка анимация чаты сообщения",
                    () -> presentFragment(new NothingVisualsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_palette, "Показывать мою аватарку в чатах", "Визуалы / Подарки",
                    "avatar аватар аватарка своя отключить скрыть в чате сообщения",
                    () -> presentFragment(new NothingVisualsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_gift_premium, "Подарки NothingGram", "Подарки",
                    "gifts подарки орбита слоты девочка смерть yes ларп авард larp award свечение узоры дубликаты echo студия",
                    () -> presentFragment(new NothingGiftsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_bot, "Палитра ИИ-помощник", "ИИ",
                    "ai ии палитра palitra бот помощник ассистент чат",
                    () -> presentFragment(new NothingMascotChatActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_bot, "Модель ИИ и API-ключи", "ИИ",
                    "llm api ключ токен модель gemini openai openrouter нейросеть",
                    () -> presentFragment(new NothingAiSettingsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.ayu_ghost, "Приватность, режим призрака и Сейф", "Приватность",
                    "privacy приватность ghost призрак невидимка галочки читать скрытый сейф vault пароль",
                    () -> NothingPrivacyHelper.showPrivacyQuickSheet(this, this::refreshPortalTelemetry)));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.ayu_ghost, "Расширенный режим призрака", "Приватность",
                    "ghost mode призрак онлайн печатает прочтение",
                    () -> presentFragment(new GhostModeActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_media, "Музыка с телефона (локальная библиотека)", "Плеер",
                    "music музыка плеер локальные файлы треки аудио",
                    () -> presentFragment(new NothingMusicTabFragment())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_theme, "Стиль плеера", "Плеер",
                    "player design стиль плеера обложка nothing",
                    () -> PlayerSheet.openStyleEditor(this)));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_speed, "Техничка, скорость загрузки и сеть", "Техничка",
                    "technical техничка speed скорость загрузка upload download сеть буст",
                    () -> presentFragment(new NothingTechnicalActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_speed, "Логи и диагностика", "Техничка",
                    "logs логи ошибки краш диагностика",
                    () -> presentFragment(new NothingLogsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.deproko_baseline_lamp_filled_24, "Нафинги, модель устройства и Glyph", "Нафинги",
                    "nothing cmf glyph глиф подсветка модель бейдж телефон устройство",
                    () -> presentFragment(new OpenExteraGlyphActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_plugins, "Плагины и дополнения", "Плагины",
                    "plugins плагины модули скрипты расширения",
                    () -> presentFragment(new NothingPluginsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_plugins, "Конструктор плагинов", "Плагины",
                    "builder конструктор создать плагин",
                    () -> presentFragment(new NothingPluginBuilderActivity(this::refreshPortalTelemetry))));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_plugins, "Журнал / консоль плагинов", "Плагины",
                    "console консоль журнал плагинов",
                    () -> presentFragment(new NothingPluginConsoleActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_plugins, "Справка по плагинам", "Плагины",
                    "docs справка документация api плагинов",
                    () -> presentFragment(new NothingPluginDocsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.deproko_baseline_send_24, "Автоответчик и удобство", "Инструменты",
                    "auto reply автоответчик автоответ удобство сценарии",
                    () -> presentFragment(new NothingConvenienceActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.baseline_code_24, "SSH-терминал", "Инструменты",
                    "ssh terminal терминал сервер хост консоль",
                    () -> presentFragment(new NothingSshActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_discussion, "Настройки чатов (extera)", "Чаты",
                    "chats чаты сообщения extera настройка",
                    () -> presentFragment(new OpenExteraChatsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_theme, "Детали оформления (extera)", "Визуалы",
                    "appearance оформление детали extera",
                    () -> presentFragment(new OpenExteraAppearanceActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.ayu_ghost, "История сообщений и удаления", "Чаты",
                    "ayu history история удалённые удаления правки",
                    () -> presentFragment(new OpenExteraAyuMomentsActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_settings_old, "Общие настройки (extera)", "Техничка",
                    "general общие extera",
                    () -> presentFragment(new OpenExteraGeneralActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_fave, "Прочие настройки (extera)", "Техничка",
                    "other прочее extera",
                    () -> presentFragment(new OpenExteraOtherActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.cloud_sync, "Облачная копия настроек", "Техничка",
                    "cloud backup облако бэкап синк синхронизация",
                    () -> presentFragment(new OpenExteraCloudActivity())));
            ngSearchEntries.add(new NgSearchEntry(R.drawable.msg_help, "Проверить обновления (OTA)", "Обновления",
                    "update ota обновление версия скачать",
                    () -> NothingUpdateController.checkVersion(getParentActivity(), true)));
        }
        if (cachedSearchResults == null) {
            cachedSearchResults = SettingsHelper.onCreateSearchArray(fragment -> AndroidUtilities.runOnUIThread(() -> {
                try { presentFragment(fragment); } catch (Exception ignore) {}
            }));
        }
    }

    private void filterPortalSearch(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        if (searchClearBtn != null) searchClearBtn.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
        if (q.isEmpty()) {
            if (searchResultsLayout != null) { searchResultsLayout.setVisibility(View.GONE); searchResultsLayout.removeAllViews(); }
            if (portalBodyLayout != null) portalBodyLayout.setVisibility(View.VISIBLE);
            if (scrollView != null) scrollView.post(this::updateBentoEdgeTransforms);
            return;
        }
        if (portalBodyLayout != null) portalBodyLayout.setVisibility(View.GONE);
        if (searchResultsLayout == null || getParentActivity() == null) return;
        searchResultsLayout.setVisibility(View.VISIBLE);
        searchResultsLayout.removeAllViews();
        ensureSearchIndex();

        String lower = q.toLowerCase(Locale.ROOT);
        String[] tokens = lower.split("\\s+");
        Context context = getParentActivity();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(16), dp(8), dp(16), dp(8));

        int matched = 0;
        // 1. Search NothingGram unified index first (supports RU/EN synonyms!)
        for (NgSearchEntry e : ngSearchEntries) {
            String hay = (e.title + " " + e.section + " " + e.keywords).toLowerCase(Locale.ROOT);
            boolean ok = true;
            for (String tok : tokens) {
                if (!hay.contains(tok)) { ok = false; break; }
            }
            if (!ok) continue;
            if (matched > 0) addCardHairline(card, context);
            addSearchRow(card, context, e.iconRes, e.title, e.section, e.open);
            matched++;
            if (matched >= 32) break;
        }
        // 2. Append standard Telegram / extera search matches
        if (matched < 32 && cachedSearchResults != null) {
            for (int i = 0; i < cachedSearchResults.size(); i++) {
                SettingsSearchResult item = cachedSearchResults.get(i);
                if (item == null || item.searchTitle == null) continue;
                String hay = (item.searchTitle + " " + (item.path2 != null ? item.path2 : "")).toLowerCase(Locale.ROOT);
                boolean ok = true;
                for (String tok : tokens) {
                    if (!hay.contains(tok)) { ok = false; break; }
                }
                if (!ok) continue;
                if (matched > 0) addCardHairline(card, context);
                addSearchRow(card, context, item.iconResId != 0 ? item.iconResId : R.drawable.msg_settings_old,
                        item.searchTitle, item.path2 != null ? item.path2 : "",
                        () -> { if (item.openRunnable != null) item.openRunnable.run(); });
                matched++;
                if (matched >= 40) break;
            }
        }
        if (matched == 0) {
            TextView empty = new TextView(context);
            empty.setText(NothingLocale.tr("Nothing matched \"" + q + "\"", "Ничего не найдено: \"" + q + "\""));
            empty.setTypeface(NothingTheme.getNtypeFont());
            empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            empty.setTextColor(NothingTheme.textMuted());
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(22), dp(12), dp(22));
            card.addView(empty);
        }
        searchResultsLayout.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addSearchRow(LinearLayout card, Context context, int iconRes, String title, String subtitle, Runnable open) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(12), dp(2), dp(12));
        applyBounceTouch(row);
        row.setOnClickListener(v -> {
            AndroidUtilities.hideKeyboard(searchInput);
            if (open != null) open.run();
        });
        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setColorFilter(NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
        row.addView(icon, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTypeface(NothingTheme.getNtypeFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
        tv.setTextColor(NothingTheme.textPrimary());
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        if (!TextUtils.isEmpty(subtitle)) {
            TextView sub = new TextView(context);
            sub.setText(subtitle);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.2f);
            sub.setTextColor(NothingTheme.COLOR_NOTHING_RED);
            sub.setSingleLine(true);
            row.addView(sub);
        }
        card.addView(row);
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
        applyPortalSurfaceTheme();
        refreshPortalTelemetry();
        if (radarBackdrop != null) radarBackdrop.startPulse();
        if (entrancePlayed && scrollView != null) scrollView.post(this::updateBentoEdgeTransforms);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (radarBackdrop != null) radarBackdrop.stopPulse();
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (entranceAnimator != null) { entranceAnimator.cancel(); entranceAnimator = null; }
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
        row.setPadding(dp(18), dp(15), dp(18), dp(15));

        final Path[] shapePath = new Path[]{null};
        ImageView logo = new ImageView(context) {
            @Override
            public void draw(Canvas canvas) {
                if (shapePath[0] == null) shapePath[0] = IconShapeHelper.getFinalIconShapePath(56, 56, 15);
                canvas.save();
                canvas.clipPath(shapePath[0]);
                super.draw(canvas);
                canvas.restore();
            }
        };
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackgroundColor(NothingTheme.bg());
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
        row.addView(logo, LayoutHelper.createLinear(56, 56, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView heroTitle = new TextView(context);
        heroTitle.setText("NothingGram");
        heroTitle.setTypeface(NothingTheme.getNdotFont());
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
        heroTitle.setTextColor(NothingTheme.textPrimary());
        col.addView(heroTitle);

        TextView heroVersion = new TextView(context);
        heroVersion.setText(NothingLocale.tr("Version ", "Версия ") + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
        heroVersion.setTypeface(NothingTheme.getNtypeFont());
        heroVersion.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
        heroVersion.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        col.addView(heroVersion, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        TextView heroSub = new TextView(context);
        heroSub.setText(NothingLocale.tr("Tap logo to check updates", "Нажмите на логотип для проверки обновлений"));
        heroSub.setTypeface(NothingTheme.getSecondaryFont());
        heroSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.4f);
        heroSub.setTextColor(NothingTheme.textMuted());
        col.addView(heroSub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        card.addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return card;
    }

    private View buildSearchBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        searchBarView = bar;
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(3), dp(10), dp(3));
        bar.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalSearchColor(), NothingSecurityConfig.getPortalBorderColor(false)));

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.outline_header_search);
        icon.setColorFilter(NothingTheme.textMuted(), PorterDuff.Mode.SRC_IN);
        bar.addView(icon, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        searchInput = new EditText(context);
        searchInput.setBackground(null);
        searchInput.setHint(NothingLocale.tr("Search settings (glass, gifts, ssh, fonts...)", "Поиск: стекло, подарки, аватар, ssh, шрифт..."));
        searchInput.setHintTextColor(0xFF707078);
        searchInput.setTextColor(NothingTheme.textPrimary());
        searchInput.setTypeface(NothingTheme.getNtypeFont());
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.8f);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { filterPortalSearch(s == null ? "" : s.toString()); }
        });
        bar.addView(searchInput, LayoutHelper.createLinear(0, 42, 1f));

        searchClearBtn = new ImageView(context);
        searchClearBtn.setImageResource(R.drawable.msg_close);
        searchClearBtn.setVisibility(View.GONE);
        searchClearBtn.setColorFilter(NothingTheme.COLOR_NOTHING_RED, PorterDuff.Mode.SRC_IN);
        searchClearBtn.setOnClickListener(v -> {
            if (searchInput != null) { searchInput.setText(""); AndroidUtilities.hideKeyboard(searchInput); }
        });
        bar.addView(searchClearBtn, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 4, 0, 4, 0));
        return bar;
    }

    private View createCompactTile(Context context, int iconRes, boolean accentBorder, String title, String subtitle,
                                   String badgeKey, TextView[] valueRef, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setMinimumHeight(dp(114));
        card.setPadding(dp(14), dp(14), dp(14), dp(13));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(accentBorder)));
        if (accentBorder) accentCards.add(card);
        else defaultCards.add(card);
        applyBounceTouch(card);
        card.setOnClickListener(onClick);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(13, accentBorder ? 0x24D71921 : NothingTheme.pillBg(),
                accentBorder ? 0x66D71921 : NothingTheme.borderSubtle()));
        ImageView iv = new ImageView(context);
        iv.setImageResource(iconRes);
        iv.setColorFilter(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(20, 20, Gravity.CENTER));
        topRow.addView(iconBox, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));

        topRow.addView(new View(context), LayoutHelper.createLinear(0, 1, 1f));

        if (badgeKey != null && NothingBadgeHelper.isNew(badgeKey)) {
            topRow.addView(NothingBadgeHelper.createNewPill(context),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        } else if (valueRef != null) {
            TextView valTv = new TextView(context);
            valTv.setTypeface(NothingTheme.getNtypeFont());
            valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.2f);
            valTv.setTextColor(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());
            topRow.addView(valTv);
            valueRef[0] = valTv;
        }
        card.addView(topRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 11));

        TextView titleTv = new TextView(context);
        titleTv.setText(title);
        titleTv.setTypeface(NothingTheme.getNtypeFont());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        titleTv.setTextColor(NothingTheme.textPrimary());
        titleTv.setSingleLine(true);
        card.addView(titleTv);

        TextView descTv = new TextView(context);
        descTv.setText(subtitle);
        descTv.setTypeface(NothingTheme.getSecondaryFont());
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.3f);
        descTv.setTextColor(NothingTheme.textMuted());
        descTv.setMaxLines(2);
        card.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        if (badgeKey != null && NothingBadgeHelper.isNew(badgeKey) && valueRef != null) {
            TextView valTv = new TextView(context);
            valTv.setTypeface(NothingTheme.getNtypeFont());
            valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
            valTv.setTextColor(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());
            card.addView(valTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
            valueRef[0] = valTv;
        }
        return card;
    }

    private TextView createChipButton(Context context, String text, boolean accent, View.OnClickListener onClick) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setTypeface(NothingTheme.getNtypeFont());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        btn.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        btn.setBackground(createSurfaceDrawable(13, accent ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalPillColor(),
                accent ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalBorderColor(false)));
        if (!accent) neutralPills.add(btn);
        btn.setPadding(dp(6), 0, dp(6), 0);
        applyBounceTouch(btn);
        btn.setOnClickListener(onClick);
        return btn;
    }

    private void refreshPortalTelemetry() {
        if (visualsValue != null) {
            int q = NothingVisualsConfig.getLiquidGlassQuality();
            visualsValue.setText(q + "x · " + (NothingSecurityConfig.isPureAmoledPortal() ? "AMOLED" : "Carbon"));
        }
        if (giftsValue != null) {
            long uid = org.telegram.messenger.UserConfig.getInstance(currentAccount).getClientUserId();
            int cnt = NothingGiftManager.getEquippedGifts(uid).size();
            giftsValue.setText(cnt > 0 ? (cnt + "/2") : NothingLocale.tr("Studio", "Студия"));
        }
        if (aiModelValue != null) {
            int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
            aiModelValue.setText(LlmConfig.getEffectiveModelName(preset));
        }
        if (privacyValue != null) {
            boolean g = NekoConfig.isGhostModeActive();
            int h = NothingVaultManager.getHiddenCount();
            privacyValue.setText((g ? "Ghost" : NothingLocale.tr("Off", "Выкл.")) + (h > 0 ? " · " + h : ""));
        }
        if (musicValue != null) {
            musicValue.setText(NothingSecurityConfig.isNothingMd3PlayerStyle() ? "Nothing" : NothingLocale.tr("Album", "Обложка"));
        }
        if (techValue != null) {
            int dl = GeneralConfig.INSTANCE.downloadSpeedBoost();
            techValue.setText(dl == 2 ? NothingLocale.tr("Ultra", "Макс.") : (dl == 1 ? NothingLocale.tr("Fast", "Быстро") : NothingLocale.tr("Normal", "Обычн.")));
        }
        if (glyphValue != null) {
            glyphValue.setText(NothingDeviceManager.getModelDisplayName(NothingDeviceManager.getInstance().getEffectiveModel()));
        }
        if (pluginsValue != null) {
            pluginsValue.setText(String.valueOf(NothingPluginManager.getInstance().getInstalledPlugins().size()));
        }
        if (autoReplyValue != null) {
            autoReplyValue.setText(NothingConvenienceConfig.isAutoResponderEnabled() ? NothingLocale.tr("On", "Вкл.") : NothingLocale.tr("Off", "Выкл."));
        }
        if (sshValue != null) {
            int hosts = NothingSshConfig.getProfilesCount();
            sshValue.setText(hosts > 0 ? String.valueOf(hosts) : NothingLocale.tr("Shell", "Клиент"));
        }
        if (systemCameraSwitch != null) systemCameraSwitch.setChecked(NothingSecurityConfig.isSystemCameraInPicker(), false);
        if (peekEverywhereSwitch != null) peekEverywhereSwitch.setChecked(NothingSecurityConfig.isPeekAndPopEverywhere(), false);
        if (ghostHeaderSwitch != null) ghostHeaderSwitch.setChecked(NothingSecurityConfig.isGhostStatusInHeader(), false);
    }

    private void applyPortalSurfaceTheme() {
        int bgSurface = NothingSecurityConfig.getPortalSurfaceColor();
        int cardFill = NothingSecurityConfig.getPortalCardColor();
        int borderDefault = NothingSecurityConfig.getPortalBorderColor(false);
        int borderAccent = NothingSecurityConfig.getPortalBorderColor(true);
        int pillFill = NothingSecurityConfig.getPortalPillColor();

        if (rootContainerView != null) rootContainerView.setBackgroundColor(bgSurface);
        if (scrollView != null) scrollView.setBackgroundColor(bgSurface);
        if (heroCardView != null) heroCardView.setBackground(createSurfaceDrawable(24, NothingSecurityConfig.getPortalHeroColor(), borderDefault));
        if (searchBarView != null) searchBarView.setBackground(createSurfaceDrawable(20, NothingSecurityConfig.getPortalSearchColor(), borderDefault));
        for (int i = 0; i < defaultCards.size(); i++) defaultCards.get(i).setBackground(createSurfaceDrawable(22, cardFill, borderDefault));
        for (int i = 0; i < accentCards.size(); i++) accentCards.get(i).setBackground(createSurfaceDrawable(22, cardFill, borderAccent));
        for (int i = 0; i < neutralPills.size(); i++) neutralPills.get(i).setBackground(createSurfaceDrawable(13, pillFill, borderDefault));
    }

    private void addCardHairline(LinearLayout parent, Context context) {
        View line = new View(context);
        line.setBackgroundColor(NothingTheme.divider());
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
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(130).setInterpolator(new DecelerateInterpolator()).start();
                    break;
            }
            return false;
        });
    }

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
            if (pulseAnim != null) return;
            pulseAnim = ValueAnimator.ofFloat(0f, 1f);
            pulseAnim.setDuration(4200);
            pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnim.setInterpolator(new LinearInterpolator());
            pulseAnim.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
            pulseAnim.start();
        }

        void stopPulse() {
            if (pulseAnim != null) { pulseAnim.cancel(); pulseAnim = null; }
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); startPulse(); }
        @Override protected void onDetachedFromWindow() { stopPulse(); super.onDetachedFromWindow(); }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            int step = dp(16);
            float cx = w * 0.85f, cy = h * 0.35f, waveR = phase * Math.max(w, h) * 0.9f;
            for (int x = step / 2; x < w; x += step) {
                for (int y = step / 2; y < h; y += step) {
                    float dist = (float) Math.hypot(x - cx, y - cy);
                    float band = Math.max(0f, 1f - Math.abs(dist - waveR) / dp(42));
                    if (band > 0.05f) { dotPaint.setColor(NothingTheme.COLOR_NOTHING_RED); dotPaint.setAlpha((int) (18 + 52 * band)); }
                    else { dotPaint.setColor(NothingTheme.textPrimary()); dotPaint.setAlpha(NothingTheme.isDarkMode() ? 12 : 18); }
                    canvas.drawCircle(x, y, dp(1.1f), dotPaint);
                }
            }
            ringPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
            ringPaint.setAlpha((int) (24 * (1f - phase)));
            canvas.drawCircle(cx, cy, waveR, ringPaint);
        }
    }
}
