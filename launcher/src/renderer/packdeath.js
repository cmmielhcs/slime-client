/* Slime Client – the four pack deaths (Angel Ascension, Phoenix Rebirth, Void Collapse, Emerald Burst) for the
   launcher previews: a port of the mod's PackDeath.java (same timings, poses and particles). The real skinview3d
   player is posed instead of the mod's ghost body. window.PackDeath.create(kind) makes one effect:
     effect.step(dt)      advances it
     effect.pose()        the player rig this frame (page space: pixels, feet at 0, +y up, facing +z)
     effect.draw(cam)     what to draw, in page pixels around the feet; cam = the camera in that space
       polys:   { pts: [[x, y, z] x4], colors: [rgba], solid } – additive unless solid
       sprites: { x, y, z, size, rot, alpha, glow, cell, rgb } (fx atlas) | { ..., img, src, squash } | { ..., fill, round } */
(function () {
  const TAU = Math.PI * 2, GLOW_C = 0;
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const vsm = (x) => { x = clamp(x, 0, 1); return x * x * (3 - 2 * x); };
  const smooth = (a, b, x) => vsm((x - a) / (b - a));
  const easeBack = (u) => 1 + 2.7 * Math.pow(u - 1, 3) + 1.7 * Math.pow(u - 1, 2);
  const norm = (v) => { const l = Math.hypot(v[0], v[1], v[2]) || 1; return [v[0] / l, v[1] / l, v[2] / l]; };
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];

  const O_RISE = 0.5, O_BURST = 3.1, O_LIFT = 30;
  const T_BURST = 0.35, T_RISE = 3.8, T_ASH = 4.1;
  const V_OPEN = 1.0, V_PULL = 3.7, V_COLL = 4.5;
  const VH = [-17, 17, 0], VN = norm([0.3, 0.85, 0.4]), VU = norm(cross(VN, [0, 1, 0])), VV = norm(cross(VN, VU));
  const E_BURST = 0.95, E_PICK = 4.0, E_GRAV = 78;
  const DURATION = { ascension: 4.8, rebirth: 5.6, void: 4.9, emerald: 5.7, frostgrave: 4.7, lastoath: 4.5 };
  const I_FREEZE = 0.9, I_SOLID = 1.8, I_SHATTER = 2.4, I_MELT = 3.9;
  const K_HIT = 0.5, K_KNEEL = 1.3, K_BURST = 3.2, K_END = 4.5;
  const GOLD = ['#8a5a1c', '#d9a23a', '#ffd86a', '#fff4cc'];
  const PARTICLE = [200, 120, 32, 64];
  const VOID_COLS = ['#7a5640', '#4a3a8f', '#b48cff', '#241640', '#5a3d2c'];

  const rgba = (a, r, g, b) => [Math.round(clamp(r, 0, 1) * 255), Math.round(clamp(g, 0, 1) * 255), Math.round(clamp(b, 0, 1) * 255), clamp(a, 0, 1)];
  const hex = (a, rgb) => [(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, clamp(a, 0, 1)];

  /** The player matrix of PackDeath.playerMatrix: translate · rotZ · rotX · rotY · scale. */
  function pm(p, v) {
    let [x, y, z] = [v[0] * p.sx, v[1] * p.sy, v[2] * p.sz];
    let c = Math.cos(p.ry), s = Math.sin(p.ry);
    [x, z] = [x * c + z * s, -x * s + z * c];
    c = Math.cos(p.rx); s = Math.sin(p.rx);
    [y, z] = [y * c - z * s, y * s + z * c];
    c = Math.cos(p.rz); s = Math.sin(p.rz);
    [x, y] = [x * c - y * s, x * s + y * c];
    return [x + p.px, y + p.py, z + p.pz];
  }

  function pose(e) {
    const t = e.t;
    const p = { px: 0, py: 0, pz: 0, rx: 0, ry: 0, rz: 0, sx: 1, sy: 1, sz: 1, headX: 0, headY: Math.sin(t * 0.7) * 0.06,
      armRX: 0, armRZ: 0.05, armLX: 0, armLZ: -0.05, legRX: 0, legLX: 0, cs: 1, er: 0, eg: 0, eb: 0, bodyVisible: true };
    if (e.kind === 'ascension') {
      const rising = t < O_BURST;
      const u = rising && t >= O_RISE ? clamp((t - O_RISE) / (O_BURST - O_RISE), 0, 1) : 0, ue = u * u * (3 - 2 * u);
      const pre = vsm(t / O_RISE);
      p.py = rising ? O_LIFT * ue : 0;
      p.rx = rising ? -0.22 * ue : 0;
      p.ry = rising ? ue * 2.4 + Math.sin(t * 2.2) * 0.06 * ue : 0;
      const open = rising ? Math.max(pre * 0.4, ue) : 0;
      p.armRZ = 0.05 - 1.45 * open;
      p.armLZ = -0.05 + 1.45 * open;
      p.armRX = rising ? -0.25 * ue + Math.sin(t * 9) * 0.04 * ue : 0;
      p.armLX = rising ? -0.25 * ue - Math.sin(t * 9) * 0.04 * ue : 0;
      p.legRX = rising ? 0.18 * ue + Math.sin(t * 5) * 0.05 * ue : 0;
      p.legLX = rising ? -0.12 * ue - Math.sin(t * 5) * 0.05 * ue : 0;
      p.headX = rising ? -0.5 * ue : 0;
      const glow = rising ? ue : 0;
      p.er = 0.5 * glow; p.eg = 0.55 * glow; p.eb = 0.7 * glow;
      p.bodyVisible = rising;
      p.cs = t < O_BURST ? 1 : Math.max(0, 1 - (t - O_BURST) / 0.15);
    } else if (e.kind === 'rebirth') {
      const half = Math.PI / 2;
      let a = -half;
      if (t < 0.7) a = -half * (t / 0.7) * (t / 0.7);
      else if (t < 1.1) a += Math.sin(((t - 0.7) / 0.4) * Math.PI) * 0.12;
      p.rx = a;
      p.py = 2.2 * Math.sin(Math.min(Math.abs(a), half));
      p.armLX = -0.31;
      p.cs = t < T_BURST ? 1 : Math.max(0, 1 - (t - T_BURST) / 0.15);
      p.bodyVisible = t < T_ASH;
      const em = Math.max(Math.max(0, 1 - t / 0.6) * 0.55, vsm((t - (T_ASH - 0.8)) / 0.8) * 0.9);
      p.er = em; p.eg = em * 0.42; p.eb = em * 0.04;
    } else if (e.kind === 'void') {
      const k = clamp((t - V_OPEN) / (V_PULL - V_OPEN), 0, 1), ek = Math.pow(k, 2.2);
      if (t < V_COLL) {
        const shake = t < V_OPEN ? 0.22 * Math.sin(t * 70) * vsm(t / V_OPEN) : 0;
        const ang = k * 7 + k * k * 14;
        const swirl = 15 * Math.sin(Math.PI * Math.pow(k, 0.8)) * (1 - 0.55 * k);
        const sw1 = Math.cos(ang) * swirl, sw2 = Math.sin(ang) * swirl;
        const lift = vsm(Math.min(1, k * 1.6)) * 5;
        p.px = VH[0] * ek + VU[0] * sw1 + VV[0] * sw2 + shake;
        p.py = (VH[1] - 12) * ek + lift * (1 - ek) + VU[1] * sw1 + VV[1] * sw2;
        p.pz = VH[2] * ek + VU[2] * sw1 + VV[2] * sw2;
        p.rz = 1.1 * vsm(k * 1.4) + Math.sin(ang * 0.5) * 0.35 * k;
        p.rx = Math.sin(ang * 0.8) * 0.9 * k + k * k * 9;
        p.ry = k * 4 + k * k * 30;
        const shr = 1 - vsm((k - 0.72) / 0.28), stretch = 1 + 0.55 * k * k, squeeze = 1 - 0.28 * Math.pow(k, 1.2);
        p.sx = p.sz = squeeze * shr; p.sy = stretch * shr;
        p.armRX = -2.7 * vsm(k * 1.5) + Math.sin(t * 18) * 0.5 * k;
        p.armLX = -2.3 * vsm(k * 1.5) + Math.sin(t * 16 + 1) * 0.5 * k;
        p.armRZ = 0.05 - 1.2 * vsm(k * 1.3);
        p.armLZ = -0.05 + 1.2 * vsm(k * 1.3);
        p.legRX = Math.sin(t * 14) * 0.9 * k;
        p.legLX = -Math.sin(t * 14) * 0.9 * k;
        p.headX = -0.5 * k;
      } else {
        p.bodyVisible = false;
      }
      const em = t < V_COLL ? 0.5 * vsm(k * 1.2) : 0;
      p.er = em * 0.55; p.eg = em * 0.2; p.eb = em;
    } else if (e.kind === 'frostgrave') {
      p.armLX = -0.31;
      const f = vsm(t / I_FREEZE);
      if (t < I_SHATTER) {
        p.er = 0.22 * f; p.eg = 0.48 * f; p.eb = 0.8 * f;
        p.armRZ = 0.05 - 0.55 * f; p.armLZ = -0.05 + 0.55 * f; p.armRX = -0.6 * f; p.armLX = -0.6 * f; p.headX = -0.3 * f;
        const shiver = t < I_SOLID ? (1 - vsm((t - I_FREEZE) / 0.6)) * f : 0;
        p.px = Math.sin(t * 70) * 0.18 * shiver;
      } else p.bodyVisible = false;
    } else if (e.kind === 'lastoath') {
      p.armLX = -0.31;
      if (t < K_HIT) {
        const k = t / K_HIT;
        p.rx = -0.28 * Math.sin(Math.PI * k); p.pz = -1.6 * Math.sin(Math.PI * k * 0.5);
        p.armRX = p.armLX = -0.5 * Math.sin(Math.PI * k);
        p.er = 0.8 * (1 - k); p.eg = p.eb = 0.05 * (1 - k);
      } else {
        const k = vsm((t - K_HIT) / (K_KNEEL - K_HIT)), grab = vsm((t - 1.0) / 0.4), g = vsm((t - 1.4) / 1.6);
        p.pz = -1.6 * (1 - k); p.py = -9.5 * k; p.legRX = p.legLX = 1.4 * k; p.rx = 0.1 * k; p.headX = 0.45 * k;
        p.armRX = p.armLX = -1.15 * grab; p.armRZ = 0.05 + 0.12 * grab; p.armLZ = -0.05 - 0.12 * grab;
        if (t < K_BURST) { p.er = 0.85 * g; p.eg = 0.62 * g; p.eb = 0.2 * g; p.px = Math.sin(t * 60) * 0.12 * g; }
      }
      if (t >= K_BURST) {
        const sc = t < K_BURST + 0.15 ? 1 - (t - K_BURST) / 0.15 : 0;
        p.sx = p.sy = p.sz = Math.max(0.0001, sc);
        p.bodyVisible = sc > 0.001;
      }
    } else { // emerald
      p.armLX = -0.31;
      if (t < E_BURST) {
        const k = t / E_BURST, gk = vsm((k - 0.2) / 0.8);
        p.px = Math.sin(t * 90) * 0.28 * vsm(k * 2);
        p.pz = Math.cos(t * 77) * 0.2 * vsm(k * 2);
        p.py = 3 * vsm(k);
        p.sx = p.sy = p.sz = 1 + 0.06 * Math.sin(t * 34) * k;
        p.er = 0.7 * (1 - vsm((k - 0.2) / 0.6)) * vsm(k * 4);
        p.eg = 0.95 * gk; p.eb = 0.4 * gk;
      } else {
        p.bodyVisible = false;
      }
    }
    return p;
  }

  /** The knight's sword on the back of the posed player (page space). */
  function swordOnBack(p) {
    return new window.Packs2.M().t(p.px, p.py, p.pz).rz(p.rz).rx(p.rx).ry(p.ry).s(p.sx, p.sy, p.sz).t(0, 24, -2).rx(0.06).t(-5.0, -1.8, -1.6).rz(0.6);
  }

  function create(kind) {
    const e = { kind, t: 0, burst: false, shed: 0, shockT: -1, vSpawn: 0, bursts: [], gems: [], bits: [], shards: [], sparkAcc: 0, burst2: false, swordStart: null };
    const rf = Math.random;

    /** A point on the posed wings (the mod samples a real feather; a spread behind the back looks the same). */
    const wingPoint = (p, s) => {
      const side = rf() < 0.5 ? -1 : 1, span = 4 + s * 30 * p.cs;
      return pm(p, [side * span, 18 + s * 18 * p.cs + (rf() - 0.5) * 8, -3 - s * 4]);
    };
    const emit = (pos, center, power) => {
      if (e.bursts.length >= 220) return;
      let d = [pos[0] - center[0], pos[1] - center[1], pos[2] - center[2]];
      if (Math.hypot(...d) < 0.1) d = [rf() - 0.5, 0.5, rf() - 0.5];
      d = norm(d);
      const m = power * (0.5 + rf());
      e.bursts.push({ p: [...pos], v: [(d[0] + (rf() - 0.5) * 0.7) * m, (d[1] + 0.35 + (rf() - 0.5) * 0.7) * m, (d[2] + (rf() - 0.5) * 0.7) * m],
        spin: [(rf() - 0.5) * 16, (rf() - 0.5) * 16, (rf() - 0.5) * 16], rot: [rf() * TAU, rf() * TAU, rf() * TAU],
        age: 0, life: 2.6 + rf() * 1.6, size: 1.3 + rf() * 1.5 });
    };
    const burst = (p, center) => {
      for (let n = 0; n < 72; n++) emit(wingPoint(p, 0.1 + rf() * 0.9), center, 36);
      for (let i = 0; i < 22; i++) { const a = rf() * TAU; emit(pm(p, [Math.cos(a) * 5.6, 35.6, Math.sin(a) * 5.6]), center, 30); }
      for (let i = 0; i < 26; i++) emit(pm(p, [(rf() - 0.5) * 9, 16 + (rf() - 0.5) * 15, -2.5]), center, 28);
      for (let i = 0; i < 34; i++) emit(pm(p, [(rf() - 0.5) * 7, 4 + rf() * 24, (rf() - 0.5) * 3]), center, 34);
    };

    function step(dt) {
      dt = Math.min(dt, 0.05);
      const t0 = e.t;
      e.t += dt;
      const t = e.t, p = pose(e);
      if (e.shockT >= 0) e.shockT += dt;
      if (kind === 'ascension') {
        const rising = t < O_BURST, u = rising && t >= O_RISE ? clamp((t - O_RISE) / (O_BURST - O_RISE), 0, 1) : 0, ue = u * u * (3 - 2 * u);
        if (rising && u > 0) {
          e.shed += dt * (12 + 14 * ue);
          while (e.shed >= 1) { e.shed -= 1; emit(wingPoint(p, 0.2 + rf() * 0.8), [0, 16 + p.py, 0], 5); }
        }
        if (!e.burst && t >= O_BURST) { e.burst = true; burst(p, [0, 16 + O_LIFT, 0]); e.shockT = 0; }
      } else if (kind === 'rebirth') {
        if (!e.burst && t >= T_BURST) { e.burst = true; burst(p, [0, 16, 0]); e.shockT = 0; }
        if (t0 < T_ASH && t >= T_ASH) {
          for (let i = 0; i < 60; i++) {
            const at = pm(p, [(rf() - 0.5) * 8, 2 + rf() * 28, (rf() - 0.5) * 4]);
            emit(at, [at[0], 0, at[2]], 9);
          }
        }
      } else if (kind === 'void') {
        const k = clamp((t - V_OPEN) / (V_PULL - V_OPEN), 0, 1);
        if (t > V_OPEN * 0.8 && t < V_PULL - 0.35) {
          e.vSpawn += dt * (30 + 60 * k);
          while (e.vSpawn >= 1) {
            e.vSpawn -= 1;
            if (e.bits.length < 130) {
              const start = [p.px + (rf() - 0.5) * 5, p.py + 3 + rf() * 24 * Math.min(1.2, p.sy), p.pz + (rf() - 0.5) * 3];
              e.bits.push({ start, p: [...start], a0: rf() * TAU, r0: 7 + rf() * 7, h: (rf() - 0.5) * 4, size: 0.7 + rf() * 1.3,
                life: 1.3 + rf() * 0.8, age: 0, rot: rf() * TAU, spin: (rf() - 0.5) * 10, color: VOID_COLS[e.bits.length % VOID_COLS.length] });
            }
          }
        }
        for (let i = e.bits.length - 1; i >= 0; i--) {
          const b = e.bits[i];
          b.age += dt;
          const kk = b.age / b.life;
          if (kk >= 1) { e.bits.splice(i, 1); continue; }
          const r = b.r0 * Math.pow(1 - kk, 1.5), a = b.a0 + kk * 5.5 + kk * kk * 9, hh = b.h * (1 - kk);
          const to = [0, 1, 2].map((j) => VU[j] * Math.cos(a) * r + VV[j] * Math.sin(a) * r + VN[j] * hh + VH[j]);
          const f = vsm(b.age / 0.6);
          b.p = [0, 1, 2].map((j) => b.start[j] + (to[j] - b.start[j]) * f);
          b.rot += b.spin * dt;
        }
      } else if (kind === 'emerald' && t >= E_BURST) {
        if (!e.burst) {
          e.burst = true;
          for (let i = 0; i < 90; i++) {
            const ang = rf() * TAU, hs = 3 + Math.pow(rf(), 0.7) * 17;
            e.gems.push({ delay: rf() * 0.75, size: 0.85 + rf() * 0.5, ph: rf() * TAU, spin: 3 + rf() * 6, state: 0, live: true, visible: false,
              v: [Math.cos(ang) * hs, 26 + rf() * 34, Math.sin(ang) * hs], p: [(rf() - 0.5) * 8, 5 + rf() * 26, (rf() - 0.5) * 4],
              rotY: rf() * TAU, scale: 0, pick: 0, homeAge: 0 });
          }
          e.shockT = 0;
        }
        gems(dt, t);
      }
      if (kind === 'frostgrave') {
        if (!e.burst && t >= I_SHATTER) {
          e.burst = true; e.shockT = 0;
          for (let i = 0; i < 80; i++) {
            const bx = (rf() - 0.5) * 14, by = rf() * 33, bz = (rf() - 0.5) * 10;
            e.shards.push({ p: [bx, by + 0.5, bz], v: [bx * (1.2 + rf() * 1.4), 3 + rf() * 12, bz * (1.2 + rf() * 1.4)], spin: [(rf() - 0.5) * 12, (rf() - 0.5) * 12, (rf() - 0.5) * 12], rot: [0, 0, 0], size: 0.5 + rf() * 1.3, rest: false });
          }
        }
        for (const s of e.shards) {
          if (!s.rest) {
            s.v[1] -= dt * 42;
            for (let j = 0; j < 3; j++) { s.p[j] += s.v[j] * dt; s.rot[j] += s.spin[j] * dt; }
            if (s.p[1] < s.size * 0.5) { s.p[1] = s.size * 0.5; s.v[1] *= -0.32; s.v[0] *= 0.6; s.v[2] *= 0.6; s.spin = s.spin.map((c) => c * 0.5); if (Math.abs(s.v[1]) < 2) s.rest = true; }
          } else { s.p[0] += s.v[0] * dt; s.p[2] += s.v[2] * dt; s.v = s.v.map((c) => c * (1 - dt * 2.5)); }
        }
      } else if (kind === 'lastoath') {
        const gold = (x, y, z, vx, vy, vz, life, size) => { if (e.shards.length < 200) e.shards.push({ p: [x, y, z], v: [vx, vy, vz], rot: rf() * TAU, spin: (rf() - 0.5) * 6, age: 0, life, size, color: GOLD[e.shards.length % 4] }); };
        if (t < 0.35) e.swordStart = swordOnBack(p);
        if (!e.burst2 && t >= 1.1) { e.burst2 = true; for (let i = 0; i < 14; i++) { const a = rf() * 6.28; gold(0, 0.5, 9, Math.cos(a) * 8, 3 + rf() * 4, Math.sin(a) * 8, 0.9 + rf() * 0.5, 0.7); } }
        if (t >= K_HIT && t < K_BURST) {
          const g = vsm((t - 1.4) / 1.6);
          e.sparkAcc += dt * (6 + 30 * g);
          while (e.sparkAcc >= 1) { e.sparkAcc -= 1; const a = rf() * 6.28, r = 3 + rf() * 6; gold(Math.cos(a) * r, 1 + rf() * 12, Math.sin(a) * r, 0, 4 + rf() * 5, 0, 1.2 + rf() * 0.8, 0.5 + rf() * 0.4); }
        }
        if (!e.burst && t >= K_BURST) {
          e.burst = true; e.shockT = 0;
          for (let i = 0; i < 60; i++) { const bx = (rf() - 0.5) * 8, by = rf() * 22, bz = (rf() - 0.5) * 6; gold(bx, by + 1, bz, bx * 1.8, 4 + rf() * 9, bz * 1.8, 1.6 + rf() * 1.2, 0.8 + rf() * 0.8); }
        }
        for (let i = e.shards.length - 1; i >= 0; i--) {
          const s = e.shards[i];
          s.age += dt;
          if (s.age >= s.life) { e.shards.splice(i, 1); continue; }
          s.v = s.v.map((c) => c * (1 - dt * 1.6)); s.v[1] += dt * 5;
          for (let j = 0; j < 3; j++) s.p[j] += s.v[j] * dt;
          s.rot += s.spin * dt;
        }
      }
      // falling feathers / sparks
      const drag = Math.exp(-0.9 * dt), grav = kind === 'rebirth' ? 16 : 26;
      for (let i = e.bursts.length - 1; i >= 0; i--) {
        const b = e.bursts[i];
        b.age += dt;
        if (b.age >= b.life) { e.bursts.splice(i, 1); continue; }
        if (b.p[1] > 0.12) {
          b.v = b.v.map((c) => c * drag);
          b.v[1] -= grav * dt;
          for (let j = 0; j < 3; j++) { b.p[j] += b.v[j] * dt; b.rot[j] += b.spin[j] * dt; }
          if (b.p[1] <= 0.12) { b.p[1] = 0.12; b.v = [0, 0, 0]; b.rot = [-Math.PI / 2, 0, rf() * TAU]; }
        }
      }
    }

    function gems(dt, t) {
      const tb = t - E_BURST, home = [0, 14, 0];
      for (const g of e.gems) {
        if (!g.live) continue;
        if (g.state === 0) {
          if (tb < g.delay) continue;
          g.state = 1; g.visible = true; g.pick = E_PICK + rf() * 0.6;
        }
        if ((g.state === 1 || g.state === 2) && t >= g.pick) { g.state = 3; g.homeAge = 0; }
        if (g.state === 1) {
          g.v[1] -= E_GRAV * dt;
          for (let j = 0; j < 3; j++) g.p[j] += g.v[j] * dt;
          g.rotY += g.spin * dt;
          if (g.p[1] <= 1.6 && g.v[1] < 0) {
            g.p[1] = 1.6;
            if (Math.abs(g.v[1]) > 7) { g.v[1] = -g.v[1] * 0.42; g.v[0] *= 0.68; g.v[2] *= 0.68; } else { g.v = [0, 0, 0]; g.state = 2; g.spin = 1.7; }
          }
          g.scale = g.size * Math.min(1, (tb - g.delay) * 10);
        } else if (g.state === 2) {
          g.p[1] = 2.4 + 0.5 * Math.sin(t * 2.6 + g.ph);
          g.rotY += 1.7 * dt;
        } else if (g.state === 3) {
          g.homeAge += dt;
          const d = [home[0] - g.p[0], home[1] - g.p[1], home[2] - g.p[2]], len = Math.hypot(...d), sp = 40 + 260 * g.homeAge * g.homeAge;
          if (len < 1.6) { g.live = false; continue; }
          const k = Math.min(len, sp * dt) / len;
          for (let j = 0; j < 3; j++) g.p[j] += d[j] * k;
          g.rotY += 9 * dt;
          g.scale = g.size * Math.min(1, len / 9);
        }
      }
    }

    // ---------------------------------------------------------------- geometry (page pixels)
    /** A ring in a plane: centre c, axes ax/ay (unit), radius r0 → r1; col(r, a) gives each quad's colour. */
    function ring(polys, c, ax, ay, r0, r1, seg, rings, col, solid) {
      for (let j = 0; j < rings; j++) {
        const ra = r0 + ((r1 - r0) * j) / rings, rb = r0 + ((r1 - r0) * (j + 1)) / rings;
        for (let i = 0; i < seg; i++) {
          const a = (i * TAU) / seg, b = ((i + 1) * TAU) / seg;
          const P = (r, q) => [0, 1, 2].map((k) => c[k] + ax[k] * Math.cos(q) * r + ay[k] * Math.sin(q) * r);
          const cc = col((ra + rb) / 2, (a + b) / 2);
          if (cc[3] <= 0.003) continue;
          polys.push({ pts: [P(ra, a), P(ra, b), P(rb, b), P(rb, a)], colors: [cc], solid });
        }
      }
    }
    const FLOOR_X = [1, 0, 0], FLOOR_Y = [0, 0, 1];
    function facing(at, cam) {
      const d = [cam[0] - at[0], cam[1] - at[1], cam[2] - at[2]];
      const yaw = Math.atan2(d[0], d[2]), pitch = -Math.atan2(d[1], Math.hypot(d[0], d[2]));
      const cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
      return { x: [cy, 0, -sy], y: [sy * sp, cp, cy * sp] };
    }
    function shock(polys, dur, grow, alpha, rgb, add) {
      if (e.shockT < 0 || e.shockT >= dur) return;
      const kk = e.shockT / dur, s = 1 + kk * grow, c = hex(alpha * (1 - kk) * (1 - kk), rgb);
      ring(polys, [0, 1.1, 0], FLOOR_X, FLOOR_Y, 0.85 * s, s, 64, 1, () => c, !add);
    }

    /** Solid shapes (packs2.js) as flat-shaded polygons: faces turned away from the camera dropped, far ones first. */
    function solids(polys, quads, cam) {
      const list = [];
      for (const q of quads) {
        const c = [(q.pos[0] + q.pos[6]) / 2, (q.pos[1] + q.pos[7]) / 2, (q.pos[2] + q.pos[8]) / 2];
        const v = [cam[0] - c[0], cam[1] - c[1], cam[2] - c[2]];
        if (v[0] * q.n[0] + v[1] * q.n[1] + v[2] * q.n[2] < 0) continue;
        const l = q.bright ? 1 : 0.55 + 0.45 * Math.max(0, q.n[0] * 0.35 + q.n[1] * 0.85 + q.n[2] * 0.4);
        const col = [((q.color >>> 16) & 255) * l, ((q.color >>> 8) & 255) * l, (q.color & 255) * l, ((q.color >>> 24) & 255) / 255];
        list.push({ d: Math.hypot(...v), poly: { pts: [0, 1, 2, 3].map((k) => [q.pos[k * 3], q.pos[k * 3 + 1], q.pos[k * 3 + 2]]), colors: [col.map((x, i) => (i < 3 ? Math.round(x) : x))], solid: true } });
      }
      list.sort((a, b) => b.d - a.d);
      for (const x of list) polys.push(x.poly);
    }

    function draw(cam) {
      const t = e.t, polys = [], sprites = [];
      const sparks = kind === 'rebirth';
      for (const b of e.bursts) {
        const k = b.age / b.life, sc = b.size * Math.min(1, Math.min(b.age * 8, (1 - k) * 4));
        sprites.push({ x: b.p[0], y: b.p[1], z: b.p[2], size: 2 * sc, rot: b.rot[2], squash: Math.max(0.15, Math.abs(Math.cos(b.rot[0]))),
          alpha: 1, glow: sparks, img: sparks ? 'flames' : 'feathers', src: PARTICLE });
      }
      if (kind === 'ascension') {
        const rising = t < O_BURST, beamA = rising ? vsm(t / 0.9) : 1 - vsm((t - O_BURST) / 0.9);
        if (beamA > 0.01) {
          const uA = beamA * (1 + (t > O_BURST - 0.15 && t < O_BURST + 0.15 ? 1.2 : 0)), seg = 32, rows = 10;
          for (let j = 0; j < rows; j++) {
            const va = j / rows, vb = (j + 1) / rows, ra = 9.5 - 3 * va, rb = 9.5 - 3 * vb;
            for (let i = 0; i < seg; i++) {
              const ua = i / seg, ub = (i + 1) / seg, aa = ua * TAU, ab = ub * TAU;
              const streak = 0.55 + 0.45 * Math.sin(ua * 60 + t * 2) * Math.sin(ua * 23 - t * 3.1);
              const a = (0.10 + 0.55 * Math.pow(va, 1.6)) * (1 - smooth(0.85, 1, va)) * streak * uA;
              if (a < 0.01) continue;
              polys.push({ pts: [[Math.sin(aa) * ra, va * 110, Math.cos(aa) * ra], [Math.sin(ab) * ra, va * 110, Math.cos(ab) * ra],
                [Math.sin(ab) * rb, vb * 110, Math.cos(ab) * rb], [Math.sin(aa) * rb, vb * 110, Math.cos(aa) * rb]], colors: [rgba(a * 0.6, 0.78, 0.82, 1)] });
            }
          }
          const ga = beamA * 0.35 * (0.85 + 0.15 * Math.sin(t * 9)), gc = rgba(ga, 0xb9 / 255, 0xc2 / 255, 1);
          ring(polys, [0, 1.4, 0], FLOOR_X, FLOOR_Y, 0, 12 * (0.8 + 0.5 * beamA), 40, 1, () => gc);
        }
        shock(polys, 1.0, 38, 0.55, 0xdadae0, false);
      } else if (kind === 'rebirth') {
        shock(polys, 0.9, 30, 0.6, 0xffa23a, true);
        if (e.burst && t < T_RISE) {
          const flightT = Math.max(0, t - T_BURST), rise = clamp(flightT / 0.58, 0, 1), travel = clamp(flightT / 2.55, 0, 1);
          const fade = 1 - clamp((t - (T_RISE - 0.5)) / 0.5, 0, 1), y = 0.25 + 30 * (1 - Math.pow(1 - travel, 1.8));
          const frame = [0, 1, 2, 1][Math.floor(flightT * 6) % 4], s = 1.32 * (0.12 + 0.88 * rise) * fade;
          if (s > 0.001) sprites.push({ x: 0, y: y + 15 * s, z: 0, size: 30 * s, rot: 0, alpha: 1, glow: false, img: 'phoenix', src: [frame * 192, 0, 192, 192] });
        }
      } else if (kind === 'void') {
        let hs = t < V_OPEN ? easeBack(t / V_OPEN) : 1, flash = 0;
        if (t > V_PULL) { hs = 1 - vsm((t - V_PULL) / 0.7); flash = Math.sin(clamp((t - V_PULL) / 0.7, 0, 1) * Math.PI); }
        hs = Math.max(0.0001, hs * (1 + flash * 0.35 + 0.18 * clamp((t - V_OPEN) / (V_PULL - V_OPEN), 0, 1)));
        const uA = 1 + flash * 0.6;
        ring(polys, VH, VU, VV, 3.9 * hs, 11.5 * hs, 56, 8, (r, a) => {
          const rn = clamp((r / hs - 3.9) / 7.6, 0, 1);
          const s1 = Math.sin(a * 4 - t * 3.2 + rn * 13) * 0.5 + 0.5, s2 = Math.sin(a * 9 + t * 2.1 - rn * 24) * 0.5 + 0.5;
          const k = smooth(0, 0.07, rn) * (1 - smooth(0.45, 1, rn)) * (0.3 + 0.7 * (s1 * 0.6 + s2 * 0.4));
          const m1 = smooth(0, 0.3, rn), m2 = smooth(0.3, 1, rn);
          let cr = 1 - 0.34 * m1, cg = 0.93 - 0.63 * m1, cb = 1;
          cr += (0.2 - cr) * m2; cg += (0.06 - cg) * m2; cb += (0.5 - cb) * m2;
          return rgba(k * uA, cr * 1.5, cg * 1.5, cb * 1.5);
        });
        sprites.push({ x: VH[0], y: VH[1], z: VH[2], size: 44 * hs, rot: 0, alpha: 0.65, glow: true, cell: GLOW_C, rgb: 0x8c47ff });
        const f = facing(VH, cam), rc = rgba(Math.min(1, 0.7 + flash * 0.5), 0xe9 / 255, 0xdc / 255, 1);
        ring(polys, VH, f.x, f.y, 3.35 * hs, 3.95 * hs, 48, 1, () => rc);
        sprites.push({ x: VH[0], y: VH[1], z: VH[2], size: 6.6 * hs, rot: 0, alpha: 1, glow: false, fill: '#000', round: true, front: true });
        for (const b of e.bits) {
          const k = b.age / b.life, sc = b.size * Math.min(1, b.age * 8) * Math.min(1, (1 - k) * 3.5);
          sprites.push({ x: b.p[0], y: b.p[1], z: b.p[2], size: sc, rot: b.rot, alpha: 1, glow: false, fill: b.color });
        }
      } else if (kind === 'frostgrave' && window.Packs2) {
        const P = window.Packs2, M = P.M, q = [], o = new P.Shapes.Out(q);
        shock(polys, 1.0, 36, 0.7, 0xbfe6ff, true);
        const gk = t < I_MELT ? vsm(t / 0.8) : 1 - vsm((t - I_MELT) / 0.7);
        if (gk > 0.01) ring(polys, [0, 0.6, 0], FLOOR_X, FLOOR_Y, 0, 16 * (0.3 + 0.7 * gk), 40, 1, () => rgba(0.35 * gk, 0x9f / 255, 0xdc / 255, 1));
        for (let i = 0; i < 11; i++) {
          const a = (i / 11) * TAU + 0.3 * (i % 2), r = 7.5 + (i % 3) * 1.6, h = 4 + ((i * 7) % 5) * 1.4, w = 0.9 + (i % 2) * 0.5, tilt = 0.35 + (i % 3) * 0.12, d = (i % 4) * 0.12;
          const g = t < I_MELT ? vsm((t - d) / 0.7) : 1 - vsm((t - I_MELT - d * 0.5) / 0.6);
          if (g <= 0.01) continue;
          o.col(0xffe3f4ff, false);
          P.Shapes.spike(o, new M().t(Math.cos(a) * r, 0, Math.sin(a) * r).xyz(Math.sin(a) * tilt, 0, -Math.cos(a) * tilt).s(w * g, h * g, w * g));
        }
        for (const s of e.shards) {
          const melt = t < I_MELT ? 1 : Math.max(0, 1 - (t - I_MELT) / 0.7);
          if (melt <= 0) break;
          o.col(P.Shapes.alpha(0xd6f1ff, 0.9), false);
          P.Shapes.octa(o, new M().t(...s.p).xyz(...s.rot).s(s.size * 0.7 * melt, s.size * 1.3 * melt, s.size * 0.7 * melt));
        }
        solids(polys, q, cam);
        if (t < I_SHATTER) {
          const bk = vsm((t - I_FREEZE) / 0.6);
          if (bk > 0.01) {
            const crack = t > I_SOLID ? (t - I_SOLID) / (I_SHATTER - I_SOLID) : 0, b = [], ob = new P.Shapes.Out(b);
            ob.col(P.Shapes.alpha(P.Shapes.shade(0xa9dcff, 0.85 + 0.12 * (0.6 + crack * 1.2 * (0.5 + 0.5 * Math.sin(t * 40)))), 0.42), true);
            P.Shapes.box(ob, new M().t(Math.sin(t * 90) * 0.25 * crack, 0, 0).s(1 + Math.sin(t * 80) * 0.02 * crack, Math.max(0.001, bk), 1 + Math.cos(t * 73) * 0.02 * crack).t(0, 17.5, 0), 15, 35, 11);
            solids(polys, b, cam);
          }
        }
      } else if (kind === 'lastoath' && window.Packs2) {
        const P = window.Packs2, M = P.M;
        shock(polys, 1.0, 34, 0.65, 0xffe2a0, true);
        if (t >= K_HIT) {
          const ba = t < K_BURST ? vsm((t - 1.2) / 1.0) : 1 - vsm((t - K_BURST) / 1.0);
          if (ba > 0.01) {
            const uA = ba * (1 + (Math.abs(t - K_BURST) < 0.15 ? 1.4 : 0)), seg = 32, rows = 8;
            for (let j = 0; j < rows; j++) {
              const va = j / rows, vb = (j + 1) / rows, ra = 8 - 2.5 * va, rb = 8 - 2.5 * vb;
              for (let i = 0; i < seg; i++) {
                const ua = i / seg, ub = (i + 1) / seg, aa = ua * TAU, ab = ub * TAU;
                const streak = 0.55 + 0.45 * Math.sin(ua * 50 + t * 1.5) * Math.sin(ua * 19 - t * 2.3);
                const a = (0.12 + 0.5 * Math.pow(va, 1.4)) * (1 - smooth(0.85, 1, va)) * streak * uA;
                if (a < 0.01) continue;
                polys.push({ pts: [[Math.sin(aa) * ra, va * 100, Math.cos(aa) * ra], [Math.sin(ab) * ra, va * 100, Math.cos(ab) * ra],
                  [Math.sin(ab) * rb, vb * 100, Math.cos(ab) * rb], [Math.sin(aa) * rb, vb * 100, Math.cos(aa) * rb]], colors: [rgba(a * 0.6, 1, 0.82, 0.42)] });
              }
            }
          }
        }
        // the sword: off the back in a spinning arc into the ground in front, glowing there, fading at the end
        let sm;
        if (t < 0.35 || !e.swordStart) sm = swordOnBack(pose(e));
        else {
          const su = clamp((t - 0.35) / 0.75, 0, 1), se = su * su, eu = vsm(su), s0 = e.swordStart;
          const p0 = [s0.m[12], s0.m[13], s0.m[14]], p1 = [0, 8, 9];
          const pos = p0.map((v, i) => v + (p1[i] - v) * se);
          pos[1] += Math.sin(Math.PI * su) * 12;
          // the turn: from the back's tilt toward standing upright (a slight lean), spinning on the way
          sm = new M().t(...pos).rz(0.6 * (1 - eu) + 0.08 * eu).rx(eu * Math.PI * 4);
        }
        const fade = t > K_END - 0.5 ? Math.max(0, (K_END - t) / 0.5) : 1;
        if (fade > 0.01) {
          const q = [];
          P.Knight.swordModel(new P.Shapes.Out(q), sm.s(fade));
          solids(polys, q, cam);
        }
        for (const s of e.shards) {
          const k = s.age / s.life, sc = s.size * Math.min(1, Math.min(k * 8, (1 - k) * 2.5));
          sprites.push({ x: s.p[0], y: s.p[1], z: s.p[2], size: sc, rot: s.rot, alpha: 1, glow: false, fill: s.color });
        }
      } else {
        shock(polys, 1.0, 38, 0.6, 0x3dff8a, true);
        if (t >= E_BURST) {
          const uA = vsm((t - E_BURST) / 1.0) * (t < E_PICK ? 1 : Math.max(0, 1 - (t - E_PICK) / 1.4));
          if (uA > 0.01) ring(polys, [0, 1.3, 0], FLOOR_X, FLOOR_Y, 0, 42, 40, 8, (r) => rgba(Math.pow(Math.max(0, 1 - r / 42), 1.8) * 0.5 * uA, 0.25, 1, 0.55));
        }
        for (const g of e.gems) {
          if (!g.live || !g.visible || g.scale < 0.001) continue;
          sprites.push({ x: g.p[0], y: g.p[1] + 2.6 * g.scale, z: g.p[2], size: 5.2 * g.scale, rot: 0, squash: Math.max(0.12, Math.abs(Math.cos(g.rotY))), alpha: 1, glow: false, img: 'emerald', src: [0, 0, 16, 16] });
        }
      }
      return { polys, sprites };
    }

    return { step, draw, pose: () => pose(e), get t() { return e.t; }, get done() { return e.t >= DURATION[kind]; }, life: DURATION[kind] };
  }

  window.PackDeath = { create, handles: (kind) => kind in DURATION, set: (kind) => (kind === 'rebirth' ? 'phoenix' : kind === 'ascension' ? 'fallen' : null) };
})();
