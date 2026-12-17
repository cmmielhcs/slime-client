package net.slimeclient.cosmetic;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import java.util.Random;

/**
 * Capri's sounds: her voice – recorded English lines with a digital edge (assets/slimeclient/capri/voice, made by
 * tools/capri-assets/voice), a synthesized chatter as fallback – and the laser, synthesized:
 * a rising charge whine, the beam's searing buzz and the crackling burst when the victim turns to dust. Played through
 * Java's audio output like KachingSound. Identical in every mod project.
 */
public final class CapriVoice {
    private CapriVoice() {}

    private static final int RATE = 22050;
    private static byte[] laser;

    private static void add(float[] s, int at, float v) {
        if (at >= 0 && at < s.length) s[at] += v;
    }

    private static byte[] pcm(float[] s, float gain) {
        float peak = 0.0001f;
        for (float v : s) peak = Math.max(peak, Math.abs(v));
        float k = gain / peak;
        byte[] b = new byte[s.length * 2];
        for (int i = 0; i < s.length; i++) {
            int v = (int) (Math.max(-1, Math.min(1, s[i] * k)) * 32000);
            b[i * 2] = (byte) v;
            b[i * 2 + 1] = (byte) (v >> 8);
        }
        return b;
    }

    /** The voice for one line: a syllable per letter (0.05 s), pitch and vowel from the letter, crushed to 5 bits. */
    static byte[] voice(String text) {
        int n = (int) (RATE * (0.1 + text.length() * 0.05));
        float[] s = new float[n];
        Random rnd = new Random(text.hashCode());
        float base = 290;
        double ph = 0;
        for (int c = 0; c < text.length(); c++) {
            char ch = Character.toLowerCase(text.charAt(c));
            if (!Character.isLetterOrDigit(ch)) continue;
            boolean vowel = "aeiouy".indexOf(ch) >= 0;
            float f0 = base * (1 + ((ch * 37) % 11) / 22f) * (c == text.length() - 2 ? 0.86f : 1);
            float form = vowel ? 2.1f + (ch % 5) * 0.35f : 3.2f + (ch % 3) * 0.5f;
            int at = (int) (RATE * (0.03 + c * 0.05)), len = (int) (RATE * (vowel ? 0.07 : 0.045));
            for (int i = 0; i < len; i++) {
                float t = i / (float) RATE, env = (float) Math.min(1, i / (RATE * 0.006)) * (float) Math.exp(-t * (vowel ? 18 : 30));
                float f = f0 * (1 + 0.04f * (float) Math.sin(t * 2 * Math.PI * 28));
                ph += 2 * Math.PI * f / RATE;
                float saw = (float) ((ph / Math.PI) % 2 - 1);
                float v = (float) Math.sin(ph) * 0.6f + saw * 0.25f + (float) Math.sin(ph * form) * 0.35f;
                if (!vowel) v += (rnd.nextFloat() * 2 - 1) * 0.25f;
                add(s, at + i, v * env);
            }
            // a stutter now and then: the last syllable again, a bit higher
            if (rnd.nextFloat() < 0.07f) {
                for (int i = 0; i < len / 2; i++) add(s, at + len / 2 + i, s[Math.max(0, at + i)] * 0.6f);
            }
        }
        // bit crush + sample & hold: the digital edge
        float hold = 0;
        for (int i = 0; i < n; i++) {
            if (i % 2 == 0) hold = Math.round(s[i] * 14) / 14f;
            s[i] = hold;
        }
        return pcm(s, 0.7f);
    }

    /** Lock-on (0–0.6 s, with lightning cracks), the beam from the sky (0.6–2.35 s, crackling) and the burst at 2.3 s. */
    static synchronized byte[] laser() {
        if (laser != null) return laser;
        int n = (int) (RATE * 3.4);
        float[] s = new float[n];
        Random rnd = new Random(7);
        double a = 0, b = 0, c = 0;
        float lp = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) RATE;
            float v = 0;
            if (t < 0.62f) {
                // the lock-on: a whine climbing fast, a target beep
                float k = t / 0.6f, f = 300 + 2400 * k * k;
                a += 2 * Math.PI * f / RATE;
                v += (float) Math.sin(a) * 0.3f * k;
                if (((int) (t * 12)) % 2 == 0) v += (float) Math.sin(2 * Math.PI * 1760 * t) * 0.12f;
            }
            for (int bo = 0; bo < 4; bo++) {
                // a crack of lightning at each bolt
                float k = t - (0.04f + bo * 0.15f);
                if (k >= 0 && k < 0.25f) v += (rnd.nextFloat() * 2 - 1) * (float) Math.exp(-k * 22) * (bo == 3 ? 0.9f : 0.5f);
            }
            if (t >= 0.6f && t < 2.4f) {
                // the beam: two detuned saws through a wobble, a hiss and electric crackle
                float k = (t - 0.6f), env = Math.min(1, k * 30) * (t > 2.25f ? (2.4f - t) / 0.15f : 1);
                float f = 95 + 18 * (float) Math.sin(k * 2 * Math.PI * 7);
                b += 2 * Math.PI * f / RATE;
                c += 2 * Math.PI * f * 1.507 / RATE;
                float saw = (float) ((b / Math.PI) % 2 - 1) + (float) ((c / Math.PI) % 2 - 1) * 0.6f;
                lp += (rnd.nextFloat() * 2 - 1 - lp) * 0.5f;
                float crackle = rnd.nextFloat() < 0.006f ? (rnd.nextFloat() * 2 - 1) * 0.9f : 0;
                v += (saw * 0.42f + lp * 0.35f + (float) Math.sin(b * 8) * 0.2f + crackle) * env;
            }
            if (t >= 2.3f) {
                // the burst: a thump and a long crackle of embers
                float k = t - 2.3f;
                v += (float) Math.sin(2 * Math.PI * (70 - 30 * k) * k) * (float) Math.exp(-k * 9) * 0.9f;
                float crackle = rnd.nextFloat() < 0.02f * (float) Math.exp(-k * 1.6) ? (rnd.nextFloat() * 2 - 1) * 1.2f : 0;
                v += (rnd.nextFloat() * 2 - 1) * (float) Math.exp(-k * 5) * 0.5f + crackle;
            }
            s[i] = v;
        }
        laser = pcm(s, 0.8f);
        return laser;
    }

    /** Her spoken lines (English, from tools/capri-assets/voice), by key: k0.. kill lines, i0.. idle lines. */
    private static final java.util.Map<String, byte[]> LINES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The recorded line for {@code key} as raw 16-bit PCM, or null when it is missing. */
    static byte[] line(String key) {
        if (key == null) return null;
        byte[] d = LINES.get(key);
        if (d != null) return d.length == 0 ? null : d;
        try (java.io.InputStream raw = CapriVoice.class.getResourceAsStream("/assets/slimeclient/capri/voice/" + key + ".wav")) {
            if (raw == null) {
                LINES.put(key, new byte[0]);
                return null;
            }
            try (javax.sound.sampled.AudioInputStream in = AudioSystem.getAudioInputStream(new java.io.BufferedInputStream(raw))) {
                d = in.readAllBytes();
            }
        } catch (Throwable e) {
            d = new byte[0];
        }
        LINES.put(key, d);
        return d.length == 0 ? null : d;
    }

    /** How long the line takes to say, in seconds (for typing it out in the bubble). */
    public static float seconds(String key, String text) {
        byte[] d = line(key);
        if (d != null) return d.length / 2f / RATE;
        return text == null ? 1 : 0.1f + text.length() * 0.05f;
    }

    /** Says a line: her recorded English voice for {@code key}, the synthesized chatter if it is missing. */
    public static void say(String key, String text, float volume) {
        if (volume <= 0.001f || text == null) return;
        play(() -> {
            byte[] d = line(key);
            return d != null ? d : voice(text);
        }, volume * 0.9f, "Capri voice");
    }

    private static final java.util.Map<Integer, byte[]> EFFECTS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The sound of a rare effect (CapriPet.FX_…), starting with her line: 1 orbit (whooshes passing by), 2 giant (a deep
     * riser into a boom), 3 storm (crackle, then thunder), 4 clones (a glitchy shimmering chord), 5 scan (sweeping
     * beeps), 6 sky loop (a whoosh climbing away and diving back).
     */
    static byte[] effect(int kind) {
        return EFFECTS.computeIfAbsent(kind, k -> {
            float len = new float[]{0, 4.4f, 5.2f, 4.2f, 5.0f, 4.2f, 5.8f}[Math.max(0, Math.min(6, k))];
            int n = (int) (RATE * len);
            float[] s = new float[n];
            Random rnd = new Random(31L * k);
            double a = 0, b = 0;
            float lp = 0, lp2 = 0;
            for (int i = 0; i < n; i++) {
                float t = i / (float) RATE, ft = t - 0.7f, v = 0;
                float noise = rnd.nextFloat() * 2 - 1;
                switch (k) {
                    case 1 -> {
                        // a whoosh every lap: filtered noise swelling and the pitch of a buzz sliding past
                        if (ft > 0 && ft < 3.6f) {
                            float lap = (float) ((ft * 6.2 / (2 * Math.PI)) % 1.0), sw = (float) Math.pow(Math.sin(Math.PI * lap), 4);
                            lp += (noise - lp) * (0.05f + 0.3f * sw);
                            a += 2 * Math.PI * (180 + 240 * sw) / RATE;
                            v = lp * sw * 0.9f + (float) Math.sin(a) * 0.15f * sw;
                        }
                    }
                    case 2 -> {
                        // the riser, then the boom as she reaches full size
                        if (ft > 0 && ft < 1.1f) {
                            float q = ft / 1.1f;
                            a += 2 * Math.PI * (40 + 160 * q * q) / RATE;
                            lp += (noise - lp) * 0.1f * q;
                            v = (float) Math.sin(a) * 0.5f * q + lp * 0.4f * q;
                        }
                        float bt = ft - 1.1f;
                        if (bt > 0) {
                            v += (float) Math.sin(2 * Math.PI * (55 - 20 * bt) * bt) * (float) Math.exp(-bt * 1.6) * 1.0f;
                            lp2 += (noise - lp2) * 0.04f;
                            v += lp2 * (float) Math.exp(-bt * 1.2) * 0.8f;
                        }
                    }
                    case 3 -> {
                        // electric crackle building up, then the thunder rolling off
                        if (ft > 0 && ft < 0.9f && rnd.nextFloat() < 0.01f + ft * 0.04f) v += noise * 0.8f;
                        float bt = ft - 0.9f;
                        if (bt > 0) {
                            v += noise * (float) Math.exp(-bt * 30) * 1.2f;
                            lp += (noise - lp) * 0.03f;
                            lp2 += (lp - lp2) * 0.2f;
                            v += lp2 * (float) Math.exp(-bt * 0.9) * (1 + 0.5f * (float) Math.sin(bt * 9)) * 2.4f;
                        }
                    }
                    case 4 -> {
                        // a minor chord of detuned voices, chopped like a glitch
                        if (ft > 0 && ft < 4.2f) {
                            float env = Math.min(1, ft * 3) * Math.min(1, (4.2f - ft) * 2);
                            float chop = ((int) (ft * 16)) % 5 == 0 ? 0.2f : 1;
                            for (float f : new float[]{220, 261.6f, 329.6f, 440}) v += (float) Math.sin(2 * Math.PI * f * t * (1 + 0.004f * (float) Math.sin(t * 5 + f))) * 0.18f;
                            v *= env * chop;
                        }
                    }
                    case 5 -> {
                        // the scanner: a tone sweeping up and down with the ring, ticking
                        if (ft > 0 && ft < 3.4f) {
                            float f = 500 + 900 * (float) (1 - Math.cos(ft * 2.2)) / 2;
                            a += 2 * Math.PI * f / RATE;
                            float tick = ((int) (ft * 20)) % 2 == 0 ? 1 : 0.5f;
                            v = (float) Math.sin(a) * 0.35f * tick * Math.min(1, ft * 4) * Math.min(1, (3.4f - ft) * 4);
                        }
                    }
                    case 6 -> {
                        // up and away, then back down
                        if (ft > 0 && ft < 5) {
                            float q = ft / 5, h = (float) Math.sin(Math.PI * q);
                            lp += (noise - lp) * (0.04f + 0.25f * h);
                            a += 2 * Math.PI * (200 + 700 * h) / RATE;
                            float near = 1 - h * 0.7f;
                            v = (lp * 0.8f + (float) Math.sin(a) * 0.12f) * near;
                        }
                    }
                    default -> {
                    }
                }
                s[i] = v;
            }
            return pcm(s, 0.75f);
        });
    }

    public static void effect(int kind, float volume) {
        if (volume <= 0.001f || kind <= 0) return;
        play(() -> effect(kind), volume * 0.85f, "Capri effect");
    }

    public static void laser(float volume) {
        if (volume <= 0.001f) return;
        play(CapriVoice::laser, volume, "Capri laser");
    }

    private static void play(java.util.function.Supplier<byte[]> data, float volume, String name) {
        Thread th = new Thread(() -> {
            try {
                byte[] d = data.get();
                Clip clip = AudioSystem.getClip();
                clip.open(new AudioFormat(RATE, 16, 1, true, false), d, 0, d.length);
                if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                    float db = (float) (20 * Math.log10(Math.max(0.0001, volume * 0.8)));
                    gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
                }
                clip.addLineListener(e -> { if (e.getType() == LineEvent.Type.STOP) clip.close(); });
                clip.start();
            } catch (Throwable ignored) {
                // no audio device: she just doesn't make a sound
            }
        }, name);
        th.setDaemon(true);
        th.start();
    }

    /** For checking the mix: a sound as a 16-bit mono WAV file. */
    public static void writeWav(byte[] data, java.nio.file.Path file) throws java.io.IOException {
        javax.sound.sampled.AudioInputStream in = new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(data),
                new AudioFormat(RATE, 16, 1, true, false), data.length / 2);
        AudioSystem.write(in, javax.sound.sampled.AudioFileFormat.Type.WAVE, file.toFile());
    }
}
