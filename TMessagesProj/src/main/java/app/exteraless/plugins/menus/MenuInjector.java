package app.exteraless.plugins.menus;

import java.util.ArrayList;

public class MenuInjector {

    public static class SwipeBackMenu {
        public void dismiss() {}
    }

    public static SwipeBackMenu attachSwipeBackMenu(Object parent, MenuItemRecord.MenuType type) {
        return null;
    }

    public static void releaseMessageMenu(Object parent) {}

    public static boolean handleMessageMenuOption(int option) {
        return false;
    }

    public static void fillMessageMenu(Object... args) {}

    public static void appendMainMenuItems(Object... args) {}
}
