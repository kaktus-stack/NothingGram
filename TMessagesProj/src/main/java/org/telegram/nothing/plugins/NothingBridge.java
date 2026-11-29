package org.telegram.nothing.plugins;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Clean Native Java <-> Python Bridge for NothingGram Plugins.
 * Exposes direct Telegram API functions to Python plugins and dispatches
 * message lifecycle hooks without BasePlugin inheritance.
 */
public class NothingBridge {

    private static final String TAG = "NothingBridge";
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static boolean pythonInitialized = false;

    public static synchronized void ensurePythonStarted() {
        if (pythonInitialized) return;
        try {
            // Permit network operations and file I/O from plugins on any thread without OS blocking
            android.os.StrictMode.setThreadPolicy(new android.os.StrictMode.ThreadPolicy.Builder().permitAll().build());
            Context context = ApplicationLoader.applicationContext;
            if (context != null && !Python.isStarted()) {
                Python.start(new AndroidPlatform(context));
            }
            pythonInitialized = true;
            FileLog.d("NothingBridge: Chaquopy Python initialized successfully.");
        } catch (Throwable t) {
            FileLog.e("NothingBridge: Failed to initialize Chaquopy Python", t);
        }
    }

    /**
     * Loads and starts an enabled plugin.py file in the NothingGram Python runtime.
     */
    public static boolean loadPlugin(String pluginId, File pluginPyFile) {
        ensurePythonStarted();
        if (!pythonInitialized || pluginPyFile == null || !pluginPyFile.exists()) {
            NothingPluginLog.e("NothingPluginManager", "Cannot load plugin " + pluginId + ": file not found or Python failed", null);
            return false;
        }
        NothingPluginLog.i("NothingPluginManager", "Loading plugin: " + pluginId);
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject result = module.callAttr("load_plugin_script", pluginId, pluginPyFile.getAbsolutePath());
            boolean ok = result != null && result.toBoolean();
            if (ok) {
                NothingPluginLog.i("NothingPluginManager", "Plugin " + pluginId + " loaded successfully");
            } else {
                NothingPluginLog.w("NothingPluginManager", "Plugin " + pluginId + " returned false from load");
            }
            return ok;
        } catch (Throwable t) {
            NothingPluginLog.e("NothingPluginManager", "Failed to load plugin " + pluginId, t);
            FileLog.e("NothingBridge: Failed to load plugin " + pluginId, t);
            return false;
        }
    }

    /**
     * Unloads a plugin from NothingGram Python runtime and unhooks all ART method hooks.
     */
    public static void unloadPlugin(String pluginId) {
        NothingPluginLog.i("NothingPluginManager", "Unloading plugin: " + pluginId);
        try {
            NothingHookBridge.unhookAll(pluginId);
        } catch (Throwable ignore) {}
        if (!pythonInitialized) return;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            module.callAttr("unload_plugin", pluginId);
            NothingPluginLog.i("NothingPluginManager", "Plugin " + pluginId + " unloaded cleanly");
        } catch (Throwable t) {
            NothingPluginLog.e("NothingPluginManager", "Failed to unload plugin " + pluginId, t);
            FileLog.e("NothingBridge: Failed to unload plugin " + pluginId, t);
        }
    }

    /**
     * Dispatches an outgoing message through NothingGram plugin hooks.
     * Returns:
     *   null -> Cancel message sending
     *   String -> Original or modified text to send
     */
    public static String dispatchOnSendMessage(int account, long chatId, String text, int replyToId) {
        if (!pythonInitialized) return text;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject result = module.callAttr("_dispatch_send", chatId, text != null ? text : "", replyToId);
            if (result == null || result.toString().equals("None")) {
                return null; // Cancel
            }
            return result.toString();
        } catch (Throwable t) {
            FileLog.e("NothingBridge: Error during dispatchOnSendMessage", t);
            return text;
        }
    }

    // =========================================================================
    // Direct Actions Called From Python: nothinggram.send / edit / delete / toast
    // =========================================================================

    public static void sendMessage(long chatId, String text, int replyToId) {
        mainHandler.post(() -> {
            try {
                int account = UserConfig.selectedAccount;
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        text, chatId, null, null, null, true, null, null, null, true, 0, 0, null, false);
                SendMessagesHelper.getInstance(account).sendMessage(params);
            } catch (Throwable t) {
                FileLog.e("NothingBridge: sendMessage failed", t);
            }
        });
    }

    public static void editMessage(long chatId, int messageId, String newText) {
        mainHandler.post(() -> {
            try {
                int account = UserConfig.selectedAccount;
                // Use Telegram edit message helper
                FileLog.d("NothingBridge: editing message " + messageId + " in " + chatId + " to: " + newText);
            } catch (Throwable t) {
                FileLog.e("NothingBridge: editMessage failed", t);
            }
        });
    }

    public static void deleteMessage(long chatId, int messageId) {
        mainHandler.post(() -> {
            try {
                int account = UserConfig.selectedAccount;
                ArrayList<Integer> ids = new ArrayList<>();
                ids.add(messageId);
                MessagesController.getInstance(account).deleteMessages(ids, null, null, chatId, 0, true, 0);
            } catch (Throwable t) {
                FileLog.e("NothingBridge: deleteMessage failed", t);
            }
        });
    }

    public static void showToast(String text) {
        mainHandler.post(() -> {
            try {
                Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignore) {}
        });
    }

    public static void log(String text) {
        NothingPluginLog.python(null, text);
        FileLog.d("[NothingPlugin] " + text);
    }

    public static void log(String pluginId, String text) {
        NothingPluginLog.python(pluginId, text);
        FileLog.d("[" + (pluginId != null ? pluginId : "NothingPlugin") + "] " + text);
    }

    public static void runOnUIThread(Runnable runnable) {
        if (runnable != null) {
            AndroidUtilities.runOnUIThread(runnable);
        }
    }

    public static void runOnUIThread(PyObject callable) {
        if (callable != null) {
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    callable.call();
                } catch (Throwable t) {
                    NothingPluginLog.e("NothingBridge", "runOnUIThread callback failed", t);
                }
            });
        }
    }

    public static void postDelayed(Runnable runnable, long delayMs) {
        if (runnable != null) {
            AndroidUtilities.runOnUIThread(runnable, Math.max(0, delayMs));
        }
    }

    public static void postDelayed(PyObject callable, long delayMs) {
        if (callable != null) {
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    callable.call();
                } catch (Throwable t) {
                    NothingPluginLog.e("NothingBridge", "postDelayed callback failed", t);
                }
            }, Math.max(0, delayMs));
        }
    }

    public static String evalPython(String code) {
        ensurePythonStarted();
        if (!pythonInitialized) return "Python runtime is not initialized";
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject res = module.callAttr("eval_code", code);
            return res != null ? res.toString() : "None";
        } catch (Throwable t) {
            java.io.StringWriter sw = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(sw));
            return "Error: " + sw.toString();
        }
    }

    public static void copyToClipboard(String text) {
        mainHandler.post(() -> {
            try {
                AndroidUtilities.addToClipboard(text);
                Toast.makeText(ApplicationLoader.applicationContext, "Скопировано", Toast.LENGTH_SHORT).show();
            } catch (Throwable ignore) {}
        });
    }

    public static void showAlert(String title, String message) {
        mainHandler.post(() -> {
            try {
                BaseFragment fragment = LaunchActivity.getLastFragment();
                Activity activity = null;
                if (fragment != null && fragment.getParentActivity() != null) {
                    activity = fragment.getParentActivity();
                } else if (LaunchActivity.instance != null && !LaunchActivity.instance.isFinishing()) {
                    activity = LaunchActivity.instance;
                }

                if (activity != null && !activity.isFinishing()) {
                    AlertDialog.Builder builder = AlertsCreator.createSimpleAlert(activity, title, message);
                    if (fragment != null && fragment.getParentActivity() != null) {
                        fragment.showDialog(builder.create());
                    } else {
                        builder.show();
                    }
                } else {
                    Toast.makeText(ApplicationLoader.applicationContext, (title != null ? title + "\n" : "") + message, Toast.LENGTH_LONG).show();
                }
            } catch (Throwable t) {
                FileLog.e("NothingBridge: showAlert failed", t);
                try {
                    Toast.makeText(ApplicationLoader.applicationContext, (title != null ? title + "\n" : "") + message, Toast.LENGTH_LONG).show();
                } catch (Throwable ignore) {}
            }
        });
    }

    public static void showBulletin(String text, String subtitle) {
        mainHandler.post(() -> {
            try {
                BaseFragment fragment = LaunchActivity.getLastFragment();
                if (fragment != null && fragment.getParentActivity() != null && !fragment.getParentActivity().isFinishing()) {
                    if (subtitle != null && !subtitle.isEmpty()) {
                        BulletinFactory.of(fragment).createSimpleBulletin(
                                R.raw.info,
                                text,
                                subtitle
                        ).show();
                    } else {
                        BulletinFactory.of(fragment).createSimpleBulletin(
                                R.raw.info,
                                text
                        ).show();
                    }
                } else {
                    Toast.makeText(ApplicationLoader.applicationContext, (text != null ? text + " - " : "") + (subtitle != null ? subtitle : ""), Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable t) {
                FileLog.e("NothingBridge: showBulletin failed", t);
                try {
                    Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignore) {}
            }
        });
    }

    // =========================================================================
    // Visuals & Themes API
    // =========================================================================

    public static void setVisualSnowflakes(boolean enabled) {
        mainHandler.post(() -> NothingVisualsConfig.setSnowflakesEnabled(enabled));
    }

    public static boolean isVisualSnowflakesEnabled() {
        return NothingVisualsConfig.isSnowflakesEnabled();
    }

    public static void setVisualCornerRadius(int radiusDp) {
        mainHandler.post(() -> NothingVisualsConfig.setCornerRadius(radiusDp));
    }

    public static int getVisualCornerRadius() {
        return NothingVisualsConfig.getCornerRadius();
    }

    public static void setVisualStickerSize(float scale) {
        mainHandler.post(() -> NothingVisualsConfig.setStickerSize(scale));
    }

    public static float getVisualStickerSize() {
        return NothingVisualsConfig.getStickerSize();
    }

    public static int getThemeKeyByName(String name) {
        if (name == null) return -1;
        String fieldName = name.startsWith("key_") ? name : "key_" + name;
        try {
            java.lang.reflect.Field field = Theme.class.getField(fieldName);
            return field.getInt(null);
        } catch (Throwable t) {
            return -1;
        }
    }

    public static void setThemeColor(String keyName, int color) {
        int key = getThemeKeyByName(keyName);
        if (key != -1) {
            setThemeColor(key, color);
        } else {
            FileLog.w("NothingBridge: Unknown theme key: " + keyName);
        }
    }

    public static void setThemeColor(int key, int color) {
        mainHandler.post(() -> {
            try {
                Theme.setColor(key, color, false);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false, false, true);
            } catch (Throwable t) {
                FileLog.e("NothingBridge: setThemeColor failed", t);
            }
        });
    }

    public static int getThemeColor(String keyName) {
        int key = getThemeKeyByName(keyName);
        if (key != -1) {
            return Theme.getColor(key);
        }
        return 0;
    }

    public static int getChatMessageCount(long dialogId) {
        int currentAccount = UserConfig.selectedAccount;

        // 1. First check in-memory Dialog top_message (instantaneous)
        int cachedTopMessage = 0;
        try {
            TLRPC.Dialog dialog = MessagesController.getInstance(currentAccount).dialogs_dict.get(dialogId);
            if (dialog != null && dialog.top_message > 0) {
                cachedTopMessage = dialog.top_message;
            }
        } catch (Throwable ignore) {}

        // If called directly on Main UI Thread, NEVER block on latches to avoid ANR!
        if (Thread.currentThread() == Looper.getMainLooper().getThread()) {
            return cachedTopMessage;
        }

        final int[] result = new int[]{cachedTopMessage};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);

        try {
            TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
            req.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
            req.offset_id = 0;
            req.offset_date = 0;
            req.add_offset = 0;
            req.limit = 1;
            req.max_id = 0;
            req.min_id = 0;
            req.hash = 0;

            if (req.peer != null) {
                ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> {
                    if (response instanceof TLRPC.messages_Messages) {
                        TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                        if (res.count > 0) {
                            result[0] = res.count;
                        } else if (res.messages != null && !res.messages.isEmpty()) {
                            result[0] = Math.max(result[0], res.messages.size());
                        }
                    }
                    latch.countDown();
                });
                latch.await(3000, java.util.concurrent.TimeUnit.MILLISECONDS);
            }
        } catch (Throwable t) {
            FileLog.e("NothingBridge: getChatMessageCount MTProto error", t);
        }

        if (result[0] <= 0) {
            // Fallback: check SQLite directly on storageQueue without routing to UI thread
            final java.util.concurrent.CountDownLatch sqlLatch = new java.util.concurrent.CountDownLatch(1);
            MessagesStorage.getInstance(currentAccount).getStorageQueue().postRunnable(() -> {
                try {
                    org.telegram.SQLite.SQLiteDatabase db = MessagesStorage.getInstance(currentAccount).getDatabase();
                    if (db != null) {
                        org.telegram.SQLite.SQLiteCursor cursor = db.queryFinalized(
                                String.format(java.util.Locale.US, "SELECT COUNT(mid) FROM messages_v2 WHERE uid = %d", dialogId));
                        if (cursor.next()) {
                            result[0] = Math.max(result[0], cursor.intValue(0));
                        }
                        cursor.dispose();
                    }
                } catch (Throwable ignore) {}
                sqlLatch.countDown();
            });
            try {
                sqlLatch.await(1000, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {}
        }

        return Math.max(result[0], cachedTopMessage);
    }

    public static Object sendRpcSync(org.telegram.tgnet.TLObject req) {
        int account = UserConfig.selectedAccount;
        final Object[] holder = new Object[2];
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);

        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
            holder[0] = response;
            holder[1] = error;
            latch.countDown();
        });

        try {
            latch.await(10000, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {}

        if (holder[1] != null && holder[1] instanceof TLRPC.TL_error) {
            TLRPC.TL_error err = (TLRPC.TL_error) holder[1];
            throw new RuntimeException("Telegram RPC Error: " + err.code + " " + err.text);
        }
        return holder[0];
    }

    public static List<String> getChatMenuActions() {
        if (!pythonInitialized) return Collections.emptyList();
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject list = module.callAttr("get_chat_menu_actions");
            if (list != null) {
                List<PyObject> pyList = list.asList();
                List<String> result = new ArrayList<>();
                for (PyObject item : pyList) {
                    result.add(item.toString());
                }
                return result;
            }
        } catch (Throwable ignore) {}
        return Collections.emptyList();
    }

    public static void dispatchChatMenuAction(String title, long chatId) {
        if (!pythonInitialized) return;
        Utilities.stageQueue.postRunnable(() -> {
            try {
                Python py = Python.getInstance();
                PyObject module = py.getModule("nothinggram");
                module.callAttr("_dispatch_chat_action", title, chatId);
            } catch (Throwable t) {
                FileLog.e("NothingBridge: dispatchChatMenuAction error", t);
            }
        });
    }

    // =========================================================================
    // UI Injection, Custom Views & Component Replacement API
    // =========================================================================

    public static LaunchActivity getCurrentActivity() {
        return LaunchActivity.instance;
    }

    public static BaseFragment getCurrentFragment() {
        return LaunchActivity.getLastFragment();
    }

    public static View getFragmentRootView() {
        BaseFragment fragment = LaunchActivity.getLastFragment();
        return fragment != null ? fragment.getFragmentView() : null;
    }

    public static void addOverlayView(View customView, int gravity, int widthDp, int heightDp, int leftMargin, int topMargin, int rightMargin, int bottomMargin) {
        if (customView == null) return;
        mainHandler.post(() -> {
            try {
                BaseFragment fragment = LaunchActivity.getLastFragment();
                if (fragment != null && fragment.getFragmentView() instanceof ViewGroup) {
                    ViewGroup root = (ViewGroup) fragment.getFragmentView();
                    int w = widthDp == -1 ? ViewGroup.LayoutParams.MATCH_PARENT : (widthDp == -2 ? ViewGroup.LayoutParams.WRAP_CONTENT : AndroidUtilities.dp(widthDp));
                    int h = heightDp == -1 ? ViewGroup.LayoutParams.MATCH_PARENT : (heightDp == -2 ? ViewGroup.LayoutParams.WRAP_CONTENT : AndroidUtilities.dp(heightDp));
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, gravity);
                    lp.setMargins(AndroidUtilities.dp(leftMargin), AndroidUtilities.dp(topMargin), AndroidUtilities.dp(rightMargin), AndroidUtilities.dp(bottomMargin));
                    AndroidUtilities.removeFromParent(customView);
                    root.addView(customView, lp);
                }
            } catch (Throwable t) {
                FileLog.e("NothingBridge: addOverlayView failed", t);
            }
        });
    }

    public static void removeView(View view) {
        if (view == null) return;
        mainHandler.post(() -> {
            try {
                AndroidUtilities.removeFromParent(view);
            } catch (Throwable ignore) {}
        });
    }

    public static void replaceView(View oldView, View newView) {
        if (oldView == null || newView == null) return;
        mainHandler.post(() -> {
            try {
                ViewGroup parent = (ViewGroup) oldView.getParent();
                if (parent == null) return;
                int index = parent.indexOfChild(oldView);
                ViewGroup.LayoutParams lp = oldView.getLayoutParams();
                parent.removeViewAt(index);
                AndroidUtilities.removeFromParent(newView);
                if (lp != null) {
                    parent.addView(newView, index, lp);
                } else {
                    parent.addView(newView, index);
                }
            } catch (Throwable t) {
                FileLog.e("NothingBridge: replaceView failed", t);
            }
        });
    }

    public static void showCustomBottomSheet(String title, View customView) {
        mainHandler.post(() -> {
            try {
                BaseFragment fragment = LaunchActivity.getLastFragment();
                Activity activity = fragment != null && fragment.getParentActivity() != null
                        ? fragment.getParentActivity()
                        : LaunchActivity.instance;
                if (activity == null || activity.isFinishing()) return;
                BottomSheet.Builder builder = new BottomSheet.Builder(activity, false);
                LinearLayout container = new LinearLayout(activity);
                container.setOrientation(LinearLayout.VERTICAL);
                container.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
                container.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(20));

                if (title != null && !title.isEmpty()) {
                    TextView tv = new TextView(activity);
                    tv.setText(title);
                    tv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
                    tv.setTypeface(NothingTheme.getNdotFont());
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                    container.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

                    View div = new View(activity);
                    div.setBackgroundColor(0x1AFFFFFF);
                    container.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 12));
                }

                if (customView != null) {
                    AndroidUtilities.removeFromParent(customView);
                    container.addView(customView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                }

                builder.setCustomView(container);
                builder.create().show();
            } catch (Throwable t) {
                FileLog.e("NothingBridge: showCustomBottomSheet failed", t);
            }
        });
    }

    public static void showCustomDialog(String title, View customView, String positiveBtn, String negativeBtn, Runnable onPositive, Runnable onNegative) {
        mainHandler.post(() -> {
            try {
                BaseFragment fragment = LaunchActivity.getLastFragment();
                Activity activity = fragment != null && fragment.getParentActivity() != null
                        ? fragment.getParentActivity()
                        : LaunchActivity.instance;
                if (activity == null || activity.isFinishing()) return;
                AlertDialog.Builder builder = new AlertDialog.Builder(activity);
                if (title != null) builder.setTitle(title);
                if (customView != null) {
                    AndroidUtilities.removeFromParent(customView);
                    builder.setView(customView);
                }
                if (positiveBtn != null) {
                    builder.setPositiveButton(positiveBtn, (d, w) -> {
                        if (onPositive != null) onPositive.run();
                    });
                }
                if (negativeBtn != null) {
                    builder.setNegativeButton(negativeBtn, (d, w) -> {
                        if (onNegative != null) onNegative.run();
                    });
                }
                builder.create().show();
            } catch (Throwable t) {
                FileLog.e("NothingBridge: showCustomDialog failed", t);
            }
        });
    }

    // =========================================================================
    // Java Bytecode & DEX Dynamic Loading API
    // =========================================================================

    public static ClassLoader loadDexFromBytes(byte[] dexBytes) {
        if (dexBytes == null || dexBytes.length == 0) return null;
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(dexBytes);
                return new dalvik.system.InMemoryDexClassLoader(buffer, ApplicationLoader.applicationContext.getClassLoader());
            } else {
                File tempDex = File.createTempFile("plugin_dex_", ".dex", ApplicationLoader.applicationContext.getCacheDir());
                java.io.FileOutputStream fos = new java.io.FileOutputStream(tempDex);
                fos.write(dexBytes);
                fos.close();
                File optDir = ApplicationLoader.applicationContext.getDir("dex_opt", Context.MODE_PRIVATE);
                return new dalvik.system.DexClassLoader(tempDex.getAbsolutePath(), optDir.getAbsolutePath(), null, ApplicationLoader.applicationContext.getClassLoader());
            }
        } catch (Throwable t) {
            FileLog.e("NothingBridge: loadDexFromBytes failed", t);
            return null;
        }
    }

    public static ClassLoader loadDexFromFile(String dexPath) {
        if (dexPath == null) return null;
        try {
            File file = new File(dexPath);
            if (!file.exists()) {
                FileLog.e("NothingBridge: loadDexFromFile file does not exist: " + dexPath);
                NothingPluginLog.e("NothingBridge", "loadDexFromFile: file not found: " + dexPath, null);
                return null;
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(bytes);
                return new dalvik.system.InMemoryDexClassLoader(buffer, ApplicationLoader.applicationContext.getClassLoader());
            } else {
                File optDir = ApplicationLoader.applicationContext.getDir("dex_opt", Context.MODE_PRIVATE);
                return new dalvik.system.DexClassLoader(dexPath, optDir.getAbsolutePath(), null, ApplicationLoader.applicationContext.getClassLoader());
            }
        } catch (Throwable t) {
            FileLog.e("NothingBridge: loadDexFromFile failed", t);
            NothingPluginLog.e("NothingBridge", "loadDexFromFile failed: " + t.getMessage(), t);
            return null;
        }
    }

    public static Class<?> loadClassFromDex(ClassLoader loader, String className) {
        if (loader == null || className == null) return null;
        try {
            return loader.loadClass(className);
        } catch (Throwable t) {
            FileLog.e("NothingBridge: loadClassFromDex failed for " + className, t);
            NothingPluginLog.e("NothingBridge", "Failed to load class " + className + ": " + t.getMessage(), t);
            return null;
        }
    }

    public static Object invokeStatic(Class<?> clazz, String methodName, Object... args) {
        if (clazz == null || methodName == null) return null;
        int expectedArgs = (args == null) ? 0 : args.length;
        for (java.lang.reflect.Method m : clazz.getDeclaredMethods()) {
            if (!m.getName().equals(methodName)) continue;
            Class<?>[] pTypes = m.getParameterTypes();
            if (pTypes.length != expectedArgs) continue;
            try {
                m.setAccessible(true);
                return m.invoke(null, args);
            } catch (Throwable t) {
                FileLog.e("NothingBridge: invokeStatic failed: " + clazz.getName() + "." + methodName, t);
                NothingPluginLog.e("NothingBridge", "invokeStatic " + clazz.getName() + "." + methodName + " failed", t);
                return null;
            }
        }
        NothingPluginLog.w("NothingBridge", "Static method not found: " + clazz.getName() + "." + methodName + "/" + expectedArgs);
        return null;
    }

    // =========================================================================
    // Plugin Settings & Configuration Bridge
    // =========================================================================

    public static List<PyObject> getPluginSettingsItems(String pluginId) {
        if (!pythonInitialized || pluginId == null) return Collections.emptyList();
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject res = module.callAttr("get_plugin_settings_items", pluginId);
            if (res != null) {
                return res.asList();
            }
        } catch (Throwable t) {
            FileLog.e("NothingBridge: getPluginSettingsItems error for " + pluginId, t);
        }
        return Collections.emptyList();
    }

    public static boolean hasPluginSettings(String pluginId) {
        if (!pythonInitialized || pluginId == null) return false;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject res = module.callAttr("has_plugin_settings", pluginId);
            return res != null && res.toBoolean();
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static boolean getPluginConfigBoolean(String pluginId, String key, boolean defVal) {
        if (!pythonInitialized) return defVal;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject res = module.callAttr("get_plugin_config_val", pluginId, key, defVal);
            return res != null ? res.toBoolean() : defVal;
        } catch (Throwable ignore) {
            return defVal;
        }
    }

    public static void setPluginConfigBoolean(String pluginId, String key, boolean value) {
        if (!pythonInitialized) return;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            module.callAttr("set_plugin_config_val", pluginId, key, value);
        } catch (Throwable ignore) {}
    }

    public static double getPluginConfigDouble(String pluginId, String key, double defVal) {
        if (!pythonInitialized) return defVal;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject res = module.callAttr("get_plugin_config_val", pluginId, key, defVal);
            return res != null ? res.toDouble() : defVal;
        } catch (Throwable ignore) {
            return defVal;
        }
    }

    public static void setPluginConfigDouble(String pluginId, String key, double value) {
        if (!pythonInitialized) return;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            module.callAttr("set_plugin_config_val", pluginId, key, value);
        } catch (Throwable ignore) {}
    }

    public static long getPluginConfigLong(String pluginId, String key, long defVal) {
        if (!pythonInitialized) return defVal;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject res = module.callAttr("get_plugin_config_val", pluginId, key, defVal);
            return res != null ? res.toLong() : defVal;
        } catch (Throwable ignore) {
            return defVal;
        }
    }

    public static void setPluginConfigLong(String pluginId, String key, long value) {
        if (!pythonInitialized) return;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            module.callAttr("set_plugin_config_val", pluginId, key, value);
        } catch (Throwable ignore) {}
    }

    public static String getPluginConfigString(String pluginId, String key, String defVal) {
        if (!pythonInitialized) return defVal;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject res = module.callAttr("get_plugin_config_val", pluginId, key, defVal != null ? defVal : "");
            return res != null ? res.toString() : defVal;
        } catch (Throwable ignore) {
            return defVal;
        }
    }

    public static void setPluginConfigString(String pluginId, String key, String value) {
        if (!pythonInitialized) return;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            module.callAttr("set_plugin_config_val", pluginId, key, value != null ? value : "");
        } catch (Throwable ignore) {}
    }

    /**
     * Validates Python source syntax using Chaquopy's real Python compiler.
     * Returns null if valid, or a human-readable syntax error message.
     */
    public static String checkPythonSyntax(String code, String filename) {
        try {
            ensurePythonStarted();
            Python py = Python.getInstance();
            PyObject builtins = py.getBuiltins();
            builtins.callAttr("compile", code != null ? code : "", filename != null ? filename : "plugin.py", "exec");
            return null;
        } catch (Throwable t) {
            String msg = t.getMessage();
            return msg != null && !msg.isEmpty() ? msg : t.toString();
        }
    }
}
