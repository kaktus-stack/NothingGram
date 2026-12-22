package org.telegram.nothing.technical;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;

/**
 * Technical configuration preferences for NothingGram.
 * Controls navigation gestures (swipe back modes) and voluntary logging.
 */
public class NothingTechnicalConfig {

    private static final String PREFS_NAME = "nothing_technical_config";
    private static final String KEY_SWIPE_BACK_MODE = "swipe_back_mode";
    private static final String KEY_VOLUNTARY_LOGGING = "voluntary_logging";

    // Flexible network acceleration tuning
    private static final String KEY_NET_PRESET = "net_preset"; // 0=Standard, 1=Balanced, 2=Fast, 3=Ultra, 4=Max, 5=Custom
    private static final String KEY_NET_CUSTOM_ENABLED = "net_custom_enabled";
    private static final String KEY_DL_CHUNK_KB = "net_dl_chunk_kb";
    private static final String KEY_DL_SMALL_CHUNK_KB = "net_dl_small_chunk_kb";
    private static final String KEY_DL_REQUESTS = "net_dl_requests";
    private static final String KEY_DL_BIG_FROM_MB = "net_dl_big_from_mb";
    private static final String KEY_UL_CHUNK_KB = "net_ul_chunk_kb";
    private static final String KEY_UL_REQUESTS = "net_ul_requests";
    private static final String KEY_UL_CONNECTIONS = "net_ul_connections";
    private static final String KEY_UL_BUFFER_MB = "net_ul_buffer_mb";

    public static final int NET_PRESET_STANDARD = 0;
    public static final int NET_PRESET_BALANCED = 1;
    public static final int NET_PRESET_FAST = 2;
    public static final int NET_PRESET_ULTRA = 3;
    public static final int NET_PRESET_MAX = 4;
    public static final int NET_PRESET_CUSTOM = 5;

    public static final int[] DL_CHUNK_OPTIONS_KB = {64, 128, 256, 512, 1024};
    public static final int[] UL_CHUNK_OPTIONS_KB = {64, 128, 256, 512};
    public static final int[] UL_CONN_OPTIONS = {2, 4, 6, 8, 12};

    public static final int SWIPE_BACK_DISABLED = 0;
    public static final int SWIPE_BACK_EDGE = 1;
    public static final int SWIPE_BACK_FULL = 2;

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getNetworkPreset() {
        return getPrefs().getInt(KEY_NET_PRESET, NET_PRESET_STANDARD);
    }

    public static boolean isCustomNetworkTuning() {
        return getPrefs().getBoolean(KEY_NET_CUSTOM_ENABLED, false);
    }

    public static int getDownloadChunkKb() {
        return getPrefs().getInt(KEY_DL_CHUNK_KB, 128);
    }

    public static int getDownloadSmallChunkKb() {
        return getPrefs().getInt(KEY_DL_SMALL_CHUNK_KB, 32);
    }

    public static int getDownloadMaxRequests() {
        return Math.max(2, Math.min(24, getPrefs().getInt(KEY_DL_REQUESTS, 4)));
    }

    public static int getDownloadBigFileFromMb() {
        return Math.max(1, Math.min(20, getPrefs().getInt(KEY_DL_BIG_FROM_MB, 10)));
    }

    public static int getUploadChunkKb() {
        return getPrefs().getInt(KEY_UL_CHUNK_KB, 128);
    }

    public static int getUploadMaxRequests() {
        return Math.max(1, Math.min(16, getPrefs().getInt(KEY_UL_REQUESTS, 4)));
    }

    public static int getUploadConnectionsCount() {
        return Math.max(2, Math.min(12, getPrefs().getInt(KEY_UL_CONNECTIONS, 4)));
    }

    public static int getUploadMaxBufferMb() {
        return Math.max(2, Math.min(12, getPrefs().getInt(KEY_UL_BUFFER_MB, 4)));
    }

    public static void setDownloadChunkKb(int kb) {
        getPrefs().edit().putInt(KEY_DL_CHUNK_KB, sanitizeChunk(kb, 1024))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    public static void setDownloadSmallChunkKb(int kb) {
        getPrefs().edit().putInt(KEY_DL_SMALL_CHUNK_KB, sanitizeChunk(kb, 128))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    public static void setDownloadMaxRequests(int count) {
        getPrefs().edit().putInt(KEY_DL_REQUESTS, Math.max(2, Math.min(24, count)))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    public static void setDownloadBigFileFromMb(int mb) {
        getPrefs().edit().putInt(KEY_DL_BIG_FROM_MB, Math.max(1, Math.min(20, mb)))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    public static void setUploadChunkKb(int kb) {
        getPrefs().edit().putInt(KEY_UL_CHUNK_KB, sanitizeChunk(kb, 512))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    public static void setUploadMaxRequests(int count) {
        getPrefs().edit().putInt(KEY_UL_REQUESTS, Math.max(1, Math.min(16, count)))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    public static void setUploadConnectionsCount(int count) {
        getPrefs().edit().putInt(KEY_UL_CONNECTIONS, Math.max(2, Math.min(12, count)))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    public static void setUploadMaxBufferMb(int mb) {
        getPrefs().edit().putInt(KEY_UL_BUFFER_MB, Math.max(2, Math.min(12, mb)))
                .putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                .putInt(KEY_NET_PRESET, NET_PRESET_CUSTOM).apply();
    }

    private static int sanitizeChunk(int kb, int maxKb) {
        int c = 32;
        int clamped = Math.max(32, Math.min(maxKb, kb));
        while (c * 2 <= clamped) {
            c *= 2;
        }
        return c;
    }

    public static void applyNetworkPreset(int preset) {
        SharedPreferences.Editor ed = getPrefs().edit();
        ed.putInt(KEY_NET_PRESET, preset);
        switch (preset) {
            case NET_PRESET_BALANCED:
                ed.putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                        .putInt(KEY_DL_CHUNK_KB, 256)
                        .putInt(KEY_DL_SMALL_CHUNK_KB, 64)
                        .putInt(KEY_DL_REQUESTS, 6)
                        .putInt(KEY_DL_BIG_FROM_MB, 5)
                        .putInt(KEY_UL_CHUNK_KB, 256)
                        .putInt(KEY_UL_REQUESTS, 6)
                        .putInt(KEY_UL_CONNECTIONS, 4)
                        .putInt(KEY_UL_BUFFER_MB, 6);
                app.exteraless.general.GeneralConfig.downloadSpeedBoost.setConfigInt(1);
                tw.nekomimi.nekogram.NekoConfig.uploadBoost.setConfigBool(false);
                break;
            case NET_PRESET_FAST:
                ed.putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                        .putInt(KEY_DL_CHUNK_KB, 512)
                        .putInt(KEY_DL_SMALL_CHUNK_KB, 64)
                        .putInt(KEY_DL_REQUESTS, 8)
                        .putInt(KEY_DL_BIG_FROM_MB, 4)
                        .putInt(KEY_UL_CHUNK_KB, 256)
                        .putInt(KEY_UL_REQUESTS, 8)
                        .putInt(KEY_UL_CONNECTIONS, 6)
                        .putInt(KEY_UL_BUFFER_MB, 6);
                app.exteraless.general.GeneralConfig.downloadSpeedBoost.setConfigInt(1);
                tw.nekomimi.nekogram.NekoConfig.uploadBoost.setConfigBool(true);
                break;
            case NET_PRESET_ULTRA:
                ed.putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                        .putInt(KEY_DL_CHUNK_KB, 1024)
                        .putInt(KEY_DL_SMALL_CHUNK_KB, 128)
                        .putInt(KEY_DL_REQUESTS, 12)
                        .putInt(KEY_DL_BIG_FROM_MB, 2)
                        .putInt(KEY_UL_CHUNK_KB, 512)
                        .putInt(KEY_UL_REQUESTS, 12)
                        .putInt(KEY_UL_CONNECTIONS, 8)
                        .putInt(KEY_UL_BUFFER_MB, 8);
                app.exteraless.general.GeneralConfig.downloadSpeedBoost.setConfigInt(2);
                tw.nekomimi.nekogram.NekoConfig.uploadBoost.setConfigBool(true);
                break;
            case NET_PRESET_MAX:
                ed.putBoolean(KEY_NET_CUSTOM_ENABLED, true)
                        .putInt(KEY_DL_CHUNK_KB, 1024)
                        .putInt(KEY_DL_SMALL_CHUNK_KB, 128)
                        .putInt(KEY_DL_REQUESTS, 20)
                        .putInt(KEY_DL_BIG_FROM_MB, 1)
                        .putInt(KEY_UL_CHUNK_KB, 512)
                        .putInt(KEY_UL_REQUESTS, 16)
                        .putInt(KEY_UL_CONNECTIONS, 12)
                        .putInt(KEY_UL_BUFFER_MB, 12);
                app.exteraless.general.GeneralConfig.downloadSpeedBoost.setConfigInt(2);
                tw.nekomimi.nekogram.NekoConfig.uploadBoost.setConfigBool(true);
                break;
            case NET_PRESET_STANDARD:
            default:
                ed.putBoolean(KEY_NET_CUSTOM_ENABLED, false)
                        .putInt(KEY_DL_CHUNK_KB, 128)
                        .putInt(KEY_DL_SMALL_CHUNK_KB, 32)
                        .putInt(KEY_DL_REQUESTS, 4)
                        .putInt(KEY_DL_BIG_FROM_MB, 10)
                        .putInt(KEY_UL_CHUNK_KB, 128)
                        .putInt(KEY_UL_REQUESTS, 4)
                        .putInt(KEY_UL_CONNECTIONS, 4)
                        .putInt(KEY_UL_BUFFER_MB, 4);
                app.exteraless.general.GeneralConfig.downloadSpeedBoost.setConfigInt(0);
                tw.nekomimi.nekogram.NekoConfig.uploadBoost.setConfigBool(false);
                break;
        }
        ed.apply();
    }

    public static int getSwipeBackMode() {
        return getPrefs().getInt(KEY_SWIPE_BACK_MODE, SWIPE_BACK_EDGE);
    }

    public static void setSwipeBackMode(int mode) {
        getPrefs().edit().putInt(KEY_SWIPE_BACK_MODE, mode).apply();
    }

    public static boolean isSwipeBackEnabled() {
        return getSwipeBackMode() != SWIPE_BACK_DISABLED;
    }

    public static boolean isSwipeBackAllowedAt(float x) {
        int mode = getSwipeBackMode();
        if (mode == SWIPE_BACK_DISABLED) {
            return false;
        }
        if (mode == SWIPE_BACK_EDGE) {
            // Allows gesture only when finger touches near the left screen bezel (within 36 dp)
            return x <= AndroidUtilities.dp(36);
        }
        return true;
    }

    public static boolean isVoluntaryLoggingEnabled() {
        return getPrefs().getBoolean(KEY_VOLUNTARY_LOGGING, true);
    }

    public static void setVoluntaryLoggingEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_VOLUNTARY_LOGGING, enabled).apply();
        BuildVars.LOGS_ENABLED = enabled;
    }
}
