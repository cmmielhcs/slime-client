package net.slimeclient.lyrics;

import net.slimeclient.SlimeClient;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * What Spotify (or any other player) is playing right now, from Windows' media controls – the same info the media
 * keys overlay shows, so no Spotify login is needed. A small PowerShell helper reads it twice a second.
 */
public final class MediaSession {
    private MediaSession() {}

    public record Track(String title, String artist, long durationMs, String app) {}

    private static volatile Track track;
    private static volatile long positionMs, positionAt;
    private static volatile boolean playing, faked;
    private static Process process;
    private static Thread reader;
    private static boolean hooked;
    private static Path cover;

    private static final String SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'SilentlyContinue'",
            "$utf8 = New-Object System.IO.StreamWriter([Console]::OpenStandardOutput(), (New-Object System.Text.UTF8Encoding($false))); $utf8.AutoFlush = $true; [Console]::SetOut($utf8)",
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
            "$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
            "function Await($op, [Type]$t) { $task = $asTask.MakeGenericMethod($t).Invoke($null, @($op)); $task.Wait(-1) | Out-Null; $task.Result }",
            "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null",
            "$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])",
            "$parent = [int]$args[0]",
            "$art = $args[1]; $artKey = $null",
            "[Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime] | Out-Null",
            "while ($true) {",
            "  if ($parent -and -not (Get-Process -Id $parent -ErrorAction SilentlyContinue)) { exit }",
            "  $s = $null",
            "  foreach ($x in $mgr.GetSessions()) { if ($x.SourceAppUserModelId -like '*Spotify*') { $s = $x } }",
            "  if (-not $s) { $s = $mgr.GetCurrentSession() }",
            "  if ($s) {",
            "    $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])",
            "    $key = $p.Title + $p.Artist",
            "    if ($key -ne $artKey -and $p.Thumbnail) {",
            "      $artKey = $key",
            "      try {",
            "        $rs = Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])",
            "        $in = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [type[]]@([Windows.Storage.Streams.IInputStream])).Invoke($null, @($rs))",
            "        $fs = [System.IO.File]::Create($art); $in.CopyTo($fs); $fs.Close(); $in.Close()",
            "        [Console]::Out.WriteLine('A')",
            "      } catch {}",
            "    }",
            "    $tl = $s.GetTimelineProperties(); $pb = $s.GetPlaybackInfo()",
            "    $pos = $tl.Position.TotalMilliseconds",
            "    if ($pb.PlaybackStatus -eq 'Playing') { $pos += ([DateTimeOffset]::Now - $tl.LastUpdatedTime).TotalMilliseconds }",
            "    [Console]::Out.WriteLine(('T' + [char]9 + $p.Title + [char]9 + $p.Artist + [char]9 + [long]$pos + [char]9 + [long]$tl.EndTime.TotalMilliseconds + [char]9 + $pb.PlaybackStatus + [char]9 + $s.SourceAppUserModelId))",
            "  } else { [Console]::Out.WriteLine('N') }",
            "  [Console]::Out.Flush()",
            "  Start-Sleep -Milliseconds 500",
            "}");

    /** Starts watching (Windows only); does nothing if already running. */
    public static synchronized void start() {
        if (process != null && process.isAlive()) return;
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        try {
            Path script = Files.createTempFile("slime-media", ".ps1");
            Files.writeString(script, SCRIPT, StandardCharsets.UTF_8);
            script.toFile().deleteOnExit();
            cover = Files.createTempFile("slime-cover", ".img");
            cover.toFile().deleteOnExit();
            process = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
                    String.valueOf(ProcessHandle.current().pid()), cover.toString())
                    .redirectErrorStream(true).start();
            Process p = process;
            reader = new Thread(() -> read(p), "Slime media watcher");
            reader.setDaemon(true);
            reader.start();
            // the helper also quits by itself once Minecraft is gone (it checks the game's process id)
            if (!hooked) {
                hooked = true;
                Runtime.getRuntime().addShutdownHook(new Thread(MediaSession::stop, "Slime media watcher stop"));
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not watch the media player", e);
        }
    }

    public static synchronized void stop() {
        if (process != null) process.destroy();
        process = null;
        track = null;
    }

    private static void read(Process p) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                if (faked) continue;
                if (line.equals("A")) {
                    LyricsTextures.loadCover(cover);
                    continue;
                }
                if (line.equals("N")) {
                    track = null;
                    continue;
                }
                if (!line.startsWith("T\t")) continue;
                String[] f = line.split("\t", -1);
                if (f.length < 7 || f[1].isBlank()) continue;
                Track t = new Track(f[1], f[2], parse(f[4]), f[6]);
                boolean changed = !t.equals(track), nowPlaying = "Playing".equals(f[5]);
                if (changed) track = t;
                long reported = parse(f[3]), now = System.currentTimeMillis(), local = position();
                // Windows' report of Spotify's position wobbles by a few hundred ms from report to report; taking each
                // one as it comes made the lyrics hurry and drag. So the clock runs on by itself and is only nudged
                // toward the reports – a big difference (a seek, a new song, play/pause) still jumps at once.
                long err = reported - local;
                if (changed || nowPlaying != playing || !nowPlaying || Math.abs(err) > 1200) positionMs = reported;
                else positionMs = local + err / 6;
                positionAt = now;
                playing = nowPlaying;
            }
        } catch (Exception ignored) {
            // the helper was stopped
        }
    }

    private static long parse(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    public static Track track() {
        return track;
    }

    public static boolean playing() {
        return playing;
    }

    /** Playback position now, moving on smoothly between the helper's reports. */
    public static long position() {
        return positionMs + (playing ? System.currentTimeMillis() - positionAt : 0);
    }

    /** For tests and previews: pretend this track is playing from {@code startMs}. */
    public static void fake(Track t, long startMs) {
        faked = true;
        track = t;
        positionMs = startMs;
        positionAt = System.currentTimeMillis();
        playing = true;
    }
}
