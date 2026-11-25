package org.telegram.nothing.device;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.browser.Browser;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches and caches MargyGram community badges (https://margy.narez.xyz/api/gram/badges)
 * so MargyGram badges render alongside NothingGram badges across chats, headers, and profiles.
 */
public class MargyBadgeManager {

    private static final String BADGES_URL = "https://margy.narez.xyz/api/gram/badges";
    private static final String PREFS_NAME = "margy_badges_cache";
    private static final String KEY_JSON = "badges_json";
    private static final String KEY_FETCHED_AT = "badges_fetched_at";
    private static final long REFRESH_TTL_MS = 15 * 60 * 1000L;

    private static volatile MargyBadgeManager instance;

    public static final class MargyBadge {
        public final long peerId;
        public final String id;
        public final String title;
        public final String about;
        public final int color;
        public final String url;

        MargyBadge(long peerId, String id, String title, String about, int color, String url) {
            this.peerId = peerId;
            this.id = id;
            this.title = title;
            this.about = about;
            this.color = color;
            this.url = url;
        }
    }

    private final ConcurrentHashMap<Long, List<MargyBadge>> badgeMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Drawable> drawableCache = new ConcurrentHashMap<>();
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MargyBadgeNet");
        t.setDaemon(true);
        return t;
    });

    private volatile boolean initialized = false;
    private volatile boolean fetchInFlight = false;

    public static MargyBadgeManager getInstance() {
        if (instance == null) {
            synchronized (MargyBadgeManager.class) {
                if (instance == null) {
                    instance = new MargyBadgeManager();
                }
            }
        }
        return instance;
    }

    private MargyBadgeManager() {
        initIfNeeded();
    }

    private void initIfNeeded() {
        if (initialized) return;
        initialized = true;
        loadBuiltInFallback();
        loadFromPrefs();
        refreshIfStale();
    }

    private void loadBuiltInFallback() {
        putBadge(new MargyBadge(7826361017L, "creator", "Создатель Margy Gram", "Сделал этот форк.", 0xFF8DD1B0, "https://t.me/narezanyinf"));
        putBadge(new MargyBadge(8675724972L, "friend", "Лучший друг", "Лучший друг создателя форка.", 0xFFB7A8E0, "https://t.me/mizoginichka_y"));
        putBadge(new MargyBadge(-4426743212L, "channel", "Официальный канал Margy Gram", "Собственный канал форка.", 0xFF8DD1B0, "https://t.me/margygram"));
        putBadge(new MargyBadge(-3911744475L, "margyt", "Канал MargyT", "Официальный канал MargyT.", 0xFF8DD1B0, "https://t.me/margytiktok"));
        putBadge(new MargyBadge(-4436273526L, "forum", "Официальный форум Margy Gram", "Собственный чат форка.", 0xFF8DD1B0, "https://t.me/margeletforum"));
    }

    private void putBadge(MargyBadge b) {
        badgeMap.compute(b.peerId, (k, existing) -> {
            List<MargyBadge> list = existing != null ? new ArrayList<>(existing) : new ArrayList<>();
            list.add(b);
            return list;
        });
    }

    private void loadFromPrefs() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) return;
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String cached = prefs.getString(KEY_JSON, null);
            if (!TextUtils.isEmpty(cached)) {
                parseAndApplyJson(cached);
            }
        } catch (Throwable t) {
            FileLog.e("MargyBadgeManager: cache read failed", t);
        }
    }

    public void refreshIfStale() {
        if (fetchInFlight) return;
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) return;
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long last = prefs.getLong(KEY_FETCHED_AT, 0L);
        if (System.currentTimeMillis() - last < REFRESH_TTL_MS) {
            return;
        }
        fetchInFlight = true;
        networkExecutor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(BADGES_URL);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(3500);
                conn.setRequestProperty("User-Agent", "NothingGram/0.1.5");
                int code = conn.getResponseCode();
                if (code == 200) {
                    try (InputStream is = conn.getInputStream();
                         ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = is.read(buf)) > 0) {
                            baos.write(buf, 0, n);
                        }
                        String body = baos.toString(StandardCharsets.UTF_8.name());
                        if (parseAndApplyJson(body)) {
                            prefs.edit()
                                    .putString(KEY_JSON, body)
                                    .putLong(KEY_FETCHED_AT, System.currentTimeMillis())
                                    .apply();
                            AndroidUtilities.runOnUIThread(() -> {
                                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                                    if (UserConfig.getInstance(a).isClientActivated()) {
                                        NotificationCenter.getInstance(a).postNotificationName(
                                                NotificationCenter.updateInterfaces,
                                                MessagesController.UPDATE_MASK_NAME
                                        );
                                    }
                                }
                            });
                        }
                    }
                }
            } catch (Throwable t) {
                FileLog.d("MargyBadgeManager: remote fetch skipped (" + t.getMessage() + ")");
            } finally {
                if (conn != null) conn.disconnect();
                fetchInFlight = false;
            }
        });
    }

    private boolean parseAndApplyJson(String raw) {
        try {
            JSONArray arr = new JSONArray(raw);
            if (arr.length() == 0) return false;
            Map<Long, List<MargyBadge>> next = new ConcurrentHashMap<>();
            String lang = getLangCode();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                long peer = o.optLong("peer", 0L);
                if (peer == 0L) continue;
                String id = o.optString("id", "margy");
                String title = pickLocalized(o, "title", lang, "Margy Gram");
                String about = pickLocalized(o, "about", lang, "");
                int color = parseHexColor(o.optString("color", "8DD1B0"), 0xFF8DD1B0);
                String url = o.optString("url", null);
                if (TextUtils.isEmpty(url)) url = null;
                next.computeIfAbsent(peer, k -> new ArrayList<>())
                        .add(new MargyBadge(peer, id, title, about, color, url));
            }
            if (next.isEmpty()) return false;
            badgeMap.clear();
            badgeMap.putAll(next);
            return true;
        } catch (Throwable t) {
            FileLog.e("MargyBadgeManager: parse error", t);
            return false;
        }
    }

    private static String getLangCode() {
        try {
            String lang = LocaleController.getInstance().getCurrentLocaleInfo().getLangCode();
            if (!TextUtils.isEmpty(lang)) return lang.toLowerCase(Locale.US);
        } catch (Throwable ignore) {}
        return Locale.getDefault().getLanguage().toLowerCase(Locale.US);
    }

    private static String pickLocalized(JSONObject obj, String key, String lang, String fallback) {
        if (!TextUtils.isEmpty(lang)) {
            String localized = obj.optString(key + "_" + lang, "");
            if (!TextUtils.isEmpty(localized)) return localized;
        }
        String base = obj.optString(key, "");
        return !TextUtils.isEmpty(base) ? base : fallback;
    }

    private static int parseHexColor(String hex, int fallback) {
        if (TextUtils.isEmpty(hex)) return fallback;
        String clean = hex.trim();
        if (!clean.startsWith("#")) clean = "#" + clean;
        try {
            int parsed = Color.parseColor(clean);
            return parsed | 0xFF000000;
        } catch (Throwable ignore) {
            return fallback;
        }
    }

    @Nullable
    public MargyBadge getPrimaryBadge(long peerId) {
        if (peerId == 0 || !NothingDeviceManager.getInstance().isShowBadgesEnabled()) {
            return null;
        }
        List<MargyBadge> list = badgeMap.get(peerId);
        if (list == null || list.isEmpty()) return null;
        return list.get(0);
    }

    @NonNull
    public List<MargyBadge> getAllBadges(long peerId) {
        if (peerId == 0 || !NothingDeviceManager.getInstance().isShowBadgesEnabled()) {
            return Collections.emptyList();
        }
        List<MargyBadge> list = badgeMap.get(peerId);
        return list == null ? Collections.emptyList() : list;
    }

    @Nullable
    public Drawable getPrimaryBadgeDrawable(long peerId, int sizeDp) {
        MargyBadge badge = getPrimaryBadge(peerId);
        if (badge == null) return null;
        return getDrawableForColor(badge.color, sizeDp);
    }

    public Drawable getDrawableForColor(int color, int sizeDp) {
        String key = color + "_" + sizeDp;
        Drawable cached = drawableCache.get(key);
        if (cached != null) return cached;
        Drawable d = new MargyPlaneBadgeDrawable(color, AndroidUtilities.dp(sizeDp));
        drawableCache.put(key, d);
        return d;
    }

    public void showBadgeDialog(BaseFragment fragment, long peerId) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        List<MargyBadge> badges = getAllBadges(peerId);
        if (badges.isEmpty()) return;
        MargyBadge badge = badges.get(0);

        Context ctx = fragment.getParentActivity();
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(18), AndroidUtilities.dp(20), AndroidUtilities.dp(12));

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(getDrawableForColor(badge.color, 34));
        row.addView(iv, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(ctx);
        titleView.setText(badge.title);
        titleView.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        titleView.setTypeface(NothingTheme.getNdotFont());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        col.addView(titleView);

        TextView tagView = new TextView(ctx);
        tagView.setText("MARGY GRAM BADGE");
        tagView.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tagView.setTypeface(NothingTheme.getNdotFont());
        tagView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
        col.addView(tagView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f));
        container.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        if (!TextUtils.isEmpty(badge.about)) {
            TextView aboutView = new TextView(ctx);
            aboutView.setText(badge.about);
            aboutView.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
            aboutView.setTypeface(NothingTheme.getNtypeFont());
            aboutView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            container.addView(aboutView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(ctx);
        builder.setView(container);
        if (!TextUtils.isEmpty(badge.url)) {
            builder.setPositiveButton("Открыть", (d, w) -> Browser.openUrl(ctx, badge.url));
        }
        builder.setNegativeButton("Закрыть", null);
        fragment.showDialog(builder.create());
    }

    /**
     * Crisp rounded-square vector badge matching MargyGram's colored plane emblem.
     */
    private static final class MargyPlaneBadgeDrawable extends Drawable {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint leftWing = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rightWing = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path leftPath = new Path();
        private final Path rightPath = new Path();
        private final int size;

        MargyPlaneBadgeDrawable(int bgColor, int sizePx) {
            this.size = Math.max(1, sizePx);
            bgPaint.setColor(bgColor);
            leftWing.setColor(0xFFFFFFFF);
            rightWing.setColor(0xFFE8EEF8);
            setBounds(0, 0, this.size, this.size);
        }

        @Override
        public int getIntrinsicWidth() {
            return size;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 0 || h <= 0) return;
            rect.set(b);
            float r = Math.min(w, h) * 0.22f;
            canvas.drawRoundRect(rect, r, r, bgPaint);

            float cx = b.left + w * 0.5f;
            float topY = b.top + h * 0.21f;
            float botY = b.top + h * 0.76f;
            float notchY = b.top + h * 0.65f;
            float wingDx = w * 0.28f;

            leftPath.rewind();
            leftPath.moveTo(cx, topY);
            leftPath.lineTo(cx - wingDx, botY);
            leftPath.lineTo(cx, notchY);
            leftPath.close();
            canvas.drawPath(leftPath, leftWing);

            rightPath.rewind();
            rightPath.moveTo(cx, topY);
            rightPath.lineTo(cx + wingDx, botY);
            rightPath.lineTo(cx, notchY);
            rightPath.close();
            canvas.drawPath(rightPath, rightWing);
        }

        @Override
        public void setAlpha(int alpha) {
            bgPaint.setAlpha(alpha);
            leftWing.setAlpha(alpha);
            rightWing.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            bgPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
