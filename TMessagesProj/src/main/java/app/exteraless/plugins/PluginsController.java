package app.exteraless.plugins;

public class PluginsController {
    private static final PluginsController instance = new PluginsController();

    public static PluginsController getInstance() {
        return instance;
    }

    public boolean isEngineEnabled() {
        return true;
    }

    public boolean hasAnyRequestHooks() {
        return false;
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
