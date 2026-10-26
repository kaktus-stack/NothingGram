package org.telegram.nothing;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

public class NothingChannelCheck {

    public static final String CHANNEL_USERNAME = "NothingGram_off";

    /** Флаг проверки в рамках текущей сессии (сбрасывается при каждом новом запуске приложения) */
    private static boolean checkedThisSession = false;

    public static void checkOnLaunch(BaseFragment fragment) {
        if (checkedThisSession || fragment == null) {
            return;
        }

        final int account = fragment.getCurrentAccount();
        if (!UserConfig.getInstance(account).isClientActivated()) {
            return;
        }

        checkedThisSession = true;

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                if (fragment.getParentActivity() == null || fragment.getParentActivity().isFinishing()) {
                    return;
                }

                // 1. Проверяем локальный кэш
                TLObject object = MessagesController.getInstance(account).getUserOrChat(CHANNEL_USERNAME);
                if (object instanceof TLRPC.Chat) {
                    TLRPC.Chat chat = (TLRPC.Chat) object;
                    if (ChatObject.isInChat(chat)) {
                        return; // Уже подписан
                    }
                }

                // 2. Резолвим через сервер актуальный статус
                MessagesController.getInstance(account).getUserNameResolver().resolve(CHANNEL_USERNAME, peerId -> {
                    if (fragment.getParentActivity() == null || fragment.getParentActivity().isFinishing()) {
                        return;
                    }

                    boolean subscribed = false;
                    if (peerId != null && peerId < 0) {
                        TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-peerId);
                        if (chat != null && ChatObject.isInChat(chat)) {
                            subscribed = true;
                        }
                    }

                    if (!subscribed) {
                        showSubscriptionPrompt(fragment);
                    }
                });
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }, 1500);
    }

    private static void showSubscriptionPrompt(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null || activity.isFinishing()) {
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(LocaleController.getString("OpenExtera", R.string.OpenExtera));
        builder.setMessage(LocaleController.getString("NothingChannelPromptMessage", R.string.NothingChannelPromptMessage));

        builder.setPositiveButton(LocaleController.getString("NothingChannelSubscribe", R.string.NothingChannelSubscribe), (dialog, which) -> {
            MessagesController.getInstance(fragment.getCurrentAccount()).openByUserName(CHANNEL_USERNAME, fragment, 1);
        });

        builder.setNegativeButton(LocaleController.getString("NothingChannelLater", R.string.NothingChannelLater), (dialog, which) -> {
            dialog.dismiss();
        });

        AlertDialog dialog = builder.create();
        dialog.setCanceledOnTouchOutside(true);
        fragment.showDialog(dialog);
    }
}
