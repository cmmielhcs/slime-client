/* Slime Client – 2.36: what Spotify (or any other player) plays right now, for the Interactive backgrounds' "Cover Beat".
   Read from Windows' media controls (the same info the media keys overlay shows), like the in-game song nametag –
   no Spotify login. A small PowerShell helper reports twice a second; it runs only while such a background is on. */
const { spawn } = require('child_process');
const fs = require('fs');
const os = require('os');
const path = require('path');

const SCRIPT = [
  "$ErrorActionPreference = 'SilentlyContinue'",
  '$utf8 = New-Object System.IO.StreamWriter([Console]::OpenStandardOutput(), (New-Object System.Text.UTF8Encoding($false))); $utf8.AutoFlush = $true; [Console]::SetOut($utf8)',
  'Add-Type -AssemblyName System.Runtime.WindowsRuntime',
  "$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
  'function Await($op, [Type]$t) { $task = $asTask.MakeGenericMethod($t).Invoke($null, @($op)); $task.Wait(-1) | Out-Null; $task.Result }',
  '[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null',
  '$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])',
  '$parent = [int]$args[0]',
  '$art = $args[1]; $artKey = $null',
  '[Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime] | Out-Null',
  'while ($true) {',
  '  if ($parent -and -not (Get-Process -Id $parent -ErrorAction SilentlyContinue)) { exit }',
  '  $s = $null',
  "  foreach ($x in $mgr.GetSessions()) { if ($x.SourceAppUserModelId -like '*Spotify*') { $s = $x } }",
  '  if (-not $s) { $s = $mgr.GetCurrentSession() }',
  '  if ($s) {',
  '    $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])',
  '    $key = $p.Title + $p.Artist',
  // Spotify often sends the new title first and the new cover a moment later – read the cover again 0, 1, 2 and 4 s after a change
  '    if ($key -ne $artKey) { $artKey = $key; $artTick = 0 }',
  '    if (($artTick -eq 0 -or $artTick -eq 2 -or $artTick -eq 4 -or $artTick -eq 8) -and $p.Thumbnail) {',
  '      try {',
  '        $rs = Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])',
  "        $in = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [type[]]@([Windows.Storage.Streams.IInputStream])).Invoke($null, @($rs))",
  '        $fs = [System.IO.File]::Create($art); $in.CopyTo($fs); $fs.Close(); $in.Close()',
  "        [Console]::Out.WriteLine('A')",
  '      } catch {}',
  '    }',
  '    $artTick++',
  '    $pb = $s.GetPlaybackInfo()',
  "    [Console]::Out.WriteLine(('T' + [char]9 + $p.Title + [char]9 + $p.Artist + [char]9 + $pb.PlaybackStatus + [char]9 + $s.SourceAppUserModelId))",
  "  } else { [Console]::Out.WriteLine('N') }",
  '  [Console]::Out.Flush()',
  '  Start-Sleep -Milliseconds 500',
  '}',
].join('\n');

let proc = null, send = () => {}, track = null, cover = null, coverFile = null;

function emit() {
  send(track ? { ...track, cover } : null);
}

/** true if the cover really changed (it is read a few times after each new song) */
function readCover() {
  try {
    const b = fs.readFileSync(coverFile);
    if (!b.length) return false;
    const png = b[0] === 0x89 && b[1] === 0x50;
    const next = `data:image/${png ? 'png' : 'jpeg'};base64,${b.toString('base64')}`;
    if (next === cover) return false;
    cover = next;
    return true;
  } catch { return false; }
}
let noCover = null;

function start(sender) {
  send = sender;
  if (proc || process.platform !== 'win32') { emit(); return; }
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'slime-np-'));
  const script = path.join(dir, 'np.ps1');
  coverFile = path.join(dir, 'cover.img');
  fs.writeFileSync(script, SCRIPT, 'utf8');
  proc = spawn('powershell.exe', ['-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', '-File', script, String(process.pid), coverFile], { windowsHide: true });
  let buf = '';
  proc.stdout.on('data', (d) => {
    buf += d.toString('utf8');
    let i;
    while ((i = buf.indexOf('\n')) >= 0) {
      const line = buf.slice(0, i).replace(/\r$/, '');
      buf = buf.slice(i + 1);
      if (line === 'A') { clearTimeout(noCover); if (readCover()) emit(); continue; }
      if (line === 'N') { if (track) { track = null; emit(); } continue; }
      if (!line.startsWith('T\t')) continue;
      const f = line.split('\t');
      if (f.length < 5 || !f[1].trim()) continue;
      const t = { title: f[1], artist: f[2], playing: f[3] === 'Playing', app: f[4] };
      const changed = !track || t.title !== track.title || t.artist !== track.artist || t.playing !== track.playing;
      // a new song: its cover follows ('A'); if none comes, show no (old) cover
      if (track && (t.title !== track.title || t.artist !== track.artist)) { clearTimeout(noCover); noCover = setTimeout(() => { cover = null; emit(); }, 5000); }
      track = t;
      if (changed) emit();
    }
  });
  proc.on('exit', () => {
    proc = null;
    try { fs.rmSync(dir, { recursive: true, force: true }); } catch {}
  });
}

function stop() {
  clearTimeout(noCover);
  if (proc) { try { proc.kill(); } catch {} }
  proc = null; track = null; cover = null;
}

module.exports = { start, stop };
