package com.nothing.demo;

import android.content.Context;

import org.telegram.nothing.plugins.NothingPlugin;
import org.telegram.nothing.plugins.PluginContext;

/**
 * Example NothingGram DEX Plugin.
 * Demonstrates message interception and custom in-process actions.
 */
public class NothingDemoPlugin implements NothingPlugin {

    private PluginContext bridge;

    @Override
    public String getId() {
        return "com.nothing.demo";
    }

    @Override
    public String getName() {
        return "Nothing Demo Plugin";
    }

    @Override
    public String getAuthor() {
        return "kaktus-nothing";
    }

    @Override
    public String getVersion() {
        return "1.0.0";
    }

    @Override
    public void onLoad(Context context, PluginContext bridge) {
        this.bridge = bridge;
        bridge.log("DemoPlugin", "Nothing Demo Plugin initialized!");
        bridge.showToast("Nothing Plugin Engine Active 🔴");
    }

    @Override
    public void onUnload() {
        if (bridge != null) {
            bridge.log("DemoPlugin", "Demo Plugin unloaded.");
        }
    }

    @Override
    public boolean onOutgoingMessage(Object tlrpcMessage) {
        // Here we can inspect tlrpcMessage.message:
        // if user types ".ping", we can replace text with:
        // "( NOTHING ) PONG 🔴 [0.042s]"
        return false;
    }
}
