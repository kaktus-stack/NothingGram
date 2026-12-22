package org.telegram.nothing.ai;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.llm.LlmConfig;
import tw.nekomimi.nekogram.llm.net.LlmResponse;
import tw.nekomimi.nekogram.llm.net.OpenAICompatClient;
import tw.nekomimi.nekogram.llm.net.VertexGeminiClient;
import tw.nekomimi.nekogram.llm.preset.PresetRegistry;
import tw.nekomimi.nekogram.translate.Translator;
import xyz.nextalone.nagram.NaConfig;

/**
 * NothingGram ( NOTHING ) AI Settings
 * Provides full control over neural network providers (OpenRouter, DeepSeek, OpenAI, Gemini, Groq, Custom),
 * API keys, dynamic model loading from the provider API, and AI message translation.
 */
public class NothingAiSettingsActivity extends BaseFragment {

    private RecyclerListView listView;
    private ListAdapter listAdapter;

    private int rowCount = 0;
    private int providerHeaderRow = -1;
    private int apiKeyRow = -1;
    private int providerRow = -1;
    private int customUrlRow = -1;
    private int modelRow = -1;
    private int testConnectionRow = -1;
    private int providerDividerRow = -1;

    private int translateHeaderRow = -1;
    private int enableAiTranslateRow = -1;
    private int translateInPlaceRow = -1;
    private int targetLangRow = -1;
    private int translateDividerRow = -1;
    private int infoPrivacyRow = -1;

    private static final String[] PROVIDER_NAMES = new String[]{
            "OpenRouter (openrouter.ai)",
            "DeepSeek (api.deepseek.com)",
            "OpenAI (api.openai.com)",
            "Google AI Studio (Gemini)",
            "Groq (api.groq.com)",
            "Custom URL / Свой сервер"
    };

    private static final int[] PROVIDER_PRESETS = new int[]{
            PresetRegistry.OPENROUTER,
            PresetRegistry.DEEPSEEK,
            PresetRegistry.OPENAI,
            PresetRegistry.GOOGLE_AI_STUDIO,
            PresetRegistry.GROQ,
            PresetRegistry.CUSTOM
    };

    @Override
    public boolean onFragmentCreate() {
        updateRows();
        return super.onFragmentCreate();
    }

    private void updateRows() {
        rowCount = 0;
        providerHeaderRow = rowCount++;
        apiKeyRow = rowCount++;
        providerRow = rowCount++;
        int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
        if (preset == PresetRegistry.CUSTOM) {
            customUrlRow = rowCount++;
        } else {
            customUrlRow = -1;
        }
        modelRow = rowCount++;
        testConnectionRow = rowCount++;
        providerDividerRow = rowCount++;

        translateHeaderRow = rowCount++;
        enableAiTranslateRow = rowCount++;
        translateInPlaceRow = rowCount++;
        targetLangRow = rowCount++;
        translateDividerRow = rowCount++;
        infoPrivacyRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.NothingAiFeaturesTitle));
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

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;
        frameLayout.setBackgroundColor(NothingTheme.bg());

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(listAdapter = new ListAdapter(context));
        listView.setOnItemClickListener(this::onItemClick);

        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        return fragmentView;
    }

    private void onItemClick(View view, int position) {
        if (position == apiKeyRow) {
            showApiKeyDialog();
        } else if (position == providerRow) {
            showProviderDialog();
        } else if (position == customUrlRow) {
            showCustomUrlDialog();
        } else if (position == modelRow) {
            showModelSelectionDialog();
        } else if (position == testConnectionRow) {
            testAiConnection();
        } else if (position == enableAiTranslateRow) {
            boolean current = isAiTranslateEnabled();
            setAiTranslateEnabled(!current);
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(!current);
            }
        } else if (position == translateInPlaceRow) {
            int mode = NaConfig.INSTANCE.getTranslatorMode().Int();
            int newMode = mode == 0 ? 1 : 0;
            NaConfig.INSTANCE.getTranslatorMode().setConfigInt(newMode);
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(newMode == 0);
            }
        } else if (position == targetLangRow) {
            showTargetLanguageDialog();
        }
    }

    private boolean isAiTranslateEnabled() {
        return NekoConfig.translationProvider.Int() == Translator.providerLLMTranslator;
    }

    private void setAiTranslateEnabled(boolean enabled) {
        if (enabled) {
            NekoConfig.translationProvider.setConfigInt(Translator.providerLLMTranslator);
            NekoConfig.showTranslate.setConfigBool(true);
            NaConfig.INSTANCE.getShowTranslateMessageLLM().setConfigBool(true);
        } else {
            NekoConfig.translationProvider.setConfigInt(0);
        }
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    private void showProviderDialog() {
        if (getParentActivity() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.NothingAiProvider));

        int currentPreset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
        int selectedIndex = 0;
        for (int i = 0; i < PROVIDER_PRESETS.length; i++) {
            if (PROVIDER_PRESETS[i] == currentPreset) {
                selectedIndex = i;
                break;
            }
        }

        builder.setItems(PROVIDER_NAMES, (dialog, which) -> {
            dialog.dismiss();
            int newPreset = PROVIDER_PRESETS[which];
            NaConfig.INSTANCE.getLlmProviderPreset().setConfigInt(newPreset);
            // Default model if unset
            String saved = LlmConfig.getSavedModelName(newPreset);
            if (TextUtils.isEmpty(saved)) {
                LlmConfig.setSavedModelName(newPreset, LlmConfig.getDefaultModelName(newPreset));
            }
            updateRows();
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showApiKeyDialog() {
        if (getParentActivity() == null) return;
        int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
        String currentKey = LlmConfig.getApiKeyConfigItem(preset).String();

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.NothingAiApiKey));
        builder.setMessage(getString(R.string.NothingAiApiKeyNotice));

        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), 0);

        EditTextBoldCursor editText = new EditTextBoldCursor(getParentActivity());
        editText.setTextSize(16);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        editText.setHint(getString(R.string.NothingAiApiKeyHint));
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        if (!TextUtils.isEmpty(currentKey)) {
            editText.setText(currentKey);
            editText.setSelection(currentKey.length());
        }
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        builder.setView(container);

        builder.setPositiveButton(getString(R.string.Save), (dialog, which) -> {
            String newKey = editText.getText() != null ? editText.getText().toString().trim() : "";
            LlmConfig.getApiKeyConfigItem(preset).setConfigString(newKey);
            NaConfig.INSTANCE.getLlmApiKey().setConfigString(newKey);
            // Also enable AI translation if user just set an API key
            if (!TextUtils.isEmpty(newKey) && !isAiTranslateEnabled()) {
                setAiTranslateEnabled(true);
            }
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_bot, getString(R.string.OK)).show();
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showCustomUrlDialog() {
        if (getParentActivity() == null) return;
        int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
        String currentUrl = LlmConfig.getEffectiveBaseUrl(preset);

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.NothingAiCustomUrl));

        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), 0);

        EditTextBoldCursor editText = new EditTextBoldCursor(getParentActivity());
        editText.setTextSize(16);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHint("https://api.openai.com/v1");
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (!TextUtils.isEmpty(currentUrl)) {
            editText.setText(currentUrl);
            editText.setSelection(currentUrl.length());
        }
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        builder.setView(container);

        builder.setPositiveButton(getString(R.string.Save), (dialog, which) -> {
            String newUrl = editText.getText() != null ? editText.getText().toString().trim() : "";
            LlmConfig.setSavedCustomBaseUrl(newUrl);
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showModelSelectionDialog() {
        if (getParentActivity() == null) return;
        int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
        String apiKey = LlmConfig.getFirstApiKey(preset);
        String baseUrl = LlmConfig.getEffectiveBaseUrl(preset);
        String currentModel = LlmConfig.getEffectiveModelName(preset);

        if (TextUtils.isEmpty(apiKey) && preset != PresetRegistry.GOOGLE_AGENT_PLATFORM) {
            AlertDialog.Builder errBuilder = new AlertDialog.Builder(getParentActivity());
            errBuilder.setTitle(getString(R.string.NothingAiModel));
            errBuilder.setMessage(getString(R.string.NothingAiEnterApiKeyFirst));
            errBuilder.setPositiveButton(getString(R.string.NothingAiApiKey), (d, w) -> showApiKeyDialog());
            errBuilder.setNegativeButton(getString(R.string.Cancel), null);
            showDialog(errBuilder.create());
            return;
        }

        AlertDialog progressDialog = new AlertDialog(getParentActivity(), 3);
        progressDialog.setMessage(getString(R.string.Loading));
        progressDialog.setCanceledOnTouchOutside(false);
        progressDialog.show();

        Utilities.globalQueue.postRunnable(() -> {
            LlmResponse<List<String>> res = preset == PresetRegistry.GOOGLE_AGENT_PLATFORM
                    ? VertexGeminiClient.getModels()
                    : OpenAICompatClient.fetchModels(baseUrl, apiKey);

            AndroidUtilities.runOnUIThread(() -> {
                progressDialog.dismiss();
                List<String> modelsList = new ArrayList<>();
                if (res.isSuccess() && res.data() != null && !res.data().isEmpty()) {
                    modelsList.addAll(res.data());
                    Collections.sort(modelsList, String.CASE_INSENSITIVE_ORDER);
                } else {
                    // Fallback to presets if load failed or provider has known defaults
                    modelsList.add(LlmConfig.getDefaultModelName(preset));
                    if (preset == PresetRegistry.OPENROUTER) {
                        modelsList.add("google/gemini-2.0-flash-001");
                        modelsList.add("deepseek/deepseek-chat");
                        modelsList.add("openai/gpt-4o-mini");
                        modelsList.add("meta-llama/llama-3.3-70b-instruct:free");
                    } else if (preset == PresetRegistry.DEEPSEEK) {
                        modelsList.add("deepseek-chat");
                        modelsList.add("deepseek-reasoner");
                    } else if (preset == PresetRegistry.OPENAI) {
                        modelsList.add("gpt-4o-mini");
                        modelsList.add("gpt-4o");
                    } else if (preset == PresetRegistry.GOOGLE_AI_STUDIO) {
                        modelsList.add("gemini-2.0-flash");
                        modelsList.add("gemini-1.5-flash");
                        modelsList.add("gemini-1.5-pro");
                    }
                }

                showModelsListDialog(preset, modelsList, currentModel);
            });
        });
    }

    private void showModelsListDialog(int preset, List<String> models, String currentModel) {
        if (getParentActivity() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.NothingAiModelSelect));

        LinearLayout root = new LinearLayout(getParentActivity());
        root.setOrientation(LinearLayout.VERTICAL);

        EditTextBoldCursor searchEdit = new EditTextBoldCursor(getParentActivity());
        searchEdit.setHint(getString(R.string.Search));
        searchEdit.setTextSize(15);
        searchEdit.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12), AndroidUtilities.dp(20), AndroidUtilities.dp(12));
        root.addView(searchEdit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        RecyclerListView rlv = new RecyclerListView(getParentActivity());
        rlv.setLayoutManager(new LinearLayoutManager(getParentActivity()));

        List<String> filteredList = new ArrayList<>(models);
        AlertDialog[] dialogRef = new AlertDialog[1];

        RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                TextSettingsCell cell = new TextSettingsCell(parent.getContext());
                cell.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(cell);
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                String item = filteredList.get(position);
                boolean isSelected = item.equalsIgnoreCase(currentModel);
                cell.setText(item, position < filteredList.size() - 1);
                cell.setTextColor(isSelected ? Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4) : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            }

            @Override
            public int getItemCount() {
                return filteredList.size();
            }
        };
        rlv.setAdapter(adapter);

        rlv.setOnItemClickListener((v, pos) -> {
            if (pos >= 0 && pos < filteredList.size()) {
                String chosen = filteredList.get(pos);
                LlmConfig.setSavedModelName(preset, chosen);
                NaConfig.INSTANCE.getLlmModelName().setConfigString(chosen);
                if (listAdapter != null) listAdapter.notifyDataSetChanged();
                if (dialogRef[0] != null) dialogRef[0].dismiss();
            }
        });

        searchEdit.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredList.clear();
                for (String m : models) {
                    if (m.toLowerCase(Locale.ROOT).contains(q)) {
                        filteredList.add(m);
                    }
                }
                if (!q.isEmpty() && !filteredList.contains(q)) {
                    filteredList.add(0, q); // Allow typing custom model directly!
                }
                adapter.notifyDataSetChanged();
            }
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });

        root.addView(rlv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, AndroidUtilities.dp(320)));
        builder.setView(root);
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(dialogRef[0] = builder.create());
    }

    private void testAiConnection() {
        if (getParentActivity() == null) return;
        int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
        String apiKey = LlmConfig.getFirstApiKey(preset);
        String baseUrl = LlmConfig.getEffectiveBaseUrl(preset);
        String model = LlmConfig.getEffectiveModelName(preset);

        if (TextUtils.isEmpty(apiKey) && preset != PresetRegistry.GOOGLE_AGENT_PLATFORM) {
            Toast.makeText(getParentActivity(), getString(R.string.NothingAiEnterApiKeyFirst), Toast.LENGTH_SHORT).show();
            return;
        }

        AlertDialog progressDialog = new AlertDialog(getParentActivity(), 3);
        progressDialog.setMessage(getString(R.string.OEAiThinking));
        progressDialog.setCanceledOnTouchOutside(false);
        progressDialog.show();

        Utilities.globalQueue.postRunnable(() -> {
            LlmResponse<String> res = OpenAICompatClient.testChatCompletions(baseUrl, apiKey, model);
            AndroidUtilities.runOnUIThread(() -> {
                progressDialog.dismiss();
                if (res.isSuccess()) {
                    String preview = res.data();
                    if (preview != null && preview.length() > 60) {
                        preview = preview.substring(0, 60) + "…";
                    }
                    BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_bot,
                            getString(R.string.NothingAiTestSuccess) + (preview != null ? ": " + preview : "")).show();
                } else {
                    String err = res.error() != null ? res.error() : getString(R.string.OEAiFailed);
                    AlertDialog.Builder errBuilder = new AlertDialog.Builder(getParentActivity());
                    errBuilder.setTitle(getString(R.string.OEAiFailed));
                    errBuilder.setMessage(String.format(getString(R.string.NothingAiTestFailed), err));
                    errBuilder.setPositiveButton(getString(R.string.OK), null);
                    showDialog(errBuilder.create());
                }
            });
        });
    }

    private void showTargetLanguageDialog() {
        if (getParentActivity() == null) return;
        String[] langs = new String[]{"Русский (ru)", "English (en)", "Deutsch (de)", "Español (es)", "Français (fr)", "中文 (zh)"};
        String[] codes = new String[]{"ru", "en", "de", "es", "fr", "zh"};

        String current = NekoConfig.translateToLang.String();
        int selected = 0;
        for (int i = 0; i < codes.length; i++) {
            if (codes[i].equalsIgnoreCase(current)) {
                selected = i;
                break;
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.NothingAiTranslateTarget));
        builder.setItems(langs, (d, which) -> {
            d.dismiss();
            NekoConfig.translateToLang.setConfigString(codes[which]);
            if (listAdapter != null) listAdapter.notifyDataSetChanged();
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        public ListAdapter(Context context) {
            mContext = context;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int pos = holder.getAdapterPosition();
            return pos != providerHeaderRow && pos != translateHeaderRow &&
                    pos != providerDividerRow && pos != translateDividerRow && pos != infoPrivacyRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == providerHeaderRow || position == translateHeaderRow) {
                return 0; // Header
            } else if (position == enableAiTranslateRow || position == translateInPlaceRow) {
                return 1; // Check
            } else if (position == providerDividerRow || position == translateDividerRow) {
                return 2; // Divider
            } else if (position == infoPrivacyRow) {
                return 3; // Info
            }
            return 4; // TextSettingsCell
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case 0:
                    view = new HeaderCell(mContext);
                    view.setBackgroundColor(NothingTheme.bg());
                    break;
                case 1:
                    view = new TextCheckCell(mContext);
                    view.setBackgroundColor(NothingTheme.bg());
                    break;
                case 2:
                    view = new ShadowSectionCell(mContext);
                    break;
                case 3:
                    view = new TextInfoPrivacyCell(mContext);
                    view.setBackgroundColor(NothingTheme.bg());
                    break;
                default:
                    view = new TextSettingsCell(mContext);
                    view.setBackgroundColor(NothingTheme.bg());
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
            switch (holder.getItemViewType()) {
                case 0: {
                    HeaderCell header = (HeaderCell) holder.itemView;
                    header.setTextColor(NothingTheme.textPrimary());
                    header.getTextView().setTypeface(NothingTheme.getNdotFont());
                    if (position == providerHeaderRow) {
                        header.setText(org.telegram.nothing.NothingLocale.tr("LLM & API PROVIDER", "НЕЙРОСЕТЬ & API"));
                    } else if (position == translateHeaderRow) {
                        header.setText(org.telegram.nothing.NothingLocale.tr("AI MESSAGE TRANSLATION", "ИИ ПЕРЕВОД СООБЩЕНИЙ"));
                    }
                    break;
                }
                case 1: {
                    TextCheckCell check = (TextCheckCell) holder.itemView;
                    if (position == enableAiTranslateRow) {
                        check.setTextAndCheck(getString(R.string.NothingAiTranslateEnable), isAiTranslateEnabled(), true);
                    } else if (position == translateInPlaceRow) {
                        boolean inPlace = NaConfig.INSTANCE.getTranslatorMode().Int() == 0;
                        check.setTextAndCheck(getString(R.string.NothingAiTranslateModeDesc), inPlace, true);
                    }
                    break;
                }
                case 3: {
                    TextInfoPrivacyCell info = (TextInfoPrivacyCell) holder.itemView;
                    info.setText(getString(R.string.NothingAiApiKeyNotice));
                    break;
                }
                case 4: {
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    if (position == apiKeyRow) {
                        String key = LlmConfig.getFirstApiKey(preset);
                        String displayKey;
                        if (TextUtils.isEmpty(key)) {
                            displayKey = getString(R.string.OEAiKeyNotSet);
                        } else if (key.length() > 8) {
                            displayKey = key.substring(0, 4) + "••••••••" + key.substring(key.length() - 3);
                        } else {
                            displayKey = "••••••••";
                        }
                        cell.setTextAndValue(getString(R.string.NothingAiApiKey), displayKey, true);
                    } else if (position == providerRow) {
                        String provName = "OpenRouter";
                        for (int i = 0; i < PROVIDER_PRESETS.length; i++) {
                            if (PROVIDER_PRESETS[i] == preset) {
                                provName = PROVIDER_NAMES[i];
                                break;
                            }
                        }
                        cell.setTextAndValue(getString(R.string.NothingAiProvider), provName, true);
                    } else if (position == customUrlRow) {
                        cell.setTextAndValue(getString(R.string.NothingAiCustomUrl), LlmConfig.getEffectiveBaseUrl(preset), true);
                    } else if (position == modelRow) {
                        cell.setTextAndValue(getString(R.string.NothingAiModel), LlmConfig.getEffectiveModelName(preset), true);
                    } else if (position == testConnectionRow) {
                        cell.setTextAndValue(getString(R.string.NothingAiTestConnection), "Ping", false);
                    } else if (position == targetLangRow) {
                        cell.setTextAndValue(getString(R.string.NothingAiTranslateTarget), NekoConfig.translateToLang.String().toUpperCase(Locale.ROOT), false);
                    }
                    break;
                }
            }
        }
    }
}
