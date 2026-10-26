package org.telegram.nothing.plugins;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Metadata record for an installed NothingGram plugin (.nplug).
 */
public class NothingPluginRecord implements Serializable {

    public String id;
    public String name;
    public String version;
    public String author;
    public String authorUrl;
    public String description;
    public String minAppVersion;
    public List<String> requirements = new ArrayList<>();
    public List<String> permissions = new ArrayList<>();
    public String iconPath;
    public String installDir;
    public boolean enabled = true;

    public NothingPluginRecord() {
    }

    public static NothingPluginRecord fromJson(String jsonStr, File installDir) {
        try {
            JSONObject obj = new JSONObject(jsonStr);
            NothingPluginRecord record = new NothingPluginRecord();
            record.id = obj.optString("id", installDir.getName());
            record.name = obj.optString("name", record.id);
            record.version = obj.optString("version", "1.0.0");
            record.author = obj.optString("author", "NothingGram Community");
            record.authorUrl = obj.optString("author_url", obj.optString("channel", ""));
            if (record.authorUrl.isEmpty() && record.author.startsWith("@")) {
                record.authorUrl = "https://t.me/" + record.author.substring(1);
            }
            record.description = obj.optString("description", "Плагин NothingGram");
            record.minAppVersion = obj.optString("minAppVersion", obj.optString("min_app_version", "0.1.0"));

            JSONArray reqs = obj.optJSONArray("requirements");
            if (reqs != null) {
                for (int i = 0; i < reqs.length(); i++) {
                    record.requirements.add(reqs.optString(i));
                }
            }

            JSONArray perms = obj.optJSONArray("permissions");
            if (perms != null) {
                for (int i = 0; i < perms.length(); i++) {
                    record.permissions.add(perms.optString(i));
                }
            }

            record.installDir = installDir.getAbsolutePath();

            // Locate icon file
            for (String ext : new String[]{"png", "jpg", "jpeg", "webp", "gif", "svg"}) {
                File iconFile = new File(installDir, "icon." + ext);
                if (iconFile.exists()) {
                    record.iconPath = iconFile.getAbsolutePath();
                    break;
                }
            }

            return record;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public JSONObject toJson() {
        try {
            JSONObject obj = new JSONObject();
            obj.put("id", id);
            obj.put("name", name);
            obj.put("version", version);
            obj.put("author", author);
            obj.put("author_url", authorUrl);
            obj.put("description", description);
            obj.put("minAppVersion", minAppVersion);
            obj.put("enabled", enabled);
            obj.put("installDir", installDir);
            obj.put("iconPath", iconPath != null ? iconPath : "");
            JSONArray perms = new JSONArray();
            for (String p : permissions) {
                perms.put(p);
            }
            obj.put("permissions", perms);
            return obj;
        } catch (Exception e) {
            return new JSONObject();
        }
    }
}
