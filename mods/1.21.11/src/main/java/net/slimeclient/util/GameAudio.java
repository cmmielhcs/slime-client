package net.slimeclient.util;

import net.slimeclient.SlimeClient;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 2.37: the game's own sound for Clips – blocks, fireworks, the elytra wind, music, and the voice chat you hear. A small
 * helper (assets/slimeclient/audio/clipsound.cs, run through PowerShell like the menu's audio helper) uses Windows'
 * process loopback, which hears only this game and nothing else on the PC, and streams it into {@link ClipAudio}. It runs
 * while Clips records and stops when Clips is turned off or the game closes. Windows 10 2004 and newer.
 */
public final class GameAudio {
    private GameAudio() {}

    private static final boolean DEBUG = Boolean.getBoolean("slimeclient.menutest");
    private static long dbgAt, dbgBytes;
    private static int dbgPeak;
    private static Process process;
    private static volatile long lastData, lastWanted, startedAt;
    private static volatile boolean failed;

    /** True while the game's sound is coming in – then the voice chat of others is already in it. */
    public static boolean live() {
        Process p = process;
        return p != null && p.isAlive() && System.currentTimeMillis() - lastData < 1500;
    }

    /** Every frame while Clips records (and Game Sound is on): starts the helper once. */
    public static synchronized void want() {
        lastWanted = System.currentTimeMillis();
        if (failed || process != null && process.isAlive()) return;
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        if (process != null && System.currentTimeMillis() - startedAt < 10_000) return; // just died: not in a loop
        try {
            Path dir = Files.createTempDirectory("slime-clipsound");
            Path cs = dir.resolve("clipsound.cs"), ps = dir.resolve("clipsound.ps1");
            try (InputStream in = GameAudio.class.getResourceAsStream("/assets/slimeclient/audio/clipsound.cs")) {
                if (in == null) return;
                Files.write(cs, in.readAllBytes());
            }
            Files.writeString(ps, String.join("\n",
                    "$ErrorActionPreference = 'Stop'",
                    "$code = [System.IO.File]::ReadAllText($args[0])",
                    "Add-Type -TypeDefinition $code -Language CSharp",
                    "exit [SlimeClipSound]::Run([int]$args[1])"), StandardCharsets.UTF_8);
            cs.toFile().deleteOnExit();
            ps.toFile().deleteOnExit();
            dir.toFile().deleteOnExit();
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", ps.toString(), cs.toString(),
                    String.valueOf(ProcessHandle.current().pid())).start();
            process = p;
            startedAt = System.currentTimeMillis();
            Thread t = new Thread(() -> read(p), "Slime clip sound");
            t.setDaemon(true);
            t.setPriority(Thread.MAX_PRIORITY - 1);
            t.start();
            Thread e = new Thread(() -> errors(p), "Slime clip sound log");
            e.setDaemon(true);
            e.start();
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not start the clip sound helper", e);
            failed = true;
        }
    }

    /** Stops the helper when Clips has not recorded for a while. */
    public static synchronized void idle() {
        if (process != null && process.isAlive() && System.currentTimeMillis() - lastWanted > 10_000) stop();
    }

    private static synchronized void stop() {
        Process p = process;
        if (p == null) return;
        try {
            p.getOutputStream().close();
        } catch (Exception ignored) {
        }
        p.destroy();
    }

    private static void read(Process p) {
        byte[] buf = new byte[3840]; // 20 ms
        int have = 0;
        try (InputStream in = p.getInputStream()) {
            int n;
            while ((n = in.read(buf, have, buf.length - have)) > 0) {
                have += n;
                int frames = have / 4;
                if (frames < 240 && have < buf.length) continue; // wait for 5 ms at least
                short[] pcm = new short[frames * 2];
                for (int i = 0; i < pcm.length; i++) pcm[i] = (short) ((buf[i * 2] & 0xFF) | (buf[i * 2 + 1] << 8));
                int used = frames * 4;
                System.arraycopy(buf, used, buf, 0, have - used);
                have -= used;
                lastData = System.currentTimeMillis();
                if (ClipRecorder.active()) ClipAudio.add(ClipAudio.GAME, pcm, 1f, true);
                if (DEBUG) {
                    for (short v : pcm) dbgPeak = Math.max(dbgPeak, Math.abs(v));
                    dbgBytes += used;
                    if (System.currentTimeMillis() - dbgAt > 1000) {
                        SlimeClient.LOG.info("Clip sound debug: {} bytes/s, peak {}", dbgBytes, dbgPeak);
                        dbgAt = System.currentTimeMillis();
                        dbgBytes = 0;
                        dbgPeak = 0;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (lastData < startedAt) failed = true; // never got any sound (helper could not start): not again this session
    }

    private static void errors(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("E ")) {
                    SlimeClient.LOG.info("Clip sound: {} – clips keep the voice chat only", line.substring(2));
                    failed = true; // e.g. an older Windows: do not try again this session
                } else if (line.startsWith("R ")) SlimeClient.LOG.info("Clip sound: recording the game's sound");
                else if (!line.isBlank()) SlimeClient.LOG.debug("Clip sound: {}", line);
            }
        } catch (Exception ignored) {
        }
    }
}
