package org.telegram.nothing.technical;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Debug;
import android.os.Process;
import android.text.TextUtils;

import androidx.core.content.FileProvider;

import app.exteraless.crash.CrashLog;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class NothingLogManager {

    public static String getLastCrashReport() {
        return CrashLog.peek();
    }

    public static void clearCrashReport() {
        CrashLog.clear();
    }

    public static String getDeviceInfoSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== СИСТЕМА И УСТРОЙСТВО ===\n");
        sb.append("Приложение: NothingGram v").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("Коммит: ").append(BuildConfig.BUILD_COMMIT_ID).append("\n");
        sb.append("Устройство: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                .append(" (").append(Build.DEVICE).append(")\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Архитектура: ").append(Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown").append("\n");

        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) >> 20;
        long maxMb = rt.maxMemory() >> 20;
        long nativeMb = Debug.getNativeHeapAllocatedSize() >> 20;
        sb.append("Память Heap: ").append(usedMb).append(" / ").append(maxMb).append(" МБ (Native: ").append(nativeMb).append(" МБ)\n");
        sb.append("Дата среза: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date())).append("\n");
        return sb.toString();
    }

    public static String getRecentLogcat(int maxLines) {
        StringBuilder sb = new StringBuilder();
        BufferedReader reader = null;
        java.lang.Process process = null;
        try {
            int pid = Process.myPid();
            process = Runtime.getRuntime().exec(new String[]{
                    "logcat", "-d", "-v", "time", "-t", String.valueOf(maxLines), "--pid=" + pid
            });
            reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (Throwable e) {
            sb.append("Ошибка чтения logcat: ").append(e.getMessage()).append("\n");
            FileLog.e(e);
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Throwable ignored) {}
            }
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {}
            }
        }
        return sb.toString();
    }

    public static void copyToClipboard(Context context, String text, String toastMessage) {
        if (context == null || TextUtils.isEmpty(text)) return;
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("NothingGram Logs", text));
            }
            if (LaunchActivity.getLastFragment() != null) {
                BulletinFactory.of(LaunchActivity.getLastFragment())
                        .createCopyBulletin(toastMessage != null ? toastMessage : LocaleController.getString(R.string.TextCopied)).show();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void shareText(Context context, String title, String text) {
        if (context == null || TextUtils.isEmpty(text)) return;
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_SUBJECT, title != null ? title : "NothingGram Log");
            intent.putExtra(Intent.EXTRA_TEXT, text);
            context.startActivity(Intent.createChooser(intent, title != null ? title : "Поделиться логами"));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static File createLogDumpFile(Context context) {
        if (context == null) return null;
        try {
            File cacheDir = context.getExternalCacheDir();
            if (cacheDir == null) cacheDir = context.getCacheDir();
            File logsDir = new File(cacheDir, "logs");
            if (!logsDir.exists()) logsDir.mkdirs();

            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File logFile = new File(logsDir, "nothinggram_logs_" + timeStamp + ".txt");

            try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(logFile), StandardCharsets.UTF_8)) {
                writer.write(getDeviceInfoSummary());
                writer.write("\n========================================\n");

                String crash = getLastCrashReport();
                if (!TextUtils.isEmpty(crash)) {
                    writer.write("=== ПОСЛЕДНИЙ СБОЙ (CRASH LOG) ===\n");
                    writer.write(crash);
                    writer.write("\n========================================\n");
                }

                writer.write("=== ПОСЛЕДНИЕ СОБЫТИЯ (LOGCAT) ===\n");
                writer.write(getRecentLogcat(250));
                writer.flush();
            }
            return logFile;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static void shareLogFile(Context context) {
        if (context == null) return;
        File file = createLogDumpFile(context);
        if (file == null || !file.exists()) return;

        try {
            Uri uri = FileProvider.getUriForFile(context, ApplicationLoader.getApplicationId() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(Intent.createChooser(intent, "Отправить отчет NothingGram"));
        } catch (Throwable e) {
            // Fallback to text share
            shareText(context, "NothingGram Logs", getDeviceInfoSummary() + "\n" + getLastCrashReport());
        }
    }
}
