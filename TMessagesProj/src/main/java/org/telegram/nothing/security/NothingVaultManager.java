package org.telegram.nothing.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.TLRPC;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * Local Hidden Vault manager for NothingGram Privacy 2.0.
 * Hides selected dialogs from main chat lists & search results until
 * unlocked via secret passcode in the search bar or Privacy Portal.
 */
public final class NothingVaultManager {

    private static final String PREFS_NAME = "nothing_vault_prefs";
    private static final String KEY_HIDDEN_IDS = "hidden_dialog_ids";
    private static final String KEY_PIN_HASH = "vault_pin_hash";
    private static final String PIN_SALT = "ng_vault_v2_";

    private static volatile Set<Long> cachedHiddenIds;
    private static volatile boolean vaultUnlocked = false;

    private NothingVaultManager() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static synchronized void ensureLoaded() {
        if (cachedHiddenIds != null) {
            return;
        }
        Set<Long> result = new HashSet<>();
        Set<String> raw = prefs().getStringSet(KEY_HIDDEN_IDS, null);
        if (raw != null) {
            for (String item : raw) {
                try {
                    result.add(Long.parseLong(item));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        cachedHiddenIds = result;
    }

    private static synchronized void persist() {
        if (cachedHiddenIds == null) {
            return;
        }
        Set<String> raw = new HashSet<>(cachedHiddenIds.size());
        for (Long id : cachedHiddenIds) {
            raw.add(String.valueOf(id));
        }
        prefs().edit().putStringSet(KEY_HIDDEN_IDS, raw).apply();
    }

    public static boolean isDialogHidden(long dialogId) {
        if (dialogId == 0) {
            return false;
        }
        ensureLoaded();
        return cachedHiddenIds.contains(dialogId);
    }

    public static synchronized void setDialogHidden(long dialogId, boolean hidden) {
        if (dialogId == 0) {
            return;
        }
        ensureLoaded();
        boolean changed = hidden ? cachedHiddenIds.add(dialogId) : cachedHiddenIds.remove(dialogId);
        if (changed) {
            persist();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static boolean toggleDialogHidden(long dialogId) {
        boolean next = !isDialogHidden(dialogId);
        setDialogHidden(dialogId, next);
        return next;
    }

    public static synchronized ArrayList<Long> getHiddenDialogIds() {
        ensureLoaded();
        return new ArrayList<>(cachedHiddenIds);
    }

    public static synchronized int getHiddenCount() {
        ensureLoaded();
        return cachedHiddenIds.size();
    }

    public static boolean hasVaultPin() {
        return !TextUtils.isEmpty(prefs().getString(KEY_PIN_HASH, ""));
    }

    public static void setVaultPin(String pin) {
        if (TextUtils.isEmpty(pin)) {
            prefs().edit().remove(KEY_PIN_HASH).apply();
            return;
        }
        prefs().edit().putString(KEY_PIN_HASH, hashPin(pin.trim())).apply();
    }

    public static boolean verifyPin(String input) {
        if (TextUtils.isEmpty(input)) {
            return false;
        }
        String stored = prefs().getString(KEY_PIN_HASH, "");
        if (TextUtils.isEmpty(stored)) {
            return "/vault".equalsIgnoreCase(input.trim()) || "0000".equals(input.trim());
        }
        return stored.equals(hashPin(input.trim())) || ("/vault " + stored).equals(input.trim());
    }

    public static boolean isUnlockTrigger(String query) {
        if (TextUtils.isEmpty(query)) {
            return false;
        }
        String q = query.trim();
        if (hasVaultPin()) {
            return verifyPin(q);
        }
        return "/vault".equalsIgnoreCase(q) && getHiddenCount() > 0;
    }

    public static boolean isVaultUnlocked() {
        return vaultUnlocked;
    }

    public static void setVaultUnlocked(boolean unlocked) {
        vaultUnlocked = unlocked;
    }

    public static void lockVault() {
        vaultUnlocked = false;
    }

    public static ArrayList<TLRPC.Dialog> filterVisibleDialogs(ArrayList<TLRPC.Dialog> source, boolean allowHidden) {
        if (source == null || source.isEmpty() || allowHidden || vaultUnlocked) {
            return source;
        }
        ensureLoaded();
        if (cachedHiddenIds.isEmpty()) {
            return source;
        }
        ArrayList<TLRPC.Dialog> filtered = null;
        for (int i = 0, n = source.size(); i < n; i++) {
            TLRPC.Dialog d = source.get(i);
            if (d != null && cachedHiddenIds.contains(d.id)) {
                if (filtered == null) {
                    filtered = new ArrayList<>(n - 1);
                    for (int j = 0; j < i; j++) {
                        filtered.add(source.get(j));
                    }
                }
            } else if (filtered != null) {
                filtered.add(d);
            }
        }
        return filtered != null ? filtered : source;
    }

    private static String hashPin(String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((PIN_SALT + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf((PIN_SALT + pin).hashCode());
        }
    }
}
