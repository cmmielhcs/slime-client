// Slime Hideout decorations in 3D for the launcher: reads deco.js (made by tools/deco/build.js) and draws one model with
// its moving parts and particles. The game does the same in DecoModels.java, op for op, so both look alike.
(() => {
  const TAU = Math.PI * 2, lerp = (a, b, t) => a + (b - a) * t;
  let data = null, bytes = null, gl = null, prog = null, bufs = new Map(), atlas = null, surface = null, dyn = null, lost = false;
  const VS = `attribute vec3 p;attribute vec3 n;attribute vec4 c;attribute vec2 u;uniform mat4 vp;uniform mat4 m;varying vec3 N;varying vec4 C;varying vec2 U;varying vec3 W;
  void main(){vec4 w=m*vec4(p,1.);W=w.xyz;N=mat3(m)*n;C=c;U=u;gl_Position=vp*w;}`;
  const FS = `precision mediump float;varying vec3 N;varying vec4 C;varying vec2 U;varying vec3 W;uniform float lit;uniform float add;uniform float bright;uniform mat3 hue;uniform float cell;uniform sampler2D tex;uniform vec3 eye;
  void main(){vec4 c=C;c.rgb=clamp(hue*c.rgb,0.,1.)*bright;
   if(cell>=0.){vec4 t=texture2D(tex,vec2((cell+clamp(U.x,.01,.99))/8.,U.y));c*=t;}
   if(lit>.5){vec3 n=normalize(N);vec3 v=normalize(eye-W);if(dot(n,v)<-.35)n=-n;
    float k=max(dot(n,normalize(vec3(.5,.85,.6))),0.),f=max(dot(n,normalize(vec3(-.8,.25,.35))),0.),h=.5+.5*n.y,r=pow(1.-max(dot(n,v),0.),3.);
    vec3 l=mix(vec3(.36,.34,.48),vec3(.55,.58,.68),h)+vec3(.72,.67,.58)*k+vec3(.16,.2,.34)*f;
    float s=pow(max(dot(n,normalize(v+normalize(vec3(.5,.85,.6)))),0.),42.);
    c.rgb=c.rgb*l+vec3(.55,.6,.8)*r*.22+s*.2;}
   gl_FragColor=add>.5?vec4(c.rgb*c.a,max(c.r,max(c.g,c.b))*c.a*.45):vec4(c.rgb*c.a,c.a);}`;
  // -------------------------------------------------------------------------------------------------------- 4x4, column major
  const ident = () => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
  const mul = (a, b) => { const o = new Array(16); for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]; return o; };
  const move = (x, y, z) => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1], size = (s) => [s, 0, 0, 0, 0, s, 0, 0, 0, 0, s, 0, 0, 0, 0, 1];
  const turn = (ax, a) => { const c = Math.cos(a), s = Math.sin(a); return ax === 'x' ? [1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1] : ax === 'y' ? [c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1] : [c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]; };
  const persp = (fov, asp, n, f) => { const k = 1 / Math.tan(fov / 2); return [k / asp, 0, 0, 0, 0, k, 0, 0, 0, 0, (f + n) / (n - f), -1, 0, 0, 2 * f * n / (n - f), 0]; };
  const hueMat = (a) => { const c = Math.cos(a), s = Math.sin(a), t = (1 - c) / 3, q = Math.sqrt(1 / 3) * s; return [c + t, t + q, t - q, t - q, c + t, t + q, t + q, t - q, c + t]; };
  const wave = (o, t) => Math.sin(TAU * ((o.hz || 0) * t + (o.ph || 0)));
  /** Where a part is right now: { m, bright, hue } or null (hidden in this frame). */
  function pose(part, t) {
    let m = move(...part.at), bright = 1, hue = 0;
    for (const o of part.ops) {
      if (o.op === 'spin') m = mul(m, turn(o.ax, o.v * t * Math.PI / 180));
      else if (o.op === 'sway') m = mul(m, turn(o.ax, wave(o, t) * o.amp * Math.PI / 180));
      else if (o.op === 'bob') { const d = wave(o, t) * o.amp; m = mul(m, move(o.ax === 'x' ? d : 0, o.ax === 'y' ? d : 0, o.ax === 'z' ? d : 0)); } else if (o.op === 'pulse') m = mul(m, size(1 + wave(o, t) * o.amp));
      else if (o.op === 'orbit') { const a = TAU * (o.hz * t + (o.ph || 0)); m = mul(mul(m, move(Math.cos(a) * o.r, 0, Math.sin(a) * o.r)), turn('y', Math.PI / 2 - a)); } else if (o.op === 'blink') bright *= lerp(o.lo, o.hi, 0.5 + 0.5 * wave(o, t) * Math.sin(TAU * o.hz * 0.37 * t));
      else if (o.op === 'hue') hue = TAU * (o.hz * t + (o.ph || 0));
      else if (o.op === 'frame') { const k = Math.floor(t * o.fps) % o.n; if (k < o.i || k > (o.to ?? o.i)) return null; }
    }
    return { m, bright, hue };
  }
  const rnd = (i, c, k) => { let h = (Math.imul(i + 1, 374761393) + Math.imul(c, 668265263) + Math.imul(k + 7, 1274126177)) | 0; h = Math.imul(h ^ (h >>> 13), 1274126177); h ^= h >>> 16; return (h >>> 0) / 4294967296; };
  /** All sparks of one emitter: calls put(x, y, z, size, turn, r, g, b, a). */
  function sparks(e, t, put) {
    for (let i = 0; i < e.n; i++) {
      const at = t / e.life + (e.steady ? 0.5 : rnd(i, 0, 0)), c = Math.floor(at) & 0xffff, f = at - Math.floor(at), age = f * e.life, q = (k) => rnd(i, c, k) * 2 - 1;
      let x = e.box[0] * q(1) + (e.v[0] + e.rv[0] * q(4)) * age, z = e.box[2] * q(3) + (e.v[2] + e.rv[2] * q(6)) * age;
      const y = e.box[1] * q(2) + (e.v[1] + e.rv[1] * q(5)) * age - e.g * age * age / 2;
      if (e.swirl) { const a = e.swirl * TAU * f, s = Math.sin(a), k = Math.cos(a), nx = x * k + z * s; z = z * k - x * s; x = nx; }
      const fade = e.steady ? 1 : Math.min(1, f * 6) * Math.min(1, (1 - f) * 3);
      put(e.at[0] + x, e.at[1] + y, e.at[2] + z, lerp(e.size[0], e.size[1], e.steady ? 0 : f), e.spin * age, ...[0, 1, 2].map((k) => lerp(e.c[0][k], e.c[1][k], f)), lerp(e.c[0][3], e.c[1][3], f) * fade);
    }
  }
  // -------------------------------------------------------------------------------------------------------- data
  const ready = (async () => {
    if (typeof SLIME_DECO === 'undefined') return false;
    const raw = Uint8Array.from(atob(SLIME_DECO), (c) => c.charCodeAt(0));
    const buf = await new Response(new Blob([raw]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer();
    const len = new DataView(buf).getUint32(4, true);
    data = JSON.parse(new TextDecoder().decode(new Uint8Array(buf, 8, len))); bytes = new Uint8Array(buf, 8 + len);
    await new Promise((ok) => { atlas = new Image(); atlas.onload = atlas.onerror = ok; atlas.src = SLIME_DECO_ATLAS; });
    return true;
  })().catch(() => false);
  function start() {
    if (gl) return true;
    if (lost) return false;
    surface = document.createElement('canvas');
    gl = surface.getContext('webgl', { alpha: true, premultipliedAlpha: true, antialias: true, preserveDrawingBuffer: true });
    if (!gl) { lost = true; return false; }
    surface.addEventListener('webglcontextlost', (e) => { e.preventDefault(); gl = null; bufs.clear(); });
    const sh = (type, src) => { const s = gl.createShader(type); gl.shaderSource(s, src); gl.compileShader(s); return s; };
    prog = gl.createProgram(); gl.attachShader(prog, sh(gl.VERTEX_SHADER, VS)); gl.attachShader(prog, sh(gl.FRAGMENT_SHADER, FS));
    ['p', 'n', 'c', 'u'].forEach((n, i) => gl.bindAttribLocation(prog, i, n)); gl.linkProgram(prog); gl.useProgram(prog);
    prog.at = {}; for (const u of ['vp', 'm', 'lit', 'add', 'bright', 'hue', 'cell', 'tex', 'eye']) prog.at[u] = gl.getUniformLocation(prog, u);
    const t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, atlas); for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, gl.LINEAR], [gl.TEXTURE_MAG_FILTER, gl.LINEAR], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
    dyn = gl.createBuffer(); for (let i = 0; i < 4; i++) gl.enableVertexAttribArray(i);
    return true;
  }
  const S = 20; // bytes per corner: pos 3x int16 / 4096, 2 free, normal 3x int8 + 1, colour 4x uint8, uv 2x uint16... see tools/deco/build.js
  function mesh(id) {
    let b = bufs.get(id); if (b) return b;
    const m = data.models[id], n = m.n * 4, v = gl.createBuffer(), x = gl.createBuffer(), idx = new Uint16Array(m.n * 6);
    for (let i = 0, k = 0; i < n; i += 4) { idx[k++] = i; idx[k++] = i + 1; idx[k++] = i + 2; idx[k++] = i; idx[k++] = i + 2; idx[k++] = i + 3; }
    gl.bindBuffer(gl.ARRAY_BUFFER, v); gl.bufferData(gl.ARRAY_BUFFER, bytes.subarray(m.off, m.off + n * S), gl.STATIC_DRAW);
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, x); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, idx, gl.STATIC_DRAW);
    b = { v, x }; bufs.set(id, b); return b;
  }
  /** Draws a model into the shared surface (w x h pixels). o: { yaw, pitch, t, zoom, demo } */
  function draw(id, w, h, o = {}) {
    const m = data && data.models[id]; if (!m || !start()) return null;
    if (surface.width !== w || surface.height !== h) { surface.width = w; surface.height = h; }
    const t = o.t || 0, b = m.view, U = prog.at;
    const yaw = (o.yaw ?? 28) * Math.PI / 180, pitch = (o.pitch ?? 16) * Math.PI / 180, fov = 0.5, mid = [(b[0] + b[3]) / 2, (b[1] + b[4]) / 2, (b[2] + b[5]) / 2];
    const rx = Math.hypot(b[3] - b[0], b[5] - b[2]) / 2, ry = (b[4] - b[1]) / 2, asp = w / h;
    const wide = Math.max(rx * 0.93 / asp, ry * Math.cos(pitch) + rx * 0.62 * Math.sin(Math.abs(pitch))), dist = (wide * 1.1 / Math.tan(fov / 2) + rx * 0.72) / (o.zoom || 1);
    const view = mul(mul(mul(move(0, 0, -dist), turn('x', pitch)), turn('y', -yaw)), move(-mid[0], -mid[1], -mid[2])), vp = mul(persp(fov, asp, Math.max(0.05, dist - rx - ry - 3), dist + 30), view);
    const eye = [mid[0] + Math.sin(yaw) * Math.cos(pitch) * dist, mid[1] + Math.sin(pitch) * dist, mid[2] + Math.cos(yaw) * Math.cos(pitch) * dist];
    gl.viewport(0, 0, w, h); gl.clearColor(0, 0, 0, 0); gl.depthMask(true); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT); gl.enable(gl.DEPTH_TEST); gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA); gl.enable(gl.CULL_FACE);
    gl.useProgram(prog); gl.uniformMatrix4fv(U.vp, false, vp); gl.uniform3fv(U.eye, eye); gl.uniform1i(U.tex, 0);
    const bm = mesh(id), I = ident();
    const bind = (buf) => { gl.bindBuffer(gl.ARRAY_BUFFER, buf); gl.vertexAttribPointer(0, 3, gl.SHORT, false, S, 0); gl.vertexAttribPointer(1, 3, gl.BYTE, true, S, 8); gl.vertexAttribPointer(2, 4, gl.UNSIGNED_BYTE, true, S, 12); gl.vertexAttribPointer(3, 2, gl.UNSIGNED_SHORT, true, S, 16); };
    const K = 1 / 4096, unit = [K, 0, 0, 0, 0, K, 0, 0, 0, 0, K, 0, 0, 0, 0, 1];
    // a soft shadow on the floor
    const set = (kind, cell, bright, hue, mat) => { gl.uniform1f(U.lit, kind === 0 || kind === 2 ? 1 : 0); gl.uniform1f(U.add, kind === 4 ? 1 : 0); gl.uniform1f(U.cell, cell); gl.uniform1f(U.bright, bright); gl.uniformMatrix3fv(U.hue, false, hue ? hueMat(hue) : [1, 0, 0, 0, 1, 0, 0, 0, 1]); gl.uniformMatrix4fv(U.m, false, mat); gl.depthMask(kind < 2); if (kind === 4) gl.disable(gl.CULL_FACE); else gl.enable(gl.CULL_FACE); };
    if (m.mount === 'floor' && o.shadow !== false) quads([[mid[0], b[1] + 0.004, mid[2], Math.max(b[3] - b[0], b[5] - b[2]) * 0.72, 0, 0, 0, 0, 105]], 3, 1, [1, 0, 0], [0, 0, -1]);
    for (let pass = 0; pass < 2; pass++) for (const p of m.parts) {
      if ((p.kind >= 2) !== (pass === 1)) continue;
      const s = pose(p, t); if (!s) continue;
      gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, bm.x); bind(bm.v); set(p.kind, p.tex ? p.tex : -1, s.bright, s.hue, mul(s.m, unit));
      gl.drawElements(gl.TRIANGLES, p.n * 6, gl.UNSIGNED_SHORT, p.off * 12);
    }
    const R = [Math.cos(yaw), 0, -Math.sin(yaw)], Up = [-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), -Math.cos(yaw) * Math.sin(pitch)];
    for (const e of m.fx) { const l = []; sparks(e, t, (...a) => l.push(a)); if (l.length) quads(l, e.kind, e.tex, e.flat ? [1, 0, 0] : R, e.flat ? [0, 0, -1] : Up); }
    function quads(list, kind, tex, r, up) {
      const n = list.length, ab = new ArrayBuffer(n * 6 * S), dv = new DataView(ab); let k = 0;
      for (const [x, y, z, s, a, cr, cg, cb, ca] of list) {
        const co = Math.cos(a) * s / 2, si = Math.sin(a) * s / 2, c = [[-1, -1], [1, -1], [1, 1], [-1, 1]];
        for (const i of [0, 1, 2, 0, 2, 3]) { const u = c[i][0] * co - c[i][1] * si, v = c[i][0] * si + c[i][1] * co; [0, 1, 2].forEach((j) => dv.setInt16(k * S + j * 2, Math.max(-32767, Math.min(32767, ([x, y, z][j] + r[j] * u + up[j] * v) * 4096)), true)); dv.setInt8(k * S + 9, 127); [cr, cg, cb, ca].forEach((q, j) => dv.setUint8(k * S + 12 + j, Math.max(0, Math.min(255, q)))); dv.setUint16(k * S + 16, c[i][0] > 0 ? 65535 : 0, true); dv.setUint16(k * S + 18, c[i][1] > 0 ? 0 : 65535, true); k++; }
      }
      gl.bindBuffer(gl.ARRAY_BUFFER, dyn); gl.bufferData(gl.ARRAY_BUFFER, ab, gl.DYNAMIC_DRAW); bind(dyn); set(kind, tex, 1, 0, mul(I, unit)); gl.disable(gl.CULL_FACE); gl.drawArrays(gl.TRIANGLES, 0, n * 6);
    }
    return surface;
  }
  /** Shows a turning model in a canvas; drag to look around, wheel to zoom. Returns { stop }. */
  function view(canvas, id, o = {}) {
    let yaw = o.yaw ?? 28, pitch = o.pitch ?? 14, zoom = o.zoom || 1, drag = null, stopped = false, last = 0, touched = 0; const c = canvas.getContext('2d');
    const down = (e) => { drag = [e.clientX, e.clientY]; canvas.setPointerCapture(e.pointerId); }, up = () => { drag = null; }, wheel = (e) => { e.preventDefault(); zoom = Math.max(0.6, Math.min(2.6, zoom * (e.deltaY > 0 ? 0.92 : 1.09))); };
    const go = (e) => { if (!drag) return; yaw -= (e.clientX - drag[0]) * 0.5; pitch = Math.max(-25, Math.min(80, pitch + (e.clientY - drag[1]) * 0.4)); drag = [e.clientX, e.clientY]; touched = performance.now(); };
    if (o.drag !== false) { canvas.addEventListener('pointerdown', down); canvas.addEventListener('pointerup', up); canvas.addEventListener('pointermove', go); canvas.addEventListener('wheel', wheel, { passive: false }); canvas.style.cursor = 'grab'; }
    const frame = (now) => {
      if (stopped) return;
      if (!canvas.isConnected) { api.stop(); return; }
      requestAnimationFrame(frame);
      if (now - last < (o.fps ? 1000 / o.fps : 15) || document.hidden) return;
      const dt = Math.min(0.1, (now - last) / 1000); last = now;
      if (!drag && now - touched > 2500 && o.spin !== 0) { const wall = data && data.models[id] && data.models[id].mount === 'wall'; if (wall) yaw += ((28 * Math.sin(now / 2600)) - yaw) * dt; else yaw += (o.spin || 16) * dt; }
      const r = Math.min(2, window.devicePixelRatio || 1), w = Math.max(2, Math.round(canvas.clientWidth * r)), h = Math.max(2, Math.round(canvas.clientHeight * r));
      if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
      const s = draw(id, w, h, { yaw, pitch, zoom, t: now / 1000 });
      c.clearRect(0, 0, w, h); if (s) c.drawImage(s, 0, 0);
    };
    const api = { stop() { stopped = true; if (o.drag !== false) { canvas.removeEventListener('pointerdown', down); canvas.removeEventListener('pointerup', up); canvas.removeEventListener('pointermove', go); canvas.removeEventListener('wheel', wheel); } } };
    ready.then((ok) => { if (ok && !stopped) requestAnimationFrame(frame); });
    return api;
  }
  window.DecoFX = { ready, draw, view, has: (id) => !!(data && data.models[id]) };
})();
