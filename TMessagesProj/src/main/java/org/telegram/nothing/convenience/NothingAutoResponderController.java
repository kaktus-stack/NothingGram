package org.telegram.nothing.convenience;

import android.util.Log;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.LaunchActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Controller for the NothingGram Auto-Responder engine.
 * Listens to incoming messages across all active accounts and automatically
 * replies when user-configured rules, status, filters, and cooldowns are met.
 */
public class NothingAutoResponderController implements NotificationCenter.NotificationCenterDelegate {

    private static final String TAG = "NothingAutoResponder";
    private static volatile NothingAutoResponderController instance;

    // Cooldown trackers per dialog
    private final ConcurrentHashMap<Long, Long> lastReplyTimes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> lastSelfSentTimes = new ConcurrentHashMap<>();

    // Keep track of highest processed message ID per dialog to prevent duplicate auto-replies
    private final ConcurrentHashMap<Long, Integer> lastProcessedMsgIds = new ConcurrentHashMap<>();

    private boolean initialized = false;

    public static NothingAutoResponderController getInstance() {
        if (instance == null) {
            synchronized (NothingAutoResponderController.class) {
                if (instance == null) {
                    instance = new NothingAutoResponderController();
                }
            }
        }
        return instance;
    }

    public void init() {
        if (initialized) return;
        initialized = true;
        Log.d(TAG, "Initializing NothingAutoResponderController...");
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            NotificationCenter.getInstance(i).addObserver(this, NotificationCenter.didReceiveNewMessages);
        }
    }

    /**
     * Direct entry-point called from NotificationsController.processNewMessages on every incoming batch
     * (foreground, background, screen off, push ping, FCM push, etc.)
     */
    public void onNewMessages(List<MessageObject> messages, int account) {
        if (!NothingConvenienceConfig.isAutoResponderEnabled()) {
            return;
        }
        if (messages == null || messages.isEmpty()) {
            return;
        }

        for (int i = 0; i < messages.size(); i++) {
            MessageObject msg = messages.get(i);
            if (msg == null) continue;

            long dialogId = msg.getDialogId();

            // When user sends a message manually to this dialog, reset the auto-reply cooldown session
            if (msg.isOutOwner() || msg.isOut()) {
                lastSelfSentTimes.put(dialogId, System.currentTimeMillis());
                lastReplyTimes.remove(dialogId);
                continue;
            }

            // Deduplicate: ignore already processed incoming message IDs
            int msgId = msg.getId();
            if (msgId > 0) {
                Integer lastId = lastProcessedMsgIds.get(dialogId);
                if (lastId != null && msgId <= lastId) {
                    continue;
                }
                lastProcessedMsgIds.put(dialogId, msgId);
            }

            processIncomingMessage(account, dialogId, msg);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.didReceiveNewMessages) {
            if (!NothingConvenienceConfig.isAutoResponderEnabled() || args == null || args.length < 2) {
                return;
            }
            Boolean scheduled = args.length > 2 && args[2] instanceof Boolean ? (Boolean) args[2] : false;
            if (scheduled) {
                return;
            }
            Object messagesObj = args[1];
            if (messagesObj instanceof ArrayList) {
                @SuppressWarnings("unchecked")
                ArrayList<MessageObject> messages = (ArrayList<MessageObject>) messagesObj;
                onNewMessages(messages, account);
            }
        }
    }

    private void processIncomingMessage(int account, long dialogId, MessageObject msg) {
        try {
            // 1. Skip service messages
            if (msg.messageOwner == null || (msg.messageOwner.action != null && !(msg.messageOwner.action instanceof TLRPC.TL_messageActionEmpty))) {
                Log.d(TAG, "Skip: service message action for dialog " + dialogId);
                return;
            }

            // 2. Skip old historical messages (older than 5 minutes)
            int nowSec = ConnectionsManager.getInstance(account).getCurrentTime();
            if (msg.messageOwner.date > 0 && Math.abs(nowSec - msg.messageOwner.date) > 300) {
                Log.d(TAG, "Skip: message too old (date=" + msg.messageOwner.date + ", now=" + nowSec + ")");
                return;
            }

            // 3. Skip Saved Messages
            long currentUserId = UserConfig.getInstance(account).getClientUserId();
            if (dialogId == currentUserId || msg.getSenderId() == currentUserId) {
                Log.d(TAG, "Skip: saved messages");
                return;
            }

            // 4. Only private chats check
            if (NothingConvenienceConfig.isOnlyPrivateChats()) {
                if (!DialogObject.isUserDialog(dialogId) || dialogId < 0) {
                    Log.d(TAG, "Skip: not a private 1-on-1 chat (dialogId=" + dialogId + ")");
                    return;
                }
            }

            // 5. Resolve sender user
            TLRPC.User user = MessagesController.getInstance(account).getUser(dialogId);
            if (user == null) {
                user = MessagesController.getInstance(account).getUser(msg.getSenderId());
            }
            if (user == null) {
                user = MessagesStorage.getInstance(account).getUserSync(dialogId);
            }

            // Skip Telegram service notifications (777000) and official support
            if (dialogId == 777000 || (user != null && (user.id == 777000 || MessagesController.isSupportUser(user)))) {
                Log.d(TAG, "Skip: telegram service/support");
                return;
            }

            // Skip bots
            if (user != null && user.bot && NothingConvenienceConfig.isIgnoreBots()) {
                Log.d(TAG, "Skip: sender is a bot");
                return;
            }

            // Blacklist check
            if (NothingConvenienceConfig.isBlacklisted(dialogId) || (user != null && NothingConvenienceConfig.isBlacklisted(user.id))) {
                Log.d(TAG, "Skip: user/dialog is in blacklist");
                return;
            }

            // Whitelist-only check
            if (NothingConvenienceConfig.isWhitelistOnly()) {
                boolean whitelisted = NothingConvenienceConfig.isWhitelisted(dialogId) || (user != null && NothingConvenienceConfig.isWhitelisted(user.id));
                if (!whitelisted) {
                    Log.d(TAG, "Skip: whitelist-only mode and dialog not in whitelist");
                    return;
                }
            }

            // Target filter: Everyone, Contacts only, Non-contacts only
            int targetFilter = NothingConvenienceConfig.getTargetFilter();
            if (targetFilter == NothingConvenienceConfig.TARGET_CONTACTS_ONLY) {
                if (user == null || !user.contact) {
                    Log.d(TAG, "Skip: contacts-only filter active and sender is not contact");
                    return;
                }
            } else if (targetFilter == NothingConvenienceConfig.TARGET_NON_CONTACTS) {
                if (user != null && user.contact) {
                    Log.d(TAG, "Skip: non-contacts-only filter active and sender is contact");
                    return;
                }
            }

            // Muted check
            if (NothingConvenienceConfig.isIgnoreMuted()) {
                if (MessagesController.getInstance(account).isDialogMuted(dialogId, 0)) {
                    Log.d(TAG, "Skip: dialog is muted");
                    return;
                }
            }

            // 6. Trigger conditions (When I'm away, Always, When peer offline)
            int trigger = NothingConvenienceConfig.getTriggerCondition();
            if (trigger == NothingConvenienceConfig.TRIGGER_WHEN_AWAY) {
                boolean screenOn = ApplicationLoader.isScreenOn;
                boolean appPaused = ApplicationLoader.mainInterfacePaused;
                // Whenever the user has screen on and NothingGram open in foreground, they are NOT away.
                if (screenOn && !appPaused) {
                    Log.d(TAG, "Skip: user is currently active/online in app (screenOn=" + screenOn + ", appPaused=" + appPaused + ")");
                    return;
                }
            } else if (trigger == NothingConvenienceConfig.TRIGGER_PEER_OFFLINE) {
                boolean peerOnline = false;
                if (user != null) {
                    int curTime = ConnectionsManager.getInstance(account).getCurrentTime();
                    if (user.status instanceof TLRPC.TL_userStatusOnline && user.status.expires > curTime) {
                        peerOnline = true;
                    } else if (user.status != null && user.status.expires <= 0) {
                        Integer privacyTs = MessagesController.getInstance(account).onlinePrivacy.get(user.id);
                        peerOnline = privacyTs != null && privacyTs >= curTime - 30;
                    }
                }
                if (peerOnline) {
                    Log.d(TAG, "Skip: peer is currently online");
                    return;
                }
            }

            // 7. Anti-spam & Cooldown check
            long now = System.currentTimeMillis();
            Long lastReply = lastReplyTimes.get(dialogId);
            int cooldownMode = NothingConvenienceConfig.getCooldownMode();

            if (cooldownMode == NothingConvenienceConfig.COOLDOWN_ONCE_PER_SESSION) {
                // If we replied already and have NOT sent any manual message since, skip
                if (lastReply != null) {
                    Long lastSelf = lastSelfSentTimes.get(dialogId);
                    if (lastSelf == null || lastSelf <= lastReply) {
                        Log.d(TAG, "Skip: auto-reply already sent in this conversation session for dialog " + dialogId);
                        return;
                    }
                }
            } else if (cooldownMode != NothingConvenienceConfig.COOLDOWN_EVERY_MESSAGE) {
                long cooldownMs = NothingConvenienceConfig.getCooldownMillis();
                if (lastReply != null && now - lastReply < cooldownMs) {
                    Log.d(TAG, "Skip: cooldown active for dialog " + dialogId + " (" + (now - lastReply) + "ms < " + cooldownMs + "ms)");
                    return;
                }
            }

            // Record reply timestamp immediately to guard against rapid successive messages
            lastReplyTimes.put(dialogId, now);

            // 8. Format message text with dynamic variables
            String template = NothingConvenienceConfig.getAutoReplyText();
            if (template == null || template.trim().isEmpty()) {
                template = "Привет! Сейчас я не на связи, отвечу позже.";
            }

            String firstName = user != null ? UserObject.getFirstName(user) : "";
            SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
            SimpleDateFormat dateFormat = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
            String curTime = timeFormat.format(new Date());
            String curDate = dateFormat.format(new Date());

            String formattedMessage = template
                    .replace("{name}", firstName)
                    .replace("{time}", curTime)
                    .replace("{date}", curDate);

            // 9. Send with natural delay
            int delaySeconds = NothingConvenienceConfig.getDelaySeconds();
            boolean replyAsQuote = NothingConvenienceConfig.isReplyAsQuote();
            MessageObject quoteMsg = replyAsQuote ? msg : null;

            Log.d(TAG, "Queueing auto-reply to dialog " + dialogId + " with delay " + delaySeconds + "s: " + formattedMessage);

            if (delaySeconds <= 0) {
                dispatchAutoReply(account, dialogId, formattedMessage, quoteMsg);
            } else {
                AndroidUtilities.runOnUIThread(() -> {
                    dispatchAutoReply(account, dialogId, formattedMessage, quoteMsg);
                }, delaySeconds * 1000L);
            }

        } catch (Throwable t) {
            FileLog.e("NothingGram: AutoResponder process error", t);
            Log.e(TAG, "AutoResponder process error", t);
        }
    }

    private boolean isUserViewingChat(long dialogId) {
        try {
            BaseFragment fragment = LaunchActivity.getLastFragment();
            if (fragment instanceof ChatActivity) {
                return ((ChatActivity) fragment).getDialogId() == dialogId;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void dispatchAutoReply(int account, long dialogId, String text, MessageObject replyToMsg) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                Log.d(TAG, "dispatchAutoReply executing for dialog " + dialogId + " [account " + account + "]");
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        text,
                        dialogId,
                        replyToMsg,
                        null,
                        null,
                        true,
                        null,
                        null,
                        null,
                        true,
                        0,
                        0,
                        null,
                        false
                );
                SendMessagesHelper.getInstance(account).sendMessage(params);
                Log.i(TAG, "Auto-reply successfully dispatched to SendMessagesHelper for dialog " + dialogId);
            } catch (Throwable t) {
                FileLog.e("NothingGram: Failed to send auto reply", t);
                Log.e(TAG, "Failed to send auto reply", t);
            }
        });
    }
}
