package net.slimeclient.games;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;

import java.nio.ShortBuffer;
import java.util.EnumMap;
import java.util.Map;

/**
 * The minigames' sound effects, synthesised like the menu sounds (sine, square, noise and pitch glides) and played
 * straight through the game's OpenAL context. Every sound can be played at another pitch, so a combo climbs the scale.
 */
public final class GameSound {
    private GameSound() {}

    public enum S {
        MOVE, ROTATE, SOFT, DROP, CLEAR, CLEAR_BIG, LEVEL, OVER, WIN, LOSE, DRAW, FLAP, POINT, PADDLE, WALL, GOAL, EAT, TURN,
        PLACE, PLACE2, CAPTURE, CHECK, SPLASH, HIT, SUNK, REVEAL, FLAG, BOOM, PERFECT, CUT, INVITE, SELECT, TICK, START, HOLD, COIN
    }

    private static final int RATE = 44100, SOURCES = 10;
    private static final Map<S, Integer> BUFFERS = new EnumMap<>(S.class);
    private static final int[] SOURCE = new int[SOURCES];
    private static long context;
    private static int next;
    private static boolean broken;

    private interface Wave {
        double at(double t);
    }

    private record Sound(double seconds, double gain, Wave wave) {}

    // ------------------------------------------------------------------ building blocks
    private static double sine(double t, double hz) {
        return Math.sin(2 * Math.PI * hz * t);
    }

    /** A soft square: a few odd harmonics, so it is bright without buzzing. */
    private static double square(double t, double hz) {
        double p = 2 * Math.PI * hz * t;
        return Math.sin(p) + Math.sin(3 * p) / 3 + Math.sin(5 * p) / 5 + Math.sin(7 * p) / 7;
    }

    private static double tri(double t, double hz) {
        double x = (t * hz) % 1;
        return 4 * Math.abs(x - 0.5) - 1;
    }

    private static double env(double t, double attack, double decay) {
        return (t < attack ? t / attack : 1) * Math.exp(-Math.max(0, t - attack) * decay);
    }

    private static double glide(double t, double from, double to, double len) {
        double k = Math.min(t, len) / len;
        return Math.sin(2 * Math.PI * (from * t + (to - from) * len * k * k / 2));
    }

    private static double noise(double t) {
        long n = (long) (t * RATE) * 2862933555777941757L + 3037000493L;
        return (n >>> 33 & 0xFFFF) / 32768.0 - 1;
    }

    /** Noise smoothed over {@code k} samples: lower k = brighter. */
    private static double dark(double t, int k) {
        long i = (long) (t * RATE);
        double s = 0;
        for (int j = 0; j < k; j++) {
            long n = (i - j) * 2862933555777941757L + 3037000493L;
            s += (n >>> 33 & 0xFFFF) / 32768.0 - 1;
        }
        return s / Math.sqrt(k);
    }

    private static double note(double t, double start, double hz, double decay) {
        if (t < start) return 0;
        double u = t - start;
        return (sine(u, hz) + 0.3 * sine(u, hz * 2) + 0.12 * sine(u, hz * 3)) * env(u, 0.004, decay);
    }

    private static double bell(double t, double start, double hz, double decay) {
        if (t < start) return 0;
        double u = t - start;
        return (sine(u, hz) + 0.5 * sine(u, hz * 2.76) * Math.exp(-u * 8) + 0.25 * sine(u, hz * 5.4) * Math.exp(-u * 14)) * env(u, 0.002, decay);
    }

    private static double sq(double t, double start, double hz, double decay) {
        return t < start ? 0 : square(t - start, hz) * env(t - start, 0.003, decay) * 0.6;
    }

    private static final double C5 = 523.25, D5 = 587.33, E5 = 659.25, F5 = 698.46, G5 = 783.99, A5 = 880, B5 = 987.77, C6 = 1046.5, E6 = 1318.5, G6 = 1568;

    private static Sound sound(S s) {
        return switch (s) {
            case MOVE -> new Sound(0.04, 0.22, t -> sq(t, 0, 440, 90));
            case ROTATE -> new Sound(0.07, 0.25, t -> glide(t, 520, 880, 0.05) * env(t, 0.002, 50));
            case SOFT -> new Sound(0.03, 0.12, t -> sine(t, 300) * env(t, 0.002, 120));
            case DROP -> new Sound(0.16, 0.55, t -> glide(t, 220, 70, 0.1) * env(t, 0.002, 26) + dark(t, 6) * env(t, 0.001, 70) * 0.5);
            case CLEAR -> new Sound(0.42, 0.5, t -> note(t, 0, C5, 12) + note(t, 0.06, E5, 12) + note(t, 0.12, G5, 11) + note(t, 0.18, C6, 9));
            case CLEAR_BIG -> new Sound(0.9, 0.55, t -> note(t, 0, C5, 8) + note(t, 0.07, E5, 8) + note(t, 0.14, G5, 8) + note(t, 0.21, C6, 7)
                    + bell(t, 0.28, E6, 5) + bell(t, 0.36, G6, 5) + dark(t, 2) * 0.08 * Math.exp(-t * 4));
            case LEVEL -> new Sound(0.6, 0.45, t -> sq(t, 0, C5, 10) + sq(t, 0.1, E5, 10) + sq(t, 0.2, G5, 10) + sq(t, 0.3, C6, 6));
            case OVER -> new Sound(1.1, 0.5, t -> sq(t, 0, G5 / 2, 5) + sq(t, 0.22, E5 / 2, 5) + sq(t, 0.44, C5 / 2, 5) + sq(t, 0.66, 196, 3));
            case WIN -> new Sound(1.2, 0.5, t -> note(t, 0, C5, 6) + note(t, 0.12, E5, 6) + note(t, 0.24, G5, 6) + note(t, 0.42, C6, 3)
                    + 0.6 * note(t, 0.42, E5 * 2, 3) + bell(t, 0.6, G6, 4) * 0.5);
            case LOSE -> new Sound(1.0, 0.45, t -> note(t, 0, E5, 6) + note(t, 0.2, D5 * 0.943, 6) + note(t, 0.4, C5 * 0.943, 5) + note(t, 0.6, 415.3 * 0.943, 3));
            case DRAW -> new Sound(0.6, 0.4, t -> note(t, 0, G5, 9) + note(t, 0.18, G5, 6));
            case FLAP -> new Sound(0.12, 0.35, t -> glide(t, 320, 760, 0.08) * env(t, 0.003, 30) * 0.7 + dark(t, 10) * env(t, 0.005, 40) * 0.5);
            case POINT -> new Sound(0.25, 0.4, t -> bell(t, 0, B5, 14) + bell(t, 0.07, E6, 10));
            case COIN -> new Sound(0.3, 0.42, t -> sq(t, 0, B5, 30) * 0.7 + sq(t, 0.06, E6, 9) * 0.7);
            case PADDLE -> new Sound(0.08, 0.4, t -> sq(t, 0, 480, 45));
            case WALL -> new Sound(0.07, 0.3, t -> sq(t, 0, 240, 55));
            case GOAL -> new Sound(0.5, 0.45, t -> glide(t, 900, 200, 0.4) * env(t, 0.002, 6) * 0.7 + dark(t, 4) * Math.exp(-t * 12) * 0.25);
            case EAT -> new Sound(0.12, 0.42, t -> glide(t, 300, 900, 0.07) * env(t, 0.002, 28));
            case TURN -> new Sound(0.03, 0.14, t -> sine(t, 660) * env(t, 0.002, 140));
            case PLACE -> new Sound(0.16, 0.45, t -> (sine(t, 180) * 0.8 + sine(t, 360) * 0.3) * env(t, 0.001, 30) + dark(t, 3) * Math.exp(-t * 120) * 0.6);
            case PLACE2 -> new Sound(0.16, 0.45, t -> (sine(t, 240) * 0.8 + sine(t, 480) * 0.3) * env(t, 0.001, 30) + dark(t, 3) * Math.exp(-t * 120) * 0.6);
            case CAPTURE -> new Sound(0.22, 0.55, t -> (sine(t, 150) + sine(t, 310) * 0.4) * env(t, 0.001, 22) + dark(t, 2) * Math.exp(-t * 60) * 0.7);
            case CHECK -> new Sound(0.35, 0.45, t -> sq(t, 0, A5, 14) + sq(t, 0.12, A5, 10));
            case SPLASH -> new Sound(0.45, 0.4, t -> dark(t, 14) * env(t, 0.02, 7) + glide(t, 600, 240, 0.25) * env(t, 0.005, 14) * 0.25);
            case HIT -> new Sound(0.6, 0.6, t -> dark(t, 5) * env(t, 0.002, 7) + glide(t, 160, 40, 0.4) * env(t, 0.002, 6) * 0.9);
            case SUNK -> new Sound(1.2, 0.65, t -> dark(t, 8) * env(t, 0.003, 3.5) + glide(t, 120, 30, 0.9) * env(t, 0.002, 3) + bell(t, 0.25, 220, 4) * 0.25);
            case REVEAL -> new Sound(0.03, 0.15, t -> sine(t, 1400) * env(t, 0.001, 160));
            case FLAG -> new Sound(0.12, 0.35, t -> glide(t, 700, 1200, 0.05) * env(t, 0.002, 30));
            case BOOM -> new Sound(1.3, 0.7, t -> dark(t, 6) * env(t, 0.002, 3.2) + glide(t, 110, 28, 1) * env(t, 0.002, 2.5));
            case PERFECT -> new Sound(0.5, 0.45, t -> bell(t, 0, C6, 7) + 0.6 * bell(t, 0.05, G6, 7));
            case CUT -> new Sound(0.14, 0.4, t -> (tri(t, 300) * 0.5 + dark(t, 2) * 0.5) * env(t, 0.001, 30));
            case INVITE -> new Sound(0.7, 0.45, t -> bell(t, 0, E5, 5) + bell(t, 0.14, A5, 5) + bell(t, 0.28, C6 * 1.122, 4));
            case SELECT -> new Sound(0.1, 0.3, t -> note(t, 0, G5, 30) + note(t, 0.04, C6, 26));
            case TICK -> new Sound(0.05, 0.25, t -> sq(t, 0, 880, 70));
            case START -> new Sound(0.45, 0.4, t -> sq(t, 0, C5, 12) + sq(t, 0.08, G5, 12) + sq(t, 0.16, C6, 8));
            case HOLD -> new Sound(0.1, 0.3, t -> glide(t, 700, 400, 0.08) * env(t, 0.002, 30));
        };
    }

    private static int buffer(S s) {
        return BUFFERS.computeIfAbsent(s, key -> {
            // 2.28: a recorded sound when the launcher put one there, the synthesised one otherwise
            net.slimeclient.util.SoundBank.Pcm rec = net.slimeclient.util.SoundBank.load("game_" + key.name().toLowerCase(java.util.Locale.ROOT));
            if (rec != null) {
                int id = AL10.alGenBuffers();
                AL10.alBufferData(id, AL10.AL_FORMAT_MONO16, rec.data(), rec.rate());
                return id;
            }
            Sound snd = sound(key);
            int n = (int) (snd.seconds * RATE);
            double[] raw = new double[n];
            double peak = 1e-6;
            for (int i = 0; i < n; i++) {
                double t = i / (double) RATE;
                double edge = Math.min(1, Math.min(t / 0.0015, (snd.seconds - t) / 0.01));
                raw[i] = snd.wave.at(t) * edge;
                peak = Math.max(peak, Math.abs(raw[i]));
            }
            ShortBuffer pcm = BufferUtils.createShortBuffer(n);
            for (double v : raw) pcm.put((short) (v / peak * snd.gain * 30000));
            pcm.flip();
            int id = AL10.alGenBuffers();
            AL10.alBufferData(id, AL10.AL_FORMAT_MONO16, pcm, RATE);
            return id;
        });
    }

    private static boolean ready() {
        long now = ALC10.alcGetCurrentContext();
        if (now == 0) return false;
        if (now == context) return true;
        context = now;
        BUFFERS.clear();
        for (int i = 0; i < SOURCES; i++) {
            SOURCE[i] = AL10.alGenSources();
            AL10.alSourcei(SOURCE[i], AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSourcef(SOURCE[i], AL10.AL_ROLLOFF_FACTOR, 0);
            AL10.alSource3f(SOURCE[i], AL10.AL_POSITION, 0, 0, 0);
        }
        return true;
    }

    public static void play(S s) {
        play(s, 1f, 1f);
    }

    public static void play(S s, float pitch) {
        play(s, pitch, 1f);
    }

    public static void play(S s, float pitch, float gain) {
        float vol = ModuleManager.MINIGAMES == null ? 1f : ModuleManager.MINIGAMES.volume.f() / 100f;
        if (vol > 0) playAlways(s, pitch, gain * vol);
    }

    /** Ignores the Minigames volume (the chat's highlight ping uses these sounds too). */
    public static void playAlways(S s, float pitch, float vol) {
        if (broken) return;
        try {
            if (!ready()) return;
            int source = SOURCE[next = (next + 1) % SOURCES];
            float master = Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
            AL10.alSourceStop(source);
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer(s));
            AL10.alSourcef(source, AL10.AL_GAIN, vol * master);
            AL10.alSourcef(source, AL10.AL_PITCH, Math.max(0.25f, Math.min(4f, pitch)));
            AL10.alSourcePlay(source);
        } catch (Throwable e) {
            broken = true;
            SlimeClient.LOG.warn("Minigame sounds are off: {}", e.toString());
        }
    }
}
