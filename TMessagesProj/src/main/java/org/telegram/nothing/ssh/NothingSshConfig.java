package org.telegram.nothing.ssh;

import android.os.Environment;

import com.jcraft.jsch.JSch;
import com.jcraft.jsch.KeyPair;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Local configuration and storage manager for NothingGram SSH subsystem.
 * Stores all hosts, private keys, and logs locally in a user-accessible directory
 * (default: /storage/emulated/0/NothingGram/ssh/ or internal fallback).
 */
public class NothingSshConfig {

    private static final String DIR_NAME = "NothingGram/ssh";
    private static final String PROFILES_FILE = "profiles.json";
    private static final String KEYS_DIR = "keys";
    private static final String LOGS_DIR = "logs";

    public static File getSshDirectory() {
        File dir = null;
        try {
            File ext = new File(Environment.getExternalStorageDirectory(), DIR_NAME);
            if (!ext.exists()) {
                ext.mkdirs();
            }
            if (ext.exists() && ext.canWrite()) {
                dir = ext;
            }
        } catch (Exception ignored) {}

        if (dir == null) {
            try {
                if (ApplicationLoader.applicationContext != null) {
                    File extApp = ApplicationLoader.applicationContext.getExternalFilesDir("ssh");
                    if (extApp != null && (extApp.exists() || extApp.mkdirs())) {
                        dir = extApp;
                    }
                }
            } catch (Exception ignored) {}
        }

        if (dir == null) {
            dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "ssh");
            if (!dir.exists()) {
                dir.mkdirs();
            }
        }

        ensureSubdirs(dir);
        return dir;
    }

    private static void ensureSubdirs(File baseDir) {
        try {
            File keys = new File(baseDir, KEYS_DIR);
            if (!keys.exists()) keys.mkdirs();
            File logs = new File(baseDir, LOGS_DIR);
            if (!logs.exists()) logs.mkdirs();
        } catch (Exception ignored) {}
    }

    public static File getKeysDirectory() {
        File keys = new File(getSshDirectory(), KEYS_DIR);
        if (!keys.exists()) keys.mkdirs();
        return keys;
    }

    public static File getLogsDirectory() {
        File logs = new File(getSshDirectory(), LOGS_DIR);
        if (!logs.exists()) logs.mkdirs();
        return logs;
    }

    public static String getStorageDisplayPath() {
        return getSshDirectory().getAbsolutePath();
    }

    public static synchronized List<NothingSshProfile> getProfiles() {
        List<NothingSshProfile> list = new ArrayList<>();
        File file = new File(getSshDirectory(), PROFILES_FILE);
        if (!file.exists()) {
            return list;
        }

        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int read = fis.read(bytes);
            if (read > 0) {
                String jsonStr = new String(bytes, 0, read, StandardCharsets.UTF_8);
                JSONArray arr = new JSONArray(jsonStr);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    list.add(NothingSshProfile.fromJson(obj));
                }
            }
        } catch (Exception ignored) {}

        return list;
    }

    public static int getProfilesCount() {
        return getProfiles().size();
    }

    public static synchronized void saveProfiles(List<NothingSshProfile> profiles) {
        File file = new File(getSshDirectory(), PROFILES_FILE);
        JSONArray arr = new JSONArray();
        for (NothingSshProfile p : profiles) {
            arr.put(p.toJson());
        }

        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(arr.toString(2).getBytes(StandardCharsets.UTF_8));
            fos.flush();
        } catch (Exception ignored) {}
    }

    public static synchronized void addOrUpdateProfile(NothingSshProfile profile) {
        List<NothingSshProfile> list = getProfiles();
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(profile.id)) {
                list.set(i, profile);
                found = true;
                break;
            }
        }
        if (!found) {
            list.add(profile);
        }
        saveProfiles(list);
    }

    public static synchronized void deleteProfile(String profileId) {
        List<NothingSshProfile> list = getProfiles();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(profileId)) {
                list.remove(i);
                break;
            }
        }
        saveProfiles(list);
    }

    public static List<String> getAvailableKeyFiles() {
        List<String> list = new ArrayList<>();
        File keysDir = getKeysDirectory();
        File[] files = keysDir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && !f.getName().endsWith(".pub")) {
                    list.add(f.getName());
                }
            }
        }
        return list;
    }

    public static boolean generateEd25519KeyPair(String keyName, String passphrase) {
        try {
            JSch jsch = new JSch();
            KeyPair kpair = KeyPair.genKeyPair(jsch, KeyPair.ED25519);
            if (passphrase != null && !passphrase.isEmpty()) {
                kpair.writePrivateKey(new File(getKeysDirectory(), keyName).getAbsolutePath(), passphrase.getBytes(StandardCharsets.UTF_8));
            } else {
                kpair.writePrivateKey(new File(getKeysDirectory(), keyName).getAbsolutePath());
            }
            kpair.writePublicKey(new File(getKeysDirectory(), keyName + ".pub").getAbsolutePath(), "NothingGram Key");
            kpair.dispose();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
