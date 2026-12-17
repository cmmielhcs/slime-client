// Slime Client 2.37 – the game's own sound for Clips. Windows' process loopback (Windows 10 2004 and newer) hears only
// what one process plays – Minecraft, given by its process id – and nothing else on the PC (no Discord, no music app).
// The sound goes as raw 48 kHz 16-bit stereo to stdout, straight into the game's clip ring buffer; it is never saved
// unless a clip is. It stops when the game closes (stdin closes).
using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;

[StructLayout(LayoutKind.Sequential)]
struct SlimeActivationParams { public int ActivationType; public int TargetProcessId; public int ProcessLoopbackMode; }

[StructLayout(LayoutKind.Sequential)]
struct SlimeBlobVariant { public ushort vt; public ushort r1, r2, r3; public uint cbSize; public IntPtr pBlobData; }

[ComImport, Guid("41D949AB-9862-444A-80F6-C261334DA5EB"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeActivateHandler { void ActivateCompleted(ISlimeActivateOperation op); }

[ComImport, Guid("72A22D78-CDE4-431D-B8CC-843A71199B6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeActivateOperation { void GetActivateResult(out int hr, [MarshalAs(UnmanagedType.IUnknown)] out object iface); }

[ComImport, Guid("94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeAgile {}

[ComImport, Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeClipClient {
  [PreserveSig] int Initialize(int shareMode, int flags, long bufferDuration, long period, IntPtr format, IntPtr session);
  [PreserveSig] int GetBufferSize(out uint frames);
  [PreserveSig] int GetStreamLatency(out long latency);
  [PreserveSig] int GetCurrentPadding(out uint padding);
  [PreserveSig] int IsFormatSupported(int mode, IntPtr format, out IntPtr closest);
  [PreserveSig] int GetMixFormat(out IntPtr format);
  [PreserveSig] int GetDevicePeriod(out long def, out long min);
  [PreserveSig] int Start();
  [PreserveSig] int Stop();
  [PreserveSig] int Reset();
  [PreserveSig] int SetEventHandle(IntPtr h);
  [PreserveSig] int GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object o);
}

[ComImport, Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISlimeClipCapture {
  [PreserveSig] int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong pos, out ulong qpc);
  [PreserveSig] int ReleaseBuffer(uint frames);
  [PreserveSig] int GetNextPacketSize(out uint frames);
}

class SlimeClipHandler : ISlimeActivateHandler, ISlimeAgile {
  public readonly ManualResetEvent Done = new ManualResetEvent(false);
  public int Hr;
  public object Client;
  public void ActivateCompleted(ISlimeActivateOperation op) {
    try { op.GetActivateResult(out Hr, out Client); } catch (Exception e) { Hr = Marshal.GetHRForException(e); }
    Done.Set();
  }
}

public static class SlimeClipSound {
  [DllImport("Mmdevapi.dll", ExactSpelling = true, PreserveSig = false)]
  static extern void ActivateAudioInterfaceAsync([MarshalAs(UnmanagedType.LPWStr)] string path, [MarshalAs(UnmanagedType.LPStruct)] Guid riid,
    IntPtr activationParams, ISlimeActivateHandler handler, out ISlimeActivateOperation op);

  static int exitCode = 0;

  public static int Run(int pid) {
    // the game closed (or stopped wanting sound): stdin ends
    Thread watch = new Thread(() => { try { Console.OpenStandardInput().Read(new byte[1], 0, 1); } catch {} Environment.Exit(0); });
    watch.IsBackground = true;
    watch.Start();
    Thread t = new Thread(() => Capture(pid));
    t.SetApartmentState(ApartmentState.MTA);
    t.Start();
    t.Join();
    return exitCode;
  }

  static void Fail(string msg) { Console.Error.WriteLine("E " + msg); Console.Error.Flush(); exitCode = 1; }

  static void Capture(int pid) {
    SlimeActivationParams ap = new SlimeActivationParams { ActivationType = 1, TargetProcessId = pid, ProcessLoopbackMode = 0 };
    IntPtr apPtr = Marshal.AllocHGlobal(Marshal.SizeOf(typeof(SlimeActivationParams)));
    Marshal.StructureToPtr(ap, apPtr, false);
    SlimeBlobVariant pv = new SlimeBlobVariant { vt = 65, cbSize = (uint)Marshal.SizeOf(typeof(SlimeActivationParams)), pBlobData = apPtr };
    IntPtr pvPtr = Marshal.AllocHGlobal(Marshal.SizeOf(typeof(SlimeBlobVariant)));
    Marshal.StructureToPtr(pv, pvPtr, false);
    SlimeClipHandler h = new SlimeClipHandler();
    ISlimeActivateOperation op;
    try {
      ActivateAudioInterfaceAsync("VAD\\Process_Loopback", typeof(ISlimeClipClient).GUID, pvPtr, h, out op);
    } catch (Exception e) { Fail("activate " + e.Message); return; }
    if (!h.Done.WaitOne(5000)) { Fail("activate timeout"); return; }
    if (h.Hr != 0 || h.Client == null) { Fail("activate hr 0x" + h.Hr.ToString("x8")); return; }
    ISlimeClipClient client = (ISlimeClipClient)h.Client;

    // 48 kHz, 16 bit, stereo
    IntPtr fmt = Marshal.AllocHGlobal(18);
    Marshal.WriteInt16(fmt, 0, 1);
    Marshal.WriteInt16(fmt, 2, 2);
    Marshal.WriteInt32(fmt, 4, 48000);
    Marshal.WriteInt32(fmt, 8, 48000 * 4);
    Marshal.WriteInt16(fmt, 12, 4);
    Marshal.WriteInt16(fmt, 14, 16);
    Marshal.WriteInt16(fmt, 16, 0);
    const int LOOPBACK = 0x00020000, EVENTCALLBACK = 0x00040000, AUTOCONVERT = unchecked((int)0x80000000), SRC_QUALITY = 0x08000000;
    int hr = client.Initialize(0, LOOPBACK | EVENTCALLBACK | AUTOCONVERT | SRC_QUALITY, 2000000, 0, fmt, IntPtr.Zero);
    if (hr != 0) { Fail("init hr 0x" + hr.ToString("x8")); return; }
    AutoResetEvent ready = new AutoResetEvent(false);
    hr = client.SetEventHandle(ready.SafeWaitHandle.DangerousGetHandle());
    if (hr != 0) { Fail("event hr 0x" + hr.ToString("x8")); return; }
    Guid capId = typeof(ISlimeClipCapture).GUID;
    object capObj;
    hr = client.GetService(ref capId, out capObj);
    if (hr != 0) { Fail("service hr 0x" + hr.ToString("x8")); return; }
    ISlimeClipCapture cap = (ISlimeClipCapture)capObj;
    hr = client.Start();
    if (hr != 0) { Fail("start hr 0x" + hr.ToString("x8")); return; }
    Console.Error.WriteLine("R ok");
    Console.Error.Flush();

    Stream outp = Console.OpenStandardOutput();
    byte[] buf = new byte[48000 * 4];
    while (true) {
      ready.WaitOne(100);
      uint next;
      while (cap.GetNextPacketSize(out next) == 0 && next > 0) {
        IntPtr data; uint frames, flags; ulong pos, qpc;
        if (cap.GetBuffer(out data, out frames, out flags, out pos, out qpc) != 0) break;
        int bytes = (int)Math.Min(frames * 4, (uint)buf.Length);
        if ((flags & 2) != 0) Array.Clear(buf, 0, bytes); // silent
        else Marshal.Copy(data, buf, 0, bytes);
        cap.ReleaseBuffer(frames);
        try { outp.Write(buf, 0, bytes); outp.Flush(); } catch { Environment.Exit(0); }
      }
    }
  }
}
