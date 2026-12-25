package org.telegram.nothing.gifts;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.nothing.device.NothingDeviceManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Syncs NothingGram collectible gifts from backend JSON configs,
 * allows up to 2 simultaneous gifts orbiting each user's avatar
 * (unlimited for owner ID 6322581754), and controls own-avatar visibility
 * next to outgoing messages in chats. Local test/demo gift granting is disabled.
 */
public final class NothingGiftManager {

    public static final int ORBIT_ALL = 0;          // Profile + Chats + Dialogs
    public static final int ORBIT_PROFILE_ONLY = 1; // Profile only
    public static final int ORBIT_OFF = 2;          // Disabled
    public static final int MAX_ORBIT_SLOTS = 2;
    public static final long UNLIMITED_ORBIT_USER_ID = 6322581754L;

    private static final String PREFS_NAME = "nothing_gifts_prefs";
    private static final String KEY_ORBIT_MODE = "orbit_mode";
    private static final String KEY_SHOW_OWN_AVATAR_CHAT = "show_own_avatar_chat";
    private static final String KEY_EQUIPPED_CACHE = "equipped_cache_json_v2";
    private static final String KEY_SELF_EQUIPPED_IDS = "self_equipped_ids_json";
    private static final String KEY_SELF_EQUIPPED_OVERRIDDEN = "self_equipped_overridden";
    private static final String KEY_LAST_SYNC = "last_sync_ms";
    private static final long SYNC_INTERVAL_MS = 120_000L;

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final ConcurrentHashMap<Long, List<NothingGift>> USER_GIFTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, List<NothingGift>> EQUIPPED_BY_USER = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Long> USER_FETCH_AT = new ConcurrentHashMap<>();

    private static volatile boolean cacheLoaded = false;
    private static volatile boolean selfIdsLoaded = false;
    private static volatile boolean syncingAll = false;
    private static final List<Long> SELF_EQUIPPED_IDS = new ArrayList<>();

    private NothingGiftManager() {}

    public static int getMaxOrbitSlots(long userId) {
        return userId == UNLIMITED_ORBIT_USER_ID ? Integer.MAX_VALUE : MAX_ORBIT_SLOTS;
    }

    private static long getSelfUserId() {
        try {
            return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void ensureLoaded() {
        if (cacheLoaded || ApplicationLoader.applicationContext == null) {
            return;
        }
        cacheLoaded = true;
        try {
            String raw = getPrefs().getString(KEY_EQUIPPED_CACHE, "");
            if (raw != null && !raw.isEmpty()) {
                JSONObject map = new JSONObject(raw);
                JSONArray names = map.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String key = names.optString(i);
                        long uid;
                        try {
                            uid = Long.parseLong(key);
                        } catch (NumberFormatException ignored) {
                            continue;
                        }
                        int cap = getMaxOrbitSlots(uid);
                        JSONArray arr = map.optJSONArray(key);
                        List<NothingGift> list = new ArrayList<>();
                        if (arr != null) {
                            for (int j = 0; j < arr.length() && list.size() < cap; j++) {
                                NothingGift g = NothingGift.fromJson(arr.optJSONObject(j));
                                if (g != null && g.id > 0) list.add(g);
                            }
                        } else {
                            NothingGift single = NothingGift.fromJson(map.optJSONObject(key));
                            if (single != null && single.id > 0) list.add(single);
                        }
                        if (!list.isEmpty()) {
                            EQUIPPED_BY_USER.put(uid, list);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    public static int getOrbitMode() {
        return getPrefs().getInt(KEY_ORBIT_MODE, ORBIT_ALL);
    }

    public static void setOrbitMode(int mode) {
        int clamped = Math.max(ORBIT_ALL, Math.min(ORBIT_OFF, mode));
        getPrefs().edit().putInt(KEY_ORBIT_MODE, clamped).apply();
        notifyChanged();
    }

    public static boolean isOrbitEnabledInProfile() {
        return getOrbitMode() != ORBIT_OFF;
    }

    public static boolean isOrbitEnabledInChats() {
        return getOrbitMode() == ORBIT_ALL;
    }

    public static boolean isShowOwnAvatarInChats() {
        return getPrefs().getBoolean(KEY_SHOW_OWN_AVATAR_CHAT, true);
    }

    public static void setShowOwnAvatarInChats(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_SHOW_OWN_AVATAR_CHAT, enabled).apply();
        notifyChanged();
    }

    public static boolean isSelfUser(long userId) {
        long selfId = getSelfUserId();
        return userId != 0 && userId == selfId;
    }

    private static synchronized void ensureSelfIdsLoaded() {
        if (selfIdsLoaded || ApplicationLoader.applicationContext == null) return;
        selfIdsLoaded = true;
        SELF_EQUIPPED_IDS.clear();
        int cap = getMaxOrbitSlots(getSelfUserId());
        try {
            String raw = getPrefs().getString(KEY_SELF_EQUIPPED_IDS, "");
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length() && SELF_EQUIPPED_IDS.size() < cap; i++) {
                    long id = arr.optLong(i);
                    if (id > 0) SELF_EQUIPPED_IDS.add(id);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static synchronized void persistSelfEquippedIds(long selfId, List<Long> ids) {
        ensureSelfIdsLoaded();
        SELF_EQUIPPED_IDS.clear();
        int cap = getMaxOrbitSlots(selfId);
        JSONArray arr = new JSONArray();
        if (ids != null) {
            for (int i = 0; i < ids.size() && SELF_EQUIPPED_IDS.size() < cap; i++) {
                long id = ids.get(i);
                if (id <= 0) continue;
                SELF_EQUIPPED_IDS.add(id);
                arr.put(id);
            }
        }
        getPrefs().edit()
                .putString(KEY_SELF_EQUIPPED_IDS, arr.toString())
                .putBoolean(KEY_SELF_EQUIPPED_OVERRIDDEN, true)
                .commit();
    }

    private static boolean hasSelfEquippedOverride() {
        return getPrefs().getBoolean(KEY_SELF_EQUIPPED_OVERRIDDEN, false);
    }

    private static List<NothingGift> applySelfOverrideToList(List<NothingGift> serverGifts) {
        if (serverGifts == null || !hasSelfEquippedOverride()) return serverGifts;
        ensureSelfIdsLoaded();
        List<NothingGift> out = new ArrayList<>(serverGifts.size());
        for (NothingGift item : serverGifts) {
            boolean eq = SELF_EQUIPPED_IDS.contains(item.id);
            out.add(item.copyWithEquipped(eq));
        }
        return out;
    }

    public static List<NothingGift> getGiftsForUser(long userId) {
        if (userId <= 0) {
            return Collections.emptyList();
        }
        ensureLoaded();
        List<NothingGift> server = USER_GIFTS.get(userId);
        if (server != null && !server.isEmpty()) {
            return isSelfUser(userId) ? applySelfOverrideToList(server) : server;
        }
        return Collections.emptyList();
    }

    /** Returns equipped gifts orbiting this user's avatar (up to 2, unlimited for owner ID). */
    public static List<NothingGift> getEquippedGifts(long userId) {
        if (userId <= 0) {
            return Collections.emptyList();
        }
        ensureLoaded();
        int cap = getMaxOrbitSlots(userId);
        if (isSelfUser(userId) && hasSelfEquippedOverride()) {
            ensureSelfIdsLoaded();
            List<NothingGift> server = USER_GIFTS.get(userId);
            List<NothingGift> eq = EQUIPPED_BY_USER.get(userId);
            List<NothingGift> out = new ArrayList<>();
            for (long targetId : SELF_EQUIPPED_IDS) {
                NothingGift match = null;
                if (server != null) {
                    for (NothingGift g : server) {
                        if (g.id == targetId) { match = g.copyWithEquipped(true); break; }
                    }
                }
                if (match == null && eq != null) {
                    for (NothingGift g : eq) {
                        if (g.id == targetId) { match = g.copyWithEquipped(true); break; }
                    }
                }
                if (match != null && out.size() < cap) out.add(match);
            }
            if (!out.isEmpty()) return out;
        }
        List<NothingGift> eq = EQUIPPED_BY_USER.get(userId);
        if (eq != null && !eq.isEmpty()) {
            if (eq.size() <= cap) return new ArrayList<>(eq);
            return new ArrayList<>(eq.subList(0, cap));
        }
        return Collections.emptyList();
    }

    /** Backward-compatible single getter (returns slot 0 or null). */
    public static NothingGift getEquippedGift(long userId) {
        List<NothingGift> list = getEquippedGifts(userId);
        return list.isEmpty() ? null : list.get(0);
    }

    public static void toggleEquipLocal(long userId, NothingGift gift) {
        if (gift == null || gift.id <= 0) return;
        int cap = getMaxOrbitSlots(userId);
        List<NothingGift> equipped = new ArrayList<>(EQUIPPED_BY_USER.getOrDefault(userId, Collections.emptyList()));
        int found = -1;
        for (int i = 0; i < equipped.size(); i++) {
            if (equipped.get(i).id == gift.id) {
                found = i;
                break;
            }
        }
        if (found >= 0) {
            equipped.remove(found);
        } else {
            while (equipped.size() >= cap) {
                equipped.remove(0);
            }
            equipped.add(gift.copyWithEquipped(true));
        }
        if (equipped.isEmpty()) {
            EQUIPPED_BY_USER.remove(userId);
        } else {
            EQUIPPED_BY_USER.put(userId, equipped);
        }
        // Sync equipped flags inside USER_GIFTS list
        List<NothingGift> userList = USER_GIFTS.get(userId);
        if (userList != null) {
            List<NothingGift> updated = new ArrayList<>(userList.size());
            for (NothingGift item : userList) {
                boolean isEq = false;
                for (NothingGift e : equipped) {
                    if (e.id == item.id) {
                        isEq = true;
                        break;
                    }
                }
                updated.add(item.copyWithEquipped(isEq));
            }
            USER_GIFTS.put(userId, updated);
        }
        if (isSelfUser(userId)) {
            List<Long> ids = new ArrayList<>(equipped.size());
            for (NothingGift g : equipped) ids.add(g.id);
            persistSelfEquippedIds(userId, ids);
        }
        saveEquippedCache();
        notifyChanged();
    }

    public static void syncAllEquippedIfNeeded(boolean force) {
        ensureLoaded();
        long now = System.currentTimeMillis();
        if (syncingAll) return;
        if (!force && now - getPrefs().getLong(KEY_LAST_SYNC, 0L) < SYNC_INTERVAL_MS) {
            return;
        }
        syncingAll = true;
        EXEC.execute(() -> {
            try {
                String body = httpGet(NothingDeviceManager.SERVER_URL + "/api/gifts/equipped");
                if (body != null && !body.isEmpty()) {
                    JSONObject root = new JSONObject(body);
                    JSONObject map = root.optJSONObject("equipped");
                    if (map != null) {
                        long selfId = getSelfUserId();
                        List<NothingGift> preservedSelf = (selfId > 0 && hasSelfEquippedOverride())
                                ? EQUIPPED_BY_USER.get(selfId) : null;
                        EQUIPPED_BY_USER.clear();
                        JSONArray names = map.names();
                        if (names != null) {
                            for (int i = 0; i < names.length(); i++) {
                                String k = names.optString(i);
                                long uid;
                                try {
                                    uid = Long.parseLong(k);
                                } catch (NumberFormatException ignored) {
                                    continue;
                                }
                                if (uid == selfId && hasSelfEquippedOverride()) {
                                    continue;
                                }
                                int cap = getMaxOrbitSlots(uid);
                                JSONArray arr = map.optJSONArray(k);
                                List<NothingGift> list = new ArrayList<>();
                                if (arr != null) {
                                    for (int j = 0; j < arr.length() && list.size() < cap; j++) {
                                        NothingGift g = NothingGift.fromJson(arr.optJSONObject(j));
                                        if (g != null && g.id > 0) list.add(g);
                                    }
                                } else {
                                    NothingGift single = NothingGift.fromJson(map.optJSONObject(k));
                                    if (single != null && single.id > 0) list.add(single);
                                }
                                if (!list.isEmpty()) {
                                    EQUIPPED_BY_USER.put(uid, list);
                                }
                            }
                        }
                        if (preservedSelf != null && !preservedSelf.isEmpty()) {
                            EQUIPPED_BY_USER.put(selfId, preservedSelf);
                        }
                        saveEquippedCache();
                        getPrefs().edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply();
                        notifyChanged();
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                syncingAll = false;
            }
        });
    }

    public static void fetchUserGifts(long userId, boolean force) {
        if (userId <= 0) return;
        ensureLoaded();
        long now = System.currentTimeMillis();
        Long last = USER_FETCH_AT.get(userId);
        if (!force && last != null && now - last < 45_000L) {
            return;
        }
        USER_FETCH_AT.put(userId, now);
        EXEC.execute(() -> {
            try {
                String body = httpGet(NothingDeviceManager.SERVER_URL + "/api/gifts/" + userId);
                if (body == null || body.isEmpty()) return;
                JSONObject root = new JSONObject(body);
                JSONArray arr = root.optJSONArray("gifts");
                if (arr == null) return;
                int cap = getMaxOrbitSlots(userId);
                List<NothingGift> parsed = new ArrayList<>();
                List<NothingGift> equipped = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    NothingGift g = NothingGift.fromJson(arr.optJSONObject(i));
                    if (g != null && g.id > 0) {
                        parsed.add(g);
                        if (g.equipped && equipped.size() < cap) {
                            equipped.add(g);
                        }
                    }
                }
                if (isSelfUser(userId) && hasSelfEquippedOverride()) {
                    parsed = applySelfOverrideToList(parsed);
                    equipped = new ArrayList<>();
                    ensureSelfIdsLoaded();
                    for (long tid : SELF_EQUIPPED_IDS) {
                        for (NothingGift g : parsed) {
                            if (g.id == tid && equipped.size() < cap) {
                                equipped.add(g);
                                break;
                            }
                        }
                    }
                }
                USER_GIFTS.put(userId, parsed);
                if (!equipped.isEmpty()) {
                    EQUIPPED_BY_USER.put(userId, equipped);
                } else {
                    EQUIPPED_BY_USER.remove(userId);
                }
                saveEquippedCache();
                notifyChanged();
            } catch (Throwable ignored) {}
        });
    }

    private static void saveEquippedCache() {
        try {
            JSONObject obj = new JSONObject();
            for (ConcurrentHashMap.Entry<Long, List<NothingGift>> e : EQUIPPED_BY_USER.entrySet()) {
                JSONArray arr = new JSONArray();
                for (NothingGift g : e.getValue()) {
                    if (g.id > 0) arr.put(g.toJson());
                }
                if (arr.length() > 0) {
                    obj.put(String.valueOf(e.getKey()), arr);
                }
            }
            getPrefs().edit().putString(KEY_EQUIPPED_CACHE, obj.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code != 200) return null;
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                }
                return new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                try {
                    NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.updateInterfaces, 0);
                } catch (Throwable ignored) {}
            }
        });
    }
}
