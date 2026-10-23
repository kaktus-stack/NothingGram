package org.telegram.nothing.plugins;

import android.content.Context;

/**
 * Base interface for all NothingGram plugins (Java/Kotlin DEX or Python Chaquopy).
 * Runs in-process with full application permissions.
 */
public interface NothingPlugin {

    /**
     * Unique identifier for the plugin (e.g. "com.nothing.autodelete")
     */
    String getId();

    /**
     * Human readable name (e.g. "Auto Deleter")
     */
    String getName();

    /**
     * Plugin author/developer
     */
    String getAuthor();

    /**
     * Semantic version
     */
    String getVersion();

    /**
     * Called when the plugin is loaded into memory.
     */
    void onLoad(Context context, PluginContext bridge);

    /**
     * Called when the plugin is disabled or unloaded.
     */
    void onUnload();

    /**
     * Hook called on incoming messages before they are rendered in chat.
     * @return true to drop the message, false to allow normal processing.
     */
    default boolean onIncomingMessage(Object tlrpcMessage) {
        return false;
    }

    /**
     * Hook called on outgoing messages (can modify text or intercept dot-commands like .ping).
     * @return true if handled/blocked, false to proceed with normal sending.
     */
    default boolean onOutgoingMessage(Object tlrpcMessage) {
        return false;
    }
}
