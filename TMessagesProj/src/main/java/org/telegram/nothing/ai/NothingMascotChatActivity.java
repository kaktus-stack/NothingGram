package org.telegram.nothing.ai;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Native NothingGram Mascot ("Палитра Смерти") AI Assistant Chat Activity.
 * Answers questions using full NothingGram feature catalog via user's own API key,
 * with automatic fast/free model discovery (Gemini Flash-Lite / Claude Haiku / OpenRouter Free)
 * and fallback manual model picker.
 */
public class NothingMascotChatActivity extends BaseFragment {

    private static final int MENU_API_SETTINGS = 1;
    private static final int MENU_PICK_MODEL = 2;
    private static final int MENU_CLEAR_CHAT = 3;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nothing-mascot-ai");
        t.setDaemon(true);
        return t;
    });

    private final List<NothingAiClient.ChatMessage> history = new ArrayList<>();
    private LinearLayout chatList;
    private ScrollView chatScroll;
    private EditText inputEdit;
    private TextView sendBtn;
    private LinearLayout keyWarningCard;
    private TextView modelBadge;
    private volatile boolean busy = false;
    private View typingRow;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("Palitra AI // Assistant", "Палитра Смерти // ИИ"));
        actionBar.setSubtitle(buildSubtitleText());
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setSubtitleColor(NothingTheme.textMuted());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_PICK_MODEL, R.drawable.msg_bot);
        menu.addItem(MENU_API_SETTINGS, R.drawable.msg_settings);
        menu.addItem(MENU_CLEAR_CHAT, R.drawable.msg_delete);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_API_SETTINGS) {
                    showApiSettingsDialog(context);
                } else if (id == MENU_PICK_MODEL) {
                    discoverAndPickModel(context, true);
                } else if (id == MENU_CLEAR_CHAT) {
                    resetConversation(context);
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NothingTheme.bg());

        // Top mascot status strip
        LinearLayout topStrip = new LinearLayout(context);
        topStrip.setOrientation(LinearLayout.HORIZONTAL);
        topStrip.setGravity(Gravity.CENTER_VERTICAL);
        topStrip.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(8));
        topStrip.setBackgroundColor(NothingTheme.card());

        ImageView miniMascot = new ImageView(context);
        miniMascot.setImageResource(R.drawable.nothing_mascot_palitra);
        miniMascot.setScaleType(ImageView.ScaleType.FIT_CENTER);
        topStrip.addView(miniMascot, LayoutHelper.createLinear(34, 42, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        LinearLayout stripInfo = new LinearLayout(context);
        stripInfo.setOrientation(LinearLayout.VERTICAL);

        TextView stripTitle = new TextView(context);
        stripTitle.setText(NothingLocale.tr("NOTHINGGRAM GUIDE", "ГИД ПО NOTHINGGRAM"));
        stripTitle.setTextColor(NothingTheme.textPrimary());
        stripTitle.setTypeface(NothingTheme.getNdotFont());
        stripTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        stripInfo.addView(stripTitle);

        modelBadge = new TextView(context);
        modelBadge.setTextColor(NothingTheme.textMuted());
        modelBadge.setTypeface(NothingTheme.getNtypeFont());
        modelBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        modelBadge.setSingleLine(true);
        modelBadge.setEllipsize(TextUtils.TruncateAt.END);
        stripInfo.addView(modelBadge);

        topStrip.addView(stripInfo, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

        TextView apiPill = createPillButton(context, "[ ⚙ API ]", false, v -> showApiSettingsDialog(context));
        topStrip.addView(apiPill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 6, 0, 0, 0));
        root.addView(topStrip, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View topDiv = new View(context);
        topDiv.setBackgroundColor(NothingTheme.divider());
        root.addView(topDiv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        // API key banner if not configured
        keyWarningCard = new LinearLayout(context);
        keyWarningCard.setOrientation(LinearLayout.HORIZONTAL);
        keyWarningCard.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable warnBg = new GradientDrawable();
        warnBg.setColor(0x1FD71921);
        warnBg.setCornerRadius(AndroidUtilities.dp(12));
        warnBg.setStroke(AndroidUtilities.dp(1), 0x88D71921);
        keyWarningCard.setBackground(warnBg);
        keyWarningCard.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        TextView warnTv = new TextView(context);
        warnTv.setText(NothingLocale.tr(
                "Add your API key (Gemini / Claude / OpenRouter / Groq / OpenAI) — model picks automatically.",
                "Укажи свой API-ключ (Gemini / Claude / OpenRouter / Groq / OpenAI) — быстрая модель подберётся сама."
        ));
        warnTv.setTextColor(NothingTheme.textPrimary());
        warnTv.setTypeface(NothingTheme.getNtypeFont());
        warnTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        keyWarningCard.addView(warnTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        TextView keyBtn = createPillButton(context, NothingLocale.tr("KEY", "КЛЮЧ"), true, v -> showApiSettingsDialog(context));
        keyWarningCard.addView(keyBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        root.addView(keyWarningCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 12, 8, 12, 0));

        // Chat messages list
        chatScroll = new ScrollView(context);
        chatScroll.setVerticalScrollBarEnabled(false);
        org.telegram.nothing.visuals.NothingMotionBlurController.attachScrollView(chatScroll);
        chatList = new LinearLayout(context);
        chatList.setOrientation(LinearLayout.VERTICAL);
        chatList.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        chatScroll.addView(chatList, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        root.addView(chatScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1.0f));

        // Quick question chips
        HorizontalScrollView chipsScroll = new HorizontalScrollView(context);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        chipsScroll.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(4));
        LinearLayout chipsRow = new LinearLayout(context);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] quickPrompts = NothingLocale.isRussian() ? new String[]{
                "Все фичи NothingGram",
                "Настройка Motion Blur и визуалов",
                "Как работает Ghost Mode?",
                "Плагины .nplug и AI Builder",
                "Бейджи устройств и Glyph"
        } : new String[]{
                "All NothingGram features",
                "Motion Blur & Visuals setup",
                "How does Ghost Mode work?",
                ".nplug plugins & AI Builder",
                "Device badges & Glyph"
        };
        for (String q : quickPrompts) {
            TextView chip = createPillButton(context, q, false, v -> sendPrompt(context, q));
            chipsRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        }
        chipsScroll.addView(chipsRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(chipsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Input bar
        View bottomDiv = new View(context);
        bottomDiv.setBackgroundColor(NothingTheme.divider());
        root.addView(bottomDiv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        LinearLayout inputBar = new LinearLayout(context);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        inputBar.setBackgroundColor(NothingTheme.card());
        inputBar.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(8), AndroidUtilities.dp(10), AndroidUtilities.dp(10));

        inputEdit = new EditText(context);
        inputEdit.setHint(NothingLocale.tr("Ask about NothingGram...", "Спроси о функциях NothingGram..."));
        inputEdit.setHintTextColor(NothingTheme.textMuted());
        inputEdit.setTextColor(NothingTheme.textPrimary());
        inputEdit.setTypeface(NothingTheme.getNtypeFont());
        inputEdit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        inputEdit.setMaxLines(4);
        inputEdit.setImeOptions(EditorInfo.IME_ACTION_SEND);
        GradientDrawable editBg = new GradientDrawable();
        editBg.setColor(NothingTheme.bg());
        editBg.setCornerRadius(AndroidUtilities.dp(14));
        editBg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
        inputEdit.setBackground(editBg);
        inputEdit.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        inputBar.addView(inputEdit, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        sendBtn = createPillButton(context, "↑", true, v -> {
            String txt = inputEdit.getText() != null ? inputEdit.getText().toString().trim() : "";
            if (!txt.isEmpty()) {
                inputEdit.setText("");
                sendPrompt(context, txt);
            }
        });
        sendBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        sendBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        inputBar.addView(sendBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        root.addView(inputBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        addIntroWelcome(context);
        refreshHeaderStatus();

        // Auto-discover fast free model silently on entry if key exists & model not chosen yet
        if (!TextUtils.isEmpty(NothingAiClient.getApiKey()) && TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
            discoverAndPickModel(context, false);
        }

        fragmentView = root;
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        executor.shutdownNow();
    }

    private void addIntroWelcome(Context context) {
        String welcome = NothingLocale.tr(
                "Hey! I'm the Palitra guide inside NothingGram 🍎\nTap a quick topic below or ask anything — I know every feature, setting, Motion Blur, Ghost Mode, Glyph, SSH, and .nplug plugins!",
                "Привет! Я гид из «Палитры Смерти» внутри NothingGram 🍎\nВыбери быстрый вопрос ниже или напиши свой — я знаю каждую настройку форка: Motion Blur, Призрак, Glyph, бейджи, SSH, плагины .nplug и AI Builder!"
        );
        appendBubble(context, false, welcome, false);
    }

    private void resetConversation(Context context) {
        if (busy) return;
        history.clear();
        chatList.removeAllViews();
        addIntroWelcome(context);
        BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, NothingLocale.tr("Chat cleared", "Диалог очищен")).show();
    }

    private String buildSubtitleText() {
        int provider = NothingAiClient.resolveEffectiveProvider();
        String pName = NothingAiClient.getProviderDisplayName(provider);
        String model = NothingAiClient.getSelectedModel();
        if (TextUtils.isEmpty(NothingAiClient.getApiKey())) {
            return NothingLocale.tr("API key not set", "API-ключ не задан");
        }
        return pName + " · " + (TextUtils.isEmpty(model) ? NothingLocale.tr("Auto selecting...", "Автовыбор модели...") : model);
    }

    private void refreshHeaderStatus() {
        boolean hasKey = !TextUtils.isEmpty(NothingAiClient.getApiKey());
        if (keyWarningCard != null) {
            keyWarningCard.setVisibility(hasKey ? View.GONE : View.VISIBLE);
        }
        String sub = buildSubtitleText();
        if (actionBar != null) {
            actionBar.setSubtitle(sub);
        }
        if (modelBadge != null) {
            modelBadge.setText(hasKey ? sub : NothingLocale.tr("Tap API to connect your key", "Нажми API, чтобы вставить свой ключ"));
        }
    }

    private void sendPrompt(Context context, String text) {
        if (busy) {
            Toast.makeText(context, NothingLocale.tr("Wait for response...", "Дождись ответа..."), Toast.LENGTH_SHORT).show();
            return;
        }
        if (TextUtils.isEmpty(NothingAiClient.getApiKey())) {
            showApiSettingsDialog(context);
            return;
        }

        appendBubble(context, true, text, true);
        history.add(new NothingAiClient.ChatMessage("user", text));
        setBusyState(context, true);

        executor.execute(() -> {
            try {
                // Ensure fast/free model picked before sending
                if (TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
                    NothingAiClient.ModelDiscoveryResult res = NothingAiClient.fetchModelsAndAutoPick();
                    if (TextUtils.isEmpty(res.recommendedModel)) {
                        AndroidUtilities.runOnUIThread(() -> {
                            setBusyState(context, false);
                            refreshHeaderStatus();
                            showModelPickerDialog(context, res.allModels, () -> sendRetryLastPrompt(context));
                        });
                        return;
                    }
                    NothingAiClient.setSelectedModel(res.recommendedModel);
                }

                String reply = NothingAiClient.generateReply(NothingKnowledgeBase.MASCOT_SYSTEM_PROMPT, history, 0.45f);
                history.add(new NothingAiClient.ChatMessage("assistant", reply));
                AndroidUtilities.runOnUIThread(() -> {
                    setBusyState(context, false);
                    refreshHeaderStatus();
                    appendBubble(context, false, reply, true);
                });
            } catch (NothingAiClient.ModelSelectionRequiredException ex) {
                AndroidUtilities.runOnUIThread(() -> {
                    setBusyState(context, false);
                    refreshHeaderStatus();
                    showModelPickerDialog(context, ex.availableModels, () -> sendRetryLastPrompt(context));
                });
            } catch (Throwable t) {
                String err = t.getMessage() != null ? t.getMessage() : t.toString();
                AndroidUtilities.runOnUIThread(() -> {
                    setBusyState(context, false);
                    appendBubble(context, false, "✕ " + err, false);
                });
            }
        });
    }

    private void sendRetryLastPrompt(Context context) {
        if (busy || history.isEmpty()) return;
        NothingAiClient.ChatMessage last = history.get(history.size() - 1);
        if (!"user".equals(last.role)) return;
        setBusyState(context, true);
        executor.execute(() -> {
            try {
                String reply = NothingAiClient.generateReply(NothingKnowledgeBase.MASCOT_SYSTEM_PROMPT, history, 0.45f);
                history.add(new NothingAiClient.ChatMessage("assistant", reply));
                AndroidUtilities.runOnUIThread(() -> {
                    setBusyState(context, false);
                    refreshHeaderStatus();
                    appendBubble(context, false, reply, true);
                });
            } catch (Throwable t) {
                String err = t.getMessage() != null ? t.getMessage() : t.toString();
                AndroidUtilities.runOnUIThread(() -> {
                    setBusyState(context, false);
                    appendBubble(context, false, "✕ " + err, false);
                });
            }
        });
    }

    private void discoverAndPickModel(Context context, boolean forceShowPickerIfNoneOrManual) {
        if (TextUtils.isEmpty(NothingAiClient.getApiKey())) {
            showApiSettingsDialog(context);
            return;
        }
        if (forceShowPickerIfNoneOrManual) {
            Toast.makeText(context, NothingLocale.tr("Fetching models...", "Загружаю список моделей..."), Toast.LENGTH_SHORT).show();
        }
        executor.execute(() -> {
            try {
                NothingAiClient.ModelDiscoveryResult res = NothingAiClient.fetchModelsAndAutoPick();
                AndroidUtilities.runOnUIThread(() -> {
                    if (!TextUtils.isEmpty(res.recommendedModel) && TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
                        NothingAiClient.setSelectedModel(res.recommendedModel);
                    }
                    refreshHeaderStatus();
                    if (forceShowPickerIfNoneOrManual || TextUtils.isEmpty(NothingAiClient.getSelectedModel())) {
                        showModelPickerDialog(context, res.allModels, null);
                    }
                });
            } catch (Throwable t) {
                if (forceShowPickerIfNoneOrManual) {
                    String err = t.getMessage() != null ? t.getMessage() : t.toString();
                    AndroidUtilities.runOnUIThread(() -> Toast.makeText(context, err, Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void showModelPickerDialog(Context context, List<String> models, Runnable onChosen) {
        if (getParentActivity() == null) return;
        if (models == null || models.isEmpty()) {
            AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
            b.setTitle(NothingLocale.tr("Enter model ID", "Введи ID модели вручную"));
            EditText et = new EditText(context);
            et.setText(NothingAiClient.getSelectedModel());
            et.setHint("gemini-3.5-flash-lite / claude-haiku-5-5");
            et.setTextColor(NothingTheme.textPrimary());
            et.setHintTextColor(NothingTheme.textMuted());
            b.setView(et);
            b.setPositiveButton(NothingLocale.tr("Save", "Сохранить"), (d, w) -> {
                String m = et.getText().toString().trim();
                if (!m.isEmpty()) {
                    NothingAiClient.setSelectedModel(m);
                    NothingAiClient.setAutoPickModel(false);
                    refreshHeaderStatus();
                    if (onChosen != null) onChosen.run();
                }
            });
            b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
            showDialog(b.create());
            return;
        }

        CharSequence[] items = models.toArray(new CharSequence[0]);
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(NothingLocale.tr("Choose AI Model (" + models.size() + ")", "Выбор модели (" + models.size() + ")"));
        b.setItems(items, (dialog, which) -> {
            String picked = models.get(which);
            NothingAiClient.setSelectedModel(picked);
            NothingAiClient.setAutoPickModel(false);
            refreshHeaderStatus();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_bot, picked).show();
            if (onChosen != null) {
                onChosen.run();
            }
        });
        b.setNeutralButton(NothingLocale.tr("Auto-pick", "Автоподбор"), (d, w) -> {
            NothingAiClient.setSelectedModel("");
            NothingAiClient.setAutoPickModel(true);
            discoverAndPickModel(context, false);
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        showDialog(b.create());
    }

    private void showApiSettingsDialog(Context context) {
        if (getParentActivity() == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(NothingLocale.tr("[ API & MODEL ]", "[ НАСТРОЙКИ ИИ API ]"));

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), AndroidUtilities.dp(8));

        final int[] providerRef = {NothingAiClient.getProviderMode()};
        String[] providerNames = NothingAiClient.getProviderModeTitles();

        TextView provBtn = createPillButton(context,
                NothingLocale.tr("Provider: ", "Провайдер: ") + providerNames[providerRef[0]],
                false,
                v -> {
                    AlertDialog.Builder pb = new AlertDialog.Builder(getParentActivity());
                    pb.setTitle(NothingLocale.tr("Select provider", "Выбор провайдера"));
                    pb.setItems(providerNames, (d2, w2) -> {
                        providerRef[0] = w2;
                        ((TextView) v).setText(NothingLocale.tr("Provider: ", "Провайдер: ") + providerNames[w2]);
                    });
                    pb.show();
                });
        box.addView(provBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        TextView keyLbl = new TextView(context);
        keyLbl.setText(NothingLocale.tr("API Key (Gemini / Claude / OpenRouter / Groq / OpenAI):", "API-ключ (определится сам по префиксу):"));
        keyLbl.setTextColor(NothingTheme.textMuted());
        keyLbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        box.addView(keyLbl, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        EditText keyInput = new EditText(context);
        keyInput.setText(NothingAiClient.getApiKey());
        keyInput.setHint("AIza... / sk-ant-... / sk-or-... / gsk_...");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyInput.setTextColor(NothingTheme.textPrimary());
        keyInput.setHintTextColor(0x66FFFFFF);
        box.addView(keyInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        TextView baseLbl = new TextView(context);
        baseLbl.setText(NothingLocale.tr("Custom Base URL (only for Custom OpenAI API):", "Custom Base URL (только для своего endpoint):"));
        baseLbl.setTextColor(NothingTheme.textMuted());
        baseLbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        box.addView(baseLbl, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        EditText baseInput = new EditText(context);
        baseInput.setText(NothingAiClient.getCustomBaseUrl());
        baseInput.setTextColor(NothingTheme.textPrimary());
        box.addView(baseInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        b.setView(box);
        b.setPositiveButton(NothingLocale.tr("Save & Auto-pick", "Сохранить и подобрать"), (d, w) -> {
            NothingAiClient.setProviderMode(providerRef[0]);
            NothingAiClient.setApiKey(keyInput.getText().toString().trim());
            NothingAiClient.setCustomBaseUrl(baseInput.getText().toString().trim());
            NothingAiClient.setSelectedModel("");
            NothingAiClient.setAutoPickModel(true);
            refreshHeaderStatus();
            discoverAndPickModel(context, false);
        });
        b.setNeutralButton(NothingLocale.tr("Choose model", "Выбрать модель"), (d, w) -> {
            NothingAiClient.setProviderMode(providerRef[0]);
            NothingAiClient.setApiKey(keyInput.getText().toString().trim());
            NothingAiClient.setCustomBaseUrl(baseInput.getText().toString().trim());
            refreshHeaderStatus();
            discoverAndPickModel(context, true);
        });
        b.setNegativeButton(NothingLocale.tr("Cancel", "Отмена"), null);
        showDialog(b.create());
    }

    private void setBusyState(Context context, boolean isBusy) {
        this.busy = isBusy;
        if (sendBtn != null) {
            sendBtn.setAlpha(isBusy ? 0.5f : 1f);
        }
        if (isBusy) {
            if (typingRow == null) {
                typingRow = appendBubbleView(context, false, NothingLocale.tr("Thinking...", "Думаю..."), false);
            }
        } else if (typingRow != null) {
            chatList.removeView(typingRow);
            typingRow = null;
        }
    }

    private void appendBubble(Context context, boolean isUser, String text, boolean allowCopy) {
        appendBubbleView(context, isUser, text, allowCopy);
    }

    private View appendBubbleView(Context context, boolean isUser, String text, boolean allowCopy) {
        LinearLayout wrapper = new LinearLayout(context);
        wrapper.setOrientation(LinearLayout.HORIZONTAL);
        wrapper.setGravity(isUser ? Gravity.END : Gravity.START);
        wrapper.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));

        if (!isUser) {
            ImageView ava = new ImageView(context);
            ava.setImageResource(R.drawable.nothing_mascot_palitra);
            ava.setScaleType(ImageView.ScaleType.FIT_CENTER);
            wrapper.addView(ava, LayoutHelper.createLinear(28, 36, Gravity.BOTTOM, 0, 0, 6, 2));
        }

        TextView bubble = new TextView(context);
        bubble.setText(text);
        bubble.setTextColor(NothingTheme.textPrimary());
        bubble.setTypeface(NothingTheme.getNtypeFont());
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        bubble.setLineSpacing(AndroidUtilities.dp(2), 1f);
        bubble.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(9), AndroidUtilities.dp(12), AndroidUtilities.dp(9));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(isUser ? 0x26D71921 : NothingTheme.card());
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setStroke(AndroidUtilities.dp(1), isUser ? 0x80D71921 : NothingTheme.borderSubtle());
        bubble.setBackground(bg);

        if (allowCopy) {
            bubble.setOnLongClickListener(v -> {
                AndroidUtilities.addToClipboard(text);
                BulletinFactory.of(this).createCopyBulletin(NothingLocale.tr("Copied", "Скопировано")).show();
                return true;
            });
        }

        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        if (isUser) {
            lp.leftMargin = AndroidUtilities.dp(48);
        } else {
            lp.rightMargin = AndroidUtilities.dp(32);
        }
        wrapper.addView(bubble, lp);
        chatList.addView(wrapper);

        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        return wrapper;
    }

    private TextView createPillButton(Context context, String label, boolean accent, View.OnClickListener listener) {
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTypeface(NothingTheme.getNdotFont());
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        btn.setTextColor(accent ? NothingTheme.COLOR_PURE_WHITE : NothingTheme.textPrimary());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(accent ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.pillBg());
        bg.setCornerRadius(AndroidUtilities.dp(10));
        bg.setStroke(AndroidUtilities.dp(1), accent ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.borderSubtle());
        btn.setBackground(bg);
        btn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(6));
        btn.setSingleLine(true);
        btn.setOnClickListener(listener);
        return btn;
    }
}
