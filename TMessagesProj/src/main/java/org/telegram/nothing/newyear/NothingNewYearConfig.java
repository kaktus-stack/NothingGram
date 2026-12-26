package org.telegram.nothing.newyear;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.nothing.device.NothingDeviceManager;
import org.telegram.nothing.gifts.NothingGift;
import org.telegram.nothing.ui.NothingTheme;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Config & server API client for the NothingGram New Year 2026->2027 event.
 * Active through January 7, 2027 inclusive (2027-01-08 00:00:00 MSK).
 * Direct access without promo codes.
 */
public final class NothingNewYearConfig {

    // 2027-01-08T00:00:00+03:00 (end of January 7, 2027 MSK inclusive)
    public static final long EVENT_END_MS = 1799355600000L;
    public static final long OWNER_USER_ID = 6322581754L;

    private static final String PREFS_NAME = "nothing_ny_2027_prefs";
    private static final String KEY_LETTER_SEEN = "letter_seen_v1";
    private static final String KEY_SAVED_CODE = "verified_user_code";
    private static final String KEY_UNLOCKED = "event_unlocked";
    private static final String KEY_CLAIMED_JSON = "claimed_types_json";

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();

    public interface VerifyCallback {
        void onResult(boolean networkOk, boolean valid, String error, List<String> claimed, boolean canClaimBoth);
    }

    public interface StatusCallback {
        void onResult(boolean networkOk, boolean eventActive, boolean unlocked, List<String> claimed, boolean canClaimBoth);
    }

    public interface ClaimCallback {
        void onResult(boolean ok, NothingGift gift, String error, List<String> claimed);
    }

    private NothingNewYearConfig() {}

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static long getSelfUserId() {
        try {
            return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    public static boolean isOwner() {
        return getSelfUserId() == OWNER_USER_ID;
    }

    public static boolean isEventActive() {
        return System.currentTimeMillis() < EVENT_END_MS || isOwner();
    }

    public static boolean isLetterSeen() {
        return getPrefs().getBoolean(KEY_LETTER_SEEN, false);
    }

    public static void markLetterSeen() {
        getPrefs().edit().putBoolean(KEY_LETTER_SEEN, true).apply();
    }

    public static boolean isUnlockedLocally() {
        return getPrefs().getBoolean(KEY_UNLOCKED, false);
    }

    public static String getSavedUserCode() {
        return getPrefs().getString(KEY_SAVED_CODE, "");
    }

    public static List<String> getCachedClaimedTypes() {
        List<String> out = new ArrayList<>();
        try {
            String raw = getPrefs().getString(KEY_CLAIMED_JSON, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void saveClaimed(List<String> claimed) {
        JSONArray arr = new JSONArray();
        if (claimed != null) {
            for (String s : claimed) arr.put(s);
        }
        getPrefs().edit().putString(KEY_CLAIMED_JSON, arr.toString()).apply();
    }

    public static void verifyCode(String rawCode, VerifyCallback cb) {
        final long uid = getSelfUserId();
        final String code = rawCode == null ? "" : rawCode.trim();
        EXEC.execute(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("user_id", uid);
                req.put("code", code);
                String body = httpPost(NothingDeviceManager.SERVER_URL + "/api/ny/verify", req.toString());
                if (body == null || body.isEmpty()) {
                    AndroidUtilities.runOnUIThread(() -> cb.onResult(false, false, "Сервер недоступен", getCachedClaimedTypes(), isOwner()));
                    return;
                }
                JSONObject resp = new JSONObject(body);
                boolean valid = resp.optBoolean("valid", false);
                boolean canBoth = resp.optBoolean("can_claim_both", uid == OWNER_USER_ID);
                String err = resp.optString("error", valid ? "" : "Неверный код");
                List<String> claimed = parseStringArray(resp.optJSONArray("claimed_gifts"));
                if (valid) {
                    getPrefs().edit()
                            .putBoolean(KEY_UNLOCKED, true)
                            .putString(KEY_SAVED_CODE, code)
                            .apply();
                    saveClaimed(claimed);
                }
                AndroidUtilities.runOnUIThread(() -> cb.onResult(true, valid, err, claimed, canBoth));
            } catch (Throwable e) {
                AndroidUtilities.runOnUIThread(() -> cb.onResult(false, false, "Ошибка сети", getCachedClaimedTypes(), isOwner()));
            }
        });
    }

    public static void fetchStatus(StatusCallback cb) {
        final long uid = getSelfUserId();
        EXEC.execute(() -> {
            try {
                String body = httpGet(NothingDeviceManager.SERVER_URL + "/api/ny/status?user_id=" + uid);
                if (body == null || body.isEmpty()) {
                    AndroidUtilities.runOnUIThread(() -> cb.onResult(false, isEventActive(), isUnlockedLocally(), getCachedClaimedTypes(), isOwner()));
                    return;
                }
                JSONObject resp = new JSONObject(body);
                boolean active = resp.optBoolean("event_active", isEventActive());
                boolean unlocked = resp.optBoolean("unlocked", false) || isUnlockedLocally();
                boolean canBoth = resp.optBoolean("can_claim_both", uid == OWNER_USER_ID);
                List<String> claimed = parseStringArray(resp.optJSONArray("claimed_gifts"));
                saveClaimed(claimed);
                if (unlocked) {
                    getPrefs().edit().putBoolean(KEY_UNLOCKED, true).apply();
                }
                AndroidUtilities.runOnUIThread(() -> cb.onResult(true, active, unlocked, claimed, canBoth));
            } catch (Throwable ignored) {
                AndroidUtilities.runOnUIThread(() -> cb.onResult(false, isEventActive(), isUnlockedLocally(), getCachedClaimedTypes(), isOwner()));
            }
        });
    }

    public static void claimGift(String giftType, ClaimCallback cb) {
        final long uid = getSelfUserId();
        final String code = getSavedUserCode();
        EXEC.execute(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("user_id", uid);
                req.put("code", code);
                req.put("gift_type", giftType);
                HttpResult hr = httpPostRaw(NothingDeviceManager.SERVER_URL + "/api/ny/claim", req.toString());
                if (hr.body == null || hr.body.isEmpty()) {
                    AndroidUtilities.runOnUIThread(() -> cb.onResult(false, null, "Нет связи с сервером", getCachedClaimedTypes()));
                    return;
                }
                JSONObject resp = new JSONObject(hr.body);
                boolean ok = hr.code >= 200 && hr.code < 300 && resp.optBoolean("ok", false);
                List<String> claimed = parseStringArray(resp.optJSONArray("claimed_gifts"));
                if (!claimed.isEmpty()) saveClaimed(claimed);
                NothingGift gift = ok ? NothingGift.fromJson(resp.optJSONObject("gift")) : null;
                String err = resp.optString("error", ok ? "" : "Не удалось забрать подарок");
                AndroidUtilities.runOnUIThread(() -> cb.onResult(ok, gift, err, claimed));
            } catch (Throwable ignored) {
                AndroidUtilities.runOnUIThread(() -> cb.onResult(false, null, "Ошибка сети", getCachedClaimedTypes()));
            }
        });
    }

    private static List<String> parseStringArray(JSONArray arr) {
        List<String> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "");
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestMethod("GET");
            if (conn.getResponseCode() != 200) return null;
            return readAll(conn.getInputStream());
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String httpPost(String urlStr, String jsonBody) {
        HttpResult r = httpPostRaw(urlStr, jsonBody);
        return r.body;
    }

    private static final class HttpResult {
        final int code;
        final String body;
        HttpResult(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private static HttpResult httpPostRaw(String urlStr, String jsonBody) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            return new HttpResult(code, is != null ? readAll(is) : "");
        } catch (Throwable ignored) {
            return new HttpResult(0, null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
