package org.telegram.nothing.plugins;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

import dalvik.system.DexClassLoader;
import dalvik.system.DexFile;

/**
 * Loads Java / Kotlin bytecode plugins (.dex, .jar, .apk) into the running process.
 */
public class DexPluginLoader {

    private static final String TAG = "DexPluginLoader";

    public static List<NothingPlugin> loadDexPlugin(Context context, File pluginFile, PluginContext bridge) {
        List<NothingPlugin> loaded = new ArrayList<>();
        if (!pluginFile.exists()) return loaded;

        File optimizedDir = new File(context.getCacheDir(), "dex_plugins_opt");
        if (!optimizedDir.exists()) optimizedDir.mkdirs();

        try {
            DexClassLoader classLoader = new DexClassLoader(
                    pluginFile.getAbsolutePath(),
                    optimizedDir.getAbsolutePath(),
                    null,
                    context.getClassLoader()
            );

            // Read classes from DEX
            DexFile dexFile = DexFile.loadDex(pluginFile.getAbsolutePath(), File.createTempFile("opt", "dex", optimizedDir).getAbsolutePath(), 0);
            Enumeration<String> entries = dexFile.entries();

            while (entries.hasMoreElements()) {
                String className = entries.nextElement();
                try {
                    Class<?> clazz = classLoader.loadClass(className);
                    if (NothingPlugin.class.isAssignableFrom(clazz) && !Modifier.isAbstract(clazz.getModifiers())) {
                        NothingPlugin plugin = (NothingPlugin) clazz.getDeclaredConstructor().newInstance();
                        plugin.onLoad(context, bridge);
                        loaded.add(plugin);
                        Log.i(TAG, "Successfully loaded DEX plugin: " + plugin.getName() + " v" + plugin.getVersion());
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to load DEX plugin from " + pluginFile.getName(), e);
        }

        return loaded;
    }
}
