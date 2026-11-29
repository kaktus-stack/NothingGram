package org.telegram.nothing.technical;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import app.exteraless.general.GeneralConfig;
import app.exteraless.settings.OpenExteraAppNavigationActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.MainTabsLayout;

import tw.nekomimi.nekogram.NekoConfig;
import xyz.nextalone.nagram.NaConfig;

/**
 * NothingGram "Технические" (Technical Settings) Screen.
 * Contains:
 * - Network Boost (Upload & Download Speed Boost with pipeline tuning)
 * - Number Rounding toggle
 * - Zalgo glitch-text filter
 * - Seconds display in timestamps
 * - Swipe-to-back navigation gesture configuration (disabled, edge-only, full-screen)
 * - App Navigation subscreen (bottom bar, drawer hamburger)
 * - Voluntary Diagnostics & Logging (Crash log viewer, logcat dump, export/share)
 */
public class NothingTechnicalActivity extends BaseFragment {

    private TextCell downloadBoostCell;
    private TextCheckCell uploadBoostCell;
    private TextCheckCell numberRoundingCell;
    private TextCheckCell zalgoCell;
    private TextCheckCell secondsCell;
    private TextCell navigationCell;
    private TextCheckCell loggingCell;
    private TextCell logViewerCell;

    private static String[] getDownloadBoostModes() {
        if (NothingLocale.isRussian()) {
            return new String[]{
                    "Стандартно (128 КБ, 4 потока)",
                    "Быстро (512 КБ, 8 потоков)",
                    "Ультра (1024 КБ, 12 потоков)"
            };
        } else {
            return new String[]{
                    "Standard (128 KB, 4 threads)",
                    "Fast (512 KB, 8 threads)",
                    "Ultra (1024 KB, 12 threads)"
            };
        }
    }

    private static String[] getSwipeBackModes() {
        if (NothingLocale.isRussian()) {
            return new String[]{
                    "Отключен",
                    "От края (36 dp)",
                    "По всему экрану"
            };
        } else {
            return new String[]{
                    "Disabled",
                    "From edge (36 dp)",
                    "Full screen"
            };
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("[ NOTHING ] TECHNICAL", "[ NOTHING ] ТЕХНИЧЕСКИЕ"));
        actionBar.setAllowOverlayTitle(true);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        actionBar.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);
        scrollView.setVerticalScrollBarEnabled(false);
        org.telegram.nothing.visuals.NothingMotionBlurController.attachScrollView(scrollView);

        LinearLayout contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(40));

        int cornerRadius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());

        // 1. СЕТЬ И ЗАГРУЗКИ
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("NETWORK & SPEED", "СЕТЬ И СКОРОСТЬ")));

        LinearLayout networkCard = new LinearLayout(context);
        networkCard.setOrientation(LinearLayout.VERTICAL);
        networkCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        // Download Boost
        downloadBoostCell = new TextCell(context);
        downloadBoostCell.setBackgroundColor(0x00000000);
        int currentDlBoost = Math.max(0, Math.min(2, GeneralConfig.INSTANCE.downloadSpeedBoost()));
        String[] dlModes = getDownloadBoostModes();
        downloadBoostCell.setTextAndValueAndIcon(NothingLocale.tr("Download speed boost", "Ускорение скачивания"), dlModes[currentDlBoost], R.drawable.msg_download, true);
        downloadBoostCell.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(NothingLocale.tr("Download speed boost", "Ускорение скачивания"));
            builder.setItems(dlModes, (dialog, which) -> {
                GeneralConfig.downloadSpeedBoost.setConfigInt(which);
                downloadBoostCell.setTextAndValueAndIcon(NothingLocale.tr("Download speed boost", "Ускорение скачивания"), dlModes[which], R.drawable.msg_download, true);
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(builder.create());
        });
        networkCard.addView(downloadBoostCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Upload Boost
        uploadBoostCell = new TextCheckCell(context);
        uploadBoostCell.setBackgroundColor(0x00000000);
        uploadBoostCell.setTextAndCheck(NothingLocale.tr("Upload speed boost", "Ускорение отправки"), NekoConfig.uploadBoost.Bool(), false);
        uploadBoostCell.setOnClickListener(v -> {
            boolean newVal = !NekoConfig.uploadBoost.Bool();
            NekoConfig.uploadBoost.setConfigBool(newVal);
            uploadBoostCell.setChecked(newVal);
        });
        networkCard.addView(uploadBoostCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(networkCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView networkDesc = new TextView(context);
        networkDesc.setText(NothingLocale.tr("Multi-threaded MTProto pipeline (up to 12 parallel chunks of 1 MB for download and 512 KB for upload) maximizes network bandwidth.", "Многопоточный конвейер MTProto (до 12 параллельных чанков по 1 МБ на скачивание и 512 КБ на отправку) максимально использует пропускную способность сети."));
        networkDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        networkDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        // 2. ДАННЫЕ И ТЕКСТ
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("DATA & TEXT", "ДАННЫЕ И ТЕКСТ")));

        LinearLayout dataCard = new LinearLayout(context);
        dataCard.setOrientation(LinearLayout.VERTICAL);
        dataCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        // Disable Number Rounding
        numberRoundingCell = new TextCheckCell(context);
        numberRoundingCell.setBackgroundColor(0x00000000);
        numberRoundingCell.setTextAndCheck(NothingLocale.tr("Exact numbers (no rounding)", "Не округлять числа"), NekoConfig.disableNumberRounding.Bool(), true);
        numberRoundingCell.setOnClickListener(v -> {
            boolean newVal = !NekoConfig.disableNumberRounding.Bool();
            NekoConfig.disableNumberRounding.setConfigBool(newVal);
            numberRoundingCell.setChecked(newVal);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
        });
        dataCard.addView(numberRoundingCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Zalgo Filter
        zalgoCell = new TextCheckCell(context);
        zalgoCell.setBackgroundColor(0x00000000);
        zalgoCell.setTextAndCheck(NothingLocale.tr("Zalgo filter", "Фильтр Zalgo"), NaConfig.INSTANCE.getZalgoFilter().Bool(), false);
        zalgoCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getZalgoFilter().Bool();
            NaConfig.INSTANCE.getZalgoFilter().setConfigBool(newVal);
            zalgoCell.setChecked(newVal);
        });
        dataCard.addView(zalgoCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(dataCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView dataDesc = new TextView(context);
        dataDesc.setText(NothingLocale.tr("Shows exact numbers in profiles and channels. Zalgo filter strips malicious diacritics to prevent scroll lag.", "Показ точных чисел в профилях и каналах. Фильтр Zalgo срезает вредоносные нагромождения диакритических знаков, предотвращая фризы скролла."));
        dataDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        dataDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        dataDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(dataDesc);

        // 3. ВРЕМЯ
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("TIME", "ВРЕМЯ")));

        LinearLayout timeCard = new LinearLayout(context);
        timeCard.setOrientation(LinearLayout.VERTICAL);
        timeCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        // Show Seconds
        secondsCell = new TextCheckCell(context);
        secondsCell.setBackgroundColor(0x00000000);
        secondsCell.setTextAndCheck(NothingLocale.tr("Show seconds in timestamps", "Время с секундами"), NekoConfig.showSeconds.Bool(), false);
        secondsCell.setOnClickListener(v -> {
            boolean newVal = !NekoConfig.showSeconds.Bool();
            NekoConfig.showSeconds.setConfigBool(newVal);
            secondsCell.setChecked(newVal);
            LocaleController.getInstance().recreateFormatters();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
        });
        timeCard.addView(secondsCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(timeCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView timeDesc = new TextView(context);
        timeDesc.setText(NothingLocale.tr("Seconds are displayed in message timestamps, chat headers, and sent details.", "Секунды отображаются в метках времени сообщений, заголовках чатов и деталях отправки."));
        timeDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        timeDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        timeDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(timeDesc);

        // 4. НАВИГАЦИЯ И ЖЕСТЫ
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("NAVIGATION & GESTURES", "НАВИГАЦИЯ И ЖЕСТЫ")));

        LinearLayout navCard = new LinearLayout(context);
        navCard.setOrientation(LinearLayout.VERTICAL);
        navCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        int currentSwipeMode = Math.max(0, Math.min(2, NothingTechnicalConfig.getSwipeBackMode()));
        String[] swipeModes = getSwipeBackModes();
        TextView swipeHeader = new TextView(context);
        swipeHeader.setText(NothingLocale.tr("SWIPE TO GO BACK: ", "СВАЙП «НАЗАД»: ") + swipeModes[currentSwipeMode].toUpperCase(java.util.Locale.ROOT));
        swipeHeader.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        swipeHeader.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        swipeHeader.setTypeface(NothingTheme.getNdotFont());
        swipeHeader.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(14), AndroidUtilities.dp(18), AndroidUtilities.dp(4));
        navCard.addView(swipeHeader);

        navCard.addView(createSegmentedPillSelector(
                context,
                swipeModes,
                currentSwipeMode,
                index -> {
                    NothingTechnicalConfig.setSwipeBackMode(index);
                    swipeHeader.setText(NothingLocale.tr("SWIPE TO GO BACK: ", "СВАЙП «НАЗАД»: ") + swipeModes[index].toUpperCase(java.util.Locale.ROOT));
                }
        ));

        View divider = new View(context);
        divider.setBackgroundColor(0xFF222222);
        navCard.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 4, 16, 4));

        navigationCell = new TextCell(context);
        navigationCell.setBackgroundColor(0x00000000);
        updateNavigationCell();
        navigationCell.setOnClickListener(v -> presentFragment(new OpenExteraAppNavigationActivity()));
        navCard.addView(navigationCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCell convenienceCell = new TextCell(context);
        convenienceCell.setBackgroundColor(0x00000000);
        boolean crOn = org.telegram.nothing.convenience.NothingConvenienceConfig.isAutoResponderEnabled();
        String crStatus = NothingLocale.tr(crOn ? "Auto-responder on" : "Auto-responder off", crOn ? "Автоответчик вкл." : "Автоответчик выкл.");
        convenienceCell.setTextAndValueAndIcon(NothingLocale.tr("Convenience & Auto-responder", "Удобство и автоответчик"), crStatus, R.drawable.deproko_baseline_send_24, false);
        convenienceCell.setOnClickListener(v -> presentFragment(new org.telegram.nothing.convenience.NothingConvenienceActivity()));
        navCard.addView(convenienceCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(navCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView navDesc = new TextView(context);
        navDesc.setText(NothingLocale.tr("Swipe back modes: 'From edge' or 'Disabled' prevent accidental screen dismissals during vertical scrolling.", "Режимы свайпа «Назад»: «От края» или «Отключен» полностью предотвращают случайное закрытие экранов при вертикальной прокрутке списков."));
        navDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        navDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        navDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(navDesc);

        // 5. ДИАГНОСТИКА И ЛОГИ
        contentLayout.addView(createSectionHeader(context, NothingLocale.tr("DIAGNOSTICS & LOGS", "ДИАГНОСТИКА И ЛОГИ")));

        LinearLayout logCard = new LinearLayout(context);
        logCard.setOrientation(LinearLayout.VERTICAL);
        logCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        loggingCell = new TextCheckCell(context);
        loggingCell.setBackgroundColor(0x00000000);
        loggingCell.setTextAndCheck(NothingLocale.tr("Voluntary crash logging", "Добровольный сбор логов"), NothingTechnicalConfig.isVoluntaryLoggingEnabled(), true);
        loggingCell.setOnClickListener(v -> {
            boolean newVal = !NothingTechnicalConfig.isVoluntaryLoggingEnabled();
            NothingTechnicalConfig.setVoluntaryLoggingEnabled(newVal);
            loggingCell.setChecked(newVal);
        });
        logCard.addView(loggingCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        logViewerCell = new TextCell(context);
        logViewerCell.setBackgroundColor(0x00000000);
        logViewerCell.setTextAndIcon(NothingLocale.tr("Log & crash viewer", "Журнал логов и крашей"), R.drawable.msg_stats, false);
        logViewerCell.setOnClickListener(v -> presentFragment(new NothingLogsActivity()));
        logCard.addView(logViewerCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(logCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView logDesc = new TextView(context);
        logDesc.setText(NothingLocale.tr("Local event and error report log for debugging. Helps identify why the app crashes or behaves incorrectly.", "Локальный журнал событий и отчетов об ошибках для отладки. Помогает понять, почему приложение крашится или работает некорректно."));
        logDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        logDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        logDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(logDesc);

        scrollView.addView(contentLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        fragmentView = scrollView;
        return fragmentView;
    }

    private interface OnPillSelectedListener {
        void onSelected(int index);
    }

    private View createSegmentedPillSelector(Context context, String[] items, int selectedIndex, OnPillSelectedListener listener) {
        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hsv.setClipToPadding(false);
        hsv.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(6), AndroidUtilities.dp(16), AndroidUtilities.dp(10));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);

        final View[] pills = new View[items.length];
        final TextView[] textViews = new TextView[items.length];
        final int[] currentIndex = new int[]{selectedIndex};

        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            FrameLayout pill = new FrameLayout(context);
            pill.setClickable(true);
            pill.setFocusable(true);

            TextView tv = new TextView(context);
            tv.setText(items[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            tv.setTypeface(NothingTheme.getNdotFont());
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(8));

            pill.addView(tv, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

            pill.setOnClickListener(v -> {
                if (currentIndex[0] == idx) return;
                currentIndex[0] = idx;
                for (int k = 0; k < items.length; k++) {
                    updatePillStyle(pills[k], textViews[k], k == idx);
                }
                listener.onSelected(idx);
            });

            pills[i] = pill;
            textViews[i] = tv;
            updatePillStyle(pill, tv, i == selectedIndex);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) lp.leftMargin = AndroidUtilities.dp(8);
            container.addView(pill, lp);
        }

        hsv.addView(container);
        return hsv;
    }

    private void updatePillStyle(View pill, TextView tv, boolean selected) {
        int r = AndroidUtilities.dp(20);
        if (selected) {
            pill.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_NOTHING_RED));
            tv.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        } else {
            pill.setBackground(Theme.createRoundRectDrawable(r, 0xFF222222));
            tv.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateNavigationCell();
    }

    private void updateNavigationCell() {
        if (navigationCell == null) return;
        int navMode = MainTabsLayout.getBottomNavigationMode();
        String navText;
        if (navMode == MainTabsLayout.BOTTOM_NAVIGATION_MODE_SHOW) {
            navText = LocaleController.getString(R.string.OEBottomNavigationModeShow);
        } else if (navMode == MainTabsLayout.BOTTOM_NAVIGATION_MODE_FLOATING) {
            navText = LocaleController.getString(R.string.OEBottomNavigationModeFloating);
        } else {
            navText = LocaleController.getString(R.string.OEBottomNavigationModeHide);
        }
        navigationCell.setTextAndValueAndIcon(NothingLocale.tr("In-app navigation", "Навигация в приложении"), navText, R.drawable.msg_newphone, true);
    }

    private TextView createSectionHeader(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(8), AndroidUtilities.dp(18), AndroidUtilities.dp(6));
        return tv;
    }
}
