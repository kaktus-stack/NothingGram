package org.telegram.nothing.plugins;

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
            return false;
        }
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            PyObject result = module.callAttr("load_plugin_script", pluginId, pluginPyFile.getAbsolutePath());
            return result != null && result.toBoolean();
        } catch (Throwable t) {
            FileLog.e("NothingBridge: Failed to load plugin " + pluginId, t);
            return false;
        }
    }

    /**
     * Unloads a plugin from NothingGram Python runtime.
     */
    public static void unloadPlugin(String pluginId) {
        if (!pythonInitialized) return;
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            module.callAttr("unload_plugin", pluginId);
        } catch (Throwable t) {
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
        FileLog.d("[NothingPlugin] " + text);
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
                Context context = fragment != null && fragment.getContext() != null
                        ? fragment.getContext()
                        : ApplicationLoader.applicationContext;
                if (context != null) {
                    AlertsCreator.createSimpleAlert(context, title, message).show();
                }
            } catch (Throwable t) {
                FileLog.e("NothingBridge: showAlert failed", t);
            }
        });
    }

    public static void showBulletin(String text, String subtitle) {
        mainHandler.post(() -> {
            try {
                BaseFragment fragment = LaunchActivity.getLastFragment();
                if (fragment != null) {
                    if (subtitle != null && !subtitle.isEmpty()) {
                        BulletinFactory.of(fragment).createSimpleBulletin(
                                ContextCompat.getDrawable(fragment.getContext(), R.drawable.msg_info),
                                text,
                                subtitle
                        ).show();
                    } else {
                        BulletinFactory.of(fragment).createSimpleBulletin(
                                ContextCompat.getDrawable(fragment.getContext(), R.drawable.msg_info),
                                text
                        ).show();
                    }
                } else {
                    Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable t) {
                FileLog.e("NothingBridge: showBulletin failed", t);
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
        final int[] result = new int[]{0};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);

        TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
        req.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        req.q = "";
        req.limit = 1;
        req.offset_id = 0;

        if (req.peer != null) {
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> {
                int serverCount = 0;
                if (response instanceof TLRPC.messages_Messages) {
                    TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                    serverCount = res.count;
                    if (serverCount == 0 && res.messages != null) {
                        serverCount = res.messages.size();
                    }
                }
                final int fServerCount = serverCount;
                MessagesStorage.getInstance(currentAccount).getMessagesCount(dialogId, (localCount) -> {
                    result[0] = Math.max(fServerCount, localCount);
                    latch.countDown();
                });
            });
        } else {
            MessagesStorage.getInstance(currentAccount).getMessagesCount(dialogId, (localCount) -> {
                result[0] = localCount;
                latch.countDown();
            });
        }

        try {
            latch.await(3500, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {}

        return result[0];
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
        try {
            Python py = Python.getInstance();
            PyObject module = py.getModule("nothinggram");
            module.callAttr("_dispatch_chat_action", title, chatId);
        } catch (Throwable t) {
            FileLog.e("NothingBridge: dispatchChatMenuAction error", t);
        }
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
                Context ctx = fragment != null && fragment.getContext() != null ? fragment.getContext() : ApplicationLoader.applicationContext;
                if (ctx == null) return;
                BottomSheet.Builder builder = new BottomSheet.Builder(ctx, false);
                LinearLayout container = new LinearLayout(ctx);
                container.setOrientation(LinearLayout.VERTICAL);
                container.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
                container.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(20));

                if (title != null && !title.isEmpty()) {
                    TextView tv = new TextView(ctx);
                    tv.setText(title);
                    tv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
                    tv.setTypeface(NothingTheme.getNdotFont());
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                    container.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

                    View div = new View(ctx);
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
                Context ctx = fragment != null && fragment.getContext() != null ? fragment.getContext() : ApplicationLoader.applicationContext;
                if (ctx == null) return;
                AlertDialog.Builder builder = new AlertDialog.Builder(ctx);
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
}
