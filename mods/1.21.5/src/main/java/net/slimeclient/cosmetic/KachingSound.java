package net.slimeclient.cosmetic;

import java.util.Random;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;

/**
 * The Slot Machine pet's jackpot on a kill, synthesized once (no sound file – Minecraft would need OGG assets for
 * that): the lever is pulled, the reels rattle and stop one by one, then the jackpot – a bright fanfare, the alarm
 * bell ringing and a shower of coins pouring into the tray. Played through Java's own audio output, scaled to
 * Minecraft's volume, and for other players' pets quieter with distance and panned to where they are. Identical in
 * every mod project.
 */
public final class KachingSound {
    private KachingSound() {}

    private static final int RATE = 44100;
    private static byte[] pcm;

    private static void add(float[] s, int at, float v) {
        if (at >= 0 && at < s.length) s[at] += v;
    }

    /** A short ping: a sine with one inharmonic partial, decaying. */
    private static void ping(float[] s, float time, float f, float gain, float decay) {
        int at = (int) (time * RATE);
        for (int i = 0; i < RATE * Math.min(1.5f, 6 / decay); i++) {
            float t = i / (float) RATE;
            add(s, at + i, (float) (Math.sin(2 * Math.PI * f * t) + 0.45 * Math.sin(2 * Math.PI * f * 2.76 * t)) * gain * (float) Math.exp(-t * decay) * Math.min(1, t * 900));
        }
    }

    /** A mechanical click or thunk: filtered noise plus a low body. */
    private static void clack(float[] s, Random rnd, float time, float body, float gain, float decay) {
        int at = (int) (time * RATE);
        float lp = 0;
        for (int i = 0; i < RATE * 0.06; i++) {
            float t = i / (float) RATE, env = (float) Math.exp(-t * decay);
            lp += (rnd.nextFloat() * 2 - 1 - lp) * 0.35f;
            add(s, at + i, (lp * 0.8f + (float) Math.sin(2 * Math.PI * body * t) * 0.7f) * env * gain);
        }
    }

    private static synchronized byte[] samples() {
        if (pcm != null) return pcm;
        int n = (int) (RATE * 3.4);
        float[] s = new float[n];
        Random rnd = new Random(77);
        // 1. the lever: a ratchet, then the heavy clunk at the bottom
        for (int k = 0; k < 6; k++) clack(s, rnd, 0.02f + k * 0.032f, 900, 0.32f, 160);
        clack(s, rnd, 0.24f, 85, 1.0f, 38);
        // 2. the reels: fast ticks that slow down, over a low whirr
        float t = 0.3f;
        while (t < 1.28f) {
            float k = (t - 0.3f) / 0.98f, rate = 26 - 14 * k;
            ping(s, t, 1750 + rnd.nextFloat() * 120, 0.09f, 60);
            clack(s, rnd, t, 400, 0.12f, 220);
            t += 1 / rate;
        }
        float lp = 0;
        for (int i = (int) (RATE * 0.3); i < RATE * 1.3; i++) {
            float tt = i / (float) RATE, env = Math.min(1, (tt - 0.3f) * 8) * Math.min(1, (1.3f - tt) * 5);
            lp += (rnd.nextFloat() * 2 - 1 - lp) * 0.04f;
            s[i] += lp * env * 0.5f;
        }
        // 3. the three reels stop – thunk-ding, thunk-ding, thunk-DING
        float[] stops = {0.95f, 1.12f, 1.29f};
        for (int r = 0; r < 3; r++) {
            clack(s, rnd, stops[r], 180, 0.75f, 45);
            ping(s, stops[r] + 0.01f, r == 2 ? 1568 : 1319, r == 2 ? 0.32f : 0.22f, 9);
        }
        // 4. JACKPOT: a quick climbing fanfare, then the chord rings like the machine's alarm bell
        float[] notes = {1047, 1319, 1568, 2093, 1568, 2093, 2637, 3136};
        for (int k = 0; k < notes.length; k++) {
            float at = 1.42f + k * 0.072f;
            int a = (int) (at * RATE);
            for (int i = 0; i < RATE * 0.16; i++) {
                float tt = i / (float) RATE, env = (float) Math.exp(-tt * 14) * Math.min(1, tt * 700);
                // a bright, slightly square tone
                double ph = 2 * Math.PI * notes[k] * tt;
                add(s, a + i, (float) (Math.sin(ph) + 0.3 * Math.sin(3 * ph) + 0.15 * Math.sin(5 * ph)) * 0.2f * env);
            }
        }
        float[] chord = {2093, 2637, 3136, 4186};
        int bell = (int) (2.0f * RATE);
        for (int i = bell; i < n; i++) {
            float tt = (i - bell) / (float) RATE;
            float env = Math.min(1, tt * 60) * (float) Math.exp(-tt * 1.4f);
            float ring = 0.55f + 0.45f * (float) Math.sin(2 * Math.PI * 16 * tt); // the hammer rattling on the bell
            float v = 0;
            for (int c = 0; c < chord.length; c++) v += (float) Math.sin(2 * Math.PI * chord[c] * tt + c) * (0.22f - c * 0.04f);
            s[i] += v * env * ring * 0.8f;
        }
        // 5. coins pouring into the tray: dense at first, thinning out
        for (int c = 0; c < 70; c++) {
            float at = 1.45f + (float) Math.pow(rnd.nextFloat(), 1.6) * 1.8f;
            float f = 3000 + rnd.nextFloat() * 4200, g = 0.06f + rnd.nextFloat() * 0.08f;
            int a = (int) (at * RATE);
            for (int i = 0; i < RATE * 0.1; i++) {
                float tt = i / (float) RATE;
                add(s, a + i, (float) (Math.sin(2 * Math.PI * f * tt) + 0.6 * Math.sin(2 * Math.PI * f * 1.53 * tt)) * g * (float) Math.exp(-tt * 42));
            }
        }
        // fade the tail, normalise, then 16-bit little-endian mono
        for (int i = (int) (n - RATE * 0.3); i < n; i++) s[i] *= (n - i) / (RATE * 0.3f);
        float peak = 0;
        for (float v : s) peak = Math.max(peak, Math.abs(v));
        byte[] out = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            int v = Math.round(s[i] / peak * 0.85f * 32767);
            out[i * 2] = (byte) v;
            out[i * 2 + 1] = (byte) (v >> 8);
        }
        return pcm = out;
    }

    /** Plays it once; {@code volume} 0..1 (Minecraft's volume). Never blocks or throws. */
    public static void play(float volume) {
        play(volume, 0);
    }

    /** Plays it once at {@code volume} 0..1, {@code pan} -1 (left) .. 1 (right). Never blocks or throws. */
    public static void play(float volume, float pan) {
        if (volume <= 0.001f) return;
        Thread th = new Thread(() -> {
            try {
                byte[] data = samples();
                Clip clip = AudioSystem.getClip();
                clip.open(new AudioFormat(RATE, 16, 1, true, false), data, 0, data.length);
                if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                    float db = (float) (20 * Math.log10(Math.max(0.0001, volume * 0.8)));
                    gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
                }
                if (pan != 0 && clip.isControlSupported(FloatControl.Type.PAN)) {
                    ((FloatControl) clip.getControl(FloatControl.Type.PAN)).setValue(Math.max(-1, Math.min(1, pan)));
                }
                clip.addLineListener(e -> { if (e.getType() == LineEvent.Type.STOP) clip.close(); });
                clip.start();
            } catch (Throwable ignored) {
                // no audio device – the jackpot is a nicety, never worth an error
            }
        }, "Slime jackpot");
        th.setDaemon(true);
        th.start();
    }

    /** For checking the mix: the sound as a 16-bit mono WAV file. */
    public static void writeWav(java.nio.file.Path file) throws java.io.IOException {
        byte[] data = samples();
        javax.sound.sampled.AudioInputStream in = new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(data),
                new AudioFormat(RATE, 16, 1, true, false), data.length / 2);
        AudioSystem.write(in, javax.sound.sampled.AudioFileFormat.Type.WAVE, file.toFile());
    }
}
