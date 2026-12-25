package org.telegram.nothing.security;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingSwitch;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.settings.GhostModeActivity;

/**
 * Privacy 2.0 quick controller UI for NothingGram:
 * - Granular Ghost Mode switches (including read-only-on-reply)
 * - Peek & Pop safety config
 * - Local Hidden Vault with PIN protection
 */
public final class NothingPrivacyHelper {

    private NothingPrivacyHelper() {
    }

    public static void showPrivacyQuickSheet(BaseFragment fragment, Runnable onStateChanged) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Activity activity = fragment.getParentActivity();
        Theme.ResourcesProvider rp = fragment.getResourceProvider();

        BottomSheet sheet = new BottomSheet(activity, false, rp);
        sheet.setApplyBottomPadding(true);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(16));
        root.setBackgroundColor(NothingTheme.bg());

        // Header
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), dp(2), dp(4), dp(12));

        View redDot = new View(activity);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(NekoConfig.isGhostModeActive() ? NothingTheme.COLOR_NOTHING_RED : 0xFF555558);
        redDot.setBackground(dotBg);
        header.addView(redDot, LayoutHelper.createLinear(10, 10, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        TextView title = new TextView(activity);
        title.setText(NothingLocale.tr("[ PRIVACY 2.0 // STEALTH ]", "[ PRIVACY 2.0 // СТЕЛС ]"));
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        title.setTextColor(NothingTheme.textPrimary());
        header.addView(title, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView badge = new TextView(activity);
        badge.setText(NekoConfig.isGhostModeActive() ? "STEALTH" : "VISIBLE");
        badge.setTypeface(NothingTheme.getNdotFont());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        badge.setTextColor(NekoConfig.isGhostModeActive() ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(12));
        badgeBg.setColor(NothingTheme.pillBg());
        badgeBg.setStroke(dp(1), NekoConfig.isGhostModeActive() ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.borderSubtle());
        badge.setBackground(badgeBg);
        header.addView(badge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        root.addView(header);

        Runnable refreshStatus = () -> {
            boolean g = NekoConfig.isGhostModeActive();
            dotBg.setColor(g ? NothingTheme.COLOR_NOTHING_RED : 0xFF555558);
            badge.setText(g ? "STEALTH" : "VISIBLE");
            badge.setTextColor(g ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());
            badgeBg.setStroke(dp(1), g ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.borderSubtle());
            if (onStateChanged != null) {
                onStateChanged.run();
            }
        };

        LinearLayout togglesCard = createCard(activity);
        togglesCard.addView(createToggleRow(activity,
                NothingLocale.tr("Master Ghost Mode", "Режим призрака (Мастер)"),
                NothingLocale.tr("Block read receipts, typing & online presence", "Скрыть прочтение, набор текста и онлайн"),
                NekoConfig.isGhostModeActive(), checked -> {
                    NekoConfig.setGhostMode(checked);
                    refreshStatus.run();
                }));
        togglesCard.addView(createDivider(activity));
        togglesCard.addView(createToggleRow(activity,
                NothingLocale.tr("Read Only When Replying", "Читать только при ответе"),
                NothingLocale.tr("Mark chat read only after sending a message", "Помечать прочитанным лишь после вашего ответа"),
                NekoConfig.markReadAfterSend.Bool(), checked -> {
                    NekoConfig.markReadAfterSend.setConfigBool(checked);
                    refreshStatus.run();
                }));
        togglesCard.addView(createDivider(activity));
        togglesCard.addView(createToggleRow(activity,
                NothingLocale.tr("Suppress Read Receipts", "Не отправлять галочки прочтения"),
                NothingLocale.tr("Keep double-ticks hidden when opening chats", "Оставлять сообщения непрочитанными для других"),
                !NekoConfig.sendReadMessagePackets.Bool(), checked -> {
                    NekoConfig.sendReadMessagePackets.setConfigBool(!checked);
                    refreshStatus.run();
                }));
        togglesCard.addView(createDivider(activity));
        togglesCard.addView(createToggleRow(activity,
                NothingLocale.tr("Suppress Typing & Recording", "Скрыть набор текста и запись"),
                NothingLocale.tr("Hide typing/voice/video recording status", "Не показывать «печатает...» и запись кружка"),
                !NekoConfig.sendUploadProgress.Bool(), checked -> {
                    NekoConfig.sendUploadProgress.setConfigBool(!checked);
                    refreshStatus.run();
                }));
        togglesCard.addView(createDivider(activity));
        togglesCard.addView(createToggleRow(activity,
                NothingLocale.tr("Peek & Pop Anywhere", "Peek & Pop по удержанию чата"),
                NothingLocale.tr("Long-press any chat row to preview without reading", "Удерживайте чат для безопасного предпросмотра"),
                NothingSecurityConfig.isPeekAndPopEverywhere(), checked -> {
                    NothingSecurityConfig.setPeekAndPopEverywhere(checked);
                    refreshStatus.run();
                }));
        root.addView(togglesCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // Vault & Full Portal Actions
        LinearLayout actionsRow = new LinearLayout(activity);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);

        int hiddenCount = NothingVaultManager.getHiddenCount();
        String vaultTitle = NothingLocale.tr("Hidden Vault", "Скрытый сейф") + (hiddenCount > 0 ? " (" + hiddenCount + ")" : "");
        TextView vaultBtn = createActionPill(activity, vaultTitle, true);
        vaultBtn.setOnClickListener(v -> {
            sheet.dismiss();
            openHiddenVaultWithAuth(fragment);
        });
        actionsRow.addView(vaultBtn, LayoutHelper.createLinear(0, 46, 1f, 0, 0, 6, 0));

        TextView ghostSettingsBtn = createActionPill(activity, NothingLocale.tr("All Settings", "Все настройки"), false);
        ghostSettingsBtn.setOnClickListener(v -> {
            sheet.dismiss();
            fragment.presentFragment(new GhostModeActivity());
        });
        actionsRow.addView(ghostSettingsBtn, LayoutHelper.createLinear(0, 46, 1f, 6, 0, 0, 0));
        root.addView(actionsRow);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(root);
        sheet.setCustomView(scroll);
        fragment.showDialog(sheet);
    }

    public static void openHiddenVaultWithAuth(BaseFragment fragment) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        if (!NothingVaultManager.hasVaultPin() || NothingVaultManager.isVaultUnlocked()) {
            NothingVaultManager.setVaultUnlocked(true);
            showHiddenVaultSheet(fragment);
            return;
        }
        Activity activity = fragment.getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(NothingLocale.tr("Unlock Hidden Vault", "Разблокировать Сейф"));
        final EditText input = new EditText(activity);
        input.setHint(NothingLocale.tr("Enter Vault PIN", "Введите ПИН-код Сейфа"));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setTextColor(NothingTheme.textPrimary());
        input.setHintTextColor(NothingTheme.textMuted());
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        builder.setView(input);
        builder.setPositiveButton(NothingLocale.tr("Unlock", "Открыть"), (d, w) -> {
            String code = input.getText().toString();
            if (NothingVaultManager.verifyPin(code)) {
                NothingVaultManager.setVaultUnlocked(true);
                showHiddenVaultSheet(fragment);
            } else {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error,
                        NothingLocale.tr("Invalid Vault PIN", "Неверный ПИН-код Сейфа")).show();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    public static void showHiddenVaultSheet(BaseFragment fragment) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Activity activity = fragment.getParentActivity();
        int account = fragment.getCurrentAccount();
        BottomSheet sheet = new BottomSheet(activity, false, fragment.getResourceProvider()) {
            @Override
            public void dismiss() {
                super.dismiss();
                NothingVaultManager.lockVault();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
            }
        };

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(16));
        root.setBackgroundColor(NothingTheme.bg());

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(4), 0, dp(4), dp(12));

        TextView title = new TextView(activity);
        title.setText(NothingLocale.tr("[ HIDDEN VAULT ]", "[ СКРЫТЫЙ СЕЙФ ]"));
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        title.setTextColor(NothingTheme.textPrimary());
        top.addView(title, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView pinBtn = createActionPill(activity,
                NothingVaultManager.hasVaultPin()
                        ? NothingLocale.tr("Change PIN", "Сменить PIN")
                        : NothingLocale.tr("Set PIN", "Задать PIN"),
                false);
        pinBtn.setPadding(dp(14), dp(6), dp(14), dp(6));
        pinBtn.setOnClickListener(v -> showSetVaultPinDialog(fragment, null));
        top.addView(pinBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 36));
        root.addView(top);

        TextView hint = new TextView(activity);
        hint.setText(NothingLocale.tr(
                "Tip: Type your Vault PIN (or /vault if no PIN) in the main search bar to open Vault anytime.",
                "Совет: введите PIN Сейфа (или /vault без PIN) в поиске чатов для быстрого входа."));
        hint.setTypeface(NothingTheme.getNtypeFont());
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        hint.setTextColor(NothingTheme.textMuted());
        hint.setPadding(dp(4), 0, dp(4), dp(12));
        root.addView(hint);

        ArrayList<Long> hiddenIds = NothingVaultManager.getHiddenDialogIds();
        if (hiddenIds.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(NothingLocale.tr(
                    "Vault is empty. Long-press any chat -> \"Hide to Vault\".",
                    "Сейф пуст. Удерживайте любой чат -> «Скрыть в Сейф»."));
            empty.setTypeface(NothingTheme.getNtypeFont());
            empty.setTextColor(NothingTheme.textMuted());
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(28), dp(16), dp(28));
            root.addView(empty);
        } else {
            LinearLayout listCard = createCard(activity);
            MessagesController mc = MessagesController.getInstance(account);
            for (int i = 0; i < hiddenIds.size(); i++) {
                long did = hiddenIds.get(i);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));

                BackupImageView avatar = new BackupImageView(activity);
                avatar.setRoundRadius(dp(20));
                AvatarDrawable ad = new AvatarDrawable();
                CharSequence name;
                if (DialogObject.isUserDialog(did)) {
                    TLRPC.User u = mc.getUser(did);
                    ad.setInfo(account, u);
                    name = u != null ? (UserObject.isUserSelf(u) ? activity.getString(R.string.SavedMessages) : ContactsController.formatName(u.first_name, u.last_name)) : ("ID " + did);
                    avatar.setForUserOrChat(u, ad);
                } else {
                    TLRPC.Chat c = mc.getChat(-did);
                    ad.setInfo(account, c);
                    name = c != null ? c.title : ("Chat " + did);
                    avatar.setForUserOrChat(c, ad);
                }
                row.addView(avatar, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

                TextView tv = new TextView(activity);
                tv.setText(name);
                tv.setTypeface(NothingTheme.getNtypeFont());
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                tv.setTextColor(NothingTheme.textPrimary());
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

                TextView unhideBtn = createActionPill(activity, NothingLocale.tr("Unhide", "Показать"), false);
                unhideBtn.setPadding(dp(12), dp(4), dp(12), dp(4));
                unhideBtn.setOnClickListener(v -> {
                    NothingVaultManager.setDialogHidden(did, false);
                    sheet.dismiss();
                    NothingVaultManager.setVaultUnlocked(true);
                    showHiddenVaultSheet(fragment);
                });
                row.addView(unhideBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, 8, 0, 0, 0));

                row.setOnClickListener(v -> {
                    sheet.dismiss();
                    Bundle args = new Bundle();
                    if (DialogObject.isUserDialog(did)) {
                        args.putLong("user_id", did);
                    } else {
                        args.putLong("chat_id", -did);
                    }
                    fragment.presentFragment(new ChatActivity(args));
                });

                listCard.addView(row);
                if (i < hiddenIds.size() - 1) {
                    listCard.addView(createDivider(activity));
                }
            }
            root.addView(listCard);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(root);
        sheet.setCustomView(scroll);
        fragment.showDialog(sheet);
    }

    public static void showSetVaultPinDialog(BaseFragment fragment, Runnable onDone) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Activity activity = fragment.getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(NothingLocale.tr("Set Hidden Vault PIN", "Задать ПИН-код Сейфа"));
        final EditText input = new EditText(activity);
        input.setHint(NothingLocale.tr("Enter PIN or leave empty to clear", "Введите ПИН или оставьте пустым для сброса"));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setTextColor(NothingTheme.textPrimary());
        input.setHintTextColor(NothingTheme.textMuted());
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        builder.setView(input);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            String pin = input.getText().toString().trim();
            NothingVaultManager.setVaultPin(pin);
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info,
                    TextUtils.isEmpty(pin)
                            ? NothingLocale.tr("Vault PIN cleared (/vault unlocks)", "ПИН сброшен (вход по /vault)")
                            : NothingLocale.tr("Vault PIN updated", "ПИН Сейфа сохранён")).show();
            if (onDone != null) {
                onDone.run();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    private interface ToggleCallback {
        void onToggle(boolean checked);
    }

    private static LinearLayout createCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(NothingTheme.card());
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), NothingTheme.borderSubtle());
        card.setBackground(bg);
        return card;
    }

    private static View createDivider(Context context) {
        View v = new View(context);
        v.setBackgroundColor(NothingTheme.divider());
        v.setLayoutParams(LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));
        return v;
    }

    private static LinearLayout createToggleRow(Context context, String titleText, String subText, boolean initial, ToggleCallback cb) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(context);
        title.setText(titleText);
        title.setTypeface(NothingTheme.getNtypeFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        title.setTextColor(NothingTheme.textPrimary());
        texts.addView(title);

        TextView sub = new TextView(context);
        sub.setText(subText);
        sub.setTypeface(NothingTheme.getNtypeFont());
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        sub.setTextColor(NothingTheme.textMuted());
        texts.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 10, 0));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(initial, false);
        row.addView(sw, LayoutHelper.createLinear(48, 28));

        row.setOnClickListener(v -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next, true);
            cb.onToggle(next);
        });
        return row;
    }

    private static TextView createActionPill(Context context, String text, boolean accent) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setTypeface(NothingTheme.getNdotFont());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        btn.setGravity(Gravity.CENTER);
        btn.setTextColor(accent ? NothingTheme.COLOR_PURE_WHITE : NothingTheme.textPrimary());
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(23));
        bg.setColor(accent ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.pillBg());
        bg.setStroke(dp(1), accent ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.borderSubtle());
        btn.setBackground(bg);
        return btn;
    }
}
