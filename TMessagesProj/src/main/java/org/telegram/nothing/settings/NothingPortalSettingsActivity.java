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
import org.telegram.nothing.visuals.NothingMotionBlurController;
import org.telegram.nothing.visuals.NothingVisualsActivity;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.Locale;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.general.GeneralConfig;
import app.exteraless.icons.IconPacksConfig;
import app.exteraless.icons.IconShapeHelper;
import app.exteraless.player.PlayerSheet;
import app.exteraless.settings.AboutHeaderCell;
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
 * NothingGram Settings Portal ("Портал в новый мир TG").
 * Monochrome AMOLED (#000000) + Dot-Matrix + Material 3 Expressive bento architecture
 * backed directly by the independent LAYER 233 core engine.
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
    private FrameLayout heroCardView;
    private LinearLayout mascotBtnView;
    private View stealthPillView;
    private View vaultPillView;
    private View playerPillView;
    private LinearLayout searchBarView;
    private LinearLayout quickDeckCard;
    private LinearLayout coreSubsystemsCard;
    private LinearLayout systemFooterCard;
    private final ArrayList<View> defaultBentoTiles = new ArrayList<>();
    private final ArrayList<View> accentBentoTiles = new ArrayList<>();
    private final ArrayList<View> neutralChips = new ArrayList<>();

    // Live telemetry views refreshed on resume & toggle
    private TextView stealthPillTitle;
    private View stealthPillDot;
    private TextView vaultPillTitle;
    private View vaultPillDot;
    private TextView playerPillTitle;
    private View playerPillDot;

    private TextView privacyBadge;
    private TextView visualsBadge;
    private TextView playerBadge;
    private TextView aiBadge;
    private TextView pluginsBadge;
    private TextView hardwareBadge;
    private TextView sshBadge;
    private TextView convenienceBadge;
    private TextView tabsRowValue;
    private TextView musicRowValue;

    private NothingSwitch pureAmoledSwitch;
    private NothingSwitch systemCameraSwitch;
    private NothingSwitch videoGesturesSwitch;
    private NothingSwitch peekEverywhereSwitch;
    private NothingSwitch md3PlayerSwitch;
    private NothingSwitch ghostHeaderSwitch;

    private ArrayList<SettingsSearchResult> cachedSearchResults;
    private PortalRadarView radarBackdrop;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("[ NOTHING // PORTAL ]", "[ NOTHING // ПОРТАЛ ]"));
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
        rootContainer.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);

        scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        NothingMotionBlurController.attachScrollView(scrollView);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(10), dp(14), dp(42));

        // 1. Hero Portal Console
        content.addView(buildHeroConsole(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // 2. Unified Command Search Bar
        content.addView(buildSearchBar(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // 3. Inline Search Results Container (hidden unless searching)
        searchResultsLayout = new LinearLayout(context);
        searchResultsLayout.setOrientation(LinearLayout.VERTICAL);
        searchResultsLayout.setVisibility(View.GONE);
        content.addView(searchResultsLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // 4. Main Portal Body
        portalBodyLayout = new LinearLayout(context);
        portalBodyLayout.setOrientation(LinearLayout.VERTICAL);

        // 4A. Quick Flagship Controls Deck
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("COMMAND DECK // QUICK SWITCHES", "ПУЛЬТ УПРАВЛЕНИЯ // БЫСТРЫЕ ПЕРЕКЛЮЧАТЕЛИ")));
        portalBodyLayout.addView(buildQuickDeckCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 14));

        // 4B. 2-Column Bento Portal Grid
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("DIMENSIONS // MODULES", "ИЗМЕРЕНИЯ // МОДУЛИ")));
        portalBodyLayout.addView(buildBentoGrid(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 14));

        // 4C. Plugin Quick Strip
        portalBodyLayout.addView(buildPluginShortcutsRow(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 4D. Core Engine Subsystems (Independent Base)
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("CORE ENGINE // SUBSYSTEMS", "ЯДРО // ПОДСИСТЕМЫ")));
        portalBodyLayout.addView(buildCoreSubsystemsCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 14));

        // 4E. Network, Docs & Updates
        portalBodyLayout.addView(createSectionLabel(context, NothingLocale.tr("TELEMETRY // NETWORK & OTA", "СЕТЬ И ОБНОВЛЕНИЯ")));
        portalBodyLayout.addView(buildSystemFooterCard(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 12));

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

    private View buildHeroConsole(Context context) {
        FrameLayout card = new FrameLayout(context);
        heroCardView = card;
        card.setBackground(createSurfaceDrawable(26, NothingSecurityConfig.getPortalHeroColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setClipChildren(true);

        radarBackdrop = new PortalRadarView(context);
        card.addView(radarBackdrop, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(16), dp(16), dp(14));

        // Top row: Adaptive Logo + Title + Mascot AI Shortcut
        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        final Path[] shapePath = new Path[]{null};
        ImageView logo = new ImageView(context) {
            @Override
            public void draw(Canvas canvas) {
                if (shapePath[0] == null) {
                    shapePath[0] = IconShapeHelper.getFinalIconShapePath(58, 58, 15);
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
        topRow.addView(logo, LayoutHelper.createLinear(58, 58, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView heroTitle = new TextView(context);
        heroTitle.setText("NOTHINGGRAM");
        heroTitle.setTypeface(NothingTheme.getNdotFont());
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
        heroTitle.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        heroTitle.setSingleLine(true);
        titleCol.addView(heroTitle);

        TextView heroVersion = new TextView(context);
        heroVersion.setText("v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ") · " + AboutHeaderCell.buildVersionString());
        heroVersion.setTypeface(NothingTheme.getNtypeFont());
        heroVersion.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        heroVersion.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        heroVersion.setSingleLine(true);
        heroVersion.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(heroVersion, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        TextView corePill = new TextView(context);
        corePill.setText("LAYER " + TLRPC.LAYER + " // " + NothingLocale.tr("STANDALONE CORE", "НЕЗАВИСИМОЕ ЯДРО"));
        corePill.setTypeface(NothingTheme.getNdotFont());
        corePill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        corePill.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        corePill.setPadding(dp(8), dp(3), dp(8), dp(3));
        corePill.setBackground(createSurfaceDrawable(10, 0x1ED71921, 0x66D71921));
        titleCol.addView(corePill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.START, 0, 6, 0, 0));

        topRow.addView(titleCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        // Compact AI Mascot Orb button
        LinearLayout mascotBtn = new LinearLayout(context);
        mascotBtnView = mascotBtn;
        mascotBtn.setOrientation(LinearLayout.VERTICAL);
        mascotBtn.setGravity(Gravity.CENTER_HORIZONTAL);
        mascotBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
        mascotBtn.setBackground(createSurfaceDrawable(16, NothingSecurityConfig.getPortalPillColor(), 0x55D71921));
        applyBounceTouch(mascotBtn);
        mascotBtn.setOnClickListener(v -> presentFragment(new NothingMascotChatActivity()));

        ImageView mascotIcon = new ImageView(context);
        mascotIcon.setImageResource(R.drawable.nothing_mascot_palitra);
        mascotIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mascotBtn.addView(mascotIcon, LayoutHelper.createLinear(42, 46));

        TextView mascotLabel = new TextView(context);
        mascotLabel.setText("AI GUIDE");
        mascotLabel.setTypeface(NothingTheme.getNdotFont());
        mascotLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 9);
        mascotLabel.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        mascotBtn.addView(mascotLabel, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        topRow.addView(mascotBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
        inner.addView(topRow);

        // Live 3-Pill Telemetry Bar
        LinearLayout telemetryRow = new LinearLayout(context);
        telemetryRow.setOrientation(LinearLayout.HORIZONTAL);
        telemetryRow.setPadding(0, dp(14), 0, 0);

        View[] stealthRefs = new View[1];
        TextView[] stealthTxt = new TextView[1];
        View stealthPill = createTelemetryPill(context, stealthRefs, stealthTxt,
                v -> NothingPrivacyHelper.showPrivacyQuickSheet(this, this::refreshPortalTelemetry));
        stealthPillView = stealthPill;
        stealthPillDot = stealthRefs[0];
        stealthPillTitle = stealthTxt[0];
        telemetryRow.addView(stealthPill, LayoutHelper.createLinear(0, 38, 1f, 0, 0, 6, 0));

        View[] vaultRefs = new View[1];
        TextView[] vaultTxt = new TextView[1];
        View vaultPill = createTelemetryPill(context, vaultRefs, vaultTxt,
                v -> NothingPrivacyHelper.openHiddenVaultWithAuth(this));
        vaultPillView = vaultPill;
        vaultPillDot = vaultRefs[0];
        vaultPillTitle = vaultTxt[0];
        telemetryRow.addView(vaultPill, LayoutHelper.createLinear(0, 38, 1f, 0, 0, 6, 0));

        View[] playerRefs = new View[1];
        TextView[] playerTxt = new TextView[1];
        View playerPill = createTelemetryPill(context, playerRefs, playerTxt,
                v -> PlayerSheet.openStyleEditor(this));
        playerPillView = playerPill;
        playerPillDot = playerRefs[0];
        playerPillTitle = playerTxt[0];
        telemetryRow.addView(playerPill, LayoutHelper.createLinear(0, 38, 1f));

        inner.addView(telemetryRow);
        card.addView(inner, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return card;
    }

    private View createTelemetryPill(Context context, View[] dotRef, TextView[] txtRef, View.OnClickListener onClick) {
        LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(8), dp(4), dp(8), dp(4));
        pill.setBackground(createSurfaceDrawable(14, 0xFF141418, 0x26FFFFFF));
        applyBounceTouch(pill);
        pill.setOnClickListener(onClick);

        View dot = new View(context);
        dot.setBackground(createDotDrawable(NothingTheme.COLOR_TEXT_MUTED));
        pill.addView(dot, LayoutHelper.createLinear(7, 7, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
        dotRef[0] = dot;

        TextView label = new TextView(context);
        label.setTypeface(NothingTheme.getNdotFont());
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
        label.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        pill.addView(label);
        txtRef[0] = label;

        return pill;
    }

    private View buildSearchBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        searchBarView = bar;
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(4), dp(10), dp(4));
        bar.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalSearchColor(), NothingSecurityConfig.getPortalBorderColor(false)));

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.outline_header_search);
        icon.setColorFilter(NothingTheme.COLOR_TEXT_MUTED, PorterDuff.Mode.SRC_IN);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        bar.addView(icon, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        searchInput = new EditText(context);
        searchInput.setBackground(null);
        searchInput.setHint(NothingLocale.tr("Jump to any setting, plugin, privacy or visuals...", "Поиск любой настройки, модуля или функции..."));
        searchInput.setHintTextColor(0xFF6B6B72);
        searchInput.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        searchInput.setTypeface(NothingTheme.getNtypeFont());
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filterPortalSearch(s == null ? "" : s.toString());
            }
        });
        bar.addView(searchInput, LayoutHelper.createLinear(0, 40, 1f));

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

    private View buildQuickDeckCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        quickDeckCard = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(14), dp(8), dp(14), dp(8));

        pureAmoledSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Pure AMOLED #000000 Surface", "Чистый чёрный AMOLED #000000"),
                NothingLocale.tr("True pitch-black cards with hairline borders (or soft Carbon fill)", "Абсолютно чёрные карточки вместо тёмно-серых подложек"),
                NothingBadgeHelper.KEY_PURE_AMOLED,
                NothingSecurityConfig.isPureAmoledPortal(),
                checked -> {
                    NothingSecurityConfig.setPureAmoledPortal(checked);
                    applyPortalSurfaceTheme();
                });

        addCardHairline(card, context);

        systemCameraSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("System Camera in Picker", "Системная камера в пикере"),
                NothingLocale.tr("Launches Android native camera on tile tap instead of preview", "Открывает системную камеру вместо лагающего превью"),
                NothingBadgeHelper.KEY_SYSTEM_CAMERA,
                NothingSecurityConfig.isSystemCameraInPicker(),
                checked -> NothingSecurityConfig.setSystemCameraInPicker(checked));

        addCardHairline(card, context);

        videoGesturesSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Video Swipe Gestures & Lock", "Свайпы и блок экрана в видео"),
                NothingLocale.tr("Edge brightness/volume, horizontal seek, lock & 1:1 round crop", "Яркость/громкость по краям, перемотка, блок и 1:1 кружки"),
                NothingBadgeHelper.KEY_VIDEO_GESTURES,
                NothingSecurityConfig.isVideoGesturesEnabled(),
                checked -> NothingSecurityConfig.setVideoGesturesEnabled(checked));

        addCardHairline(card, context);

        peekEverywhereSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Peek & Pop Anywhere", "Peek & Pop везде без чтения"),
                NothingLocale.tr("Hold any chat row to preview safely with read-receipt block", "Удерживайте любой чат для скрытого предпросмотра"),
                NothingBadgeHelper.KEY_PEEK_POP,
                NothingSecurityConfig.isPeekAndPopEverywhere(),
                checked -> NothingSecurityConfig.setPeekAndPopEverywhere(checked));

        addCardHairline(card, context);

        md3PlayerSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Nothing MD3 Music Deck", "MD3 плеер в стиле Nothing OS"),
                NothingLocale.tr("AMOLED black, Red #D71921 accent & expressive dot-matrix wave", "AMOLED чёрный, красный акцент и волновой ползунок"),
                NothingBadgeHelper.KEY_MD3_PLAYER,
                NothingSecurityConfig.isNothingMd3PlayerStyle(),
                checked -> {
                    NothingSecurityConfig.setNothingMd3PlayerStyle(checked);
                    if (checked) {
                        AppearanceConfig.md3Player.setConfigBool(true);
                    }
                    refreshPortalTelemetry();
                });

        addCardHairline(card, context);

        ghostHeaderSwitch = addQuickSwitchRow(card, context,
                NothingLocale.tr("Quick Ghost Shield in Header", "Быстрый Щит Призрака в шапке"),
                NothingLocale.tr("Instant tap/hold stealth controller in top chat bar", "Кнопка стелса и быстрого Сейфа прямо в списке чатов"),
                NothingBadgeHelper.KEY_GHOST_HEADER,
                NothingSecurityConfig.isGhostStatusInHeader(),
                checked -> {
                    NothingSecurityConfig.setGhostStatusInHeader(checked);
                    org.telegram.messenger.NotificationCenter.getGlobalInstance()
                            .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                });

        return card;
    }

    private interface QuickToggleListener {
        void onToggle(boolean checked);
    }

    private NothingSwitch addQuickSwitchRow(LinearLayout parent, Context context, String title, String subtitle, String newFeatureKey, boolean initialValue, QuickToggleListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTypeface(NothingTheme.getNtypeFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        titleView.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(NothingBadgeHelper.makeTitleRow(context, titleView, newFeatureKey));

        TextView subView = new TextView(context);
        subView.setText(subtitle);
        subView.setTypeface(NothingTheme.getSecondaryFont());
        subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        subView.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        textCol.addView(subView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        row.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(initialValue, false);
        sw.setOnCheckedChangeListener((view, isChecked) -> {
            listener.onToggle(isChecked);
            refreshPortalTelemetry();
        });
        row.setOnClickListener(v -> sw.performClick());
        row.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return sw;
    }

    private View buildBentoGrid(Context context) {
        defaultBentoTiles.clear();
        accentBentoTiles.clear();
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);

        // Row 1: Privacy 2.0 + Visuals & FX (Native C++ Particles)
        TextView[] privBadgeRef = new TextView[1];
        View privacyCard = createBentoTile(context, "01", NothingLocale.tr("Privacy & Vault", "Приватность и Сейф"),
                R.drawable.ayu_ghost, true, NothingBadgeHelper.KEY_HIDDEN_VAULT, privBadgeRef,
                v -> NothingPrivacyHelper.showPrivacyQuickSheet(this, this::refreshPortalTelemetry),
                v -> {
                    presentFragment(new GhostModeActivity());
                    return true;
                });
        privacyBadge = privBadgeRef[0];

        TextView[] visBadgeRef = new TextView[1];
        View visualsCard = createBentoTile(context, "02", NothingLocale.tr("Visuals & C++ FX", "Визуалы и FX"),
                R.drawable.msg_theme, false, NothingBadgeHelper.KEY_NATIVE_PARTICLES, visBadgeRef,
                v -> presentFragment(new NothingVisualsActivity()), null);
        visualsBadge = visBadgeRef[0];

        grid.addView(makeBentoRow(context, privacyCard, visualsCard), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // Row 2: Music Deck Studio + AI & Palitra
        TextView[] plyBadgeRef = new TextView[1];
        View playerCard = createBentoTile(context, "03", NothingLocale.tr("MD3 Music Studio", "MD3 Музыка"),
                R.drawable.msg_media, true, NothingBadgeHelper.KEY_MD3_PLAYER, plyBadgeRef,
                v -> PlayerSheet.openStyleEditor(this), null);
        playerBadge = plyBadgeRef[0];

        TextView[] aiBadgeRef = new TextView[1];
        View aiCard = createBentoTile(context, "04", NothingLocale.tr("AI & Assistant", "ИИ и Ассистент"),
                R.drawable.msg_bot, false, null, aiBadgeRef,
                v -> presentFragment(new NothingAiSettingsActivity()), null);
        aiBadge = aiBadgeRef[0];

        grid.addView(makeBentoRow(context, playerCard, aiCard), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // Row 3: Plugins Engine + Hardware & Glyph
        TextView[] plgBadgeRef = new TextView[1];
        View pluginsCard = createBentoTile(context, "05", NothingLocale.tr("Plugins Engine", "Плагины PY+DEX"),
                R.drawable.msg_plugins, true, null, plgBadgeRef,
                v -> presentFragment(new NothingPluginsActivity()), null);
        pluginsBadge = plgBadgeRef[0];

        TextView[] hwBadgeRef = new TextView[1];
        View hardwareCard = createBentoTile(context, "06", NothingLocale.tr("Device & Glyph", "Устройство и Glyph"),
                R.drawable.deproko_baseline_lamp_filled_24, false, null, hwBadgeRef,
                v -> presentFragment(new OpenExteraGlyphActivity()), null);
        hardwareBadge = hwBadgeRef[0];

        grid.addView(makeBentoRow(context, pluginsCard, hardwareCard), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // Row 4: SSH Terminal + Convenience & Auto-Reply
        TextView[] sshBadgeRef = new TextView[1];
        View sshCard = createBentoTile(context, "07", NothingLocale.tr("SSH Terminal", "SSH Терминал"),
                R.drawable.baseline_code_24, false, null, sshBadgeRef,
                v -> presentFragment(new NothingSshActivity()), null);
        sshBadge = sshBadgeRef[0];

        TextView[] convBadgeRef = new TextView[1];
        View convCard = createBentoTile(context, "08", NothingLocale.tr("Auto & Tools", "Автоответчик"),
                R.drawable.deproko_baseline_send_24, false, null, convBadgeRef,
                v -> presentFragment(new NothingConvenienceActivity()), null);
        convenienceBadge = convBadgeRef[0];

        grid.addView(makeBentoRow(context, sshCard, convCard), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return grid;
    }

    private LinearLayout makeBentoRow(Context context, View left, View right) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(left, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 5, 0));
        row.addView(right, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 0, 0));
        return row;
    }

    private View createBentoTile(Context context, String indexCode, String title, int iconRes, boolean accentBorder,
                                 String newFeatureKey, TextView[] badgeRef, View.OnClickListener onClick, View.OnLongClickListener onLongClick) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(14), dp(14), dp(14), dp(14));
        tile.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalTileColor(), NothingSecurityConfig.getPortalBorderColor(accentBorder)));
        if (accentBorder) {
            accentBentoTiles.add(tile);
        } else {
            defaultBentoTiles.add(tile);
        }
        applyBounceTouch(tile);
        tile.setOnClickListener(onClick);
        if (onLongClick != null) {
            tile.setOnLongClickListener(onLongClick);
        }

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(context);
        iconBox.setBackground(createSurfaceDrawable(12, accentBorder ? 0x22D71921 : 0xFF1D1D22, accentBorder ? 0x66D71921 : 0x22FFFFFF));
        ImageView iv = new ImageView(context);
        iv.setImageResource(iconRes);
        iv.setColorFilter(accentBorder ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconBox.addView(iv, LayoutHelper.createFrame(20, 20, Gravity.CENTER));
        top.addView(iconBox, LayoutHelper.createLinear(36, 36));

        View spacer = new View(context);
        top.addView(spacer, LayoutHelper.createLinear(0, 1, 1f));

        if (NothingBadgeHelper.isNew(newFeatureKey)) {
            top.addView(NothingBadgeHelper.createNewPill(context), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 5, 0));
        }

        TextView codeTv = new TextView(context);
        codeTv.setText("// " + indexCode);
        codeTv.setTypeface(NothingTheme.getNdotFont());
        codeTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        codeTv.setTextColor(accentBorder ? NothingTheme.COLOR_NOTHING_RED : 0xFF6B6B73);
        top.addView(codeTv);

        tile.addView(top);

        TextView titleTv = new TextView(context);
        titleTv.setText(title);
        titleTv.setTypeface(NothingTheme.getNtypeFont());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        titleTv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 2));

        TextView badgeTv = new TextView(context);
        badgeTv.setTypeface(NothingTheme.getSecondaryFont());
        badgeTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        badgeTv.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        badgeTv.setSingleLine(true);
        badgeTv.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(badgeTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        badgeRef[0] = badgeTv;

        return tile;
    }

    private View buildPluginShortcutsRow(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);

        row.addView(createChipButton(context, NothingLocale.tr("+ Plugin Builder", "+ Конструктор"), true,
                v -> presentFragment(new NothingPluginBuilderActivity(this::refreshPortalTelemetry))),
                LayoutHelper.createLinear(0, 40, 1f, 0, 0, 6, 0));

        row.addView(createChipButton(context, NothingLocale.tr("Console", "Консоль"), false,
                v -> presentFragment(new NothingPluginConsoleActivity())),
                LayoutHelper.createLinear(0, 40, 1f, 0, 0, 6, 0));

        row.addView(createChipButton(context, NothingLocale.tr("Plugin API Docs", "API Доки"), false,
                v -> presentFragment(new NothingPluginDocsActivity())),
                LayoutHelper.createLinear(0, 40, 1f));

        return row;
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
        btn.setBackground(createSurfaceDrawable(16, accent ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalPillColor(),
                accent ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalBorderColor(false)));
        if (!accent) {
            neutralChips.add(btn);
        }
        btn.setPadding(dp(8), 0, dp(8), 0);
        applyBounceTouch(btn);
        btn.setOnClickListener(onClick);
        return btn;
    }

    private View buildCoreSubsystemsCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        coreSubsystemsCard = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(14), dp(6), dp(14), dp(6));

        tabsRowValue = addSubsystemRow(card, context, R.drawable.msg_list,
                NothingLocale.tr("Bottom Tabs & Music Bar", "Нижние вкладки и Музыка"),
                NothingBadgeHelper.KEY_BOTTOM_TABS_EDITOR,
                tw.nekomimi.nekogram.helpers.MainTabsHelper.getFragmentsCount() + " tabs",
                v -> presentFragment(new NothingBottomTabsActivity()));
        addCardHairline(card, context);

        musicRowValue = addSubsystemRow(card, context, R.drawable.msg_media,
                NothingLocale.tr("Device Music Hub & Player", "Локальная музыка и плеер"),
                NothingBadgeHelper.KEY_LOCAL_MUSIC_TAB,
                NothingLocale.tr("Open", "Открыть"),
                v -> presentFragment(new org.telegram.nothing.player.NothingMusicTabFragment()));
        addCardHairline(card, context);

        int dl = GeneralConfig.INSTANCE.downloadSpeedBoost();
        String dlValue = dl == 2 ? NothingLocale.tr("Ultra Boost", "Ультра") : (dl == 1 ? NothingLocale.tr("Fast", "Быстро") : NothingLocale.tr("Standard", "Стандарт"));

        addSubsystemRow(card, context, R.drawable.msg_settings_old,
                NothingLocale.tr("Technical & Speed Engine", "Технические и загрузка"), null, dlValue,
                v -> presentFragment(new NothingTechnicalActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_media,
                LocaleController.getString(R.string.OpenExteraGeneral), null, NothingLocale.tr("Core", "База"),
                v -> presentFragment(new OpenExteraGeneralActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_theme,
                LocaleController.getString(R.string.OpenExteraAppearance), null, NothingLocale.tr("Interface", "UI"),
                v -> presentFragment(new OpenExteraAppearanceActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_discussion,
                LocaleController.getString(R.string.OpenExteraChats), null, NothingLocale.tr("Menus & Media", "Чаты"),
                v -> presentFragment(new OpenExteraChatsActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.ayu_ghost,
                NothingLocale.tr("AyuGram History & Moments", "AyuGram история и моменты"), null, NothingLocale.tr("Logs", "Логи"),
                v -> presentFragment(new OpenExteraAyuMomentsActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_fave,
                LocaleController.getString(R.string.OpenExteraOther), null, NothingLocale.tr("System", "Прочее"),
                v -> presentFragment(new OpenExteraOtherActivity()));

        return card;
    }

    private View buildSystemFooterCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        systemFooterCard = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(14), dp(6), dp(14), dp(6));

        addSubsystemRow(card, context, R.drawable.cloud_sync,
                NothingLocale.tr("Cloud Settings Backup", "Облачный бэкап настроек"), null, "Sync",
                v -> presentFragment(new OpenExteraCloudActivity()));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_channel,
                LocaleController.getString(R.string.ProfileChannel), null, "@NothingGram_off",
                v -> getMessagesController().openByUserName("NothingGram_off", this, 1));
        addCardHairline(card, context);

        addSubsystemRow(card, context, R.drawable.msg_help,
                NothingLocale.tr("Check NothingGram Updates", "Проверить обновления OTA"), null, "GitHub",
                v -> NothingUpdateController.checkVersion(getParentActivity(), true));

        return card;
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
        valueView.setTypeface(NothingTheme.getNdotFont());
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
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
        card.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        card.setPadding(dp(14), dp(8), dp(14), dp(8));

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
            String subtitle = item.path2 != null ? item.path2 : "Engine";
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
        boolean unlocked = NothingVaultManager.isVaultUnlocked();
        boolean md3Nothing = NothingSecurityConfig.isNothingMd3PlayerStyle();

        if (stealthPillTitle != null) {
            stealthPillTitle.setText(ghostActive ? "GHOST ON" : "VISIBLE");
            stealthPillTitle.setTextColor(ghostActive ? NothingTheme.COLOR_PURE_WHITE : NothingTheme.COLOR_TEXT_MUTED);
        }
        if (stealthPillDot != null) {
            stealthPillDot.setBackground(createDotDrawable(ghostActive ? NothingTheme.COLOR_NOTHING_RED : 0xFF55555C));
        }
        if (vaultPillTitle != null) {
            vaultPillTitle.setText(unlocked
                    ? "VAULT OPEN (" + hiddenCount + ")"
                    : "VAULT (" + hiddenCount + ")");
        }
        if (vaultPillDot != null) {
            vaultPillDot.setBackground(createDotDrawable(unlocked ? NothingTheme.COLOR_NOTHING_RED : (hiddenCount > 0 ? 0xFFFFFFFF : 0xFF55555C)));
        }
        if (playerPillTitle != null) {
            playerPillTitle.setText(md3Nothing ? "DECK: MD3" : "DECK: STD");
        }
        if (playerPillDot != null) {
            playerPillDot.setBackground(createDotDrawable(md3Nothing ? NothingTheme.COLOR_NOTHING_RED : 0xFF55555C));
        }

        if (privacyBadge != null) {
            privacyBadge.setText((ghostActive ? NothingLocale.tr("Ghost On", "Призрак вкл.") : NothingLocale.tr("Standard", "Обычный"))
                    + " · " + hiddenCount + " " + NothingLocale.tr("in vault", "в сейфе"));
        }
        if (visualsBadge != null) {
            boolean blur = NothingVisualsConfig.isMotionBlurEnabled();
            boolean snow = NothingVisualsConfig.isSnowflakesEnabled();
            if (blur && snow) {
                visualsBadge.setText(NothingLocale.tr("Blur + Particles", "Блюр + Частицы"));
            } else if (blur) {
                visualsBadge.setText("Motion Blur");
            } else {
                visualsBadge.setText(snow ? NothingLocale.tr("Particles On", "Частицы вкл.") : NothingLocale.tr("Clean AMOLED", "Чистый AMOLED"));
            }
        }
        if (playerBadge != null) {
            playerBadge.setText(md3Nothing
                    ? NothingLocale.tr("Nothing Red + Wavy", "Nothing Red + Волна")
                    : NothingLocale.tr("Seed Palette", "Из обложки"));
        }
        if (aiBadge != null) {
            int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
            aiBadge.setText(LlmConfig.getEffectiveModelName(preset));
        }
        if (pluginsBadge != null) {
            int count = NothingPluginManager.getInstance().getInstalledPlugins().size();
            pluginsBadge.setText(count + " " + NothingLocale.tr("installed", "установлено"));
        }
        if (hardwareBadge != null) {
            hardwareBadge.setText(NothingDeviceManager.getModelDisplayName(NothingDeviceManager.getInstance().getEffectiveModel()));
        }
        if (sshBadge != null) {
            int hosts = NothingSshConfig.getProfilesCount();
            sshBadge.setText(hosts > 0
                    ? (hosts + " " + NothingLocale.tr("saved hosts", "сохр. хостов"))
                    : NothingLocale.tr("Local Terminal", "Локальный клиент"));
        }
        if (convenienceBadge != null) {
            boolean autoOn = NothingConvenienceConfig.isAutoResponderEnabled();
            convenienceBadge.setText(autoOn
                    ? NothingLocale.tr("Auto-Reply Active", "Автоответчик вкл.")
                    : NothingLocale.tr("Standby", "Ожидание"));
        }

        if (systemCameraSwitch != null) {
            systemCameraSwitch.setChecked(NothingSecurityConfig.isSystemCameraInPicker(), false);
        }
        if (pureAmoledSwitch != null) {
            pureAmoledSwitch.setChecked(NothingSecurityConfig.isPureAmoledPortal(), false);
        }
        if (videoGesturesSwitch != null) {
            videoGesturesSwitch.setChecked(NothingSecurityConfig.isVideoGesturesEnabled(), false);
        }
        if (peekEverywhereSwitch != null) {
            peekEverywhereSwitch.setChecked(NothingSecurityConfig.isPeekAndPopEverywhere(), false);
        }
        if (md3PlayerSwitch != null) {
            md3PlayerSwitch.setChecked(md3Nothing, false);
        }
        if (ghostHeaderSwitch != null) {
            ghostHeaderSwitch.setChecked(NothingSecurityConfig.isGhostStatusInHeader(), false);
        }
        if (tabsRowValue != null) {
            tabsRowValue.setText(tw.nekomimi.nekogram.helpers.MainTabsHelper.getFragmentsCount() + " tabs");
        }
    }

    private void applyPortalSurfaceTheme() {
        int cardFill = NothingSecurityConfig.getPortalCardColor();
        int borderDefault = NothingSecurityConfig.getPortalBorderColor(false);
        int borderAccent = NothingSecurityConfig.getPortalBorderColor(true);
        int pillFill = NothingSecurityConfig.getPortalPillColor();

        if (heroCardView != null) {
            heroCardView.setBackground(createSurfaceDrawable(26, NothingSecurityConfig.getPortalHeroColor(), borderDefault));
        }
        if (mascotBtnView != null) {
            mascotBtnView.setBackground(createSurfaceDrawable(16, pillFill, 0x55D71921));
        }
        if (stealthPillView != null) {
            stealthPillView.setBackground(createSurfaceDrawable(14, pillFill, borderDefault));
        }
        if (vaultPillView != null) {
            vaultPillView.setBackground(createSurfaceDrawable(14, pillFill, borderDefault));
        }
        if (playerPillView != null) {
            playerPillView.setBackground(createSurfaceDrawable(14, pillFill, borderDefault));
        }
        if (searchBarView != null) {
            searchBarView.setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalSearchColor(), borderDefault));
        }
        if (quickDeckCard != null) {
            quickDeckCard.setBackground(createSurfaceDrawable(22, cardFill, borderDefault));
        }
        if (coreSubsystemsCard != null) {
            coreSubsystemsCard.setBackground(createSurfaceDrawable(22, cardFill, borderDefault));
        }
        if (systemFooterCard != null) {
            systemFooterCard.setBackground(createSurfaceDrawable(22, cardFill, borderDefault));
        }
        for (int i = 0; i < defaultBentoTiles.size(); i++) {
            defaultBentoTiles.get(i).setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalTileColor(), borderDefault));
        }
        for (int i = 0; i < accentBentoTiles.size(); i++) {
            accentBentoTiles.get(i).setBackground(createSurfaceDrawable(22, NothingSecurityConfig.getPortalTileColor(), borderAccent));
        }
        for (int i = 0; i < neutralChips.size(); i++) {
            neutralChips.get(i).setBackground(createSurfaceDrawable(16, pillFill, borderDefault));
        }
    }

    private View createSectionLabel(Context context, String label) {
        TextView tv = new TextView(context);
        tv.setText("[ " + label + " ]");
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setPadding(dp(4), dp(2), dp(4), dp(4));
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

    private static GradientDrawable createDotDrawable(int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        return gd;
    }

    @SuppressLint("ClickableViewAccessibility")
    private static void applyBounceTouch(View target) {
        target.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.965f).scaleY(0.965f).setDuration(90)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
            }
            return false;
        });
    }

    /**
     * Subtle animated Nothing OS dot-matrix radar drawn inside the Hero Portal header.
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
                        dotPaint.setAlpha((int) (20 + 55 * band));
                    } else {
                        dotPaint.setColor(0xFFFFFFFF);
                        dotPaint.setAlpha(14);
                    }
                    canvas.drawCircle(x, y, dp(1.1f), dotPaint);
                }
            }
            ringPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
            ringPaint.setAlpha((int) (26 * (1f - phase)));
            canvas.drawCircle(cx, cy, waveR, ringPaint);
        }
    }
}
