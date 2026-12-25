package org.telegram.nothing.gifts;

import android.graphics.Bitmap;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.os.SystemClock;

import java.util.List;

/**
 * True 3D perspective + volumetric Gaussian-bokeh comet & optical micro-glint renderer.
 *
 * Key upgrades over flat canvas shapes:
 *  - Pre-rendered true Gaussian bloom sprites (exp(-r^2/sigma^2)) composited with ADD blending
 *    for silky volumetric glow trails with zero hard circle edges.
 *  - Pre-rendered ultra-thin optical lens-glint sparkle sprites rising upward with gentle curl
 *    turbulence and organic twinkle behind each flying gift.
 *  - True 3D sphere projection with perspective divide (fov / (fov + z)) + android.graphics.Camera
 *    3D rotation banking each gift smoothly into its orbital velocity vector.
 *  - Supports up to 2 simultaneous gifts on interlocking counter-precessing 3D orbits.
 *  - Zero per-frame heap allocations.
 */
public final class NothingGiftOrbitRenderer {

    private static final int TRAIL_STEPS = 26;
    private static final float TRAIL_DT = 0.019f;
    private static final float FOV = 3.2f;

    private static final Paint BMP_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint ADD_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint SMOKE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint PATTERN_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATTERN_PATH = new Path();
    private static final Camera CAMERA = new Camera();
    private static final Matrix CAM_MATRIX = new Matrix();
    private static final RectF TMP_RECT = new RectF();

    private static final float[] POS_CUR = new float[4];  // sx, sy, nz (-1..1), perspScale
    private static final float[] POS_NEXT = new float[4]; // for 3D velocity banking
    private static final float[] POS_TRAIL = new float[4];

    private static final class HitRecord {
        long userId;
        NothingGift gift;
        float cx;
        float cy;
        float radius;
        boolean front;
        long timeMs;
    }

    private static final int MAX_HIT_RECORDS = 32;
    private static final HitRecord[] HIT_RECORDS = new HitRecord[MAX_HIT_RECORDS];
    private static int hitWriteIdx = 0;

    static {
        for (int i = 0; i < MAX_HIT_RECORDS; i++) {
            HIT_RECORDS[i] = new HitRecord();
        }
    }

    private static void recordHit(long userId, NothingGift gift, float cx, float cy, float radius, boolean front) {
        if (userId <= 0 || gift == null) return;
        long now = SystemClock.uptimeMillis();
        // Update existing slot for same (userId, gift.id) if recent
        for (int i = 0; i < MAX_HIT_RECORDS; i++) {
            HitRecord r = HIT_RECORDS[i];
            if (r.userId == userId && r.gift != null && r.gift.id == gift.id) {
                r.gift = gift;
                r.cx = cx;
                r.cy = cy;
                r.radius = radius;
                r.front = front;
                r.timeMs = now;
                return;
            }
        }
        HitRecord r = HIT_RECORDS[hitWriteIdx];
        hitWriteIdx = (hitWriteIdx + 1) % MAX_HIT_RECORDS;
        r.userId = userId;
        r.gift = gift;
        r.cx = cx;
        r.cy = cy;
        r.radius = radius;
        r.front = front;
        r.timeMs = now;
    }

    /** Returns the orbiting gift under screen-local (x, y) drawn recently for userId, or null. */
    public static NothingGift hitTest(long userId, float x, float y, float slopPx) {
        if (userId <= 0) return null;
        long now = SystemClock.uptimeMillis();
        NothingGift best = null;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < MAX_HIT_RECORDS; i++) {
            HitRecord r = HIT_RECORDS[i];
            if (r.userId != userId || r.gift == null || now - r.timeMs > 1200L) continue;
            float dx = x - r.cx;
            float dy = y - r.cy;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            float maxR = r.radius + slopPx;
            if (dist <= maxR) {
                // Prefer front-pass gifts if overlapping
                float score = dist - (r.front ? 12f : 0f);
                if (score < bestScore) {
                    bestScore = score;
                    best = r.gift;
                }
            }
        }
        return best;
    }

    // Pre-rendered Gaussian bloom & optical glint sprites (lazy init once)
    private static Bitmap BLOOM_RED;
    private static Bitmap BLOOM_GOLD;
    private static Bitmap BLOOM_SILVER;
    private static Bitmap BLOOM_BLACK_SMOKE;
    private static Bitmap BLOOM_BLACK_RIM;
    private static Bitmap GLINT_RED;
    private static Bitmap GLINT_GOLD;
    private static Bitmap GLINT_SILVER;
    private static Bitmap GLINT_BLACK;
    private static volatile boolean spritesReady = false;

    static {
        ADD_PAINT.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
    }

    private NothingGiftOrbitRenderer() {}

    private static void ensureSprites() {
        if (spritesReady) return;
        spritesReady = true;
        BLOOM_RED = buildGaussianSprite(72, 0xFFD71921, 0xFFFF525C, 3.8f, 12.0f, 0.90f);
        BLOOM_GOLD = buildGaussianSprite(72, 0xFFE59800, 0xFFFFE484, 3.8f, 12.0f, 0.90f);
        BLOOM_SILVER = buildGaussianSprite(72, 0xFF8FA7C7, 0xFFFFFFFF, 3.8f, 12.0f, 0.85f);
        // Black glow uses velvety dark smoke base + subtle cool platinum/ember rim shimmer (NO flat gray circle!)
        BLOOM_BLACK_SMOKE = buildGaussianSprite(72, 0xFF040407, 0xFF14151B, 3.2f, 8.0f, 0.95f);
        BLOOM_BLACK_RIM = buildGaussianSprite(72, 0xFF6E778C, 0xFFDCE2EE, 5.2f, 16.0f, 0.42f);

        GLINT_RED = buildOpticalGlintSprite(48, 0xFFFFD8DB, 0xFFFF424E);
        GLINT_GOLD = buildOpticalGlintSprite(48, 0xFFFFF8D6, 0xFFFFC126);
        GLINT_SILVER = buildOpticalGlintSprite(48, 0xFFFFFFFF, 0xFFB0C6E2);
        GLINT_BLACK = buildOpticalGlintSprite(48, 0xFFFFFFFF, 0xFF9EA8C0);
    }

    /** Generates a smooth true Gaussian radial bloom bitmap (no hard edges anywhere). */
    private static Bitmap buildGaussianSprite(int size, int outerColor, int coreColor, float outerK, float coreK, float peakAlpha) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[size * size];
        float half = (size - 1) * 0.5f;
        int oR = Color.red(outerColor), oG = Color.green(outerColor), oB = Color.blue(outerColor);
        int cR = Color.red(coreColor), cG = Color.green(coreColor), cB = Color.blue(coreColor);
        for (int y = 0; y < size; y++) {
            float dy = (y - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x - half) / half;
                float r2 = dx * dx + dy * dy;
                if (r2 >= 1f) continue;
                float edgeFade = (1f - r2);
                edgeFade *= edgeFade;
                float outer = (float) Math.exp(-outerK * r2) * edgeFade;
                float core = (float) Math.exp(-coreK * r2) * edgeFade;
                float alpha = Math.min(1f, (outer * 0.72f + core * 0.55f) * peakAlpha);
                float mix = Math.min(1f, core / (outer + core + 0.001f));
                int r = (int) (oR + (cR - oR) * mix);
                int g = (int) (oG + (cG - oG) * mix);
                int b = (int) (oB + (cB - oB) * mix);
                int a = (int) (alpha * 255f);
                pixels[y * size + x] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size);
        return bmp;
    }

    /** Generates a fine optical anamorphic micro-glint sprite (razor-thin cross rays + soft core). */
    private static Bitmap buildOpticalGlintSprite(int size, int coreColor, int tintColor) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[size * size];
        float half = (size - 1) * 0.5f;
        int cR = Color.red(coreColor), cG = Color.green(coreColor), cB = Color.blue(coreColor);
        int tR = Color.red(tintColor), tG = Color.green(tintColor), tB = Color.blue(tintColor);
        for (int y = 0; y < size; y++) {
            float dy = (y - half) / half;
            float ay = Math.abs(dy);
            for (int x = 0; x < size; x++) {
                float dx = (x - half) / half;
                float ax = Math.abs(dx);
                float r2 = dx * dx + dy * dy;
                if (r2 >= 1f) continue;
                float fall = (1f - r2);
                float core = (float) Math.exp(-26.0 * r2);
                float rayH = (float) Math.exp(-160.0 * ay * ay) * (float) Math.exp(-3.5 * ax);
                float rayV = (float) Math.exp(-160.0 * ax * ax) * (float) Math.exp(-3.5 * ay);
                float val = Math.min(1f, (core * 1.1f + (rayH + rayV) * 0.65f) * fall);
                if (val <= 0.01f) continue;
                float mix = Math.min(1f, core * 1.2f);
                int r = (int) (tR + (cR - tR) * mix);
                int g = (int) (tG + (cG - tG) * mix);
                int b = (int) (tB + (cB - tB) * mix);
                int a = (int) (val * 255f);
                pixels[y * size + x] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size);
        return bmp;
    }

    private static Bitmap bloomFor(String glow) {
        switch (NothingGift.normalizeGlow(glow)) {
            case NothingGift.GLOW_GOLD:
                return BLOOM_GOLD;
            case NothingGift.GLOW_SILVER:
                return BLOOM_SILVER;
            case NothingGift.GLOW_BLACK:
                return BLOOM_BLACK_SMOKE;
            case NothingGift.GLOW_NOTHING_RED:
            default:
                return BLOOM_RED;
        }
    }

    private static Bitmap glintFor(String glow) {
        switch (NothingGift.normalizeGlow(glow)) {
            case NothingGift.GLOW_GOLD:
                return GLINT_GOLD;
            case NothingGift.GLOW_SILVER:
                return GLINT_SILVER;
            case NothingGift.GLOW_BLACK:
                return GLINT_BLACK;
            case NothingGift.GLOW_NOTHING_RED:
            default:
                return GLINT_RED;
        }
    }

    /**
     * Projects a genuine 3D orbital point on a slowly precessing inclined ellipse with
     * perspective divide (fov / (fov + z)).
     */
    private static void project3DPoint(
            float t,
            float cx,
            float cy,
            float r,
            float seed,
            int slot,
            float[] out
    ) {
        // Distinct interlocking 3D orbits generalized for arbitrary slot count (0, 1, 2, 3...)
        float dir = ((slot & 1) == 0) ? 1f : -1f;
        float speed = 1.24f - (slot % 4) * 0.09f;
        float baseTiltX = 0.58f * dir + (slot / 2) * 0.34f * ((slot % 3 == 0) ? 1f : -1f);
        float baseRollZ = -0.46f * dir + (slot % 5) * 0.28f;
        // Golden-angle phase separation keeps multiple gifts nicely spaced
        float phaseOff = slot * 2.399963f;

        float theta = t * speed * dir + seed + phaseOff;
        // Slow 3D nodal precession so the orbit naturally glides top/bottom/diagonal/side-to-side
        float precessY = seed * 0.45f + t * (0.24f - (slot % 3) * 0.05f) * dir + slot * 0.72f;
        float tiltX = baseTiltX + (float) Math.sin(t * 0.33f + seed + slot * 2.1f) * 0.48f;
        float rollZ = baseRollZ + (float) Math.cos(t * 0.27f + seed * 0.7f + slot * 1.4f) * 0.55f;

        float tier = 1.22f + (slot % 4) * 0.08f;
        float orbitR = r * (tier + 0.08f * (float) Math.sin(t * 0.71f + slot * 1.9f));

        // 1. Circle in local XZ plane
        float x = (float) Math.cos(theta) * orbitR;
        float y = (float) Math.sin(theta * 2f + slot) * orbitR * 0.10f; // subtle 3D wave
        float z = (float) Math.sin(theta) * orbitR;

        // 2. Rotate around X axis (inclination)
        float cx1 = (float) Math.cos(tiltX), sx1 = (float) Math.sin(tiltX);
        float y1 = y * cx1 - z * sx1;
        float z1 = y * sx1 + z * cx1;

        // 3. Rotate around Y axis (precession)
        float cy1 = (float) Math.cos(precessY), sy1 = (float) Math.sin(precessY);
        float x2 = x * cy1 + z1 * sy1;
        float z2 = -x * sy1 + z1 * cy1;

        // 4. Rotate around Z axis (diagonal roll)
        float cz1 = (float) Math.cos(rollZ), sz1 = (float) Math.sin(rollZ);
        float x3 = x2 * cz1 - y1 * sz1;
        float y3 = x2 * sz1 + y1 * cz1;

        // 5. Perspective projection
        float nz = z2 / Math.max(1f, orbitR); // approx -1..+1 (+1 = closer to viewer)
        float persp = FOV / Math.max(1.4f, FOV - nz * 0.92f);

        out[0] = cx + x3 * persp;
        out[1] = cy + y3 * persp;
        out[2] = nz;
        out[3] = persp;
    }

    /** Convenience method for drawing up to 2 simultaneous gifts on interlocking 3D orbits. */
    public static boolean drawOrbits(
            Canvas canvas,
            List<NothingGift> gifts,
            float avatarCx,
            float avatarCy,
            float avatarRadius,
            long phaseSeed,
            boolean frontPass
    ) {
        if (gifts == null || gifts.isEmpty() || avatarRadius <= 2f) {
            return false;
        }
        boolean drew = false;
        int n = gifts.size();
        for (int s = 0; s < n; s++) {
            if (drawSingleOrbit(canvas, gifts.get(s), avatarCx, avatarCy, avatarRadius, phaseSeed, s, frontPass)) {
                drew = true;
            }
        }
        return drew;
    }

    /** Single-gift compatibility wrapper. */
    public static boolean drawOrbit(
            Canvas canvas,
            NothingGift gift,
            float avatarCx,
            float avatarCy,
            float avatarRadius,
            long phaseSeed,
            boolean frontPass
    ) {
        return drawSingleOrbit(canvas, gift, avatarCx, avatarCy, avatarRadius, phaseSeed, 0, frontPass);
    }

    private static boolean drawSingleOrbit(
            Canvas canvas,
            NothingGift gift,
            float avatarCx,
            float avatarCy,
            float avatarRadius,
            long phaseSeed,
            int slot,
            boolean frontPass
    ) {
        if (gift == null || avatarRadius <= 2f) return false;
        Bitmap giftBmp = NothingGiftArt.getBitmap(gift.giftType);
        if (giftBmp == null) return false;

        ensureSprites();

        float t = (SystemClock.uptimeMillis() % 600000L) / 1000f;
        float seed = (phaseSeed & 0x3FF) * 0.173f;

        boolean isBlack = NothingGift.GLOW_BLACK.equals(gift.glow);
        Bitmap bloomBmp = bloomFor(gift.glow);
        Bitmap glintBmp = glintFor(gift.glow);
        Paint trailPaint = isBlack ? SMOKE_PAINT : ADD_PAINT;

        float baseSize = Math.max(15f, avatarRadius * 0.54f);

        // 1. Continuous silky volumetric comet wake + rising micro-glints (oldest -> newest)
        for (int i = TRAIL_STEPS; i >= 1; i--) {
            float ageFrac = i / (float) TRAIL_STEPS;
            float life = 1f - ageFrac;
            float ti = t - i * TRAIL_DT;
            project3DPoint(ti, avatarCx, avatarCy, avatarRadius, seed, slot, POS_TRAIL);
            boolean segFront = POS_TRAIL[2] >= 0f;
            if (segFront != frontPass) continue;

            float persp = POS_TRAIL[3];
            // Soft upward buoyant drift like luminous dust rising in zero-g
            float riseY = -ageFrac * baseSize * 0.85f;
            float curlX = (float) Math.sin(ti * 5.8f + i * 1.3f + slot * 2.1f) * ageFrac * baseSize * 0.16f;
            float px = POS_TRAIL[0] + curlX;
            float py = POS_TRAIL[1] + riseY;

            // Volumetric Gaussian bloom stamp along path (overlapping densely for silky ribbon!)
            float bloomR = baseSize * (0.28f + life * 0.62f) * persp;
            int alpha = (int) (Math.pow(life, 1.55) * (isBlack ? 118f : 86f));
            if (alpha > 2) {
                trailPaint.setAlpha(alpha);
                TMP_RECT.set(px - bloomR, py - bloomR, px + bloomR, py + bloomR);
                canvas.drawBitmap(bloomBmp, null, TMP_RECT, trailPaint);
                if (isBlack && (i & 1) == 0) {
                    // Subtle platinum/rim shimmer floating inside the black smoke wake
                    ADD_PAINT.setAlpha((int) (Math.pow(life, 1.8) * 58f));
                    canvas.drawBitmap(BLOOM_BLACK_RIM, null, TMP_RECT, ADD_PAINT);
                }
            }

            // Delicate upward-rising optical micro-glints (half-sparkle stardust!)
            if (i % 2 == 0) {
                float hash = (float) Math.sin(i * 12.9898f + seed * 78.233f + slot * 41.1f);
                float driftX = hash * baseSize * (0.20f + ageFrac * 0.34f);
                float driftY = -ageFrac * baseSize * (0.65f + Math.abs(hash) * 0.72f);
                float twinkle = 0.25f + 0.75f * (float) Math.pow(0.5 + 0.5 * Math.sin(t * 9.5f + i * 2.3f + slot * 1.7f), 2.0);
                int gAlpha = (int) (life * twinkle * 240f);
                if (gAlpha > 10) {
                    float gSize = Math.max(3.5f, baseSize * (0.14f + life * 0.22f) * (0.65f + twinkle * 0.6f) * persp);
                    float gx = POS_TRAIL[0] + driftX;
                    float gy = POS_TRAIL[1] + driftY;
                    ADD_PAINT.setAlpha(gAlpha);
                    TMP_RECT.set(gx - gSize, gy - gSize, gx + gSize, gy + gSize);
                    canvas.drawBitmap(glintBmp, null, TMP_RECT, ADD_PAINT);
                }
            }
        }

        // 2. Head gift with true 3D Camera perspective banking
        project3DPoint(t, avatarCx, avatarCy, avatarRadius, seed, slot, POS_CUR);
        boolean headFront = POS_CUR[2] >= 0f;
        if (headFront == frontPass) {
            project3DPoint(t + 0.04f, avatarCx, avatarCy, avatarRadius, seed, slot, POS_NEXT);
            float vx = POS_NEXT[0] - POS_CUR[0];
            float vy = POS_NEXT[1] - POS_CUR[1];
            float px = POS_CUR[0];
            float py = POS_CUR[1];
            float nz = POS_CUR[2];
            float persp = POS_CUR[3];

            float size = baseSize * (0.78f + (nz + 1f) * 0.20f) * persp;
            float aspect = giftBmp.getWidth() / (float) Math.max(1, giftBmp.getHeight());
            float gw, gh;
            if (aspect >= 1f) {
                gw = size * 1.14f;
                gh = gw / aspect;
            } else {
                gh = size * 1.14f;
                gw = gh * aspect;
            }

            // Soft volumetric Gaussian halo hugging the flying gift
            float hr = Math.max(gw, gh) * 0.92f;
            trailPaint.setAlpha(isBlack ? 155 : 135);
            TMP_RECT.set(px - hr, py - hr, px + hr, py + hr);
            canvas.drawBitmap(bloomBmp, null, TMP_RECT, trailPaint);
            if (isBlack) {
                ADD_PAINT.setAlpha(72);
                canvas.drawBitmap(BLOOM_BLACK_RIM, null, TMP_RECT, ADD_PAINT);
            }

            // Real 3D rotation via android.graphics.Camera (banks into flight direction!)
            float rotY = Math.max(-28f, Math.min(28f, -vx * 2.4f));
            float rotX = Math.max(-20f, Math.min(20f, vy * 1.8f));
            float rotZ = Math.max(-16f, Math.min(16f, vx * 0.85f));
            CAM_MATRIX.reset();
            CAMERA.save();
            CAMERA.setLocation(0f, 0f, -12f);
            CAMERA.rotateX(rotX);
            CAMERA.rotateY(rotY);
            CAMERA.rotateZ(rotZ);
            CAMERA.getMatrix(CAM_MATRIX);
            CAMERA.restore();
            CAM_MATRIX.preTranslate(-gw * 0.5f, -gh * 0.5f);
            CAM_MATRIX.postTranslate(px, py);

            // Background pattern behind the orbiting gift (back arc)
            if (gift.isEchoPattern()) {
                drawOrbitEchoDuplicates(canvas, giftBmp, px, py, size, t, seed, slot, false);
            } else if (!gift.isNoPattern()) {
                drawOrbitPatternSymbols(canvas, gift, px, py, size, t, seed, slot, false);
            }

            BMP_PAINT.setAlpha(headFront ? 255 : 205);
            canvas.save();
            canvas.concat(CAM_MATRIX);
            TMP_RECT.set(0f, 0f, gw, gh);
            canvas.drawBitmap(giftBmp, null, TMP_RECT, BMP_PAINT);
            canvas.restore();
            BMP_PAINT.setAlpha(255);

            recordHit(phaseSeed, gift, px, py, Math.max(gw, gh) * 0.58f, headFront);

            // Background pattern in front of the orbiting gift (front arc)
            if (gift.isEchoPattern()) {
                drawOrbitEchoDuplicates(canvas, giftBmp, px, py, size, t, seed, slot, true);
            } else if (!gift.isNoPattern()) {
                drawOrbitPatternSymbols(canvas, gift, px, py, size, t, seed, slot, true);
            }

            // Crisp optical glint shimmering off the leading corner
            float leadTw = (float) Math.pow(0.5 + 0.5 * Math.sin(t * 7.2f + seed + slot * 3.1f), 1.8);
            float lg = Math.max(5.5f, size * (0.28f + leadTw * 0.22f));
            ADD_PAINT.setAlpha((int) (135 + leadTw * 120));
            float lpx = px + gw * 0.30f;
            float lpy = py - gh * 0.28f;
            TMP_RECT.set(lpx - lg, lpy - lg, lpx + lg, lpy + lg);
            canvas.drawBitmap(glintBmp, null, TMP_RECT, ADD_PAINT);
        }

        ADD_PAINT.setAlpha(255);
        SMOKE_PAINT.setAlpha(255);
        return true;
    }

    /** Mega-rare echo pattern: miniature gift duplicates swirling around the orbiting gift. */
    private static void drawOrbitEchoDuplicates(
            Canvas canvas,
            Bitmap bmp,
            float cx,
            float cy,
            float giftSize,
            float t,
            float seed,
            int slot,
            boolean frontArc
    ) {
        int count = 3;
        float rx = giftSize * 0.86f;
        float ry = giftSize * 0.44f;
        float miniBase = Math.max(6f, giftSize * 0.34f);
        float aspect = bmp.getWidth() / (float) Math.max(1, bmp.getHeight());
        for (int i = 0; i < count; i++) {
            float angle = t * 2.25f + seed + slot * 1.3f + i * (float) (Math.PI * 2.0 / count);
            float sinA = (float) Math.sin(angle);
            boolean isFront = sinA >= 0f;
            if (isFront != frontArc) continue;
            float mx = cx + (float) Math.cos(angle) * rx;
            float my = cy + sinA * ry;
            float depth = 0.65f + (sinA + 1f) * 0.22f;
            float mw, mh;
            if (aspect >= 1f) {
                mw = miniBase * depth * 1.08f;
                mh = mw / aspect;
            } else {
                mh = miniBase * depth * 1.08f;
                mw = mh * aspect;
            }
            BMP_PAINT.setAlpha(isFront ? 232 : 135);
            TMP_RECT.set(mx - mw * 0.5f, my - mh * 0.5f, mx + mw * 0.5f, my + mh * 0.5f);
            canvas.drawBitmap(bmp, null, TMP_RECT, BMP_PAINT);
        }
        BMP_PAINT.setAlpha(255);
    }

    /** Collectible background pattern symbols floating around the orbiting gift (no card bg). */
    private static void drawOrbitPatternSymbols(
            Canvas canvas,
            NothingGift gift,
            float cx,
            float cy,
            float giftSize,
            float t,
            float seed,
            int slot,
            boolean frontArc
    ) {
        int count = 5;
        float rx = giftSize * 0.90f;
        float ry = giftSize * 0.60f;
        float symSize = Math.max(4.5f, giftSize * 0.22f);
        int rimCol = gift.getGlowRimColor();
        boolean isBlack = NothingGift.GLOW_BLACK.equals(gift.glow);
        PATTERN_PAINT.setStyle(Paint.Style.FILL);

        for (int i = 0; i < count; i++) {
            float phase = i * 1.2566f + seed * 0.7f + slot * 1.1f;
            float ang = t * (1.25f + (i % 2) * 0.35f) + phase;
            float sinA = (float) Math.sin(ang);
            boolean isFront = sinA >= 0f;
            if (isFront != frontArc) continue;

            float radScale = 0.85f + (i % 2) * 0.22f + (float) Math.sin(t * 2.4f + phase) * 0.08f;
            float px = cx + (float) Math.cos(ang) * rx * radScale;
            float py = cy + sinA * ry * radScale;
            float twinkle = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.sin(t * 4.5f + phase * 2f));
            int alpha = (int) ((isFront ? 235 : 135) * twinkle);
            int baseCol = (i % 2 == 0 && !isBlack) ? rimCol : (isBlack ? 0xFFDCE2EE : 0xFFFFFFFF);
            PATTERN_PAINT.setColor((baseCol & 0x00FFFFFF) | (alpha << 24));

            canvas.save();
            canvas.translate(px, py);
            String pattern = gift.pattern;
            if (NothingGift.PATTERN_LIGHTNING.equals(pattern)) {
                canvas.rotate(-12f + (float) Math.sin(t * 2.6f + phase) * 16f);
                PATTERN_PATH.reset();
                float s = symSize * 0.92f;
                PATTERN_PATH.moveTo(s * 0.2f, -s);
                PATTERN_PATH.lineTo(-s * 0.48f, s * 0.08f);
                PATTERN_PATH.lineTo(s * 0.05f, s * 0.08f);
                PATTERN_PATH.lineTo(-s * 0.22f, s);
                PATTERN_PATH.lineTo(s * 0.5f, -s * 0.12f);
                PATTERN_PATH.lineTo(-s * 0.04f, -s * 0.12f);
                PATTERN_PATH.close();
                canvas.drawPath(PATTERN_PATH, PATTERN_PAINT);
            } else if (NothingGift.PATTERN_STARS.equals(pattern)) {
                canvas.rotate(t * 42f + i * 28f);
                PATTERN_PATH.reset();
                float s = symSize * 0.88f;
                float k = s * 0.26f;
                PATTERN_PATH.moveTo(0, -s);
                PATTERN_PATH.lineTo(k, -k);
                PATTERN_PATH.lineTo(s, 0);
                PATTERN_PATH.lineTo(k, k);
                PATTERN_PATH.lineTo(0, s);
                PATTERN_PATH.lineTo(-k, k);
                PATTERN_PATH.lineTo(-s, 0);
                PATTERN_PATH.lineTo(-k, -k);
                PATTERN_PATH.close();
                canvas.drawPath(PATTERN_PATH, PATTERN_PAINT);
            } else if (NothingGift.PATTERN_DIAMONDS.equals(pattern)) {
                canvas.rotate(45f + t * 32f + i * 18f);
                float s = symSize * 0.52f;
                canvas.drawRoundRect(-s, -s, s, s, s * 0.22f, s * 0.22f, PATTERN_PAINT);
            } else if (NothingGift.PATTERN_HEARTS.equals(pattern)) {
                float s = symSize * 0.72f;
                PATTERN_PATH.reset();
                PATTERN_PATH.moveTo(0, s * 0.7f);
                PATTERN_PATH.cubicTo(-s * 1.15f, s * 0.05f, -s * 0.9f, -s * 0.95f, 0, -s * 0.22f);
                PATTERN_PATH.cubicTo(s * 0.9f, -s * 0.95f, s * 1.15f, s * 0.05f, 0, s * 0.7f);
                canvas.drawPath(PATTERN_PATH, PATTERN_PAINT);
            } else if (NothingGift.PATTERN_SNOW.equals(pattern)) {
                float s = symSize * 0.70f;
                PATTERN_PAINT.setStyle(Paint.Style.STROKE);
                PATTERN_PAINT.setStrokeWidth(Math.max(1.2f, s * 0.24f));
                PATTERN_PAINT.setStrokeCap(Paint.Cap.ROUND);
                for (int k = 0; k < 3; k++) {
                    canvas.save();
                    canvas.rotate(k * 60f + t * 28f + i * 12f);
                    canvas.drawLine(0, -s, 0, s, PATTERN_PAINT);
                    canvas.restore();
                }
                PATTERN_PAINT.setStyle(Paint.Style.FILL);
            } else {
                canvas.drawCircle(0, 0, symSize * 0.36f, PATTERN_PAINT);
            }
            canvas.restore();
        }
    }
}
