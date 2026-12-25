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
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ai.NothingAiSettingsActivity;
import org.telegram.nothing.ai.NothingMascotChatActivity;
import org.telegram.nothing.convenience.NothingConvenienceActivity;
import org.telegram.nothing.convenience.NothingConvenienceConfig;
import org.telegram.nothing.device.NothingDeviceManager;
import org.telegram.nothing.gifts.NothingGiftManager;
import org.telegram.nothing.gifts.NothingGiftsActivity;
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
 * NothingGram Settings Hub — alternating Bento Tile Grid (2 tiles -> 1 wide -> 2 -> 1...)
 * with dramatic entrance reveal from all screen edges and continuous scroll-edge
 * split-slide animations.
 */
public class NothingPortalSettingsActivity extends BaseFragment {

    private static final int MENU_SEARCH = 1;
    private static final int MENU_CLOUD = 2;

    /** Tracks each animated bento tile or wide card for entrance & scroll-edge motion. */
    private static final class BentoSlot {
        final View view;
        final View rowAnchor;
        final int dirX;       // -1 = left, +1 = right, 0 = vertical-center entrance
        final float enterY;   // extra vertical offset during initial reveal
        final int orderIndex; // stagger index
        float enterProgress = 0f;

        BentoSlot(View view, View rowAnchor, int dirX, float enterY, int orderIndex) {
            this.view = view;
            this.rowAnchor = rowAnchor;
            this.dirX = dirX;
            this.enterY = enterY;
            this.orderIndex = orderIndex;
        }
    }

    private ScrollView scrollView;
    private EditText searchInput;
    private ImageView searchClearBtn;
    private LinearLayout portalBodyLayout;
    private LinearLayout searchResultsLayout;

    // Themeable containers for live Pure AMOLED <-> Carbon switching
    private View rootContainerView;
    private FrameLayout heroCardView;
    private LinearLayout searchBarView;
    private final ArrayList<View> defaultCards = new ArrayList<>();
    private final ArrayList<View> accentCards = new ArrayList<>();
    private final ArrayList<View> neutralPills = new ArrayList<>();
    private final ArrayList<BentoSlot> bentoSlots = new ArrayList<>();
    private ValueAnimator entranceAnimator;
    private boolean entrancePlayed = false;

    // Live telemetry values refreshed on resume & toggle
    private TextView liquidGlassValue;
    private TextView visualsValue;
    private TextView giftsValue;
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
    private NothingSwitch peekEverywhereSwitch;
    private NothingSwitch ghostHeaderSwitch;

    private ArrayList<SettingsSearchResult> cachedSearchResults;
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
        content.setPadding(dp(12), dp(10), dp(12), dp(46));
        content.setClipChildren(false);

        defaultCards.clear();
        accentCards.clear();
        neutralPills.clear();
        bentoSlots.clear();
        entrancePlayed = false;

        int order = 0;

        // Top 1: Hero Version Card (enters from top)
        View heroCard = buildHeroVersionCard(context);
        content.addView(heroCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 9));
        bentoSlots.add(new BentoSlot(heroCard, heroCard, 0, -dp(90), order++));

        // Top 2: Search Bar (enters from top/side)
        View searchBar = buildSearchBar(context);
        content.addView(searchBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));
        bentoSlots.add(new BentoSlot(searchBar, searchBar, 1, -dp(40), order++));

        // Inline Search Results
        searchResultsLayout = new LinearLayout(context);
        searchResultsLayout.setOrientation(LinearLayout.VERTICAL);
        searchResultsLayout.setVisibility(View.GONE);
        content.addView(searchResultsLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Alternating Bento Grid Body: 2 -> 1 -> 2 -> 1 -> 2 -> 1 -> 2 -> 1 -> 2 -> 1 -> 2 -> 1
        portalBodyLayout = new LinearLayout(context);
        portalBodyLayout.setOrientation(LinearLayout.VERTICAL);
        portalBodyLayout.setClipChildren(false);

        // --- TIER 1 (2 tiles): Liquid Glass | Visuals & Effects ---
        TextView[] lgVal = new TextView[1];
        TextView[] visVal = new TextView[1];
        View tileGlass = createCompactTile(context, R.drawable.msg_theme, true,
                NothingLocale.tr("Liquid Glass", "Жидкое стекло"),
                NothingLocale.tr("Blur & refraction", "Прозрачность и грани"),
                NothingBadgeHelper.KEY_LIQUID_GLASS_STUDIO, lgVal,
                v -> presentFragment(new NothingLiquidGlassActivity()));
        liquidGlassValue = lgVal[0];

        View tileVisuals = createCompactTile(context, R.drawable.msg_palette, false,
                NothingLocale.tr("Visuals", "Внешний вид"),
                NothingLocale.tr("Fonts, particles & edge motion", "Шрифты, эффекты и выезд"),
                NothingBadgeHelper.KEY_EDGE_MOTION, visVal,
                v -> presentFragment(new NothingVisualsActivity()));
        visualsValue = visVal[0];
        order = addPairRow(context, portalBodyLayout, tileGlass, tileVisuals, order);

        // --- TIER 2 (1 wide): NothingGram Gifts ---
        TextView[] giftsVal = new TextView[1];
        View wideGifts = createWideSlab(context, R.drawable.msg_gift_premium, true,
                NothingLocale.tr("NothingGram Gifts", "Подарки NothingGram"),
                NothingLocale.tr("Collectible tiles, glowing comet tails & 3D orbit around avatars", "Коллекционные плиточки, 3D-орбита вокруг аватарок и витрина в профиле"),
                NothingBadgeHelper.KEY_NOTHING_GIFTS, giftsVal,
                v -> presentFragment(new NothingGiftsActivity()), null);
        giftsValue = giftsVal[0];
        order = addWideRow(portalBodyLayout, wideGifts, -1, order);

        // --- TIER 3 (2 tiles): Pure AMOLED Switch | Bottom Tabs ---
        View[] amoledHolder = new View[1];
        pureAmoledSwitch = createCompactToggleTile(context, R.drawable.msg_round_file_s,
                NothingLocale.tr("Pure AMOLED", "AMOLED #000"),
                NothingLocale.tr("Deep black cards", "Глубокий чёрный"),
                NothingSecurityConfig.isPureAmoledPortal(),
                (sw, checked) -> {
                    NothingSecurityConfig.setPureAmoledPortal(checked);
                    applyPortalSurfaceTheme();
                }, amoledHolder);

        TextView[] tabVal = new TextView[1];
        View tileTabs = createCompactTile(context, R.drawable.msg_list, false,
                NothingLocale.tr("Bottom tabs", "Нижние вкладки"),
                NothingLocale.tr("Order & visibility", "Состав и порядок"),
                null, tabVal,
                v -> presentFragment(new NothingBottomTabsActivity()));
        tabsValue = tabVal[0];
        order = addPairRow(context, portalBodyLayout, amoledHolder[0], tileTabs, order);

        // --- TIER 4 (1 wide): Palitra AI Assistant ---
        View wideAi = buildAssistantWideCard(context);
        order = addWideRow(portalBodyLayout, wideAi, 1, order);

        // --- TIER 5 (2 tiles): Privacy & Vault | Auto-reply ---
        TextView[] privVal = new TextView[1];
        View tilePrivacy = createCompactTile(context, R.drawable.ayu_ghost, true,
                NothingLocale.tr("Privacy & Vault", "Приватность"),
                NothingLocale.tr("Ghost & hidden chats", "Призрак и Сейф"),
                null, privVal,
                v -> NothingPrivacyHelper.showPrivacyQuickSheet(this, this::refreshPortalTelemetry));
        tilePrivacy.setOnLongClickListener(v -> {
            presentFragment(new GhostModeActivity());
            return true;
        });
        privacyValue = privVal[0];

        TextView[] autoVal = new TextView[1];
        View tileAuto = createCompactTile(context, R.drawable.deproko_baseline_send_24, false,
                NothingLocale.tr("Auto-reply", "Автоответчик"),
                NothingLocale.tr("Smart chat tools", "Сценарии в чатах"),
                null, autoVal,
                v -> presentFragment(new NothingConvenienceActivity()));
        autoReplyValue = autoVal[0];
        order = addPairRow(context, portalBodyLayout, tilePrivacy, tileAuto, order);

        // --- TIER 6 (1 wide): Music Library & Player Style ---
        View wideMusic = buildMusicWideCard(context);
        order = addWideRow(portalBodyLayout, wideMusic, -1, order);

        // --- TIER 7 (2 tiles): Device & Glyph | SSH Terminal ---
        TextView[] glyphVal = new TextView[1];
        View tileGlyph = createCompactTile(context, R.drawable.deproko_baseline_lamp_filled_24, false,
                NothingLocale.tr("Device & Glyph", "Glyph и модель"),
                NothingLocale.tr("Badge & LEDs", "Бейдж и подсветка"),
                null, glyphVal,
                v -> presentFragment(new OpenExteraGlyphActivity()));
        glyphValue = glyphVal[0];

        TextView[] sshVal = new TextView[1];
        View tileSsh = createCompactTile(context, R.drawable.baseline_code_24, false,
                NothingLocale.tr("SSH Terminal", "SSH-клиент"),
                NothingLocale.tr("Saved servers", "Удалённые серверы"),
                null, sshVal,
                v -> presentFragment(new NothingSshActivity()));
        sshValue = sshVal[0];
        order = addPairRow(context, portalBodyLayout, tileGlyph, tileSsh, order);

        // --- TIER 8 (1 wide): Plugins & Extensions ---
        View widePlugins = buildPluginsWideCard(context);
        order = addWideRow(portalBodyLayout, widePlugins, 1, order);

        // --- TIER 9 (2 tiles): Speed & System | Check Updates ---
        TextView[] spdVal = new TextView[1];
        View tileSpeed = createCompactTile(context, R.drawable.msg_speed, false,
                NothingLocale.tr("Speed & System", "Скорость"),
                NothingLocale.tr("Downloads & engine", "Загрузки и сеть"),
                null, spdVal,
                v -> presentFragment(new NothingTechnicalActivity()));
        speedValue = spdVal[0];

        TextView[] updVal = new TextView[1];
        View tileUpdates = createCompactTile(context, R.drawable.msg_help, false,
                NothingLocale.tr("Updates", "Обновления"),
                NothingLocale.tr("Tap to check OTA", "Проверить версию"),
                null, updVal,
                v -> NothingUpdateController.checkVersion(getParentActivity(), true));
        if (updVal[0] != null) updVal[0].setText("v" + BuildConfig.VERSION_NAME);
        order = addPairRow(context, portalBodyLayout, tileSpeed, tileUpdates, order);

        // --- TIER 10 (1 wide): Daily Quick Toggles ---
        View wideQuick = buildQuickTogglesWideGroup(context);
        order = addWideRow(portalBodyLayout, wideQuick, -1, order);

        // --- TIER 11 (2 tiles): Chat Settings | Message History ---
        View tileChats = createCompactTile(context, R.drawable.msg_discussion, false,
                LocaleController.getString(R.string.OpenExteraChats),
                NothingLocale.tr("Fine-tune chats", "Тонкая настройка"),
                null, null,
                v -> presentFragment(new OpenExteraChatsActivity()));

        View tileHistory = createCompactTile(context, R.drawable.ayu_ghost, false,
                NothingLocale.tr("Deleted logs", "История"),
                NothingLocale.tr("Edits & deleted", "Удалённые и правки"),
                null, null,
                v -> presentFragment(new OpenExteraAyuMomentsActivity()));
        order = addPairRow(context, portalBodyLayout, tileChats, tileHistory, order);

        // --- TIER 12 (1 wide): Extra, Backup & Channel ---
        View wideExtra = buildBehaviorAndSystemCard(context);
        addWideRow(portalBodyLayout, wideExtra, 1, order);

        content.addView(portalBodyLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        scrollView.addView(content, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        rootContainer.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        fragmentView = rootContainer;
        applyPortalSurfaceTheme();
        refreshPortalTelemetry();

        // Start completely off-screen, then burst in smoothly from all edges once laid out!
        prepareEntranceHidden();
        scrollView.post(this::startEntranceAnimation);

        return fragmentView;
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
        bentoSlots.add(new BentoSlot(card, card, dirX, dp(22), order));
        return order + 1;
    }

    private void prepareEntranceHidden() {
        int sw = Math.max(dp(320), AndroidUtilities.displaySize.x);
        for (int i = 0; i < bentoSlots.size(); i++) {
            BentoSlot s = bentoSlots.get(i);
            s.enterProgress = 0f;
            float dx = s.dirX == 0 ? 0f : s.dirX * (sw * 0.92f);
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
        if (entranceAnimator != null) {
            entranceAnimator.cancel();
        }
        entranceAnimator = ValueAnimator.ofFloat(0f, 1f);
        entranceAnimator.setDuration(720);
        entranceAnimator.setStartDelay(55);
        entranceAnimator.setInterpolator(new LinearInterpolator());
        final OvershootInterpolator ease = new OvershootInterpolator(0.72f);
        entranceAnimator.addUpdateListener(anim -> {
            float raw = (float) anim.getAnimatedValue();
            for (int i = 0; i < bentoSlots.size(); i++) {
                BentoSlot s = bentoSlots.get(i);
                float delay = Math.min(0.46f, s.orderIndex * 0.052f);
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
        if (scrollView == null || portalBodyLayout == null) return;
        final int viewH = scrollView.getHeight();
        final int viewW = Math.max(scrollView.getWidth(), AndroidUtilities.displaySize.x);
        if (viewH <= 0 || viewW <= 0) return;

        final int scrollY = scrollView.getScrollY();
        final float maxShift = viewW * 0.88f;
        final float topZone = dp(105);
        final float botZone = dp(115);

        // When user is actively searching, leave search results crisp and static
        boolean searching = searchResultsLayout != null && searchResultsLayout.getVisibility() == View.VISIBLE;

        for (int i = 0; i < bentoSlots.size(); i++) {
            BentoSlot s = bentoSlots.get(i);
            if (searching && s.rowAnchor != heroCardView && s.rowAnchor != searchBarView) {
                continue;
            }
            // Compute row Y in scrollView content coordinates
            float rowTop = getTopRelativeToScrollContent(s.rowAnchor) - scrollY;
            float rowH = Math.max(1f, s.rowAnchor.getHeight());
            float rowCenter = rowTop + rowH * 0.5f;

            // Scroll-edge exit progress at top (0 = well inside, 1 = off-screen above)
            float pTop = 0f;
            if (s.orderIndex >= 2 && rowCenter < topZone) {
                pTop = (topZone - rowCenter) / Math.max(1f, topZone + rowH * 0.55f);
                if (pTop < 0f) pTop = 0f;
                else if (pTop > 1f) pTop = 1f;
            }

            // Scroll-edge exit/entry progress at bottom (0 = well inside, 1 = off-screen below)
            float pBot = 0f;
            if (s.orderIndex >= 2 && rowCenter > viewH - botZone) {
                pBot = (rowCenter - (viewH - botZone)) / Math.max(1f, botZone + rowH * 0.55f);
                if (pBot < 0f) pBot = 0f;
                else if (pBot > 1f) pBot = 1f;
            }

            float scrollP = Math.max(pTop, pBot);
            float scrollCurve = scrollP * scrollP * 0.55f + scrollP * 0.45f;

            // Combine entrance reveal (starts 1 -> 0) and scroll edge exit (0 -> 1)
            float enterRemain = Math.max(0f, 1f - s.enterProgress);
            float combinedDir = (s.dirX == 0 ? 0f : s.dirX);
            if (s.dirX == 0) {
                // Hero slides vertically out/in during entrance, no horizontal split
                s.view.setTranslationX(0f);
                s.view.setTranslationY(s.enterY * enterRemain);
                float alpha = Math.max(0f, Math.min(1f, s.enterProgress));
                s.view.setAlpha(alpha);
                float sc = 0.90f + 0.10f * s.enterProgress;
                s.view.setScaleX(sc);
                s.view.setScaleY(sc);
                continue;
            }

            float tx = combinedDir * maxShift * (enterRemain + (s.enterProgress > 0.25f ? scrollCurve : 0f));
            if (enterRemain < 0f) {
                // Subtle overshoot settle from OvershootInterpolator
                tx = combinedDir * maxShift * enterRemain * 0.18f;
            }
            float ty = s.enterY * Math.max(0f, enterRemain);
            float edgeFade = Math.max(0f, 1f - Math.max(0f, enterRemain) * 1.15f - scrollP * 0.92f);
            float scale = Math.max(0.82f, 1f - Math.max(0f, enterRemain) * 0.10f - scrollCurve * 0.09f);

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
            if (cur.getParent() instanceof View) {
                cur = (View) cur.getParent();
            } else {
                break;
            }
        }
        return y;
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
        if (entrancePlayed && scrollView != null) {
            scrollView.post(this::updateBentoEdgeTransforms);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (radarBackdrop != null) {
            radarBackdrop.stopPulse();
        }
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (entranceAnimator != null) {
            entranceAnimator.cancel();
            entranceAnimator = null;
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
        row.addView(logo, LayoutHelper.createLinear(62, 62, Gravity.CENTER_VERTICAL, 0, 0, 16, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView heroTitle = new TextView(context);
        heroTitle.setText("NothingGram");
        heroTitle.setTypeface(NothingTheme.getNdotFont());
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        heroTitle.setTextColor(NothingTheme.textPrimary());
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
        heroSub.setTextColor(NothingTheme.textMuted());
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
        icon.setColorFilter(NothingTheme.textMuted(), PorterDuff.Mode.SRC_IN);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        bar.addView(icon, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        searchInput = new EditText(context);
        searchInput.setBackground(null);
        searchInput.setHint(NothingLocale.tr("Search settings, visuals or features...", "Поиск настроек, эффектов или разделов..."));
        searchInput.setHintTextColor(0xFF707078);
        searchInput.setTextColor(NothingTheme.textPrimary());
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

    /** Compact square-ish bento tile (used 2-per-row). */
    private View createCompactTile(
            Context context,
            int iconRes,
            boolean accentBorder,
            String title,
            String subtitle,
            String badgeKey,
            TextView[] valueRef,
            View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setMinimumHeight(dp(116));
        card.setPadding(dp(14), dp(14), dp(14), dp(13));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(accentBorder)));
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
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconBox.addView(iv, LayoutHelper.createFrame(20, 20, Gravity.CENTER));
        topRow.addView(iconBox, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));

        View spacer = new View(context);
        topRow.addView(spacer, LayoutHelper.createLinear(0, 1, 1f));

        if (badgeKey != null && NothingBadgeHelper.isNew(badgeKey)) {
            topRow.addView(NothingBadgeHelper.createNewPill(context),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        } else if (valueRef != null) {
            TextView valTv = new TextView(context);
            valTv.setTypeface(NothingTheme.getNtypeFont());
            valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.2f);
            valTv.setTextColor(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());
            valTv.setSingleLine(true);
            valTv.setEllipsize(TextUtils.TruncateAt.END);
            topRow.addView(valTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
            valueRef[0] = valTv;
        }
        card.addView(topRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        TextView titleTv = new TextView(context);
        titleTv.setText(title);
        titleTv.setTypeface(NothingTheme.getNtypeFont());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        titleTv.setTextColor(NothingTheme.textPrimary());
        titleTv.setMaxLines(1);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(titleTv);

        TextView descTv = new TextView(context);
        descTv.setText(subtitle);
        descTv.setTypeface(NothingTheme.getSecondaryFont());
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.4f);
        descTv.setTextColor(NothingTheme.textMuted());
        descTv.setMaxLines(2);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        // If badge took top-right slot AND we still want a value readout, add it neatly at bottom
        if (badgeKey != null && NothingBadgeHelper.isNew(badgeKey) && valueRef != null) {
            TextView valTv = new TextView(context);
            valTv.setTypeface(NothingTheme.getNtypeFont());
            valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
            valTv.setTextColor(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());
            valTv.setSingleLine(true);
            card.addView(valTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 5, 0, 0));
            valueRef[0] = valTv;
        }

        return card;
    }

    private NothingSwitch createCompactToggleTile(
            Context context,
            int iconRes,
            String title,
            String subtitle,
            boolean initialChecked,
            NothingSwitch.OnCheckedChangeListener listener,
            View[] outCard) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setMinimumHeight(dp(116));
        card.setPadding(dp(14), dp(14), dp(14), dp(13));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);
        applyBounceTouch(card);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(13, NothingTheme.pillBg(), NothingTheme.borderSubtle()));
        ImageView iv = new ImageView(context);
        iv.setImageResource(iconRes);
        iv.setColorFilter(NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(20, 20, Gravity.CENTER));
        topRow.addView(iconBox, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));

        topRow.addView(new View(context), LayoutHelper.createLinear(0, 1, 1f));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(initialChecked, false);
        sw.setOnCheckedChangeListener((view, isChecked) -> {
            listener.onCheckedChanged(view, isChecked);
            refreshPortalTelemetry();
        });
        topRow.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        card.addView(topRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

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
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.4f);
        descTv.setTextColor(NothingTheme.textMuted());
        descTv.setMaxLines(2);
        card.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        card.setOnClickListener(v -> sw.performClick());
        outCard[0] = card;
        return sw;
    }

    /** Full-width wide feature slab (alternates with 2-tile rows). */
    private View createWideSlab(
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
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(accentBorder)));
        if (accentBorder) accentCards.add(card);
        else defaultCards.add(card);
        applyBounceTouch(card);
        card.setOnClickListener(onClick);
        if (onLongClick != null) card.setOnLongClickListener(onLongClick);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, accentBorder ? 0x24D71921 : NothingTheme.pillBg(),
                accentBorder ? 0x66D71921 : NothingTheme.borderSubtle()));
        ImageView iv = new ImageView(context);
        iv.setImageResource(iconRes);
        iv.setColorFilter(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        topRow.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(context);
        titleTv.setText(title);
        titleTv.setTypeface(NothingTheme.getNtypeFont());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        titleTv.setTextColor(NothingTheme.textPrimary());
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(NothingBadgeHelper.makeTitleRow(context, titleTv, badgeKey));

        TextView descTv = new TextView(context);
        descTv.setText(description);
        descTv.setTypeface(NothingTheme.getSecondaryFont());
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.1f);
        descTv.setTextColor(NothingTheme.textMuted());
        descTv.setMaxLines(2);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        topRow.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        if (valueRef != null) {
            TextView valTv = new TextView(context);
            valTv.setTypeface(NothingTheme.getNtypeFont());
            valTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.8f);
            valTv.setTextColor(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());
            valTv.setPadding(dp(8), dp(4), 0, dp(4));
            valTv.setSingleLine(true);
            topRow.addView(valTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
            valueRef[0] = valTv;
        }

        card.addView(topRow);
        return card;
    }

    private View buildMusicWideCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);
        card.setOnClickListener(v -> presentFragment(new NothingMusicTabFragment()));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, NothingTheme.pillBg(), NothingTheme.borderSubtle()));
        ImageView iv = new ImageView(context);
        iv.setImageResource(R.drawable.msg_media);
        iv.setColorFilter(NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        top.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("Music library & player look", "Музыка с телефона и плеер"));
        title.setTypeface(NothingTheme.getNtypeFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        title.setTextColor(NothingTheme.textPrimary());
        textCol.addView(title);

        TextView desc = new TextView(context);
        desc.setText(NothingLocale.tr("Local audio playback and Nothing player style", "Локальные аудиофайлы и оформление плеера"));
        desc.setTypeface(NothingTheme.getSecondaryFont());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.1f);
        desc.setTextColor(NothingTheme.textMuted());
        textCol.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        top.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        musicValue = new TextView(context);
        musicValue.setTypeface(NothingTheme.getNtypeFont());
        musicValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        musicValue.setTextColor(NothingTheme.textMuted());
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

    private View buildAssistantWideCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(true)));
        accentCards.add(card);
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
        title.setTextColor(NothingTheme.textPrimary());
        textCol.addView(title);

        TextView desc = new TextView(context);
        desc.setText(NothingLocale.tr(
                "Guides you through features, settings and messages",
                "Подскажет нужную настройку и поможет с текстом"));
        desc.setTypeface(NothingTheme.getSecondaryFont());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.1f);
        desc.setTextColor(NothingTheme.textMuted());
        textCol.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        aiModelValue = new TextView(context);
        aiModelValue.setTypeface(NothingTheme.getNtypeFont());
        aiModelValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.4f);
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

    private View buildQuickTogglesWideGroup(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);
        card.setPadding(dp(16), dp(8), dp(16), dp(8));

        systemCameraSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("System camera in gallery picker", "Системная камера при выборе фото"),
                NothingLocale.tr("Opens your phone's camera app directly", "Открывает родную камеру вместо превью"),
                NothingSecurityConfig.isSystemCameraInPicker(),
                (swView, checked) -> NothingSecurityConfig.setSystemCameraInPicker(checked));

        addCardHairline(card, context);

        peekEverywhereSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Preview chats without reading", "Просмотр чатов без галочек"),
                NothingLocale.tr("Hold any chat row to read privately", "Удерживайте чат для скрытого просмотра"),
                NothingSecurityConfig.isPeekAndPopEverywhere(),
                (swView, checked) -> NothingSecurityConfig.setPeekAndPopEverywhere(checked));

        addCardHairline(card, context);

        ghostHeaderSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Stealth button in chat list bar", "Кнопка невидимки в шапке"),
                NothingLocale.tr("Quick access to ghost mode & Vault", "Быстрый режим призрака и Сейф"),
                NothingSecurityConfig.isGhostStatusInHeader(),
                (swView, checked) -> {
                    NothingSecurityConfig.setGhostStatusInHeader(checked);
                    org.telegram.messenger.NotificationCenter.getGlobalInstance()
                            .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                });

        return card;
    }

    private View buildPluginsWideCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);
        card.setOnClickListener(v -> presentFragment(new NothingPluginsActivity()));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(14, NothingTheme.pillBg(), NothingTheme.borderSubtle()));
        ImageView iv = new ImageView(context);
        iv.setImageResource(R.drawable.msg_plugins);
        iv.setColorFilter(NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
        iconBox.addView(iv, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        top.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("Plugins & extensions", "Плагины и дополнения"));
        title.setTypeface(NothingTheme.getNtypeFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        title.setTextColor(NothingTheme.textPrimary());
        col.addView(title);

        TextView desc = new TextView(context);
        desc.setText(NothingLocale.tr("Modules, builder, console and docs", "Модули, конструктор, журнал и справка"));
        desc.setTypeface(NothingTheme.getSecondaryFont());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.1f);
        desc.setTextColor(NothingTheme.textMuted());
        col.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        top.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        pluginsValue = new TextView(context);
        pluginsValue.setTypeface(NothingTheme.getNtypeFont());
        pluginsValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        pluginsValue.setTextColor(NothingTheme.textMuted());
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
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(),
                NothingSecurityConfig.getPortalBorderColor(false)));
        defaultCards.add(card);
        card.setPadding(dp(16), dp(6), dp(16), dp(6));

        addSubsystemRow(card, context, R.drawable.msg_theme,
                LocaleController.getString(R.string.OpenExteraAppearance), null, NothingLocale.tr("Details", "Детали"),
                v -> presentFragment(new OpenExteraAppearanceActivity()));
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
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.3f);
        titleView.setTextColor(NothingTheme.textPrimary());
        textCol.addView(titleView);

        TextView subView = new TextView(context);
        subView.setText(subtitle);
        subView.setTypeface(NothingTheme.getSecondaryFont());
        subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.8f);
        subView.setTextColor(NothingTheme.textMuted());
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
        if (!accent) neutralPills.add(btn);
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
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.3f);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(NothingBadgeHelper.makeTitleRow(context, titleView, newFeatureKey),
                LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 10, 0));

        TextView valueView = new TextView(context);
        valueView.setText(value);
        valueView.setTypeface(NothingTheme.getNtypeFont());
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.8f);
        valueView.setTextColor(NothingTheme.textMuted());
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
            updateBentoEdgeTransforms();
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
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(16), dp(8), dp(16), dp(8));

        int matched = 0;
        for (int i = 0; i < cachedSearchResults.size(); i++) {
            SettingsSearchResult item = cachedSearchResults.get(i);
            if (item == null || item.searchTitle == null) continue;
            String titleL = item.searchTitle.toLowerCase(Locale.getDefault());
            String p2 = item.path2 != null ? item.path2.toLowerCase(Locale.getDefault()) : "";
            if (!titleL.contains(lower) && !p2.contains(lower)) continue;
            if (matched > 0) addCardHairline(card, context);
            String subtitle = item.path2 != null ? item.path2 : NothingLocale.tr("Settings", "Настройки");
            addSubsystemRow(card, context, item.iconResId != 0 ? item.iconResId : R.drawable.msg_settings_old,
                    item.searchTitle, null, subtitle, v -> {
                        AndroidUtilities.hideKeyboard(searchInput);
                        if (item.openRunnable != null) item.openRunnable.run();
                    });
            matched++;
            if (matched >= 32) break;
        }

        if (matched == 0) {
            TextView empty = new TextView(context);
            empty.setText(NothingLocale.tr("No settings matched \"" + q + "\"", "Ничего не найдено: \"" + q + "\""));
            empty.setTypeface(NothingTheme.getNtypeFont());
            empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            empty.setTextColor(NothingTheme.textMuted());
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
            boolean any = NothingVisualsConfig.isSnowflakesEnabled() || NothingVisualsConfig.isEdgeMotionEnabled();
            visualsValue.setText(any ? NothingLocale.tr("Effects on", "Эффекты") : NothingLocale.tr("Clean", "Чисто"));
        }
        if (giftsValue != null) {
            int onOrbit = NothingGiftManager.getCustomSlots().size();
            giftsValue.setText(onOrbit > 0 ? (onOrbit + "/2 " + NothingLocale.tr("orbit", "орб.")) : NothingLocale.tr("Studio", "Студия"));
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
            String g = ghostActive ? NothingLocale.tr("On", "Вкл.") : NothingLocale.tr("Off", "Выкл.");
            privacyValue.setText(hiddenCount > 0 ? (g + " · " + hiddenCount) : g);
        }
        if (pluginsValue != null) {
            int count = NothingPluginManager.getInstance().getInstalledPlugins().size();
            pluginsValue.setText(String.valueOf(count));
        }
        if (autoReplyValue != null) {
            autoReplyValue.setText(NothingConvenienceConfig.isAutoResponderEnabled()
                    ? NothingLocale.tr("On", "Вкл.")
                    : NothingLocale.tr("Off", "Выкл."));
        }
        if (glyphValue != null) {
            glyphValue.setText(NothingDeviceManager.getModelDisplayName(NothingDeviceManager.getInstance().getEffectiveModel()));
        }
        if (sshValue != null) {
            int hosts = NothingSshConfig.getProfilesCount();
            sshValue.setText(hosts > 0 ? (hosts + " " + NothingLocale.tr("hosts", "серв.")) : NothingLocale.tr("Client", "Клиент"));
        }
        if (speedValue != null) {
            int dl = GeneralConfig.INSTANCE.downloadSpeedBoost();
            speedValue.setText(dl == 2 ? NothingLocale.tr("Ultra", "Макс.") : (dl == 1 ? NothingLocale.tr("Fast", "Быстро") : NothingLocale.tr("Normal", "Обычн.")));
        }
        if (pureAmoledSwitch != null) pureAmoledSwitch.setChecked(NothingSecurityConfig.isPureAmoledPortal(), false);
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
        for (int i = 0; i < defaultCards.size(); i++) {
            defaultCards.get(i).setBackground(createSurfaceDrawable(22, cardFill, borderDefault));
        }
        for (int i = 0; i < accentCards.size(); i++) {
            accentCards.get(i).setBackground(createSurfaceDrawable(22, cardFill, borderAccent));
        }
        for (int i = 0; i < neutralPills.size(); i++) {
            neutralPills.get(i).setBackground(createSurfaceDrawable(14, pillFill, borderDefault));
        }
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
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(130)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
            }
            return false;
        });
    }

    /** Subtle animated Nothing OS dot-matrix pulse drawn inside the Hero version header. */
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
            if (w <= 0 || h <= 0) return;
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
                        dotPaint.setColor(NothingTheme.textPrimary());
                        dotPaint.setAlpha(NothingTheme.isDarkMode() ? 12 : 18);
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
