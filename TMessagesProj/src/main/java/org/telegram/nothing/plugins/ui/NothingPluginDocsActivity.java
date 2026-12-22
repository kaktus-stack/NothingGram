package org.telegram.nothing.plugins.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Native Nothing OS Documentation Viewer for NothingGram Plugins.
 * Completely offline, pure AMOLED black, NDot typography, categorized navigation,
 * copyable code snippets, styled tables, and language switch (RU / EN).
 */
public class NothingPluginDocsActivity extends BaseFragment {

    private static final int MENU_LANG = 1;
    private static final int MENU_GITHUB = 2;

    private boolean isRussian = true;
    private ScrollView scrollView;
    private LinearLayout contentLayout;
    private LinearLayout navChipsLayout;
    private ActionBarMenuItem langItem;
    private final Map<String, View> sectionAnchorMap = new LinkedHashMap<>();

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("[ NOTHING ] DOCS");
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);
        actionBar.setItemsBackgroundColor(NothingTheme.ripple(), false);

        ActionBarMenu menu = actionBar.createMenu();
        langItem = menu.addItem(MENU_LANG, isRussian ? "RU / EN" : "EN / RU");
        if (langItem.getTextView() != null) {
            langItem.getTextView().setTypeface(NothingTheme.getNdotFont());
            langItem.getTextView().setTextColor(NothingTheme.COLOR_NOTHING_RED);
        }
        menu.addItem(MENU_GITHUB, R.drawable.msg_openin);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_LANG) {
                    isRussian = !isRussian;
                    if (langItem.getTextView() != null) {
                        langItem.getTextView().setText(isRussian ? "RU / EN" : "EN / RU");
                    }
                    renderDocument(context);
                } else if (id == MENU_GITHUB) {
                    if (getParentActivity() != null) {
                if (isRussian) {
                    String url = "https://github.com/kaktus-stack/NothingGram/blob/rebase-13.2.2/PLUGINS_RU.md";
                    Browser.openUrl(getParentActivity(), url);
                } else {
                    String url = "https://github.com/kaktus-stack/NothingGram/blob/rebase-13.2.2/PLUGINS_EN.md";
                    Browser.openUrl(getParentActivity(), url);
                }
                    }
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NothingTheme.bg());

        // 1. Quick Navigation Bar (Horizontal chips)
        HorizontalScrollView navScroll = new HorizontalScrollView(context);
        navScroll.setHorizontalScrollBarEnabled(false);
        navScroll.setBackgroundColor(NothingTheme.surface());
        navScroll.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));

        navChipsLayout = new LinearLayout(context);
        navChipsLayout.setOrientation(LinearLayout.HORIZONTAL);
        navScroll.addView(navChipsLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(navScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // 2. Main Scroll Content
        scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingTheme.bg());
        scrollView.setVerticalScrollBarEnabled(false);
        org.telegram.nothing.visuals.NothingMotionBlurController.attachScrollView(scrollView);

        contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(60));

        scrollView.addView(contentLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        renderDocument(context);

        fragmentView = root;
        return fragmentView;
    }

    private void renderDocument(Context context) {
        if (contentLayout == null) return;
        contentLayout.removeAllViews();
        navChipsLayout.removeAllViews();
        sectionAnchorMap.clear();

        String assetFile = isRussian ? "docs/PLUGINS_RU.md" : "docs/PLUGINS_EN.md";
        String content = loadAssetString(context, assetFile);
        if (content == null || content.isEmpty()) {
            TextView err = new TextView(context);
            err.setText("Документация не найдена в приложении");
            err.setTextColor(NothingTheme.textMuted());
            contentLayout.addView(err);
            return;
        }

        String[] lines = content.split("\n");
        boolean inCodeBlock = false;
        StringBuilder codeBuffer = new StringBuilder();
        List<String> tableLines = new ArrayList<>();

        for (String rawLine : lines) {
            String line = rawLine;

            // Code blocks
            if (line.startsWith("```")) {
                if (inCodeBlock) {
                    addCodeBlock(context, codeBuffer.toString().trim());
                    codeBuffer.setLength(0);
                    inCodeBlock = false;
                } else {
                    flushTable(context, tableLines);
                    inCodeBlock = true;
                    codeBuffer.setLength(0);
                }
                continue;
            }

            if (inCodeBlock) {
                codeBuffer.append(line).append("\n");
                continue;
            }

            // Tables
            if (line.trim().startsWith("|") && line.trim().endsWith("|")) {
                tableLines.add(line.trim());
                continue;
            } else if (!tableLines.isEmpty()) {
                flushTable(context, tableLines);
            }

            line = line.trim();
            if (line.isEmpty()) {
                View spacer = new View(context);
                contentLayout.addView(spacer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
                continue;
            }

            // Headings
            if (line.startsWith("# ")) {
                TextView h1 = new TextView(context);
                h1.setText(line.substring(2));
                h1.setTextColor(NothingTheme.textPrimary());
                h1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
                h1.setTypeface(NothingTheme.getNdotFont());
                contentLayout.addView(h1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 8));
            } else if (line.startsWith("## ")) {
                String heading = line.substring(3).trim();
                TextView h2 = new TextView(context);
                h2.setText(heading);
                h2.setTextColor(NothingTheme.textPrimary());
                h2.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                h2.setTypeface(NothingTheme.getNdotFont());

                contentLayout.addView(h2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 20, 0, 6));

                // Red divider
                View div = new View(context);
                div.setBackgroundColor(0x33D71921);
                contentLayout.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 10));

                // Save anchor and create top chip
                sectionAnchorMap.put(heading, h2);
                addNavChip(context, heading, h2);
            } else if (line.startsWith("### ")) {
                TextView h3 = new TextView(context);
                h3.setText(line.substring(4));
                h3.setTextColor(NothingTheme.COLOR_NOTHING_RED);
                h3.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
                h3.setTypeface(NothingTheme.getNdotFont());
                contentLayout.addView(h3, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 6));
            } else if (line.startsWith("* ") || line.startsWith("- ")) {
                LinearLayout bulletRow = new LinearLayout(context);
                bulletRow.setOrientation(LinearLayout.HORIZONTAL);

                TextView dot = new TextView(context);
                dot.setText("▪ ");
                dot.setTextColor(NothingTheme.COLOR_NOTHING_RED);
                dot.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                bulletRow.addView(dot, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

                TextView text = new TextView(context);
                text.setText(formatInlineMarkdown(line.substring(2)));
                text.setTextColor(NothingTheme.textSecondary());
                text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                text.setTypeface(NothingTheme.getSecondaryFont());
                text.setLineSpacing(AndroidUtilities.dp(2), 1f);
                bulletRow.addView(text, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                contentLayout.addView(bulletRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 3, 0, 3));
            } else if (line.startsWith("> ")) {
                // Callout quote
                LinearLayout quoteBox = new LinearLayout(context);
                quoteBox.setOrientation(LinearLayout.VERTICAL);
                quoteBox.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), NothingTheme.elevated()));
                quoteBox.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));

                TextView quoteText = new TextView(context);
                quoteText.setText(formatInlineMarkdown(line.substring(2)));
                quoteText.setTextColor(NothingTheme.textMuted());
                quoteText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                quoteText.setTypeface(NothingTheme.getSecondaryFont());
                quoteBox.addView(quoteText);

                contentLayout.addView(quoteBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 8));
            } else {
                // Normal paragraph
                TextView p = new TextView(context);
                p.setText(formatInlineMarkdown(line));
                p.setTextColor(NothingTheme.textSecondary());
                p.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                p.setTypeface(NothingTheme.getSecondaryFont());
                p.setLineSpacing(AndroidUtilities.dp(3), 1f);
                contentLayout.addView(p, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 4));
            }
        }

        if (!tableLines.isEmpty()) {
            flushTable(context, tableLines);
        }
        if (inCodeBlock && codeBuffer.length() > 0) {
            addCodeBlock(context, codeBuffer.toString().trim());
        }
    }

    private void addNavChip(Context context, String title, View targetView) {
        TextView chip = new TextView(context);
        // Shorten title for chip
        String chipText = title;
        if (chipText.contains(".")) {
            chipText = chipText.substring(chipText.indexOf('.') + 1).trim();
        }
        chip.setText("[ " + chipText + " ]");
        chip.setTextColor(NothingTheme.textPrimary());
        chip.setTypeface(NothingTheme.getNdotFont());
        chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        chip.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.elevated()));
        chip.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        chip.setOnClickListener(v -> {
            if (scrollView != null && targetView != null) {
                scrollView.post(() -> scrollView.smoothScrollTo(0, targetView.getTop() - AndroidUtilities.dp(10)));
            }
        });
        navChipsLayout.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
    }

    private void flushTable(Context context, List<String> tableLines) {
        if (tableLines.isEmpty()) return;
        try {
            renderMarkdownTable(context, new ArrayList<>(tableLines));
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            tableLines.clear();
        }
    }

    private void renderMarkdownTable(Context context, List<String> lines) {
        if (lines.size() < 2) return;

        LinearLayout tableCard = new LinearLayout(context);
        tableCard.setOrientation(LinearLayout.VERTICAL);
        int radius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        tableCard.setBackground(Theme.createRoundRectDrawable(radius, NothingTheme.card()));
        tableCard.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        boolean isHeader = true;
        for (String raw : lines) {
            if (raw.contains("---")) {
                isHeader = false;
                continue;
            }

            String[] rawCols = raw.split("\\|");
            List<String> cols = new ArrayList<>();
            for (String col : rawCols) {
                String trimmed = col.trim();
                if (!trimmed.isEmpty()) {
                    cols.add(trimmed);
                }
            }
            if (cols.isEmpty()) continue;

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, AndroidUtilities.dp(isHeader ? 6 : 5), 0, AndroidUtilities.dp(isHeader ? 6 : 5));

            for (int i = 0; i < cols.size(); i++) {
                String text = cols.get(i);
                TextView cell = new TextView(context);
                cell.setText(formatInlineMarkdown(text));
                float weight = (i == 0) ? 1.4f : ((i == 1) ? 2.0f : 1.6f);

                if (isHeader) {
                    cell.setTextColor(NothingTheme.COLOR_NOTHING_RED);
                    cell.setTypeface(NothingTheme.getNdotFont());
                    cell.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
                } else {
                    cell.setTextColor(i == 0 ? NothingTheme.textPrimary() : NothingTheme.textSecondary());
                    cell.setTypeface(i == 0 ? Typeface.MONOSPACE : NothingTheme.getSecondaryFont());
                    cell.setTextSize(TypedValue.COMPLEX_UNIT_DIP, i == 0 ? 11.5f : 12f);
                }
                cell.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0);
                row.addView(cell, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, weight));
            }

            tableCard.addView(row);

            if (isHeader) {
                View div = new View(context);
                div.setBackgroundColor(NothingTheme.divider());
                tableCard.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 4, 0, 4));
            }
        }

        contentLayout.addView(tableCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 10));
    }

    private void addCodeBlock(Context context, String code) {
        LinearLayout codeCard = new LinearLayout(context);
        codeCard.setOrientation(LinearLayout.VERTICAL);
        int radius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        codeCard.setBackground(Theme.createRoundRectDrawable(radius, NothingTheme.card()));
        codeCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        // Top bar of code box (Language tag + Copy button)
        LinearLayout topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView langTag = new TextView(context);
        langTag.setText("PYTHON");
        langTag.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        langTag.setTypeface(NothingTheme.getNdotFont());
        langTag.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        topBar.addView(langTag, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView copyBtn = new TextView(context);
        copyBtn.setText("[ КОПИРОВАТЬ ]");
        copyBtn.setTextColor(NothingTheme.textPrimary());
        copyBtn.setTypeface(NothingTheme.getNdotFont());
        copyBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        copyBtn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(4), AndroidUtilities.dp(8), AndroidUtilities.dp(4));
        copyBtn.setOnClickListener(v -> {
            AndroidUtilities.addToClipboard(code);
            BulletinFactory.of(NothingPluginDocsActivity.this)
                    .createSimpleBulletin(R.drawable.msg_copy, "Код скопирован в буфер обмена")
                    .show();
        });
        topBar.addView(copyBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        codeCard.addView(topBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        HorizontalScrollView hScroll = new HorizontalScrollView(context);
        hScroll.setHorizontalScrollBarEnabled(false);

        TextView tv = new TextView(context);
        tv.setText(code);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTextColor(NothingTheme.textPrimary());
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(AndroidUtilities.dp(2), 1f);

        hScroll.addView(tv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        codeCard.addView(hScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(codeCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 10));
    }

    private CharSequence formatInlineMarkdown(String text) {
        if (text == null) return "";
        SpannableStringBuilder ssb = new SpannableStringBuilder();

        // Simple inline parser for `code` and **bold**
        String[] parts = text.split("`");
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (i % 2 == 1) {
                // Inline code
                int start = ssb.length();
                ssb.append(" ").append(part).append(" ");
                ssb.setSpan(new ForegroundColorSpan(NothingTheme.COLOR_NOTHING_RED), start, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new TypefaceSpan("monospace"), start, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                // Check for **bold**
                String[] boldParts = part.split("\\*\\*");
                for (int j = 0; j < boldParts.length; j++) {
                    String bPart = boldParts[j];
                    if (j % 2 == 1) {
                        int bStart = ssb.length();
                        ssb.append(bPart);
                        ssb.setSpan(new StyleSpan(Typeface.BOLD), bStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        ssb.setSpan(new ForegroundColorSpan(NothingTheme.textPrimary()), bStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else {
                        ssb.append(bPart);
                    }
                }
            }
        }
        return ssb;
    }

    private String loadAssetString(Context context, String assetPath) {
        try (InputStream is = context.getAssets().open(assetPath);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = reader.readLine()) != null) {
                sb.append(l).append("\n");
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
