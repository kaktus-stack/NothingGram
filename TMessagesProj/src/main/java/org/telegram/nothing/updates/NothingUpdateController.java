package org.telegram.nothing.updates;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NothingGram OTA Update Controller.
 * - Checks GitHub Releases API (primary) and backend /api/version (fallback/mirror).
 * - Surfaces the native bottom update banner (UpdateLayout) without forcing modal popups.
 * - Downloads APK directly inside the app with live progress and launches Android package installer.
 */
public class NothingUpdateController {

    private static final String PREFS_NAME = "nothing_updates";
    private static final String KEY_IGNORED_CODE = "ignored_version_code";

    private static final long CHECK_INTERVAL_MS = 5 * 60 * 1000L; // 5 minutes
    private static final String GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/kaktus-stack/NothingGram/releases/latest";
    private static final String UPDATE_API_URL = "https://pkunzoyi.free.tryportwarp.cc/api/version";
    private static final String UPDATE_API_FALLBACK = "http://127.0.0.1:3000/api/version";

    private static final Pattern CODE_IN_PARENS = Pattern.compile("\\((\\d{3,6})\\)");
    private static final Pattern CODE_IN_BODY = Pattern.compile("version[_\\s]?code[:=\\s]+(\\d{3,6})", Pattern.CASE_INSENSITIVE);

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final ExecutorService updateExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nothing-update-check");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService downloadExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nothing-update-dl");
        t.setDaemon(true);
        return t;
    });

    private static boolean periodicStarted = false;

    private static volatile int remoteVersionCode = 0;
    private static volatile String remoteVersionName = "";
    private static volatile String remoteDownloadUrl = "";
    private static volatile String remoteChangelog = "";
    private static volatile long remoteFileSize = 0L;

    private static volatile boolean downloading = false;
    private static volatile boolean cancelRequested = false;
    private static volatile float downloadProgress = 0f;

    public static class ReleaseInfo {
        public final int versionCode;
        public final String versionName;
        public final String downloadUrl;
        public final String changelog;
        public final long fileSize;

        public ReleaseInfo(int versionCode, String versionName, String downloadUrl, String changelog, long fileSize) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.downloadUrl = downloadUrl;
            this.changelog = changelog;
            this.fileSize = fileSize;
        }
    }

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
        handler.postDelayed(checkRunnable, 8_000L);
    }

    public static boolean hasPendingUpdate() {
        return remoteVersionCode > BuildConfig.VERSION_CODE && !TextUtils.isEmpty(remoteDownloadUrl);
    }

    public static String getRemoteVersionName() {
        return remoteVersionName;
    }

    public static int getRemoteVersionCode() {
        return remoteVersionCode;
    }

    public static long getRemoteFileSize() {
        return remoteFileSize;
    }

    public static boolean isDownloading() {
        return downloading;
    }

    public static float getDownloadProgress() {
        return downloadProgress;
    }

    public static File getUpdateApkFile() {
        File cacheRoot = ApplicationLoader.applicationContext != null
                ? ApplicationLoader.applicationContext.getCacheDir()
                : ApplicationLoader.getFilesDirFixed();
        File dir = new File(cacheRoot, "updates");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String safeName = !TextUtils.isEmpty(remoteVersionName)
                ? remoteVersionName.replaceAll("[^0-9A-Za-z._-]", "_")
                : "latest";
        return new File(dir, "NothingGram-v" + safeName + "-" + remoteVersionCode + ".apk");
    }

    public static boolean isUpdateDownloaded() {
        if (!hasPendingUpdate() || downloading) {
            return false;
        }
        File file = getUpdateApkFile();
        if (!file.exists() || file.length() < 5_000_000L) {
            return false;
        }
        return remoteFileSize <= 0L || file.length() == remoteFileSize;
    }

    public static void onBannerClick(Activity activity) {
        if (!hasPendingUpdate()) {
            return;
        }
        if (isUpdateDownloaded()) {
            installDownloadedUpdate(activity);
        } else if (downloading) {
            cancelDownload();
        } else {
            startDownload(activity);
        }
    }

    public static void installDownloadedUpdate(Activity activity) {
        Activity act = resolveActivity(activity);
        if (act == null) {
            return;
        }
        File apk = getUpdateApkFile();
        if (!apk.exists()) {
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
            return;
        }
        try {
            AndroidUtilities.openForView(apk, apk.getName(), "application/vnd.android.package-archive", act, null, false);
        } catch (Throwable t) {
            FileLog.e("NothingUpdateController install error", t);
            showBulletin(NothingLocale.tr("Failed to launch installer", "Не удалось открыть установщик"));
        }
    }

    public static void cancelDownload() {
        if (!downloading) {
            return;
        }
        cancelRequested = true;
    }

    public static void startDownload(Activity activity) {
        if (!hasPendingUpdate() || downloading) {
            return;
        }
        final String urlToFetch = remoteDownloadUrl;
        final File targetFile = getUpdateApkFile();
        final File partFile = new File(targetFile.getParentFile(), targetFile.getName() + ".part");
        downloading = true;
        cancelRequested = false;
        downloadProgress = 0f;
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable));

        downloadExecutor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                cleanOldApks(targetFile.getParentFile(), targetFile.getName(), partFile.getName());
                if (partFile.exists()) {
                    partFile.delete();
                }

                conn = openFollowingRedirects(urlToFetch, 6);
                if (conn == null || conn.getResponseCode() != 200) {
                    throw new IllegalStateException("HTTP " + (conn != null ? conn.getResponseCode() : -1));
                }

                long totalSize = conn.getContentLengthLong();
                if (totalSize <= 0L) {
                    totalSize = remoteFileSize;
                } else if (remoteFileSize <= 0L) {
                    remoteFileSize = totalSize;
                }

                try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
                     FileOutputStream out = new FileOutputStream(partFile)) {
                    byte[] buf = new byte[32768];
                    long downloaded = 0L;
                    long lastUiUpdate = 0L;
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        if (cancelRequested) {
                            throw new InterruptedException("Cancelled");
                        }
                        out.write(buf, 0, read);
                        downloaded += read;
                        if (totalSize > 0L) {
                            downloadProgress = Math.min(1f, Math.max(0f, downloaded / (float) totalSize));
                        }
                        long now = SystemClock.uptimeMillis();
                        if (now - lastUiUpdate >= 120L) {
                            lastUiUpdate = now;
                            AndroidUtilities.runOnUIThread(() ->
                                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateLoading));
                        }
                    }
                    out.flush();
                }

                if (cancelRequested) {
                    throw new InterruptedException("Cancelled");
                }
                if (targetFile.exists()) {
                    targetFile.delete();
                }
                if (!partFile.renameTo(targetFile)) {
                    throw new IllegalStateException("Rename failed");
                }
                if (remoteFileSize <= 0L) {
                    remoteFileSize = targetFile.length();
                }
                downloadProgress = 1f;
                downloading = false;
                AndroidUtilities.runOnUIThread(() -> {
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
                    installDownloadedUpdate(activity);
                });
            } catch (InterruptedException ignored) {
                if (partFile.exists()) {
                    partFile.delete();
                }
                downloading = false;
                downloadProgress = 0f;
                AndroidUtilities.runOnUIThread(() ->
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable));
            } catch (Throwable t) {
                FileLog.e("NothingUpdateController download error", t);
                if (partFile.exists()) {
                    partFile.delete();
                }
                downloading = false;
                downloadProgress = 0f;
                AndroidUtilities.runOnUIThread(() -> {
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
                    showBulletin(NothingLocale.tr("Download failed: " + t.getMessage(), "Ошибка скачивания обновления"));
                });
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private static void cleanOldApks(File dir, String keepApk, String keepPart) {
        if (dir == null || !dir.isDirectory()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            String n = f.getName();
            if (!n.equals(keepApk) && !n.equals(keepPart)) {
                f.delete();
            }
        }
    }

    private static HttpURLConnection openFollowingRedirects(String startUrl, int maxHops) throws Exception {
        String current = startUrl;
        for (int i = 0; i < maxHops; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(25_000);
            conn.setRequestProperty("User-Agent", "NothingGram-OTA/" + BuildConfig.VERSION_NAME);
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (TextUtils.isEmpty(loc)) {
                    return null;
                }
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        return null;
    }

    public static void checkVersion(Context context, boolean manual) {
        updateExecutor.execute(() -> {
            try {
                ReleaseInfo info = fetchLatestRelease();
                if (info == null) {
                    if (manual) {
                        AndroidUtilities.runOnUIThread(() ->
                                showBulletin(NothingLocale.tr("Failed to check for updates", "Не удалось проверить обновления")));
                    }
                    return;
                }

                if (info.versionCode > BuildConfig.VERSION_CODE && !TextUtils.isEmpty(info.downloadUrl)) {
                    remoteVersionCode = info.versionCode;
                    remoteVersionName = info.versionName;
                    remoteDownloadUrl = info.downloadUrl;
                    remoteChangelog = info.changelog != null ? info.changelog : "";
                    remoteFileSize = info.fileSize;

                    SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    int ignoredCode = prefs.getInt(KEY_IGNORED_CODE, 0);

                    AndroidUtilities.runOnUIThread(() -> {
                        if (manual || ignoredCode < info.versionCode) {
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
                        }
                        if (manual) {
                            showManualUpdateDialog(resolveActivity(context));
                        }
                    });
                } else {
                    if (remoteVersionCode <= BuildConfig.VERSION_CODE) {
                        remoteVersionCode = 0;
                        AndroidUtilities.runOnUIThread(() ->
                                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable));
                    }
                    if (manual) {
                        final String verLabel = !TextUtils.isEmpty(info.versionName) ? info.versionName : BuildConfig.VERSION_NAME;
                        AndroidUtilities.runOnUIThread(() ->
                                showBulletin(NothingLocale.tr("You have the latest version (" + verLabel + ")", "У вас установлена последняя версия (" + verLabel + ")")));
                    }
                }
            } catch (Throwable t) {
                FileLog.e("NothingUpdateController error", t);
                if (manual) {
                    AndroidUtilities.runOnUIThread(() ->
                            showBulletin(NothingLocale.tr("Update check error", "Ошибка проверки обновлений")));
                }
            }
        });
    }

    private static ReleaseInfo fetchLatestRelease() {
        ReleaseInfo githubInfo = fetchFromGitHub();
        ReleaseInfo backendInfo = fetchFromBackend();

        if (githubInfo != null && backendInfo != null) {
            return backendInfo.versionCode > githubInfo.versionCode ? backendInfo : githubInfo;
        }
        return githubInfo != null ? githubInfo : backendInfo;
    }

    private static ReleaseInfo fetchFromGitHub() {
        JSONObject obj = doHttpFetch(GITHUB_LATEST_RELEASE_URL);
        if (obj == null) {
            return null;
        }
        String tag = obj.optString("tag_name", "").trim();
        String vName = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        String title = obj.optString("name", "");
        String body = obj.optString("body", "").trim();

        int vCode = parseVersionCode(title, body);
        if (vCode <= 0 || TextUtils.isEmpty(vName)) {
            return null;
        }

        String apkUrl = "";
        long apkSize = 0L;
        JSONArray assets = obj.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String name = asset.optString("name", "").toLowerCase(Locale.ROOT);
                if (name.endsWith(".apk")) {
                    apkUrl = asset.optString("browser_download_url", "");
                    apkSize = asset.optLong("size", 0L);
                    if (name.contains("arm64")) {
                        break;
                    }
                }
            }
        }
        if (TextUtils.isEmpty(apkUrl)) {
            return null;
        }
        return new ReleaseInfo(vCode, vName, apkUrl, body, apkSize);
    }

    private static ReleaseInfo fetchFromBackend() {
        JSONObject json = doHttpFetch(UPDATE_API_URL);
        if (json == null) {
            json = doHttpFetch(UPDATE_API_FALLBACK);
        }
        if (json == null || !json.optBoolean("ok", false)) {
            return null;
        }
        int code = json.optInt("version_code", 0);
        String name = json.optString("version_name", "");
        String url = json.optString("download_url", "");
        String changelog = json.optString("changelog", "");
        long fileSize = json.optLong("file_size", 0L);
        if (code <= 0 || TextUtils.isEmpty(url)) {
            return null;
        }
        return new ReleaseInfo(code, name, url, changelog, fileSize);
    }

    private static int parseVersionCode(String title, String body) {
        if (!TextUtils.isEmpty(title)) {
            Matcher m = CODE_IN_PARENS.matcher(title);
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group(1));
                } catch (NumberFormatException ignored) {}
            }
        }
        if (!TextUtils.isEmpty(body)) {
            Matcher m = CODE_IN_BODY.matcher(body);
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group(1));
                } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    private static JSONObject doHttpFetch(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(4500);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "NothingGram-OTA/" + BuildConfig.VERSION_NAME);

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

    private static void showManualUpdateDialog(Activity act) {
        if (act == null || act.isFinishing()) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(act);
        builder.setTitle(NothingLocale.tr("[ NOTHING ] UPDATE", "[ NOTHING ] ОБНОВЛЕНИЕ"));
        StringBuilder msg = new StringBuilder();
        msg.append(NothingLocale.tr("Available: NothingGram v", "Доступна версия: NothingGram v")).append(remoteVersionName);
        if (remoteFileSize > 0) {
            msg.append(" (").append(AndroidUtilities.formatFileSize(remoteFileSize)).append(")");
        }
        msg.append("\n\n");
        if (!TextUtils.isEmpty(remoteChangelog)) {
            msg.append(remoteChangelog).append("\n\n");
        }
        if (isUpdateDownloaded()) {
            msg.append(NothingLocale.tr("Update package is already downloaded.", "Обновление уже скачано и готово к установке."));
        } else {
            msg.append(NothingLocale.tr("Download directly from GitHub?", "Скачать напрямую с GitHub?"));
        }
        builder.setMessage(msg.toString());

        String posText = isUpdateDownloaded()
                ? NothingLocale.tr("INSTALL", "УСТАНОВИТЬ")
                : (downloading ? NothingLocale.tr("DOWNLOADING...", "СКАЧИВАЕТСЯ...") : NothingLocale.tr("DOWNLOAD", "СКАЧАТЬ"));
        builder.setPositiveButton(posText, (dialog, which) -> onBannerClick(act));
        builder.setNegativeButton(NothingLocale.tr("LATER", "ПОЗЖЕ"), null);
        builder.show();
    }

    private static Activity resolveActivity(Activity provided) {
        if (provided != null && !provided.isFinishing()) {
            return provided;
        }
        if (LaunchActivity.instance != null && !LaunchActivity.instance.isFinishing()) {
            return LaunchActivity.instance;
        }
        return null;
    }

    private static Activity resolveActivity(Context context) {
        if (context instanceof Activity && !((Activity) context).isFinishing()) {
            return (Activity) context;
        }
        return resolveActivity((Activity) null);
    }

    private static void showBulletin(String message) {
        if (LaunchActivity.instance != null && LaunchActivity.instance.getActionBarLayout() != null) {
            BulletinFactory.global().createSimpleBulletin(R.drawable.msg_settings_old, message).show();
        }
    }
}
