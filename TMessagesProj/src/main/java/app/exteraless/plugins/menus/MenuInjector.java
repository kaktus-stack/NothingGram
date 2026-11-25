package app.exteraless.plugins.menus;

import android.view.View;
import android.widget.LinearLayout;
import java.util.Collections;
import java.util.List;
import app.exteraless.drawer.MainMenuHelper;
import app.exteraless.plugins.MenuItemRecord;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.PopupSwipeBackLayout;

public class MenuInjector {

    public static final int MESSAGE_PLUGINS_OPTION = 8_999_999;

    public static class SwipeBackMenu {
        public void dismiss() {}
        public void refresh() {}
    }

    public static SwipeBackMenu attachSwipeBackMenu(Object parent, MenuItemRecord.MenuType type, Object... rest) {
        return null;
    }

    public static void releaseMessageMenu(Object parent) {}

    public static boolean handleMessageMenuOption(int option) {
        return false;
    }

    public static void expandMessagePluginsOption(Object... args) {}

    public static View createMessagePluginsMenu(PopupSwipeBackLayout swipeBack, Runnable onDismiss, Theme.ResourcesProvider resourcesProvider) {
        return swipeBack != null ? new LinearLayout(swipeBack.getContext()) : null;
    }

    public static void fillMessageMenu(Object... args) {}

    public static void appendMainMenuItems(Object... args) {}

    public static List<MainMenuHelper.MenuItemInfo> mainMenuItems(int currentAccount, BaseFragment fragment) {
        return Collections.emptyList();
    }

    public static void appendDrawerItems(LinearLayout container, int currentAccount, Runnable onItemClick) {}
}
