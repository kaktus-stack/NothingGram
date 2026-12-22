package org.telegram.nothing.ssh;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Interactive Live SSH Terminal Screen for NothingGram.
 * Styled with AMOLED #000000, Nothing Red #D71921, and monospace typography.
 */
public class NothingSshTerminalActivity extends BaseFragment implements NothingSshClient.TerminalCallback {

    private static final int MENU_COPY = 1;
    private static final int MENU_CLEAR = 2;
    private static final int MENU_SAVE = 3;
    private static final int MENU_RECONNECT = 4;

    private final NothingSshProfile profile;
    private NothingSshClient client;

    private TextView statusTextView;
    private ScrollView outputScrollView;
    private TextView outputTextView;
    private EditText inputEditText;
    private StringBuilder terminalBuffer = new StringBuilder();

    public NothingSshTerminalActivity(NothingSshProfile profile) {
        this.profile = profile;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(profile.name != null && !profile.name.isEmpty() ? profile.name : profile.host);
        actionBar.setSubtitle(profile.username + "@" + profile.host + ":" + profile.port);
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_COPY, R.drawable.msg_copy);
        menu.addItem(MENU_CLEAR, R.drawable.msg_clear);
        menu.addItem(MENU_SAVE, R.drawable.msg_download);
        menu.addItem(MENU_RECONNECT, R.drawable.msg_retry);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_COPY) {
                    copyBuffer();
                } else if (id == MENU_CLEAR) {
                    clearTerminal();
                } else if (id == MENU_SAVE) {
                    saveLogToFile();
                } else if (id == MENU_RECONNECT) {
                    reconnect();
                }
            }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(NothingTheme.bg());

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        root.addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // Status banner
        statusTextView = new TextView(context);
        statusTextView.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        statusTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        statusTextView.setTypeface(NothingTheme.getNdotFont());
        statusTextView.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(6), AndroidUtilities.dp(16), AndroidUtilities.dp(6));
        statusTextView.setText(NothingLocale.tr("● CONNECTING...", "● ПОДКЛЮЧЕНИЕ..."));
        layout.addView(statusTextView);

        // Terminal Output Box
        FrameLayout outputFrame = new FrameLayout(context);
        outputFrame.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12), 0xFF0D0D0D));
        LinearLayout.LayoutParams outputParams = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f);
        outputParams.setMargins(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        outputFrame.setLayoutParams(outputParams);

        outputScrollView = new ScrollView(context);
        outputScrollView.setVerticalScrollBarEnabled(true);

        outputTextView = new TextView(context);
        outputTextView.setTextColor(0xFF00FF66); // Classic Matrix / Terminal Green
        outputTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        outputTextView.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        outputTextView.setTextIsSelectable(true);
        outputTextView.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        outputScrollView.addView(outputTextView, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        outputFrame.addView(outputScrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        layout.addView(outputFrame);

        // Quick action command bar
        layout.addView(createQuickActionsBar(context));

        // Input bar
        LinearLayout inputBar = new LinearLayout(context);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        inputBar.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(12));

        TextView prompt = new TextView(context);
        prompt.setText("$ ");
        prompt.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        prompt.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        prompt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        inputBar.addView(prompt);

        inputEditText = new EditText(context);
        inputEditText.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), 0xFF171717));
        inputEditText.setTextColor(NothingTheme.textPrimary());
        inputEditText.setHintTextColor(0x55FFFFFF);
        inputEditText.setHint(NothingLocale.tr("Enter command...", "Введите команду..."));
        inputEditText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        inputEditText.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        inputEditText.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        inputEditText.setSingleLine(true);
        inputEditText.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inputEditText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                sendCommand();
                return true;
            }
            return false;
        });
        inputBar.addView(inputEditText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        ImageView sendButton = new ImageView(context);
        sendButton.setImageResource(R.drawable.ic_send);
        sendButton.setColorFilter(NothingTheme.COLOR_NOTHING_RED);
        sendButton.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8));
        sendButton.setOnClickListener(v -> sendCommand());
        inputBar.addView(sendButton);

        layout.addView(inputBar);

        fragmentView = root;
        reconnect();

        return fragmentView;
    }

    private View createQuickActionsBar(Context context) {
        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(2), AndroidUtilities.dp(12), AndroidUtilities.dp(4));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);

        addQuickButton(row, "Ctrl+C", () -> {
            if (client != null) client.sendCtrlC();
            appendOutput("^C\n");
        });
        addQuickButton(row, "Tab", () -> {
            if (client != null) client.sendTab();
        });
        addQuickButton(row, "ESC", () -> {
            if (client != null) client.sendEscape();
        });
        addQuickButton(row, "clear", () -> {
            clearTerminal();
            if (client != null) client.sendInput("clear\n");
        });
        addQuickButton(row, "htop", () -> sendQuick("htop"));
        addQuickButton(row, "top", () -> sendQuick("top"));
        addQuickButton(row, "df -h", () -> sendQuick("df -h"));
        addQuickButton(row, "free -m", () -> sendQuick("free -m"));
        addQuickButton(row, "docker ps", () -> sendQuick("docker ps"));
        addQuickButton(row, "systemctl", () -> sendQuick("systemctl status"));
        addQuickButton(row, "uptime", () -> sendQuick("uptime"));
        addQuickButton(row, "ls -la", () -> sendQuick("ls -la"));

        hsv.addView(row);
        return hsv;
    }

    private void addQuickButton(LinearLayout row, String title, Runnable action) {
        Context context = row.getContext();
        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextColor(NothingTheme.textPrimary());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        tv.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(6), 0xFF222222));
        tv.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
        tv.setOnClickListener(v -> action.run());

        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        lp.rightMargin = AndroidUtilities.dp(6);
        row.addView(tv, lp);
    }

    private void sendQuick(String cmd) {
        if (client != null) {
            client.sendInput(cmd + "\n");
        }
    }

    private void sendCommand() {
        if (inputEditText == null) return;
        String cmd = inputEditText.getText().toString();
        if (client != null) {
            client.sendInput(cmd + "\n");
        }
        inputEditText.setText("");
    }

    private void reconnect() {
        if (client != null) {
            client.disconnect();
        }
        statusTextView.setText(NothingLocale.tr("● CONNECTING...", "● ПОДКЛЮЧЕНИЕ..."));
        statusTextView.setTextColor(0xFFFFA500); // Orange
        appendOutput("[SSH] Initiating connection to " + profile.username + "@" + profile.host + ":" + profile.port + "...\n");
        client = new NothingSshClient(profile, this);
        client.connect();
    }

    @Override
    public void onConnected() {
        if (statusTextView != null) {
            statusTextView.setText(NothingLocale.tr("● CONNECTED", "● ПОДКЛЮЧЕНО"));
            statusTextView.setTextColor(0xFF00FF66); // Green
        }
    }

    @Override
    public void onOutput(String text) {
        String clean = filterAnsi(text);
        appendOutput(clean);
    }

    @Override
    public void onError(String error) {
        if (statusTextView != null) {
            statusTextView.setText(NothingLocale.tr("● ERROR", "● ОШИБКА"));
            statusTextView.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        }
        appendOutput("\n[ERROR] " + error + "\n");
    }

    @Override
    public void onDisconnected() {
        if (statusTextView != null) {
            statusTextView.setText(NothingLocale.tr("● DISCONNECTED", "● ОТКЛЮЧЕНО"));
            statusTextView.setTextColor(0xFF888888);
        }
    }

    private void appendOutput(String text) {
        terminalBuffer.append(text);
        if (terminalBuffer.length() > 200000) {
            terminalBuffer.delete(0, 50000);
        }
        if (outputTextView != null) {
            outputTextView.setText(terminalBuffer);
        }
        if (outputScrollView != null) {
            outputScrollView.post(() -> outputScrollView.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void clearTerminal() {
        terminalBuffer.setLength(0);
        if (outputTextView != null) {
            outputTextView.setText("");
        }
    }

    private void copyBuffer() {
        ClipboardManager cm = (ClipboardManager) ApplicationLoader.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("SSH Output", terminalBuffer.toString()));
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_copy, NothingLocale.tr("Copied to clipboard", "Скопировано в буфер")).show();
        }
    }

    private void saveLogToFile() {
        try {
            File logsDir = NothingSshConfig.getLogsDirectory();
            String name = (profile.name != null ? profile.name : profile.host) + "_" + System.currentTimeMillis() + ".log";
            File logFile = new File(logsDir, name);
            try (FileOutputStream fos = new FileOutputStream(logFile)) {
                fos.write(terminalBuffer.toString().getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_download, NothingLocale.tr("Saved to logs: ", "Сохранено в логи: ") + name).show();
        } catch (Exception e) {
            Toast.makeText(getParentActivity(), "Failed to save: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private String filterAnsi(String input) {
        if (input == null) return "";
        return input.replaceAll("\u001B\\[[;?0-9]*[a-zA-Z]", "");
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (client != null) {
            client.disconnect();
            client = null;
        }
    }
}
