package org.telegram.nothing.convenience;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

import java.util.HashSet;
import java.util.Set;

public class NothingConvenienceConfig {

    private static final String PREFS_NAME = "nothing_convenience_config";

    public static final int TRIGGER_WHEN_AWAY = 0;       // Только когда я не в сети (приложение свернуто / экран выкл)
    public static final int TRIGGER_ALWAYS = 1;          // Всегда отвечать
    public static final int TRIGGER_PEER_OFFLINE = 2;    // Только если собеседник не в сети

    public static final int TARGET_ALL_PRIVATE = 0;      // Все личные чаты
    public static final int TARGET_CONTACTS_ONLY = 1;    // Только контакты
    public static final int TARGET_NON_CONTACTS = 2;     // Только незнакомые

    public static final int COOLDOWN_ONCE_PER_SESSION = 0; // 1 раз за беседу (до нашего ответа)
    public static final int COOLDOWN_5_MINUTES = 1;
    public static final int COOLDOWN_15_MINUTES = 2;
    public static final int COOLDOWN_1_HOUR = 3;
    public static final int COOLDOWN_24_HOURS = 4;
    public static final int COOLDOWN_EVERY_MESSAGE = 5;

    public static String[] getTriggerTitles() {
        if (org.telegram.nothing.NothingLocale.isRussian()) {
            return new String[]{"Не в сети", "Всегда", "Собеседник оффлайн"};
        } else {
            return new String[]{"When away", "Always", "Peer offline"};
        }
    }

    public static String[] getTriggerDescriptions() {
        if (org.telegram.nothing.NothingLocale.isRussian()) {
            return new String[]{
                    "Отвечает, только когда экран заблокирован или приложение свернуто (вы не в чате).",
                    "Отвечает на любые входящие сообщения в подходящих диалогах.",
                    "Отвечает, только если собеседник сам находится не в сети."
            };
        } else {
            return new String[]{
                    "Replies only when screen is locked or app is in background (you are away).",
                    "Replies to any incoming message in eligible chats.",
                    "Replies only if the sender is currently offline."
            };
        }
    }

    public static String[] getTargetTitles() {
        if (org.telegram.nothing.NothingLocale.isRussian()) {
            return new String[]{"Все личные чаты", "Только контакты", "Только не-контакты"};
        } else {
            return new String[]{"All direct chats", "Contacts only", "Non-contacts only"};
        }
    }

    public static String[] getCooldownTitles() {
        if (org.telegram.nothing.NothingLocale.isRussian()) {
            return new String[]{
                    "1 раз за беседу (до вашего ответа)",
                    "Каждые 5 минут",
                    "Каждые 15 минут",
                    "Каждый час",
                    "Каждые 24 часа",
                    "Каждое входящее сообщение"
            };
        } else {
            return new String[]{
                    "Once per conversation (until you reply)",
                    "Every 5 minutes",
                    "Every 15 minutes",
                    "Every hour",
                    "Every 24 hours",
                    "Every incoming message"
            };
        }
    }

    public static String[] getDelayTitles() {
        if (org.telegram.nothing.NothingLocale.isRussian()) {
            return new String[]{
                    "Без задержки (0 сек)",
                    "1 секунда",
                    "2 секунды (рекомендуется)",
                    "5 секунд",
                    "10 секунд"
            };
        } else {
            return new String[]{
                    "No delay (0s)",
                    "1 second",
                    "2 seconds (recommended)",
                    "5 seconds",
                    "10 seconds"
            };
        }
    }

    public static final String[] TRIGGER_TITLES = new String[]{
            "Не в сети",
            "Всегда",
            "Собеседник оффлайн"
    };

    public static final String[] TRIGGER_DESCRIPTIONS = new String[]{
            "Отвечает, только когда экран заблокирован или приложение свернуто (вы не в чате).",
            "Отвечает на любые входящие сообщения в подходящих диалогах.",
            "Отвечает, только если собеседник сам находится не в сети."
    };

    public static final String[] TARGET_TITLES = new String[]{
            "Все личные чаты",
            "Только контакты",
            "Только не-контакты"
    };

    public static final String[] COOLDOWN_TITLES = new String[]{
            "1 раз за беседу (до вашего ответа)",
            "Каждые 5 минут",
            "Каждые 15 минут",
            "Каждый час",
            "Каждые 24 часа",
            "Каждое входящее сообщение"
    };

    public static final String[] DELAY_TITLES = new String[]{
            "Без задержки (0 сек)",
            "1 секунда",
            "2 секунды (рекомендуется)",
            "5 секунд",
            "10 секунд"
    };

    public static final int[] DELAY_VALUES = new int[]{0, 1, 2, 5, 10};

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isAutoResponderEnabled() {
        return getPrefs().getBoolean("auto_responder_enabled", false);
    }

    public static void setAutoResponderEnabled(boolean enabled) {
        getPrefs().edit().putBoolean("auto_responder_enabled", enabled).apply();
    }

    public static String getAutoReplyText() {
        return getPrefs().getString("auto_reply_text", org.telegram.nothing.NothingLocale.tr("Hi! I'm away right now, will reply later.", "Привет! Сейчас я не на связи, отвечу позже."));
    }

    public static void setAutoReplyText(String text) {
        getPrefs().edit().putString("auto_reply_text", text != null ? text.trim() : "").apply();
    }

    public static int getTriggerCondition() {
        return Math.max(0, Math.min(2, getPrefs().getInt("trigger_condition", TRIGGER_WHEN_AWAY)));
    }

    public static void setTriggerCondition(int mode) {
        getPrefs().edit().putInt("trigger_condition", mode).apply();
    }

    public static int getTargetFilter() {
        return Math.max(0, Math.min(2, getPrefs().getInt("target_filter", TARGET_ALL_PRIVATE)));
    }

    public static void setTargetFilter(int filter) {
        getPrefs().edit().putInt("target_filter", filter).apply();
    }

    public static boolean isOnlyPrivateChats() {
        return getPrefs().getBoolean("only_private_chats", true);
    }

    public static void setOnlyPrivateChats(boolean val) {
        getPrefs().edit().putBoolean("only_private_chats", val).apply();
    }

    public static boolean isIgnoreBots() {
        return getPrefs().getBoolean("ignore_bots", true);
    }

    public static void setIgnoreBots(boolean val) {
        getPrefs().edit().putBoolean("ignore_bots", val).apply();
    }

    public static boolean isIgnoreMuted() {
        return getPrefs().getBoolean("ignore_muted", false);
    }

    public static void setIgnoreMuted(boolean val) {
        getPrefs().edit().putBoolean("ignore_muted", val).apply();
    }

    public static boolean isReplyAsQuote() {
        return getPrefs().getBoolean("reply_as_quote", true);
    }

    public static void setReplyAsQuote(boolean val) {
        getPrefs().edit().putBoolean("reply_as_quote", val).apply();
    }

    public static int getCooldownMode() {
        return Math.max(0, Math.min(5, getPrefs().getInt("cooldown_mode", COOLDOWN_ONCE_PER_SESSION)));
    }

    public static void setCooldownMode(int mode) {
        getPrefs().edit().putInt("cooldown_mode", mode).apply();
    }

    public static long getCooldownMillis() {
        switch (getCooldownMode()) {
            case COOLDOWN_5_MINUTES:
                return 5 * 60 * 1000L;
            case COOLDOWN_15_MINUTES:
                return 15 * 60 * 1000L;
            case COOLDOWN_1_HOUR:
                return 60 * 60 * 1000L;
            case COOLDOWN_24_HOURS:
                return 24 * 60 * 60 * 1000L;
            case COOLDOWN_EVERY_MESSAGE:
                return 0L;
            case COOLDOWN_ONCE_PER_SESSION:
            default:
                return Long.MAX_VALUE;
        }
    }

    public static int getDelaySeconds() {
        return getPrefs().getInt("delay_seconds", 2);
    }

    public static void setDelaySeconds(int seconds) {
        getPrefs().edit().putInt("delay_seconds", seconds).apply();
    }

    public static Set<String> getWhitelist() {
        return new HashSet<>(getPrefs().getStringSet("whitelist_users", new HashSet<>()));
    }

    public static boolean isWhitelisted(long userId) {
        return getWhitelist().contains(String.valueOf(userId));
    }

    public static void addToWhitelist(long userId) {
        Set<String> set = new HashSet<>(getWhitelist());
        set.add(String.valueOf(userId));
        getPrefs().edit().putStringSet("whitelist_users", set).apply();
    }

    public static void removeFromWhitelist(long userId) {
        Set<String> set = new HashSet<>(getWhitelist());
        set.remove(String.valueOf(userId));
        getPrefs().edit().putStringSet("whitelist_users", set).apply();
    }

    public static void clearWhitelist() {
        getPrefs().edit().putStringSet("whitelist_users", new HashSet<>()).apply();
    }

    public static Set<String> getBlacklist() {
        return new HashSet<>(getPrefs().getStringSet("blacklist_users", new HashSet<>()));
    }

    public static boolean isBlacklisted(long userId) {
        return getBlacklist().contains(String.valueOf(userId));
    }

    public static void addToBlacklist(long userId) {
        Set<String> set = new HashSet<>(getBlacklist());
        set.add(String.valueOf(userId));
        getPrefs().edit().putStringSet("blacklist_users", set).apply();
    }

    public static void removeFromBlacklist(long userId) {
        Set<String> set = new HashSet<>(getBlacklist());
        set.remove(String.valueOf(userId));
        getPrefs().edit().putStringSet("blacklist_users", set).apply();
    }

    public static void clearBlacklist() {
        getPrefs().edit().putStringSet("blacklist_users", new HashSet<>()).apply();
    }

    public static boolean isWhitelistOnly() {
        return getPrefs().getBoolean("whitelist_only", false);
    }

    public static void setWhitelistOnly(boolean val) {
        getPrefs().edit().putBoolean("whitelist_only", val).apply();
    }
}
