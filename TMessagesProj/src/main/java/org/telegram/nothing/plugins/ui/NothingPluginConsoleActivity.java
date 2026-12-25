package org.telegram.nothing.plugins.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.nothing.plugins.NothingBridge;
import org.telegram.nothing.plugins.NothingPluginLog;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.List;

/**
 * Developer Console for NothingGram Plugins.
 * Displays live Chaquopy Python logs, ART method hook events,
 * uncaught errors, stack traces, and provides an interactive Python REPL.
 */
public class NothingPluginConsoleActivity extends BaseFragment implements NothingPluginLog.LogListener {

    private static final int MENU_CLEAR = 1;
    private static final int MENU_COPY = 2;

    private RecyclerListView listView;
    private LogAdapter adapter;
    private final List<NothingPluginLog.LogEntry> displayedEntries = new ArrayList<>();
    private int currentFilter = NothingPluginLog.TYPE_ALL;
    private String searchQuery = "";

    private TextView tabAll;
    private TextView tabErrors;
    private TextView tabHooks;
    private TextView tabPython;

    private EditText searchInput;
    private EditText codeInput;

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        NothingPluginLog.addListener(this);
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        NothingPluginLog.removeListener(this);
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("( NOTHING ) CONSOLE");
        actionBar.setSubtitle("Live Python & ART Hook Logs");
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

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_COPY) {
                    String fullLog = NothingPluginLog.dumpAllToString();
                    AndroidUtilities.addToClipboard(fullLog);
                    if (getParentActivity() != null) {
                        BulletinFactory.of(NothingPluginConsoleActivity.this).createSimpleBulletin(
                                R.drawable.msg_copy, "Все логи скопированы").show();
                    }
                } else if (id == MENU_CLEAR) {
                    NothingPluginLog.clear();
                    if (getParentActivity() != null) {
                        BulletinFactory.of(NothingPluginConsoleActivity.this).createSimpleBulletin(
                                R.drawable.msg_clear, "Консоль очищена").show();
                    }
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NothingTheme.bg());

        // 1. Filter Chips Row
        HorizontalScrollView filterScroll = new HorizontalScrollView(context);
        filterScroll.setHorizontalScrollBarEnabled(false);
        filterScroll.setBackgroundColor(NothingTheme.card());

        LinearLayout filterBar = new LinearLayout(context);
        filterBar.setOrientation(LinearLayout.HORIZONTAL);
        filterBar.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));

        tabAll = createFilterTab(context, "ВСЕ", NothingPluginLog.TYPE_ALL);
        tabErrors = createFilterTab(context, "ОШИБКИ", NothingPluginLog.TYPE_ERROR);
        tabHooks = createFilterTab(context, "АРТ-ХУКИ", NothingPluginLog.TYPE_HOOK);
        tabPython = createFilterTab(context, "PYTHON", NothingPluginLog.TYPE_PYTHON);

        filterBar.addView(tabAll, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        filterBar.addView(tabErrors, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        filterBar.addView(tabHooks, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        filterBar.addView(tabPython, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        filterScroll.addView(filterBar);
        root.addView(filterScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // 2. Search bar
        LinearLayout searchContainer = new LinearLayout(context);
        searchContainer.setOrientation(LinearLayout.HORIZONTAL);
        searchContainer.setGravity(Gravity.CENTER_VERTICAL);
        searchContainer.setBackgroundColor(NothingTheme.card());
        searchContainer.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(4), AndroidUtilities.dp(14), AndroidUtilities.dp(4));

        ImageView searchIcon = new ImageView(context);
        searchIcon.setImageResource(R.drawable.msg_search);
        searchIcon.setColorFilter(NothingTheme.textMuted());
        searchContainer.addView(searchIcon, LayoutHelper.createLinear(18, 18, 0, 0, 10, 0));

        searchInput = new EditText(context);
        searchInput.setHint("Поиск по логам...");
        searchInput.setHintTextColor(NothingTheme.textMuted());
        searchInput.setTextColor(NothingTheme.textPrimary());
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        searchInput.setBackground(null);
        searchInput.setSingleLine(true);
        searchInput.setTypeface(Typeface.MONOSPACE);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim() : "";
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
        searchContainer.addView(searchInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        root.addView(searchContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // 3. Log ListView
        listView = new RecyclerListView(context);
        LinearLayoutManager llm = new LinearLayoutManager(context);
        llm.setStackFromEnd(true);
        listView.setLayoutManager(llm);
        listView.setVerticalScrollBarEnabled(true);
        listView.setAdapter(adapter = new LogAdapter());
        root.addView(listView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1.0f));

        // 4. Interactive Python Runner at Bottom
        LinearLayout execBar = new LinearLayout(context);
        execBar.setOrientation(LinearLayout.HORIZONTAL);
        execBar.setGravity(Gravity.CENTER_VERTICAL);
        execBar.setBackgroundColor(NothingTheme.card());
        execBar.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(8));

        TextView promptPrefix = new TextView(context);
        promptPrefix.setText(">");
        promptPrefix.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        promptPrefix.setTypeface(Typeface.MONOSPACE);
        promptPrefix.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        promptPrefix.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(6), 0);
        execBar.addView(promptPrefix, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        codeInput = new EditText(context);
        codeInput.setHint("Python REPL (e.g. 2+2 or nothinggram.log('hi'))");
        codeInput.setHintTextColor(NothingTheme.textMuted());
        codeInput.setTextColor(NothingTheme.textPrimary());
        codeInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        codeInput.setBackground(null);
        codeInput.setSingleLine(true);
        codeInput.setTypeface(Typeface.MONOSPACE);
        execBar.addView(codeInput, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

        TextView runBtn = new TextView(context);
        runBtn.setText("[ ▶ RUN ]");
        runBtn.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        runBtn.setTypeface(NothingTheme.getNdotFont());
        runBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        runBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(6));
        runBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(4), NothingTheme.pillBg()));
        runBtn.setOnClickListener(v -> executePythonInput());
        execBar.addView(runBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        root.addView(execBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        updateTabSelection();
        applyFilters();

        fragmentView = root;
        return fragmentView;
    }

    private TextView createFilterTab(Context context, String label, int filterType) {
        TextView tab = new TextView(context);
        tab.setText(label);
        tab.setTypeface(NothingTheme.getNdotFont());
        tab.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tab.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        tab.setOnClickListener(v -> {
            currentFilter = filterType;
            updateTabSelection();
            applyFilters();
        });
        return tab;
    }

    private void updateTabSelection() {
        styleTab(tabAll, currentFilter == NothingPluginLog.TYPE_ALL);
        styleTab(tabErrors, currentFilter == NothingPluginLog.TYPE_ERROR);
        styleTab(tabHooks, currentFilter == NothingPluginLog.TYPE_HOOK);
        styleTab(tabPython, currentFilter == NothingPluginLog.TYPE_PYTHON);
    }

    private void styleTab(TextView tab, boolean selected) {
        if (tab == null) return;
        if (selected) {
            tab.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(4), NothingTheme.COLOR_NOTHING_RED));
            tab.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        } else {
            tab.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(4), NothingTheme.pillBg()));
            tab.setTextColor(NothingTheme.textSecondary());
        }
    }

    private void applyFilters() {
        displayedEntries.clear();
        displayedEntries.addAll(NothingPluginLog.getEntries(currentFilter, searchQuery));
        if (adapter != null) {
            adapter.notifyDataSetChanged();
            if (!displayedEntries.isEmpty() && listView != null) {
                listView.scrollToPosition(displayedEntries.size() - 1);
            }
        }
    }

    private void executePythonInput() {
        if (codeInput == null) return;
        String code = codeInput.getText() != null ? codeInput.getText().toString().trim() : "";
        if (TextUtils.isEmpty(code)) return;

        NothingPluginLog.python("REPL", ">>> " + code);
        codeInput.setText("");

        Utilities.globalQueue.postRunnable(() -> {
            String output = NothingBridge.evalPython(code);
            AndroidUtilities.runOnUIThread(() -> {
                if (output != null && !output.isEmpty()) {
                    NothingPluginLog.python("REPL", output);
                }
            });
        });
    }

    @Override
    public void onNewLogEntry(NothingPluginLog.LogEntry entry) {
        if (currentFilter != NothingPluginLog.TYPE_ALL && entry.type != currentFilter) {
            return;
        }
        if (!TextUtils.isEmpty(searchQuery)) {
            String q = searchQuery.toLowerCase();
            if (!entry.tag.toLowerCase().contains(q) && !entry.message.toLowerCase().contains(q)) {
                return;
            }
        }
        displayedEntries.add(entry);
        if (adapter != null) {
            adapter.notifyItemInserted(displayedEntries.size() - 1);
            if (listView != null) {
                listView.smoothScrollToPosition(displayedEntries.size() - 1);
            }
        }
    }

    @Override
    public void onLogsCleared() {
        displayedEntries.clear();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private class LogAdapter extends RecyclerListView.SelectionAdapter {

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @Override
        public int getItemCount() {
            return displayedEntries.size();
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            LogItemView itemView = new LogItemView(parent.getContext());
            return new RecyclerListView.Holder(itemView);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            LogItemView view = (LogItemView) holder.itemView;
            view.bind(displayedEntries.get(position));
        }
    }

    private class LogItemView extends LinearLayout {
        private final TextView timeText;
        private final TextView badgeText;
        private final TextView tagText;
        private final TextView msgText;
        private final TextView traceText;

        public LogItemView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(4), AndroidUtilities.dp(12), AndroidUtilities.dp(4));

            LinearLayout headerRow = new LinearLayout(context);
            headerRow.setOrientation(HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);

            timeText = new TextView(context);
            timeText.setTextColor(0xFF777777);
            timeText.setTypeface(Typeface.MONOSPACE);
            timeText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
            headerRow.addView(timeText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

            badgeText = new TextView(context);
            badgeText.setTypeface(Typeface.MONOSPACE);
            badgeText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
            headerRow.addView(badgeText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

            tagText = new TextView(context);
            tagText.setTextColor(NothingTheme.textPrimary());
            tagText.setTypeface(Typeface.MONOSPACE);
            tagText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            headerRow.addView(tagText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 2));

            msgText = new TextView(context);
            msgText.setTextColor(NothingTheme.textSecondary());
            msgText.setTypeface(Typeface.MONOSPACE);
            msgText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            msgText.setTextIsSelectable(true);
            addView(msgText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            traceText = new TextView(context);
            traceText.setTextColor(0xFFFF6B6B);
            traceText.setTypeface(Typeface.MONOSPACE);
            traceText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            traceText.setVisibility(GONE);
            traceText.setTextIsSelectable(true);
            addView(traceText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            setOnLongClickListener(v -> {
                if (msgText.getText() != null) {
                    AndroidUtilities.addToClipboard(msgText.getText().toString());
                    Toast.makeText(context, "Строка скопирована", Toast.LENGTH_SHORT).show();
                }
                return true;
            });
        }

        public void bind(NothingPluginLog.LogEntry entry) {
            timeText.setText(entry.getFormattedTime());
            badgeText.setText(entry.getTypeBadge());

            switch (entry.type) {
                case NothingPluginLog.TYPE_ERROR:
                    badgeText.setTextColor(0xFFFF3B30);
                    tagText.setTextColor(0xFFFF3B30);
                    break;
                case NothingPluginLog.TYPE_HOOK:
                    badgeText.setTextColor(0xFF00E5FF);
                    tagText.setTextColor(0xFF00E5FF);
                    break;
                case NothingPluginLog.TYPE_PYTHON:
                    badgeText.setTextColor(0xFFFFD600);
                    tagText.setTextColor(0xFFFFD600);
                    break;
                case NothingPluginLog.TYPE_INFO:
                default:
                    badgeText.setTextColor(0xFF00E676);
                    tagText.setTextColor(NothingTheme.textPrimary());
                    break;
            }

            tagText.setText("[" + entry.tag + "]");
            msgText.setText(entry.message);

            if (!TextUtils.isEmpty(entry.trace)) {
                traceText.setVisibility(VISIBLE);
                traceText.setText(entry.trace);
            } else {
                traceText.setVisibility(GONE);
            }
        }
    }
}
