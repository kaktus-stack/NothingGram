package org.telegram.nothing.newyear;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import org.telegram.messenger.R;
import org.telegram.nothing.gifts.NothingGift;
import org.telegram.nothing.gifts.NothingGiftManager;
import org.telegram.nothing.ui.NothingTheme;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Random;

/**
 * NothingGram New Year 2026->2027 Horizontal Pixel-Art Quest & Boss Rush (v2).
 *
 * Upgrades:
 *  - Walkable interactive Act 1 bedroom (8 hotspots + 2 quirky side NPCs + Palitra + heavy tree + laptop)
 *  - Unified crisp pixel-art Nothing UI controls & chamfered D-pad joystick
 *  - Harder 2-stage laptop puzzle: 4x3 pipe-routing circuit (GIT -> R8 + BOT -> ЁЛКА) + 2-round Simon firewall
 *  - Proper Deadline comedic argument ("Мне похеру." -> disbelief -> "Вообще похеру." -> dust)
 *  - Boss HP x6 (6600) with dynamic 4-anchor teleporting, combo patterns, telegraphing & punish windows
 *  - Player attack cooldowns: 4-shot Spine burst w/ 1.15s reload, 5.0s Needle Fan, exact 13.0s Cactus Water
 *  - Chunky pixel-art 3-phase Undertale battle (NO SKIP, 3x tokens = 12/phase = 36 total,
 *    blue=STOP / orange=MOVE / white-red=DODGE / pixel blasters / laser cross / spear rain!)
 */
public class NothingNewYearGameActivity extends Activity {

    private PixelGameView gameView;
    private NothingNewYearSound sfx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();
        sfx = new NothingNewYearSound(this);
        gameView = new PixelGameView(this, sfx);
        setContentView(gameView);
        sfx.setMusicMode(1);
    }

    private void hideSystemUi() {
        try {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            );
        } catch (Throwable ignored) {}
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sfx != null) sfx.resumeMusic();
        if (gameView != null) gameView.resume();
    }

    @Override
    protected void onPause() {
        if (gameView != null) gameView.pause();
        if (sfx != null) sfx.pauseMusic();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (gameView != null) gameView.destroy();
        if (sfx != null) sfx.release();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (gameView != null && gameView.isInNoSkipPhase()) return;
        super.onBackPressed();
    }

    // -----------------------------------------------------------------------

    private static final float VW = 640f;
    private static final float VH = 360f;
    private static final float BOSS_MAX_HP = 6600f;      // 6x previous 1100!
    private static final float WATER_CD_SEC = 13.0f;     // Exact 13s cooldown, infinite uses
    private static final float FAN_CD_SEC = 5.0f;        // Balanced cooldown
    private static final int SPINE_MAX_AMMO = 4;
    private static final float SPINE_SHOT_CD = 0.26f;
    private static final float SPINE_RELOAD_SEC = 1.15f;
    private static final int UT_TOKENS_PER_PHASE = 12;   // 3x previous 4 tokens/round (36 total!)

    private enum Stage {
        ACT1_EXPLORE,
        TRANSITION_LAPTOP_SUCK,
        TRANSITION_DEATH_REACTION,
        ACT2_PIPE_PUZZLE,
        ACT2_SIMON_PUZZLE,
        TRANSITION_SNOW_PORTAL,
        ACT3_DEADLINE,
        BOSS_INTRO,
        BOSS_PHASE_1,
        TRANSITION_P1_P2,
        BOSS_PHASE_2,
        TRANSITION_P2_P3,
        BOSS_PHASE_3,
        BOSS_DEFEAT,
        ENDING_CHIMES,
        CREDITS,
        GIFT_CHOICE,
        GIFT_REVEAL,
        GAME_OVER
    }

    private static final class DialogMsg {
        final String speaker;
        final int color;
        final int portrait; // 0=none, 1=kaktus, 2=palitra, 3=deadline, 4=limits
        final String text;
        final String[] choices;

        DialogMsg(String speaker, int color, int portrait, String text, String[] choices) {
            this.speaker = speaker;
            this.color = color;
            this.portrait = portrait;
            this.text = text;
            this.choices = choices;
        }
    }

    private static final class Hotspot {
        final String id;
        final String label;
        final float x, y, radius;
        Hotspot(String id, String label, float x, float y, float radius) {
            this.id = id; this.label = label; this.x = x; this.y = y; this.radius = radius;
        }
    }

    private static final class Projectile {
        float x, y, vx, vy, r, dmg, rot;
        int color;
        int kind; // 0=spine, 1=spear, 2=growing_snow, 3=bell, 4=mini_snow, 5=star_acid
        float life, maxLife;
        boolean fromPlayer;
        boolean exploded;
        boolean homing;
    }

    private static final class Hazard {
        float x, y, w, h, timer, delay, duration, vx, vy, angle;
        int kind;
        // 0=rock_spike, 1=tree_sweep_r, 2=tree_sweep_l, 3=overhead_slam, 4=bell_blast, 7=shock_ring
        // UT kinds: 10=token, 11=red_bar, 12=blue_stop_bar, 13=orange_move_bar, 14=blaster_laser, 15=fw_orb, 16=ut_spear
        boolean hitDone;
        int color;
    }

    private static final class Particle {
        float x, y, vx, vy, size, life, maxLife, gravity;
        int color;
    }

    private static final class FloatingText {
        float x, y, vy, life, maxLife;
        String text;
        int color;
    }

    private static final class Reindeer {
        float x, y, vx, bellTimer, bobPhase;
        int dir;
    }

    // Pipe mask bits: 1=UP, 2=RIGHT, 4=DOWN, 8=LEFT
    private static final int PIPE_UP = 1, PIPE_RIGHT = 2, PIPE_DOWN = 4, PIPE_LEFT = 8;

    private static final class PixelGameView extends View {

        private final Activity activity;
        private final NothingNewYearSound sfx;
        private final Random rng = new Random();
        private final Typeface ndot;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pixelPaint = new Paint();
        private final Paint whiteFlashPaint = new Paint();
        private final RectF dstRect = new RectF();
        private final RectF tmpRect = new RectF();
        private final Path tmpPath = new Path();

        private Bitmap bgRoomBmp, bgKitchenBmp, bgSnowBmp, heroKaktusBmp, heroPalitraBmp, bossDeadlineBmp, bossLimitsBmp, propTreeBmp, giftDeathBmp, giftKaktusBmp;

        private volatile boolean running = false;
        private long lastNs = 0L;
        private float globalTime = 0f, stageTime = 0f, hitstop = 0f, shake = 0f, flashAlpha = 0f;
        private int flashColor = Color.WHITE;

        private Stage stage = Stage.ACT1_EXPLORE;
        private Stage retryStage = Stage.BOSS_PHASE_1;

        // Active modal dialogue queue (used in Act 1 exploration, Deadline, Transitions)
        private final List<DialogMsg> dialogQueue = new ArrayList<>();
        private int dialogIdx = 0;
        private float charReveal = 0f;
        private int lastBlipChar = -1;
        private String dialogTag = ""; // "laptop_ask", "palitra_1", "palitra_2", "deadline_choice", "p1p2", "npc_cat", "npc_commit"
        private boolean talkedPalitra = false, touchedTree = false, talkedCat = false, talkedCommit = false, inspectedLaptop = false;
        private boolean tvOn = false;
        private final RectF tvScreenRect = new RectF();
        private final List<Hotspot> hotspots = new ArrayList<>();
        private final List<Hotspot> kitchenHotspots = new ArrayList<>();
        private Hotspot activeHotspot = null;
        private int currentRoom = 0; // 0=Bedroom, 1=Kitchen

        // Act 2A: Harder 5x4 Pipe Routing Puzzle (cols=5, rows=4) — BFS-verified solvable!
        // Required nodes: (0,3) BOT, (1,2) R8, (2,1) API, (3,4) ЁЛКА exit RIGHT!
        private static final int PCOLS = 5, PROWS = 4;
        private final int[][] pipeBase = {
                {PIPE_LEFT | PIPE_RIGHT, PIPE_LEFT | PIPE_DOWN, PIPE_DOWN | PIPE_RIGHT, PIPE_LEFT | PIPE_DOWN, PIPE_UP | PIPE_DOWN},
                {PIPE_UP | PIPE_RIGHT, PIPE_UP | PIPE_DOWN | PIPE_RIGHT, PIPE_LEFT | PIPE_RIGHT | PIPE_UP, PIPE_UP | PIPE_DOWN, PIPE_LEFT | PIPE_DOWN},
                {PIPE_RIGHT | PIPE_DOWN, PIPE_UP | PIPE_RIGHT, PIPE_LEFT | PIPE_DOWN, PIPE_UP | PIPE_DOWN, PIPE_UP | PIPE_RIGHT},
                {PIPE_LEFT | PIPE_RIGHT, PIPE_LEFT | PIPE_RIGHT, PIPE_UP | PIPE_RIGHT, PIPE_UP | PIPE_LEFT | PIPE_RIGHT, PIPE_LEFT | PIPE_RIGHT}
        };
        private final int[][] pipeRot = new int[PROWS][PCOLS];
        private final boolean[][] pipeLit = new boolean[PROWS][PCOLS];
        private final RectF[][] pipeRects = new RectF[PROWS][PCOLS];
        private float pipeSolvedTimer = 0f;
        private String pipeStatus = "Проведи ток: GIT -> R8 и BOT -> ЁЛКА";

        // Act 2B: Simon Firewall Puzzle (2 rounds: length 3 then 4)
        private final int[] simonCols = {0xFF4285F4, 0xFFEA4335, 0xFFFBBC05, 0xFF34A853};
        private final String[] simonNames = {"BLUE", "RED", "GOLD", "GREEN"};
        private final RectF[] simonRects = new RectF[4];
        private final List<Integer> simonSeq = new ArrayList<>();
        private int simonRound = 0; // 0 -> len 3, 1 -> len 4
        private int simonPlayIdx = 0;
        private float simonPlayTimer = 0f;
        private int simonLitPad = -1;
        private boolean simonShowing = true;
        private int simonInputIdx = 0;
        private String simonHint = "ЗАПОМИНАЙ КОД 429...";

        // Player (Kaktus)
        private float px = 148f, py = 286f, pz = 0f, pvz = 0f;
        private float playerMoveMag = 0f, lastMoveMag = 0f;
        private int playerFacing = 1;
        private float shootRecoil = 0f, fanAnim = 0f, healShimmer = 0f, invuln = 0f;
        private int hp = 100, maxHp = 100;
        private int spineAmmo = SPINE_MAX_AMMO;
        private float shootCd = 0f, spineReload = 0f, fanCd = 0f, waterCd = 0f;

        // Dynamic Boss
        private float bx = 492f, by = 212f;
        private float bossTargetX = 492f, bossTargetY = 212f;
        private float bossDashTimer = 2.8f;
        private float bossHp = BOSS_MAX_HP;
        private float bossAttackTimer = 1.0f;
        private int bossAttackIdx = 0;
        private float bossHitFlash = 0f, bossCastAnim = 0f;
        private boolean hasTreeWeapon = false;
        private float treeSwingAnim = 0f;
        private int treeSwingDir = 0; // 1=sweep_r, 2=sweep_l, 3=overhead
        private float fogTimer = 0f, fogSwitchTimer = 0f;
        private int fogSide = 0;
        private float tripTimer = 0f, reindeerTimer = 0f, reindeerSpawnCd = 0f;
        private float quakeChainTimer = 0f;
        private int quakeChainLeft = 0;
        private float slamChainTimer = 0f;
        private int slamChainLeft = 0;
        private boolean sweepDoublePending = false;

        // 3-Phase Chunky Pixel Undertale Battle
        private int utPhase = 1; // 1, 2, 3
        private int utTokensCollected = 0;
        private float utBoxX = 200f, utBoxY = 152f, utBoxW = 240f, utBoxH = 120f;
        private float utPlayerX = 320f, utPlayerY = 212f;
        private float utWaveTimer = 0.6f, utTokenTimer = 0.5f, utSpecialTimer = 1.8f;
        private float utCrossAngle = 0f;
        private String utBanner = "";
        private int utPhaseIntroTimer = 0;

        // Snow & FX
        private final float[] snowX = new float[80], snowY = new float[80], snowSpd = new float[80], snowSz = new float[80];
        private final List<Projectile> projectiles = new ArrayList<>();
        private final List<Hazard> hazards = new ArrayList<>();
        private final List<Particle> particles = new ArrayList<>();
        private final List<FloatingText> floats = new ArrayList<>();
        private final List<Reindeer> reindeer = new ArrayList<>();

        // Gifts
        private List<String> claimedTypes = new ArrayList<>();
        private boolean claiming = false;
        private String claimError = "";
        private NothingGift claimedGift = null;
        private final RectF deathCardRect = new RectF(), kaktusCardRect = new RectF(), exitBtnRect = new RectF(), closeTopRect = new RectF(), muteTopRect = new RectF(), retryBtnRect = new RectF();

        // Controls
        private int joyPointerId = -1, shootPointerId = -1;
        private float joyBaseX, joyBaseY, joyVecX, joyVecY;
        private boolean joyUpJumpLatch = false;
        private final RectF btnShootRect = new RectF(), btnFanRect = new RectF(), btnWaterRect = new RectF(), btnActionRect = new RectF(), btnContinueRect = new RectF();
        private final List<RectF> choiceRects = new ArrayList<>();

        // Deadline comedic script step
        private int deadlineStep = 0; // 0=intro msgs, 1=choice, 2=after "Мне похеру" retort, 3=dust explode

        PixelGameView(Activity activity, NothingNewYearSound sfx) {
            super(activity);
            this.activity = activity;
            this.sfx = sfx;
            this.ndot = NothingTheme.getNdotFont();
            stroke.setStyle(Paint.Style.STROKE);
            pixelPaint.setFilterBitmap(false);
            pixelPaint.setAntiAlias(false);
            pixelPaint.setDither(false);
            whiteFlashPaint.setFilterBitmap(false);
            whiteFlashPaint.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_ATOP));
            for (int r = 0; r < PROWS; r++) for (int c = 0; c < PCOLS; c++) pipeRects[r][c] = new RectF();
            for (int i = 0; i < 4; i++) simonRects[i] = new RectF();
            for (int i = 0; i < snowX.length; i++) {
                snowX[i] = rng.nextFloat() * VW;
                snowY[i] = rng.nextFloat() * VH;
                snowSpd[i] = 26f + rng.nextFloat() * 52f;
                snowSz[i] = (i % 4 == 0) ? 4f : 2f;
            }
            loadBitmaps();
            setupHotspots();
            claimedTypes = NothingNewYearConfig.getCachedClaimedTypes();
            NothingNewYearConfig.fetchStatus((ok, active, unlocked, claimed, canBoth) -> {
                if (ok) claimedTypes = claimed;
            });
            // Kick off cozy welcome hint in the walkable room
            queueDialog("intro", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                    "31 декабря, 23:40. Пройдись по комнате, поболтай с Палитрой, глянь ёлку — а потом открывай ноут.", null));
        }

        private Bitmap decode(int resId) {
            try {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inScaled = false;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                return BitmapFactory.decodeResource(activity.getResources(), resId, opts);
            } catch (Throwable ignored) { return null; }
        }

        private void loadBitmaps() {
            bgRoomBmp = decode(R.drawable.ny_bg_room);
            bgKitchenBmp = decode(R.drawable.ny_bg_kitchen);
            bgSnowBmp = decode(R.drawable.ny_bg_snow);
            heroKaktusBmp = decode(R.drawable.ny_hero_kaktus);
            heroPalitraBmp = decode(R.drawable.ny_hero_palitra);
            bossDeadlineBmp = decode(R.drawable.ny_boss_deadline);
            bossLimitsBmp = decode(R.drawable.ny_boss_limits);
            propTreeBmp = decode(R.drawable.ny_prop_tree);
            giftDeathBmp = decode(R.drawable.ng_gift_santa_death_girl);
            giftKaktusBmp = decode(R.drawable.ng_gift_santa_kaktus);
        }

        private void setupHotspots() {
            hotspots.clear();
            hotspots.add(new Hotspot("commit", "ГЛЮЧНЫЙ КОММИТ", 76f, 294f, 44f));
            hotspots.add(new Hotspot("window", "ОКНО", 126f, 260f, 48f));
            hotspots.add(new Hotspot("cat", "БАГ-КОТ", 242f, 304f, 44f));
            hotspots.add(new Hotspot("shelf", "ПОЛКА", 322f, 256f, 42f));
            hotspots.add(new Hotspot("laptop", "НОУТБУК", 374f, 268f, 46f));
            hotspots.add(new Hotspot("coffee", "КОФЕ", 430f, 268f, 38f));
            hotspots.add(new Hotspot("palitra", "ПАЛИТРА", 468f, 302f, 48f));
            hotspots.add(new Hotspot("tree", "ЁЛКА", 554f, 286f, 52f));

            kitchenHotspots.clear();
            kitchenHotspots.add(new Hotspot("chef", "СНЕГОВИК-ПОВАР", 122f, 302f, 48f));
            kitchenHotspots.add(new Hotspot("stove", "ПЛИТА", 196f, 266f, 46f));
            kitchenHotspots.add(new Hotspot("clock", "ЧАСЫ 23:42", 288f, 258f, 42f));
            kitchenHotspots.add(new Hotspot("olivier", "ОЛИВЬЕ", 332f, 286f, 38f));
            kitchenHotspots.add(new Hotspot("mandarins", "МАНДАРИНЫ", 392f, 294f, 36f));
            kitchenHotspots.add(new Hotspot("tv", "ТЕЛЕВИЗОР", 424f, 262f, 44f));
            kitchenHotspots.add(new Hotspot("drinks", "СТОЛ / НАПИТКИ", 482f, 290f, 38f));
            kitchenHotspots.add(new Hotspot("fridge", "ХОЛОДИЛЬНИК", 556f, 274f, 48f));
        }

        private void queueDialog(String tag, DialogMsg... msgs) {
            dialogQueue.clear();
            for (DialogMsg m : msgs) dialogQueue.add(m);
            dialogIdx = 0; charReveal = 0f; lastBlipChar = -1;
            dialogTag = tag;
            choiceRects.clear();
        }

        private boolean hasActiveDialog() {
            return dialogIdx < dialogQueue.size();
        }

        boolean isInNoSkipPhase() {
            return stage == Stage.BOSS_PHASE_3;
        }

        void resume() { running = true; lastNs = System.nanoTime(); postInvalidateOnAnimation(); }
        void pause() { running = false; }
        void destroy() {
            running = false;
            Bitmap[] all = {bgRoomBmp, bgKitchenBmp, bgSnowBmp, heroKaktusBmp, heroPalitraBmp, bossDeadlineBmp, bossLimitsBmp, propTreeBmp, giftDeathBmp, giftKaktusBmp};
            for (Bitmap b : all) { try { if (b != null) b.recycle(); } catch (Throwable ignored) {} }
        }

        private void resetArenaPositionsAndFx() {
            clearCombatLists();
            particles.clear();
            floats.clear();
            px = 148f; py = 282f; pz = 0f; pvz = 0f;
            playerFacing = 1;
            playerMoveMag = 0f; lastMoveMag = 0f;
            bx = 492f; by = 204f; bossTargetX = 492f; bossTargetY = 204f;
            fogTimer = 0f; fogSwitchTimer = 0f;
            tripTimer = 0f;
            reindeerTimer = 0f; reindeerSpawnCd = 0f;
            quakeChainLeft = 0; quakeChainTimer = 0f;
            slamChainLeft = 0; slamChainTimer = 0f;
            treeSwingAnim = 0f; treeSwingDir = 0; sweepDoublePending = false;
            bossHitFlash = 0f; bossCastAnim = 0f;
            shake = 0f; flashAlpha = 0f; hitstop = 0f;
            shootRecoil = 0f; fanAnim = 0f; healShimmer = 0f;
            invuln = 0.85f;
            spineAmmo = SPINE_MAX_AMMO; shootCd = 0f; spineReload = 0f; fanCd = 0f; waterCd = 0f;
            joyPointerId = -1; shootPointerId = -1;
            joyVecX = 0f; joyVecY = 0f; joyUpJumpLatch = false;
        }

        private void enterStage(Stage s) {
            stage = s; stageTime = 0f; choiceRects.clear();
            dialogQueue.clear(); dialogIdx = 0; dialogTag = "";
            if (s == Stage.ACT1_EXPLORE || s == Stage.ACT2_PIPE_PUZZLE || s == Stage.ACT2_SIMON_PUZZLE || s == Stage.ENDING_CHIMES || s == Stage.CREDITS || s == Stage.GIFT_CHOICE || s == Stage.GIFT_REVEAL) {
                sfx.setMusicMode(1);
            } else if (s == Stage.BOSS_INTRO || s == Stage.BOSS_PHASE_1 || s == Stage.BOSS_PHASE_2 || s == Stage.BOSS_PHASE_3) {
                sfx.setMusicMode(2);
            } else if (s == Stage.BOSS_DEFEAT || s == Stage.GAME_OVER) {
                sfx.setMusicMode(0);
            }
            if (s == Stage.TRANSITION_LAPTOP_SUCK) {
                sfx.playWhistle(); shake = 9f;
            } else if (s == Stage.TRANSITION_DEATH_REACTION) {
                sfx.playGlassBreak(); flashAlpha = 0.55f; flashColor = 0xFFD71921; shake = 7f;
                queueDialog("death_react",
                        new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2,
                                "О. Класс. Разраба и титановую ёлку засосало прямо в ноутбук.", null),
                        new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2,
                                "Зато прод сегодня точно никто не сломает... ладно, пойду вытаскивать, а то мандарин остынет.", null));
            } else if (s == Stage.ACT2_PIPE_PUZZLE) {
                initPipePuzzle();
            } else if (s == Stage.ACT2_SIMON_PUZZLE) {
                initSimonPuzzle(0);
            } else if (s == Stage.TRANSITION_SNOW_PORTAL) {
                sfx.playPhaseSlam(); flashAlpha = 0.9f; flashColor = Color.WHITE; shake = 10f;
            } else if (s == Stage.ACT3_DEADLINE) {
                resetArenaPositionsAndFx();
                bx = 472f; by = 206f; hasTreeWeapon = false;
                deadlineStep = 0;
                sfx.playPhaseSlam(); shake = 12f;
                queueDialog("dl_intro",
                        new DialogMsg("ДЕДЛАЙН", 0xFFD71921, 3,
                                "ТРИДЦАТЬ ПЕРВОЕ. ДВАДЦАТЬ ТРИ ПЯТЬДЕСЯТ ДЕВЯТЬ. НУ ЗДРАВСТВУЙ, КАКТУС.", null),
                        new DialogMsg("ДЕДЛАЙН", 0xFFD71921, 3,
                                "ШЕСТЬ НЕДЕЛЬ Я КРАЛ ТВОЙ СОН И ОЗУ! ПОСМОТРИ НА МОИ 999 999 ХП!", null),
                        new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2,
                                "О, опять он. Дай угадаю — щас начнёт лекцию про дедлайны и сроки.", null),
                        new DialogMsg("ДЕДЛАЙН", 0xFFD71921, 3,
                                "ВЫБИРАЙ СВОЮ СУДЬБУ, ЖАЛКИЙ РАСТЕНИЕ-ДЕВ!",
                                new String[]{"Сражаться", "Мне похеру"}));
            } else if (s == Stage.BOSS_INTRO) {
                resetArenaPositionsAndFx();
                bossHp = BOSS_MAX_HP; hp = maxHp; hasTreeWeapon = false;
                sfx.playPhaseSlam(); flashAlpha = 0.72f; flashColor = 0xFFD71921; shake = 14f;
            } else if (s == Stage.BOSS_PHASE_1) {
                retryStage = Stage.BOSS_PHASE_1;
                resetArenaPositionsAndFx();
                hasTreeWeapon = false;
                bossAttackTimer = 0.9f; bossAttackIdx = 0; bossDashTimer = 2.4f;
            } else if (s == Stage.TRANSITION_P1_P2) {
                resetArenaPositionsAndFx();
                hasTreeWeapon = true;
                sfx.playPhaseSlam(); shake = 15f;
                queueDialog("p1p2",
                        new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                                "Ай... я же говорил, что ёлка из титана! Пол-лица звенит.", null),
                        new DialogMsg("ЛИМИТЫ 429", 0xFFD71921, 4,
                                "ТВОИ КОЛЮЧКИ СМЕШНЫ. ТЕПЕРЬ ТЫ ПОЗНАЕШЬ СИЛУ ХВОИ.", null));
            } else if (s == Stage.BOSS_PHASE_2) {
                retryStage = Stage.BOSS_PHASE_2;
                resetArenaPositionsAndFx();
                hasTreeWeapon = true;
                bossHp = Math.min(bossHp, BOSS_MAX_HP * 0.66f);
                hp = Math.max(hp, 65);
                bossAttackTimer = 1.0f; bossAttackIdx = 0; bossDashTimer = 2.2f;
            } else if (s == Stage.TRANSITION_P2_P3) {
                resetArenaPositionsAndFx();
                hasTreeWeapon = false;
                sfx.playPhaseSlam(); shake = 15f;
                queueDialog("ut_tip",
                        new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2,
                                "Снежок с неба! Запоминай правила перед режимом Undertale: ГОЛУБОЕ = СТОЙ на месте, ОРАНЖЕВОЕ = ДВИГАЙСЯ, белое/красное = УВОРАЧИВАЙСЯ!", null));
            } else if (s == Stage.BOSS_PHASE_3) {
                retryStage = Stage.BOSS_PHASE_3;
                resetArenaPositionsAndFx();
                hasTreeWeapon = false;
                setupUtPhase(1);
                hp = Math.max(hp, 75);
            } else if (s == Stage.BOSS_DEFEAT) {
                resetArenaPositionsAndFx();
                hasTreeWeapon = false;
                bx = 448f; by = 206f; px = 178f; py = 286f;
                sfx.playGlassBreak(); shake = 16f; flashAlpha = 0.85f; flashColor = Color.WHITE;
                spawnBurst(bx, by - 16f, 0xFFD71921, 42, 95f);
                spawnBurst(bx, by - 16f, 0xFFFFD54F, 28, 70f);
                queueDialog("boss_defeat",
                        new DialogMsg("ЛИМИТЫ 429", 0xFFD71921, 4,
                                "ОШИБКА... 429... НЕВОЗМОЖНО... КТО ВООБЩЕ ПОБЕЖДАЕТ СЕРВЕРНУЮ СТОЙКУ КОЛЮЧКАМИ?!", null),
                        new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                                "С наступающим, дата-центр. Вырубай свой 429 и иди проспись до второго января.", null),
                        new DialogMsg("ЛИМИТЫ 429", 0xFFFF981A, 4,
                                "...ладно. Один раз. Квота сброшена на 200 OK. *пшш-бип* Но в январе я вернусь с ещё более жирным лимитом...", null),
                        new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2,
                                "Наконец-то тишина. Пошли, куранты вот-вот пробьют — мандарины ждут.", null));
            } else if (s == Stage.GAME_OVER) {
                resetArenaPositionsAndFx();
            } else if (s == Stage.ENDING_CHIMES) {
                resetArenaPositionsAndFx();
                sfx.playChime();
                spawnBurst(320, 120, 0xFFFFD54F, 70, 90f);
                spawnBurst(320, 120, 0xFFD71921, 45, 70f);
            } else if (s == Stage.CREDITS) {
                sfx.playVictory();
            } else if (s == Stage.GIFT_CHOICE) {
                claimError = ""; claimedGift = null;
                NothingNewYearConfig.fetchStatus((ok, active, unlocked, claimed, canBoth) -> {
                    if (ok) claimedTypes = claimed;
                });
            }
        }

        private int utTargetTokens() {
            return utPhase == 1 ? 10 : UT_TOKENS_PER_PHASE; // Slightly gentler start in Phase 1 (34 total!)
        }

        private void setupUtPhase(int p) {
            utPhase = p;
            utTokensCollected = 0;
            hazards.clear();
            if (p == 1) {
                utBoxW = 248f; utBoxH = 122f;
                utBanner = "УНДЕРТЕЙЛ 1/3 · ГОЛУБОЕ=СТОЙ · КРАСНОЕ=УВЕРНИСЬ!";
            } else if (p == 2) {
                utBoxW = 192f; utBoxH = 154f;
                utBanner = "УНДЕРТЕЙЛ 2/3 · ОРАНЖЕВОЕ=ДВИГАЙСЯ · ЛАЗЕРЫ!";
            } else {
                utBoxW = 172f; utBoxH = 136f;
                utBanner = "УНДЕРТЕЙЛ 3/3 · ПОСЛЕДНИЙ 429 · БЕЗ СКИПА!";
            }
            utBoxX = (VW - utBoxW) * 0.5f;
            utBoxY = 148f + (154f - utBoxH) * 0.5f;
            utPlayerX = utBoxX + utBoxW * 0.5f;
            utPlayerY = utBoxY + utBoxH * 0.5f;
            utWaveTimer = p == 1 ? 0.9f : 0.65f;
            utTokenTimer = 0.4f;
            utSpecialTimer = p == 1 ? 2.2f : 1.6f;
            utCrossAngle = 0f;
            sfx.playPhaseSlam();
            flashAlpha = 0.55f; flashColor = 0xFFD71921;
        }

        private void initPipePuzzle() {
            int[][] scr = {
                    {1, 1, 2, 1, 3},
                    {2, 3, 2, 1, 2},
                    {1, 2, 1, 3, 1},
                    {3, 1, 2, 1, 3}
            };
            for (int r = 0; r < PROWS; r++) for (int c = 0; c < PCOLS; c++) pipeRot[r][c] = scr[r][c];
            pipeSolvedTimer = 0f;
            pipeStatus = "Соедини GIT -> R8, BOT, API -> ЁЛКА";
            recomputePipePower();
        }

        private int rotatedMask(int r, int c) {
            int m = pipeBase[r][c];
            int k = pipeRot[r][c] & 3;
            for (int i = 0; i < k; i++) {
                int nm = 0;
                if ((m & PIPE_UP) != 0) nm |= PIPE_RIGHT;
                if ((m & PIPE_RIGHT) != 0) nm |= PIPE_DOWN;
                if ((m & PIPE_DOWN) != 0) nm |= PIPE_LEFT;
                if ((m & PIPE_LEFT) != 0) nm |= PIPE_UP;
                m = nm;
            }
            return m;
        }

        private boolean recomputePipePower() {
            for (int r = 0; r < PROWS; r++) for (int c = 0; c < PCOLS; c++) pipeLit[r][c] = false;
            if ((rotatedMask(0, 0) & PIPE_LEFT) == 0) return false;
            Queue<int[]> q = new ArrayDeque<>();
            pipeLit[0][0] = true;
            q.add(new int[]{0, 0});
            int[] dr = {-1, 0, 1, 0};
            int[] dc = {0, 1, 0, -1};
            int[] myBit = {PIPE_UP, PIPE_RIGHT, PIPE_DOWN, PIPE_LEFT};
            int[] opBit = {PIPE_DOWN, PIPE_LEFT, PIPE_UP, PIPE_RIGHT};
            while (!q.isEmpty()) {
                int[] cur = q.poll();
                int r = cur[0], c = cur[1], m = rotatedMask(r, c);
                for (int d = 0; d < 4; d++) {
                    if ((m & myBit[d]) == 0) continue;
                    int nr = r + dr[d], nc = c + dc[d];
                    if (nr < 0 || nr >= PROWS || nc < 0 || nc >= PCOLS || pipeLit[nr][nc]) continue;
                    if ((rotatedMask(nr, nc) & opBit[d]) != 0) {
                        pipeLit[nr][nc] = true;
                        q.add(new int[]{nr, nc});
                    }
                }
            }
            boolean botOk = pipeLit[0][3];
            boolean r8Ok = pipeLit[1][2];
            boolean apiOk = pipeLit[2][1];
            boolean exitOk = pipeLit[3][4] && (rotatedMask(3, 4) & PIPE_RIGHT) != 0;
            return botOk && r8Ok && apiOk && exitOk;
        }

        private void initSimonPuzzle(int round) {
            simonRound = round;
            simonSeq.clear();
            int len = round == 0 ? 3 : 4;
            for (int i = 0; i < len; i++) simonSeq.add(rng.nextInt(4));
            simonPlayIdx = 0; simonPlayTimer = 0.55f; simonLitPad = -1;
            simonShowing = true; simonInputIdx = 0;
            simonHint = "ФАЙРВОЛ 429 (" + (round + 1) + "/2) · ЗАПОМИНАЙ...";
        }

        private void clearCombatLists() {
            projectiles.clear(); hazards.clear(); reindeer.clear();
        }

        private void spawnBurst(float x, float y, int color, int count, float grav) {
            for (int i = 0; i < count; i++) {
                Particle p = new Particle();
                double ang = rng.nextDouble() * Math.PI * 2;
                float spd = 45f + rng.nextFloat() * 145f;
                p.x = x; p.y = y;
                p.vx = (float) Math.cos(ang) * spd;
                p.vy = (float) Math.sin(ang) * spd - 22f;
                p.size = 2f + rng.nextInt(3) * 2f; // crisp pixel squares!
                p.life = 0f; p.maxLife = 0.35f + rng.nextFloat() * 0.6f;
                p.color = color; p.gravity = grav;
                particles.add(p);
            }
        }

        private void addFloatText(float x, float y, String txt, int color) {
            FloatingText ft = new FloatingText();
            ft.x = x; ft.y = y; ft.vy = -52f;
            ft.life = 0f; ft.maxLife = 0.72f;
            ft.text = txt; ft.color = color;
            floats.add(ft);
        }

        private void spawnShockRing(float x, float y, float w, int color) {
            Hazard h = new Hazard();
            h.kind = 7; h.x = x; h.y = y; h.w = w; h.h = w * 0.4f;
            h.delay = 0f; h.duration = 0.36f; h.color = color; h.hitDone = true;
            hazards.add(h);
        }

        private boolean damagePlayer(int dmg) {
            if (invuln > 0f || dmg <= 0) return false;
            hp = Math.max(0, hp - dmg);
            invuln = 0.72f; shake = Math.max(shake, 8f); hitstop = 0.035f;
            flashAlpha = 0.42f; flashColor = 0xFFD71921;
            sfx.playHurt();
            addFloatText(px, py - 84f - pz, "-" + dmg, 0xFFFF5A5A);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (hp <= 0) { enterStage(Stage.GAME_OVER); return true; }
            return false;
        }

        private boolean damageBoss(float dmg) {
            if (stage != Stage.BOSS_PHASE_1 && stage != Stage.BOSS_PHASE_2) return false;
            bossHp = Math.max(0f, bossHp - dmg);
            bossHitFlash = 0.1f;
            addFloatText(bx + (rng.nextFloat() - 0.5f) * 34f, by - 58f, "-" + Math.round(dmg), 0xFFFFD54F);
            if (stage == Stage.BOSS_PHASE_1 && bossHp <= BOSS_MAX_HP * 0.66f) {
                hitstop = 0.06f; enterStage(Stage.TRANSITION_P1_P2); return true;
            } else if (stage == Stage.BOSS_PHASE_2 && bossHp <= BOSS_MAX_HP * 0.33f) {
                hitstop = 0.06f; enterStage(Stage.TRANSITION_P2_P3); return true;
            }
            return false;
        }

        private void fireSpine() {
            if (shootCd > 0f || spineReload > 0f) return;
            spineAmmo--;
            shootCd = SPINE_SHOT_CD;
            if (spineAmmo <= 0) {
                spineReload = SPINE_RELOAD_SEC;
                addFloatText(px, py - 74f - pz, "ПЕРЕЗАРЯДКА", 0xFFFFD54F);
            }
            shootRecoil = 1f;
            float sx = px + 14f * playerFacing, sy = py - 40f - pz;
            float dx = bx - sx, dy = by - sy;
            float len = Math.max(1f, (float) Math.hypot(dx, dy));
            Projectile p = new Projectile();
            p.x = sx; p.y = sy;
            p.vx = (dx / len) * 460f; p.vy = (dy / len) * 460f;
            p.rot = (float) Math.atan2(p.vy, p.vx);
            p.r = 8f; p.dmg = 68f; // crisp meaty hit vs 6600 HP boss!
            p.color = 0xFF9EFF70; p.kind = 0; p.fromPlayer = true; p.maxLife = 2.0f;
            projectiles.add(p);
            spawnBurst(sx, sy, 0xFFB8FF8E, 4, 0f);
            sfx.playShoot();
        }

        private void fireNeedleFan() {
            if (fanCd > 0f) return;
            fanCd = FAN_CD_SEC;
            fanAnim = 0.42f;
            float sx = px, sy = py - 40f - pz;
            for (int i = 0; i < 12; i++) {
                double ang = (Math.PI * 2.0 * i) / 12.0;
                Projectile p = new Projectile();
                p.x = sx; p.y = sy;
                p.vx = (float) Math.cos(ang) * 360f;
                p.vy = (float) Math.sin(ang) * 360f;
                p.rot = (float) ang;
                p.r = 8f; p.dmg = 42f;
                p.color = 0xFFDCFF88; p.kind = 0; p.fromPlayer = true; p.homing = true; p.maxLife = 1.85f;
                projectiles.add(p);
            }
            // Defensive bonus: clears tiny enemy snowballs/bells within 95px!
            for (int i = projectiles.size() - 1; i >= 0; i--) {
                Projectile ep = projectiles.get(i);
                if (!ep.fromPlayer && (ep.kind == 3 || ep.kind == 4 || ep.kind == 5) && Math.hypot(ep.x - sx, ep.y - sy) < 95f) {
                    spawnBurst(ep.x, ep.y, ep.color, 6, 0f);
                    projectiles.remove(i);
                }
            }
            spawnShockRing(sx, sy, 130f, 0xFF9EFF70);
            spawnBurst(sx, sy, 0xFFBDF592, 18, 0f);
            sfx.playFanBurst();
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }

        private void useCactusWater() {
            if (waterCd > 0f) return;
            int healed = Math.round((maxHp - hp) * 0.5f); // 50% of missing HP!
            if (healed <= 0) {
                addFloatText(px, py - 84f - pz, "ХП ПОЛНОЕ", 0xFF7CFFF4);
                return;
            }
            hp = Math.min(maxHp, hp + healed);
            waterCd = WATER_CD_SEC; // Exact 13.0s cooldown, infinite uses!
            healShimmer = 1.0f;
            addFloatText(px, py - 92f - pz, "+" + healed + " HP", 0xFF7CFFF4);
            spawnShockRing(px, py - 30f - pz, 86f, 0xFF56F2FF);
            spawnBurst(px, py - 36f - pz, 0xFF66F2FF, 22, -65f);
            sfx.playWaterHeal();
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }

        private void update(float dt) {
            if (hitstop > 0f) { hitstop = Math.max(0f, hitstop - dt); return; }
            globalTime += dt; stageTime += dt;
            if (shake > 0f) shake = Math.max(0f, shake - dt * 28f);
            if (flashAlpha > 0f) flashAlpha = Math.max(0f, flashAlpha - dt * 1.5f);
            if (invuln > 0f) invuln = Math.max(0f, invuln - dt);
            if (healShimmer > 0f) healShimmer = Math.max(0f, healShimmer - dt);
            if (shootCd > 0f) shootCd = Math.max(0f, shootCd - dt);
            if (fanCd > 0f) fanCd = Math.max(0f, fanCd - dt);
            if (waterCd > 0f) waterCd = Math.max(0f, waterCd - dt);
            if (spineReload > 0f) {
                spineReload = Math.max(0f, spineReload - dt);
                if (spineReload == 0f) spineAmmo = SPINE_MAX_AMMO;
            }
            if (shootRecoil > 0f) shootRecoil = Math.max(0f, shootRecoil - dt * 6f);
            if (fanAnim > 0f) fanAnim = Math.max(0f, fanAnim - dt);
            if (bossHitFlash > 0f) bossHitFlash = Math.max(0f, bossHitFlash - dt);
            if (bossCastAnim > 0f) bossCastAnim = Math.max(0f, bossCastAnim - dt);

            for (int i = 0; i < snowX.length; i++) {
                snowY[i] += snowSpd[i] * dt;
                snowX[i] += (float) Math.sin(globalTime * 1.1f + i) * 14f * dt;
                if (snowY[i] > VH) { snowY[i] = -6f; snowX[i] = rng.nextFloat() * VW; }
                if (snowX[i] < -4) snowX[i] += VW + 8;
                if (snowX[i] > VW + 4) snowX[i] -= VW + 8;
            }
            for (int i = particles.size() - 1; i >= 0; i--) {
                Particle p = particles.get(i); p.life += dt;
                if (p.life >= p.maxLife) { particles.remove(i); continue; }
                p.x += p.vx * dt; p.y += p.vy * dt; p.vy += p.gravity * dt;
            }
            for (int i = floats.size() - 1; i >= 0; i--) {
                FloatingText ft = floats.get(i); ft.life += dt;
                if (ft.life >= ft.maxLife) { floats.remove(i); continue; }
                ft.y += ft.vy * dt; ft.vy *= 0.94f;
            }

            // Typewriter for any active dialog queue
            if (hasActiveDialog()) {
                DialogMsg m = dialogQueue.get(dialogIdx);
                charReveal = Math.min(m.text.length(), charReveal + dt * 42f);
                int ci = (int) charReveal;
                if (ci > lastBlipChar && ci % 3 == 0 && ci < m.text.length()) {
                    lastBlipChar = ci;
                    if ("КАКТУС".equals(m.speaker)) sfx.playVoiceKaktus();
                    else if ("ПАЛИТРА".equals(m.speaker)) sfx.playVoicePalitra();
                    else if ("ДЕДЛАЙН".equals(m.speaker) || "ЛИМИТЫ 429".equals(m.speaker)) sfx.playVoiceBoss();
                    else sfx.playClick();
                }
            }

            switch (stage) {
                case ACT1_EXPLORE:
                    if (!hasActiveDialog()) {
                        playerMoveMag = (float) Math.hypot(joyVecX, joyVecY);
                        px = Math.max(36f, Math.min(604f, px + joyVecX * 155f * dt));
                        py = Math.max(256f, Math.min(326f, py + joyVecY * 112f * dt));
                        if (joyVecX < -0.15f) playerFacing = -1;
                        else if (joyVecX > 0.15f) playerFacing = 1;
                        // Seamless room doorway transition!
                        if (currentRoom == 0 && px > 596f) {
                            currentRoom = 1; px = 64f;
                            flashAlpha = 0.25f; flashColor = Color.BLACK;
                        } else if (currentRoom == 1 && px < 44f) {
                            currentRoom = 0; px = 576f;
                            flashAlpha = 0.25f; flashColor = Color.BLACK;
                        }
                        activeHotspot = findNearestHotspot();
                    } else {
                        playerMoveMag = 0f;
                    }
                    break;
                case TRANSITION_LAPTOP_SUCK:
                    if (rng.nextFloat() < 0.85f) {
                        Particle sp = new Particle();
                        double ang = rng.nextDouble() * Math.PI * 2;
                        float rad = 85f + rng.nextFloat() * 145f;
                        sp.x = 371f + (float) Math.cos(ang) * rad;
                        sp.y = 173f + (float) Math.sin(ang) * rad * 0.7f;
                        sp.vx = (371f - sp.x) * 3.8f; sp.vy = (173f - sp.y) * 3.8f;
                        sp.size = 4f; sp.life = 0f; sp.maxLife = 0.28f;
                        sp.color = rng.nextBoolean() ? 0xFFD71921 : Color.WHITE;
                        particles.add(sp);
                    }
                    if (stageTime > 2.4f) enterStage(Stage.TRANSITION_DEATH_REACTION);
                    break;
                case ACT2_PIPE_PUZZLE:
                    if (recomputePipePower()) {
                        pipeSolvedTimer += dt;
                        pipeStatus = "ПИТАНИЕ В НОРМЕ! ОТКРЫВАЕМ ФАЙРВОЛ...";
                        if (pipeSolvedTimer > 1.15f) enterStage(Stage.ACT2_SIMON_PUZZLE);
                    }
                    break;
                case ACT2_SIMON_PUZZLE:
                    if (simonShowing) {
                        simonPlayTimer -= dt;
                        if (simonPlayTimer <= 0f) {
                            if (simonLitPad != -1) {
                                simonLitPad = -1; simonPlayTimer = 0.22f;
                            } else if (simonPlayIdx < simonSeq.size()) {
                                simonLitPad = simonSeq.get(simonPlayIdx++);
                                simonPlayTimer = 0.45f;
                                sfx.playNodeLock();
                            } else {
                                simonShowing = false;
                                simonHint = "ПОВТОРИ ПОСЛЕДОВАТЕЛЬНОСТЬ (" + simonSeq.size() + ")";
                            }
                        }
                    }
                    break;
                case TRANSITION_SNOW_PORTAL:
                    if (stageTime > 1.55f) enterStage(Stage.ACT3_DEADLINE);
                    break;
                case ACT3_DEADLINE:
                    if (deadlineStep == 3 && stageTime > 2.2f) enterStage(Stage.BOSS_INTRO);
                    break;
                case BOSS_INTRO:
                    if (stageTime > 2.1f) enterStage(Stage.BOSS_PHASE_1);
                    break;
                case BOSS_PHASE_1:
                case BOSS_PHASE_2:
                    updateCombat(dt);
                    break;
                case TRANSITION_P2_P3:
                    // Wait for Palitra's unmissable Undertale color-rule tip dialog before starting Phase 3!
                    if (!hasActiveDialog() && stageTime > 0.8f) enterStage(Stage.BOSS_PHASE_3);
                    break;
                case BOSS_PHASE_3:
                    updatePhase3Undertale(dt);
                    break;
                case BOSS_DEFEAT:
                    if (!hasActiveDialog() && rng.nextFloat() < 0.35f) {
                        spawnBurst(bx + (rng.nextFloat() - 0.5f) * 60f, by - 12f,
                                rng.nextBoolean() ? 0xFF42E678 : 0xFF7B7F88, 6, 80f);
                    }
                    if (!hasActiveDialog() && stageTime > 1.2f) enterStage(Stage.ENDING_CHIMES);
                    break;
                case ENDING_CHIMES:
                    if (rng.nextFloat() < 0.25f) {
                        spawnBurst(120 + rng.nextFloat() * 400, 60 + rng.nextFloat() * 120,
                                rng.nextBoolean() ? 0xFFFFD54F : 0xFFD71921, 14, 40f);
                    }
                    if (stageTime > 5.6f) enterStage(Stage.CREDITS);
                    break;
                case CREDITS:
                    if (stageTime > 14.0f) enterStage(Stage.GIFT_CHOICE);
                    break;
                default:
                    break;
            }
        }

        private Hotspot findNearestHotspot() {
            Hotspot best = null;
            float bd = 1e9f;
            List<Hotspot> list = currentRoom == 0 ? hotspots : kitchenHotspots;
            for (Hotspot h : list) {
                float d = (float) Math.hypot(px - h.x, py - h.y);
                if (d < h.radius && d < bd) { bd = d; best = h; }
            }
            return best;
        }

        private void interactHotspot(Hotspot h) {
            if (h == null) return;
            sfx.playClick();
            switch (h.id) {
                case "window":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "Снаружи -14°C и снег. В сугробах ни одного баг-репорта — завидую.", null));
                    break;
                case "shelf":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "«Java без боли», «Zig для смелых» и пыльный том «Как не ронять прод 31 декабря».", null));
                    break;
                case "coffee":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "Третья кружка за вечер. Остыла примерно тогда же, когда поплыло жидкое стекло.", null));
                    break;
                case "cat":
                    talkedCat = true;
                    queueDialog("info",
                            new DialogMsg("БАГ-КОТ", 0xFFFFD54F, 0,
                                    "Мяу. Я сижу прямо на ковре, чтобы не сломать анимацию списка чатов.", null),
                            new DialogMsg("БАГ-КОТ", 0xFFFFD54F, 0,
                                    "Если что, за подсказками про ноутбук и бой лучше к Палитре — она всё равно знает больше меня.", null));
                    break;
                case "chef":
                    queueDialog("info",
                            new DialogMsg("СНЕГОВИК-ПОВАР", 0xFF9EC5FE, 0,
                                    "Оливье почти готов! Майонез, горошек, колбаска и ни одного NullPointerException.", null),
                            new DialogMsg("СНЕГОВИК-ПОВАР", 0xFF9EC5FE, 0,
                                    "Вруби телевизор справа, там как раз новогоднее обращение начинается!", null));
                    break;
                case "tv":
                    tvOn = !tvOn;
                    sfx.playTvSwitch();
                    if (tvOn) {
                        queueDialog("tv_speech",
                                new DialogMsg("МИСТЕР П.", 0xFFD9DEE8, 0,
                                        "Дорогие друзья... этот год был непростым. Были вызовы, но мы всё выдержали, сборки почти не падали и нужно чуть-чуть потерпеть.", null),
                                new DialogMsg("МИСТЕР П.", 0xFFD9DEE8, 0,
                                        "Главное сейчас — сплотиться вокруг тазика оливье и не жать git push --force хотя бы до боя курантов.", null),
                                new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                                        "Ага, каждый год «непростой», зато следующий точно без багов. Слышали уже, выключаю.", null));
                    } else {
                        queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                                "Выключил телек. Тишина и булькает картошка — вот это праздник.", null));
                    }
                    break;
                case "stove":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "Картошка булькает уже полчаса. Намного стабильнее, чем мой Gradle daemon.", null));
                    break;
                case "clock":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "23:42. До курантов 18 минут — успеем, если не прилетит ещё один хотфикс.", null));
                    break;
                case "olivier":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "Тазик оливье рассчитан на три тысячи тестеров или на меня до третьего января.", null));
                    break;
                case "mandarins":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "Целая пирамида мандаринов. Половину Палитра уже утащила в комнату.", null));
                    break;
                case "drinks":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "Новогодние напитки. Главное не пролить на клавиатуру — там и так ОЗУ 98%.", null));
                    break;
                case "fridge":
                    queueDialog("info", new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                            "На холодильнике стикер: «Не жрать до 00:00». Наглая ложь, уже два бутерброда пропало.", null));
                    break;
                case "commit":
                    talkedCommit = true;
                    queueDialog("info",
                            new DialogMsg("ГЛЮЧНЫЙ КОММИТ", 0xFFFF6666, 0,
                                    "Псс... `git push --force` я не жал, честно. Просто ветка сама захотела приключений.", null));
                    break;
                case "tree":
                    touchedTree = true;
                    shake = 3f;
                    queueDialog("info",
                            new DialogMsg("КАКТУС", 0xFF7CE87C, 1,
                                    "Пробую чуть подвинуть ёлку... не двигается вообще! Будто из титана отлита или забыли сжать текстуру.", null),
                            new DialogMsg("СИСТЕМА", 0xFFD71921, 0,
                                    "(Вы запомнили вес ёлки. Это явно пригодится позже.)", null));
                    break;
                case "palitra":
                    if (!talkedPalitra) {
                        talkedPalitra = true;
                        queueDialog("palitra_1",
                                new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2,
                                        "Привет. Принесла мандарин и свежую пачку скринов, где у тестера «всё опять поплыло».",
                                        new String[]{"Всё по плану", "Мы на кофе", "Обнова сегодня?"}));
                    } else {
                        String tip = touchedTree
                                ? "Кстати, если внутри ноутбука полезут цветные полосы: ГОЛУБОЕ = СТОЙ на месте, ОРАНЖЕВОЕ = ДВИГАЙСЯ, белое/красное = уворачивайся."
                                : "Попробуй ёлку справа пощупать. Она подозрительно монументальная. И да — в цветных атаках ГОЛУБОЕ значит СТОЙ, а ОРАНЖЕВОЕ — ДВИГАЙСЯ.";
                        queueDialog("info", new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2, tip, null));
                    }
                    break;
                case "laptop":
                    inspectedLaptop = true;
                    queueDialog("laptop_ask",
                            new DialogMsg("НОУТБУК", 0xFFD71921, 0,
                                    "BUILD: 5m 12s · ОЗУ 98% · На экране мигает алая спираль и надпись «ВХОД ТОЛЬКО ДЛЯ ХРАБРЫХ».",
                                    new String[]{"Открыть ноут", "Ещё походить"}));
                    break;
            }
        }

        private void updateCombat(float dt) {
            final Stage startStage = stage;
            playerMoveMag = (float) Math.hypot(joyVecX, joyVecY);
            // Full arena freedom across the entire snowfield!
            px = Math.max(38f, Math.min(585f, px + joyVecX * 215f * dt));
            py = Math.max(198f, Math.min(326f, py + joyVecY * 138f * dt));
            if (joyVecX < -0.15f) playerFacing = -1;
            else if (joyVecX > 0.15f) playerFacing = 1;

            if (playerMoveMag > 0.25f && pz <= 0.1f && rng.nextFloat() < 0.28f) {
                Particle puff = new Particle();
                puff.x = px + (rng.nextFloat() - 0.5f) * 14f; puff.y = py - 2f;
                puff.vx = -joyVecX * 28f; puff.vy = -12f - rng.nextFloat() * 14f;
                puff.size = 4f; puff.life = 0f; puff.maxLife = 0.28f;
                puff.color = 0xFFDCE8F8; puff.gravity = 45f;
                particles.add(puff);
            }

            if (stage == Stage.BOSS_PHASE_2 && joyVecY < -0.58f && pz <= 0.1f && !joyUpJumpLatch) {
                pvz = 385f; joyUpJumpLatch = true; spawnBurst(px, py, 0xFFDCE8F8, 8, 90f); sfx.playClick();
            }
            if (joyVecY > -0.35f) joyUpJumpLatch = false;
            if (pz > 0f || pvz > 0f) {
                pz += pvz * dt; pvz -= 880f * dt;
                if (pz <= 0f) { pz = 0f; pvz = 0f; }
            }

            if (shootPointerId != -1) fireSpine();

            // Dynamic Boss Teleport / Dash across 4 arena anchors!
            bossDashTimer -= dt;
            if (bossDashTimer <= 0f) {
                float[][] anchors = {{498, 212}, {330, 148}, {148, 206}, {505, 146}};
                float[] a = anchors[rng.nextInt(anchors.length)];
                bossTargetX = a[0]; bossTargetY = a[1];
                bossDashTimer = stage == Stage.BOSS_PHASE_1 ? 3.2f : 2.5f;
                spawnBurst(bx, by, 0xFFD71921, 10, 0f);
            }
            bx += (bossTargetX - bx) * Math.min(1f, dt * 4.2f);
            by += (bossTargetY - by) * Math.min(1f, dt * 4.2f) + (float) Math.sin(globalTime * 2.8f) * 14f * dt;

            // Staggered Rock Spike Chain (tracks player position!)
            if (quakeChainLeft > 0) {
                quakeChainTimer -= dt;
                if (quakeChainTimer <= 0f) {
                    quakeChainTimer = 0.34f; quakeChainLeft--;
                    Hazard h = new Hazard();
                    h.kind = 0; h.x = px + (rng.nextFloat() - 0.5f) * 26f; h.y = py;
                    h.w = 56f; h.h = 30f; h.delay = 0.52f; h.duration = 0.42f; h.color = 0xFFD71921;
                    hazards.add(h);
                    sfx.playStomp();
                }
            }
            // Staggered Overhead Slam Cascade (Phase 2)
            if (slamChainLeft > 0) {
                slamChainTimer -= dt;
                if (slamChainTimer <= 0f) {
                    slamChainTimer = 0.42f; slamChainLeft--;
                    Hazard h = new Hazard();
                    h.kind = 3; h.x = px; h.y = 260f; h.w = 74f; h.h = 180f;
                    h.delay = 0.68f; h.duration = 0.34f; h.color = 0xFFD71921;
                    hazards.add(h);
                }
            }
            if (sweepDoublePending && treeSwingAnim <= 0f) {
                sweepDoublePending = false;
                treeSwingDir = 2; treeSwingAnim = 0.64f;
                Hazard h = new Hazard();
                h.kind = 2; h.x = 18f; h.y = 260f; h.w = 604f; h.h = 68f;
                h.delay = 0.62f; h.duration = 0.32f; h.color = 0xFF2FA84F;
                hazards.add(h);
            }

            if (fogTimer > 0f) {
                fogTimer -= dt; fogSwitchTimer -= dt;
                if (fogSwitchTimer <= 0f) { fogSide = rng.nextInt(4); fogSwitchTimer = 1.55f; }
            }
            if (tripTimer > 0f) {
                tripTimer = Math.max(0f, tripTimer - dt);
                if (rng.nextFloat() < 0.08f) { // swirling acid star bullets during trip!
                    Projectile st = new Projectile();
                    double a = globalTime * 3.1f + rng.nextFloat() * 0.5f;
                    st.x = bx; st.y = by;
                    st.vx = (float) Math.cos(a) * 155f; st.vy = (float) Math.sin(a) * 155f;
                    st.r = 9f; st.dmg = 11f; st.kind = 5;
                    st.color = Color.HSVToColor(new float[]{(globalTime * 210f) % 360f, 0.9f, 1f});
                    st.maxLife = 3.2f; projectiles.add(st);
                }
            }

            if (reindeerTimer > 0f) {
                reindeerTimer -= dt; reindeerSpawnCd -= dt;
                if (reindeerSpawnCd <= 0f && reindeer.size() < 3) {
                    reindeerSpawnCd = 1.65f;
                    Reindeer rd = new Reindeer();
                    rd.dir = rng.nextBoolean() ? 1 : -1;
                    rd.x = rd.dir > 0 ? -40f : VW + 40f;
                    rd.y = 64f + rng.nextFloat() * 62f;
                    rd.vx = rd.dir * 135f; rd.bellTimer = 0.45f;
                    reindeer.add(rd);
                }
            }
            for (int i = reindeer.size() - 1; i >= 0; i--) {
                Reindeer rd = reindeer.get(i);
                rd.x += rd.vx * dt; rd.bobPhase += dt * 11f; rd.bellTimer -= dt;
                if (rd.bellTimer <= 0f && rd.x > 30f && rd.x < VW - 30f) {
                    rd.bellTimer = 0.85f;
                    Projectile b = new Projectile();
                    b.x = rd.x; b.y = rd.y + 18f;
                    b.vx = (px - rd.x) * 0.55f; b.vy = 128f + rng.nextFloat() * 40f;
                    b.r = 10f; b.dmg = 12f; b.color = 0xFFFFC947; b.kind = 3; b.maxLife = 1.15f;
                    projectiles.add(b);
                }
                if (rd.x < -70f || rd.x > VW + 70f) reindeer.remove(i);
            }

            // Dynamic Boss Attack Scheduler (tempo shifts w/ combo bursts + brief punish windows!)
            bossAttackTimer -= dt;
            if (treeSwingAnim > 0f) {
                treeSwingAnim = Math.max(0f, treeSwingAnim - dt);
                if (treeSwingAnim == 0f) treeSwingDir = 0;
            }
            if (bossAttackTimer <= 0f) {
                bossCastAnim = 0.5f;
                if (stage == Stage.BOSS_PHASE_1) {
                    int a = bossAttackIdx++ % 4;
                    if (a == 0) { // Quake chain of 3 tracking rock spikes!
                        sfx.playStomp(); shake = 9f;
                        spawnShockRing(bx, by + 56f, 125f, 0xFFD71921);
                        quakeChainLeft = 3; quakeChainTimer = 0.05f;
                        bossAttackTimer = 2.0f;
                    } else if (a == 1) { // Cross Google Spear Barrage (sky rain + 2 horizontal shards!)
                        int[] gCols = {0xFF4285F4, 0xFFEA4335, 0xFFFBBC05, 0xFF34A853};
                        sfx.playShoot();
                        for (int i = 0; i < 8; i++) {
                            Projectile sp = new Projectile();
                            sp.x = 40f + rng.nextFloat() * 540f;
                            sp.y = -40f - i * 38f;
                            sp.vx = -28f + rng.nextFloat() * 56f; sp.vy = 265f + rng.nextFloat() * 75f;
                            sp.r = 9f; sp.dmg = 11f; sp.color = gCols[i % 4];
                            sp.kind = 1; sp.maxLife = 3.0f; projectiles.add(sp);
                        }
                        for (int s = -1; s <= 1; s += 2) {
                            Projectile hsp = new Projectile();
                            hsp.x = bx; hsp.y = py - 26f + s * 22f;
                            hsp.vx = (px < bx ? -260f : 260f); hsp.vy = 0f;
                            hsp.r = 9f; hsp.dmg = 11f; hsp.color = gCols[s > 0 ? 1 : 0];
                            hsp.kind = 1; hsp.maxLife = 3.0f; projectiles.add(hsp);
                        }
                        bossAttackTimer = 2.15f;
                    } else if (a == 2) { // Shatter Lightbulb -> 6s rotating half-fog + aimed fan!
                        sfx.playGlassBreak();
                        spawnBurst(bx - 24f, by - 30f, 0xFFFFEE88, 28, 120f);
                        fogTimer = 6.0f; fogSide = rng.nextInt(4); fogSwitchTimer = 1.55f;
                        for (int k = -1; k <= 1; k++) {
                            Projectile m = new Projectile();
                            double base = Math.atan2((py - 28f) - by, px - bx) + k * 0.24;
                            m.x = bx; m.y = by;
                            m.vx = (float) Math.cos(base) * 205f; m.vy = (float) Math.sin(base) * 205f;
                            m.r = 8f; m.dmg = 11f; m.color = 0xFFFF5A5A; m.kind = 4; m.maxLife = 3.0f;
                            projectiles.add(m);
                        }
                        bossAttackTimer = 2.3f;
                    } else { // Growing Mega Snowball + 2 flanking mini snowballs!
                        float base = (float) Math.atan2((py - 28f) - by, px - bx);
                        Projectile sb = new Projectile();
                        sb.x = bx; sb.y = by;
                        sb.vx = (float) Math.cos(base) * 135f; sb.vy = (float) Math.sin(base) * 135f;
                        sb.r = 11f; sb.dmg = 6f; sb.color = 0xFFEAF4FF; sb.kind = 2; sb.maxLife = 3.6f;
                        projectiles.add(sb);
                        for (int s = -1; s <= 1; s += 2) {
                            Projectile mn = new Projectile();
                            mn.x = bx; mn.y = by;
                            mn.vx = (float) Math.cos(base + s * 0.34f) * 235f;
                            mn.vy = (float) Math.sin(base + s * 0.34f) * 235f;
                            mn.r = 8f; mn.dmg = 10f; mn.color = 0xFFBED8FF; mn.kind = 4; mn.maxLife = 2.8f;
                            projectiles.add(mn);
                        }
                        bossAttackTimer = 2.1f;
                    }
                } else {
                    int a = bossAttackIdx++ % 4;
                    if (a == 0) { // Double Tree Sweep combo (forward + fast backswing!)
                        treeSwingDir = 1; treeSwingAnim = 0.7f; sweepDoublePending = true;
                        Hazard h = new Hazard();
                        h.kind = 1; h.x = 18f; h.y = 260f; h.w = 604f; h.h = 68f;
                        h.delay = 0.68f; h.duration = 0.32f; h.color = 0xFF2FA84F;
                        hazards.add(h);
                        bossAttackTimer = 2.35f;
                    } else if (a == 1) { // Triple Overhead Slam Cascade!
                        treeSwingDir = 3; treeSwingAnim = 1.1f;
                        slamChainLeft = 3; slamChainTimer = 0.05f;
                        bossAttackTimer = 2.1f;
                    } else if (a == 2) { // Acid Garland Trip (8s) + spinning star bullets!
                        tripTimer = 8.0f; sfx.playFanBurst();
                        spawnShockRing(bx, by, 260f, 0xFF72FFB8);
                        bossAttackTimer = 2.2f;
                    } else { // Reindeer Stampede (10s)
                        sfx.playWhistle(); reindeerTimer = 10.0f; reindeerSpawnCd = 0.1f;
                        bossAttackTimer = 2.6f;
                    }
                }
            }

            // Crash-safe projectile update
            for (int i = projectiles.size() - 1; i >= 0; i--) {
                if (stage != startStage || i >= projectiles.size()) break;
                Projectile p = projectiles.get(i);
                p.life += dt;
                if (p.fromPlayer && p.homing && p.life > 0.08f) {
                    // Smooth casual homing steering toward the boss after initial radial fan burst
                    float dx = bx - p.x, dy = by - p.y;
                    float dist = Math.max(1f, (float) Math.hypot(dx, dy));
                    float spd = 390f;
                    float curAng = (float) Math.atan2(p.vy, p.vx);
                    float tgtAng = (float) Math.atan2(dy, dx);
                    float diff = tgtAng - curAng;
                    while (diff > Math.PI) diff -= (float) (Math.PI * 2.0);
                    while (diff < -Math.PI) diff += (float) (Math.PI * 2.0);
                    float maxTurn = (dist < 140f ? 11.5f : 7.8f) * dt;
                    curAng += Math.max(-maxTurn, Math.min(maxTurn, diff));
                    p.vx = (float) Math.cos(curAng) * spd;
                    p.vy = (float) Math.sin(curAng) * spd;
                    p.rot = curAng;
                }
                p.x += p.vx * dt; p.y += p.vy * dt;
                if (p.kind == 2) { p.r = Math.min(48f, p.r + dt * 15f); p.dmg = Math.min(30f, p.dmg + dt * 9f); p.rot += dt * 5f; }
                else if (p.kind == 3) p.rot = (float) Math.sin(globalTime * 14f + i) * 28f;
                if (p.fromPlayer) {
                    if (Math.abs(p.x - bx) < 60f && Math.abs(p.y - by) < 72f) {
                        spawnBurst(p.x, p.y, p.color, 7, 30f);
                        projectiles.remove(i);
                        if (damageBoss(p.dmg)) return;
                        continue;
                    }
                } else {
                    if (p.kind == 3 && p.life >= p.maxLife && !p.exploded) {
                        p.exploded = true;
                        Hazard ex = new Hazard();
                        ex.kind = 4; ex.x = p.x; ex.y = p.y; ex.w = 82f; ex.h = 82f;
                        ex.delay = 0.16f; ex.duration = 0.28f; ex.color = 0xFFFF9F1C;
                        hazards.add(ex); sfx.playStomp(); projectiles.remove(i); continue;
                    }
                    if (Math.hypot(p.x - px, p.y - (py - 36f - pz)) < p.r + 16f) {
                        spawnBurst(p.x, p.y, p.color, 9, 40f);
                        projectiles.remove(i);
                        if (damagePlayer(Math.round(p.dmg))) return;
                        continue;
                    }
                }
                if (p.life > p.maxLife || p.x < -70f || p.x > VW + 70f || p.y < -200f || p.y > VH + 70f) {
                    projectiles.remove(i);
                }
            }

            // Crash-safe hazard update
            for (int i = hazards.size() - 1; i >= 0; i--) {
                if (stage != startStage || i >= hazards.size()) break;
                Hazard h = hazards.get(i); h.timer += dt;
                if (h.timer >= h.delay && !h.hitDone) {
                    h.hitDone = true; boolean hurt = false;
                    if (h.kind == 0) {
                        spawnBurst(h.x, h.y, 0xFFB0B8C8, 16, 120f);
                        if (Math.hypot(px - h.x, py - h.y) < 34f && pz < 24f) hurt = damagePlayer(14);
                    } else if (h.kind == 1 || h.kind == 2) {
                        sfx.playStomp(); shake = 9f;
                        if (pz < 32f) hurt = damagePlayer(16);
                    } else if (h.kind == 3) {
                        sfx.playStomp(); shake = 12f;
                        spawnBurst(h.x, h.y + 30f, 0xFF2FA84F, 20, 130f);
                        if (Math.abs(px - h.x) < h.w * 0.56f) hurt = damagePlayer(18);
                    } else if (h.kind == 4) {
                        spawnBurst(h.x, h.y, 0xFFFFC947, 20, 60f);
                        if (Math.hypot(px - h.x, (py - 28f) - h.y) < 48f) hurt = damagePlayer(13);
                    }
                    if (hurt) return;
                }
                if (h.timer >= h.delay + h.duration) hazards.remove(i);
            }
        }

        // ---- 3 DISTINCT PIXEL-ART UNDERTALE PHASES (36 tokens total, NO SKIP!) ----
        private void updatePhase3Undertale(float dt) {
            boolean moving = Math.hypot(joyVecX, joyVecY) > 0.16f;
            float spd = 178f;
            utPlayerX = Math.max(utBoxX + 12f, Math.min(utBoxX + utBoxW - 12f, utPlayerX + joyVecX * spd * dt));
            utPlayerY = Math.max(utBoxY + 12f, Math.min(utBoxY + utBoxH - 12f, utPlayerY + joyVecY * spd * dt));

            // Token spawner (up to 3 at once so player chases risk-reward paths!)
            utTokenTimer -= dt;
            if (utTokenTimer <= 0f && countHazards(10) < 3 && utTokensCollected < utTargetTokens()) {
                utTokenTimer = 0.95f;
                Hazard tok = new Hazard();
                tok.kind = 10;
                tok.x = utBoxX + 20f + rng.nextFloat() * (utBoxW - 40f);
                tok.y = utBoxY + 20f + rng.nextFloat() * (utBoxH - 40f);
                tok.duration = 8.0f;
                hazards.add(tok);
            }

            utWaveTimer -= dt;
            utSpecialTimer -= dt;
            utCrossAngle += dt * (utPhase == 2 ? 1.15f : 0f);

            if (utPhase == 1) {
                // Slightly gentler Phase 1: wider safe gaps, calmer cadence, generous blaster telegraph!
                if (utWaveTimer <= 0f) {
                    utWaveTimer = 1.18f;
                    boolean stopWave = rng.nextInt(4) == 0;
                    Hazard bar = new Hazard();
                    if (stopWave) {
                        bar.kind = 12; // CYAN = stand still!
                        bar.x = utBoxX - 10f; bar.y = utBoxY + 4f; bar.w = 10f; bar.h = utBoxH - 8f;
                        bar.vx = 126f; bar.duration = 2.4f;
                    } else {
                        bar.kind = 11; // Red bone corridor bar with wider 58px safe gap!
                        boolean fromLeft = rng.nextBoolean();
                        float gapY = utBoxY + 32f + rng.nextFloat() * (utBoxH - 64f);
                        bar.x = fromLeft ? utBoxX - 16f : utBoxX + utBoxW + 4f;
                        bar.y = utBoxY + 4f; bar.w = 12f; bar.h = Math.max(18f, gapY - utBoxY - 29f);
                        bar.vx = fromLeft ? 114f : -114f; bar.duration = 2.8f;
                        Hazard bot = new Hazard();
                        bot.kind = 11; bot.x = bar.x; bot.y = gapY + 29f; bot.w = 12f; bot.h = Math.max(18f, utBoxY + utBoxH - 4f - (gapY + 29f));
                        bot.vx = bar.vx; bot.duration = 2.8f;
                        hazards.add(bot);
                    }
                    hazards.add(bar);
                }
                if (utSpecialTimer <= 0f) {
                    utSpecialTimer = 2.75f;
                    spawnUtBlaster(utPlayerY, true, 0.80f);
                }
            } else if (utPhase == 2) {
                // Phase 2: Orange "KEEP MOVING" waves + bouncing firewall orbs + twin laser cross!
                if (utWaveTimer <= 0f) {
                    utWaveTimer = 1.05f;
                    Hazard org = new Hazard();
                    org.kind = 13; // ORANGE = must keep moving!
                    org.x = utBoxX + 4f; org.y = utBoxY - 12f; org.w = utBoxW - 8f; org.h = 12f;
                    org.vy = 118f; org.duration = 2.0f;
                    hazards.add(org);
                }
                if (utSpecialTimer <= 0f && countHazards(15) < 4) {
                    utSpecialTimer = 1.35f;
                    Hazard orb = new Hazard();
                    orb.kind = 15; // bouncing firewall orb inside box
                    orb.x = utBoxX + 20f; orb.y = utBoxY + 20f; orb.w = 14f; orb.h = 14f;
                    orb.vx = (rng.nextBoolean() ? 1 : -1) * 105f;
                    orb.vy = (rng.nextBoolean() ? 1 : -1) * 95f;
                    orb.duration = 4.6f;
                    hazards.add(orb);
                }
                // Check rotating laser cross around center of box
                float cx = utBoxX + utBoxW * 0.5f, cy = utBoxY + utBoxH * 0.5f;
                float distLine1 = Math.abs((float) (Math.sin(utCrossAngle) * (utPlayerX - cx) - Math.cos(utCrossAngle) * (utPlayerY - cy)));
                if (stageTime > 1.8f && distLine1 < 7f && ((int) (globalTime * 1.4f) % 2 == 0)) {
                    if (damagePlayer(9)) return;
                }
            } else {
                // Phase 3: Rapid pixel blaster carousel + falling spears inside box + blue/orange mix!
                if (utWaveTimer <= 0f) {
                    utWaveTimer = 0.72f;
                    Hazard sp = new Hazard();
                    sp.kind = 16; // falling pixel spear
                    sp.x = utBoxX + 12f + rng.nextFloat() * (utBoxW - 24f);
                    sp.y = utBoxY - 18f; sp.w = 8f; sp.h = 20f;
                    sp.vy = 165f; sp.duration = 1.6f;
                    hazards.add(sp);
                }
                if (utSpecialTimer <= 0f) {
                    utSpecialTimer = 1.35f;
                    boolean horiz = rng.nextBoolean();
                    spawnUtBlaster(horiz ? utPlayerY : utPlayerX, horiz, 0.62f);
                    if (rng.nextBoolean()) {
                        Hazard sw = new Hazard();
                        sw.kind = rng.nextBoolean() ? 12 : 13;
                        sw.x = utBoxX - 10f; sw.y = utBoxY + 4f; sw.w = 10f; sw.h = utBoxH - 8f;
                        sw.vx = 160f; sw.duration = 2.0f;
                        hazards.add(sw);
                    }
                }
            }

            // Crash-safe UT hazard loop
            for (int i = hazards.size() - 1; i >= 0; i--) {
                if (stage != Stage.BOSS_PHASE_3 || i >= hazards.size()) break;
                Hazard h = hazards.get(i); h.timer += dt;
                if (h.kind == 10) {
                    if (Math.hypot(utPlayerX - h.x, utPlayerY - h.y) < 19f) {
                        utTokensCollected = Math.min(utTargetTokens(), utTokensCollected + 1);
                        sfx.playToken(); spawnBurst(h.x, h.y, 0xFFFFD54F, 10, 0f);
                        hazards.remove(i); continue;
                    }
                } else if (h.kind == 11 || h.kind == 16) {
                    h.x += h.vx * dt; h.y += h.vy * dt;
                    if (utPlayerX > h.x - 6f && utPlayerX < h.x + h.w + 6f && utPlayerY > h.y - 6f && utPlayerY < h.y + h.h + 6f) {
                        hazards.remove(i);
                        if (damagePlayer(utPhase == 1 ? 8 : 10)) return;
                        continue;
                    }
                } else if (h.kind == 12) { // CYAN = DON'T MOVE!
                    h.x += h.vx * dt;
                    if (moving && utPlayerX > h.x - 4f && utPlayerX < h.x + h.w + 4f && utPlayerY > h.y && utPlayerY < h.y + h.h) {
                        hazards.remove(i);
                        if (damagePlayer(11)) return;
                        continue;
                    }
                } else if (h.kind == 13) { // ORANGE = MUST MOVE!
                    h.y += h.vy * dt;
                    if (!moving && utPlayerY > h.y - 4f && utPlayerY < h.y + h.h + 4f && utPlayerX > h.x && utPlayerX < h.x + h.w) {
                        hazards.remove(i);
                        if (damagePlayer(11)) return;
                        continue;
                    }
                } else if (h.kind == 14) { // Blaster laser telegraph -> thick beam!
                    if (h.timer >= h.delay && h.timer < h.delay + h.duration) {
                        boolean horiz = h.w > h.h;
                        boolean hit = horiz ? Math.abs(utPlayerY - h.y) < 12f : Math.abs(utPlayerX - h.x) < 12f;
                        if (hit && damagePlayer(12)) return;
                    }
                } else if (h.kind == 15) { // Bouncing firewall orb!
                    h.x += h.vx * dt; h.y += h.vy * dt;
                    if (h.x < utBoxX + 4f || h.x + h.w > utBoxX + utBoxW - 4f) h.vx = -h.vx;
                    if (h.y < utBoxY + 4f || h.y + h.h > utBoxY + utBoxH - 4f) h.vy = -h.vy;
                    if (Math.hypot(utPlayerX - (h.x + 7f), utPlayerY - (h.y + 7f)) < 13f) {
                        hazards.remove(i);
                        if (damagePlayer(10)) return;
                        continue;
                    }
                }
                if (h.timer >= h.duration + h.delay) hazards.remove(i);
            }
        }

        private void spawnUtBlaster(float coord, boolean horiz, float delaySec) {
            Hazard bl = new Hazard();
            bl.kind = 14;
            bl.delay = delaySec; bl.duration = 0.34f;
            if (horiz) { bl.x = utBoxX; bl.y = coord; bl.w = utBoxW; bl.h = 18f; }
            else { bl.x = coord; bl.y = utBoxY; bl.w = 18f; bl.h = utBoxH; }
            hazards.add(bl);
            sfx.playWhistle();
        }

        private int countHazards(int kind) {
            int c = 0; for (Hazard h : hazards) if (h.kind == kind) c++; return c;
        }

        private void triggerUtContinue() {
            if (stage != Stage.BOSS_PHASE_3 || utTokensCollected < utTargetTokens()) return;
            sfx.playPhaseSlam(); flashAlpha = 0.72f; flashColor = 0xFFFFD54F; shake = 15f;
            spawnBurst(320f, 76f, 0xFFFFD54F, 40, 30f);
            bossHp = Math.max(0f, ((3 - utPhase) / 3f) * (BOSS_MAX_HP * 0.33f));
            if (utPhase < 3) {
                setupUtPhase(utPhase + 1);
            } else {
                bossHp = 0f;
                enterStage(Stage.BOSS_DEFEAT);
            }
        }

        // -------------------------------------------------------------------
        // Rendering
        // -------------------------------------------------------------------

        @Override
        protected void onDraw(Canvas canvas) {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastNs) / 1_000_000_000f));
            lastNs = now;
            if (running) update(dt);

            int vw = getWidth(), vh = getHeight();
            canvas.drawColor(0xFF050508);
            float scale = Math.min(vw / VW, vh / VH);
            float dw = VW * scale, dh = VH * scale;
            float ox = (vw - dw) * 0.5f, oy = (vh - dh) * 0.5f;
            dstRect.set(ox, oy, ox + dw, oy + dh);

            canvas.save();
            canvas.clipRect(dstRect);
            canvas.translate(ox, oy);
            canvas.scale(scale, scale);

            if (shake > 0.2f) canvas.translate((rng.nextFloat() - 0.5f) * shake * 1.4f, (rng.nextFloat() - 0.5f) * shake * 1.4f);
            if (tripTimer > 0f && stage == Stage.BOSS_PHASE_2) {
                // WILD Phase 2 garland acid trip: intense tilt + zoom-breathe + horizontal wave wobble!
                canvas.rotate((float) Math.sin(globalTime * 6.5f) * 11.5f, VW * 0.5f, VH * 0.5f);
                float sx = 1f + (float) Math.sin(globalTime * 8.4f) * 0.14f;
                float sy = 1f + (float) Math.cos(globalTime * 7.2f) * 0.14f;
                canvas.scale(sx, sy, VW * 0.5f, VH * 0.5f);
                canvas.translate((float) Math.sin(globalTime * 15f) * 9f, (float) Math.cos(globalTime * 12f) * 7f);
            }

            renderScene(canvas);

            if (tripTimer > 0f && stage == Stage.BOSS_PHASE_2) {
                // Pulsing acid hue wash + glitch tear bars + strobe scanlines!
                paint.setColor(Color.HSVToColor(112, new float[]{(globalTime * 260f) % 360f, 1f, 1f}));
                canvas.drawRect(0, 0, VW, VH, paint);
                for (int k = 0; k < 5; k++) {
                    float gy = ((globalTime * 210f + k * 74f) % VH);
                    float gh = 6f + ((k * 7) % 10);
                    paint.setColor(Color.HSVToColor(150, new float[]{((globalTime * 340f) + k * 65f) % 360f, 1f, 1f}));
                    canvas.drawRect(0, gy, VW, gy + gh, paint);
                }
                paint.setColor(0x38000000);
                for (int sy = 0; sy < VH; sy += 6) canvas.drawRect(0, sy, VW, sy + 2, paint);
            }
            if (fogTimer > 0f && stage == Stage.BOSS_PHASE_1) {
                paint.setColor(0xF5040406);
                if (fogSide == 0) canvas.drawRect(0, 0, VW, VH * 0.5f, paint);
                else if (fogSide == 1) canvas.drawRect(0, VH * 0.5f, VW, VH, paint);
                else if (fogSide == 2) canvas.drawRect(0, 0, VW * 0.5f, VH, paint);
                else canvas.drawRect(VW * 0.5f, 0, VW, VH, paint);
            }
            if (stage == Stage.TRANSITION_P1_P2 && stageTime < 1.0f) canvas.drawColor(Color.BLACK);
            if (flashAlpha > 0.01f) {
                paint.setColor(Color.argb((int) (flashAlpha * 255), Color.red(flashColor), Color.green(flashColor), Color.blue(flashColor)));
                canvas.drawRect(0, 0, VW, VH, paint);
            }
            canvas.restore();

            renderUiOverlay(canvas, dstRect, scale);
            if (running) postInvalidateOnAnimation();
        }

        private void renderScene(Canvas c) {
            if (stage == Stage.ACT1_EXPLORE || stage == Stage.TRANSITION_LAPTOP_SUCK) {
                if (currentRoom == 1 && stage == Stage.ACT1_EXPLORE) {
                    if (bgKitchenBmp != null) c.drawBitmap(bgKitchenBmp, null, new RectF(0, 0, VW, VH), pixelPaint);
                    else c.drawColor(0xFF221A1D);
                    drawKitchenTvProp(c, 366f, 68f);
                    drawSnowmanChefNpc(c, 122f, 302f);
                    drawKaktusHero(c);
                    // Doorway hint back to bedroom
                    drawCentered(c, "← КОМНАТА", 48f, 162f + (float) Math.sin(globalTime * 4f) * 3f, 11f, 0xFFFFD54F);
                    if (!hasActiveDialog() && activeHotspot != null) {
                        float hx = activeHotspot.x, hy = activeHotspot.y - 76f + (float) Math.sin(globalTime * 6f) * 3f;
                        paint.setColor(0xFF0D0D14); c.drawRect(hx - 12, hy - 12, hx + 12, hy + 12, paint);
                        stroke.setColor(0xFFD71921); stroke.setStrokeWidth(2f); c.drawRect(hx - 12, hy - 12, hx + 12, hy + 12, stroke);
                        drawCentered(c, "!", hx, hy + 6f, 16f, 0xFFFFD54F);
                    }
                    drawParticles(c);
                    return;
                }
                if (bgRoomBmp != null) c.drawBitmap(bgRoomBmp, null, new RectF(0, 0, VW, VH), pixelPaint);
                else c.drawColor(0xFF151722);

                // Side NPC 1: Pixel Bug-Cat sitting on rug (x=242, y=304)
                drawPixelCatNpc(c, 242f, 304f);
                // Side NPC 2: Glowing forgotten commit wisp (x=76, y=294)
                drawCommitWispNpc(c, 76f, 294f);
                if (stage == Stage.ACT1_EXPLORE) {
                    drawCentered(c, "КУХНЯ →", 594f, 198f + (float) Math.sin(globalTime * 4f) * 3f, 11f, 0xFFFFD54F);
                }

                if (stage == Stage.TRANSITION_LAPTOP_SUCK) {
                    float t = Math.min(1f, stageTime / 2.3f);
                    for (int i = 5; i >= 1; i--) {
                        float r = (16f + i * 24f) * (0.4f + t * 0.9f);
                        stroke.setColor(i % 2 == 0 ? 0xFFD71921 : 0xFFFFFFFF); stroke.setStrokeWidth(4f);
                        c.save(); c.rotate(globalTime * (220f + i * 45f), 371f, 173f);
                        c.drawRect(371f - r, 173f - r * 0.65f, 371f + r, 173f + r * 0.65f, stroke);
                        c.restore();
                    }
                    float kx = lerp(px, 371f, t * t), ky = lerp(py, 175f, t * t), ks = Math.max(0.02f, 1f - t * 0.96f);
                    c.save(); c.rotate(t * 720f, kx, ky - 40f * ks); drawSprite(c, heroKaktusBmp, kx, ky, 128f * ks, 1, false); c.restore();
                    float tx = lerp(554f, 371f, Math.max(0f, t - 0.1f) * 1.12f);
                    float ty = lerp(286f, 177f, Math.max(0f, t - 0.1f) * 1.12f);
                    float ts = Math.max(0.02f, 1f - Math.max(0f, t - 0.1f) * 1.05f);
                    c.save(); c.rotate(-t * 540f, tx, ty - 70f * ts); drawSprite(c, propTreeBmp, tx, ty, 190f * ts, 1, false); c.restore();
                    drawSprite(c, heroPalitraBmp, 468f, 304f, 130f, -1, false);
                } else {
                    drawSprite(c, propTreeBmp, 554f, 286f, 190f, 1, false);
                    drawSprite(c, heroPalitraBmp, 468f, 304f - (float) Math.sin(globalTime * 2.8f) * 2f, 130f, -1, false);
                    drawKaktusHero(c);
                    // Highlight prompt dot over nearest interactive hotspot
                    if (!hasActiveDialog() && activeHotspot != null) {
                        float hx = activeHotspot.x, hy = activeHotspot.y - 76f + (float) Math.sin(globalTime * 6f) * 3f;
                        paint.setColor(0xFF0D0D14); c.drawRect(hx - 12, hy - 12, hx + 12, hy + 12, paint);
                        stroke.setColor(0xFFD71921); stroke.setStrokeWidth(2f); c.drawRect(hx - 12, hy - 12, hx + 12, hy + 12, stroke);
                        drawCentered(c, "!", hx, hy + 6f, 16f, 0xFFFFD54F);
                    }
                }
                drawParticles(c);
                return;
            }

            if (stage == Stage.TRANSITION_DEATH_REACTION) {
                c.drawColor(0xFF090A10);
                drawSprite(c, heroPalitraBmp, 320f, 260f, 196f, 1, false);
                drawParticles(c);
                return;
            }

            if (stage == Stage.ACT2_PIPE_PUZZLE) {
                renderPipePuzzleScene(c);
                return;
            }

            if (stage == Stage.ACT2_SIMON_PUZZLE) {
                c.drawColor(0xFF080A10);
                stroke.setColor(0xFFD71921); stroke.setStrokeWidth(4f);
                c.drawRect(24, 24, VW - 24, VH - 24, stroke);
                for (int i = 0; i < 4; i++) {
                    float cx = 148f + i * 115f, cy = 186f;
                    boolean lit = simonLitPad == i;
                    int col = simonCols[i];
                    paint.setColor(lit ? col : Color.argb(90, Color.red(col), Color.green(col), Color.blue(col)));
                    c.drawRect(cx - 44, cy - 44, cx + 44, cy + 44, paint);
                    stroke.setColor(lit ? Color.WHITE : col); stroke.setStrokeWidth(lit ? 5f : 3f);
                    c.drawRect(cx - 44, cy - 44, cx + 44, cy + 44, stroke);
                }
                drawParticles(c);
                return;
            }

            if (stage == Stage.TRANSITION_SNOW_PORTAL) {
                if (bgSnowBmp != null) c.drawBitmap(bgSnowBmp, null, new RectF(0, 0, VW, VH), pixelPaint);
                float t = Math.min(1f, stageTime / 1.55f), pr = 220f * (1f - t);
                stroke.setColor(Color.WHITE); stroke.setStrokeWidth(6f);
                c.drawRect(320f - pr, 180f - pr, 320f + pr, 180f + pr, stroke);
                drawSprite(c, heroKaktusBmp, 165f, 240f + t * 50f, 124f, 1, false);
                drawSprite(c, propTreeBmp, 565f, 286f, 152f, 1, false);
                drawSnow(c);
                return;
            }

            if (stage == Stage.BOSS_PHASE_3) {
                renderUndertalePixelScene(c);
                return;
            }

            if (stage == Stage.GIFT_CHOICE || stage == Stage.GIFT_REVEAL) {
                c.drawColor(0xFF0A0A12); drawSnow(c); return;
            }

            // Snowy night world (Deadline, Boss P1/P2, Transitions, Ending, Credits)
            if (bgSnowBmp != null) c.drawBitmap(bgSnowBmp, null, new RectF(0, 0, VW, VH), pixelPaint);
            else c.drawColor(0xFF10182E);

            if (!hasTreeWeapon || stage == Stage.ENDING_CHIMES || stage == Stage.CREDITS) {
                drawSprite(c, propTreeBmp, 578f, 290f, 152f, 1, false);
            }
            for (Hazard h : hazards) drawHazard(c, h);

            if (stage == Stage.ACT3_DEADLINE) {
                drawSprite(c, heroKaktusBmp, px, py, 124f, 1, false);
                if (deadlineStep < 3) {
                    float jx = deadlineStep == 2 ? (rng.nextFloat() - 0.5f) * 12f : 0f;
                    drawSprite(c, bossDeadlineBmp, bx + jx, by + 68f + (float) Math.sin(globalTime * 3.5f) * 8f, 198f, 1, false);
                }
            } else if (stage == Stage.BOSS_DEFEAT) {
                drawSprite(c, heroKaktusBmp, px, py, 124f, 1, false);
                drawSprite(c, heroPalitraBmp, 114f, 294f, 116f, 1, false);
                // Defeated Limits rack tilting, sparking & shutting down to 200 OK
                float fall = hasActiveDialog() ? 0f : Math.min(1f, stageTime / 1.1f);
                float tilt = hasActiveDialog() ? (float) Math.sin(globalTime * 22f) * 6f : fall * 78f;
                float dy = hasActiveDialog() ? 0f : fall * 48f;
                c.save();
                c.translate(bx, by + 68f + dy);
                c.rotate(tilt);
                drawSprite(c, bossLimitsBmp, 0f, 0f, 184f * (1f - fall * 0.25f), 1, !hasActiveDialog() && ((int) (globalTime * 16) % 2 == 0));
                c.restore();
                drawCentered(c, hasActiveDialog() ? "HTTP 429 → 200 OK" : "LIMITS OFFLINE", bx, by - 96f + dy, 13.5f, 0xFF42E678);
            } else if (stage == Stage.ENDING_CHIMES || stage == Stage.CREDITS) {
                drawSprite(c, heroKaktusBmp, 240f, 298f + (float) Math.sin(globalTime * 4f) * 3f, 128f, 1, false);
                drawSprite(c, heroPalitraBmp, 386f, 302f - (float) Math.sin(globalTime * 4f) * 3f, 122f, -1, false);
            } else {
                drawKaktusHero(c);
                if (bossHp > 0f || stage == Stage.BOSS_INTRO) drawLimitsBoss(c);
                for (Reindeer rd : reindeer) drawReindeer(c, rd);
                for (Projectile p : projectiles) drawProjectile(c, p);
            }
            drawParticles(c); drawSnow(c);
            for (FloatingText ft : floats) {
                paint.setTypeface(ndot); paint.setTextSize(17f); paint.setTextAlign(Paint.Align.CENTER);
                paint.setColor(Color.argb((int) (255 * (1f - ft.life / ft.maxLife)), Color.red(ft.color), Color.green(ft.color), Color.blue(ft.color)));
                c.drawText(ft.text, ft.x, ft.y, paint);
            }
        }

        private void drawKitchenTvProp(Canvas c, float x, float y) {
            // Retro wall-mounted pixel TV above the kitchen table (Mr. P broadcast!)
            drawPxRect(c, x + 28, y - 14, 4, 16, 0xFF8C92A0);
            drawPxRect(c, x + 64, y - 14, 4, 16, 0xFF8C92A0);
            drawPxRect(c, x + 16, y - 16, 14, 4, 0xFFC0C6D4);
            drawPxRect(c, x + 66, y - 16, 14, 4, 0xFFC0C6D4);
            // TV bezel
            drawPxRect(c, x - 2, y - 2, 100, 68, 0xFF0E0E14);
            drawPxRect(c, x, y, 96, 64, 0xFF282B36);
            drawPxRect(c, x + 2, y + 2, 92, 60, 0xFF1A1C24);
            // Screen area
            float sx = x + 6, sy = y + 6, sw = 74, sh = 46;
            if (!tvOn) {
                drawPxRect(c, sx, sy, sw, sh, 0xFF0D111A);
                drawPxRect(c, sx + 4, sy + 4, 16, 4, 0xFF242D3E);
                drawPxRect(c, x + 84, y + 10, 8, 8, 0xFF3E4250);
                drawPxRect(c, x + 84, y + 24, 8, 8, 0xFF3E4250);
                drawPxRect(c, x + 86, y + 48, 4, 4, 0xFFD71921); // standby red LED
            } else {
                // Animated crimson curtain + pixel podium + tiny waving Mr. P silhouette
                drawPxRect(c, sx, sy, sw, sh, 0xFF1E2B4D);
                drawPxRect(c, sx, sy, 10, sh, 0xFF8E1B24);
                drawPxRect(c, sx + sw - 10, sy, 10, sh, 0xFF8E1B24);
                // Podium + tiny speaker
                drawPxRect(c, sx + 28, sy + 30, 18, 16, 0xFF70482A);
                drawPxRect(c, sx + 32, sy + 18, 10, 12, 0xFF1B1F2E);
                drawPxRect(c, sx + 34, sy + 10, 6, 8, 0xFFF2D2B6);
                int wave = ((int) (globalTime * 5f) % 2 == 0) ? -2 : 0;
                drawPxRect(c, sx + 28, sy + 18 + wave, 4, 8, 0xFF1B1F2E);
                // Subtle broadcast scanlines + live red badge
                paint.setColor(0x28FFFFFF);
                for (float ly = sy; ly < sy + sh; ly += 6) c.drawRect(sx, ly, sx + sw, ly + 2, paint);
                drawPxRect(c, sx + 4, sy + 3, 24, 8, ((int) (globalTime * 2f) % 2 == 0) ? 0xFFD71921 : 0xFF8C141A);
                drawCentered(c, "ЭФИР", sx + 16, sy + 9.5f, 6.5f, Color.WHITE);
                drawPxRect(c, x + 86, y + 48, 4, 4, 0xFF42E678); // active green LED
            }
        }

        private void drawPixelCatNpc(Canvas c, float x, float footY) {
            int ix = (int) x, iy = (int) footY;
            int bob = (int) (Math.sin(globalTime * 2.5f) > 0.4 ? 2 : 0);
            paint.setColor(0xFF1E1E28); c.drawRect(ix - 14, iy - 22 + bob, ix + 14, iy, paint);
            paint.setColor(0xFF3E4250); c.drawRect(ix - 12, iy - 20 + bob, ix + 12, iy - 2, paint);
            // Cat ears
            paint.setColor(0xFF3E4250);
            c.drawRect(ix - 12, iy - 28 + bob, ix - 6, iy - 20 + bob, paint);
            c.drawRect(ix + 6, iy - 28 + bob, ix + 12, iy - 20 + bob, paint);
            // Blinking dot eyes
            paint.setColor(((int) (globalTime * 2f) % 6 == 0) ? 0xFF3E4250 : 0xFFFFD54F);
            c.drawRect(ix - 6, iy - 14 + bob, ix - 2, iy - 10 + bob, paint);
            c.drawRect(ix + 2, iy - 14 + bob, ix + 6, iy - 10 + bob, paint);
        }

        private void drawCommitWispNpc(Canvas c, float x, float footY) {
            int ix = (int) x, iy = (int) (footY - 14 + Math.sin(globalTime * 4f) * 4);
            paint.setColor(0x66D71921); c.drawRect(ix - 12, iy - 12, ix + 12, iy + 12, paint);
            paint.setColor(0xFFD71921); c.drawRect(ix - 8, iy - 8, ix + 8, iy + 8, paint);
            paint.setColor(Color.WHITE); c.drawRect(ix - 4, iy - 4, ix + 4, iy + 4, paint);
        }

        private void drawSnowmanChefNpc(Canvas c, float x, float footY) {
            int ix = (int) x, iy = (int) footY;
            int bob = (int) (Math.sin(globalTime * 2.8f) > 0.35 ? 2 : 0);
            drawPxRect(c, ix - 16, iy - 22 + bob, 32, 22, 0xFFE6ECF6);
            drawPxRect(c, ix - 12, iy - 42 + bob, 24, 20, 0xFFF4F8FF);
            // Tiny chef hat
            drawPxRect(c, ix - 10, iy - 52 + bob, 20, 10, Color.WHITE);
            drawPxRect(c, ix - 12, iy - 46 + bob, 24, 4, 0xFFD0D6E4);
            // Red scarf + carrot nose + dot eyes
            drawPxRect(c, ix - 12, iy - 24 + bob, 24, 4, 0xFFD71921);
            drawPxRect(c, ix - 6, iy - 34 + bob, 4, 4, 0xFF16161C);
            drawPxRect(c, ix + 4, iy - 34 + bob, 4, 4, 0xFF16161C);
            drawPxRect(c, ix, iy - 30 + bob, 10, 4, 0xFFFF881A);
        }

        private void renderPipePuzzleScene(Canvas c) {
            c.drawColor(0xFF080A10);
            paint.setColor(0xFF1A1E28);
            for (int x = 16; x < VW; x += 24) for (int y = 16; y < VH; y += 24) c.drawRect(x, y, x + 2, y + 2, paint);
            stroke.setColor(0xFFD71921); stroke.setStrokeWidth(4f);
            c.drawRect(18, 18, VW - 18, VH - 18, stroke);

            float cell = 54f, gap = 8f;
            float startX = (VW - (PCOLS * cell + (PCOLS - 1) * gap)) * 0.5f;
            float startY = 72f;
            for (int r = 0; r < PROWS; r++) {
                for (int col = 0; col < PCOLS; col++) {
                    float x = startX + col * (cell + gap), y = startY + r * (cell + gap);
                    float cx = x + cell * 0.5f, cy = y + cell * 0.5f;
                    boolean lit = pipeLit[r][col];
                    int m = rotatedMask(r, col);
                    paint.setColor(lit ? 0xFF13261B : 0xFF141822);
                    c.drawRect(x, y, x + cell, y + cell, paint);
                    boolean isNode = (r == 0 && col == 0) || (r == 0 && col == 3) || (r == 1 && col == 2) || (r == 2 && col == 1) || (r == 3 && col == 4);
                    stroke.setColor(lit ? 0xFF42E678 : (isNode ? 0xFFFFD54F : 0xFF444A58));
                    stroke.setStrokeWidth(3f);
                    c.drawRect(x, y, x + cell, y + cell, stroke);

                    paint.setColor(lit ? 0xFF42E678 : 0xFFD71921);
                    c.drawRect(cx - 6, cy - 6, cx + 6, cy + 6, paint);
                    if ((m & PIPE_UP) != 0) c.drawRect(cx - 5, y + 2, cx + 5, cy + 2, paint);
                    if ((m & PIPE_DOWN) != 0) c.drawRect(cx - 5, cy - 2, cx + 5, y + cell - 2, paint);
                    if ((m & PIPE_LEFT) != 0) c.drawRect(x + 2, cy - 5, cx + 2, cy + 5, paint);
                    if ((m & PIPE_RIGHT) != 0) c.drawRect(cx - 2, cy - 5, x + cell - 2, cy + 5, paint);

                    if (r == 0 && col == 0) drawCentered(c, "GIT", cx, cy + 4, 11f, Color.WHITE);
                    else if (r == 0 && col == 3) drawCentered(c, "BOT", cx, cy + 4, 11f, Color.WHITE);
                    else if (r == 1 && col == 2) drawCentered(c, "R8", cx, cy + 4, 11f, Color.WHITE);
                    else if (r == 2 && col == 1) drawCentered(c, "API", cx, cy + 4, 11f, Color.WHITE);
                    else if (r == 3 && col == 4) drawCentered(c, "ЁЛКА", cx, cy + 4, 9.5f, Color.WHITE);
                }
            }
            paint.setColor(0xFF42E678);
            c.drawRect(startX - 22, startY + 21, startX - 2, startY + 33, paint);
            paint.setColor(pipeLit[3][4] ? 0xFF42E678 : 0xFFFFD54F);
            c.drawRect(startX + PCOLS * cell + (PCOLS - 1) * gap + 2, startY + 3 * (cell + gap) + 21,
                    startX + PCOLS * cell + (PCOLS - 1) * gap + 22, startY + 3 * (cell + gap) + 33, paint);
        }

        // ---- TRUE CHUNKY INTEGER PIXEL-ART UNDERTALE SCENE (no smooth circles!) ----
        private void renderUndertalePixelScene(Canvas c) {
            c.drawColor(Color.BLACK);
            float hover = (float) Math.sin(globalTime * 4f) * 8f;
            drawSprite(c, bossLimitsBmp, 320f + (float) Math.sin(globalTime * 5f) * 14f, 126f + hover, 122f, 1, false);

            // Crisp stepped pixel-bordered box
            paint.setColor(Color.WHITE);
            c.drawRect(utBoxX - 4, utBoxY - 4, utBoxX + utBoxW + 4, utBoxY + utBoxH + 4, paint);
            paint.setColor(Color.BLACK);
            c.drawRect(utBoxX, utBoxY, utBoxX + utBoxW, utBoxY + utBoxH, paint);

            // Phase 2 rotating pixel laser cross!
            if (utPhase == 2 && stageTime > 1.0f) {
                float cx = utBoxX + utBoxW * 0.5f, cy = utBoxY + utBoxH * 0.5f;
                boolean hot = ((int) (globalTime * 1.4f) % 2 == 0) && stageTime > 1.8f;
                c.save();
                c.translate(cx, cy);
                c.rotate((float) Math.toDegrees(utCrossAngle));
                paint.setColor(hot ? 0xFFD71921 : 0x55D71921);
                c.drawRect(-120, hot ? -5 : -2, 120, hot ? 5 : 2, paint);
                c.restore();
            }

            // Hazards & Golden Pixel Diamond Tokens
            for (Hazard h : hazards) {
                int ix = Math.round(h.x), iy = Math.round(h.y);
                if (h.kind == 10) { // Crisp 6-row pixel diamond golden token
                    int pulse = ((int) (globalTime * 6f) % 2 == 0) ? 2 : 0;
                    drawPxRect(c, ix - 2, iy - 6 - pulse, 4, 12 + pulse * 2, 0xFFFFD54F);
                    drawPxRect(c, ix - 6 - pulse, iy - 2, 12 + pulse * 2, 4, 0xFFFFD54F);
                    drawPxRect(c, ix - 2, iy - 2, 4, 4, Color.WHITE);
                } else if (h.kind == 11) {
                    drawPxRect(c, ix, iy, h.w, h.h, Color.WHITE);
                    drawPxRect(c, ix + 2, iy + 2, h.w - 4, h.h - 4, 0xFFD71921);
                } else if (h.kind == 12) { // CYAN = STOP!
                    drawPxRect(c, ix, iy, h.w, h.h, 0xFF33E8FF);
                    drawPxRect(c, ix + 2, iy + 2, h.w - 4, h.h - 4, 0xFFCCF8FF);
                } else if (h.kind == 13) { // ORANGE = MOVE!
                    drawPxRect(c, ix, iy, h.w, h.h, 0xFFFF981A);
                    drawPxRect(c, ix + 2, iy + 2, h.w - 4, h.h - 4, 0xFFFFE0A0);
                } else if (h.kind == 14) { // Pixel Blaster Cannon + Telegraph / Beam
                    boolean horiz = h.w > h.h;
                    if (h.timer < h.delay) {
                        paint.setColor(0x88FF4444);
                        if (horiz) {
                            for (float dx = utBoxX; dx < utBoxX + utBoxW; dx += 12) c.drawRect(dx, iy - 1, dx + 6, iy + 1, paint);
                            drawPxRect(c, utBoxX - 18, iy - 10, 16, 20, Color.WHITE);
                            drawPxRect(c, utBoxX - 14, iy - 6, 10, 4, 0xFFD71921);
                        } else {
                            for (float dy = utBoxY; dy < utBoxY + utBoxH; dy += 12) c.drawRect(ix - 1, dy, ix + 1, dy + 6, paint);
                            drawPxRect(c, ix - 10, utBoxY - 18, 20, 16, Color.WHITE);
                            drawPxRect(c, ix - 6, utBoxY - 14, 4, 10, 0xFFD71921);
                        }
                    } else {
                        if (horiz) {
                            drawPxRect(c, utBoxX, iy - 11, utBoxW, 22, 0xFFD71921);
                            drawPxRect(c, utBoxX, iy - 5, utBoxW, 10, Color.WHITE);
                        } else {
                            drawPxRect(c, ix - 11, utBoxY, 22, utBoxH, 0xFFD71921);
                            drawPxRect(c, ix - 5, utBoxY, 10, utBoxH, Color.WHITE);
                        }
                    }
                } else if (h.kind == 15) { // Pixel Firewall Orb (square!)
                    drawPxRect(c, ix, iy, 14, 14, 0xFFD71921);
                    drawPxRect(c, ix + 2, iy + 2, 10, 10, 0xFFFFD54F);
                    drawPxRect(c, ix + 5, iy + 5, 4, 4, Color.WHITE);
                } else if (h.kind == 16) { // Falling pixel spear inside box
                    drawPxRect(c, ix + 2, iy, 4, 14, Color.WHITE);
                    drawPxRect(c, ix, iy + 12, 8, 6, 0xFFD71921);
                }
            }

            // Iconic chunky 9x8 pixel-art green Heart Soul (2px snapped blocks — ZERO smooth curves!)
            if (!(invuln > 0f && ((int) (globalTime * 18) % 2 == 0))) {
                int[] heart = {
                        0b011000110,
                        0b111101111,
                        0b111111111,
                        0b111111111,
                        0b011111110,
                        0b001111100,
                        0b000111000,
                        0b000010000
                };
                int ps = 2;
                int hx = Math.round(utPlayerX) - 9, hy = Math.round(utPlayerY) - 8;
                paint.setColor(0xFF52F57E);
                for (int r = 0; r < heart.length; r++) {
                    for (int col = 0; col < 9; col++) {
                        if (((heart[r] >> (8 - col)) & 1) != 0) {
                            c.drawRect(hx + col * ps, hy + r * ps, hx + (col + 1) * ps, hy + (r + 1) * ps, paint);
                        }
                    }
                }
            }
            drawParticles(c);
        }

        private void drawPxRect(Canvas c, float x, float y, float w, float h, int color) {
            paint.setColor(color);
            c.drawRect(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), paint);
        }

        private void drawKaktusHero(Canvas c) {
            paint.setColor(0x66000000);
            c.drawRect(px - 22, py - 5, px + 22, py + 4, paint);
            if (invuln > 0f && ((int) (globalTime * 18) % 2 == 0)) return;
            float bob = playerMoveMag > 0.2f ? (float) Math.abs(Math.sin(globalTime * 14f)) * 7f : (float) Math.sin(globalTime * 3.2f) * 2f;
            float rec = -shootRecoil * 6f * playerFacing;
            if (healShimmer > 0f) {
                stroke.setColor(Color.argb((int) (healShimmer * 210), 102, 242, 255)); stroke.setStrokeWidth(4f);
                c.drawRect(px - 34, py - 116 - pz, px + 34, py - pz, stroke);
            }
            c.save();
            if (fanAnim > 0f) c.rotate((0.42f - fanAnim) * 850f, px, py - 56f - pz);
            drawSprite(c, heroKaktusBmp, px + rec, py - pz - bob, 120f, playerFacing, false);
            c.restore();
        }

        private void drawLimitsBoss(Canvas c) {
            paint.setColor(0x55000000);
            c.drawRect(bx - 52, 304, bx + 52, 318, paint);
            float castDip = bossCastAnim > 0f ? (float) Math.sin(bossCastAnim * Math.PI * 2f) * 14f : 0f;
            drawSprite(c, bossLimitsBmp, bx, by + 68f + castDip, 188f, 1, bossHitFlash > 0f);
            if (hasTreeWeapon) {
                c.save();
                float tx = bx - 52f, ty = by + 62f + castDip, angle = -20f;
                if (treeSwingDir == 1) angle = lerp(-38f, -132f, 1f - treeSwingAnim / 0.7f);
                else if (treeSwingDir == 2) angle = lerp(-132f, -18f, 1f - treeSwingAnim / 0.64f);
                else if (treeSwingDir == 3) angle = lerp(-15f, -110f, 1f - treeSwingAnim / 1.1f);
                c.rotate(angle, tx, ty - 16f);
                drawSprite(c, propTreeBmp, tx, ty, 158f, 1, false);
                c.restore();
            }
        }

        private void drawReindeer(Canvas c, Reindeer rd) {
            float x = rd.x, y = rd.y + (float) Math.sin(rd.bobPhase) * 5f;
            c.save(); c.translate(x, y); if (rd.dir < 0) c.scale(-1f, 1f);
            drawPxRect(c, -18, 6, 6, 16, 0xFF5D3A1E); drawPxRect(c, 8, 6, 6, 16, 0xFF5D3A1E);
            drawPxRect(c, -22, -10, 42, 20, 0xFF8B5A2B); drawPxRect(c, 12, -24, 18, 20, 0xFF8B5A2B);
            drawPxRect(c, 16, -36, 4, 12, 0xFFE0C090); drawPxRect(c, 24, -36, 4, 12, 0xFFE0C090);
            drawPxRect(c, 28, -18, 8, 8, 0xFFFF3333);
            c.restore();
        }

        private void drawProjectile(Canvas c, Projectile p) {
            int ix = Math.round(p.x / 2f) * 2, iy = Math.round(p.y / 2f) * 2;
            if (p.kind == 2) { // Chunky stepped pixel snowball (snapped 4px grid!)
                int r = Math.max(8, Math.round(p.r / 2f) * 2);
                drawPxRect(c, ix - r, iy - r + 4, r * 2, r * 2 - 8, 0xFF1A2232);
                drawPxRect(c, ix - r + 4, iy - r, r * 2 - 8, r * 2, 0xFF1A2232);
                drawPxRect(c, ix - r + 2, iy - r + 6, r * 2 - 4, r * 2 - 12, 0xFF9AB8DE);
                drawPxRect(c, ix - r + 6, iy - r + 2, r * 2 - 12, r * 2 - 4, 0xFFDCE8F8);
                drawPxRect(c, ix - r / 2, iy - r / 2, Math.max(4, r / 2), Math.max(4, r / 2), Color.WHITE);
            } else if (p.kind == 1) { // Stepped pixel Google-colored spear (zero rotation blur!)
                drawPxRect(c, ix - 4, iy - 28, 8, 52, 0xFF14141C);
                drawPxRect(c, ix - 2, iy - 26, 4, 48, p.color);
                drawPxRect(c, ix - 6, iy + 10, 12, 6, Color.WHITE);
                drawPxRect(c, ix - 2, iy + 16, 4, 8, p.color);
            } else if (p.kind == 3) { // Crisp pixel golden bell
                drawPxRect(c, ix - 12, iy - 12, 24, 22, 0xFF201812);
                drawPxRect(c, ix - 10, iy - 10, 20, 18, 0xFFFFC947);
                drawPxRect(c, ix - 12, iy + 4, 24, 6, 0xFFE09F1F);
                drawPxRect(c, ix - 4, iy - 16, 8, 6, 0xFFD71921);
                drawPxRect(c, ix - 4, iy + 10, 8, 4, 0xFF5A3D10);
            } else if (p.kind == 4 || p.kind == 5) { // Pixel orb / acid star cross!
                int r = Math.max(6, Math.round(p.r / 2f) * 2);
                drawPxRect(c, ix - r, iy - 3, r * 2, 6, p.color);
                drawPxRect(c, ix - 3, iy - r, 6, r * 2, p.color);
                drawPxRect(c, ix - 3, iy - 3, 6, 6, Color.WHITE);
            } else { // Crisp pixel green spine dart (snapped horizontal/vertical)
                drawPxRect(c, ix - 10, iy - 4, 20, 8, 0xFF142416);
                drawPxRect(c, ix - 8, iy - 2, 16, 4, p.color);
                drawPxRect(c, ix + (p.vx >= 0 ? 6 : -10), iy - 2, 4, 4, Color.WHITE);
            }
        }

        private void drawHazard(Canvas c, Hazard h) {
            boolean active = h.timer >= h.delay;
            if (h.kind == 0) {
                if (!active) {
                    stroke.setColor(0xFFFF3B3B); stroke.setStrokeWidth(3f);
                    c.drawRect(h.x - 26, h.y - 12, h.x + 26, h.y + 12, stroke);
                } else {
                    drawPxRect(c, h.x - 16, h.y - 54, 32, 60, 0xFF7D8596);
                    drawPxRect(c, h.x - 8, h.y - 74, 16, 28, 0xFFDCE5F5);
                }
            } else if (h.kind == 1 || h.kind == 2) {
                if (!active) {
                    paint.setColor(0x44D71921); c.drawRect(h.x, h.y, h.x + h.w, h.y + h.h, paint);
                    stroke.setColor(0xFFFF5A5A); stroke.setStrokeWidth(2.5f); c.drawRect(h.x, h.y, h.x + h.w, h.y + h.h, stroke);
                } else {
                    float t = (h.timer - h.delay) / h.duration;
                    paint.setColor(Color.argb((int) ((1f - t) * 235), 62, 232, 120)); c.drawRect(h.x, h.y, h.x + h.w, h.y + h.h, paint);
                    paint.setColor(Color.argb((int) ((1f - t) * 255), 255, 255, 255)); c.drawRect(h.x, h.y + 10, h.x + h.w, h.y + 22, paint);
                }
            } else if (h.kind == 3) {
                if (!active) {
                    paint.setColor(0x44D71921); c.drawRect(h.x - h.w * 0.5f, 80, h.x + h.w * 0.5f, 330, paint);
                    stroke.setColor(0xFFFF5A5A); stroke.setStrokeWidth(2.5f); c.drawRect(h.x - h.w * 0.5f, 80, h.x + h.w * 0.5f, 330, stroke);
                } else {
                    float t = (h.timer - h.delay) / h.duration;
                    paint.setColor(Color.argb((int) ((1f - t) * 240), 70, 220, 120)); c.drawRect(h.x - h.w * 0.5f, 80, h.x + h.w * 0.5f, 330, paint);
                }
            } else if (h.kind == 4) {
                float t = Math.min(1f, h.timer / (h.delay + h.duration));
                stroke.setColor(0xFFFFD54F); stroke.setStrokeWidth(4f);
                c.drawRect(h.x - 18 - t * 32, h.y - 18 - t * 32, h.x + 18 + t * 32, h.y + 18 + t * 32, stroke);
                if (active) drawPxRect(c, h.x - 36, h.y - 36, 72, 72, 0xAAFF9124);
            } else if (h.kind == 7) {
                float t = Math.min(1f, h.timer / h.duration);
                stroke.setColor(Color.argb((int) ((1f - t) * 220), Color.red(h.color), Color.green(h.color), Color.blue(h.color)));
                stroke.setStrokeWidth(4f);
                float r = 14f + t * h.w;
                c.drawRect(h.x - r * 0.5f, h.y - r * 0.25f, h.x + r * 0.5f, h.y + r * 0.25f, stroke);
            }
        }

        private void drawSprite(Canvas c, Bitmap bmp, float cx, float footY, float height, int facing, boolean whiteFlash) {
            if (bmp == null) return;
            float aspect = bmp.getWidth() / (float) Math.max(1, bmp.getHeight());
            float w = height * aspect;
            c.save(); c.translate(cx, footY); if (facing < 0) c.scale(-1f, 1f);
            tmpRect.set(-w * 0.5f, -height, w * 0.5f, 0f);
            c.drawBitmap(bmp, null, tmpRect, whiteFlash ? whiteFlashPaint : pixelPaint);
            c.restore();
        }

        private void drawSnow(Canvas c) {
            for (int i = 0; i < snowX.length; i++) {
                paint.setColor(i % 7 == 0 ? 0xCCF5FAFF : 0x99DDE8FA);
                c.drawRect(Math.round(snowX[i]), Math.round(snowY[i]), Math.round(snowX[i] + snowSz[i]), Math.round(snowY[i] + snowSz[i]), paint);
            }
        }

        private void drawParticles(Canvas c) {
            for (Particle p : particles) {
                float a = Math.max(0f, 1f - p.life / p.maxLife);
                paint.setColor(Color.argb((int) (a * 255), Color.red(p.color), Color.green(p.color), Color.blue(p.color)));
                c.drawRect(Math.round(p.x), Math.round(p.y), Math.round(p.x + p.size), Math.round(p.y + p.size), paint);
            }
        }

        // -------------------------------------------------------------------
        // UNIFIED RETRO PIXEL NOTHING UI CONTROLS & OVERLAY
        // -------------------------------------------------------------------

        private void drawPixelJoystick(Canvas canvas, RectF vp, float s, float alpha) {
            float jcx = joyPointerId != -1 ? joyBaseX : (vp.left + 84f * s);
            float jcy = joyPointerId != -1 ? joyBaseY : (vp.bottom - 76f * s);
            float boxR = 46f * s;
            RectF base = new RectF(jcx - boxR, jcy - boxR, jcx + boxR, jcy + boxR);
            paint.setColor(Color.argb((int) (185 * alpha), 11, 11, 16));
            canvas.drawRect(base, paint);
            stroke.setColor(Color.argb((int) (200 * alpha), 255, 255, 255));
            stroke.setStrokeWidth(2.4f * s);
            canvas.drawRect(base, stroke);
            // Tiny crosshair pixel ticks inside joystick box
            paint.setColor(Color.argb((int) (120 * alpha), 255, 255, 255));
            canvas.drawRect(jcx - 2f * s, base.top + 8f * s, jcx + 2f * s, base.top + 16f * s, paint);
            canvas.drawRect(jcx - 2f * s, base.bottom - 16f * s, jcx + 2f * s, base.bottom - 8f * s, paint);
            canvas.drawRect(base.left + 8f * s, jcy - 2f * s, base.left + 16f * s, jcy + 2f * s, paint);
            canvas.drawRect(base.right - 16f * s, jcy - 2f * s, base.right - 8f * s, jcy + 2f * s, paint);
            // Square red pixel thumb
            float thR = 16f * s;
            float tx = jcx + joyVecX * 26f * s, ty = jcy + joyVecY * 26f * s;
            paint.setColor(Color.argb((int) (235 * alpha), 215, 25, 33));
            canvas.drawRect(tx - thR, ty - thR, tx + thR, ty + thR, paint);
            stroke.setColor(Color.argb((int) (235 * alpha), 255, 255, 255));
            stroke.setStrokeWidth(2f * s);
            canvas.drawRect(tx - thR, ty - thR, tx + thR, ty + thR, stroke);
        }

        private void drawPixelSpeakerIcon(Canvas canvas, float cx, float cy, float s, boolean muted) {
            int col = muted ? 0xFFAAB0BC : 0xFFFFFFFF;
            // Tiny crisp pixel speaker cone + waves / X
            drawPxRect(canvas, cx - 6f * s, cy - 3f * s, 4f * s, 6f * s, col);
            drawPxRect(canvas, cx - 2f * s, cy - 5f * s, 3f * s, 10f * s, col);
            if (!muted) {
                drawPxRect(canvas, cx + 3f * s, cy - 3f * s, 2f * s, 6f * s, 0xFF42E678);
                drawPxRect(canvas, cx + 6f * s, cy - 5f * s, 2f * s, 10f * s, 0xFF42E678);
            } else {
                drawPxRect(canvas, cx + 3f * s, cy - 4f * s, 2f * s, 2f * s, 0xFFD71921);
                drawPxRect(canvas, cx + 7f * s, cy - 4f * s, 2f * s, 2f * s, 0xFFD71921);
                drawPxRect(canvas, cx + 5f * s, cy - 1f * s, 2f * s, 2f * s, 0xFFD71921);
                drawPxRect(canvas, cx + 3f * s, cy + 2f * s, 2f * s, 2f * s, 0xFFD71921);
                drawPxRect(canvas, cx + 7f * s, cy + 2f * s, 2f * s, 2f * s, 0xFFD71921);
            }
        }

        private void drawPixelButton(Canvas canvas, RectF r, String label, float cdFrac, int accentCol, boolean active, float s) {
            float alpha = active ? 1f : 0.42f;
            // Unified crisp dark pixel slab + white/accent border!
            paint.setColor(Color.argb((int) (220 * alpha), 12, 12, 18));
            canvas.drawRect(r, paint);
            // Vertical pixel cooldown fill rising from bottom
            if (cdFrac > 0.01f) {
                float ch = r.height() * Math.min(1f, cdFrac);
                paint.setColor(Color.argb((int) (130 * alpha), Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)));
                canvas.drawRect(r.left + 2 * s, r.top, r.right - 2 * s, r.top + ch, paint);
            } else {
                paint.setColor(Color.argb((int) (72 * alpha), Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)));
                canvas.drawRect(r.left + 3 * s, r.top + 3 * s, r.right - 3 * s, r.bottom - 3 * s, paint);
            }
            stroke.setColor(cdFrac > 0.01f ? Color.argb((int) (130 * alpha), 160, 165, 175) : Color.argb((int) (240 * alpha), Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)));
            stroke.setStrokeWidth(2.6f * s);
            canvas.drawRect(r, stroke);
            // Crisp corner notch pips
            paint.setColor(Color.argb((int) (220 * alpha), 255, 255, 255));
            float p = 3.5f * s;
            canvas.drawRect(r.left, r.top, r.left + p, r.top + p, paint);
            canvas.drawRect(r.right - p, r.bottom - p, r.right, r.bottom, paint);
            drawCentered(canvas, label, r.centerX(), r.centerY() + 4.5f * s, 12.2f * s,
                    cdFrac > 0.01f ? 0xFFBBBBCC : Color.WHITE);
        }

        private void renderUiOverlay(Canvas canvas, RectF vp, float s) {
            if (stage != Stage.BOSS_PHASE_3) {
                float sz = 28f * s;
                closeTopRect.set(vp.right - sz - 14f * s, vp.top + 14f * s, vp.right - 14f * s, vp.top + 14f * s + sz);
                drawPixelButton(canvas, closeTopRect, "×", 0f, 0xFFD71921, true, s);
                muteTopRect.set(closeTopRect.left - sz - 8f * s, vp.top + 14f * s, closeTopRect.left - 8f * s, vp.top + 14f * s + sz);
                drawPixelButton(canvas, muteTopRect, "", 0f, sfx.isMuted() ? 0xFF666B7A : 0xFF42E678, true, s);
                drawPixelSpeakerIcon(canvas, muteTopRect.centerX(), muteTopRect.centerY(), s, sfx.isMuted());
            } else {
                float sz = 28f * s;
                muteTopRect.set(vp.right - sz - 14f * s, vp.top + 14f * s, vp.right - 14f * s, vp.top + 14f * s + sz);
                drawPixelButton(canvas, muteTopRect, "", 0f, sfx.isMuted() ? 0xFF666B7A : 0xFF42E678, true, s);
                drawPixelSpeakerIcon(canvas, muteTopRect.centerX(), muteTopRect.centerY(), s, sfx.isMuted());
            }

            if (stage == Stage.ACT1_EXPLORE) {
                tvScreenRect.set(vp.left + 360f * s, vp.top + 62f * s, vp.left + 472f * s, vp.top + 142f * s);
                if (hasActiveDialog()) {
                    renderActiveDialog(canvas, vp, s);
                } else {
                    drawPixelJoystick(canvas, vp, s, 0.95f);
                    btnActionRect.set(vp.right - 134f * s, vp.bottom - 88f * s, vp.right - 22f * s, vp.bottom - 26f * s);
                    String lbl = activeHotspot != null ? activeHotspot.label : "ОСМОТРЕТЬ";
                    drawPixelButton(canvas, btnActionRect, lbl, 0f, activeHotspot != null ? 0xFFD71921 : 0xFF666B7A, activeHotspot != null, s);
                    drawCentered(canvas, currentRoom == 0 ? "КОМНАТА · ИДИ ВПРАВО В КУХНЮ →" : "КУХНЯ · ИДИ ВЛЕВО К НОУТБУКУ ←", vp.centerX(), vp.top + 28f * s, 12.2f * s, 0xFFE6EAF2);
                }
                return;
            }
            if (stage == Stage.TRANSITION_LAPTOP_SUCK) {
                drawCentered(canvas, "ЗАСАСЫВАЕТ В НОУТБУК!!", vp.centerX(), vp.top + 46f * s, 21f * s, 0xFFFFD54F);
                return;
            }
            if (stage == Stage.TRANSITION_DEATH_REACTION) {
                if (hasActiveDialog()) renderActiveDialog(canvas, vp, s);
                return;
            }
            if (stage == Stage.ACT2_PIPE_PUZZLE) {
                float cell = 54f, gap = 8f;
                float startX = (VW - (PCOLS * cell + (PCOLS - 1) * gap)) * 0.5f;
                float startY = 72f;
                for (int r = 0; r < PROWS; r++) for (int col = 0; col < PCOLS; col++) {
                    float x = vp.left + (startX + col * (cell + gap)) * s;
                    float y = vp.top + (startY + r * (cell + gap)) * s;
                    pipeRects[r][col].set(x, y, x + cell * s, y + cell * s);
                }
                drawCentered(canvas, "ЭТАП 1/2 · ЭЛЕКТРОЩИТ 5×4", vp.centerX(), vp.top + 46f * s, 18f * s, 0xFFD71921);
                drawCentered(canvas, pipeStatus, vp.centerX(), vp.bottom - 24f * s, 13.5f * s, 0xFFD0D4DC);
                return;
            }
            if (stage == Stage.ACT2_SIMON_PUZZLE) {
                drawCentered(canvas, "ЭТАП 2/2 · ФАЙРВОЛ 429", vp.centerX(), vp.top + 58f * s, 20f * s, 0xFFD71921);
                drawCentered(canvas, simonHint, vp.centerX(), vp.bottom - 48f * s, 15.5f * s, 0xFFFFD54F);
                for (int i = 0; i < 4; i++) {
                    float cx = vp.left + (148f + i * 115f) * s, cy = vp.top + 186f * s;
                    simonRects[i].set(cx - 46f * s, cy - 46f * s, cx + 46f * s, cy + 46f * s);
                    drawCentered(canvas, simonNames[i], cx, cy + 66f * s, 13f * s, Color.WHITE);
                }
                return;
            }
            if (stage == Stage.TRANSITION_SNOW_PORTAL) {
                drawCentered(canvas, "ВЫБРАСЫВАЕТ В СНЕЖНЫЙ МИР...", vp.centerX(), vp.bottom - 40f * s, 18f * s, Color.WHITE);
                return;
            }
            if (stage == Stage.ACT3_DEADLINE) {
                // Fake 999999 HP boss bar for comedic contrast!
                if (deadlineStep < 3) {
                    float bx1 = vp.left + 150f * s, bx2 = vp.right - 150f * s, hy = vp.top + 20f * s;
                    drawPxRect(canvas, bx1, hy, bx2 - bx1, 18f * s, 0xFF1A1A22);
                    drawPxRect(canvas, bx1 + 2 * s, hy + 2 * s, bx2 - bx1 - 4 * s, 14f * s, 0xFFD71921);
                    drawCentered(canvas, "ДЕДЛАЙН · HP 999999 / 999999", vp.centerX(), hy + 34f * s, 13f * s, 0xFFFFB2B6);
                }
                if (hasActiveDialog()) renderActiveDialog(canvas, vp, s);
                return;
            }
            if (stage == Stage.BOSS_INTRO) {
                drawCentered(canvas, "429 TOO MANY REQUESTS", vp.centerX(), vp.top + 68f * s, 21f * s, 0xFFD71921);
                drawCentered(canvas, "ЛИМИТЫ НА НЕЙРОНКУ · 6600 HP", vp.centerX(), vp.top + 106f * s, 24f * s, Color.WHITE);
                renderCombatControls(canvas, vp, s, false);
                return;
            }
            if (stage == Stage.BOSS_PHASE_1 || stage == Stage.BOSS_PHASE_2) {
                renderBossHud(canvas, vp, s);
                renderCombatControls(canvas, vp, s, true);
                if (fogTimer > 0f && stage == Stage.BOSS_PHASE_1)
                    drawCentered(canvas, String.format(Locale.US, "ТУМАН %.1fс", fogTimer), vp.centerX(), vp.top + 68f * s, 15f * s, 0xFFFFEE88);
                if (tripTimer > 0f)
                    drawCentered(canvas, String.format(Locale.US, "ГИРЛЯНДА %.1fс", tripTimer), vp.centerX(), vp.top + 68f * s, 15f * s, 0xFF72FFB8);
                if (reindeerTimer > 0f)
                    drawCentered(canvas, String.format(Locale.US, "ОЛЕНИ %.1fс", reindeerTimer), vp.centerX(), vp.top + 90f * s, 14f * s, 0xFFFFC947);
                for (Hazard h : hazards) {
                    if (h.timer < h.delay) {
                        if (h.kind == 1 || h.kind == 2) drawCentered(canvas, "↑ ПРЫГАЙ!", vp.centerX(), vp.top + 226f * s, 20f * s, 0xFFFFEE55);
                        else if (h.kind == 3) drawCentered(canvas, "← ВБОК →", vp.left + h.x * s, vp.top + 116f * s, 16f * s, 0xFFFF6666);
                    }
                }
                return;
            }
            if (stage == Stage.TRANSITION_P1_P2) {
                if (stageTime >= 1.0f && hasActiveDialog()) renderActiveDialog(canvas, vp, s);
                return;
            }
            if (stage == Stage.TRANSITION_P2_P3) {
                if (hasActiveDialog()) renderActiveDialog(canvas, vp, s);
                else drawCentered(canvas, "СНЕЖОК С НЕБА!!", vp.centerX(), vp.centerY(), 26f * s, Color.WHITE);
                return;
            }
            if (stage == Stage.BOSS_PHASE_3) {
                renderUndertaleOverlay(canvas, vp, s);
                return;
            }
            if (stage == Stage.BOSS_DEFEAT) {
                if (hasActiveDialog()) renderActiveDialog(canvas, vp, s);
                else drawCentered(canvas, "200 OK · ЛИМИТЫ ПОВЕРЖЕНЫ", vp.centerX(), vp.top + 56f * s, 20f * s, 0xFF42E678);
                return;
            }
            if (stage == Stage.ENDING_CHIMES) {
                drawCentered(canvas, "00:00", vp.centerX(), vp.top + 66f * s, 40f * s, 0xFFFFD54F);
                drawCentered(canvas, "С НОВЫМ 2027 ГОДОМ!", vp.centerX(), vp.top + 108f * s, 21f * s, Color.WHITE);
                String[] chat = {"Чат: УРАААА!!", "Чат: С НОВЫМ ГОДОМ!", "Чат: ПОБЕДА НАД 429!", "Кактус: ну всё, я пошёл есть..."};
                int show = Math.min(chat.length, 1 + (int) (stageTime / 1.2f));
                for (int i = 0; i < show; i++) drawCentered(canvas, chat[i], vp.centerX(), vp.top + (146f + i * 26f) * s, 15.5f * s, i == 3 ? 0xFF8CFF8C : Color.WHITE);
                return;
            }
            if (stage == Stage.CREDITS) {
                String[] lines = {"NOTHINGGRAM · НОВЫЙ ГОД", "", "Кактус — Главный разработчик", "Палитра — Девочка смерть",
                        "Дедлайн — Повержен пофигизмом", "Лимиты 429 — 6600 HP разбито", "", "Спасибо каждому, кто с нами",
                        "и тестировал кривые сборки.", "", "Забирай новогодний подарок →"};
                float startY = vp.bottom - stageTime * 36f * s;
                for (int i = 0; i < lines.length; i++) drawCentered(canvas, lines[i], vp.centerX(), startY + i * 28f * s, i == 0 ? 22f * s : 16f * s, i == 0 ? 0xFFD71921 : Color.WHITE);
                return;
            }
            if (stage == Stage.GIFT_CHOICE) { renderGiftChoiceOverlay(canvas, vp, s); return; }
            if (stage == Stage.GIFT_REVEAL) { renderGiftRevealOverlay(canvas, vp, s); return; }
            if (stage == Stage.GAME_OVER) {
                paint.setColor(0xCC000000); canvas.drawRect(vp, paint);
                drawCentered(canvas, "ЛИМИТ ИСЧЕРПАН", vp.centerX(), vp.centerY() - 32f * s, 26f * s, 0xFFD71921);
                retryBtnRect.set(vp.centerX() - 122f * s, vp.centerY() + 12f * s, vp.centerX() + 122f * s, vp.centerY() + 66f * s);
                drawPixelButton(canvas, retryBtnRect, "ПОПРОБОВАТЬ СНОВА", 0f, 0xFFD71921, true, s);
            }
        }

        private void renderActiveDialog(Canvas canvas, RectF vp, float s) {
            if (!hasActiveDialog()) return;
            DialogMsg m = dialogQueue.get(dialogIdx);
            String shown = m.text.substring(0, Math.min(m.text.length(), (int) charReveal));
            RectF box = new RectF(vp.left + 22f * s, vp.bottom - 104f * s, vp.right - 22f * s, vp.bottom - 14f * s);
            paint.setColor(0xF00B0B11); canvas.drawRect(box, paint);
            stroke.setColor(0xFFD71921); stroke.setStrokeWidth(2.4f * s); canvas.drawRect(box, stroke);

            float textLeft = box.left + 16f * s;
            Bitmap pb = m.portrait == 1 ? heroKaktusBmp : (m.portrait == 2 ? heroPalitraBmp : (m.portrait == 3 ? bossDeadlineBmp : (m.portrait == 4 ? bossLimitsBmp : null)));
            if (pb != null) {
                RectF pf = new RectF(box.left + 10f * s, box.top + 8f * s, box.left + 80f * s, box.bottom - 8f * s);
                paint.setColor(0xFF15151E); canvas.drawRect(pf, paint);
                stroke.setColor(m.color); stroke.setStrokeWidth(2f * s); canvas.drawRect(pf, stroke);
                canvas.drawBitmap(pb, null, new RectF(pf.left + 2 * s, pf.top + 2 * s, pf.right - 2 * s, pf.bottom - 2 * s), pixelPaint);
                textLeft = pf.right + 14f * s;
            }
            paint.setTypeface(ndot); paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(m.color); paint.setTextSize(15.5f * s);
            canvas.drawText(m.speaker, textLeft, box.top + 24f * s, paint);
            drawWrapped(canvas, shown, textLeft, box.top + 48f * s, box.right - textLeft - 20f * s, 14f * s, Color.WHITE, 19.5f * s);
            if (charReveal >= m.text.length() && m.choices == null) {
                drawCentered(canvas, "▼", box.right - 22f * s, box.bottom - 14f * s, 13f * s, 0xFFD71921);
            }

            choiceRects.clear();
            if (m.choices != null && charReveal >= m.text.length()) {
                float bw = (vp.width() - 60f * s) / m.choices.length;
                for (int i = 0; i < m.choices.length; i++) {
                    float l = vp.left + 30f * s + i * bw + 4f * s;
                    RectF cr = new RectF(l, vp.bottom - 154f * s, l + bw - 8f * s, vp.bottom - 112f * s);
                    choiceRects.add(cr);
                    drawPixelButton(canvas, cr, m.choices[i], 0f, i == 0 ? 0xFFD71921 : 0xFFFFD54F, true, s);
                }
            }
        }

        private void renderBossHud(Canvas canvas, RectF vp, float s) {
            float hx = vp.left + 20f * s, hy = vp.top + 16f * s, hw = 148f * s, hh = 18f * s;
            drawPxRect(canvas, hx, hy, hw, hh, 0xCC0B0B10);
            drawPxRect(canvas, hx + 2 * s, hy + 2 * s, (hw - 4 * s) * (hp / (float) maxHp), hh - 4 * s, 0xFF52E06D);
            stroke.setColor(Color.WHITE); stroke.setStrokeWidth(1.8f * s); canvas.drawRect(hx, hy, hx + hw, hy + hh, stroke);
            paint.setTypeface(ndot); paint.setTextSize(13f * s); paint.setTextAlign(Paint.Align.LEFT); paint.setColor(Color.WHITE);
            canvas.drawText("КАКТУС " + hp + "/" + maxHp, hx, hy + hh + 15f * s, paint);

            float bx1 = vp.left + 190f * s, bx2 = vp.right - 64f * s;
            drawPxRect(canvas, bx1, hy, bx2 - bx1, hh, 0xCC0B0B10);
            drawPxRect(canvas, bx1 + 2 * s, hy + 2 * s, (bx2 - bx1 - 4 * s) * (bossHp / BOSS_MAX_HP), hh - 4 * s, 0xFFD71921);
            stroke.setColor(Color.WHITE); stroke.setStrokeWidth(1.8f * s); canvas.drawRect(bx1, hy, bx2, hy + hh, stroke);
            String title = (stage == Stage.BOSS_PHASE_1 ? "ЛИМИТЫ 429 · ФАЗА 1 · " : "ЛИМИТЫ 429 · ФАЗА 2 (ЁЛКА) · ") + Math.round(bossHp) + "/" + Math.round(BOSS_MAX_HP);
            drawCentered(canvas, title, (bx1 + bx2) * 0.5f, hy + hh + 15f * s, 12.2f * s, 0xFFFFB2B6);
        }

        private void renderCombatControls(Canvas canvas, RectF vp, float s, boolean interactive) {
            float alpha = interactive ? 1f : 0.4f;
            drawPixelJoystick(canvas, vp, s, alpha);
            // Unified pixel square chamfered slabs!
            btnShootRect.set(vp.right - 92f * s, vp.bottom - 88f * s, vp.right - 16f * s, vp.bottom - 22f * s);
            btnFanRect.set(vp.right - 178f * s, vp.bottom - 88f * s, vp.right - 102f * s, vp.bottom - 22f * s);
            btnWaterRect.set(vp.right - 92f * s, vp.bottom - 162f * s, vp.right - 16f * s, vp.bottom - 98f * s);

            float shootCdFrac = spineReload > 0f ? (spineReload / SPINE_RELOAD_SEC) : (shootCd / SPINE_SHOT_CD);
            String shootLbl = spineReload > 0f ? "ПЕРЕЗАР." : ("КОЛ. " + spineAmmo);
            drawPixelButton(canvas, btnShootRect, shootLbl, shootCdFrac, 0xFFD71921, interactive, s);
            drawPixelButton(canvas, btnFanRect, fanCd > 0.05f ? String.format(Locale.US, "%.1fс", fanCd) : "ВЕЕР", fanCd / FAN_CD_SEC, 0xFFE69A28, interactive, s);
            drawPixelButton(canvas, btnWaterRect, waterCd > 0.05f ? String.format(Locale.US, "%.0fс", waterCd) : "ВОДА", waterCd / WATER_CD_SEC, 0xFF28B8C8, interactive, s);
        }

        private void renderUndertaleOverlay(Canvas canvas, RectF vp, float s) {
            int target = utTargetTokens();
            drawCentered(canvas, utBanner, vp.centerX(), vp.top + 132f * s, 12.2f * s, 0xFFFFD54F);
            float y = vp.top + 314f * s;
            drawCentered(canvas, "HP " + hp + "/" + maxHp + "   ТОКЕНЫ " + utTokensCollected + "/" + target + "   ФАЗА " + utPhase + "/3",
                    vp.centerX(), y, 13.5f * s, Color.WHITE);
            float bx1 = vp.left + 216f * s, bx2 = vp.left + 424f * s;
            drawPxRect(canvas, bx1, y + 8f * s, bx2 - bx1, 14f * s, 0xFF1A1A24);
            drawPxRect(canvas, bx1 + 2 * s, y + 10f * s, (bx2 - bx1 - 4 * s) * (utTokensCollected / (float) target), 10f * s, utTokensCollected >= target ? 0xFF42E678 : 0xFFFFD54F);

            drawPixelJoystick(canvas, vp, s, 0.96f);
            btnWaterRect.set(vp.right - 96f * s, vp.bottom - 166f * s, vp.right - 20f * s, vp.bottom - 102f * s);
            drawPixelButton(canvas, btnWaterRect, waterCd > 0.05f ? String.format(Locale.US, "%.0fс", waterCd) : "ВОДА", waterCd / WATER_CD_SEC, 0xFF28B8C8, true, s);

            btnContinueRect.set(vp.right - 178f * s, vp.bottom - 88f * s, vp.right - 20f * s, vp.bottom - 24f * s);
            boolean ready = utTokensCollected >= target;
            drawPixelButton(canvas, btnContinueRect, "ПРОДОЛЖИТЬ", ready ? 0f : 1f - (utTokensCollected / (float) target), ready ? 0xFF42E678 : 0xFF555566, ready, s);
        }

        private void renderGiftChoiceOverlay(Canvas canvas, RectF vp, float s) {
            boolean isOwner = NothingNewYearConfig.isOwner();
            boolean hasDeath = claimedTypes.contains(NothingGift.TYPE_SANTA_DEATH_GIRL);
            boolean hasKaktus = claimedTypes.contains(NothingGift.TYPE_SANTA_KAKTUS);
            boolean blockedAny = !isOwner && (hasDeath || hasKaktus);
            drawCentered(canvas, "ВЫБЕРИ 1 ИЗ 2 ПОДАРКОВ", vp.centerX(), vp.top + 50f * s, 22f * s, 0xFFFFD54F);
            drawCentered(canvas, isOwner ? "Режим создателя: можно оба!" : (blockedAny ? "Подарок уже получен на аккаунт" : "Закрепляется на аккаунте · #000000+"), vp.centerX(), vp.top + 78f * s, 13.5f * s, 0xFFC0C4CC);
            deathCardRect.set(vp.centerX() - 208f * s, vp.top + 102f * s, vp.centerX() - 18f * s, vp.bottom - 68f * s);
            kaktusCardRect.set(vp.centerX() + 18f * s, vp.top + 102f * s, vp.centerX() + 208f * s, vp.bottom - 68f * s);
            drawGiftCard(canvas, deathCardRect, giftDeathBmp, "Девочка смерть", hasDeath ? "ЗАБРАН" : (blockedAny ? "НЕДОСТУПЕН" : "ВЫБРАТЬ"), !hasDeath && !blockedAny, s);
            drawGiftCard(canvas, kaktusCardRect, giftKaktusBmp, "Кактус (НГ)", hasKaktus ? "ЗАБРАН" : (blockedAny ? "НЕДОСТУПЕН" : "ВЫБРАТЬ"), !hasKaktus && !blockedAny, s);
            if (claiming) drawCentered(canvas, "Выдаём с сервера...", vp.centerX(), vp.bottom - 30f * s, 15f * s, 0xFFFFD54F);
            else if (!claimError.isEmpty()) drawCentered(canvas, claimError, vp.centerX(), vp.bottom - 30f * s, 14f * s, 0xFFFF6666);
            else if (blockedAny) {
                exitBtnRect.set(vp.centerX() - 96f * s, vp.bottom - 54f * s, vp.centerX() + 96f * s, vp.bottom - 12f * s);
                drawPixelButton(canvas, exitBtnRect, "В TELEGRAM", 0f, 0xFFD71921, true, s);
            }
        }

        private void drawGiftCard(Canvas canvas, RectF r, Bitmap bmp, String title, String btn, boolean enabled, float s) {
            paint.setColor(enabled ? 0xF015151E : 0xAA0E0E14); canvas.drawRect(r, paint);
            stroke.setColor(enabled ? 0xFFD71921 : 0x44FFFFFF); stroke.setStrokeWidth(2.6f * s); canvas.drawRect(r, stroke);
            if (bmp != null) {
                float sz = Math.min(r.width() * 0.72f, r.height() * 0.56f);
                canvas.drawBitmap(bmp, null, new RectF(r.centerX() - sz * 0.5f, r.top + 14f * s, r.centerX() + sz * 0.5f, r.top + 14f * s + sz), pixelPaint);
            }
            drawCentered(canvas, title, r.centerX(), r.bottom - 44f * s, 13.5f * s, Color.WHITE);
            drawCentered(canvas, btn, r.centerX(), r.bottom - 20f * s, 13f * s, enabled ? 0xFF66F29B : 0xFF888A92);
        }

        private void renderGiftRevealOverlay(Canvas canvas, RectF vp, float s) {
            drawCentered(canvas, "ПОДАРОК ТВОЙ!", vp.centerX(), vp.top + 54f * s, 25f * s, 0xFFFFD54F);
            if (claimedGift != null) {
                Bitmap b = NothingGift.TYPE_SANTA_KAKTUS.equals(claimedGift.giftType) ? giftKaktusBmp : giftDeathBmp;
                if (b != null) {
                    float sz = 148f * s;
                    canvas.drawBitmap(b, null, new RectF(vp.centerX() - sz * 0.5f, vp.top + 74f * s, vp.centerX() + sz * 0.5f, vp.top + 74f * s + sz), pixelPaint);
                }
                drawCentered(canvas, claimedGift.title + " · " + claimedGift.formattedIssue(), vp.centerX(), vp.top + 248f * s, 17f * s, Color.WHITE);
                drawCentered(canvas, claimedGift.getGlowLabel() + " · " + claimedGift.getBgLabel() + " · " + claimedGift.getPatternLabel(), vp.centerX(), vp.top + 276f * s, 13.5f * s, 0xFFD0D4DC);
            }
            exitBtnRect.set(vp.centerX() - 110f * s, vp.bottom - 58f * s, vp.centerX() + 110f * s, vp.bottom - 14f * s);
            drawPixelButton(canvas, exitBtnRect, NothingNewYearConfig.isOwner() && claimedTypes.size() < 2 ? "ЕЩЁ ОДИН" : "В TELEGRAM", 0f, 0xFFD71921, true, s);
        }

        private void drawCentered(Canvas c, String text, float cx, float cy, float size, int color) {
            paint.setTypeface(ndot); paint.setTextSize(size); paint.setTextAlign(Paint.Align.CENTER); paint.setColor(color);
            c.drawText(text, cx, cy, paint);
        }

        private void drawWrapped(Canvas c, String text, float x, float y, float maxW, float size, int color, float lineH) {
            paint.setTypeface(ndot); paint.setTextSize(size); paint.setTextAlign(Paint.Align.LEFT); paint.setColor(color);
            StringBuilder line = new StringBuilder(); float cy = y;
            for (String w : text.split(" ")) {
                String test = line.length() == 0 ? w : line + " " + w;
                if (paint.measureText(test) > maxW && line.length() > 0) {
                    c.drawText(line.toString(), x, cy, paint); cy += lineH; line = new StringBuilder(w);
                } else line = new StringBuilder(test);
            }
            if (line.length() > 0) c.drawText(line.toString(), x, cy, paint);
        }

        private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

        // -------------------------------------------------------------------
        // Multi-Touch Input
        // -------------------------------------------------------------------

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked(), idx = ev.getActionIndex();
            float tx = ev.getX(idx), ty = ev.getY(idx);
            int pid = ev.getPointerId(idx);

            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                if (muteTopRect.contains(tx, ty)) {
                    sfx.setMuted(!sfx.isMuted());
                    if (!sfx.isMuted()) sfx.playClick();
                    return true;
                }
                if (stage != Stage.BOSS_PHASE_3 && closeTopRect.contains(tx, ty)) { activity.finish(); return true; }

                // Universal dialog tap handler
                if (hasActiveDialog()) { handleDialogTap(tx, ty); return true; }

                if (stage == Stage.ACT1_EXPLORE) {
                    if (currentRoom == 1 && tvScreenRect.contains(tx, ty)) {
                        interactHotspot(new Hotspot("tv", "ТЕЛЕВИЗОР", 424f, 262f, 44f)); return true;
                    }
                    if (btnActionRect.contains(tx, ty) && activeHotspot != null) {
                        interactHotspot(activeHotspot); return true;
                    }
                    if (tx < getWidth() * 0.56f && joyPointerId == -1) {
                        joyPointerId = pid; joyBaseX = tx; joyBaseY = ty; joyVecX = 0f; joyVecY = 0f; return true;
                    }
                    return true;
                }
                if (stage == Stage.ACT2_PIPE_PUZZLE) {
                    if (pipeSolvedTimer <= 0f) {
                        for (int r = 0; r < PROWS; r++) for (int col = 0; col < PCOLS; col++) {
                            if (pipeRects[r][col].contains(tx, ty)) {
                                pipeRot[r][col] = (pipeRot[r][col] + 1) & 3;
                                sfx.playNodeLock(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                                recomputePipePower(); return true;
                            }
                        }
                    }
                    return true;
                }
                if (stage == Stage.ACT2_SIMON_PUZZLE && !simonShowing) {
                    for (int i = 0; i < 4; i++) {
                        if (simonRects[i].contains(tx, ty)) {
                            simonLitPad = i; sfx.playNodeLock();
                            if (i == simonSeq.get(simonInputIdx)) {
                                simonInputIdx++;
                                if (simonInputIdx >= simonSeq.size()) {
                                    if (simonRound == 0) initSimonPuzzle(1);
                                    else enterStage(Stage.TRANSITION_SNOW_PORTAL);
                                }
                            } else {
                                sfx.playHurt(); shake = 6f;
                                simonHint = "ОШИБКА! ПОВТОРЯЕМ СИГНАЛ...";
                                simonPlayIdx = 0; simonPlayTimer = 0.7f; simonShowing = true; simonInputIdx = 0;
                            }
                            return true;
                        }
                    }
                    return true;
                }
                if (stage == Stage.CREDITS && stageTime > 2.5f) { enterStage(Stage.GIFT_CHOICE); return true; }
                if (stage == Stage.GIFT_CHOICE && !claiming) {
                    boolean isOwner = NothingNewYearConfig.isOwner();
                    boolean hasDeath = claimedTypes.contains(NothingGift.TYPE_SANTA_DEATH_GIRL);
                    boolean hasKaktus = claimedTypes.contains(NothingGift.TYPE_SANTA_KAKTUS);
                    boolean blockedAny = !isOwner && (hasDeath || hasKaktus);
                    if (blockedAny && exitBtnRect.contains(tx, ty)) { activity.finish(); return true; }
                    if (!blockedAny && !hasDeath && deathCardRect.contains(tx, ty)) { doClaim(NothingGift.TYPE_SANTA_DEATH_GIRL); return true; }
                    if (!blockedAny && !hasKaktus && kaktusCardRect.contains(tx, ty)) { doClaim(NothingGift.TYPE_SANTA_KAKTUS); return true; }
                    return true;
                }
                if (stage == Stage.GIFT_REVEAL && exitBtnRect.contains(tx, ty)) {
                    if (NothingNewYearConfig.isOwner() && claimedTypes.size() < 2) enterStage(Stage.GIFT_CHOICE);
                    else activity.finish();
                    return true;
                }
                if (stage == Stage.GAME_OVER && retryBtnRect.contains(tx, ty)) {
                    hp = maxHp; spineAmmo = SPINE_MAX_AMMO; spineReload = 0f;
                    if (retryStage == Stage.BOSS_PHASE_1) bossHp = BOSS_MAX_HP;
                    else if (retryStage == Stage.BOSS_PHASE_2) bossHp = BOSS_MAX_HP * 0.66f;
                    else if (retryStage == Stage.BOSS_PHASE_3) bossHp = BOSS_MAX_HP * 0.33f;
                    enterStage(retryStage); return true;
                }
                if (stage == Stage.BOSS_PHASE_1 || stage == Stage.BOSS_PHASE_2 || stage == Stage.BOSS_PHASE_3) {
                    if (btnWaterRect.contains(tx, ty)) { useCactusWater(); return true; }
                    if (stage == Stage.BOSS_PHASE_3) {
                        if (btnContinueRect.contains(tx, ty) && utTokensCollected >= utTargetTokens()) { triggerUtContinue(); return true; }
                    } else {
                        if (btnFanRect.contains(tx, ty)) { fireNeedleFan(); return true; }
                        if (btnShootRect.contains(tx, ty)) { shootPointerId = pid; fireSpine(); return true; }
                    }
                    if (tx < getWidth() * 0.54f && joyPointerId == -1) {
                        joyPointerId = pid; joyBaseX = tx; joyBaseY = ty; joyVecX = 0f; joyVecY = 0f; return true;
                    }
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                for (int i = 0; i < ev.getPointerCount(); i++) {
                    if (ev.getPointerId(i) == joyPointerId) {
                        float mx = ev.getX(i) - joyBaseX, my = ev.getY(i) - joyBaseY;
                        float dist = (float) Math.hypot(mx, my);
                        if (dist > 0.01f) { float cl = Math.min(1f, dist / 68f); joyVecX = (mx / dist) * cl; joyVecY = (my / dist) * cl; }
                        else { joyVecX = 0f; joyVecY = 0f; }
                    }
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL) {
                if (action == MotionEvent.ACTION_CANCEL || pid == joyPointerId) { joyPointerId = -1; joyVecX = 0f; joyVecY = 0f; }
                if (action == MotionEvent.ACTION_CANCEL || pid == shootPointerId) shootPointerId = -1;
                if (stage == Stage.ACT2_SIMON_PUZZLE && !simonShowing) simonLitPad = -1;
            }
            return true;
        }

        private void handleDialogTap(float tx, float ty) {
            DialogMsg m = dialogQueue.get(dialogIdx);
            if (charReveal < m.text.length()) { charReveal = m.text.length(); return; }
            if (m.choices != null && !choiceRects.isEmpty()) {
                for (int i = 0; i < choiceRects.size(); i++) {
                    if (!choiceRects.get(i).contains(tx, ty)) continue;
                    sfx.playClick();
                    if ("palitra_1".equals(dialogTag)) {
                        String r = i == 0 ? "«Всё по плану» — запишу в сборник новогодних сказок." : (i == 1 ? "По запаху кофе тут давно вместо оперативки." : "Ага, за пять минут до курантов. Классика.");
                        queueDialog("info", new DialogMsg("ПАЛИТРА", 0xFF9EC5FE, 2, r, null));
                    } else if ("laptop_ask".equals(dialogTag)) {
                        if (i == 0) enterStage(Stage.TRANSITION_LAPTOP_SUCK);
                        else { dialogQueue.clear(); dialogIdx = 0; }
                    } else if ("dl_intro".equals(dialogTag)) {
                        deadlineStep = 2;
                        queueDialog("dl_roast",
                                new DialogMsg("КАКТУС", 0xFF7CE87C, 1, "Мне похеру.", null),
                                new DialogMsg("ДЕДЛАЙН", 0xFFD71921, 3, "...ЧТО?! КАК «ПОХЕРУ»?! Я ШЕСТЬ НЕДЕЛЬ ТЕБЯ ПУГАЛ! У МЕНЯ ШРИФТ БОЛЬШОЙ!", null),
                                new DialogMsg("КАКТУС", 0xFF7CE87C, 1, "Вообще похеру.", null),
                                new DialogMsg("ДЕДЛАЙН", 0xFFD71921, 3, "В СМЫСЛЕ... НЕЕЕТ... *трескается*", null));
                    }
                    return;
                }
                return;
            }
            dialogIdx++; charReveal = 0f; lastBlipChar = -1;
            if (dialogIdx >= dialogQueue.size()) {
                if ("death_react".equals(dialogTag)) enterStage(Stage.ACT2_PIPE_PUZZLE);
                else if ("dl_roast".equals(dialogTag)) {
                    deadlineStep = 3; stageTime = 0f;
                    sfx.playGlassBreak(); shake = 14f;
                    for (int k = 0; k < 120; k++) {
                        Particle p = new Particle();
                        p.x = bx + (rng.nextFloat() - 0.5f) * 115f; p.y = by + (rng.nextFloat() - 0.5f) * 130f;
                        p.vx = 60f + rng.nextFloat() * 195f; p.vy = -45f + rng.nextFloat() * 75f;
                        p.size = 4f + rng.nextInt(2) * 2f; p.life = 0f; p.maxLife = 1.1f + rng.nextFloat() * 0.8f;
                        p.color = k % 3 == 0 ? 0xFFD71921 : (k % 2 == 0 ? 0xFF7B7F88 : 0xFFFFD54F);
                        p.gravity = -12f; particles.add(p);
                    }
                } else if ("p1p2".equals(dialogTag)) enterStage(Stage.BOSS_PHASE_2);
                else if ("boss_defeat".equals(dialogTag)) {
                    stageTime = 0f;
                    sfx.playGlassBreak();
                    spawnBurst(bx, by - 12f, 0xFF42E678, 36, 90f);
                    spawnBurst(bx, by - 12f, 0xFF7B7F88, 48, 120f);
                } else if ("tv_speech".equals(dialogTag)) {
                    tvOn = false;
                    sfx.playTvSwitch();
                }
            }
        }

        private void doClaim(String giftType) {
            claiming = true; claimError = "";
            NothingNewYearConfig.claimGift(giftType, (ok, gift, err, claimed) -> {
                claiming = false;
                if (claimed != null && !claimed.isEmpty()) claimedTypes = claimed;
                if (ok && gift != null) {
                    claimedGift = gift; sfx.playVictory();
                    NothingGiftManager.fetchUserGifts(NothingNewYearConfig.getSelfUserId(), true);
                    enterStage(Stage.GIFT_REVEAL);
                } else { claimError = err != null && !err.isEmpty() ? err : "Ошибка выдачи"; sfx.playHurt(); }
            });
        }
    }
}
