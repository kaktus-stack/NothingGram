package org.telegram.nothing.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import tw.nekomimi.nekogram.llm.LlmConfig;
import xyz.nextalone.nagram.NaConfig;

/**
 * Unified Native AI Client for NothingGram Mascot Assistant and AI Plugin Builder.
 * Supports Gemini, Anthropic Claude, OpenRouter, Groq, OpenAI, and custom OpenAI-compatible endpoints
 * with automatic lightweight/free model discovery from provider /models endpoints.
 */
public final class NothingAiClient {

    public static final int PROVIDER_AUTO = 0;
    public static final int PROVIDER_GEMINI = 1;
    public static final int PROVIDER_CLAUDE = 2;
    public static final int PROVIDER_OPENROUTER = 3;
    public static final int PROVIDER_GROQ = 4;
    public static final int PROVIDER_OPENAI = 5;
    public static final int PROVIDER_CUSTOM = 6;

    private static final String PREFS_NAME = "nothing_native_ai_prefs";
    private static final String KEY_PROVIDER = "provider_mode";
    private static final String KEY_API_KEY = "api_key";
    private static final String KEY_BASE_URL = "custom_base_url";
    private static final String KEY_MODEL = "selected_model";
    private static final String KEY_AUTO_MODEL = "auto_pick_model";

    public static final class ChatMessage {
        public final String role; // "user" | "assistant"
        public final String content;

        public ChatMessage(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }

    public static final class ModelDiscoveryResult {
        public final int effectiveProvider;
        public final String recommendedModel; // null if nothing fast/free matched -> trigger manual chooser
        public final List<String> allModels;

        public ModelDiscoveryResult(int effectiveProvider, String recommendedModel, List<String> allModels) {
            this.effectiveProvider = effectiveProvider;
            this.recommendedModel = recommendedModel;
            this.allModels = allModels;
        }
    }

    private NothingAiClient() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getProviderMode() {
        return prefs().getInt(KEY_PROVIDER, PROVIDER_AUTO);
    }

    public static void setProviderMode(int mode) {
        prefs().edit().putInt(KEY_PROVIDER, Math.max(0, Math.min(6, mode))).apply();
    }

    public static String getApiKey() {
        String own = prefs().getString(KEY_API_KEY, "").trim();
        if (!own.isEmpty()) {
            return own;
        }
        // Fallback: reuse key configured in NothingGram AI Settings if available
        try {
            int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
            String presetKey = LlmConfig.getFirstApiKey(preset);
            if (!TextUtils.isEmpty(presetKey)) {
                return presetKey.trim();
            }
            String fallbackKey = NaConfig.INSTANCE.getLlmApiKey().String();
            if (!TextUtils.isEmpty(fallbackKey)) {
                return fallbackKey.trim();
            }
        } catch (Throwable ignored) {}
        return "";
    }

    public static void setApiKey(String key) {
        prefs().edit().putString(KEY_API_KEY, key != null ? key.trim() : "").apply();
    }

    public static String getCustomBaseUrl() {
        return prefs().getString(KEY_BASE_URL, "https://openrouter.ai/api/v1").trim();
    }

    public static void setCustomBaseUrl(String baseUrl) {
        prefs().edit().putString(KEY_BASE_URL, baseUrl != null ? baseUrl.trim().replaceAll("/+$", "") : "").apply();
    }

    public static String getSelectedModel() {
        return prefs().getString(KEY_MODEL, "").trim();
    }

    public static void setSelectedModel(String model) {
        prefs().edit().putString(KEY_MODEL, model != null ? model.trim() : "").apply();
    }

    public static boolean isAutoPickModel() {
        return prefs().getBoolean(KEY_AUTO_MODEL, true);
    }

    public static void setAutoPickModel(boolean auto) {
        prefs().edit().putBoolean(KEY_AUTO_MODEL, auto).apply();
    }

    public static int resolveEffectiveProvider() {
        int mode = getProviderMode();
        if (mode != PROVIDER_AUTO) {
            return mode;
        }
        String key = getApiKey();
        if (key.startsWith("AIza")) return PROVIDER_GEMINI;
        if (key.startsWith("sk-ant-")) return PROVIDER_CLAUDE;
        if (key.startsWith("sk-or-")) return PROVIDER_OPENROUTER;
        if (key.startsWith("gsk_")) return PROVIDER_GROQ;
        if (key.startsWith("sk-")) return PROVIDER_OPENAI;

        // If inherited from NothingGram LLM settings when key prefix wasn't explicit
        try {
            String own = prefs().getString(KEY_API_KEY, "").trim();
            if (own.isEmpty()) {
                int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
                // LlmConfig preset 5 = Gemini in OpenExtera/Nagram
                if (preset == 5) return PROVIDER_GEMINI;
                if (preset == 1) return PROVIDER_OPENROUTER;
                if (preset == 4) return PROVIDER_GROQ;
            }
        } catch (Throwable ignored) {}

        String custom = getCustomBaseUrl().toLowerCase(Locale.ROOT);
        if (custom.contains("openrouter")) return PROVIDER_OPENROUTER;
        if (custom.contains("groq")) return PROVIDER_GROQ;
        if (custom.contains("anthropic")) return PROVIDER_CLAUDE;
        if (!TextUtils.isEmpty(custom) && !custom.equals("https://api.openai.com/v1")) return PROVIDER_CUSTOM;
        return PROVIDER_OPENAI;
    }

    public static String getProviderDisplayName(int provider) {
        switch (provider) {
            case PROVIDER_GEMINI: return "Google Gemini";
            case PROVIDER_CLAUDE: return "Anthropic Claude";
            case PROVIDER_OPENROUTER: return "OpenRouter";
            case PROVIDER_GROQ: return "Groq";
            case PROVIDER_OPENAI: return "OpenAI";
            case PROVIDER_CUSTOM: return "Custom OpenAI API";
            default: return "Auto";
        }
    }

    public static String[] getProviderModeTitles() {
        return new String[]{
                "Авто (по ключу)",
                "Google Gemini",
                "Anthropic Claude",
                "OpenRouter",
                "Groq",
                "OpenAI",
                "Custom URL (OpenAI)"
        };
    }

    /**
     * Queries the provider's real /models endpoint and automatically picks the fastest lightweight/free model.
     * Returns recommendedModel == null when no suitable lightweight/free model could be selected automatically,
     * so callers can immediately open a manual model picker dialog.
     */
    public static ModelDiscoveryResult fetchModelsAndAutoPick() throws Exception {
        String apiKey = getApiKey();
        if (TextUtils.isEmpty(apiKey)) {
            throw new IllegalStateException("API ключ не задан");
        }
        int provider = resolveEffectiveProvider();
        List<String> models = new ArrayList<>();

        if (provider == PROVIDER_GEMINI) {
            String url = "https://generativelanguage.googleapis.com/v1beta/models?key=" + apiKey + "&pageSize=150";
            JSONObject json = httpJson(url, "GET", null, null, 25000);
            JSONArray arr = json.optJSONArray("models");
            Set<String> set = new LinkedHashSet<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) continue;
                    JSONArray methods = item.optJSONArray("supportedGenerationMethods");
                    boolean supportsChat = false;
                    if (methods != null) {
                        for (int j = 0; j < methods.length(); j++) {
                            if ("generateContent".equals(methods.optString(j))) {
                                supportsChat = true;
                                break;
                            }
                        }
                    }
                    if (!supportsChat) continue;
                    String name = item.optString("name", "");
                    if (name.startsWith("models/")) {
                        name = name.substring("models/".length());
                    }
                    if (!TextUtils.isEmpty(name)) {
                        set.add(name);
                    }
                }
            }
            models.addAll(set);
            Collections.sort(models);
            String best = pickBestGeminiModel(models);
            return new ModelDiscoveryResult(provider, best, models);
        }

        if (provider == PROVIDER_CLAUDE) {
            String url = "https://api.anthropic.com/v1/models?limit=100";
            JSONObject json = httpJson(url, "GET", buildClaudeHeaders(apiKey), null, 25000);
            JSONArray arr = json.optJSONArray("data");
            Set<String> set = new LinkedHashSet<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) continue;
                    String id = item.optString("id", "").trim();
                    if (!TextUtils.isEmpty(id)) {
                        set.add(id);
                    }
                }
            }
            models.addAll(set);
            Collections.sort(models);
            String best = pickBestClaudeModel(models);
            return new ModelDiscoveryResult(provider, best, models);
        }

        // OpenRouter / Groq / OpenAI / Custom OpenAI-compatible
        String baseUrl = resolveOpenAiBaseUrl(provider);
        String url = baseUrl + "/models";
        JSONObject headers = new JSONObject();
        headers.put("Authorization", "Bearer " + apiKey);
        if (provider == PROVIDER_OPENROUTER) {
            headers.put("HTTP-Referer", "https://github.com/kaktus-stack/NothingGram");
            headers.put("X-Title", "NothingGram");
        }
        JSONObject json = httpJson(url, "GET", headers, null, 25000);
        JSONArray arr = json.optJSONArray("data");
        Set<String> set = new LinkedHashSet<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "").trim();
                if (!TextUtils.isEmpty(id)) {
                    set.add(id);
                }
            }
        }
        models.addAll(set);
        Collections.sort(models);

        String best;
        if (provider == PROVIDER_OPENROUTER) {
            best = pickBestOpenRouterFreeModel(models);
        } else if (provider == PROVIDER_GROQ) {
            best = pickBestGroqModel(models);
        } else {
            best = pickBestOpenAiModel(models);
        }
        return new ModelDiscoveryResult(provider, best, models);
    }

    /**
     * Ensures we have a working model (auto-picking if needed), returning the chosen model ID or null
     * if manual model selection must be presented to the user.
     */
    public static String resolveOrAutoPickModel(List<String> outAvailableModels) throws Exception {
        String current = getSelectedModel();
        if (!TextUtils.isEmpty(current) && !isAutoPickModel()) {
            return current;
        }
        if (!TextUtils.isEmpty(current) && isAutoPickModel()) {
            return current;
        }
        ModelDiscoveryResult res = fetchModelsAndAutoPick();
        if (outAvailableModels != null) {
            outAvailableModels.clear();
            outAvailableModels.addAll(res.allModels);
        }
        if (!TextUtils.isEmpty(res.recommendedModel)) {
            setSelectedModel(res.recommendedModel);
            return res.recommendedModel;
        }
        return null;
    }

    public static String generateReply(String systemPrompt, List<ChatMessage> history, float temperature) throws Exception {
        String apiKey = getApiKey();
        if (TextUtils.isEmpty(apiKey)) {
            throw new IllegalStateException("API ключ не задан");
        }
        int provider = resolveEffectiveProvider();
        String model = getSelectedModel();
        if (TextUtils.isEmpty(model)) {
            ModelDiscoveryResult res = fetchModelsAndAutoPick();
            model = res.recommendedModel;
            if (TextUtils.isEmpty(model)) {
                throw new ModelSelectionRequiredException(res.allModels);
            }
            setSelectedModel(model);
        }

        if (provider == PROVIDER_GEMINI) {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;
            JSONObject body = new JSONObject();
            if (!TextUtils.isEmpty(systemPrompt)) {
                JSONObject sys = new JSONObject();
                JSONArray sysParts = new JSONArray();
                sysParts.put(new JSONObject().put("text", systemPrompt));
                sys.put("parts", sysParts);
                body.put("systemInstruction", sys);
            }
            JSONArray contents = new JSONArray();
            for (ChatMessage msg : history) {
                String role = "assistant".equals(msg.role) ? "model" : "user";
                JSONObject item = new JSONObject();
                item.put("role", role);
                item.put("parts", new JSONArray().put(new JSONObject().put("text", msg.content)));
                contents.put(item);
            }
            body.put("contents", contents);
            body.put("generationConfig", new JSONObject().put("temperature", temperature));

            JSONObject resp = httpJson(url, "POST", null, body.toString(), 90000);
            JSONArray cands = resp.optJSONArray("candidates");
            if (cands == null || cands.length() == 0) {
                throw new IllegalStateException("Пустой ответ Gemini: " + resp);
            }
            JSONObject content = cands.getJSONObject(0).optJSONObject("content");
            JSONArray parts = content != null ? content.optJSONArray("parts") : null;
            StringBuilder sb = new StringBuilder();
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject p = parts.optJSONObject(i);
                    if (p != null && p.has("text")) {
                        sb.append(p.optString("text", ""));
                    }
                }
            }
            return sb.toString();
        }

        if (provider == PROVIDER_CLAUDE) {
            String url = "https://api.anthropic.com/v1/messages";
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("max_tokens", 4096);
            body.put("temperature", temperature);
            if (!TextUtils.isEmpty(systemPrompt)) {
                body.put("system", systemPrompt);
            }
            JSONArray messages = new JSONArray();
            for (ChatMessage msg : history) {
                messages.put(new JSONObject()
                        .put("role", "assistant".equals(msg.role) ? "assistant" : "user")
                        .put("content", msg.content));
            }
            body.put("messages", messages);

            JSONObject resp = httpJson(url, "POST", buildClaudeHeaders(apiKey), body.toString(), 90000);
            JSONArray content = resp.optJSONArray("content");
            StringBuilder sb = new StringBuilder();
            if (content != null) {
                for (int i = 0; i < content.length(); i++) {
                    JSONObject block = content.optJSONObject(i);
                    if (block != null && "text".equals(block.optString("type"))) {
                        sb.append(block.optString("text", ""));
                    }
                }
            }
            if (sb.length() == 0) {
                throw new IllegalStateException("Пустой ответ Claude: " + resp);
            }
            return sb.toString();
        }

        // OpenRouter / Groq / OpenAI / Custom
        String baseUrl = resolveOpenAiBaseUrl(provider);
        String url = baseUrl + "/chat/completions";
        JSONObject headers = new JSONObject();
        headers.put("Authorization", "Bearer " + apiKey);
        if (provider == PROVIDER_OPENROUTER) {
            headers.put("HTTP-Referer", "https://github.com/kaktus-stack/NothingGram");
            headers.put("X-Title", "NothingGram");
        }

        JSONArray messages = new JSONArray();
        if (!TextUtils.isEmpty(systemPrompt)) {
            messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        }
        for (ChatMessage msg : history) {
            messages.put(new JSONObject()
                    .put("role", "assistant".equals(msg.role) ? "assistant" : "user")
                    .put("content", msg.content));
        }

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", temperature);

        JSONObject resp = httpJson(url, "POST", headers, body.toString(), 90000);
        JSONArray choices = resp.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new IllegalStateException("Пустой ответ API: " + resp);
        }
        JSONObject messageObj = choices.getJSONObject(0).optJSONObject("message");
        if (messageObj == null) {
            return "";
        }
        Object contentVal = messageObj.opt("content");
        if (contentVal instanceof String) {
            return (String) contentVal;
        }
        if (contentVal instanceof JSONArray) {
            JSONArray arr = (JSONArray) contentVal;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item != null) {
                    sb.append(item.optString("text", ""));
                }
            }
            return sb.toString();
        }
        return "";
    }

    private static String pickBestGeminiModel(List<String> models) {
        String[] preferred = {
                "gemini-3.5-flash-lite",
                "gemini-3.1-flash-lite",
                "gemini-2.5-flash-lite",
                "gemini-3.5-flash",
                "gemini-3.6-flash",
                "gemini-3.8-flash",
                "gemini-3-flash-preview",
                "gemini-2.0-flash-lite",
                "gemini-2.0-flash"
        };
        for (String p : preferred) {
            if (models.contains(p)) return p;
        }
        for (String m : models) {
            String l = m.toLowerCase(Locale.ROOT);
            if (isNonChatGemini(l)) continue;
            if (l.contains("flash-lite")) return m;
        }
        for (String m : models) {
            String l = m.toLowerCase(Locale.ROOT);
            if (isNonChatGemini(l)) continue;
            if (l.contains("flash")) return m;
        }
        return null;
    }

    private static boolean isNonChatGemini(String lowerId) {
        return lowerId.contains("tts")
                || lowerId.contains("image")
                || lowerId.contains("audio")
                || lowerId.contains("embedding")
                || lowerId.contains("veo")
                || lowerId.contains("imagen")
                || lowerId.contains("robotics")
                || lowerId.contains("aqa");
    }

    private static String pickBestClaudeModel(List<String> models) {
        String[] preferred = {
                "claude-haiku-5-5",
                "claude-haiku-4-5",
                "claude-haiku-4-5-20251001",
                "claude-3-5-haiku-latest",
                "claude-3-5-haiku-20241022",
                "claude-3-haiku-20240307"
        };
        for (String p : preferred) {
            if (models.contains(p)) return p;
        }
        // Pick latest Haiku lexicographically descending
        for (int i = models.size() - 1; i >= 0; i--) {
            String m = models.get(i);
            if (m.toLowerCase(Locale.ROOT).contains("haiku")) {
                return m;
            }
        }
        return null;
    }

    private static String pickBestOpenRouterFreeModel(List<String> models) {
        List<String> freeModels = new ArrayList<>();
        for (String m : models) {
            if (m.endsWith(":free") || m.contains(":free")) {
                freeModels.add(m);
            }
        }
        if (freeModels.isEmpty()) {
            return null; // Force manual model chooser if no free model is listed
        }
        String[] fastHints = {"flash-lite", "flash", "gemini", "llama-3.3", "llama-3.1-8b", "qwen", "deepseek", "gemma", "mistral"};
        for (String hint : fastHints) {
            for (String m : freeModels) {
                if (m.toLowerCase(Locale.ROOT).contains(hint)) {
                    return m;
                }
            }
        }
        return freeModels.get(0);
    }

    private static String pickBestGroqModel(List<String> models) {
        String[] preferred = {
                "llama-3.1-8b-instant",
                "llama-3.3-70b-versatile",
                "qwen/qwen3-32b",
                "gemma2-9b-it"
        };
        for (String p : preferred) {
            if (models.contains(p)) return p;
        }
        for (String m : models) {
            String l = m.toLowerCase(Locale.ROOT);
            if (!l.contains("whisper") && !l.contains("guard") && (l.contains("llama") || l.contains("qwen") || l.contains("gemma"))) {
                return m;
            }
        }
        return null;
    }

    private static String pickBestOpenAiModel(List<String> models) {
        String[] preferred = {
                "gpt-5-nano",
                "gpt-5-mini",
                "gpt-4.1-nano",
                "gpt-4.1-mini",
                "gpt-4o-mini"
        };
        for (String p : preferred) {
            if (models.contains(p)) return p;
        }
        return null;
    }

    private static String resolveOpenAiBaseUrl(int provider) {
        switch (provider) {
            case PROVIDER_OPENROUTER: return "https://openrouter.ai/api/v1";
            case PROVIDER_GROQ: return "https://api.groq.com/openai/v1";
            case PROVIDER_OPENAI: return "https://api.openai.com/v1";
            default: {
                String c = getCustomBaseUrl();
                return TextUtils.isEmpty(c) ? "https://api.openai.com/v1" : c;
            }
        }
    }

    private static JSONObject buildClaudeHeaders(String apiKey) throws Exception {
        JSONObject h = new JSONObject();
        h.put("x-api-key", apiKey);
        h.put("anthropic-version", "2023-06-01");
        return h;
    }

    private static JSONObject httpJson(String urlStr, String method, JSONObject extraHeaders, String jsonBody, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "NothingGram/0.1.6");
        if (extraHeaders != null) {
            JSONArray names = extraHeaders.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.getString(i);
                    conn.setRequestProperty(k, extraHeaders.getString(k));
                }
            }
        }
        if (jsonBody != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (stream != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
            }
        }
        conn.disconnect();
        String raw = sb.toString();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code + ": " + (raw.length() > 300 ? raw.substring(0, 300) : raw));
        }
        return new JSONObject(raw);
    }

    public static final class ModelSelectionRequiredException extends Exception {
        public final List<String> availableModels;

        public ModelSelectionRequiredException(List<String> availableModels) {
            super("Не удалось автоматически подобрать быструю/бесплатную модель");
            this.availableModels = availableModels != null ? availableModels : Collections.emptyList();
        }
    }
}
