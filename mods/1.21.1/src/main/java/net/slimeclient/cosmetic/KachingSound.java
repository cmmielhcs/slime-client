package net.slimeclient.cosmetic;

import java.util.Random;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;

/**
 * The Slot Machine pet's "ka-ching" on a kill, synthesized once (no sound file – Minecraft would need OGG
 * assets for that): the cash drawer's mechanical clack, a bright bell chord and coins jingling, with a short
 * shimmer tail. Played through Java's own audio output, scaled to Minecraft's master volume. Identical in
 * every mod project.
 */
public final class KachingSound {
    private KachingSound() {}

    private static final int RATE = 44100;
    private static byte[] pcm;

    private static synchronized byte[] samples() {
        if (pcm != null) return pcm;
        int n = (int) (RATE * 1.1);
        float[] s = new float[n];
        Random rnd = new Random(7);
        // "ka": a short, dull clack of the drawer (filtered noise + a low thump)
        float lp = 0;
        for (int i = 0; i < RATE * 0.05; i++) {
            float t = i / (float) RATE, env = (float) Math.exp(-t * 90);
            lp += (rnd.nextFloat() * 2 - 1 - lp) * 0.25f;
            s[i] += lp * env * 0.9f + (float) Math.sin(2 * Math.PI * 140 * t) * env * 0.6f;
        }
        // "ching": a bell chord – inharmonic partials ringing out
        int start = (int) (RATE * 0.07);
        float[][] partials = {{2093, 0.5f, 3.2f}, {2637, 0.36f, 3.8f}, {3136, 0.3f, 4.2f}, {4186, 0.2f, 5.5f}, {5274, 0.12f, 7}, {6645, 0.07f, 9}};
        for (int i = start; i < n; i++) {
            float t = (i - start) / (float) RATE;
            float v = 0;
            for (float[] p : partials) v += (float) Math.sin(2 * Math.PI * p[0] * t) * p[1] * (float) Math.exp(-t * p[2]);
            s[i] += v * Math.min(1, t * 400);
        }
        // coins jingling in the tray
        for (int c = 0; c < 9; c++) {
            int at = (int) (RATE * (0.1 + rnd.nextFloat() * 0.45));
            float f = 3200 + rnd.nextFloat() * 3800, g = 0.12f + rnd.nextFloat() * 0.1f;
            for (int i = at; i < Math.min(n, at + RATE * 0.12); i++) {
                float t = (i - at) / (float) RATE;
                s[i] += (float) (Math.sin(2 * Math.PI * f * t) + 0.5 * Math.sin(2 * Math.PI * f * 1.48 * t)) * g * (float) Math.exp(-t * 38);
            }
        }
        // normalise, then 16-bit little-endian mono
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

    /** Plays it once; {@code volume} 0..1 (Minecraft's master volume). Never blocks or throws. */
    public static void play(float volume) {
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
                clip.addLineListener(e -> { if (e.getType() == LineEvent.Type.STOP) clip.close(); });
                clip.start();
            } catch (Throwable ignored) {
                // no audio device – the ka-ching is a nicety, never worth an error
            }
        }, "Slime ka-ching");
        th.setDaemon(true);
        th.start();
    }
}
