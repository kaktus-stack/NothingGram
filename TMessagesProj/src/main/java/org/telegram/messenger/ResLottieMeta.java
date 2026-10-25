package org.telegram.messenger;

public final class ResLottieMeta {
    public static final long NOT_FOUND = -1L;

    private ResLottieMeta() {}

    public static long find(int resId) {
        return NOT_FOUND;
    }

    public static boolean isMonoColorOf(long found) {
        return false;
    }

    public static int frameCountOf(long found) {
        return 0;
    }

    public static int fpsOf(long found) {
        return 0;
    }
}
