package app.exteraless.plugins.intents;

import java.util.Map;

public class IntentsDispatcher {
    public static boolean hasHandlers() {
        return false;
    }

    public static Map<String, Object> buildUriContext(Object uri, int account, boolean flag) {
        return null;
    }

    public static Map<String, Object> buildIntentContext(Object intent, int account) {
        return null;
    }

    public static Map<String, Object> buildIntentContext(Object intent, int account, boolean flag) {
        return null;
    }

    public static boolean dispatchBefore(Map<String, Object> context) {
        return false;
    }

    public static void dispatchAfter(Map<String, Object> context) {}
}
