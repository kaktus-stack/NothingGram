package tw.nekomimi.nekogram.helpers;

import android.content.SharedPreferences;
import android.text.TextUtils;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.appearance.MainTabsUiHelper;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.nothing.security.NothingSecurityConfig;

import java.util.ArrayList;
import java.util.List;

import xyz.nextalone.nagram.NaConfig;

public final class MainTabsHelper {
    public static final int MAIN_TABS_HEIGHT = 56;
    public static final int MAIN_TABS_HEIGHT_IOS = 60;
    public static final int MAIN_TABS_MARGIN = 8;
    public static final int MAIN_TABS_MARGIN_COMPACT = 4;
    public static final int FILTER_TABS_HEIGHT = 36;
    public static final int TAB_WIDTH = 76;
    public static final int TAB_PADDING = 4;

    public static final int TAB_CHATS = 0;
    public static final int TAB_CONTACTS = 1;
    public static final int TAB_SETTINGS = 2;
    public static final int TAB_CALLS = 3;
    public static final int TAB_PROFILE = 4;
    public static final int TAB_FEED = 5;
    public static final int TAB_MUSIC = 6;

    private static final String PREFS_KEY_TAB_ORDER = "nothing_bottom_tabs_order_v1";
    private static final int[] DEFAULT_TAB_ORDER = {
            TAB_CHATS,
            TAB_MUSIC,
            TAB_CONTACTS,
            TAB_CALLS,
            TAB_PROFILE,
            TAB_FEED,
            TAB_SETTINGS
    };

    private MainTabsHelper() {
    }

    public static boolean isTabMandatory(int tabId) {
        return tabId == TAB_CHATS || tabId == TAB_SETTINGS;
    }

    public static boolean isMainTabsHideTitleStyle() {
        return NaConfig.INSTANCE.getMainTabsHideTitles().Bool();
    }

    public static int getMainTabsHeight() {
        if (isMainTabsHideTitleStyle()) {
            return FILTER_TABS_HEIGHT;
        }
        return MainTabsUiHelper.isIosNavigationBar() ? MAIN_TABS_HEIGHT_IOS : MAIN_TABS_HEIGHT;
    }

    public static int getMainTabsMargin() {
        return isMainTabsHideTitleStyle() ? MAIN_TABS_MARGIN_COMPACT : MAIN_TABS_MARGIN;
    }

    public static int getMainTabsHeightWithMargins() {
        return getMainTabsHeight() + getMainTabsMargin() * 2;
    }

    public static boolean isContactsTabHidden() {
        return NaConfig.INSTANCE.getMainTabsHideContacts().Bool();
    }

    public static boolean isCallsTabHidden() {
        return NaConfig.INSTANCE.getMainTabsHideCallsSettings().Bool();
    }

    public static boolean isCallsTabShown(int account) {
        return UserConfig.getInstance(account).showCallsTab && !isCallsTabHidden();
    }

    public static boolean isProfileTabHidden() {
        return NaConfig.INSTANCE.getMainTabsHideProfile().Bool();
    }

    public static boolean isFeedTabShown() {
        return AppearanceConfig.showFeedTab();
    }

    public static boolean isMusicTabShown() {
        return NothingSecurityConfig.isMusicTabEnabled();
    }

    public static boolean isTabEnabled(int account, int tabId) {
        switch (tabId) {
            case TAB_CHATS:
            case TAB_SETTINGS:
                return true; // Locked mandatory tabs
            case TAB_CONTACTS:
                return !isContactsTabHidden();
            case TAB_CALLS:
                return isCallsTabShown(account);
            case TAB_PROFILE:
                return !isProfileTabHidden();
            case TAB_FEED:
                return isFeedTabShown();
            case TAB_MUSIC:
                return isMusicTabShown();
            default:
                return false;
        }
    }

    public static void setTabEnabled(int account, int tabId, boolean enabled) {
        if (isTabMandatory(tabId)) {
            return;
        }
        switch (tabId) {
            case TAB_CONTACTS:
                NaConfig.INSTANCE.getMainTabsHideContacts().setConfigBool(!enabled);
                break;
            case TAB_CALLS:
                NaConfig.INSTANCE.getMainTabsHideCallsSettings().setConfigBool(!enabled);
                if (enabled) {
                    UserConfig.getInstance(account).setShowCallsTab(true);
                }
                break;
            case TAB_PROFILE:
                NaConfig.INSTANCE.getMainTabsHideProfile().setConfigBool(!enabled);
                break;
            case TAB_FEED:
                AppearanceConfig.showFeedTab.setConfigBool(enabled);
                break;
            case TAB_MUSIC:
                NothingSecurityConfig.setMusicTabEnabled(enabled);
                break;
        }
        notifyTabsChanged(account);
    }

    public static ArrayList<Integer> getTabOrder() {
        ArrayList<Integer> order = new ArrayList<>();
        SharedPreferences prefs = ApplicationLoader.applicationContext != null
                ? tw.nekomimi.nekogram.NekoConfig.getPreferences()
                : null;
        String raw = prefs != null ? prefs.getString(PREFS_KEY_TAB_ORDER, null) : null;
        if (!TextUtils.isEmpty(raw)) {
            String[] parts = raw.split(",");
            for (String p : parts) {
                try {
                    int id = Integer.parseInt(p.trim());
                    if (isValidTabId(id) && !order.contains(id)) {
                        order.add(id);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        for (int def : DEFAULT_TAB_ORDER) {
            if (!order.contains(def)) {
                order.add(def);
            }
        }
        return order;
    }

    public static void saveTabOrder(int account, List<Integer> order) {
        if (order == null) {
            return;
        }
        ArrayList<Integer> normalized = new ArrayList<>();
        for (int id : order) {
            if (isValidTabId(id) && !normalized.contains(id)) {
                normalized.add(id);
            }
        }
        for (int def : DEFAULT_TAB_ORDER) {
            if (!normalized.contains(def)) {
                normalized.add(def);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < normalized.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(normalized.get(i));
        }
        if (ApplicationLoader.applicationContext != null) {
            tw.nekomimi.nekogram.NekoConfig.getPreferences()
                    .edit()
                    .putString(PREFS_KEY_TAB_ORDER, sb.toString())
                    .apply();
        }
        notifyTabsChanged(account);
    }

    public static void resetTabOrder(int account) {
        if (ApplicationLoader.applicationContext != null) {
            tw.nekomimi.nekogram.NekoConfig.getPreferences()
                    .edit()
                    .remove(PREFS_KEY_TAB_ORDER)
                    .apply();
        }
        NaConfig.INSTANCE.getMainTabsHideContacts().setConfigBool(false);
        NaConfig.INSTANCE.getMainTabsHideCallsSettings().setConfigBool(false);
        NaConfig.INSTANCE.getMainTabsHideProfile().setConfigBool(false);
        NothingSecurityConfig.setMusicTabEnabled(true);
        notifyTabsChanged(account);
    }

    private static boolean isValidTabId(int id) {
        return id >= TAB_CHATS && id <= TAB_MUSIC;
    }

    public static void notifyTabsChanged(int account) {
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.mainTabsLayoutChanged);
    }

    public static ArrayList<Integer> getVisibleTabIds(int account) {
        ArrayList<Integer> order = getTabOrder();
        ArrayList<Integer> visible = new ArrayList<>(order.size());
        for (int i = 0; i < order.size(); i++) {
            int id = order.get(i);
            if (isTabEnabled(account, id)) {
                visible.add(id);
            }
        }
        if (!visible.contains(TAB_CHATS)) {
            visible.add(0, TAB_CHATS);
        }
        if (!visible.contains(TAB_SETTINGS)) {
            visible.add(TAB_SETTINGS);
        }
        return visible;
    }

    public static String getLayoutSignature(int account) {
        ArrayList<Integer> visible = getVisibleTabIds(account);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < visible.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(visible.get(i));
        }
        return sb.toString();
    }

    public static int getTabPosition(int account, int tabId) {
        return getVisibleTabIds(account).indexOf(tabId);
    }

    public static int getTabIdAtPosition(int account, int position) {
        ArrayList<Integer> visible = getVisibleTabIds(account);
        if (position < 0 || position >= visible.size()) {
            return TAB_CHATS;
        }
        return visible.get(position);
    }

    public static boolean hasContactsOrFeedTab() {
        return !isContactsTabHidden() || isFeedTabShown();
    }

    public static int getChatsPosition() {
        return getTabPosition(UserConfig.selectedAccount, TAB_CHATS);
    }

    public static int getContactsPosition() {
        int acc = UserConfig.selectedAccount;
        int feed = getTabPosition(acc, TAB_FEED);
        if (feed >= 0 && isFeedTabShown()) {
            return feed;
        }
        return getTabPosition(acc, TAB_CONTACTS);
    }

    public static int getCallsOrSettingsPosition() {
        int acc = UserConfig.selectedAccount;
        int settings = getTabPosition(acc, TAB_SETTINGS);
        return settings >= 0 ? settings : getTabPosition(acc, TAB_CALLS);
    }

    public static int getProfilePosition() {
        return getTabPosition(UserConfig.selectedAccount, TAB_PROFILE);
    }

    public static int getFragmentsCount() {
        return getVisibleTabIds(UserConfig.selectedAccount).size();
    }

    public static int getTabsViewWidth() {
        return TAB_WIDTH * getFragmentsCount() + (getMainTabsMargin() + TAB_PADDING) * 2;
    }
}
