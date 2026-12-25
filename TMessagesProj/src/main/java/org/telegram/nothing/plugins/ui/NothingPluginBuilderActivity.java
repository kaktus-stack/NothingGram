package org.telegram.nothing.plugins.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Environment;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ai.NothingAiClient;
import org.telegram.nothing.ai.NothingKnowledgeBase;
import org.telegram.nothing.plugins.NothingBridge;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Native NothingGram AI Plugin Builder (.nplug vibecoder).
 * Replaces external NothingBuilder.nplug with direct native UI, Chaquopy syntax verification,
 * smart fast/free model auto-discovery, markdown-fence cleanup, and one-tap .nplug packaging & install.
 */
public class NothingPluginBuilderActivity extends BaseFragment {

    private static final int MENU_API = 1;
    private static final int MENU_BUILD = 2;
    private static final int MAX_AGENT_STEPS = 14;

    private static final Pattern CMD_PATTERN = Pattern.compile(
            "\\[\\[(WRFILE|APFILE):([^\\]]+)\\]\\](.*?)\\[\\[END\\]\\]"
                    + "|\\[\\[(SETMETA)\\]\\](.*?)\\[\\[END\\]\\]"
                    + "|\\[\\[(MKFILE|RDFILE|RMFILE|CHKPY):([^\\]]+)\\]\\]"
                    + "|\\[\\[(LSFILES|GETMETA|BUILD|DONE)\\]\\]",
            Pattern.DOTALL
    );

    private final Runnable onPluginInstalled;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nothing-plugin-builder");
        t.setDaemon(true);
        return t;
    });

    private final List<NothingAiClient.ChatMessage> agentHistory = new ArrayList<>();
    private volatile boolean agentRunning = false;
    private volatile boolean agentStopRequested = false;

    private File projectDir;
    private String activeFile = "plugin.py";
    private int currentTab = 0;

    private TextView[] tabButtons;
    private View[] tabContainers;

    // Agent tab UI
    private TextView aiBadgeView;
    private TextView agentLogView;
    private ScrollView agentLogScroll;
    private EditText goalEdit;
    private TextView runBtn;
    private TextView stopBtn;

    // Code tab UI
    private LinearLayout fileChipsRow;
    private EditText codeEdit;

    // Manifest tab UI
    private EditText idEdit;
    private EditText nameEdit;
    private EditText verEdit;
    private EditText authorEdit;
    private EditText descEdit;
    private EditText permsEdit;
    private TextView buildStatusView;

    public NothingPluginBuilderActivity(Runnable onPluginInstalled) {
        this.onPluginInstalled = onPluginInstalled;
    }

    @Override
    public View createView(Context context) {
        initProjectSandbox();

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("[ AI PLUGIN BUILDER ]", "[ КОНСТРУКТОР ПЛАГИНОВ ]"));
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_BUILD, R.drawable.msg_download);
        menu.addItem(MENU_API, R.drawable.msg_settings);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_API) {
                    showApiDialog(context);
                } else if (id == MENU_BUILD) {
                    buildAndInstallFromUi(context);
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NothingTheme.bg());

        // Tab strip
        LinearLayout tabBar = new LinearLayout(context);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        tabBar.setBackgroundColor(NothingTheme.card());

        String[] tabNames = new String[]{
                NothingLocale.tr("⚡ AI AGENT", "⚡ ИИ-АГЕНТ"),
                NothingLocale.tr("📄 CODE", "📄 КОД"),
                NothingLocale.tr("📦 BUILD", "📦 СБОРКА")
        };
        tabButtons = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView tb = createPill(context, tabNames[i], i == 0, v -> switchTab(idx));
            tb.setGravity(Gravity.CENTER);
            tabButtons[i] = tb;
            tabBar.addView(tb, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, i > 0 ? 6 : 0, 0, 0, 0));
        }
        root.addView(tabBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View div = new View(context);
        div.setBackgroundColor(0x1FFFFFFF);
        root.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        FrameLayout contentFrame = new FrameLayout(context);
        tabContainers = new View[3];
        tabContainers[0] = buildAgentTab(context);
        tabContainers[1] = buildCodeTab(context);
        tabContainers[2] = buildManifestTab(context);
        for (int i = 0; i < 3; i++) {
            tabContainers[i].setVisibility(i == 0 ? View.VISIBLE : View.GONE);
            contentFrame.addView(tabContainers[i], LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        }
        root.addView(contentFrame, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1.0f));

        loadManifestToUi();
        loadFileIntoEditor("plugin.py");
        refreshFileChips(context);
        refreshAiBadge();

        if (!TextUtils.isEmpty(NothingAiClient.getApiKey()) && TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
            autoDiscoverModel(context, false);
        }

        fragmentView = root;
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        agentStopRequested = true;
        saveCurrentEditorToFile();
        saveManifestFromUi();
        executor.shutdownNow();
    }

    private View buildAgentTab(Context context) {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        // AI status card
        LinearLayout aiCard = new LinearLayout(context);
        aiCard.setOrientation(LinearLayout.HORIZONTAL);
        aiCard.setGravity(Gravity.CENTER_VERTICAL);
        aiCard.setBackground(createBorderCard(12, false));
        aiCard.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        aiBadgeView = new TextView(context);
        aiBadgeView.setTextColor(NothingTheme.textPrimary());
        aiBadgeView.setTypeface(NothingTheme.getNtypeFont());
        aiBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        aiCard.addView(aiBadgeView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        aiCard.addView(createPill(context, NothingLocale.tr("MODEL", "МОДЕЛЬ"), false, v -> autoDiscoverModel(context, true)),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
        aiCard.addView(createPill(context, "API", true, v -> showApiDialog(context)),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        col.addView(aiCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        // Agent log console
        agentLogScroll = new ScrollView(context);
        agentLogScroll.setBackground(createBorderCard(12, false));
        agentLogScroll.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        agentLogView = new TextView(context);
        agentLogView.setTextColor(0xFFDCDCE0);
        agentLogView.setTypeface(Typeface.MONOSPACE);
        agentLogView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        agentLogView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        agentLogView.setText(NothingLocale.tr(
                "Describe the plugin you want — AI will write plugin.py, check Python syntax via Chaquopy, and build .nplug.",
                "Опиши нужный плагин — агент сам напишет plugin.py, проверит синтаксис через встроенный Python и соберёт .nplug."
        ));
        agentLogScroll.addView(agentLogView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        col.addView(agentLogScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1.0f, 0, 0, 0, 8));

        // Prompt ideas strip
        HorizontalScrollView ideasScroll = new HorizontalScrollView(context);
        ideasScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout ideasRow = new LinearLayout(context);
        ideasRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] ideas = NothingLocale.isRussian() ? new String[]{
                "Команда /ping с пингом и аптаймом",
                "Автопрефикс к сообщениям в настройках",
                "Кнопка в меню чата со статистикой",
                "Перевод команды .tr в фоне"
        } : new String[]{
                "/ping command with reply",
                "Configurable outgoing message prefix",
                "Chat menu button with chat info",
                "Async .ip command via urllib"
        };
        for (String idea : ideas) {
            ideasRow.addView(createPill(context, idea, false, v -> goalEdit.setText(idea)),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
        }
        ideasScroll.addView(ideasRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(ideasScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        // Goal input
        goalEdit = new EditText(context);
        goalEdit.setHint(NothingLocale.tr("Describe plugin logic or edits...", "Что должен делать плагин?"));
        goalEdit.setHintTextColor(NothingTheme.textMuted());
        goalEdit.setTextColor(NothingTheme.textPrimary());
        goalEdit.setTypeface(NothingTheme.getNtypeFont());
        goalEdit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        goalEdit.setMinLines(2);
        goalEdit.setMaxLines(4);
        goalEdit.setGravity(Gravity.TOP | Gravity.START);
        goalEdit.setBackground(createBorderCard(12, false));
        goalEdit.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        col.addView(goalEdit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        // Controls row
        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);

        runBtn = createPill(context, NothingLocale.tr("▶ RUN AI", "▶ ЗАПУСТИТЬ"), true, v -> {
            String goal = goalEdit.getText() != null ? goalEdit.getText().toString().trim() : "";
            if (goal.isEmpty()) {
                Toast.makeText(context, NothingLocale.tr("Enter a task", "Опиши задачу для ИИ"), Toast.LENGTH_SHORT).show();
                return;
            }
            goalEdit.setText("");
            runAgent(context, goal);
        });
        runBtn.setGravity(Gravity.CENTER);
        controls.addView(runBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        stopBtn = createPill(context, NothingLocale.tr("■ STOP", "■ СТОП"), false, v -> {
            agentStopRequested = true;
            appendLog(NothingLocale.tr("Stop requested...", "Останавливаю..."));
        });
        stopBtn.setEnabled(false);
        stopBtn.setAlpha(0.5f);
        controls.addView(stopBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

        controls.addView(createPill(context, "🧹", false, v -> {
            if (!agentRunning) {
                agentHistory.clear();
                agentLogView.setText(NothingLocale.tr("History cleared.", "История агента очищена."));
            }
        }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        col.addView(controls, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return col;
    }

    private View buildCodeTab(Context context) {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        // File tabs
        HorizontalScrollView filesScroll = new HorizontalScrollView(context);
        filesScroll.setHorizontalScrollBarEnabled(false);
        fileChipsRow = new LinearLayout(context);
        fileChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        filesScroll.addView(fileChipsRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(filesScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        // Editor
        codeEdit = new EditText(context);
        codeEdit.setTypeface(Typeface.MONOSPACE);
        codeEdit.setTextColor(NothingTheme.textPrimary());
        codeEdit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        codeEdit.setGravity(Gravity.TOP | Gravity.START);
        codeEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        codeEdit.setHorizontallyScrolling(true);
        codeEdit.setBackground(createBorderCard(12, false));
        codeEdit.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        col.addView(codeEdit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1.0f, 0, 0, 0, 8));

        // Code actions
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.addView(createPill(context, NothingLocale.tr("✓ CHECK SYNTAX", "✓ СИНТАКСИС"), false, v -> {
            saveCurrentEditorToFile();
            String err = NothingBridge.checkPythonSyntax(codeEdit.getText().toString(), activeFile);
            if (err == null) {
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_plugins, NothingLocale.tr("Syntax OK", "Синтаксис ОК")).show();
            } else {
                AlertDialog.Builder ab = new AlertDialog.Builder(getParentActivity());
                ab.setTitle("SyntaxError");
                ab.setMessage(err);
                ab.setPositiveButton("OK", null);
                showDialog(ab.create());
            }
        }), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        bar.addView(createPill(context, NothingLocale.tr("📋 TEMPLATES", "📋 ШАБЛОНЫ"), false, v -> showTemplatesDialog(context)),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

        bar.addView(createPill(context, NothingLocale.tr("+ FILE", "+ ФАЙЛ"), false, v -> showNewFileDialog(context)),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        col.addView(bar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        return col;
    }

    private View buildManifestTab(Context context) {
        ScrollView sv = new ScrollView(context);
        sv.setVerticalScrollBarEnabled(false);
        org.telegram.nothing.visuals.NothingMotionBlurController.attachScrollView(sv);

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(24));

        idEdit = addLabeledInput(context, col, "ID (e.g. kaktus.my_plugin)", "kaktus.custom_plugin", false);
        nameEdit = addLabeledInput(context, col, NothingLocale.tr("Plugin Name", "Название плагина"), "My Nothing Plugin", false);
        verEdit = addLabeledInput(context, col, NothingLocale.tr("Version", "Версия"), "1.0.0", false);
        authorEdit = addLabeledInput(context, col, NothingLocale.tr("Author", "Автор"), "@nothinggram_dev", false);
        descEdit = addLabeledInput(context, col, NothingLocale.tr("Description", "Описание"), "Создано в Nothing Plugin Builder", true);
        permsEdit = addLabeledInput(context, col, NothingLocale.tr("Permissions (comma separated)", "Разрешения (через запятую)"), "ui, send_messages", false);

        TextView buildBtn = createPill(context, NothingLocale.tr("📦 BUILD & INSTALL .NPLUG", "📦 СОБРАТЬ И УСТАНОВИТЬ .NPLUG"), true, v -> buildAndInstallFromUi(context));
        buildBtn.setGravity(Gravity.CENTER);
        buildBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        buildBtn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        col.addView(buildBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 8));

        TextView clearBtn = createPill(context, NothingLocale.tr("🧹 RESET SANDBOX", "🧹 ОЧИСТИТЬ ПРОЕКТ"), false, v -> {
            clearSandbox();
            refreshFileChips(context);
            loadFileIntoEditor("plugin.py");
            loadManifestToUi();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, NothingLocale.tr("Project reset", "Проект сброшен")).show();
        });
        clearBtn.setGravity(Gravity.CENTER);
        col.addView(clearBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        buildStatusView = new TextView(context);
        buildStatusView.setTextColor(NothingTheme.textMuted());
        buildStatusView.setTypeface(NothingTheme.getNtypeFont());
        buildStatusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        col.addView(buildStatusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        sv.addView(col, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return sv;
    }

    private EditText addLabeledInput(Context context, LinearLayout parent, String label, String hint, boolean multiline) {
        TextView lbl = new TextView(context);
        lbl.setText(label.toUpperCase(Locale.ROOT));
        lbl.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        lbl.setTypeface(NothingTheme.getNdotFont());
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        parent.addView(lbl, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 4));

        EditText et = new EditText(context);
        et.setHint(hint);
        et.setHintTextColor(0x66FFFFFF);
        et.setTextColor(NothingTheme.textPrimary());
        et.setTypeface(NothingTheme.getNtypeFont());
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        if (multiline) {
            et.setMinLines(2);
            et.setMaxLines(4);
        } else {
            et.setSingleLine(true);
        }
        et.setBackground(createBorderCard(10, false));
        et.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        parent.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));
        return et;
    }

    private void switchTab(int idx) {
        saveCurrentEditorToFile();
        saveManifestFromUi();
        currentTab = idx;
        for (int i = 0; i < 3; i++) {
            tabContainers[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            stylePill(tabButtons[i], i == idx);
        }
    }

    // =========================================================================
    // Sandbox file management
    // =========================================================================

    private void initProjectSandbox() {
        projectDir = new File(ApplicationLoader.getFilesDirFixed(), "nothing_builder_project");
        if (!projectDir.exists()) {
            projectDir.mkdirs();
        }
        File pluginPy = new File(projectDir, "plugin.py");
        if (!pluginPy.exists()) {
            writeTextFile(pluginPy,
                    "import nothinggram\n\n" +
                    "CFG = globals().get(\"config\") or nothinggram.config\n\n" +
                    "@nothinggram.on_command(\"hello\")\n" +
                    "def on_hello(msg):\n" +
                    "    msg.text = \"Привет из NothingGram Builder 🔴\"\n" +
                    "    return msg\n"
            );
        }
        File metaFile = new File(projectDir, "metadata.json");
        if (!metaFile.exists()) {
            writeTextFile(metaFile,
                    "{\n" +
                    "  \"id\": \"kaktus.custom_plugin\",\n" +
                    "  \"name\": \"My Nothing Plugin\",\n" +
                    "  \"version\": \"1.0.0\",\n" +
                    "  \"author\": \"@nothinggram_dev\",\n" +
                    "  \"description\": \"Создано в Nothing Plugin Builder\",\n" +
                    "  \"minAppVersion\": \"0.1.0\",\n" +
                    "  \"permissions\": [\"ui\", \"send_messages\"]\n" +
                    "}\n"
            );
        }
    }

    private void clearSandbox() {
        File[] files = projectDir.listFiles();
        if (files != null) {
            for (File f : files) {
                deleteRecursive(f);
            }
        }
        activeFile = "plugin.py";
        initProjectSandbox();
    }

    private void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        f.delete();
    }

    private File safeProjectFile(String relPath) {
        if (TextUtils.isEmpty(relPath)) return null;
        String clean = relPath.trim().replace('\\', '/');
        while (clean.startsWith("/")) clean = clean.substring(1);
        if (clean.contains("..") || clean.isEmpty()) return null;
        if ("main.py".equals(clean)) clean = "plugin.py";
        return new File(projectDir, clean);
    }

    private List<String> listProjectFiles(boolean includeManifest) {
        List<String> out = new ArrayList<>();
        collectFiles(projectDir, "", includeManifest, out);
        return out;
    }

    private void collectFiles(File dir, String prefix, boolean includeManifest, List<String> out) {
        File[] list = dir.listFiles();
        if (list == null) return;
        Arrays.sort(list, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File f : list) {
            String rel = prefix.isEmpty() ? f.getName() : (prefix + "/" + f.getName());
            if (f.isDirectory()) {
                collectFiles(f, rel, includeManifest, out);
            } else if (includeManifest || !"metadata.json".equals(rel)) {
                out.add(rel);
            }
        }
    }

    private void loadFileIntoEditor(String relPath) {
        File f = safeProjectFile(relPath);
        if (f == null || !f.exists()) {
            relPath = "plugin.py";
            f = safeProjectFile(relPath);
        }
        activeFile = relPath;
        if (codeEdit != null && f != null) {
            codeEdit.setText(readTextFile(f));
        }
    }

    private void saveCurrentEditorToFile() {
        if (codeEdit == null || TextUtils.isEmpty(activeFile)) return;
        File f = safeProjectFile(activeFile);
        if (f != null) {
            writeTextFile(f, codeEdit.getText() != null ? codeEdit.getText().toString() : "");
        }
    }

    private void refreshFileChips(Context context) {
        if (fileChipsRow == null) return;
        fileChipsRow.removeAllViews();
        List<String> files = listProjectFiles(false);
        for (String rel : files) {
            TextView chip = createPill(context, rel, rel.equals(activeFile), v -> {
                saveCurrentEditorToFile();
                loadFileIntoEditor(rel);
                refreshFileChips(context);
            });
            fileChipsRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
        }
    }

    private void loadManifestToUi() {
        try {
            File metaFile = new File(projectDir, "metadata.json");
            JSONObject json = new JSONObject(readTextFile(metaFile));
            idEdit.setText(json.optString("id", "kaktus.custom_plugin"));
            nameEdit.setText(json.optString("name", "My Nothing Plugin"));
            verEdit.setText(json.optString("version", "1.0.0"));
            authorEdit.setText(json.optString("author", "@nothinggram_dev"));
            descEdit.setText(json.optString("description", ""));
            JSONArray perms = json.optJSONArray("permissions");
            List<String> list = new ArrayList<>();
            if (perms != null) {
                for (int i = 0; i < perms.length(); i++) {
                    list.add(perms.optString(i));
                }
            }
            permsEdit.setText(TextUtils.join(", ", list));
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private JSONObject saveManifestFromUi() {
        JSONObject json = new JSONObject();
        try {
            String id = idEdit != null ? idEdit.getText().toString().trim() : "kaktus.custom_plugin";
            String name = nameEdit != null ? nameEdit.getText().toString().trim() : "My Nothing Plugin";
            String ver = verEdit != null ? verEdit.getText().toString().trim() : "1.0.0";
            String author = authorEdit != null ? authorEdit.getText().toString().trim() : "@nothinggram_dev";
            String desc = descEdit != null ? descEdit.getText().toString().trim() : "";
            String permsRaw = permsEdit != null ? permsEdit.getText().toString() : "";

            json.put("id", TextUtils.isEmpty(id) ? "kaktus.custom_plugin" : id);
            json.put("name", TextUtils.isEmpty(name) ? "My Nothing Plugin" : name);
            json.put("version", TextUtils.isEmpty(ver) ? "1.0.0" : ver);
            json.put("author", TextUtils.isEmpty(author) ? "@nothinggram_dev" : author);
            json.put("description", desc);
            json.put("minAppVersion", "0.1.0");
            JSONArray permsArr = new JSONArray();
            for (String p : permsRaw.split(",")) {
                String clean = p.trim();
                if (!clean.isEmpty()) permsArr.put(clean);
            }
            json.put("permissions", permsArr);
            writeTextFile(new File(projectDir, "metadata.json"), json.toString(2));
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return json;
    }

    // =========================================================================
    // AI Agent loop (with markdown fence fix + Chaquopy syntax check)
    // =========================================================================

    private void runAgent(Context context, String goal) {
        if (agentRunning) return;
        if (TextUtils.isEmpty(NothingAiClient.getApiKey())) {
            showApiDialog(context);
            return;
        }
        saveCurrentEditorToFile();
        saveManifestFromUi();

        agentRunning = true;
        agentStopRequested = false;
        runBtn.setEnabled(false);
        runBtn.setAlpha(0.5f);
        stopBtn.setEnabled(true);
        stopBtn.setAlpha(1f);

        agentHistory.add(new NothingAiClient.ChatMessage("user", goal));
        appendLog("\n> " + goal);

        executor.execute(() -> {
            try {
                if (TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
                    NothingAiClient.ModelDiscoveryResult res = NothingAiClient.fetchModelsAndAutoPick();
                    if (TextUtils.isEmpty(res.recommendedModel)) {
                        AndroidUtilities.runOnUIThread(() -> {
                            finishAgentUi();
                            showModelPicker(context, res.allModels, () -> runAgent(context, goal));
                        });
                        return;
                    }
                    NothingAiClient.setSelectedModel(res.recommendedModel);
                    AndroidUtilities.runOnUIThread(this::refreshAiBadge);
                }

                for (int step = 1; step <= MAX_AGENT_STEPS; step++) {
                    if (agentStopRequested) {
                        appendLog("■ Остановлено.");
                        break;
                    }
                    appendLog("\n— Шаг " + step + "/" + MAX_AGENT_STEPS + "...");
                    String reply = NothingAiClient.generateReply(NothingKnowledgeBase.BUILDER_AGENT_SYSTEM_PROMPT, agentHistory, 0.22f);
                    agentHistory.add(new NothingAiClient.ChatMessage("assistant", reply));

                    String note = CMD_PATTERN.matcher(reply).replaceAll("").trim();
                    if (!note.isEmpty()) {
                        appendLog("● " + (note.length() > 360 ? note.substring(0, 360) + "..." : note));
                    }

                    List<AgentCmd> cmds = parseAgentCommands(reply);
                    if (cmds.isEmpty()) {
                        appendLog("✓ Агент завершил ответ.");
                        break;
                    }

                    StringBuilder feedback = new StringBuilder();
                    boolean done = false;
                    for (AgentCmd c : cmds) {
                        if (agentStopRequested) break;
                        String tag = TextUtils.isEmpty(c.arg) ? c.cmd : (c.cmd + ":" + c.arg);
                        appendLog("  ⚡ " + tag);
                        String res = executeCommand(context, c);
                        if ("DONE".equals(c.cmd)) {
                            done = true;
                            break;
                        }
                        String firstLine = res.contains("\n") ? res.substring(0, res.indexOf('\n')) : res;
                        appendLog("    ↳ " + (firstLine.length() > 140 ? firstLine.substring(0, 140) + "..." : firstLine));
                        feedback.append("[").append(tag).append("]\n").append(res).append("\n\n");
                    }

                    if (done) {
                        appendLog("\n🔴 Готово! Плагин собран/проверен (DONE).");
                        AndroidUtilities.runOnUIThread(() -> BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_plugins, NothingLocale.tr("AI finished!", "ИИ завершил задачу 🔴")).show());
                        break;
                    }
                    if (feedback.length() > 0 && !agentStopRequested) {
                        agentHistory.add(new NothingAiClient.ChatMessage("user", "РЕЗУЛЬТАТЫ КОМАНД:\n" + feedback));
                    }
                }
            } catch (NothingAiClient.ModelSelectionRequiredException ex) {
                AndroidUtilities.runOnUIThread(() -> {
                    finishAgentUi();
                    showModelPicker(context, ex.availableModels, () -> runAgent(context, goal));
                });
                return;
            } catch (Throwable t) {
                String msg = t.getMessage() != null ? t.getMessage() : t.toString();
                appendLog("\n✕ Ошибка: " + msg);
            } finally {
                AndroidUtilities.runOnUIThread(this::finishAgentUi);
            }
        });
    }

    private void finishAgentUi() {
        agentRunning = false;
        if (runBtn != null) {
            runBtn.setEnabled(true);
            runBtn.setAlpha(1f);
        }
        if (stopBtn != null) {
            stopBtn.setEnabled(false);
            stopBtn.setAlpha(0.5f);
        }
    }

    private static final class AgentCmd {
        final String cmd, arg, body;
        AgentCmd(String cmd, String arg, String body) {
            this.cmd = cmd;
            this.arg = arg;
            this.body = body;
        }
    }

    private List<AgentCmd> parseAgentCommands(String text) {
        List<AgentCmd> out = new ArrayList<>();
        Matcher m = CMD_PATTERN.matcher(text);
        while (m.find()) {
            if (m.group(1) != null) {
                String body = stripMarkdownFences(m.group(3));
                out.add(new AgentCmd(m.group(1), m.group(2).trim(), body));
            } else if (m.group(4) != null) {
                String body = stripMarkdownFences(m.group(5));
                out.add(new AgentCmd("SETMETA", "", body));
            } else if (m.group(6) != null) {
                out.add(new AgentCmd(m.group(6), m.group(7).trim(), ""));
            } else if (m.group(8) != null) {
                out.add(new AgentCmd(m.group(8), "", ""));
            }
        }
        return out;
    }

    /**
     * Prevents LLM markdown code-fence hallucinations (```python ... ```) from breaking plugin.py or metadata.json.
     */
    private static String stripMarkdownFences(String raw) {
        if (raw == null) return "";
        String s = raw;
        if (s.startsWith("\n")) s = s.substring(1);
        if (s.endsWith("\n")) s = s.substring(0, s.length() - 1);
        String trimmed = s.trim();
        if (trimmed.startsWith("```") && trimmed.endsWith("```")) {
            int firstNl = trimmed.indexOf('\n');
            if (firstNl > 0) {
                trimmed = trimmed.substring(firstNl + 1, trimmed.length() - 3).trim();
                return trimmed + "\n";
            }
        }
        return s;
    }

    private String executeCommand(Context context, AgentCmd c) {
        switch (c.cmd) {
            case "LSFILES": {
                List<String> files = listProjectFiles(true);
                return "FILES: " + (files.isEmpty() ? "(empty)" : TextUtils.join(", ", files));
            }
            case "MKFILE": {
                File f = safeProjectFile(c.arg);
                if (f == null) return "ERROR: invalid path";
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                if (!f.exists()) writeTextFile(f, "");
                AndroidUtilities.runOnUIThread(() -> refreshFileChips(context));
                return "OK: created " + c.arg;
            }
            case "WRFILE": {
                File f = safeProjectFile(c.arg);
                if (f == null) return "ERROR: invalid path";
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                writeTextFile(f, c.body);
                String targetName = "main.py".equals(c.arg) ? "plugin.py" : c.arg;
                AndroidUtilities.runOnUIThread(() -> {
                    refreshFileChips(context);
                    if (targetName.equals(activeFile) && codeEdit != null) {
                        codeEdit.setText(c.body);
                    }
                });
                return "OK: wrote " + c.body.length() + " chars to " + targetName;
            }
            case "APFILE": {
                File f = safeProjectFile(c.arg);
                if (f == null) return "ERROR: invalid path";
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                String combined = (f.exists() ? readTextFile(f) : "") + c.body;
                writeTextFile(f, combined);
                String targetName = "main.py".equals(c.arg) ? "plugin.py" : c.arg;
                AndroidUtilities.runOnUIThread(() -> {
                    refreshFileChips(context);
                    if (targetName.equals(activeFile) && codeEdit != null) {
                        codeEdit.setText(combined);
                    }
                });
                return "OK: appended " + c.body.length() + " chars to " + targetName;
            }
            case "RDFILE": {
                File f = safeProjectFile(c.arg);
                if (f == null || !f.isFile()) return "ERROR: file not found";
                String content = readTextFile(f);
                if (content.length() > 16000) content = content.substring(0, 16000);
                return "CONTENT(" + c.arg + "):\n" + content;
            }
            case "RMFILE": {
                if ("plugin.py".equals(c.arg) || "metadata.json".equals(c.arg)) {
                    return "ERROR: cannot remove " + c.arg;
                }
                File f = safeProjectFile(c.arg);
                if (f == null || !f.isFile()) return "ERROR: file not found";
                f.delete();
                AndroidUtilities.runOnUIThread(() -> refreshFileChips(context));
                return "OK: removed " + c.arg;
            }
            case "CHKPY": {
                File f = safeProjectFile(c.arg);
                if (f == null || !f.isFile()) return "ERROR: file not found";
                String err = NothingBridge.checkPythonSyntax(readTextFile(f), c.arg);
                return err == null ? ("OK: syntax valid for " + c.arg) : ("SYNTAX ERROR: " + err);
            }
            case "GETMETA": {
                return readTextFile(new File(projectDir, "metadata.json"));
            }
            case "SETMETA": {
                try {
                    JSONObject obj = new JSONObject(c.body);
                    writeTextFile(new File(projectDir, "metadata.json"), obj.toString(2));
                    AndroidUtilities.runOnUIThread(this::loadManifestToUi);
                    return "OK: metadata.json updated";
                } catch (Throwable t) {
                    return "ERROR: invalid metadata JSON: " + t.getMessage();
                }
            }
            case "BUILD": {
                File built = packageNplugSync();
                if (built == null) {
                    return "ERROR: build failed";
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (buildStatusView != null) {
                        buildStatusView.setText(NothingLocale.tr("Built: ", "Собрано: ") + built.getAbsolutePath());
                    }
                    installBuiltNplug(context, built);
                });
                return "OK: built " + built.getAbsolutePath();
            }
            case "DONE":
                return "DONE";
            default:
                return "ERROR: unknown command " + c.cmd;
        }
    }

    // =========================================================================
    // Packaging & Installing .nplug directly into NothingGram
    // =========================================================================

    private void buildAndInstallFromUi(Context context) {
        saveCurrentEditorToFile();
        saveManifestFromUi();

        // Check Python syntax for all .py files first
        for (String rel : listProjectFiles(false)) {
            if (rel.endsWith(".py")) {
                File f = safeProjectFile(rel);
                String err = NothingBridge.checkPythonSyntax(readTextFile(f), rel);
                if (err != null) {
                    AlertDialog.Builder ab = new AlertDialog.Builder(getParentActivity());
                    ab.setTitle("SyntaxError: " + rel);
                    ab.setMessage(err);
                    ab.setPositiveButton("OK", null);
                    showDialog(ab.create());
                    return;
                }
            }
        }

        File built = packageNplugSync();
        if (built == null) {
            Toast.makeText(context, NothingLocale.tr("Build failed", "Ошибка сборки .nplug"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (buildStatusView != null) {
            buildStatusView.setText(NothingLocale.tr("Built: ", "Собрано: ") + built.getAbsolutePath());
        }
        installBuiltNplug(context, built);
    }

    private File packageNplugSync() {
        try {
            File metaFile = new File(projectDir, "metadata.json");
            JSONObject meta = new JSONObject(readTextFile(metaFile));
            String rawName = meta.optString("name", meta.optString("id", "plugin"));
            String safeName = rawName.replaceAll("[^\\w\\-]", "_").replaceAll("^_+|_+$", "");
            if (safeName.isEmpty()) safeName = "custom_plugin";

            File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "NothingGram");
            if (!outDir.exists() && !outDir.mkdirs()) {
                outDir = new File(ApplicationLoader.applicationContext.getCacheDir(), "builder_dist");
                outDir.mkdirs();
            }
            File outNplug = new File(outDir, safeName + ".nplug");
            if (!outDir.canWrite()) {
                outDir = new File(ApplicationLoader.applicationContext.getCacheDir(), "builder_dist");
                outDir.mkdirs();
                outNplug = new File(outDir, safeName + ".nplug");
            }

            List<String> files = listProjectFiles(true);
            try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(outNplug)))) {
                byte[] buf = new byte[16384];
                for (String rel : files) {
                    File src = new File(projectDir, rel);
                    if (!src.isFile()) continue;
                    zos.putNextEntry(new ZipEntry(rel));
                    try (FileInputStream fis = new FileInputStream(src)) {
                        int n;
                        while ((n = fis.read(buf)) != -1) {
                            zos.write(buf, 0, n);
                        }
                    }
                    zos.closeEntry();
                }
            }
            return outNplug;
        } catch (Throwable t) {
            FileLog.e("NothingPluginBuilder package error", t);
            return null;
        }
    }

    private void installBuiltNplug(Context context, File nplugFile) {
        if (getParentActivity() != null) {
            NothingPluginInstallBottomSheet.show(getParentActivity(), nplugFile, () -> {
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_plugins, NothingLocale.tr("Plugin installed 🔴", "Плагин установлен 🔴")).show();
                if (onPluginInstalled != null) {
                    onPluginInstalled.run();
                }
            });
        }
    }

    // =========================================================================
    // Dialogs & AI discovery
    // =========================================================================

    private void autoDiscoverModel(Context context, boolean forceManualPicker) {
        if (TextUtils.isEmpty(NothingAiClient.getApiKey())) {
            if (forceManualPicker) showApiDialog(context);
            return;
        }
        if (forceManualPicker) {
            Toast.makeText(context, NothingLocale.tr("Loading models...", "Загрузка моделей..."), Toast.LENGTH_SHORT).show();
        }
        executor.execute(() -> {
            try {
                NothingAiClient.ModelDiscoveryResult res = NothingAiClient.fetchModelsAndAutoPick();
                AndroidUtilities.runOnUIThread(() -> {
                    if (!TextUtils.isEmpty(res.recommendedModel) && TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
                        NothingAiClient.setSelectedModel(res.recommendedModel);
                    }
                    refreshAiBadge();
                    if (forceManualPicker || TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
                        showModelPicker(context, res.allModels, null);
                    }
                });
            } catch (Throwable t) {
                if (forceManualPicker) {
                    AndroidUtilities.runOnUIThread(() -> Toast.makeText(context, String.valueOf(t.getMessage()), Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void showModelPicker(Context context, List<String> models, Runnable onPicked) {
        if (getParentActivity() == null || models == null || models.isEmpty()) return;
        CharSequence[] items = models.toArray(new CharSequence[0]);
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(NothingLocale.tr("Pick Model (" + models.size() + ")", "Выбор модели (" + models.size() + ")"));
        b.setItems(items, (d, w) -> {
            NothingAiClient.setSelectedModel(models.get(w));
            NothingAiClient.setAutoPickModel(false);
            refreshAiBadge();
            if (onPicked != null) onPicked.run();
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        showDialog(b.create());
    }

    private void showApiDialog(Context context) {
        if (getParentActivity() == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(NothingLocale.tr("[ AI API & KEY ]", "[ API-КЛЮЧ ДЛЯ BUILDER ]"));

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), AndroidUtilities.dp(8));

        final int[] providerRef = {NothingAiClient.getProviderMode()};
        String[] providerNames = NothingAiClient.getProviderModeTitles();
        TextView provBtn = createPill(context, NothingLocale.tr("Provider: ", "Провайдер: ") + providerNames[providerRef[0]], false, v -> {
            AlertDialog.Builder pb = new AlertDialog.Builder(getParentActivity());
            pb.setTitle(NothingLocale.tr("Provider", "Провайдер"));
            pb.setItems(providerNames, (d2, w2) -> {
                providerRef[0] = w2;
                ((TextView) v).setText(NothingLocale.tr("Provider: ", "Провайдер: ") + providerNames[w2]);
            });
            pb.show();
        });
        box.addView(provBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        EditText keyEt = new EditText(context);
        keyEt.setText(NothingAiClient.getApiKey());
        keyEt.setHint("AIza... / sk-ant-... / sk-or-... / gsk_...");
        keyEt.setTextColor(NothingTheme.textPrimary());
        keyEt.setHintTextColor(0x66FFFFFF);
        box.addView(keyEt, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        EditText baseEt = new EditText(context);
        baseEt.setText(NothingAiClient.getCustomBaseUrl());
        baseEt.setHint("Base URL (Custom)");
        baseEt.setTextColor(NothingTheme.textPrimary());
        baseEt.setHintTextColor(0x66FFFFFF);
        box.addView(baseEt, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        b.setView(box);
        b.setPositiveButton(NothingLocale.tr("Save & Auto-pick", "Сохранить и подобрать"), (d, w) -> {
            NothingAiClient.setProviderMode(providerRef[0]);
            NothingAiClient.setApiKey(keyEt.getText().toString().trim());
            NothingAiClient.setCustomBaseUrl(baseEt.getText().toString().trim());
            NothingAiClient.setSelectedModel("");
            NothingAiClient.setAutoPickModel(true);
            refreshAiBadge();
            autoDiscoverModel(context, false);
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        showDialog(b.create());
    }

    private void showTemplatesDialog(Context context) {
        if (getParentActivity() == null) return;
        final String[] names = new String[]{
                "Команда /hello",
                "Кнопка в меню 3 точек чата",
                "Настройки + автопрефикс on_send",
                "Асинхронная команда .ip"
        };
        final String[] codes = new String[]{
                "import nothinggram\n\n@nothinggram.on_command(\"hello\")\ndef on_hello(msg):\n    msg.text = \"Привет из NothingGram 🔴\"\n    return msg\n",
                "import nothinggram\n\n@nothinggram.on_chat_menu(\"Чат-инфо 🔴\")\ndef on_menu(chat_id):\n    chat = nothinggram.get_chat(chat_id)\n    nothinggram.bulletin(chat.title, f\"Сообщений: {chat.count_messages()}\")\n",
                "import nothinggram\n\nCFG = globals().get(\"config\") or nothinggram.config\n\n@nothinggram.settings\ndef create_settings():\n    return [\n        nothinggram.Header(\"НАСТРОЙКИ\"),\n        nothinggram.Switch(\"enabled\", \"Включить префикс\", default=True),\n        nothinggram.Input(\"prefix\", \"Префикс\", default=\"[N] \"),\n    ]\n\n@nothinggram.on_send\ndef on_send(msg):\n    if CFG.get(\"enabled\", True) and msg.text:\n        msg.text = str(CFG.get(\"prefix\", \"[N] \")) + msg.text\n    return msg\n",
                "import nothinggram\nimport urllib.request\n\n@nothinggram.async_task\ndef send_ip(chat_id):\n    try:\n        with urllib.request.urlopen(\"https://api.ipify.org\", timeout=6) as r:\n            ip = r.read().decode().strip()\n        nothinggram.send(chat_id, f\"IP: {ip}\")\n    except Exception as e:\n        nothinggram.bulletin(\"Ошибка\", str(e))\n\n@nothinggram.on_command(\"ip\")\ndef cmd_ip(msg):\n    send_ip(msg.chat_id)\n    msg.cancel()\n    return msg\n"
        };
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(NothingLocale.tr("Insert Template", "Вставить шаблон"));
        b.setItems(names, (d, w) -> {
            activeFile = "plugin.py";
            codeEdit.setText(codes[w]);
            saveCurrentEditorToFile();
            refreshFileChips(context);
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        showDialog(b.create());
    }

    private void showNewFileDialog(Context context) {
        if (getParentActivity() == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(NothingLocale.tr("New Project File", "Новый файл проекта"));
        EditText et = new EditText(context);
        et.setHint("helpers.py");
        et.setTextColor(NothingTheme.textPrimary());
        et.setHintTextColor(0x66FFFFFF);
        b.setView(et);
        b.setPositiveButton(NothingLocale.tr("Create", "Создать"), (d, w) -> {
            File f = safeProjectFile(et.getText().toString());
            if (f != null) {
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                if (!f.exists()) writeTextFile(f, "");
                saveCurrentEditorToFile();
                loadFileIntoEditor(et.getText().toString().trim());
                refreshFileChips(context);
            }
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        showDialog(b.create());
    }

    private void refreshAiBadge() {
        if (aiBadgeView == null) return;
        String key = NothingAiClient.getApiKey();
        String p = NothingAiClient.getProviderDisplayName(NothingAiClient.resolveEffectiveProvider());
        String m = NothingAiClient.getSelectedModel();
        if (TextUtils.isEmpty(key)) {
            aiBadgeView.setText(NothingLocale.tr("⚠ API key not set (tap API)", "⚠ API-ключ не задан (нажми API)"));
        } else {
            aiBadgeView.setText(p + "\n" + (TextUtils.isEmpty(m) ? NothingLocale.tr("Auto-picking fast model...", "Автоподбор быстрой модели...") : m));
        }
    }

    private void appendLog(String line) {
        AndroidUtilities.runOnUIThread(() -> {
            if (agentLogView == null) return;
            String cur = agentLogView.getText() != null ? agentLogView.getText().toString() : "";
            String next = cur.isEmpty() ? line : (cur + "\n" + line);
            if (next.length() > 14000) next = next.substring(next.length() - 14000);
            agentLogView.setText(next);
            if (agentLogScroll != null) {
                agentLogScroll.post(() -> agentLogScroll.fullScroll(View.FOCUS_DOWN));
            }
        });
    }

    private GradientDrawable createBorderCard(int radiusDp, boolean accent) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(NothingTheme.card());
        d.setCornerRadius(AndroidUtilities.dp(radiusDp));
        d.setStroke(AndroidUtilities.dp(1), accent ? 0xAAD71921 : NothingTheme.borderSubtle());
        return d;
    }

    private TextView createPill(Context context, String label, boolean accent, View.OnClickListener listener) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setSingleLine(true);
        tv.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(7), AndroidUtilities.dp(10), AndroidUtilities.dp(7));
        stylePill(tv, accent);
        tv.setOnClickListener(listener);
        return tv;
    }

    private void stylePill(TextView tv, boolean accent) {
        tv.setTextColor(accent ? (NothingTheme.isDarkMode() ? NothingTheme.COLOR_PURE_WHITE : NothingTheme.COLOR_NOTHING_RED) : NothingTheme.textPrimary());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(accent ? 0x2BD71921 : NothingTheme.pillBg());
        bg.setCornerRadius(AndroidUtilities.dp(8));
        bg.setStroke(AndroidUtilities.dp(1), accent ? 0xAAD71921 : NothingTheme.borderSubtle());
        tv.setBackground(bg);
    }

    private static String readTextFile(File f) {
        try (FileInputStream fis = new FileInputStream(f); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        }
    }

    private static void writeTextFile(File f, String content) {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write((content != null ? content : "").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
