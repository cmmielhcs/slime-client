/* Slime Client – 2.39.2: frame-exact video export. The clip's frames are encoded with WebCodecs (VP9, Opus) at the
   timestamps they belong to and written into a WebM file here – no real-time screen recording any more, so a slow PC
   (or a launcher in the background) can no longer stretch the video into slow motion while the sound runs on.
   2.39.3: also MP4 (H.264 on the graphics card + AAC) – much faster than VP9 on the CPU, and WhatsApp / TikTok /
   Instagram take it as it is.
   window.ClipVideo.encode({ format: 'mp4'|'webm', width, height, fps, frames, draw(i, g), audio: AudioBuffer|null, rate,
   bps, onProgress }) → { data: Uint8Array, ext: 'mp4'|'webm' } – or null when this Chromium cannot encode (the caller
   falls back to the old recorder). 'mp4' falls back to WebM when H.264 / AAC are missing. */
(() => {
  // ------------------------------------------------------------------ EBML
  const te = new TextEncoder();
  const idBytes = (id) => { const b = []; for (let v = id; v > 0; v = Math.floor(v / 256)) b.unshift(v & 255); return b; };
  const uintBytes = (v) => { const b = []; do { b.unshift(v % 256); v = Math.floor(v / 256); } while (v > 0); return b; };
  // sizes as 8-byte vints: simple, and every element can be written in one go
  const sizeBytes = (n) => { const b = [0x01]; for (let k = 6; k >= 0; k--) b.push(Math.floor(n / 2 ** (8 * k)) & 255); return b; };
  const cat = (parts) => {
    let n = 0;
    for (const p of parts) n += p.length;
    const out = new Uint8Array(n);
    let o = 0;
    for (const p of parts) { out.set(p, o); o += p.length; }
    return out;
  };
  const el = (id, body) => cat([Uint8Array.from(idBytes(id)), Uint8Array.from(sizeBytes(body.length)), body]);
  const elU = (id, v) => el(id, Uint8Array.from(uintBytes(v)));
  const elS = (id, s) => el(id, te.encode(s));
  const elF = (id, v) => { const b = new Uint8Array(8); new DataView(b.buffer).setFloat64(0, v); return el(id, b); };
  const elM = (id, kids) => el(id, cat(kids));

  /** chunks: [{ track: 1|2, ms, key, data: Uint8Array }] → a WebM file with Cues (seekable, with a duration). */
  function mux({ width, height, durationMs, audio, video = { codec: 'V_VP9' } }) {
    return (chunks) => {
      const head = elM(0x1A45DFA3, [elU(0x4286, 1), elU(0x42F7, 1), elU(0x42F2, 4), elU(0x42F3, 8), elS(0x4282, 'webm'), elU(0x4287, 4), elU(0x4285, 2)]);
      const info = elM(0x1549A966, [elU(0x2AD7B1, 1000000), elS(0x4D80, 'Slime Client'), elS(0x5741, 'Slime Client'), elF(0x4489, durationMs)]);
      const tracks = [elM(0xAE, [elU(0xD7, 1), elU(0x73C5, 1), elU(0x83, 1), elS(0x86, video.codec), elM(0xE0, [elU(0xB0, width), elU(0xBA, height)])])];
      if (audio) {
        tracks.push(elM(0xAE, [elU(0xD7, 2), elU(0x73C5, 2), elU(0x83, 2), elS(0x86, 'A_OPUS'), el(0x63A2, audio.head),
          elU(0x56AA, Math.round((audio.preSkip / 48000) * 1e9)), elU(0x56BB, 80000000), elM(0xE1, [elF(0xB5, 48000), elU(0x9F, audio.channels)])]));
      }
      const trackEl = elM(0x1654AE6B, tracks);
      chunks.sort((a, b) => a.ms - b.ms || a.track - b.track);
      const clusters = [], cues = [];
      let pos = info.length + trackEl.length, cur = null;
      const flush = () => {
        if (!cur) return;
        const c = elM(0x1F43B675, [elU(0xE7, cur.t), ...cur.blocks]);
        if (cur.key) cues.push(elM(0xBB, [elU(0xB3, cur.t), elM(0xB7, [elU(0xF7, 1), elU(0xF1, pos)])]));
        clusters.push(c);
        pos += c.length;
        cur = null;
      };
      for (const ch of chunks) {
        const ms = Math.max(0, Math.round(ch.ms));
        // a new cluster at every video key frame (that is where a player can jump to) and at least every 30 s
        if (!cur || (ch.track === 1 && ch.key && ms > cur.t) || ms - cur.t > 30000) {
          flush();
          cur = { t: ms, blocks: [], key: ch.track === 1 && ch.key };
        }
        const rel = ms - cur.t;
        const b = new Uint8Array(4 + ch.data.length);
        b[0] = 0x80 | ch.track; b[1] = (rel >> 8) & 255; b[2] = rel & 255; b[3] = ch.key || ch.track === 2 ? 0x80 : 0;
        b.set(ch.data, 4);
        cur.blocks.push(el(0xA3, b));
      }
      flush();
      const segment = elM(0x18538067, [info, trackEl, ...clusters, elM(0x1C53BB6B, cues)]);
      return cat([head, segment]);
    };
  }

  // ------------------------------------------------------------------ MP4 (moov first, so it starts playing at once)
  const u8 = (n) => [n & 255];
  const u16 = (n) => [(n >> 8) & 255, n & 255];
  const u32 = (n) => [(n >>> 24) & 255, (n >>> 16) & 255, (n >>> 8) & 255, n & 255];
  const str4 = (s) => [...s].map((c) => c.charCodeAt(0));
  const box = (type, ...parts) => {
    const body = cat(parts.map((p) => (p instanceof Uint8Array ? p : Uint8Array.from(p))));
    return cat([Uint8Array.from([...u32(body.length + 8), ...str4(type)]), body]);
  };
  const full = (type, version, flags, ...parts) => box(type, [version, (flags >> 16) & 255, (flags >> 8) & 255, flags & 255], ...parts);
  const MATRIX = [0x00010000, 0, 0, 0, 0x00010000, 0, 0, 0, 0x40000000].flatMap(u32);
  const zeros = (n) => new Array(n).fill(0);

  function mp4({ width, height, video, audio }) {
    // video: { samples: [{ ts (µs), key, data }], avcC }   audio: { samples: [{ ts, data }], asc, channels } | null
    const VTS = 90000;
    const vs = video.samples.sort((a, b) => a.ts - b.ts);
    const frameUs = vs.length > 1 ? (vs[vs.length - 1].ts - vs[0].ts) / (vs.length - 1) : 33333;
    const vt = vs.map((x) => Math.round((x.ts * VTS) / 1e6));
    const vDur = vs.map((x, i) => (i + 1 < vs.length ? vt[i + 1] - vt[i] : Math.round((frameUs * VTS) / 1e6)));
    const as = audio ? audio.samples.sort((a, b) => a.ts - b.ts) : [];
    const durMs = Math.round(((vt[vt.length - 1] || 0) + vDur[vDur.length - 1]) / 90);
    const stts = (durs) => {
      const runs = [];
      for (const d of durs) { const r = runs[runs.length - 1]; if (r && r[1] === d) r[0]++; else runs.push([1, d]); }
      return full('stts', 0, 0, u32(runs.length), runs.flatMap(([c, d]) => [...u32(c), ...u32(d)]));
    };
    const stbl = (entry, durs, sizes, offsets, sync) => box('stbl',
      full('stsd', 0, 0, u32(1), entry), stts(durs),
      ...(sync ? [full('stss', 0, 0, u32(sync.length), sync.flatMap(u32))] : []),
      full('stsc', 0, 0, u32(1), u32(1), u32(1), u32(1)),
      full('stsz', 0, 0, u32(0), u32(sizes.length), sizes.flatMap(u32)),
      full('stco', 0, 0, u32(offsets.length), offsets.flatMap(u32)));
    const dinf = box('dinf', full('dref', 0, 0, u32(1), full('url ', 0, 1)));
    const trak = (id, kind, ts, dur, w, h, minfHead, table) => box('trak',
      full('tkhd', 0, 3, u32(0), u32(0), u32(id), u32(0), u32(durMs), zeros(8), u16(0), u16(0), u16(kind === 'soun' ? 0x0100 : 0), u16(0), MATRIX, u32(w << 16), u32(h << 16)),
      box('mdia',
        full('mdhd', 0, 0, u32(0), u32(0), u32(ts), u32(dur), u16(0x55c4), u16(0)),
        full('hdlr', 0, 0, u32(0), str4(kind), zeros(12), [...te.encode(kind === 'vide' ? 'VideoHandler' : 'SoundHandler'), 0]),
        box('minf', minfHead, dinf, table)));
    const avc1 = box('avc1', zeros(6), u16(1), zeros(16), u16(width), u16(height), u32(0x00480000), u32(0x00480000), u32(0), u16(1), zeros(32), u16(0x18), u16(0xffff), box('avcC', video.avcC));
    let mp4a = null;
    if (audio) {
      const asc = audio.asc;
      const dsi = [5, asc.length, ...asc];
      const dcd = [4, 13 + dsi.length, 0x40, 0x15, 0, 0, 0, ...u32(128000), ...u32(128000), ...dsi];
      const esd = [3, 3 + dcd.length + 3, ...u16(0), 0, ...dcd, 6, 1, 2];
      mp4a = box('mp4a', zeros(6), u16(1), zeros(8), u16(audio.channels), u16(16), u16(0), u16(0), u32(48000 << 16), full('esds', 0, 0, esd));
    }
    const build = (vOff, aOff) => box('moov',
      full('mvhd', 0, 0, u32(0), u32(0), u32(1000), u32(durMs), u32(0x00010000), u16(0x0100), zeros(10), MATRIX, zeros(24), u32(audio ? 3 : 2)),
      trak(1, 'vide', VTS, vDur.reduce((a, b) => a + b, 0), width, height, full('vmhd', 0, 1, zeros(8)),
        stbl(avc1, vDur, vs.map((x) => x.data.length), vOff, vs.map((x, i) => (x.key ? i + 1 : 0)).filter(Boolean))),
      ...(audio ? [trak(2, 'soun', 48000, as.length * 1024, 0, 0, full('smhd', 0, 0, zeros(4)),
        stbl(mp4a, as.map(() => 1024), as.map((x) => x.data.length), aOff, null))] : []));
    const ftyp = box('ftyp', str4('isom'), u32(0x200), str4('isom'), str4('iso2'), str4('avc1'), str4('mp41'));
    // the sizes don't depend on the offsets: build once to measure, then with the real ones
    const moovSize = build(vs.map(() => 0), as.map(() => 0)).length;
    let pos = ftyp.length + moovSize + 8;
    // video and sound interleaved about every half second (players read it in one pass)
    const order = [...vs.map((x) => ({ x, v: true })), ...as.map((x) => ({ x, v: false }))].sort((a, b) => a.x.ts - b.x.ts || (a.v ? -1 : 1));
    const vOff = [], aOff = [];
    for (const o of order) { (o.v ? vOff : aOff).push(pos); pos += o.x.data.length; }
    const moov = build(vOff, aOff);
    const mdatLen = order.reduce((n, o) => n + o.x.data.length, 0);
    return cat([ftyp, moov, Uint8Array.from([...u32(mdatLen + 8), ...str4('mdat')]), ...order.map((o) => o.x.data)]);
  }

  // ------------------------------------------------------------------ encoding
  const VP = [['vp09.00.41.08', 'V_VP9'], ['vp09.00.40.08', 'V_VP9'], ['vp8', 'V_VP8']];
  const AVC = [['avc1.64002a', 'avc'], ['avc1.640028', 'avc'], ['avc1.4d002a', 'avc'], ['avc1.42002a', 'avc']];
  async function pickVideo(list, width, height, bps) {
    if (typeof VideoEncoder === 'undefined') return null;
    // the graphics card first (fast), then the CPU. Note: asking with `framerate` made Chromium say "no" to the
    // RX 6600's hardware H.264 encoder – it is left out.
    for (const hw of ['prefer-hardware', 'no-preference']) {
      for (const [codec, id] of list) {
        const cfg = { codec, width, height, bitrate: bps, hardwareAcceleration: hw };
        if (id === 'avc') cfg.avc = { format: 'avc' };
        else cfg.latencyMode = 'realtime';
        try { if ((await VideoEncoder.isConfigSupported(cfg)).supported) return { cfg, id, hw: hw === 'prefer-hardware' }; } catch {}
      }
    }
    return null;
  }
  async function audioOk(codec, channels) {
    if (typeof AudioEncoder === 'undefined') return false;
    try { return (await AudioEncoder.isConfigSupported({ codec, sampleRate: 48000, numberOfChannels: channels, bitrate: 128000 })).supported; } catch { return false; }
  }

  const QUEUE = 24;
  // 2.39.3: the launcher's own animations (backgrounds, home scenes, the editor preview – all requestAnimationFrame loops)
  // made the export about 4x slower. They wait while a video is made and go on right after.
  async function encode(opts) {
    const raf = window.requestAnimationFrame, caf = window.cancelAnimationFrame, held = new Map();
    let next = 1e9; // ids that never clash with real ones; a loop that cancels its frame meanwhile stays cancelled
    window.requestAnimationFrame = (cb) => { held.set(++next, cb); return next; };
    window.cancelAnimationFrame = (id) => (held.has(id) ? held.delete(id) : caf(id));
    try { return await encodeNow(opts); } finally {
      window.requestAnimationFrame = raf;
      window.cancelAnimationFrame = caf;
      for (const cb of held.values()) raf(cb);
    }
  }
  async function encodeNow({ format = 'webm', width, height, fps, frames, draw, audio, rate = 1, bps = 8e6, onProgress }) {
    const channels = audio ? Math.min(2, audio.numberOfChannels) : 0;
    let asMp4 = format === 'mp4' && (!audio || (await audioOk('mp4a.40.2', channels)));
    let v = asMp4 ? await pickVideo(AVC, width, height, bps) : null;
    if (!v) { asMp4 = false; v = await pickVideo(VP, width, height, bps); }
    if (!v) return null;
    const vSamples = [];
    let avcC = null, failed = null;
    const venc = new VideoEncoder({
      output: (c, meta) => {
        if (meta && meta.decoderConfig && meta.decoderConfig.description && !avcC) avcC = new Uint8Array(meta.decoderConfig.description.buffer ? meta.decoderConfig.description.buffer.slice(meta.decoderConfig.description.byteOffset || 0, (meta.decoderConfig.description.byteOffset || 0) + meta.decoderConfig.description.byteLength) : meta.decoderConfig.description);
        const d = new Uint8Array(c.byteLength); c.copyTo(d);
        vSamples.push({ ts: c.timestamp, key: c.type === 'key', data: d });
      },
      error: (e) => { failed = e; },
    });
    // the graphics card's H.264 encoder (AMD at least) makes about twice the asked bit rate – ask for half
    if (asMp4 && v.hw) v.cfg.bitrate = Math.round(bps / 2);
    venc.configure(v.cfg);
    // a normal canvas: it uses the launcher's loaded fonts for the clip texts
    const cv = document.createElement('canvas');
    cv.width = width; cv.height = height;
    const g = cv.getContext('2d');
    const keyEvery = Math.max(1, Math.round(fps * 2));
    let shown = 0;
    for (let n = 0; n < frames; n++) {
      if (failed) throw failed;
      await draw(n, g); // may be async (frames read from disk one by one)
      const f = new VideoFrame(cv, { timestamp: Math.round((n * 1e6) / fps), duration: Math.round(1e6 / fps) });
      venc.encode(f, { keyFrame: n % keyEvery === 0 });
      f.close();
      // the bar moves ~10 times a second, not after every frame (each change makes the page draw again)
      const now = performance.now();
      if (onProgress && (now - shown > 100 || n === frames - 1)) { shown = now; onProgress(((n + 1) / frames) * (audio ? 0.92 : 1)); }
      // don't let the encoder queue grow without bound, and keep the window responsive
      while (venc.encodeQueueSize > QUEUE) await new Promise((r) => (venc.ondequeue = r));
      if (n % 30 === 29) await new Promise((r) => setTimeout(r, 0));
    }
    await venc.flush();
    venc.close();
    if (failed) throw failed;
    if (asMp4 && !avcC) throw new Error('The H.264 encoder gave no stream header.');

    const durationMs = (frames * 1000) / fps;
    let aud = null;
    const aCodec = asMp4 ? 'mp4a.40.2' : 'opus';
    if (audio && (await audioOk(aCodec, channels))) {
      // the sound at the clip's speed (like playbackRate: faster and higher), resampled to 48 kHz
      const len = Math.max(0, Math.floor((durationMs / 1000) * 48000));
      const step = (audio.sampleRate / 48000) * rate, src = [...Array(channels)].map((_, ch) => audio.getChannelData(ch));
      let head = null;
      const aSamples = [];
      const aenc = new AudioEncoder({
        output: (c, meta) => {
          if (!head && meta && meta.decoderConfig && meta.decoderConfig.description) head = new Uint8Array(meta.decoderConfig.description.buffer ? meta.decoderConfig.description.buffer.slice(meta.decoderConfig.description.byteOffset || 0, (meta.decoderConfig.description.byteOffset || 0) + meta.decoderConfig.description.byteLength) : meta.decoderConfig.description);
          const d = new Uint8Array(c.byteLength); c.copyTo(d);
          aSamples.push({ ts: c.timestamp, data: d });
        },
        error: (e) => { failed = e; },
      });
      aenc.configure({ codec: aCodec, sampleRate: 48000, numberOfChannels: channels, bitrate: 128000 });
      const N = asMp4 ? 1024 : 960;
      for (let s = 0; s < len; s += N) {
        const n = Math.min(N, len - s), buf = new Float32Array(n * channels);
        for (let ch = 0; ch < channels; ch++) {
          const data = src[ch];
          for (let k = 0; k < n; k++) {
            const x = (audio.startAt || 0) * audio.sampleRate + (s + k) * step, i = Math.floor(x), fr = x - i;
            const a = data[i] || 0, b = data[i + 1] || 0;
            buf[ch * n + k] = a + (b - a) * fr;
          }
        }
        const ad = new AudioData({ format: 'f32-planar', sampleRate: 48000, numberOfFrames: n, numberOfChannels: channels, timestamp: Math.round((s * 1e6) / 48000), data: buf });
        aenc.encode(ad);
        ad.close();
      }
      await aenc.flush();
      aenc.close();
      if (failed) throw failed;
      if (asMp4) {
        // AAC: the AudioSpecificConfig (AAC-LC, 48 kHz) – the encoder's own, or the standard two bytes
        const asc = head && head.length >= 2 && head.length < 64 ? [...head] : [0x11, channels === 1 ? 0x88 : 0x90];
        aud = { samples: aSamples, asc, channels };
      } else {
        // the Opus header (WebM's CodecPrivate): the encoder's own, or a standard one
        let preSkip = 312;
        if (head && head.length >= 19 && String.fromCharCode(...head.subarray(0, 8)) === 'OpusHead') preSkip = head[10] | (head[11] << 8);
        else {
          head = new Uint8Array(19);
          head.set(te.encode('OpusHead'));
          head[8] = 1; head[9] = channels; head[10] = preSkip & 255; head[11] = preSkip >> 8;
          new DataView(head.buffer).setUint32(12, 48000, true);
        }
        aud = { head, preSkip, channels, samples: aSamples };
      }
    }
    onProgress && onProgress(1);
    if (asMp4) return { data: mp4({ width, height, video: { samples: vSamples, avcC }, audio: aud }), ext: 'mp4', hw: v.hw };
    const chunks = vSamples.map((x) => ({ track: 1, ms: x.ts / 1000, key: x.key, data: x.data }));
    if (aud) for (const x of aud.samples) chunks.push({ track: 2, ms: x.ts / 1000, key: true, data: x.data });
    return { data: mux({ width, height, durationMs, audio: aud, video: { codec: v.id } })(chunks), ext: 'webm', hw: v.hw };
  }

  /** 2.39.3: a clip's frames read a few ahead of the encoder and decoded off the main thread – never all at once
   * (a clip is thousands of pictures; drawing not-yet-decoded JPEGs made the export crawl). get(i) → image or null */
  function frames(urls, ahead = 10) {
    const cache = new Map();
    const load = (i) => {
      if (!cache.has(i)) cache.set(i, new Promise((res) => { const im = new Image(); im.decoding = 'async'; im.onload = () => im.decode().then(() => res(im), () => res(im)); im.onerror = () => res(null); im.src = urls[i]; }));
      return cache.get(i);
    };
    let last = null;
    return async (i) => {
      i = Math.max(0, Math.min(urls.length - 1, i));
      for (let k = 1; k <= ahead && i + k < urls.length; k++) load(i + k);
      const im = (await load(i)) || last;
      for (const key of cache.keys()) if (key < i) cache.delete(key);
      if (im) last = im;
      return im;
    };
  }

  window.ClipVideo = { encode, frames };
})();
