package net.slimeclient.util;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.28: real recorded sounds. The launcher ships them (16-bit WAV, from Pixabay – see the launcher's
 * assets/sounds/CREDITS.txt) and copies them to ~/.slimeclient/sounds before every start, so they are on the PC once
 * and not inside every mod jar. {@link #load} gives a sound ready for OpenAL, or null when it is not there – the
 * callers then fall back to the sound they synthesise themselves.
 */
public final class SoundBank {
    private SoundBank() {}

    /** Mono samples and their sample rate. */
    public record Pcm(ShortBuffer data, int rate, float seconds) {}

    private static final Path DIR = Path.of(System.getProperty("user.home"), ".slimeclient", "sounds");
    private static final Map<String, Pcm> CACHE = new ConcurrentHashMap<>();
    private static final Pcm NONE = new Pcm(null, 0, 0);

    /** The sound {@code name} (file name without .wav), mixed down to mono, or null. */
    public static Pcm load(String name) {
        Pcm p = CACHE.computeIfAbsent(name, SoundBank::read);
        return p == NONE ? null : p;
    }

    public static boolean has(String name) {
        return load(name) != null;
    }

    // ------------------------------------------------------------------ playing (straight through the game's OpenAL)
    private static final int SOURCES = 8;
    private static final int[] SOURCE = new int[SOURCES];
    private static final Map<String, Integer> BUFFERS = new ConcurrentHashMap<>();
    private static long context;
    private static int next;

    /**
     * Plays a recorded sound once, not positioned (like a menu sound). {@code volume} already includes the game's master
     * volume. Returns false when the sound is not there or the sound engine is not ready.
     */
    public static boolean play(String name, float volume, float pitch) {
        Pcm p = load(name);
        if (p == null || volume <= 0) return false;
        try {
            long now = org.lwjgl.openal.ALC10.alcGetCurrentContext();
            if (now == 0) return false;
            if (now != context) {
                context = now;
                BUFFERS.clear();
                for (int i = 0; i < SOURCES; i++) {
                    SOURCE[i] = org.lwjgl.openal.AL10.alGenSources();
                    org.lwjgl.openal.AL10.alSourcei(SOURCE[i], org.lwjgl.openal.AL10.AL_SOURCE_RELATIVE, org.lwjgl.openal.AL10.AL_TRUE);
                    org.lwjgl.openal.AL10.alSourcef(SOURCE[i], org.lwjgl.openal.AL10.AL_ROLLOFF_FACTOR, 0);
                    org.lwjgl.openal.AL10.alSource3f(SOURCE[i], org.lwjgl.openal.AL10.AL_POSITION, 0, 0, 0);
                }
            }
            int buffer = BUFFERS.computeIfAbsent(name, k -> {
                int id = org.lwjgl.openal.AL10.alGenBuffers();
                org.lwjgl.openal.AL10.alBufferData(id, org.lwjgl.openal.AL10.AL_FORMAT_MONO16, p.data(), p.rate());
                return id;
            });
            int source = SOURCE[next = (next + 1) % SOURCES];
            org.lwjgl.openal.AL10.alSourceStop(source);
            org.lwjgl.openal.AL10.alSourcei(source, org.lwjgl.openal.AL10.AL_BUFFER, buffer);
            org.lwjgl.openal.AL10.alSourcef(source, org.lwjgl.openal.AL10.AL_GAIN, Math.min(2f, volume));
            org.lwjgl.openal.AL10.alSourcef(source, org.lwjgl.openal.AL10.AL_PITCH, Math.max(0.5f, Math.min(2f, pitch)));
            org.lwjgl.openal.AL10.alSourcePlay(source);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    private static Pcm read(String name) {
        if (!name.matches("[a-z0-9_]+")) return NONE;
        try {
            Path file = DIR.resolve(name + ".wav");
            if (!Files.isRegularFile(file) || Files.size(file) > 16_000_000) return NONE;
            ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt(0) != 0x46464952 || b.getInt(8) != 0x45564157) return NONE; // RIFF / WAVE
            int channels = 1, rate = 44100, bits = 16, at = 12;
            while (at + 8 <= b.limit()) {
                int id = b.getInt(at), len = b.getInt(at + 4), body = at + 8;
                if (id == 0x20746d66) { // "fmt "
                    if (b.getShort(body) != 1) return NONE; // PCM only
                    channels = b.getShort(body + 2);
                    rate = b.getInt(body + 4);
                    bits = b.getShort(body + 14);
                } else if (id == 0x61746164) { // "data"
                    if (bits != 16 || channels < 1 || channels > 2) return NONE;
                    len = Math.min(len, b.limit() - body);
                    int frames = len / (2 * channels);
                    ShortBuffer out = BufferUtils.createShortBuffer(frames);
                    for (int i = 0; i < frames; i++) {
                        int s = 0;
                        for (int c = 0; c < channels; c++) s += b.getShort(body + (i * channels + c) * 2);
                        out.put((short) (s / channels));
                    }
                    out.flip();
                    return new Pcm(out, rate, frames / (float) rate);
                }
                at = body + len + (len & 1);
            }
        } catch (Exception ignored) {
            // a broken file: the built-in sound plays instead
        }
        return NONE;
    }
}
