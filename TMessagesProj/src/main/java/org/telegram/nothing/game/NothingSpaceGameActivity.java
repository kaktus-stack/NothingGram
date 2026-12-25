package org.telegram.nothing.game;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.Random;

/**
 * NothingGram 10-tap Easter Egg — Upgraded Roguelike Space Shooter.
 * Features permanent stackable session upgrades, synergy combos, 3 distinct multi-phase bosses,
 * parallax starfield/nebula, shockwaves, orbital drones, homing missiles, and bundled Nothing SFX.
 */
public class NothingSpaceGameActivity extends BaseFragment {

    private static final String PREFS_NAME = "nothing_space_game";
    private static final String KEY_HIGH_SCORE = "high_score";

    private SpaceGameView gameView;
    private SoundPool soundPool;
    private int sfxShoot, sfxExplode, sfxPowerup, sfxHurt, sfxWave, sfxOi;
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

        TextView closeBtn = new TextView(context);
        closeBtn.setText("×");
        closeBtn.setTextColor(0xFFFFFFFF);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        closeBtn.setTypeface(NothingTheme.getNdotFont());
        closeBtn.setGravity(Gravity.CENTER);
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(19));
        gd.setColor(0x661A1A1E);
        gd.setStroke(dp(1), 0x44FFFFFF);
        closeBtn.setBackground(gd);
        closeBtn.setOnClickListener(v -> finishFragment());
        int topDp = Math.max(12, Math.round(AndroidUtilities.statusBarHeight / Math.max(1f, AndroidUtilities.density)) + 6);
        root.addView(closeBtn, LayoutHelper.createFrame(38, 38, Gravity.TOP | Gravity.RIGHT, 0, topDp, 14, 0));

        fragmentView = root;
        return fragmentView;
    }

    private void initSounds(Context context) {
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            soundPool = new SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build();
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
        if (soundPool != null) {
            try { soundPool.release(); } catch (Throwable ignored) {}
            soundPool = null;
        }
    }

    // ---- Upgrade Catalog ----
    private static final int UP_MULTISHOT = 0;
    private static final int UP_RAPID = 1;
    private static final int UP_PIERCE = 2;
    private static final int UP_MISSILES = 3;
    private static final int UP_DRONE = 4;
    private static final int UP_DAMAGE = 5;
    private static final int UP_SHIELD = 6;
    private static final int UP_HULL = 7;
    private static final int UP_MAGNET = 8;
    private static final int UP_COUNT = 9;

    private static final class Star { float x, y, speed, size, alpha; int tint; }
    private static final class Bullet {
        float x, y, vx, vy, r, dmg;
        boolean fromPlayer, homing, piercing;
        int pierceLeft;
        int color;
        float life;
    }
    private static final class Enemy {
        float x, y, vx, vy, r, hp, maxHp, rot, fireTimer, phaseTimer, spawnX;
        int kind; // 0 asteroid, 1 fighter, 2 weaver, 3 kamikaze, 10/11/12 bosses
        int phase;
        float flash;
        float telegraphX, telegraphTimer;
    }
    private static final class Orb { float x, y, vx, vy, r; int kind; /* 0 xp, 1 big xp, 2 heal */ }
    private static final class Spark { float x, y, vx, vy, life, maxLife, size; int color; }
    private static final class Ring { float x, y, r, maxR, life, maxLife; int color; }
    private static final class FloatText { float x, y, vy, life, maxLife; String text; int color; }

    private final class SpaceGameView extends View {
        private final Random rng = new Random();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bigPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final RectF retryRect = new RectF();
        private final RectF exitRect = new RectF();
        private final RectF[] cardRects = {new RectF(), new RectF(), new RectF()};

        private RadialGradient nebula1, nebula2;
        private int w, h;
        private long lastFrameMs;
        private float lastShootSfxMs;

        // Entities
        private final ArrayList<Star> stars = new ArrayList<>();
        private final ArrayList<Bullet> bullets = new ArrayList<>();
        private final ArrayList<Enemy> enemies = new ArrayList<>();
        private final ArrayList<Orb> orbs = new ArrayList<>();
        private final ArrayList<Spark> sparks = new ArrayList<>();
        private final ArrayList<Ring> rings = new ArrayList<>();
        private final ArrayList<FloatText> texts = new ArrayList<>();

        // Player state
        private float px, py, tx, ty, tilt;
        private int hp = 4, maxHp = 4;
        private float shield = 1f, maxShield = 1f, shieldRegenTimer = 0f;
        private float invuln = 0f, shootTimer = 0f, missileTimer = 0f, droneFireTimer = 0f, droneAngle = 0f;

        // Progression & Permanent session upgrades
        private final int[] upgrades = new int[UP_COUNT];
        private boolean synRailFan, synSwarmCore, synNovaAegis, synStarstorm;
        private int score, wave = 1, xp, xpNeed = 14, killsThisWave, waveTarget = 10, level = 1;
        private int combo = 1;
        private float comboTimer = 0f;
        private float bossBannerTimer = 0f;
        private float synergyBannerTimer = 0f;
        private String synergyBannerText = "";
        private String bossBannerText = "";
        private float spawnTimer = 0f;
        private float shakeMag = 0f, hurtFlash = 0f, hitstop = 0f, clock = 0f;
        private boolean bossAlive = false;
        private boolean pickingUpgrade = false;
        private boolean isGameOver = false;
        private final int[] offerIds = new int[3];

        SpaceGameView(Context context) {
            super(context);
            hudPaint.setTypeface(NothingTheme.getNdotFont());
            hudPaint.setColor(Color.WHITE);
            hudPaint.setTextSize(dp(15));

            subPaint.setTypeface(NothingTheme.getNtypeFont());
            subPaint.setColor(0xFFA1A1AA);
            subPaint.setTextSize(dp(11.5f));

            bigPaint.setTypeface(NothingTheme.getNdotFont());
            bigPaint.setColor(Color.WHITE);
            bigPaint.setTextSize(dp(26));
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldw, int oldh) {
            super.onSizeChanged(width, height, oldw, oldh);
            w = width;
            h = height;
            if (w > 0 && h > 0) {
                nebula1 = new RadialGradient(w * 0.25f, h * 0.28f, w * 0.65f,
                        new int[]{0x28D71921, 0x09601018, 0x00000000}, null, Shader.TileMode.CLAMP);
                nebula2 = new RadialGradient(w * 0.78f, h * 0.70f, w * 0.6f,
                        new int[]{0x22203866, 0x0810182C, 0x00000000}, null, Shader.TileMode.CLAMP);
                if (stars.isEmpty()) resetGame();
            }
        }

        private void resetGame() {
            stars.clear();
            bullets.clear();
            enemies.clear();
            orbs.clear();
            sparks.clear();
            rings.clear();
            texts.clear();
            for (int i = 0; i < 90; i++) {
                Star s = new Star();
                s.x = rng.nextFloat() * Math.max(1, w);
                s.y = rng.nextFloat() * Math.max(1, h);
                int layer = i % 3;
                s.speed = dp(layer == 0 ? 32 : (layer == 1 ? 74 : 138));
                s.size = dp(layer == 0 ? 0.9f : (layer == 1 ? 1.4f : 2.1f));
                s.alpha = layer == 0 ? 0.35f : (layer == 1 ? 0.6f : 0.95f);
                s.tint = (i % 13 == 0) ? 0xFFFF6B72 : (i % 9 == 0 ? 0xFF9AC5FF : 0xFFFFFFFF);
                stars.add(s);
            }
            px = tx = w * 0.5f;
            py = ty = h * 0.78f;
            tilt = 0f;
            hp = maxHp = 4;
            shield = maxShield = 1f;
            shieldRegenTimer = 0f;
            invuln = 0f;
            for (int i = 0; i < UP_COUNT; i++) upgrades[i] = 0;
            synRailFan = synSwarmCore = synNovaAegis = synStarstorm = false;
            score = 0;
            wave = 1;
            xp = 0;
            xpNeed = 12;
            level = 1;
            killsThisWave = 0;
            waveTarget = 10;
            combo = 1;
            comboTimer = 0f;
            bossAlive = false;
            pickingUpgrade = false;
            isGameOver = false;
            spawnTimer = 0.6f;
            bossBannerTimer = 0f;
            synergyBannerTimer = 0f;
            hurtFlash = 0f;
            shakeMag = 0f;
            hitstop = 0f;
        }

        private String upgradeTitle(int id) {
            switch (id) {
                case UP_MULTISHOT: return NothingLocale.tr("MULTI-SHOT", "МУЛЬТИ-ЗАЛП");
                case UP_RAPID: return NothingLocale.tr("RAPID CORE", "СКОРОСТРЕЛ");
                case UP_PIERCE: return NothingLocale.tr("RAIL PIERCE", "ПРОБИТИЕ");
                case UP_MISSILES: return NothingLocale.tr("SEEKER POD", "САМОНАВЕДЕНИЕ");
                case UP_DRONE: return NothingLocale.tr("ORBIT DRONE", "ОРБИТ. ДРОН");
                case UP_DAMAGE: return NothingLocale.tr("OVERCHARGE", "МОЩЬ ПЛАЗМЫ");
                case UP_SHIELD: return NothingLocale.tr("AEGIS SHIELD", "ЭНЕРГОЩИТ");
                case UP_HULL: return NothingLocale.tr("HULL +1", "БРОНЯ +1");
                default: return NothingLocale.tr("EMP MAGNET", "МАГНИТ XP");
            }
        }

        private String upgradeDesc(int id) {
            switch (id) {
                case UP_MULTISHOT: return NothingLocale.tr("+1 permanent beam per volley", "+1 постоянный луч в залпе");
                case UP_RAPID: return NothingLocale.tr("+24% fire rate permanently", "+24% к скорости стрельбы");
                case UP_PIERCE: return NothingLocale.tr("Shots pierce +1 foe & speed up", "Лучи прошивают насквозь");
                case UP_MISSILES: return NothingLocale.tr("Fires red homing missiles", "Красные ракеты с наводкой");
                case UP_DRONE: return NothingLocale.tr("+1 turret orbiting your ship", "+1 турель на орбите корабля");
                case UP_DAMAGE: return NothingLocale.tr("+35% plasma damage & crits", "+35% урона и критов");
                case UP_SHIELD: return NothingLocale.tr("+1 regenerating shield layer", "+1 слой реген-щита");
                case UP_HULL: return NothingLocale.tr("+1 max HP & full hull patch", "+1 макс. HP и починка");
                default: return NothingLocale.tr("Pulls XP orbs across arena", "Притягивает сферы издали");
            }
        }

        private int upgradeColor(int id) {
            switch (id) {
                case UP_MULTISHOT: return 0xFFFF525C;
                case UP_RAPID: return 0xFFFFC107;
                case UP_PIERCE: return 0xFF40C4FF;
                case UP_MISSILES: return NothingTheme.COLOR_NOTHING_RED;
                case UP_DRONE: return 0xFFB388FF;
                case UP_DAMAGE: return 0xFFFF7043;
                case UP_SHIELD: return 0xFF00E5FF;
                case UP_HULL: return 0xFF00E676;
                default: return 0xFFF48FB1;
            }
        }

        private void openUpgradePicker() {
            pickingUpgrade = true;
            ArrayList<Integer> pool = new ArrayList<>();
            for (int i = 0; i < UP_COUNT; i++) {
                if (i == UP_MULTISHOT && upgrades[i] >= 4) continue;
                if (i == UP_DRONE && upgrades[i] >= 3) continue;
                if (i == UP_PIERCE && upgrades[i] >= 4) continue;
                pool.add(i);
            }
            for (int i = 0; i < 3; i++) {
                if (pool.isEmpty()) {
                    offerIds[i] = UP_DAMAGE;
                } else {
                    int idx = rng.nextInt(pool.size());
                    offerIds[i] = pool.remove(idx);
                }
            }
            playSfx(sfxWave, 0.5f, 1.15f);
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }

        private void applyUpgrade(int id) {
            upgrades[id]++;
            if (id == UP_HULL) { maxHp++; hp = Math.min(maxHp, hp + 2); }
            if (id == UP_SHIELD) { maxShield += 1f; shield = maxShield; }
            checkSynergies();
            pickingUpgrade = false;
            lastFrameMs = SystemClock.uptimeMillis();
            spawnRing(px, py, dp(120), upgradeColor(id), 0.45f);
            playSfx(sfxPowerup, 0.55f, 1.05f);
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }

        private void checkSynergies() {
            if (!synRailFan && upgrades[UP_MULTISHOT] >= 1 && upgrades[UP_PIERCE] >= 1) {
                synRailFan = true;
                triggerSynergyBanner("COMBO: RAIL FAN");
            }
            if (!synSwarmCore && upgrades[UP_DRONE] >= 1 && upgrades[UP_RAPID] >= 1) {
                synSwarmCore = true;
                triggerSynergyBanner("COMBO: SWARM CORE");
            }
            if (!synNovaAegis && upgrades[UP_SHIELD] >= 1 && upgrades[UP_DAMAGE] >= 1) {
                synNovaAegis = true;
                triggerSynergyBanner("COMBO: NOVA AEGIS");
            }
            if (!synStarstorm && upgrades[UP_MISSILES] >= 1 && upgrades[UP_MULTISHOT] >= 1) {
                synStarstorm = true;
                triggerSynergyBanner("COMBO: STARSTORM");
            }
        }

        private void triggerSynergyBanner(String name) {
            synergyBannerText = name;
            synergyBannerTimer = 2.8f;
            playSfx(sfxOi, 0.65f, 1.12f);
            spawnRing(px, py, dp(220), NothingTheme.COLOR_NOTHING_RED, 0.65f);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX();
            float y = event.getY();
            int act = event.getActionMasked();

            if (isGameOver && act == MotionEvent.ACTION_DOWN) {
                if (retryRect.contains(x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    resetGame();
                    playSfx(sfxOi, 0.5f, 1.05f);
                    return true;
                }
                if (exitRect.contains(x, y)) {
                    finishFragment();
                    return true;
                }
                return true;
            }

            if (pickingUpgrade && act == MotionEvent.ACTION_DOWN) {
                for (int i = 0; i < 3; i++) {
                    if (cardRects[i].contains(x, y)) {
                        applyUpgrade(offerIds[i]);
                        return true;
                    }
                }
                return true;
            }

            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                tx = Math.max(dp(24), Math.min(w - dp(24), x));
                ty = Math.max(dp(90), Math.min(h - dp(54), y - dp(46)));
            }
            return true;
        }

        private void spawnEnemy(int kind, float ex, float ey) {
            Enemy e = new Enemy();
            e.kind = kind;
            e.x = ex;
            e.spawnX = ex;
            e.y = ey;
            float scale = 1f + (wave - 1) * 0.22f;
            if (kind == 0) { // Asteroid
                e.r = dp(18 + rng.nextInt(10));
                e.hp = e.maxHp = 2.5f * scale;
                e.vy = dp(78 + rng.nextInt(55));
                e.vx = (rng.nextFloat() - 0.5f) * dp(40);
            } else if (kind == 1) { // Striker fighter
                e.r = dp(17);
                e.hp = e.maxHp = 3.2f * scale;
                e.vy = dp(95);
                e.fireTimer = 0.7f + rng.nextFloat() * 0.9f;
            } else if (kind == 2) { // Sine weaver
                e.r = dp(15);
                e.hp = e.maxHp = 2.6f * scale;
                e.vy = dp(105);
                e.fireTimer = 1.0f;
            } else if (kind == 3) { // Kamikaze dart
                e.r = dp(13);
                e.hp = e.maxHp = 1.6f * scale;
                e.vy = dp(165);
            } else { // Boss 10 / 11 / 12
                int tier = Math.max(1, wave / 3);
                e.x = w * 0.5f;
                e.y = -dp(70);
                e.r = dp(kind == 12 ? 56 : 50);
                e.hp = e.maxHp = (kind == 10 ? 115f : (kind == 11 ? 195f : 290f)) * (1f + (tier - 1) * 0.45f);
                e.vy = dp(70);
                e.fireTimer = 1.0f;
                e.phase = 1;
                bossAlive = true;
            }
            enemies.add(e);
        }

        private void spawnBoss() {
            int cycle = ((wave / 3) - 1) % 3;
            int bossKind = 10 + cycle;
            spawnEnemy(bossKind, w * 0.5f, -dp(70));
            String name = cycle == 0 ? "DREADNOUGHT MK-I"
                    : (cycle == 1 ? "GLYPH PRISM CORE" : "RED ECLIPSE");
            int loop = (wave / 3 - 1) / 3;
            if (loop > 0) name += " +" + loop;
            bossBannerText = "BOSS // " + name;
            bossBannerTimer = 2.4f;
            playSfx(sfxOi, 0.7f, 0.85f);
            shakeMag = dp(10);
        }

        private void spawnBurst(float bx, float by, int color, int count, float speedDp) {
            for (int i = 0; i < count; i++) {
                if (sparks.size() > 260) break;
                Spark s = new Spark();
                float a = rng.nextFloat() * (float) (Math.PI * 2);
                float sp = dp(speedDp * (0.35f + rng.nextFloat() * 0.85f));
                s.x = bx;
                s.y = by;
                s.vx = (float) Math.cos(a) * sp;
                s.vy = (float) Math.sin(a) * sp;
                s.maxLife = 0.25f + rng.nextFloat() * 0.4f;
                s.life = s.maxLife;
                s.size = dp(1.5f + rng.nextFloat() * 3.0f);
                s.color = color;
                sparks.add(s);
            }
        }

        private void spawnRing(float rx, float ry, float maxR, int color, float dur) {
            Ring r = new Ring();
            r.x = rx; r.y = ry; r.r = dp(8); r.maxR = maxR;
            r.life = r.maxLife = dur; r.color = color;
            rings.add(r);
        }

        private void spawnText(float tx, float ty, String txt, int color) {
            if (texts.size() > 40) return;
            FloatText ft = new FloatText();
            ft.x = tx; ft.y = ty; ft.vy = -dp(54);
            ft.life = ft.maxLife = 0.65f; ft.text = txt; ft.color = color;
            texts.add(ft);
        }

        private void addBullet(float x, float y, float vx, float vy, float r, float dmg,
                               boolean fromPlayer, boolean homing, boolean piercing, int pierceLeft, int color) {
            if (bullets.size() > 280) return;
            Bullet b = new Bullet();
            b.x = x; b.y = y; b.vx = vx; b.vy = vy; b.r = r; b.dmg = dmg;
            b.fromPlayer = fromPlayer; b.homing = homing; b.piercing = piercing; b.pierceLeft = pierceLeft;
            b.color = color; b.life = 4.5f;
            bullets.add(b);
        }

        private void damagePlayer(int amount) {
            if (invuln > 0f || isGameOver) return;
            if (shield >= 1f) {
                shield -= 1f;
                shieldRegenTimer = 5.5f;
                invuln = 0.7f;
                shakeMag = dp(8);
                spawnRing(px, py, dp(synNovaAegis ? 280 : 95), 0xFF00E5FF, 0.4f);
                playSfx(sfxHurt, 0.42f, 1.35f);
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (synNovaAegis) {
                    // Wipe enemy bullets and damage all enemies on shield break!
                    for (int i = bullets.size() - 1; i >= 0; i--) {
                        if (!bullets.get(i).fromPlayer) {
                            spawnBurst(bullets.get(i).x, bullets.get(i).y, 0xFF00E5FF, 2, 70);
                            bullets.remove(i);
                        }
                    }
                    for (int i = enemies.size() - 1; i >= 0; i--) {
                        enemies.get(i).hp -= 8f + upgrades[UP_DAMAGE] * 3f;
                        enemies.get(i).flash = 0.25f;
                    }
                    spawnText(px, py - dp(28), "NOVA AEGIS!", 0xFF00E5FF);
                }
                return;
            }
            hp -= amount;
            invuln = 1.25f;
            hurtFlash = 0.85f;
            shakeMag = dp(14);
            combo = 1;
            playSfx(sfxHurt, 0.65f, 0.85f);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            spawnBurst(px, py, NothingTheme.COLOR_NOTHING_RED, 18, 170);
            if (hp <= 0) {
                hp = 0;
                isGameOver = true;
                saveHighScore(score);
                spawnRing(px, py, dp(190), NothingTheme.COLOR_NOTHING_RED, 0.65f);
            }
        }

        private void step(float dt) {
            if (hitstop > 0f) {
                hitstop -= dt;
                return;
            }
            clock += dt;
            if (invuln > 0f) invuln -= dt;
            if (hurtFlash > 0f) hurtFlash = Math.max(0f, hurtFlash - dt * 2.2f);
            if (shakeMag > 0f) shakeMag = Math.max(0f, shakeMag - dt * dp(42));
            if (bossBannerTimer > 0f) bossBannerTimer -= dt;
            if (synergyBannerTimer > 0f) synergyBannerTimer -= dt;
            if (comboTimer > 0f) {
                comboTimer -= dt;
                if (comboTimer <= 0f) combo = 1;
            }

            // Regenerate energy shield
            if (shield < maxShield) {
                if (shieldRegenTimer > 0f) shieldRegenTimer -= dt;
                else shield = Math.min(maxShield, shield + dt * (0.14f + upgrades[UP_SHIELD] * 0.04f));
            }

            // Smooth player chase + tilt
            float oldPx = px;
            px += (tx - px) * Math.min(1f, dt * 15f);
            py += (ty - py) * Math.min(1f, dt * 15f);
            tilt += (Math.max(-1f, Math.min(1f, (px - oldPx) / Math.max(1f, dp(14)))) - tilt) * Math.min(1f, dt * 12f);

            // Stars parallax
            for (Star s : stars) {
                s.y += s.speed * dt;
                if (s.y > h + dp(4)) {
                    s.y = -dp(4);
                    s.x = rng.nextFloat() * w;
                }
            }

            // Player shooting (permanent upgrades!)
            float fireInterval = Math.max(0.065f, 0.21f * (float) Math.pow(0.80, upgrades[UP_RAPID]));
            float baseDmg = 1.0f + upgrades[UP_DAMAGE] * 0.38f;
            int shots = 1 + upgrades[UP_MULTISHOT];
            boolean pierce = upgrades[UP_PIERCE] > 0;
            int pierceLeft = upgrades[UP_PIERCE] + (synRailFan ? 2 : 0);
            int bulletCol = synRailFan ? 0xFF40C4FF : (upgrades[UP_DAMAGE] >= 2 ? 0xFFFF7043 : 0xFFFFFFFF);

            shootTimer -= dt;
            if (shootTimer <= 0f) {
                shootTimer = fireInterval;
                float spreadStep = synRailFan ? 0.14f : 0.10f;
                float speed = dp(pierce ? 980 : 780);
                for (int i = 0; i < shots; i++) {
                    float off = (i - (shots - 1) * 0.5f);
                    float ang = -((float) Math.PI * 0.5f) + off * spreadStep;
                    boolean crit = rng.nextFloat() < Math.min(0.45f, 0.06f + upgrades[UP_DAMAGE] * 0.08f);
                    float dmg = crit ? baseDmg * 1.9f : baseDmg;
                    addBullet(px + off * dp(7), py - dp(20),
                            (float) Math.cos(ang) * speed, (float) Math.sin(ang) * speed,
                            dp(crit ? 4.5f : 3.2f), dmg, true, false, pierce, pierceLeft,
                            crit ? NothingTheme.COLOR_NOTHING_RED : bulletCol);
                }
                if (SystemClock.uptimeMillis() - lastShootSfxMs > 125f) {
                    lastShootSfxMs = SystemClock.uptimeMillis();
                    playSfx(sfxShoot, 0.10f, 1.1f + upgrades[UP_RAPID] * 0.05f);
                }
            }

            // Homing missiles
            if (upgrades[UP_MISSILES] > 0) {
                missileTimer -= dt;
                if (missileTimer <= 0f) {
                    missileTimer = Math.max(0.32f, 0.95f - upgrades[UP_MISSILES] * 0.12f);
                    int mCount = (synStarstorm ? 2 : 1) + (upgrades[UP_MISSILES] - 1) / 2;
                    for (int m = 0; m < mCount; m++) {
                        float side = (m % 2 == 0 ? -1f : 1f);
                        addBullet(px + side * dp(18), py - dp(8), side * dp(140), -dp(320),
                                dp(4.8f), baseDmg * 2.1f, true, true, false, 0, NothingTheme.COLOR_NOTHING_RED);
                    }
                }
            }

            // Orbital drones
            droneAngle += dt * (synSwarmCore ? 3.8f : 2.2f);
            if (upgrades[UP_DRONE] > 0) {
                droneFireTimer -= dt;
                if (droneFireTimer <= 0f) {
                    droneFireTimer = synSwarmCore ? 0.22f : 0.44f;
                    int dCount = Math.min(3, upgrades[UP_DRONE]);
                    for (int d = 0; d < dCount; d++) {
                        float a = droneAngle + d * (float) (Math.PI * 2 / dCount);
                        float dx = px + (float) Math.cos(a) * dp(44);
                        float dy = py + (float) Math.sin(a) * dp(28);
                        Enemy target = findNearestEnemy(dx, dy);
                        if (target != null) {
                            float vx = target.x - dx, vy = target.y - dy;
                            float len = (float) Math.max(1f, Math.hypot(vx, vy));
                            float sp = dp(720);
                            addBullet(dx, dy, vx / len * sp, vy / len * sp, dp(3.0f),
                                    baseDmg * 0.72f, true, false, synSwarmCore, 1, 0xFFB388FF);
                        }
                    }
                }
            }

            // Wave spawning
            if (!bossAlive) {
                if (wave % 3 == 0) {
                    spawnBoss();
                } else {
                    spawnTimer -= dt;
                    if (spawnTimer <= 0f) {
                        spawnTimer = Math.max(0.32f, 1.05f - wave * 0.06f);
                        float sx = dp(32) + rng.nextFloat() * Math.max(1, w - dp(64));
                        int roll = rng.nextInt(100);
                        int k = roll < 38 ? 0 : (roll < 70 ? 1 : (roll < 88 ? 2 : 3));
                        spawnEnemy(k, sx, -dp(36));
                    }
                }
            }

            // Update bullets
            for (int i = bullets.size() - 1; i >= 0; i--) {
                Bullet b = bullets.get(i);
                b.life -= dt;
                if (b.homing && b.fromPlayer) {
                    Enemy target = findNearestEnemy(b.x, b.y);
                    if (target != null) {
                        float ddx = target.x - b.x, ddy = target.y - b.y;
                        float len = (float) Math.max(1f, Math.hypot(ddx, ddy));
                        float desiredSpeed = dp(620);
                        b.vx += (ddx / len * desiredSpeed - b.vx) * Math.min(1f, dt * 7.5f);
                        b.vy += (ddy / len * desiredSpeed - b.vy) * Math.min(1f, dt * 7.5f);
                    }
                }
                b.x += b.vx * dt;
                b.y += b.vy * dt;
                if (b.life <= 0f || b.x < -dp(30) || b.x > w + dp(30) || b.y < -dp(40) || b.y > h + dp(40)) {
                    bullets.remove(i);
                    continue;
                }
                if (!b.fromPlayer) {
                    if (Math.hypot(b.x - px, b.y - py) < b.r + dp(13)) {
                        bullets.remove(i);
                        damagePlayer(1);
                    }
                }
            }

            // Update enemies & boss patterns
            for (int i = enemies.size() - 1; i >= 0; i--) {
                Enemy e = enemies.get(i);
                if (e.flash > 0f) e.flash -= dt;
                e.phaseTimer += dt;
                if (e.kind >= 10) {
                    updateBoss(e, dt);
                } else {
                    if (e.kind == 0) {
                        e.rot += dt * 1.6f;
                        e.x += e.vx * dt;
                        e.y += e.vy * dt;
                        if (e.x < e.r || e.x > w - e.r) e.vx = -e.vx;
                    } else if (e.kind == 1) {
                        e.y += e.vy * dt;
                        e.fireTimer -= dt;
                        if (e.fireTimer <= 0f && e.y > dp(30) && e.y < h * 0.65f) {
                            e.fireTimer = 1.6f;
                            float dx = px - e.x, dy = py - e.y;
                            float len = (float) Math.max(1f, Math.hypot(dx, dy));
                            float sp = dp(245 + wave * 12);
                            addBullet(e.x, e.y + e.r, dx / len * sp, dy / len * sp, dp(4.5f), 1f, false, false, false, 0, NothingTheme.COLOR_NOTHING_RED);
                        }
                    } else if (e.kind == 2) {
                        e.y += e.vy * dt;
                        e.x = e.spawnX + (float) Math.sin(e.phaseTimer * 3.1f) * dp(62);
                        e.fireTimer -= dt;
                        if (e.fireTimer <= 0f && e.y > dp(20)) {
                            e.fireTimer = 1.9f;
                            addBullet(e.x, e.y + e.r, -dp(95), dp(260), dp(4.2f), 1f, false, false, false, 0, 0xFFFF9800);
                            addBullet(e.x, e.y + e.r, dp(95), dp(260), dp(4.2f), 1f, false, false, false, 0, 0xFFFF9800);
                        }
                    } else { // kamikaze
                        float dx = px - e.x, dy = py - e.y;
                        float len = (float) Math.max(1f, Math.hypot(dx, dy));
                        e.x += (dx / len) * dp(115) * dt;
                        e.y += e.vy * dt;
                    }
                }

                // Player collision
                if (Math.hypot(e.x - px, e.y - py) < e.r + dp(13)) {
                    damagePlayer(1);
                    if (e.kind < 10) e.hp = 0f;
                }

                // Player bullet collisions
                for (int bi = bullets.size() - 1; bi >= 0 && e.hp > 0f; bi--) {
                    Bullet b = bullets.get(bi);
                    if (!b.fromPlayer) continue;
                    if (Math.hypot(b.x - e.x, b.y - e.y) < e.r + b.r + dp(2)) {
                        e.hp -= b.dmg;
                        e.flash = 0.08f;
                        spawnBurst(b.x, b.y, b.color, 3, 95);
                        if (b.piercing && b.pierceLeft > 0) {
                            b.pierceLeft--;
                        } else {
                            bullets.remove(bi);
                        }
                    }
                }

                if (e.hp <= 0f) {
                    onEnemyKilled(e);
                    enemies.remove(i);
                } else if (e.kind < 10 && e.y > h + dp(60)) {
                    enemies.remove(i);
                }
            }

            // Update XP orbs
            float magnetR = dp(76 + upgrades[UP_MAGNET] * 95);
            for (int i = orbs.size() - 1; i >= 0; i--) {
                Orb o = orbs.get(i);
                float dx = px - o.x, dy = py - o.y;
                float dist = (float) Math.hypot(dx, dy);
                if (dist < magnetR) {
                    float pull = dp(480) * (1f - dist / Math.max(1f, magnetR)) + dp(180);
                    o.x += dx / Math.max(1f, dist) * pull * dt;
                    o.y += dy / Math.max(1f, dist) * pull * dt;
                } else {
                    o.y += dp(92) * dt;
                }
                if (dist < dp(24)) {
                    if (o.kind == 2) {
                        hp = Math.min(maxHp, hp + 1);
                        spawnText(px, py - dp(22), "+1 HP", 0xFF00E676);
                    } else {
                        xp += o.kind == 1 ? 5 : 2;
                        if (xp >= xpNeed && !pickingUpgrade) {
                            xp -= xpNeed;
                            level++;
                            xpNeed = Math.round(xpNeed * 1.38f) + 6;
                            openUpgradePicker();
                        }
                    }
                    playSfx(sfxPowerup, 0.25f, 1.3f);
                    orbs.remove(i);
                } else if (o.y > h + dp(20)) {
                    orbs.remove(i);
                }
            }

            // Effects
            for (int i = sparks.size() - 1; i >= 0; i--) {
                Spark s = sparks.get(i);
                s.life -= dt;
                s.x += s.vx * dt;
                s.y += s.vy * dt;
                s.vx *= 0.96f; s.vy *= 0.96f;
                if (s.life <= 0f) sparks.remove(i);
            }
            for (int i = rings.size() - 1; i >= 0; i--) {
                Ring r = rings.get(i);
                r.life -= dt;
                float p = 1f - Math.max(0f, r.life / r.maxLife);
                r.r = dp(8) + (r.maxR - dp(8)) * (1f - (1f - p) * (1f - p));
                if (r.life <= 0f) rings.remove(i);
            }
            for (int i = texts.size() - 1; i >= 0; i--) {
                FloatText ft = texts.get(i);
                ft.life -= dt;
                ft.y += ft.vy * dt;
                if (ft.life <= 0f) texts.remove(i);
            }
        }

        private void updateBoss(Enemy e, float dt) {
            float targetY = dp(148);
            if (e.y < targetY) {
                e.y += e.vy * dt;
                return;
            }
            boolean enraged = e.hp < e.maxHp * 0.5f;
            if (enraged && e.phase == 1) {
                e.phase = 2;
                shakeMag = dp(12);
                spawnRing(e.x, e.y, dp(240), NothingTheme.COLOR_NOTHING_RED, 0.55f);
                spawnText(e.x, e.y + dp(34), "PHASE 2!", NothingTheme.COLOR_NOTHING_RED);
                playSfx(sfxOi, 0.65f, 1.3f);
            }
            float sway = (enraged ? 1.55f : 1.0f);
            e.x = w * 0.5f + (float) Math.sin(e.phaseTimer * 0.9f * sway) * (w * 0.30f);
            e.rot += dt * (e.kind == 11 ? (enraged ? 2.4f : 1.2f) : 0.45f);
            if (e.telegraphTimer > 0f) e.telegraphTimer -= dt;

            e.fireTimer -= dt;
            if (e.fireTimer > 0f) return;

            if (e.kind == 10) {
                // DREADNOUGHT: twin cannons + sweeping fan
                e.fireTimer = enraged ? 0.58f : 0.90f;
                int fan = enraged ? 7 : 5;
                for (int k = 0; k < fan; k++) {
                    float a = (float) Math.PI * 0.5f + (k - (fan - 1) * 0.5f) * 0.22f;
                    addBullet(e.x, e.y + dp(28), (float) Math.cos(a) * dp(240), (float) Math.sin(a) * dp(240),
                            dp(5.2f), 1f, false, false, false, 0, NothingTheme.COLOR_NOTHING_RED);
                }
            } else if (e.kind == 11) {
                // GLYPH PRISM CORE: rotating radial spiral + summons kamikaze
                e.fireTimer = enraged ? 0.42f : 0.62f;
                int petals = enraged ? 8 : 6;
                for (int k = 0; k < petals; k++) {
                    float a = e.rot + k * (float) (Math.PI * 2 / petals);
                    addBullet(e.x, e.y, (float) Math.cos(a) * dp(220), (float) Math.sin(a) * dp(220),
                            dp(4.8f), 1f, false, false, false, 0, 0xFFB388FF);
                }
                if (rng.nextInt(enraged ? 4 : 6) == 0 && enemies.size() < 7) {
                    spawnEnemy(3, e.x + (rng.nextBoolean() ? -dp(60) : dp(60)), e.y + dp(30));
                }
            } else {
                // RED ECLIPSE: spiral double-helix + vertical lane burst
                e.fireTimer = enraged ? 0.28f : 0.40f;
                float a1 = e.phaseTimer * 3.1f;
                float a2 = -e.phaseTimer * 3.1f + (float) Math.PI;
                addBullet(e.x, e.y, (float) Math.cos(a1) * dp(250), (float) Math.sin(a1) * dp(250),
                        dp(5.0f), 1f, false, false, false, 0, NothingTheme.COLOR_NOTHING_RED);
                addBullet(e.x, e.y, (float) Math.cos(a2) * dp(250), (float) Math.sin(a2) * dp(250),
                        dp(5.0f), 1f, false, false, false, 0, 0xFFFFC107);
                if (e.telegraphTimer <= 0f && rng.nextInt(5) == 0) {
                    e.telegraphX = px;
                    e.telegraphTimer = 0.85f;
                    for (int l = 0; l < 4; l++) {
                        addBullet(e.telegraphX, e.y + dp(40) + l * dp(18), 0, dp(420),
                                dp(6.0f), 1f, false, false, false, 0, 0xFFFFFFFF);
                    }
                }
            }
        }

        private void onEnemyKilled(Enemy e) {
            combo = Math.min(12, combo + 1);
            comboTimer = 3.2f;
            boolean isBoss = e.kind >= 10;
            int pts = (isBoss ? 1200 : (e.kind == 0 ? 60 : 120)) * combo;
            score += pts;
            if (score > highScore) saveHighScore(score);

            spawnBurst(e.x, e.y, isBoss ? NothingTheme.COLOR_NOTHING_RED : 0xFFFFFFFF, isBoss ? 48 : 14, isBoss ? 260 : 150);
            spawnRing(e.x, e.y, isBoss ? dp(260) : dp(64), isBoss ? NothingTheme.COLOR_NOTHING_RED : 0x88FFFFFF, isBoss ? 0.7f : 0.32f);
            spawnText(e.x, e.y, isBoss ? "BOSS DOWN!" : ("+" + pts), isBoss ? 0xFFFFC107 : 0xFFE4E4E7);
            playSfx(sfxExplode, isBoss ? 0.75f : 0.28f, isBoss ? 0.72f : (0.9f + rng.nextFloat() * 0.25f));
            shakeMag = Math.max(shakeMag, isBoss ? dp(18) : dp(4));
            if (isBoss) hitstop = 0.14f;

            // Drop XP orbs / occasional heal
            int drops = isBoss ? 8 : (e.kind == 0 ? 1 : 2);
            for (int d = 0; d < drops; d++) {
                Orb o = new Orb();
                o.x = e.x + (rng.nextFloat() - 0.5f) * dp(isBoss ? 60 : 18);
                o.y = e.y + (rng.nextFloat() - 0.5f) * dp(isBoss ? 40 : 18);
                o.kind = isBoss ? 1 : 0;
                o.r = dp(o.kind == 1 ? 7 : 5);
                orbs.add(o);
            }
            if (isBoss || rng.nextInt(14) == 0) {
                Orb heal = new Orb();
                heal.x = e.x; heal.y = e.y; heal.kind = 2; heal.r = dp(7);
                orbs.add(heal);
            }

            if (isBoss) {
                bossAlive = false;
                wave++;
                killsThisWave = 0;
                waveTarget = 10 + wave * 3;
                // Guarantee immediate reward pick after beating a boss!
                openUpgradePicker();
            } else {
                killsThisWave++;
                if (killsThisWave >= waveTarget) {
                    wave++;
                    killsThisWave = 0;
                    waveTarget = 10 + wave * 3;
                    playSfx(sfxWave, 0.45f, 1.0f);
                    spawnText(w * 0.5f, h * 0.35f, "WAVE " + wave, NothingTheme.COLOR_NOTHING_RED);
                }
            }
        }

        private Enemy findNearestEnemy(float x, float y) {
            Enemy best = null;
            float bestD = Float.MAX_VALUE;
            for (Enemy e : enemies) {
                float d = (e.x - x) * (e.x - x) + (e.y - y) * (e.y - y);
                if (d < bestD) { bestD = d; best = e; }
            }
            return best;
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            long now = SystemClock.uptimeMillis();
            float dt = (lastFrameMs == 0L || paused) ? 0.016f : Math.min(0.04f, Math.max(0.004f, (now - lastFrameMs) / 1000f));
            lastFrameMs = now;

            if (!paused && !isGameOver && !pickingUpgrade && w > 0 && h > 0) {
                step(dt);
            }

            canvas.drawColor(Color.BLACK);

            // Nebula & dot-matrix backdrop
            if (nebula1 != null) { paint.setShader(nebula1); canvas.drawRect(0, 0, w, h, paint); }
            if (nebula2 != null) { paint.setShader(nebula2); canvas.drawRect(0, 0, w, h, paint); }
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x14FFFFFF);
            int stepPx = dp(28);
            for (int gx = stepPx / 2; gx < w; gx += stepPx) {
                for (int gy = stepPx / 2; gy < h; gy += stepPx) {
                    canvas.drawCircle(gx, gy, dp(0.9f), paint);
                }
            }

            float sx = shakeMag > 0.5f ? (rng.nextFloat() - 0.5f) * shakeMag : 0f;
            float sy = shakeMag > 0.5f ? (rng.nextFloat() - 0.5f) * shakeMag : 0f;
            canvas.save();
            canvas.translate(sx, sy);

            // Stars
            for (Star s : stars) {
                paint.setColor(s.tint);
                paint.setAlpha((int) (255 * s.alpha));
                canvas.drawCircle(s.x, s.y, s.size, paint);
            }
            paint.setAlpha(255);

            // Shockwave rings
            paint.setStyle(Paint.Style.STROKE);
            for (Ring r : rings) {
                float a = Math.max(0f, r.life / r.maxLife);
                paint.setColor(r.color);
                paint.setAlpha((int) (220 * a));
                paint.setStrokeWidth(dp(2.5f * a + 0.8f));
                canvas.drawCircle(r.x, r.y, r.r, paint);
            }
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);

            // Orbs
            for (Orb o : orbs) {
                int col = o.kind == 2 ? 0xFF00E676 : (o.kind == 1 ? 0xFFFFC107 : 0xFF40C4FF);
                paint.setColor(col);
                paint.setAlpha(75);
                canvas.drawCircle(o.x, o.y, o.r * 1.9f, paint);
                paint.setAlpha(255);
                canvas.drawCircle(o.x, o.y, o.r, paint);
            }

            // Enemies & bosses
            for (Enemy e : enemies) {
                drawEnemy(canvas, e);
            }

            // Bullets
            for (Bullet b : bullets) {
                paint.setColor(b.color);
                paint.setAlpha(90);
                canvas.drawCircle(b.x, b.y, b.r * 2.1f, paint);
                paint.setAlpha(255);
                canvas.drawCircle(b.x, b.y, b.r, paint);
            }

            // Sparks
            for (Spark sp : sparks) {
                float a = Math.max(0f, sp.life / sp.maxLife);
                paint.setColor(sp.color);
                paint.setAlpha((int) (255 * a));
                canvas.drawCircle(sp.x, sp.y, sp.size * a, paint);
            }
            paint.setAlpha(255);

            // Player ship + drones + thruster + shield
            if (!isGameOver) {
                drawPlayer(canvas);
            }

            // Floating texts
            subPaint.setTextAlign(Paint.Align.CENTER);
            for (FloatText ft : texts) {
                float a = Math.max(0f, ft.life / ft.maxLife);
                subPaint.setColor(ft.color);
                subPaint.setAlpha((int) (255 * a));
                canvas.drawText(ft.text, ft.x, ft.y, subPaint);
            }
            subPaint.setAlpha(255);
            subPaint.setTextAlign(Paint.Align.LEFT);

            canvas.restore();

            if (hurtFlash > 0f) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor((Math.round(hurtFlash * 110) << 24) | 0x00D71921);
                canvas.drawRect(0, 0, w, h, paint);
            }

            drawHud(canvas);

            if (pickingUpgrade) {
                drawUpgradePicker(canvas);
            } else if (isGameOver) {
                drawGameOver(canvas);
            }

            postInvalidateOnAnimation();
        }

        private void drawPlayer(Canvas canvas) {
            float alpha = invuln > 0f && ((int) (clock * 16) & 1) == 0 ? 0.35f : 1f;
            canvas.save();
            canvas.translate(px, py);
            canvas.rotate(tilt * 16f);

            // Thruster plume
            float plumeH = dp(18 + (float) Math.sin(clock * 44) * 5);
            paint.setColor(NothingTheme.COLOR_NOTHING_RED);
            paint.setAlpha((int) (200 * alpha));
            path.rewind();
            path.moveTo(-dp(6), dp(14));
            path.lineTo(0, dp(14) + plumeH);
            path.lineTo(dp(6), dp(14));
            path.close();
            canvas.drawPath(path, paint);

            // Sleek geometric Nothing fighter
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha((int) (255 * alpha));
            path.rewind();
            path.moveTo(0, -dp(22));
            path.lineTo(dp(17), dp(14));
            path.lineTo(dp(6), dp(9));
            path.lineTo(0, dp(15));
            path.lineTo(-dp(6), dp(9));
            path.lineTo(-dp(17), dp(14));
            path.close();
            canvas.drawPath(path, paint);

            // Red cockpit dot
            paint.setColor(NothingTheme.COLOR_NOTHING_RED);
            canvas.drawCircle(0, -dp(3), dp(3.6f), paint);

            // Shield ring
            if (shield >= 1f) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor(0xAA00E5FF);
                canvas.drawCircle(0, 0, dp(29), paint);
                paint.setStyle(Paint.Style.FILL);
            }
            canvas.restore();
            paint.setAlpha(255);

            // Orbital drones
            int dCount = Math.min(3, upgrades[UP_DRONE]);
            for (int d = 0; d < dCount; d++) {
                float a = droneAngle + d * (float) (Math.PI * 2 / dCount);
                float dx = px + (float) Math.cos(a) * dp(44);
                float dy = py + (float) Math.sin(a) * dp(28);
                paint.setColor(0xFFB388FF);
                canvas.drawCircle(dx, dy, dp(6.5f), paint);
                paint.setColor(Color.WHITE);
                canvas.drawCircle(dx, dy, dp(2.8f), paint);
            }
        }

        private void drawEnemy(Canvas canvas, Enemy e) {
            int baseColor = e.flash > 0f ? 0xFFFFFFFF : (e.kind >= 10 ? NothingTheme.COLOR_NOTHING_RED :
                    (e.kind == 0 ? 0xFFB8B8C0 : (e.kind == 1 ? 0xFFFF525C : (e.kind == 2 ? 0xFFFFB74D : 0xFFE040FB))));
            canvas.save();
            canvas.translate(e.x, e.y);
            canvas.rotate((float) Math.toDegrees(e.rot));
            if (e.kind == 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2.2f));
                paint.setColor(baseColor);
                path.rewind();
                for (int k = 0; k < 7; k++) {
                    double a = k / 7.0 * Math.PI * 2;
                    float rr = e.r * ((k & 1) == 0 ? 1f : 0.76f);
                    if (k == 0) path.moveTo((float) Math.cos(a) * rr, (float) Math.sin(a) * rr);
                    else path.lineTo((float) Math.cos(a) * rr, (float) Math.sin(a) * rr);
                }
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
            } else if (e.kind >= 10) {
                // Distinct Boss silhouette
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(e.flash > 0f ? 0xFFFFFFFF : 0xFF1D090C);
                int sides = e.kind == 11 ? 6 : (e.kind == 12 ? 12 : 8);
                path.rewind();
                for (int k = 0; k < sides; k++) {
                    double a = k / (double) sides * Math.PI * 2;
                    float rr = e.r * (e.kind == 12 && (k & 1) == 1 ? 0.78f : 1f);
                    if (k == 0) path.moveTo((float) Math.cos(a) * rr, (float) Math.sin(a) * rr);
                    else path.lineTo((float) Math.cos(a) * rr, (float) Math.sin(a) * rr);
                }
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(3));
                paint.setColor(baseColor);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(e.phase == 2 ? 0xFFFFC107 : baseColor);
                canvas.drawCircle(0, 0, e.r * 0.34f, paint);
                paint.setColor(Color.WHITE);
                canvas.drawCircle(0, 0, e.r * 0.14f, paint);
            } else {
                paint.setColor(baseColor);
                path.rewind();
                path.moveTo(0, e.r);
                path.lineTo(e.r * 0.85f, -e.r * 0.7f);
                path.lineTo(0, -e.r * 0.3f);
                path.lineTo(-e.r * 0.85f, -e.r * 0.7f);
                path.close();
                canvas.drawPath(path, paint);
            }
            canvas.restore();

            // Boss top HP bar
            if (e.kind >= 10) {
                float bw = w - dp(48);
                float bx = dp(24);
                float by = Math.max(dp(74), AndroidUtilities.statusBarHeight + dp(46));
                paint.setColor(0x44FFFFFF);
                rect.set(bx, by, bx + bw, by + dp(10));
                canvas.drawRoundRect(rect, dp(5), dp(5), paint);
                float ratio = Math.max(0f, Math.min(1f, e.hp / Math.max(1f, e.maxHp)));
                paint.setColor(e.phase == 2 ? 0xFFFFC107 : NothingTheme.COLOR_NOTHING_RED);
                rect.set(bx, by, bx + bw * ratio, by + dp(10));
                canvas.drawRoundRect(rect, dp(5), dp(5), paint);
            }
        }

        private void drawHud(Canvas canvas) {
            float top = Math.max(dp(18), AndroidUtilities.statusBarHeight + dp(8));
            hudPaint.setColor(Color.WHITE);
            canvas.drawText(String.valueOf(score), dp(16), top + dp(14), hudPaint);
            subPaint.setColor(0xFF9E9EA6);
            canvas.drawText("W" + wave + " · LV" + level + " · x" + combo, dp(16), top + dp(30), subPaint);

            // Hull pips + shield pips
            float pipX = dp(16);
            float pipY = top + dp(38);
            for (int i = 0; i < maxHp; i++) {
                paint.setColor(i < hp ? NothingTheme.COLOR_NOTHING_RED : 0x33FFFFFF);
                rect.set(pipX + i * dp(16), pipY, pipX + i * dp(16) + dp(12), pipY + dp(5));
                canvas.drawRoundRect(rect, dp(2), dp(2), paint);
            }
            for (int s = 0; s < (int) maxShield; s++) {
                paint.setColor(s < (int) shield ? 0xFF00E5FF : 0x2200E5FF);
                rect.set(pipX + s * dp(16), pipY + dp(8), pipX + s * dp(16) + dp(12), pipY + dp(12));
                canvas.drawRoundRect(rect, dp(2), dp(2), paint);
            }

            // Bottom XP progress bar
            float xpRatio = Math.max(0f, Math.min(1f, xp / (float) Math.max(1, xpNeed)));
            paint.setColor(0x28FFFFFF);
            canvas.drawRect(0, h - dp(6), w, h, paint);
            paint.setColor(0xFF40C4FF);
            canvas.drawRect(0, h - dp(6), w * xpRatio, h, paint);

            if (bossBannerTimer > 0f) {
                bigPaint.setTextAlign(Paint.Align.CENTER);
                bigPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
                canvas.drawText(bossBannerText, w * 0.5f, h * 0.30f, bigPaint);
                bigPaint.setTextAlign(Paint.Align.LEFT);
            }
            if (synergyBannerTimer > 0f) {
                hudPaint.setTextAlign(Paint.Align.CENTER);
                hudPaint.setColor(0xFFFFC107);
                canvas.drawText(synergyBannerText, w * 0.5f, h * 0.24f, hudPaint);
                hudPaint.setTextAlign(Paint.Align.LEFT);
            }
        }

        private void drawUpgradePicker(Canvas canvas) {
            paint.setColor(0xCC000000);
            canvas.drawRect(0, 0, w, h, paint);

            bigPaint.setTextAlign(Paint.Align.CENTER);
            bigPaint.setColor(Color.WHITE);
            canvas.drawText(NothingLocale.tr("LEVEL " + level + " UPGRADE", "УРОВЕНЬ " + level + " · ВЫБЕРИ"), w * 0.5f, h * 0.24f, bigPaint);
            subPaint.setTextAlign(Paint.Align.CENTER);
            subPaint.setColor(0xFFCCCCCC);
            canvas.drawText(NothingLocale.tr("Permanent for this run · combine for combos!", "Навсегда в забеге · комбинируй для синергий!"), w * 0.5f, h * 0.285f, subPaint);

            float cardW = w - dp(44);
            float cardH = dp(86);
            float startY = h * 0.34f;
            for (int i = 0; i < 3; i++) {
                int id = offerIds[i];
                int col = upgradeColor(id);
                float cy = startY + i * (cardH + dp(14));
                cardRects[i].set(dp(22), cy, dp(22) + cardW, cy + cardH);

                paint.setColor(0xFF141418);
                canvas.drawRoundRect(cardRects[i], dp(18), dp(18), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.8f));
                paint.setColor(col);
                canvas.drawRoundRect(cardRects[i], dp(18), dp(18), paint);
                paint.setStyle(Paint.Style.FILL);

                hudPaint.setTextAlign(Paint.Align.LEFT);
                hudPaint.setColor(col);
                String lvlTag = upgrades[id] > 0 ? ("  LV " + (upgrades[id] + 1)) : "";
                canvas.drawText(upgradeTitle(id) + lvlTag, dp(42), cy + dp(34), hudPaint);

                subPaint.setTextAlign(Paint.Align.LEFT);
                subPaint.setColor(0xFFE4E4E7);
                canvas.drawText(upgradeDesc(id), dp(42), cy + dp(60), subPaint);
            }
            bigPaint.setTextAlign(Paint.Align.LEFT);
            subPaint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawGameOver(Canvas canvas) {
            paint.setColor(0xD8000000);
            canvas.drawRect(0, 0, w, h, paint);

            bigPaint.setTextAlign(Paint.Align.CENTER);
            bigPaint.setColor(NothingTheme.COLOR_NOTHING_RED);
            canvas.drawText("GAME OVER", w * 0.5f, h * 0.38f, bigPaint);

            hudPaint.setTextAlign(Paint.Align.CENTER);
            hudPaint.setColor(Color.WHITE);
            canvas.drawText("SCORE: " + score + "   BEST: " + highScore, w * 0.5f, h * 0.44f, hudPaint);
            subPaint.setTextAlign(Paint.Align.CENTER);
            subPaint.setColor(0xFFB4B4BC);
            canvas.drawText("WAVE " + wave + " · LEVEL " + level, w * 0.5f, h * 0.48f, subPaint);

            float bw = dp(200), bh = dp(48);
            retryRect.set(w * 0.5f - bw * 0.5f, h * 0.54f, w * 0.5f + bw * 0.5f, h * 0.54f + bh);
            paint.setColor(NothingTheme.COLOR_NOTHING_RED);
            canvas.drawRoundRect(retryRect, dp(24), dp(24), paint);
            hudPaint.setColor(Color.WHITE);
            canvas.drawText(NothingLocale.tr("RETRY", "ЗАНОВО"), w * 0.5f, retryRect.centerY() + dp(5), hudPaint);

            exitRect.set(w * 0.5f - bw * 0.5f, h * 0.625f, w * 0.5f + bw * 0.5f, h * 0.625f + bh);
            paint.setColor(0xFF1E1E22);
            canvas.drawRoundRect(exitRect, dp(24), dp(24), paint);
            canvas.drawText(NothingLocale.tr("EXIT", "ВЫХОД"), w * 0.5f, exitRect.centerY() + dp(5), hudPaint);

            bigPaint.setTextAlign(Paint.Align.LEFT);
            hudPaint.setTextAlign(Paint.Align.LEFT);
            subPaint.setTextAlign(Paint.Align.LEFT);
        }
    }
}
