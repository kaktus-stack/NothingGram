package org.telegram.nothing.ssh;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/**
 * Data model for an SSH Server Connection Profile.
 */
public class NothingSshProfile {

    public static final int AUTH_PASSWORD = 0;
    public static final int AUTH_KEY = 1;

    public String id;
    public String name;
    public String host;
    public int port = 22;
    public String username = "root";
    public int authType = AUTH_PASSWORD;
    public String password = "";
    public String keyFileName = "";
    public String keyPassphrase = "";
    public long lastConnected = 0;
    public String lastOutput = "";

    public NothingSshProfile() {
        this.id = UUID.randomUUID().toString();
    }

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", id);
            obj.put("name", name != null ? name : "");
            obj.put("host", host != null ? host : "");
            obj.put("port", port);
            obj.put("username", username != null ? username : "root");
            obj.put("authType", authType);
            obj.put("password", password != null ? password : "");
            obj.put("keyFileName", keyFileName != null ? keyFileName : "");
            obj.put("keyPassphrase", keyPassphrase != null ? keyPassphrase : "");
            obj.put("lastConnected", lastConnected);
            obj.put("lastOutput", lastOutput != null ? lastOutput : "");
        } catch (JSONException ignored) {}
        return obj;
    }

    public static NothingSshProfile fromJson(JSONObject obj) {
        NothingSshProfile p = new NothingSshProfile();
        p.id = obj.optString("id", UUID.randomUUID().toString());
        p.name = obj.optString("name", "Server");
        p.host = obj.optString("host", "");
        p.port = obj.optInt("port", 22);
        p.username = obj.optString("username", "root");
        p.authType = obj.optInt("authType", AUTH_PASSWORD);
        p.password = obj.optString("password", "");
        p.keyFileName = obj.optString("keyFileName", "");
        p.keyPassphrase = obj.optString("keyPassphrase", "");
        p.lastConnected = obj.optLong("lastConnected", 0);
        p.lastOutput = obj.optString("lastOutput", "");
        return p;
    }
}
