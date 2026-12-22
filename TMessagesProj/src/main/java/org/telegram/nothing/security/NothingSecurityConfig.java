package org.telegram.nothing.security;

import android.content.Context;
import android.content.SharedPreferences;

import com.radolyn.ayugram.database.AyuData;
import com.radolyn.ayugram.messages.AyuMessagesController;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class NothingSecurityConfig {

    private static final String PREFS_NAME = "nothing_security_prefs";
    private static final String KEY_ALLOW_SCREENSHOTS = "allow_screenshots_everywhere";
    private static final String KEY_SAVE_DISAPPEARING = "save_disappearing_media";
    private static final String KEY_RETENTION_DAYS = "retention_days";
    private static final String KEY_STORAGE_LIMIT_MB = "storage_limit_mb";

    // Privacy 2.0, System Camera, Video Gestures, & Nothing Player flags
    private static final String KEY_PEEK_EVERYWHERE = "peek_pop_everywhere";
    private static final String KEY_GHOST_HEADER = "ghost_header_toggle";
    private static final String KEY_SYSTEM_CAMERA_PICKER = "system_camera_in_picker";
    private static final String KEY_VIDEO_GESTURES = "video_player_gestures";
    private static final String KEY_NOTHING_MD3_PLAYER = "nothing_md3_player_style";
    private static final String KEY_PURE_AMOLED_PORTAL = "nothing_pure_amoled_portal";
    private static final String KEY_MUSIC_TAB_ENABLED = "nothing_music_bottom_tab";

    private static volatile int activePeekSessions = 0;

    public static final int[] RETENTION_DAYS_VALUES = new int[]{
            0,
            3,
            7,
            30,
            90
    };

    public static String[] getRetentionTitles() {
        if (org.telegram.nothing.NothingLocale.isRussian()) {
            return new String[]{"Бессрочно", "3 дня", "7 дней", "1 месяц", "3 месяца"};
        } else {
            return new String[]{"Forever", "3 days", "7 days", "1 month", "3 months"};
        }
    }

    public static String[] getStorageLimitTitles() {
        if (org.telegram.nothing.NothingLocale.isRussian()) {
            return new String[]{"Без ограничений", "500 МБ", "1 ГБ", "2 ГБ", "5 ГБ"};
        } else {
            return new String[]{"No limit", "500 MB", "1 GB", "2 GB", "5 GB"};
        }
    }

    public static final int[] STORAGE_LIMIT_VALUES = new int[]{
            0,
            500,
            1024,
            2048,
            5120
    };

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isAllowScreenshotsEverywhere() {
        return getPrefs().getBoolean(KEY_ALLOW_SCREENSHOTS, true);
    }

    public static void setAllowScreenshotsEverywhere(boolean allow) {
        getPrefs().edit().putBoolean(KEY_ALLOW_SCREENSHOTS, allow).apply();
    }

    public static boolean isSaveDisappearingMedia() {
        return getPrefs().getBoolean(KEY_SAVE_DISAPPEARING, true);
    }

    public static void setSaveDisappearingMedia(boolean save) {
        getPrefs().edit().putBoolean(KEY_SAVE_DISAPPEARING, save).apply();
    }

    public static int getRetentionDays() {
        return getPrefs().getInt(KEY_RETENTION_DAYS, 0); // 0 = unlimited / forever
    }

    public static void setRetentionDays(int days) {
        getPrefs().edit().putInt(KEY_RETENTION_DAYS, days).apply();
        enforceRetentionAndStorageLimits();
    }

    public static int getStorageLimitMb() {
        return getPrefs().getInt(KEY_STORAGE_LIMIT_MB, 0); // 0 = unlimited
    }

    public static void setStorageLimitMb(int mb) {
        getPrefs().edit().putInt(KEY_STORAGE_LIMIT_MB, mb).apply();
        enforceRetentionAndStorageLimits();
    }

    public static boolean isPeekAndPopEverywhere() {
        return getPrefs().getBoolean(KEY_PEEK_EVERYWHERE, true);
    }

    public static void setPeekAndPopEverywhere(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_PEEK_EVERYWHERE, enabled).apply();
    }

    public static boolean isGhostStatusInHeader() {
        return getPrefs().getBoolean(KEY_GHOST_HEADER, true);
    }

    public static void setGhostStatusInHeader(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_GHOST_HEADER, enabled).apply();
    }

    public static boolean isSystemCameraInPicker() {
        return getPrefs().getBoolean(KEY_SYSTEM_CAMERA_PICKER, true);
    }

    public static void setSystemCameraInPicker(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_SYSTEM_CAMERA_PICKER, enabled).apply();
    }

    public static boolean isVideoGesturesEnabled() {
        return false;
    }

    public static void setVideoGesturesEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_VIDEO_GESTURES, false).apply();
    }

    public static boolean isNothingMd3PlayerStyle() {
        return getPrefs().getBoolean(KEY_NOTHING_MD3_PLAYER, true);
    }

    public static void setNothingMd3PlayerStyle(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_NOTHING_MD3_PLAYER, enabled).apply();
    }

    public static boolean isPureAmoledPortal() {
        return getPrefs().getBoolean(KEY_PURE_AMOLED_PORTAL, true);
    }

    public static void setPureAmoledPortal(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_PURE_AMOLED_PORTAL, enabled).apply();
    }

    public static boolean isDarkTheme() {
        boolean dark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
        org.telegram.nothing.ui.NothingTheme.setDarkMode(dark);
        return dark;
    }

    public static int getPortalHeroColor() {
        if (!isDarkTheme()) return 0xFFFFFFFF;
        return isPureAmoledPortal() ? 0xFF000000 : 0xFF0A0A0D;
    }

    public static int getPortalCardColor() {
        if (!isDarkTheme()) return 0xFFFFFFFF;
        return isPureAmoledPortal() ? 0xFF000000 : 0xFF101014;
    }

    public static int getPortalTileColor() {
        if (!isDarkTheme()) return 0xFFFFFFFF;
        return isPureAmoledPortal() ? 0xFF000000 : 0xFF121216;
    }

    public static int getPortalSurfaceColor() {
        if (!isDarkTheme()) return 0xFFF4F4F6;
        return isPureAmoledPortal() ? 0xFF000000 : 0xFF08080A;
    }

    public static int getPortalPillColor() {
        if (!isDarkTheme()) return 0xFFE9E9EE;
        return isPureAmoledPortal() ? 0xFF000000 : 0xFF141418;
    }

    public static int getPortalSearchColor() {
        if (!isDarkTheme()) return 0xFFFFFFFF;
        return isPureAmoledPortal() ? 0xFF000000 : 0xFF0E0E11;
    }

    public static int getPortalBorderColor(boolean accent) {
        boolean dark = isDarkTheme();
        if (accent) {
            if (!dark) return 0x66D71921;
            return isPureAmoledPortal() ? 0x88D71921 : 0x55D71921;
        }
        if (!dark) return 0x1A000000;
        return isPureAmoledPortal() ? 0x30FFFFFF : 0x22FFFFFF;
    }

    public static boolean isMusicTabEnabled() {
        return getPrefs().getBoolean(KEY_MUSIC_TAB_ENABLED, true);
    }

    public static void setMusicTabEnabled(boolean enabled) {
        getPrefs().edit().putBoolean(KEY_MUSIC_TAB_ENABLED, enabled).apply();
    }

    public static void beginPeekSession() {
        activePeekSessions++;
    }

    public static void endPeekSession() {
        if (activePeekSessions > 0) {
            activePeekSessions--;
        }
    }

    public static boolean isPeekReadGuardActive() {
        return activePeekSessions > 0;
    }

    public static void enforceRetentionAndStorageLimits() {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                int retentionDays = getRetentionDays();
                if (retentionDays > 0) {
                    int cutoff = (int) (System.currentTimeMillis() / 1000) - retentionDays * 86400;
                    if (AyuData.getDeletedMessageDao() != null) {
                        List<String> oldMedia = AyuData.getDeletedMessageDao().getMediaPathsOlderThan(cutoff);
                        if (oldMedia != null) {
                            for (String path : oldMedia) {
                                if (path != null && !path.isEmpty()) {
                                    File f = new File(path);
                                    if (f.exists()) f.delete();
                                }
                            }
                        }
                        AyuData.getDeletedMessageDao().deleteOlderThan(cutoff);
                    }
                    if (AyuData.getEditedMessageDao() != null) {
                        List<String> oldMedia = AyuData.getEditedMessageDao().getMediaPathsOlderThan(cutoff);
                        if (oldMedia != null) {
                            for (String path : oldMedia) {
                                if (path != null && !path.isEmpty()) {
                                    File f = new File(path);
                                    if (f.exists()) f.delete();
                                }
                            }
                        }
                        AyuData.getEditedMessageDao().deleteOlderThan(cutoff);
                    }
                }

                int storageLimitMb = getStorageLimitMb();
                if (storageLimitMb > 0) {
                    long maxBytes = storageLimitMb * 1024L * 1024L;
                    File dir = AyuMessagesController.attachmentsPath;
                    if (dir.exists() && dir.isDirectory()) {
                        File[] files = dir.listFiles();
                        if (files != null && files.length > 0) {
                            long totalSize = 0;
                            for (File f : files) {
                                totalSize += f.length();
                            }
                            if (totalSize > maxBytes) {
                                Arrays.sort(files, Comparator.comparingLong(File::lastModified));
                                for (File f : files) {
                                    if (f.getName().equals(".nomedia")) continue;
                                    long fLen = f.length();
                                    if (f.delete()) {
                                        totalSize -= fLen;
                                        if (totalSize <= maxBytes) {
                                            break;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Throwable t) {
                FileLog.e("Failed to enforce retention/storage limits", t);
            }
        });
    }
}
