package org.telegram.nothing.plugins.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.nothing.plugins.NothingPluginManager;
import org.telegram.nothing.plugins.NothingPluginRecord;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.nothing.visuals.NothingVisualsConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;
import tw.nekomimi.nekogram.helpers.AppRestartHelper;
import android.content.Intent;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import tw.nekomimi.nekogram.llm.LlmConfig;
import tw.nekomimi.nekogram.llm.net.LlmResponse;
import tw.nekomimi.nekogram.llm.net.OpenAICompatClient;
import tw.nekomimi.nekogram.llm.preset.PresetRegistry;
import xyz.nextalone.nagram.NaConfig;

/**
 * Beautiful Nothing OS AMOLED BottomSheet for inspecting and installing .nplug packages.
 * Includes archive file inspection, AI code security audit, and one-tap installation.
 */
public class NothingPluginInstallBottomSheet {

    public static class FileItem {
        public String name;
        public long size;

        public FileItem(String name, long size) {
            this.name = name;
            this.size = size;
        }
    }

    public static void show(Context context, File nplugFile, Runnable onInstalled) {
        if (context == null || nplugFile == null || !nplugFile.exists()) return;
        try {
            showInternal(context, new FileInputStream(nplugFile), nplugFile.getName(), nplugFile, onInstalled);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(context, "Ошибка чтения архива: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void show(Context context, Uri uri, String displayName, Runnable onInstalled) {
        if (context == null || uri == null) return;
        try {
            InputStream is = context.getContentResolver().openInputStream(uri);
            if (is == null) return;
            String name = !TextUtils.isEmpty(displayName) ? displayName : "plugin.nplug";
            showInternal(context, is, name, null, onInstalled);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(context, "Ошибка чтения файла: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private static void showInternal(Context context, InputStream archiveStream, String fileName, File sourceFile, Runnable onInstalled) {
        // Read archive into memory to parse metadata, icon, file list and python code
        final List<FileItem> fileList = new ArrayList<>();
        final byte[][] archiveBytesHolder = new byte[1][];
        final String[] metaJsonHolder = new String[]{null};
        final Bitmap[] iconBitmapHolder = new Bitmap[]{null};
        final String[] pythonCodeHolder = new String[]{null};

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int read;
            while ((read = archiveStream.read(buf)) != -1) {
                baos.write(buf, 0, read);
            }
            archiveStream.close();
            archiveBytesHolder[0] = baos.toByteArray();

            // Parse ZIP
            ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new java.io.ByteArrayInputStream(archiveBytesHolder[0])));
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                long size = entry.getSize();
                if (size <= 0) size = 0;

                ByteArrayOutputStream entryBaos = new ByteArrayOutputStream();
                while ((read = zis.read(buf)) != -1) {
                    entryBaos.write(buf, 0, read);
                }
                byte[] entryBytes = entryBaos.toByteArray();
                fileList.add(new FileItem(name, entryBytes.length > 0 ? entryBytes.length : size));

                if (name.equalsIgnoreCase("metadata.json")) {
                    metaJsonHolder[0] = new String(entryBytes, StandardCharsets.UTF_8);
                } else if (name.equalsIgnoreCase("plugin.py")) {
                    pythonCodeHolder[0] = new String(entryBytes, StandardCharsets.UTF_8);
                } else if (name.startsWith("icon.") || name.contains("/icon.")) {
                    try {
                        iconBitmapHolder[0] = BitmapFactory.decodeByteArray(entryBytes, 0, entryBytes.length);
                    } catch (Exception ignore) {}
                }
                zis.closeEntry();
            }
            zis.close();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(context, "Неверный формат архива .nplug", Toast.LENGTH_SHORT).show();
            return;
        }

        if (metaJsonHolder[0] == null) {
            Toast.makeText(context, "Архив не содержит metadata.json", Toast.LENGTH_SHORT).show();
            return;
        }

        final NothingPluginRecord record = NothingPluginRecord.fromJson(metaJsonHolder[0], new File(context.getFilesDir(), "plugins_tmp"));
        if (record == null) {
            Toast.makeText(context, "Ошибка разбора metadata.json", Toast.LENGTH_SHORT).show();
            return;
        }

        BottomSheet.Builder builder = new BottomSheet.Builder(context, false);
        builder.setApplyTopPadding(false);
        builder.setApplyBottomPadding(false);
        final BottomSheet[] sheetHolder = new BottomSheet[1];

        ScrollView scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setBackgroundColor(NothingTheme.bg());

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(16), AndroidUtilities.dp(20), AndroidUtilities.dp(24));
        scrollView.addView(container);

        // 1. Drag handle
        View handle = new View(context);
        handle.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(2), 0xFF333333));
        container.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        // 2. Title
        TextView headerTitle = new TextView(context);
        headerTitle.setText("( NOTHING ) INSTALL PLUGIN");
        headerTitle.setTextColor(NothingTheme.textPrimary());
        headerTitle.setTypeface(NothingTheme.getNdotFont());
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        headerTitle.setGravity(Gravity.CENTER);
        container.addView(headerTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

        // 3. Card Preview
        int r = AndroidUtilities.dp(NothingVisualsConfig.getCornerRadius());
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));

        // Squircle Icon
        SquirclePreviewView iconView = new SquirclePreviewView(context, iconBitmapHolder[0], record.name);
        card.addView(iconView, LayoutHelper.createLinear(56, 56, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        // Info column
        LinearLayout infoCol = new LinearLayout(context);
        infoCol.setOrientation(LinearLayout.VERTICAL);

        LinearLayout nameRow = new LinearLayout(context);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView nameText = new TextView(context);
        nameText.setText(record.name);
        nameText.setTextColor(NothingTheme.textPrimary());
        nameText.setTypeface(NothingTheme.getNdotFont());
        nameText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        nameRow.addView(nameText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));

        TextView versionBadge = new TextView(context);
        versionBadge.setText("v" + record.version);
        versionBadge.setTextColor(NothingTheme.textMuted());
        versionBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        versionBadge.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(4), NothingTheme.pillBg()));
        versionBadge.setPadding(AndroidUtilities.dp(5), AndroidUtilities.dp(2), AndroidUtilities.dp(5), AndroidUtilities.dp(2));
        nameRow.addView(versionBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        infoCol.addView(nameRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        TextView descText = new TextView(context);
        descText.setText(record.description);
        descText.setTextColor(NothingTheme.textMuted());
        descText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        infoCol.addView(descText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        TextView authorText = new TextView(context);
        authorText.setText("Автор: " + record.author);
        authorText.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        authorText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        if (!TextUtils.isEmpty(record.authorUrl)) {
            authorText.setOnClickListener(v -> Browser.openUrl(context, record.authorUrl));
        }
        infoCol.addView(authorText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        card.addView(infoCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL));
        container.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 3.5. Sentinel Security Permissions Section
        LinearLayout permsBox = new LinearLayout(context);
        permsBox.setOrientation(LinearLayout.VERTICAL);
        permsBox.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        permsBox.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        TextView permsTitle = new TextView(context);
        permsTitle.setText("ПРАВА ДОСТУПА (SENTINEL)");
        permsTitle.setTextColor(NothingTheme.textMuted());
        permsTitle.setTypeface(NothingTheme.getNdotFont());
        permsTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        permsBox.addView(permsTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        if (record.permissions == null || record.permissions.isEmpty()) {
            TextView safeBadge = new TextView(context);
            safeBadge.setText("🛡️ Минимальные права (безопасный плагин)");
            safeBadge.setTextColor(0xFF00FF88);
            safeBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            permsBox.addView(safeBadge);
        } else {
            for (String p : record.permissions) {
                LinearLayout pRow = new LinearLayout(context);
                pRow.setOrientation(LinearLayout.VERTICAL);
                pRow.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(6));

                TextView pBadge = new TextView(context);
                pBadge.setTypeface(NothingTheme.getNdotFont());
                pBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);

                TextView pDesc = new TextView(context);
                pDesc.setTextColor(NothingTheme.textMuted());
                pDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);

                if ("art_hooks".equalsIgnoreCase(p)) {
                    pBadge.setText("[ ⚡ ART МЕТОД-ХУКИ ]");
                    pBadge.setTextColor(NothingTheme.COLOR_NOTHING_RED);
                    pDesc.setText("Перехват внутренних вызовов и функций отрисовки (Pine ART)");
                } else if ("network".equalsIgnoreCase(p)) {
                    pBadge.setText("[ 🌐 ДОСТУП К СЕТИ ]");
                    pBadge.setTextColor(0xFFFFAA00);
                    pDesc.setText("Отправка и получение внешних сетевых HTTP-запросов");
                } else if ("storage".equalsIgnoreCase(p)) {
                    pBadge.setText("[ 💾 ФАЙЛОВОЕ ХРАНИЛИЩЕ ]");
                    pBadge.setTextColor(0xFF00BFFF);
                    pDesc.setText("Чтение и запись файлов на накопитель устройства");
                } else {
                    pBadge.setText("[ 🔑 " + p.toUpperCase() + " ]");
                    pBadge.setTextColor(NothingTheme.textPrimary());
                    pDesc.setText("Пользовательское разрешение системы");
                }

                pRow.addView(pBadge);
                pRow.addView(pDesc);
                permsBox.addView(pRow);
            }
        }
        container.addView(permsBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 4. Archive Files Toggle & Tree
        LinearLayout filesHeader = new LinearLayout(context);
        filesHeader.setOrientation(LinearLayout.HORIZONTAL);
        filesHeader.setGravity(Gravity.CENTER_VERTICAL);
        filesHeader.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.elevated()));
        filesHeader.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));

        ImageView folderIcon = new ImageView(context);
        folderIcon.setImageResource(R.drawable.msg_folders);
        folderIcon.setColorFilter(NothingTheme.COLOR_NOTHING_RED);
        filesHeader.addView(folderIcon, LayoutHelper.createLinear(20, 20, 0, 0, 10, 0));

        TextView filesTitle = new TextView(context);
        filesTitle.setText("Файлы в архиве (" + fileList.size() + ")");
        filesTitle.setTextColor(NothingTheme.textPrimary());
        filesTitle.setTypeface(NothingTheme.getNdotFont());
        filesTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        filesHeader.addView(filesTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

        TextView toggleArrow = new TextView(context);
        toggleArrow.setText("▼");
        toggleArrow.setTextColor(NothingTheme.textMuted());
        toggleArrow.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        filesHeader.addView(toggleArrow, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        container.addView(filesHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        // Files List Container (collapsible)
        LinearLayout filesListContainer = new LinearLayout(context);
        filesListContainer.setOrientation(LinearLayout.VERTICAL);
        filesListContainer.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.card()));
        filesListContainer.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(8));
        filesListContainer.setVisibility(View.GONE);

        for (FileItem item : fileList) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6));

            TextView itemName = new TextView(context);
            itemName.setText("• " + item.name);
            itemName.setTextColor(NothingTheme.textPrimary());
            itemName.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            row.addView(itemName, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));

            TextView itemSize = new TextView(context);
            itemSize.setText(AndroidUtilities.formatFileSize(item.size));
            itemSize.setTextColor(NothingTheme.textMuted());
            itemSize.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            row.addView(itemSize, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            filesListContainer.addView(row);
        }
        container.addView(filesListContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        filesHeader.setOnClickListener(v -> {
            boolean isVisible = filesListContainer.getVisibility() == View.VISIBLE;
            filesListContainer.setVisibility(isVisible ? View.GONE : View.VISIBLE);
            toggleArrow.setText(isVisible ? "▼" : "▲");
        });

        // 5. AI Code Audit Button & Box
        TextView aiAuditBtn = new TextView(context);
        aiAuditBtn.setText("[ ✦ ИИ ПРОВЕРКА КОДА (AI AUDIT) ]");
        aiAuditBtn.setTextColor(NothingTheme.isDarkMode() ? 0xFF00FF88 : 0xFF008A48);
        aiAuditBtn.setTypeface(NothingTheme.getNdotFont());
        aiAuditBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        aiAuditBtn.setGravity(Gravity.CENTER);
        aiAuditBtn.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.isDarkMode() ? 0xFF182218 : 0xFFE3F7EC));
        aiAuditBtn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));

        TextView aiResultText = new TextView(context);
        aiResultText.setTextColor(NothingTheme.textPrimary());
        aiResultText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        aiResultText.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.elevated()));
        aiResultText.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        aiResultText.setVisibility(View.GONE);

        aiAuditBtn.setOnClickListener(v -> {
            runAiCodeAudit(context, pythonCodeHolder[0], aiAuditBtn, aiResultText);
        });

        container.addView(aiAuditBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        container.addView(aiResultText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        // 6. Action Button: Install
        TextView installBtn = new TextView(context);
        installBtn.setText("[ УСТАНОВИТЬ ПЛАГИН ]");
        installBtn.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        installBtn.setTypeface(NothingTheme.getNdotFont());
        installBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        installBtn.setGravity(Gravity.CENTER);
        installBtn.setBackground(Theme.createRoundRectDrawable(r, NothingTheme.COLOR_NOTHING_RED));
        installBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

        installBtn.setOnClickListener(v -> {
            try {
                InputStream is = new java.io.ByteArrayInputStream(archiveBytesHolder[0]);
                NothingPluginManager.getInstance().installNplugFromStream(context, is, fileName);
                Toast.makeText(context, "Плагин «" + record.name + "» установлен!", Toast.LENGTH_SHORT).show();
                if (onInstalled != null) {
                    onInstalled.run();
                }
                if (sheetHolder[0] != null) {
                    sheetHolder[0].dismiss();
                }

                // Prompt user to restart NothingGram so ART hooks and new classes cleanly apply
                showRestartPrompt(context, record.name);
            } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(context, "Ошибка установки: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        container.addView(installBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        // 7. Cancel button
        TextView cancelBtn = new TextView(context);
        cancelBtn.setText(getString(R.string.Cancel));
        cancelBtn.setTextColor(NothingTheme.textMuted());
        cancelBtn.setTypeface(NothingTheme.getNdotFont());
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        cancelBtn.setOnClickListener(v -> {
            if (sheetHolder[0] != null) sheetHolder[0].dismiss();
        });
        container.addView(cancelBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        builder.setCustomView(scrollView);
        BottomSheet sheet = builder.create();
        sheet.setBackgroundColor(NothingTheme.bg());
        sheetHolder[0] = sheet;
        sheet.show();
    }

    private static void showRestartPrompt(Context context, String pluginName) {
        if (context == null) return;
        AlertDialog.Builder restartDialog = new AlertDialog.Builder(context);
        restartDialog.setTitle("Перезапуск NothingGram");
        restartDialog.setMessage("Плагин «" + (pluginName != null ? pluginName : "Новый плагин") + "» успешно установлен!\nРекомендуется перезапустить NothingGram для полного применения изменений.");
        restartDialog.setPositiveButton("Перезапустить сейчас", (dialog, which) -> {
            AppRestartHelper.triggerRebirth(context, new Intent(context, LaunchActivity.class));
        });
        restartDialog.setNegativeButton("Позже", null);
        restartDialog.show();
    }

    private static void runAiCodeAudit(Context context, String code, TextView triggerBtn, TextView resultText) {
        if (TextUtils.isEmpty(code)) {
            Toast.makeText(context, "В плагине не найден исполняемый код (plugin.py)", Toast.LENGTH_SHORT).show();
            return;
        }

        int preset = NaConfig.INSTANCE.getLlmProviderPreset().Int();
        String apiKey = LlmConfig.getFirstApiKey(preset);
        String baseUrl = LlmConfig.getEffectiveBaseUrl(preset);
        String model = LlmConfig.getEffectiveModelName(preset);

        if (TextUtils.isEmpty(apiKey) && preset != PresetRegistry.GOOGLE_AGENT_PLATFORM) {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle("ИИ Аудитор");
            builder.setMessage("Для проверки кода плагина укажите API ключ в Настройки -> AI функции.");
            builder.setPositiveButton(getString(R.string.OK), null);
            builder.show();
            return;
        }

        triggerBtn.setText("[ ⏳ АНАЛИЗИРУЕМ КОД... ]");
        triggerBtn.setEnabled(false);

        Utilities.globalQueue.postRunnable(() -> {
            try {
                String safeCode = code.length() > 20000 ? code.substring(0, 20000) + "\n...[truncated]" : code;
                org.json.JSONArray messages = new org.json.JSONArray();
                messages.put(new JSONObject()
                        .put("role", "system")
                        .put("content", "Ты встроенный аудитор безопасности NothingGram. Проанализируй Python-код плагина Telegram на вредоносность, фишинг, утечки токенов и скрытую отправку данных. Ответь кратко на русском: 1) Вердикт: БЕЗОПАСНО / ВНИМАНИЕ / ОПАСНО; 2) Что делает плагин; 3) Риски (если есть)."));
                messages.put(new JSONObject()
                        .put("role", "user")
                        .put("content", "Код плагина:\n```python\n" + safeCode + "\n```"));

                LlmResponse<String> res = OpenAICompatClient.chatCompletions(baseUrl, apiKey, model, messages);
                AndroidUtilities.runOnUIThread(() -> {
                    triggerBtn.setText("[ ✦ ПРОВЕРКА ЗАВЕРШЕНА ]");
                    triggerBtn.setEnabled(true);
                    resultText.setVisibility(View.VISIBLE);
                    if (res.isSuccess() && res.data() != null) {
                        resultText.setText("🛡️ Отчёт аудита безопасности:\n\n" + res.data().trim());
                    } else {
                        resultText.setText("⚠️ Не удалось получить ответ ИИ: " + (res.error() != null ? res.error() : "Ошибка сети"));
                    }
                });
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(() -> {
                    triggerBtn.setText("[ ✦ ИИ ПРОВЕРКА КОДА ]");
                    triggerBtn.setEnabled(true);
                    Toast.makeText(context, "Ошибка аудита: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private static class SquirclePreviewView extends View {
        private final Path clipPath = new Path();
        private final RectF rect = new RectF();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Bitmap iconBitmap;
        private final String initials;

        public SquirclePreviewView(Context context, Bitmap bitmap, String name) {
            super(context);
            this.iconBitmap = bitmap;
            this.initials = !TextUtils.isEmpty(name) ? name.substring(0, Math.min(name.length(), 2)).toUpperCase() : "N";
            textPaint.setColor(NothingTheme.textPrimary());
            textPaint.setTypeface(NothingTheme.getNdotFont());
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            clipPath.reset();
            rect.set(0, 0, w, h);
            float radius = AndroidUtilities.dp(14);
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            textPaint.setTextSize(h * 0.42f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.clipPath(clipPath);
            if (iconBitmap != null) {
                canvas.drawBitmap(iconBitmap, null, rect, paint);
            } else {
                paint.setColor(0xFF222222);
                canvas.drawRect(rect, paint);
                float y = (getHeight() / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f);
                canvas.drawText(initials, getWidth() / 2f, y, textPaint);
                paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                canvas.drawCircle(getWidth() - AndroidUtilities.dp(7), AndroidUtilities.dp(7), AndroidUtilities.dp(3), paint);
            }
            canvas.restore();
        }
    }
}
