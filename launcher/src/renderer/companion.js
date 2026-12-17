/* Slime Client – the companion (pet) models, ported 1:1 from the mod's CompanionModel.java so the launcher
   shows exactly the pet you see in game. window.companionModel(kind, t, move, flying, seed) returns quads
   in model pixels (y up, the pet faces -z): { pos: [12], uv: [8], color: 0xAARRGGBB, bright, n: [3] }.
   Keep it in sync with CompanionModel.java. */
(function () {
  const TAU = Math.PI * 2;

  // ------------------------------------------------------------------ a tiny column-major 4x4 matrix (JOML semantics: m = m * op)
  const ident = () => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
  function mul(a, b) {
    const r = new Array(16);
    for (let c = 0; c < 4; c++) for (let rI = 0; rI < 4; rI++) {
      let s = 0;
      for (let k = 0; k < 4; k++) s += a[k * 4 + rI] * b[c * 4 + k];
      r[c * 4 + rI] = s;
    }
    return r;
  }
  const T = (x, y, z) => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1];
  const S = (x, y, z) => [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1];
  const RX = (a) => { const c = Math.cos(a), s = Math.sin(a); return [1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1]; };
  const RY = (a) => { const c = Math.cos(a), s = Math.sin(a); return [c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1]; };
  const RZ = (a) => { const c = Math.cos(a), s = Math.sin(a); return [c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]; };

  const rad = (d) => (d * Math.PI) / 180;
  const frac = (v) => v - Math.floor(v);

  function withAlpha(argb, a) {
    const al = Math.round(((argb >>> 24) & 0xff) * Math.max(0, Math.min(1, a)));
    return ((al << 24) | (argb & 0xffffff)) >>> 0;
  }
  function lerpColor(a, b, f) {
    f = Math.max(0, Math.min(1, f));
    let r = 0;
    for (let s = 0; s < 32; s += 8) {
      const ca = (a >>> s) & 0xff, cb = (b >>> s) & 0xff;
      r |= Math.round(ca + (cb - ca) * f) << s;
    }
    return r >>> 0;
  }
  function cellUV(cell) {
    const c = 32 / 128, inset = 0.6 / 128, u = (cell % 4) * c, v = Math.floor(cell / 4) * c;
    return [u + inset, v + inset, u + c - inset, v + c - inset];
  }

  function Model(t, move, flying, seed) {
    this.t = t; this.move = move; this.flying = flying; this.seed = seed;
    this.quads = []; this.stack = []; this.m = ident();
  }
  const P = Model.prototype;
  P.push = function () { this.stack.push(this.m.slice()); };
  P.pop = function () { this.m = this.stack.pop(); };
  P.scale = function (s) { this.m = mul(this.m, S(s, s, s)); };
  P.scale3 = function (x, y, z) { this.m = mul(this.m, S(x, y, z)); };
  P.translate = function (x, y, z) { this.m = mul(this.m, T(x, y, z)); };
  P.rotateX = function (a) { this.m = mul(this.m, RX(a)); };
  P.rotateY = function (a) { this.m = mul(this.m, RY(a)); };
  P.rotateZ = function (a) { this.m = mul(this.m, RZ(a)); };
  /** Stable pseudo-random 0..1 for particle k (same as the mod's hash). */
  P.hash = function (k, salt) {
    let h = (Math.imul(k, 374761393) + Math.imul(salt, 668265263) + Math.imul(this.seed, 1274126177)) | 0;
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    return ((h ^ (h >>> 16)) & 0xffffff) / 0xffffff;
  };
  P.emit = function (xyz, uv, color, bright, nx, ny, nz) {
    const m = this.m, pos = new Array(12);
    for (let i = 0; i < 4; i++) {
      const x = xyz[i * 3], y = xyz[i * 3 + 1], z = xyz[i * 3 + 2];
      pos[i * 3] = m[0] * x + m[4] * y + m[8] * z + m[12];
      pos[i * 3 + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
      pos[i * 3 + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
    }
    let a = m[0] * nx + m[4] * ny + m[8] * nz, b = m[1] * nx + m[5] * ny + m[9] * nz, c = m[2] * nx + m[6] * ny + m[10] * nz;
    const l = Math.hypot(a, b, c) || 1;
    this.quads.push({ pos, uv: uv.slice(), color: color >>> 0, bright, n: [a / l, b / l, c / l] });
  };
  P.box = function (x, y, z, w, h, d, cell, color, bright) {
    const c = cellUV(cell);
    const x0 = x - w / 2, x1 = x + w / 2, y0 = y - h / 2, y1 = y + h / 2, z0 = z - d / 2, z1 = z + d / 2;
    const uv = [c[0], c[3], c[2], c[3], c[2], c[1], c[0], c[1]];
    this.emit([x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0], uv, color, bright, 0, 0, -1);
    this.emit([x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1], uv, color, bright, 0, 0, 1);
    this.emit([x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0], uv, color, bright, -1, 0, 0);
    this.emit([x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1], uv, color, bright, 1, 0, 0);
    this.emit([x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0], uv, color, bright, 0, 1, 0);
    this.emit([x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1], uv, color, bright, 0, -1, 0);
  };
  P.cube = function (x, y, z, size, color) {
    if ((color >>> 24) < 4) return;
    this.box(x, y, z, size, size, size, 5, color, true);
  };
  P.plane = function (ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, cell, fu0, fv0, fu1, fv1, color, bright) {
    const c = cellUV(cell);
    const u0 = c[0] + (c[2] - c[0]) * fu0, u1 = c[0] + (c[2] - c[0]) * fu1, v0 = c[1] + (c[3] - c[1]) * fv0, v1 = c[1] + (c[3] - c[1]) * fv1;
    const e1 = [bx - ax, by - ay, bz - az], e2 = [dx - ax, dy - ay, dz - az];
    const n = [e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0]];
    this.emit([ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz], [u0, v0, u1, v0, u1, v1, u0, v1], color, bright, n[0], n[1], n[2]);
  };
  P.ring = function (rIn, rOut, segs, uOffset, color) {
    for (let i = 0; i < segs; i++) {
      const a0 = (i * TAU) / segs, a1 = ((i + 1) * TAU) / segs;
      const c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
      const u0 = frac(i / segs + uOffset), u1 = u0 + 1 / segs;
      this.emit([c0 * rIn, s0 * rIn, 0, c1 * rIn, s1 * rIn, 0, c1 * rOut, s1 * rOut, 0, c0 * rOut, s0 * rOut, 0],
        [u0, 0.505, u1, 0.505, u1, 0.995, u0, 0.995], color, true, 0, 0, 1);
    }
  };
  const sp = (r, th, ph) => [r * Math.sin(th) * Math.cos(ph), r * Math.cos(th), r * Math.sin(th) * Math.sin(ph)];
  P.sphere = function (r, lat, lon, cell, color, bright) {
    const c = cellUV(cell);
    for (let i = 0; i < lat; i++) {
      const t0 = (Math.PI * i) / lat, t1 = (Math.PI * (i + 1)) / lat;
      for (let j = 0; j < lon; j++) {
        const p0 = (TAU * j) / lon, p1 = (TAU * (j + 1)) / lon;
        const a = sp(r, t0, p0), b = sp(r, t0, p1), d = sp(r, t1, p1), e = sp(r, t1, p0);
        const u0 = c[0] + ((c[2] - c[0]) * j) / lon, u1 = c[0] + ((c[2] - c[0]) * (j + 1)) / lon;
        const v0 = c[1] + ((c[3] - c[1]) * i) / lat, v1 = c[1] + ((c[3] - c[1]) * (i + 1)) / lat;
        const mt = (t0 + t1) / 2, mp = (p0 + p1) / 2;
        this.emit([...a, ...b, ...d, ...e], [u0, v0, u1, v0, u1, v1, u0, v1], color, bright,
          Math.sin(mt) * Math.cos(mp), Math.cos(mt), Math.sin(mt) * Math.sin(mp));
      }
    }
  };

  // ------------------------------------------------------------------ models (same as CompanionModel.java)
  P.slime = function () {
    const t = this.t, cycle = (t * 0.85) % 1;
    let hop = 0, squash = 1;
    if (cycle < 0.62) { const k = cycle / 0.62; hop = Math.sin(k * Math.PI) * 3.4; squash = 1 + 0.12 * Math.sin(k * Math.PI * 2) * (1 - k); }
    else { const k = (cycle - 0.62) / 0.38; squash = 1 - 0.24 * Math.sin(k * Math.PI); }
    const wide = 1 / Math.sqrt(squash);
    this.push(); this.scale(0.9);
    this.rotateY(rad(Math.sin(t * 0.7) * 18));
    this.translate(0, hop, 0);
    this.scale3(wide, squash, wide);
    this.box(0, 2.2, 0, 3.4, 3.4, 3.4, 1, 0xffffffff, false);
    this.box(-1.3, 3.8, -3.05, 1.1, 1.2, 0.2, 3, 0xffffffff, false);
    this.box(1.3, 3.8, -3.05, 1.1, 1.2, 0.2, 3, 0xffffffff, false);
    this.box(0.7, 1.9, -3.05, 0.9, 0.5, 0.2, 7, 0xffffffff, false);
    this.box(0, 3, 0, 6, 6, 6, 0, 0xffffffff, false);
    this.pop();
  };
  P.dragon = function () {
    const t = this.t, beat = this.flying ? 9.5 : 5.5 + this.move * 2, flapAmp = this.flying ? 44 : 30;
    this.push(); this.scale(0.78);
    this.translate(0, Math.sin(t * 2.2) * 1.3, 0);
    this.rotateX(rad(Math.sin(t * 2.2 + 0.8) * 4));
    // torso: chest, body and haunches, narrower toward the tail
    this.box(0, 0.2, -1.6, 4.6, 3.8, 3.6, 0, 0xffffffff, false);
    this.box(0, 0, 1.2, 4.2, 3.4, 3.4, 0, 0xffffffff, false);
    this.box(0, -0.1, 3.4, 3.4, 2.9, 2.2, 0, 0xffffffff, false);
    // belly plates
    for (let i = 0; i < 4; i++) this.box(0, -1.8, -2.4 + i * 1.6, 3.2 - i * 0.3, 0.5, 1.3, 1, 0xffffffff, false);
    // back ridge, smaller toward the tail
    for (let i = 0; i < 5; i++) {
      this.push(); this.translate(0, 2.0 - i * 0.12, -2.6 + i * 1.45); this.rotateX(rad(-28));
      this.box(0, 0.5, 0, 0.5, 1.4 - i * 0.15, 0.9, 2, 0xffffffff, false);
      this.pop();
    }
    // legs tucked under the body, claws forward
    for (let s = -1; s <= 1; s += 2) {
      this.push(); this.translate(s * 2.0, -1.3, -1.8); this.rotateX(rad(35 + Math.sin(t * 2.2) * 4));
      this.box(0, -0.9, 0, 1.0, 2.0, 1.0, 0, 0xffffffff, false);
      this.box(0, -2.0, -0.4, 1.1, 0.5, 1.3, 2, 0xffffffff, false);
      this.pop();
      this.push(); this.translate(s * 1.8, -1.0, 3.2); this.rotateX(rad(-30));
      this.box(0, -0.6, 0.4, 1.3, 1.8, 1.6, 0, 0xffffffff, false);
      this.box(0, -1.6, 0.2, 1.1, 0.5, 1.4, 2, 0xffffffff, false);
      this.pop();
    }
    // the neck in two bends, then the head
    this.push();
    this.translate(0, 1.2, -3.3);
    this.rotateX(rad(38 + Math.sin(t * 1.6) * 5));
    this.box(0, 0, -1.3, 2.4, 2.3, 2.8, 0, 0xffffffff, false);
    this.box(0, 1.25, -1.3, 0.4, 0.8, 0.8, 2, 0xffffffff, false);
    this.translate(0, 0, -2.6);
    this.rotateX(rad(-20 + Math.sin(t * 1.6 + 0.5) * 4));
    this.box(0, 0, -1.1, 2.1, 2.0, 2.4, 0, 0xffffffff, false);
    this.box(0, 1.1, -1.1, 0.4, 0.7, 0.7, 2, 0xffffffff, false);
    this.translate(0, 0.3, -2.2);
    this.rotateX(rad(-24 + Math.sin(t * 1.6 + 1) * 6));
    // skull, brow ridge, snout with nostrils
    this.box(0, 0.5, -1.2, 3.2, 2.6, 2.8, 0, 0xffffffff, false);
    this.box(0, 1.7, -1.9, 3.4, 0.6, 1.4, 0, 0xffffffff, false);
    this.box(0, 0.3, -3.6, 2.2, 1.3, 2.4, 6, 0xffffffff, false);
    this.box(-0.55, 0.98, -4.5, 0.35, 0.2, 0.35, 3, 0xffffffff, true);
    this.box(0.55, 0.98, -4.5, 0.35, 0.2, 0.35, 3, 0xffffffff, true);
    // the jaw, opening a little now and then
    this.push();
    this.translate(0, -0.45, -2.0);
    this.rotateX(rad(Math.pow(Math.max(0, Math.sin(t * 0.9)), 8) * 22));
    this.box(0, -0.35, -1.5, 2.0, 0.7, 2.8, 6, 0xffffffff, false);
    this.pop();
    // glowing eyes
    this.box(-1.63, 0.95, -2.0, 0.25, 0.7, 0.9, 3, 0xffffffff, true);
    this.box(1.63, 0.95, -2.0, 0.25, 0.7, 0.9, 3, 0xffffffff, true);
    for (let s = -1; s <= 1; s += 2) {
      // curved horns in two pieces
      this.push();
      this.translate(s * 1.0, 1.9, -0.6);
      this.rotateX(rad(-35));
      this.rotateZ(rad(s * -12));
      this.box(0, 0, 1.0, 0.7, 0.7, 2.0, 2, 0xffffffff, false);
      this.translate(0, 0, 2.0);
      this.rotateX(rad(28));
      this.box(0, 0, 0.8, 0.45, 0.45, 1.6, 2, 0xffffffff, false);
      this.pop();
      // a frill behind each cheek
      this.push();
      this.translate(s * 1.6, 0.6, -0.4);
      this.rotateY(rad(s * 35));
      this.plane(0, -0.6, 0, 0, 1.2, 0, 0, 0.4, 1.8, 0, -0.4, 1.4, 4, 0, 0, 0.5, 0.5, 0xffffffff, false);
      this.pop();
    }
    this.pop();
    // the tail: six segments swinging in a wave, a spade at the tip
    this.push();
    this.translate(0, 0, 4.4);
    for (let i = 0; i < 6; i++) {
      this.rotateY(rad(Math.sin(t * 2.6 - i * 0.7) * (9 + this.move * 5)));
      this.rotateX(rad(-5 + Math.sin(t * 2.2 - i * 0.6) * 4));
      const len = 2.0, w = 2.4 - 0.32 * i, h = 2.0 - 0.27 * i;
      this.box(0, 0, len / 2, w, h, len, 0, 0xffffffff, false);
      if (i % 2 === 0) this.box(0, h / 2 + 0.25, len / 2, 0.35, 0.6, 0.6, 2, 0xffffffff, false);
      this.translate(0, 0, len);
    }
    this.plane(0, 0, -0.2, 1.4, 0, 1.0, 0, 0, 2.8, -1.4, 0, 1.0, 4, 0, 0, 1, 1, 0xffffffff, false);
    this.pop();
    // wings: arm, forearm and three finger bones, the membrane stretched between them
    for (let s = -1; s <= 1; s += 2) {
      const flap = Math.sin(t * beat) * flapAmp;
      this.push();
      this.translate(s * 2.2, 1.7, -1.2);
      this.rotateZ(rad(s * (flap + 14)));
      this.rotateY(rad(s * -8));
      this.box(s * 2.2, 0, 0, 4.4, 0.6, 0.6, 7, 0xffffffff, false);
      this.plane(0, 0, 0.2, s * 4.4, 0, 0, s * 4.0, 0, 3.4, 0, 0, 4.2, 4, 0, 0, 0.35, 1, 0xffffffff, false);
      this.translate(s * 4.4, 0, 0);
      this.rotateZ(rad(s * flap * 0.5));
      this.rotateY(rad(s * -12));
      this.box(s * 2.0, 0, 0, 4.0, 0.5, 0.5, 7, 0xffffffff, false);
      this.translate(s * 4.0, 0, 0);
      // the fingers fan backwards from the wrist; the skin spans wrist, elbow and finger tips
      let px = s * -4.0, pz = 3.6;
      for (let f = 0; f < 3; f++) {
        const a = rad(-10 + f * 34 + Math.sin(t * beat - 0.6) * 4), len = 5.0 + (f === 1 ? 0.6 : 0) - f * 0.3;
        const tx = s * Math.cos(a) * len, tz = Math.sin(a) * len;
        this.push();
        this.rotateY(-s * a);
        this.box(s * len / 2, 0, 0, len, 0.35, 0.35, 7, 0xffffffff, false);
        this.pop();
        this.plane(0, 0, 0, tx, 0, tz, px, 0, pz, px * 0.5, 0, pz * 0.5, 4, 0.35 + f * 0.2, 0, 0.55 + f * 0.15, 1, 0xffffffff, false);
        px = tx;
        pz = tz;
      }
      this.pop();
    }
    this.pop();
  };
  P.phoenix = function () {
    const t = this.t, beat = this.flying ? 10 : 6.5;
    this.push(); this.scale(0.8);
    this.translate(0, Math.sin(t * 2.5) * 1.4, 0);
    this.rotateX(rad(Math.sin(t * 2.5 + 0.6) * 5));
    // breast, back and a tapering rump
    this.box(0, -0.2, -1.4, 3.0, 3.2, 2.8, 1, 0xffffffff, true);
    this.box(0, 0.3, 0.6, 3.2, 2.8, 3.0, 0, 0xffffffff, true);
    this.box(0, 0.4, 2.4, 2.4, 2.0, 1.6, 0, 0xffffffff, true);
    // layered feathers on the back
    for (let i = 0; i < 3; i++) {
      this.push(); this.translate(0, 1.75 - i * 0.2, -0.8 + i * 1.2); this.rotateX(rad(-18 + Math.sin(t * 2.5 + i) * 4));
      this.plane(-1.6, 0, 0, 1.6, 0, 0, 1.2, 0, 1.9, -1.2, 0, 1.9, 4, 0, 0, 1, 1, 0xffffffff, true);
      this.pop();
    }
    // talons tucked under
    for (let s = -1; s <= 1; s += 2) {
      this.box(s * 0.8, -1.9, -0.4, 0.4, 0.9, 0.4, 2, 0xffffffff, true);
      this.box(s * 0.8, -2.4, -0.7, 0.6, 0.3, 0.9, 2, 0xffffffff, true);
    }
    // neck and head, looking around
    this.push();
    this.translate(0, 1.4, -2.6);
    this.rotateX(rad(-15 + Math.sin(t * 2) * 6));
    this.box(0, 0.6, -0.4, 1.8, 2.0, 1.6, 1, 0xffffffff, true);
    this.translate(0, 1.6, -0.6);
    this.rotateX(rad(Math.sin(t * 2 + 0.6) * 6));
    this.rotateY(rad(Math.sin(t * 0.7) * 12));
    this.box(0, 0.4, -0.6, 2.3, 2.2, 2.4, 0, 0xffffffff, true);
    // a hooked beak
    this.box(0, 0.2, -2.2, 0.9, 0.8, 1.2, 2, 0xffffffff, true);
    this.push();
    this.translate(0, 0.25, -2.8);
    this.rotateX(rad(30));
    this.box(0, -0.3, -0.2, 0.7, 0.8, 0.5, 2, 0xffffffff, true);
    this.pop();
    this.box(-1.17, 0.8, -1.2, 0.2, 0.6, 0.6, 3, 0xffffffff, true);
    this.box(1.17, 0.8, -1.2, 0.2, 0.6, 0.6, 3, 0xffffffff, true);
    // a crest of five flame feathers
    for (let i = 0; i < 5; i++) {
      const L = 3.0 - Math.abs(i - 2) * 0.45;
      this.push();
      this.translate(0, 1.4, 0.3 - i * 0.25);
      this.rotateZ(rad((i - 2) * 14));
      this.rotateX(rad(-30 - i * 6 + Math.sin(t * 3 + i) * 8));
      this.plane(-0.5, 0, 0, 0.5, 0, 0, 0.25, L, 0.3, -0.25, L, 0.3, 4, 0, 0, 1, 1, 0xffffffff, true);
      this.pop();
    }
    this.pop();
    // five long tail streamers that curl at the ends
    for (let i = -2; i <= 2; i++) {
      this.push();
      this.translate(0, 0.6, 3.0);
      this.rotateY(rad(i * 16 + Math.sin(t * 2.4 + i) * 7));
      this.rotateX(rad(-14 + Math.sin(t * 2.4 + i * 0.7) * 6));
      for (let j = 0; j < 3; j++) {
        const w0 = 0.75 * (1 - j * 0.22), w1 = 0.75 * (1 - (j + 1) * 0.22);
        this.plane(-w0, 0, 0, w0, 0, 0, w1, 0, 3.0, -w1, 0, 3.0, 4, 0, j / 3, 1, (j + 1) / 3, 0xffffffff, true);
        this.translate(0, 0, 3.0);
        this.rotateX(rad(12 + Math.sin(t * 3 - j + i) * 8));
      }
      this.pop();
    }
    // wings: the inner wing, then five primaries fanned out
    for (let s = -1; s <= 1; s += 2) {
      const flap = Math.sin(t * beat) * 46;
      this.push();
      this.translate(s * 1.6, 1.2, -0.6);
      this.rotateZ(rad(s * (flap + 8)));
      this.plane(0, 0, -1.6, s * 5.5, 0, -2.0, s * 5.5, 0, 2.2, 0, 0, 2.6, 4, 0, 0, 0.5, 1, 0xffffffff, true);
      this.translate(s * 5.5, 0, 0);
      this.rotateZ(rad(s * flap * 0.6));
      for (let k = 0; k < 5; k++) {
        this.push();
        this.rotateY(rad(-s * (-8 + k * 17)));
        this.plane(0, 0, -0.55, s * (6.8 - k * 0.6), 0, -0.25, s * (6.5 - k * 0.6), 0, 0.75, 0, 0, 0.85, 4, 0.5, 0, 1, 1, 0xffffffff, true);
        this.pop();
      }
      this.pop();
    }
    // flames trailing off the body
    for (let k = 0; k < 18; k++) {
      const age = frac(t * 0.9 + k / 18), ox = (this.hash(k, 1) - 0.5) * 3, oz = 1.5 + this.hash(k, 2) * 2, size = 0.9 * (1 - age) + 0.2;
      this.cube(ox * (1 - age * 0.5), -0.5 + age * 4.5, oz + age * 5, size,
        withAlpha(lerpColor(lerpColor(0xfffff1a8, 0xffff7a1a, Math.min(1, age * 1.6)), 0xff8a1505, Math.max(0, age * 1.6 - 0.6)), 1 - age));
    }
    this.pop();
  };
  P.wisp = function () {
    const t = this.t;
    this.push(); this.scale(0.85);
    this.translate(0, Math.sin(t * 1.9) * 1.6, 0);
    this.rotateY(rad(Math.sin(t * 0.8) * 14));
    // a breathing core in three glowing shells
    this.push();
    this.scale(1 + 0.06 * Math.sin(t * 3));
    this.sphere(2.3, 8, 14, 0, 0xffffffff, true);
    this.pop();
    this.sphere(3.0, 7, 14, 0, 0x66ffffff, true);
    this.sphere(3.8, 6, 14, 0, 0x26ffffff, true);
    // the face: two eyes that blink now and then
    const blink = frac(t / 4.3) < 0.04 ? 0.15 : 1;
    this.box(-0.85, 0.5, -2.2, 0.6, 0.9 * blink, 0.2, 3, 0xffffffff, true);
    this.box(0.85, 0.5, -2.2, 0.6, 0.9 * blink, 0.2, 3, 0xffffffff, true);
    // three ribbon tails flowing behind
    for (let r = 0; r < 3; r++) {
      const a = (r * TAU) / 3 + t * 0.6, bx = Math.cos(a) * 1.1, by = Math.sin(a) * 1.1;
      let px = bx, py = by, pz = 1.8, w0 = 1.2;
      for (let j = 1; j <= 6; j++) {
        const z = 1.8 + j * 1.5;
        const x = bx * (1 + j * 0.25) + Math.sin(t * 3 - j * 0.75 + r * 2.1) * j * 0.38;
        const y = by * (1 + j * 0.25) + Math.cos(t * 2.6 - j * 0.7 + r * 1.7) * j * 0.32;
        const w1 = 1.2 * (1 - j / 7);
        this.plane(px - w0, py, pz, px + w0, py, pz, x + w1, y, z, x - w1, y, z, 4, 0, (j - 1) / 6, 1, j / 6, withAlpha(0xffffffff, 1 - j / 7), true);
        px = x; py = y; pz = z; w0 = w1;
      }
    }
    // a tilted ring of stardust turning around it
    this.push();
    this.rotateX(rad(68));
    this.rotateZ(rad(14));
    for (let k = 0; k < 28; k++) {
      const a = (k * TAU) / 28 + t * 0.5, rr = 5.0 + 0.5 * Math.sin(k * 2.3), tw = 0.5 + 0.5 * Math.sin(t * 5 + k * 1.3);
      this.cube(Math.cos(a) * rr, Math.sin(a) * rr, 0, 0.3 + 0.2 * tw, withAlpha(k % 3 === 0 ? 0xffff8ae6 : 0xff9fe9ff, 0.45 + 0.55 * tw));
    }
    this.pop();
    // two little moons on their own orbits
    for (let k = 0; k < 2; k++) {
      const a = t * (1.6 + k * 0.7) + k * 3;
      this.push();
      this.rotateZ(rad(k === 0 ? 25 : -35));
      this.translate(Math.cos(a) * 6.4, 0, Math.sin(a) * 6.4);
      this.sphere(0.75 - k * 0.15, 4, 8, 0, k === 0 ? 0xff9fe9ff : 0xffff8ae6, true);
      this.pop();
    }
    // stars on three tilted paths
    for (let k = 0; k < 12; k++) {
      const lane = k % 3, a = t * (1.2 + lane * 0.35) + k * 2.1;
      this.push();
      this.rotateZ(rad(lane * 55 - 30));
      const twinkle = 0.55 + 0.45 * Math.sin(t * 6 + k * 1.7);
      this.cube(Math.cos(a) * 5, 0, Math.sin(a) * 5, 0.45 + 0.3 * twinkle, withAlpha(lane === 0 ? 0xffffffff : lane === 1 ? 0xffff8ae6 : 0xff9fe9ff, twinkle));
      this.pop();
    }
    this.pop();
  };
  P.blackHole = function () {
    const t = this.t;
    this.push(); this.scale(1.05);
    this.translate(0, Math.sin(t * 1.2) * 1.1, 0);
    const beatT = frac(t / 2.8), beat = Math.exp(-beatT * 9);
    this.sphere(3, 10, 18, 7, 0xff000000, true);
    this.sphere(3.35, 8, 16, 5, withAlpha(0xffb03cff, 0.06 + 0.2 * beat), true);
    this.sphere(4.3, 7, 14, 5, withAlpha(0xff5a1fa0, 0.035 + 0.07 * beat), true);
    const pulse = 0.75 + 0.25 * Math.sin(t * 3) + 0.3 * beat;
    this.push();
    this.rotateY(t * 0.4);
    this.ring(3.05, 4.1, 44, 0, withAlpha(0xffffe8c2, 0.85 * pulse));
    this.rotateY(Math.PI / 2);
    this.ring(3.05, 4.1, 44, 0.5, withAlpha(0xffffe8c2, 0.85 * pulse));
    this.rotateX(rad(45));
    this.rotateZ(t * 0.7);
    this.ring(3.1, 3.7, 44, 0.25, withAlpha(0xffffffff, 0.6 * pulse));
    this.pop();
    this.push();
    this.rotateX(rad(-90 + 17 + Math.sin(t * 0.37) * 4));
    this.rotateY(rad(Math.sin(t * 0.23) * 6));
    this.rotateZ(rad(Math.sin(t * 0.5) * 5));
    const spin = t * 0.9;
    this.ring(3.4, 10, 64, spin / TAU, 0xffffffff);
    this.ring(3.3, 5.6, 48, (spin / TAU) * 2.6, withAlpha(0xfffff1d6, 0.75 + 0.25 * beat));
    this.ring(3.2, 13, 64, (-spin / TAU) * 0.6, 0x66ffffff);
    this.ring(9, 16, 64, (spin / TAU) * 0.35, 0x30b03cff);
    const sw = 3.5 + beatT * 15;
    this.ring(sw, sw + 1.2 + beatT * 2, 64, 0, withAlpha(0xffffe8c2, (1 - beatT) * 0.8));
    for (let k = 0; k < 64; k++) {
      const age = frac(t * 0.32 + k / 64), fade = Math.min(1, age * 6) * Math.min(1, (1 - age) * 8), wobble = (this.hash(k, 4) - 0.5) * 0.8;
      for (let tail = 0; tail < 3; tail++) {
        const ag = Math.max(0, age - tail * 0.018), r = 3.3 + 10.5 * Math.pow(1 - ag, 1.25);
        const a = this.hash(k, 3) * TAU + ag * ag * TAU * 3 + spin, heat = 1 - (r - 3.3) / 10.5;
        const col = lerpColor(lerpColor(0xffb03cff, 0xffff8a2a, Math.min(1, heat * 1.7)), 0xffffffff, Math.max(0, heat * 2 - 1));
        this.cube(Math.cos(a) * r, Math.sin(a) * r, wobble * (1 - heat), (0.35 + 0.5 * heat) * (1 - tail * 0.28), withAlpha(col, fade * (1 - tail * 0.35)));
      }
    }
    this.pop();
    for (let k = 0; k < 9; k++) {
      const life = frac(t * 0.11 + k / 9), r = 15 - life * 11;
      this.push();
      this.rotateZ(rad(this.hash(k, 7) * 360));
      this.rotateX(rad(60 + this.hash(k, 8) * 60));
      this.rotateZ(this.hash(k, 9) * TAU + t * (0.4 + 6 / r));
      this.translate(r, 0, 0);
      this.rotateZ(t * 2 + k);
      const stretch = 1 + 3.5 * life * life;
      const col = withAlpha(lerpColor(0xff3a2a4a, 0xffffb347, life * life), Math.min(1, (1 - life) * 6) * Math.min(1, life * 8 + 0.2));
      this.box(0, 0, 0, 0.45, 0.45 * stretch, 0.45, 5, col, true);
      this.pop();
    }
    for (let k = 0; k < 26; k++) {
      const age = frac(t * 0.42 + k * 0.618), th = this.hash(k, 11) * TAU, ph = Math.acos(this.hash(k, 12) * 2 - 1);
      const dx = Math.sin(ph) * Math.cos(th), dy = Math.cos(ph), dz = Math.sin(ph) * Math.sin(th);
      const r = 3.2 + 13 * (1 - age) * (1 - age);
      const col = withAlpha(lerpColor(0xffcfe8ff, 0xffffd08a, age), Math.min(1, age * 5) * Math.min(1, (1 - age) * 10));
      for (let s = 0; s < 3; s++) {
        const rr = r + s * (0.4 + 1.6 * age);
        this.cube(dx * rr, dy * rr, dz * rr, 0.28 * (1 - s * 0.25), withAlpha(col, 1 - s * 0.3));
      }
    }
    for (let k = 0; k < 34; k++) {
      const age = frac(t * 0.8 + k / 34), dir = k % 2 === 0 ? 1 : -1, a = k * 2.4 + age * 9 + t * 3, spread = 0.25 + age * 1.6;
      const col = withAlpha(lerpColor(0xffe9fbff, 0xff8a4dff, age), 1 - age);
      this.cube(Math.cos(a) * spread, dir * (3.6 + age * 10.5), Math.sin(a) * spread, 0.7 * (1 - age) + 0.2, col);
    }
    for (let dir = -1; dir <= 1; dir += 2) {
      const glow = 0.35 + 0.25 * Math.sin(t * 7 + dir) + 0.4 * beat;
      this.box(0, dir * 8.5, 0, 0.5, 10, 0.5, 5, withAlpha(0xffdce8ff, glow), true);
      this.box(0, dir * 7.5, 0, 1.3, 8, 1.3, 5, withAlpha(0xff8a4dff, glow * 0.3), true);
    }
    this.pop();
  };

  P.lollipop = function () {
    const t = this.t;
    this.push();
    // hovering above the shoulder: a soft bob, a gentle sway and tilt
    this.translate(0, 7.6 + Math.sin(t * 1.8) * 0.7, 0);
    this.rotateY(rad(Math.sin(t * 0.7) * 28));
    this.rotateZ(rad(Math.sin(t * 1.3) * 7));
    // the stick, with a ribbon bow where it meets the candy
    this.box(0, -3.6, 0, 0.55, 5.6, 0.55, 5, 0xffffffff, false);
    for (let s = -1; s <= 1; s += 2) {
      this.push();
      this.translate(0, -1.55, 0);
      this.rotateZ(rad(s * (28 + Math.sin(t * 3 + s) * 6)));
      this.plane(0, 0, -0.32, s * 1.6, 0.55, -0.32, s * 1.6, -0.55, -0.32, 0, 0, -0.32, 4, 0, 0, 1, 1, 0xffffffff, false);
      this.plane(0, 0, 0.32, s * 1.6, -0.55, 0.32, s * 1.6, 0.55, 0.32, 0, 0, 0.32, 4, 0, 0, 1, 1, 0xffffffff, false);
      this.pop();
    }
    this.box(0, -1.55, 0, 0.75, 0.6, 0.75, 1, 0xffffffff, false);
    // the candy: a round disc, the swirl turning on both faces, the rim striped pink and blue
    this.push();
    this.translate(0, 1.4, 0);
    this.rotateZ(t * 0.9);
    const R = 3.1, D = 0.55, N = 24;
    const uv = cellUV(0);
    const cu = (uv[0] + uv[2]) / 2, cv = (uv[1] + uv[3]) / 2, ru = (uv[2] - uv[0]) / 2, rv = (uv[3] - uv[1]) / 2;
    for (let i = 0; i < N; i++) {
      const a0 = (i * TAU) / N, a1 = ((i + 1) * TAU) / N;
      const x0 = Math.cos(a0) * R, y0 = Math.sin(a0) * R, x1 = Math.cos(a1) * R, y1 = Math.sin(a1) * R;
      const u0 = cu + Math.cos(a0) * ru, v0 = cv - Math.sin(a0) * rv, u1 = cu + Math.cos(a1) * ru, v1 = cv - Math.sin(a1) * rv;
      this.emit([0, 0, -D, x1, y1, -D, x0, y0, -D, 0, 0, -D], [cu, cv, u1, v1, u0, v0, cu, cv], 0xffffffff, true, 0, 0, -1);
      this.emit([0, 0, D, x0, y0, D, x1, y1, D, 0, 0, D], [cu, cv, u0, v0, u1, v1, cu, cv], 0xffffffff, true, 0, 0, 1);
      // rim: alternate pink (cell 1) and light blue (cell 2) bands
      const rc = cellUV(i % 2 === 0 ? 1 : 2);
      this.emit([x0, y0, -D, x1, y1, -D, x1, y1, D, x0, y0, D], [rc[0], rc[1], rc[2], rc[1], rc[2], rc[3], rc[0], rc[3]], 0xffffffff, true,
        Math.cos((a0 + a1) / 2), Math.sin((a0 + a1) / 2), 0);
    }
    this.pop();
    // a glossy shine sweeping over the candy now and then
    const sweep = frac(t * 0.22);
    if (sweep < 0.3) {
      const k = sweep / 0.3, sx = -3 + k * 6;
      this.plane(sx - 0.35, 3.8, -0.7, sx + 0.35, 3.8, -0.7, sx - 0.15, -1.0, -0.7, sx - 0.85, -1.0, -0.7, 5, 0, 0, 1, 1, withAlpha(0xffffffff, 0.55 * Math.sin(k * Math.PI)), true);
    }
    // sugar sparkles, pink and blue, twinkling around it
    for (let k = 0; k < 10; k++) {
      const a = t * (0.8 + (k % 3) * 0.25) + k * 2.2, rr = 4.6 + Math.sin(k * 1.7 + t) * 0.6, tw = 0.5 + 0.5 * Math.sin(t * 5 + k * 1.9);
      this.cube(Math.cos(a) * rr, 1.4 + Math.sin(a * 1.3 + k) * 2.2, Math.sin(a) * rr, 0.28 + 0.22 * tw, withAlpha(k % 2 === 0 ? 0xffff8fd0 : 0xff8fdcff, 0.4 + 0.6 * tw));
    }
    this.pop();
  };
  P.gem = function () {
    const t = this.t;
    this.push();
    this.translate(0, 7.5 + Math.sin(t * 1.6) * 0.7, 0);
    this.rotateY(t * 0.8);
    this.rotateZ(rad(12));
    const sides = 8, r = 1.9, half = 1.9, tip = 3.4;
    for (let i = 0; i < sides; i++) {
      const a0 = (i * TAU) / sides, a1 = ((i + 1) * TAU) / sides;
      const x0 = Math.cos(a0) * r, z0 = Math.sin(a0) * r, x1 = Math.cos(a1) * r, z1 = Math.sin(a1) * r, fu0 = i / sides, fu1 = (i + 1) / sides;
      this.plane(x0, -half, z0, x1, -half, z1, x1, half, z1, x0, half, z0, 0, fu0, 0.3, fu1, 0.7, 0xffffffff, true);
      this.plane(x0, half, z0, x1, half, z1, 0, tip, 0, 0, tip, 0, 0, fu0, 0, fu1, 0.3, 0xffdfffe6, true);
      this.plane(x1, -half, z1, x0, -half, z0, 0, -tip, 0, 0, -tip, 0, 0, fu0, 0.7, fu1, 1, 0xffb8f0c4, true);
    }
    this.pop();
    for (let k = 0; k < 12; k++) {
      const age = frac(t * 0.55 + k / 12), a = this.hash(k, 5) * TAU, rr = 1.2 + this.hash(k, 6) * 2.2;
      this.cube(Math.cos(a) * rr, 7.5 + 2 - age * 7, Math.sin(a) * rr, 0.35 * (1 - age) + 0.1,
        withAlpha(k % 3 === 0 ? 0xffd8ffe0 : 0xff3dff6e, Math.min(1, age * 6) * (1 - age)));
    }
  };
  /** spin: seconds since the last jackpot (in the launcher: none, so 99 – the idle reels). */
  P.slots = function (spin) {
    const t = this.t;
    this.push();
    this.translate(0, 6.5 + Math.sin(t * 1.5) * 0.6, 0);
    this.rotateY(rad(Math.sin(t * 0.6) * 16));
    this.scale(0.72);
    this.box(0, 0, 0, 6, 6.5, 4, 0, 0xffffffff, false);
    this.box(0, 3.6, 0, 6.4, 0.8, 4.4, 1, 0xffffffff, false);
    this.box(0, -3.6, 0, 6.6, 0.8, 4.6, 1, 0xffffffff, false);
    this.box(0, 4.6, -0.4, 5.6, 1.2, 1.2, 6, 0xffffffff, true);
    this.box(0, 0.6, -2.05, 5.2, 2.8, 0.1, 7, 0xffffffff, false);
    for (let i = 0; i < 3; i++) {
      const stop = 0.8 + i * 0.35;
      const o = spin < stop ? frac(spin * 7 + i * 0.37) * 0.75 : spin < 30 ? 0.25 : i === 0 ? 0 : i === 1 ? 0.5 : 0.75;
      const x = -1.7 + i * 1.7;
      this.plane(x - 0.75, -0.6, -2.12, x + 0.75, -0.6, -2.12, x + 0.75, 1.8, -2.12, x - 0.75, 1.8, -2.12, 4, 0, o + 0.25, 1, o, 0xffffffff, true);
    }
    this.box(0, -1.6, -2.1, 3.6, 0.6, 0.2, 2, 0xffffffff, false);
    const pull = spin < 0.45 ? Math.sin((spin / 0.45) * Math.PI) : 0;
    this.push();
    this.translate(3.3, 0.8, 0);
    this.rotateX(rad(-20 + pull * 75));
    this.box(0, 1.6, 0, 0.35, 3.2, 0.35, 2, 0xffffffff, false);
    this.box(0, 3.4, 0, 1, 1, 1, 0, 0xffffffff, true);
    this.pop();
    this.pop();
    if (spin > 1.5 && spin < 3.2) {
      const s = spin - 1.5;
      for (let k = 0; k < 14; k++) {
        const vx = (this.hash(k, 21) - 0.5) * 5, vz = -2 - this.hash(k, 22) * 3, vy = 4 + this.hash(k, 23) * 3;
        this.cube(vx * s, 5.4 + vy * s - 9 * s * s, vz * s * 0.6, 0.6, withAlpha(0xffffc94d, Math.min(1, (1.7 - s) * 3)));
      }
    }
  };

  // ------------------------------------------------------------------ the Fallen Angel pet (AngelPet.java, keep in sync)
  // A scene of nodes like FeatherPack.java: position, Euler XYZ rotation, scale, children and at most one mesh
  // (1 plane hanging from its top edge, 2 centred plane, 3 box) with a region of the 256² feather atlas.
  const AR = {
    bladeA: [0, 0, 40, 160], bladeB: [40, 0, 40, 160], bladeC: [80, 0, 40, 160], bladeD: [120, 0, 48, 160],
    scaleA: [168, 0, 40, 48], scaleB: [208, 0, 40, 48], plate: [0, 168, 96, 88],
    skin: [120, 168, 16, 16], face: [136, 168, 16, 16], hair: [152, 168, 16, 16], robe: [168, 168, 16, 16],
    robeDark: [184, 168, 16, 16], halo: [120, 184, 16, 16], hairBack: [136, 184, 16, 16],
  };
  function mulberry(a) { return () => { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
  const node = (o = {}) => ({ x: 0, y: 0, z: 0, rx: 0, ry: 0, rz: 0, sx: 1, sy: 1, sz: 1, kids: [], mesh: 0, ...o });
  const add = (p, n) => { p.kids.push(n); return n; };
  const nbox = (w, h, d, rect, x, y, z) => node({ mesh: 3, w, h, d, rect, x, y, z });
  const feather = (rect, w, h, x, y, z, rx, ry, rz) => node({ mesh: 1, w, h, rect, x, y, z, rx, ry, rz });
  P.face = function (m, x0, y0, x1, y1, z, r, color = 0xffffffff, bright = false) {
    const u0 = r[0] / 256, v0 = r[1] / 256, u1 = (r[0] + r[2]) / 256, v1 = (r[1] + r[3]) / 256;
    const saved = this.m;
    this.m = m;
    this.emit([x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z], [u0, v0, u1, v0, u1, v1, u0, v1], color, bright, 0, 0, 1);
    this.emit([x0, y1, z, x1, y1, z, x1, y0, z, x0, y0, z], [u0, v1, u1, v1, u1, v0, u0, v0], color, bright, 0, 0, -1);
    this.m = saved;
  };
  P.node = function (n, parent, color = 0xffffffff, bright = false) {
    const m = mul(mul(mul(mul(mul(parent, T(n.x, n.y, n.z)), RX(n.rx)), RY(n.ry)), RZ(n.rz)), S(n.sx, n.sy, n.sz));
    if (n.mesh === 1 || n.mesh === 2) {
      const top = n.mesh === 1 ? 0 : n.h / 2;
      this.face(m, -n.w / 2, top, n.w / 2, top - n.h, 0, n.rect, color, bright);
    } else if (n.mesh === 3) {
      const hw = n.w / 2, hh = n.h / 2, hd = n.d / 2;
      this.face(m, -hw, hh, hw, -hh, hd, n.rect, color, bright);
      this.face(mul(m, RY(Math.PI)), -hw, hh, hw, -hh, hd, n.rect, color, bright);
      this.face(mul(m, RY(Math.PI / 2)), -hd, hh, hd, -hh, hw, n.rect, color, bright);
      this.face(mul(m, RY(-Math.PI / 2)), -hd, hh, hd, -hh, hw, n.rect, color, bright);
      this.face(mul(m, RX(-Math.PI / 2)), -hw, hd, hw, -hd, hh, n.rect, color, bright);
      this.face(mul(m, RX(Math.PI / 2)), -hw, hd, hw, -hd, hh, n.rect, color, bright);
    }
    for (const k of n.kids) this.node(k, m, color, bright);
  };
  /** Every ~8 s the angel stretches its wings wide for a moment (0..1). */
  const angelStretch = (t, seed) => { const s = frac(t * 0.125 + (seed & 15) * 0.07); return s < 0.2 ? Math.sin((s / 0.2) * Math.PI) : 0; };
  P.angelWing = function (side, t, rise = 0, fall = 0) {
    const mirror = node({ sx: side }), root = add(mirror, node()), r = mulberry(this.seed + (side > 0 ? 11 : 29));
    const twitch = Math.max(0, Math.sin(t * 0.9 + side) - 0.86) * 4, stretch = Math.max(angelStretch(t, this.seed), rise);
    // a slow, soft beat, the wings opening wide when it stretches
    const beat = Math.sin(t * 2.2);
    // dying, the wings fold in tight; rising again they open as wide as they go
    root.ry = -(0.5 + 0.16 * beat * (1 - fall) + 0.5 * stretch + twitch * 0.25) + 0.45 * fall;
    root.rz = 0.55 + 0.1 * Math.sin(t * 2.2 + 0.6) + 0.35 * stretch + 0.25 * rise + twitch * 0.12 - 0.5 * fall;
    add(root, node({ mesh: 2, w: 4.6, h: 5.6, rect: AR.plate, x: 2.0, y: 0.6, z: 0.15, rz: 0.5 }));
    const blades = [AR.bladeA, AR.bladeB, AR.bladeC, AR.bladeD];
    for (let i = 0; i < 11; i++) {
      const k = i / 10, len = (5.2 + 5.0 * k) * (0.6 + 0.5 * r());
      let th = 1.6 * k + (r() - 0.5) * 0.3;
      if (i === 5) th += 0.5;
      if (i === 3 || i === 8) continue;
      add(root, feather(blades[i % 4], 2.0 + 0.6 * r(), len, 0.6 + 2.6 * k, 2.2 - 0.8 * k, -0.04 * i, 0.1 + 0.2 * k, 0, th * (1 + 0.3 * stretch) + 0.08 * Math.sin(t * 2.1 + i)));
    }
    for (let i = 0; i < 5; i++) {
      const k = i / 4;
      add(root, feather(i % 2 === 0 ? AR.scaleA : AR.scaleB, 2.4, 3.2 + 0.6 * r(), 0.4 + 2.4 * k, 2.4 - 0.4 * k, 0.3, 0.1, 0, 0.35 + 0.5 * k));
    }
    return mirror;
  };
  P.angel = function () {
    const t = this.t, move = this.move, seed = this.seed;
    // the launcher has no kills: the preview shows the angel dying and rising again every 12 s
    const revive = (t + 6) % 12, sm = (x) => { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); };
    const fall = revive < 3.2 ? sm(revive / 0.5) * (1 - sm((revive - 0.9) / 0.5)) : 0;
    const rise = revive < 3.2 ? sm((revive - 0.9) / 0.9) * (1 - sm((revive - 2.2) / 1.0)) : 0;
    const pet = node({ y: 0.15 * Math.sin(t * 1.6) - 1.6 * fall + 4.5 * rise, rx: 0.08 * move - 0.9 * fall });
    for (const s of [-1, 1]) {
      const hip = add(pet, node({ x: s * 0.85, y: 0.7, z: -0.2, rx: -1.45 }));
      add(hip, nbox(1.3, 2.3, 1.3, AR.robeDark, 0, 1.15, 0));
      const knee = add(hip, node({ y: 2.3, rx: 1.45 + 0.3 * Math.sin(t * 1.7 + s * 1.3) }));
      add(knee, nbox(1.2, 2.4, 1.2, AR.skin, 0, -1.2, 0));
    }
    add(pet, nbox(3.2, 3.6, 1.9, AR.robe, 0, 2.5, 0));
    add(pet, nbox(3.3, 0.6, 2.0, AR.robeDark, 0, 1.4, 0));
    for (const s of [-1, 1]) {
      const sh = add(pet, node({ x: s * 2.15, y: 4.0, rx: -0.55, rz: s * 0.12 }));
      add(sh, nbox(1.0, 3.0, 1.0, AR.robe, 0, -1.5, 0));
      add(sh, nbox(0.9, 0.8, 0.9, AR.skin, 0, -3.3, 0));
    }
    // looks around now and then, and lifts its head when it stretches its wings
    const stretch = Math.max(angelStretch(t, seed), rise), look = 0.45 * Math.sin(t * 0.37) * Math.max(0, Math.sin(t * 0.21 + seed));
    const neck = add(pet, node({ y: 4.3, rx: 0.32 + 0.05 * Math.sin(t * 0.8) - 0.38 * stretch, ry: look, rz: 0.06 * Math.sin(t * 0.5) }));
    add(neck, nbox(3.4, 3.4, 3.4, AR.skin, 0, 1.7, 0));
    add(neck, node({ mesh: 2, w: 3.4, h: 3.4, rect: AR.face, y: 1.7, z: -1.71, ry: Math.PI }));
    // eyelids that close for a blink every few seconds
    const bk = frac(t / 3.7 + (seed & 31) * 0.03), blink = bk < 0.05 ? Math.sin((bk / 0.05) * Math.PI) : 0;
    if (blink > 0.02) for (const s of [-1, 1]) add(neck, node({ mesh: 1, w: 1.1, h: 0.68 * blink, rect: AR.skin, x: s * 0.96, y: 2.13, z: -1.73, ry: Math.PI }));
    add(neck, nbox(3.7, 1.1, 3.7, AR.hair, 0, 3.3, 0.05));
    add(neck, nbox(3.7, 2.9, 0.8, AR.hairBack, 0, 2.1, 1.55));
    const halo = add(neck, node({ x: 0.5 - 0.5 * rise, y: 4.7 + 0.2 * Math.sin(t * 1.9) + 1.2 * rise, z: 0.2, rx: 0.2 * (1 - rise), ry: t * 0.4 + revive * 9 * rise, rz: 0.42 * (1 - rise) }));
    for (let i = 0; i < 12; i++) {
      if (i === 3 || i === 4 || i === 9) continue;
      const a = i / 12 * Math.PI * 2, seg = nbox(1.25, 0.45, 0.5, AR.halo, Math.cos(a) * 2.2, i === 5 ? -0.25 : 0, Math.sin(a) * 2.2);
      seg.ry = -(a + Math.PI / 2);
      if (i === 8) seg.rz = 0.35;
      add(halo, seg);
    }
    for (const s of [-1, 1]) add(add(pet, node({ x: s * 0.7, y: 3.8, z: 0.95 })), this.angelWing(s, t, rise, fall));
    const cycle = (t * 0.33 + (seed & 7) * 0.13) % 1;
    if (cycle < 0.7) {
      const k = cycle / 0.7, f = feather(AR.bladeB, 0.9, 2.6, 1.6 + 1.2 * Math.sin(k * 9), 3.2 - 9 * k, 1.6 + 1.5 * k, 0.4 * Math.sin(k * 7), k * 3, 0.6 * Math.sin(k * 5));
      f.sx = f.sy = f.sz = Math.min(1, k * 8, (1 - k) * 4);
      add(pet, f);
    }
    this.node(pet, this.m);
    // all around it: black ash and tiny feathers drifting up and fading, with a few violet sparks among them
    const ash = node(), glow = node();
    for (let k = 0; k < 10; k++) {
      const life = frac(t * 0.22 + k * 0.37), a = t * 0.5 + k * 0.628, rr = 4.2 + 1.2 * Math.sin(k * 1.9 + t * 0.7);
      const sc = Math.sin(life * Math.PI) * (k % 3 === 0 ? 0.55 : 0.35);
      const bit = k % 3 === 0 ? feather(AR.bladeC, 0.8, 1.8, 0, 0, 0, 0.6 * Math.sin(t + k), t * 1.3 + k, 0.5) : nbox(1, 1, 1, AR.hair, 0, 0, 0);
      Object.assign(bit, { x: Math.cos(a) * rr, y: -1 + life * 10, z: Math.sin(a) * rr, sx: sc, sy: sc, sz: sc });
      add(ash, bit);
      if (k % 2 === 0) {
        const l2 = frac(life + 0.5), sp = nbox(0.3, 0.3, 0.3, AR.skin, Math.cos(a + 0.4) * (rr - 0.6), -0.5 + l2 * 9, Math.sin(a + 0.4) * (rr - 0.6));
        sp.sx = sp.sy = sp.sz = Math.sin(l2 * Math.PI);
        add(glow, sp);
      }
    }
    // rising again: a burst of black feathers and violet light, and a ring of light spreading on the shoulder
    if (revive >= 0.9 && revive < 3.0) {
      const b = (revive - 0.9) / 2.1, fade = 1 - b;
      for (let k = 0; k < 22; k++) {
        const a = k * 2.399, up = 0.4 + (0.6 * ((k * 7) % 11)) / 10, dist = 2 + b * (9 + 5 * up);
        const x = Math.cos(a) * dist, z = Math.sin(a) * dist, y = 3 + b * 10 * up - b * b * 6;
        const f = feather(AR.bladeB, 0.9, 2.4, x, y, z, revive * 3 + k, a, 0.8 * Math.sin(revive * 4 + k));
        f.sx = f.sy = f.sz = fade;
        add(ash, f);
        const sp = nbox(0.45, 0.45, 0.45, AR.skin, x * 0.8, y + 1, z * 0.8);
        sp.sx = sp.sy = sp.sz = fade * 1.2;
        add(glow, sp);
      }
      for (let k = 0; k < 24; k++) {
        const a = (k * Math.PI * 2) / 24, rr = 2 + b * 12, sp = nbox(0.5, 0.25, 0.5, AR.skin, Math.cos(a) * rr, 0.3, Math.sin(a) * rr);
        sp.sx = sp.sy = sp.sz = fade;
        add(glow, sp);
      }
    }
    this.node(ash, this.m, 0xff1a1a22, false);
    this.node(glow, this.m, 0xffb98cff, true);
  };

  // ------------------------------------------------------------------ The Trinity (CompanionModel.trinity, keep in sync)
  P.bars = function (c, w, d, color) {
    for (let k = 0; k < 3; k++) {
      const a = c[k], b = c[(k + 1) % 3];
      this.push();
      this.translate((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, 0);
      this.rotateZ(Math.atan2(b[1] - a[1], b[0] - a[0]));
      this.box(0, 0, 0, Math.hypot(b[0] - a[0], b[1] - a[1]) + w, w, d, 0, color, true);
      this.pop();
    }
  };
  P.trinity = function () {
    const t = this.t;
    this.push();
    this.translate(0, Math.sin(t * 1.7) * 1.2, 0);
    this.push();
    this.translate(0, -5.5, 0);
    this.rotateX(rad(90));
    this.rotateZ(t * 0.6);
    this.ring(4.2, 6.2, 24, 0, withAlpha(0xffffffff, 0.85 + 0.15 * Math.sin(t * 3)));
    this.pop();
    this.push();
    this.rotateY(t * 0.9);
    this.rotateZ(rad(Math.sin(t * 0.8) * 8));
    for (let i = 0; i < 8; i++) {
      const a = (i * TAU) / 8 + t * 0.3, len = 4.5 + 2.5 * (0.5 + 0.5 * Math.sin(t * 3.2 + i * 1.9));
      const ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(a + 0.12), sb = Math.sin(a + 0.12), r0 = 2.4, r1 = r0 + len;
      this.plane(ca * r0, sa * r0, 0.2, cb * r0, sb * r0, 0.2, cb * r1, sb * r1, 0.2, ca * r1, sa * r1, 0.2, 4, 0, 0, 1, 1, withAlpha(0xffffffff, 0.75), true);
    }
    const c = [0, 1, 2].map((k) => { const a = Math.PI / 2 + (k * TAU) / 3; return [Math.cos(a) * 4.6, Math.sin(a) * 4.6]; });
    this.bars(c, 1.1, 1.4, 0xffffffff);
    for (const s of [-1, 1]) {
      const z = s * 0.45, p = c[s > 0 ? 2 : 1], q = c[s > 0 ? 1 : 2];
      this.plane(c[0][0], c[0][1], z, p[0], p[1], z, q[0], q[1], z, q[0], q[1], z, 1, 0.5, 0, 1, 1, 0xffffffff, true);
    }
    const k = frac(t / 3.7), open = k < 0.06 ? 0.12 + 0.88 * Math.abs(Math.cos((k / 0.06) * Math.PI)) : 1;
    for (const s of [-1, 1]) {
      const z = s * 0.5, h = 1.1 * open;
      this.plane(-1.6, -0.6 - h, z, 1.6, -0.6 - h, z, 1.6, -0.6 + h, z, -1.6, -0.6 + h, z, 3, s > 0 ? 1 : 0, 1, s > 0 ? 0 : 1, 0, 0xffffffff, true);
    }
    this.push();
    this.rotateZ(-t * 1.4);
    this.rotateX(rad(90));
    this.bars([0, 1, 2].map((i) => { const a = -Math.PI / 2 + (i * TAU) / 3; return [Math.cos(a) * 6.2, Math.sin(a) * 6.2]; }), 0.45, 0.45, 0xfffff4c8);
    this.pop();
    this.pop();
    for (let i = 0; i < 14; i++) {
      const age = frac(t * 0.45 + i / 14), a = this.hash(i, 9) * TAU + t * 0.5, rr = 3.5 + this.hash(i, 10) * 3;
      this.cube(Math.cos(a) * rr, -4 + age * 10, Math.sin(a) * rr, 0.4 * (1 - age) + 0.15,
        withAlpha(i % 3 === 0 ? 0xffffffff : 0xffffd65c, Math.min(1, age * 5) * (1 - age)));
    }
    this.pop();
  };

  /** Where the pet sits: on (or hovering just above) the shoulder, or flying beside the head – like the mod. */
  window.companionPlacement = (kind) => {
    const shoulder = kind === 'slime' || kind === 'gem' || kind === 'slots' || kind === 'angel' || kind === 'lollipop' || kind === 'penguin' || kind === 'mushroom' || kind === 'duck' || kind === 'cactus';
    return { shoulder, side: kind === 'slime' || kind === 'angel' ? 6 : shoulder ? 6.5 : kind === 'blackhole' ? 25 : 16 };
  };

  // ------------------------------------------------------------------ the Apex Pass pets (CompanionModel.java robot / barrel / imp)
  const W1 = 0xffffffff;
  P.robot = function () {
    const t = this.t, bob = Math.sin(t * 2.4) * 1.1, waving = Math.max(0, Math.sin(t * 0.55)) > 0.93 ? 1 : 0;
    this.push(); this.scale(0.8);
    this.translate(0, bob, 0);
    this.rotateY(rad(Math.sin(t * 0.6) * 20));
    const jet = 0.8 + 0.2 * Math.sin(t * 30);
    this.box(0, -3.6 - jet, 0, 1.6, 1.6 * jet, 1.6, 4, 0xc0ffffff, true);
    for (const s of [-1, 1]) {
      this.push(); this.translate(s * 1.1, -0.6, 0); this.rotateX(rad(Math.sin(t * 2.4 + s) * 8));
      this.box(0, -1.2, 0, 1.0, 2.4, 1.0, 7, W1, false); this.box(0, -2.6, -0.3, 1.4, 0.6, 1.8, 1, W1, false);
      this.pop();
    }
    this.box(0, 1.6, 0, 4.4, 4.0, 3.2, 0, W1, false);
    this.box(0, 1.8, -1.65, 1.6, 1.4, 0.2, 4, W1, true);
    this.box(0, 3.8, 0, 4.8, 0.5, 3.6, 7, W1, false);
    for (const s of [-1, 1]) {
      this.push(); this.translate(s * 2.7, 3.0, 0);
      const up = s > 0 ? waving * (150 + Math.sin(t * 14) * 20) : 0;
      this.rotateZ(rad(s * (8 + up))); this.rotateX(rad(Math.sin(t * 2.4 - s) * 10));
      this.box(0, -1.4, 0, 0.9, 2.8, 0.9, 1, W1, false); this.box(0, -3.0, 0, 1.2, 0.8, 1.2, 7, W1, false);
      this.pop();
    }
    this.push(); this.translate(0, 4.2, 0); this.rotateY(rad(Math.sin(t * 0.9) * 30));
    this.box(0, 1.9, 0, 4.6, 3.6, 3.6, 0, W1, false);
    this.box(0, 1.9, -1.85, 3.8, 2.6, 0.2, 7, W1, false);
    const blink = t % 3.7 < 0.12 ? 0.2 : 1;
    this.box(-0.9, 2.0, -1.98, 0.9, 0.9 * blink, 0.1, 3, W1, true); this.box(0.9, 2.0, -1.98, 0.9, 0.9 * blink, 0.1, 3, W1, true);
    this.box(-2.45, 1.9, 0, 0.4, 1.2, 1.2, 2, W1, true); this.box(2.45, 1.9, 0, 0.4, 1.2, 1.2, 2, W1, true);
    this.box(0.8, 4.3, 0.6, 0.3, 1.6, 0.3, 7, W1, false);
    const on = (t * 1.6) % 1 < 0.5;
    this.box(0.8, 5.3, 0.6, 0.7, 0.7, 0.7, on ? 6 : 7, W1, on);
    this.pop();
    this.pop();
  };
  P.barrel = function () {
    const t = this.t, cycle = (t * 0.9) % 1, hop = cycle < 0.5 ? Math.sin((cycle / 0.5) * Math.PI) * 2.6 : 0;
    const squash = cycle >= 0.5 ? 1 - 0.12 * Math.sin(((cycle - 0.5) / 0.5) * Math.PI) : 1;
    this.push(); this.scale(0.8);
    this.rotateY(rad(Math.sin(t * 0.7) * 16));
    this.translate(0, hop - 1.5, 0);
    for (const s of [-1, 1]) this.box(s * 1.3, -0.6, 0, 1.0, 1.4, 1.2, 7, W1, false);
    this.scale3(1 / Math.sqrt(squash), squash, 1 / Math.sqrt(squash));
    for (let i = 0; i < 4; i++) {
      this.push(); this.rotateY(rad(i * 45));
      this.box(0, 3.4, 0, 5.2, 6.4, 2.2, 0, W1, false); this.box(0, 3.4, 0, 5.4, 1.6, 2.3, 6, W1, false);
      this.box(0, 0.4, 0, 5.5, 0.5, 2.3, 1, W1, false); this.box(0, 6.4, 0, 5.5, 0.5, 2.3, 1, W1, false);
      this.pop();
    }
    const slosh = Math.sin(t * 3) * 0.25;
    this.box(0, 6.6 + slosh, 0, 4.6, 0.4, 4.6, 4, W1, true);
    this.box(-0.9, 7.2 + slosh, -0.6, 1.0, 1.0, 1.0, 3, W1, true); this.box(0.9, 7.2 + slosh, -0.6, 1.0, 1.0, 1.0, 3, W1, true);
    for (let k = 0; k < 4; k++) {
      const f = (t * 0.8 + k * 0.27) % 1, a = k * 2.3, sz = 0.5 * (1 - f) + 0.2;
      this.box(Math.cos(a) * 1.4, 7.0 + f * 3.5, Math.sin(a) * 1.4, sz, sz, sz, 4, W1, true);
    }
    this.pop();
  };
  P.imp = function () {
    const t = this.t;
    this.push(); this.scale(0.85);
    this.translate(0, Math.sin(t * 2.0) * 1.3, 0);
    this.rotateY(rad(Math.sin(t * 0.5) * 18));
    this.box(0, 1.8, 0, 3.6, 3.4, 3.0, 0, W1, false);
    this.push(); this.translate(0, 0.2, 0.6);
    for (let i = 0; i < 5; i++) {
      this.rotateX(rad(18 + Math.sin(t * 3 - i * 0.8) * 10)); this.rotateY(rad(Math.sin(t * 2.2 - i * 0.7) * 12));
      const w = 2.8 - i * 0.5;
      this.box(0, -0.8, 0, w, 1.6, w * 0.85, i < 3 ? 0 : 1, W1, false);
      this.translate(0, -1.5, 0);
    }
    this.box(0, -0.4, 0, 1.2, 1.2, 0.3, 2, W1, true);
    this.pop();
    for (const s of [-1, 1]) {
      this.push(); this.translate(s * 2.0, 2.4, 0); this.rotateZ(rad(s * (25 + Math.sin(t * 2.6 + s) * 12)));
      this.box(0, -1.0, 0, 0.8, 2.0, 0.8, 6, W1, false); this.box(0, -2.2, -0.2, 1.0, 0.5, 1.0, 7, W1, false);
      this.pop();
    }
    this.push(); this.translate(0, 3.6, 0); this.rotateX(rad(Math.sin(t * 1.3) * 6));
    this.box(0, 1.8, 0, 3.8, 3.4, 3.4, 6, W1, false);
    this.box(-0.85, 2.1, -1.75, 0.9, 0.6, 0.1, 3, W1, true); this.box(0.85, 2.1, -1.75, 0.9, 0.6, 0.1, 3, W1, true);
    this.box(0, 0.8, -1.75, 1.6, 0.3, 0.1, 2, W1, true);
    for (const s of [-1, 1]) {
      this.push(); this.translate(s * 1.3, 3.4, 0); this.rotateZ(rad(s * -25));
      this.box(0, 0.6, 0, 0.8, 1.4, 0.8, 7, W1, false);
      this.translate(0, 1.3, 0.2); this.rotateZ(rad(s * 30));
      this.box(0, 0.5, 0, 0.5, 1.1, 0.5, 2, W1, true);
      this.pop();
    }
    this.pop();
    for (let k = 0; k < 5; k++) {
      const f = (t * 0.5 + k * 0.2) % 1, a = k * 2.4 + t, sz = 0.45 * (1 - f) + 0.15;
      this.box(Math.cos(a) * 3.2, f * 7, Math.sin(a) * 3.2, sz, sz, sz, 4, W1, true);
    }
    this.pop();
  };

  // <drop239-pets>
  // ------------------------------------------------------------------ 2.39 pets (tools/drop239/pets.src.js → companion.js + CompanionModel.java)
  // Atlas cells: 0 main, 1 secondary, 2 accent, 3 eyes, 4 glow, 5 white, 6 alt, 7 dark.

  /** Jellyfish: a glowing bell breathing in and out, six tentacles waving behind it, plankton sparks around it. */
  P.jelly = function () {
    const t = this.t, pulse = Math.sin(t * 3.2);
    this.push(); this.scale(0.85);
    this.translate(0, Math.sin(t * 1.6) * 1.4 + pulse * 0.5, 0);
    this.rotateY(rad(t * 25));
    this.push(); this.translate(0, 2.4, 0);
    this.scale3(1 + pulse * 0.1, 0.72 - pulse * 0.1, 1 + pulse * 0.1);
    this.sphere(3.4, 6, 12, 0, 0xffffffff, true);
    this.sphere(1.9, 4, 8, 4, 0xffffffff, true);
    this.pop();
    // a frilly rim under the bell
    for (let i = 0; i < 12; i++) {
      this.push(); this.rotateY(rad(i * 30)); this.translate(3.0, 1.0 - pulse * 0.25, 0); this.rotateZ(rad(-20 + pulse * 15));
      this.box(0, -0.4, 0, 0.5, 0.9, 1.2, 6, 0xffffffff, true);
      this.pop();
    }
    for (let i = 0; i < 6; i++) {
      this.push(); this.rotateY(rad(i * 60 + 30)); this.translate(1.8, 0.8, 0);
      for (let k = 0; k < 6; k++) {
        this.rotateZ(rad(Math.sin(t * 3.2 - k * 0.9 + i) * 13 + 4));
        this.rotateX(rad(Math.sin(t * 2.1 - k * 0.7 + i * 2) * 8));
        this.box(0, -0.65, 0, 0.42 - k * 0.04, 1.3, 0.42 - k * 0.04, k < 2 ? 2 : 4, 0xffffffff, true);
        this.translate(0, -1.25, 0);
      }
      this.pop();
    }
    // the four oral arms in the middle, longer and ribbon-like
    for (let i = 0; i < 4; i++) {
      this.push(); this.rotateY(rad(i * 90)); this.translate(0.5, 0.9, 0);
      for (let k = 0; k < 5; k++) {
        this.rotateZ(rad(Math.sin(t * 2.4 - k * 0.8 + i * 1.7) * 10));
        this.box(0, -0.7, 0, 0.9, 1.4, 0.2, 6, 0xffffffff, true);
        this.translate(0, -1.35, 0);
      }
      this.pop();
    }
    for (let k = 0; k < 10; k++) {
      const age = frac(t * 0.35 + k * 0.1), a = this.hash(k, 3) * TAU, rr = 3.5 + this.hash(k, 4) * 3.0;
      this.cube(Math.cos(a) * rr, -6 + age * 12, Math.sin(a) * rr, 0.25 + 0.2 * Math.sin(t * 4 + k), withAlpha(k % 2 === 0 ? 0xff8ffcff : 0xffff8fe0, Math.sin(age * 3.1416)));
    }
    this.pop();
  };

  /** Mini UFO: a spinning saucer with blinking rim lights, a little alien in the glass dome and a tractor beam pulsing below. */
  P.ufo = function () {
    const t = this.t;
    this.push(); this.scale(0.8);
    this.translate(0, Math.sin(t * 2) * 1.0, 0);
    this.rotateZ(rad(Math.sin(t * 1.3) * 9)); this.rotateX(rad(Math.sin(t * 1.1) * 6));
    this.push(); this.rotateY(rad(t * 110));
    for (let i = 0; i < 4; i++) {
      this.push(); this.rotateY(rad(i * 45));
      this.box(0, 0, 0, 10, 1.1, 4.2, 1, 0xffffffff, false);
      this.box(0, 0.85, 0, 7.2, 0.7, 3.0, 0, 0xffffffff, false);
      this.box(0, -0.8, 0, 6.0, 0.6, 2.5, 7, 0xffffffff, false);
      this.pop();
    }
    for (let i = 0; i < 8; i++) {
      const on = (Math.floor(t * 6) + i) % 2;
      this.push(); this.rotateY(rad(i * 45 + 22.5));
      this.box(5.05, 0, 0, 0.7, 0.7, 0.7, on > 0 ? 2 : 6, 0xffffffff, on > 0);
      this.pop();
    }
    this.pop();
    // the dome with its pilot
    this.push(); this.translate(0, 1.4, 0);
    this.rotateY(rad(Math.sin(t * 0.8) * 50));
    this.box(0, 1.0, 0, 1.6, 1.8, 1.4, 6, 0xffffffff, false);
    this.box(-0.45, 1.5, -0.72, 0.5, 0.6, 0.1, 3, 0xffffffff, true); this.box(0.45, 1.5, -0.72, 0.5, 0.6, 0.1, 3, 0xffffffff, true);
    this.box(0, 2.3, 0, 0.2, 0.9, 0.2, 7, 0xffffffff, false); this.box(0, 2.85, 0, 0.45, 0.45, 0.45, 2, 0xffffffff, true);
    this.sphere(2.4, 4, 10, 4, 0x70ffffff, true);
    this.pop();
    // tractor beam: four glowing panels widening downwards, fading in and out
    const beam = 0.35 + 0.25 * Math.sin(t * 4);
    for (let i = 0; i < 4; i++) {
      this.push(); this.rotateY(rad(i * 90 + t * 40));
      this.plane(-1.2, -1.1, -1.2, 1.2, -1.1, -1.2, 2.6, -7.5, -2.6, -2.6, -7.5, -2.6, 4, 0, 0, 1, 1, withAlpha(0xffffffff, beam), true);
      this.pop();
    }
    for (let k = 0; k < 6; k++) {
      const age = frac(t * 0.6 + k / 6.0), a = k * 1.9 + t;
      this.cube(Math.cos(a) * 1.4 * (1 - age), -7 + age * 6, Math.sin(a) * 1.4 * (1 - age), 0.35, withAlpha(0xffb8ffd0, 1 - age));
    }
    this.pop();
  };

  /** Spirit Fox: a fox floating curled up in the air, three glowing tails flowing behind it, ears twitching. */
  P.fox = function () {
    const t = this.t;
    this.push(); this.scale(0.8);
    this.translate(0, Math.sin(t * 1.8) * 1.2, 0);
    this.rotateY(rad(Math.sin(t * 0.6) * 22));
    this.rotateX(rad(Math.sin(t * 1.8 + 1) * 5));
    // body, white chest, little legs tucked under
    this.box(0, 0, 0.6, 3.6, 3.0, 5.4, 0, 0xffffffff, false);
    this.box(0, -0.4, -1.9, 2.6, 2.4, 0.8, 1, 0xffffffff, false);
    for (let s = -1; s <= 1; s += 2) {
      this.box(s * 1.2, -1.8, -1.4, 0.9, 1.0, 1.2, 7, 0xffffffff, false);
      this.box(s * 1.2, -1.8, 2.4, 0.9, 1.0, 1.2, 7, 0xffffffff, false);
    }
    // head with a pointed snout, eyes and two big ears
    this.push(); this.translate(0, 1.7, -2.4); this.rotateY(rad(Math.sin(t * 0.9) * 18)); this.rotateZ(rad(Math.sin(t * 0.7) * 6));
    this.box(0, 0.6, -0.6, 3.6, 3.0, 3.0, 0, 0xffffffff, false);
    this.box(0, -0.1, -2.6, 1.6, 1.2, 1.4, 1, 0xffffffff, false);
    this.box(0, 0.25, -3.35, 0.5, 0.45, 0.2, 7, 0xffffffff, false);
    const blink = frac(t / 3.9) < 0.04 ? 0.15 : 1;
    this.box(-0.85, 1.0, -2.12, 0.7, 0.7 * blink, 0.1, 3, 0xffffffff, true); this.box(0.85, 1.0, -2.12, 0.7, 0.7 * blink, 0.1, 3, 0xffffffff, true);
    for (let s = -1; s <= 1; s += 2) {
      const tw = Math.max(0, Math.sin(t * 5 + s * 2)) > 0.97 ? 14 : 0;
      this.push(); this.translate(s * 1.1, 2.1, -0.4); this.rotateZ(rad(s * (-12 - tw)));
      this.box(0, 1.0, 0, 1.2, 2.0, 0.6, 0, 0xffffffff, false);
      this.box(0, 1.0, -0.32, 0.6, 1.4, 0.1, 7, 0xffffffff, false);
      this.box(0, 2.15, 0, 0.6, 0.5, 0.5, 2, 0xffffffff, true);
      this.pop();
    }
    this.pop();
    // three tails fanning out, each a chain swaying, the tips glowing
    for (let i = -1; i <= 1; i++) {
      this.push(); this.translate(i * 0.8, 0.6, 3.2); this.rotateY(rad(i * 28)); this.rotateX(rad(-30));
      for (let k = 0; k < 6; k++) {
        this.rotateX(rad(-8 + Math.sin(t * 2.6 - k * 0.7 + i) * 9));
        this.rotateY(rad(Math.sin(t * 1.9 - k * 0.6 + i * 2) * 10));
        const w = 1.3 + Math.sin(k * 0.55) * 0.7;
        this.box(0, 0, 0.7, w, w, 1.5, k < 4 ? 0 : k < 5 ? 1 : 2, 0xffffffff, k >= 4);
        this.translate(0, 0, 1.35);
      }
      this.pop();
    }
    // spirit flames drifting off the tails
    for (let k = 0; k < 8; k++) {
      const age = frac(t * 0.5 + k / 8.0), a = this.hash(k, 7) * TAU;
      this.cube(Math.cos(a) * 2.2, 1 + age * 5, 8 + Math.sin(a) * 1.6 - age * 2, 0.5 * (1 - age) + 0.15, withAlpha(0xff8fe8ff, 1 - age));
    }
    this.pop();
  };

  /** Owl: flapping beside the head, big round eyes blinking, the head turning right round now and then. */
  P.owl = function () {
    const t = this.t, flap = Math.sin(t * 7);
    this.push(); this.scale(0.85);
    this.translate(0, Math.sin(t * 7 + 1) * 0.5 + Math.sin(t * 1.2), 0);
    this.rotateY(rad(Math.sin(t * 0.5) * 15));
    // body: round with a lighter belly and a few dark bars
    this.box(0, 0, 0, 4.0, 4.6, 3.6, 0, 0xffffffff, false);
    this.box(0, -0.3, -1.85, 2.8, 3.4, 0.2, 1, 0xffffffff, false);
    for (let k = 0; k < 3; k++) this.box(0, -1.2 + k * 1.0, -1.97, 1.8 - k * 0.3, 0.25, 0.1, 6, 0xffffffff, false);
    // feet holding nothing, tail feathers
    for (let s = -1; s <= 1; s += 2) this.box(s * 0.9, -2.6, -0.6, 0.9, 0.5, 1.4, 2, 0xffffffff, false);
    this.box(0, -2.2, 1.9, 2.0, 1.4, 0.4, 7, 0xffffffff, false);
    // wings
    for (let s = -1; s <= 1; s += 2) {
      this.push(); this.translate(s * 2.0, 1.4, 0.2); this.rotateZ(rad(s * (20 + flap * 55))); this.rotateY(rad(s * -10));
      this.box(s * 2.0, -0.4, 0, 4.0, 0.4, 3.0, 6, 0xffffffff, false);
      this.box(s * 3.8, -0.4, 0.6, 1.2, 0.35, 2.0, 7, 0xffffffff, false);
      this.pop();
    }
    // head: turns round every few seconds
    const look = frac(t / 7.0), turn = look < 0.12 ? Math.sin(look / 0.12 * 3.1416) * 120 : Math.sin(t * 0.8) * 15;
    this.push(); this.translate(0, 2.3, 0); this.rotateY(rad(turn));
    this.box(0, 1.6, 0, 4.4, 3.2, 3.8, 0, 0xffffffff, false);
    this.box(0, 1.5, -1.95, 3.8, 2.4, 0.2, 1, 0xffffffff, false);
    const blink = frac(t / 3.1) < 0.05 ? 0.15 : 1;
    for (let s = -1; s <= 1; s += 2) {
      this.box(s * 1.0, 1.7, -2.07, 1.5, 1.5, 0.1, 5, 0xffffffff, false);
      this.box(s * 1.0, 1.7, -2.14, 0.9, 0.9 * blink, 0.1, 3, 0xffffffff, true);
      this.box(s * 1.6, 3.5, 0.2, 0.7, 1.0, 0.7, 7, 0xffffffff, false);
    }
    this.box(0, 1.0, -2.2, 0.5, 0.8, 0.4, 2, 0xffffffff, false);
    this.pop();
    this.pop();
  };

  /** Penguin: waddling on the shoulder, flippers flapping, now and then a little hop. */
  P.penguin = function () {
    const t = this.t, w = Math.sin(t * 5), cycle = frac(t / 4.0), hop = cycle < 0.12 ? Math.sin(cycle / 0.12 * 3.1416) * 1.6 : 0;
    this.push(); this.scale(0.85);
    this.translate(0, hop, 0);
    this.rotateY(rad(Math.sin(t * 0.6) * 25));
    this.rotateZ(rad(w * 7));
    for (let s = -1; s <= 1; s += 2) this.box(s * 0.9, 0.25, -0.7, 1.1, 0.5, 1.8, 2, 0xffffffff, false);
    this.box(0, 3.0, 0, 3.8, 5.0, 3.2, 0, 0xffffffff, false);
    this.box(0, 2.8, -1.62, 2.8, 4.2, 0.1, 1, 0xffffffff, false);
    for (let s = -1; s <= 1; s += 2) {
      this.push(); this.translate(s * 1.95, 4.3, 0); this.rotateZ(rad(s * (12 + Math.max(0, w * s) * 30)));
      this.box(0, -1.4, 0, 0.4, 2.8, 1.6, 7, 0xffffffff, false);
      this.pop();
    }
    this.push(); this.translate(0, 5.5, 0); this.rotateX(rad(Math.sin(t * 1.4) * 8));
    this.box(0, 1.3, 0, 3.4, 2.6, 3.0, 0, 0xffffffff, false);
    for (let s = -1; s <= 1; s += 2) {
      this.box(s * 0.85, 1.6, -1.52, 1.0, 1.0, 0.1, 5, 0xffffffff, false);
      this.box(s * 0.75, 1.6, -1.58, 0.5, 0.6, 0.1, 3, 0xffffffff, true);
    }
    this.box(0, 0.9, -1.9, 0.9, 0.5, 0.9, 2, 0xffffffff, false);
    this.box(1.1, 0.9, -1.4, 0.7, 0.35, 0.2, 6, 0xffffffff, false);
    this.pop();
    this.pop();
  };

  /** Mushroom buddy: a spotted toadstool hopping and squashing, spores puffing out when it lands. */
  P.mushroom = function () {
    const t = this.t, cycle = (t * 0.8) % 1;
    const hop = cycle < 0.55 ? Math.sin(cycle / 0.55 * 3.1416) * 2.4 : 0, squash = cycle >= 0.55 ? 1 - 0.18 * Math.sin((cycle - 0.55) / 0.45 * 3.1416) : 1;
    this.push(); this.scale(0.9);
    this.rotateY(rad(Math.sin(t * 0.7) * 20));
    this.translate(0, hop, 0);
    this.scale3(1 / Math.sqrt(squash), squash, 1 / Math.sqrt(squash));
    for (let s = -1; s <= 1; s += 2) this.box(s * 0.8, 0.3, -0.2, 0.9, 0.6, 1.2, 6, 0xffffffff, false);
    this.box(0, 2.0, 0, 2.8, 3.2, 2.6, 1, 0xffffffff, false);
    this.box(-0.6, 2.6, -1.32, 0.5, 0.7, 0.1, 3, 0xffffffff, false); this.box(0.6, 2.6, -1.32, 0.5, 0.7, 0.1, 3, 0xffffffff, false);
    this.box(0, 1.8, -1.32, 0.7, 0.25, 0.1, 7, 0xffffffff, false);
    for (let s = -1; s <= 1; s += 2) this.box(s * 1.05, 2.1, -1.31, 0.5, 0.3, 0.1, 2, 0xffffffff, false);
    // the cap: two layers, a darker gill ring under it and white spots on top
    this.box(0, 3.95, 0, 5.6, 0.7, 5.6, 7, 0xffffffff, false);
    this.box(0, 4.7, 0, 5.8, 1.4, 5.8, 0, 0xffffffff, false);
    this.box(0, 5.7, 0, 4.2, 1.0, 4.2, 0, 0xffffffff, false);
    this.box(0, 6.35, 0, 2.4, 0.5, 2.4, 0, 0xffffffff, false);
    this.box(-1.6, 5.45, -2.92, 1.0, 0.8, 0.1, 5, 0xffffffff, false); this.box(1.4, 4.6, -2.92, 0.8, 0.6, 0.1, 5, 0xffffffff, false);
    this.box(1.3, 6.25, 0.6, 0.9, 0.1, 0.9, 5, 0xffffffff, false); this.box(-0.9, 6.62, -0.5, 0.7, 0.1, 0.7, 5, 0xffffffff, false);
    this.box(2.92, 4.8, 0.8, 0.1, 0.8, 0.9, 5, 0xffffffff, false); this.box(-2.92, 4.6, 1.2, 0.1, 0.7, 0.7, 5, 0xffffffff, false);
    this.pop();
    for (let k = 0; k < 6; k++) {
      const age = frac(cycle - 0.55 + k * 0.03);
      if (cycle > 0.55) this.cube(Math.cos(k * 1.05) * (1.5 + age * 3), 0.5 + age * 2.5, Math.sin(k * 1.05) * (1.5 + age * 3), 0.3, withAlpha(0xfffff2b8, 0.8 * (1 - age * 2)));
    }
  };

  /** Rubber duck: bobbing on an invisible pond on the shoulder, turning to look around, a squeak bubble now and then. */
  P.duck = function () {
    const t = this.t, bob = Math.sin(t * 2.2) * 0.35;
    this.push(); this.scale(0.9);
    this.translate(0, bob, 0);
    this.rotateY(rad(Math.sin(t * 0.45) * 35));
    this.rotateX(rad(Math.sin(t * 2.2 + 0.8) * 6));
    this.box(0, 1.5, 0.3, 4.0, 3.0, 5.0, 0, 0xffffffff, false);
    this.box(0, 2.6, 2.7, 2.4, 1.4, 1.2, 0, 0xffffffff, false);
    this.box(0, 3.4, 3.1, 1.2, 1.0, 0.8, 0, 0xffffffff, false);
    for (let s = -1; s <= 1; s += 2) {
      this.push(); this.translate(s * 2.05, 1.9, 0.6); this.rotateZ(rad(s * (6 + Math.max(0, Math.sin(t * 9)) * (frac(t / 5.0) < 0.15 ? 25 : 0))));
      this.box(0, 0, 0, 0.3, 1.8, 3.0, 6, 0xffffffff, false);
      this.pop();
    }
    this.push(); this.translate(0, 3.2, -1.2); this.rotateY(rad(Math.sin(t * 1.1) * 15));
    this.box(0, 1.5, 0, 3.0, 2.8, 2.8, 0, 0xffffffff, false);
    this.box(0, 1.0, -1.9, 1.8, 0.6, 1.2, 2, 0xffffffff, false);
    this.box(0, 0.65, -1.7, 1.4, 0.3, 0.8, 6, 0xffffffff, false);
    const blink = frac(t / 3.3) < 0.05 ? 0.15 : 1;
    for (let s = -1; s <= 1; s += 2) {
      this.box(s * 0.75, 2.0, -1.42, 0.6, 0.7 * blink, 0.1, 3, 0xffffffff, false);
      this.box(s * 0.75 + 0.12, 2.15, -1.48, 0.2, 0.2 * blink, 0.05, 5, 0xffffffff, true);
    }
    this.pop();
    // the squeak: a bubble rising from the beak every few seconds
    const sq = frac(t / 5.0);
    if (sq < 0.3) this.cube(0, 5.2 + sq * 8, -3.4 - sq * 2, 0.5 + sq, withAlpha(0xffd8f4ff, 1 - sq / 0.3));
    this.pop();
  };

  /** Cactus: a potted cactus swaying, its arms waving hello and a pink flower on its head opening and closing. */
  P.cactus = function () {
    const t = this.t;
    this.push(); this.scale(0.85);
    this.rotateY(rad(Math.sin(t * 0.5) * 20));
    // the pot with a rim
    this.box(0, 1.1, 0, 3.4, 2.2, 3.4, 2, 0xffffffff, false);
    this.box(0, 2.4, 0, 4.0, 0.6, 4.0, 6, 0xffffffff, false);
    this.box(0, 2.68, 0, 3.4, 0.1, 3.4, 7, 0xffffffff, false);
    this.push(); this.translate(0, 2.7, 0); this.rotateZ(rad(Math.sin(t * 1.3) * 6)); this.rotateX(rad(Math.sin(t * 1.1) * 4));
    this.box(0, 2.6, 0, 2.4, 5.2, 2.4, 0, 0xffffffff, false);
    for (let k = 0; k < 4; k++) this.box(0, 0.8 + k * 1.2, -1.22, 0.15, 0.15, 0.3, 5, 0xffffffff, false);
    this.box(-0.55, 3.8, -1.22, 0.45, 0.55, 0.1, 3, 0xffffffff, false); this.box(0.55, 3.8, -1.22, 0.45, 0.55, 0.1, 3, 0xffffffff, false);
    this.box(0, 3.1, -1.22, 0.6, 0.2, 0.1, 7, 0xffffffff, false);
    for (let s = -1; s <= 1; s += 2) {
      const wave = s > 0 ? Math.max(0, Math.sin(t * 0.9)) * (Math.sin(t * 10) * 18 + 10) : 0;
      this.push(); this.translate(s * 1.2, 2.2 + (s > 0 ? 0.6 : 0), 0); this.rotateZ(rad(s * wave));
      this.box(s * 0.8, 0, 0, 1.6, 0.9, 0.9, 0, 0xffffffff, false);
      this.box(s * 1.35, 1.0, 0, 0.9, 2.0, 0.9, 0, 0xffffffff, false);
      this.pop();
    }
    // the flower on top: five petals opening and closing
    const open = 0.5 + 0.5 * Math.sin(t * 0.8);
    this.push(); this.translate(0, 5.3, 0);
    this.box(0, 0.2, 0, 0.7, 0.5, 0.7, 2, 0xffffffff, true);
    for (let i = 0; i < 5; i++) {
      this.push(); this.rotateY(rad(i * 72)); this.rotateZ(rad(-20 - open * 50));
      this.box(0.8, 0.3, 0, 1.4, 0.25, 0.8, 4, 0xffffffff, false);
      this.pop();
    }
    this.pop();
    this.pop();
    this.pop();
  };
  // </drop239-pets>

  window.companionModel = function (kind, t, move = 0, flying = false, seed = 0) {
    const c = new Model(t + (seed & 1023) * 0.37, move, flying, seed);
    const fn = { slime: 'slime', dragon: 'dragon', phoenix: 'phoenix', wisp: 'wisp', blackhole: 'blackHole', gem: 'gem', slots: 'slots', lollipop: 'lollipop', angel: 'angel', triangle: 'trinity', robot: 'robot', barrel: 'barrel', imp: 'imp', jelly: 'jelly', ufo: 'ufo', fox: 'fox', owl: 'owl', penguin: 'penguin', mushroom: 'mushroom', duck: 'duck', cactus: 'cactus' }[kind];
    if (fn) c[fn](99);
    return c.quads;
  };
})();
