#include <jni.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <vector>

namespace {

inline float clampf(float v, float lo, float hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

struct XorRng {
    uint32_t state;
    explicit XorRng(uint32_t seed) : state(seed ? seed : 0x9E3779B9u) {}
    inline uint32_t nextU32() {
        uint32_t x = state;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        state = x ? x : 0x6C8E9CF5u;
        return state;
    }
    inline float nextFloat() {
        return static_cast<float>(nextU32() & 0x00FFFFFFu) / 16777216.0f;
    }
    inline float range(float lo, float hi) {
        return lo + nextFloat() * (hi - lo);
    }
    inline int32_t nextInt(int32_t bound) {
        return bound <= 0 ? 0 : static_cast<int32_t>(nextU32() % static_cast<uint32_t>(bound));
    }
};

// ============================================================================
// Space Shooter Retro Game Simulation (NothingGram 10-tap Easter Egg)
// ============================================================================
struct Bullet {
    float x, y, vx, vy;
    bool friendly;
    int damage;
};

struct Enemy {
    float x, y, vx, vy, r;
    float hp, maxHp;
    float rot, rotSpeed;
    float shootTimer;
    int kind; // 0=asteroid, 1=drone, 2=interceptor, 3=boss
};

struct PowerUp {
    float x, y, vy;
    float life;
    int kind; // 0=rapid, 1=spread, 2=shield, 3=repair, 4=slow
};

struct Spark {
    float x, y, vx, vy;
    float life, maxLife, size;
    int colorKind; // 0=white, 1=red, 2=muted
};

struct Star {
    float x, y, speed, size, alpha;
};

struct SpaceGameState {
    float width = 1080.0f;
    float height = 2200.0f;
    float playerX = 540.0f;
    float playerY = 1820.0f;
    float targetX = 540.0f;
    float targetY = 1820.0f;
    float playerTilt = 0.0f;

    int hp = 3;
    int maxHp = 5;
    int score = 0;
    int wave = 1;
    int combo = 1;
    float comboTimer = 0.0f;
    int killsInWave = 0;
    int waveTarget = 10;
    bool gameOver = false;

    float shieldTimer = 0.0f;
    float rapidTimer = 0.0f;
    float spreadTimer = 0.0f;
    float slowTimer = 0.0f;
    float invulnTimer = 0.0f;
    float fireCooldown = 0.0f;
    float spawnTimer = 0.4f;
    float shakeTimer = 0.0f;
    float shakeAmp = 0.0f;
    float bossWarningTimer = 0.0f;
    bool bossActive = false;
    int pendingEvents = 0; // bitmask: 1=shoot, 2=hit, 4=explode, 8=powerup, 16=hurt, 32=wave, 64=gameover

    XorRng rng{0xC0FFEE42u};
    std::vector<Bullet> bullets;
    std::vector<Enemy> enemies;
    std::vector<PowerUp> powerUps;
    std::vector<Spark> sparks;
    std::vector<Star> stars;

    void initStars() {
        stars.clear();
        stars.reserve(64);
        for (int i = 0; i < 64; ++i) {
            Star s{};
            s.x = rng.range(0.0f, width);
            s.y = rng.range(0.0f, height);
            float layer = rng.nextFloat();
            s.speed = 60.0f + layer * 240.0f;
            s.size = 1.4f + layer * 2.6f;
            s.alpha = 0.25f + layer * 0.65f;
            stars.push_back(s);
        }
    }

    void reset(float w, float h) {
        if (w > 10.0f) width = w;
        if (h > 10.0f) height = h;
        playerX = width * 0.5f;
        playerY = height * 0.80f;
        targetX = playerX;
        targetY = playerY;
        playerTilt = 0.0f;

        hp = 3;
        score = 0;
        wave = 1;
        combo = 1;
        comboTimer = 0.0f;
        killsInWave = 0;
        waveTarget = 10;
        gameOver = false;

        shieldTimer = 2.0f;
        rapidTimer = 0.0f;
        spreadTimer = 0.0f;
        slowTimer = 0.0f;
        invulnTimer = 1.0f;
        fireCooldown = 0.1f;
        spawnTimer = 0.35f;
        shakeTimer = 0.0f;
        shakeAmp = 0.0f;
        bossWarningTimer = 0.0f;
        bossActive = false;
        pendingEvents = 0;

        bullets.clear();
        enemies.clear();
        powerUps.clear();
        sparks.clear();
        bullets.reserve(128);
        enemies.reserve(48);
        powerUps.reserve(16);
        sparks.reserve(160);
        initStars();
    }

    void emitSparks(float x, float y, int count, int colorKind, float baseSpeed) {
        for (int i = 0; i < count && sparks.size() < 220; ++i) {
            float ang = rng.range(0.0f, 6.2831853f);
            float spd = baseSpeed * rng.range(0.3f, 1.3f);
            Spark sp{};
            sp.x = x;
            sp.y = y;
            sp.vx = std::cosf(ang) * spd;
            sp.vy = std::sinf(ang) * spd;
            sp.maxLife = rng.range(0.22f, 0.58f);
            sp.life = sp.maxLife;
            sp.size = rng.range(2.2f, 5.5f);
            sp.colorKind = colorKind;
            sparks.push_back(sp);
        }
    }

    void spawnEnemy() {
        float scale = width / 1080.0f;
        float roll = rng.nextFloat();
        Enemy e{};
        if (roll < 0.48f) {
            // Asteroid
            e.kind = 0;
            e.r = rng.range(28.0f, 52.0f) * scale;
            e.x = rng.range(e.r + 12.0f, width - e.r - 12.0f);
            e.y = -e.r - 20.0f;
            e.vx = rng.range(-48.0f, 48.0f) * scale;
            e.vy = rng.range(180.0f, 300.0f + wave * 18.0f) * scale;
            e.hp = e.maxHp = (e.r > 42.0f * scale) ? (2.0f + wave * 0.35f) : (1.0f + wave * 0.2f);
            e.rotSpeed = rng.range(-2.6f, 2.6f);
            e.shootTimer = 999.0f;
        } else if (roll < 0.80f) {
            // Drone
            e.kind = 1;
            e.r = 32.0f * scale;
            e.x = rng.range(e.r + 18.0f, width - e.r - 18.0f);
            e.y = -e.r - 20.0f;
            e.vx = rng.range(-120.0f, 120.0f) * scale;
            e.vy = rng.range(200.0f, 290.0f + wave * 16.0f) * scale;
            e.hp = e.maxHp = 2.0f + wave * 0.45f;
            e.rotSpeed = 0.0f;
            e.shootTimer = rng.range(1.1f, 2.3f);
        } else {
            // Interceptor
            e.kind = 2;
            e.r = 38.0f * scale;
            e.x = rng.range(e.r + 24.0f, width - e.r - 24.0f);
            e.y = -e.r - 20.0f;
            e.vx = (playerX > width * 0.5f ? -110.0f : 110.0f) * scale;
            e.vy = rng.range(240.0f, 330.0f + wave * 20.0f) * scale;
            e.hp = e.maxHp = 3.0f + wave * 0.7f;
            e.rotSpeed = 0.0f;
            e.shootTimer = rng.range(0.75f, 1.5f);
        }
        enemies.push_back(e);
    }

    void spawnBoss() {
        float scale = width / 1080.0f;
        Enemy b{};
        b.kind = 3;
        b.r = 96.0f * scale;
        b.x = width * 0.5f;
        b.y = -b.r - 40.0f;
        b.vx = 175.0f * scale;
        b.vy = 130.0f * scale;
        b.hp = b.maxHp = 35.0f + wave * 18.0f;
        b.shootTimer = 1.2f;
        enemies.push_back(b);
        bossActive = true;
        bossWarningTimer = 2.0f;
    }

    void maybeDropPowerUp(float x, float y, bool guaranteed) {
        if (!guaranteed && rng.nextFloat() > 0.20f) return;
        PowerUp p{};
        p.x = x;
        p.y = y;
        p.vy = 165.0f * (width / 1080.0f);
        p.life = 9.0f;
        float r = rng.nextFloat();
        if (r < 0.26f) p.kind = 0;      // Rapid Fire
        else if (r < 0.52f) p.kind = 1; // Spread Shot
        else if (r < 0.74f) p.kind = 2; // Shield
        else if (r < 0.89f) p.kind = 3; // Repair HP
        else p.kind = 4;                // Slow-Mo
        powerUps.push_back(p);
    }

    void hurtPlayer() {
        if (invulnTimer > 0.0f || gameOver) return;
        if (shieldTimer > 0.0f) {
            shieldTimer = 0.0f;
            invulnTimer = 1.0f;
            shakeTimer = 0.22f;
            shakeAmp = 14.0f;
            emitSparks(playerX, playerY, 20, 0, 320.0f);
            pendingEvents |= 4;
            return;
        }
        hp -= 1;
        combo = 1;
        invulnTimer = 1.4f;
        shakeTimer = 0.35f;
        shakeAmp = 24.0f;
        emitSparks(playerX, playerY, 28, 1, 380.0f);
        pendingEvents |= 16;
        if (hp <= 0) {
            hp = 0;
            gameOver = true;
            pendingEvents |= 64;
        }
    }

    void step(float dt, bool firing) {
        dt = clampf(dt, 0.0f, 0.045f);
        pendingEvents = 0;
        const float scale = width / 1080.0f;
        const float worldTimeScale = slowTimer > 0.0f ? 0.52f : 1.0f;
        const float eDt = dt * worldTimeScale;

        // Parallax starfield always animates softly
        for (Star& s : stars) {
            s.y += s.speed * (gameOver ? 0.3f : worldTimeScale) * dt;
            if (s.y > height + 8.0f) {
                s.y = -8.0f;
                s.x = rng.range(0.0f, width);
            }
        }

        if (shakeTimer > 0.0f) {
            shakeTimer = std::max(0.0f, shakeTimer - dt);
        }
        if (bossWarningTimer > 0.0f) {
            bossWarningTimer = std::max(0.0f, bossWarningTimer - dt);
        }

        // Sparks
        for (size_t i = 0; i < sparks.size();) {
            Spark& sp = sparks[i];
            sp.life -= dt;
            if (sp.life <= 0.0f) {
                sp = sparks.back();
                sparks.pop_back();
                continue;
            }
            sp.x += sp.vx * dt;
            sp.y += sp.vy * dt;
            sp.vx *= 0.96f;
            sp.vy *= 0.96f;
            ++i;
        }

        if (gameOver) {
            return;
        }

        // Timers
        if (shieldTimer > 0.0f) shieldTimer = std::max(0.0f, shieldTimer - dt);
        if (rapidTimer > 0.0f) rapidTimer = std::max(0.0f, rapidTimer - dt);
        if (spreadTimer > 0.0f) spreadTimer = std::max(0.0f, spreadTimer - dt);
        if (slowTimer > 0.0f) slowTimer = std::max(0.0f, slowTimer - dt);
        if (invulnTimer > 0.0f) invulnTimer = std::max(0.0f, invulnTimer - dt);
        if (comboTimer > 0.0f) {
            comboTimer -= dt;
            if (comboTimer <= 0.0f) combo = 1;
        }

        // Smooth responsive player tracking
        float follow = clampf(dt * 18.0f, 0.0f, 1.0f);
        float prevX = playerX;
        playerX += (clampf(targetX, 42.0f * scale, width - 42.0f * scale) - playerX) * follow;
        playerY += (clampf(targetY, height * 0.28f, height - 110.0f * scale) - playerY) * follow;
        float vx = (playerX - prevX) / std::max(0.008f, dt);
        playerTilt += (clampf(vx / (1400.0f * scale), -1.0f, 1.0f) - playerTilt) * clampf(dt * 12.0f, 0.0f, 1.0f);

        // Auto-fire
        fireCooldown -= dt;
        if (firing && fireCooldown <= 0.0f) {
            fireCooldown = rapidTimer > 0.0f ? 0.095f : 0.175f;
            float bSpeed = -1280.0f * scale;
            if (spreadTimer > 0.0f) {
                bullets.push_back({playerX, playerY - 38.0f * scale, 0.0f, bSpeed, true, 1});
                bullets.push_back({playerX - 18.0f * scale, playerY - 26.0f * scale, -210.0f * scale, bSpeed * 0.96f, true, 1});
                bullets.push_back({playerX + 18.0f * scale, playerY - 26.0f * scale, 210.0f * scale, bSpeed * 0.96f, true, 1});
            } else {
                bullets.push_back({playerX - 12.0f * scale, playerY - 32.0f * scale, 0.0f, bSpeed, true, 1});
                bullets.push_back({playerX + 12.0f * scale, playerY - 32.0f * scale, 0.0f, bSpeed, true, 1});
            }
            pendingEvents |= 1;
        }

        // Spawn enemies / boss
        if (!bossActive) {
            spawnTimer -= eDt;
            if (spawnTimer <= 0.0f && enemies.size() < 24) {
                spawnEnemy();
                float base = std::max(0.32f, 1.05f - wave * 0.065f);
                spawnTimer = rng.range(base * 0.72f, base * 1.15f);
            }
        }

        // Update bullets
        for (size_t i = 0; i < bullets.size();) {
            Bullet& b = bullets[i];
            float bdt = b.friendly ? dt : eDt;
            b.x += b.vx * bdt;
            b.y += b.vy * bdt;
            if (b.y < -60.0f || b.y > height + 60.0f || b.x < -60.0f || b.x > width + 60.0f) {
                b = bullets.back();
                bullets.pop_back();
                continue;
            }
            if (!b.friendly) {
                float dx = b.x - playerX;
                float dy = b.y - playerY;
                float hitR = 28.0f * scale;
                if (dx * dx + dy * dy < hitR * hitR) {
                    b = bullets.back();
                    bullets.pop_back();
                    hurtPlayer();
                    continue;
                }
            }
            ++i;
        }

        // Update enemies & bullet collisions
        for (size_t i = 0; i < enemies.size();) {
            Enemy& e = enemies[i];
            e.rot += e.rotSpeed * eDt;
            if (e.kind == 3) {
                // Boss hovers near top and strafes
                float targetBossY = height * 0.17f;
                if (e.y < targetBossY) {
                    e.y += e.vy * eDt;
                } else {
                    e.x += e.vx * eDt;
                    if (e.x < e.r + 24.0f * scale) {
                        e.x = e.r + 24.0f * scale;
                        e.vx = std::fabs(e.vx);
                    } else if (e.x > width - e.r - 24.0f * scale) {
                        e.x = width - e.r - 24.0f * scale;
                        e.vx = -std::fabs(e.vx);
                    }
                }
                e.shootTimer -= eDt;
                if (e.shootTimer <= 0.0f) {
                    e.shootTimer = std::max(0.45f, 1.05f - wave * 0.04f);
                    for (int k = -2; k <= 2; ++k) {
                        float vxShot = k * 145.0f * scale;
                        bullets.push_back({e.x, e.y + e.r * 0.7f, vxShot, 480.0f * scale, false, 1});
                    }
                }
            } else {
                e.x += e.vx * eDt;
                e.y += e.vy * eDt;
                if (e.x < e.r || e.x > width - e.r) {
                    e.vx = -e.vx;
                    e.x = clampf(e.x, e.r, width - e.r);
                }
                if (e.kind >= 1 && e.y > 0.0f && e.y < height * 0.72f) {
                    e.shootTimer -= eDt;
                    if (e.shootTimer <= 0.0f) {
                        e.shootTimer = e.kind == 2 ? rng.range(1.0f, 1.6f) : rng.range(1.5f, 2.5f);
                        float aimX = playerX - e.x;
                        float aimY = playerY - e.y;
                        float len = std::max(1.0f, std::sqrtf(aimX * aimX + aimY * aimY));
                        float spd = (e.kind == 2 ? 520.0f : 430.0f) * scale;
                        bullets.push_back({e.x, e.y + e.r * 0.6f, (aimX / len) * spd, (aimY / len) * spd, false, 1});
                    }
                }
            }

            if (e.y > height + e.r + 40.0f && e.kind != 3) {
                e = enemies.back();
                enemies.pop_back();
                continue;
            }

            // Friendly bullet hits
            bool destroyed = false;
            for (size_t j = 0; j < bullets.size();) {
                Bullet& b = bullets[j];
                if (!b.friendly) {
                    ++j;
                    continue;
                }
                float dx = b.x - e.x;
                float dy = b.y - e.y;
                float hr = e.r + 12.0f * scale;
                if (dx * dx + dy * dy <= hr * hr) {
                    e.hp -= static_cast<float>(b.damage);
                    emitSparks(b.x, b.y, 4, e.kind == 3 ? 1 : 0, 180.0f);
                    b = bullets.back();
                    bullets.pop_back();
                    pendingEvents |= 2;
                    if (e.hp <= 0.0f) {
                        destroyed = true;
                        break;
                    }
                    continue;
                }
                ++j;
            }

            if (destroyed) {
                int pts = e.kind == 3 ? 1500 : (e.kind == 2 ? 180 : (e.kind == 1 ? 120 : 60));
                score += pts * combo;
                combo = std::min(8, combo + 1);
                comboTimer = 3.2f;
                emitSparks(e.x, e.y, e.kind == 3 ? 48 : 16, e.kind >= 1 ? 1 : 0, e.kind == 3 ? 480.0f : 290.0f);
                shakeTimer = e.kind == 3 ? 0.5f : 0.1f;
                shakeAmp = e.kind == 3 ? 26.0f : 8.0f;
                maybeDropPowerUp(e.x, e.y, e.kind == 3);
                pendingEvents |= 4;
                if (e.kind == 3) {
                    bossActive = false;
                    ++wave;
                    killsInWave = 0;
                    waveTarget = 10 + wave * 3;
                    pendingEvents |= 32;
                } else {
                    ++killsInWave;
                    if (!bossActive && killsInWave >= waveTarget) {
                        if (wave % 3 == 0) {
                            spawnBoss();
                        } else {
                            ++wave;
                            killsInWave = 0;
                            waveTarget = 10 + wave * 3;
                            pendingEvents |= 32;
                        }
                    }
                }
                e = enemies.back();
                enemies.pop_back();
                continue;
            }

            // Player body collision
            float dx = e.x - playerX;
            float dy = e.y - playerY;
            float cr = e.r + 24.0f * scale;
            if (dx * dx + dy * dy < cr * cr) {
                hurtPlayer();
                if (e.kind != 3) {
                    emitSparks(e.x, e.y, 14, 1, 260.0f);
                    e = enemies.back();
                    enemies.pop_back();
                    continue;
                }
            }
            ++i;
        }

        // Update power-ups
        for (size_t i = 0; i < powerUps.size();) {
            PowerUp& p = powerUps[i];
            p.y += p.vy * dt;
            p.life -= dt;
            if (p.y > height + 40.0f || p.life <= 0.0f) {
                p = powerUps.back();
                powerUps.pop_back();
                continue;
            }
            float dx = p.x - playerX;
            float dy = p.y - playerY;
            float pr = 56.0f * scale;
            if (dx * dx + dy * dy <= pr * pr) {
                if (p.kind == 0) rapidTimer = 7.0f;
                else if (p.kind == 1) spreadTimer = 8.0f;
                else if (p.kind == 2) shieldTimer = 10.0f;
                else if (p.kind == 3) hp = std::min(maxHp, hp + 1);
                else if (p.kind == 4) slowTimer = 6.0f;
                score += 100;
                emitSparks(p.x, p.y, 14, 1, 240.0f);
                pendingEvents |= 8;
                p = powerUps.back();
                powerUps.pop_back();
                continue;
            }
            ++i;
        }
    }
};

} // namespace

// ============================================================================
// Motion Blur Native Physics JNI
// ============================================================================
extern "C" JNIEXPORT void JNICALL
Java_org_telegram_nothing_visuals_NothingMotionBlurController_nativeComputeMotionBlur(
        JNIEnv* env,
        jclass,
        jfloat instVx,
        jfloat instVy,
        jfloat prevVx,
        jfloat prevVy,
        jfloat intensity,
        jfloat stretchCfg,
        jint mode,
        jboolean isSwipe,
        jboolean isPopupPulse,
        jfloat minRadius,
        jfloatArray outParams) {
    if (!outParams || env->GetArrayLength(outParams) < 6) {
        return;
    }
    const float emaVx = prevVx * 0.45f + instVx * 0.55f;
    const float emaVy = prevVy * 0.45f + instVy * 0.55f;
    const float speedX = std::max(0.0f, emaVx - 2.2f);
    const float speedY = std::max(0.0f, emaVy - 2.2f);
    const float divisor = isSwipe ? 30.0f : 34.0f;

    float rx = std::min(48.0f, (speedX / divisor) * intensity);
    float ry = std::min(48.0f, (speedY / divisor) * intensity);

    if (mode == 2) {
        const float maxR = std::max(rx, ry);
        rx = maxR * 0.72f;
        ry = maxR * 0.72f;
    } else {
        if (rx >= ry) {
            ry = ry >= minRadius ? ry : 0.0f;
        } else {
            rx = rx >= minRadius ? rx : 0.0f;
        }
    }

    float sx = 1.0f;
    float sy = 1.0f;
    if (stretchCfg > 0.02f && mode != 2 && !isPopupPulse) {
        sx = 1.0f + std::min(0.045f, (rx / 48.0f) * 0.018f * stretchCfg);
        sy = 1.0f + std::min(0.045f, (ry / 48.0f) * 0.018f * stretchCfg);
    }

    const float res[6] = {emaVx, emaVy, rx, ry, sx, sy};
    env->SetFloatArrayRegion(outParams, 0, 6, res);
}

// ============================================================================
// Space Shooter Retro Game JNI
// ============================================================================
extern "C" JNIEXPORT jlong JNICALL
Java_org_telegram_nothing_game_NothingSpaceGameActivity_nativeCreateGame(JNIEnv*, jclass, jfloat w, jfloat h) {
    auto* st = new SpaceGameState();
    st->rng = XorRng(static_cast<uint32_t>(reinterpret_cast<uintptr_t>(st) ^ 0xA5317F29u));
    st->reset(w, h);
    return reinterpret_cast<jlong>(st);
}

extern "C" JNIEXPORT void JNICALL
Java_org_telegram_nothing_game_NothingSpaceGameActivity_nativeDestroyGame(JNIEnv*, jclass, jlong ptr) {
    delete reinterpret_cast<SpaceGameState*>(ptr);
}

extern "C" JNIEXPORT void JNICALL
Java_org_telegram_nothing_game_NothingSpaceGameActivity_nativeResetGame(JNIEnv*, jclass, jlong ptr, jfloat w, jfloat h) {
    auto* st = reinterpret_cast<SpaceGameState*>(ptr);
    if (st) st->reset(w, h);
}

extern "C" JNIEXPORT void JNICALL
Java_org_telegram_nothing_game_NothingSpaceGameActivity_nativeSetTarget(JNIEnv*, jclass, jlong ptr, jfloat tx, jfloat ty) {
    auto* st = reinterpret_cast<SpaceGameState*>(ptr);
    if (!st) return;
    st->targetX = tx;
    st->targetY = ty;
}

extern "C" JNIEXPORT jint JNICALL
Java_org_telegram_nothing_game_NothingSpaceGameActivity_nativeStepAndPack(
        JNIEnv* env,
        jclass,
        jlong ptr,
        jfloat dt,
        jboolean firing,
        jintArray outMeta,
        jfloatArray outEntities) {
    auto* st = reinterpret_cast<SpaceGameState*>(ptr);
    if (!st || !outMeta || !outEntities) return 0;

    st->step(dt, firing == JNI_TRUE);

    // Pack metadata (14 ints)
    if (env->GetArrayLength(outMeta) >= 14) {
        const int32_t meta[14] = {
            st->score,
            st->hp,
            st->wave,
            st->combo,
            st->gameOver ? 1 : 0,
            st->pendingEvents,
            static_cast<int32_t>(st->stars.size()),
            static_cast<int32_t>(st->enemies.size()),
            static_cast<int32_t>(st->bullets.size()),
            static_cast<int32_t>(st->powerUps.size()),
            static_cast<int32_t>(st->sparks.size()),
            static_cast<int32_t>(st->shieldTimer * 100.0f),
            static_cast<int32_t>(st->rapidTimer * 100.0f),
            static_cast<int32_t>(st->spreadTimer * 100.0f)
        };
        env->SetIntArrayRegion(outMeta, 0, 14, meta);
    }

    // Flat float buffer layout:
    // header[8]: playerX, playerY, playerTilt, shakeX, shakeY, invulnAlpha, slowActive, bossWarn
    // stars: 4 floats each (x, y, size, alpha)
    // enemies: 6 floats each (x, y, r, kind, hpRatio, rot)
    // bullets: 3 floats each (x, y, friendly)
    // powerUps: 3 floats each (x, y, kind)
    // sparks: 5 floats each (x, y, size, alpha, colorKind)
    const int cap = env->GetArrayLength(outEntities);
    std::vector<float> buf;
    buf.reserve(8 + st->stars.size() * 4 + st->enemies.size() * 6 + st->bullets.size() * 3 + st->powerUps.size() * 3 + st->sparks.size() * 5);

    const float sx = st->shakeTimer > 0.0f ? st->rng.range(-st->shakeAmp, st->shakeAmp) * st->shakeTimer * 3.0f : 0.0f;
    const float sy = st->shakeTimer > 0.0f ? st->rng.range(-st->shakeAmp, st->shakeAmp) * st->shakeTimer * 3.0f : 0.0f;
    buf.push_back(st->playerX);
    buf.push_back(st->playerY);
    buf.push_back(st->playerTilt);
    buf.push_back(sx);
    buf.push_back(sy);
    buf.push_back(st->invulnTimer > 0.0f ? (std::sinf(st->invulnTimer * 36.0f) > 0.0f ? 0.35f : 1.0f) : 1.0f);
    buf.push_back(st->slowTimer > 0.0f ? 1.0f : 0.0f);
    buf.push_back(st->bossWarningTimer);

    for (const Star& s : st->stars) {
        buf.push_back(s.x);
        buf.push_back(s.y);
        buf.push_back(s.size);
        buf.push_back(s.alpha);
    }
    for (const Enemy& e : st->enemies) {
        buf.push_back(e.x);
        buf.push_back(e.y);
        buf.push_back(e.r);
        buf.push_back(static_cast<float>(e.kind));
        buf.push_back(clampf(e.hp / std::max(1.0f, e.maxHp), 0.0f, 1.0f));
        buf.push_back(e.rot);
    }
    for (const Bullet& b : st->bullets) {
        buf.push_back(b.x);
        buf.push_back(b.y);
        buf.push_back(b.friendly ? 1.0f : 0.0f);
    }
    for (const PowerUp& p : st->powerUps) {
        buf.push_back(p.x);
        buf.push_back(p.y);
        buf.push_back(static_cast<float>(p.kind));
    }
    for (const Spark& sp : st->sparks) {
        buf.push_back(sp.x);
        buf.push_back(sp.y);
        buf.push_back(sp.size);
        buf.push_back(clampf(sp.life / std::max(0.01f, sp.maxLife), 0.0f, 1.0f));
        buf.push_back(static_cast<float>(sp.colorKind));
    }

    const int writeCount = std::min(cap, static_cast<int>(buf.size()));
    if (writeCount > 0) {
        env->SetFloatArrayRegion(outEntities, 0, writeCount, buf.data());
    }
    return writeCount;
}
