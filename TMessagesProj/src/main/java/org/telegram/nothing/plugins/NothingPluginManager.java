package org.telegram.nothing.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.text.TextUtils;
import android.util.Log;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Manager for NothingGram .nplug plugin packages.
 * Manages discovery, extraction, metadata parsing, and lifecycle of plugins.
 */
public class NothingPluginManager {

    private static final String TAG = "NothingPluginManager";
    private static final String PREFS_NAME = "nothing_plugins_prefs";
    private static volatile NothingPluginManager instance;

    private final Map<String, NothingPluginRecord> plugins = new LinkedHashMap<>();
    private boolean initialized = false;

    public static NothingPluginManager getInstance() {
        if (instance == null) {
            synchronized (NothingPluginManager.class) {
                if (instance == null) {
                    instance = new NothingPluginManager();
                }
            }
        }
        return instance;
    }

    private NothingPluginManager() {
    }

    public static Context getSafeContext(Context context) {
        if (context != null) return context;
        return ApplicationLoader.applicationContext;
    }

    public synchronized void init(Context context) {
        context = getSafeContext(context);
        if (context == null) return;
        if (initialized) {
            return;
        }
        initialized = true;
        ensurePluginsDirectories(context);
        ensureBundledPlugins(context);
        ensureDemoPlugin(context);
        reloadPlugins(context);
    }

    public static File getExternalPluginsDir() {
        File dir = new File(Environment.getExternalStorageDirectory(), "NothingGram/plugins");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File getInternalPluginsDir(Context context) {
        context = getSafeContext(context);
        if (context == null) {
            return new File(Environment.getExternalStorageDirectory(), "NothingGram/plugins");
        }
        File dir = new File(context.getFilesDir(), "plugins");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private void ensurePluginsDirectories(Context context) {
        getExternalPluginsDir();
        getInternalPluginsDir(context);
    }

    public synchronized List<NothingPluginRecord> getInstalledPlugins() {
        return new ArrayList<>(plugins.values());
    }

    public synchronized NothingPluginRecord getPlugin(String id) {
        return plugins.get(id);
    }

    public synchronized void reloadPlugins(Context context) {
        context = getSafeContext(context);
        if (context == null) return;
        plugins.clear();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        File externalDir = getExternalPluginsDir();
        extractNplugsInDir(context, externalDir);

        File internalDir = getInternalPluginsDir(context);
        extractNplugsInDir(context, internalDir);

        scanFolders(context, internalDir, prefs);
        scanFolders(context, externalDir, prefs);
    }

    private void extractNplugsInDir(Context context, File baseDir) {
        if (baseDir == null || !baseDir.exists()) return;
        File[] files = baseDir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isFile() && file.getName().toLowerCase().endsWith(".nplug")) {
                try {
                    extractNplugArchive(context, file);
                } catch (Exception e) {
                    Log.e(TAG, "Failed to extract .nplug: " + file.getName(), e);
                }
            }
        }
    }

    private void scanFolders(Context context, File baseDir, SharedPreferences prefs) {
        if (baseDir == null || !baseDir.exists()) return;
        File[] folders = baseDir.listFiles();
        if (folders == null) return;
        for (File folder : folders) {
            if (folder.isDirectory()) {
                if ("text_animation".equals(folder.getName())) {
                    deleteRecursively(folder);
                    continue;
                }
                File metaFile = new File(folder, "metadata.json");
                if (metaFile.exists()) {
                    try {
                        String jsonStr = readFileToString(metaFile);
                        NothingPluginRecord record = NothingPluginRecord.fromJson(jsonStr, folder);
                        if (record != null && !TextUtils.isEmpty(record.id)) {
                            // Restore enabled state
                            boolean isEnabled = prefs.getBoolean("plugin_enabled_" + record.id, true);
                            record.enabled = isEnabled;
                            plugins.put(record.id, record);
                            if (record.enabled) {
                                File pyFile = new File(record.installDir, "plugin.py");
                                if (pyFile.exists()) {
                                    NothingBridge.loadPlugin(record.id, pyFile);
                                }
                            }
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "Cannot access plugin folder " + folder.getName() + ": " + e.getMessage());
                    }
                }
            }
        }
    }

    public synchronized NothingPluginRecord installNplugFromStream(Context context, InputStream is, String fileName) throws Exception {
        context = getSafeContext(context);
        File internalDir = getInternalPluginsDir(context);
        String baseName = fileName.replaceAll("(?i)\\.nplug$", "").replaceAll("[^a-zA-Z0-9_-]", "_");
        if (baseName.isEmpty()) {
            baseName = "plugin_" + System.currentTimeMillis();
        }
        File targetDir = new File(internalDir, baseName);
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }

        unzipStreamToDirectory(is, targetDir);

        File metaFile = new File(targetDir, "metadata.json");
        if (!metaFile.exists()) {
            // Delete targetDir if invalid
            deleteRecursively(targetDir);
            throw new IllegalArgumentException("Архив .nplug не содержит обязательного файла metadata.json");
        }

        String json = readFileToString(metaFile);
        NothingPluginRecord record = NothingPluginRecord.fromJson(json, targetDir);
        if (record == null) {
            deleteRecursively(targetDir);
            throw new IllegalArgumentException("metadata.json повреждён или имеет неверный формат");
        }

        // Rename folder to plugin id if different
        if (!targetDir.getName().equals(record.id)) {
            File renamedDir = new File(internalDir, record.id);
            if (renamedDir.exists()) {
                deleteRecursively(renamedDir);
            }
            targetDir.renameTo(renamedDir);
            targetDir = renamedDir;
            record = NothingPluginRecord.fromJson(json, targetDir);
        }

        record.enabled = true;
        setPluginEnabled(context, record.id, true);
        plugins.put(record.id, record);
        return record;
    }

    private void extractNplugArchive(Context context, File nplugFile) throws Exception {
        String baseName = nplugFile.getName().replaceAll("(?i)\\.nplug$", "");
        // Extract into internal private storage to avoid Android scoped storage EACCES errors
        File targetDir = new File(getInternalPluginsDir(context), baseName);
        File stampFile = new File(targetDir, ".nplug_timestamp");
        long lastStamp = 0;
        if (stampFile.exists()) {
            try {
                String s = readFileToString(stampFile).trim();
                lastStamp = Long.parseLong(s);
            } catch (Exception ignore) {}
        }
        if (!targetDir.exists() || lastStamp != nplugFile.lastModified()) {
            if (!targetDir.exists()) {
                targetDir.mkdirs();
            }
            // Preserve user config.json if updating
            File configFile = new File(targetDir, "config.json");
            byte[] savedConfig = null;
            if (configFile.exists()) {
                try {
                    savedConfig = java.nio.file.Files.readAllBytes(configFile.toPath());
                } catch (Exception ignore) {}
            }
            try (FileInputStream fis = new FileInputStream(nplugFile)) {
                unzipStreamToDirectory(fis, targetDir);
            }
            if (savedConfig != null) {
                try {
                    java.nio.file.Files.write(configFile.toPath(), savedConfig);
                } catch (Exception ignore) {}
            }
            try {
                java.nio.file.Files.write(stampFile.toPath(), String.valueOf(nplugFile.lastModified()).getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignore) {}
        }
    }

    private void unzipStreamToDirectory(InputStream is, File targetDir) throws Exception {
        byte[] buffer = new byte[8192];
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(is))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String entryName = entry.getName();
                // Prevent Zip Slip vulnerability
                File destFile = new File(targetDir, entryName);
                String destPath = destFile.getCanonicalPath();
                if (!destPath.startsWith(targetDir.getCanonicalPath())) {
                    throw new SecurityException("Zip Slip detected: " + entryName);
                }

                if (entry.isDirectory()) {
                    destFile.mkdirs();
                } else {
                    File parent = destFile.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    try (FileOutputStream fos = new FileOutputStream(destFile);
                         BufferedOutputStream bos = new BufferedOutputStream(fos)) {
                        int read;
                        while ((read = zis.read(buffer)) != -1) {
                            bos.write(buffer, 0, read);
                        }
                    }
                }
                zis.closeEntry();
            }
        }
    }

    public synchronized void setPluginEnabled(Context context, String pluginId, boolean enabled) {
        context = getSafeContext(context);
        if (context == null) return;
        NothingPluginRecord record = plugins.get(pluginId);
        if (record != null) {
            record.enabled = enabled;
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().putBoolean("plugin_enabled_" + pluginId, enabled).apply();
            if (enabled) {
                File pyFile = new File(record.installDir, "plugin.py");
                if (pyFile.exists()) {
                    NothingBridge.loadPlugin(pluginId, pyFile);
                }
            } else {
                NothingBridge.unloadPlugin(pluginId);
            }
        }
    }

    public synchronized boolean uninstallPlugin(Context context, String pluginId) {
        context = getSafeContext(context);
        NothingPluginRecord record = plugins.remove(pluginId);
        if (record != null && record.installDir != null) {
            File dir = new File(record.installDir);
            deleteRecursively(dir);

            // Also check if .nplug exists in external or internal folder
            File extNplug = new File(getExternalPluginsDir(), pluginId + ".nplug");
            if (extNplug.exists()) {
                extNplug.delete();
            }
            File intNplug = new File(getInternalPluginsDir(context), pluginId + ".nplug");
            if (intNplug.exists()) {
                intNplug.delete();
            }

            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().remove("plugin_enabled_" + pluginId).apply();
            return true;
        }
        return false;
    }

    public File exportPluginToZip(NothingPluginRecord plugin, File targetZipFile) throws Exception {
        if (plugin == null || plugin.installDir == null) return null;
        File dir = new File(plugin.installDir);
        if (!dir.exists() || !dir.isDirectory()) return null;

        if (targetZipFile.exists()) {
            targetZipFile.delete();
        }
        File parent = targetZipFile.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }

        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(targetZipFile)))) {
            zipDirectory(dir, "", zos);
        }
        return targetZipFile;
    }

    private void zipDirectory(File folder, String parentPath, ZipOutputStream zos) throws Exception {
        File[] files = folder.listFiles();
        if (files == null) return;
        byte[] buffer = new byte[8192];
        for (File file : files) {
            String entryName = parentPath.isEmpty() ? file.getName() : parentPath + "/" + file.getName();
            if (file.isDirectory()) {
                zipDirectory(file, entryName, zos);
            } else {
                zos.putNextEntry(new ZipEntry(entryName));
                try (FileInputStream fis = new FileInputStream(file)) {
                    int read;
                    while ((read = fis.read(buffer)) != -1) {
                        zos.write(buffer, 0, read);
                    }
                }
                zos.closeEntry();
            }
        }
    }

    public void sharePlugin(Activity activity, NothingPluginRecord plugin) {
        if (activity == null || plugin == null) return;
        try {
            File cacheDir = activity.getExternalCacheDir() != null ? activity.getExternalCacheDir() : activity.getCacheDir();
            File shareDir = new File(cacheDir, "plugin_share");
            shareDir.mkdirs();
            File nplugFile = new File(shareDir, plugin.id + ".nplug");
            exportPluginToZip(plugin, nplugFile);

            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/octet-stream");
            if (Build.VERSION.SDK_INT >= 24) {
                try {
                    Uri uri = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", nplugFile);
                    intent.putExtra(Intent.EXTRA_STREAM, uri);
                    intent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignore) {
                    intent.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(nplugFile));
                }
            } else {
                intent.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(nplugFile));
            }
            activity.startActivity(Intent.createChooser(intent, "Поделиться плагином " + (plugin.name != null ? plugin.name : plugin.id)));
        } catch (Exception e) {
            FileLog.e("Failed to share plugin", e);
            Toast.makeText(activity, "Ошибка экспорта плагина: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private static String readFileToString(File file) throws Exception {
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int read = 0;
            while (read < bytes.length) {
                int r = fis.read(bytes, read, bytes.length - read);
                if (r == -1) break;
                read += r;
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private static boolean deleteRecursively(File fileOrDir) {
        if (fileOrDir.isDirectory()) {
            File[] children = fileOrDir.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        return fileOrDir.delete();
    }

    private void ensureBundledPlugins(Context context) {
        try {
            String[] list = context.getAssets().list("plugins");
            if (list == null) return;
            for (String assetName : list) {
                if (assetName.endsWith(".nplug")) {
                    String baseName = assetName.replaceAll("(?i)\\.nplug$", "");
                    File targetDir = new File(getInternalPluginsDir(context), baseName);
                    File versionMarker = new File(targetDir, ".bundled_version");
                    String currentVersion = "";
                    if (versionMarker.exists()) {
                        try {
                            currentVersion = readFileToString(versionMarker).trim();
                        } catch (Exception ignore) {}
                    }
                    String bundledVersion = "1.0.1";
                    if (!targetDir.exists() || !bundledVersion.equals(currentVersion)) {
                        if (!targetDir.exists()) {
                            targetDir.mkdirs();
                        }
                        File configFile = new File(targetDir, "config.json");
                        byte[] savedConfig = null;
                        if (configFile.exists()) {
                            try {
                                savedConfig = java.nio.file.Files.readAllBytes(configFile.toPath());
                            } catch (Exception ignore) {}
                        }
                        try (InputStream is = context.getAssets().open("plugins/" + assetName)) {
                            unzipStreamToDirectory(is, targetDir);
                        }
                        if (savedConfig != null) {
                            try {
                                java.nio.file.Files.write(configFile.toPath(), savedConfig);
                            } catch (Exception ignore) {}
                        }
                        try {
                            java.nio.file.Files.write(versionMarker.toPath(), bundledVersion.getBytes(StandardCharsets.UTF_8));
                        } catch (Exception ignore) {}
                        Log.i(TAG, "Bundled plugin " + baseName + " extracted (version " + bundledVersion + ")");
                    }
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "ensureBundledPlugins failed", t);
        }
    }

    /**
     * Creates a demo plugin in /NothingGram/plugins/ if no plugins exist yet.
     */
    private void ensureDemoPlugin(Context context) {
        try {
            File externalDir = getExternalPluginsDir();
            File demoDir = new File(externalDir, "glyph_notifier");
            File demoNplug = new File(externalDir, "glyph_notifier.nplug");

            if (!demoDir.exists() && !demoNplug.exists()) {
                demoDir.mkdirs();

                // 1. metadata.json
                JSONObject meta = new JSONObject();
                meta.put("id", "glyph_notifier");
                meta.put("name", "Glyph Notifier Pro");
                meta.put("version", "1.0.0");
                meta.put("author", "@NothingGram_off");
                meta.put("author_url", "https://t.me/NothingGram_off");
                meta.put("description", "Умное управление Glyph-интерфейсом при входящих сообщениях и упоминаниях в Nothing Phone.");

                File metaFile = new File(demoDir, "metadata.json");
                try (FileOutputStream fos = new FileOutputStream(metaFile)) {
                    fos.write(meta.toString(2).getBytes(StandardCharsets.UTF_8));
                }

                // 2. plugin.py
                String pyCode = "\"\"\"Glyph Notifier Pro Plugin for NothingGram\"\"\"\n\n" +
                        "import nothinggram\n\n" +
                        "@nothinggram.on_send\n" +
                        "def handle_outgoing_message(msg):\n" +
                        "    # Пример модификации текста исходящего сообщения:\n" +
                        "    if msg.text == \".shrug\":\n" +
                        "        msg.text = r\"¯\\_(ツ)_/¯\"\n" +
                        "    elif msg.text == \".ping\":\n" +
                        "        nothinggram.toast(\"NothingGram Plugin Active! 🔴\")\n" +
                        "        msg.text = \"Pong! [NothingGram]\"\n" +
                        "    return msg\n\n" +
                        "@nothinggram.on_command(\"reverse\")\n" +
                        "def on_reverse_cmd(msg):\n" +
                        "    parts = msg.text.split(maxsplit=1)\n" +
                        "    if len(parts) > 1:\n" +
                        "        msg.text = parts[1][::-1]\n" +
                        "    return msg\n\n" +
                        "def on_load():\n" +
                        "    nothinggram.log(\"Glyph Notifier Pro successfully activated!\")\n";

                File pyFile = new File(demoDir, "plugin.py");
                try (FileOutputStream fos = new FileOutputStream(pyFile)) {
                    fos.write(pyCode.getBytes(StandardCharsets.UTF_8));
                }

                // Also bundle as .nplug archive
                createZipArchive(demoDir, demoNplug);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to create demo plugin", e);
        }
    }

    private static void createZipArchive(File sourceDir, File zipFile) {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            File[] files = sourceDir.listFiles();
            if (files != null) {
                byte[] buffer = new byte[4096];
                for (File f : files) {
                    if (f.isFile()) {
                        ZipEntry entry = new ZipEntry(f.getName());
                        zos.putNextEntry(entry);
                        try (FileInputStream fis = new FileInputStream(f)) {
                            int len;
                            while ((len = fis.read(buffer)) > 0) {
                                zos.write(buffer, 0, len);
                            }
                        }
                        zos.closeEntry();
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
