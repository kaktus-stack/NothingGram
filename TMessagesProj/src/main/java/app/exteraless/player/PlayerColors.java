package app.exteraless.player;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;

import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.utilities.QuantizerCelebi;
import com.google.android.material.color.utilities.Score;

import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.Theme;

import java.util.List;
import java.util.Map;

public final class PlayerColors {

    public final boolean dark;
    public final int surface;
    public final int surfaceLow;
    public final int surfaceContainer;
    public final int surfaceHigh;
    public final int onSurface;
    public final int onSurfaceVariant;
    public final int outlineVariant;
    public final int primary;
    public final int onPrimary;
    public final int primaryContainer;
    public final int onPrimaryContainer;
    public final int secondaryContainer;
    public final int onSecondaryContainer;

    private PlayerColors(boolean dark, int[] c) {
        this.dark = dark;
        surface = c[0];
        surfaceLow = c[1];
        surfaceContainer = c[2];
        surfaceHigh = c[3];
        onSurface = c[4];
        onSurfaceVariant = c[5];
        outlineVariant = c[6];
        primary = c[7];
        onPrimary = c[8];
        primaryContainer = c[9];
        onPrimaryContainer = c[10];
        secondaryContainer = c[11];
        onSecondaryContainer = c[12];
    }

    private int[] values() {
        return new int[]{surface, surfaceLow, surfaceContainer, surfaceHigh, onSurface, onSurfaceVariant, outlineVariant,
                primary, onPrimary, primaryContainer, onPrimaryContainer, secondaryContainer, onSecondaryContainer};
    }

    public static PlayerColors nothingTheme(boolean dark) {
        if (dark) {
            return new PlayerColors(true, new int[]{
                    NothingTheme.COLOR_AMOLED_BLACK,
                    0xFF0A0A0A,
                    0xFF141414,
                    0xFF1E1E1E,
                    NothingTheme.COLOR_PURE_WHITE,
                    NothingTheme.COLOR_TEXT_MUTED,
                    0x33FFFFFF,
                    NothingTheme.COLOR_NOTHING_RED,
                    NothingTheme.COLOR_PURE_WHITE,
                    0xFF141414,
                    NothingTheme.COLOR_PURE_WHITE,
                    0xFF222224,
                    NothingTheme.COLOR_PURE_WHITE
            });
        }
        return new PlayerColors(false, new int[]{
                0xFFF5F5F5,
                0xFFEBEBEB,
                0xFFFFFFFF,
                0xFFE4E4E6,
                0xFF000000,
                0xFF636366,
                0x26000000,
                NothingTheme.COLOR_NOTHING_RED,
                0xFFFFFFFF,
                0xFFFFFFFF,
                0xFF000000,
                0xFFE5E5EA,
                0xFF000000
        });
    }

    public static PlayerColors fromSeed(int seed, boolean dark) {
        if (org.telegram.nothing.security.NothingSecurityConfig.isNothingMd3PlayerStyle()) {
            return nothingTheme(dark);
        }
        int opaque = seed | 0xff000000;
        if (opaque == NothingTheme.COLOR_NOTHING_RED) {
            return nothingTheme(dark);
        }
        // Keep Nothing OS monochrome surfaces, tinting primary accent cleanly with cover seed
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(opaque, hsl);
        hsl[1] = Math.min(0.85f, Math.max(0.35f, hsl[1]));
        hsl[2] = dark ? Math.min(0.62f, Math.max(0.46f, hsl[2])) : Math.min(0.48f, Math.max(0.34f, hsl[2]));
        int accent = hsl[1] < 0.08f ? NothingTheme.COLOR_NOTHING_RED : ColorUtils.HSLToColor(hsl);
        int onAccent = ColorUtils.calculateLuminance(accent) > 0.45 ? 0xFF000000 : 0xFFFFFFFF;
        if (dark) {
            int tintedSurface = ColorUtils.blendARGB(0xFF0A0A0A, accent, 0.06f);
            int cardSurface = ColorUtils.blendARGB(0xFF141414, accent, 0.08f);
            return new PlayerColors(true, new int[]{
                    NothingTheme.COLOR_AMOLED_BLACK,
                    tintedSurface,
                    cardSurface,
                    0xFF1E1E1E,
                    0xFFFFFFFF,
                    0xFF9A9AA0,
                    0x33FFFFFF,
                    accent,
                    onAccent,
                    cardSurface,
                    0xFFFFFFFF,
                    0xFF232326,
                    0xFFFFFFFF
            });
        }
        int lightCard = ColorUtils.blendARGB(0xFFFFFFFF, accent, 0.04f);
        return new PlayerColors(false, new int[]{
                0xFFF4F4F6,
                0xFFEAEAEF,
                lightCard,
                0xFFE2E2E7,
                0xFF000000,
                0xFF5E5E63,
                0x26000000,
                accent,
                onAccent,
                lightCard,
                0xFF000000,
                0xFFE4E4E8,
                0xFF000000
        });
    }

    public static PlayerColors lerp(PlayerColors a, PlayerColors b, float t) {
        if (t <= 0f) {
            return a;
        }
        if (t >= 1f) {
            return b;
        }
        int[] from = a.values();
        int[] to = b.values();
        int[] out = new int[from.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = ColorUtils.blendARGB(from[i], to[i], t);
        }
        return new PlayerColors(b.dark, out);
    }

    public static Bitmap sample(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
            return null;
        }
        try {
            Bitmap source = bitmap;
            if (Build.VERSION.SDK_INT >= 26 && bitmap.getConfig() == Bitmap.Config.HARDWARE) {
                source = bitmap.copy(Bitmap.Config.ARGB_8888, false);
                if (source == null) {
                    return null;
                }
            }
            int w = source.getWidth();
            int h = source.getHeight();
            float k = Math.min(1f, 112f / Math.max(w, h));
            int sw = Math.max(1, Math.round(w * k));
            int sh = Math.max(1, Math.round(h * k));
            Bitmap small = Bitmap.createScaledBitmap(source, sw, sh, true);
            if (small == source) {
                small = source.copy(Bitmap.Config.ARGB_8888, false);
            }
            return small;
        } catch (Throwable e) {
            return null;
        }
    }

    public static int seedFromSample(Bitmap small, int fallback) {
        if (small == null) {
            return fallback;
        }
        try {
            int w = small.getWidth();
            int h = small.getHeight();
            int[] pixels = new int[w * h];
            small.getPixels(pixels, 0, w, 0, 0, w, h);
            Map<Integer, Integer> quantized = QuantizerCelebi.quantize(pixels, 128);
            List<Integer> ranked = Score.score(quantized, 1, fallback, true);
            return ranked.isEmpty() ? fallback : ranked.get(0);
        } catch (Throwable e) {
            return fallback;
        }
    }

    public static boolean isDark(Theme.ResourcesProvider resourcesProvider) {
        return ColorUtils.calculateLuminance(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) < 0.5;
    }

    public static int noCoverSeed(Theme.ResourcesProvider resourcesProvider) {
        return NothingTheme.COLOR_NOTHING_RED;
    }

    public static int fallbackSeed(Theme.ResourcesProvider resourcesProvider) {
        return NothingTheme.COLOR_NOTHING_RED;
    }

    public boolean lightStatusBar() {
        return ColorUtils.calculateLuminance(surface) > 0.5;
    }

    public int scrim() {
        return dark ? 0x8c000000 : 0x52000000;
    }

    public int shadow() {
        return dark ? 0xff000000 : ColorUtils.blendARGB(primary, Color.BLACK, 0.4f);
    }

    public int ripple() {
        return ColorUtils.setAlphaComponent(onSurface, 0x1f);
    }

    public Theme.ResourcesProvider provider(Theme.ResourcesProvider base) {
        return new Theme.ResourcesProvider() {
            @Override
            public int getColor(int key) {
                if (key == Theme.key_actionBarDefaultSubmenuBackground || key == Theme.key_dialogBackground) {
                    return surfaceContainer;
                } else if (key == Theme.key_actionBarDefaultSubmenuItem || key == Theme.key_dialogTextBlack
                        || key == Theme.key_windowBackgroundWhiteBlackText) {
                    return onSurface;
                } else if (key == Theme.key_actionBarDefaultSubmenuItemIcon || key == Theme.key_dialogTextGray2
                        || key == Theme.key_windowBackgroundWhiteGrayText) {
                    return onSurfaceVariant;
                } else if (key == Theme.key_actionBarDefaultSubmenuSeparator || key == Theme.key_windowBackgroundGray) {
                    return surfaceLow;
                } else if (key == Theme.key_dialogButtonSelector || key == Theme.key_listSelector) {
                    return ripple();
                } else if (key == Theme.key_windowBackgroundWhite) {
                    return surface;
                } else if (key == Theme.key_featuredStickers_addButton || key == Theme.key_windowBackgroundWhiteBlueText) {
                    return primary;
                }
                return Theme.getColor(key, base);
            }

            @Override
            public boolean isDark() {
                return dark;
            }
        };
    }
}
