package net.slimeclient.lyrics;

import net.slimeclient.SlimeClient;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 2.37: the sound your PC plays, for the Interactive main menu backgrounds (Slime+) – the same helper as the launcher's
 * Interactive backgrounds: Windows' WASAPI loopback, turned right away into 30 frames a second of a spectrum and a
 * level. Nothing is recorded, saved or sent. It runs only while an Interactive background is on screen and stops when
 * the game closes (its stdin closes).
 */
public final class AudioLoop {
    private AudioLoop() {}

    /** 256 bins, 0..1 */
    public static final float[] FREQ = new float[256];
    public static volatile float level, bass;
    public static volatile int beats;
    public static volatile boolean sound;
    private static volatile long lastFrame, lastWanted;
    private static Process process;

    /** Call every frame an Interactive background is drawn; starts the helper once and keeps it going. */
    public static synchronized void want() {
        lastWanted = System.currentTimeMillis();
        if (process != null && process.isAlive()) return;
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        if (process != null && System.currentTimeMillis() - lastFrame < 5000) return; // just died: not in a loop
        try {
            Path dir = Files.createTempDirectory("slime-loop");
            Path cs = dir.resolve("loop.cs"), ps = dir.resolve("loop.ps1");
            try (InputStream in = AudioLoop.class.getResourceAsStream("/assets/slimeclient/audio/loop.cs")) {
                if (in == null) return;
                Files.write(cs, in.readAllBytes());
            }
            Files.writeString(ps, String.join("\n",
                    "$ErrorActionPreference = 'Stop'",
                    "[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)",
                    "$code = [System.IO.File]::ReadAllText($args[0])",
                    "Add-Type -TypeDefinition $code -Language CSharp",
                    "[SlimeLoop]::Run()"), StandardCharsets.UTF_8);
            cs.toFile().deleteOnExit();
            ps.toFile().deleteOnExit();
            dir.toFile().deleteOnExit();
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", ps.toString(), cs.toString())
                    .redirectErrorStream(true).start();
            process = p;
            lastFrame = System.currentTimeMillis();
            Thread t = new Thread(() -> read(p), "Slime audio loop");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not start the audio helper", e);
        }
    }

    private static void read(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("F ")) frame(line);
                else if (line.startsWith("E ")) SlimeClient.LOG.info("Audio helper: {}", line.substring(2));
                // nobody looks any more (menu closed): stop after a while
                if (System.currentTimeMillis() - lastWanted > 8000) {
                    p.getOutputStream().close();
                    p.destroy();
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        decay();
    }

    private static void frame(String line) {
        String[] f = line.split(" ");
        if (f.length < 7) return;
        String hex = f[1];
        int n = Math.min(256, hex.length() / 2);
        for (int i = 0; i < n; i++) FREQ[i] = Integer.parseInt(hex, i * 2, i * 2 + 2, 16) / 255f;
        try {
            beats = Integer.parseInt(f[3]);
            level = Float.parseFloat(f[4]);
            bass = Float.parseFloat(f[5]);
            sound = "1".equals(f[6]);
        } catch (NumberFormatException ignored) {
        }
        lastFrame = System.currentTimeMillis();
    }

    private static void decay() {
        java.util.Arrays.fill(FREQ, 0);
        level = bass = 0;
        sound = false;
    }

    /** true when frames are coming in (Windows, helper running) */
    public static boolean live() {
        return System.currentTimeMillis() - lastFrame < 1500 && process != null && process.isAlive();
    }
}
