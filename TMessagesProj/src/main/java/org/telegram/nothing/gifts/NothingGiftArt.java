package org.telegram.nothing.gifts;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Cached Bitmap loader for NothingGram gift artworks.
 * Reuses bundled high-DPI transparent PNGs with zero per-frame decoding.
 */
public final class NothingGiftArt {

    private static final ConcurrentHashMap<String, Bitmap> CACHE = new ConcurrentHashMap<>();

    private NothingGiftArt() {}

    public static Bitmap getBitmap(String giftType) {
        if (giftType == null) giftType = NothingGift.TYPE_DEATH_GIRL;
        Bitmap cached = CACHE.get(giftType);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) return null;

        int resId = resolveResId(giftType);
        if (resId == 0) return null;

        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            opts.inScaled = false;
            Bitmap decoded = BitmapFactory.decodeResource(ctx.getResources(), resId, opts);
            if (decoded != null) {
                int maxDim = 512;
                int w = decoded.getWidth();
                int h = decoded.getHeight();
                if (w > maxDim || h > maxDim) {
                    float scale = maxDim / (float) Math.max(w, h);
                    Bitmap scaled = Bitmap.createScaledBitmap(
                            decoded,
                            Math.max(1, Math.round(w * scale)),
                            Math.max(1, Math.round(h * scale)),
                            true
                    );
                    if (scaled != decoded) {
                        decoded.recycle();
                        decoded = scaled;
                    }
                }
                CACHE.put(giftType, decoded);
            }
            return decoded;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static int resolveResId(String giftType) {
        if (NothingGift.TYPE_YES_MEME.equals(giftType)) {
            return R.drawable.ng_gift_yes;
        }
        if (NothingGift.TYPE_LARP_AWARD.equals(giftType)) {
            return R.drawable.ng_gift_larp_award;
        }
        if (NothingGift.TYPE_SANTA_DEATH_GIRL.equals(giftType)) {
            return R.drawable.ng_gift_santa_death_girl;
        }
        if (NothingGift.TYPE_SANTA_KAKTUS.equals(giftType)) {
            return R.drawable.ng_gift_santa_kaktus;
        }
        return R.drawable.img_death_palette_girl;
    }
}
