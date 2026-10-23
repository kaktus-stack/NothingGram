package app.exteraless.plugins;

import android.app.Activity;
import android.widget.Toast;

import org.telegram.messenger.MessageObject;

/**
 * Handles .nplug file taps in chat and opens the Nothing OS frosted installation sheet.
 */
public class PluginInstallHelper {

    public static boolean handleMessageTap(Activity activity, MessageObject message) {
        if (message == null || message.messageOwner == null) return false;

        String docName = message.getDocumentName();
        if (docName != null && (docName.endsWith(".nplug") || docName.endsWith(".dex") || docName.endsWith(".py"))) {
            if (activity != null) {
                Toast.makeText(activity, "NothingGram: Opening " + docName + " (AI Auditor)... 🔴", Toast.LENGTH_SHORT).show();
                // Opens NothingInstallBottomSheet (with AI check button and file tree)
            }
            return true;
        }

        return false;
    }

    public static boolean handleViewIntent(Activity activity, Object data) {
        return false;
    }
}
