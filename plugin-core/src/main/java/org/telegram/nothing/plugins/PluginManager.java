package org.telegram.nothing.plugins;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Singleton managing all active in-process plugins.
 */
public class PluginManager {

    private static final String TAG = "PluginManager";
    private static PluginManager instance;

    private final List<NothingPlugin> activePlugins = new CopyOnWriteArrayList<>();
    private PluginContext bridge;

    public static synchronized PluginManager getInstance() {
        if (instance == null) {
            instance = new PluginManager();
        }
        return instance;
    }

    public void init(Context context) {
        this.bridge = new PluginContext(context);
        Log.i(TAG, "Initializing NothingGram Hybrid Plugin Engine...");
        loadPluginsFromStorage(context);
    }

    /**
     * Scans storage for .dex, .jar, and .py plugins
     */
    public void loadPluginsFromStorage(Context context) {
        File pluginsDir = new File(context.getExternalFilesDir(null), "plugins");
        if (!pluginsDir.exists()) {
            pluginsDir.mkdirs();
        }

        File[] files = pluginsDir.listFiles();
        if (files == null) return;

        for (File file : files) {
            String name = file.getName().toLowerCase();
            if (name.endsWith(".dex") || name.endsWith(".jar")) {
                List<NothingPlugin> loaded = DexPluginLoader.loadDexPlugin(context, file, bridge);
                activePlugins.addAll(loaded);
            }
        }
    }

    /**
     * Dispatch hook for outgoing messages
     */
    public boolean dispatchOutgoingMessage(Object tlrpcMessage) {
        for (NothingPlugin plugin : activePlugins) {
            try {
                if (plugin.onOutgoingMessage(tlrpcMessage)) {
                    return true; // Handled by plugin
                }
            } catch (Throwable t) {
                Log.e(TAG, "Plugin error in onOutgoingMessage: " + plugin.getId(), t);
            }
        }
        return false;
    }

    /**
     * Dispatch hook for incoming messages
     */
    public boolean dispatchIncomingMessage(Object tlrpcMessage) {
        for (NothingPlugin plugin : activePlugins) {
            try {
                if (plugin.onIncomingMessage(tlrpcMessage)) {
                    return true; // Blocked by plugin
                }
            } catch (Throwable t) {
                Log.e(TAG, "Plugin error in onIncomingMessage: " + plugin.getId(), t);
            }
        }
        return false;
    }

    public List<NothingPlugin> getActivePlugins() {
        return activePlugins;
    }
}
