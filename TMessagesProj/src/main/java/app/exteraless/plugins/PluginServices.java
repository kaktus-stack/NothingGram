package app.exteraless.plugins;

import com.chaquo.python.PyObject;

import org.telegram.messenger.FileLog;
import org.telegram.nothing.plugins.NothingHookBridge;

import java.lang.reflect.Member;
import java.util.List;

/**
 * Compatibility bridge for exteraGram plugins that invoke PluginServices.hookMethod / unhook.
 * Delegates seamlessly to NothingHookBridge and Pine ART engine.
 */
public class PluginServices {

    public static String hookMethod(String pluginId, Member method, PyObject handler, int priority, String filtersJson) {
        if (handler == null) return null;
        PyObject beforeCb = handler.get("before_hooked_method");
        PyObject afterCb = handler.get("after_hooked_method");
        PyObject replaceCb = handler.get("replace_hooked_method");
        return NothingHookBridge.hookMethod(pluginId, method, beforeCb, afterCb, replaceCb, priority);
    }

    public static String hookAllMethods(String pluginId, Class<?> clazz, String methodName, PyObject handler, int priority, String filtersJson) {
        if (handler == null || clazz == null) return "[]";
        PyObject beforeCb = handler.get("before_hooked_method");
        PyObject afterCb = handler.get("after_hooked_method");
        PyObject replaceCb = handler.get("replace_hooked_method");
        List<String> ids = NothingHookBridge.hookAllMethods(pluginId, clazz, methodName, beforeCb, afterCb, replaceCb, priority);
        org.json.JSONArray arr = new org.json.JSONArray(ids);
        return arr.toString();
    }

    public static String hookAllConstructors(String pluginId, Class<?> clazz, PyObject handler, int priority, String filtersJson) {
        if (handler == null || clazz == null) return "[]";
        PyObject beforeCb = handler.get("before_hooked_method");
        PyObject afterCb = handler.get("after_hooked_method");
        List<String> ids = NothingHookBridge.hookAllConstructors(pluginId, clazz, beforeCb, afterCb, priority);
        org.json.JSONArray arr = new org.json.JSONArray(ids);
        return arr.toString();
    }

    public static void unhook(String unhookId) {
        NothingHookBridge.unhook(unhookId);
    }
}
