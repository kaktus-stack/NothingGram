package org.telegram.nothing.technical;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import app.exteraless.general.GeneralConfig;
import app.exteraless.settings.OpenExteraAppNavigationActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;

import tw.nekomimi.nekogram.NekoConfig;
import xyz.nextalone.nagram.NaConfig;

/**
 * NothingGram "Технические" (Technical Settings) Screen.
 * Contains:
 * - Network Boost (Upload & Download Speed Boost with pipeline tuning)
 * - Number Rounding toggle
 * - Zalgo glitch-text filter
 * - Seconds display in timestamps
 * - App Navigation subscreen (bottom bar, drawer hamburger, gestures)
 */
public class NothingTechnicalActivity extends BaseFragment {

    private TextCell downloadBoostCell;
    private TextCheckCell uploadBoostCell;
    private TextCheckCell numberRoundingCell;
    private TextCheckCell zalgoCell;
    private TextCheckCell secondsCell;
    private TextCell navigationCell;

    private static final String[] DOWNLOAD_BOOST_MODES = new String[]{
            "Стандартно (128 КБ, 4 потока)",
            "Быстро (512 КБ, 8 потоков)",
            "Ультра (1024 КБ, 12 потоков)"
    };

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("[ NOTHING ] ТЕХНИЧЕСКИЕ");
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

        LinearLayout contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(40));

        int cornerRadius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());

        // 1. СЕТЬ И ЗАГРУЗКИ
        contentLayout.addView(createSectionHeader(context, "СЕТЬ И СКОРОСТЬ"));

        LinearLayout networkCard = new LinearLayout(context);
        networkCard.setOrientation(LinearLayout.VERTICAL);
        networkCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        // Download Boost
        downloadBoostCell = new TextCell(context);
        downloadBoostCell.setBackgroundColor(0x00000000);
        int currentDlBoost = Math.max(0, Math.min(2, GeneralConfig.INSTANCE.downloadSpeedBoost()));
        downloadBoostCell.setTextAndValueAndIcon("Ускорение скачивания", DOWNLOAD_BOOST_MODES[currentDlBoost], R.drawable.msg_download, true);
        downloadBoostCell.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle("Ускорение скачивания");
            builder.setItems(DOWNLOAD_BOOST_MODES, (dialog, which) -> {
                GeneralConfig.downloadSpeedBoost.setConfigInt(which);
                downloadBoostCell.setTextAndValueAndIcon("Ускорение скачивания", DOWNLOAD_BOOST_MODES[which], R.drawable.msg_download, true);
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(builder.create());
        });
        networkCard.addView(downloadBoostCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Upload Boost
        uploadBoostCell = new TextCheckCell(context);
        uploadBoostCell.setBackgroundColor(0x00000000);
        uploadBoostCell.setTextAndCheck("Ускорение отправки", NekoConfig.uploadBoost.Bool(), false);
        uploadBoostCell.setOnClickListener(v -> {
            boolean newVal = !NekoConfig.uploadBoost.Bool();
            NekoConfig.uploadBoost.setConfigBool(newVal);
            uploadBoostCell.setChecked(newVal);
        });
        networkCard.addView(uploadBoostCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(networkCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView networkDesc = new TextView(context);
        networkDesc.setText("Многопоточный конвейер MTProto (до 12 параллельных чанков по 1 МБ на скачивание и 512 КБ на отправку) максимально использует пропускную способность сети.");
        networkDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        networkDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        networkDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(networkDesc);

        // 2. ДАННЫЕ И ТЕКСТ
        contentLayout.addView(createSectionHeader(context, "ДАННЫЕ И ТЕКСТ"));

        LinearLayout dataCard = new LinearLayout(context);
        dataCard.setOrientation(LinearLayout.VERTICAL);
        dataCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        // Disable Number Rounding
        numberRoundingCell = new TextCheckCell(context);
        numberRoundingCell.setBackgroundColor(0x00000000);
        numberRoundingCell.setTextAndValueAndCheck("Не округлять числа", "1,23 тыс. → 1 234", NekoConfig.disableNumberRounding.Bool(), true, true);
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
        zalgoCell.setTextAndCheck("Фильтр Zalgo", NaConfig.INSTANCE.getZalgoFilter().Bool(), false);
        zalgoCell.setOnClickListener(v -> {
            boolean newVal = !NaConfig.INSTANCE.getZalgoFilter().Bool();
            NaConfig.INSTANCE.getZalgoFilter().setConfigBool(newVal);
            zalgoCell.setChecked(newVal);
        });
        dataCard.addView(zalgoCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(dataCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView dataDesc = new TextView(context);
        dataDesc.setText("Показ точных чисел в профилях и каналах. Фильтр Zalgo срезает вредоносные нагромождения диакритических знаков, предотвращая фризы скролла.");
        dataDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        dataDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        dataDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(dataDesc);

        // 3. ВРЕМЯ
        contentLayout.addView(createSectionHeader(context, "ВРЕМЯ"));

        LinearLayout timeCard = new LinearLayout(context);
        timeCard.setOrientation(LinearLayout.VERTICAL);
        timeCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        // Show Seconds
        secondsCell = new TextCheckCell(context);
        secondsCell.setBackgroundColor(0x00000000);
        secondsCell.setTextAndValueAndCheck("Время с секундами", "12:34 → 12:34:56", NekoConfig.showSeconds.Bool(), false, false);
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
        timeDesc.setText("Секунды отображаются в метках времени сообщений, заголовках чатов и деталях отправки.");
        timeDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        timeDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        timeDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(timeDesc);

        // 4. НАВИГАЦИЯ
        contentLayout.addView(createSectionHeader(context, "НАВИГАЦИЯ"));

        LinearLayout navCard = new LinearLayout(context);
        navCard.setOrientation(LinearLayout.VERTICAL);
        navCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.COLOR_CARD_BLACK));

        navigationCell = new TextCell(context);
        navigationCell.setBackgroundColor(0x00000000);
        navigationCell.setTextAndValueAndIcon("Навигация в приложении", "Нижняя панель, меню, жесты", R.drawable.msg_newphone, false);
        navigationCell.setOnClickListener(v -> presentFragment(new OpenExteraAppNavigationActivity()));
        navCard.addView(navigationCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(navCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 10));

        TextView navDesc = new TextView(context);
        navDesc.setText("Настройка стилей нижней панели (скрыть / показать / плавающая), классического бокового меню (гамбургер) и порядка пунктов.");
        navDesc.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        navDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        navDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(navDesc);

        scrollView.addView(contentLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        fragmentView = scrollView;
        return fragmentView;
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
