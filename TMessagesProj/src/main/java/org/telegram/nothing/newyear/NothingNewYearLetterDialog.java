package org.telegram.nothing.newyear;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.R;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

/**
 * New Year invitation letter from Kaktus.
 * Close button unlocks once scrolled to the bottom.
 * Direct action button launches the New Year game immediately (no promo codes needed).
 */
public final class NothingNewYearLetterDialog {

    private static boolean shownInProcess = false;

    private NothingNewYearLetterDialog() {}

    public static void maybeShowFirstLaunch(BaseFragment fragment) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        if (!NothingNewYearConfig.isEventActive()) return;
        if (shownInProcess || NothingNewYearConfig.isLetterSeen()) return;
        shownInProcess = true;
        fragment.getParentActivity().getWindow().getDecorView().postDelayed(() -> {
            if (fragment.getParentActivity() != null && !fragment.getParentActivity().isFinishing()) {
                show(fragment, true);
            }
        }, 650);
    }

    public static void show(BaseFragment fragment, boolean requireScrollToClose) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        Activity activity = fragment.getParentActivity();
        NothingNewYearConfig.markLetterSeen();

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(!requireScrollToClose);
        dialog.setCanceledOnTouchOutside(!requireScrollToClose);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        boolean dark = NothingTheme.isDarkMode();
        int cardBg = dark ? 0xFF101014 : 0xFFF7F5F0;
        int stroke = dark ? 0x55D71921 : 0x77D71921;
        int inkPrimary = dark ? 0xFFF2F2F2 : 0xFF18181B;
        int inkMuted = dark ? 0xFF9EA2AB : 0xFF5A5E66;
        int paperInset = dark ? 0xFF16161C : 0xFFFFFFFF;

        FrameLayout outer = new FrameLayout(activity);
        outer.setPadding(dp(18), dp(24), dp(18), dp(24));

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardDrawable = new GradientDrawable();
        cardDrawable.setColor(cardBg);
        cardDrawable.setCornerRadius(dp(24));
        cardDrawable.setStroke(dp(1.5f), stroke);
        card.setBackground(cardDrawable);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));

        // Top stamp row
        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        View sealDot = new View(activity);
        GradientDrawable sealBg = new GradientDrawable();
        sealBg.setShape(GradientDrawable.OVAL);
        sealBg.setColor(NothingTheme.COLOR_NOTHING_RED);
        sealDot.setBackground(sealBg);
        top.addView(sealDot, LayoutHelper.createLinear(10, 10, Gravity.CENTER_VERTICAL, 0, 0, 9, 0));

        TextView badge = new TextView(activity);
        badge.setText("ПРИГЛАШЕНИЕ · 31.12 → 07.01");
        badge.setTypeface(NothingTheme.getNdotFont());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        badge.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        top.addView(badge, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        ImageView miniIcon = new ImageView(activity);
        miniIcon.setImageResource(R.drawable.ng_ny_laptop_icon);
        miniIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        top.addView(miniIcon, LayoutHelper.createLinear(30, 30));

        card.addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        TextView heading = new TextView(activity);
        heading.setText("Новый год у Кактуса");
        heading.setTypeface(NothingTheme.getNdotFont());
        heading.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
        heading.setTextColor(inkPrimary);
        card.addView(heading, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // Scrollable letter body
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(true);
        GradientDrawable bodyBg = new GradientDrawable();
        bodyBg.setColor(paperInset);
        bodyBg.setCornerRadius(dp(16));
        bodyBg.setStroke(dp(1), dark ? 0x22FFFFFF : 0x18000000);
        scroll.setBackground(bodyBg);

        LinearLayout letterBody = new LinearLayout(activity);
        letterBody.setOrientation(LinearLayout.VERTICAL);
        letterBody.setPadding(dp(16), dp(14), dp(16), dp(18));

        String[] paragraphs = new String[]{
                "Приветсвую друже! вот и наступил очередной новый год думаю он уже никого не веселит, но я постараюсь в общем то я писать не особо умею красиво так что вот пройди игру",
                "— твой Кактус"
        };

        for (int i = 0; i < paragraphs.length; i++) {
            TextView tv = new TextView(activity);
            tv.setText(paragraphs[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.8f);
            tv.setLineSpacing(dp(3f), 1.0f);
            tv.setTextColor(inkPrimary);
            if (i == paragraphs.length - 1) {
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setTextColor(inkMuted);
            }
            letterBody.addView(tv, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                    0, 0, 0, i == paragraphs.length - 1 ? 0 : 14));
        }

        scroll.addView(letterBody, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // Footer buttons
        LinearLayout btns = new LinearLayout(activity);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        final TextView closeBtn = new TextView(activity);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setTypeface(NothingTheme.getNdotFont());
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setCornerRadius(dp(18));
        closeBg.setColor(dark ? 0xFF1D1D23 : 0xFFE6E4DE);
        closeBg.setStroke(dp(1), dark ? 0x33FFFFFF : 0x22000000);
        closeBtn.setBackground(closeBg);
        closeBtn.setTextColor(inkPrimary);

        final boolean[] unlockedClose = {!requireScrollToClose};
        Runnable applyCloseState = () -> {
            if (unlockedClose[0]) {
                closeBtn.setText("Закрыть");
                closeBtn.setAlpha(1f);
                closeBtn.setEnabled(true);
            } else {
                closeBtn.setText("Листай вниз ↓");
                closeBtn.setAlpha(0.42f);
                closeBtn.setEnabled(false);
            }
        };
        applyCloseState.run();

        closeBtn.setOnClickListener(v -> {
            if (unlockedClose[0]) dialog.dismiss();
        });
        btns.addView(closeBtn, LayoutHelper.createLinear(0, 44, 1f, 0, 0, 6, 0));

        TextView goGameBtn = new TextView(activity);
        goGameBtn.setText("Прийти к Кактусу →");
        goGameBtn.setGravity(Gravity.CENTER);
        goGameBtn.setTypeface(NothingTheme.getNdotFont());
        goGameBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        goGameBtn.setTextColor(Color.WHITE);
        GradientDrawable goBg = new GradientDrawable();
        goBg.setCornerRadius(dp(18));
        goBg.setColor(NothingTheme.COLOR_NOTHING_RED);
        goGameBtn.setBackground(goBg);
        goGameBtn.setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(new Intent(activity, NothingNewYearGameActivity.class));
        });
        btns.addView(goGameBtn, LayoutHelper.createLinear(0, 44, 1.35f, 6, 0, 0, 0));

        card.addView(btns, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        outer.addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        dialog.setContentView(outer);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        // Monitor scroll to unlock Close only at the very bottom
        Runnable checkBottom = () -> {
            if (unlockedClose[0]) return;
            View child = scroll.getChildAt(0);
            if (child == null) return;
            int diff = child.getHeight() - (scroll.getHeight() + scroll.getScrollY());
            if (child.getHeight() > 0 && diff <= dp(12)) {
                unlockedClose[0] = true;
                dialog.setCancelable(true);
                dialog.setCanceledOnTouchOutside(true);
                applyCloseState.run();
            }
        };
        scroll.getViewTreeObserver().addOnScrollChangedListener(checkBottom::run);
        scroll.post(checkBottom);

        dialog.show();
    }
}
