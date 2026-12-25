package org.telegram.nothing.convenience;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.Set;

/**
 * NothingGram "Удобство" (Convenience & Smart Automation) Screen.
 * Contains:
 * - Smart Auto-Responder (configurable trigger, auto-reply text with variables,
 *   cooldown, natural typing delay, whitelist/blacklist, contact filters, quote-reply).
 */
public class NothingConvenienceActivity extends BaseFragment {

    private TextCheckCell autoResponderToggle;
    private TextCell replyTextCell;
    private TextCell triggerConditionCell;
    private TextCheckCell replyAsQuoteCell;
    private TextCell delayCell;

    private TextCell targetFilterCell;
    private TextCheckCell onlyPrivateCell;
    private TextCheckCell ignoreBotsCell;
    private TextCheckCell ignoreMutedCell;

    private TextCell cooldownCell;
    private TextCell whitelistCell;
    private TextCell blacklistCell;
    private TextCheckCell whitelistOnlyCell;

    private TextView triggerDescView;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("[ NOTHING ] CONVENIENCE", "[ NOTHING ] УДОБСТВО"));
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingTheme.bg());
        scrollView.setVerticalScrollBarEnabled(false);
        org.telegram.nothing.visuals.NothingMotionBlurController.attachScrollView(scrollView);

        LinearLayout contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(40));

        int cornerRadius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());

        // ==========================================
        // 1. АВТООТВЕТЧИК
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("AUTO-RESPONDER", "АВТООТВЕТЧИК")));

        LinearLayout mainCard = new LinearLayout(context);
        mainCard.setOrientation(LinearLayout.VERTICAL);
        mainCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));

        // Toggle
        autoResponderToggle = new TextCheckCell(context);
        autoResponderToggle.setBackgroundColor(0x00000000);
        autoResponderToggle.setTextAndCheck(NothingLocale.tr("Enable auto-responder", "Включить автоответчик"), NothingConvenienceConfig.isAutoResponderEnabled(), true);
        autoResponderToggle.setOnClickListener(v -> {
            boolean newVal = !NothingConvenienceConfig.isAutoResponderEnabled();
            NothingConvenienceConfig.setAutoResponderEnabled(newVal);
            autoResponderToggle.setChecked(newVal);
            BulletinFactory.of(this).createSimpleBulletin(
                    R.drawable.deproko_baseline_send_24,
                    NothingLocale.tr(newVal ? "Auto-responder enabled" : "Auto-responder disabled", newVal ? "Автоответчик включен" : "Автоответчик выключен")
            ).show();
        });
        mainCard.addView(autoResponderToggle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Reply text editor
        replyTextCell = new TextCell(context);
        replyTextCell.setBackgroundColor(0x00000000);
        updateReplyTextCell();
        replyTextCell.setOnClickListener(v -> showTextEditDialog(context));
        mainCard.addView(replyTextCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(mainCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView textDesc = new TextView(context);
        textDesc.setText(NothingLocale.tr("Supported variables: {name} — sender name, {time} — current time (19:30), {date} — current date.", "В тексте ответа доступны переменные: {name} — имя собеседника, {time} — текущее время (19:30), {date} — текущая дата."));
        textDesc.setTextColor(NothingTheme.textMuted());
        textDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        textDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(textDesc);

        // ==========================================
        // 2. УСЛОВИЯ ОТВЕТА
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("RESPONSE CONDITIONS", "УСЛОВИЯ ОТВЕТА")));

        LinearLayout triggerCard = new LinearLayout(context);
        triggerCard.setOrientation(LinearLayout.VERTICAL);
        triggerCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));

        int currentTrigger = NothingConvenienceConfig.getTriggerCondition();
        String[] triggerTitles = NothingConvenienceConfig.getTriggerTitles();
        String[] triggerDescriptions = NothingConvenienceConfig.getTriggerDescriptions();
        TextView pillHeader = new TextView(context);
        pillHeader.setText(NothingLocale.tr("WHEN TO SEND: ", "КОГДА ОТПРАВЛЯТЬ: ") + triggerTitles[currentTrigger].toUpperCase(java.util.Locale.ROOT));
        pillHeader.setTextColor(NothingTheme.textMuted());
        pillHeader.setTypeface(NothingTheme.getNdotFont());
        pillHeader.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        pillHeader.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(14), AndroidUtilities.dp(18), AndroidUtilities.dp(4));
        triggerCard.addView(pillHeader);

        // Segmented pill selector
        View pillSelector = createSegmentedPillSelector(
                context,
                triggerTitles,
                currentTrigger,
                index -> {
                    NothingConvenienceConfig.setTriggerCondition(index);
                    pillHeader.setText(NothingLocale.tr("WHEN TO SEND: ", "КОГДА ОТПРАВЛЯТЬ: ") + triggerTitles[index].toUpperCase(java.util.Locale.ROOT));
                    if (triggerDescView != null) {
                        triggerDescView.setText(triggerDescriptions[index]);
                    }
                }
        );
        triggerCard.addView(pillSelector);

        triggerDescView = new TextView(context);
        triggerDescView.setText(triggerDescriptions[currentTrigger]);
        triggerDescView.setTextColor(NothingTheme.textMuted());
        triggerDescView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        triggerDescView.setPadding(AndroidUtilities.dp(18), 0, AndroidUtilities.dp(18), AndroidUtilities.dp(12));
        triggerCard.addView(triggerDescView);

        // Reply as quote toggle
        replyAsQuoteCell = new TextCheckCell(context);
        replyAsQuoteCell.setBackgroundColor(0x00000000);
        replyAsQuoteCell.setTextAndCheck(NothingLocale.tr("Reply as quote", "Отвечать цитатой"), NothingConvenienceConfig.isReplyAsQuote(), false);
        replyAsQuoteCell.setOnClickListener(v -> {
            boolean newVal = !NothingConvenienceConfig.isReplyAsQuote();
            NothingConvenienceConfig.setReplyAsQuote(newVal);
            replyAsQuoteCell.setChecked(newVal);
        });
        triggerCard.addView(replyAsQuoteCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Delay before reply
        delayCell = new TextCell(context);
        delayCell.setBackgroundColor(0x00000000);
        updateDelayCell();
        delayCell.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(NothingLocale.tr("Delay before reply", "Задержка перед ответом"));
            builder.setItems(NothingConvenienceConfig.getDelayTitles(), (dialog, which) -> {
                NothingConvenienceConfig.setDelaySeconds(NothingConvenienceConfig.DELAY_VALUES[which]);
                updateDelayCell();
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(builder.create());
        });
        triggerCard.addView(delayCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(triggerCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        // ==========================================
        // 3. КОМУ ОТВЕЧАТЬ
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("TARGET CHATS", "КОМУ ОТВЕЧАТЬ")));

        LinearLayout targetCard = new LinearLayout(context);
        targetCard.setOrientation(LinearLayout.VERTICAL);
        targetCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));

        // Target filter (Everyone / Contacts / Non-contacts)
        targetFilterCell = new TextCell(context);
        targetFilterCell.setBackgroundColor(0x00000000);
        updateTargetFilterCell();
        targetFilterCell.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(NothingLocale.tr("Target chats filter", "Фильтр собеседников"));
            builder.setItems(NothingConvenienceConfig.getTargetTitles(), (dialog, which) -> {
                NothingConvenienceConfig.setTargetFilter(which);
                updateTargetFilterCell();
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(builder.create());
        });
        targetCard.addView(targetFilterCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Only private chats
        onlyPrivateCell = new TextCheckCell(context);
        onlyPrivateCell.setBackgroundColor(0x00000000);
        onlyPrivateCell.setTextAndCheck(NothingLocale.tr("Only private chats", "Только личные сообщения"), NothingConvenienceConfig.isOnlyPrivateChats(), true);
        onlyPrivateCell.setOnClickListener(v -> {
            boolean newVal = !NothingConvenienceConfig.isOnlyPrivateChats();
            NothingConvenienceConfig.setOnlyPrivateChats(newVal);
            onlyPrivateCell.setChecked(newVal);
        });
        targetCard.addView(onlyPrivateCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Ignore bots
        ignoreBotsCell = new TextCheckCell(context);
        ignoreBotsCell.setBackgroundColor(0x00000000);
        ignoreBotsCell.setTextAndCheck(NothingLocale.tr("Ignore bots", "Игнорировать ботов"), NothingConvenienceConfig.isIgnoreBots(), true);
        ignoreBotsCell.setOnClickListener(v -> {
            boolean newVal = !NothingConvenienceConfig.isIgnoreBots();
            NothingConvenienceConfig.setIgnoreBots(newVal);
            ignoreBotsCell.setChecked(newVal);
        });
        targetCard.addView(ignoreBotsCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Ignore muted
        ignoreMutedCell = new TextCheckCell(context);
        ignoreMutedCell.setBackgroundColor(0x00000000);
        ignoreMutedCell.setTextAndCheck(NothingLocale.tr("Ignore muted chats", "Игнорировать чаты без звука"), NothingConvenienceConfig.isIgnoreMuted(), false);
        ignoreMutedCell.setOnClickListener(v -> {
            boolean newVal = !NothingConvenienceConfig.isIgnoreMuted();
            NothingConvenienceConfig.setIgnoreMuted(newVal);
            ignoreMutedCell.setChecked(newVal);
        });
        targetCard.addView(ignoreMutedCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(targetCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        // ==========================================
        // 4. СПИСКИ И ЧАСТОТА
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("LISTS & FREQUENCY", "СПИСКИ И ЧАСТОТА")));

        LinearLayout listsCard = new LinearLayout(context);
        listsCard.setOrientation(LinearLayout.VERTICAL);
        listsCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));

        // Cooldown
        cooldownCell = new TextCell(context);
        cooldownCell.setBackgroundColor(0x00000000);
        updateCooldownCell();
        cooldownCell.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(NothingLocale.tr("Reply frequency (cooldown)", "Частота ответа (кулдаун)"));
            builder.setItems(NothingConvenienceConfig.getCooldownTitles(), (dialog, which) -> {
                NothingConvenienceConfig.setCooldownMode(which);
                updateCooldownCell();
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(builder.create());
        });
        listsCard.addView(cooldownCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Whitelist
        whitelistCell = new TextCell(context);
        whitelistCell.setBackgroundColor(0x00000000);
        updateWhitelistCell();
        whitelistCell.setOnClickListener(v -> showListManagerDialog(context, true));
        listsCard.addView(whitelistCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Whitelist only toggle
        whitelistOnlyCell = new TextCheckCell(context);
        whitelistOnlyCell.setBackgroundColor(0x00000000);
        whitelistOnlyCell.setTextAndCheck(NothingLocale.tr("Reply only to whitelist", "Отвечать только белому списку"), NothingConvenienceConfig.isWhitelistOnly(), true);
        whitelistOnlyCell.setOnClickListener(v -> {
            boolean newVal = !NothingConvenienceConfig.isWhitelistOnly();
            NothingConvenienceConfig.setWhitelistOnly(newVal);
            whitelistOnlyCell.setChecked(newVal);
        });
        listsCard.addView(whitelistOnlyCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Blacklist
        blacklistCell = new TextCell(context);
        blacklistCell.setBackgroundColor(0x00000000);
        updateBlacklistCell();
        blacklistCell.setOnClickListener(v -> showListManagerDialog(context, false));
        listsCard.addView(blacklistCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(listsCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        scrollView.addView(contentLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        fragmentView = scrollView;
        return fragmentView;
    }

    private void updateReplyTextCell() {
        String text = NothingConvenienceConfig.getAutoReplyText();
        if (text.length() > 30) {
            text = text.substring(0, 30) + "...";
        }
        replyTextCell.setTextAndValueAndIcon(NothingLocale.tr("Reply text", "Текст ответа"), text, R.drawable.deproko_baseline_send_24, true);
    }

    private void updateDelayCell() {
        int delay = NothingConvenienceConfig.getDelaySeconds();
        String title = delay == 0 ? NothingLocale.tr("No delay", "Без задержки") : delay + (NothingLocale.isRussian() ? " сек" : " sec");
        delayCell.setTextAndValue(NothingLocale.tr("Delay before reply", "Задержка перед ответом"), title, true);
    }

    private void updateTargetFilterCell() {
        int filter = NothingConvenienceConfig.getTargetFilter();
        targetFilterCell.setTextAndValue(NothingLocale.tr("Target chats", "Собеседники"), NothingConvenienceConfig.getTargetTitles()[filter], true);
    }

    private void updateCooldownCell() {
        int mode = NothingConvenienceConfig.getCooldownMode();
        cooldownCell.setTextAndValue(NothingLocale.tr("Reply frequency", "Частота ответа"), NothingConvenienceConfig.getCooldownTitles()[mode], true);
    }

    private void updateWhitelistCell() {
        int count = NothingConvenienceConfig.getWhitelist().size();
        whitelistCell.setTextAndValue(NothingLocale.tr("Whitelist", "Белый список"), count == 0 ? NothingLocale.tr("Empty", "Пусто") : count + (NothingLocale.isRussian() ? " польз." : " users"), true);
    }

    private void updateBlacklistCell() {
        int count = NothingConvenienceConfig.getBlacklist().size();
        blacklistCell.setTextAndValue(NothingLocale.tr("Blacklist", "Черный список"), count == 0 ? NothingLocale.tr("Empty", "Пусто") : count + (NothingLocale.isRussian() ? " польз." : " users"), true);
    }

    private void showTextEditDialog(Context context) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(NothingLocale.tr("Auto-reply text", "Текст автоответа"));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(10));

        final EditText editText = new EditText(context);
        editText.setText(NothingConvenienceConfig.getAutoReplyText());
        editText.setTextColor(NothingTheme.textPrimary());
        editText.setHintTextColor(NothingTheme.textMuted());
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setMinLines(3);
        editText.setMaxLines(8);
        editText.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), NothingTheme.pillBg()));
        editText.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        TextView hint = new TextView(context);
        hint.setText(NothingLocale.tr("Variables: {name} — name, {time} — time, {date} — date.", "Переменные: {name} — имя, {time} — время, {date} — дата."));
        hint.setTextColor(NothingTheme.textMuted());
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        container.addView(hint);

        builder.setView(container);
        builder.setPositiveButton(NothingLocale.tr("Save", "Сохранить"), (dialog, which) -> {
            String newText = editText.getText().toString();
            if (!TextUtils.isEmpty(newText.trim())) {
                NothingConvenienceConfig.setAutoReplyText(newText);
                updateReplyTextCell();
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_check, NothingLocale.tr("Reply text updated", "Текст ответа обновлен")).show();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showListManagerDialog(Context context, boolean isWhite) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        String listTitle = isWhite ? NothingLocale.tr("Whitelist", "Белый список") : NothingLocale.tr("Blacklist", "Черный список");
        builder.setTitle(listTitle);

        Set<String> list = isWhite ? NothingConvenienceConfig.getWhitelist() : NothingConvenienceConfig.getBlacklist();
        ArrayList<String> items = new ArrayList<>();
        items.add(NothingLocale.tr("+ Add user by ID", "+ Добавить пользователя (ID)"));

        for (String idStr : list) {
            String name = idStr;
            try {
                long uid = Long.parseLong(idStr);
                TLRPC.User u = MessagesController.getInstance(currentAccount).getUser(uid);
                if (u != null) {
                    name = org.telegram.messenger.UserObject.getUserName(u) + " (" + uid + ")";
                }
            } catch (Throwable ignored) {
            }
            items.add(NothingLocale.tr("Remove: ", "Удалить: ") + name);
        }

        if (!list.isEmpty()) {
            items.add(NothingLocale.tr("Clear entire list", "Очистить весь список"));
        }

        builder.setItems(items.toArray(new String[0]), (dialog, which) -> {
            if (which == 0) {
                // Add user prompt
                showAddUserPrompt(context, isWhite);
            } else if (!list.isEmpty() && which == items.size() - 1) {
                // Clear all
                if (isWhite) {
                    NothingConvenienceConfig.clearWhitelist();
                    updateWhitelistCell();
                } else {
                    NothingConvenienceConfig.clearBlacklist();
                    updateBlacklistCell();
                }
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, listTitle + " очищен").show();
            } else {
                // Delete selected
                int removeIndex = which - 1;
                int k = 0;
                for (String idStr : list) {
                    if (k == removeIndex) {
                        try {
                            long uid = Long.parseLong(idStr);
                            if (isWhite) {
                                NothingConvenienceConfig.removeFromWhitelist(uid);
                                updateWhitelistCell();
                            } else {
                                NothingConvenienceConfig.removeFromBlacklist(uid);
                                updateBlacklistCell();
                            }
                            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, "Удалено из списка").show();
                        } catch (Throwable ignored) {
                        }
                        break;
                    }
                    k++;
                }
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        showDialog(builder.create());
    }

    private void showAddUserPrompt(Context context, boolean isWhite) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Добавить ID пользователя");

        final EditText editText = new EditText(context);
        editText.setHint("Введите Telegram ID (число)");
        editText.setInputType(InputType.TYPE_CLASS_NUMBER);
        editText.setTextColor(NothingTheme.textPrimary());
        editText.setHintTextColor(NothingTheme.textMuted());
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), NothingTheme.pillBg()));
        editText.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        FrameLayout frame = new FrameLayout(context);
        frame.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(10));
        frame.addView(editText);

        builder.setView(frame);
        builder.setPositiveButton("Добавить", (dialog, which) -> {
            String str = editText.getText().toString().trim();
            try {
                long uid = Long.parseLong(str);
                if (isWhite) {
                    NothingConvenienceConfig.addToWhitelist(uid);
                    updateWhitelistCell();
                } else {
                    NothingConvenienceConfig.addToBlacklist(uid);
                    updateBlacklistCell();
                }
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_check, "Пользователь добавлен").show();
            } catch (Exception e) {
                Toast.makeText(context, "Неверный ID пользователя", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private interface OnPillSelectedListener {
        void onSelected(int index);
    }

    private View createSegmentedPillSelector(Context context, String[] items, int selectedIndex, OnPillSelectedListener listener) {
        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hsv.setClipToPadding(false);
        hsv.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(6), AndroidUtilities.dp(16), AndroidUtilities.dp(10));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);

        final View[] pills = new View[items.length];
        final TextView[] textViews = new TextView[items.length];
        final int[] currentIndex = new int[]{selectedIndex};

        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            FrameLayout pill = new FrameLayout(context);
            pill.setClickable(true);
            pill.setFocusable(true);

            TextView tv = new TextView(context);
            tv.setText(items[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            tv.setTypeface(NothingTheme.getNdotFont());
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(8));

            pill.addView(tv, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

            pill.setOnClickListener(v -> {
                if (currentIndex[0] == idx) return;
                currentIndex[0] = idx;
                for (int k = 0; k < items.length; k++) {
                    updatePillStyle(pills[k], textViews[k], k == idx);
                }
                listener.onSelected(idx);
            });

            pills[i] = pill;
            textViews[i] = tv;
            updatePillStyle(pill, tv, i == selectedIndex);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) lp.leftMargin = AndroidUtilities.dp(8);
            container.addView(pill, lp);
        }

        hsv.addView(container);
        return hsv;
    }

    private void updatePillStyle(View pill, TextView tv, boolean selected) {
        int r = AndroidUtilities.dp(20);
        if (selected) {
            pill.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_NOTHING_RED));
            tv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        } else {
            pill.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.pillBg()));
            tv.setTextColor(NothingTheme.textMuted());
        }
    }

    private TextView createSectionHeader(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(8), AndroidUtilities.dp(18), AndroidUtilities.dp(6));
        return tv;
    }
}
