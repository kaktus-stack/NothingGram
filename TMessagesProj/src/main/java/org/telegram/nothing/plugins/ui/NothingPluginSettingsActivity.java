package org.telegram.nothing.plugins.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chaquo.python.PyObject;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.nothing.plugins.NothingBridge;
import org.telegram.nothing.plugins.NothingPluginManager;
import org.telegram.nothing.plugins.NothingPluginRecord;
import org.telegram.nothing.ui.NothingSwitch;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Nothing OS AMOLED Settings Screen for NothingGram plugins.
 * Dynamically renders declarative settings (Headers, Switches, Sliders,
 * Selectors, Inputs, and Custom Views) with Nothing aesthetic.
 */
public class NothingPluginSettingsActivity extends BaseFragment {

    private final String pluginId;
    private NothingPluginRecord pluginRecord;
    private LinearLayout contentLayout;
    private ScrollView scrollView;

    public NothingPluginSettingsActivity(String pluginId) {
        this.pluginId = pluginId;
    }

    @Override
    public boolean onFragmentCreate() {
        if (pluginId != null) {
            pluginRecord = NothingPluginManager.getInstance().getPlugin(pluginId);
        }
        return super.onFragmentCreate();
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        String title = pluginRecord != null ? pluginRecord.name : "Настройки плагина";
        actionBar.setTitle(title);
        actionBar.setSubtitle("НАСТРОЙКИ ПЛАГИНА");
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

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(NothingTheme.bg());

        scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        org.telegram.nothing.visuals.NothingMotionBlurController.attachScrollView(scrollView);
        scrollView.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(40));

        contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setClipChildren(false);
        contentLayout.setClipToPadding(false);
        scrollView.addView(contentLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        root.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        buildSettingsUI(context);

        fragmentView = root;
        return fragmentView;
    }

    private GradientDrawable createCardDrawable(int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(NothingTheme.card());
        d.setCornerRadius(radiusPx);
        d.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
        return d;
    }

    private void buildSettingsUI(Context context) {
        contentLayout.removeAllViews();
        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());

        // Header card with plugin info
        if (pluginRecord != null) {
            LinearLayout infoCard = new LinearLayout(context);
            infoCard.setOrientation(LinearLayout.HORIZONTAL);
            infoCard.setGravity(Gravity.CENTER_VERTICAL);
            infoCard.setBackground(createCardDrawable(r));
            infoCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

            ImageView icon = new ImageView(context);
            icon.setImageResource(R.drawable.msg_plugins);
            icon.setColorFilter(NothingTheme.COLOR_NOTHING_RED);
            infoCard.addView(icon, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            LinearLayout infoCol = new LinearLayout(context);
            infoCol.setOrientation(LinearLayout.VERTICAL);

            TextView nameTv = new TextView(context);
            nameTv.setText(pluginRecord.name);
            nameTv.setTextColor(NothingTheme.textPrimary());
            nameTv.setTypeface(NothingTheme.getNdotFont());
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            infoCol.addView(nameTv);

            if (!TextUtils.isEmpty(pluginRecord.description)) {
                TextView descTv = new TextView(context);
                descTv.setText(pluginRecord.description);
                descTv.setTextColor(NothingTheme.textMuted());
                descTv.setTypeface(NothingTheme.getNtypeFont());
                descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                descTv.setLineSpacing(AndroidUtilities.dp(2), 1f);
                infoCol.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
            }

            infoCard.addView(infoCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));
            contentLayout.addView(infoCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 6, 14, 12));
        }

        // Query settings items from Python
        List<PyObject> items = NothingBridge.getPluginSettingsItems(pluginId);
        if (items == null || items.isEmpty()) {
            TextView emptyTv = new TextView(context);
            emptyTv.setText("У этого плагина нет настраиваемых параметров");
            emptyTv.setTextColor(NothingTheme.textMuted());
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(36), AndroidUtilities.dp(24), AndroidUtilities.dp(24));
            contentLayout.addView(emptyTv);
            return;
        }

        for (PyObject item : items) {
            try {
                String type = item.get("__class__").get("__name__").toString();
                switch (type) {
                    case "Header":
                        addHeader(context, item);
                        break;
                    case "Switch":
                        addSwitch(context, item);
                        break;
                    case "Slider":
                        addSlider(context, item);
                        break;
                    case "Selector":
                        addSelector(context, item);
                        break;
                    case "Input":
                    case "EditText":
                        addInput(context, item);
                        break;
                    case "Custom":
                        addCustom(context, item);
                        break;
                    case "Divider":
                        addDivider(context, item);
                        break;
                    default:
                        // Fallback check attributes
                        if (item.containsKey("key") && item.containsKey("items")) {
                            addSelector(context, item);
                        } else if (item.containsKey("key") && item.containsKey("step")) {
                            addSlider(context, item);
                        } else if (item.containsKey("key")) {
                            addSwitch(context, item);
                        }
                        break;
                }
            } catch (Throwable t) {
                FileLog.e("NothingPluginSettingsActivity: Error rendering setting item", t);
            }
        }
    }

    private void addHeader(Context context, PyObject item) {
        String text = item.containsKey("text") ? item.get("text").toString() : (item.containsKey("title") ? item.get("title").toString() : "");
        TextView header = new TextView(context);
        header.setText(text.toUpperCase());
        header.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        header.setTypeface(NothingTheme.getNdotFont());
        header.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        header.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(6));
        contentLayout.addView(header);
    }

    private void addDivider(Context context, PyObject item) {
        String text = item.containsKey("text") && item.get("text") != null ? item.get("text").toString() : null;
        if (!TextUtils.isEmpty(text)) {
            TextView tv = new TextView(context);
            tv.setText(text);
            tv.setTextColor(NothingTheme.textMuted());
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            tv.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(8), AndroidUtilities.dp(18), AndroidUtilities.dp(8));
            contentLayout.addView(tv);
        } else {
            View div = new View(context);
            div.setBackgroundColor(NothingTheme.divider());
            contentLayout.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 6, 14, 6));
        }
    }

    private void addSwitch(Context context, PyObject item) {
        String key = item.get("key").toString();
        String text = item.containsKey("text") ? item.get("text").toString() : (item.containsKey("title") ? item.get("title").toString() : key);
        String subtext = item.containsKey("subtext") && item.get("subtext") != null ? item.get("subtext").toString() : null;
        boolean defVal = item.containsKey("default") ? item.get("default").toBoolean() : false;
        boolean currentVal = NothingBridge.getPluginConfigBoolean(pluginId, key, defVal);

        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setBackground(createCardDrawable(r));
        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(text);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setTypeface(NothingTheme.getNtypeFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        textCol.addView(titleView);

        if (!TextUtils.isEmpty(subtext)) {
            TextView subView = new TextView(context);
            subView.setText(subtext);
            subView.setTextColor(NothingTheme.textMuted());
            subView.setTypeface(NothingTheme.getNtypeFont());
            subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            subView.setLineSpacing(AndroidUtilities.dp(1), 1f);
            textCol.addView(subView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        }

        row.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        NothingSwitch sw = new NothingSwitch(context);
        sw.setChecked(currentVal, false);
        sw.setOnCheckedChangeListener((view, isChecked) -> {
            NothingBridge.setPluginConfigBoolean(pluginId, key, isChecked);
            callOnChange(item, isChecked);
        });

        row.setOnClickListener(v -> sw.performClick());
        row.addView(sw, LayoutHelper.createLinear(48, 28, Gravity.CENTER_VERTICAL, 0, 0, 2, 0));

        contentLayout.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 4));
    }

    private void addSlider(Context context, PyObject item) {
        String key = item.get("key").toString();
        String text = item.containsKey("text") ? item.get("text").toString() : (item.containsKey("title") ? item.get("title").toString() : key);
        double min = item.containsKey("min") ? item.get("min").toDouble() : 0.0;
        double max = item.containsKey("max") ? item.get("max").toDouble() : 100.0;
        double step = item.containsKey("step") ? item.get("step").toDouble() : 1.0;
        double defVal = item.containsKey("default") ? item.get("default").toDouble() : min;
        double currentVal = NothingBridge.getPluginConfigDouble(pluginId, key, defVal);

        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createCardDrawable(r));
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(text);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setTypeface(NothingTheme.getNtypeFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        topRow.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

        TextView valView = new TextView(context);
        valView.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        valView.setTypeface(NothingTheme.getNdotFont());
        valView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        valView.setText(formatSliderVal(currentVal, step));
        topRow.addView(valView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        card.addView(topRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        SeekBar seekBar = new SeekBar(context);
        int stepsCount = (int) Math.round((max - min) / step);
        seekBar.setMax(Math.max(1, stepsCount));
        int currentProgress = (int) Math.round((currentVal - min) / step);
        seekBar.setProgress(Math.max(0, Math.min(stepsCount, currentProgress)));

        // Style SeekBar in Nothing Red
        seekBar.getProgressDrawable().setColorFilter(new PorterDuffColorFilter(NothingTheme.COLOR_NOTHING_RED, PorterDuff.Mode.SRC_IN));
        if (seekBar.getThumb() != null) {
            seekBar.getThumb().setColorFilter(new PorterDuffColorFilter(NothingTheme.textPrimary(), PorterDuff.Mode.SRC_IN));
        }

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    double calculated = min + (progress * step);
                    valView.setText(formatSliderVal(calculated, step));
                    NothingBridge.setPluginConfigDouble(pluginId, key, calculated);
                    callOnChange(item, calculated);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {}

            @Override
            public void onStopTrackingTouch(SeekBar sb) {}
        });

        card.addView(seekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        contentLayout.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 3, 14, 3));
    }

    private static String formatSliderVal(double val, double step) {
        if (step >= 1.0 && Math.floor(val) == val) {
            return String.valueOf((long) val);
        }
        return String.format(java.util.Locale.US, "%.1f", val);
    }

    private void addSelector(Context context, PyObject item) {
        String key = item.get("key").toString();
        String text = item.containsKey("text") ? item.get("text").toString() : (item.containsKey("title") ? item.get("title").toString() : key);
        List<String> options = new ArrayList<>();
        if (item.containsKey("items")) {
            for (PyObject opt : item.get("items").asList()) {
                options.add(opt.toString());
            }
        }
        int defVal = item.containsKey("default") ? item.get("default").toInt() : 0;
        int currentVal = (int) NothingBridge.getPluginConfigLong(pluginId, key, defVal);
        if (currentVal < 0 || currentVal >= options.size()) currentVal = 0;

        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(createCardDrawable(r));
        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        TextView titleView = new TextView(context);
        titleView.setText(text);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setTypeface(NothingTheme.getNtypeFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        row.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

        TextView valBadge = new TextView(context);
        String currentLabel = options.size() > currentVal ? options.get(currentVal) : String.valueOf(currentVal);
        valBadge.setText(currentLabel + "  ▼");
        valBadge.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        valBadge.setTypeface(NothingTheme.getNdotFont());
        valBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        row.addView(valBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        final int selectedIdx = currentVal;
        row.setOnClickListener(v -> {
            BottomSheet.Builder builder = new BottomSheet.Builder(context, false);
            LinearLayout sheetLayout = new LinearLayout(context);
            sheetLayout.setOrientation(LinearLayout.VERTICAL);
            sheetLayout.setBackgroundColor(NothingTheme.bg());
            sheetLayout.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(20));

            TextView h = new TextView(context);
            h.setText(text.toUpperCase());
            h.setTextColor(NothingTheme.COLOR_NOTHING_RED);
            h.setTypeface(NothingTheme.getNdotFont());
            h.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            sheetLayout.addView(h, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

            final BottomSheet[] sheetRef = new BottomSheet[1];
            for (int i = 0; i < options.size(); i++) {
                final int optIndex = i;
                String optName = options.get(i);
                TextView optView = new TextView(context);
                optView.setText(optName);
                optView.setTextColor(optIndex == selectedIdx ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textPrimary());
                optView.setTypeface(NothingTheme.getNtypeFont());
                optView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                optView.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12));
                optView.setBackground(Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector), r, r));
                optView.setOnClickListener(v2 -> {
                    NothingBridge.setPluginConfigLong(pluginId, key, optIndex);
                    valBadge.setText(optName + "  ▼");
                    callOnChange(item, optIndex);
                    if (sheetRef[0] != null) sheetRef[0].dismiss();
                });
                sheetLayout.addView(optView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }

            builder.setCustomView(sheetLayout);
            sheetRef[0] = builder.create();
            sheetRef[0].show();
        });

        contentLayout.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 4));
    }

    private void addInput(Context context, PyObject item) {
        String key = item.get("key").toString();
        String text = item.containsKey("text") ? item.get("text").toString() : (item.containsKey("title") ? item.get("title").toString() : key);
        String defVal = item.containsKey("default") && item.get("default") != null ? item.get("default").toString() : "";
        String currentVal = NothingBridge.getPluginConfigString(pluginId, key, defVal);

        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(createCardDrawable(r));
        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        TextView titleView = new TextView(context);
        titleView.setText(text);
        titleView.setTextColor(NothingTheme.textPrimary());
        titleView.setTypeface(NothingTheme.getNtypeFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        row.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

        TextView valView = new TextView(context);
        valView.setText(!TextUtils.isEmpty(currentVal) ? currentVal : "Изменить...");
        valView.setTextColor(NothingTheme.textMuted());
        valView.setTypeface(NothingTheme.getNtypeFont());
        valView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        row.addView(valView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        row.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(text);
            EditText et = new EditText(context);
            et.setText(currentVal);
            et.setTextColor(NothingTheme.textPrimary());
            builder.setView(et);
            builder.setPositiveButton("Сохранить", (d, w) -> {
                String newVal = et.getText().toString();
                NothingBridge.setPluginConfigString(pluginId, key, newVal);
                valView.setText(!TextUtils.isEmpty(newVal) ? newVal : "Изменить...");
                callOnChange(item, newVal);
            });
            builder.setNegativeButton("Отмена", null);
            showDialog(builder.create());
        });

        contentLayout.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 4));
    }

    private void addCustom(Context context, PyObject item) {
        View customView = null;
        try {
            if (item.containsKey("view") && item.get("view") != null && !item.get("view").toString().equals("None")) {
                customView = item.get("view").toJava(View.class);
            } else if (item.containsKey("builder") && item.get("builder") != null) {
                PyObject res = item.get("builder").call(context);
                if (res != null) customView = res.toJava(View.class);
            } else if (item.containsKey("factory") && item.get("factory") != null) {
                PyObject f = item.get("factory");
                if (f.containsKey("create_view")) {
                    PyObject res = f.get("create_view").call(context);
                    if (res != null) customView = res.toJava(View.class);
                }
            }
        } catch (Throwable t) {
            FileLog.e("NothingPluginSettingsActivity: Failed to create Custom view", t);
        }

        if (customView != null) {
            AndroidUtilities.removeFromParent(customView);
            int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
            FrameLayout wrapper = new FrameLayout(context);
            wrapper.setBackground(createCardDrawable(r));
            wrapper.addView(customView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            contentLayout.addView(wrapper, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 4));
        }
    }

    private void callOnChange(PyObject item, Object newVal) {
        try {
            if (item.containsKey("on_change") && item.get("on_change") != null && !item.get("on_change").toString().equals("None")) {
                item.get("on_change").call(newVal);
            }
        } catch (Throwable t) {
            FileLog.e("NothingPluginSettingsActivity: on_change error", t);
        }
    }
}
