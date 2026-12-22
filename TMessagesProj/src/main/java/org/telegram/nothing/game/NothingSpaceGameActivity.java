package org.telegram.nothing.game;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

/**
 * NothingGram 10-tap Easter Egg — Retro Space Shooter powered by native C++ simulation
 * (TMessagesProj/jni/nothing_visuals.cpp) with Nothing OS AMOLED dot-matrix visuals,
 * waves, boss encounters, power-ups, and bundled OGG retro SFX.
 */
public class NothingSpaceGameActivity extends BaseFragment {

    private static final String PREFS_NAME = "nothing_space_game";
    private static final String KEY_HIGH_SCORE = "high_score";

    private static native long nativeCreateGame(float width, float height);
    private static native void nativeDestroyGame(long ptr);
    private static native void nativeResetGame(long ptr, float width, float height);
    private static native void nativeSetTarget(long ptr, float tx, float ty);
    private static native int nativeStepAndPack(long ptr, float dt, boolean firing, int[] outMeta, float[] outEntities);

    private SpaceGameView gameView;
    private SoundPool soundPool;
    private int sfxShoot;
    private int sfxExplode;
    private int sfxPowerup;
    private int sfxHurt;
    private int sfxWave;
    private int sfxOi;
    private int highScore;
    private boolean paused;

    @Override
    public boolean isSwipeBackEnabled(MotionEvent event) {
        return false;
    }

    @Override
    public View createView(Context context) {
        actionBar.setVisibility(View.GONE);
        actionBar.setCastShadows(false);

        SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        highScore = prefs.getInt(KEY_HIGH_SCORE, 0);
        initSounds(context);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Color.BLACK);

        gameView = new SpaceGameView(context);
        root.addView(gameView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // Subtle close button at top-right
        TextView closeBtn = new TextView(context);
        closeBtn.setText("×");
        closeBtn.setTextColor(0xFFFFFFFF);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        closeBtn.setTypeface(NothingTheme.getNdotFont());
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(NothingBridgeDrawable.pill(0x551A1A1E, 0x33FFFFFF));
        closeBtn.setOnClickListener(v -> finishFragment());
        root.addView(closeBtn, LayoutHelper.createFrame(38, 38, Gravity.TOP | Gravity.RIGHT, 0, Math.max(12, AndroidUtilities.statusBarHeight / (int) Math.max(1f, AndroidUtilities.density) + 6), 14, 0));

        fragmentView = root;
        return fragmentView;
    }

    private void initSounds(Context context) {
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            soundPool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build();
            sfxShoot = soundPool.load(context, R.raw.nothing_sound_tick, 1);
            sfxExplode = soundPool.load(context, R.raw.nothing_sound_sharp, 1);
            sfxPowerup = soundPool.load(context, R.raw.nothing_sound_woo, 1);
            sfxHurt = soundPool.load(context, R.raw.nothing_sound_nope, 1);
            sfxWave = soundPool.load(context, R.raw.nothing_sound_cuckoo, 1);
            sfxOi = soundPool.load(context, R.raw.nothing_sound_oi, 1);
        } catch (Throwable ignored) {
            soundPool = null;
        }
    }

    private void playSfx(int id, float volume, float rate) {
        if (soundPool == null || id == 0 || paused) return;
        try {
            soundPool.play(id, volume, volume, 1, 0, rate);
        } catch (Throwable ignored) {}
    }

    public static void playOiPeep(Context context) {
        try {
            android.media.MediaPlayer mp = android.media.MediaPlayer.create(context, R.raw.nothing_sound_oi);
            if (mp != null) {
                mp.setVolume(0.75f, 0.75f);
                mp.setOnCompletionListener(android.media.MediaPlayer::release);
                mp.start();
            }
        } catch (Throwable ignored) {}
    }

    private void saveHighScore(int score) {
        if (score > highScore) {
            highScore = score;
            ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_HIGH_SCORE, highScore).apply();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        paused = false;
        if (gameView != null) {
            gameView.lastFrameMs = 0L;
            gameView.postInvalidateOnAnimation();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        paused = true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (gameView != null) {
            gameView.releaseNative();
        }
        if (soundPool != null) {
            try {
                soundPool.release();
            } catch (Throwable ignored) {}
            soundPool = null;
        }
    }

    private static final class NothingBridgeDrawable {
        static android.graphics.drawable.GradientDrawable pill(int fill, int stroke) {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            gd.setCornerRadius(dp(19));
            gd.setColor(fill);
            gd.setStroke(dp(1), stroke);
            return gd;
        }
    }

    private final class SpaceGameView extends View {
        private long nativePtr;
        private boolean nativeReady;
        private long lastFrameMs;
        private float lastShootSfxMs;
        private final int[] meta = new int[14];
        private final float[] entities = new float[2048];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subHudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shipPath = new Path();
        private final RectF rect = new RectF();
        private final RectF retryRect = new RectF();
        private final RectF exitRect = new RectF();
        private boolean isGameOver;
        private int lastScore;
        private int lastWave = 1;
        private int lastHp = 3;
        private int lastCombo = 1;

        SpaceGameView(Context context) {
            super(context);
            hudPaint.setTypeface(NothingTheme.getNdotFont());
            hudPaint.setColor(Color.WHITE);
            hudPaint.setTextSize(dp(16));

            subHudPaint.setTypeface(NothingTheme.getNdotFont());
            subHudPaint.setColor(0xFF8E8E93);
            subHudPaint.setTextSize(dp(11));
        }

        private void ensureNative(int w, int h) {
            if (nativePtr != 0 || w <= 0 || h <= 0) return;
            try {
                nativePtr = nativeCreateGame(w, h);
                nativeReady = nativePtr != 0;
            } catch (Throwable ignored) {
                nativePtr = 0;
                nativeReady = false;
            }
        }

        void releaseNative() {
            long p = nativePtr;
            nativePtr = 0;
            if (p != 0) {
                try {
                    nativeDestroyGame(p);
                } catch (Throwable ignored) {}
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (nativePtr == 0) {
                ensureNative(w, h);
            } else {
                nativeResetGame(nativePtr, w, h);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX();
            float y = event.getY();
            int action = event.getActionMasked();

            if (isGameOver && action == MotionEvent.ACTION_DOWN) {
                if (retryRect.contains(x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    if (nativePtr != 0) {
                        nativeResetGame(nativePtr, getWidth(), getHeight());
                    }
                    isGameOver = false;
                    playSfx(sfxOi, 0.45f, 1.05f);
                    invalidate();
                    return true;
                }
                if (exitRect.contains(x, y)) {
                    finishFragment();
                    return true;
                }
                return true;
            }

            if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) && nativePtr != 0) {
                // Slightly offset finger up so thumb never hides the spaceship
                nativeSetTarget(nativePtr, x, y - dp(44));
                return true;
            }
            return true;
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            canvas.drawColor(Color.BLACK);

            ensureNative(w, h);
            if (!nativeReady || nativePtr == 0) {
                hudPaint.setTextAlign(Paint.Align.CENTER);
                hudPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
                canvas.drawText(NothingLocale.tr("Native game module pending rebuild", "Игровой модуль ждёт пересборки"), w / 2f, h / 2f, hudPaint);
                hudPaint.setTextAlign(Paint.Align.LEFT);
                return;
            }

            long now = SystemClock.uptimeMillis();
            float dt = (lastFrameMs == 0L || paused) ? 0.016f : Math.min(0.045f, Math.max(0.004f, (now - lastFrameMs) / 1000f));
            lastFrameMs = now;

            if (!paused) {
                nativeStepAndPack(nativePtr, dt, true, meta, entities);
            }

            int score = meta[0];
            int hp = meta[1];
            int wave = meta[2];
            int combo = meta[3];
            isGameOver = meta[4] == 1;
            int events = meta[5];
            int starCount = meta[6];
            int enemyCount = meta[7];
            int bulletCount = meta[8];
            int powerCount = meta[9];
            int sparkCount = meta[10];
            int shieldCs = meta[11];
            int rapidCs = meta[12];
            int spreadCs = meta[13];

            lastScore = score;
            lastHp = hp;
            lastWave = wave;
            lastCombo = combo;
            if (score > highScore) {
                saveHighScore(score);
            }

            if ((events & 1) != 0 && now - lastShootSfxMs > 120f) {
                lastShootSfxMs = now;
                playSfx(sfxShoot, 0.14f, 1.15f);
            }
            if ((events & 4) != 0) playSfx(sfxExplode, 0.32f, 0.9f);
            if ((events & 8) != 0) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                playSfx(sfxPowerup, 0.45f, 1.0f);
            }
            if ((events & 16) != 0) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                playSfx(sfxHurt, 0.55f, 0.9f);
            }
            if ((events & 32) != 0) playSfx(sfxWave, 0.45f, 1.0f);

            float playerX = entities[0];
            float playerY = entities[1];
            float tilt = entities[2];
            float shakeX = entities[3];
            float shakeY = entities[4];
            float invulnAlpha = entities[5];
            float slowActive = entities[6];
            float bossWarn = entities[7];

            canvas.save();
            canvas.translate(shakeX, shakeY);

            // Subtle Nothing dot-matrix background grid
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(slowActive > 0.5f ? 0x22D71921 : 0x16FFFFFF);
            int step = dp(28);
            for (int gx = step / 2; gx < w; gx += step) {
                for (int gy = step / 2; gy < h; gy += step) {
                    canvas.drawCircle(gx, gy, dp(0.9f), paint);
                }
            }

            int idx = 8;
            // Stars
            for (int i = 0; i < starCount && idx + 3 < entities.length; i++, idx += 4) {
                float sx = entities[idx];
                float sy = entities[idx + 1];
                float ss = entities[idx + 2];
                float sa = entities[idx + 3];
                paint.setColor(Color.WHITE);
                paint.setAlpha((int) (255 * sa));
                canvas.drawCircle(sx, sy, ss, paint);
            }
            paint.setAlpha(255);

            // Enemies
            for (int i = 0; i < enemyCount && idx + 5 < entities.length; i++, idx += 6) {
                float ex = entities[idx];
                float ey = entities[idx + 1];
                float er = entities[idx + 2];
                int kind = (int) entities[idx + 3];
                float hpRatio = entities[idx + 4];
                float rot = entities[idx + 5];

                canvas.save();
                canvas.translate(ex, ey);
                canvas.rotate((float) Math.toDegrees(rot));
                if (kind == 0) {
                    // Asteroid (crisp monochrome hexagon)
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(2));
                    paint.setColor(0xFFB8B8C0);
                    shipPath.rewind();
                    for (int k = 0; k < 7; k++) {
                        double a = (k / 7.0) * Math.PI * 2.0;
                        float rr = er * (k % 2 == 0 ? 1.0f : 0.78f);
                        float px = (float) Math.cos(a) * rr;
                        float py = (float) Math.sin(a) * rr;
                        if (k == 0) shipPath.moveTo(px, py);
                        else shipPath.lineTo(px, py);
                    }
                    shipPath.close();
                    canvas.drawPath(shipPath, paint);
                } else if (kind == 3) {
                    // Boss mothership
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF1A0709);
                    shipPath.rewind();
                    shipPath.moveTo(0, er * 0.78f);
                    shipPath.lineTo(-er, -er * 0.25f);
                    shipPath.lineTo(-er * 0.62f, -er * 0.75f);
                    shipPath.lineTo(er * 0.62f, -er * 0.75f);
                    shipPath.lineTo(er, -er * 0.25f);
                    shipPath.close();
                    canvas.drawPath(shipPath, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(2.5f));
                    paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                    canvas.drawPath(shipPath, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(0, 0, er * 0.24f, paint);
                    // Boss HP bar
                    paint.setColor(0x55FFFFFF);
                    rect.set(-er * 0.8f, -er * 1.05f, er * 0.8f, -er * 1.05f + dp(5));
                    canvas.drawRoundRect(rect, dp(3), dp(3), paint);
                    paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                    rect.right = rect.left + (er * 1.6f) * hpRatio;
                    canvas.drawRoundRect(rect, dp(3), dp(3), paint);
                } else {
                    // Drone / Interceptor
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(kind == 2 ? NothingTheme.COLOR_NOTHING_RED : 0xFF261013);
                    shipPath.rewind();
                    shipPath.moveTo(0, er * 0.9f);
                    shipPath.lineTo(-er * 0.85f, -er * 0.65f);
                    shipPath.lineTo(0, -er * 0.28f);
                    shipPath.lineTo(er * 0.85f, -er * 0.65f);
                    shipPath.close();
                    canvas.drawPath(shipPath, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(1.8f));
                    paint.setColor(kind == 2 ? 0xFFFFFFFF : NothingTheme.COLOR_NOTHING_RED);
                    canvas.drawPath(shipPath, paint);
                }
                canvas.restore();
            }

            // Bullets
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < bulletCount && idx + 2 < entities.length; i++, idx += 3) {
                float bx = entities[idx];
                float by = entities[idx + 1];
                boolean friendly = entities[idx + 2] > 0.5f;
                if (friendly) {
                    paint.setColor(Color.WHITE);
                    rect.set(bx - dp(2.0f), by - dp(10), bx + dp(2.0f), by + dp(6));
                    canvas.drawRoundRect(rect, dp(2), dp(2), paint);
                } else {
                    paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                    canvas.drawCircle(bx, by, dp(5.2f), paint);
                    paint.setColor(Color.WHITE);
                    canvas.drawCircle(bx, by, dp(2.0f), paint);
                }
            }

            // Power-ups
            subHudPaint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < powerCount && idx + 2 < entities.length; i++, idx += 3) {
                float px = entities[idx];
                float py = entities[idx + 1];
                int kind = (int) entities[idx + 2];
                String sym = kind == 0 ? "R" : (kind == 1 ? "3" : (kind == 2 ? "S" : (kind == 3 ? "+" : "T")));
                int col = kind == 3 ? 0xFF00E676 : (kind == 2 ? 0xFF40C4FF : NothingTheme.COLOR_NOTHING_RED);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor(col);
                canvas.drawCircle(px, py, dp(14), paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(col);
                paint.setAlpha(48);
                canvas.drawCircle(px, py, dp(13), paint);
                paint.setAlpha(255);
                subHudPaint.setColor(Color.WHITE);
                subHudPaint.setTextSize(dp(12));
                canvas.drawText(sym, px, py + dp(4.5f), subHudPaint);
            }
            subHudPaint.setTextAlign(Paint.Align.LEFT);
            subHudPaint.setTextSize(dp(11));

            // Sparks
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < sparkCount && idx + 4 < entities.length; i++, idx += 5) {
                float spx = entities[idx];
                float spy = entities[idx + 1];
                float sps = entities[idx + 2];
                float spa = entities[idx + 3];
                int ck = (int) entities[idx + 4];
                paint.setColor(ck == 1 ? NothingTheme.COLOR_NOTHING_RED : Color.WHITE);
                paint.setAlpha((int) (255 * spa));
                canvas.drawCircle(spx, spy, sps, paint);
            }
            paint.setAlpha(255);

            // Player Ship
            if (!isGameOver) {
                canvas.save();
                canvas.translate(playerX, playerY);
                canvas.rotate(tilt * 14f);
                paint.setAlpha((int) (255 * invulnAlpha));

                // Engine flame
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                float flame = dp(10 + (now % 100) / 16f);
                shipPath.rewind();
                shipPath.moveTo(-dp(6), dp(14));
                shipPath.lineTo(0, dp(14) + flame);
                shipPath.lineTo(dp(6), dp(14));
                shipPath.close();
                canvas.drawPath(shipPath, paint);

                // Ship hull
                float s = dp(20);
                shipPath.rewind();
                shipPath.moveTo(0, -s * 1.15f);
                shipPath.lineTo(-s * 0.9f, s * 0.78f);
                shipPath.lineTo(-s * 0.25f, s * 0.45f);
                shipPath.lineTo(0, s * 0.72f);
                shipPath.lineTo(s * 0.25f, s * 0.45f);
                shipPath.lineTo(s * 0.9f, s * 0.78f);
                shipPath.close();
                paint.setColor(Color.WHITE);
                canvas.drawPath(shipPath, paint);

                // Cockpit red dot
                paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                canvas.drawCircle(0, -s * 0.1f, dp(3.8f), paint);

                // Active shield halo
                if (shieldCs > 0) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(2));
                    paint.setColor(0xFF40C4FF);
                    paint.setAlpha(180);
                    canvas.drawCircle(0, 0, dp(29), paint);
                }
                paint.setAlpha(255);
                canvas.restore();
            }

            canvas.restore();

            // Boss warning banner
            if (bossWarn > 0f && !isGameOver) {
                hudPaint.setTextAlign(Paint.Align.CENTER);
                hudPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
                hudPaint.setTextSize(dp(20));
                hudPaint.setAlpha((int) (255 * Math.min(1f, bossWarn)));
                canvas.drawText(NothingLocale.tr("WARNING: BOSS", "ВНИМАНИЕ: БОСС"), w / 2f, h * 0.28f, hudPaint);
                hudPaint.setAlpha(255);
                hudPaint.setTextAlign(Paint.Align.LEFT);
            }

            // Minimal Nothing OS HUD
            int topPad = AndroidUtilities.statusBarHeight + dp(14);
            hudPaint.setColor(Color.WHITE);
            hudPaint.setTextSize(dp(18));
            hudPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(String.format(java.util.Locale.US, "%06d", lastScore), dp(18), topPad + dp(14), hudPaint);
            subHudPaint.setColor(0xFF8E8E93);
            canvas.drawText("BEST " + String.format(java.util.Locale.US, "%06d", highScore) + " · W" + lastWave + (lastCombo > 1 ? " · x" + lastCombo : ""), dp(18), topPad + dp(30), subHudPaint);

            // HP dots
            for (int i = 0; i < 5; i++) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(i < lastHp ? NothingTheme.COLOR_NOTHING_RED : 0x33FFFFFF);
                canvas.drawCircle(dp(23) + i * dp(14), topPad + dp(44), dp(4.2f), paint);
            }

            // Buff indicator strip
            StringBuilder buffs = new StringBuilder();
            if (shieldCs > 0) buffs.append("SHIELD ").append(String.format(java.util.Locale.US, "%.1fs  ", shieldCs / 100f));
            if (rapidCs > 0) buffs.append("RAPID ").append(String.format(java.util.Locale.US, "%.1fs  ", rapidCs / 100f));
            if (spreadCs > 0) buffs.append("SPREAD ").append(String.format(java.util.Locale.US, "%.1fs", spreadCs / 100f));
            if (buffs.length() > 0) {
                subHudPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
                canvas.drawText(buffs.toString().trim(), dp(18), topPad + dp(62), subHudPaint);
            }

            // Game Over overlay
            if (isGameOver) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xBB000000);
                canvas.drawRect(0, 0, w, h, paint);

                hudPaint.setTextAlign(Paint.Align.CENTER);
                hudPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
                hudPaint.setTextSize(dp(28));
                canvas.drawText("GAME OVER", w / 2f, h * 0.40f, hudPaint);

                hudPaint.setColor(Color.WHITE);
                hudPaint.setTextSize(dp(18));
                canvas.drawText(NothingLocale.tr("Score: ", "Счёт: ") + lastScore, w / 2f, h * 0.455f, hudPaint);

                subHudPaint.setTextAlign(Paint.Align.CENTER);
                subHudPaint.setColor(0xFF9E9EA8);
                subHudPaint.setTextSize(dp(13));
                canvas.drawText(NothingLocale.tr("Best: ", "Рекорд: ") + highScore + " · " + NothingLocale.tr("Wave ", "Волна ") + lastWave, w / 2f, h * 0.49f, subHudPaint);

                float bw = dp(170);
                float bh = dp(46);
                retryRect.set(w / 2f - bw / 2f, h * 0.54f, w / 2f + bw / 2f, h * 0.54f + bh);
                paint.setColor(NothingTheme.COLOR_NOTHING_RED);
                canvas.drawRoundRect(retryRect, dp(23), dp(23), paint);
                hudPaint.setColor(Color.WHITE);
                hudPaint.setTextSize(dp(15));
                canvas.drawText(NothingLocale.tr("PLAY AGAIN", "ЕЩЁ РАЗ"), w / 2f, retryRect.centerY() + dp(5), hudPaint);

                exitRect.set(w / 2f - bw / 2f, retryRect.bottom + dp(14), w / 2f + bw / 2f, retryRect.bottom + dp(14) + bh);
                paint.setColor(0xFF1C1C1E);
                canvas.drawRoundRect(exitRect, dp(23), dp(23), paint);
                canvas.drawText(NothingLocale.tr("EXIT", "ВЫХОД"), w / 2f, exitRect.centerY() + dp(5), hudPaint);

                hudPaint.setTextAlign(Paint.Align.LEFT);
                subHudPaint.setTextAlign(Paint.Align.LEFT);
            }

            if (!paused) {
                postInvalidateOnAnimation();
            }
        }
    }
}
