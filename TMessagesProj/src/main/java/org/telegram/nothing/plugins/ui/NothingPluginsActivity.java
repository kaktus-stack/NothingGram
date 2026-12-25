package org.telegram.nothing.plugins.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.nothing.plugins.NothingBridge;
import org.telegram.nothing.plugins.NothingPluginManager;
import org.telegram.nothing.plugins.NothingPluginRecord;
import org.telegram.nothing.ui.NothingSwitch;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import android.content.Intent;
import org.telegram.ui.LaunchActivity;
import tw.nekomimi.nekogram.helpers.AppRestartHelper;

/**
 * NothingGram ( NOTHING ) PLUGINS Activity
 * Displays installed .nplug packages with custom cards, squircle icons,
 * title, version, description, clickable author links, and toggle switches.
 */
public class NothingPluginsActivity extends BaseFragment {

    private static final int MENU_INSTALL = 1;
    private static final int MENU_REFRESH = 2;
    private static final int MENU_DOCS = 3;
    private static final int MENU_CONSOLE = 4;
    private static final int MENU_BUILDER = 5;
    private static final int REQUEST_PICK_NPLUG = 1001;

    private RecyclerListView listView;
    private ListAdapter listAdapter;
    private LinearLayout emptyView;
    private TextView summaryText;
    private final List<NothingPluginRecord> pluginList = new ArrayList<>();

    @Override
    public boolean onFragmentCreate() {
        Context context = getParentActivity() != null ? getParentActivity() : org.telegram.messenger.ApplicationLoader.applicationContext;
        NothingPluginManager.getInstance().init(context);
        loadPlugins();
        return super.onFragmentCreate();
    }

    private void loadPlugins() {
        pluginList.clear();
        pluginList.addAll(NothingPluginManager.getInstance().getInstalledPlugins());
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
        updateEmptyState();
        updateSummaryBar();
    }

    private void updateEmptyState() {
        if (emptyView != null) {
            emptyView.setVisibility(pluginList.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void updateSummaryBar() {
        if (summaryText == null) return;
        int total = pluginList.size();
        int active = 0;
        for (int i = 0; i < total; i++) {
            if (pluginList.get(i).enabled) {
                active++;
            }
        }
        summaryText.setText(String.format(java.util.Locale.US, "[ %d PLUGINS • %d ACTIVE ]", total, active));
    }

    private GradientDrawable createCardBackground(int radiusPx, boolean enabled) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(NothingTheme.card());
        d.setCornerRadius(radiusPx);
        d.setStroke(AndroidUtilities.dp(1), enabled ? 0x66D71921 : NothingTheme.borderSubtle());
        return d;
    }

    private TextView createControlPill(Context context, String label, boolean accent, View.OnClickListener listener) {
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTypeface(NothingTheme.getNdotFont());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        btn.setTextColor(accent ? (NothingTheme.isDarkMode() ? NothingTheme.COLOR_PURE_WHITE : NothingTheme.COLOR_NOTHING_RED) : NothingTheme.textPrimary());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(accent ? 0x2BD71921 : NothingTheme.pillBg());
        bg.setCornerRadius(AndroidUtilities.dp(8));
        bg.setStroke(AndroidUtilities.dp(1), accent ? 0xAAD71921 : NothingTheme.borderSubtle());
        btn.setBackground(bg);
        btn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(6));
        btn.setSingleLine(true);
        btn.setOnClickListener(listener);
        return btn;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.NothingPluginsTitle));
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_INSTALL, R.drawable.msg_add);
        menu.addItem(MENU_BUILDER, R.drawable.msg_bot);
        menu.addItem(MENU_CONSOLE, R.drawable.msg_log);
        menu.addItem(MENU_REFRESH, R.drawable.msg_retry);
        menu.addItem(MENU_DOCS, R.drawable.msg_help);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_INSTALL) {
                    openFilePicker();
                } else if (id == MENU_BUILDER) {
                    presentFragment(new NothingPluginBuilderActivity(NothingPluginsActivity.this::loadPlugins));
                } else if (id == MENU_CONSOLE) {
                    presentFragment(new NothingPluginConsoleActivity());
                } else if (id == MENU_REFRESH) {
                    NothingPluginManager.getInstance().reloadPlugins(context);
                    loadPlugins();
                    BulletinFactory.of(NothingPluginsActivity.this).createSimpleBulletin(R.drawable.msg_plugins, getString(R.string.OK)).show();
                } else if (id == MENU_DOCS) {
                    openDocumentation();
                }
            }
        });

        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(NothingTheme.bg());

        // Sleek Nothing OS summary & quick-action bar
        LinearLayout topStrip = new LinearLayout(context);
        topStrip.setOrientation(LinearLayout.VERTICAL);
        topStrip.setBackgroundColor(NothingTheme.bg());
        topStrip.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));

        summaryText = new TextView(context);
        summaryText.setTypeface(NothingTheme.getNdotFont());
        summaryText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        summaryText.setTextColor(NothingTheme.textMuted());
        summaryText.setLetterSpacing(0.04f);
        topStrip.addView(summaryText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        updateSummaryBar();

        android.widget.HorizontalScrollView actionScroll = new android.widget.HorizontalScrollView(context);
        actionScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actionRow = new LinearLayout(context);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        actionRow.addView(createControlPill(context, "[ + INSTALL ]", true, v -> openFilePicker()),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        actionRow.addView(createControlPill(context, "[ ⚡ AI BUILDER ]", true, v -> presentFragment(new NothingPluginBuilderActivity(this::loadPlugins))),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        actionRow.addView(createControlPill(context, "[ CONSOLE ]", false, v -> presentFragment(new NothingPluginConsoleActivity())),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        actionRow.addView(createControlPill(context, "[ DOCS ]", false, v -> openDocumentation()),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        actionScroll.addView(actionRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        topStrip.addView(actionScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        outer.addView(topStrip, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View topDivider = new View(context);
        topDivider.setBackgroundColor(0x1FFFFFFF);
        outer.addView(topDivider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(NothingTheme.bg());

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setVerticalScrollBarEnabled(false);
        listView.setClipToPadding(false);
        listView.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(80));
        listView.setAdapter(listAdapter = new ListAdapter());
        root.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // Empty view
        emptyView = createEmptyView(context);
        root.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
        updateEmptyState();

        outer.addView(root, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1.0f));

        fragmentView = outer;
        return fragmentView;
    }

    private LinearLayout createEmptyView(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(AndroidUtilities.dp(32), AndroidUtilities.dp(32), AndroidUtilities.dp(32), AndroidUtilities.dp(32));

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.msg_plugins);
        icon.setColorFilter(NothingTheme.COLOR_NOTHING_RED);
        layout.addView(icon, LayoutHelper.createLinear(64, 64, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        TextView title = new TextView(context);
        title.setText(getString(R.string.NothingPluginsEmpty));
        title.setTextColor(NothingTheme.textPrimary());
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

        TextView desc = new TextView(context);
        desc.setText(org.telegram.nothing.NothingLocale.tr(
                "Tap '+' in the top right to install\nor place .nplug in /NothingGram/plugins/",
                "Нажмите «+» в правом верхнем углу для установки\nили поместите .nplug в /NothingGram/plugins/"
        ));
        desc.setTextColor(NothingTheme.textMuted());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(AndroidUtilities.dp(2), 1f);
        layout.addView(desc, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 20));

        TextView installBtn = createControlPill(context, "[ + УСТАНОВИТЬ .NPLUG ]", true, v -> openFilePicker());
        installBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        installBtn.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(10), AndroidUtilities.dp(18), AndroidUtilities.dp(10));
        layout.addView(installBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 10));

        TextView builderBtn = createControlPill(context, "[ ⚡ СОЗДАТЬ ПЛАГИН (AI BUILDER) ]", false, v -> presentFragment(new NothingPluginBuilderActivity(this::loadPlugins)));
        builderBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        builderBtn.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(10), AndroidUtilities.dp(18), AndroidUtilities.dp(10));
        layout.addView(builderBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 10));

        TextView docsBtn = new TextView(context);
        docsBtn.setText("[ 📖 ДОКУМЕНТАЦИЯ ПЛАГИНОВ ]");
        docsBtn.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        docsBtn.setTypeface(NothingTheme.getNdotFont());
        docsBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        docsBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        docsBtn.setOnClickListener(v -> openDocumentation());
        layout.addView(docsBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        return layout;
    }

    private void openDocumentation() {
        presentFragment(new NothingPluginDocsActivity());
    }

    private void openFilePicker() {
        if (getParentActivity() == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            getParentActivity().startActivityForResult(intent, REQUEST_PICK_NPLUG);
        } catch (Exception e) {
            try {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("*/*");
                getParentActivity().startActivityForResult(intent, REQUEST_PICK_NPLUG);
            } catch (Exception ex) {
                Toast.makeText(getParentActivity(), "Не удалось открыть проводник файлов", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_PICK_NPLUG && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null && getParentActivity() != null) {
                installPluginFromUri(uri);
            }
        }
    }

    private void installPluginFromUri(Uri uri) {
        if (getParentActivity() == null || uri == null) return;
        try {
            String fileName = "plugin.nplug";
            android.database.Cursor cursor = getParentActivity().getContentResolver().query(uri, null, null, null, null);
            if (cursor != null) {
                int nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIndex);
                }
                cursor.close();
            }
            NothingPluginInstallBottomSheet.show(getParentActivity(), uri, fileName, this::loadPlugins);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(getParentActivity(), "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDeletePlugin(NothingPluginRecord plugin) {
        if (getParentActivity() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.NothingPluginsDelete));
        builder.setMessage(String.format(getString(R.string.NothingPluginsDeleteConfirm), plugin.name));
        builder.setPositiveButton(getString(R.string.Delete), (d, w) -> {
            NothingPluginManager.getInstance().uninstallPlugin(getParentActivity(), plugin.id);
            loadPlugins();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, getString(R.string.OK)).show();
            promptRestartAfterUninstall(plugin.name);
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void promptRestartAfterUninstall(String pluginName) {
        if (getParentActivity() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Перезапуск NothingGram");
        builder.setMessage("Плагин «" + (pluginName != null ? pluginName : "Плагин") + "» удалён.\nРекомендуется перезапустить NothingGram для полной очистки компонентов и снятия хуков.");
        builder.setPositiveButton("Перезапустить сейчас", (dialog, which) -> {
            AppRestartHelper.triggerRebirth(getParentActivity(), new Intent(getParentActivity(), LaunchActivity.class));
        });
        builder.setNegativeButton("Позже", null);
        builder.show();
    }

    private void showPluginContextMenu(NothingPluginRecord plugin) {
        if (getParentActivity() == null || plugin == null) return;

        BottomSheet.Builder builder = new BottomSheet.Builder(getParentActivity(), false);
        builder.setApplyTopPadding(false);
        builder.setApplyBottomPadding(false);
        final BottomSheet[] sheetHolder = new BottomSheet[1];

        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(NothingTheme.bg());
        int pad = AndroidUtilities.dp(16);
        container.setPadding(pad, AndroidUtilities.dp(14), pad, AndroidUtilities.dp(20));

        // Header: Squircle icon + Title + Version + Author
        LinearLayout headerRow = new LinearLayout(getParentActivity());
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        SquircleIconView iconView = new SquircleIconView(getParentActivity());
        iconView.setIconPath(plugin.iconPath, plugin.name);
        headerRow.addView(iconView, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout headCol = new LinearLayout(getParentActivity());
        headCol.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleRow = new LinearLayout(getParentActivity());
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(getParentActivity());
        titleView.setText(plugin.name != null ? plugin.name : plugin.id);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setTypeface(NothingTheme.getNdotFont());
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleRow.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));

        TextView versionBadge = new TextView(getParentActivity());
        versionBadge.setText("v" + (plugin.version != null ? plugin.version : "1.0.0"));
        versionBadge.setTextColor(NothingTheme.textMuted());
        versionBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        versionBadge.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(4), 0xFF222222));
        versionBadge.setPadding(AndroidUtilities.dp(5), AndroidUtilities.dp(2), AndroidUtilities.dp(5), AndroidUtilities.dp(2));
        titleRow.addView(versionBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        headCol.addView(titleRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 2));

        TextView authorView = new TextView(getParentActivity());
        String authorDisplay = !TextUtils.isEmpty(plugin.author) ? plugin.author : "Community";
        authorView.setText(String.format(getString(R.string.NothingPluginsAuthor), authorDisplay));
        authorView.setTextColor(NothingTheme.textMuted());
        authorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        headCol.addView(authorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        headerRow.addView(headCol, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        container.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 0, 4, 12));

        // Divider
        View divider = new View(getParentActivity());
        divider.setBackgroundColor(NothingTheme.divider());
        container.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 8));

        // Action 0: Настройки плагина (если есть настройки)
        if (NothingBridge.hasPluginSettings(plugin.id)) {
            container.addView(createMenuRow(getParentActivity(), R.drawable.msg_settings, "Настройки плагина", "Конфигурация и параметры работы", false, v -> {
                if (sheetHolder[0] != null) sheetHolder[0].dismiss();
                presentFragment(new NothingPluginSettingsActivity(plugin.id));
            }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 2));
        }

        // Action 1: Описание и файлы
        container.addView(createMenuRow(getParentActivity(), R.drawable.msg_info, "Описание и файлы", "Полная информация, состав файлов и автор", false, v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            showPluginDetailsSheet(plugin);
        }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 2));

        // Action 2: Поделиться плагином
        container.addView(createMenuRow(getParentActivity(), R.drawable.msg_share, "Поделиться плагином", "Экспорт и отправка архива .nplug", false, v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            NothingPluginManager.getInstance().sharePlugin(getParentActivity(), plugin);
        }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 2));

        // Action 3: Удалить плагин
        container.addView(createMenuRow(getParentActivity(), R.drawable.msg_delete, "Удалить плагин", "Безвозвратно стереть с устройства", true, v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
            confirmDeletePlugin(plugin);
        }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 2));

        builder.setCustomView(container);
        BottomSheet sheet = builder.create();
        sheet.setBackgroundColor(NothingTheme.bg());
        sheetHolder[0] = sheet;
        sheet.show();
    }

    private LinearLayout createMenuRow(Context context, int iconRes, String title, String subtitle, boolean isDanger, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        row.setBackground(Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector), r, r));
        row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setColorFilter(new PorterDuffColorFilter(isDanger ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN));
        row.addView(icon, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextColor(isDanger ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.COLOR_PURE_WHITE);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        titleView.setTypeface(NothingTheme.getNdotFont());
        textCol.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 2));

        if (!TextUtils.isEmpty(subtitle)) {
            TextView subView = new TextView(context);
            subView.setText(subtitle);
            subView.setTextColor(NothingTheme.textMuted());
            subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            textCol.addView(subView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        row.addView(textCol, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        row.setOnClickListener(onClick);
        return row;
    }

    private void showPluginDetailsSheet(NothingPluginRecord plugin) {
        if (getParentActivity() == null || plugin == null) return;

        BottomSheet.Builder builder = new BottomSheet.Builder(getParentActivity(), false);
        builder.setApplyTopPadding(false);
        builder.setApplyBottomPadding(false);
        final BottomSheet[] sheetHolder = new BottomSheet[1];

        ScrollView scrollView = new ScrollView(getParentActivity());
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setBackgroundColor(NothingTheme.bg());

        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(18);
        container.setPadding(pad, AndroidUtilities.dp(14), pad, AndroidUtilities.dp(24));
        scrollView.addView(container);

        // Header
        LinearLayout headerRow = new LinearLayout(getParentActivity());
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        SquircleIconView iconView = new SquircleIconView(getParentActivity());
        iconView.setIconPath(plugin.iconPath, plugin.name);
        headerRow.addView(iconView, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout headCol = new LinearLayout(getParentActivity());
        headCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(getParentActivity());
        titleView.setText(plugin.name != null ? plugin.name : plugin.id);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleView.setTypeface(NothingTheme.getNdotFont());
        headCol.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 2));

        TextView versionView = new TextView(getParentActivity());
        versionView.setText("Версия: v" + (plugin.version != null ? plugin.version : "1.0.0"));
        versionView.setTextColor(NothingTheme.textMuted());
        versionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        headCol.addView(versionView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        headerRow.addView(headCol, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        container.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        int radius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());

        // 1. ОПИСАНИЕ
        TextView descHeader = createDetailsSectionHeader("ОПИСАНИЕ");
        container.addView(descHeader);

        LinearLayout descCard = new LinearLayout(getParentActivity());
        descCard.setBackground(Theme.createRoundRectDrawable(radius, NothingTheme.card()));
        descCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        TextView descBody = new TextView(getParentActivity());
        descBody.setText(!TextUtils.isEmpty(plugin.description) ? plugin.description : "Описание отсутствует");
        descBody.setTextColor(NothingTheme.textPrimary());
        descBody.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        descBody.setLineSpacing(AndroidUtilities.dp(2), 1.0f);
        descCard.addView(descBody, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        container.addView(descCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 2. ИНФОРМАЦИЯ И АВТОР
        TextView metaHeader = createDetailsSectionHeader("ИНФОРМАЦИЯ");
        container.addView(metaHeader);

        LinearLayout metaCard = new LinearLayout(getParentActivity());
        metaCard.setOrientation(LinearLayout.VERTICAL);
        metaCard.setBackground(Theme.createRoundRectDrawable(radius, NothingTheme.card()));
        metaCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        addMetaRow(metaCard, "ID пакета:", plugin.id);
        String authorText = !TextUtils.isEmpty(plugin.author) ? plugin.author : "Community";
        addMetaRow(metaCard, "Автор:", authorText);
        if (!TextUtils.isEmpty(plugin.minAppVersion)) {
            addMetaRow(metaCard, "Мин. версия NothingGram:", plugin.minAppVersion);
        }
        container.addView(metaCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 3. ФАЙЛЫ В ПЛАГИНЕ
        TextView filesHeader = createDetailsSectionHeader("ФАЙЛЫ В ПАКЕТЕ");
        container.addView(filesHeader);

        LinearLayout filesCard = new LinearLayout(getParentActivity());
        filesCard.setOrientation(LinearLayout.VERTICAL);
        filesCard.setBackground(Theme.createRoundRectDrawable(radius, NothingTheme.card()));
        filesCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        if (plugin.installDir != null) {
            File dir = new File(plugin.installDir);
            File[] files = dir.listFiles();
            if (files != null && files.length > 0) {
                for (File f : files) {
                    LinearLayout fRow = new LinearLayout(getParentActivity());
                    fRow.setOrientation(LinearLayout.HORIZONTAL);
                    fRow.setPadding(0, AndroidUtilities.dp(3), 0, AndroidUtilities.dp(3));

                    TextView fname = new TextView(getParentActivity());
                    fname.setText(f.getName());
                    fname.setTextColor(NothingTheme.textPrimary());
                    fname.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                    fname.setTypeface(NothingTheme.getNdotFont());
                    fRow.addView(fname, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

                    TextView fsize = new TextView(getParentActivity());
                    fsize.setText(formatFileSize(f.length()));
                    fsize.setTextColor(NothingTheme.textMuted());
                    fsize.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                    fRow.addView(fsize, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

                    filesCard.addView(fRow);
                }
            } else {
                TextView noFiles = new TextView(getParentActivity());
                noFiles.setText("Папка плагина пуста");
                noFiles.setTextColor(NothingTheme.textMuted());
                noFiles.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                filesCard.addView(noFiles);
            }
        }
        container.addView(filesCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        // Close Button
        TextView closeBtn = new TextView(getParentActivity());
        closeBtn.setText("[ ЗАКРЫТЬ ]");
        closeBtn.setTextColor(NothingTheme.textPrimary());
        closeBtn.setBackground(Theme.createRoundRectDrawable(radius, 0xFF1C1C1E));
        closeBtn.setTypeface(NothingTheme.getNdotFont());
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        closeBtn.setOnClickListener(v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        });
        container.addView(closeBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        builder.setCustomView(scrollView);
        BottomSheet sheet = builder.create();
        sheet.setBackgroundColor(NothingTheme.bg());
        sheetHolder[0] = sheet;
        sheet.show();
    }

    private TextView createDetailsSectionHeader(String title) {
        TextView tv = new TextView(getParentActivity());
        tv.setText(title);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(2), AndroidUtilities.dp(4), AndroidUtilities.dp(6));
        return tv;
    }

    private void addMetaRow(LinearLayout parent, String key, String value) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, AndroidUtilities.dp(3), 0, AndroidUtilities.dp(3));

        TextView keyView = new TextView(getParentActivity());
        keyView.setText(key);
        keyView.setTextColor(NothingTheme.textMuted());
        keyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        row.addView(keyView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));

        TextView valView = new TextView(getParentActivity());
        valView.setText(value);
        valView.setTextColor(NothingTheme.textPrimary());
        valView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        row.addView(valView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        parent.addView(row);
    }

    private static String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        char pre = "KMGTPE".charAt(exp - 1);
        return String.format(java.util.Locale.US, "%.1f %cB", bytes / Math.pow(1024, exp), pre);
    }

    /**
     * Card view for an installed plugin
     */
    private class PluginCardView extends FrameLayout {
        private final LinearLayout card;
        private final SquircleIconView iconView;
        private final View statusDot;
        private final TextView titleText;
        private final TextView versionBadge;
        private final TextView descText;
        private final TextView authorLink;
        private final ImageView settingsBtn;
        private final FrameLayout switchContainer;
        private final NothingSwitch enableSwitch;

        public PluginCardView(Context context) {
            super(context);
            setClipChildren(false);
            setClipToPadding(false);

            // AMOLED card container with 1dp Nothing hairline border
            card = new LinearLayout(context);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setClipChildren(false);
            card.setClipToPadding(false);
            int cardRadius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
            card.setBackground(createCardBackground(cardRadius, false));
            card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));

            // Squircle icon (semi-rounded square)
            iconView = new SquircleIconView(context);
            card.addView(iconView, LayoutHelper.createLinear(46, 46, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            // Info column
            LinearLayout infoCol = new LinearLayout(context);
            infoCol.setOrientation(LinearLayout.VERTICAL);

            // Row 1: Status dot + Name + Version badge
            LinearLayout titleRow = new LinearLayout(context);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            statusDot = new View(context);
            statusDot.setBackground(Theme.createCircleDrawable(AndroidUtilities.dp(6), NothingTheme.textMuted()));
            titleRow.addView(statusDot, LayoutHelper.createLinear(6, 6, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

            titleText = new TextView(context);
            titleText.setTextColor(NothingTheme.textPrimary());
            titleText.setTypeface(NothingTheme.getNdotFont());
            titleText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            titleText.setSingleLine(true);
            titleText.setEllipsize(TextUtils.TruncateAt.END);
            titleRow.addView(titleText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

            versionBadge = new TextView(context);
            versionBadge.setTextColor(NothingTheme.textPrimary());
            versionBadge.setTypeface(NothingTheme.getNdotFont());
            versionBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setColor(NothingTheme.pillBg());
            badgeBg.setCornerRadius(AndroidUtilities.dp(5));
            badgeBg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
            versionBadge.setBackground(badgeBg);
            versionBadge.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(2), AndroidUtilities.dp(6), AndroidUtilities.dp(2));
            titleRow.addView(versionBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            infoCol.addView(titleRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

            // Row 2: Description
            descText = new TextView(context);
            descText.setTextColor(NothingTheme.textMuted());
            descText.setTypeface(NothingTheme.getNtypeFont());
            descText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            descText.setMaxLines(2);
            descText.setLineSpacing(AndroidUtilities.dp(1), 1f);
            descText.setEllipsize(TextUtils.TruncateAt.END);
            infoCol.addView(descText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

            // Row 3: Author link
            authorLink = new TextView(context);
            authorLink.setTextColor(NothingTheme.COLOR_NOTHING_RED);
            authorLink.setTypeface(NothingTheme.getNtypeFont());
            authorLink.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            authorLink.setSingleLine(true);
            infoCol.addView(authorLink, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            card.addView(infoCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

            // Settings gear button (bordered Nothing pill when configurable)
            settingsBtn = new ImageView(context);
            settingsBtn.setImageResource(R.drawable.msg_settings);
            settingsBtn.setColorFilter(new PorterDuffColorFilter(NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN));
            GradientDrawable gearBg = new GradientDrawable();
            gearBg.setColor(NothingTheme.pillBg());
            gearBg.setCornerRadius(AndroidUtilities.dp(9));
            gearBg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
            settingsBtn.setBackground(gearBg);
            settingsBtn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8));
            settingsBtn.setVisibility(GONE);
            card.addView(settingsBtn, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

            // Nothing OS Pill Switch (48x28 dp inside touch container)
            switchContainer = new FrameLayout(context);
            switchContainer.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(6), AndroidUtilities.dp(2), AndroidUtilities.dp(6));
            switchContainer.setClipChildren(false);
            switchContainer.setClipToPadding(false);

            enableSwitch = new NothingSwitch(context);
            switchContainer.addView(enableSwitch, LayoutHelper.createFrame(48, 28, Gravity.CENTER));

            card.addView(switchContainer, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

            addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 14, 5, 14, 5));
        }

        private void applyCardVisualState(boolean enabled) {
            int cardRadius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
            card.setBackground(createCardBackground(cardRadius, enabled));
            statusDot.setBackground(Theme.createCircleDrawable(
                    AndroidUtilities.dp(6),
                    enabled ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted()));
        }

        public void bind(NothingPluginRecord plugin) {
            applyCardVisualState(plugin.enabled);

            titleText.setText(plugin.name != null ? plugin.name : plugin.id);
            versionBadge.setText("v" + (plugin.version != null ? plugin.version : "1.0.0"));
            descText.setText(plugin.description != null ? plugin.description : "");

            String authorDisplay = !TextUtils.isEmpty(plugin.author) ? plugin.author : "Community";
            authorLink.setText(String.format(getString(R.string.NothingPluginsAuthor), authorDisplay));

            if (!TextUtils.isEmpty(plugin.authorUrl)) {
                authorLink.setTextColor(NothingTheme.COLOR_NOTHING_RED);
                authorLink.setOnClickListener(v -> {
                    if (getParentActivity() != null) {
                        String url = plugin.authorUrl;
                        if (url.startsWith("@")) {
                            getMessagesController().openByUserName(url.substring(1), NothingPluginsActivity.this, 1);
                        } else if (url.contains("t.me/")) {
                            String username = url.substring(url.indexOf("t.me/") + 5);
                            getMessagesController().openByUserName(username, NothingPluginsActivity.this, 1);
                        } else {
                            Browser.openUrl(getParentActivity(), url);
                        }
                    }
                });
            } else {
                authorLink.setTextColor(NothingTheme.textMuted());
                authorLink.setOnClickListener(null);
            }

            // Load icon
            iconView.setIconPath(plugin.iconPath, plugin.name);

            // Settings button
            boolean hasSettings = NothingBridge.hasPluginSettings(plugin.id);
            settingsBtn.setVisibility(hasSettings ? VISIBLE : GONE);
            if (hasSettings) {
                settingsBtn.setOnClickListener(v -> presentFragment(new NothingPluginSettingsActivity(plugin.id)));
            } else {
                settingsBtn.setOnClickListener(null);
            }

            // Switch (NothingSwitch manages its own click via performClick; container delegates to it cleanly)
            enableSwitch.setOnCheckedChangeListener(null);
            enableSwitch.setChecked(plugin.enabled, false);
            enableSwitch.setOnCheckedChangeListener((view, isChecked) -> {
                plugin.enabled = isChecked;
                applyCardVisualState(isChecked);
                updateSummaryBar();
                Context ctx = getContext() != null ? getContext() : org.telegram.messenger.ApplicationLoader.applicationContext;
                NothingPluginManager.getInstance().setPluginEnabled(ctx, plugin.id, isChecked);
            });

            switchContainer.setFocusable(true);
            switchContainer.setClickable(true);
            switchContainer.setBackground(Theme.createSelectorDrawable(0x18FFFFFF, 7));
            switchContainer.setOnClickListener(v -> enableSwitch.performClick());
            switchContainer.setOnLongClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                showPluginContextMenu(plugin);
                return true;
            });

            card.setOnClickListener(v -> {
                if (NothingBridge.hasPluginSettings(plugin.id)) {
                    presentFragment(new NothingPluginSettingsActivity(plugin.id));
                } else {
                    enableSwitch.performClick();
                }
            });

            card.setOnLongClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                showPluginContextMenu(plugin);
                return true;
            });

            setOnLongClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                showPluginContextMenu(plugin);
                return true;
            });
        }
    }

    /**
     * Semicircular squircle icon view for plugin logo
     */
    private static class SquircleIconView extends View {
        private final Path clipPath = new Path();
        private final RectF rect = new RectF();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Bitmap iconBitmap;
        private String fallbackText = "N";

        public SquircleIconView(Context context) {
            super(context);
            textPaint.setColor(NothingTheme.textPrimary());
            textPaint.setTypeface(NothingTheme.getNdotFont());
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        public void setIconPath(String path, String name) {
            iconBitmap = null;
            if (!TextUtils.isEmpty(path)) {
                try {
                    iconBitmap = BitmapFactory.decodeFile(path);
                } catch (Exception e) {
                    iconBitmap = null;
                }
            }
            if (!TextUtils.isEmpty(name)) {
                fallbackText = name.substring(0, Math.min(name.length(), 2)).toUpperCase();
            } else {
                fallbackText = "N";
            }
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            clipPath.reset();
            rect.set(0, 0, w, h);
            float radius = AndroidUtilities.dp(14); // squircle corner
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            textPaint.setTextSize(h * 0.42f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.clipPath(clipPath);

            if (iconBitmap != null) {
                canvas.drawBitmap(iconBitmap, null, rect, paint);
            } else {
                // Fallback: AMOLED squircle with Nothing Red dot & initials
                paint.setColor(0xFF222222);
                canvas.drawRect(rect, paint);

                // Draw initials
                float y = (getHeight() / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f);
                canvas.drawText(fallbackText, getWidth() / 2f, y, textPaint);

                // Red glyph dot on top right
                paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                canvas.drawCircle(getWidth() - AndroidUtilities.dp(7), AndroidUtilities.dp(7), AndroidUtilities.dp(3), paint);
            }

            canvas.restore();
        }
    }

    private class ListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override
        public int getItemCount() {
            return pluginList.size();
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            PluginCardView card = new PluginCardView(parent.getContext());
            card.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(card);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            PluginCardView card = (PluginCardView) holder.itemView;
            card.bind(pluginList.get(position));
        }
    }
}
