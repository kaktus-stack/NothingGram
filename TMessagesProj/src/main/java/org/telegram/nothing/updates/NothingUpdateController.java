package org.telegram.nothing.updates;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.nothing.NothingLocale;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * NothingGram Background Update Checker.
 * - Queries the backend database every 5 minutes.
 * - Prompts with an update dialog if a newer versionCode is available.
 * - Does not show more than once every 6 hours ("Позже").
 * - Includes a "Больше не показывать" option to ignore the update.
 */
public class NothingUpdateController {

    private static final String PREFS_NAME = "nothing_updates";
    private static final String KEY_LAST_PROMPT = "last_prompt_time";
    private static final String KEY_IGNORED_CODE = "ignored_version_code";

    private static final long CHECK_INTERVAL_MS = 5 * 60 * 1000L; // 5 minutes
    private static final long MIN_PROMPT_INTERVAL_MS = 6 * 3600 * 1000L; // 6 hours

    private static final String UPDATE_API_URL = "https://pkunzoyi.free.tryportwarp.cc/api/version";
    private static final String UPDATE_API_FALLBACK = "http://127.0.0.1:3000/api/version";

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final ExecutorService updateExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nothing-update-check");
        t.setDaemon(true);
        return t;
    });
    private static boolean periodicStarted = false;

    private static final Runnable checkRunnable = new Runnable() {
        @Override
        public void run() {
            checkVersion(null, false);
            handler.postDelayed(this, CHECK_INTERVAL_MS);
        }
    };

    public static void startPeriodicCheck() {
        if (periodicStarted) {
            return;
        }
        periodicStarted = true;
        // First check after 10 seconds of app start, then every 5 minutes
        handler.postDelayed(checkRunnable, 10_000L);
    }

    public static void checkVersion(Context context, boolean manual) {
        updateExecutor.execute(() -> {
            try {
                JSONObject json = fetchUpdateJson();
                if (json == null || !json.optBoolean("ok", false)) {
                    if (manual) {
                        AndroidUtilities.runOnUIThread(() -> showBulletin(context, NothingLocale.tr("Failed to check for updates", "Не удалось проверить обновления")));
                    }
                    return;
                }

                int remoteCode = json.optInt("version_code", 0);
                String remoteName = json.optString("version_name", "");
                String downloadUrl = json.optString("download_url", "");
                String changelog = json.optString("changelog", "");

                int currentCode = BuildConfig.VERSION_CODE;
                if (remoteCode > currentCode) {
                    SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    int ignoredCode = prefs.getInt(KEY_IGNORED_CODE, 0);
                    long lastPrompt = prefs.getLong(KEY_LAST_PROMPT, 0);
                    long now = System.currentTimeMillis();

                    if (!manual) {
                        if (ignoredCode >= remoteCode) {
                            return; // User opted out of this version
                        }
                        if (now - lastPrompt < MIN_PROMPT_INTERVAL_MS) {
                            return; // Not more than once every 6 hours
                        }
                    }

                    AndroidUtilities.runOnUIThread(() -> showUpdateDialog(context, remoteName, remoteCode, downloadUrl, changelog));
                } else if (manual) {
                    AndroidUtilities.runOnUIThread(() -> showBulletin(context, NothingLocale.tr("You have the latest version (" + remoteName + ")", "У вас установлена последняя версия (" + remoteName + ")")));
                }
            } catch (Throwable t) {
                FileLog.e("NothingUpdateController error", t);
                if (manual) {
                    AndroidUtilities.runOnUIThread(() -> showBulletin(context, NothingLocale.tr("Update check error", "Ошибка проверки обновлений")));
                }
            }
        });
    }

    private static JSONObject fetchUpdateJson() {
        JSONObject obj = doHttpFetch(UPDATE_API_URL);
        if (obj == null) {
            obj = doHttpFetch(UPDATE_API_FALLBACK);
        }
        return obj;
    }

    private static JSONObject doHttpFetch(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestProperty("Accept", "application/json");

            int code = conn.getResponseCode();
            if (code == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();
                return new JSONObject(sb.toString());
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }

    private static void showUpdateDialog(Context context, String versionName, int versionCode, String downloadUrl, String changelog) {
        Activity act = null;
        if (context instanceof Activity) {
            act = (Activity) context;
        } else if (LaunchActivity.instance != null && !LaunchActivity.instance.isFinishing()) {
            act = LaunchActivity.instance;
        }
        if (act == null || act.isFinishing()) {
            return;
        }

        SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        AlertDialog.Builder builder = new AlertDialog.Builder(act);
        builder.setTitle(NothingLocale.tr("[ NOTHING ] UPDATE", "[ NOTHING ] ОБНОВЛЕНИЕ"));
        StringBuilder msg = new StringBuilder();
        msg.append(NothingLocale.tr("A new version of NothingGram v", "Доступна новая версия NothingGram v")).append(versionName).append("!\n\n");
        if (changelog != null && !changelog.isEmpty()) {
            msg.append(NothingLocale.tr("What's new:\n", "Что нового:\n")).append(changelog).append("\n\n");
        }
        msg.append(NothingLocale.tr("Do you want to update now?", "Хотите обновить приложение сейчас?"));
        builder.setMessage(msg.toString());

        final Activity currentActivity = act;
        builder.setPositiveButton(NothingLocale.tr("UPDATE", "ОБНОВИТЬ"), (dialog, which) -> {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                currentActivity.startActivity(intent);
            } catch (Exception e) {
                FileLog.e(e);
            }
        });

        builder.setNegativeButton(NothingLocale.tr("LATER", "ПОЗЖЕ"), (dialog, which) -> {
            prefs.edit().putLong(KEY_LAST_PROMPT, System.currentTimeMillis()).apply();
        });

        builder.setNeutralButton(NothingLocale.tr("DON'T SHOW AGAIN", "БОЛЬШЕ НЕ ПОКАЗЫВАТЬ"), (dialog, which) -> {
            prefs.edit().putInt(KEY_IGNORED_CODE, versionCode).apply();
        });

        builder.show();
    }

    private static void showBulletin(Context context, String message) {
        if (LaunchActivity.instance != null && LaunchActivity.instance.getActionBarLayout() != null) {
            BulletinFactory.global().createSimpleBulletin(R.drawable.msg_settings_old, message).show();
        }
    }
}
