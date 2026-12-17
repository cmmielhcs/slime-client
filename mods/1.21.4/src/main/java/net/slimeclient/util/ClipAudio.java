package net.slimeclient.util;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 2.37: the sound of clips. A ring of the last ~70 seconds, 48 kHz stereo, where every source is mixed in at the time it
 * was heard: the game's own sound ({@link GameAudio}, what Minecraft plays – blocks, fireworks, music, and the voice chat
 * you hear) and the voice chat from Simple Voice Chat ({@link net.slimeclient.compat.VoiceClipPlugin}, your microphone,
 * and the others when the game sound cannot be recorded). Saving a clip cuts the part that matches its frames into clip.wav.
 */
public final class ClipAudio {
    private ClipAudio() {}

    public static final int RATE = 48000;
    private static final int BLOCK = 960; // 20 ms
    private static final int BLOCKS = RATE * 70 / BLOCK;
    /** Interleaved left/right. */
    private static final float[] RING = new float[BLOCKS * BLOCK * 2];
    /** Which absolute block each slot holds right now; a slot holding an older block counts as silence. */
    private static final long[] SLOT = new long[BLOCKS];
    private static final long ORIGIN = System.nanoTime();
    private static final Map<UUID, Long> CURSOR = new HashMap<>();
    /** Your own microphone. */
    public static final UUID SELF = new UUID(0x5117E, 0x5E1F);
    /** What the game plays. */
    public static final UUID GAME = new UUID(0x5117E, 0x6A3E);
    private static boolean heard;

    static {
        java.util.Arrays.fill(SLOT, -1);
    }

    private static long sampleAt(long nanos) {
        return (nanos - ORIGIN) * RATE / 1_000_000_000L;
    }

    public static synchronized void clear() {
        java.util.Arrays.fill(SLOT, -1);
        CURSOR.clear();
        heard = false;
    }

    /** One packet of mono speech from {@code who}, heard now. */
    public static void add(UUID who, short[] pcm, float gain) {
        add(who, pcm, gain, false);
    }

    /** One packet from {@code who} (mono, or interleaved stereo), whose last sample was heard now. */
    public static synchronized void add(UUID who, short[] pcm, float gain, boolean stereo) {
        if (pcm == null || pcm.length == 0 || who == null) return;
        int frames = stereo ? pcm.length / 2 : pcm.length;
        long now = sampleAt(System.nanoTime()) - frames;
        Long cur = CURSOR.get(who);
        // packets of one source follow each other; after a pause (or when they drift) start again at "now"
        long at = cur == null || Math.abs(cur - now) > RATE / 4 ? now : cur;
        boolean loud = false;
        for (int i = 0; i < frames; i++) {
            long s = at + i;
            if (s < 0) continue;
            long b = s / BLOCK;
            int slot = (int) (b % BLOCKS);
            if (SLOT[slot] != b) {
                java.util.Arrays.fill(RING, slot * BLOCK * 2, slot * BLOCK * 2 + BLOCK * 2, 0f);
                SLOT[slot] = b;
            }
            float l, r;
            if (stereo) {
                l = pcm[i * 2] * gain;
                r = pcm[i * 2 + 1] * gain;
            } else l = r = pcm[i] * gain;
            if (!loud && (Math.abs(l) > 200 || Math.abs(r) > 200)) loud = true;
            int o = (slot * BLOCK + (int) (s % BLOCK)) * 2;
            RING[o] += l;
            RING[o + 1] += r;
        }
        CURSOR.put(who, at + frames);
        if (loud) heard = true;
    }

    private static short limit(float v) {
        // soft limit so several sounds at once do not crackle
        if (Math.abs(v) > 24000) v = Math.signum(v) * (24000 + (float) Math.tanh((Math.abs(v) - 24000) / 8767f) * 8767f);
        return (short) Math.max(-32768, Math.min(32767, Math.round(v)));
    }

    /** The sound between two System.nanoTime() moments as a 16-bit stereo WAV, or null when it is silent. */
    public static synchronized byte[] wav(long fromNanos, long toNanos) {
        if (!heard) return null;
        long s0 = Math.max(0, sampleAt(fromNanos)), s1 = sampleAt(toNanos);
        int n = (int) Math.max(0, Math.min((long) BLOCKS * BLOCK - BLOCK, s1 - s0));
        if (n <= 0) return null;
        ByteBuffer buf = ByteBuffer.allocate(44 + n * 4).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("RIFF".getBytes()).putInt(36 + n * 4).put("WAVE".getBytes());
        buf.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2).putInt(RATE).putInt(RATE * 4).putShort((short) 4).putShort((short) 16);
        buf.put("data".getBytes()).putInt(n * 4);
        boolean any = false;
        for (int i = 0; i < n; i++) {
            long s = s0 + i, b = s / BLOCK;
            int slot = (int) (b % BLOCKS);
            boolean has = SLOT[slot] == b;
            int o = (slot * BLOCK + (int) (s % BLOCK)) * 2;
            short l = has ? limit(RING[o]) : 0, r = has ? limit(RING[o + 1]) : 0;
            if (!any && (Math.abs(l) > 200 || Math.abs(r) > 200)) any = true;
            buf.putShort(l).putShort(r);
        }
        return any ? buf.array() : null;
    }
}
