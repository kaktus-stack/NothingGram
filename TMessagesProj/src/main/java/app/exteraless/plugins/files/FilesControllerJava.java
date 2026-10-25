package app.exteraless.plugins.files;

import android.app.Activity;
import java.io.File;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.BaseFragment;

public class FilesControllerJava {
    public static boolean dispatchOpenFile(File f, String fileName, String mimeType, MessageObject message, Activity activity, BaseFragment parentFragment, int account) {
        return false;
    }
}
