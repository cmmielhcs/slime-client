/* Slime Client – celebration sounds, synthesized live with the Web Audio API (no sound files).
   window.sfx.show(tier) plays the sound track of a celebration, timed to its animation
   (celebrate.js); window.sfx.stop() fades it out when the show closes. window.sfx.enabled turns it off. */
(function () {
  let ctx = null, master = null, bus = null, verb = null, out = null; // out: the current show's own output
  const sfx = { enabled: true, volume: 0.55 };

  function init(offline) {
    if (ctx && !offline) return true;
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return false;
    ctx = offline || new AC();
    master = ctx.createGain();
    const comp = ctx.createDynamicsCompressor();
    comp.threshold.value = -14; comp.ratio.value = 4; comp.attack.value = 0.004; comp.release.value = 0.25;
    master.connect(comp).connect(ctx.destination);
    // a generated hall: decaying stereo noise as the impulse response
    verb = ctx.createConvolver();
    const len = ctx.sampleRate * 2.8, ir = ctx.createBuffer(2, len, ctx.sampleRate);
    for (let ch = 0; ch < 2; ch++) {
      const d = ir.getChannelData(ch);
      for (let i = 0; i < len; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / len, 3.2);
    }
    verb.buffer = ir;
    const wet = ctx.createGain(); wet.gain.value = 0.32;
    verb.connect(wet).connect(master);
    bus = ctx.createGain();
    bus.connect(master); bus.connect(verb);
    if (!offline) loadRecorded();
    return true;
  }

  const noiseBuf = () => {
    if (noiseBuf.b) return noiseBuf.b;
    const b = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate), d = b.getChannelData(0);
    for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    return (noiseBuf.b = b);
  };

  /** Envelope: quick attack, exponential release. */
  function env(g, t, peak, attack, dur) {
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(Math.max(0.0002, peak), t + attack);
    g.gain.exponentialRampToValueAtTime(0.0001, t + attack + dur);
  }

  /** One oscillator note. {type, gain, attack, dur, to (glide target Hz), detune, pan, out} */
  function tone(t, freq, o = {}) {
    const osc = ctx.createOscillator(), g = ctx.createGain();
    osc.type = o.type || 'sine';
    osc.frequency.setValueAtTime(freq, t);
    if (o.to) osc.frequency.exponentialRampToValueAtTime(o.to, t + (o.glide || o.dur || 0.3));
    if (o.detune) osc.detune.value = o.detune;
    env(g, t, o.gain ?? 0.2, o.attack ?? 0.005, o.dur ?? 0.4);
    let node = osc.connect(g);
    if (o.lp) {
      const f = ctx.createBiquadFilter(); f.type = 'lowpass'; f.frequency.setValueAtTime(o.lp, t); f.Q.value = o.q || 0.7;
      if (o.lpTo) f.frequency.exponentialRampToValueAtTime(o.lpTo, t + (o.dur || 0.4));
      node = node.connect(f);
    }
    if (o.pan) { const p = ctx.createStereoPanner(); p.pan.value = o.pan; node = node.connect(p); }
    node.connect(o.out || out);
    osc.start(t); osc.stop(t + (o.attack ?? 0.005) + (o.dur ?? 0.4) + 0.05);
  }

  /** Filtered noise: whooshes, impacts, sparkle hiss. {type, freq, to, q, gain, attack, dur} */
  function noise(t, o = {}) {
    const src = ctx.createBufferSource(), f = ctx.createBiquadFilter(), g = ctx.createGain();
    src.buffer = noiseBuf(); src.loop = true;
    f.type = o.type || 'bandpass'; f.frequency.setValueAtTime(o.freq || 1000, t); f.Q.value = o.q ?? 1;
    if (o.to) f.frequency.exponentialRampToValueAtTime(o.to, t + (o.attack ?? 0.01) + (o.dur ?? 0.5));
    env(g, t, o.gain ?? 0.2, o.attack ?? 0.01, o.dur ?? 0.5);
    let node = src.connect(f).connect(g);
    if (o.pan) { const p = ctx.createStereoPanner(); p.pan.value = o.pan; node = node.connect(p); }
    node.connect(o.out || out);
    src.start(t, Math.random()); src.stop(t + (o.attack ?? 0.01) + (o.dur ?? 0.5) + 0.05);
  }

  /** A bell: inharmonic partials, long ring. */
  function bell(t, f, gain = 0.16, dur = 1.8) {
    [[1, 1], [2.01, 0.5], [2.76, 0.34], [5.4, 0.18], [8.93, 0.08]].forEach(([r, a]) =>
      tone(t, f * r, { gain: gain * a, attack: 0.002, dur: dur / Math.sqrt(r) }));
  }

  /** A coin: two quick bright square blips. */
  function coin(t, gain = 0.07, pitch = 1) {
    tone(t, 988 * pitch, { type: 'square', gain, dur: 0.06, lp: 6000 });
    tone(t + 0.065, 1319 * pitch, { type: 'square', gain, dur: 0.22, lp: 6000 });
  }

  /** Deep impact: sub drop + noise crack. */
  function boom(t, gain = 0.6, size = 1) {
    tone(t, 110 * size, { gain, to: 32, glide: 0.5, dur: 1.2 * size, attack: 0.003 });
    tone(t, 55, { type: 'triangle', gain: gain * 0.6, to: 28, glide: 0.8, dur: 1.6 * size });
    noise(t, { type: 'lowpass', freq: 3200, to: 180, q: 0.4, gain: gain * 0.55, dur: 0.9 * size, attack: 0.002 });
  }

  /** Riser: a filtered saw sweeping up, building tension. */
  function riser(t, dur, from = 180, to = 1400, gain = 0.07) {
    tone(t, from, { type: 'sawtooth', gain, to, glide: dur, dur, attack: dur * 0.8, lp: 600, lpTo: 6000 });
    noise(t, { freq: 600, to: 7000, q: 1.2, gain: gain * 1.4, attack: dur * 0.9, dur: 0.08 });
  }

  /** Glittery sparkles: random high sine pings over a time span. */
  function shimmer(t, span, count, base = 2200, gain = 0.035) {
    for (let i = 0; i < count; i++) {
      const at = t + Math.random() * span;
      tone(at, base * Math.pow(2, Math.floor(Math.random() * 8) / 6), { gain, attack: 0.002, dur: 0.25 + Math.random() * 0.3, pan: Math.random() * 1.6 - 0.8 });
    }
  }

  /** A soft synth pad chord (detuned saws through a lowpass). */
  function pad(t, freqs, dur, gain = 0.05, lp = 2200) {
    for (const f of freqs) for (const d of [-9, 9]) tone(t, f, { type: 'sawtooth', gain, detune: d, attack: 0.25, dur, lp, lpTo: lp * 0.5 });
  }

  /**
   * A choir singing "aah": per note three detuned saws with a slow vibrato through two vowel formants
   * (≈ 750 and 1150 Hz). {gain, attack, dur, release}
   */
  function choir(t, freqs, o = {}) {
    const gain = o.gain ?? 0.05, attack = o.attack ?? 0.9, dur = o.dur ?? 2, release = o.release ?? 1.2;
    for (const f of freqs) {
      const g = ctx.createGain();
      g.gain.setValueAtTime(0.0001, t);
      g.gain.exponentialRampToValueAtTime(gain, t + attack);
      g.gain.setValueAtTime(gain, t + attack + dur);
      g.gain.exponentialRampToValueAtTime(0.0001, t + attack + dur + release);
      const f1 = ctx.createBiquadFilter(), f2 = ctx.createBiquadFilter(), lo = ctx.createBiquadFilter(), mix = ctx.createGain();
      f1.type = 'bandpass'; f1.frequency.value = 750; f1.Q.value = 5;
      f2.type = 'bandpass'; f2.frequency.value = 1150; f2.Q.value = 6;
      lo.type = 'lowpass'; lo.frequency.value = 2600;
      const f2g = ctx.createGain(); f2g.gain.value = 0.6;
      mix.gain.value = 3.2;
      f1.connect(mix); f2.connect(f2g).connect(mix); lo.connect(mix);
      mix.connect(g).connect(out);
      const lfo = ctx.createOscillator(), depth = ctx.createGain();
      lfo.frequency.value = 4.6 + Math.random() * 1.2; depth.gain.value = 7;
      lfo.connect(depth);
      const end = t + attack + dur + release + 0.1;
      for (const d of [-11, 0, 12]) {
        const osc = ctx.createOscillator(), lvl = ctx.createGain();
        osc.type = 'sawtooth'; osc.frequency.value = f; osc.detune.value = d;
        depth.connect(osc.detune);
        lvl.gain.value = 0.12;
        osc.connect(lvl); lvl.connect(f1); lvl.connect(f2); lvl.connect(lo);
        osc.start(t); osc.stop(end);
      }
      lfo.start(t); lfo.stop(end);
    }
  }

  /** A harp glissando: plucked sines up a scale. */
  function harp(t, notes, step = 0.055, gain = 0.06) {
    notes.forEach((f, i) => { tone(t + i * step, f, { gain, attack: 0.003, dur: 1.4 }); tone(t + i * step, f * 2, { gain: gain * 0.25, attack: 0.003, dur: 0.6 }); });
  }

  // ===================================================================== 2.28: recorded sounds
  // Real recordings (Pixabay, assets/sounds/CREDITS.txt) replace the synthesised building blocks where one exists:
  // boom, coin, bell, riser, shimmer, harp, choir and the interface sounds. They are loaded once in the background;
  // until then (or when a file is missing) the synth plays, so nothing is ever silent.
  const REC = {}; // name -> AudioBuffer
  // a pitched recording: the note it was recorded at (Hz), so bell(t, f) can play it at any note
  const REC_BASE = { ui_chime: 1046.5, fx_bell: 1046.5, fx_choir: 261.63, fx_glock: 1046.5 };
  let recLoading = null;
  function loadRecorded() {
    if (recLoading || !ctx || ctx instanceof OfflineAudioContext) return recLoading;
    recLoading = (async () => {
      let names = [];
      try { names = await (await fetch('../../assets/sounds/index.json')).json(); } catch { return; }
      // interface, effects, start jingles, the holiday shows (hol_), the few emote sounds those shows use and the start intros
      await Promise.all(names.filter((n) => /^(ui|fx|open|hol)_|^emote_(oompah|clink|fuse|launch|firework|gunshot|whoosh|thud|rise|pop|thwip)$|^hit_(slash|clang|bass|crit|pop)$|^game_(boom|splash|perfect|tick)$/.test(n)).map(async (n) => {
        try {
          const b = await (await fetch(`../../assets/sounds/${n}.wav`)).arrayBuffer();
          REC[n] = await ctx.decodeAudioData(b);
        } catch {}
      }));
    })();
    return recLoading;
  }
  /** Plays a recording at time t. {gain, rate, pan, out, offset, dur, fadeOut}. false when it isn't loaded. */
  function rec(t, name, o = {}) {
    const b = REC[name];
    // Legacy sounds: the synth ones, like before 2.28 (o.force: a sound that never had an older version, the jumpscare)
    if (!b || !ctx || (sfx.legacy && !o.force)) return false;
    const src = ctx.createBufferSource(), g = ctx.createGain();
    src.buffer = b;
    src.playbackRate.value = Math.max(0.25, Math.min(4, o.rate || 1));
    g.gain.value = o.gain ?? 0.5;
    let node = src.connect(g);
    if (o.pan) { const p = ctx.createStereoPanner(); p.pan.value = o.pan; node = node.connect(p); }
    if (o.lp) { const f = ctx.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = o.lp; node = node.connect(f); }
    node.connect(o.out || out);
    const offset = Math.max(0, Math.min(b.duration - 0.01, o.offset || 0));
    if (o.dur) {
      const end = t + o.dur;
      g.gain.setValueAtTime(g.gain.value, Math.max(t, end - (o.fadeOut ?? 0.08)));
      g.gain.linearRampToValueAtTime(0.0001, end);
      src.start(t, offset, o.dur / src.playbackRate.value + 0.01);
    } else src.start(t, offset);
    return true;
  }
  const synth = { bell: null, coin: null, boom: null, riser: null, shimmer: null, harp: null, choir: null };

  // the building blocks, recorded where we have a recording (REC_GAIN evens their loudness out against the synth)
  const REC_GAIN = { bell: 1, coin: 1, boom: 1, riser: 1, shimmer: 1, harp: 1, choir: 1 };
  Object.assign(synth, { bell, coin, boom, riser, shimmer, harp, choir });
  bell = function (t, f, gain = 0.16, dur = 1.8) {
    const n = REC.fx_bell ? 'fx_bell' : null, rate = n && f / REC_BASE[n];
    if (!n || rate < 0.25 || rate > 4 || !rec(t, n, { rate, gain: gain * REC_GAIN.bell, dur: Math.min(dur * 1.3, REC[n].duration / rate) })) synth.bell(t, f, gain, dur);
  };
  coin = function (t, gain = 0.07, pitch = 1) {
    if (!rec(t, 'fx_coin', { rate: pitch, gain: gain * REC_GAIN.coin })) synth.coin(t, gain, pitch);
  };
  boom = function (t, gain = 0.6, size = 1) {
    if (!rec(t, 'fx_boom', { rate: 1 / Math.max(0.6, Math.min(1.6, size)), gain: gain * REC_GAIN.boom })) synth.boom(t, gain, size);
  };
  // a riser ends at its peak: start the recording so that its end lands at t + dur
  riser = function (t, dur, from = 180, to = 1400, gain = 0.07) {
    const b = REC.fx_riser;
    if (!b || !rec(t, 'fx_riser', { offset: Math.max(0, b.duration - dur), gain: gain * REC_GAIN.riser, dur: Math.min(dur + 0.15, b.duration) })) synth.riser(t, dur, from, to, gain);
  };
  shimmer = function (t, span, count, base = 2200, gain = 0.035) {
    const b = REC.fx_sparkle;
    if (!b) return synth.shimmer(t, span, count, base, gain);
    // longer, denser glitter = more layers, spread over the span
    const layers = Math.max(1, Math.min(4, Math.round(count / 10)));
    for (let i = 0; i < layers; i++) rec(t + (span * i) / (layers + 1), 'fx_sparkle', { gain: gain * REC_GAIN.shimmer, rate: (base / 2400) * (1 + i * 0.06), pan: (i % 2 ? 0.35 : -0.35), dur: Math.min(b.duration, span + 0.4) });
  };
  harp = function (t, notes, step = 0.055, gain = 0.06) {
    const b = REC.fx_harp;
    if (!b) return synth.harp(t, notes, step, gain);
    rec(t, 'fx_harp', { gain: gain * REC_GAIN.harp, rate: Math.max(0.6, Math.min(1.6, (0.055 / step))), dur: Math.min(b.duration, notes.length * step + 1.4) });
  };
  choir = function (t, freqs, o = {}) {
    const b = REC.fx_choir;
    if (!b) return synth.choir(t, freqs, o);
    const len = (o.attack ?? 0.9) + (o.dur ?? 2) + (o.release ?? 1.2);
    for (const f of freqs) {
      const rate = f / REC_BASE.fx_choir;
      if (rate < 0.35 || rate > 3) { synth.choir(t, [f], o); continue; }
      rec(t, 'fx_choir', { rate, gain: (o.gain ?? 0.05) * REC_GAIN.choir, dur: Math.min(len, b.duration / rate), fadeOut: o.release ?? 1.2 });
    }
  };

  const N = (semi) => 261.63 * Math.pow(2, semi / 12); // semitones from middle C

  const TRACKS = {
    // new weekly quests: a quick drum roll, a fanfare up the scale and three bells as the cards land
    quests(t) {
      for (let i = 0; i < 10; i++) noise(t + i * 0.04, { type: 'bandpass', freq: 900 + i * 60, q: 1.2, gain: 0.03 + i * 0.006, attack: 0.004, dur: 0.05 });
      boom(t + 0.42, 0.22, 0.5);
      [0, 4, 7, 12].forEach((s, i) => tone(t + 0.42 + i * 0.09, N(12 + s), { type: 'triangle', gain: 0.09, attack: 0.008, dur: 0.7 }));
      pad(t + 0.8, [N(0), N(4), N(7), N(12)], 1.6, 0.03, 2600);
      [1.05, 1.3, 1.55].forEach((at, i) => bell(t + at, N(24 + [0, 4, 7][i]), 0.1, 1.3));
      shimmer(t + 1.1, 1.0, 12, 2400, 0.022);
    },
    // a quest claimed: coins pouring in
    questclaim(t) {
      for (let i = 0; i < 9; i++) coin(t + i * 0.07, 0.065, 1 + i * 0.05);
      bell(t + 0.05, N(26), 0.11, 1.2);
      shimmer(t + 0.4, 0.8, 10, 2800, 0.02);
    },
    daily(t) {
      for (let i = 0; i < 7; i++) coin(t + 0.05 + i * 0.11, 0.06, 1 + i * 0.06);
      bell(t + 0.02, N(24), 0.12, 1.4);
      shimmer(t + 0.6, 1.2, 14, 2600, 0.025);
    },
    rare(t) {
      bell(t + 0.03, N(19), 0.14); bell(t + 0.18, N(26), 0.12);
      noise(t, { freq: 4000, to: 9000, q: 0.8, gain: 0.05, attack: 0.02, dur: 0.4 });
      shimmer(t + 0.25, 0.9, 10);
    },
    epic(t) {
      noise(t, { freq: 400, to: 5000, q: 0.9, gain: 0.09, attack: 0.25, dur: 0.15 });
      [0, 4, 7, 11, 14].forEach((s, i) => tone(t + 0.28 + i * 0.07, N(12 + s), { type: 'triangle', gain: 0.09, dur: 0.9 }));
      bell(t + 0.28, N(24), 0.12);
      pad(t + 0.3, [N(0), N(7), N(11)], 1.6, 0.03);
      shimmer(t + 0.4, 1.4, 16);
    },
    legendary(t) {
      riser(t, 0.42, 160, 1200, 0.06);
      boom(t + 0.45, 0.35, 0.7);
      [0, 4, 7, 12].forEach((s) => tone(t + 0.45, N(12 + s), { type: 'triangle', gain: 0.07, attack: 0.01, dur: 1.8 }));
      bell(t + 0.45, N(28), 0.11, 2.4);
      pad(t + 0.5, [N(0), N(4), N(7), N(14)], 2.4, 0.03, 2800);
      shimmer(t + 0.6, 2.2, 26, 2400);
    },
    mythic(t) {
      // a magical sweep up into a shimmering chord
      riser(t, 0.6, 220, 2400, 0.05);
      [0, 3, 7, 10, 14, 17, 21].forEach((s, i) => tone(t + 0.1 + i * 0.075, N(12 + s), { gain: 0.07, attack: 0.01, dur: 1.2, pan: (i % 2 ? 0.4 : -0.4) }));
      boom(t + 0.62, 0.3, 0.6);
      pad(t + 0.62, [N(-3), N(4), N(9), N(16)], 3, 0.035, 3200);
      bell(t + 0.62, N(33), 0.1, 2.8); bell(t + 0.9, N(28), 0.08, 2.6);
      shimmer(t + 0.7, 3, 40, 2600, 0.03);
    },
    ultra(t) {
      // phase 1 (0 – 2.3 s): a deep drone rising in pitch while everything is sucked in
      tone(t, 38, { type: 'sawtooth', gain: 0.16, to: 92, glide: 2.3, attack: 1.6, dur: 0.75, lp: 220, lpTo: 900 });
      tone(t, 57, { type: 'sine', gain: 0.32, to: 120, glide: 2.3, attack: 1.9, dur: 0.45 });
      noise(t, { type: 'lowpass', freq: 160, to: 2600, q: 2.5, gain: 0.22, attack: 2.2, dur: 0.12 });   // the suction
      noise(t + 0.5, { freq: 300, to: 5200, q: 6, gain: 0.07, attack: 1.7, dur: 0.1 });                // whistling inflow
      for (let i = 0; i < 9; i++) tone(t + 0.2 + i * 0.22, 900 - i * 70, { type: 'sine', gain: 0.025, to: 140, glide: 0.4, dur: 0.4, pan: i % 2 ? 0.6 : -0.6 }); // things falling in
      // collapse (2.3 s): a reversed swell, then silence for a heartbeat
      noise(t + 2.05, { type: 'highpass', freq: 800, to: 9000, q: 0.7, gain: 0.12, attack: 0.25, dur: 0.02 });
      // explosion (2.45 s)
      const x = t + 2.45;
      boom(x, 0.85, 1.6);
      noise(x, { type: 'bandpass', freq: 1200, to: 120, q: 0.5, gain: 0.3, attack: 0.002, dur: 2.2 });
      tone(x, 1760, { type: 'sine', gain: 0.05, to: 3520, glide: 0.08, dur: 1.4 });                     // ringing ears
      pad(x + 0.05, [N(-12), N(-5), N(0), N(3), N(7)], 3.6, 0.045, 2600);                               // dark minor…
      pad(x + 1.1, [N(-12), N(-5), N(4), N(7), N(16)], 3.8, 0.04, 3600);                                // …resolving to major
      bell(x + 0.05, N(19), 0.14, 3.2); bell(x + 0.45, N(26), 0.1, 3);
      shimmer(x + 0.3, 3.2, 46, 2400, 0.03);
      // "ULTRA" stamp (2.9 s): a glitchy digital zap
      for (let i = 0; i < 6; i++) tone(t + 2.9 + i * 0.035, 220 + Math.random() * 1800, { type: 'square', gain: 0.03, dur: 0.03, lp: 5000 });
      tone(t + 2.9, 82, { type: 'square', gain: 0.06, to: 55, dur: 0.35, lp: 900 });
    },
    plus(t) {
      // royal fanfare (brass: filtered saws), the badge landing, then fireworks
      const brass = (at, s, d, g = 0.07) => { tone(at, N(s), { type: 'sawtooth', gain: g, attack: 0.03, dur: d, lp: 900, lpTo: 2600 }); tone(at, N(s - 12), { type: 'sawtooth', gain: g * 0.6, attack: 0.03, dur: d, lp: 700 }); };
      riser(t, 0.6, 200, 1600, 0.04);
      boom(t + 0.72, 0.5, 0.9);
      for (let i = 0; i < 10; i++) coin(t + 0.74 + i * 0.07, 0.045, 1 + (i % 4) * 0.12);
      brass(t + 0.95, 7, 0.16); brass(t + 1.12, 7, 0.1); brass(t + 1.24, 7, 0.1); brass(t + 1.36, 12, 0.7, 0.08);
      brass(t + 2.05, 11, 0.16); brass(t + 2.22, 12, 0.16); brass(t + 2.39, 16, 1.4, 0.08);
      pad(t + 2.39, [N(0), N(4), N(7), N(12)], 2.6, 0.03, 3000);
      bell(t + 2.39, N(31), 0.1, 2.6);
      for (let i = 0; i < 9; i++) {
        // firework launches and bursts, matching celebrate.js (one every 380 ms from 1.3 s)
        const at = t + 1.3 + i * 0.38;
        noise(at - 0.3, { type: 'highpass', freq: 1500, to: 5000, q: 0.5, gain: 0.025, attack: 0.28, dur: 0.02 });
        noise(at, { type: 'lowpass', freq: 2400, to: 200, q: 0.4, gain: 0.12, attack: 0.002, dur: 0.6 });
        shimmer(at + 0.05, 0.6, 5, 3000, 0.018);
      }
    },
  };
  /**
   * The Chosen One (matches SHOWS.chosen): an organ drone and a choir swelling while the light comes down, heartbeat
   * drums, a harp sweeping up as the triangle draws itself, a breath of silence – then the revelation: a huge impact,
   * the full choir in D major, cathedral bells, and an "amen" cadence while the feathers fall.
   */
  TRACKS.chosen = (t) => {
    const D = (s) => N(2 + s); // D as the root
    // 0 – 2.7 s: the descent
    tone(t, D(-24), { type: 'sawtooth', gain: 0.05, attack: 1.8, dur: 1.2, lp: 300, lpTo: 900 });
    tone(t, D(-17), { type: 'sawtooth', gain: 0.035, attack: 1.8, dur: 1.2, lp: 300, lpTo: 900 });
    choir(t + 0.1, [D(-12), D(-5), D(0)], { gain: 0.03, attack: 2.2, dur: 0.3, release: 0.4 });
    for (const k of [0.6, 1.2, 1.8, 2.2, 2.5]) tone(t + k, 62, { type: 'sine', gain: 0.22, to: 40, glide: 0.25, dur: 0.35, attack: 0.004 }); // heartbeat drums
    harp(t + 0.9, [0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24, 26, 28, 31].map((s) => D(s - 12)), 0.075, 0.05);
    shimmer(t + 1.9, 0.7, 14, 3000, 0.022);                                                         // the eye opens
    noise(t + 1.6, { freq: 500, to: 9000, q: 0.8, gain: 0.14, attack: 1.05, dur: 0.02 });           // the light gathers
    // 2.7 s: the revelation
    const x = t + 2.7;
    boom(x, 0.8, 1.5);
    noise(x, { type: 'highpass', freq: 2000, to: 9000, q: 0.5, gain: 0.08, attack: 0.002, dur: 2.4 });
    choir(x, [D(-12), D(-5), D(0), D(4), D(7), D(12), D(16)], { gain: 0.05, attack: 0.08, dur: 2.2, release: 1.4 });
    pad(x, [D(-12), D(0), D(7), D(14)], 3.4, 0.03, 3600);
    bell(x + 0.02, D(-12), 0.22, 4.5); bell(x + 0.02, D(0), 0.12, 3.6); bell(x + 0.6, D(7), 0.1, 3.4); bell(x + 1.2, D(12), 0.09, 3.2);
    shimmer(x + 0.2, 4.5, 60, 2600, 0.028);
    // the amen: G major … back to D major
    choir(x + 3.6, [D(-7), D(-3), D(0), D(5), D(9)], { gain: 0.04, attack: 0.4, dur: 1.1, release: 0.6 });
    choir(x + 5.2, [D(-12), D(-5), D(4), D(7), D(12)], { gain: 0.045, attack: 0.5, dur: 2.0, release: 2.0 });
    bell(x + 5.2, D(-12), 0.16, 4.5); bell(x + 5.25, D(19), 0.06, 3);
    for (let k = 0; k < 5; k++) bell(x + 1.6 + k * 1.6, D(24 + [0, 4, 7, 4, 12][k]), 0.05, 2); // the heartbeats of light
  };
  /** Brass: a filtered saw with its octave below. */
  const brass = (at, s, d, g = 0.07) => { tone(at, N(s), { type: 'sawtooth', gain: g, attack: 0.03, dur: d, lp: 900, lpTo: 2600 }); tone(at, N(s - 12), { type: 'sawtooth', gain: g * 0.6, attack: 0.03, dur: d, lp: 700 }); };

  /** Fallen Angel: darkness – a rubbing low drone, wind, a slow heartbeat, a far-off choir – then the landing bursts open. */
  TRACKS.fallen = (t) => {
    tone(t, 36.7, { type: 'sawtooth', gain: 0.09, attack: 2.6, dur: 1.8, lp: 160, lpTo: 420 });
    tone(t, 38.9, { type: 'sawtooth', gain: 0.06, attack: 2.6, dur: 1.8, lp: 160, lpTo: 420 });
    noise(t, { type: 'bandpass', freq: 350, to: 900, q: 3, gain: 0.05, attack: 2.3, dur: 2 });
    choir(t + 0.6, [N(-15), N(-14), N(-8)], { gain: 0.022, attack: 2.4, dur: 0.8, release: 0.6 });
    for (const k of [0.4, 1.4, 2.3, 3.0, 3.6, 4.0]) { tone(t + k, 55, { gain: 0.24, to: 36, glide: 0.2, dur: 0.3 }); tone(t + k + 0.16, 50, { gain: 0.15, to: 34, glide: 0.2, dur: 0.25 }); }
    for (let i = 0; i < 6; i++) noise(t + 0.3 + i * 0.65, { freq: 1400, to: 600, q: 4, gain: 0.025, attack: 0.3, dur: 0.3 });
    noise(t + 3.5, { type: 'highpass', freq: 600, to: 9000, q: 0.6, gain: 0.12, attack: 0.78, dur: 0.02 });
    const x = t + 4.3;
    boom(x, 0.9, 1.8);
    noise(x, { type: 'highpass', freq: 3000, to: 9000, q: 0.5, gain: 0.09, attack: 0.002, dur: 2.5 });
    choir(x, [N(-15), N(-8), N(-3), N(0), N(4), N(9)], { gain: 0.05, attack: 0.06, dur: 2.4, release: 1.6 });
    pad(x, [N(-15), N(-3), N(4)], 4, 0.035, 2400);
    bell(x + 0.02, N(-15), 0.2, 4.5); bell(x + 0.5, N(9), 0.08, 3); bell(x + 1.1, N(12), 0.07, 3);
    shimmer(x + 0.2, 4, 44, 2000, 0.026);
    choir(x + 3.2, [N(-12), N(-5), N(4), N(7)], { gain: 0.04, attack: 0.6, dur: 1.6, release: 2 });
  };

  /** Phoenix: a roaring, crackling fire, wing beats and cries, the dive – and a fireball with a fanfare. */
  TRACKS.phoenix = (t) => {
    noise(t, { type: 'lowpass', freq: 400, to: 900, q: 0.7, gain: 0.16, attack: 0.6, dur: 4.1 });
    for (let i = 0; i < 70; i++) noise(t + Math.random() * 4.6, { type: 'bandpass', freq: 1500 + Math.random() * 3500, q: 3, gain: 0.03 + Math.random() * 0.04, attack: 0.002, dur: 0.03 + Math.random() * 0.05 });
    pad(t, [N(-15), N(-8), N(-3)], 4.4, 0.03, 900);
    for (let i = 0; i < 8; i++) noise(t + 0.3 + i * 0.42, { type: 'lowpass', freq: 900, to: 200, q: 0.8, gain: 0.09, attack: 0.04, dur: 0.22 });
    const cry = (at, f) => { tone(at, f, { type: 'sawtooth', gain: 0.05, to: f * 1.5, glide: 0.25, attack: 0.03, dur: 0.9, lp: 3000, lpTo: 1400 }); tone(at, f * 1.01, { type: 'square', gain: 0.025, to: f * 1.45, glide: 0.3, dur: 0.8, lp: 2500 }); };
    cry(t + 0.9, 1200); cry(t + 3.5, 1400);
    riser(t + 3.5, 1.2, 120, 2400, 0.08);
    noise(t + 3.5, { type: 'bandpass', freq: 300, to: 3000, q: 0.8, gain: 0.2, attack: 1.15, dur: 0.05 });
    const x = t + 4.7;
    boom(x, 1, 2);
    noise(x, { type: 'lowpass', freq: 5000, to: 300, q: 0.4, gain: 0.35, attack: 0.002, dur: 3 });
    brass(x + 0.3, 7, 0.16); brass(x + 0.47, 7, 0.1); brass(x + 0.6, 12, 0.7, 0.08); brass(x + 1.4, 11, 0.16); brass(x + 1.57, 14, 0.16); brass(x + 1.74, 19, 1.5, 0.08);
    pad(x + 0.1, [N(-12), N(-5), N(4), N(7), N(12)], 4, 0.04, 3200);
    bell(x + 0.05, N(19), 0.12, 3); bell(x + 1.74, N(31), 0.08, 2.6);
    shimmer(x + 0.3, 3.5, 40, 2400, 0.028);
    cry(x + 2.4, 1600);
  };

  /** Frost Dragon: the ice creeping in, then a long cold pad while you break it (the hits come from sfx.hit). */
  TRACKS.frost = (t) => {
    noise(t, { type: 'highpass', freq: 2000, to: 8000, q: 0.7, gain: 0.08, attack: 1.1, dur: 0.3 });
    for (let i = 0; i < 26; i++) tone(t + i * 0.045, 3200 - i * 60 + Math.random() * 300, { gain: 0.02, attack: 0.001, dur: 0.15, pan: Math.random() * 1.6 - 0.8 });
    tone(t, 70, { gain: 0.2, to: 40, glide: 1.2, dur: 1.3 });
    pad(t + 0.3, [N(-10), N(-3), N(2), N(9)], 12, 0.022, 1500);
    bell(t + 1.2, N(26), 0.06, 3);
  };

  /** Knight: wind and a lonely horn over a sad progression, the armour hitting the ground, then a heroic fanfare. */
  TRACKS.knight = (t) => {
    noise(t, { type: 'bandpass', freq: 500, to: 300, q: 2, gain: 0.04, attack: 1, dur: 5 });
    const horn = (at, s, d, g = 0.055) => { tone(at, N(s), { type: 'sawtooth', gain: g, attack: 0.12, dur: d, lp: 700, lpTo: 1300 }); tone(at, N(s), { type: 'triangle', gain: g * 0.8, attack: 0.1, dur: d }); };
    pad(t, [N(-15), N(-8), N(-3)], 2.2, 0.03, 1400);
    pad(t + 2.3, [N(-19), N(-12), N(-7)], 1.4, 0.03, 1400);
    pad(t + 3.7, [N(-17), N(-10), N(-5)], 1.9, 0.03, 1400);
    horn(t + 0.4, -3, 0.9); horn(t + 1.3, 0, 0.5); horn(t + 1.8, 4, 1.2); horn(t + 3.1, 2, 0.6); horn(t + 3.7, 0, 0.6); horn(t + 4.3, -1, 1.2);
    bell(t + 3.0, 180, 0.07, 0.6); noise(t + 3.0, { type: 'lowpass', freq: 900, to: 200, gain: 0.12, dur: 0.3 });
    boom(t + 4.5, 0.25, 0.6); bell(t + 4.55, 150, 0.05, 0.5);
    choir(t + 4.2, [N(-15), N(-8), N(-3), N(0)], { gain: 0.025, attack: 1.0, dur: 0.3, release: 0.5 });
    riser(t + 4.6, 1.1, 150, 1400, 0.05);
    const x = t + 5.7;
    boom(x, 0.85, 1.6);
    brass(x + 0.05, 0, 0.3); brass(x + 0.35, 7, 0.3); brass(x + 0.65, 12, 1.0, 0.08); brass(x + 1.6, 11, 0.2); brass(x + 1.8, 12, 0.2); brass(x + 2.0, 16, 1.8, 0.08);
    choir(x, [N(-12), N(-5), N(0), N(4), N(7), N(12)], { gain: 0.045, attack: 0.08, dur: 2.2, release: 1.5 });
    bell(x + 0.02, N(-12), 0.18, 4); bell(x + 0.65, N(19), 0.08, 3);
    shimmer(x + 0.2, 3.5, 40, 2400, 0.026);
  };

  /**
   * Shinigami (o.timing from celebrate.js): a low drone and candle room tone, the pen scratching each letter, then a
   * heartbeat that slows down and stops – silence, a faint ringing in the dark – and the explosion with a dark choir.
   */
  TRACKS.shinigami = (t, o) => {
    const T = (o && o.timing) || { n: 6, write0: 1500, per: 320, writeEnd: 3420, beats: [3970, 4870, 5920, 7270], black: 7770, boom: 9070 };
    const s = (ms) => t + ms / 1000;
    const quiet = s(T.beats[T.beats.length - 1] + 400); // the drone dies with the heart
    const droneDur = Math.max(1, quiet - t - 1.5);
    tone(t, 41, { type: 'sawtooth', gain: 0.07, attack: 1.5, dur: droneDur, lp: 180, lpTo: 260 });
    tone(t, 43.6, { type: 'sawtooth', gain: 0.05, attack: 1.5, dur: droneDur, lp: 180, lpTo: 260 });
    noise(t, { type: 'bandpass', freq: 320, to: 260, q: 2, gain: 0.03, attack: 1.2, dur: droneDur });
    pad(s(600), [N(-15), N(-12), N(-8)], Math.max(1, (T.writeEnd - 600) / 1000), 0.018, 700);
    // the pen: two or three scratches per letter
    for (let i = 0; i < T.n; i++) {
      const at = s(T.write0 + i * T.per);
      const k = 2 + (i % 2);
      for (let j = 0; j < k; j++) noise(at + (j * T.per) / 1000 / k, { type: 'bandpass', freq: 2600 + Math.random() * 2400, q: 1.6, gain: 0.05 + Math.random() * 0.03, attack: 0.008, dur: Math.min(0.12, T.per / 1000 / k) });
    }
    noise(s(T.writeEnd), { type: 'bandpass', freq: 3800, to: 1800, q: 2, gain: 0.05, attack: 0.004, dur: 0.06 }); // the last dot
    // the heartbeat: lub-dub, slower and weaker – then nothing
    T.beats.forEach((b, i) => {
      const gn = 0.5 - i * 0.08, at = s(b);
      tone(at, 60, { gain: gn, to: 36, glide: 0.18, dur: 0.22, attack: 0.004 });
      noise(at, { type: 'lowpass', freq: 260, to: 90, q: 0.7, gain: gn * 0.35, attack: 0.003, dur: 0.15 });
      tone(at + 0.17, 54, { gain: gn * 0.7, to: 34, glide: 0.16, dur: 0.2, attack: 0.004 });
    });
    // in the dark: a faint ringing, then a breath sucked in
    tone(s(T.black), 3950, { gain: 0.012, attack: 0.5, dur: (T.boom - T.black) / 1000 - 0.3 });
    noise(s(T.boom - 700), { type: 'highpass', freq: 500, to: 8000, q: 0.6, gain: 0.12, attack: 0.68, dur: 0.02 });
    // the explosion
    const x = s(T.boom);
    boom(x, 1, 2);
    noise(x, { type: 'lowpass', freq: 5200, to: 160, q: 0.4, gain: 0.35, attack: 0.002, dur: 2.6 });
    noise(x, { type: 'highpass', freq: 2500, to: 8000, q: 0.5, gain: 0.08, attack: 0.002, dur: 1.8 }); // paper tearing
    choir(x, [N(-24), N(-17), N(-12), N(-9), N(-5), N(0)], { gain: 0.055, attack: 0.08, dur: 2.6, release: 1.8 });
    pad(x, [N(-24), N(-12), N(-9), N(-5)], 4, 0.04, 1800);
    brass(x + 0.3, -12, 0.35); brass(x + 0.7, -9, 0.35); brass(x + 1.1, -5, 0.35); brass(x + 1.5, -4, 1.8, 0.08);
    bell(x + 0.05, N(-24), 0.24, 4.5); bell(x + 0.6, N(3), 0.08, 3); bell(x + 1.5, N(8), 0.07, 3);
    shimmer(x + 0.2, 3.5, 36, 2200, 0.024);
  };

  /**
   * Time Control: a clock ticking towards twelve, a rush of reversed time as the hands race backwards, then a low
   * suspended pad while you drag them back (the ticks, locks and the burst come from sfx.hit).
   */
  TRACKS.timecontrol = (t) => {
    const tick = (at, hi) => { noise(at, { type: 'bandpass', freq: hi ? 4200 : 3000, q: 6, gain: 0.09, attack: 0.001, dur: 0.03 }); tone(at, hi ? 1900 : 1500, { gain: 0.03, attack: 0.001, dur: 0.05 }); };
    for (let i = 0; i < 12; i++) tick(t + 0.05 + i * 0.18, i % 2);
    tone(t, 55, { type: 'sawtooth', gain: 0.05, attack: 1.2, dur: 1.2, lp: 300 });
    pad(t + 0.2, [N(-15), N(-10), N(-3)], 2.2, 0.018, 900);
    // she turns back time: a reversed swell, ticks racing backwards, a glassy shimmer
    const r = t + 2.2;
    noise(r, { type: 'bandpass', freq: 6000, to: 300, q: 1.2, gain: 0.16, attack: 0.15, dur: 2.0 });
    tone(r, 880, { type: 'sawtooth', gain: 0.05, to: 110, glide: 2.1, dur: 2.2, lp: 2600, lpTo: 500 });
    for (let i = 0; i < 40; i++) { const k = i / 40; tick(r + 2.2 * (1 - Math.pow(1 - k, 0.6)), i % 2); }
    shimmer(r, 1.8, 26, 2600, 0.02);
    boom(r + 2.2, 0.35, 0.7);
    // waiting for you: a dark suspended chord
    pad(r + 2.3, [N(-17), N(-12), N(-5), N(2)], 26, 0.016, 1100);
    tone(r + 2.3, 41, { type: 'sawtooth', gain: 0.035, attack: 2, dur: 24, lp: 160 });
  };

  /** Miku Bakano: a music box over a soft pad, a little pop for the bubble, a warm, gentle bloom at the reveal. */
  TRACKS.bakano = (t) => {
    const box = (at, s, g = 0.06) => { tone(at, N(s), { gain: g, attack: 0.003, dur: 1.6 }); tone(at, N(s) * 2, { gain: g * 0.3, attack: 0.002, dur: 0.6 }); tone(at, N(s) * 3.01, { gain: g * 0.08, attack: 0.002, dur: 0.3 }); };
    pad(t + 0.1, [N(-12), N(-5), N(4)], 3.4, 0.016, 1400);
    const mel = [16, 19, 21, 19, 16, 14, 12, 14, 16, 19, 23, 21, 19];
    mel.forEach((s, i) => box(t + 0.35 + i * 0.32, s));
    [0, 0.64, 1.28, 1.92, 2.56, 3.2].forEach((d) => box(t + 0.35 + d, 4, 0.03));
    // the bubble: "I love you"
    const b = t + 2.3;
    tone(b, 520, { gain: 0.08, to: 1040, glide: 0.08, dur: 0.15 });
    bell(b + 0.05, N(28), 0.06, 1.6);
    harp(b + 0.15, [N(16), N(19), N(23), N(28)], 0.07, 0.035);
    // the reveal: soft and warm, no boom
    const x = t + 3.9;
    pad(x, [N(-12), N(-5), N(4), N(11), N(16)], 4.5, 0.026, 2200);
    choir(x, [N(-5), N(4), N(11), N(16)], { gain: 0.022, attack: 0.6, dur: 2.2, release: 2 });
    harp(x, [0, 4, 7, 11, 12, 16, 19, 23, 24, 28].map((s) => N(s)), 0.09, 0.04);
    bell(x + 0.1, N(28), 0.05, 2.6); bell(x + 0.9, N(31), 0.04, 2.4);
    shimmer(x + 0.3, 3.5, 26, 3000, 0.016);
    [16, 19, 21, 23, 21, 19, 16].forEach((s, i) => box(x + 1.4 + i * 0.38, s, 0.045));
  };

  // ---- new badges (celebrate.js SHOWS.badge), the rarer the bigger
  /** Electric crackle: short bright noise bursts and zaps over a span. */
  const crackle = (t, span, count, gain = 0.05) => {
    for (let i = 0; i < count; i++) {
      const at = t + Math.random() * span;
      noise(at, { type: 'highpass', freq: 3000 + Math.random() * 4000, q: 0.7, gain: gain * (0.5 + Math.random()), attack: 0.001, dur: 0.02 + Math.random() * 0.05 });
      if (Math.random() < 0.4) tone(at, 120 + Math.random() * 200, { type: 'square', gain: gain * 0.5, dur: 0.05, lp: 2400 });
    }
  };
  TRACKS.badge1 = (t) => {
    bell(t + 0.02, N(24), 0.14, 1.6); bell(t + 0.14, N(31), 0.1, 1.4);
    noise(t, { freq: 3000, to: 9000, q: 0.8, gain: 0.06, attack: 0.02, dur: 0.35 });
    [0, 4, 7].forEach((s, i) => tone(t + 0.22 + i * 0.07, N(19 + s), { type: 'triangle', gain: 0.06, dur: 0.6 }));
    shimmer(t + 0.2, 1.2, 14);
  };
  TRACKS.badge2 = (t) => {
    riser(t, 0.62, 200, 1800, 0.06);
    noise(t, { type: 'bandpass', freq: 600, to: 4000, q: 2, gain: 0.08, attack: 0.6, dur: 0.03 });
    const x = t + 0.65;
    boom(x, 0.45, 0.8);
    crackle(x, 1.8, 26, 0.05);
    [0, 3, 7, 10, 14].forEach((s, i) => tone(x + 0.05 + i * 0.07, N(12 + s), { type: 'triangle', gain: 0.08, dur: 1 }));
    bell(x + 0.05, N(26), 0.12, 2); pad(x + 0.1, [N(-3), N(4), N(9)], 2, 0.03, 2600);
    shimmer(x + 0.3, 1.8, 20);
  };
  TRACKS.badge3 = (t) => {
    choir(t, [N(-5), N(0), N(4), N(7)], { gain: 0.035, attack: 1.2, dur: 0.1, release: 0.4 });
    tone(t, 110, { type: 'sawtooth', gain: 0.04, attack: 1.1, dur: 0.3, lp: 500, lpTo: 1600 });
    noise(t + 0.7, { type: 'bandpass', freq: 500, to: 4000, q: 1, gain: 0.1, attack: 0.55, dur: 0.05 }); // the fall
    for (let i = 0; i < 6; i++) tone(t + 0.7 + i * 0.09, 1800 + i * 160, { gain: 0.025, dur: 0.06 });   // the coin spinning
    const x = t + 1.3;
    boom(x, 0.6, 1.1);
    for (let i = 0; i < 10; i++) coin(x + 0.05 + i * 0.06, 0.045, 1 + (i % 4) * 0.1);
    brass(x + 0.1, 7, 0.16); brass(x + 0.27, 7, 0.1); brass(x + 0.4, 12, 1.2, 0.08);
    choir(x, [N(-12), N(-5), N(0), N(4), N(7), N(12)], { gain: 0.045, attack: 0.06, dur: 1.8, release: 1.4 });
    bell(x + 0.02, N(28), 0.12, 3); shimmer(x + 0.3, 2.5, 30, 2400);
  };
  TRACKS.badge4 = (t) => {
    tone(t, 45, { type: 'sawtooth', gain: 0.12, to: 110, glide: 1.7, attack: 1.5, dur: 0.25, lp: 260, lpTo: 1400 });
    noise(t, { type: 'bandpass', freq: 300, to: 6000, q: 3, gain: 0.1, attack: 1.65, dur: 0.03 });
    [0, 2, 4, 7, 9, 12, 14, 16].forEach((s, i) => tone(t + 0.3 + i * 0.16, N(12 + s), { gain: 0.03 + i * 0.006, dur: 0.4, pan: i % 2 ? 0.5 : -0.5 }));
    crackle(t + 0.7, 1.0, 24, 0.035);
    noise(t + 1.5, { type: 'highpass', freq: 800, to: 9000, q: 0.7, gain: 0.12, attack: 0.19, dur: 0.02 });
    const x = t + 1.7;
    boom(x, 0.85, 1.5);
    noise(x, { type: 'lowpass', freq: 5000, to: 200, q: 0.4, gain: 0.25, attack: 0.002, dur: 2 });
    crackle(x, 2.2, 30, 0.05);
    pad(x, [N(-3), N(4), N(9), N(16)], 3.4, 0.04, 3600);
    choir(x, [N(-15), N(-8), N(-3), N(4), N(9)], { gain: 0.05, attack: 0.06, dur: 2.2, release: 1.6 });
    bell(x + 0.02, N(33), 0.1, 3); bell(x + 0.4, N(28), 0.08, 2.8);
    shimmer(x + 0.2, 3.2, 44, 2600, 0.03);
  };
  TRACKS.badge5 = (t) => {
    TRACKS.ultra(t + 0.11); // the black hole, its collapse and the blast (timed to 2.4 / 2.56 s)
    crackle(t + 0.5, 1.9, 40, 0.04);
    crackle(t + 2.56, 3, 40, 0.05);
    brass(t + 3.1, 0, 0.2); brass(t + 3.3, 7, 0.2); brass(t + 3.5, 12, 1.6, 0.08);
    for (let i = 0; i < 7; i++) {
      const at = t + 2.56 + 0.9 + i * 0.42;
      noise(at - 0.3, { type: 'highpass', freq: 1500, to: 5000, q: 0.5, gain: 0.025, attack: 0.28, dur: 0.02 });
      noise(at, { type: 'lowpass', freq: 2400, to: 200, q: 0.4, gain: 0.1, attack: 0.002, dur: 0.6 });
    }
  };

  // 2.42: a tournament podium – the steps rise, a drum roll, then the fanfare (place 1: with choir and fireworks)
  const podium = (place) => (t) => {
    const x = t + [0, 2.1, 1.7, 1.5][place];
    [0.15, 0.48, 0.81].forEach((d, i) => { tone(t + d, 90 + i * 30, { gain: 0.2, to: 50, dur: 0.2, attack: 0.002 }); noise(t + d, { type: 'lowpass', freq: 900, q: 0.5, gain: 0.1, attack: 0.002, dur: 0.1 }); });
    for (let d = 0.9; t + d < x - 0.05; d += 0.05) noise(t + d, { type: 'bandpass', freq: 320, q: 1.2, gain: 0.03 + 0.05 * d / (x - t), attack: 0.002, dur: 0.05 });
    boom(x, [0, 0.9, 0.55, 0.4][place], 1.4);
    if (place === 1) {
      brass(x, 0, 0.18); brass(x + 0.2, 0, 0.12); brass(x + 0.36, 4, 0.18); brass(x + 0.56, 7, 0.24); brass(x + 0.86, 12, 1.9, 0.08);
      choir(x + 0.86, [N(-12), N(0), N(4), N(7), N(12)], { gain: 0.045, attack: 0.1, dur: 2.4, release: 1.8 });
      pad(x + 0.86, [N(-12), N(0), N(7), N(16)], 4, 0.035, 3200);
      for (let i = 0; i < 8; i++) noise(x + 1.4 + i * 0.52, { type: 'lowpass', freq: 2400, to: 200, q: 0.4, gain: 0.08, attack: 0.002, dur: 0.6 });
    } else if (place === 2) { brass(x, 0, 0.2); brass(x + 0.24, 4, 0.2); brass(x + 0.48, 7, 1.3, 0.07); pad(x + 0.48, [N(0), N(7), N(16)], 2.6, 0.03, 2800); }
    else { brass(x, 0, 0.24); brass(x + 0.28, 5, 1.0, 0.06); }
    bell(x + 0.02, N(24), 0.09, 2.6);
    shimmer(x + 0.2, [0, 3.4, 2, 1.4][place], [0, 44, 24, 14][place], 2800, 0.026);
  };
  TRACKS.podium1 = podium(1); TRACKS.podium2 = podium(2); TRACKS.podium3 = podium(3);

  /** One-off sounds a show triggers itself (the Frost Dragon's ice): 'crack' (n = which hit) and 'shatter'. */
  sfx.hit = function hit(kind, n = 1) {
    if (!sfx.allowed('celebrate') || !ctx || !out) return;
    const t = ctx.currentTime + 0.005;
    if (kind === 'crack') {
      noise(t, { type: 'highpass', freq: 2500, q: 0.6, gain: 0.22 + n * 0.03, attack: 0.001, dur: 0.12 });
      tone(t, 95, { gain: 0.25, to: 45, dur: 0.25, attack: 0.002 });
      for (let i = 0; i < 4 + n; i++) tone(t + i * 0.02, 2400 + n * 300 + Math.random() * 1500, { gain: 0.03, attack: 0.001, dur: 0.2, pan: Math.random() * 1.4 - 0.7 });
    } else if (kind === 'clocktick') {
      // Time Control: a hand passing a numeral
      noise(t, { type: 'bandpass', freq: 3600, q: 6, gain: 0.08, attack: 0.001, dur: 0.025 });
      tone(t, 1700, { gain: 0.025, attack: 0.001, dur: 0.04 });
    } else if (kind === 'clocklock') {
      // a hand clicks into XII (n = 2: the second one)
      noise(t, { type: 'bandpass', freq: 2200, q: 3, gain: 0.18, attack: 0.001, dur: 0.06 });
      tone(t, 140, { gain: 0.2, to: 70, dur: 0.2, attack: 0.002 });
      bell(t + 0.02, N(n > 1 ? 31 : 26), 0.1, 2.2);
      shimmer(t + 0.05, 0.6, 8, 3000, 0.02);
      if (n > 1) {
        // the clock strikes twelve, then the shot
        for (let i = 0; i < 12; i++) bell(t + 0.12 + i * 0.105, N(i % 2 ? 7 : 0) * (1 + i * 0.02), 0.05 + i * 0.006, 1.4);
        riser(t + 0.9, 1.3, 160, 2200, 0.05);
        noise(t + 2.1, { type: 'highpass', freq: 900, q: 0.5, gain: 0.5, attack: 0.001, dur: 0.18 });
        tone(t + 2.1, 180, { type: 'square', gain: 0.25, to: 50, dur: 0.25, attack: 0.001, lp: 1600 });
      }
    } else if (kind === 'clockboom') {
      boom(t, 1, 2.2);
      noise(t, { type: 'lowpass', freq: 5200, to: 160, q: 0.4, gain: 0.35, attack: 0.002, dur: 2.6 });
      for (let i = 0; i < 50; i++) { const at = t + Math.random() * 1.6; tone(at, 1800 + Math.random() * 4200, { gain: 0.025, attack: 0.001, dur: 0.25 + Math.random() * 0.4, pan: Math.random() * 1.8 - 0.9 }); noise(at, { type: 'bandpass', freq: 3000 + Math.random() * 3000, q: 5, gain: 0.03, attack: 0.001, dur: 0.03 }); }
      choir(t, [N(-24), N(-17), N(-12), N(-5), N(0), N(4)], { gain: 0.055, attack: 0.08, dur: 2.6, release: 1.8 });
      pad(t, [N(-24), N(-12), N(-5), N(0), N(7)], 4.5, 0.04, 2400);
      brass(t + 0.3, -12, 0.3); brass(t + 0.65, -5, 0.3); brass(t + 1.0, 0, 0.3); brass(t + 1.35, 4, 1.8, 0.08);
      bell(t + 0.05, N(-12), 0.22, 4.5); bell(t + 0.6, N(19), 0.08, 3); bell(t + 1.4, N(24), 0.07, 3);
      shimmer(t + 0.2, 3.5, 40, 2600, 0.026);
    } else if (kind === 'shatter') {
      boom(t, 0.8, 1.4);
      noise(t, { type: 'highpass', freq: 1800, to: 6000, q: 0.5, gain: 0.3, attack: 0.002, dur: 1.2 });
      for (let i = 0; i < 40; i++) tone(t + Math.random() * 0.9, 2000 + Math.random() * 5000, { gain: 0.03, attack: 0.001, dur: 0.3 + Math.random() * 0.4, pan: Math.random() * 1.8 - 0.9 });
      pad(t + 0.05, [N(-12), N(-5), N(4), N(7), N(14)], 4, 0.04, 3600);
      choir(t, [N(-12), N(-5), N(4), N(7), N(11)], { gain: 0.04, attack: 0.08, dur: 2, release: 1.5 });
      bell(t + 0.05, N(19), 0.12, 3.5); bell(t + 0.5, N(26), 0.08, 3); bell(t + 1.0, N(31), 0.06, 3);
      shimmer(t + 0.2, 3.5, 50, 3000, 0.028);
    }
  };

  // ---- the four Apex Pass bundle finales (apexfx.js), timed to their animations
  /** Cherry Blossom: wood creaking as the tree grows, a koto-like pentatonic run as it blooms, wind chimes at the reveal. */
  TRACKS.blossomfx = (t) => {
    pad(t, [N(-15), N(-8), N(-3)], 3.6, 0.022, 900);
    for (let i = 0; i < 9; i++) noise(t + 0.2 + i * 0.33, { type: 'bandpass', freq: 260 + i * 30, to: 180, q: 6, gain: 0.04, attack: 0.05, dur: 0.25 });
    harp(t + 1.6, [0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24].map((s) => N(s)), 0.13, 0.06);
    const x = t + 3.8;
    boom(x, 0.45, 1);
    choir(x, [N(-12), N(-5), N(2), N(7), N(14)], { gain: 0.04, attack: 0.1, dur: 2, release: 1.5 });
    pad(x, [N(-12), N(-3), N(4), N(9)], 3.2, 0.03, 2800);
    bell(x + 0.05, N(26), 0.1, 3); bell(x + 0.5, N(31), 0.07, 2.6);
    shimmer(x + 0.1, 3.2, 44, 3200, 0.028);
  };
  /** Tech: four servo-screw whirrs with clinks, a hydraulic hiss as the plate lifts, data chirps, then a synth drop. */
  TRACKS.techfx = (t) => {
    for (let i = 0; i < 4; i++) {
      const at = t + 0.5 + i * 0.45;
      tone(at, 380, { type: 'sawtooth', gain: 0.035, to: 900, glide: 0.35, dur: 0.38, lp: 1800 });
      noise(at, { type: 'bandpass', freq: 3000, q: 4, gain: 0.03, dur: 0.35 });
      tone(at + 0.4, 2600 + i * 200, { type: 'square', gain: 0.025, dur: 0.05, lp: 7000 });
      tone(at + 0.62, 1800 + i * 300, { gain: 0.04, dur: 0.18 });
    }
    noise(t + 2.6, { type: 'highpass', freq: 1500, to: 5000, q: 0.6, gain: 0.1, attack: 0.02, dur: 0.6 });
    tone(t + 2.6, 90, { type: 'square', gain: 0.05, to: 60, dur: 0.5, lp: 600 });
    for (let i = 0; i < 18; i++) tone(t + 3.0 + i * 0.04, 800 + Math.random() * 3000, { type: 'square', gain: 0.018, dur: 0.03, lp: 6000, pan: Math.random() * 1.6 - 0.8 });
    riser(t + 3.0, 0.9, 120, 2600, 0.06);
    const x = t + 3.95;
    boom(x, 0.6, 1.2);
    for (const d of [-7, 0, 7]) tone(x, N(-12), { type: 'sawtooth', gain: 0.06, detune: d, dur: 2.4, lp: 400, lpTo: 4000 });
    pad(x + 0.05, [N(-12), N(-5), N(2), N(7), N(14)], 3.4, 0.035, 4200);
    [0, 7, 12, 19, 24].forEach((s, i) => tone(x + 0.1 + i * 0.09, N(12 + s), { type: 'square', gain: 0.03, dur: 0.3, lp: 5000 }));
    shimmer(x + 0.2, 3, 36, 3600, 0.022);
  };
  /** Acid: the falling whistle, a nuclear blast with a long rumble, then the Geiger counter over a sickly chord. */
  TRACKS.acidfx = (t) => {
    tone(t, 2400, { gain: 0.06, to: 500, glide: 1.25, dur: 1.3, attack: 0.1 });
    const x = t + 1.3;
    boom(x, 1, 2.2);
    noise(x, { type: 'lowpass', freq: 6000, to: 120, q: 0.3, gain: 0.45, attack: 0.002, dur: 3.2 });
    tone(x, 30, { gain: 0.35, to: 22, glide: 2, dur: 3 });
    tone(x, 3000, { gain: 0.03, to: 3100, glide: 2, dur: 2.2 });
    for (let i = 0; i < 70; i++) noise(x + 0.7 + Math.random() * 3.5, { type: 'highpass', freq: 3000, q: 0.5, gain: 0.03 + Math.random() * 0.03, attack: 0.001, dur: 0.012 });
    pad(x + 0.8, [N(-13), N(-6), N(-1), N(3)], 2.4, 0.03, 1600);
    const r = t + 3.8;
    boom(r, 0.4, 0.9);
    pad(r, [N(-12), N(-5), N(3), N(7), N(10)], 3, 0.035, 3000);
    bell(r + 0.05, N(22), 0.1, 2.6);
    shimmer(r + 0.2, 2.6, 30, 2600, 0.024);
  };
  /** Demon: cracks splitting, a growing rumble and screams of the wind, the floor giving way into a hellish choir. */
  TRACKS.demonfx = (t) => {
    tone(t, 32, { type: 'sawtooth', gain: 0.14, to: 48, glide: 4.4, attack: 3.5, dur: 1, lp: 180, lpTo: 600 });
    for (const k of [0.3, 0.9, 1.4, 1.8, 2.15, 2.45]) {
      noise(t + k, { type: 'highpass', freq: 2200, q: 0.6, gain: 0.2, attack: 0.001, dur: 0.14 });
      tone(t + k, 90, { gain: 0.25, to: 40, dur: 0.3, attack: 0.002 });
    }
    noise(t + 2.2, { type: 'lowpass', freq: 300, to: 1200, q: 0.8, gain: 0.2, attack: 1.6, dur: 1.4 });
    for (let i = 0; i < 40; i++) noise(t + 2.2 + Math.random() * 3, { type: 'bandpass', freq: 1200 + Math.random() * 3000, q: 3, gain: 0.03, attack: 0.002, dur: 0.05 });
    noise(t + 3.2, { freq: 600, to: 2200, q: 5, gain: 0.05, attack: 0.8, dur: 0.6 });
    const x = t + 4.5;
    boom(x, 1, 2);
    choir(x, [N(-24), N(-17), N(-13), N(-12), N(-6)], { gain: 0.06, attack: 0.08, dur: 2.6, release: 1.6 });
    pad(x, [N(-24), N(-18), N(-12), N(-11)], 3.6, 0.04, 1400);
    bell(x + 0.05, N(-24), 0.25, 4.5); bell(x + 0.6, N(-13), 0.08, 3);
    brass(x + 0.3, -12, 0.4); brass(x + 0.8, -11, 0.4); brass(x + 1.3, -6, 1.6, 0.08);
  };

  /**
   * The Apex Pass is bought (rewards.js apexUnlock): crystal shards tear in from every side and find their place
   * (0.25 – 1.55 s) over a swelling hum and glass notes climbing faster and faster – then the diamond locks with a glassy
   * clink and a deep impact, one chime per coloured ring, a choir, a brass fanfare in E lydian and fireworks, and the
   * gem keeps humming.
   */
  TRACKS.apex = (t) => {
    const E = (s) => N(4 + s);
    const glass = (at, f, g = 0.035, d = 0.6, pan = 0) => {
      tone(at, f, { gain: g, attack: 0.001, dur: d, pan });
      tone(at, f * 2.76, { gain: g * 0.3, attack: 0.001, dur: d * 0.45, pan });
      tone(at, f * 5.4, { gain: g * 0.12, attack: 0.001, dur: d * 0.25, pan });
    };
    // the shards tear in
    for (let i = 0; i < 5; i++) noise(t + 0.22 + i * 0.04, { type: 'bandpass', freq: 5200 - i * 600, to: 700, q: 1.6, gain: 0.045, attack: 0.02, dur: 1.0 });
    tone(t + 0.2, E(-24), { type: 'sawtooth', gain: 0.06, attack: 1.3, dur: 0.06, lp: 180, lpTo: 1400 });
    tone(t + 0.2, E(-17), { type: 'sawtooth', gain: 0.04, attack: 1.3, dur: 0.06, lp: 180, lpTo: 1400 });
    tone(t + 0.2, E(-12), { gain: 0.1, attack: 1.3, dur: 0.06 });
    // glass notes, faster and faster as the pieces slow down and click into place
    const run = [0, 7, 12, 14, 19, 21, 24, 26, 28, 31, 33, 36];
    run.forEach((s, i) => {
      const k = i / run.length;
      glass(t + 0.35 + 1.15 * (1 - (1 - k) * (1 - k)), E(12 + s), 0.03 + k * 0.02, 0.5, i % 2 ? 0.45 : -0.45);
    });
    riser(t + 0.55, 1.0, 200, 2400, 0.05);
    noise(t + 0.75, { type: 'highpass', freq: 600, to: 9000, q: 0.6, gain: 0.12, attack: 0.78, dur: 0.02 });
    // 1.55 s: the diamond locks
    const x = t + 1.55;
    for (const s of [24, 31, 36]) glass(x, E(s), 0.07, 2.4);
    boom(x, 0.85, 1.4);
    noise(x, { type: 'highpass', freq: 2500, to: 9000, q: 0.5, gain: 0.18, attack: 0.002, dur: 1.2 });
    for (let i = 0; i < 28; i++) glass(x + Math.random() * 1.3, 2400 + Math.random() * 4200, 0.012 + Math.random() * 0.012, 0.35, Math.random() * 1.8 - 0.9);
    // one chime for each ring that flies out
    [0, 4, 7, 11, 12].forEach((s, i) => bell(x + 0.15 * (i + 1), E(19 + s), 0.09, 2.2));
    choir(x, [E(-12), E(-5), E(0), E(4), E(7), E(11)], { gain: 0.05, attack: 0.08, dur: 2.6, release: 1.8 });
    pad(x, [E(-12), E(-5), E(2), E(7), E(11)], 4, 0.034, 3600);
    // the fanfare as the title comes in (E lydian: the raised fourth makes it shine)
    brass(x + 0.5, 4, 0.16); brass(x + 0.67, 4, 0.1); brass(x + 0.79, 11, 0.7, 0.08);
    brass(x + 1.55, 10, 0.16); brass(x + 1.72, 11, 0.16); brass(x + 1.89, 16, 1.7, 0.085);
    pad(x + 1.89, [E(-12), E(0), E(7), E(11), E(14)], 3, 0.03, 3600);
    // fireworks (rewards.js starts them 0.6 s after the lock)
    for (let i = 0; i < 8; i++) {
      const at = x + 0.6 + i * 0.38;
      noise(at - 0.3, { type: 'highpass', freq: 1500, to: 5000, q: 0.5, gain: 0.022, attack: 0.28, dur: 0.02 });
      noise(at, { type: 'lowpass', freq: 2400, to: 200, q: 0.4, gain: 0.1, attack: 0.002, dur: 0.6 });
      shimmer(at + 0.05, 0.5, 4, 3200, 0.016);
    }
    shimmer(x + 0.2, 4, 50, 3000, 0.028);
    // the gem hums on
    tone(x + 1.9, E(24), { gain: 0.025, attack: 0.4, dur: 3.2 });
    tone(x + 1.9, E(31), { gain: 0.015, attack: 0.5, dur: 3 });
    bell(x + 3.6, E(36), 0.05, 2.4);
  };

  // ---- 2.28: the holiday bundles (celebrate.js SHOWS.xmas / halloween / easter / oktoberfest / newyear), same timelines
  /** Christmas: sleigh bells with Santa (0.5 – 3.3 s), a twinkle per tree light (1.9 – 3.5 s), the star (3.7 s), the present (4.95 s). */
  TRACKS.xmas = (t) => {
    pad(t, [N(-12), N(-5), N(4), N(7)], 4.2, 0.016, 1200);
    for (let i = 0; i < 30; i++) noise(t + 0.5 + i * 0.09 + (i % 2) * 0.02, { type: 'highpass', freq: 6500, q: 3, gain: 0.012 + 0.03 * Math.sin((i / 30) * Math.PI), attack: 0.002, dur: 0.06 });
    rec(t + 1.2, 'hol_chimes', { gain: 0.28, dur: 3.4, fadeOut: 0.8 });
    const up = [0, 4, 7, 11, 12, 16, 19, 23];
    for (let i = 0; i < 16; i++) tone(t + 1.9 + i * 0.1, N(24 + up[i % 8] + (i >= 8 ? 12 : 0)), { gain: 0.03, attack: 0.002, dur: 0.45, pan: i % 2 ? 0.4 : -0.4 });
    bell(t + 3.7, N(31), 0.12, 2.6); shimmer(t + 3.7, 1.2, 18, 3000, 0.024);
    noise(t + 3.62, { type: 'highpass', freq: 3000, to: 9000, q: 0.6, gain: 0.06, attack: 0.04, dur: 0.6 });
    for (const k of [4.2, 4.5, 4.7]) { tone(t + k, 190, { type: 'triangle', gain: 0.12, to: 120, dur: 0.12 }); noise(t + k, { type: 'bandpass', freq: 900, q: 2, gain: 0.05, dur: 0.08 }); }
    riser(t + 4.15, 0.8, 300, 2400, 0.04);
    const x = t + 4.95;
    boom(x, 0.45, 0.9);
    harp(x, [0, 4, 7, 12, 16, 19, 24, 28].map((s) => N(s + 12)), 0.06, 0.05);
    choir(x, [N(-12), N(-5), N(4), N(7), N(12)], { gain: 0.04, attack: 0.1, dur: 2.4, release: 1.8 });
    pad(x, [N(-12), N(0), N(4), N(7), N(11)], 4, 0.03, 3000);
    // a little celesta tune of our own
    [[0, 16], [0.25, 16], [0.5, 19], [0.75, 12], [1.0, 14], [1.25, 16], [1.75, 21], [2.0, 19], [2.5, 24]].forEach(([at, s]) => bell(x + 0.6 + at, N(s + 12), 0.06, 1.3));
    shimmer(x + 0.2, 4, 40, 3200, 0.022);
  };
  /**
   * Halloween: a drone while the dark closes in (0 – 2.2 s), three seconds of near silence with a far heartbeat, the
   * jumpscare at 5.2 s (a stinger and a scream, recorded – it plays in Legacy too), and the spooky reveal at 7 s.
   */
  TRACKS.halloween = (t) => {
    tone(t, 41, { type: 'sawtooth', gain: 0.07, attack: 2, dur: 0.2, lp: 200, lpTo: 500 });
    noise(t, { type: 'bandpass', freq: 420, to: 160, q: 2, gain: 0.045, attack: 2, dur: 0.25 });
    if (!rec(t + 2.2, 'hol_dark', { gain: 0.42, dur: 3.0, fadeOut: 0.2 })) {
      for (const k of [2.8, 3.8, 4.6]) { tone(t + k, 55, { gain: 0.1, to: 36, glide: 0.2, dur: 0.25 }); tone(t + k + 0.17, 50, { gain: 0.07, to: 34, glide: 0.2, dur: 0.2 }); }
    }
    const j = t + 5.2, mine = out;
    const scare = () => {
      const a = rec(j, 'hol_sting', { gain: 0.85, force: true, out: mine }), b = rec(j + 0.03, 'hol_scream', { gain: 0.95, force: true, out: mine });
      // no recordings: a screech of detuned saws, falling
      if (!a && !b) for (let i = 0; i < 4; i++) tone(j, 700 + i * 41, { type: 'sawtooth', gain: 0.08, to: 360 + i * 23, glide: 1.3, attack: 0.005, dur: 1.4, lp: 4200, out: mine });
    };
    // the scream must be there: if the recordings are still loading, wait for them (there are five seconds)
    if (REC.hol_scream || !ctx || ctx instanceof OfflineAudioContext) scare();
    else Promise.race([loadRecorded() || Promise.resolve(), new Promise((r) => setTimeout(r, 4000))]).then(scare, scare);
    noise(j, { type: 'highpass', freq: 900, q: 0.4, gain: 0.35, attack: 0.002, dur: 1.1 });
    boom(j, 0.9, 1.3);
    const x = t + 7.0;
    for (const s of [-12, -9, -5, -1, 3]) tone(x, N(s), { type: 'square', gain: 0.022, attack: 0.1, dur: 2.8, lp: 1600 });
    tone(x + 0.3, N(16), { gain: 0.05, to: N(9), glide: 1.4, attack: 0.2, dur: 1.6 });
    tone(x + 0.3, N(16) * 1.006, { gain: 0.035, to: N(9) * 1.006, glide: 1.4, attack: 0.2, dur: 1.6 });
    bell(x, N(-17), 0.14, 3.2); bell(x + 0.9, N(-10), 0.07, 2.6);
    for (let i = 0; i < 14; i++) noise(x + 0.1 + i * 0.07, { type: 'bandpass', freq: 2600 + (i % 3) * 400, q: 4, gain: 0.03, attack: 0.002, dur: 0.05 }); // the bats
    shimmer(x + 0.2, 3, 20, 2000, 0.018);
    // a little laugh in the dark (Got scared, huh?)
    for (let i = 0; i < 5; i++) tone(x + 1.35 + i * 0.13, N(-5 - i), { type: 'sawtooth', gain: 0.035, to: N(-8 - i), glide: 0.1, attack: 0.01, dur: 0.1, lp: 1400 });
  };
  /** Easter: birds and a hop per bunny jump, a crack per tap (2.4, 3.0, 3.6 s), the egg bursting at 4.3 s. */
  TRACKS.easter = (t) => {
    for (let i = 0; i < 6; i++) tone(t + 0.3 + i * 0.37, 3200 + Math.random() * 800, { gain: 0.022, to: 4400, glide: 0.08, attack: 0.005, dur: 0.1 });
    [0, 4, 7, 4, 9, 7].forEach((s, i) => tone(t + 0.19 + i * 0.383, N(12 + s), { gain: 0.07, attack: 0.002, dur: 0.3, to: N(14 + s), glide: 0.1 }));
    [2.4, 3.0, 3.6].forEach((k, i) => {
      if (!rec(t + k, 'hol_crack', { gain: 0.5 + i * 0.12 })) noise(t + k, { type: 'bandpass', freq: 2600, q: 2, gain: 0.15, attack: 0.001, dur: 0.08 });
      tone(t + k, N(19 + i * 2), { gain: 0.04, attack: 0.002, dur: 0.3 });
    });
    riser(t + 3.7, 0.6, 300, 2600, 0.04);
    const x = t + 4.3;
    rec(x, 'hol_crack', { gain: 0.8, rate: 0.75 });
    boom(x, 0.4, 0.8);
    harp(x, [0, 4, 7, 11, 12, 16, 19, 23, 24].map((s) => N(s + 12)), 0.05, 0.05);
    pad(x, [N(0), N(4), N(7), N(11), N(14)], 3.5, 0.03, 3200);
    [0, 4, 7, 12, 16].forEach((s, i) => tone(x + 0.4 + i * 0.12, N(24 + s), { gain: 0.05, attack: 0.002, dur: 0.5 }));
    bell(x + 0.05, N(28), 0.08, 2.4);
    shimmer(x + 0.1, 3, 34, 3400, 0.024);
  };
  /** Oktoberfest: the brass band from the start, the mugs sliding in, CLINK at 2.2 s, the crowd cheering. */
  TRACKS.oktoberfest = (t) => {
    if (!rec(t, 'emote_oompah', { gain: 0.42, dur: 4.6, fadeOut: 0.8 })) {
      const beat = 0.19;
      for (let bar = 0; bar < 2; bar++) for (let i = 0; i < 8; i++) {
        const at = t + bar * 8 * beat + i * beat;
        if (i % 2 === 0) tone(at, N(i < 4 ? -24 : -17), { type: 'sawtooth', gain: 0.08, attack: 0.01, dur: 0.16, lp: 500 });
        else for (const s of i < 4 ? [4, 7] : [2, 7]) tone(at, N(s), { type: 'sawtooth', gain: 0.03, attack: 0.01, dur: 0.1, lp: 1600 });
      }
    }
    noise(t + 0.3, { type: 'bandpass', freq: 500, to: 900, q: 1.5, gain: 0.035, attack: 0.9, dur: 1.0 });
    const x = t + 2.2;
    if (!rec(x, 'emote_clink', { gain: 0.8 })) { bell(x, 2093, 0.12, 1); bell(x + 0.005, 3136, 0.08, 0.8); }
    noise(x + 0.02, { type: 'highpass', freq: 2000, to: 600, q: 0.6, gain: 0.08, attack: 0.002, dur: 0.6 });
    boom(x, 0.3, 0.7);
    rec(x + 0.25, 'hol_cheer', { gain: 0.5 });
    brass(x + 0.5, 0, 0.16); brass(x + 0.67, 4, 0.16); brass(x + 0.84, 7, 0.16); brass(x + 1.0, 12, 1.0, 0.08);
    shimmer(x + 0.6, 2.5, 24, 2800, 0.02);
  };
  /**
   * New Year: footsteps (0 – 2.6 s), the fuse (3.0 s), the rocket whistling up (3.5 s), the huge burst at 4.8 s, 2027
   * appearing with a choir and a fanfare, and more fireworks all around.
   */
  TRACKS.newyear = (t) => {
    pad(t, [N(-15), N(-8), N(-3), N(4)], 4.6, 0.016, 1200);
    for (let i = 0; i < 8; i++) noise(t + 0.2 + i * 0.31, { type: 'lowpass', freq: 700, q: 0.7, gain: 0.05, attack: 0.005, dur: 0.07 });
    if (!rec(t + 3.0, 'emote_fuse', { gain: 0.45, dur: 0.6, fadeOut: 0.1 })) for (let i = 0; i < 24; i++) noise(t + 3.0 + i * 0.02, { type: 'highpass', freq: 3000 + Math.random() * 3000, q: 1, gain: 0.03, attack: 0.001, dur: 0.02 });
    if (!rec(t + 3.5, 'emote_launch', { gain: 0.45, dur: 1.3, fadeOut: 0.2 })) noise(t + 3.5, { type: 'bandpass', freq: 800, to: 3000, q: 1.5, gain: 0.05, attack: 0.1, dur: 1.2 });
    tone(t + 3.5, 900, { gain: 0.035, to: 2600, glide: 1.3, attack: 0.05, dur: 1.3 });
    const x = t + 4.8;
    boom(x, 1, 1.8);
    if (!rec(x - 0.05, 'hol_fireworks', { gain: 0.75 })) rec(x, 'emote_firework', { gain: 0.8 });
    for (let i = 0; i < 70; i++) noise(x + 0.6 + Math.random() * 2.4, { type: 'highpass', freq: 3500, q: 0.5, gain: 0.015 + Math.random() * 0.03, attack: 0.001, dur: 0.02 });
    choir(x + 0.6, [N(-12), N(-5), N(4), N(7), N(11), N(16)], { gain: 0.04, attack: 0.3, dur: 2.6, release: 2 });
    bell(x + 0.9, N(28), 0.09, 2.6); bell(x + 1.1, N(31), 0.07, 2.4);
    brass(x + 1.2, 4, 0.16); brass(x + 1.37, 4, 0.1); brass(x + 1.49, 11, 0.7, 0.08); brass(x + 2.2, 9, 0.16); brass(x + 2.37, 11, 0.16); brass(x + 2.54, 16, 1.6, 0.085);
    pad(x + 0.6, [N(-8), N(-1), N(4), N(11)], 4.5, 0.03, 3600);
    for (let i = 0; i < 9; i++) {
      const at = x + 0.9 + i * 0.42 + 0.9;
      noise(at - 0.4, { type: 'highpass', freq: 1500, to: 5000, q: 0.5, gain: 0.02, attack: 0.38, dur: 0.02 });
      noise(at, { type: 'lowpass', freq: 2400, to: 200, q: 0.4, gain: 0.1, attack: 0.002, dur: 0.6 });
    }
    shimmer(x + 0.3, 5, 60, 2800, 0.026);
  };

  // ---- 2.29.2: the realm bundles (celebrate.js SHOWS.twilight / rapier / falcon / goldknight / iceblade / abyss / tide / gale)
  /** Wind: band-passed noise swelling in and out, its pitch drifting from `from` to `to` Hz. */
  const wind = (t, dur, gain = 0.05, from = 400, to = 900, q = 0.8) => noise(t, { type: 'bandpass', freq: from, to, q, gain, attack: dur * 0.45, dur: dur * 0.55 });
  /** A heartbeat (lub-dub). */
  const beat = (t, gain = 0.2) => { tone(t, 62, { gain, to: 40, glide: 0.12, dur: 0.16 }); tone(t + 0.16, 56, { gain: gain * 0.7, to: 38, glide: 0.12, dur: 0.14 }); };
  /** A sword leaving its sheath / cutting the air: the recording, or a bright metallic sweep. */
  const shing = (t, gain = 0.4, rate = 1) => {
    if (!rec(t, 'hit_slash', { gain, rate })) noise(t, { type: 'highpass', freq: 2000, to: 8000, q: 1, gain: gain * 0.4, attack: 0.01, dur: 0.3 });
    tone(t + 0.02, 2600 * rate, { gain: gain * 0.08, to: 3400 * rate, glide: 0.4, attack: 0.005, dur: 0.9 });
    tone(t + 0.02, 3900 * rate, { gain: gain * 0.05, attack: 0.005, dur: 1.1 });
  };
  /** The two lovers: a slow chord progression, a music-box melody, birds, and the blades crossing at 7.35 s. */
  function loversTrack(t, star) {
    const k = star ? 2 : -3; // Star Rapier sits brighter, Twilight Blades lower and bluer
    const prog = [[0, 4, 7, 11], [-3, 0, 4, 7], [-7, -3, 0, 4], [-5, -1, 2, 7]];
    prog.forEach((c, i) => pad(t + i * 1.9, c.map((s) => N(s + k - 12)), 2.1, 0.022, 1500));
    wind(t, 7, 0.02, 300, 500, 0.5);
    for (let i = 0; i < 5; i++) tone(t + 0.6 + i * 1.3 + Math.random() * 0.3, 3600 + Math.random() * 900, { gain: 0.016, to: 4600, glide: 0.07, attack: 0.004, dur: 0.08, pan: Math.random() - 0.5 });
    const mel = star ? [[0, 16], [0.5, 14], [1, 12], [1.5, 19], [2.5, 16], [3, 17], [3.5, 16], [4, 12], [5, 14], [5.5, 12], [6, 11], [6.5, 12]]
      : [[0, 12], [0.5, 15], [1, 19], [1.5, 17], [2.5, 15], [3, 14], [3.5, 15], [4, 10], [5, 12], [5.5, 14], [6, 15], [6.5, 19]];
    mel.forEach(([at, s]) => bell(t + 0.8 + at, N(s + k + 12), 0.045, 1.4));
    choir(t + 1.1, [N(k - 12), N(k - 5), N(k + 4)], { gain: 0.025, attack: 0.8, dur: 1.4, release: 1.2 });
    const x = t + 7.35;
    shing(x, 0.45, 1); shing(x + 0.1, 0.4, 1.2);
    riser(x - 0.9, 0.9, 300, 2400, 0.04);
    const r = t + 7.6;
    boom(r, 0.5, 1);
    harp(r, [0, 4, 7, 11, 12, 16, 19, 23].map((s) => N(s + k + 12)), 0.055, 0.05);
    choir(r, [N(k - 12), N(k - 5), N(k + 4), N(k + 7), N(k + 11)], { gain: 0.04, attack: 0.15, dur: 2.6, release: 2 });
    pad(r, [N(k - 12), N(k), N(k + 4), N(k + 7), N(k + 11)], 4.5, 0.03, 3200);
    shimmer(r + 0.2, 4, 40, 3000, 0.022);
  }
  TRACKS.twilight = (t) => loversTrack(t, false);
  TRACKS.rapier = (t) => loversTrack(t, true);
  /** Ice Falcon: wind, the rifle coming up (1.5 s), the scope (2.2 s), breath and heartbeat, BANG (5.0 s), ice (5.35 s). */
  TRACKS.falcon = (t) => {
    for (let i = 0; i < 4; i++) wind(t + i * 1.8, 2.4, 0.045, 250 + i * 40, 700, 0.6);
    if (!rec(t + 1.3, 'emote_whoosh', { gain: 0.25, rate: 0.8 })) noise(t + 1.3, { type: 'bandpass', freq: 600, to: 1600, q: 1, gain: 0.05, attack: 0.15, dur: 0.3 });
    rec(t + 1.75, 'hit_clang', { gain: 0.18, rate: 1.8 }) || tone(t + 1.75, 2400, { type: 'square', gain: 0.03, dur: 0.05, lp: 5000 });
    tone(t + 2.2, 1800, { type: 'square', gain: 0.025, dur: 0.04, lp: 4000 });
    noise(t + 2.4, { type: 'bandpass', freq: 900, to: 1400, q: 0.7, gain: 0.07, attack: 0.9, dur: 0.3 }); // breathing in
    for (let i = 0; i < 6; i++) beat(t + 2.5 + i * (0.42 + i * 0.03), 0.16 + i * 0.015);
    tone(t + 3.6, 55, { type: 'sine', gain: 0.06, attack: 1.2, dur: 0.2 });
    const f = t + 5.0;
    if (!rec(f, 'emote_gunshot', { gain: 0.9 })) noise(f, { type: 'lowpass', freq: 6000, to: 300, q: 0.3, gain: 0.6, attack: 0.001, dur: 0.6 });
    boom(f, 0.6, 1.2);
    noise(f + 0.25, { type: 'lowpass', freq: 1500, to: 200, q: 0.4, gain: 0.08, attack: 0.05, dur: 2.2 }); // the echo in the valley
    const h = t + 5.35;
    if (!rec(h, 'hol_crack', { gain: 0.7, rate: 1.4 })) noise(h, { type: 'highpass', freq: 3000, q: 1, gain: 0.2, attack: 0.001, dur: 0.2 });
    for (let i = 0; i < 12; i++) tone(h + 0.02 + i * 0.03, 3000 + Math.random() * 3000, { gain: 0.03, attack: 0.001, dur: 0.25, pan: Math.random() * 1.6 - 0.8 });
    rec(h + 0.15, 'game_perfect', { gain: 0.35 }) || bell(h + 0.15, N(31), 0.08, 1.6);
    rec(t + 5.8, 'hit_clang', { gain: 0.15, rate: 1.4 }); rec(t + 6.05, 'hit_clang', { gain: 0.12, rate: 1.9 }); // the bolt
    const r = t + 6.8;
    boom(r, 0.45, 1);
    choir(r, [N(-10), N(-3), N(2), N(9)], { gain: 0.04, attack: 0.15, dur: 2.4, release: 2 });
    bell(r + 0.1, N(26), 0.08, 2.4); harp(r, [2, 6, 9, 14, 18, 21, 26].map((s) => N(s + 12)), 0.06, 0.045);
    shimmer(r + 0.1, 3.5, 34, 3600, 0.024);
  };
  /** Gold Blossom Knight: you rise (0 – 2 s), the butterflies (1.8 – 4.3 s), the flower blooms (4.3 s), it charges (5 – 6.3 s), the laser (6.3 – 7.3 s), BOOM. */
  TRACKS.goldknight = (t) => {
    choir(t, [N(-12), N(-5), N(0)], { gain: 0.03, attack: 1.6, dur: 0.8, release: 0.8 });
    riser(t, 2, 200, 1600, 0.035);
    if (!rec(t + 0.1, 'emote_rise', { gain: 0.3, dur: 2.2, fadeOut: 0.4 })) tone(t, 200, { type: 'triangle', gain: 0.04, to: 800, glide: 2, attack: 1, dur: 1 });
    // a cloud of wings: many tiny flutters, left and right
    for (let i = 0; i < 90; i++) { const at = t + 1.8 + Math.random() * 2.6; noise(at, { type: 'bandpass', freq: 2500 + Math.random() * 2500, q: 3, gain: 0.012 + Math.random() * 0.012, attack: 0.003, dur: 0.03, pan: Math.random() * 1.8 - 0.9 }); }
    harp(t + 2.2, [0, 4, 7, 12, 16, 19, 24, 28, 31].map((s) => N(s)), 0.18, 0.035);
    const b = t + 4.3;
    bell(b, N(24), 0.1, 2.4); bell(b + 0.05, N(31), 0.07, 2.2); pad(b, [N(-12), N(-5), N(4), N(7), N(11)], 2, 0.03, 3000);
    shimmer(b, 1.6, 26, 3200, 0.024);
    const c = t + 5.0;
    riser(c, 1.3, 200, 3000, 0.07);
    tone(c, 110, { type: 'sawtooth', gain: 0.05, to: 880, glide: 1.3, attack: 1.1, dur: 0.2, lp: 900, lpTo: 6000 });
    for (let i = 0; i < 14; i++) tone(c + i * 0.09, 600 + i * 120, { type: 'sine', gain: 0.02 + i * 0.002, attack: 0.002, dur: 0.08 });
    // the laser: a roaring beam, travelling from the left speaker to the right
    const l = t + 6.3;
    for (let i = 0; i < 5; i++) {
      const pan = -0.9 + i * 0.45, at = l + i * 0.2;
      tone(at, 92, { type: 'sawtooth', gain: 0.09, attack: 0.02, dur: 0.24, lp: 1400, pan });
      tone(at, 1240, { type: 'sawtooth', gain: 0.025, to: 1180, glide: 0.2, attack: 0.02, dur: 0.24, lp: 6000, pan });
      noise(at, { type: 'bandpass', freq: 1800 + i * 300, q: 0.7, gain: 0.08 + i * 0.03, attack: 0.02, dur: 0.24, pan });
    }
    const x = t + 7.3;
    boom(x, 1, 2);
    rec(x, 'game_boom', { gain: 0.6 }); rec(x + 0.05, 'fx_boom', { gain: 0.55, rate: 0.7 });
    noise(x, { type: 'lowpass', freq: 8000, to: 120, q: 0.3, gain: 0.5, attack: 0.002, dur: 2.4 });
    choir(x + 0.2, [N(-12), N(-5), N(4), N(7), N(12)], { gain: 0.045, attack: 0.2, dur: 2.6, release: 2 });
    brass(x + 0.5, 0, 0.18); brass(x + 0.7, 4, 0.18); brass(x + 0.9, 7, 0.18); brass(x + 1.1, 12, 1.4, 0.09);
    shimmer(x + 0.3, 4, 50, 3200, 0.026);
  };
  /** Ice Rose Blade: heavy breaths, the frost creeping (2.4 – 5.6 s), he rises (5.8 – 7 s), the sword comes out (7.6 s), reveal 9.5 s. */
  TRACKS.iceblade = (t) => {
    pad(t, [N(-15), N(-8), N(-3)], 5.5, 0.02, 1200);
    for (let i = 0; i < 5; i++) noise(t + 0.3 + i * 0.75, { type: 'bandpass', freq: 600, to: 400, q: 0.8, gain: 0.04, attack: 0.25, dur: 0.35 });
    for (let i = 0; i < 4; i++) beat(t + 0.2 + i * 0.85, 0.1);
    noise(t + 2.4, { type: 'highpass', freq: 3000, to: 7000, q: 0.5, gain: 0.04, attack: 3, dur: 0.3 }); // frost hiss
    for (let i = 0; i < 14; i++) { const at = t + 2.5 + i * 0.22 + Math.random() * 0.1; if (!rec(at, 'hol_crack', { gain: 0.12 + i * 0.012, rate: 1.6 + Math.random() * 0.6 })) noise(at, { type: 'bandpass', freq: 3500, q: 3, gain: 0.04, attack: 0.001, dur: 0.04 }); }
    const fz = t + 5.6;
    bell(fz, N(26), 0.08, 2); shimmer(fz, 1, 16, 4000, 0.02);
    riser(t + 5.8, 1.2, 150, 1200, 0.04);
    choir(t + 5.8, [N(-15), N(-8), N(-3), N(4)], { gain: 0.035, attack: 1.1, dur: 1.2, release: 1 });
    boom(t + 7.0, 0.35, 0.9);
    shing(t + 7.6, 0.5, 0.9);
    if (!rec(t + 8.7, 'emote_whoosh', { gain: 0.35, rate: 0.7 })) noise(t + 8.7, { type: 'bandpass', freq: 400, to: 2400, q: 0.8, gain: 0.08, attack: 0.6, dur: 0.2 });
    const r = t + 9.5;
    boom(r, 0.55, 1.1);
    choir(r, [N(-15), N(-8), N(-3), N(4), N(9)], { gain: 0.045, attack: 0.15, dur: 2.6, release: 2.2 });
    harp(r, [-3, 0, 4, 9, 12, 16, 21].map((s) => N(s + 12)), 0.06, 0.045);
    bell(r + 0.1, N(28), 0.08, 2.6); shimmer(r, 4, 40, 3800, 0.024);
  };
  /** Abyss: a drone, the book opening (1.4 s), the runes humming (2 s), the eye (3.6 s), swallowed (5.4 s), silence, ERUPTION (6.7 s). */
  TRACKS.abyss = (t) => {
    tone(t, 36.7, { type: 'sawtooth', gain: 0.07, attack: 1.5, dur: 5, lp: 220 });
    tone(t, 37.4, { type: 'sawtooth', gain: 0.05, attack: 1.5, dur: 5, lp: 260 });
    rec(t + 1.4, 'emote_thud', { gain: 0.35, rate: 0.8 }) || tone(t + 1.4, 120, { gain: 0.15, to: 60, dur: 0.2 });
    noise(t + 1.45, { type: 'bandpass', freq: 1800, to: 900, q: 1.5, gain: 0.05, attack: 0.02, dur: 0.35 }); // the pages
    for (let i = 0; i < 3; i++) tone(t + 2 + i * 0.05, N(-24 + i * 7), { type: 'sawtooth', gain: 0.03, attack: 0.6, dur: 3, lp: 900 });
    for (let i = 0; i < 16; i++) { const at = t + 2.2 + Math.random() * 3; noise(at, { type: 'bandpass', freq: 700 + Math.random() * 1400, q: 6, gain: 0.025, attack: 0.08, dur: 0.25, pan: Math.random() * 1.6 - 0.8 }); } // whispers
    boom(t + 3.6, 0.45, 1.6);
    if (REC.fx_choir) choir(t + 3.6, [N(-20), N(-13), N(-8)], { gain: 0.04, attack: 0.5, dur: 1.6, release: 0.6 });
    riser(t + 5.4, 0.9, 120, 2000, 0.06);
    beat(t + 6.35, 0.22);
    const x = t + 6.7;
    boom(x, 1, 2.2);
    rec(x, 'game_boom', { gain: 0.6, rate: 0.8 });
    noise(x, { type: 'lowpass', freq: 3000, to: 200, q: 0.5, gain: 0.35, attack: 0.01, dur: 3 }); // the roar of black fire
    choir(x + 0.2, [N(-20), N(-13), N(-8), N(-1)], { gain: 0.045, attack: 0.2, dur: 2.6, release: 2 });
    bell(x + 0.3, N(-8), 0.12, 3); bell(x + 0.9, N(-1), 0.07, 2.6);
  };
  /** Tide Valkyrie: the sea, the call (1.8 s), the wave rising (2.4 s), wings (4.2 s), lift-off (5 s), the CRASH (6.3 s). */
  TRACKS.tide = (t) => {
    for (let i = 0; i < 4; i++) noise(t + i * 1.6, { type: 'lowpass', freq: 600, to: 1500, q: 0.4, gain: 0.05, attack: 0.8, dur: 0.9 });
    bell(t + 1.8, N(19), 0.08, 2); choir(t + 1.8, [N(-5), N(2), N(7)], { gain: 0.03, attack: 0.4, dur: 1.4, release: 1 });
    tone(t + 2.4, 45, { type: 'sawtooth', gain: 0.05, to: 70, glide: 3, attack: 2.4, dur: 0.6, lp: 300 });
    noise(t + 2.4, { type: 'lowpass', freq: 300, to: 1200, q: 0.5, gain: 0.08, attack: 2.6, dur: 0.6 }); // the wave building
    harp(t + 4.2, [2, 7, 11, 14, 19, 23, 26].map((s) => N(s + 12)), 0.08, 0.04);
    shimmer(t + 4.2, 1.6, 20, 3000, 0.02);
    riser(t + 5.0, 1.3, 200, 2200, 0.05);
    const c = t + 6.3;
    rec(c + 0.3, 'game_splash', { gain: 0.7, rate: 0.7 });
    noise(c, { type: 'lowpass', freq: 5000, to: 400, q: 0.3, gain: 0.45, attack: 0.25, dur: 1.6 });
    boom(c + 0.5, 0.8, 1.6);
    const r = t + 6.9;
    choir(r, [N(-5), N(2), N(7), N(11), N(14)], { gain: 0.045, attack: 0.15, dur: 2.6, release: 2 });
    for (let i = 0; i < 16; i++) tone(r + 0.2 + Math.random() * 2, 600 + Math.random() * 900, { gain: 0.02, to: 1400 + Math.random() * 600, glide: 0.08, attack: 0.003, dur: 0.09 }); // bubbles
    bell(r + 0.1, N(26), 0.08, 2.4); shimmer(r, 4, 40, 3000, 0.024);
  };
  /** Storm Crown: wind rising, thunder (2.6 / 3.5 / 4.6 s), the tornado, the crown (4 s), the fold (5.4 s) and the burst (6 s). */
  TRACKS.gale = (t) => {
    wind(t, 2.2, 0.06, 300, 900, 0.6); wind(t + 1.6, 2.6, 0.09, 500, 1600, 0.5); wind(t + 3.6, 2.2, 0.1, 700, 2200, 0.5);
    for (const k of [2.6, 3.5, 4.6]) { boom(t + k, 0.3, 1.4); noise(t + k + 0.05, { type: 'lowpass', freq: 1200, to: 120, q: 0.3, gain: 0.18, attack: 0.02, dur: 1.8 }); }
    for (let i = 0; i < 5; i++) rec(t + 2 + i * 0.6, 'emote_whoosh', { gain: 0.16 + i * 0.03, rate: 0.9 + i * 0.1, pan: i % 2 ? 0.5 : -0.5 });
    bell(t + 4, N(19), 0.07, 2); bell(t + 4.15, N(26), 0.05, 2); shimmer(t + 4, 1.4, 18, 3400, 0.02);
    riser(t + 5.4, 0.6, 200, 3000, 0.06);
    const x = t + 6.0;
    boom(x, 0.9, 1.6);
    if (!rec(x, 'emote_whoosh', { gain: 0.6, rate: 0.6 })) noise(x, { type: 'bandpass', freq: 3000, to: 300, q: 0.6, gain: 0.3, attack: 0.01, dur: 0.8 });
    noise(x, { type: 'highpass', freq: 800, to: 3000, q: 0.4, gain: 0.2, attack: 0.005, dur: 1.2 });
    choir(x + 0.2, [N(-7), N(0), N(4), N(9), N(12)], { gain: 0.045, attack: 0.15, dur: 2.4, release: 2 });
    harp(x + 0.1, [0, 4, 7, 12, 16, 19, 24].map((s) => N(s + 12)), 0.05, 0.045);
    shimmer(x + 0.2, 3.5, 40, 3000, 0.024);
  };

  TRACKS.default = TRACKS.rare;
  // the small shows are sparse, the big ones dense: even out their loudness
  const LEVEL = { quests: 1.6, questclaim: 2.2, daily: 2.4, rare: 1.9, epic: 1.8, legendary: 1.15, mythic: 1.3, ultra: 0.95, plus: 1.1, chosen: 1.0,
    fallen: 1.0, phoenix: 0.9, frost: 1.1, knight: 1.0, shinigami: 0.85, timecontrol: 0.9, bakano: 1.4, badge1: 1.8, badge2: 1.3, badge3: 1.1, badge4: 1.0, badge5: 0.9, podium1: 1.0, podium2: 1.2, podium3: 1.3, blossomfx: 1.1, techfx: 1.1, acidfx: 0.9, demonfx: 0.95, apex: 1.0,
    xmas: 1.15, halloween: 1.0, easter: 1.3, oktoberfest: 1.1, newyear: 0.95,
    twilight: 1.2, rapier: 1.2, falcon: 1.0, goldknight: 0.95, iceblade: 1.1, abyss: 0.95, tide: 1.0, gale: 1.0 };

  sfx.show = function show(tier, o) {
    const group = tier === 'apex' ? 'apex' : 'celebrate';
    if (!sfx.allowed(group) || !init()) return;
    if (ctx.state === 'suspended') ctx.resume();
    sfx.stop();
    const t = ctx.currentTime + 0.03;
    master.gain.value = vol();
    out = ctx.createGain();
    out.gain.value = (LEVEL[tier] || 1.9) * sfx.gain(group);
    out.connect(bus);
    (TRACKS[tier] || TRACKS.default)(t, o);
  };

  /** Fades out the current show only: notes it already scheduled stay silent, the next show is unaffected. */
  sfx.stop = function stop() {
    if (!ctx || !out) return;
    const t = ctx.currentTime, g = out.gain;
    g.cancelScheduledValues(t);
    g.setValueAtTime(g.value, t);
    g.linearRampToValueAtTime(0.0001, t + 0.35);
    const old = out;
    out = null;
    setTimeout(() => old.disconnect(), 12000);
  };

  /** Renders one track offline into a 16-bit stereo WAV (used to check the mix; returns { wav, peak }). */
  sfx.render = async function render(tier, seconds = 8, opts) {
    const live = ctx, liveMaster = master, liveBus = bus, liveVerb = verb, liveOut = out;
    noiseBuf.b = null;
    const off = new OfflineAudioContext(2, Math.round(44100 * seconds), 44100);
    init(off);
    master.gain.value = sfx.volume;
    out = ctx.createGain(); out.gain.value = LEVEL[tier] || 1.9; out.connect(bus);
    (TRACKS[tier] || TRACKS.default)(0.03, opts);
    const buf = await off.startRendering();
    [ctx, master, bus, verb, out] = [live, liveMaster, liveBus, liveVerb, liveOut];
    noiseBuf.b = null;
    const n = buf.length, data = new DataView(new ArrayBuffer(44 + n * 4));
    const str = (o, s) => [...s].forEach((c, i) => data.setUint8(o + i, c.charCodeAt(0)));
    str(0, 'RIFF'); data.setUint32(4, 36 + n * 4, true); str(8, 'WAVEfmt '); data.setUint32(16, 16, true);
    data.setUint16(20, 1, true); data.setUint16(22, 2, true); data.setUint32(24, 44100, true); data.setUint32(28, 44100 * 4, true);
    data.setUint16(32, 4, true); data.setUint16(34, 16, true); str(36, 'data'); data.setUint32(40, n * 4, true);
    let peak = 0;
    const L = buf.getChannelData(0), R = buf.getChannelData(1);
    for (let i = 0; i < n; i++) {
      peak = Math.max(peak, Math.abs(L[i]), Math.abs(R[i]));
      data.setInt16(44 + i * 4, Math.max(-1, Math.min(1, L[i])) * 32767, true);
      data.setInt16(46 + i * 4, Math.max(-1, Math.min(1, R[i])) * 32767, true);
    }
    return { wav: new Uint8Array(data.buffer), peak };
  };

  /**
   * Quiet, dry interface sounds (no hall): soft plops and pops for clicks, toggles, equipping and starting the
   * game. window.sfx.ui(kind); window.sfx.uiEnabled turns them off.
   */
  sfx.uiEnabled = true;
  /**
   * Sound groups the player can switch off one by one (Settings → Sounds): 'celebrate' (unlock shows, daily bonus,
   * crates), 'ui' (clicks and switches), 'open' (the jingle when the launcher opens), 'wheel' (the Lucky Wheel).
   * window.sfx.enabled is the main switch over all of them.
   */
  sfx.off = new Set();
  sfx.allowed = (group) => sfx.enabled !== false && !sfx.off.has(group) && sfx.gain(group) > 0;
  // 2.28: a volume per group and one over all (Settings → Sounds, 0 … 1), and Legacy (the synth sounds from before 2.28)
  sfx.level = {};
  sfx.master = 1;
  sfx.legacy = false;
  sfx.gain = (group) => { const v = sfx.level[group]; return v == null ? 1 : Math.max(0, Math.min(1, v)); };
  /** A group's volume with the main volume on top, for sounds made outside this file (the Lucky Wheel). */
  sfx.groupGain = (group) => sfx.gain(group) * sfx.master;
  const vol = () => sfx.volume * sfx.master;
  let uiOut = null, lastUi = 0;
  const plop = (t, f, gain, dur = 0.09, to = 0.32) => tone(t, f, { gain, dur, to: f * to, glide: dur * 0.8, attack: 0.003, out: uiOut });
  const UI = {
    // a water-drop plop: a sine that falls fast
    click: (t) => plop(t, 520, 0.16),
    // a brighter, slightly rising pop
    on: (t) => { tone(t, 420, { gain: 0.12, dur: 0.07, to: 760, glide: 0.05, attack: 0.003, out: uiOut }); plop(t + 0.05, 900, 0.07, 0.06); },
    off: (t) => plop(t, 380, 0.13, 0.08, 0.5),
    // equipping: two plops, low then high
    equip: (t) => { plop(t, 440, 0.13); plop(t + 0.07, 700, 0.11); },
    // playing: a little bubbly chain that climbs, and a soft low thump under it
    launch: (t) => {
      tone(t, 110, { gain: 0.16, dur: 0.18, to: 60, attack: 0.004, out: uiOut });
      [440, 560, 700, 880].forEach((f, i) => plop(t + 0.03 + i * 0.065, f, 0.12 - i * 0.015, 0.08, 0.4));
    },
    error: (t) => { plop(t, 300, 0.13, 0.1, 0.6); plop(t + 0.09, 220, 0.12, 0.12, 0.6); },
  };
  sfx.ui = function ui(kind) {
    if (!sfx.allowed('ui') || !sfx.uiEnabled || !UI[kind] || !init()) return;
    if (ctx.state === 'suspended') ctx.resume();
    const now = performance.now();
    if (kind === 'click' && now - lastUi < 45) return; // a burst of clicks stays one plop
    lastUi = now;
    if (!uiOut) { uiOut = ctx.createGain(); uiOut.connect(master); }
    uiOut.gain.value = 0.55 * sfx.gain('ui');
    master.gain.value = vol();
    const t = ctx.currentTime + 0.005;
    // 2.28: the recorded interface sound, the synth one until it is loaded
    if (!rec(t, `ui_${kind}`, { out: uiOut, gain: UI_GAIN[kind] ?? 0.5 })) UI[kind](t);
  };
  const UI_GAIN = { click: 0.45, on: 0.45, off: 0.45, equip: 0.5, launch: 0.55, error: 0.45 };

  /**
   * The launcher opens: a short jingle (about two seconds). The normal one is bubbly slime; each holiday look of the
   * seasonal launcher (seasonal.js) has its own. window.sfx.open(id) – id: null, christmas, halloween, easter,
   * oktoberfest, newyear.
   */
  const OPEN = {
    // slime: bubbles that climb into a bright major chord with a soft splash
    slime(t) {
      [0, 4, 7, 12, 16].forEach((s, i) => plop2(t + i * 0.07, N(12 + s), 0.11 - i * 0.01));
      tone(t + 0.36, N(-12), { type: 'triangle', gain: 0.12, attack: 0.01, dur: 0.9 });
      pad(t + 0.36, [N(0), N(4), N(7), N(12)], 0.9, 0.024, 2600);
      bell(t + 0.38, N(24), 0.05, 1.4);
      noise(t + 0.34, { type: 'bandpass', freq: 1800, to: 600, q: 0.8, gain: 0.05, attack: 0.01, dur: 0.4 });
    },
    // Christmas: sleigh bells and a little celesta tune
    christmas(t) {
      for (let i = 0; i < 14; i++) noise(t + i * 0.085 + (i % 2) * 0.02, { type: 'highpass', freq: 6500, q: 3, gain: 0.05, attack: 0.002, dur: 0.07 });
      [[0, 16], [0.22, 16], [0.44, 16], [0.7, 12], [0.92, 14], [1.14, 19]].forEach(([at, s]) => bell(t + 0.1 + at, N(s), 0.09, 1.2));
      pad(t + 1.2, [N(-12), N(4), N(7), N(12)], 1.1, 0.028, 2400);
      shimmer(t + 1.15, 0.8, 10, 3200, 0.02);
    },
    // Halloween: a spooky organ chord, a theremin glide and a creaking door
    halloween(t) {
      noise(t, { type: 'bandpass', freq: 700, to: 300, q: 9, gain: 0.08, attack: 0.15, dur: 0.6 });
      for (const s of [-12, -9, -5, 1]) tone(t + 0.25, N(s), { type: 'square', gain: 0.03, attack: 0.05, dur: 1.4, lp: 1500 });
      tone(t + 0.4, N(16), { gain: 0.06, to: N(9), glide: 1.1, attack: 0.15, dur: 1.2 });
      tone(t + 0.4, N(16) * 1.006, { gain: 0.04, to: N(9) * 1.006, glide: 1.1, attack: 0.15, dur: 1.2 });
      bell(t + 1.35, N(-17), 0.12, 1.8);
    },
    // Easter: a bright marimba hop and birds chirping
    easter(t) {
      [0, 4, 7, 9, 12, 16].forEach((s, i) => tone(t + i * 0.1, N(12 + s), { gain: 0.1, attack: 0.002, dur: 0.35 }));
      for (let i = 0; i < 3; i++) tone(t + 0.7 + i * 0.16, 3200, { gain: 0.03, to: 4400, glide: 0.08, attack: 0.005, dur: 0.1 });
      pad(t + 0.6, [N(0), N(4), N(7), N(14)], 1, 0.022, 3000);
      bell(t + 0.62, N(28), 0.04, 1.2);
    },
    // Oktoberfest: an oompah band – tuba and brass, two bars
    oktoberfest(t) {
      const beat = 0.19;
      [0, 1, 2, 3, 4, 5, 6, 7].forEach((i) => {
        if (i % 2 === 0) tone(t + i * beat, N(i < 4 ? -24 : -17), { type: 'sawtooth', gain: 0.09, attack: 0.01, dur: 0.16, lp: 500 });
        else for (const s of i < 4 ? [4, 7] : [2, 7]) tone(t + i * beat, N(s), { type: 'sawtooth', gain: 0.035, attack: 0.01, dur: 0.1, lp: 1600 });
      });
      brass(t + 8 * beat, 12, 0.5, 0.06); brass(t + 8 * beat, 16, 0.5, 0.045); brass(t + 8 * beat, 7, 0.5, 0.045);
      tone(t + 8 * beat, N(-24), { type: 'sawtooth', gain: 0.09, attack: 0.01, dur: 0.5, lp: 500 });
    },
    // New Year: a rocket whistles up and bursts into sparkles
    newyear(t) {
      tone(t, 900, { gain: 0.05, to: 2600, glide: 0.75, attack: 0.05, dur: 0.75 });
      noise(t, { type: 'bandpass', freq: 1200, to: 4000, q: 1.5, gain: 0.05, attack: 0.6, dur: 0.15 });
      boom(t + 0.82, 0.45, 0.9);
      for (let i = 0; i < 40; i++) noise(t + 0.95 + Math.random() * 1.1, { type: 'highpass', freq: 4000, q: 0.5, gain: 0.02 + Math.random() * 0.03, attack: 0.001, dur: 0.02 });
      pad(t + 0.85, [N(0), N(7), N(12), N(16)], 1.1, 0.025, 3200);
      shimmer(t + 0.9, 1, 14, 3000, 0.02);
    },
  };
  const plop2 = (t, f, gain) => tone(t, f, { gain, dur: 0.12, to: f * 1.5, glide: 0.06, attack: 0.003 });
  sfx.open = function open(id, force) {
    if ((!force && !sfx.allowed('open')) || !init()) return;
    if (ctx.state === 'suspended') ctx.resume();
    master.gain.value = vol();
    const key = OPEN[id] ? id : 'slime';
    // 2.28: a recorded jingle per look (open_slime, open_christmas …) – the launcher has just started, so give the
    // recordings a moment to load; the synth jingle plays if they don't come in time
    const play = () => {
      const prev = out, mine = ctx.createGain();
      mine.gain.value = 1.5 * sfx.gain('open');
      mine.connect(bus);
      out = mine;
      const t = ctx.currentTime + 0.05;
      try { if (!rec(t, `open_${key}`, { gain: 0.42, out: mine })) OPEN[key](t); } finally { out = prev; }
    };
    Promise.race([loadRecorded() || Promise.resolve(), new Promise((r) => setTimeout(r, 700))]).then(play, play);
  };

  /**
   * 2.30: the start intro's sound track (intro.js, startintro.js), in the "Start sound" group. Waits up to `wait` ms for
   * the recordings, then plays and resolves { ctx, at } – at is the audio time the picture's t = 0 belongs to – or null
   * when the sound is off (the picture then runs on its own clock).
   */
  sfx.intro = function intro(id, force, wait = 900) {
    if ((!force && !sfx.allowed('open')) || !init() || !window.SlimeIntro || !window.SlimeIntro.has(id)) return Promise.resolve(null);
    if (ctx.state === 'suspended') ctx.resume();
    return Promise.race([loadRecorded() || Promise.resolve(), new Promise((r) => setTimeout(r, wait))]).catch(() => {}).then(() => {
      master.gain.value = vol();
      const mine = ctx.createGain();
      mine.gain.value = 1.25 * sfx.gain('open');
      mine.connect(master);
      const at = ctx.currentTime + 0.06;
      try { window.SlimeIntro.sound(id, ctx, mine, at, REC); } catch {}
      sfx.introOut = mine;
      return { ctx, at };
    });
  };
  /** Fades the intro's sound out (skipped with a click). */
  sfx.introStop = function introStop() {
    const g = sfx.introOut;
    if (!g || !ctx) return;
    sfx.introOut = null;
    g.gain.setValueAtTime(g.gain.value, ctx.currentTime);
    g.gain.linearRampToValueAtTime(0.0001, ctx.currentTime + 0.25);
    setTimeout(() => { try { g.disconnect(); } catch {} }, 400);
  };

  /**
   * The crate you break open by hand: 0 = it lands, 1..3 = your hits (heavier, brighter, with a rising whine on the
   * third), 4 = it blows apart. size scales the thump with the crate tier.
   */
  sfx.crate = function crate(stage, size = 1) {
    if (!sfx.allowed('celebrate') || !init()) return;
    if (ctx.state === 'suspended') ctx.resume();
    master.gain.value = vol();
    const prev = out;
    const o = ctx.createGain();
    o.gain.value = 1.4 * sfx.gain('celebrate');
    o.connect(bus);
    out = o;
    const t = ctx.currentTime + 0.01;
    try {
      if (stage === 0) {
        boom(t, 0.35 * size, 0.7);
        noise(t, { type: 'lowpass', freq: 900, to: 120, q: 0.6, gain: 0.25, dur: 0.35, attack: 0.002 });
      } else if (stage <= 3) {
        // a wooden thwack, a metallic clang that gets brighter, splinters
        const k = stage;
        tone(t, 150 - k * 15, { type: 'triangle', gain: 0.32 + k * 0.05, to: 60, glide: 0.18, dur: 0.25, attack: 0.002 });
        noise(t, { type: 'bandpass', freq: 1400 + k * 500, to: 300, q: 1.4, gain: 0.3 + k * 0.06, dur: 0.18, attack: 0.001 });
        bell(t + 0.005, 330 * Math.pow(2, k / 4), 0.05 + k * 0.025, 0.6 + k * 0.3);
        noise(t + 0.03, { type: 'highpass', freq: 4000, to: 9000, q: 0.5, gain: 0.05 + k * 0.03, dur: 0.12 + k * 0.08 });
        if (k >= 2) boom(t, 0.15 * k * size, 0.6);
        if (k === 3) riser(t + 0.1, 0.85, 200, 2400, 0.1);
      } else {
        boom(t, 0.8 * size, 1.4);
        noise(t, { type: 'highpass', freq: 1500, to: 9000, q: 0.5, gain: 0.22, attack: 0.002, dur: 0.9 });
        bell(t + 0.02, 523, 0.14, 2.6); bell(t + 0.06, 784, 0.1, 2.2); bell(t + 0.1, 1046, 0.08, 2);
        shimmer(t + 0.1, 1.4, 26, 2400, 0.03);
      }
    } finally {
      out = prev;
    }
  };

  /**
   * Slime+ (2.26.7): sounds of the golden button, the Slime+ window, the gold flash and the tour.
   * window.sfx.plus(kind) – kind: hover | open | tick | count | flash | star | step
   */
  const PLUS = {
    // a soft golden shimmer when the pointer touches the button you can afford
    hover(t) { shimmer(t, 0.45, 9, 3600, 0.018); bell(t, N(28), 0.03, 0.7); },
    // the Slime+ window opens: a rising sweep into a warm major chord
    open(t) {
      riser(t, 0.45, 300, 2200, 0.05);
      pad(t + 0.38, [N(0), N(4), N(7), N(11), N(14)], 1.3, 0.024, 3000);
      [0, 4, 7, 12].forEach((s, i) => bell(t + 0.4 + i * 0.06, N(19 + s), 0.05, 1.2));
    },
    // one step of a number counting up
    tick(t) { tone(t, N(26), { gain: 0.05, dur: 0.05, to: N(31), glide: 0.04, attack: 0.002 }); },
    // the number arrived: a bright chime
    count(t) { [0, 7, 12, 16].forEach((s, i) => bell(t + i * 0.05, N(16 + s), 0.07, 1.1)); shimmer(t + 0.05, 0.6, 12, 3400, 0.02); },
    // the whole client lights up gold
    flash(t) {
      boom(t, 0.4, 0.8);
      noise(t, { type: 'highpass', freq: 2500, to: 9000, q: 0.5, gain: 0.12, attack: 0.002, dur: 0.8 });
      pad(t + 0.05, [N(-12), N(0), N(4), N(7), N(12), N(16)], 1.8, 0.03, 3200);
      [0, 4, 7, 12, 16, 19, 24].forEach((s, i) => bell(t + 0.08 + i * 0.07, N(12 + s), 0.06, 1.6));
      shimmer(t + 0.2, 1.6, 30, 3000, 0.025);
    },
    // a lock star bursts
    star(t) {
      noise(t, { type: 'bandpass', freq: 3000, to: 800, q: 1.2, gain: 0.12, attack: 0.001, dur: 0.18 });
      tone(t, N(24), { gain: 0.08, dur: 0.2, to: N(36), glide: 0.12, attack: 0.002 });
      bell(t + 0.04, N(31), 0.05, 0.8);
    },
    // Next in the tour
    step(t) { plop2(t, N(19), 0.09); bell(t + 0.04, N(26), 0.035, 0.6); },
  };
  sfx.plus = function plus(kind) {
    if (!sfx.allowed('plus') || !PLUS[kind] || !init()) return;
    if (ctx.state === 'suspended') ctx.resume();
    master.gain.value = vol();
    const prev = out;
    const o = ctx.createGain();
    o.gain.value = 1.2 * sfx.gain('plus');
    o.connect(bus);
    out = o;
    try { PLUS[kind](ctx.currentTime + 0.01); } finally { out = prev; }
  };

  /**
   * 2.30.1: the client tour (tour.js) – window.sfx.tour(kind), kind: open | step | done. Part of the Clicks group.
   */
  const TOUR = {
    // the welcome card: a soft rise into a bright chord
    open(t) { riser(t, 0.35, 380, 2000, 0.035); [0, 4, 7, 12].forEach((s, i) => bell(t + 0.3 + i * 0.07, N(14 + s), 0.045, 1.1)); },
    // the spotlight moves on
    step(t) { plop2(t, N(17), 0.08); bell(t + 0.05, N(24), 0.03, 0.5); },
    // the last card: a little fanfare
    done(t) { [0, 4, 7, 12, 16].forEach((s, i) => bell(t + i * 0.07, N(12 + s), 0.06, 1.3)); shimmer(t + 0.15, 1.1, 18, 3200, 0.02); },
  };
  sfx.tour = function tour(kind) {
    if (!sfx.allowed('ui') || !TOUR[kind] || !init()) return;
    if (ctx.state === 'suspended') ctx.resume();
    master.gain.value = vol();
    const prev = out;
    const o = ctx.createGain();
    o.gain.value = 1.1 * sfx.gain('ui');
    o.connect(bus);
    out = o;
    try { TOUR[kind](ctx.currentTime + 0.01); } finally { out = prev; }
  };

  window.sfx = sfx;
})();
