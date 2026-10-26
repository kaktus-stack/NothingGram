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
import android.graphics.RectF;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.nothing.plugins.NothingPluginManager;
import org.telegram.nothing.plugins.NothingPluginRecord;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * NothingGram ( NOTHING ) PLUGINS Activity
 * Displays installed .nplug packages with custom cards, squircle icons,
 * title, version, description, clickable author links, and toggle switches.
 */
public class NothingPluginsActivity extends BaseFragment {

    private static final int MENU_INSTALL = 1;
    private static final int MENU_REFRESH = 2;
    private static final int MENU_DOCS = 3;
    private static final int REQUEST_PICK_NPLUG = 1001;

    private RecyclerListView listView;
    private ListAdapter listAdapter;
    private LinearLayout emptyView;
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
    }

    private void updateEmptyState() {
        if (emptyView != null) {
            emptyView.setVisibility(pluginList.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.NothingPluginsTitle));
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        actionBar.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_INSTALL, R.drawable.msg_add);
        menu.addItem(MENU_REFRESH, R.drawable.msg_retry);
        menu.addItem(MENU_DOCS, R.drawable.msg_help);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_INSTALL) {
                    openFilePicker();
                } else if (id == MENU_REFRESH) {
                    NothingPluginManager.getInstance().reloadPlugins(context);
                    loadPlugins();
                    BulletinFactory.of(NothingPluginsActivity.this).createSimpleBulletin(R.drawable.msg_plugins, getString(R.string.OK)).show();
                } else if (id == MENU_DOCS) {
                    openDocumentation();
                }
            }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);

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

        fragmentView = root;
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
        title.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

        TextView desc = new TextView(context);
        desc.setText(getString(R.string.NothingPluginsEmptyDesc));
        desc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        desc.setGravity(Gravity.CENTER);
        layout.addView(desc, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 24));

        TextView installBtn = new TextView(context);
        installBtn.setText("[ + " + getString(R.string.NothingPluginsInstall).toUpperCase() + " ]");
        installBtn.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        installBtn.setTypeface(NothingTheme.getNdotFont());
        installBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        installBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        installBtn.setBackgroundColor(0xFF1E1E1E);
        installBtn.setOnClickListener(v -> openFilePicker());
        layout.addView(installBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 12));

        TextView docsBtn = new TextView(context);
        docsBtn.setText("[ 📖 GITHUB DOCS ]");
        docsBtn.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        docsBtn.setTypeface(NothingTheme.getNdotFont());
        docsBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        docsBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        docsBtn.setOnClickListener(v -> openDocumentation());
        layout.addView(docsBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        return layout;
    }

    private void openDocumentation() {
        if (getParentActivity() != null) {
            Browser.openUrl(getParentActivity(), "https://github.com/risin42/NagramX/blob/main/PLUGINS_RU.md");
        }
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
        try {
            InputStream is = getParentActivity().getContentResolver().openInputStream(uri);
            if (is == null) {
                Toast.makeText(getParentActivity(), "Ошибка чтения файла", Toast.LENGTH_SHORT).show();
                return;
            }
            String fileName = "plugin.nplug";
            android.database.Cursor cursor = getParentActivity().getContentResolver().query(uri, null, null, null, null);
            if (cursor != null) {
                int nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIndex);
                }
                cursor.close();
            }

            NothingPluginRecord record = NothingPluginManager.getInstance().installNplugFromStream(getParentActivity(), is, fileName);
            loadPlugins();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_plugins,
                    String.format(getString(R.string.NothingPluginsInstalledSuccess), record.name)).show();
        } catch (Exception e) {
            e.printStackTrace();
            AlertDialog.Builder err = new AlertDialog.Builder(getParentActivity());
            err.setTitle(getString(R.string.ErrorOccurred));
            err.setMessage(String.format(getString(R.string.NothingPluginsInstallFailed), e.getMessage()));
            err.setPositiveButton(getString(R.string.OK), null);
            showDialog(err.create());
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
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /**
     * Card view for an installed plugin
     */
    private class PluginCardView extends FrameLayout {
        private final SquircleIconView iconView;
        private final TextView titleText;
        private final TextView versionBadge;
        private final TextView descText;
        private final TextView authorLink;
        private final SwitchCompat enableSwitch;

        public PluginCardView(Context context) {
            super(context);
            // AMOLED card container
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(16), 0xFF141414));
            card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));

            // Squircle icon (semi-rounded square)
            iconView = new SquircleIconView(context);
            card.addView(iconView, LayoutHelper.createLinear(54, 54, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            // Info column
            LinearLayout infoCol = new LinearLayout(context);
            infoCol.setOrientation(LinearLayout.VERTICAL);

            // Row 1: Name + Version badge
            LinearLayout titleRow = new LinearLayout(context);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            titleText = new TextView(context);
            titleText.setTextColor(NothingTheme.COLOR_PURE_WHITE);
            titleText.setTypeface(NothingTheme.getNdotFont());
            titleText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            titleText.setSingleLine(true);
            titleText.setEllipsize(TextUtils.TruncateAt.END);
            titleRow.addView(titleText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));

            versionBadge = new TextView(context);
            versionBadge.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
            versionBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
            versionBadge.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(4), 0xFF222222));
            versionBadge.setPadding(AndroidUtilities.dp(5), AndroidUtilities.dp(2), AndroidUtilities.dp(5), AndroidUtilities.dp(2));
            titleRow.addView(versionBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            infoCol.addView(titleRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

            // Row 2: Description
            descText = new TextView(context);
            descText.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
            descText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            descText.setMaxLines(2);
            descText.setEllipsize(TextUtils.TruncateAt.END);
            infoCol.addView(descText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

            // Row 3: Author link
            authorLink = new TextView(context);
            authorLink.setTextColor(0xFF50A7EA); // Telegram Accent Blue / Clickable
            authorLink.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            authorLink.setSingleLine(true);
            infoCol.addView(authorLink, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            card.addView(infoCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

            // Switch on right
            enableSwitch = new SwitchCompat(context);
            card.addView(enableSwitch, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

            addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 14, 6, 14, 6));
        }

        public void bind(NothingPluginRecord plugin) {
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
                authorLink.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
                authorLink.setOnClickListener(null);
            }

            // Load icon
            iconView.setIconPath(plugin.iconPath, plugin.name);

            // Switch
            enableSwitch.setOnCheckedChangeListener(null);
            enableSwitch.setChecked(plugin.enabled);
            enableSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
                Context ctx = getContext() != null ? getContext() : org.telegram.messenger.ApplicationLoader.applicationContext;
                NothingPluginManager.getInstance().setPluginEnabled(ctx, plugin.id, isChecked);
            });

            setOnLongClickListener(v -> {
                confirmDeletePlugin(plugin);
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
            textPaint.setColor(NothingTheme.COLOR_PURE_WHITE);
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
