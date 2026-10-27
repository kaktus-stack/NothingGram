package org.telegram.nothing.convenience;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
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
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Controller for the NothingGram Auto-Responder engine.
 * Listens to incoming messages across all active accounts and automatically
 * replies when user-configured rules, status, filters, and cooldowns are met.
 */
public class NothingAutoResponderController implements NotificationCenter.NotificationCenterDelegate {

    private static volatile NothingAutoResponderController instance;

    // Cooldown trackers per dialog
    private final ConcurrentHashMap<Long, Long> lastReplyTimes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> lastSelfSentTimes = new ConcurrentHashMap<>();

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
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            NotificationCenter.getInstance(i).addObserver(this, NotificationCenter.didReceiveNewMessages);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.didReceiveNewMessages) {
            if (!NothingConvenienceConfig.isAutoResponderEnabled()) {
                return;
            }
            if (args == null || args.length < 2) {
                return;
            }

            long dialogId = (Long) args[0];
            Object messagesObj = args[1];
            if (!(messagesObj instanceof ArrayList)) {
                return;
            }
            @SuppressWarnings("unchecked")
            ArrayList<MessageObject> messages = (ArrayList<MessageObject>) messagesObj;

            Boolean scheduled = args.length > 2 && args[2] instanceof Boolean ? (Boolean) args[2] : false;
            if (scheduled) {
                return;
            }

            if (messages.isEmpty()) {
                return;
            }

            for (int i = 0; i < messages.size(); i++) {
                MessageObject msg = messages.get(i);
                if (msg == null) continue;

                // When user manually sends a message to this chat, record timestamp and reset cooldown
                if (msg.isOutOwner()) {
                    lastSelfSentTimes.put(dialogId, System.currentTimeMillis());
                    lastReplyTimes.remove(dialogId);
                    continue;
                }

                // Process incoming message
                processIncomingMessage(account, dialogId, msg);
            }
        }
    }

    private void processIncomingMessage(int account, long dialogId, MessageObject msg) {
        try {
            // 1. Skip service messages
            if (msg.messageOwner == null || (msg.messageOwner.action != null && !(msg.messageOwner.action instanceof TLRPC.TL_messageActionEmpty))) {
                return;
            }

            // 2. Skip Saved Messages
            long currentUserId = UserConfig.getInstance(account).getClientUserId();
            if (dialogId == currentUserId || msg.getSenderId() == currentUserId) {
                return;
            }

            // 3. Only private chats check
            if (NothingConvenienceConfig.isOnlyPrivateChats()) {
                if (!DialogObject.isUserDialog(dialogId) || dialogId < 0) {
                    return;
                }
            }

            // 4. Resolve sender user
            TLRPC.User user = MessagesController.getInstance(account).getUser(dialogId);
            if (user == null) {
                user = MessagesController.getInstance(account).getUser(msg.getSenderId());
            }

            // Skip Telegram service notifications (777000) and support
            if (dialogId == 777000 || (user != null && (user.id == 777000 || MessagesController.isSupportUser(user)))) {
                return;
            }

            // Skip bots
            if (user != null && user.bot && NothingConvenienceConfig.isIgnoreBots()) {
                return;
            }

            // Blacklist check
            if (NothingConvenienceConfig.isBlacklisted(dialogId) || (user != null && NothingConvenienceConfig.isBlacklisted(user.id))) {
                return;
            }

            // Whitelist-only check
            if (NothingConvenienceConfig.isWhitelistOnly()) {
                boolean whitelisted = NothingConvenienceConfig.isWhitelisted(dialogId) || (user != null && NothingConvenienceConfig.isWhitelisted(user.id));
                if (!whitelisted) {
                    return;
                }
            }

            // Target filter: Everyone, Contacts only, Non-contacts only
            int targetFilter = NothingConvenienceConfig.getTargetFilter();
            if (targetFilter == NothingConvenienceConfig.TARGET_CONTACTS_ONLY) {
                if (user == null || !user.contact) {
                    return;
                }
            } else if (targetFilter == NothingConvenienceConfig.TARGET_NON_CONTACTS) {
                if (user != null && user.contact) {
                    return;
                }
            }

            // Muted check
            if (NothingConvenienceConfig.isIgnoreMuted()) {
                if (MessagesController.getInstance(account).isDialogMuted(dialogId, 0)) {
                    return;
                }
            }

            // 5. Trigger conditions (When I'm away, Always, When peer offline)
            int trigger = NothingConvenienceConfig.getTriggerCondition();
            if (trigger == NothingConvenienceConfig.TRIGGER_WHEN_AWAY) {
                boolean screenOn = ApplicationLoader.isScreenOn;
                boolean appPaused = ApplicationLoader.mainInterfacePaused;
                boolean isLookingAtChat = isUserViewingChat(dialogId);
                // If user is currently looking at this active chat with screen ON, we are not away
                if (screenOn && !appPaused && isLookingAtChat) {
                    return;
                }
            } else if (trigger == NothingConvenienceConfig.TRIGGER_PEER_OFFLINE) {
                boolean peerOnline = user != null && user.status instanceof TLRPC.TL_userStatusOnline;
                if (peerOnline) {
                    return;
                }
            }

            // 6. Anti-spam & Cooldown check
            long now = System.currentTimeMillis();
            Long lastReply = lastReplyTimes.get(dialogId);
            int cooldownMode = NothingConvenienceConfig.getCooldownMode();

            if (cooldownMode == NothingConvenienceConfig.COOLDOWN_ONCE_PER_SESSION) {
                // If we replied already and have NOT sent any manual message since, skip
                if (lastReply != null) {
                    Long lastSelf = lastSelfSentTimes.get(dialogId);
                    if (lastSelf == null || lastSelf <= lastReply) {
                        return;
                    }
                }
            } else if (cooldownMode != NothingConvenienceConfig.COOLDOWN_EVERY_MESSAGE) {
                long cooldownMs = NothingConvenienceConfig.getCooldownMillis();
                if (lastReply != null && now - lastReply < cooldownMs) {
                    return;
                }
            }

            // Mark reply timestamp immediately
            lastReplyTimes.put(dialogId, now);

            // 7. Format message text with dynamic variables
            String template = NothingConvenienceConfig.getAutoReplyText();
            if (template == null || template.isEmpty()) {
                return;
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

            // 8. Send with natural delay
            int delaySeconds = NothingConvenienceConfig.getDelaySeconds();
            boolean replyAsQuote = NothingConvenienceConfig.isReplyAsQuote();

            if (delaySeconds <= 0) {
                dispatchAutoReply(account, dialogId, formattedMessage, replyAsQuote ? msg : null);
            } else {
                AndroidUtilities.runOnUIThread(() -> {
                    dispatchAutoReply(account, dialogId, formattedMessage, replyAsQuote ? msg : null);
                }, delaySeconds * 1000L);
            }

        } catch (Throwable t) {
            FileLog.e("NothingGram: AutoResponder process error", t);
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
        try {
            SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(text, dialogId);
            if (replyToMsg != null) {
                params.replyToMsg = replyToMsg;
            }
            SendMessagesHelper.getInstance(account).sendMessage(params);
        } catch (Throwable t) {
            FileLog.e("NothingGram: Failed to send auto reply", t);
        }
    }
}
