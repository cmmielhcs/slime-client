package net.slimeclient.emote;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.EmoteModule;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;

import java.nio.ShortBuffer;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Music and sounds of the emotes. All of it is written here, note by note, and synthesised when first needed, so no
 * audio files ship with the client. Loops are mixed around their end, so they run on without a seam. Other players'
 * emotes are heard from where they stand.
 */
public final class EmoteSound {
    private EmoteSound() {}

    public enum Track { HERO, FUNK, CHIP, DISCO, BOOMBAP, ROCK, PAD, CHILL }
    public enum Sfx { THWIP, ZIP, POP, WHOOSH, RISE, GUNSHOT, MUSKET, SPARKLER, FUSE, LAUNCH, FIREWORK, FIREWORK_SMALL, PARTY_HORN, CLINK, GULP, OOMPAH, THUD }

    private static final int RATE = 44100;
    private static final float FADE = 0.3f;

    private interface Wave {
        double at(double t);
    }

    // ------------------------------------------------------------------ the instruments
    private static double noise(long i) {
        long n = (i * 2862933555777941757L + 3037000493L) * 6364136223846793005L + 1442695040888963407L;
        return ((n >>> 33 & 0xFFFF) / 32768.0) - 1;
    }

    private static double white(double t) {
        return noise((long) (t * RATE));
    }

    private static double hz(int midi) {
        return 440 * Math.pow(2, (midi - 69) / 12.0);
    }

    private static double sine(double t, double f) {
        return Math.sin(2 * Math.PI * f * t);
    }

    /** {@code harmonics} partials falling off as 1/n: all of them make a saw, every odd one a square. */
    private static double rich(double t, double f, int harmonics, int stride) {
        double v = 0;
        for (int k = 1; k <= harmonics; k += stride) v += sine(t, f * k) / k;
        return v;
    }

    private static double env(double t, double len, double attack, double release) {
        return Math.min(1, t / attack) * Math.max(0, Math.min(1, (len - t) / release));
    }

    private static double kickWave(double t) {
        return Math.sin(2 * Math.PI * (46 * t + 120 * (1 - Math.exp(-t * 30)) / 30)) * Math.exp(-t * 9);
    }

    private static double snareWave(double t) {
        return white(t) * Math.exp(-t * 21) * 0.75 + sine(t, 196) * Math.exp(-t * 30) * 0.5;
    }

    private static double clapWave(double t) {
        double hit = 0;
        for (double at : new double[]{0, 0.012, 0.024}) if (t >= at) hit += Math.exp(-(t - at) * (at == 0.024 ? 24 : 180));
        return white(t) * hit * 0.6;
    }

    private static double hatWave(double t, double decay) {
        return (white(t) - white(t - 1.0 / RATE)) * 0.5 * Math.exp(-t * decay);
    }

    /** A sequencer: one bar is 16 steps, and what rings past the end comes back in at the start. */
    private static final class Mix {
        final double[] out;
        final double step;

        Mix(double bpm, int bars) {
            step = 60 / bpm / 4;
            out = new double[(int) (bars * 16 * step * RATE)];
        }

        void add(double step, double seconds, double volume, Wave w) {
            int from = (int) (step * this.step * RATE), n = (int) (seconds * RATE);
            for (int i = 0; i < n; i++) out[(from + i) % out.length] += w.at(i / (double) RATE) * volume;
        }

        /** {@code x} hits on every step of the pattern, again and again through the track. */
        void pattern(String p, double seconds, double volume, Wave w) {
            for (int s = 0; s < out.length / (step * RATE) - 0.5; s++) if (p.charAt(s % p.length()) == 'x') add(s, seconds, volume, w);
        }

        /** A line of notes: one entry per step, 0 rests, -1 holds the note before it. */
        void line(int[] notes, double volume, Note n) {
            int total = (int) Math.round(out.length / (step * RATE));
            for (int s = 0; s < total; s++) {
                int note = notes[s % notes.length];
                if (note <= 0) continue;
                int hold = 1;
                while (hold < notes.length && notes[(s + hold) % notes.length] == -1) hold++;
                double len = hold * step;
                double f = hz(note);
                add(s, len + 0.02, volume, t -> n.at(t, f, len + 0.02));
            }
        }
    }

    private interface Note {
        double at(double t, double hz, double len);
    }

    private static final Note BASS_808 = (t, f, len) -> Math.tanh(sine(t, f) * 2.2) * env(t, len, 0.004, 0.05);
    private static final Note SAW = (t, f, len) -> rich(t, f, 8, 1) * env(t, len, 0.006, 0.04) * 0.5;
    private static final Note SQUARE = (t, f, len) -> rich(t, f, 9, 2) * env(t, len, 0.003, 0.02) * 0.6;
    private static final Note PLUCK = (t, f, len) -> (sine(t, f) + 0.5 * sine(t, f * 2) + 0.2 * sine(t, f * 3)) * Math.exp(-t * 9) * env(t, len, 0.002, 0.02);
    private static final Note SLAP = (t, f, len) -> Math.tanh((sine(t, f) + 0.5 * sine(t, f * 2) * Math.exp(-t * 26)) * 1.8) * Math.exp(-t * 5) * env(t, len, 0.002, 0.02);
    private static final Note STRINGS = (t, f, len) -> (rich(t, f, 7, 1) + rich(t, f * 1.004, 7, 1)) * env(t, len, 0.06, 0.09) * 0.32;
    private static final Note PAD_NOTE = (t, f, len) -> (sine(t, f) + 0.5 * sine(t, f * 2.002) + 0.25 * sine(t, f * 3.001)) * env(t, len, 0.7, 0.9) * (0.85 + 0.15 * sine(t, 0.5));
    private static final Note SOFT = (t, f, len) -> (sine(t, f) + 0.3 * sine(t, f * 2) + 0.1 * sine(t, f * 3)) * env(t, len, 0.04, 0.5);
    private static final Note BELL = (t, f, len) -> (sine(t, f) + 0.35 * sine(t, f * 2.76)) * Math.exp(-t * 3.2) * env(t, len, 0.002, 0.05);
    /** Two strings a fifth apart, overdriven. */
    private static final Note POWER = (t, f, len) -> Math.tanh((rich(t, f, 6, 1) + rich(t, f * 1.5, 6, 1)) * 3.2) * env(t, len, 0.003, 0.03) * 0.55;

    private static int[] hold(int... n) {
        return n;
    }

    // ------------------------------------------------------------------ the tracks
    private static double[] compose(Track track) {
        final int H = -1;
        Mix m;
        switch (track) {
            case HERO -> {
                m = new Mix(132, 4);
                m.pattern("x.......x.......x.......x.x.....", 0.3, 0.7, EmoteSound::kickWave);
                m.pattern("....x.......x.......x.......x...", 0.2, 0.34, EmoteSound::snareWave);
                m.line(hold(38, 38, 0, 38, 38, 0, 38, 0, 41, 41, 0, 41, 41, 0, 41, 0, 36, 36, 0, 36, 36, 0, 36, 0, 33, 33, 0, 33, 36, 0, 37, 0), 0.34, SAW);
                m.line(hold(62, H, H, H, H, H, 69, H, 67, H, H, 65, H, H, 64, H, 60, H, H, H, H, H, 67, H, 65, H, 64, H, 61, H, H, H), 0.2, STRINGS);
            }
            case FUNK -> {
                m = new Mix(128, 4);
                m.pattern("x...x...x...x...", 0.3, 0.9, EmoteSound::kickWave);
                m.pattern("....x.......x...", 0.2, 0.46, EmoteSound::clapWave);
                m.pattern("..x...x...x...x.", 0.07, 0.26, t -> hatWave(t, 70));
                m.line(hold(36, 0, 48, 36, 0, 48, 0, 36, 39, 0, 51, 39, 0, 41, 43, 0, 36, 0, 48, 36, 0, 48, 0, 36, 34, 0, 46, 34, 0, 43, 41, 39), 0.46, SLAP);
                m.line(hold(72, 0, 75, 0, 0, 77, 0, 75, 0, 72, 0, 70, 0, 0, 67, 0, 72, 0, 75, 0, 0, 79, 0, 77, 0, 75, 0, 72, 0, 70, 0, 0), 0.15, SQUARE);
            }
            case CHIP -> {
                m = new Mix(128, 4);
                m.pattern("x...x...x...x...", 0.14, 0.5, t -> Math.sin(2 * Math.PI * 110 * t * Math.exp(-t * 16)) * Math.exp(-t * 24));
                m.pattern("....x.......x...", 0.09, 0.26, t -> white(Math.floor(t * 9000) / 9000) * Math.exp(-t * 34));
                m.line(hold(36, 0, 48, 0, 36, 0, 48, 0, 34, 0, 46, 0, 34, 0, 46, 0, 32, 0, 44, 0, 32, 0, 44, 0, 34, 0, 46, 0, 34, 0, 46, 0), 0.3, SQUARE);
                m.line(hold(72, 75, 79, 84, 79, 75, 72, 75, 70, 74, 77, 82, 77, 74, 70, 74, 68, 72, 75, 80, 75, 72, 68, 72, 70, 74, 77, 82, 84, 82, 79, 77), 0.15, SQUARE);
            }
            case DISCO -> {
                m = new Mix(122, 4);
                m.pattern("x...x...x...x...", 0.28, 0.85, EmoteSound::kickWave);
                m.pattern("....x.......x...", 0.2, 0.36, EmoteSound::clapWave);
                m.pattern("..x...x...x...x.", 0.13, 0.3, t -> hatWave(t, 26));
                m.line(hold(41, 53, 41, 53, 41, 53, 41, 53, 39, 51, 39, 51, 39, 51, 39, 51, 37, 49, 37, 49, 37, 49, 37, 49, 39, 51, 39, 51, 39, 51, 43, 55), 0.34, SLAP);
                m.line(hold(0, 0, 65, H, 0, 0, 72, H, 0, 0, 63, H, 0, 0, 70, H, 0, 0, 61, H, 0, 0, 68, H, 0, 0, 63, H, 0, 70, H, H), 0.17, STRINGS);
            }
            case BOOMBAP -> {
                m = new Mix(92, 4);
                m.pattern("x.....x...x.....x.....x.x.....x.", 0.32, 0.9, EmoteSound::kickWave);
                m.pattern("....x.......x...", 0.22, 0.56, EmoteSound::snareWave);
                m.pattern("x.x.x.x.x.x.x.xx", 0.05, 0.2, t -> hatWave(t, 80));
                m.line(hold(36, H, H, 0, 0, 0, 36, 0, 39, H, 0, 0, 34, H, 0, 0), 0.46, BASS_808);
                m.line(hold(72, 0, 0, 75, 0, 0, 79, 0, 0, 0, 77, 0, 75, 0, 0, 0, 72, 0, 0, 75, 0, 0, 70, 0, 0, 0, 67, 0, 70, 0, 0, 0), 0.15, PLUCK);
                // the crackle of an old record
                for (int i = 0; i < 90; i++) m.add(Math.abs(noise(i)) * m.out.length / (m.step * RATE), 0.01, 0.1, t -> white(t) * Math.exp(-t * 500));
            }
            case ROCK -> {
                m = new Mix(150, 4);
                m.pattern("x.x...x.x.x...x.", 0.22, 0.9, EmoteSound::kickWave);
                m.pattern("....x.......x...", 0.2, 0.6, EmoteSound::snareWave);
                m.pattern("x.x.x.x.x.x.x.x.", 0.09, 0.22, t -> hatWave(t, 50));
                m.line(hold(40, 40, 0, 40, 43, H, 0, 45, H, 0, 40, 40, 0, 48, 47, H, 40, 40, 0, 40, 43, H, 0, 45, H, 0, 43, H, 40, H, 38, H), 0.5, POWER);
            }
            case PAD -> {
                m = new Mix(60, 4);
                m.line(hold(50, H, H, H, H, H, H, H, H, H, H, H, H, H, H, H, 48, H, H, H, H, H, H, H, H, H, H, H, H, H, H, H), 0.24, PAD_NOTE);
                m.line(hold(57, H, H, H, H, H, H, H, H, H, H, H, H, H, H, H, 55, H, H, H, H, H, H, H, H, H, H, H, H, H, H, H), 0.2, PAD_NOTE);
                m.line(hold(65, H, H, H, H, H, H, H, H, H, H, H, H, H, H, H, 64, H, H, H, H, H, H, H, H, H, H, H, H, H, H, H), 0.15, PAD_NOTE);
                m.line(hold(0, 0, 81, 0, 0, 0, 0, 0, 0, 0, 84, 0, 0, 0, 77, 0, 0, 0, 0, 0, 79, 0, 0, 0, 0, 0, 76, 0, 0, 0, 0, 0), 0.11, BELL);
            }
            case CHILL -> {
                // lo-fi at 80 BPM: soft chords, a slow beat, the crackle of an old record
                m = new Mix(80, 4);
                m.pattern("x.........x.....", 0.3, 0.55, EmoteSound::kickWave);
                m.pattern("....x.......x...", 0.2, 0.3, EmoteSound::snareWave);
                m.pattern("x.x.x.x.x.x.x.x.", 0.05, 0.18, t -> hatWave(t, 80));
                int[][] chords = {{57, 60, 64, 67}, {53, 57, 60, 64}, {55, 59, 62, 65}, {52, 55, 59, 62}};
                for (int n = 0; n < 4; n++) {
                    int[] line = new int[64];
                    java.util.Arrays.fill(line, H);
                    for (int bar = 0; bar < 4; bar++) line[bar * 16] = chords[bar][n];
                    m.line(line, 0.11, SOFT);
                }
                int[] bass = new int[64];
                for (int bar = 0; bar < 4; bar++) for (int at : new int[]{0, 6, 11}) bass[bar * 16 + at] = chords[bar][0] - 24;
                m.line(bass, 0.34, BASS_808);
                int[] tune = new int[64];
                for (int bar = 1; bar < 4; bar += 2) {
                    tune[bar * 16 + 2] = 76;
                    tune[bar * 16 + 5] = 74;
                    tune[bar * 16 + 8] = 72;
                    tune[bar * 16 + 13] = 69;
                }
                m.line(tune, 0.14, PLUCK);
                for (int i = 0; i < 120; i++) m.add(Math.abs(noise(i)) * m.out.length / (m.step * RATE), 0.01, 0.08, t -> white(t) * Math.exp(-t * 500));
            }
            default -> throw new IllegalArgumentException();
        }
        return m.out;
    }

    private static double[] effect(Sfx s) {
        record One(double seconds, Wave w) {}
        One o = switch (s) {
            // a sticky rope let go: a hiss that falls, with a snap at the start
            case THWIP -> new One(0.36, t -> {
                double sweep = 3000 * Math.exp(-t * 9) + 500;
                return (white(t) * 0.5 * Math.exp(-t * 11) + Math.sin(2 * Math.PI * sweep * t) * 0.34 * Math.exp(-t * 16)) * env(t, 0.36, 0.002, 0.06);
            });
            case ZIP -> new One(0.62, t -> {
                double f = 180 + 900 * t * t * 3;
                return (rich(t, f, 3, 1) * 0.3 + white(t) * 0.22) * env(t, 0.62, 0.05, 0.14);
            });
            case POP -> new One(0.16, t -> Math.sin(2 * Math.PI * (300 + 700 * Math.exp(-t * 40)) * t) * Math.exp(-t * 26));
            case WHOOSH -> new One(0.55, t -> {
                double hump = Math.sin(Math.PI * t / 0.55);
                return (white(t) + white(t + 0.0007)) * 0.34 * hump * hump;
            });
            case RISE -> new One(1.5, t -> (sine(t, 300 + t * 420) + 0.5 * sine(t, 450 + t * 630)) * 0.45 * env(t, 1.5, 0.3, 0.8));
            // a flintlock pistol: a sharp crack, a short body thump and a little echo
            case GUNSHOT -> new One(0.8, t -> {
                double crack = white(t) * Math.exp(-t * 42) * 1.4;
                double thump = Math.sin(2 * Math.PI * (55 + 160 * Math.exp(-t * 30)) * t) * Math.exp(-t * 16) * 1.1;
                double echo = (white(t - 0.11) * Math.exp(-Math.max(0, t - 0.11) * 18) * (t > 0.11 ? 0.35 : 0)) + white(t) * 0.12 * Math.exp(-t * 5);
                return Math.tanh((crack + thump + echo) * 1.6) * env(t, 0.8, 0.0005, 0.2);
            });
            // the musket: a heavier blast with a deep boom and a long rolling tail
            case MUSKET -> new One(1.6, t -> {
                double crack = white(t) * Math.exp(-t * 26) * 1.5;
                double boom = Math.sin(2 * Math.PI * (38 + 120 * Math.exp(-t * 14)) * t) * Math.exp(-t * 5.5) * 1.4;
                double roll = white(t) * 0.3 * Math.exp(-t * 2.2) * (0.7 + 0.3 * Math.sin(t * 37));
                double echo = t > 0.18 ? white(t - 0.18) * 0.4 * Math.exp(-(t - 0.18) * 9) : 0;
                return Math.tanh((crack + boom + roll + echo) * 1.5) * env(t, 1.6, 0.0005, 0.5);
            });
            // a sparkler: a bright hiss full of little crackles
            case SPARKLER -> new One(1.3, t -> {
                double hiss = (white(t) - white(t - 1.0 / RATE)) * 0.3 * (0.8 + 0.2 * Math.sin(t * 47));
                return (hiss + crackle(t, 900, 0.82, 0.8)) * env(t, 1.3, 0.05, 0.3);
            });
            // the fuse burning down: a lower, steady sizzle with pops
            case FUSE -> new One(1.5, t -> {
                double sizzle = (white(t) * 0.6 + (white(t) - white(t - 1.0 / RATE)) * 0.4) * 0.28 * (0.75 + 0.25 * Math.sin(t * 61));
                return (sizzle + crackle(t, 420, 0.86, 0.7)) * env(t, 1.5, 0.08, 0.15);
            });
            // the rocket takes off: a whoosh and a whistle climbing up
            case LAUNCH -> new One(1.15, t -> {
                double phase = 2 * Math.PI * (850 * t + 1000 * t * t / 1.15) + Math.sin(t * 70) * 0.6;
                double whistle = Math.sin(phase) * 0.38 * env(t, 1.15, 0.12, 0.3);
                double blast = white(t) * Math.exp(-t * 9) * 0.7 + Math.sin(2 * Math.PI * (70 + 90 * Math.exp(-t * 25)) * t) * Math.exp(-t * 14) * 0.6;
                double trail = white(t) * 0.12 * env(t, 1.15, 0.05, 0.4);
                return whistle + blast + trail;
            });
            // the burst: a deep boom, then a long crackling glitter falling down
            case FIREWORK -> new One(2.6, t -> burst(t, 1.0));
            case FIREWORK_SMALL -> new One(1.8, t -> burst(t, 0.62));
            // a party horn: a buzzing toot that bends up
            case PARTY_HORN -> new One(0.95, t -> {
                double f = 370 + 70 * Math.min(1, t / 0.12) + 8 * Math.sin(t * 38);
                return Math.tanh(rich(t, f, 12, 1) * 1.8) * 0.4 * env(t, 0.95, 0.02, 0.18);
            });
            // two heavy glass mugs clinking
            case CLINK -> new One(1.0, t -> {
                double v = 0;
                for (double at : new double[]{0, 0.035}) {
                    if (t < at) continue;
                    double u = t - at;
                    v += (Math.sin(2 * Math.PI * 1850 * u) + 0.6 * Math.sin(2 * Math.PI * 3120 * u) + 0.35 * Math.sin(2 * Math.PI * 4870 * u)) * Math.exp(-u * 7) * 0.32
                            + white(u) * Math.exp(-u * 120) * 0.4;
                }
                return v;
            });
            // big gulps: four glugs, each falling in pitch
            case GULP -> new One(1.35, t -> {
                double v = 0;
                for (int k = 0; k < 4; k++) {
                    double u = t - k * 0.32;
                    if (u < 0 || u > 0.3) continue;
                    v += Math.sin(2 * Math.PI * (130 * u + 180 * (1 - Math.exp(-u * 18)) / 18)) * Math.exp(-u * 13) * 0.8
                            + white(u) * 0.08 * Math.exp(-u * 30);
                }
                return v;
            });
            // the brass band cheers: oom-pah oom-pah, then a big chord
            case OOMPAH -> new One(2.1, t -> {
                final double beat = 0.19;
                double v = 0;
                for (int k = 0; k < 8; k++) {
                    double u = t - k * beat;
                    if (u < 0 || u > 0.3) continue;
                    if (k % 2 == 0) v += Math.tanh(rich(u, hz(k < 4 ? 36 : 43), 6, 1) * 1.4) * env(u, 0.17, 0.01, 0.05) * 0.55;
                    else for (int n : k < 4 ? new int[]{64, 67} : new int[]{62, 67}) v += rich(u, hz(n), 7, 1) * env(u, 0.11, 0.01, 0.04) * 0.16;
                }
                double u = t - 8 * beat;
                if (u >= 0) {
                    double e = env(u, 0.55, 0.02, 0.25);
                    v += Math.tanh(rich(u, hz(36), 6, 1) * 1.4) * e * 0.5;
                    for (int n : new int[]{60, 64, 67, 72}) v += rich(u, hz(n) * (1 + 0.002 * Math.sin(u * 30)), 7, 1) * e * 0.14;
                }
                return v;
            });
            // landing on the feet
            case THUD -> new One(0.35, t -> Math.sin(2 * Math.PI * (55 + 90 * Math.exp(-t * 30)) * t) * Math.exp(-t * 14) + white(t) * Math.exp(-t * 45) * 0.45);
        };
        int n = (int) (o.seconds * RATE);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = o.w.at(i / (double) RATE);
        return out;
    }

    /** Random little crackles: {@code rate} chances a second, each one going off above {@code above} (0..1). */
    private static double crackle(double t, double rate, double above, double volume) {
        long slot = (long) (t * rate);
        if ((noise(slot * 7919 + 13) + 1) / 2 < above) return 0;
        double u = t - slot / rate;
        return white(t) * Math.exp(-u * rate * 4) * volume * (0.5 + 0.5 * Math.abs(noise(slot * 104729)));
    }

    /** A firework burst of a size: the boom with its echo, then the glitter crackling away. */
    private static double burst(double t, double size) {
        double boom = Math.sin(2 * Math.PI * (34 / size + 110 * Math.exp(-t * 11)) * t) * Math.exp(-t * 3.2 / size) * 1.3;
        double crack = white(t) * Math.exp(-t * 28) * 1.2;
        double echo = t > 0.28 ? white(t - 0.28) * 0.3 * Math.exp(-(t - 0.28) * 7) : 0;
        double glitter = t > 0.22 ? crackle(t, 1400 * size, 0.78, 0.9) * Math.exp(-(t - 0.22) * 1.4 / size) : 0;
        return Math.tanh((boom + crack + echo) * 1.4) * env(t, 2.6 * size, 0.0008, 0.5) * size + glitter;
    }

    private static ShortBuffer pcm(double[] raw, double gain) {
        double peak = 1e-6;
        for (double v : raw) peak = Math.max(peak, Math.abs(v));
        ShortBuffer b = BufferUtils.createShortBuffer(raw.length);
        for (double v : raw) b.put((short) (Math.tanh(v / peak * 1.15) * gain * 30000));
        b.flip();
        return b;
    }

    // ------------------------------------------------------------------ playing
    private static final class Voice {
        final boolean self;
        final Track track;
        int source;
        long fading;
        Vec3 at;

        Voice(Track track, boolean self) {
            this.track = track;
            this.self = self;
        }
    }

    private static final Map<UUID, Voice> VOICES = new HashMap<>();
    private static final Map<Track, Integer> TRACKS = new EnumMap<>(Track.class);
    private static final Map<Sfx, Integer> EFFECTS = new EnumMap<>(Sfx.class);
    private static final Map<Track, CompletableFuture<ShortBuffer>> WRITING = new EnumMap<>(Track.class);
    private static final int[] SHOTS = new int[6];
    private static int nextShot;
    private static long context;
    private static boolean broken;

    /** The sound engine was restarted (a new output device…): what we made went with its context. */
    private static boolean ready() {
        if (broken) return false;
        long now = ALC10.alcGetCurrentContext();
        if (now == 0) return false;
        if (now == context) return true;
        context = now;
        TRACKS.clear();
        EFFECTS.clear();
        for (Voice v : VOICES.values()) v.source = 0;
        for (int i = 0; i < SHOTS.length; i++) SHOTS[i] = AL10.alGenSources();
        return true;
    }

    private static float master() {
        return Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
    }

    private static void spatial(int source, boolean self, Vec3 at) {
        AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, self ? AL10.AL_TRUE : AL10.AL_FALSE);
        AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, self ? 0 : 1);
        AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, 4);
        AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, 32);
        if (self || at == null) AL10.alSource3f(source, AL10.AL_POSITION, 0, 0, 0);
        else AL10.alSource3f(source, AL10.AL_POSITION, (float) at.x, (float) at.y, (float) at.z);
    }

    private static net.slimeclient.util.SoundBank.Pcm recorded(Track t) {
        return net.slimeclient.util.SoundBank.load("music_" + t.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Starts this player's music; the first time a track is needed it is written in the background. */
    public static void music(UUID id, Track track, boolean self) {
        EmoteModule m = ModuleManager.EMOTES;
        if (m == null || !m.music.on() || (!self && !m.othersSounds.on())) return;
        cut(id);
        VOICES.put(id, new Voice(track, self));
        if (!TRACKS.containsKey(track) && recorded(track) == null) WRITING.computeIfAbsent(track, t -> CompletableFuture.supplyAsync(() -> pcm(compose(t), 0.9)));
    }

    public static void place(UUID id, Vec3 at) {
        Voice v = VOICES.get(id);
        if (v != null) v.at = at;
    }

    /** Lets this player's music die away. */
    public static void fade(UUID id) {
        Voice v = VOICES.get(id);
        if (v != null && v.fading == 0) v.fading = System.currentTimeMillis();
    }

    /** Stops this player's music at once. */
    public static void cut(UUID id) {
        Voice v = VOICES.remove(id);
        if (v != null && v.source != 0) release(v);
    }

    private static void release(Voice v) {
        try {
            if (ready()) {
                AL10.alSourceStop(v.source);
                AL10.alDeleteSources(v.source);
            }
        } catch (Throwable e) {
            off(e);
        }
        v.source = 0;
    }

    private static void off(Throwable e) {
        broken = true;
        SlimeClient.LOG.warn("Emote sounds are off: {}", e.toString());
    }

    public static void sfx(Sfx s, boolean self, Vec3 at) {
        EmoteModule m = ModuleManager.EMOTES;
        if (m == null || !m.sounds.on() || (!self && !m.othersSounds.on())) return;
        try {
            if (!ready()) return;
            int buffer = EFFECTS.computeIfAbsent(s, k -> {
                int id = AL10.alGenBuffers();
                // 2.28: a recorded sound when the launcher put one there, the synthesised one otherwise
                net.slimeclient.util.SoundBank.Pcm rec = net.slimeclient.util.SoundBank.load("emote_" + k.name().toLowerCase(java.util.Locale.ROOT));
                if (rec != null) AL10.alBufferData(id, AL10.AL_FORMAT_MONO16, rec.data(), rec.rate());
                else AL10.alBufferData(id, AL10.AL_FORMAT_MONO16, pcm(effect(k), 0.85), RATE);
                return id;
            });
            int source = SHOTS[nextShot = (nextShot + 1) % SHOTS.length];
            AL10.alSourceStop(source);
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            spatial(source, self, at);
            AL10.alSourcef(source, AL10.AL_GAIN, m.soundVolume.f() * master());
            AL10.alSourcePlay(source);
        } catch (Throwable e) {
            off(e);
        }
    }

    /** Uploads what was written, starts what waited for it, and keeps volume and position up to date. */
    public static void tick(Minecraft mc) {
        if (VOICES.isEmpty() && WRITING.isEmpty()) return;
        try {
            if (!ready()) return;
            Iterator<Map.Entry<Track, CompletableFuture<ShortBuffer>>> w = WRITING.entrySet().iterator();
            while (w.hasNext()) {
                Map.Entry<Track, CompletableFuture<ShortBuffer>> e = w.next();
                if (!e.getValue().isDone()) continue;
                Track track = e.getKey();
                ShortBuffer written = e.getValue().join();
                w.remove();
                int id = AL10.alGenBuffers();
                AL10.alBufferData(id, AL10.AL_FORMAT_MONO16, written, RATE);
                TRACKS.put(track, id);
            }
            EmoteModule m = ModuleManager.EMOTES;
            float volume = (m == null ? 0 : m.musicVolume.f()) * master();
            Iterator<Map.Entry<UUID, Voice>> it = VOICES.entrySet().iterator();
            while (it.hasNext()) {
                Voice v = it.next().getValue();
                float fade = v.fading == 0 ? 1 : 1 - (System.currentTimeMillis() - v.fading) / 1000f / FADE;
                if (fade <= 0 || m == null || !m.music.on()) {
                    if (v.source != 0) release(v);
                    it.remove();
                    continue;
                }
                if (v.source == 0) {
                    Integer buffer = TRACKS.get(v.track);
                    if (buffer == null) {
                        // 2.28: a recorded loop from the launcher (loops seamlessly), uploaded once
                        net.slimeclient.util.SoundBank.Pcm rec = recorded(v.track);
                        if (rec != null) {
                            buffer = AL10.alGenBuffers();
                            AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, rec.data(), rec.rate());
                            TRACKS.put(v.track, buffer);
                        }
                    }
                    if (buffer == null) {
                        if (!WRITING.containsKey(v.track)) WRITING.put(v.track, CompletableFuture.supplyAsync(() -> pcm(compose(v.track), 0.9)));
                        continue;
                    }
                    v.source = AL10.alGenSources();
                    AL10.alSourcei(v.source, AL10.AL_BUFFER, buffer);
                    AL10.alSourcei(v.source, AL10.AL_LOOPING, AL10.AL_TRUE);
                    spatial(v.source, v.self, v.at);
                    AL10.alSourcef(v.source, AL10.AL_GAIN, volume * fade);
                    AL10.alSourcePlay(v.source);
                } else {
                    spatial(v.source, v.self, v.at);
                    AL10.alSourcef(v.source, AL10.AL_GAIN, volume * fade);
                }
            }
        } catch (Throwable e) {
            off(e);
        }
    }

    /** For the dev test: writes every sound once. */
    public static int writeAll() {
        int samples = 0;
        for (Track t : Track.values()) samples += compose(t).length;
        for (Sfx s : Sfx.values()) samples += effect(s).length;
        return samples;
    }
}
