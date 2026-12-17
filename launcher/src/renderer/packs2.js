/* Slime Client – the second preview page's cosmetics for the launcher: Ice Dragon (wings of skin with the tail,
   horns, dragon-scale shield, snowflakes), Knight (helm, longsword, war horse), the Fallen Angel's raven with its
   soul harvest, and the wings' idle actions. A port of the mod's Shapes.java, IcePack.java, KnightPack.java,
   RavenPet.java and WingIdle.java (keep in sync). Everything is built as quads in the page's space (pixels, +y up,
   the player faces +z – skinview3d's own), { pos: [12], uv: [8], color: 0xAARRGGBB, bright, n: [3] }.
   window.Packs2 = { Shapes, Ice, Knight, Raven, WingIdle, mesh } */
(function () {
  // ------------------------------------------------------------------ a tiny column-major 4x4 matrix (JOML semantics: m = m * op)
  const ident = () => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
  function mul(a, b) {
    const r = new Array(16);
    for (let c = 0; c < 4; c++) for (let i = 0; i < 4; i++) {
      let s = 0;
      for (let k = 0; k < 4; k++) s += a[k * 4 + i] * b[c * 4 + k];
      r[c * 4 + i] = s;
    }
    return r;
  }
  const T = (x, y, z) => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1];
  const S3 = (x, y, z) => [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1];
  const RX = (a) => { const c = Math.cos(a), s = Math.sin(a); return [1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1]; };
  const RY = (a) => { const c = Math.cos(a), s = Math.sin(a); return [c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1]; };
  const RZ = (a) => { const c = Math.cos(a), s = Math.sin(a); return [c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]; };
  /** A chainable matrix: M(m).t(x, y, z).rx(a)... like JOML's Matrix4f. */
  class M {
    constructor(m) { this.m = m ? m.slice() : ident(); }
    c() { return new M(this.m); }
    t(x, y, z) { this.m = mul(this.m, T(x, y, z)); return this; }
    s(x, y = x, z = x) { this.m = mul(this.m, S3(x, y, z)); return this; }
    rx(a) { this.m = mul(this.m, RX(a)); return this; }
    ry(a) { this.m = mul(this.m, RY(a)); return this; }
    rz(a) { this.m = mul(this.m, RZ(a)); return this; }
    xyz(a, b, c) { return this.rx(a).ry(b).rz(c); }
    mulM(o) { this.m = mul(this.m, o.m); return this; }
    q(qx, qy, qz, qw) {
      const x2 = qx + qx, y2 = qy + qy, z2 = qz + qz, xx = qx * x2, xy = qx * y2, xz = qx * z2, yy = qy * y2, yz = qy * z2, zz = qz * z2, wx = qw * x2, wy = qw * y2, wz = qw * z2;
      this.m = mul(this.m, [1 - (yy + zz), xy + wz, xz - wy, 0, xy - wz, 1 - (xx + zz), yz + wx, 0, xz + wy, yz - wx, 1 - (xx + yy), 0, 0, 0, 0, 1]);
      return this;
    }
    p(x, y, z) {
      const m = this.m;
      return [m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13], m[2] * x + m[6] * y + m[10] * z + m[14]];
    }
  }
  const sin = Math.sin, cos = Math.cos, PI = Math.PI;
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const ease = (u) => { u = clamp(u, 0, 1); return u * u * (3 - 2 * u); };

  // ------------------------------------------------------------------ Shapes.java
  const WHITE = [241, 241, 14, 14];
  class Out {
    constructor(quads) { this.quads = quads; this.color = 0xffffffff; this.bright = false; this.u = (WHITE[0] + WHITE[2] / 2) / 256; this.v = (WHITE[1] + WHITE[3] / 2) / 256; }
    col(c, glow) { this.color = c >>> 0; if (glow !== undefined) this.bright = glow; return this; }
  }
  const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  function face(o, m, p, uv, ctr) {
    const a = m.p(...p[0]), b = m.p(...p[1]), c = m.p(...p[2]), d = p.length > 3 ? m.p(...p[3]) : c.slice();
    let n = cross(sub(b, a), sub(c, a));
    if (Math.hypot(...n) < 1e-9 && p.length > 3) n = cross(sub(c, a), sub(d, a));
    const l = Math.hypot(...n) || 1;
    n = n.map((v) => v / l);
    const vs = [a, b, c, d];
    let ord = [0, 1, 2, 3];
    if (ctr) {
      const cw = m.p(...ctr), fc = [(a[0] + b[0] + c[0] + d[0]) / 4 - cw[0], (a[1] + b[1] + c[1] + d[1]) / 4 - cw[1], (a[2] + b[2] + c[2] + d[2]) / 4 - cw[2]];
      if (fc[0] * n[0] + fc[1] * n[1] + fc[2] * n[2] < 0) { n = n.map((v) => -v); ord = p.length > 3 ? [3, 2, 1, 0] : [2, 1, 0, 0]; }
    }
    const q = { pos: new Array(12), uv: new Array(8), color: o.color, bright: o.bright, n };
    for (let k = 0; k < 4; k++) {
      const i = Math.min(ord[k], p.length - 1), v = vs[ord[k]];
      q.pos[k * 3] = v[0]; q.pos[k * 3 + 1] = v[1]; q.pos[k * 3 + 2] = v[2];
      q.uv[k * 2] = uv ? uv[i][0] : o.u; q.uv[k * 2 + 1] = uv ? uv[i][1] : o.v;
    }
    o.quads.push(q);
  }
  function face2(o, m, p, uv) {
    face(o, m, p, uv);
    face(o, m, p.slice().reverse(), uv ? uv.slice().reverse() : null);
  }
  const C0 = [0, 0, 0];
  const Shapes = {
    WHITE, Out, M,
    box(o, m, w, h, d) {
      const x = w / 2, y = h / 2, z = d / 2;
      face(o, m, [[x, y, z], [x, y, -z], [x, -y, -z], [x, -y, z]], null, C0);
      face(o, m, [[-x, y, -z], [-x, y, z], [-x, -y, z], [-x, -y, -z]], null, C0);
      face(o, m, [[-x, y, -z], [x, y, -z], [x, y, z], [-x, y, z]], null, C0);
      face(o, m, [[-x, -y, z], [x, -y, z], [x, -y, -z], [-x, -y, -z]], null, C0);
      face(o, m, [[-x, y, z], [x, y, z], [x, -y, z], [-x, -y, z]], null, C0);
      face(o, m, [[x, y, -z], [-x, y, -z], [-x, -y, -z], [x, -y, -z]], null, C0);
    },
    part(o, parent, sx, sy, sz, x, y, z, rx = 0, ry = 0, rz = 0) { Shapes.box(o, parent.c().t(x, y, z).xyz(rx, ry, rz), sx, sy, sz); },
    cylinder(o, m, rTop, rBot, seg) {
      const CC = [0, 0.5, 0];
      for (let i = 0; i < seg; i++) {
        const a0 = (i * PI * 2) / seg, a1 = ((i + 1) * PI * 2) / seg, s0 = sin(a0), c0 = cos(a0), s1 = sin(a1), c1 = cos(a1);
        if (rTop > 0) {
          face(o, m, [[s0 * rTop, 1, c0 * rTop], [s0 * rBot, 0, c0 * rBot], [s1 * rBot, 0, c1 * rBot], [s1 * rTop, 1, c1 * rTop]], null, CC);
          face(o, m, [[0, 1, 0], [s0 * rTop, 1, c0 * rTop], [s1 * rTop, 1, c1 * rTop]], null, CC);
        } else face(o, m, [[0, 1, 0], [s0 * rBot, 0, c0 * rBot], [s1 * rBot, 0, c1 * rBot]], null, CC);
        face(o, m, [[0, 0, 0], [s1 * rBot, 0, c1 * rBot], [s0 * rBot, 0, c0 * rBot]], null, CC);
      }
    },
    bone(o, m) { Shapes.cylinder(o, m, 0.62, 1, 6); },
    spike(o, m) { Shapes.cylinder(o, m, 0, 1, 5); },
    sphere(o, m, ws, hs) {
      const sp = (phi, th) => [-cos(phi) * sin(th), cos(th), sin(phi) * sin(th)];
      for (let j = 0; j < hs; j++) {
        const t0 = (j * PI) / hs, t1 = ((j + 1) * PI) / hs;
        for (let i = 0; i < ws; i++) {
          const p0 = (i * PI * 2) / ws, p1 = ((i + 1) * PI * 2) / ws, a = sp(p0, t0), b = sp(p0, t1), c = sp(p1, t1), d = sp(p1, t0);
          if (j === 0) face(o, m, [a, b, c], null, C0);
          else if (j === hs - 1) face(o, m, [a, b, d], null, C0);
          else face(o, m, [a, b, c, d], null, C0);
        }
      }
    },
    knot(o, m) { Shapes.sphere(o, m, 8, 6); },
    octa(o, m) {
      const v = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]];
      for (const t of [[0, 2, 4], [0, 4, 3], [0, 3, 5], [0, 5, 2], [1, 2, 5], [1, 5, 3], [1, 3, 4], [1, 4, 2]]) face(o, m, [v[t[0]], v[t[1]], v[t[2]]], null, C0);
    },
    ring(o, m, r0, r1, seg) {
      for (let i = 0; i < seg; i++) {
        const a0 = (i * PI * 2) / seg, a1 = ((i + 1) * PI * 2) / seg, c0 = cos(a0), s0 = sin(a0), c1 = cos(a1), s1 = sin(a1);
        if (r0 <= 0) face2(o, m, [[0, 0, 0], [c0 * r1, s0 * r1, 0], [c1 * r1, s1 * r1, 0]], null);
        else face2(o, m, [[c0 * r0, s0 * r0, 0], [c0 * r1, s0 * r1, 0], [c1 * r1, s1 * r1, 0], [c1 * r0, s1 * r0, 0]], null);
      }
    },
    fan(o, m, pts, uv) { for (let k = 1; k < pts.length - 1; k++) face2(o, m, [pts[0], pts[k], pts[k + 1]], uv ? [uv[0], uv[k], uv[k + 1]] : null); },
    face, face2,
    aim(parent, a, b, rad) {
      let d = [b[0] - a[0], b[1] - a[1], b[2] - a[2]];
      let len = Math.hypot(...d);
      if (len < 1e-4) len = 1e-4;
      d = d.map((v) => v / len);
      // the rotation taking +y to d (JOML rotationTo)
      const dot = d[1];
      let qx, qy, qz, qw;
      if (dot < -0.999999) { qx = 1; qy = 0; qz = 0; qw = 0; } else {
        const cx = d[2], cy = 0, cz = -d[0], w = 1 + dot, n = Math.hypot(cx, cy, cz, w);
        qx = cx / n; qy = cy / n; qz = cz / n; qw = w / n;
      }
      return parent.c().t(a[0], a[1], a[2]).q(qx, qy, qz, qw).s(rad, len, rad);
    },
    rgb: (c) => (0xff000000 | c) >>> 0,
    alpha: (c, a) => ((Math.round(clamp(a, 0, 1) * 255) << 24) | (c & 0xffffff)) >>> 0,
    shade(c, k) {
      let r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
      if (k <= 1) { r *= k; g *= k; b *= k; } else { const f = k - 1; r += (255 - r) * f; g += (255 - g) * f; b += (255 - b) * f; }
      return ((c & 0xff000000) | (Math.min(255, r | 0) << 16) | (Math.min(255, g | 0) << 8) | Math.min(255, b | 0)) >>> 0;
    },
  };

  // ------------------------------------------------------------------ WingIdle.java
  const ACTS = [2.8, 1.8, 1.1, 3.0];
  class WingIdle {
    constructor() { this.act = -1; this.last = -1; this.u = 0; this.cd = 2.5; this.out = { open: 0, spread: 0, flap: 0, shiver: 0, fan: 0, burst: 0, glow: 0 }; }
    play(i) { this.act = i; this.last = i; this.u = 0; }
    step(t, dt, walk, allowed) {
      const o = this.out, idle = 1 - walk, ok = idle > 0.85 && allowed;
      o.open = o.spread = o.flap = o.shiver = o.fan = o.burst = o.glow = 0;
      const env = (u, a, b) => ease(u / a) * ease((1 - u) / b);
      if (this.act < 0) {
        if (ok) {
          this.cd -= dt;
          if (this.cd <= 0) { let k = Math.floor(Math.random() * 4); if (k === this.last) k = (k + 1) % 4; this.act = k; this.last = k; this.u = 0; }
        }
        return o;
      }
      this.u += (dt / ACTS[this.act]) * (ok ? 1 : 3);
      if (this.u >= 1) { this.act = -1; this.cd = 3 + Math.random() * 3.5; return o; }
      const u = this.u;
      let e;
      if (this.act === 0) { e = env(u, 0.3, 0.35); o.open = -0.38 * e; o.spread = 0.32 * e; o.fan = 0.2 * e; o.flap = 0.025 * sin(u * 22) * e; o.burst = e > 0.85 ? 0.6 : 0; o.glow = e; }
      else if (this.act === 1) { e = env(u, 0.1, 0.3); const s = sin(u * PI * 6); o.flap = 0.38 * s * e; o.open = -0.12 * e; o.fan = 0.08 * e; o.burst = e; o.glow = e * (0.5 + 0.5 * s); }
      else if (this.act === 2) { e = env(u, 0.15, 0.3); o.shiver = e; o.flap = 0.05 * sin(t * 38) * e; o.spread = 0.05 * e; o.burst = e * 0.7; o.glow = e * 0.4; }
      else { e = env(u, 0.4, 0.4); o.open = 0.14 * e; o.spread = -0.14 * e; o.fan = -0.08 * e; }
      const k2 = clamp((idle - 0.5) * 2, 0, 1);
      for (const key of Object.keys(o)) o[key] *= k2;
      return o;
    }
  }

  // ------------------------------------------------------------------ IcePack.java
  const AT = 1024, U0 = -1, V1 = 17.4, KK = 11;
  const E0 = [7.6, 5.8], WR0 = [14.2, 10.6], B0 = [1.0, -9.5], T0 = [[36, 15.2], [38.5, 3.2], [32, -8.6], [20.5, -15.5]], BOW = [1.9, 1.0, 0.7, 0.6], PULL = 0.42, SEG = 7;
  const EL = Math.hypot(...E0), EA = Math.atan2(E0[1], E0[0]), WL = Math.hypot(WR0[0] - E0[0], WR0[1] - E0[1]), WA = Math.atan2(WR0[1] - E0[1], WR0[0] - E0[0]);
  const FL = T0.map((p) => Math.hypot(p[0] - WR0[0], p[1] - WR0[1])), FA = T0.map((p) => Math.atan2(p[1] - WR0[1], p[0] - WR0[0]));
  const BONE = 0xff26367a, SPIKE = 0xffddeffc, TAIL = 0xff3368be, HORN = 0xffd3eaf9, CRYSTAL = 0xffe3f4ff;
  const anim = () => ({ de: 0, dw: 0, zE: 0, zW: 0, zB: 0, df: [0, 0, 0, 0], dl: [0, 0, 0, 0], zT: [0, 0, 0, 0], bulge: [0, 0, 0, 0], bend: [0, 0, 0, 0] });
  function pose(a) {
    const p = { S: [0, 0, 0], T: [], K: [], bulge: a.bulge };
    const ea = EA + a.de;
    p.E = [cos(ea) * EL, sin(ea) * EL, a.zE];
    const wa = WA + a.de + a.dw;
    p.Wr = [p.E[0] + cos(wa) * WL, p.E[1] + sin(wa) * WL, a.zW];
    p.B = [B0[0], B0[1], a.zB];
    for (let i = 0; i < 4; i++) {
      const fa = FA[i] + a.de + a.dw + a.df[i], L = FL[i] * (1 + a.dl[i]), dx = cos(fa) * L, dy = sin(fa) * L, dl = Math.hypot(dx, dy) || 1, bw = BOW[i] + a.bend[i];
      p.T.push([p.Wr[0] + dx, p.Wr[1] + dy, a.zT[i]]);
      p.K.push([p.Wr[0] + dx * 0.55 - (dy / dl) * bw, p.Wr[1] + dy * 0.55 + (dx / dl) * bw, p.Wr[2] + (a.zT[i] - p.Wr[2]) * 0.55]);
    }
    return p;
  }
  function scallop(pa, pb, wr, bulge) {
    const out = [], mx = (pa[0] + pb[0]) / 2, my = (pa[1] + pb[1]) / 2, mz = (pa[2] + pb[2]) / 2;
    const cx = mx + (wr[0] - mx) * PULL, cy = my + (wr[1] - my) * PULL, cz = mz + bulge;
    for (let k = 0; k <= SEG; k++) {
      const s = k / SEG, a = (1 - s) * (1 - s), b = 2 * s * (1 - s), c = s * s;
      out.push([a * pa[0] + b * cx + c * pb[0], a * pa[1] + b * cy + c * pb[1], a * pa[2] + b * cz + c * pb[2]]);
    }
    return out;
  }
  function panels(p) {
    const list = [];
    for (let i = 0; i < 3; i++) list.push([p.Wr, p.K[i], ...scallop(p.T[i], p.T[i + 1], p.Wr, p.bulge[i]), p.K[i + 1]]);
    list.push([p.Wr, p.E, p.S, p.B, ...scallop(p.B, p.T[3], p.Wr, p.bulge[3]), p.K[3]]);
    return list;
  }
  const skinUV = (u, v) => [((u - U0) * KK) / AT, ((V1 - v) * KK) / AT];
  // the skin picture is painted for the wing at rest: the panels keep these coordinates, so the skin stretches with the bones
  const REST_UV = panels(pose(anim())).map((pn) => pn.map((q) => skinUV(q[0], q[1])));
  const key = (p, k) => (k[0] === 'K' ? p.K[+k[1]] : k[0] === 'T' ? p.T[+k[1]] : k[0] === 'W' ? p.Wr : k[0] === 'E' ? p.E : k[0] === 'B' ? p.B : p.S);
  const BONES = [['S', 'E', 0.85], ['E', 'W', 0.7], ['W', 'K0', 0.5], ['K0', 'T0', 0.36], ['W', 'K1', 0.42], ['K1', 'T1', 0.3], ['W', 'K2', 0.4], ['K2', 'T2', 0.28], ['W', 'K3', 0.4], ['K3', 'T3', 0.28]];

  const Ice = {
    state: () => ({ anim: [anim(), anim()], poses: [null, null], inner: [null, null], phx: [0, 0], phv: [0, 0], fsx: [[0, 0, 0, 0], [0, 0, 0, 0]], fsv: [[0, 0, 0, 0], [0, 0, 0, 0]], tailX: 0, tailV: 0, pdrive: 0, dt: 0, snow: [], snowAcc: 0 }),
    /** Both wings in the player group's page space ({@code base}). */
    wings(s, o, base, t, phase, walk, cs, wo) {
      const idle = 1 - walk, br = sin(t * 1.3), pstep = Math.min(s.dt, 0.033), pdrive = s.pdrive;
      for (let w = 0; w < 2; w++) {
        const sd = w === 0 ? 1 : -1, a = s.anim[w];
        s.phv[w] += (-90 * s.phx[w] - 6 * s.phv[w] + 60 * pdrive) * pstep;
        s.phx[w] = clamp(s.phx[w] + s.phv[w] * pstep, -0.6, 0.6);
        const px = s.phx[w];
        const flap = 0.13 * sin(2 * phase - 0.5) * walk + 0.03 * br * idle + wo.flap * 1.1 + wo.shiver * 0.03 * sin(t * 41 + sd);
        const ry = sd * (0.46 + flap * 0.6 + px * 0.5 + wo.open * 0.9), rz = sd * (0.2 + flap + 0.012 * br * idle + wo.spread * 0.9), rx = -0.06 + 0.03 * sin(2 * phase - 0.9) * walk;
        a.de = 0.045 * br * idle + 0.1 * sin(2 * phase - 0.6) * walk + px * 0.35;
        a.dw = -0.05 * sin(t * 1.3 - 0.7) * idle - 0.12 * sin(2 * phase - 1.1) * walk + px * 0.4;
        for (let i = 0; i < 4; i++) {
          a.df[i] = 0.035 * sin(t * 1.3 - 0.5 - i * 0.55) * idle + 0.05 * sin(2 * phase - 1.3 - i * 0.5) * walk + px * (0.2 + 0.12 * i);
          a.dl[i] = 0.012 * sin(t * 1.3 - i) * idle;
          a.zT[i] = (0.8 + 0.35 * i) * sin(t * 1.3 - 0.9 - i * 0.7) * idle + (1.6 + 0.4 * i) * sin(2 * phase - 1.0 - i * 0.8) * walk + px * (3 + i);
          a.bulge[i] = 0.9 * sin(t * 1.6 + i * 1.3 + sd * 0.5) * idle + 1.4 * sin(2 * phase - 0.8 - i * 0.7) * walk;
          a.df[i] += wo.fan * (0.15 + 0.12 * i);
          a.zT[i] += wo.flap * (6 + 2 * i) * sin(-i * 0.5 + 1) + wo.shiver * 1.2 * sin(t * 47 + i * 2.1 + sd);
          a.bulge[i] += wo.shiver * 1.5 * sin(t * 39 + i * 1.7) + Math.abs(wo.flap) * 3;
        }
        for (let i = 0; i < 4; i++) {
          const tg = 0.9 * walk * sin(2 * phase - 1.0 - i * 0.7) + 0.35 * idle * sin(t * 1.3 - 0.6 - i * 0.5) + 2.2 * px * (1 + 0.3 * i);
          s.fsv[w][i] += ((tg - s.fsx[w][i]) * 80 - s.fsv[w][i] * 6) * pstep;
          s.fsx[w][i] = clamp(s.fsx[w][i] + s.fsv[w][i] * pstep, -1.6, 1.6);
          a.bend[i] = s.fsx[w][i]; a.df[i] -= s.fsx[w][i] * 0.04; a.zT[i] += s.fsx[w][i] * 0.9;
        }
        a.zE = 0.25 * sin(t * 1.3 - 0.2) * idle;
        a.zW = 0.5 * sin(t * 1.3 - 0.5) * idle + 0.8 * sin(2 * phase - 0.7) * walk;
        a.zB = 0.15 * sin(t * 1.3) * idle;
        const inner = base.c().t(sd * 2.9, 19.7, -2.5).xyz(rx, ry, rz).s(0.8 * cs).s(sd, 1, 1);
        s.inner[w] = inner;
        const p = pose(a);
        s.poses[w] = p;
        Ice.wing(p, inner, o);
      }
    },
    wing(p, m, o) {
      o.col(0xffffffff, false);
      panels(p).forEach((pn, i) => Shapes.fan(o, m, pn, REST_UV[i]));
      o.col(BONE, false);
      for (const b of BONES) Shapes.bone(o, Shapes.aim(m, key(p, b[0]), key(p, b[1]), b[2]));
      Shapes.knot(o, m.c().t(...p.E).s(0.95));
      Shapes.knot(o, m.c().t(...p.Wr).s(0.8));
      o.col(SPIKE, true);
      for (let i = 0; i < 4; i++) {
        const t = p.T[i], kn = p.K[i], dx = t[0] - kn[0], dy = t[1] - kn[1], dz = t[2] - kn[2], dl = Math.hypot(dx, dy, dz) || 1, ln = 2.0 + (i === 0 ? 0.3 : 0);
        Shapes.spike(o, Shapes.aim(m, t, [t[0] + (dx / dl) * ln, t[1] + (dy / dl) * ln, t[2] + (dz / dl) * ln], 0.3));
        const ex = t[0] - p.Wr[0], ey = t[1] - p.Wr[1], el = Math.hypot(ex, ey) || 1;
        Shapes.spike(o, Shapes.aim(m, kn, [kn[0] - (ey / el) * 1.5, kn[1] + (ex / el) * 1.5, kn[2]], 0.34));
      }
      Shapes.spike(o, Shapes.aim(m, p.Wr, [p.Wr[0] + 0.5, p.Wr[1] + 3.4, p.Wr[2] - 0.4], 0.7));
      Shapes.spike(o, Shapes.aim(m, p.E, [p.E[0] + 0.4, p.E[1] + 2.4, p.E[2] - 0.6], 0.5));
    },
    tail(s, o, base, t, phase, walk, cs) {
      const idle = 1 - walk, pstep = Math.min(s.dt, 0.033);
      s.tailV += (-55 * s.tailX - 4.5 * s.tailV + 45 * s.pdrive) * pstep;
      s.tailX = clamp(s.tailX + s.tailV * pstep, -0.8, 0.8);
      const m = base.c().t(0, 12.6, -2.1).s(cs), n = 11;
      let prevL = 0;
      for (let i = 0; i < n; i++) {
        const k = i / (n - 1), L = 2.3 - 0.9 * k, r = 1.55 - 1.2 * k;
        m.t(0, 0, i > 0 ? -prevL : 0);
        const ry = 0.1 * sin(t * 1.6 - i * 0.55) * idle + 0.2 * sin(2 * phase - 0.6 - i * 0.6) * walk + s.tailX * (0.12 + 0.04 * i);
        const rx = (i < 3 ? -0.15 : 0.09) + 0.04 * sin(t * 1.4 - i * 0.45) * idle + 0.07 * sin(4 * phase - i * 0.5) * walk;
        m.xyz(rx, ry, 0);
        o.col(TAIL, false);
        Shapes.bone(o, m.c().s(r, r, L).rx(-PI / 2));
        o.col(SPIKE, true);
        if (i < n - 1) Shapes.spike(o, m.c().t(0, r * 0.8, -L * 0.5).rx(-0.35).s(0.38 * (1 - k * 0.5), 1.5 * (1 - k * 0.6) + 0.4, 0.38 * (1 - k * 0.5)));
        else {
          Shapes.spike(o, m.c().t(0, 0, -L).rx(-PI / 2).s(0.5, 2.4, 0.5));
          for (const f of [-1, 1]) Shapes.spike(o, m.c().t(0, 0, -L).xyz(-PI / 2, 0, f * 0.9).s(0.45, 1.7, 0.2));
        }
        prevL = L;
      }
    },
    horns(o, base) {
      const pt = (t, sg) => [sg * (2.3 + 2.7 * t - 1.3 * t * t + 0.55 * t * sin(t * 7)), 8.2 + 5.2 * sin(t * 1.7) - 3.0 * t * t * t, -0.5 - 6.6 * (1 - cos(t * 1.6)) - 0.5 * t * sin(t * 5)];
      for (const sg of [-1, 1]) {
        let prev = pt(0, sg);
        o.col(HORN, false);
        for (let i = 1; i <= 18; i++) {
          const t = i / 18, cur = pt(t, sg), r = (1.15 * (1 - t) + 0.14) * (i % 2 === 1 ? 0.86 : 1);
          Shapes.bone(o, Shapes.aim(base, prev, cur, r));
          prev = cur;
        }
        o.col(BONE, false);
        Shapes.knot(o, base.c().t(sg * 2.3, 8.1, -0.5).s(1.35, 0.8, 1.35));
      }
    },
    shield(t, base) {
      const quads = [], o = new Out(quads);
      if (!Ice.outline) {
        const pts = [[0, 10.6], [3.4, 10.0], [7.2, 11.4]];
        const bez = (a, b, c, d) => { for (let i = 1; i <= 24; i++) { const s = i / 24, u = 1 - s; pts.push([u * u * u * a[0] + 3 * u * u * s * b[0] + 3 * u * s * s * c[0] + s * s * s * d[0], u * u * u * a[1] + 3 * u * u * s * b[1] + 3 * u * s * s * c[1] + s * s * s * d[1]]); } };
        bez([7.2, 11.4], [7.6, 3.5], [6.6, -4.5], [0, -11.6]);
        bez([0, -11.6], [-6.6, -4.5], [-7.6, 3.5], [-7.2, 11.4]);
        pts.push([-3.4, 10.0]);
        Ice.outline = pts;
      }
      const ol = Ice.outline, n = ol.length, fuv = (x, y) => [(512 + (x / 15 + 0.5) * 256) / AT, ((0.5 - y / 23) * 512) / AT];
      const front = [[0, 1, 1.9]], back = [[0, 1, -0.1]], fu = [fuv(0, 1)], bu = [fuv(0, 1)];
      for (let i = 0; i <= n; i++) { const p = ol[i % n]; front.push([p[0], p[1], 1.9]); fu.push(fuv(p[0], p[1])); }
      for (let i = n; i >= 0; i--) { const p = ol[i % n]; back.push([p[0], p[1], -0.1]); bu.push(fuv(p[0], p[1])); }
      Shapes.fan(o, base, front, fu);
      Shapes.fan(o, base, back, bu);
      o.col(BONE, false);
      const nrm = (i) => { const a = ol[(i - 1 + n) % n], b = ol[(i + 1) % n], dx = b[0] - a[0], dy = b[1] - a[1], l = Math.hypot(dx, dy) || 1; return [dy / l, -dx / l]; };
      for (let i = 0; i < n; i++) {
        const a = ol[i], b = ol[(i + 1) % n], na = nrm(i), nb = nrm((i + 1) % n);
        const ao = [a[0] + na[0] * 0.5, a[1] + na[1] * 0.5, 0.9], bo = [b[0] + nb[0] * 0.5, b[1] + nb[1] * 0.5, 0.9];
        Shapes.face2(o, base, [[a[0], a[1], 1.9], [b[0], b[1], 1.9], bo, ao], null);
        Shapes.face2(o, base, [ao, bo, [b[0], b[1], -0.1], [a[0], a[1], -0.1]], null);
      }
      // the blue grip on the back: it reaches the hand, like the vanilla shield's handle
      o.col(TAIL, false);
      for (const sg of [-1, 1]) Shapes.bone(o, Shapes.aim(base, [0, sg * 3.2, -0.1], [0, sg * 3.2, -6], 0.9));
      Shapes.bone(o, Shapes.aim(base, [0, 3.2, -6], [0, -3.2, -6], 1.1));
      o.col(BONE, false);
      for (const sg of [-1, 1]) {
        Shapes.knot(o, base.c().t(0, sg * 3.2, -6).s(1.25));
        Shapes.knot(o, base.c().t(0, sg * 3.2, -0.3).s(1.3, 1.3, 0.5));
      }
      Shapes.bone(o, Shapes.aim(base, [0, 10, 1.9], [0, 6.4, 1.9], 0.42));
      Shapes.bone(o, Shapes.aim(base, [0, -1.6, 1.9], [0, -9.6, 1.9], 0.42));
      for (const y of [6.6, -1.4, -9.6]) Shapes.knot(o, base.c().t(0, y, 1.9).s(0.6));
      Shapes.knot(o, base.c().t(0, 2, 1.7).s(3.4, 2.3, 0.9));
      const pulse = 0.5 + 0.5 * sin(t * 2.1), crystal = Shapes.shade(CRYSTAL, 0.8 + 0.2 * pulse);
      o.col(crystal, true);
      for (const sg of [-1, 1]) Shapes.spike(o, base.c().t(sg * 1.2, 3.9, 2.1).rz(-sg * 1.25).s(0.45, 3.0, 0.45));
      const bc = (t % 4.3) / 4.3, blink = bc < 0.04 ? sin((bc / 0.04) * PI) : 0;
      const hash = (k) => { let h = (Math.imul(k, 374761393) + 668265263) | 0; h = Math.imul(h ^ (h >>> 13), 1274126177); return ((h ^ (h >>> 16)) & 0xffffff) / 0xffffff; };
      const step = Math.floor(t / 2.3), ef = Math.min(1, (t / 2.3 - step) * 6), e2 = ef * ef * (3 - 2 * ef);
      const look = (hash(step - 1) - 0.5) * 1.5 * (1 - e2) + (hash(step) - 0.5) * 1.5 * e2;
      const eye = base.c().t(0, 2, 2.62).s(1, Math.max(0.06, 1 - blink), 1);
      o.col(0xffffffff, true);
      const iris = [[0, 0, 0]], iuv = [[832 / AT, 64 / AT]];
      for (let i = 0; i <= 32; i++) { const a = (i * PI * 2) / 32; iris.push([cos(a) * 2.5, sin(a) * 1.6, 0]); iuv.push([(832 + cos(a) * 63) / AT, (64 - sin(a) * 63) / AT]); }
      Shapes.fan(o, eye, iris, iuv);
      o.col(0xff020610, true);
      Shapes.ring(o, eye.c().t(look, 0, 0.03).s(0.3 + 0.12 * (0.5 + 0.5 * sin(t * 0.9)), 1.4, 1), 0, 1, 20);
      o.col(0xffffffff, true);
      Shapes.ring(o, eye.c().t(0.7, 0.55, 0.05), 0, 0.28, 10);
      o.col(Shapes.alpha(0x6cd6ff, 0.18 + 0.22 * pulse), true);
      Shapes.ring(o, base.c().t(0, 2, 2.4), 0, 5.2, 32);
      const cr = (x, y, rz, sx, len) => Shapes.spike(o, base.c().t(x, y, 0.9).rz(rz).s(sx, len, sx));
      o.col(crystal, true);
      cr(0, 10.4, 0, 0.9, 4.2); cr(-1.1, 10.2, 0.35, 0.6, 2.8); cr(1.1, 10.2, -0.35, 0.6, 2.8); cr(-4.6, 10.4, 0.15, 0.55, 2.2); cr(4.6, 10.4, -0.15, 0.55, 2.2);
      for (const sg of [-1, 1]) {
        const hb = [sg * 6.9, 11.0, 0.9], hm = [sg * 8.6, 13.6, 0.6], ht = [sg * 8.2, 16.4, 0.2];
        o.col(BONE, false); Shapes.bone(o, Shapes.aim(base, hb, hm, 0.75));
        o.col(SPIKE, true); Shapes.spike(o, Shapes.aim(base, hm, ht, 0.55));
        o.col(crystal, true);
        [[6.9, 6], [6.6, 0], [5.5, -5.5]].forEach((q, j) => cr(sg * q[0], q[1], -sg * (PI / 2 - 0.15 - j * 0.25), 0.42, 1.7));
      }
      cr(0, -11.2, PI, 0.7, 3.6); cr(-0.9, -10.2, PI + 0.4, 0.4, 2.0); cr(0.9, -10.2, PI - 0.4, 0.4, 2.0);
      for (let i = 0; i < 7; i++) {
        const a = (i / 7) * PI * 2 + t * (0.6 + 0.15 * (i % 3));
        Shapes.octa(o, base.c().t(cos(a) * 9.6, sin(a) * 13.4 + 0.5, 2.2 + sin(t * 1.7 + i) * 0.8).xyz(t * 1.3 + i, t * 2.1 + i, 0).s(0.45, 0.9, 0.45));
      }
      return quads;
    },
    /** Snowflakes from the wing skin, simulated in the player group's page space (the preview player stands still). */
    snow(s, dt, walk, burst, faceCam) {
      s.snowAcc += (1.5 + 14.5 * walk + burst * 22) * dt;
      while (s.snowAcc >= 1) {
        s.snowAcc -= 1;
        if (s.snow.length >= 90 || !s.poses[0]) continue;
        const w = Math.random() < 0.5 ? 0 : 1, p = s.poses[w], i = Math.floor(Math.random() * 4), j = Math.min(3, i + 1), mix = Math.random() * 0.5, k = 0.3 + Math.random() * 0.7;
        const a = p.Wr, b = p.T[i], c2 = p.T[j], tx = b[0] + (c2[0] - b[0]) * mix, ty = b[1] + (c2[1] - b[1]) * mix, tz = b[2] + (c2[2] - b[2]) * mix;
        const at = s.inner[w].p(a[0] + (tx - a[0]) * k, a[1] + (ty - a[1]) * k, a[2] + (tz - a[2]) * k - 0.3);
        s.snow.push({ x: at[0], y: at[1], z: at[2], age: 0, life: 2.4 + Math.random() * 2, size: 1.4 + Math.random() * 1.4, ph: Math.random() * 6.28, rot: Math.random() * 6.28, spin: (Math.random() - 0.5) * 3,
          vx: (w === 0 ? 1 : -1) * (0.2 + Math.random()), vy: -(0.7 + Math.random() * 1.3), vz: -(0.5 + Math.random() * 1.4) - walk * (5 + Math.random() * 5) });
      }
      for (let i = s.snow.length - 1; i >= 0; i--) {
        const f = s.snow[i];
        f.age += dt;
        if (f.age >= f.life || f.y < 0.15) { s.snow.splice(i, 1); continue; }
        f.x += (f.vx + sin(f.age * 2.2 + f.ph) * 0.9) * dt; f.y += f.vy * dt; f.z += (f.vz + cos(f.age * 1.7 + f.ph) * 0.5) * dt; f.rot += f.spin * dt;
      }
      const quads = [], o = new Out(quads).col(0xffffffff, true);
      for (const f of s.snow) {
        const k = f.age / f.life, sz = f.size * Math.min(1, k * 6, (1 - k) * 3);
        Shapes.face2(o, faceCam(f.x, f.y, f.z).rz(f.rot).s(sz), [[-0.5, 0.5, 0], [0.5, 0.5, 0], [0.5, -0.5, 0], [-0.5, -0.5, 0]],
          [[768 / AT, 128 / AT], [832 / AT, 128 / AT], [832 / AT, 192 / AT], [768 / AT, 192 / AT]]);
      }
      return quads;
    },
  };

  // ------------------------------------------------------------------ KnightPack.java
  const STEEL = 0xffb4bcc8, STEEL_DARK = 0xff6c7482, GOLD = 0xffd9a23a, SLIT = 0xff07080b, PLUME = 0xffb3172b, PLUME_WHITE = 0xfff2efe8, GEM = 0xffc4142a,
    LEATHER = 0xff5a3218, LEATHER_DARK = 0xff3a1e0c, COAT = 0xffe6e1d6, MUZZLE = 0xffb9b2a6, HAIR = 0xff3b2c22, CLOTH = 0xff8e1b26, CLOTH_BLUE = 0xff1d3c8c;
  const Knight = {
    helm(o, b, t, walk, phase) {
      const P = (c, ...a) => { o.col(c, false); Shapes.part(o, b, ...a); };
      P(STEEL, 9.2, 8.6, 9.2, 0, 4.1, 0); P(STEEL_DARK, 8.4, 0.9, 8.4, 0, 8.85, 0); P(STEEL, 6.4, 0.6, 6.4, 0, 9.6, 0);
      P(GOLD, 0.6, 0.5, 6.6, 0, 10.1, 0); P(GOLD, 9.5, 0.7, 9.5, 0, 0.15, 0);
      P(SLIT, 7.6, 0.75, 0.2, 0, 5.0, 4.62); P(STEEL, 8.8, 1.6, 0.3, 0, 6.3, 4.72); P(GOLD, 9.0, 0.3, 0.2, 0, 7.15, 4.8);
      P(STEEL, 8.8, 4.0, 0.3, 0, 2.4, 4.72); P(GOLD, 9.0, 0.3, 0.2, 0, 4.45, 4.8); P(GOLD, 1.0, 7.4, 0.35, 0, 4.3, 4.95);
      for (const sg of [-1, 1]) for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) if (!(i && j)) P(SLIT, 0.4, 0.4, 0.2, sg * 2.6 + i * 0.7, 2.3 + j * 0.7, 4.88);
      for (const sg of [-1, 1]) for (const y of [0.9, 3.8, 5.9, 6.7]) P(GOLD, 0.35, 0.35, 0.3, sg * 4.1, y, 4.9);
      for (const sg of [-1, 1]) {
        P(STEEL_DARK, 0.15, 8.2, 0.25, sg * 4.62, 4.1, 1.6); P(SLIT, 0.15, 0.4, 2.6, sg * 4.62, 5.0, 3.2);
        P(GOLD, 0.3, 1.8, 1.8, sg * 4.68, 4.6, -0.6, PI / 4, 0, 0); P(STEEL, 0.36, 0.9, 0.9, sg * 4.7, 4.6, -0.6, PI / 4, 0, 0);
        P(GOLD, 0.3, 0.5, 0.5, sg * 4.65, 2.0, -3.2); P(GOLD, 0.3, 0.5, 0.5, sg * 4.65, 7.2, -3.2);
      }
      P(STEEL_DARK, 0.5, 8.0, 0.2, 0, 4.4, -4.65); P(STEEL, 9.4, 1.4, 0.5, 0, 0.2, -4.9, 0.35, 0, 0); P(GOLD, 9.5, 0.3, 0.55, 0, -0.45, -5.15, 0.35, 0, 0);
      P(GOLD, 1.2, 0.8, 1.2, 0, 10.6, 2.4);
      const idle = 1 - walk, plume = b.c().t(0, 10.7, 2.4).rx(0.06 * sin(2 * phase - 0.6) * walk + 0.03 * sin(t * 1.5) * idle - 0.05 * walk);
      for (let i = 0; i < 8; i++) {
        const u = i / 7, y = 0.9 + sin(u * PI) * 1.4 - u * 2.8, z = -u * 7.8;
        o.col(PLUME, false); Shapes.part(o, plume, 1.1 - u * 0.3, 2.6 - u * 0.9, 1.4, 0, y, z, u * 0.7, 0, 0);
        for (const sg of [-1, 1]) { o.col(i % 2 === 1 ? PLUME : PLUME_WHITE, false); Shapes.part(o, plume, 0.55, 1.9 - u * 0.7, 1.2, sg * 0.6, y - 0.35, z - 0.2, u * 0.7, 0, sg * 0.18); }
      }
    },
    /** capeAngle: the cape's real swing (the launcher's skinview3d cape), otherwise the page's. */
    sword(o, base, t, walk, phase, cape, capeAngle) {
      const idle = 1 - walk, capeRx = capeAngle !== undefined ? capeAngle : 0.06 + walk * (0.16 + 0.05 * sin(2 * phase - 0.8)) + sin(t * 1.2) * 0.02 * idle;
      Knight.swordModel(o, base.c().t(0, 24, -2).rx(capeRx * (cape ? 1 : 0.25)).t(-5.0, -1.8, cape ? -1.6 : -0.6).rz(0.6));
    },
    swordModel(o, m) {
      const P = (c, ...a) => { o.col(c, false); Shapes.part(o, m, ...a); };
      P(STEEL, 1.3, 12, 0.45, 0, -6.5, 0); P(STEEL_DARK, 0.4, 10.5, 0.5, 0, -6.0, 0);
      o.col(STEEL, false); Shapes.cylinder(o, m.c().t(0, -13.3, 0).s(1, 1, 0.35).rx(PI).t(0, -0.8, 0).s(0.65, 1.6, 0.65), 0, 1, 4);
      P(GOLD, 4.0, 0.8, 1.0, 0, 0, 0); P(GOLD, 0.9, 0.9, 1.1, 2.1, 0.25, 0); P(GOLD, 0.9, 0.9, 1.1, -2.1, 0.25, 0);
      P(LEATHER, 0.8, 3.4, 0.8, 0, 2.1, 0);
      for (const y of [1, 2, 3]) P(LEATHER_DARK, 0.9, 0.25, 0.9, 0, y, 0);
      P(GOLD, 1.3, 1.3, 1.1, 0, 4.3, 0, 0, 0, PI / 4); P(GEM, 0.55, 0.55, 1.25, 0, 4.3, 0, 0, 0, PI / 4);
      for (const y of [-3.2, -9.6]) { P(LEATHER, 2.4, 0.9, 0.7, 0, y, 0.1); P(GOLD, 0.7, 0.7, 0.8, 0.8, y, 0.1); }
    },
    /** The horse in its own frame: ph the gait phase, amp how much it trots, idle 0..1; rear 0..1 for the knight's death. */
    horse(o, pet, t, ph, amp, idle, rear = 0) {
      const sw = sin(ph);
      if (rear > 0) pet = pet.c().t(0, 3.4 * sin(0.65 * rear), 0).rx(-0.65 * rear);
      const body = pet.c().t(0, Math.abs(sw) * 0.5 * amp, 0).rx(sin(2 * ph) * 0.03 * amp);
      const P = (m, c, ...a) => { o.col(c, false); Shapes.part(o, m, ...a); };
      P(body, COAT, 4.6, 4.4, 9.6, 0, 9.2, 0); P(body, CLOTH, 5.3, 4.4, 10.3, 0, 7.4, 0); P(body, GOLD, 5.4, 0.5, 10.4, 0, 5.25, 0);
      for (const sg of [-1, 1]) { P(body, CLOTH_BLUE, 0.12, 2.4, 2.0, sg * 2.7, 7.8, -0.6); P(body, GOLD, 0.14, 1.9, 0.35, sg * 2.72, 7.8, -0.6); P(body, GOLD, 0.14, 0.35, 1.4, sg * 2.72, 8.2, -0.6); }
      P(body, CLOTH_BLUE, 4.9, 0.3, 4.4, 0, 11.45, 0.4); P(body, LEATHER, 4.0, 0.9, 3.6, 0, 11.9, 0.4); P(body, LEATHER, 3.4, 1.0, 0.6, 0, 12.6, -1.2); P(body, LEATHER, 1.6, 1.0, 0.6, 0, 12.6, 2.0);
      const tc = (t % 7) / 7, toss = tc < 0.12 ? sin((tc / 0.12) * PI) : 0;
      const neck = body.c().t(0, 10.6, 4.0).rx(0.5 + 0.08 * sin(2 * ph) * amp + 0.05 * sin(t * 0.9) * idle - 0.35 * toss * idle - 0.6 * rear);
      P(neck, COAT, 2.6, 6.4, 3.0, 0, 2.6, 0); P(neck, HAIR, 0.9, 6.6, 0.9, 0, 2.9, -1.7);
      const head = neck.c().t(0, 5.6, 0.2).xyz(-0.1 + 0.15 * toss * idle + 0.3 * rear, 0.35 * sin(t * 0.5) * idle, 0);
      P(head, COAT, 2.5, 2.4, 5.0, 0, 0, 1.8); P(head, MUZZLE, 2.3, 2.0, 1.2, 0, -0.15, 4.0); P(head, STEEL, 2.7, 0.5, 4.0, 0, 1.25, 1.8);
      P(head, GOLD, 0.5, 0.55, 4.05, 0, 1.3, 1.8); P(head, PLUME, 0.6, 2.2, 0.6, 0, 2.4, 0.3, -0.3, 0, 0);
      for (const sg of [-1, 1]) { P(head, COAT, 0.6, 1.2, 0.5, sg * 0.8, 1.8, -0.2); P(head, SLIT, 0.1, 0.5, 0.5, sg * 1.27, 0.3, 1.2); P(head, LEATHER, 0.1, 0.35, 3.6, sg * 1.27, -0.5, 2.4); }
      const tail = body.c().t(0, 10.6, -4.8).xyz(0.35 + 0.2 * amp + 0.05 * sin(t * 1.7) + 0.6 * rear, 0, 0.25 * sin(t * 2.3) * idle + 0.12 * sw * amp);
      P(tail, HAIR, 1.1, 5.5, 1.0, 0, -2.6, -0.3);
      [[1.4, 3.4, 0], [-1.4, 3.4, 1], [1.4, -3.4, 1], [-1.4, -3.4, 0]].forEach((d, i) => {
        let a = (d[2] ? -sw : sw) * 0.6 * amp;
        if (rear > 0) a = i < 2 ? -1.1 * rear + sin(t * 14 + i * 2) * 0.35 * rear : 0.45 * rear;
        const lg = pet.c().t(d[0], 6.6, d[1]).rx(a);
        P(lg, COAT, 1.4, 6.0, 1.4, 0, -3.0, 0); P(lg, HAIR, 1.6, 1.0, 1.6, 0, -6.1, 0);
      });
    },
  };

  // ------------------------------------------------------------------ RavenPet.java (the player stands at the origin)
  const FEATHER = 0xff16171c, DARK = 0xff2b2e38, BEAK = 0xff34363d, RING = [100, 168, 16, 16], PARTICLE = [200, 120, 32, 64];
  /** A plane with an atlas region (FeatherPack.Node mesh 1/2): hanging from its top edge (1) or centred (2), both sides. */
  function atlasPlane(o, m, kind, w, h, r) {
    const top = kind === 1 ? 0 : h / 2, hw = w / 2;
    const u0 = r[0] / 256, v0 = r[1] / 256, u1 = (r[0] + r[2]) / 256, v1 = (r[1] + r[3]) / 256;
    Shapes.face2(o, m, [[-hw, top, 0], [hw, top, 0], [hw, top - h, 0], [-hw, top - h, 0]], [[u0, v0], [u1, v0], [u1, v1], [u0, v1]]);
  }
  function atlasBox(o, m, w, h, d, r) {
    const u0 = r[0] / 256, v0 = r[1] / 256, u1 = (r[0] + r[2]) / 256, v1 = (r[1] + r[3]) / 256, uv = [[u0, v0], [u1, v0], [u1, v1], [u0, v1]];
    const x = w / 2, y = h / 2, z = d / 2;
    for (const f of [[[x, y, z], [x, y, -z], [x, -y, -z], [x, -y, z]], [[-x, y, -z], [-x, y, z], [-x, -y, z], [-x, -y, -z]], [[-x, y, -z], [x, y, -z], [x, y, z], [-x, y, z]],
      [[-x, -y, z], [x, -y, z], [x, -y, -z], [-x, -y, -z]], [[-x, y, z], [x, y, z], [x, -y, z], [-x, -y, z]], [[x, y, -z], [-x, y, -z], [-x, -y, -z], [x, -y, -z]]]) Shapes.face(o, m, f, uv, C0);
  }
  const Raven = {
    /** S: the player's size (1 in the launcher: skinview3d's player is the page's). */
    state: () => ({ st: 'fly', tm: 9, u: 0, orb: 0, yaw: 0, pitch: 0, roll: 0, fold: 0, flap: 0, look: 0, lookGoal: 0, lookT: 0, tilt: 0, caw: 0, cawT: 2.5, stretch: 0, stretchT: 4,
      moteAcc: 0, featAcc: 0, haloSpin: 0, flapAmp: 0, glow: 0, x: 0, y: 0, z: 0, fx: 0, fy: 0, fz: 0, placed: false, kt: 0, hit: false, flash: false, kx: 0, ky: 0, kz: 0, vx: 0, vy: 0, vz: 0,
      ghostYaw: 0, ghostA: 0, markA: 0, markRot: 0, eyeA: 0, shockT: -1, ghost: false, orbOn: false, ox: 0, oy: 0, oz: 0, orbSize: 0, orbGlow: 0, parts: [], motes: [], feathers: [] }),
    /** One step: the player at the origin facing +z (yaw ry radians), kill = start the soul harvest now. */
    update(s, t, dt, ry = 0, kill = false, S = 1) {
      const local = (lx, ly, lz) => { lx *= S; ly *= S; lz *= S; const c = cos(ry), sn = sin(ry); return [lx * c + lz * sn, ly, -lx * sn + lz * c]; };
      const flyTarget = (a) => [sin(a) * 26, 29 + sin(a * 2) * 3.5 + sin(t * 1.3) * 0.6, cos(a) * 15 - 2];
      const perch = () => local(-6.1, 26.3, 0.4);
      const bodyM = () => new M().t(s.x, s.y, s.z).ry(s.yaw).rx(s.pitch).rz(s.roll);
      const mote = () => {
        if (s.motes.length >= 30) return;
        const p = bodyM().p((Math.random() - 0.5) * 1.2, Math.random() - 0.5, -2.6 - Math.random());
        s.motes.push({ x: p[0], y: p[1], z: p[2], vx: (Math.random() - 0.5) * 0.8, vy: -0.4 - Math.random() * 0.8, vz: (Math.random() - 0.5) * 0.8, age: 0, life: 0.7 + Math.random() * 0.6, light: s.motes.length % 3 === 0 });
      };
      const feather = (burst) => {
        if (s.feathers.length >= 14) return;
        const p = bodyM().p((Math.random() - 0.5) * (burst ? 6 : 2), (Math.random() - 0.5) * 1.2, (Math.random() - 0.5) * 2);
        s.feathers.push({ x: p[0], y: p[1], z: p[2], vx: (Math.random() - 0.5) * (burst ? 5 : 1.2), vy: burst ? 1 + Math.random() * 2.5 : -(0.8 + Math.random() * 1.2), vz: (Math.random() - 0.5) * (burst ? 5 : 1.2),
          sx: (Math.random() - 0.5) * 4, sy: (Math.random() - 0.5) * 4, sz: (Math.random() - 0.5) * 4, rx: Math.random() * 6.28, ry: Math.random() * 6.28, rz: Math.random() * 6.28, age: 0, life: 1.8 + Math.random() * 1.4, size: 0.6 + Math.random() * 0.5 });
      };
      if (!s.placed) { [s.x, s.y, s.z] = flyTarget(s.orb); s.placed = true; }
      if (kill && s.st !== 'kill') {
        s.st = 'kill'; s.kt = 0; s.hit = false; s.flash = false; s.kx = s.x; s.ky = s.y; s.kz = s.z;
        const v = local(15, 0, 7);
        s.vx = v[0]; s.vy = 0; s.vz = v[2]; s.ghostYaw = ry - PI / 2 - 0.4; s.ghost = true;
        s.parts = [[8, 8, 8, 0, 28, 0], [8, 12, 4, 0, 18, 0], [4, 12, 4, -6, 18, 0], [4, 12, 4, 6, 18, 0], [4, 12, 4, -2, 6, 0], [4, 12, 4, 2, 6, 0]]
          .map((p) => ({ w: p[0], h: p[1], d: p[2], bx: p[3], by: p[4], bz: p[5], x: p[3], y: p[4], z: p[5], vx: 0, vy: 0, vz: 0, rx: 0, ry: 0, rz: 0, spx: 0, spy: 0, spz: 0, scale: 1, eye: false }));
        for (const sg of [-1, 1]) s.parts.push({ w: 1.4, h: 0.9, d: 0.3, bx: sg * 2, by: 28.5, bz: 4.1, x: sg * 2, y: 28.5, z: 4.1, vx: 0, vy: 0, vz: 0, rx: 0, ry: 0, rz: 0, spx: 0, spy: 0, spz: 0, scale: 1, eye: true });
        s.caw = 0.55; s.shockT = -1; s.orbOn = false;
      }
      const ox = s.x, oy = s.y, oz = s.z;
      let flapRate = 0, flapAmp = 0, foldGoal = 0, perchLike = false;
      s.glow = 0; s.tm -= dt;
      if (s.st === 'kill') {
        const k = (s.kt += dt), V = [s.vx, s.vy, s.vz], gA = clamp(k / 0.5, 0, 1) * (s.hit ? 0 : 1);
        let res = [12, 0.9, 0, 0, 0], to = null, u;
        if (k < 0.45) to = [s.kx, s.ky + k * 4, s.kz];
        else if (k < 1.2) { u = ease((k - 0.45) / 0.75); const a = [V[0] + 5.5, V[1] + 22, V[2]], b = [s.kx, s.ky + 1.8, s.kz]; to = a.map((v, i) => v + (b[i] - v) * (1 - u)); res[0] = 8; res[1] = 0.4; }
        else if (k < 2.6) { u = (k - 1.2) / 1.4; const a = u * PI * 4, r = 5.5 - 1.5 * u; to = [V[0] + cos(a) * r, V[1] + 22 - 8 * u, V[2] + sin(a) * r]; res[0] = 16; res[1] = 1; }
        else if (k < 3.3) {
          u = ease((k - 2.6) / 0.25); to = [V[0] + 4 * (1 - u), V[1] + 14 - 1.5 * u + (k > 2.85 ? sin((k - 2.85) * 9) * 0.4 : 0), V[2]]; res[0] = 15; res[1] = 0.9;
          if (!s.hit && k >= 2.75) {
            s.hit = true;
            for (let i = 0; i < 10; i++) feather(true);
            for (let i = 0; i < 12; i++) mote();
            s.shockT = 0;
            for (const p of s.parts) { p.vx = p.bx * 0.9 + (Math.random() - 0.5) * 6; p.vy = 4 + Math.random() * 7; p.vz = (Math.random() - 0.5) * 8; p.spx = (Math.random() - 0.5) * 8; p.spy = (Math.random() - 0.5) * 8; p.spz = (Math.random() - 0.5) * 8; }
            s.orbOn = true; s.ox = V[0]; s.oy = V[1] + 12; s.oz = V[2]; s.caw = 0.55;
          }
        } else if (k < 4.6) { u = ease((k - 3.3) / 1.3); const p = perch(), a = [V[0], V[1] + 12.5, V[2]]; to = a.map((v, i) => v + (p[i] - v) * u); to[1] += sin(PI * clamp((k - 3.3) / 1.3, 0, 1)) * 5; res[0] = u > 0.75 ? 16 : 11; res[2] = u > 0.95 ? 1 : 0; }
        else if (k < 5.6) { to = perch(); res = [0, 0, 1, 1, 0]; }
        if (!to) {
          s.ghost = false; s.orbOn = false; s.shockT = -1; s.st = 'perch'; s.tm = 4 + Math.random() * 3; [s.x, s.y, s.z] = perch();
        } else {
          if (!s.hit) {
            s.ghostA = 0.42 * gA * (0.85 + 0.15 * sin(t * 9));
            const shake = k > 1.2 ? (k - 1.2) * 0.25 : 0;
            for (const p of s.parts) { p.x = p.bx + (Math.random() - 0.5) * shake; p.y = p.by + (Math.random() - 0.5) * shake; p.z = p.bz; }
            s.markA = 0.5 * gA; s.markRot = t * 1.5; s.eyeA = gA;
          } else {
            const f = clamp(1 - (k - 2.75) / 1.1, 0, 1);
            s.ghostA = 0.42 * f;
            for (const p of s.parts) { p.vy -= dt * 14; p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt; p.rx += p.spx * dt; p.ry += p.spy * dt; p.rz += p.spz * dt; p.scale *= 1 - dt * 0.9; }
            s.markA = 0.5 * f; s.eyeA = f;
            if (f <= 0) s.ghost = false;
          }
          if (s.shockT >= 0) { s.shockT += dt; if (s.shockT > 0.9) s.shockT = -1; }
          if (s.orbOn) {
            const perchB = s.st === 'perch', cawOpen = s.caw > 0 ? sin((s.caw / 0.55) * PI) : 0;
            const beak = new M().t(to[0], to[1], to[2]).ry(s.yaw).rx(s.pitch).rz(s.roll).t(0, 1.0, 2.6).xyz(-0.3 * cawOpen + (perchB ? 0 : 0.15), s.look, 0).p(0, 0.1, 3.6);
            const grab = clamp((k - 2.85) / 0.3, 0, 1);
            if (k < 2.85) s.oy += dt * 3;
            else { const f = grab < 1 ? grab * 0.5 : 1; s.ox += (beak[0] - s.ox) * f; s.oy += (beak[1] - s.oy) * f; s.oz += (beak[2] - s.oz) * f; }
            s.orbSize = k < 4.6 ? 0.8 + 0.15 * sin(t * 12) : Math.max(0, 0.8 * (1 - (k - 4.6) / 0.35));
            s.orbGlow = 0.25 + 0.15 * sin(t * 9);
            if (k > 4.95) s.orbOn = false;
          }
          const fl = k > 4.6 ? sin(clamp((k - 4.6) / 1.0, 0, 1) * PI) : 0;
          if (fl > 0.9 && !s.flash) { s.flash = true; for (let i = 0; i < 10; i++) mote(); s.caw = 0.55; }
          if (k < 4.6) s.flash = false;
          [s.x, s.y, s.z] = to; [flapRate, flapAmp, foldGoal] = res; perchLike = res[3] > 0; s.glow = fl; s.lookGoal = 0; s.tilt = 0;
        }
      } else if (s.st === 'fly') {
        s.orb += dt * 0.42;
        const p = flyTarget(s.orb), k = Math.min(1, dt * 4);
        s.x += (p[0] - s.x) * k; s.y += (p[1] - s.y) * k; s.z += (p[2] - s.z) * k;
        const glide = ease((sin(t * 0.7) + 0.3) * 1.5);
        flapRate = 11; flapAmp = 0.25 + 0.75 * glide;
        if (s.tm <= 0) { s.st = 'land'; s.u = 0; s.fx = s.x; s.fy = s.y; s.fz = s.z; }
      } else if (s.st === 'land') {
        s.u += dt / 2.2;
        const p = perch(), e = ease(s.u);
        s.x = s.fx + (p[0] - s.fx) * e; s.y = s.fy + (p[1] - s.fy) * e + sin(PI * clamp(s.u, 0, 1)) * 5; s.z = s.fz + (p[2] - s.fz) * e;
        flapRate = s.u > 0.7 ? 16 : 10; flapAmp = s.u > 0.7 ? 1.0 : 0.6; foldGoal = s.u > 0.92 ? 1 : 0;
        if (s.u >= 1) { s.st = 'perch'; s.tm = 7 + Math.random() * 4; for (let i = 0; i < 5; i++) feather(true); }
      } else if (s.st === 'perch') {
        [s.x, s.y, s.z] = perch();
        foldGoal = 1 - s.stretch * 0.75;
        s.lookT -= dt;
        if (s.lookT <= 0) { s.lookT = 0.5 + Math.random() * 1.4; s.lookGoal = (Math.random() - 0.5) * 2.0; s.tilt = (Math.random() - 0.5) * 0.7; }
        s.cawT -= dt;
        if (s.cawT <= 0) { s.cawT = 2.6 + Math.random() * 2.5; s.caw = 0.55; for (let i = 0; i < 3; i++) mote(); }
        s.stretchT -= dt;
        if (s.stretchT <= 0) { s.stretchT = 5 + Math.random() * 3; s.stretch = 1; }
        s.stretch = Math.max(0, s.stretch - dt * 0.9);
        flapRate = s.stretch > 0 ? 6 : 0; flapAmp = s.stretch * 0.7;
        if (s.tm <= 0) { s.st = 'takeoff'; s.u = 0; s.fx = s.x; s.fy = s.y; s.fz = s.z; s.orb = -PI / 2; for (let i = 0; i < 4; i++) feather(true); }
      } else {
        s.u += dt / 1.5;
        const p = flyTarget(s.orb), e = ease(s.u);
        s.x = s.fx + (p[0] - s.fx) * e; s.y = s.fy + (p[1] - s.fy) * e + sin(PI * clamp(s.u, 0, 1)) * 6; s.z = s.fz + (p[2] - s.fz) * e;
        flapRate = 17; flapAmp = 1.0; foldGoal = 0;
        if (s.u >= 1) { s.st = 'fly'; s.tm = 11 + Math.random() * 6; }
      }
      if (s.st === 'perch') perchLike = true;
      s.fold += (foldGoal - s.fold) * Math.min(1, dt * 7);
      s.flap += dt * flapRate; s.flapAmp = flapAmp;
      const idt = 1 / Math.max(dt, 0.001), vx = (s.x - ox) * idt, vy = (s.y - oy) * idt, vz = (s.z - oz) * idt, hs = Math.hypot(vx, vz);
      let yawGoal, pitchGoal = 0, rollGoal = 0;
      if (perchLike || hs < 0.6) yawGoal = perchLike ? ry + 0.15 : s.yaw;
      else { yawGoal = Math.atan2(vx, vz); pitchGoal = -Math.atan2(vy, hs) * 0.6; }
      const dy = Math.atan2(sin(yawGoal - s.yaw), cos(yawGoal - s.yaw));
      s.yaw += dy * Math.min(1, dt * 5);
      if (s.st !== 'perch') rollGoal = clamp(-dy * 1.6, -0.7, 0.7);
      s.pitch += (pitchGoal - s.pitch) * Math.min(1, dt * 5); s.roll += (rollGoal - s.roll) * Math.min(1, dt * 4);
      s.look += (s.lookGoal * (s.st === 'perch' ? 1 : 0.2) - s.look) * Math.min(1, dt * 14);
      s.caw = Math.max(0, s.caw - dt);
      s.haloSpin += dt * (1.4 + s.glow * 9);
      s.moteAcc += dt * (!perchLike ? (s.st === 'kill' ? 40 : 22) : 0);
      while (s.moteAcc >= 1) { s.moteAcc -= 1; mote(); }
      s.featAcc += dt * (!perchLike ? 1.4 : 0.15);
      while (s.featAcc >= 1) { s.featAcc -= 1; feather(false); }
      for (let i = s.motes.length - 1; i >= 0; i--) { const m = s.motes[i]; m.age += dt; if (m.age >= m.life) { s.motes.splice(i, 1); continue; } m.x += m.vx * dt; m.y += m.vy * dt; m.z += m.vz * dt; }
      for (let i = s.feathers.length - 1; i >= 0; i--) {
        const f = s.feathers[i];
        f.age += dt;
        if (f.age >= f.life || f.y < 0.15) { s.feathers.splice(i, 1); continue; }
        f.vy -= dt * 1.6; const kk = 1 - dt * 1.2; f.vx *= kk; f.vy *= kk; f.vz *= kk;
        f.x += (f.vx + sin(f.age * 2.6) * 0.7) * dt; f.y += f.vy * dt; f.z += f.vz * dt; f.rx += f.sx * dt; f.ry += f.sy * dt; f.rz += f.sz * dt;
      }
    },
    /** The bird in its frame {@code raven} (page pixels, +y up, facing +z). */
    model(s, t, raven, o) {
      const perch = s.st === 'perch', cawOpen = s.caw > 0 ? sin((s.caw / 0.55) * PI) : 0;
      const body = raven.c().t(0, perch ? Math.max(0, sin(t * 1.8)) * 0.08 : 0, 0).rx(perch ? -0.12 + 0.1 * cawOpen : 0);
      const P = (m, c, ...a) => { o.col(c, false); Shapes.part(o, m, ...a); };
      P(body, FEATHER, 2.4, 2.4, 4.0, 0, 0, 0); P(body, DARK, 2.0, 1.4, 1.6, 0, -0.6, 1.5); P(body, FEATHER, 2.1, 2.1, 1.2, 0, 0.5, 2.0);
      for (const sg of [-1, 1]) { P(body, BEAK, 0.3, 1.2, 0.3, sg * 0.6, -1.7, 0.3); P(body, BEAK, 0.45, 0.2, 1.0, sg * 0.6, -2.3, 0.6); }
      const head = body.c().t(0, 1.0, 2.6).xyz(-0.3 * cawOpen + (perch ? 0 : 0.15), s.look, perch ? s.tilt : 0);
      P(head, FEATHER, 2.0, 2.0, 2.0, 0, 0.2, 0.4); P(head, FEATHER, 1.2, 0.5, 1.0, 0, 1.3, 0.0);
      P(head, BEAK, 0.7, 0.55, 1.6, 0, 0.25, 2.1); P(head, BEAK, 0.5, 0.4, 0.5, 0, 0.05, 2.95);
      P(head.c().t(0, -0.05, 1.4).rx(0.55 * cawOpen), BEAK, 0.6, 0.3, 1.3, 0, -0.1, 0.65);
      const eye = 1 + s.glow * 1.2, ev = Math.round((0.82 + 0.18 * sin(t * 3.1)) * 255);
      o.col(s.glow > 0 ? Shapes.rgb((Math.round((0.7 + 0.3 * s.glow) * 255) << 16) | (Math.round((0.85 + 0.15 * s.glow) * 255) << 8) | 255) : Shapes.rgb((Math.round(0xdf * ev / 255) << 16) | (Math.round(0xe8 * ev / 255) << 8) | ev), true);
      for (const sg of [-1, 1]) Shapes.part(o, head, 0.12, 0.42 * eye, 0.42 * eye, sg * 1.01, 0.55, 0.9);
      const halo = head.c().t(0, 2.3 + sin(t * 2.2) * 0.15, 0.3).rx(0.25).ry(s.haloSpin).s(1 + s.glow * 0.6);
      o.col(0xffffffff, s.glow > 0.2);
      for (let i = 0; i < 10; i++) {
        if (i === 2 || i === 6) continue;
        const a = (i / 10) * PI * 2;
        atlasBox(o, halo.c().t(cos(a) * 1.3, ((i % 3) - 1) * 0.06, sin(a) * 1.3).ry(-(a + PI / 2)), ((2 * PI * 1.3) / 10) * (i === 3 ? 0.55 : 1), 0.28, 0.3, RING);
      }
      const tail = body.c().t(0, 0.2, -2.0).rx((perch ? 0.35 : 0.05) + sin(s.flap - 1.0) * 0.12 * s.flapAmp + 0.05 * cawOpen);
      for (const k of [-1, 0, 1]) P(tail.c().ry(k * 0.28), k ? FEATHER : DARK, 0.9, 0.2, 3.0, 0, 0, -1.4);
      for (const sg of [-1, 1]) {
        const f = s.fold, flapA = sin(s.flap) * 0.95 * s.flapAmp;
        const w = body.c().t(sg * 1.2, 0.7, 0.3).xyz(0, sg * (PI / 2) * f * 0.92, sg * (flapA * (1 - f * 0.6) + 0.08 * (1 - f)) - sg * 0.22 * f);
        P(w, FEATHER, 2.4, 0.3, 2.6, sg * 1.2, 0, -0.3); P(w, DARK, 2.2, 0.34, 0.9, sg * 1.1, 0.02, 0.75);
        const ow = w.c().t(sg * 2.4, 0.18 * f, 0).xyz(0, -sg * 2.7 * f, sg * sin(s.flap - 0.7) * 0.55 * s.flapAmp * (1 - f));
        P(ow, FEATHER, 2.0, 0.25, 2.2, sg * 1.0, 0, -0.5);
        for (let j = 0; j < 4; j++) P(ow.c().t(sg * (1.2 + j * 0.3), 0, -0.9).ry(-sg * (0.1 + j * 0.22)), j % 2 ? DARK : FEATHER, 0.5, 0.18, 2.6, 0, 0, -1.2);
      }
    },
    /** Raven, trail and kill effects around the player's feet (page space). */
    quads(s, t) {
      const quads = [], o = new Out(quads);
      if (!s.placed) return quads;
      const bob = s.st === 'fly' ? -sin(s.flap) * 0.35 * s.flapAmp : 0;
      Raven.model(s, t, new M().t(s.x, s.y + bob, s.z).ry(s.yaw).rx(s.pitch).rz(s.roll), o);
      for (const m of s.motes) {
        const k = m.age / m.life, sc = Math.min(1, k * 8, (1 - k) * 2.2);
        o.col(m.light ? 0xffeef1ff : 0xffc9cdd9, true);
        Shapes.box(o, new M().t(m.x, m.y, m.z).xyz(t * 3, t * 2, 0).s(sc), 0.4, 0.4, 0.4);
      }
      o.col(0xffffffff, false);
      for (const f of s.feathers) {
        const k = f.age / f.life, sc = f.size * Math.min(1, k * 6, (1 - k) * 3);
        atlasPlane(o, new M().t(f.x, f.y, f.z).xyz(f.rx, f.ry, f.rz).s(sc), 2, 1, 2, PARTICLE);
      }
      if (s.ghost) {
        const gm = new M().t(s.vx, s.vy, s.vz).ry(s.ghostYaw);
        for (const p of s.parts) {
          o.col(p.eye ? Shapes.alpha(0xe8f0ff, s.eyeA) : Shapes.alpha(0x9fb2ff, s.ghostA), true);
          Shapes.box(o, gm.c().t(p.x, p.y, p.z).xyz(p.rx, p.ry, p.rz).s(p.scale), p.w, p.h, p.d);
        }
        o.col(Shapes.alpha(0xb9c2ff, s.markA), true);
        Shapes.ring(o, new M().t(s.vx, 0.07, s.vz).rx(-PI / 2).rz(s.markRot), 5.5, 6.5, 48);
      }
      if (s.shockT >= 0) { o.col(Shapes.alpha(0xdfe6ff, Math.max(0, 0.8 * (1 - s.shockT / 0.9))), true); Shapes.ring(o, new M().t(s.vx, 0.08, s.vz).rx(-PI / 2).s(2 + s.shockT * 26), 0.85, 1, 64); }
      if (s.orbOn && s.orbSize > 0.001) {
        const om = new M().t(s.ox, s.oy, s.oz).s(s.orbSize);
        o.col(0xffeaf2ff, true); Shapes.sphere(o, om, 12, 8);
        o.col(Shapes.alpha(0x7fa8ff, s.orbGlow), true); Shapes.sphere(o, om.c().s(2.2), 12, 8);
      }
      return quads;
    },
  };

  // ------------------------------------------------------------------ three.js meshes from quads
  /**
   * Two meshes (opaque with back faces culled, see-through double-sided) whose geometry is rebuilt from quads:
   * mesh(K, image).set(quads). Bright quads are lifted so they glow against the preview's lighting.
   */
  const IMAGES = new Map();
  function mesh(K, image) {
    const Geo = Object.getPrototypeOf(K.Box);
    // white until the picture is decoded (the solid parts only use the white corner anyway)
    const blank = document.createElement('canvas');
    blank.width = blank.height = 4;
    const bg = blank.getContext('2d');
    bg.fillStyle = '#fff'; bg.fillRect(0, 0, 4, 4);
    const tex = new K.Tex(blank);
    tex.flipY = false; tex.magFilter = 1003; tex.minFilter = 1003; tex.colorSpace = 'srgb';
    if (image) {
      const use = (img) => { tex.image = img; tex.needsUpdate = true; };
      const hit = IMAGES.get(image);
      if (hit && hit.complete) use(hit);
      else {
        const img = hit || new Image();
        img.addEventListener('load', () => use(img), { once: true });
        if (!hit) { IMAGES.set(image, img); img.src = image; }
      }
    }
    const solid = new K.Mat({ map: tex, vertexColors: true, alphaTest: 0.2, side: 0 });
    const clear = new K.Mat({ map: tex, vertexColors: true, transparent: true, depthWrite: false, side: 2 });
    const group = new K.Group(), a = new K.Mesh(new Geo(), solid), b = new K.Mesh(new Geo(), clear);
    a.frustumCulled = false; b.frustumCulled = false; b.renderOrder = 3;
    group.add(a); group.add(b);
    const build = (m, quads) => {
      const n = quads.length, pos = new Float32Array(n * 12), uv = new Float32Array(n * 8), col = new Float32Array(n * 16), nrm = new Float32Array(n * 12), idx = [];
      quads.forEach((q, i) => {
        pos.set(q.pos, i * 12); uv.set(q.uv, i * 8);
        const k = q.bright ? 1.7 : 1, al = ((q.color >>> 24) & 255) / 255, r = (((q.color >>> 16) & 255) / 255) * k, g = (((q.color >>> 8) & 255) / 255) * k, bl = ((q.color & 255) / 255) * k;
        for (let j = 0; j < 4; j++) { col.set([r, g, bl, al], i * 16 + j * 4); nrm.set(q.n, i * 12 + j * 3); }
        const o = i * 4;
        idx.push(o, o + 1, o + 2, o, o + 2, o + 3);
      });
      const geo = new Geo();
      geo.setAttribute('position', new K.attr(pos, 3)); geo.setAttribute('uv', new K.attr(uv, 2)); geo.setAttribute('color', new K.attr(col, 4)); geo.setAttribute('normal', new K.attr(nrm, 3));
      geo.setIndex(idx);
      m.geometry.dispose(); m.geometry = geo;
    };
    return {
      group,
      set(quads) {
        const op = [], tr = [];
        for (const q of quads) (((q.color >>> 24) & 255) < 255 ? tr : op).push(q);
        build(a, op); build(b, tr);
      },
    };
  }

  window.Packs2 = { Shapes, M, Ice, Knight, Raven, WingIdle, mesh };
})();
