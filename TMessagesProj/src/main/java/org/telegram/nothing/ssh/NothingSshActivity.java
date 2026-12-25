package org.telegram.nothing.ssh;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.util.List;

/**
 * NothingGram SSH Hub & Connection Manager Screen.
 * Complete local control over remote servers directly from Telegram.
 * All profiles, private keys, and session logs are stored locally on the device.
 * Styled with AMOLED #000000, Nothing Red #D71921, and NDot 55 typography.
 */
public class NothingSshActivity extends BaseFragment {

    private LinearLayout serversContainer;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("[ NOTHING ] SSH TERMINAL", "[ NOTHING ] SSH ТЕРМИНАЛ"));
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

        // ==========================================
        // 1. ЛОКАЛЬНОЕ ХРАНИЛИЩЕ (Local Repository)
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("LOCAL STORAGE REPOSITORY", "ЛОКАЛЬНОЕ ХРАНИЛИЩЕ")));

        LinearLayout storageCard = new LinearLayout(context);
        storageCard.setOrientation(LinearLayout.VERTICAL);
        storageCard.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(16), NothingTheme.card()));
        storageCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        TextView storageTitle = new TextView(context);
        storageTitle.setText(NothingLocale.tr("📁 ABSOLUTE STORAGE PATH", "📁 АБСОЛЮТНЫЙ ПУТЬ К ДИРЕКТОРИИ"));
        storageTitle.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        storageTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        storageTitle.setTypeface(NothingTheme.getNdotFont());
        storageCard.addView(storageTitle);

        final String path = NothingSshConfig.getStorageDisplayPath();
        TextView pathView = new TextView(context);
        pathView.setText(path);
        pathView.setTextColor(NothingTheme.textPrimary());
        pathView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        pathView.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        pathView.setTextIsSelectable(true);
        pathView.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(10));
        storageCard.addView(pathView);

        LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView copyBtn = createActionButton(context, NothingLocale.tr("Copy Path", "Скопировать путь"), () -> {
            ClipboardManager cm = (ClipboardManager) ApplicationLoader.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("SSH Path", path));
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_copy, NothingLocale.tr("Path copied to clipboard", "Путь скопирован в буфер")).show();
            }
        });
        actionsRow.addView(copyBtn);

        TextView genKeyBtn = createActionButton(context, NothingLocale.tr("+ Ed25519 Key", "+ Ключ Ed25519"), () -> {
            showGenerateKeyDialog(context);
        });
        LinearLayout.LayoutParams lpGen = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        lpGen.leftMargin = AndroidUtilities.dp(8);
        actionsRow.addView(genKeyBtn, lpGen);

        storageCard.addView(actionsRow);

        contentLayout.addView(storageCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView storageDesc = new TextView(context);
        storageDesc.setText(NothingLocale.tr("All host profiles, private keys, and logs are kept 100% locally on your device. You can place your own .pem / id_ed25519 keys into the keys/ subdirectory.", "Все профили серверов, приватные ключи и логи хранятся на 100% локально на вашем устройстве. Вы можете копировать свои .pem / id_ed25519 ключи напрямую в подпапку keys/."));
        storageDesc.setTextColor(NothingTheme.textMuted());
        storageDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        storageDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(storageDesc);

        // ==========================================
        // 2. СЕРВЕРЫ И ПОДКЛЮЧЕНИЯ (Saved Servers)
        // ==========================================
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("SERVERS & CONNECTIONS", "СЕРВЕРЫ И ПОДКЛЮЧЕНИЯ")));

        serversContainer = new LinearLayout(context);
        serversContainer.setOrientation(LinearLayout.VERTICAL);
        contentLayout.addView(serversContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // + ADD SERVER BUTTON
        TextView addServerBtn = new TextView(context);
        addServerBtn.setText(NothingLocale.tr("+ ADD NEW SERVER", "+ ДОБАВИТЬ СЕРВЕР"));
        addServerBtn.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        addServerBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        addServerBtn.setTypeface(NothingTheme.getNdotFont());
        addServerBtn.setGravity(Gravity.CENTER);
        addServerBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12), NothingTheme.COLOR_NOTHING_RED));
        addServerBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        addServerBtn.setOnClickListener(v -> showEditProfileDialog(context, null));

        LinearLayout.LayoutParams lpAdd = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 10, 14, 20);
        contentLayout.addView(addServerBtn, lpAdd);

        scrollView.addView(contentLayout);
        fragmentView = scrollView;

        refreshServersList(context);

        return fragmentView;
    }

    private void refreshServersList(Context context) {
        if (serversContainer == null) return;
        serversContainer.removeAllViews();

        List<NothingSshProfile> list = NothingSshConfig.getProfiles();
        if (list.isEmpty()) {
            TextView emptyView = new TextView(context);
            emptyView.setText(NothingLocale.tr("No servers saved yet. Tap below to add your first SSH host.", "Серверы ещё не добавлены. Нажмите кнопку ниже для добавления первого SSH хоста."));
            emptyView.setTextColor(0x66FFFFFF);
            emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            emptyView.setGravity(Gravity.CENTER);
            emptyView.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(24), AndroidUtilities.dp(20), AndroidUtilities.dp(24));
            serversContainer.addView(emptyView);
            return;
        }

        for (NothingSshProfile p : list) {
            serversContainer.addView(createServerCard(context, p), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));
        }
    }

    private View createServerCard(Context context, NothingSshProfile p) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(16), NothingTheme.card()));
        card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView nameView = new TextView(context);
        nameView.setText(p.name != null && !p.name.isEmpty() ? p.name : p.host);
        nameView.setTextColor(NothingTheme.textPrimary());
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        nameView.setTypeface(NothingTheme.getNdotFont());
        top.addView(nameView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView authBadge = new TextView(context);
        authBadge.setText(p.authType == NothingSshProfile.AUTH_KEY ? "🔑 Key" : "🔒 Pass");
        authBadge.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        authBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        authBadge.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        authBadge.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(6), 0x22D71921));
        authBadge.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(3), AndroidUtilities.dp(8), AndroidUtilities.dp(3));
        top.addView(authBadge);

        card.addView(top);

        TextView hostView = new TextView(context);
        hostView.setText(p.username + "@" + p.host + ":" + p.port);
        hostView.setTextColor(NothingTheme.textMuted());
        hostView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        hostView.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        hostView.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(12));
        card.addView(hostView);

        // Action Buttons Row
        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView connectBtn = createActionButton(context, "⚡ " + NothingLocale.tr("Connect", "Подключиться"), () -> {
            presentFragment(new NothingSshTerminalActivity(p));
        });
        connectBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), NothingTheme.COLOR_NOTHING_RED));
        connectBtn.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        btnRow.addView(connectBtn);

        TextView editBtn = createActionButton(context, "✏️ " + NothingLocale.tr("Edit", "Изменить"), () -> {
            showEditProfileDialog(context, p);
        });
        LinearLayout.LayoutParams lpEdit = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        lpEdit.leftMargin = AndroidUtilities.dp(8);
        btnRow.addView(editBtn, lpEdit);

        TextView delBtn = createActionButton(context, "🗑️", () -> {
            NothingSshConfig.deleteProfile(p.id);
            refreshServersList(context);
        });
        LinearLayout.LayoutParams lpDel = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        lpDel.leftMargin = AndroidUtilities.dp(8);
        btnRow.addView(delBtn, lpDel);

        card.addView(btnRow);
        return card;
    }

    private TextView createActionButton(Context context, String title, Runnable action) {
        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextColor(NothingTheme.textPrimary());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        tv.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), NothingTheme.pillBg()));
        tv.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(7), AndroidUtilities.dp(14), AndroidUtilities.dp(7));
        tv.setOnClickListener(v -> action.run());
        return tv;
    }

    private void showEditProfileDialog(Context context, NothingSshProfile existing) {
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(existing == null ? NothingLocale.tr("Add SSH Server", "Добавить SSH сервер") : NothingLocale.tr("Edit Server", "Редактировать сервер"));

        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(10));

        final EditText nameField = createDialogInput(context, NothingLocale.tr("Server Name (e.g. My VPS)", "Имя сервера (например: Мой VPS)"), existing != null ? existing.name : "");
        form.addView(nameField);

        final EditText hostField = createDialogInput(context, NothingLocale.tr("Host / IP Address", "Хост / IP адрес"), existing != null ? existing.host : "");
        form.addView(hostField);

        final EditText portField = createDialogInput(context, NothingLocale.tr("Port (default: 22)", "Порт (по умолчанию: 22)"), existing != null ? String.valueOf(existing.port) : "22");
        portField.setInputType(InputType.TYPE_CLASS_NUMBER);
        form.addView(portField);

        final EditText userField = createDialogInput(context, NothingLocale.tr("Username (default: root)", "Пользователь (по умолчанию: root)"), existing != null ? existing.username : "root");
        form.addView(userField);

        final EditText passField = createDialogInput(context, NothingLocale.tr("Password", "Пароль"), existing != null ? existing.password : "");
        passField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(passField);

        final EditText keyField = createDialogInput(context, NothingLocale.tr("Key file name in keys/ (optional)", "Имя файла ключа в keys/ (опц.)"), existing != null ? existing.keyFileName : "");
        form.addView(keyField);

        b.setView(form);
        b.setPositiveButton(NothingLocale.tr("Save", "Сохранить"), (dialog, which) -> {
            NothingSshProfile p = existing != null ? existing : new NothingSshProfile();
            p.name = nameField.getText().toString().trim();
            p.host = hostField.getText().toString().trim();
            try {
                p.port = Integer.parseInt(portField.getText().toString().trim());
            } catch (Exception e) {
                p.port = 22;
            }
            p.username = userField.getText().toString().trim();
            p.password = passField.getText().toString();
            p.keyFileName = keyField.getText().toString().trim();
            p.authType = (!p.keyFileName.isEmpty()) ? NothingSshProfile.AUTH_KEY : NothingSshProfile.AUTH_PASSWORD;

            if (p.host.isEmpty()) {
                Toast.makeText(context, "Host cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }

            NothingSshConfig.addOrUpdateProfile(p);
            refreshServersList(context);
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        b.show();
    }

    private void showGenerateKeyDialog(Context context) {
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(NothingLocale.tr("Generate Ed25519 Key", "Генерация ключа Ed25519"));

        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(10));

        final EditText keyNameField = createDialogInput(context, NothingLocale.tr("Key name (e.g. id_ed25519)", "Имя ключа (напр: id_ed25519)"), "id_ed25519");
        form.addView(keyNameField);

        b.setView(form);
        b.setPositiveButton(NothingLocale.tr("Generate", "Создать"), (dialog, which) -> {
            String name = keyNameField.getText().toString().trim();
            if (name.isEmpty()) name = "id_ed25519";
            boolean success = NothingSshConfig.generateEd25519KeyPair(name, null);
            if (success) {
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_download, NothingLocale.tr("Key generated in keys/", "Ключ создан в keys/")).show();
            } else {
                Toast.makeText(context, "Failed to generate key", Toast.LENGTH_SHORT).show();
            }
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        b.show();
    }

    private EditText createDialogInput(Context context, String hint, String initial) {
        EditText et = new EditText(context);
        et.setHint(hint);
        et.setHintTextColor(NothingTheme.textMuted());
        et.setTextColor(NothingTheme.textPrimary());
        et.setText(initial);
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        et.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), NothingTheme.pillBg()));
        et.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        lp.topMargin = AndroidUtilities.dp(6);
        lp.bottomMargin = AndroidUtilities.dp(6);
        et.setLayoutParams(lp);
        return et;
    }

    private View createSectionHeader(Context context, String title) {
        TextView tv = new TextView(context);
        tv.setText("[ " + title + " ]");
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        tv.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(12), AndroidUtilities.dp(18), AndroidUtilities.dp(4));
        return tv;
    }
}
