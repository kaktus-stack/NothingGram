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
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Native Nothing OS Documentation Viewer for NothingGram Plugins.
 * Completely offline, pure AMOLED black, NDot typography, and language switch (RU / EN).
 */
public class NothingPluginDocsActivity extends BaseFragment {

    private static final int MENU_LANG = 1;
    private static final int MENU_GITHUB = 2;

    private boolean isRussian = true;
    private LinearLayout contentLayout;
    private ActionBarMenuItem langItem;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("[ NOTHING ] DOCS");
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        actionBar.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);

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
                        String url = isRussian
                                ? "https://github.com/kaktus-nothing/NothingGram/blob/main/PLUGINS_RU.md"
                                : "https://github.com/kaktus-nothing/NothingGram/blob/main/PLUGINS_EN.md";
                        Browser.openUrl(getParentActivity(), url);
                    }
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
        scrollView.setVerticalScrollBarEnabled(false);

        contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(40));

        scrollView.addView(contentLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        renderDocument(context);

        fragmentView = scrollView;
        return fragmentView;
    }

    private void renderDocument(Context context) {
        if (contentLayout == null) return;
        contentLayout.removeAllViews();

        String assetFile = isRussian ? "docs/PLUGINS_RU.md" : "docs/PLUGINS_EN.md";
        String content = loadAssetString(context, assetFile);
        if (content == null || content.isEmpty()) {
            TextView err = new TextView(context);
            err.setText("Документация не найдена в приложении");
            err.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
            contentLayout.addView(err);
            return;
        }

        String[] lines = content.split("\n");
        boolean inCodeBlock = false;
        StringBuilder codeBuffer = new StringBuilder();

        for (String rawLine : lines) {
            String line = rawLine;

            if (line.startsWith("```")) {
                if (inCodeBlock) {
                    // Flush code block
                    addCodeBlock(context, codeBuffer.toString().trim());
                    codeBuffer.setLength(0);
                    inCodeBlock = false;
                } else {
                    inCodeBlock = true;
                    codeBuffer.setLength(0);
                }
                continue;
            }

            if (inCodeBlock) {
                codeBuffer.append(line).append("\n");
                continue;
            }

            line = line.trim();
            if (line.isEmpty()) {
                // Spacer
                View spacer = new View(context);
                contentLayout.addView(spacer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
                continue;
            }

            if (line.startsWith("# ")) {
                // H1
                TextView h1 = new TextView(context);
                h1.setText(line.substring(2));
                h1.setTextColor(NothingTheme.COLOR_PURE_WHITE);
                h1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
                h1.setTypeface(NothingTheme.getNdotFont());
                contentLayout.addView(h1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 8));
            } else if (line.startsWith("## ")) {
                // H2
                TextView h2 = new TextView(context);
                h2.setText(line.substring(3));
                h2.setTextColor(NothingTheme.COLOR_PURE_WHITE);
                h2.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                h2.setTypeface(NothingTheme.getNdotFont());
                contentLayout.addView(h2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 6));

                // Subtle red dot divider
                View div = new View(context);
                div.setBackgroundColor(0x33D71921);
                contentLayout.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 8));
            } else if (line.startsWith("### ")) {
                // H3
                TextView h3 = new TextView(context);
                h3.setText(line.substring(4));
                h3.setTextColor(NothingTheme.COLOR_NOTHING_RED);
                h3.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                h3.setTypeface(NothingTheme.getNdotFont());
                contentLayout.addView(h3, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 4));
            } else if (line.startsWith("* ") || line.startsWith("- ")) {
                // Bullet
                LinearLayout bulletRow = new LinearLayout(context);
                bulletRow.setOrientation(LinearLayout.HORIZONTAL);

                TextView dot = new TextView(context);
                dot.setText("▪ ");
                dot.setTextColor(NothingTheme.COLOR_NOTHING_RED);
                dot.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                bulletRow.addView(dot, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

                TextView text = new TextView(context);
                text.setText(formatInlineMarkdown(line.substring(2)));
                text.setTextColor(0xFFD4D4D4);
                text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                text.setTypeface(NothingTheme.getSecondaryFont());
                bulletRow.addView(text, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                contentLayout.addView(bulletRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 3, 0, 3));
            } else {
                // Normal paragraph
                TextView p = new TextView(context);
                p.setText(formatInlineMarkdown(line));
                p.setTextColor(0xFFCCCCCC);
                p.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                p.setTypeface(NothingTheme.getSecondaryFont());
                p.setLineSpacing(AndroidUtilities.dp(3), 1f);
                contentLayout.addView(p, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 4));
            }
        }

        if (inCodeBlock && codeBuffer.length() > 0) {
            addCodeBlock(context, codeBuffer.toString().trim());
        }
    }

    private void addCodeBlock(Context context, String code) {
        HorizontalScrollView hScroll = new HorizontalScrollView(context);
        hScroll.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), 0xFF141414));
        hScroll.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        TextView tv = new TextView(context);
        tv.setText(code);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTextColor(0xFFE2E2E2);
        tv.setTypeface(Typeface.MONOSPACE);

        hScroll.addView(tv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentLayout.addView(hScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 8));
    }

    private CharSequence formatInlineMarkdown(String text) {
        if (text == null) return "";
        // Strip bold/code tags for clean readable display
        return text.replace("**", "").replace("`", "");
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
