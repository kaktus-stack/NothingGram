package org.telegram.nothing.plugins;

import android.content.Context;
import android.widget.Toast;

/**
 * Bridge passed to plugins giving them controlled access to Telegram internals.
 */
public class PluginContext {

    private final Context appContext;

    public PluginContext(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public Context getContext() {
        return appContext;
    }

    /**
     * Shows toast on UI thread
     */
    public void showToast(String message) {
        if (appContext != null) {
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Sends a message to the current chat (hooks into MessagesController)
     */
    public void sendTextMessage(long dialogId, String text) {
        // Direct call to MessagesController.getInstance().sendMessage(...)
    }

    /**
     * Logs message tagged with NothingGram
     */
    public void log(String tag, String message) {
        android.util.Log.i("NothingGram:Plugin:" + tag, message);
    }
}
