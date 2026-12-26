package org.telegram.nothing.newyear;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;

import org.telegram.messenger.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Nothing-style tactile sound engine + looping festive background music for the New Year quest.
 * - Zero harsh 8-bit square/sawtooth buzzing: uses soft sine/triangle Glyph chimes, damped woody
 *   taps, filtered micro-ticks and glassy harmonics.
 * - Loops two cozy/tense public-domain festive tracks (`ny_bgm_cozy`, `ny_bgm_boss`) via MediaPlayer.
 */
final class NothingNewYearSound {

    private static final int SAMPLE_RATE = 22050;
    private final Context context;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private volatile boolean muted = false;

    private MediaPlayer bgmPlayer;
    private int currentMusicMode = 0; // 0=none, 1=cozy, 2=boss
    private boolean paused = false;

    NothingNewYearSound(Context context) {
        this.context = context != null ? context.getApplicationContext() : null;
    }

    void setMuted(boolean m) {
        muted = m;
        updateBgmVolume();
    }

    boolean isMuted() {
        return muted;
    }

    synchronized void setMusicMode(int mode) {
        if (currentMusicMode == mode && bgmPlayer != null) {
            if (!paused && !bgmPlayer.isPlaying()) {
                try { bgmPlayer.start(); } catch (Throwable ignored) {}
            }
            return;
        }
        currentMusicMode = mode;
        stopBgmInternal();
        if (mode == 0 || context == null) return;
        int resId = mode == 2 ? R.raw.ny_bgm_boss : R.raw.ny_bgm_cozy;
        try {
            MediaPlayer mp = MediaPlayer.create(context, resId);
            if (mp == null) return;
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setLooping(true);
            float v = muted ? 0f : (mode == 2 ? 0.36f : 0.38f);
            mp.setVolume(v, v);
            bgmPlayer = mp;
            if (!paused) {
                mp.start();
            }
        } catch (Throwable ignored) {
            stopBgmInternal();
        }
    }

    synchronized void pauseMusic() {
        paused = true;
        if (bgmPlayer != null) {
            try {
                if (bgmPlayer.isPlaying()) bgmPlayer.pause();
            } catch (Throwable ignored) {}
        }
    }

    synchronized void resumeMusic() {
        paused = false;
        if (bgmPlayer != null) {
            try {
                if (!bgmPlayer.isPlaying()) bgmPlayer.start();
                updateBgmVolume();
            } catch (Throwable ignored) {}
        } else if (currentMusicMode != 0) {
            int m = currentMusicMode;
            currentMusicMode = 0;
            setMusicMode(m);
        }
    }

    private synchronized void updateBgmVolume() {
        if (bgmPlayer == null) return;
        try {
            float v = muted ? 0f : (currentMusicMode == 2 ? 0.36f : 0.38f);
            bgmPlayer.setVolume(v, v);
        } catch (Throwable ignored) {}
    }

    private void stopBgmInternal() {
        if (bgmPlayer != null) {
            try { bgmPlayer.stop(); } catch (Throwable ignored) {}
            try { bgmPlayer.release(); } catch (Throwable ignored) {}
            bgmPlayer = null;
        }
    }

    void release() {
        synchronized (this) {
            currentMusicMode = 0;
            stopBgmInternal();
        }
        exec.shutdownNow();
    }

    // --- Soft Nothing Glyph / Tactile OS SFX (zero harsh square/saw buzz!) ---

    void playVoiceKaktus() { playGlyphBlip(240, 220, 32, 0.06f); }
    void playVoicePalitra() { playGlyphBlip(620, 660, 28, 0.055f); }
    void playVoiceBoss() { playGlyphBlip(145, 118, 42, 0.08f); }

    void playClick() { playTactileTick(1500, 760, 18, 0.12f); }
    void playTvSwitch() { playDoubleTick(920, 1380, 22, 0.14f); }
    void playNodeLock() { playGlyphChime(new int[]{740, 1108}, 36, 0.10f); }

    void playShoot() { playSoftSweep(980, 380, 48, 0.11f, true); }
    void playFanBurst() { playGlyphChord(new double[]{523.25, 783.99, 1046.5}, 125, 0.13f); }
    void playHit() { playSoftThud(220, 92, 46, 0.11f); }
    void playHurt() { playSoftThud(145, 52, 135, 0.19f); }
    void playStomp() { playSoftThud(108, 36, 165, 0.22f); }
    void playGlassBreak() { playCrystalScatter(220, 0.13f); }
    void playWhistle() { playSoftSweep(780, 1320, 190, 0.09f, false); }
    void playToken() { playGlyphChime(new int[]{880, 1318, 1760}, 44, 0.12f); }
    void playWaterHeal() { playGlyphChime(new int[]{440, 587, 784, 1175}, 56, 0.14f); }
    void playPhaseSlam() { playSoftThud(122, 34, 240, 0.24f); }
    void playChime() { playBellChime(new double[]{523.25, 659.25, 783.99, 1046.5}, 240, 0.19f); }
    void playVictory() { playBellChime(new double[]{523.25, 659.25, 783.99, 987.77, 1174.66}, 150, 0.18f); }

    private void playGlyphBlip(double fStart, double fEnd, int ms, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int n = Math.max(1, (SAMPLE_RATE * ms) / 1000);
                short[] pcm = new short[n];
                double phase = 0.0;
                for (int i = 0; i < n; i++) {
                    double t = i / (double) n;
                    double freq = fStart + (fEnd - fStart) * t;
                    phase += freq / SAMPLE_RATE;
                    double s = Math.sin(2.0 * Math.PI * phase)
                            + 0.20 * Math.sin(4.0 * Math.PI * phase);
                    double env = Math.sin(Math.PI * t);
                    pcm[i] = clamp(s * env * vol * 0.85);
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playTactileTick(double fStart, double fEnd, int ms, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int n = Math.max(1, (SAMPLE_RATE * ms) / 1000);
                short[] pcm = new short[n];
                double phase = 0.0;
                for (int i = 0; i < n; i++) {
                    double t = i / (double) n;
                    double freq = fStart + (fEnd - fStart) * Math.pow(t, 0.55);
                    phase += freq / SAMPLE_RATE;
                    double env = Math.exp(-t * 6.5) * Math.min(1.0, i / 12.0);
                    double s = Math.sin(2.0 * Math.PI * phase);
                    pcm[i] = clamp(s * env * vol);
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playDoubleTick(double f1, double f2, int msEach, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int per = Math.max(1, (SAMPLE_RATE * msEach) / 1000);
                int gap = (SAMPLE_RATE * 26) / 1000;
                short[] pcm = new short[per * 2 + gap];
                double p1 = 0.0, p2 = 0.0;
                for (int i = 0; i < per; i++) {
                    double t = i / (double) per;
                    p1 += f1 / SAMPLE_RATE;
                    p2 += f2 / SAMPLE_RATE;
                    double e = Math.exp(-t * 5.2) * Math.min(1.0, i / 14.0);
                    pcm[i] = clamp(Math.sin(2.0 * Math.PI * p1) * e * vol);
                    pcm[per + gap + i] = clamp((Math.sin(2.0 * Math.PI * p2) + 0.25 * Math.sin(4.0 * Math.PI * p2)) * e * vol);
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playSoftSweep(double fStart, double fEnd, int ms, float vol, boolean addAirClick) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int n = Math.max(1, (SAMPLE_RATE * ms) / 1000);
                short[] pcm = new short[n];
                double phase = 0.0;
                long seed = 0x5DEECE66DL ^ System.nanoTime();
                double lp = 0.0;
                for (int i = 0; i < n; i++) {
                    double t = i / (double) n;
                    double freq = fStart * Math.pow(fEnd / Math.max(1.0, fStart), t);
                    phase += freq / SAMPLE_RATE;
                    double s = Math.sin(2.0 * Math.PI * phase)
                            + 0.16 * Math.sin(4.0 * Math.PI * phase) * (1.0 - t);
                    if (addAirClick && t < 0.28) {
                        seed = (seed * 1103515245L + 12345L) & 0x7fffffffL;
                        double r = (seed / (double) 0x3fffffffL) - 1.0;
                        lp = lp * 0.72 + r * 0.28;
                        s += lp * (1.0 - t / 0.28) * 0.35;
                    }
                    double env = Math.min(1.0, i / 28.0) * Math.exp(-t * 3.6);
                    pcm[i] = clamp(s * env * vol);
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playSoftThud(double fStart, double fEnd, int ms, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int n = Math.max(1, (SAMPLE_RATE * ms) / 1000);
                short[] pcm = new short[n];
                double phase = 0.0;
                for (int i = 0; i < n; i++) {
                    double t = i / (double) n;
                    double freq = fStart * Math.pow(fEnd / Math.max(1.0, fStart), Math.pow(t, 0.55));
                    phase += freq / SAMPLE_RATE;
                    double body = Math.sin(2.0 * Math.PI * phase)
                            + 0.22 * Math.sin(4.0 * Math.PI * phase) * Math.exp(-t * 7.0);
                    double env = Math.min(1.0, i / 18.0) * Math.exp(-t * 4.0);
                    pcm[i] = clamp(body * env * vol);
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playCrystalScatter(int ms, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int n = Math.max(1, (SAMPLE_RATE * ms) / 1000);
                short[] pcm = new short[n];
                double[] freqs = {2093.0, 2637.0, 3136.0, 1760.0};
                int[] starts = {0, n / 7, (n * 2) / 7, (n * 3) / 7};
                for (int k = 0; k < freqs.length; k++) {
                    double f = freqs[k];
                    int s0 = starts[k];
                    double ph = 0.0;
                    for (int i = s0; i < n; i++) {
                        double t = (i - s0) / (double) Math.max(1, n - s0);
                        ph += f / SAMPLE_RATE;
                        double env = Math.min(1.0, (i - s0) / 16.0) * Math.exp(-t * 5.2);
                        double v = pcm[i] / 32767.0 + Math.sin(2.0 * Math.PI * ph) * env * vol * 0.65;
                        pcm[i] = clamp(v);
                    }
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playGlyphChord(double[] freqs, int ms, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int n = Math.max(1, (SAMPLE_RATE * ms) / 1000);
                short[] pcm = new short[n];
                double[] ph = new double[freqs.length];
                for (int i = 0; i < n; i++) {
                    double t = i / (double) n;
                    double env = Math.min(1.0, i / 36.0) * Math.exp(-t * 3.8);
                    double s = 0.0;
                    for (int k = 0; k < freqs.length; k++) {
                        ph[k] += freqs[k] / SAMPLE_RATE;
                        s += Math.sin(2.0 * Math.PI * ph[k]);
                    }
                    pcm[i] = clamp((s / freqs.length) * env * vol);
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playGlyphChime(int[] freqs, int noteMs, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int per = Math.max(1, (SAMPLE_RATE * noteMs) / 1000);
                int tail = (SAMPLE_RATE * 70) / 1000;
                short[] pcm = new short[per * freqs.length + tail];
                for (int k = 0; k < freqs.length; k++) {
                    double f = freqs[k];
                    int s0 = k * per;
                    int len = Math.min(pcm.length - s0, per + tail);
                    double ph = 0.0;
                    for (int i = 0; i < len; i++) {
                        double t = i / (double) len;
                        ph += f / SAMPLE_RATE;
                        double env = Math.min(1.0, i / 24.0) * Math.exp(-t * 4.4);
                        double s = Math.sin(2.0 * Math.PI * ph) + 0.25 * Math.sin(4.0 * Math.PI * ph) * Math.exp(-t * 6.5);
                        pcm[s0 + i] = clamp(pcm[s0 + i] / 32767.0 + s * env * vol * 0.72);
                    }
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private void playBellChime(double[] freqs, int stepMs, float vol) {
        if (muted) return;
        exec.execute(() -> {
            try {
                int per = Math.max(1, (SAMPLE_RATE * stepMs) / 1000);
                int ring = (SAMPLE_RATE * 260) / 1000;
                short[] pcm = new short[per * freqs.length + ring];
                for (int k = 0; k < freqs.length; k++) {
                    double f = freqs[k];
                    int s0 = k * per;
                    int len = Math.min(pcm.length - s0, per + ring);
                    double ph = 0.0;
                    for (int i = 0; i < len; i++) {
                        double t = i / (double) len;
                        ph += f / SAMPLE_RATE;
                        double env = Math.min(1.0, i / 32.0) * Math.exp(-t * 3.8);
                        double s = Math.sin(2.0 * Math.PI * ph)
                                + 0.30 * Math.sin(4.0 * Math.PI * ph) * Math.exp(-t * 6.5)
                                + 0.10 * Math.sin(6.0 * Math.PI * ph) * Math.exp(-t * 9.0);
                        pcm[s0 + i] = clamp(pcm[s0 + i] / 32767.0 + s * env * vol * 0.65);
                    }
                }
                writeStatic(pcm);
            } catch (Throwable ignored) {}
        });
    }

    private static short clamp(double v) {
        if (v > 0.98) v = 0.98;
        else if (v < -0.98) v = -0.98;
        return (short) (v * 32767.0);
    }

    private void writeStatic(short[] pcm) {
        int bytes = pcm.length * 2;
        AudioTrack at = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build();
        at.write(pcm, 0, pcm.length);
        at.play();
        try {
            Thread.sleep((pcm.length * 1000L) / SAMPLE_RATE + 40L);
        } catch (InterruptedException ignored) {
        } finally {
            try { at.release(); } catch (Throwable ignored) {}
        }
    }
}
