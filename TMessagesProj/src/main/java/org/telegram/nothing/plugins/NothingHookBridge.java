package org.telegram.nothing.plugins;

import android.os.Handler;
import android.os.Looper;

import com.chaquo.python.PyObject;

import org.telegram.messenger.FileLog;

import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;

/**
 * High-performance ART Method Hooking Bridge for NothingGram plugins.
 * Built on top of Pine ART hooking engine with Xposed compatibility.
 * Allows Python plugins to safely intercept any Java method or constructor,
 * inspect/modify arguments, alter return values, or replace implementations entirely.
 * All hooks are tracked per plugin and automatically unhooked when a plugin is disabled.
 */
public class NothingHookBridge {

    private static final String TAG = "NothingHookBridge";
    private static final AtomicLong hookIdCounter = new AtomicLong(1);
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    // unhookId -> Unhook record
    private static final Map<String, XC_MethodHook.Unhook> activeUnhooks = new ConcurrentHashMap<>();
    // pluginId -> List of unhookIds
    private static final Map<String, List<String>> pluginUnhooks = new ConcurrentHashMap<>();

    /**
     * Python-friendly wrapper around de.robv.android.xposed.XC_MethodHook.MethodHookParam.
     */
    public static class HookParam {
        private final XC_MethodHook.MethodHookParam raw;

        public HookParam(XC_MethodHook.MethodHookParam raw) {
            this.raw = raw;
        }

        public Member getMethod() {
            return raw.method;
        }

        public Object getThisObject() {
            return raw.thisObject;
        }

        public Object[] getArgs() {
            return raw.args;
        }

        public void setArg(int index, Object value) {
            if (raw.args != null && index >= 0 && index < raw.args.length) {
                raw.args[index] = value;
            }
        }

        public Object getArg(int index) {
            if (raw.args != null && index >= 0 && index < raw.args.length) {
                return raw.args[index];
            }
            return null;
        }

        public Object getResult() {
            return raw.getResult();
        }

        public void setResult(Object result) {
            raw.setResult(result);
        }

        public Throwable getThrowable() {
            return raw.getThrowable();
        }

        public void setThrowable(Throwable throwable) {
            raw.setThrowable(throwable);
        }

        public boolean hasThrowable() {
            return raw.hasThrowable();
        }

        public XC_MethodHook.MethodHookParam getRaw() {
            return raw;
        }
    }

    /**
     * Hooks a specific Method or Constructor.
     */
    public static String hookMethod(String pluginId, Member method, PyObject beforeCb, PyObject afterCb, PyObject replaceCb, int priority) {
        if (android.os.Build.VERSION.SDK_INT >= 37) {
            NothingPluginLog.w("NothingHookBridge", "Pine ART hooks are disabled on Android 17+ (API " + android.os.Build.VERSION.SDK_INT + ") to prevent crashes.");
            return null;
        }
        if (method == null) {
            FileLog.e("NothingHookBridge: method is null");
            return null;
        }

        try {
            XC_MethodHook hook;
            if (replaceCb != null && !replaceCb.toString().equals("None")) {
                hook = new XC_MethodReplacement(priority) {
                    @Override
                    protected Object replaceHookedMethod(MethodHookParam param) throws Throwable {
                        try {
                            HookParam wrapped = new HookParam(param);
                            PyObject pyRes = replaceCb.call(wrapped);
                            if (pyRes != null && !pyRes.toString().equals("None")) {
                                return pyRes.toJava(Object.class);
                            }
                            return null;
                        } catch (Throwable t) {
                            FileLog.e("NothingHookBridge: Error in replace callback for " + method.getName(), t);
                            throw t;
                        }
                    }
                };
            } else {
                hook = new XC_MethodHook(priority) {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        if (beforeCb != null && !beforeCb.toString().equals("None")) {
                            try {
                                HookParam wrapped = new HookParam(param);
                                beforeCb.call(wrapped);
                            } catch (Throwable t) {
                                FileLog.e("NothingHookBridge: Error in before callback for " + method.getName(), t);
                            }
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        if (afterCb != null && !afterCb.toString().equals("None")) {
                            try {
                                HookParam wrapped = new HookParam(param);
                                afterCb.call(wrapped);
                            } catch (Throwable t) {
                                FileLog.e("NothingHookBridge: Error in after callback for " + method.getName(), t);
                            }
                        }
                    }
                };
            }

            XC_MethodHook.Unhook unhook = XposedBridge.hookMethod(method, hook);
            if (unhook != null) {
                String unhookId = "hook_" + hookIdCounter.getAndIncrement();
                activeUnhooks.put(unhookId, unhook);
                if (pluginId != null) {
                    pluginUnhooks.computeIfAbsent(pluginId, k -> Collections.synchronizedList(new ArrayList<>())).add(unhookId);
                }
                NothingPluginLog.hook(pluginId, method.getDeclaringClass().getSimpleName(), method.getName(), "priority=" + priority);
                FileLog.d("NothingHookBridge: Hooked " + method.getDeclaringClass().getSimpleName() + "." + method.getName() + " [id=" + unhookId + ", plugin=" + pluginId + "]");
                return unhookId;
            }
        } catch (Throwable t) {
            NothingPluginLog.e("NothingHookBridge", "Failed to hook method " + method.getName(), t);
            FileLog.e("NothingHookBridge: Failed to hook method " + method.getName(), t);
        }
        return null;
    }

    /**
     * Hooks all overloads of a declared method by name on the specified class.
     */
    public static List<String> hookAllMethods(String pluginId, Class<?> clazz, String methodName, PyObject beforeCb, PyObject afterCb, PyObject replaceCb, int priority) {
        if (clazz == null || methodName == null) return Collections.emptyList();
        List<String> ids = new ArrayList<>();
        try {
            for (Method m : clazz.getDeclaredMethods()) {
                if (m.getName().equals(methodName)) {
                    m.setAccessible(true);
                    String id = hookMethod(pluginId, m, beforeCb, afterCb, replaceCb, priority);
                    if (id != null) {
                        ids.add(id);
                    }
                }
            }
        } catch (Throwable t) {
            FileLog.e("NothingHookBridge: hookAllMethods error on " + clazz.getName() + "." + methodName, t);
        }
        return ids;
    }

    /**
     * Hooks all declared constructors on the specified class.
     */
    public static List<String> hookAllConstructors(String pluginId, Class<?> clazz, PyObject beforeCb, PyObject afterCb, int priority) {
        if (clazz == null) return Collections.emptyList();
        List<String> ids = new ArrayList<>();
        try {
            for (Constructor<?> c : clazz.getDeclaredConstructors()) {
                c.setAccessible(true);
                String id = hookMethod(pluginId, c, beforeCb, afterCb, null, priority);
                if (id != null) {
                    ids.add(id);
                }
            }
        } catch (Throwable t) {
            FileLog.e("NothingHookBridge: hookAllConstructors error on " + clazz.getName(), t);
        }
        return ids;
    }

    /**
     * Unhooks a single active hook by its unhookId.
     */
    public static boolean unhook(String unhookId) {
        if (unhookId == null) return false;
        XC_MethodHook.Unhook unhook = activeUnhooks.remove(unhookId);
        if (unhook != null) {
            try {
                unhook.unhook();
                FileLog.d("NothingHookBridge: Unhooked " + unhookId);
                return true;
            } catch (Throwable t) {
                FileLog.e("NothingHookBridge: Error unhooking " + unhookId, t);
            }
        }
        return false;
    }

    /**
     * Unhooks all active hooks registered by the specified plugin.
     * Invoked automatically on plugin unload/disable.
     */
    public static void unhookAll(String pluginId) {
        if (pluginId == null) return;
        List<String> ids = pluginUnhooks.remove(pluginId);
        if (ids != null && !ids.isEmpty()) {
            int count = 0;
            for (String unhookId : ids) {
                XC_MethodHook.Unhook unhook = activeUnhooks.remove(unhookId);
                if (unhook != null) {
                    try {
                        unhook.unhook();
                        count++;
                    } catch (Throwable ignore) {}
                }
            }
            FileLog.d("NothingHookBridge: Cleaned up " + count + " hooks for plugin '" + pluginId + "'");
        }
    }

    /**
     * Total number of currently active method hooks.
     */
    public static int getActiveHookCount() {
        return activeUnhooks.size();
    }
}
