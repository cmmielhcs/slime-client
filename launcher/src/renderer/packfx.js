/* Slime Client – the Fallen Angel / Phoenix pack (wings, halo / flame ring, feather shield) and the pixel auras for the
   launcher's 3D previews. The same port of the cosmetics preview page as FeatherPack.java / AuraFx.java in the mods:
   buildWing, buildHalo, buildShieldSet and the frame() animation with the page's numbers and seeds. Built on the
   three.js classes dress.js takes from skinview3d (K). Page space = skinview3d space: pixels, +y up, face toward +z. */
(function () {
  'use strict';
  const AT = 256, DOUBLE_SIDE = 2, NEAREST = 1003;
  const UVR = {
    bladeA: [0, 0, 40, 160], bladeB: [40, 0, 40, 160], bladeC: [80, 0, 40, 160], bladeD: [120, 0, 48, 160],
    scaleA: [168, 0, 40, 48], scaleB: [208, 0, 40, 48], spike: [168, 52, 32, 64], particle: [200, 120, 32, 64], plate: [0, 168, 96, 88], ring: [100, 168, 16, 16],
  };
  const lerp = (a, b, t) => a + (b - a) * t;
  function mulberry32(a) { return function () { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }

  function setBoxRect(g, r) {
    const uv = g.attributes.uv, u0 = r[0] / AT, u1 = (r[0] + r[2]) / AT, v0 = 1 - r[1] / AT, v1 = 1 - (r[1] + r[3]) / AT;
    for (let f = 0; f < 6; f++) { uv.setXY(f * 4, u0, v0); uv.setXY(f * 4 + 1, u1, v0); uv.setXY(f * 4 + 2, u0, v1); uv.setXY(f * 4 + 3, u1, v1); }
    uv.needsUpdate = true;
  }

  function kit(K, tex, glow) {
    const mat = new K.Mat({ map: tex, transparent: true, alphaTest: 0.35, side: DOUBLE_SIDE });
    if (glow && mat.emissive) { mat.emissive.setHex(0xffffff); mat.emissiveMap = tex; mat.emissiveIntensity = 0.8; }
    const group = () => new K.Group();
    /** A plane (thin box) with an atlas region; hanging = its top edge on the pivot. */
    const plane = (key, w, h, hanging) => {
      const g = new K.Box(w, h, 0.02);
      if (hanging) g.translate(0, -h / 2, 0);
      setBoxRect(g, UVR[key]);
      return new K.Mesh(g, mat);
    };
    const box = (key, w, h, d) => { const g = new K.Box(w, h, d); setBoxRect(g, UVR[key]); return new K.Mesh(g, mat); };
    const feather = (key, w, h, pos, rot) => {
      const piv = group(); piv.position.set(pos[0], pos[1], pos[2]); piv.rotation.set(rot[0], rot[1], rot[2]);
      piv.add(plane(key, w, h, true)); return piv;
    };
    return { mat, group, plane, box, feather };
  }

  /** Loads an image into a nearest-filtered texture of skinview3d's three.js. */
  function texture(K, src) {
    const img = new Image();
    const tex = new K.Tex(img);
    tex.colorSpace = 'srgb';
    img.onload = () => { tex.needsUpdate = true; };
    img.src = src;
    return tex;
  }

  // ------------------------------------------------------------------ wings
  function buildWing(k, P, side) {
    const irregular = P ? (side === 1 ? 1 : -1) : 0;
    const root = k.group();
    const arm = k.group(); arm.position.set(3.4, 5.5, 0); arm.rotation.set(-0.16 + irregular * 0.025, 0, P ? -0.16 + irregular * 0.035 : -0.5); root.add(arm);
    const prim = [], under = [], fringe = [], crest = [], outerL = [];
    const plate = k.plane('plate', P ? 10.8 : 10.6, 14.2, false); plate.position.z = -1.5; arm.add(plate);
    const bl = ['bladeA', 'bladeB', 'bladeC', 'bladeD'];
    for (let i = 0; i < 22; i++) {
      const t = i / 21;
      let rx = P ? 2.8 + 2.2 * t : 3.2 + 7 * t, ry = P ? 5.0 + 1.5 * t : 12.6 - 6.2 * Math.pow(t, 0.8);
      if (P) { rx += irregular * (0.22 * Math.sin(i * 1.7) + 0.10); ry += irregular * 0.38 * Math.sin(i * 1.31); }
      let th = P ? 0.1 + 1.5 * Math.pow(t, 0.9) : 0.0 + 0.26 * t + 0.22 * Math.pow(t, 3);
      if (P) th += irregular * 0.045 * Math.sin(i * 1.11);
      let L = P ? 11 + 11 * Math.pow(t, 0.9) : 11.5 + 10.5 * Math.pow(t, 0.85);
      if (P) { L *= 1 + irregular * 0.035 * Math.sin(i * 2.17); if (side === -1 && (i === 15 || i === 20)) L *= i === 15 ? 0.72 : 0.84; if (side === 1 && i === 18) L *= 1.16; }
      const w = (2.5 + 0.7 * (0.5 + 0.5 * Math.sin(i * 1.7))) * (P ? 1.15 : 1.3), pitch = 0.06 + 0.30 * t;
      const z = -0.2 - i * 0.012 - 0.013 * rx * rx + (P ? irregular * 0.07 * Math.sin(i * 1.3) : 0);
      const piv = k.feather(bl[i % 4], w, L, [rx, ry, z], [pitch, 0, th]); root.add(piv);
      prim.push({ piv, t, baseZ: th, baseX: pitch });
    }
    for (let u = 0; u < 14; u++) {
      const ut = u / 13;
      let urx = P ? lerp(2.6, 5.0, ut) : lerp(2.8, 9.6, ut), ury = P ? lerp(4.6, 6.2, ut) : lerp(11.6, 6.2, Math.pow(ut, 0.85));
      if (P) { urx += irregular * 0.16 * Math.sin(u * 1.4); ury += irregular * 0.24 * Math.cos(u * 1.15); }
      const uth = P ? 0.2 + 1.35 * Math.pow(ut, 0.9) : 0.06 + 0.26 * ut + 0.22 * Math.pow(ut, 3);
      let uL = P ? 10 + 8 * Math.pow(ut, 0.9) : (10.5 + 9 * Math.pow(ut, 0.85)) * 0.95; if (P) uL *= 1 + irregular * 0.025 * Math.sin(u * 2.2);
      const upitch = 0.10 + 0.30 * ut, uz = 0.45 - u * 0.01 - 0.011 * urx * urx;
      const piv = k.feather('bladeC', P ? 3.3 : 2.8, uL, [urx, ury, uz], [upitch, 0, uth]); root.add(piv);
      under.push({ piv, t: ut, baseZ: uth, baseX: upitch });
    }
    for (let f = 0; f < 12; f++) {
      const ft = f / 11;
      const piv = k.feather(f % 2 ? 'bladeB' : 'bladeC', (P ? 1.9 : 2.5) + 0.25 * Math.sin(f * 2.1), P ? lerp(3.6, 6.2, 0.5 + 0.5 * Math.sin(ft * 3.1)) : lerp(5.2, 9.8, 0.5 + 0.5 * Math.sin(ft * 3.1)),
        [lerp(0.8, 7.6, ft), lerp(-0.2, 2.8, ft), -1.2 - f * 0.01], [0.08, 0, P ? 0.50 + 0.50 * ft : lerp(0.05, 0.35, ft)]);
      root.add(piv); fringe.push(piv);
    }
    [[3, 3.2, 5.4], [4, 4.3, 3.0], [4, 4.5, 0.6], [4, 4.1, -1.8], [3, 3.1, -4.2]].forEach((row, kk, rows) => {
      const n = row[0], span = row[1], v = row[2];
      for (let j = 0; j < n; j++) {
        const s = n === 1 ? 0 : (j / (n - 1) - 0.5) * 2;
        const u = s * span * 0.5 * (P ? 1.55 : 1) + (P ? 2.2 : 0) + Math.sin(kk * 3 + j * 5) * 0.15 + (P ? irregular * 0.16 * Math.sin(kk * 4 + j * 2) : 0);
        const vv = v + Math.cos(kk * 2 + j * 3) * 0.15 + (P ? irregular * 0.15 * Math.cos(kk * 2 + j * 3) : 0);
        const cw = (3.0 + 0.25 * Math.sin(kk + j * 2)) * (P ? 1.0 : 1.3), ch = (5.0 + 0.4 * Math.cos(kk * 2 + j)) * 1.2;
        arm.add(k.feather((kk + j) % 2 ? 'scaleB' : 'scaleA', cw, ch, [u, vv, -1.7 - (rows.length - 1 - kk) * 0.18 - j * 0.02], [0.08 + kk * 0.05, 0, 0.5 + s * 0.24 + 0.06]));
      }
    });
    const CN = P ? 7 : 10;
    for (let c = 0; c < CN; c++) {
      const ct = c / (CN - 1);
      const cu = P ? lerp(-2.0, 2.2, ct) : lerp(-2.4, 2.6, ct), cv = 5.0 - Math.abs(ct - 0.5) * 1.4;
      const phi = P ? lerp(0.3, -0.6, ct) : lerp(0.5, -0.4, ct) + 0.08 * Math.sin(c * 1.9);
      const chh = P ? 2.2 + 1.6 * Math.sin(Math.PI * (0.15 + 0.7 * ct)) : (3.0 + 3.4 * Math.sin(Math.PI * (0.1 + 0.8 * ct))) * (0.85 + 0.15 * Math.sin(c * 2.3));
      const piv = k.feather('spike', P ? 1.7 : 2.3, chh, [cu, cv, -1.55 - c * 0.01], [0, 0, Math.PI + phi]); arm.add(piv);
      crest.push({ piv, base: Math.PI + phi });
    }
    if (P) {
      for (let o = 0; o < 16; o++) {
        const ot = o / 15;
        const orx = 3.4 + 2.4 * ot + irregular * 0.22 * Math.sin(o * 1.7), ory = 4.6 + 1.6 * ot + irregular * 0.22 * Math.cos(o * 1.25);
        const oth = 0.3 + 1.4 * Math.pow(ot, 0.9) + irregular * 0.035 * Math.sin(o * 1.13);
        let oL = (12 + 12 * Math.pow(ot, 0.9)) * (1 + irregular * 0.04 * Math.sin(o * 1.9)); if (side === -1 && o === 13) oL *= 0.74;
        const oz = -1.42 - o * 0.01 - 0.006 * orx * orx;
        const piv = k.feather(bl[(o + 2) % 4], 3.6, oL, [orx, ory, oz], [0.04 + 0.2 * ot, 0, oth]); root.add(piv);
        outerL.push({ piv, t: ot, baseZ: oth, baseX: 0.04 + 0.2 * ot });
      }
    }
    return { root, prim, under, fringe, crest, outerL };
  }

  /** Both wings of a set. tick(t, walk) animates them like the page (phase advances with walk). */
  function wings(K, set, src) {
    // The Chosen One: the fallen angel's shape, bigger, raised and wide open, glowing (FeatherPack.CHOSEN)
    const P = set === 'phoenix', C = set === 'chosen', k = kit(K, texture(K, src), P || C), group = k.group(), ws = [];
    for (const side of [1, -1]) {
      const outer = k.group(); outer.position.set(side * 1.3, 19.2, -2.3);
      const inner = k.group(); inner.scale.x = side; outer.add(inner);
      const w = buildWing(k, P, side); inner.add(w.root);
      outer.scale.setScalar(P ? 0.9 : C ? 1.5 : 1.3);
      w.outer = outer; w.side = side; group.add(outer); ws.push(w);
    }
    let phase = 0, last = 0;
    // the wings' idle actions (WingIdle: stretch, flaps, shake, sigh), not on the Chosen One's
    const idler = !C && window.Packs2 ? new window.Packs2.WingIdle() : null;
    const tick = (t, walk = 0) => {
      const dt = last ? Math.min(0.05, t - last) : 0; last = t;
      phase += dt * 7.2 * walk;
      const idle = 1 - walk, breathe = Math.sin(t * 1.3);
      const wio = idler ? idler.step(t, dt, walk, true) : { open: 0, spread: 0, flap: 0, shiver: 0, fan: 0 };
      const flap = (P ? 0.15 : 0.10) * Math.sin(2 * phase - 0.5) * walk + 0.025 * breathe * idle + wio.flap;
      const roll = (P ? 0.07 : 0.05) * Math.sin(2 * phase - 1.0) * walk + 0.01 * breathe * idle;
      const waveK = P ? 2.6 : 1;
      for (const w of ws) {
        w.outer.rotation.y = w.side * (Math.max(-0.06, (P ? 0.02 : C ? 0.26 : 0.42) + wio.open) + flap);
        w.outer.rotation.z = w.side * ((P ? 0.12 : C ? 0.24 : 0.10) + wio.spread + roll);
        w.outer.rotation.x = -0.08 + 0.04 * Math.sin(2 * phase - 0.9) * walk;
        for (const f of w.prim) {
          const wave = (walk * 0.07 * Math.sin(2 * phase - 1.2 - f.t * 1.6) + idle * 0.02 * Math.sin(t * 1.3 - f.t * 1.8)) * waveK;
          f.piv.rotation.z = f.baseZ + wave * (0.6 + f.t * 0.8) + wio.fan * (0.3 + f.t * 0.9) + wio.shiver * 0.07 * Math.sin(t * 44 + f.t * 9 + w.side);
          f.piv.rotation.x = f.baseX + walk * 0.05 * Math.sin(2 * phase - 1.0 - f.t * 2.2);
        }
        w.fringe.forEach((g, i) => { g.rotation.z = (0.05 + 0.3 * i / 11) + (walk * 0.06 * Math.sin(2 * phase - 1.4 - i * 0.3) + idle * 0.02 * Math.sin(t * 1.3 - i * 0.3)); });
        for (const f of w.under) {
          const wave = walk * 0.06 * Math.sin(2 * phase - 1.7 - f.t * 1.6) + idle * 0.018 * Math.sin(t * 1.3 - 0.7 - f.t * 1.8);
          f.piv.rotation.z = f.baseZ + wave * (0.6 + f.t * 0.8); f.piv.rotation.x = f.baseX + walk * 0.05 * Math.sin(2 * phase - 1.5 - f.t * 2.2);
        }
        w.crest.forEach((g, i) => { g.piv.rotation.z = g.base + walk * 0.03 * Math.sin(2 * phase - 0.6 - i * 0.4) + idle * 0.012 * Math.sin(t * 1.3 + i * 0.5); });
        for (const f of w.outerL) {
          const wave = walk * 0.06 * Math.sin(2 * phase - 1.0 - f.t * 1.8) + idle * 0.022 * Math.sin(t * 1.3 - 0.4 - f.t * 1.8);
          f.piv.rotation.z = f.baseZ + wave * (0.6 + f.t * 0.8); f.piv.rotation.x = f.baseX + walk * 0.05 * Math.sin(2 * phase - 0.8 - f.t * 2.2);
        }
      }
    };
    return { group, tick };
  }

  // ------------------------------------------------------------------ halo / ring of fire
  function halo(K, set, src) {
    const P = set === 'phoenix', k = kit(K, texture(K, src), P);
    const o = P ? { out: 20, outW: 2.0, outH: 3.6, up: 20, upW: 1.8, upH: 4.6 } : { out: 24, outW: 1.9, outH: 3.4, up: 16, upW: 1.6, upH: 2.8, broken: true };
    const R = 5.6, SEG = 16, group = k.group(), spin = k.group(); group.add(spin);
    const segLen = 2 * Math.PI * R / SEG * 1.06, brk = !!o.broken, rb = mulberry32(77), gap = { 3: 1, 4: 1, 9: 1, 10: 1, 11: 1 }, flames = [];
    for (let i = 0; i < SEG; i++) {
      const a = i / SEG * Math.PI * 2;
      if (brk && gap[i]) {
        if (i === 4 || i === 10) {
          const sm = k.box('ring', segLen * 0.4, 0.8, 0.9);
          sm.position.set(Math.cos(a) * R * 1.05, -1.8 - rb() * 1.4, Math.sin(a) * R * 1.05);
          sm.rotation.set(0.6 + rb() * 0.8, -(a + Math.PI / 2) + (rb() - 0.5), rb() * 1.3);
          spin.add(sm);
        }
        continue;
      }
      const m = k.box('ring', segLen, 0.8, 0.9);
      m.position.set(Math.cos(a) * R, 0, Math.sin(a) * R); m.rotation.y = -(a + Math.PI / 2);
      if (brk) {
        if (i === 2 || i === 5 || i === 8 || i === 12) m.scale.x = 0.55 + 0.2 * rb();
        m.position.y = (rb() - 0.5) * 0.6; m.rotation.z = (rb() - 0.5) * 0.4; m.rotation.x = (rb() - 0.5) * 0.3;
      }
      spin.add(m);
    }
    for (let i = 0; i < o.out; i++) {
      if (brk && ((i >= 4 && i <= 6) || (i >= 13 && i <= 17))) continue;
      const a = i / o.out * Math.PI * 2, dir = k.group();
      dir.position.set(Math.cos(a) * (R + 0.3), 0.15, Math.sin(a) * (R + 0.3)); dir.rotation.y = -a;
      const tl = k.group(); tl.rotation.x = i % 2 ? 0.65 : -0.65; dir.add(tl);
      const h = o.outH * (brk ? 0.55 + 0.55 * rb() : 1), rz = Math.PI / 2 - 0.28 + (brk ? (rb() - 0.5) * 0.5 : 0);
      tl.add(k.feather('bladeB', o.outW, h, [0, 0, 0], [0, 0, rz])); spin.add(dir);
    }
    for (let i = 0; i < o.up; i++) {
      if (brk && ((i >= 3 && i <= 4) || (i >= 9 && i <= 11))) continue;
      const a = (i + 0.5) / o.up * Math.PI * 2, dir = k.group();
      dir.position.set(Math.cos(a) * R, 0.3, Math.sin(a) * R); dir.rotation.y = -a;
      const h = o.upH * (brk ? 0.4 + 0.75 * rb() : 1), rz = Math.PI - 0.3 + (brk ? (rb() - 0.5) * 0.6 : 0);
      dir.add(k.feather('spike', o.upW, h, [0, 0, 0], [0, 0, rz])); spin.add(dir); flames.push(dir);
    }
    const tick = (t) => {
      spin.rotation.y = t * 0.5;
      group.position.y = 11.6 + Math.sin(t * 1.8) * 0.35; group.rotation.set(0.10, 0, Math.sin(t * 1.1) * 0.04);
      if (P) flames.forEach((d, i) => { d.scale.y = 1 + 0.3 * Math.sin(t * 7 + i * 1.7) + 0.12 * Math.sin(t * 13 + i * 0.9); d.scale.x = 1 + 0.12 * Math.sin(t * 9 + i * 2.3); });
    };
    return { group, tick };
  }

  // ------------------------------------------------------------------ shield
  // ------------------------------------------------------------------ the Trinity shield (The Chosen One)
  /** Same build as FeatherPack.trinity: a triangle point down in a gold frame, eye, turning runes, rays, feathers, motes. */
  function trinity(K, src) {
    const tex = texture(K, src), k = kit(K, tex, true), group = k.group(), body = k.group();
    body.scale.setScalar(0.74); group.add(body);
    const TAU = Math.PI * 2, R = 9.2, bl = ['bladeA', 'bladeB', 'bladeC', 'bladeD'];
    const c = [0, 1, 2].map((i) => { const a = -Math.PI / 2 + i * TAU / 3; return [Math.cos(a) * R, Math.sin(a) * R]; });
    const rays = [];
    for (let i = 0; i < 12; i++) {
      const piv = k.feather('spike', 1.3, 1, [0, 0, -0.55 - i * 0.004], [0, 0, 0]); body.add(piv); rays.push(piv);
    }
    const tufts = [];
    c.forEach((p, ci) => {
      const th = Math.atan2(p[1], p[0]);
      for (let j = 0; j < 5; j++) {
        const piv = k.feather(bl[(j + ci) % 4], 2.7, 8.6 - Math.abs(j - 2) * 1.5, [p[0] * 0.9, p[1] * 0.9, -0.3 - j * 0.02], [0.08, 0, 0]);
        body.add(piv); tufts.push({ piv, base: th + (j - 2) * 0.3 + Math.PI / 2, j, ci });
      }
    });
    const frame = (pts, w, d, z, parent) => {
      for (let i = 0; i < 3; i++) {
        const a = pts[i], b = pts[(i + 1) % 3], bar = k.box('ring', Math.hypot(b[0] - a[0], b[1] - a[1]) + w, w, d);
        bar.position.set((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, z); bar.rotation.z = Math.atan2(b[1] - a[1], b[0] - a[0]); parent.add(bar);
      }
    };
    frame(c, 1.5, 1.3, 0.25, body);
    const innerG = k.group(); innerG.position.z = 0.9; body.add(innerG);
    frame([0, 1, 2].map((i) => { const a = Math.PI / 2 + i * TAU / 3; return [Math.cos(a) * 4.9, Math.sin(a) * 4.9]; }), 0.7, 0.5, 0, innerG);
    // eye (atlas 120,168 32²) and the marble triangle (plate region) as custom geometry
    const uvPx = (u, v) => [u / AT, 1 - v / AT];
    const Geo = Object.getPrototypeOf(K.Box), Attr = K.attr;
    const flat = (pts, uvs, z) => {
      const g = new Geo(), pos = [], uv = [], nrm = [];
      for (const i of [0, 1, 2, 0, 2, 3].slice(0, pts.length === 3 ? 3 : 6)) { pos.push(pts[i][0], pts[i][1], z); uv.push(...uvPx(uvs[i][0], uvs[i][1])); nrm.push(0, 0, 1); }
      g.setAttribute('position', new Attr(new Float32Array(pos), 3)); g.setAttribute('uv', new Attr(new Float32Array(uv), 2)); g.setAttribute('normal', new Attr(new Float32Array(nrm), 3));
      return new K.Mesh(g, k.mat);
    };
    const PL = UVR.plate;
    body.add(flat(c, c.map((p) => [PL[0] + 8 + (p[0] / R * 0.5 + 0.5) * (PL[2] - 16), PL[1] + 6 + (0.5 - p[1] / R * 0.5) * (PL[3] - 12)]), 0));
    const eye = flat([[-2.6, 2.6], [2.6, 2.6], [2.6, -2.6], [-2.6, -2.6]], [[120, 168], [152, 168], [152, 200], [120, 200]], 0);
    eye.position.set(0, 0.4, 1.3); body.add(eye);
    const runes = k.group(); runes.position.z = -0.9; body.add(runes);
    for (let i = 0; i < 30; i++) {
      const a0 = i * TAU / 30, a1 = (i + 1) * TAU / 30, u0 = 120 + 128 * ((i % 15) / 15), u1 = u0 + 128 / 15;
      runes.add(flat([[Math.cos(a0) * 10.4, Math.sin(a0) * 10.4], [Math.cos(a1) * 10.4, Math.sin(a1) * 10.4], [Math.cos(a1) * 12.6, Math.sin(a1) * 12.6], [Math.cos(a0) * 12.6, Math.sin(a0) * 12.6]],
        [[u0, 246], [u1, 246], [u1, 214], [u0, 214]], 0));
    }
    const motes = [];
    for (let i = 0; i < 12; i++) { const m = k.box('ring', 0.7, 0.7, 0.7); body.add(m); motes.push(m); }
    const tick = (t) => {
      rays.forEach((r, i) => {
        const a = i * TAU / 12 + t * 0.12, len = 4 + 2.6 * (0.5 + 0.5 * Math.sin(t * 3 + i * 1.7));
        r.position.x = Math.cos(a) * 6; r.position.y = Math.sin(a) * 6; r.rotation.z = a + Math.PI / 2; r.scale.y = len;
      });
      for (const f of tufts) f.piv.rotation.z = f.base + 0.05 * Math.sin(t * 1.6 + f.j * 0.9 + f.ci * 2.1);
      innerG.rotation.z = -t * 0.7;
      runes.rotation.z = t * 0.35;
      const kk = (t / 3.7) % 1; eye.scale.y = kk < 0.06 ? 0.12 + 0.88 * Math.abs(Math.cos(kk / 0.06 * Math.PI)) : 1;
      motes.forEach((m, i) => {
        const q = (t * 0.3 + i / 12) % 1, s = Math.sin(Math.PI * q);
        m.position.set(Math.sin(i * 2.39) * (4 + (i % 3) * 2.5), -10 + q * 21, 1.6 + (i % 2) * 0.4); m.scale.setScalar(Math.max(0.01, s)); m.rotation.z = t * 2 + i;
      });
    };
    return { group, tick };
  }

  function shield(K, set, src) {
    if (set === 'chosen') return trinity(K, src);
    const P = set === 'phoenix', k = kit(K, texture(K, src), P), group = k.group(), feathers = [], shFlames = [];
    const RX = 7.4, RY = 11.6;
    const rimLen = (ps, fl) => {
      let lr = 1 / Math.sqrt(Math.pow(Math.sin(ps) / RX, 2) + Math.pow(Math.cos(ps) / RY, 2));
      if (Math.cos(ps) < 0) lr *= 0.86;
      if (fl) { const cy = Math.cos(ps); lr *= cy >= 0 ? 1 + cy * 0.10 : 1 + cy * 0.34; }
      return lr;
    };
    const fan = (n, off, scale, texFn, w, hf, z, tilt) => {
      for (let i = 0; i < n; i++) {
        const psi = (i + off) / n * Math.PI * 2, L = rimLen(psi, P) * scale;
        const dir = k.group(); dir.position.z = z + i * 0.012; dir.rotation.z = Math.PI - psi;
        const tl = k.group(); tl.rotation.x = tilt; dir.add(tl);
        tl.add(k.feather(texFn(i), w, L * hf, [0, 0, 0], [0, 0, 0])); group.add(dir);
        feathers.push({ dir, base: dir.rotation.z, i: i + n });
      }
    };
    fan(20, 0, 1, () => 'bladeD', 4.4, 1, 0, 0.35);
    fan(14, 0.5, 0.74, (i) => (i % 2 ? 'scaleB' : 'scaleA'), 4.6, 0.95, 0.6, 0.28);
    fan(8, 0.5, 0.36, () => 'scaleA', 3.0, 1, 1.2, 0.15);
    if (P) {
      const gem = k.box('ring', 3.4, 3.4, 0.35); gem.position.set(0, 0, 1.55); gem.rotation.z = Math.PI / 4; group.add(gem);
      group.add(k.feather('spike', 2.0, 4.6, [0, 1.9, 1.8], [0, 0, Math.PI]));
      group.add(k.feather('bladeD', 2.0, 3.5, [-0.95, 0.45, 1.85], [0, 0, Math.PI + 0.40]));
      group.add(k.feather('bladeD', 2.0, 3.5, [0.95, 0.45, 1.85], [0, 0, Math.PI - 0.40]));
      for (let q = 0; q < 11; q++) {
        const fps = (q / 10 - 0.5) * Math.PI, fL = rimLen(fps, true), frad = fL * 0.88;
        const fd = k.group(); fd.position.set(frad * Math.sin(fps), frad * Math.cos(fps), -fL * 0.12 + 0.25); fd.rotation.z = Math.PI - fps;
        const ftl = k.group(); ftl.rotation.x = 0.18; fd.add(ftl);
        ftl.add(k.feather('spike', 1.55, 3.2, [0, 0, 0], [0, 0, 0])); group.add(fd); shFlames.push(ftl);
      }
      group.scale.setScalar(0.76);
    } else {
      for (let b = 0; b < 2; b++) { const bm = k.box('ring', 3.4, 3.4, 0.9); bm.position.z = 1.7; bm.rotation.z = b ? Math.PI / 4 : 0; group.add(bm); }
    }
    const tick = (t) => {
      for (const f of feathers) f.dir.rotation.z = f.base + Math.sin(t * 1.6 + f.i * 0.6) * 0.012;
      shFlames.forEach((f, i) => { f.scale.y = 1 + 0.3 * Math.sin(t * 7 + i * 1.3) + 0.12 * Math.sin(t * 12 + i * 0.7); });
    };
    return { group, tick };
  }

  // (the auras are drawn by dress.js with aurafx.js)
  window.PackFx = { wings, halo, shield };
})();
