package org.telegram.nothing.device;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages Nothing Phone device detection, badges, and peer synchronization.
 * Connects to the NothingGram device server via PortWarp (https://pkunzoyi.free.tryportwarp.cc).
 */
public class NothingDeviceManager {

    private static final String TAG = "NothingDeviceManager";
    public static final String SERVER_URL = "https://pkunzoyi.free.tryportwarp.cc";

    // Supported 12 models
    public static final String MODEL_PHONE_1 = "phone_1";
    public static final String MODEL_PHONE_2 = "phone_2";
    public static final String MODEL_PHONE_2A = "phone_2a";
    public static final String MODEL_PHONE_3 = "phone_3";
    public static final String MODEL_PHONE_3A = "phone_3a";
    public static final String MODEL_PHONE_3A_LITE = "phone_3a_lite";
    public static final String MODEL_PHONE_3A_PRO = "phone_3a_pro";
    public static final String MODEL_PHONE_4A = "phone_4a";
    public static final String MODEL_PHONE_4A_PRO = "phone_4a_pro";
    public static final String MODEL_PHONE_4B = "phone_4b";
    public static final String MODEL_CMF_PHONE_1 = "cmf_phone_1";
    public static final String MODEL_CMF_PHONE_2_PRO = "cmf_phone_2_pro";

    public static final String[] ALL_MODELS = {
            MODEL_PHONE_1,
            MODEL_PHONE_2,
            MODEL_PHONE_2A,
            MODEL_PHONE_3,
            MODEL_PHONE_3A,
            MODEL_PHONE_3A_LITE,
            MODEL_PHONE_3A_PRO,
            MODEL_PHONE_4A,
            MODEL_PHONE_4A_PRO,
            MODEL_PHONE_4B,
            MODEL_CMF_PHONE_1,
            MODEL_CMF_PHONE_2_PRO
    };

    // Special status badges (developer-awarded)
    public static final String BADGE_PLUGIN = "plugin";
    public static final String BADGE_ARTIST = "artist";
    public static final String BADGE_APP = "app";

    public static class StatusBadge {
        public final String type;
        public final String caption;

        public StatusBadge(String type, String caption) {
            this.type = type;
            this.caption = caption != null ? caption : "";
        }
    }

    private static final String PREFS_NAME = "nothing_device_badges";
    private static final String KEY_OVERRIDE_MODEL = "override_device_model";
    private static final String KEY_SHOW_BADGES = "show_device_badges";
    private static final String KEY_CACHED_PREFIX = "device_user_";
    private static final String KEY_CACHED_BADGE_TYPE_PREFIX = "badge_type_";
    private static final String KEY_CACHED_BADGE_CAP_PREFIX = "badge_cap_";

    private static volatile NothingDeviceManager instance;

    public static NothingDeviceManager getInstance() {
        if (instance == null) {
            synchronized (NothingDeviceManager.class) {
                if (instance == null) {
                    instance = new NothingDeviceManager();
                }
            }
        }
        return instance;
    }

    private final ConcurrentHashMap<Long, String> userDeviceMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, StatusBadge> userBadgeMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> negativeLookupTimestamps = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Drawable> statusBadgeDrawables = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Drawable> scaledBadgeDrawables = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Drawable> scaledStatusDrawables = new ConcurrentHashMap<>();
    private final Set<Long> pendingLookups = new HashSet<>();
    private final ConcurrentHashMap<String, Drawable> badgeDrawables = new ConcurrentHashMap<>();
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nothing-device-net");
        t.setDaemon(true);
        return t;
    });
    private static final long NEGATIVE_CACHE_TTL_MS = 15 * 60 * 1000L;
    private static final long SERVER_BACKOFF_MS = 5 * 60 * 1000L;
    private volatile long serverBackoffUntilMs = 0L;
    private volatile Boolean cachedShowBadges = null;
    private volatile String cachedEffectiveModel = null;
    private volatile boolean effectiveModelLoaded = false;
    private boolean lookupScheduled = false;

    private NothingDeviceManager() {
        loadCachedFromPrefs();
        AndroidUtilities.runOnUIThread(() -> {
            for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
                NotificationCenter.getInstance(i).addObserver((id, account, args) -> {
                    registerSelf();
                }, NotificationCenter.mainUserInfoChanged);
            }
        });
    }

    private SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext != null
                ? ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                : null;
    }

    private void loadCachedFromPrefs() {
        SharedPreferences prefs = getPrefs();
        if (prefs == null) return;
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(KEY_CACHED_PREFIX)) {
                try {
                    long uid = Long.parseLong(key.substring(KEY_CACHED_PREFIX.length()));
                    String model = prefs.getString(key, null);
                    if (model != null) {
                        userDeviceMap.put(uid, model);
                    }
                } catch (Exception ignored) {}
            } else if (key.startsWith(KEY_CACHED_BADGE_TYPE_PREFIX)) {
                try {
                    long uid = Long.parseLong(key.substring(KEY_CACHED_BADGE_TYPE_PREFIX.length()));
                    String bType = prefs.getString(key, null);
                    if (!TextUtils.isEmpty(bType)) {
                        String cap = prefs.getString(KEY_CACHED_BADGE_CAP_PREFIX + uid, "");
                        userBadgeMap.put(uid, new StatusBadge(bType, cap));
                    }
                } catch (Exception ignored) {}
            }
        }
        MargyBadgeManager.getInstance().refreshIfStale();
    }

    /**
     * Auto-detects the Nothing Phone model based on system build properties.
     */
    public String detectDeviceModel() {
        String model = Build.MODEL != null ? Build.MODEL.toUpperCase(Locale.ROOT) : "";
        String device = Build.DEVICE != null ? Build.DEVICE.toLowerCase(Locale.ROOT) : "";
        String product = Build.PRODUCT != null ? Build.PRODUCT.toLowerCase(Locale.ROOT) : "";

        if (model.contains("A063") || device.contains("spacewar") || product.contains("spacewar")) {
            return MODEL_PHONE_1;
        } else if (model.contains("A065") || device.contains("pong") || product.contains("pong")) {
            return MODEL_PHONE_2;
        } else if (model.contains("A142P") || device.contains("pacmanpro") || product.contains("pacmanpro")) {
            return MODEL_PHONE_2A;
        } else if (model.contains("A142") || device.contains("pacman") || product.contains("pacman")) {
            return MODEL_PHONE_2A;
        } else if (model.contains("A059") || device.contains("asteroids") || product.contains("asteroids")) {
            return MODEL_PHONE_3A;
        } else if (model.contains("3A LITE") || device.contains("3a_lite")) {
            return MODEL_PHONE_3A_LITE;
        } else if (model.contains("3A PRO") || device.contains("3a_pro")) {
            return MODEL_PHONE_3A_PRO;
        } else if (model.contains("4A PRO") || device.contains("4a_pro")) {
            return MODEL_PHONE_4A_PRO;
        } else if (model.contains("4A") || device.contains("4a")) {
            return MODEL_PHONE_4A;
        } else if (model.contains("4B") || device.contains("4b")) {
            return MODEL_PHONE_4B;
        } else if (model.contains("A015") || device.contains("tetris") || product.contains("tetris") || model.contains("CMF PHONE 1") || model.contains("CMF 1")) {
            return MODEL_CMF_PHONE_1;
        } else if (model.contains("A016") || device.contains("tetris2") || product.contains("tetris2") || model.contains("CMF PHONE 2") || model.contains("CMF 2 PRO")) {
            return MODEL_CMF_PHONE_2_PRO;
        } else if (model.contains("PHONE (3)") || model.contains("PHONE 3") || device.contains("phone3")) {
            return MODEL_PHONE_3;
        }

        if ("Nothing".equalsIgnoreCase(Build.MANUFACTURER)) {
            return MODEL_PHONE_3A;
        }
        return null;
    }

    /**
     * Returns the effective model for the local user (override or auto-detected).
     */
    public String getEffectiveModel() {
        if (effectiveModelLoaded) {
            return cachedEffectiveModel;
        }
        SharedPreferences prefs = getPrefs();
        String result = null;
        if (prefs != null) {
            String override = prefs.getString(KEY_OVERRIDE_MODEL, null);
            if (!TextUtils.isEmpty(override)) {
                result = override;
            }
        }
        if (result == null) {
            result = detectDeviceModel();
        }
        cachedEffectiveModel = result;
        effectiveModelLoaded = true;
        return result;
    }

    public boolean isShowBadgesEnabled() {
        Boolean cached = cachedShowBadges;
        if (cached != null) {
            return cached;
        }
        SharedPreferences prefs = getPrefs();
        boolean enabled = prefs == null || prefs.getBoolean(KEY_SHOW_BADGES, true);
        cachedShowBadges = enabled;
        return enabled;
    }

    public void setShowBadgesEnabled(boolean enabled) {
        cachedShowBadges = enabled;
        SharedPreferences prefs = getPrefs();
        if (prefs != null) {
            prefs.edit().putBoolean(KEY_SHOW_BADGES, enabled).apply();
        }
        NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(
                NotificationCenter.updateInterfaces,
                MessagesController.UPDATE_MASK_NAME
        );
    }

    public String getOverrideModel() {
        SharedPreferences prefs = getPrefs();
        return prefs != null ? prefs.getString(KEY_OVERRIDE_MODEL, null) : null;
    }

    public void setOverrideModel(String modelKey) {
        cachedEffectiveModel = null;
        effectiveModelLoaded = false;
        SharedPreferences prefs = getPrefs();
        if (prefs != null) {
            if (modelKey == null) {
                prefs.edit().remove(KEY_OVERRIDE_MODEL).apply();
            } else {
                prefs.edit().putString(KEY_OVERRIDE_MODEL, modelKey).apply();
            }
        }
        int account = UserConfig.selectedAccount;
        long clientUserId = UserConfig.getInstance(account).getClientUserId();
        String eff = getEffectiveModel();
        if (clientUserId > 0 && eff != null) {
            userDeviceMap.put(clientUserId, eff);
        }
        registerSelf();
        NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(
                NotificationCenter.updateInterfaces,
                MessagesController.UPDATE_MASK_NAME
        );
    }

    /**
     * Registers the current user's device model with the server.
     */
    public void registerSelf() {
        networkExecutor.execute(() -> {
            try {
                int account = UserConfig.selectedAccount;
                long clientUserId = UserConfig.getInstance(account).getClientUserId();
                if (clientUserId <= 0) return;

                String model = getEffectiveModel();
                if (TextUtils.isEmpty(model)) return;

                userDeviceMap.put(clientUserId, model);

                JSONObject payload = new JSONObject();
                payload.put("user_id", clientUserId);
                payload.put("device_model", model);

                sendPostRequest(SERVER_URL + "/api/device/register", payload);
                FileLog.d(TAG + ": registered client user " + clientUserId + " with " + model);
            } catch (Exception e) {
                FileLog.e(TAG + ": failed to register device", e);
            }
        });
    }

    private boolean shouldSkipLookup(long userId) {
        long now = System.currentTimeMillis();
        if (now < serverBackoffUntilMs) {
            return true;
        }
        Long ts = negativeLookupTimestamps.get(userId);
        return ts != null && (now - ts) < NEGATIVE_CACHE_TTL_MS;
    }

    /**
     * Returns the phone model for the given user, or null if unknown/not a Nothing device.
     */
    public String getDeviceForUser(long userId) {
        if (userId <= 0) return null;
        int account = UserConfig.selectedAccount;
        if (userId == UserConfig.getInstance(account).getClientUserId()) {
            return getEffectiveModel();
        }

        String model = userDeviceMap.get(userId);
        if (model != null) {
            return model;
        }
        if (shouldSkipLookup(userId)) {
            return null;
        }

        // Queue for lookup
        synchronized (pendingLookups) {
            if (!pendingLookups.contains(userId)) {
                pendingLookups.add(userId);
                scheduleLookup();
            }
        }
        return null;
    }

    /**
     * Returns a scaled micro-drawable for the given user's Nothing Phone model.
     */
    public Drawable getBadgeDrawableForUser(long userId) {
        if (!isShowBadgesEnabled()) return null;
        String model = getDeviceForUser(userId);
        return getBadgeDrawable(model);
    }

    /**
     * Returns the micro-drawable for a given model key.
     */
    public Drawable getBadgeDrawable(String modelKey) {
        if (TextUtils.isEmpty(modelKey)) return null;
        Drawable scaled = scaledBadgeDrawables.get(modelKey);
        if (scaled != null) {
            return scaled;
        }
        Drawable cached = badgeDrawables.get(modelKey);
        if (cached == null) {
            int resId = getDrawableResId(modelKey);
            if (resId == 0 || ApplicationLoader.applicationContext == null) return null;
            Drawable d = ContextCompat.getDrawable(ApplicationLoader.applicationContext, resId);
            if (d == null) return null;
            cached = d;
            badgeDrawables.put(modelKey, cached);
        }
        scaled = new ScaledBadgeDrawable(cached, AndroidUtilities.dp(26), AndroidUtilities.dp(13));
        scaledBadgeDrawables.put(modelKey, scaled);
        return scaled;
    }

    public static int getPreviewDrawableResId(String model) {
        if (model == null) return 0;
        switch (model) {
            case MODEL_PHONE_1: return R.drawable.img_nothing_preview_phone_1;
            case MODEL_PHONE_2: return R.drawable.img_nothing_preview_phone_2;
            case MODEL_PHONE_2A: return R.drawable.img_nothing_preview_phone_2a;
            case MODEL_PHONE_3: return R.drawable.img_nothing_preview_phone_3;
            case MODEL_PHONE_3A: return R.drawable.img_nothing_preview_phone_3a;
            case MODEL_PHONE_3A_LITE: return R.drawable.img_nothing_preview_phone_3a_lite;
            case MODEL_PHONE_3A_PRO: return R.drawable.img_nothing_preview_phone_3a_pro;
            case MODEL_PHONE_4A: return R.drawable.img_nothing_preview_phone_4a;
            case MODEL_PHONE_4A_PRO: return R.drawable.img_nothing_preview_phone_4a_pro;
            case MODEL_PHONE_4B: return R.drawable.img_nothing_preview_phone_4b;
            case MODEL_CMF_PHONE_1: return R.drawable.img_nothing_preview_cmf_phone_1;
            case MODEL_CMF_PHONE_2_PRO: return R.drawable.img_nothing_preview_cmf_phone_2_pro;
            default: return 0;
        }
    }

    public static int getDrawableResId(String model) {
        if (model == null) return 0;
        switch (model) {
            case MODEL_PHONE_1: return R.drawable.ic_nothing_phone_1;
            case MODEL_PHONE_2: return R.drawable.ic_nothing_phone_2;
            case MODEL_PHONE_2A: return R.drawable.ic_nothing_phone_2a;
            case MODEL_PHONE_3: return R.drawable.ic_nothing_phone_3;
            case MODEL_PHONE_3A: return R.drawable.ic_nothing_phone_3a;
            case MODEL_PHONE_3A_LITE: return R.drawable.ic_nothing_phone_3a_lite;
            case MODEL_PHONE_3A_PRO: return R.drawable.ic_nothing_phone_3a_pro;
            case MODEL_PHONE_4A: return R.drawable.ic_nothing_phone_4a;
            case MODEL_PHONE_4A_PRO: return R.drawable.ic_nothing_phone_4a_pro;
            case MODEL_PHONE_4B: return R.drawable.ic_nothing_phone_4b;
            case MODEL_CMF_PHONE_1: return R.drawable.ic_nothing_cmf_phone_1;
            case MODEL_CMF_PHONE_2_PRO: return R.drawable.ic_nothing_cmf_phone_2_pro;
            default: return 0;
        }
    }

    public static String getModelDisplayName(String model) {
        if (model == null) return "";
        switch (model) {
            case MODEL_PHONE_1: return "Nothing Phone (1)";
            case MODEL_PHONE_2: return "Nothing Phone (2)";
            case MODEL_PHONE_2A: return "Nothing Phone (2a)";
            case MODEL_PHONE_3: return "Nothing Phone (3)";
            case MODEL_PHONE_3A: return "Nothing Phone (3a)";
            case MODEL_PHONE_3A_LITE: return "Nothing Phone (3a Lite)";
            case MODEL_PHONE_3A_PRO: return "Nothing Phone (3a Pro)";
            case MODEL_PHONE_4A: return "Nothing Phone (4a)";
            case MODEL_PHONE_4A_PRO: return "Nothing Phone (4a Pro)";
            case MODEL_PHONE_4B: return "Nothing Phone (4b)";
            case MODEL_CMF_PHONE_1: return "CMF Phone 1";
            case MODEL_CMF_PHONE_2_PRO: return "CMF Phone 2 Pro";
            default: return model;
        }
    }

    public StatusBadge getStatusBadgeForUser(long userId) {
        if (userId <= 0) return null;
        StatusBadge badge = userBadgeMap.get(userId);
        if (badge != null) return badge;
        if (shouldSkipLookup(userId)) {
            return null;
        }
        synchronized (pendingLookups) {
            if (!pendingLookups.contains(userId)) {
                pendingLookups.add(userId);
                scheduleLookup();
            }
        }
        return null;
    }

    public Drawable getStatusBadgeDrawableForUser(long userId) {
        StatusBadge badge = getStatusBadgeForUser(userId);
        if (badge == null) return null;
        return getStatusBadgeDrawable(badge.type);
    }

    public Drawable getFullBadgeDrawableForUser(long userId) {
        if (userId <= 0) return null;
        Drawable statusBadge = getStatusBadgeDrawableForUser(userId);
        Drawable phoneBadge = getBadgeDrawableForUser(userId);
        if (statusBadge != null && phoneBadge != null) {
            return new CombinedBadgeDrawable(statusBadge, phoneBadge, AndroidUtilities.dp(4));
        } else if (statusBadge != null) {
            return statusBadge;
        } else if (phoneBadge != null) {
            return phoneBadge;
        }
        return null;
    }

    public Drawable getStatusBadgeDrawable(String badgeType) {
        if (TextUtils.isEmpty(badgeType)) return null;
        Drawable scaled = scaledStatusDrawables.get(badgeType);
        if (scaled != null) {
            return scaled;
        }
        Drawable cached = statusBadgeDrawables.get(badgeType);
        if (cached == null) {
            int resId = 0;
            if (BADGE_PLUGIN.equalsIgnoreCase(badgeType)) {
                resId = R.drawable.ic_status_badge_plugin;
            } else if (BADGE_ARTIST.equalsIgnoreCase(badgeType)) {
                resId = R.drawable.ic_status_badge_artist;
            } else if (BADGE_APP.equalsIgnoreCase(badgeType)) {
                resId = R.mipmap.ic_launcher_nothing_round;
            }
            if (resId == 0 || ApplicationLoader.applicationContext == null) return null;
            Drawable d = ContextCompat.getDrawable(ApplicationLoader.applicationContext, resId);
            if (d == null) return null;
            cached = d;
            statusBadgeDrawables.put(badgeType, cached);
        }
        scaled = new ScaledBadgeDrawable(cached, AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        scaledStatusDrawables.put(badgeType, scaled);
        return scaled;
    }

    public static class ScaledBadgeDrawable extends Drawable {
        private final Drawable delegate;
        private final int targetWidth;
        private final int targetHeight;

        public ScaledBadgeDrawable(Drawable delegate, int targetWidth, int targetHeight) {
            this.delegate = delegate != null ? (delegate.getConstantState() != null ? delegate.getConstantState().newDrawable().mutate() : delegate.mutate()) : null;
            this.targetWidth = targetWidth;
            this.targetHeight = targetHeight;
            setBounds(0, 0, targetWidth, targetHeight);
        }

        @Override
        public int getIntrinsicWidth() {
            return targetWidth;
        }

        @Override
        public int getIntrinsicHeight() {
            return targetHeight;
        }

        @Override
        public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            if (delegate != null) {
                int cx = (left + right) / 2;
                int cy = (top + bottom) / 2;
                delegate.setBounds(cx - targetWidth / 2, cy - targetHeight / 2, cx + targetWidth / 2, cy + targetHeight / 2);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            if (delegate != null) {
                delegate.draw(canvas);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            if (delegate != null) delegate.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            // Keep original badge brand colors: do not tint with author/sender name color filters
        }

        @Override
        public int getOpacity() {
            return delegate != null ? delegate.getOpacity() : PixelFormat.TRANSLUCENT;
        }
    }

    public static class CombinedBadgeDrawable extends Drawable {
        private final Drawable badge1;
        private final Drawable badge2;
        private final int spacing;
        private final int totalWidth;
        private final int totalHeight;

        public CombinedBadgeDrawable(Drawable badge1, Drawable badge2, int spacing) {
            this.badge1 = badge1;
            this.badge2 = badge2;
            this.spacing = spacing;
            int w1 = badge1 != null ? badge1.getIntrinsicWidth() : 0;
            int h1 = badge1 != null ? badge1.getIntrinsicHeight() : 0;
            int w2 = badge2 != null ? badge2.getIntrinsicWidth() : 0;
            int h2 = badge2 != null ? badge2.getIntrinsicHeight() : 0;
            this.totalWidth = w1 + (w1 > 0 && w2 > 0 ? spacing : 0) + w2;
            this.totalHeight = Math.max(h1, h2);
            setBounds(0, 0, totalWidth, totalHeight);
        }

        @Override
        public int getIntrinsicWidth() {
            return totalWidth;
        }

        @Override
        public int getIntrinsicHeight() {
            return totalHeight;
        }

        @Override
        public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            int curX = left;
            int cy = (top + bottom) / 2;
            if (badge1 != null) {
                int h1 = badge1.getIntrinsicHeight();
                badge1.setBounds(curX, cy - h1 / 2, curX + badge1.getIntrinsicWidth(), cy + h1 / 2);
                curX += badge1.getIntrinsicWidth() + spacing;
            }
            if (badge2 != null) {
                int h2 = badge2.getIntrinsicHeight();
                badge2.setBounds(curX, cy - h2 / 2, curX + badge2.getIntrinsicWidth(), cy + h2 / 2);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            if (badge1 != null) badge1.draw(canvas);
            if (badge2 != null) badge2.draw(canvas);
        }

        @Override
        public void setAlpha(int alpha) {
            if (badge1 != null) badge1.setAlpha(alpha);
            if (badge2 != null) badge2.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            // Keep original badge brand colors: do not tint with author/sender name color filters
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    public String getStatusBadgeTitleForUser(long userId) {
        StatusBadge badge = getStatusBadgeForUser(userId);
        if (badge == null) return null;
        if (BADGE_PLUGIN.equalsIgnoreCase(badge.type)) {
            return org.telegram.nothing.NothingLocale.tr("NothingGram Plugin Creator", "Создатель плагинов NothingGram");
        } else if (BADGE_ARTIST.equalsIgnoreCase(badge.type)) {
            return org.telegram.nothing.NothingLocale.tr("NothingGram Designer", "Дизайнер NothingGram");
        } else if (BADGE_APP.equalsIgnoreCase(badge.type)) {
            return !TextUtils.isEmpty(badge.caption) ? badge.caption : "NothingGram";
        }
        return null;
    }

    private void scheduleLookup() {
        if (lookupScheduled) return;
        lookupScheduled = true;
        AndroidUtilities.runOnUIThread(() -> {
            lookupScheduled = false;
            List<Long> batch;
            synchronized (pendingLookups) {
                if (pendingLookups.isEmpty()) return;
                batch = new ArrayList<>(pendingLookups);
                pendingLookups.clear();
            }
            fetchBatchLookups(batch);
        }, 1500);
    }

    private void fetchBatchLookups(List<Long> userIds) {
        if (System.currentTimeMillis() < serverBackoffUntilMs) {
            return;
        }
        networkExecutor.execute(() -> {
            try {
                long now = System.currentTimeMillis();
                JSONObject payload = new JSONObject();
                JSONArray arr = new JSONArray();
                for (Long id : userIds) {
                    arr.put(id);
                }
                payload.put("user_ids", arr);

                String response = sendPostRequest(SERVER_URL + "/api/device/lookup", payload);
                if (response == null) {
                    serverBackoffUntilMs = System.currentTimeMillis() + SERVER_BACKOFF_MS;
                    for (Long id : userIds) {
                        negativeLookupTimestamps.put(id, now);
                    }
                    return;
                }
                JSONObject resObj = new JSONObject(response);
                if (resObj.optBoolean("ok")) {
                    SharedPreferences.Editor editor = getPrefs() != null ? getPrefs().edit() : null;
                    boolean changed = false;

                    JSONObject devices = resObj.optJSONObject("devices");
                    if (devices != null) {
                        java.util.Iterator<String> keys = devices.keys();
                        while (keys.hasNext()) {
                            String uidStr = keys.next();
                            try {
                                long uid = Long.parseLong(uidStr);
                                String model = devices.optString(uidStr);
                                if (!TextUtils.isEmpty(model)) {
                                    userDeviceMap.put(uid, model);
                                    if (editor != null) {
                                        editor.putString(KEY_CACHED_PREFIX + uid, model);
                                    }
                                    changed = true;
                                }
                            } catch (Exception ignored) {}
                        }
                    }

                    JSONObject badges = resObj.optJSONObject("badges");
                    if (badges != null) {
                        java.util.Iterator<String> bKeys = badges.keys();
                        while (bKeys.hasNext()) {
                            String uidStr = bKeys.next();
                            try {
                                long uid = Long.parseLong(uidStr);
                                JSONObject bObj = badges.optJSONObject(uidStr);
                                if (bObj != null) {
                                    String bType = bObj.optString("type");
                                    String cap = bObj.optString("caption");
                                    if (!TextUtils.isEmpty(bType)) {
                                        userBadgeMap.put(uid, new StatusBadge(bType, cap));
                                        if (editor != null) {
                                            editor.putString(KEY_CACHED_BADGE_TYPE_PREFIX + uid, bType);
                                            editor.putString(KEY_CACHED_BADGE_CAP_PREFIX + uid, cap);
                                        }
                                        changed = true;
                                    }
                                }
                            } catch (Exception ignored) {}
                        }
                    }

                    for (Long id : userIds) {
                        negativeLookupTimestamps.put(id, now);
                    }

                    if (editor != null) editor.apply();
                    if (changed) {
                        AndroidUtilities.runOnUIThread(() -> {
                            NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(
                                    NotificationCenter.updateInterfaces,
                                    MessagesController.UPDATE_MASK_NAME
                            );
                        });
                    }
                }
            } catch (Exception e) {
                serverBackoffUntilMs = System.currentTimeMillis() + SERVER_BACKOFF_MS;
                FileLog.e(TAG + ": lookup error", e);
            }
        });
    }

    private static String sendPostRequest(String urlStr, JSONObject body) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(3000);
            conn.setDoOutput(true);

            byte[] input = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(input, 0, input.length);
            }

            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            if (is == null) return null;

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int r;
            while ((r = is.read(buf)) > 0) {
                baos.write(buf, 0, r);
            }
            return baos.toString(StandardCharsets.UTF_8);
        } catch (Exception e) {
            FileLog.e(TAG + ": HTTP error to " + urlStr, e);
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
