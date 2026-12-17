/* Slime Client – 2.36: the sound your PC plays, for the Interactive backgrounds (Slime+).
   Chromium's own "system audio" capture goes silent as soon as the launcher has played any sound itself, so a small
   helper listens instead: Windows' WASAPI loopback (what the speakers get), turned right away into 30 frames a second
   of a spectrum (256 bytes, like an AnalyserNode) and a short wave (128 bytes). Nothing is recorded, saved or sent –
   no audio leaves the helper, only those numbers. It runs only while an Interactive background is on. */
const { spawn } = require('child_process');
const fs = require('fs');
const os = require('os');
const path = require('path');

const CS = String.raw`
using System;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

[ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class SlimeMMDeviceEnumerator {}
[Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeDeviceEnumerator {
  int EnumAudioEndpoints(int flow, int mask, out ISlimeDeviceCollection devices);
  int GetDefaultAudioEndpoint(int flow, int role, out ISlimeDevice dev);
}
[Guid("0BD7A1BE-7A1A-44DB-8397-CC5392387B5E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeDeviceCollection {
  int GetCount(out uint count);
  int Item(uint index, out ISlimeDevice dev);
}
[Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeDevice {
  int Activate(ref Guid iid, int ctx, IntPtr p, [MarshalAs(UnmanagedType.IUnknown)] out object o);
}
[Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeAudioClient {
  int Initialize(int shareMode, int flags, long bufferDuration, long period, IntPtr format, IntPtr session);
  int GetBufferSize(out uint frames);
  int GetStreamLatency(out long latency);
  int GetCurrentPadding(out uint padding);
  int IsFormatSupported(int mode, IntPtr format, out IntPtr closest);
  int GetMixFormat(out IntPtr format);
  int GetDevicePeriod(out long def, out long min);
  int Start();
  int Stop();
  int Reset();
  int SetEventHandle(IntPtr h);
  int GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object o);
}
[Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeCaptureClient {
  int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong pos, out ulong qpc);
  int ReleaseBuffer(uint frames);
  int GetNextPacketSize(out uint frames);
}

class SlimeSource {
  public ISlimeAudioClient client; public ISlimeCaptureClient cap;
  public int channels, bits, step, skip;
  public float[] ring = new float[2048]; public int head;
  public DateTime lastData = DateTime.UtcNow;
  public void Push(float v) { ring[head] = v; head = (head + 1) % ring.Length; }
}

public static class SlimeLoop {
  const int N = 1024;
  static double[] smooth = new double[256];

  public static void Run() {
    Thread watch = new Thread(delegate () { try { while (Console.In.Read() >= 0) { } } catch { } Environment.Exit(0); });
    watch.IsBackground = true; watch.Start();
    while (true) {
      try { Capture(); } catch (Exception e) { Console.Out.WriteLine("E " + e.Message.Replace("\n", " ")); }
      Thread.Sleep(1500);
    }
  }

  // every playing device: music may go to any of them (Voicemeeter, a headset, an app set to its own output …)
  static System.Collections.Generic.List<SlimeSource> Open(out uint count) {
    ISlimeDeviceEnumerator en = (ISlimeDeviceEnumerator)new SlimeMMDeviceEnumerator();
    ISlimeDeviceCollection all;
    Check(en.EnumAudioEndpoints(0, 1, out all));
    Check(all.GetCount(out count));
    var list = new System.Collections.Generic.List<SlimeSource>();
    for (uint i = 0; i < count; i++) {
      try {
        ISlimeDevice dev;
        Check(all.Item(i, out dev));
        Guid iidClient = new Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2");
        object o;
        Check(dev.Activate(ref iidClient, 23, IntPtr.Zero, out o));
        SlimeSource s = new SlimeSource();
        s.client = (ISlimeAudioClient)o;
        IntPtr fmt;
        Check(s.client.GetMixFormat(out fmt));
        s.channels = Marshal.ReadInt16(fmt, 2); int rate = Marshal.ReadInt32(fmt, 4); s.bits = Marshal.ReadInt16(fmt, 14);
        s.step = Math.Max(1, rate / 48000); // about 48 kHz, so the bins mean the same everywhere
        Check(s.client.Initialize(0, 0x00020000, 2000000, 0, fmt, IntPtr.Zero));
        Guid iidCapture = new Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317");
        Check(s.client.GetService(ref iidCapture, out o));
        s.cap = (ISlimeCaptureClient)o;
        Check(s.client.Start());
        list.Add(s);
      } catch { }
    }
    return list;
  }

  static void Read(SlimeSource s) {
    uint size;
    Check(s.cap.GetNextPacketSize(out size));
    byte[] b = new byte[4];
    while (size > 0) {
      IntPtr data; uint frames, flags; ulong p1, p2;
      Check(s.cap.GetBuffer(out data, out frames, out flags, out p1, out p2));
      bool silent = (flags & 2) != 0;
      int bytes = s.bits / 8;
      for (int f = 0; f < frames; f++) {
        if (++s.skip < s.step) continue;
        s.skip = 0;
        float v = 0;
        if (!silent && (s.bits == 32 || s.bits == 16)) {
          for (int c = 0; c < s.channels; c++) {
            IntPtr at = data + (f * s.channels + c) * bytes;
            if (s.bits == 32) { Marshal.Copy(at, b, 0, 4); v += BitConverter.ToSingle(b, 0); }
            else v += Marshal.ReadInt16(at) / 32768f;
          }
          v /= s.channels;
        }
        s.Push(v);
      }
      Check(s.cap.ReleaseBuffer(frames));
      Check(s.cap.GetNextPacketSize(out size));
      s.lastData = DateTime.UtcNow;
    }
    // nothing playing: Windows sends no packets at all – that is silence
    if ((DateTime.UtcNow - s.lastData).TotalMilliseconds > 120) { for (int i = 0; i < 1600; i++) s.Push(0); s.lastData = DateTime.UtcNow; }
  }

  static void Capture() {
    uint count;
    var list = Open(out count);
    Console.Out.WriteLine("R " + list.Count + "/" + count);
    DateTime last = DateTime.UtcNow, recheck = DateTime.UtcNow, lastHop = DateTime.UtcNow;
    try {
      while (true) {
        foreach (SlimeSource s in list) Read(s);
        DateTime now = DateTime.UtcNow;
        // the beat is looked for ~90 times a second; the launcher gets a picture 30 times a second
        if ((now - lastHop).TotalMilliseconds >= 11) { lastHop = now; Analyze(list, now); }
        if ((now - last).TotalMilliseconds >= 33) { last = now; Emit(); }
        // a device plugged in or switched on: start over with it
        if ((now - recheck).TotalSeconds >= 5) {
          recheck = now;
          ISlimeDeviceEnumerator en = (ISlimeDeviceEnumerator)new SlimeMMDeviceEnumerator();
          ISlimeDeviceCollection all; uint c2;
          if (en.EnumAudioEndpoints(0, 1, out all) >= 0 && all.GetCount(out c2) >= 0 && c2 != count) return;
        }
        Thread.Sleep(3);
      }
    } finally {
      foreach (SlimeSource s in list) { try { s.client.Stop(); } catch { } }
    }
  }

  static void Check(int hr) { if (hr < 0) throw new Exception("audio 0x" + hr.ToString("X8")); }

  // ---- the analysis: always the loudest device, levels that adapt to how loud your PC plays, and the beat
  static SlimeSource cur;
  static double[] mag = new double[512];
  static double rmsPeak = 1e-4, bassPeak = 1e-9, prevNb, dbTop = -40, level, nb, strength;
  static double[] flux = new double[64]; static int fluxAt;
  static int beats; static bool sound; static DateTime lastBeat = DateTime.MinValue, lastSound = DateTime.MinValue;

  static double Energy(SlimeSource s) {
    double e = 0; int st = (s.head - N + s.ring.Length) % s.ring.Length;
    for (int i = 0; i < N; i += 4) { float v = s.ring[(st + i) % s.ring.Length]; e += v * v; }
    return e;
  }

  static void Analyze(System.Collections.Generic.List<SlimeSource> list, DateTime now) {
    // stay on one device unless another is clearly louder (the same song often plays on two, e.g. Voicemeeter)
    double curE = cur != null && list.Contains(cur) ? Energy(cur) : -1;
    foreach (SlimeSource s in list) { if (s == cur) continue; double e = Energy(s); if (e > curE * 2 + 1e-9) { cur = s; curE = e; } }
    double[] re = new double[N], im = new double[N];
    double rms = 0;
    if (cur != null) {
      int start = (cur.head - N + cur.ring.Length) % cur.ring.Length;
      for (int i = 0; i < N; i++) {
        float v = cur.ring[(start + i) % cur.ring.Length];
        if (i >= N - 512) rms += v * v;
        re[i] = v * (0.5 - 0.5 * Math.Cos(2 * Math.PI * i / (N - 1)));
      }
    }
    rms = Math.Sqrt(rms / 512);
    Fft(re, im);
    for (int k = 0; k < 512; k++) mag[k] = Math.Sqrt(re[k] * re[k] + im[k] * im[k]) / N;
    // sound: above about -70 dB (quiet music still counts, true silence does not)
    bool on = rms > 0.0003;
    if (on) lastSound = now;
    sound = (now - lastSound).TotalMilliseconds < 400;
    rmsPeak = Math.Max(rms, rmsPeak * 0.9993);
    level = sound ? Math.Min(1, rms / rmsPeak) : 0;
    // the kick: 40–140 Hz, measured against its own recent loudest
    double bass = 0;
    for (int k = 1; k <= 3; k++) bass += mag[k] * mag[k];
    bassPeak = Math.Max(bass, bassPeak * 0.9985);
    nb = sound ? Math.Min(1, Math.Sqrt(bass / bassPeak)) : 0; // no gate between quiet kicks (that looked like new beats)
    double f = Math.Max(0, nb - prevNb);
    prevNb = nb;
    double mean = 0, sd = 0;
    for (int i = 0; i < flux.Length; i++) mean += flux[i];
    mean /= flux.Length;
    for (int i = 0; i < flux.Length; i++) sd += (flux[i] - mean) * (flux[i] - mean);
    sd = Math.Sqrt(sd / flux.Length);
    flux[fluxAt] = f; fluxAt = (fluxAt + 1) % flux.Length;
    double gap = (now - lastBeat).TotalMilliseconds;
    if (sound && f > mean + 1.5 * sd && f > 0.07 && nb > 0.4 && gap > 260) {
      beats++; lastBeat = now; strength = Math.Min(1, 0.5 + f * 2);
    }
  }

  static void Emit() {
    StringBuilder sb = new StringBuilder("F ");
    // the spectrum like an AnalyserNode, but 70 dB below the loudest recent bin is 0 – so quiet music fills it too
    double top = -200;
    for (int k = 0; k < 256; k++) {
      smooth[k] = 0.6 * smooth[k] + 0.4 * mag[k];
      double db = 20 * Math.Log10(smooth[k] + 1e-12);
      if (db > top) top = db;
    }
    dbTop = sound ? Math.Max(top, dbTop - 0.25) : dbTop;
    for (int k = 0; k < 256; k++) {
      double db = 20 * Math.Log10(smooth[k] + 1e-12);
      int b = sound ? (int)Math.Round(255 * (db - (dbTop - 70)) / 70) : 0;
      sb.Append(Math.Max(0, Math.Min(255, b)).ToString("x2"));
    }
    sb.Append(' ');
    float[] ring = cur != null ? cur.ring : new float[2048];
    int head = cur != null ? cur.head : 0;
    double gain = sound ? Math.Min(30, 0.35 / Math.Max(rmsPeak, 1e-4)) : 0; // the wave scaled to fill the screen
    for (int i = 0; i < 128; i++) {
      float v = ring[(head - 512 + i * 4 + ring.Length) % ring.Length];
      sb.Append(Math.Max(0, Math.Min(255, (int)Math.Round(128 + v * gain * 128))).ToString("x2"));
    }
    sb.Append(' ').Append(beats).Append(' ').Append(level.ToString("0.000", System.Globalization.CultureInfo.InvariantCulture))
      .Append(' ').Append(nb.ToString("0.000", System.Globalization.CultureInfo.InvariantCulture))
      .Append(' ').Append(sound ? 1 : 0)
      .Append(' ').Append(strength.ToString("0.00", System.Globalization.CultureInfo.InvariantCulture));
    Console.Out.WriteLine(sb.ToString());
  }

  static void Fft(double[] re, double[] im) {
    int n = re.Length;
    for (int i = 1, j = 0; i < n; i++) {
      int bit = n >> 1;
      for (; (j & bit) != 0; bit >>= 1) j ^= bit;
      j ^= bit;
      if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
    }
    for (int len = 2; len <= n; len <<= 1) {
      double ang = -2 * Math.PI / len, wr = Math.Cos(ang), wi = Math.Sin(ang);
      for (int i = 0; i < n; i += len) {
        double cr = 1, ci = 0;
        for (int k = 0; k < len / 2; k++) {
          int a = i + k, b = a + len / 2;
          double xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
          re[b] = re[a] - xr; im[b] = im[a] - xi; re[a] += xr; im[a] += xi;
          double nr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = nr;
        }
      }
    }
  }
}
`;

const PS = [
  "$ErrorActionPreference = 'Stop'",
  '[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)',
  '$code = [System.IO.File]::ReadAllText($args[0])',
  'Add-Type -TypeDefinition $code -Language CSharp',
  '[SlimeLoop]::Run()',
].join('\n');

let proc = null, send = () => {}, dir = null;
const hex = (s) => Buffer.from(s, 'hex');

function start(sender) {
  send = sender;
  if (proc || process.platform !== 'win32') return;
  dir = fs.mkdtempSync(path.join(os.tmpdir(), 'slime-loop-'));
  fs.writeFileSync(path.join(dir, 'loop.cs'), CS, 'utf8');
  fs.writeFileSync(path.join(dir, 'loop.ps1'), PS, 'utf8');
  const p = spawn('powershell.exe', ['-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', '-File', path.join(dir, 'loop.ps1'), path.join(dir, 'loop.cs')], { windowsHide: true, stdio: ['pipe', 'pipe', 'pipe'] });
  proc = p;
  let buf = '';
  p.stdout.on('data', (d) => {
    buf += d.toString('utf8');
    let i, latest = null;
    while ((i = buf.indexOf('\n')) >= 0) {
      const line = buf.slice(0, i).replace(/\r$/, '');
      buf = buf.slice(i + 1);
      if (line.startsWith('F ')) latest = line;
      else if (line.startsWith('E ')) send({ err: line.slice(2) });
      else if (line.startsWith('R ')) send({ ready: true, devices: line.slice(2) });
    }
    // only the newest frame matters
    if (latest) {
      const [, f, w, beats, level, bass, sound, strength] = latest.split(' ');
      send({ freq: hex(f), wave: hex(w || ''), beats: Number(beats) || 0, level: Number(level) || 0, bass: Number(bass) || 0, sound: sound === '1', strength: Number(strength) || 0 });
    }
  });
  p.stderr.on('data', (d) => { const t = d.toString().trim(); if (t) send({ err: t.slice(0, 300) }); });
  p.on('exit', () => {
    if (proc === p) proc = null;
    const d = dir; setTimeout(() => { try { fs.rmSync(d, { recursive: true, force: true }); } catch {} }, 500);
  });
}

function stop() {
  if (!proc) return;
  try { proc.stdin.end(); } catch {}
  const p = proc; proc = null;
  setTimeout(() => { try { p.kill(); } catch {} }, 300);
}

module.exports = { start, stop };
