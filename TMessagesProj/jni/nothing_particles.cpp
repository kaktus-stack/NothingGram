#include <jni.h>
#include <cmath>
#include <cstdint>
#include <vector>

namespace {

constexpr int STYLE_SNOWFLAKES = 0;
constexpr int STYLE_SAKURA = 1;
constexpr int STYLE_MATRIX = 2;
constexpr int STYLE_RAIN = 3;
constexpr int STYLE_LEAVES = 4;

struct NativeParticle {
    float x;
    float y;
    float vx;
    float vy;
    float velocity;
    float alpha;
    float lifeTime;
    float currentTime;
    float scale;
    int32_t seed;
};

struct NativeParticlePool {
    std::vector<NativeParticle> particles;
    std::vector<float> packed;
    uint32_t rngState;

    NativeParticlePool() : rngState(0x9E3779B9u) {
        particles.reserve(320);
        packed.reserve(320 * 6);
    }

    inline uint32_t nextU32() {
        uint32_t x = rngState;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        rngState = x ? x : 0x6C8E9CF5u;
        return rngState;
    }

    inline float nextFloat() {
        return static_cast<float>(nextU32() & 0x00FFFFFFu) / 16777216.0f;
    }

    inline int32_t nextInt(int32_t bound) {
        if (bound <= 0) return 0;
        return static_cast<int32_t>(nextU32() % static_cast<uint32_t>(bound));
    }

    static inline float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }

    static inline float accelInterp(float t) {
        t = clamp01(t);
        return t * t;
    }

    static inline float decelInterp(float t) {
        t = clamp01(t);
        float inv = 1.0f - t;
        return 1.0f - inv * inv;
    }
};

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_org_telegram_ui_Components_SnowflakesEffect_nativeCreate(JNIEnv*, jclass) {
    auto* pool = new NativeParticlePool();
    pool->rngState ^= static_cast<uint32_t>(reinterpret_cast<uintptr_t>(pool) & 0xFFFFFFFFu);
    if (pool->rngState == 0) {
        pool->rngState = 0xA5A55A5Au;
    }
    return reinterpret_cast<jlong>(pool);
}

extern "C" JNIEXPORT void JNICALL
Java_org_telegram_ui_Components_SnowflakesEffect_nativeDestroy(JNIEnv*, jclass, jlong ptr) {
    auto* pool = reinterpret_cast<NativeParticlePool*>(ptr);
    delete pool;
}

extern "C" JNIEXPORT jint JNICALL
Java_org_telegram_ui_Components_SnowflakesEffect_nativeStepAndPack(
        JNIEnv* env,
        jclass,
        jlong ptr,
        jint width,
        jint height,
        jint statusBarH,
        jint viewType,
        jint style,
        jint maxCount,
        jfloat density,
        jfloat speedMult,
        jfloat sizeMult,
        jfloat rotSpeedMult,
        jfloat dtMs,
        jfloatArray outPacked) {
    auto* pool = reinterpret_cast<NativeParticlePool*>(ptr);
    if (!pool || width <= 0 || height <= 0 || maxCount <= 0 || !outPacked) {
        return 0;
    }

    const int cappedMax = maxCount > 320 ? 320 : maxCount;
    const float clampedDt = dtMs < 0.0f ? 0.0f : (dtMs > 34.0f ? 34.0f : dtMs);
    const float swayAmp = 0.8f * density;
    constexpr float kDegToRad = 3.14159265f / 180.0f;

    // 1. Update active particles in contiguous memory with O(1) swap-erase
    for (size_t i = 0; i < pool->particles.size();) {
        NativeParticle& p = pool->particles[i];
        if (p.currentTime >= p.lifeTime) {
            p = pool->particles.back();
            pool->particles.pop_back();
            continue;
        }
        if (viewType == 0) {
            if (p.currentTime < 200.0f) {
                p.alpha = NativeParticlePool::accelInterp(p.currentTime / 200.0f);
            } else {
                const float denom = p.lifeTime - 200.0f;
                p.alpha = denom > 1.0f ? (1.0f - NativeParticlePool::decelInterp((p.currentTime - 200.0f) / denom)) : 0.0f;
            }
        } else {
            if (p.currentTime < 200.0f) {
                p.alpha = NativeParticlePool::accelInterp(p.currentTime / 200.0f);
            } else if (p.lifeTime - p.currentTime < 2000.0f) {
                p.alpha = NativeParticlePool::decelInterp((p.lifeTime - p.currentTime) / 2000.0f);
            } else {
                p.alpha = 1.0f;
            }
        }

        const float stepFactor = (p.velocity * clampedDt) / 500.0f;
        p.x += p.vx * stepFactor;
        if (style == STYLE_SAKURA || style == STYLE_LEAVES) {
            p.x += std::sinf(p.currentTime / 250.0f) * swayAmp;
        }
        p.y += p.vy * stepFactor;
        p.currentTime += clampedDt;
        ++i;
    }

    // 2. Spawn new particles when below target budget
    const int createPerFrame = (viewType == 0) ? 1 : 10;
    if (static_cast<int>(pool->particles.size()) < cappedMax) {
        const float minY = (viewType == 0) ? static_cast<float>(statusBarH) : 0.0f;
        const float spanY = (viewType == 0)
                ? static_cast<float>(height - static_cast<int>(20.0f * density) - statusBarH)
                : static_cast<float>(height);
        const float safeSpanY = spanY > 1.0f ? spanY : 1.0f;

        for (int i = 0; i < createPerFrame; ++i) {
            if (static_cast<int>(pool->particles.size()) >= cappedMax) {
                break;
            }
            if (pool->nextFloat() > 0.7f) {
                const float angleRad = static_cast<float>(pool->nextInt(40) - 20 + 90) * kDegToRad;
                NativeParticle p{};
                p.x = pool->nextFloat() * static_cast<float>(width);
                p.y = minY + pool->nextFloat() * safeSpanY;
                p.vx = std::cosf(angleRad);
                p.vy = std::sinf(angleRad);
                p.alpha = 0.0f;
                p.currentTime = 0.0f;
                p.scale = (0.18f + pool->nextFloat() * 1.02f) * sizeMult;
                p.seed = static_cast<int32_t>(pool->nextU32() & 0x7FFFFFFFu);
                p.lifeTime = (viewType == 0)
                        ? (2000.0f + static_cast<float>(pool->nextInt(100)))
                        : (3000.0f + static_cast<float>(pool->nextInt(2000)));
                p.velocity = (20.0f + pool->nextFloat() * 4.0f) * speedMult;
                pool->particles.push_back(p);
            }
        }
    }

    // 3. Pack flat buffer: [x, y, alpha, scale, rotDeg, variant]
    const int arrLen = env->GetArrayLength(outPacked);
    int outCount = static_cast<int>(pool->particles.size());
    if (outCount * 6 > arrLen) {
        outCount = arrLen / 6;
    }
    pool->packed.resize(static_cast<size_t>(outCount) * 6);

    float rotFactor = 0.4f;
    if (style == STYLE_SAKURA) rotFactor = 0.5f;
    else if (style == STYLE_LEAVES) rotFactor = 0.6f;

    for (int i = 0; i < outCount; ++i) {
        const NativeParticle& p = pool->particles[i];
        const int base = i * 6;
        const int32_t baseDeg = p.seed % 360;
        const float rotDeg = std::fmod(static_cast<float>(baseDeg) + rotFactor * p.y * rotSpeedMult, 360.0f);
        int32_t variant = 0;
        if (style == STYLE_MATRIX) {
            variant = (p.seed + static_cast<int32_t>(p.y * speedMult / 30.0f)) % 10;
            if (variant < 0) variant = -variant;
        } else if (style == STYLE_LEAVES) {
            variant = p.seed % 5;
            if (variant < 0) variant = -variant;
        }
        pool->packed[base] = p.x;
        pool->packed[base + 1] = p.y;
        pool->packed[base + 2] = NativeParticlePool::clamp01(p.alpha);
        pool->packed[base + 3] = p.scale;
        pool->packed[base + 4] = rotDeg;
        pool->packed[base + 5] = static_cast<float>(variant);
    }

    if (outCount > 0) {
        env->SetFloatArrayRegion(outPacked, 0, outCount * 6, pool->packed.data());
    }
    return outCount;
}
