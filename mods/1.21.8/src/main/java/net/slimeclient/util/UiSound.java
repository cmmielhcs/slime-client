package net.slimeclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.VisualModules;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;

import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * The soft little sounds of the menus. Vanilla's sound effects are all made for the game, so these are synthesised
 * here, a few milliseconds of sine and noise each, and played straight through the game's OpenAL context.
 */
public final class UiSound {
    private UiSound() {}

    public enum Kind { HOVER, CLICK, ON, OFF, SLIDE, BACK }

    private static final int RATE = 44100, SOURCES = 6;
    private static final Map<String, Integer> BUFFERS = new HashMap<>();
    private static final int[] SOURCE = new int[SOURCES];
    private static long context, lastHover;
    private static int nextSource;
    private static boolean broken;
    /** Goes up with every sound, so a click can tell that its action already made one. */
    public static int played;

    private interface Wave {
        double at(double t);
    }

    private static double tone(double t, double hz, double decay) {
        return Math.sin(2 * Math.PI * hz * t) * Math.exp(-t * decay);
    }

    /** A sine sliding from one pitch to another over {@code len} seconds. */
    private static double glide(double t, double from, double to, double len, double decay) {
        double k = Math.min(t, len) / len;
        double phase = 2 * Math.PI * (from * t + (to - from) * len * k * k / 2);
        return Math.sin(phase) * Math.exp(-t * decay);
    }

    private static double noise(double t, double decay) {
        long n = (long) (t * RATE) * 2862933555777941757L + 3037000493L;
        return ((n >>> 33 & 0xFFFF) / 32768.0 - 1) * Math.exp(-t * decay);
    }

    private static double note(double t, double start, double hz, double decay) {
        return t < start ? 0 : tone(t - start, hz, decay) + 0.25 * tone(t - start, hz * 2, decay * 1.8);
    }

    private record Sound(double seconds, double gain, Wave wave) {}

    private static Sound sound(String style, Kind k) {
        return switch (style) {
            case "Glass" -> switch (k) {
                case HOVER -> new Sound(0.05, 0.16, t -> tone(t, 3400, 110) + 0.4 * tone(t, 5300, 170));
                case CLICK -> new Sound(0.12, 0.34, t -> tone(t, 2300, 48) + 0.5 * tone(t, 3650, 66) + 0.22 * tone(t, 6100, 100));
                case ON -> new Sound(0.3, 0.42, t -> note(t, 0, 1760, 22) + 0.9 * note(t, 0.06, 2637, 18));
                case OFF -> new Sound(0.3, 0.36, t -> note(t, 0, 2637, 24) + 0.9 * note(t, 0.06, 1760, 20));
                case SLIDE -> new Sound(0.03, 0.12, t -> tone(t, 4200, 220));
                case BACK -> new Sound(0.16, 0.3, t -> tone(t, 1760, 36) + 0.4 * tone(t, 2790, 52));
            };
            case "Bubble" -> switch (k) {
                case HOVER -> new Sound(0.05, 0.2, t -> glide(t, 620, 980, 0.03, 90));
                case CLICK -> new Sound(0.09, 0.42, t -> glide(t, 320, 880, 0.05, 46));
                case ON -> new Sound(0.2, 0.46, t -> glide(t, 380, 1180, 0.09, 26));
                case OFF -> new Sound(0.2, 0.42, t -> glide(t, 1020, 340, 0.09, 26));
                case SLIDE -> new Sound(0.03, 0.14, t -> glide(t, 900, 1300, 0.02, 180));
                case BACK -> new Sound(0.12, 0.34, t -> glide(t, 760, 300, 0.07, 40));
            };
            case "Minimal" -> switch (k) {
                case HOVER -> new Sound(0.012, 0.08, t -> noise(t, 520));
                case CLICK -> new Sound(0.03, 0.26, t -> noise(t, 240) * 0.7 + tone(t, 1500, 200) * 0.4);
                case ON -> new Sound(0.05, 0.3, t -> tone(t, 1900, 130) + noise(t, 400) * 0.3);
                case OFF -> new Sound(0.05, 0.28, t -> tone(t, 1250, 130) + noise(t, 400) * 0.3);
                case SLIDE -> new Sound(0.01, 0.08, t -> noise(t, 700));
                case BACK -> new Sound(0.04, 0.22, t -> tone(t, 900, 140));
            };
            default -> switch (k) {
                case HOVER -> new Sound(0.03, 0.15, t -> tone(t, 1850, 170));
                case CLICK -> new Sound(0.07, 0.4, t -> tone(t, 980, 80) + 0.45 * tone(t, 1960, 130) + noise(t, 600) * 0.12);
                case ON -> new Sound(0.2, 0.42, t -> note(t, 0, 784, 32) + note(t, 0.055, 1175, 26));
                case OFF -> new Sound(0.2, 0.38, t -> note(t, 0, 1175, 34) + note(t, 0.055, 784, 28));
                case SLIDE -> new Sound(0.02, 0.1, t -> tone(t, 2400, 260));
                case BACK -> new Sound(0.1, 0.32, t -> glide(t, 1100, 720, 0.07, 44));
            };
        };
    }

    private static int buffer(String style, Kind k) {
        return BUFFERS.computeIfAbsent(style + k, key -> {
            Sound s = sound(style, k);
            int n = (int) (s.seconds * RATE);
            double[] raw = new double[n];
            double peak = 1e-6;
            for (int i = 0; i < n; i++) {
                double t = i / (double) RATE;
                // a short fade at both ends: without it each sound would start and stop with a click of its own
                double edge = Math.min(1, Math.min(t / 0.0012, (s.seconds - t) / 0.004));
                raw[i] = s.wave.at(t) * edge;
                peak = Math.max(peak, Math.abs(raw[i]));
            }
            ShortBuffer pcm = BufferUtils.createShortBuffer(n);
            for (double v : raw) pcm.put((short) (v / peak * s.gain * 32000));
            pcm.flip();
            int id = AL10.alGenBuffers();
            AL10.alBufferData(id, AL10.AL_FORMAT_MONO16, pcm, RATE);
            return id;
        });
    }

    /** The sound engine was restarted (a new output device…): what we made went with its context. */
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

    public static void play(Kind kind) {
        played++;
        VisualModules.Theme t = ModuleManager.THEME;
        if (broken || t == null || !t.isEnabled() || !t.uiSounds.on()) return;
        try {
            if (!ready()) return;
            int source = SOURCE[nextSource = (nextSource + 1) % SOURCES];
            float master = Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
            AL10.alSourceStop(source);
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer(t.uiStyle.get(), kind));
            AL10.alSourcef(source, AL10.AL_GAIN, t.uiVolume.f() * master);
            AL10.alSourcePlay(source);
        } catch (Throwable e) {
            broken = true;
            SlimeClient.LOG.warn("Menu sounds are off: {}", e.toString());
        }
    }

    /** The pointer moved onto something new. Quick sweeps over a list stay calm. */
    public static void hover() {
        VisualModules.Theme t = ModuleManager.THEME;
        if (t == null || !t.hoverSounds.on()) return;
        long now = System.currentTimeMillis();
        if (now - lastHover < 60) return;
        lastHover = now;
        int before = played;
        play(Kind.HOVER);
        played = before;
    }
}
