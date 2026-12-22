package org.telegram.nothing.settings;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.security.NothingSecurityConfig;
import org.telegram.nothing.ui.NothingSwitch;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingMotionBlurController;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.MainTabsLayout;

import java.util.ArrayList;
import java.util.Collections;

import tw.nekomimi.nekogram.helpers.MainTabsHelper;

/**
 * Interactive Bottom Tabs Editor for NothingGram.
 * Allows enabling/disabling optional tabs (Contacts, Calls, Profile, Feed, Music)
 * and reordering tabs while keeping Main (Chats) and Settings locked.
 */
public class NothingBottomTabsActivity extends BaseFragment {

    private LinearLayout previewRow;
    private TextView previewCountTv;
    private LinearLayout tabsListContainer;
    private TextView modeValueTv;
    private NothingSwitch compactTitlesSwitch;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("Bottom navigation tabs", "Нижняя панель вкладок"));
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
                    MainTabsHelper.resetTabOrder(currentAccount);
                    rebuildUi();
                    BulletinFactory.of(NothingBottomTabsActivity.this).createSuccessBulletin(
                            NothingLocale.tr("Bottom tabs reset", "Вкладки сброшены по умолчанию")).show();
                }
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(NothingTheme.bg());
        scroll.setVerticalScrollBarEnabled(false);
        NothingMotionBlurController.attachScrollView(scroll);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(10), dp(14), dp(36));

        // 1. Live Bar Preview
        LinearLayout previewCard = new LinearLayout(context);
        previewCard.setOrientation(LinearLayout.VERTICAL);
        previewCard.setBackground(makeBg(22, NothingSecurityConfig.getPortalHeroColor(), NothingSecurityConfig.getPortalBorderColor(true)));
        previewCard.setPadding(dp(14), dp(12), dp(14), dp(14));

        LinearLayout previewTop = new LinearLayout(context);
        previewTop.setOrientation(LinearLayout.HORIZONTAL);
        previewTop.setGravity(Gravity.CENTER_VERTICAL);

        TextView pvHeader = new TextView(context);
        pvHeader.setText(NothingLocale.tr("Preview", "Предпросмотр панели"));
        pvHeader.setTypeface(NothingTheme.getNdotFont());
        pvHeader.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        pvHeader.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        previewTop.addView(pvHeader, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        if (NothingBadgeHelper.isNew(NothingBadgeHelper.KEY_BOTTOM_TABS_EDITOR)) {
            previewTop.addView(NothingBadgeHelper.createNewPill(context), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        }

        previewCountTv = new TextView(context);
        previewCountTv.setTypeface(NothingTheme.getNdotFont());
        previewCountTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
        previewCountTv.setTextColor(NothingTheme.textMuted());
        previewTop.addView(previewCountTv);
        previewCard.addView(previewTop, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        previewRow = new LinearLayout(context);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER);
        previewRow.setBackground(makeBg(24, NothingSecurityConfig.getPortalPillColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        previewRow.setPadding(dp(6), dp(6), dp(6), dp(6));
        previewCard.addView(previewRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52));

        TextView lockHint = new TextView(context);
        lockHint.setText(NothingLocale.tr(
                "Main (Chats) and Settings are locked and always remain on the bar.",
                "Главная (Чаты) и Настройки закреплены — без них навигация не работает."));
        lockHint.setTypeface(NothingTheme.getSecondaryFont());
        lockHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        lockHint.setTextColor(NothingTheme.textMuted());
        previewCard.addView(lockHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));

        root.addView(previewCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 2. Bar Mode & Compact Style Card
        LinearLayout styleCard = new LinearLayout(context);
        styleCard.setOrientation(LinearLayout.VERTICAL);
        styleCard.setBackground(makeBg(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        styleCard.setPadding(dp(14), dp(8), dp(14), dp(8));

        LinearLayout modeRow = new LinearLayout(context);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setGravity(Gravity.CENTER_VERTICAL);
        modeRow.setPadding(dp(2), dp(10), dp(2), dp(10));

        TextView modeTitle = new TextView(context);
        modeTitle.setText(NothingLocale.tr("Bottom Bar Mode", "Режим нижней панели"));
        modeTitle.setTypeface(NothingTheme.getNtypeFont());
        modeTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        modeTitle.setTextColor(NothingTheme.textPrimary());
        modeRow.addView(modeTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        modeValueTv = new TextView(context);
        modeValueTv.setTypeface(NothingTheme.getNdotFont());
        modeValueTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        modeValueTv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        modeRow.addView(modeValueTv);
        modeRow.setOnClickListener(v -> {
            int next = (MainTabsLayout.getBottomNavigationMode() + 1) % 3;
            MainTabsLayout.setBottomNavigationMode(next);
            MainTabsHelper.notifyTabsChanged(currentAccount);
            updateModeLabel();
        });
        styleCard.addView(modeRow);

        View div = new View(context);
        div.setBackgroundColor(NothingTheme.divider());
        styleCard.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        LinearLayout titlesRow = new LinearLayout(context);
        titlesRow.setOrientation(LinearLayout.HORIZONTAL);
        titlesRow.setGravity(Gravity.CENTER_VERTICAL);
        titlesRow.setPadding(dp(2), dp(10), dp(2), dp(10));

        TextView titlesTv = new TextView(context);
        titlesTv.setText(NothingLocale.tr("Compact Icon-Only Tabs", "Скрыть подписи вкладок"));
        titlesTv.setTypeface(NothingTheme.getNtypeFont());
        titlesTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        titlesTv.setTextColor(NothingTheme.textPrimary());
        titlesRow.addView(titlesTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        compactTitlesSwitch = new NothingSwitch(context);
        compactTitlesSwitch.setChecked(MainTabsHelper.isMainTabsHideTitleStyle(), false);
        compactTitlesSwitch.setOnCheckedChangeListener((sw, checked) -> {
            xyz.nextalone.nagram.NaConfig.INSTANCE.getMainTabsHideTitles().setConfigBool(checked);
            MainTabsHelper.notifyTabsChanged(currentAccount);
            rebuildUi();
        });
        titlesRow.setOnClickListener(v -> compactTitlesSwitch.performClick());
        titlesRow.addView(compactTitlesSwitch);
        styleCard.addView(titlesRow);

        root.addView(styleCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 3. Ordered Editable Tabs List
        TextView listHeader = new TextView(context);
        listHeader.setText(NothingLocale.tr("Tabs order and visibility", "Порядок и состав вкладок"));
        listHeader.setTypeface(NothingTheme.getNdotFont());
        listHeader.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        listHeader.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        listHeader.setPadding(dp(4), 0, dp(4), dp(6));
        root.addView(listHeader);

        tabsListContainer = new LinearLayout(context);
        tabsListContainer.setOrientation(LinearLayout.VERTICAL);
        tabsListContainer.setBackground(makeBg(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        tabsListContainer.setPadding(dp(12), dp(6), dp(12), dp(6));
        root.addView(tabsListContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        scroll.addView(root);
        fragmentView = scroll;
        updateModeLabel();
        rebuildUi();
        return fragmentView;
    }

    private void updateModeLabel() {
        if (modeValueTv == null) return;
        int m = MainTabsLayout.getBottomNavigationMode();
        if (m == MainTabsLayout.BOTTOM_NAVIGATION_MODE_HIDE) {
            modeValueTv.setText(NothingLocale.tr("Hidden", "Скрыта"));
        } else if (m == MainTabsLayout.BOTTOM_NAVIGATION_MODE_FLOATING) {
            modeValueTv.setText(NothingLocale.tr("Floating", "Парящая"));
        } else {
            modeValueTv.setText(NothingLocale.tr("Standard", "Обычная"));
        }
    }

    private void rebuildUi() {
        if (getParentActivity() == null) return;
        Context context = getParentActivity();
        ArrayList<Integer> order = MainTabsHelper.getTabOrder();
        ArrayList<Integer> visible = MainTabsHelper.getVisibleTabIds(currentAccount);

        if (previewCountTv != null) {
            previewCountTv.setText(visible.size() + " / " + order.size());
        }

        if (previewRow != null) {
            previewRow.removeAllViews();
            for (int i = 0; i < visible.size(); i++) {
                int tabId = visible.get(i);
                LinearLayout item = new LinearLayout(context);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER);
                if (tabId == MainTabsHelper.TAB_CHATS) {
                    item.setBackground(makeBg(16, 0x26D71921, 0x66D71921));
                }

                ImageView iv = new ImageView(context);
                iv.setImageResource(getTabIconRes(tabId));
                iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                iv.setColorFilter(tabId == MainTabsHelper.TAB_CHATS ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN);
                item.addView(iv, LayoutHelper.createLinear(18, 18));

                if (!MainTabsHelper.isMainTabsHideTitleStyle()) {
                    TextView tv = new TextView(context);
                    tv.setText(getTabTitle(tabId));
                    tv.setTypeface(NothingTheme.getNtypeFont());
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 9.5f);
                    tv.setTextColor(tabId == MainTabsHelper.TAB_CHATS ? NothingTheme.textPrimary() : NothingTheme.textMuted());
                    tv.setSingleLine(true);
                    tv.setEllipsize(TextUtils.TruncateAt.END);
                    item.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
                }

                previewRow.addView(item, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, 2, 0, 2, 0));
            }
        }

        if (tabsListContainer != null) {
            tabsListContainer.removeAllViews();
            for (int i = 0; i < order.size(); i++) {
                final int pos = i;
                final int tabId = order.get(i);
                final boolean mandatory = MainTabsHelper.isTabMandatory(tabId);
                final boolean enabled = MainTabsHelper.isTabEnabled(currentAccount, tabId);

                if (i > 0) {
                    View div = new View(context);
                    div.setBackgroundColor(NothingTheme.divider());
                    tabsListContainer.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));
                }

                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(2), dp(10), dp(2), dp(10));

                ImageView icon = new ImageView(context);
                icon.setImageResource(getTabIconRes(tabId));
                icon.setColorFilter(enabled ? NothingTheme.textPrimary() : NothingTheme.textMuted(), PorterDuff.Mode.SRC_IN);
                icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                row.addView(icon, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

                LinearLayout textCol = new LinearLayout(context);
                textCol.setOrientation(LinearLayout.VERTICAL);

                LinearLayout titleLine = new LinearLayout(context);
                titleLine.setOrientation(LinearLayout.HORIZONTAL);
                titleLine.setGravity(Gravity.CENTER_VERTICAL);

                TextView titleTv = new TextView(context);
                titleTv.setText(getTabTitle(tabId));
                titleTv.setTypeface(NothingTheme.getNtypeFont());
                titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
                titleTv.setTextColor(enabled ? NothingTheme.textPrimary() : NothingTheme.textMuted());
                titleLine.addView(titleTv);

                if (mandatory) {
                    TextView lockTag = new TextView(context);
                    lockTag.setText(NothingLocale.tr("Locked", "Закреплена"));
                    lockTag.setTypeface(NothingTheme.getNtypeFont());
                    lockTag.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f);
                    lockTag.setTextColor(NothingTheme.textMuted());
                    lockTag.setPadding(dp(6), dp(1.5f), dp(6), dp(1.5f));
                    lockTag.setBackground(makeBg(6, NothingTheme.pillBg(), NothingTheme.borderSubtle()));
                    titleLine.addView(lockTag, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
                } else if (tabId == MainTabsHelper.TAB_MUSIC && NothingBadgeHelper.isNew(NothingBadgeHelper.KEY_LOCAL_MUSIC_TAB)) {
                    titleLine.addView(NothingBadgeHelper.createNewPill(context), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
                }

                textCol.addView(titleLine);

                TextView subTv = new TextView(context);
                subTv.setText(getTabSubtitle(tabId));
                subTv.setTypeface(NothingTheme.getSecondaryFont());
                subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
                subTv.setTextColor(NothingTheme.textMuted());
                textCol.addView(subTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

                row.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));

                // Reorder Up / Down controls
                TextView upBtn = createOrderBtn(context, "↑", pos > 0);
                upBtn.setOnClickListener(v -> {
                    if (pos <= 0) return;
                    Collections.swap(order, pos, pos - 1);
                    MainTabsHelper.saveTabOrder(currentAccount, order);
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    rebuildUi();
                });
                row.addView(upBtn, LayoutHelper.createLinear(30, 30, Gravity.CENTER_VERTICAL, 0, 0, 4, 0));

                TextView downBtn = createOrderBtn(context, "↓", pos < order.size() - 1);
                downBtn.setOnClickListener(v -> {
                    if (pos >= order.size() - 1) return;
                    Collections.swap(order, pos, pos + 1);
                    MainTabsHelper.saveTabOrder(currentAccount, order);
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    rebuildUi();
                });
                row.addView(downBtn, LayoutHelper.createLinear(30, 30, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

                if (mandatory) {
                    ImageView lockIcon = new ImageView(context);
                    lockIcon.setImageResource(R.drawable.ic_lock_white);
                    lockIcon.setColorFilter(NothingTheme.COLOR_NOTHING_RED, PorterDuff.Mode.SRC_IN);
                    lockIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    row.setOnClickListener(v -> BulletinFactory.of(this).createSimpleBulletin(
                            R.raw.info,
                            NothingLocale.tr("Main & Settings cannot be removed", "Главную и Настройки нельзя убрать")).show());
                    row.addView(lockIcon, LayoutHelper.createLinear(48, 28, Gravity.CENTER_VERTICAL));
                } else {
                    NothingSwitch sw = new NothingSwitch(context);
                    sw.setChecked(enabled, false);
                    sw.setOnCheckedChangeListener((view, isChecked) -> {
                        MainTabsHelper.setTabEnabled(currentAccount, tabId, isChecked);
                        rebuildUi();
                    });
                    row.setOnClickListener(v -> sw.performClick());
                    row.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                }

                tabsListContainer.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
        }
    }

    private TextView createOrderBtn(Context context, String glyph, boolean active) {
        TextView btn = new TextView(context);
        btn.setText(glyph);
        btn.setGravity(Gravity.CENTER);
        btn.setTypeface(NothingTheme.getNdotFont());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
        btn.setTextColor(active ? NothingTheme.COLOR_PURE_WHITE : 0x448E8E93);
        btn.setBackground(makeBg(10, NothingSecurityConfig.getPortalPillColor(), active ? 0x26FFFFFF : 0x10FFFFFF));
        return btn;
    }

    private static String getTabTitle(int tabId) {
        switch (tabId) {
            case MainTabsHelper.TAB_CHATS:
                return LocaleController.getString(R.string.MainTabsChats);
            case MainTabsHelper.TAB_CONTACTS:
                return LocaleController.getString(R.string.MainTabsContacts);
            case MainTabsHelper.TAB_SETTINGS:
                return LocaleController.getString(R.string.Settings);
            case MainTabsHelper.TAB_CALLS:
                return LocaleController.getString(R.string.MainTabsCalls);
            case MainTabsHelper.TAB_PROFILE:
                return LocaleController.getString(R.string.MainTabsProfile);
            case MainTabsHelper.TAB_FEED:
                return LocaleController.getString(R.string.Feed);
            case MainTabsHelper.TAB_MUSIC:
                return LocaleController.getString(R.string.AttachMusic);
            default:
                return "";
        }
    }

    private static String getTabSubtitle(int tabId) {
        switch (tabId) {
            case MainTabsHelper.TAB_CHATS:
                return NothingLocale.tr("Primary home feed & dialogs", "Главная лента чатов и папок");
            case MainTabsHelper.TAB_SETTINGS:
                return NothingLocale.tr("Settings & NothingGram Portal", "Настройки и Портал NothingGram");
            case MainTabsHelper.TAB_MUSIC:
                return NothingLocale.tr("Device local audio + MD3 player deck", "Музыка с телефона и плеер MD3");
            case MainTabsHelper.TAB_CONTACTS:
                return NothingLocale.tr("Phonebook & Telegram contacts", "Контакты и адресная книга");
            case MainTabsHelper.TAB_CALLS:
                return NothingLocale.tr("Voice & video call history", "История аудио- и видеозвонков");
            case MainTabsHelper.TAB_PROFILE:
                return NothingLocale.tr("Quick profile & account switcher", "Ваш профиль и переключение аккаунтов");
            case MainTabsHelper.TAB_FEED:
                return NothingLocale.tr("Unified channels feed", "Объединённая лента каналов");
            default:
                return "";
        }
    }

    private static int getTabIconRes(int tabId) {
        switch (tabId) {
            case MainTabsHelper.TAB_CHATS:
                return R.drawable.tabs_chats_24;
            case MainTabsHelper.TAB_CONTACTS:
                return R.drawable.tabs_contacts_24;
            case MainTabsHelper.TAB_SETTINGS:
                return R.drawable.outline_profile_settings;
            case MainTabsHelper.TAB_CALLS:
                return R.drawable.tabs_calls_24;
            case MainTabsHelper.TAB_PROFILE:
                return R.drawable.msg_openprofile;
            case MainTabsHelper.TAB_FEED:
                return R.drawable.ic_feed;
            case MainTabsHelper.TAB_MUSIC:
                return R.drawable.msg_media;
            default:
                return R.drawable.msg_settings_old;
        }
    }

    private static GradientDrawable makeBg(int radiusDp, int fill, int stroke) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(radiusDp));
        gd.setColor(fill);
        gd.setStroke(dp(1), stroke);
        return gd;
    }
}
