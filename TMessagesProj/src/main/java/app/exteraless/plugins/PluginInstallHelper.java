package app.exteraless.plugins;

import android.app.Activity;
import android.net.Uri;
import android.widget.Toast;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.nothing.plugins.ui.NothingPluginInstallBottomSheet;

import java.io.File;

/**
 * Handles .nplug file taps in chat and opens the Nothing OS frosted installation sheet.
 */
public class PluginInstallHelper {

    public static boolean handleMessageTap(Activity activity, MessageObject message) {
        if (message == null || message.messageOwner == null) return false;

        String docName = message.getDocumentName();
        if (docName != null && (docName.toLowerCase().endsWith(".nplug") || docName.toLowerCase().endsWith(".zip"))) {
            if (activity != null) {
                File file = FileLoader.getInstance(message.currentAccount).getPathToMessage(message.messageOwner);
                if (file != null && file.exists() && file.length() > 0) {
                    NothingPluginInstallBottomSheet.show(activity, file, null);
                } else {
                    Toast.makeText(activity, "Загрузка плагина " + docName + "... 🔴", Toast.LENGTH_SHORT).show();
                    FileLoader.getInstance(message.currentAccount).loadFile(message.getDocument(), message, 0, 0);
                }
            }
            return true;
        }

        return false;
    }

    public static boolean handleFileTap(Activity activity, String name, File file) {
        if (activity == null || name == null || file == null || !file.isFile() || file.length() == 0) {
            return false;
        }
        String lower = name.toLowerCase();
        if (lower.endsWith(".nplug") || lower.endsWith(".zip")) {
            NothingPluginInstallBottomSheet.show(activity, file, null);
            return true;
        }
        return false;
    }

    public static boolean handleViewIntent(Activity activity, Object data) {
        if (activity == null || data == null) return false;
        try {
            Uri uri = (Uri) data;
            String path = uri.getPath();
            if (path != null && (path.toLowerCase().endsWith(".nplug") || path.toLowerCase().endsWith(".zip"))) {
                NothingPluginInstallBottomSheet.show(activity, uri, uri.getLastPathSegment(), null);
                return true;
            }
        } catch (Exception ignore) {
        }
        return false;
    }
}
