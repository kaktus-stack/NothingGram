package org.telegram.nothing.technical;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.TextUtils;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.nothing.device.NothingDeviceManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Lightweight privacy-safe crash & bug reporter for NothingGram.
 * - Auto-send is OPT-IN (disabled by default) and strictly strips PII before upload.
 * - Manual "Send bug report" button in NothingLogsActivity works on explicit tap.
 * - Server deduplicates reports by stack hash and bot sends a daily digest to testers.
 */
public final class NothingCrashReporter {

    public interface Callback {
        void onDone(boolean ok, String message);
    }

    private static final String PREFS_NAME = "nothing_debug_prefs";
    private static final String KEY_AUTO_SEND = "auto_send_crash_reports";
    private static final String PENDING_FILE = "ng_pending_crash.json";
    private static final long ERROR_DEDUP_MS = 300_000L; // 5 min per unique key

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nothing-crash-reporter");
        t.setDaemon(true);
        return t;
    });

    private static final Map<String, Long> RECENT_ERRORS = new ConcurrentHashMap<>();

    private static final Pattern PAT_BOT_TOKEN = Pattern.compile("\\b\\d{8,12}:[A-Za-z0-9_-]{30,}\\b");
    private static final Pattern PAT_BEARER = Pattern.compile("(?i)(bearer\\s+)[A-Za-z0-9._\\-+/=]{12,}");
    private static final Pattern PAT_SECRET_KV = Pattern.compile("(?i)(token|api[_-]?key|secret|password)\\s*[:=]\\s*['\"]?[A-Za-z0-9._\\-+/=]{8,}");
    private static final Pattern PAT_PHONE = Pattern.compile("\\+?\\d[\\d\\s\\-()]{8,16}\\d");
    private static final Pattern PAT_EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PAT_USERNAME = Pattern.compile("@[A-Za-z0-9_]{5,32}");
    private static final Pattern PAT_IDS = Pattern.compile("(?i)(chat_id|user_id|peer_id|dialog_id)\\s*[:=]\\s*-?\\d{5,}");

    private NothingCrashReporter() {}

    private static SharedPreferences getPrefs() {
        Context ctx = ApplicationLoader.applicationContext;
        return ctx != null ? ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) : null;
    }

    public static boolean isAutoSendEnabled() {
        SharedPreferences p = getPrefs();
        return p != null && p.getBoolean(KEY_AUTO_SEND, false);
    }

    public static void setAutoSendEnabled(boolean enabled) {
        SharedPreferences p = getPrefs();
        if (p != null) {
            p.edit().putBoolean(KEY_AUTO_SEND, enabled).apply();
        }
        if (enabled) {
            flushPendingCrashIfEnabled();
        }
    }

    public static String sanitizePii(String input) {
        if (input == null || input.isEmpty()) return "";
        String s = input;
        s = PAT_BOT_TOKEN.matcher(s).replaceAll("[REDACTED_TOKEN]");
        s = PAT_BEARER.matcher(s).replaceAll("$1[REDACTED]");
        s = PAT_SECRET_KV.matcher(s).replaceAll("$1=[REDACTED]");
        s = PAT_PHONE.matcher(s).replaceAll("[PHONE]");
        s = PAT_EMAIL.matcher(s).replaceAll("[EMAIL]");
        s = PAT_USERNAME.matcher(s).replaceAll("@[USER]");
        s = PAT_IDS.matcher(s).replaceAll("$1=[ID]");
        if (s.length() > 7500) {
            s = s.substring(0, 7500) + "\n...[truncated]";
        }
        return s;
    }

    public static void recordPendingCrash(Thread thread, Throwable error) {
        if (error == null) return;
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) return;
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            String title = error.getClass().getSimpleName() + ": " + String.valueOf(error.getMessage());
            JSONObject obj = new JSONObject();
            obj.put("source", "crash");
            obj.put("title", sanitizePii(title));
            obj.put("stack_trace", sanitizePii(sw.toString()));
            obj.put("note", "thread=" + (thread != null ? thread.getName() : "unknown"));
            obj.put("app_version", BuildConfig.VERSION_NAME);
            obj.put("version_code", BuildConfig.VERSION_CODE);
            obj.put("device_model", Build.MANUFACTURER + " " + Build.MODEL);
            obj.put("android_ver", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
            File f = new File(ctx.getFilesDir(), PENDING_FILE);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(obj.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {}
    }

    public static void flushPendingCrashIfEnabled() {
        if (!isAutoSendEnabled()) return;
        EXEC.execute(() -> {
            try {
                Context ctx = ApplicationLoader.applicationContext;
                if (ctx == null) return;
                File f = new File(ctx.getFilesDir(), PENDING_FILE);
                if (!f.exists()) return;
                String raw;
                try (FileInputStream fis = new FileInputStream(f)) {
                    byte[] buf = new byte[(int) Math.min(f.length(), 32768)];
                    int read = fis.read(buf);
                    if (read <= 0) return;
                    raw = new String(buf, 0, read, StandardCharsets.UTF_8);
                }
                JSONObject obj = new JSONObject(raw);
                if (postJson(obj.toString()) != null) {
                    f.delete();
                }
            } catch (Throwable ignored) {}
        });
    }

    public static void reportErrorIfEnabled(String source, String title, Throwable t) {
        if (!isAutoSendEnabled()) return;
        String safeTitle = !TextUtils.isEmpty(title) ? title : (t != null ? t.getClass().getSimpleName() : "Error");
        String dedupKey = source + "|" + safeTitle;
        long now = System.currentTimeMillis();
        Long prev = RECENT_ERRORS.get(dedupKey);
        if (prev != null && now - prev < ERROR_DEDUP_MS) return;
        RECENT_ERRORS.put(dedupKey, now);
        String trace = "";
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            trace = sw.toString();
        }
        reportAsync(source, safeTitle, trace, "", null);
    }

    public static void reportAsync(String source, String title, String stackTrace, String note, Callback cb) {
        EXEC.execute(() -> {
            try {
                JSONObject obj = new JSONObject();
                obj.put("source", source != null ? source : "manual");
                obj.put("title", sanitizePii(title != null ? title : "Manual report"));
                obj.put("stack_trace", sanitizePii(stackTrace != null ? stackTrace : ""));
                obj.put("note", sanitizePii(note != null ? note : ""));
                obj.put("app_version", BuildConfig.VERSION_NAME);
                obj.put("version_code", BuildConfig.VERSION_CODE);
                obj.put("device_model", Build.MANUFACTURER + " " + Build.MODEL);
                obj.put("android_ver", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
                String resp = postJson(obj.toString());
                if (resp != null) {
                    JSONObject r = new JSONObject(resp);
                    int cnt = r.optInt("count", 1);
                    String msg = "Отчёт отправлен (×" + cnt + ")";
                    if (cb != null) AndroidUtilities.runOnUIThread(() -> cb.onDone(true, msg));
                } else {
                    if (cb != null) AndroidUtilities.runOnUIThread(() -> cb.onDone(false, "Сервер недоступен (проверь сеть/VPN)"));
                }
            } catch (Throwable t) {
                if (cb != null) AndroidUtilities.runOnUIThread(() -> cb.onDone(false, "Ошибка: " + t.getMessage()));
            }
        });
    }

    private static String postJson(String jsonBody) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(NothingDeviceManager.SERVER_URL + "/api/debug/report");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int code = conn.getResponseCode();
            if (code != 200) return null;
            InputStream is = conn.getInputStream();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
