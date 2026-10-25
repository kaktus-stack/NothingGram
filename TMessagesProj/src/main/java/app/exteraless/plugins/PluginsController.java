package app.exteraless.plugins;

import android.content.Context;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class PluginsController {
    private static final PluginsController instance = new PluginsController();

    private boolean safeMode = false;
    private boolean developerMode = false;
    private boolean compactView = false;
    private boolean compatibilityMode = false;
    private boolean engineEnabled = true;
    private final Map<String, Plugin> plugins = new HashMap<>();

    public static PluginsController getInstance() {
        return instance;
    }

    public static PluginsController peekInstance() {
        return instance;
    }

    public void init(Context context) {}

    public boolean isEngineEnabled() {
        return engineEnabled;
    }

    public void setEngineEnabled(boolean enabled) {
        this.engineEnabled = enabled;
    }

    public boolean isSafeMode() {
        return safeMode;
    }

    public void setSafeMode(boolean safeMode) {
        this.safeMode = safeMode;
    }

    public boolean isDeveloperMode() {
        return developerMode;
    }

    public void setDeveloperMode(boolean developerMode) {
        this.developerMode = developerMode;
    }

    public boolean isCompactView() {
        return compactView;
    }

    public void setCompactView(boolean compactView) {
        this.compactView = compactView;
    }

    public boolean isCompatibilityMode() {
        return compatibilityMode;
    }

    public void setCompatibilityMode(boolean compatibilityMode) {
        this.compatibilityMode = compatibilityMode;
    }

    public void restart(boolean enabled) {
        this.safeMode = !enabled;
    }

    public Map<String, Plugin> getPlugins() {
        return plugins;
    }

    public boolean isPluginPinned(String id) {
        return false;
    }

    public void setPluginPinned(String id, boolean pinned) {}

    public boolean hasAnyRequestHooks() {
        return false;
    }

    public boolean hasAnyUpdatesContainerHooks() {
        return false;
    }

    public HookResult executeOnUpdatesHook(int account, String name, Object updates) {
        return HookResult.DEFAULT;
    }

    public boolean hasAnyUpdateHooks() {
        return false;
    }

    public HookResult executeOnUpdateHook(int account, String name, Object update) {
        return HookResult.DEFAULT;
    }

    public boolean hasSendMessageHooks() {
        return false;
    }

    public HookResult executeOnSendMessageHook(int account, Object params) {
        return HookResult.DEFAULT;
    }

    public static String hookName(Object obj) {
        return obj != null ? obj.getClass().getSimpleName() : "";
    }

    public HookResult executePreRequestHook(int account, String name, Object request) {
        return null;
    }

    public HookResult executePostRequestHook(int account, String name, Object response, Object error) {
        return null;
    }

    public static boolean isSettingsLink(String path, Object data) {
        return false;
    }

    public static void openSettingsLink(Object data) {}

    public void executeOnAppEvent(String event) {}
}
