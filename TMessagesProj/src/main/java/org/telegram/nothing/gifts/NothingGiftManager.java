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
 * supports up to 2 simultaneous gifts orbiting each user's avatar,
 * persists custom local studio slots for instant testing, and controls
 * own-avatar visibility next to outgoing messages in chats.
 */
public final class NothingGiftManager {

    public static final int ORBIT_ALL = 0;          // Profile + Chats + Dialogs
    public static final int ORBIT_PROFILE_ONLY = 1; // Profile only
    public static final int ORBIT_OFF = 2;          // Disabled
    public static final int MAX_ORBIT_SLOTS = 2;

    private static final String PREFS_NAME = "nothing_gifts_prefs";
    private static final String KEY_ORBIT_MODE = "orbit_mode";
    private static final String KEY_SHOW_OWN_AVATAR_CHAT = "show_own_avatar_chat";
    private static final String KEY_SHOW_DEMO_SELF = "show_demo_self";
    private static final String KEY_CUSTOM_SLOTS_JSON = "custom_orbit_slots_json";
    private static final String KEY_SLOT_0_JSON = "orbit_slot_0_json";
    private static final String KEY_SLOT_1_JSON = "orbit_slot_1_json";
    private static final String KEY_EQUIPPED_CACHE = "equipped_cache_json_v2";
    private static final String KEY_LAST_SYNC = "last_sync_ms";
    private static final long SYNC_INTERVAL_MS = 120_000L;

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final ConcurrentHashMap<Long, List<NothingGift>> USER_GIFTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, List<NothingGift>> EQUIPPED_BY_USER = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Long> USER_FETCH_AT = new ConcurrentHashMap<>();

    private static volatile boolean cacheLoaded = false;
    private static volatile boolean slotsLoaded = false;
    private static volatile boolean syncingAll = false;
    private static final NothingGift[] FIXED_SLOTS = new NothingGift[MAX_ORBIT_SLOTS];

    private NothingGiftManager() {}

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
                        JSONArray arr = map.optJSONArray(key);
                        List<NothingGift> list = new ArrayList<>();
                        if (arr != null) {
                            for (int j = 0; j < arr.length() && list.size() < MAX_ORBIT_SLOTS; j++) {
                                NothingGift g = NothingGift.fromJson(arr.optJSONObject(j));
                                if (g != null) list.add(g);
                            }
                        } else {
                            NothingGift single = NothingGift.fromJson(map.optJSONObject(key));
                            if (single != null) list.add(single);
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

    public static boolean isShowDemoOnSelf() {
        return getPrefs().getBoolean(KEY_SHOW_DEMO_SELF, false);
    }

    public static void setShowDemoOnSelf(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_SHOW_DEMO_SELF, enabled).apply();
        if (enabled && getCustomSlots().isEmpty()) {
            // Seed with YES! in slot 0 and Death Girl in slot 1 so both starter gifts shine immediately
            List<NothingGift> defaults = createDemoGifts();
            saveCustomSlots(defaults);
        }
        notifyChanged();
    }

    /** Starter demo collectibles. */
    public static List<NothingGift> createDemoGifts() {
        List<NothingGift> list = new ArrayList<>();
        list.add(new NothingGift(
                -101L,
                NothingGift.TYPE_YES_MEME,
                "YES!",
                "Тот самый мемный стикер — теперь на орбите вокруг аватарки.",
                1,
                NothingGift.GLOW_GOLD,
                NothingGift.BG_CRIMSON,
                NothingGift.PATTERN_LIGHTNING,
                "NothingGram",
                System.currentTimeMillis() / 1000L,
                true
        ));
        list.add(new NothingGift(
                -100L,
                NothingGift.TYPE_DEATH_GIRL,
                "Девочка смерть",
                "Коллекционный подарок первого выпуска по мотивам «Палитры Смерти».",
                0,
                NothingGift.GLOW_NOTHING_RED,
                NothingGift.BG_TRANSPARENT,
                NothingGift.PATTERN_ECHO,
                "NothingGram",
                System.currentTimeMillis() / 1000L,
                true
        ));
        return list;
    }

    /** Returns up to 2 locally configured custom/studio orbit gifts (fixed Slot 0 & Slot 1). */
    public static synchronized List<NothingGift> getCustomSlots() {
        ensureSlotsLoaded();
        List<NothingGift> out = new ArrayList<>(MAX_ORBIT_SLOTS);
        for (int i = 0; i < MAX_ORBIT_SLOTS; i++) {
            if (FIXED_SLOTS[i] != null) {
                out.add(FIXED_SLOTS[i]);
            }
        }
        return out;
    }

    /** Returns the gift stored specifically in Slot 0 or Slot 1, or null if empty. */
    public static synchronized NothingGift getCustomSlot(int slotIndex) {
        ensureSlotsLoaded();
        int idx = Math.max(0, Math.min(MAX_ORBIT_SLOTS - 1, slotIndex));
        return FIXED_SLOTS[idx];
    }

    private static synchronized void ensureSlotsLoaded() {
        if (slotsLoaded || ApplicationLoader.applicationContext == null) {
            return;
        }
        slotsLoaded = true;
        SharedPreferences p = getPrefs();
        String s0 = p.getString(KEY_SLOT_0_JSON, "");
        String s1 = p.getString(KEY_SLOT_1_JSON, "");
        boolean hasNewKeys = p.contains(KEY_SLOT_0_JSON) || p.contains(KEY_SLOT_1_JSON);
        if (hasNewKeys) {
            try {
                if (s0 != null && !s0.isEmpty()) {
                    FIXED_SLOTS[0] = NothingGift.fromJson(new JSONObject(s0));
                }
            } catch (Throwable ignored) {}
            try {
                if (s1 != null && !s1.isEmpty()) {
                    FIXED_SLOTS[1] = NothingGift.fromJson(new JSONObject(s1));
                }
            } catch (Throwable ignored) {}
            return;
        }
        // One-time migration from legacy array key
        try {
            String legacy = p.getString(KEY_CUSTOM_SLOTS_JSON, "");
            if (legacy != null && !legacy.isEmpty()) {
                JSONArray arr = new JSONArray(legacy);
                for (int i = 0; i < arr.length() && i < MAX_ORBIT_SLOTS; i++) {
                    NothingGift g = NothingGift.fromJson(arr.optJSONObject(i));
                    if (g == null) continue;
                    int target = g.id == -202L ? 1 : (g.id == -201L ? 0 : i);
                    if (FIXED_SLOTS[target] == null) {
                        FIXED_SLOTS[target] = g;
                    } else if (FIXED_SLOTS[1 - target] == null) {
                        FIXED_SLOTS[1 - target] = g;
                    }
                }
                persistFixedSlots();
            }
        } catch (Throwable ignored) {}
    }

    private static synchronized void persistFixedSlots() {
        SharedPreferences.Editor ed = getPrefs().edit();
        ed.putString(KEY_SLOT_0_JSON, FIXED_SLOTS[0] != null ? FIXED_SLOTS[0].toJson().toString() : "");
        ed.putString(KEY_SLOT_1_JSON, FIXED_SLOTS[1] != null ? FIXED_SLOTS[1].toJson().toString() : "");
        // Keep legacy mirror consistent
        JSONArray arr = new JSONArray();
        for (int i = 0; i < MAX_ORBIT_SLOTS; i++) {
            if (FIXED_SLOTS[i] != null) arr.put(FIXED_SLOTS[i].toJson());
        }
        ed.putString(KEY_CUSTOM_SLOTS_JSON, arr.toString());
        ed.commit();
    }

    private static synchronized void saveCustomSlots(List<NothingGift> slots) {
        ensureSlotsLoaded();
        FIXED_SLOTS[0] = null;
        FIXED_SLOTS[1] = null;
        if (slots != null) {
            for (int i = 0; i < slots.size() && i < MAX_ORBIT_SLOTS; i++) {
                FIXED_SLOTS[i] = slots.get(i);
            }
        }
        persistFixedSlots();
    }

    /** Saves a configured Studio gift directly into fixed orbit Slot 0 (1) or Slot 1 (2) without overwriting the other slot! */
    public static synchronized void applyStudioGiftToSlot(int slotIndex, NothingGift gift) {
        if (gift == null) return;
        ensureSlotsLoaded();
        int idx = Math.max(0, Math.min(MAX_ORBIT_SLOTS - 1, slotIndex));
        long slotId = idx == 0 ? -201L : -202L;
        FIXED_SLOTS[idx] = new NothingGift(
                slotId,
                gift.giftType,
                gift.title,
                gift.description,
                gift.issueNumber,
                gift.glow,
                gift.bg,
                gift.pattern,
                gift.fromName,
                System.currentTimeMillis() / 1000L,
                true
        );
        persistFixedSlots();
        getPrefs().edit().putBoolean(KEY_SHOW_DEMO_SELF, true).commit();
        notifyChanged();
    }

    public static synchronized void clearCustomSlot(int slotIndex) {
        ensureSlotsLoaded();
        int idx = Math.max(0, Math.min(MAX_ORBIT_SLOTS - 1, slotIndex));
        FIXED_SLOTS[idx] = null;
        persistFixedSlots();
        notifyChanged();
    }

    public static synchronized void clearAllCustomSlots() {
        ensureSlotsLoaded();
        FIXED_SLOTS[0] = null;
        FIXED_SLOTS[1] = null;
        persistFixedSlots();
        notifyChanged();
    }

    public static boolean isSelfUser(long userId) {
        try {
            return userId != 0 && userId == UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static List<NothingGift> getGiftsForUser(long userId) {
        if (userId <= 0) {
            return Collections.emptyList();
        }
        ensureLoaded();
        List<NothingGift> server = USER_GIFTS.get(userId);
        if (isSelfUser(userId) && isShowDemoOnSelf()) {
            List<NothingGift> custom = getCustomSlots();
            if (server != null && !server.isEmpty()) {
                // Keep both local studio slots visible alongside server gifts so re-entering Profile never hides either slot
                List<NothingGift> merged = new ArrayList<>(custom.size() + server.size());
                merged.addAll(custom);
                merged.addAll(server);
                return merged;
            }
            if (custom.isEmpty()) {
                List<NothingGift> defaults = createDemoGifts();
                List<NothingGift> out = new ArrayList<>();
                for (NothingGift d : defaults) out.add(d.copyWithEquipped(false));
                return out;
            }
            return custom;
        }
        if (server != null && !server.isEmpty()) {
            return server;
        }
        return Collections.emptyList();
    }

    /** Returns up to 2 gifts currently equipped on this user's avatar orbit. */
    public static List<NothingGift> getEquippedGifts(long userId) {
        if (userId <= 0) {
            return Collections.emptyList();
        }
        ensureLoaded();
        // Local custom studio override takes immediate priority on self so changes in Studio persist reliably
        if (isSelfUser(userId) && isShowDemoOnSelf()) {
            List<NothingGift> custom = getCustomSlots();
            if (!custom.isEmpty()) {
                // If only 1 custom slot is set and server has a second equipped gift, keep both on orbit
                if (custom.size() < MAX_ORBIT_SLOTS) {
                    List<NothingGift> eq = EQUIPPED_BY_USER.get(userId);
                    if (eq != null && !eq.isEmpty()) {
                        List<NothingGift> combined = new ArrayList<>(custom);
                        for (NothingGift s : eq) {
                            if (combined.size() >= MAX_ORBIT_SLOTS) break;
                            boolean dup = false;
                            for (NothingGift c : combined) {
                                if (c.id == s.id || (c.giftType.equals(s.giftType) && c.glow.equals(s.glow) && c.pattern.equals(s.pattern))) {
                                    dup = true;
                                    break;
                                }
                            }
                            if (!dup) combined.add(s);
                        }
                        return combined;
                    }
                }
                return custom;
            }
        }
        List<NothingGift> eq = EQUIPPED_BY_USER.get(userId);
        if (eq != null && !eq.isEmpty()) {
            return new ArrayList<>(eq);
        }
        return Collections.emptyList();
    }

    /** Backward-compatible single getter (returns slot 0 or null). */
    public static NothingGift getEquippedGift(long userId) {
        List<NothingGift> list = getEquippedGifts(userId);
        return list.isEmpty() ? null : list.get(0);
    }

    public static void toggleEquipLocal(long userId, NothingGift gift) {
        if (gift == null) return;
        if (gift.id < 0) {
            synchronized (NothingGiftManager.class) {
                ensureSlotsLoaded();
                int foundSlot = -1;
                for (int i = 0; i < MAX_ORBIT_SLOTS; i++) {
                    if (FIXED_SLOTS[i] != null && FIXED_SLOTS[i].id == gift.id) {
                        foundSlot = i;
                        break;
                    }
                }
                if (foundSlot >= 0) {
                    FIXED_SLOTS[foundSlot] = null;
                } else {
                    int emptySlot = FIXED_SLOTS[0] == null ? 0 : (FIXED_SLOTS[1] == null ? 1 : 0);
                    FIXED_SLOTS[emptySlot] = gift.copyWithEquipped(true);
                }
                persistFixedSlots();
            }
            notifyChanged();
            return;
        }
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
            if (equipped.size() >= MAX_ORBIT_SLOTS) {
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
                                JSONArray arr = map.optJSONArray(k);
                                List<NothingGift> list = new ArrayList<>();
                                if (arr != null) {
                                    for (int j = 0; j < arr.length() && list.size() < MAX_ORBIT_SLOTS; j++) {
                                        NothingGift g = NothingGift.fromJson(arr.optJSONObject(j));
                                        if (g != null) list.add(g);
                                    }
                                } else {
                                    NothingGift single = NothingGift.fromJson(map.optJSONObject(k));
                                    if (single != null) list.add(single);
                                }
                                if (!list.isEmpty()) {
                                    EQUIPPED_BY_USER.put(uid, list);
                                }
                            }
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
                List<NothingGift> parsed = new ArrayList<>();
                List<NothingGift> equipped = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    NothingGift g = NothingGift.fromJson(arr.optJSONObject(i));
                    if (g != null) {
                        parsed.add(g);
                        if (g.equipped && equipped.size() < MAX_ORBIT_SLOTS) {
                            equipped.add(g);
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
                    arr.put(g.toJson());
                }
                obj.put(String.valueOf(e.getKey()), arr);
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
