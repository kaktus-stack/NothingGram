package org.telegram.nothing.technical;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;

public class NothingLogsActivity extends BaseFragment {

    private TextCheckCell loggingSwitchCell;
    private TextView crashTextView;
    private View crashCard;
    private TextView logcatTextView;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("[ NOTHING ] ЖУРНАЛ И ЛОГИ");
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

        ScrollView mainScrollView = new ScrollView(context);
        mainScrollView.setBackgroundColor(NothingTheme.bg());
        mainScrollView.setVerticalScrollBarEnabled(false);
        org.telegram.nothing.visuals.NothingMotionBlurController.attachScrollView(mainScrollView);

        LinearLayout contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(40));

        int cornerRadius = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());

        // 1. ДОБРОВОЛЬНЫЙ СБОР ЛОГОВ
        contentLayout.addView(createSectionHeader(context, "РЕЖИМ ЛОГИРОВАНИЯ"));

        LinearLayout switchCard = new LinearLayout(context);
        switchCard.setOrientation(LinearLayout.VERTICAL);
        switchCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));

        loggingSwitchCell = new TextCheckCell(context);
        loggingSwitchCell.setBackgroundColor(0x00000000);
        loggingSwitchCell.setTextAndCheck("Добровольный сбор логов", NothingTechnicalConfig.isVoluntaryLoggingEnabled(), false);
        loggingSwitchCell.setOnClickListener(v -> {
            boolean newVal = !NothingTechnicalConfig.isVoluntaryLoggingEnabled();
            NothingTechnicalConfig.setVoluntaryLoggingEnabled(newVal);
            loggingSwitchCell.setChecked(newVal);
        });
        switchCard.addView(loggingSwitchCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View swDiv = new View(context);
        swDiv.setBackgroundColor(NothingTheme.divider());
        switchCard.addView(swDiv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 0, 16, 0));

        TextCheckCell autoReportCell = new TextCheckCell(context);
        autoReportCell.setBackgroundColor(0x00000000);
        autoReportCell.setTextAndCheck("Автоотправка анонимных крашей", NothingCrashReporter.isAutoSendEnabled(), false);
        autoReportCell.setOnClickListener(v -> {
            boolean nv = !NothingCrashReporter.isAutoSendEnabled();
            NothingCrashReporter.setAutoSendEnabled(nv);
            autoReportCell.setChecked(nv);
        });
        switchCard.addView(autoReportCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(switchCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 8));

        TextView switchDesc = new TextView(context);
        switchDesc.setText("При сбоях вырезаются телефоны, @юзернеймы, токены и chat_id. Уходит только стек-трейс, версия, модель и Android — тестеру раз в сутки в дайджесте.");
        switchDesc.setTextColor(NothingTheme.textMuted());
        switchDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        switchDesc.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        contentLayout.addView(switchDesc);

        // 2. ПОСЛЕДНИЙ СБОЙ / КРАШ
        contentLayout.addView(createSectionHeader(context, "ПОСЛЕДНИЙ СБОЙ (CRASH LOG)"));

        LinearLayout crashCardLayout = new LinearLayout(context);
        crashCard = crashCardLayout;
        crashCardLayout.setOrientation(LinearLayout.VERTICAL);
        crashCardLayout.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));
        crashCardLayout.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        final String crashReport = NothingLogManager.getLastCrashReport();

        crashTextView = new TextView(context);
        crashTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        crashTextView.setTypeface(AndroidUtilities.mono());
        crashTextView.setTextColor(NothingTheme.textPrimary());
        crashTextView.setTextIsSelectable(true);

        if (TextUtils.isEmpty(crashReport)) {
            crashTextView.setText("● Сбоев и падений не зафиксировано.\nПриложение работает штатно.");
            crashTextView.setTextColor(0xFF88CC88);
            crashCardLayout.addView(crashTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        } else {
            crashTextView.setText(crashReport);

            ScrollView crashScroll = new ScrollView(context);
            crashScroll.addView(crashTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            crashCardLayout.addView(crashScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, AndroidUtilities.dp(180), 0, 0, 0, 10));

            LinearLayout crashBtnRow = new LinearLayout(context);
            crashBtnRow.setOrientation(LinearLayout.HORIZONTAL);

            Button copyCrashBtn = createSmallButton(context, "Скопировать", v -> {
                NothingLogManager.copyToClipboard(context, crashReport, "Отчет о сбое скопирован");
            });
            Button shareCrashBtn = createSmallButton(context, "Поделиться", v -> {
                NothingLogManager.shareText(context, "NothingGram Crash Report", crashReport);
            });
            Button clearCrashBtn = createSmallButton(context, "Очистить", v -> {
                NothingLogManager.clearCrashReport();
                crashTextView.setText("● Сбоев и падений не зафиксировано.\nПриложение работает штатно.");
                crashTextView.setTextColor(0xFF88CC88);
                crashBtnRow.setVisibility(View.GONE);
            });

            crashBtnRow.addView(copyCrashBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 4, 0));
            crashBtnRow.addView(shareCrashBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 4, 0, 4, 0));
            crashBtnRow.addView(clearCrashBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 4, 0, 0, 0));

            crashCardLayout.addView(crashBtnRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        contentLayout.addView(crashCardLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 16));

        // 3. ЖУРНАЛ СОБЫТИЙ (LOGCAT)
        contentLayout.addView(createSectionHeader(context, "ЖУРНАЛ СОБЫТИЙ (LOGCAT)"));

        LinearLayout logcatCard = new LinearLayout(context);
        logcatCard.setOrientation(LinearLayout.VERTICAL);
        logcatCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));
        logcatCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        logcatTextView = new TextView(context);
        logcatTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        logcatTextView.setTypeface(AndroidUtilities.mono());
        logcatTextView.setTextColor(NothingTheme.textSecondary());
        logcatTextView.setTextIsSelectable(true);
        logcatTextView.setText("Загрузка журнала...");

        ScrollView logcatScroll = new ScrollView(context);
        logcatScroll.addView(logcatTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        logcatCard.addView(logcatScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, AndroidUtilities.dp(220), 0, 0, 0, 10));

        // Asynchronously load logcat so UI remains responsive
        AndroidUtilities.runOnUIThread(() -> {
            new Thread(() -> {
                String logs = NothingLogManager.getRecentLogcat(180);
                AndroidUtilities.runOnUIThread(() -> {
                    if (logcatTextView != null) {
                        logcatTextView.setText(!TextUtils.isEmpty(logs) ? logs : "Журнал пуст");
                    }
                });
            }).start();
        }, 150);

        LinearLayout logcatBtnRow = new LinearLayout(context);
        logcatBtnRow.setOrientation(LinearLayout.HORIZONTAL);

        Button refreshBtn = createSmallButton(context, "Обновить", v -> {
            logcatTextView.setText("Обновление...");
            new Thread(() -> {
                String logs = NothingLogManager.getRecentLogcat(180);
                AndroidUtilities.runOnUIThread(() -> {
                    if (logcatTextView != null) {
                        logcatTextView.setText(!TextUtils.isEmpty(logs) ? logs : "Журнал пуст");
                    }
                });
            }).start();
        });

        Button copyLogcatBtn = createSmallButton(context, "Скопировать", v -> {
            CharSequence text = logcatTextView.getText();
            NothingLogManager.copyToClipboard(context, text != null ? text.toString() : "", "Журнал logcat скопирован");
        });

        Button exportAllBtn = createSmallButton(context, "Экспорт файла", v -> {
            NothingLogManager.shareLogFile(context);
        });

        logcatBtnRow.addView(refreshBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 4, 0));
        logcatBtnRow.addView(copyLogcatBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 4, 0, 4, 0));
        logcatBtnRow.addView(exportAllBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 4, 0, 0, 0));

        logcatCard.addView(logcatBtnRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        Button sendReportBtn = createSmallButton(context, "Отправить баг-репорт разработчику", v -> showSendReportDialog(context, crashReport));
        sendReportBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(10), NothingTheme.COLOR_NOTHING_RED));
        sendReportBtn.setTextColor(0xFFFFFFFF);
        logcatCard.addView(sendReportBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        contentLayout.addView(logcatCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 16));

        // 4. СИСТЕМНОЕ ОКРУЖЕНИЕ
        contentLayout.addView(createSectionHeader(context, "СИСТЕМА"));

        LinearLayout sysCard = new LinearLayout(context);
        sysCard.setOrientation(LinearLayout.VERTICAL);
        sysCard.setBackground(Theme.createRoundRectDrawable(cornerRadius, NothingTheme.card()));
        sysCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        TextView sysInfoTv = new TextView(context);
        sysInfoTv.setText(NothingLogManager.getDeviceInfoSummary());
        sysInfoTv.setTextColor(NothingTheme.textMuted());
        sysInfoTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        sysInfoTv.setTypeface(AndroidUtilities.mono());
        sysCard.addView(sysInfoTv);

        contentLayout.addView(sysCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 20));

        mainScrollView.addView(contentLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        fragmentView = mainScrollView;
        return fragmentView;
    }

    private void showSendReportDialog(Context context, String crashReport) {
        if (getParentActivity() == null) return;
        org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
        b.setTitle("Отправить баг-репорт");
        android.widget.EditText noteEdit = new android.widget.EditText(context);
        noteEdit.setHint("Коротко опиши баг (что делал перед этим)");
        noteEdit.setTextColor(NothingTheme.textPrimary());
        noteEdit.setHintTextColor(NothingTheme.textMuted());
        noteEdit.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        b.setView(noteEdit);
        b.setPositiveButton("Отправить", (d, w) -> {
            String note = noteEdit.getText() != null ? noteEdit.getText().toString().trim() : "";
            String logTail = logcatTextView != null && logcatTextView.getText() != null ? logcatTextView.getText().toString() : "";
            String payload = !TextUtils.isEmpty(crashReport) ? (crashReport + "\n--- LOGCAT ---\n" + logTail) : logTail;
            String title = !TextUtils.isEmpty(note) ? note : (!TextUtils.isEmpty(crashReport) ? "Crash Report" : "Manual Bug Report");
            NothingCrashReporter.reportAsync(!TextUtils.isEmpty(crashReport) ? "crash" : "manual", title, payload, note, (ok, msg) -> {
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show();
            });
        });
        b.setNegativeButton("Отмена", null);
        showDialog(b.create());
    }

    private Button createSmallButton(Context context, String label, View.OnClickListener onClickListener) {
        Button btn = new Button(context);
        btn.setText(label);
        btn.setTextColor(NothingTheme.textPrimary());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        btn.setTypeface(NothingTheme.getNtypeFont());
        btn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(4), AndroidUtilities.dp(8), AndroidUtilities.dp(4));
        btn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), 0xFF2A2A2A));
        btn.setOnClickListener(onClickListener);
        return btn;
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
