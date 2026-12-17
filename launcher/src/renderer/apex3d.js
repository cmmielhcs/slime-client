/* Slime Client – the Shinigami pet (Kuro / Shiro) and the Shadow Smoke aura in the launcher's 3D preview, the same as in
   game: the pets are the mod's models (assets/apex3d/shinigami.json, tools/shinigami/export-launcher-3d.js) with the
   mod's animation (ApexFx "shinigami" pet), the aura is ApexFx.smokeAura – camera-facing smoke cards, red glow, sparks,
   dark bits spiralling up and red eyes opening in the smoke. Space: the preview page's pixels = skinview3d's model
   pixels, feet at 0, the player facing +z.
   window.Apex3D.pet(K, viewer, item, d, opts) / window.Apex3D.smoke(K, viewer, item, d) – called from dress.js. */
(function () {
  const TAU = Math.PI * 2, DOUBLE_SIDE = 2, ADDITIVE = 2;
  let dataP = null;
  // the models are a script (assets/apex3d/shinigami.js), loaded the first time a preview needs them
  const data = () => (dataP = dataP || new Promise((res, rej) => {
    if (window.APEX3D_SHINIGAMI) return res(window.APEX3D_SHINIGAMI);
    const s = document.createElement('script');
    s.src = '../../assets/apex3d/shinigami.js';
    s.onload = () => res(window.APEX3D_SHINIGAMI);
    s.onerror = rej;
    document.head.append(s);
  }));
  const texCache = {};
  const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
  const smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
  const frac = (x) => x - Math.floor(x);
  const wrap = (a) => Math.atan2(Math.sin(a), Math.cos(a));
  const rnd = (a, b) => a + Math.random() * (b - a);

  function texture(K, name) {
    if (texCache[name]) return texCache[name];
    const img = new Image();
    const tex = new K.Tex(img);
    tex.colorSpace = 'srgb';
    img.onload = () => { tex.needsUpdate = true; };
    img.src = `../../assets/apex3d/tex/${name}.png`;
    return (texCache[name] = tex);
  }

  /** A material that shows its vertex colours (× texture) unlit, like the mod's glowing / see-through render types. */
  function unlit(K, opts) {
    const m = new K.Mat({ vertexColors: true, transparent: true, side: DOUBLE_SIDE, depthWrite: false, ...opts });
    m.color.setHex(0x000000);
    if (m.emissive) {
      m.emissive.setHex(0xffffff);
      if (opts.map) m.emissiveMap = opts.map;
      m.onBeforeCompile = (sh) => {
        sh.fragmentShader = sh.fragmentShader.replace('#include <emissivemap_fragment>', '#include <emissivemap_fragment>\n\ttotalEmissiveRadiance *= vColor.rgb;');
      };
      m.customProgramCacheKey = () => 'slime-unlit';
    }
    return m;
  }

  /** Quads (corner xyz, uv, ARGB per corner, normal) → a three.js geometry. */
  function geometry(K, quads) {
    const Geo = Object.getPrototypeOf(K.Box), Attr = K.attr;
    const n = quads.length, pos = new Float32Array(n * 12), uv = new Float32Array(n * 8), col = new Float32Array(n * 16), nrm = new Float32Array(n * 12), idx = new Uint32Array(n * 6);
    quads.forEach((q, i) => {
      pos.set(q.p, i * 12);
      uv.set(q.uv, i * 8);
      for (let k = 0; k < 4; k++) {
        const c = q.c[k];
        col.set([((c >>> 16) & 255) / 255, ((c >>> 8) & 255) / 255, (c & 255) / 255, ((c >>> 24) & 255) / 255], i * 16 + k * 4);
        nrm.set(q.n, i * 12 + k * 3);
      }
      const o = i * 4;
      idx.set([o, o + 1, o + 2, o, o + 2, o + 3], i * 6);
    });
    const g = new Geo();
    g.setAttribute('position', new Attr(pos, 3));
    g.setAttribute('uv', new Attr(uv, 2));
    g.setAttribute('color', new Attr(col, 4));
    g.setAttribute('normal', new Attr(nrm, 3));
    g.setIndex(Array.from(idx)); // a plain array: three.js picks Uint16/Uint32 (K.attr is the Float32 attribute class)
    return g;
  }

  /** The quads of an exported mesh. */
  function meshQuads(me) {
    const out = [];
    for (let q = 0; q < me.c.length / 4; q++) {
      const v = me.v.slice(q * 20, q * 20 + 20);
      out.push({ p: [0, 1, 2, 3].flatMap((k) => [v[k * 5], v[k * 5 + 1], v[k * 5 + 2]]), uv: [0, 1, 2, 3].flatMap((k) => [v[k * 5 + 3], v[k * 5 + 4]]),
        c: me.c.slice(q * 4, q * 4 + 4), n: me.n.slice(q * 3, q * 3 + 3).map((x) => x / 127) });
    }
    return out;
  }

  /** The model's node tree as three.js groups (rest pose), with its meshes. */
  function build(K, model) {
    const groups = model.nodes.map((nd) => {
      const g = new K.Group();
      g.position.set(...nd.pos);
      g.quaternion.set(...nd.q);
      g.scale.set(...nd.s);
      g.visible = Boolean(nd.vis);
      g.userData.rest = nd;
      for (const mi of nd.m) {
        const me = model.meshes[mi];
        const glow = me.kind !== 0;
        const mat = glow ? unlit(K, { blending: me.kind === 3 ? ADDITIVE : 1, opacity: me.op || 1, depthWrite: me.kind === 1 })
          : new K.Mat({ vertexColors: true, side: DOUBLE_SIDE, roughness: 0.9, metalness: 0 });
        g.add(new K.Mesh(geometry(K, meshQuads(me)), mat));
      }
      return g;
    });
    model.nodes.forEach((nd, i) => { if (nd.p >= 0) groups[nd.p].add(groups[i]); });
    const tag = (t) => { const i = model.nodes.findIndex((n) => n.tag === t); return i < 0 ? null : groups[i]; };
    return { root: groups[0], groups, tag };
  }

  /** Where the feet are, in the space of the player's parent (the wardrobe turns the camera, not the player). */
  function feet(viewer, V3) {
    const player = viewer.playerObject;
    player.updateMatrixWorld(true);
    const foot = player.parent.worldToLocal(player.skin.leftLeg.localToWorld(new V3(0, -12, 0)));
    return [player.position.x, foot.y, player.position.z];
  }

  // ------------------------------------------------------------------ pet
  function pet(K, viewer, item, d, opts) {
    const player = viewer.playerObject, V3 = player.position.constructor;
    const shiro = (item.id || '').endsWith('_shiro');
    const holder = new K.Group();
    player.parent.add(holder);
    d.parts.push(holder);
    d.zoom = viewer.zoom;
    viewer.zoom = Math.min(viewer.zoom, 0.5);
    const side = (opts && opts.left ? 1 : -1) * 14;
    let P = null, last = 0, nextEat = 3, k = -1, timer = 0;
    data().then((all) => {
      const m = all[shiro ? 'pet_shiro' : 'pet'];
      if (!m || !holder.parent) return;
      P = build(K, m);
      holder.add(P.root);
    }).catch(() => {});
    d.ticks.push((t) => {
      const dt = last ? Math.min(0.05, t - last) : 0;
      last = t;
      if (!P) return;
      const [fx, fy, fz] = feet(viewer, V3);
      holder.position.set(fx, fy, fz);
      // beside the player at the page's height, hunched and floating; facing the front, turned a little toward you
      const D = 3.2;
      let h = (shiro ? 9 : 8) + 1.2 * Math.sin(t * 1.4);
      if (!shiro && k < 0 && t > nextEat) { k = 0; timer = D; }
      if (k >= 0) { timer -= dt; k = D - timer; if (timer < 0) { k = -1; nextEat = t + rnd(8, 14); } }
      P.root.position.set(side, h, 1);
      P.root.rotation.set(0, (side < 0 ? 1 : -1) * 0.35 + 0.08 * Math.sin(t * 0.5), 0);
      const g = P.tag;
      const rot = (n, x, y, z) => { const o = g(n); if (o) o.rotation.set(x, y, z); };
      let bz = Math.sin(t * 0.9) * 0.05;
      rot('legs.0', 0.2 + 0.12 * Math.sin(t * 1.6), 0, -0.05);
      rot('legs.1', 0.2 + 0.12 * Math.sin(t * 1.6 + 1.3), 0, 0.05);
      rot('arms.0', 0.12 * Math.sin(t * 1.3) - 0.05, 0, -(shiro ? 0.12 : 0.08));
      rot('arms.1', 0.12 * Math.sin(t * 1.3 + 0.9) - 0.05, 0, shiro ? 0.12 : 0.08);
      const eyes = g('eyes');
      if (eyes) eyes.scale.set(1, frac(t * 0.37) < 0.03 ? 0.15 : 1, 1);
      let pulse = 0;
      if (!shiro) {
        let as = 0.001, nb = 0;
        if (k >= 0) {
          // the apple: up to the mouth, three bites, arm down, a happy wobble
          const lift = smooth(0, 0.5, k) * (1 - smooth(2.6, 3.1, k));
          rot('arms.0', -2.2 * lift, 0, 0.5 * lift);
          for (const b of [0.95, 1.6, 2.25]) { pulse += Math.exp(-Math.pow((k - b) / 0.09, 2)); if (k >= b) nb++; }
          as = Math.max(0.001, smooth(0.1, 0.4, k) * [1, 0.72, 0.45, 0][nb]);
          if (k > 2.6) bz = Math.sin(k * 18) * 0.08 * (1 - smooth(2.9, 3.2, k));
        }
        const ap = g('apple'), bite = g('apple.bite'), mouth = g('mouth');
        if (ap) { ap.visible = as > 0.002; ap.scale.setScalar(as); }
        if (bite) bite.visible = nb > 0;
        if (mouth) mouth.scale.set(1, 1 + 1.4 * pulse, 1);
      }
      rot('body', (shiro ? 0.06 : 0.3) + 0.04 * Math.sin(t * 1.4), 0, bz);
      rot('head', (shiro ? 0.05 : 0.1) + 0.35 * pulse, pulse > 0 || (k >= 0 && !shiro) ? 0 : Math.sin(t * 0.7) * 0.35, 0);
    });
  }

  // ------------------------------------------------------------------ smoke aura
  /** Cards rebuilt every frame into one mesh per look (smoke, red glow, sparks/eyes, shadow). */
  function batch(K, parent, mat) {
    const mesh = new K.Mesh(geometry(K, []), mat);
    mesh.frustumCulled = false;
    parent.add(mesh);
    const q = [];
    return {
      q,
      card(c, r, u, col) {
        q.push({ p: [c[0] - r[0] + u[0], c[1] - r[1] + u[1], c[2] - r[2] + u[2], c[0] + r[0] + u[0], c[1] + r[1] + u[1], c[2] + r[2] + u[2],
          c[0] + r[0] - u[0], c[1] + r[1] - u[1], c[2] + r[2] - u[2], c[0] - r[0] - u[0], c[1] - r[1] - u[1], c[2] - r[2] - u[2]],
          uv: [0, 1, 1, 1, 1, 0, 0, 0], c: [col, col, col, col], n: [0, 0, 1] });
      },
      flush() { mesh.geometry.dispose(); mesh.geometry = geometry(K, q); q.length = 0; },
    };
  }
  const argb = (a, r, g, b) => (((Math.round(clamp(a) * 255) << 24) | (Math.round(clamp(r) * 255) << 16) | (Math.round(clamp(g) * 255) << 8) | Math.round(clamp(b) * 255)) >>> 0);
  // the mod's h01: a fixed random number per (a, b)
  function h01(a, b) {
    let x = (BigInt.asUintN(64, BigInt(a) * 0x9E3779B97F4A7C15n) ^ BigInt.asUintN(64, BigInt(b) * 0xC2B2AE3D27D4EB4Fn) ^ 0x5EED5A1n);
    x ^= x >> 31n; x = BigInt.asUintN(64, x * 0xBF58476D1CE4E5B9n); x ^= x >> 29n;
    return Number(x >> 40n) / 16777216;
  }
  const H = {};
  const h = (a, b) => { const key = a * 4096 + b; return H[key] ?? (H[key] = h01(a, b)); };

  function smoke(K, viewer, item, d) {
    const player = viewer.playerObject, V3 = player.position.constructor;
    const holder = new K.Group();
    player.parent.add(holder);
    d.parts.push(holder);
    d.zoom = viewer.zoom;
    viewer.zoom = Math.min(viewer.zoom, 0.55);
    const smokeTex = texture(K, 'shin_smoke'), dotTex = texture(K, 'dot'), shadowTex = texture(K, 'shadow');
    const shadow = batch(K, holder, unlit(K, { map: shadowTex }));
    const fog = batch(K, holder, unlit(K, { map: smokeTex }));
    const glow = batch(K, holder, unlit(K, { map: smokeTex, blending: ADDITIVE }));
    const sparks = batch(K, holder, unlit(K, { map: dotTex, blending: ADDITIVE }));
    let bits = null, shape = null, PCOL = [0x0d0d10];
    data().then((all) => {
      if (!all.particle || !holder.parent) return;
      shape = all.particle.meshes.flatMap(meshQuads);
      if (all.pcol && all.pcol.length) PCOL = all.pcol;
      bits = new K.Mesh(geometry(K, []), new K.Mat({ vertexColors: true, side: DOUBLE_SIDE, roughness: 0.9, metalness: 0 }));
      bits.frustumCulled = false;
      holder.add(bits);
    }).catch(() => {});
    const eyes = [0, 1, 2].map((k) => ({ next: 1 + k * 1.5, t0: -9, x: 0, y: 0, z: 0 }));
    const camQ = viewer.camera.quaternion.clone(), inv = holder.quaternion.clone();
    const CR = new V3(), CU = new V3();
    d.ticks.push((t) => {
      const [fx, fy, fz] = feet(viewer, V3);
      holder.position.set(fx, fy, fz);
      // the camera's right / up in the holder's space
      viewer.camera.getWorldQuaternion(camQ);
      holder.parent.getWorldQuaternion(inv).invert();
      camQ.premultiply(inv);
      CR.set(1, 0, 0).applyQuaternion(camQ);
      CU.set(0, 1, 0).applyQuaternion(camQ);
      const R = (s) => [CR.x * s, CR.y * s, CR.z * s], U = (s) => [CU.x * s, CU.y * s, CU.z * s];
      // the dark shadow on the ground
      { const s = 20 * (1 + 0.06 * Math.sin(t * 1.3)); shadow.card([0, 0.21, 0], [s, 0, 0], [0, 0, s], 0xe6000000); }
      // the dark red glow inside the smoke
      for (let k = 0; k < 10; k++) {
        const o = h(k, 1), a = (k / 10) * TAU + t * 0.3, q = frac(t * 0.08 + o);
        const sc = (10 + q * 6) / 2, op = 0.3 * Math.sin(q * Math.PI) * (0.8 + 0.2 * Math.sin(t * 2 + o * 9));
        glow.card([Math.cos(a) * 7, 2 + q * 14, Math.sin(a) * 7], R(sc), U(sc), argb(1, 0.62 * op, 0.05 * op, 0.07 * op));
      }
      // fog crawling over the ground
      for (let k = 0; k < 16; k++) {
        const a0 = (k / 16) * TAU, rr = 8 + 6 * h(k, 2), sp = 0.4 + 0.3 * h(k, 3), hh = 0.6 + 2 * h(k, 4), o = h(k, 5);
        const a = a0 + t * sp, sc = 7 + 2 * Math.sin(t * 0.9 + o * 5), op = 0.55 + 0.15 * Math.sin(t * 1.3 + o * 4);
        fog.card([Math.cos(a) * rr, hh + Math.sin(t * 1.1 + o * 7) * 0.6, Math.sin(a) * rr], R(sc * 0.7), U(sc * 0.35), argb(op, 0x2a / 255, 0x22 / 255, 0x28 / 255));
      }
      // smoke rising in a spiral, growing as it goes up
      for (let k = 0; k < 44; k++) {
        const a0 = h(k, 6) * TAU, o = h(k, 7), sp = 0.07 + 0.06 * h(k, 8), rad = 6 + 5 * h(k, 9), sw = 0.5 + 0.6 * h(k, 10);
        const q = frac(t * sp + o), a = a0 + t * sw + q * 2.2, rr = rad * (1 - q * 0.35) + Math.sin(t * 1.7 + o * 9) * 0.8;
        const sc = (3.5 + q * 10) / 2, op = 0.85 * Math.sin(q * Math.PI), rot = a0 + t * 0.25, cs = Math.cos(rot), sn = Math.sin(rot);
        const r = [0, 1, 2].map((i) => (CR.getComponent(i) * cs + CU.getComponent(i) * sn) * sc), u = [0, 1, 2].map((i) => (CU.getComponent(i) * cs - CR.getComponent(i) * sn) * sc);
        fog.card([Math.cos(a) * rr, q * 36 - 1, Math.sin(a) * rr], r, u, argb(op, 0x2a / 255, 0x22 / 255, 0x28 / 255));
      }
      // red sparks circling up
      for (let i = 0; i < 70; i++) {
        const f = i / 70, a = t * (1.2 + f) + f * 40, hh = frac(t * 0.35 + f * 7.3), rr = 7 + 3 * Math.sin(f * 20 + t);
        sparks.card([Math.cos(a) * rr, hh * 34, Math.sin(a) * rr], R(0.8), U(0.8), 0xffe8262a);
      }
      // now and then red eyes open in the smoke
      eyes.forEach((e) => {
        if (t > e.next || t < e.t0 - 1) {
          e.t0 = t; e.next = t + rnd(3, 7);
          const a = Math.random() * TAU, rr = rnd(9, 12);
          e.x = Math.cos(a) * rr; e.y = rnd(8, 22); e.z = Math.sin(a) * rr;
        }
        const kk = t - e.t0;
        let op = kk < 0 || kk > 2.6 ? 0 : smooth(0, 0.5, kk) * (1 - smooth(2, 2.6, kk));
        if (kk > 1.1 && kk < 1.25) op *= 0.1;
        if (op <= 0.01) return;
        for (const s of [-1, 1]) sparks.card([e.x + CR.x * 0.9 * s, e.y + CR.y * 0.9 * s, e.z + CR.z * 0.9 * s], R(0.65), U(0.375), argb(1, op, 0.2 * op, 0.15 * op));
      });
      shadow.flush(); fog.flush(); glow.flush(); sparks.flush();
      // dark bits spiralling up around you
      if (bits && shape) {
        const q = [];
        for (let i = 0; i < 110; i++) {
          const life = 2.5 + 1.5 * h(i, 11), off = h(i, 12) * 40, age0 = t + off, cyc = Math.floor(age0 / life), age = age0 - cyc * life;
          const oa = h(i, cyc) * TAU, or = 6 + 3 * h(i, cyc + 7), oh = 3 * h(i, cyc + 13), ow = 1.4 + h(i, cyc + 17), orise = 5 + 3 * h(i, cyc + 19);
          const size = 0.8 + 0.5 * h(i, cyc + 23), sc = size * Math.min(1, age / 0.25) * Math.min(1, (life - age) / 0.7);
          if (sc <= 0.01) continue;
          const aa = oa + ow * age, rr = or + 0.6 * age, px = Math.cos(aa) * rr, py = oh + orise * age, pz = Math.sin(aa) * rr;
          const rx = h(i, cyc + 29) * 6.3 + age * 2, ry = h(i, cyc + 31) * 6.3 + age * 1.5;
          const cx = Math.cos(rx), sx = Math.sin(rx), cy = Math.cos(ry), sy = Math.sin(ry);
          const col = PCOL[Math.floor(h(i, cyc + 37) * PCOL.length) % PCOL.length];
          for (const s of shape) {
            const p = [];
            for (let k = 0; k < 4; k++) {
              // rotation XYZ (x first, then y), then scale and move
              let x = s.p[k * 3] * sc, y = s.p[k * 3 + 1] * sc, z = s.p[k * 3 + 2] * sc;
              const y1 = y * cx - z * sx, z1 = y * sx + z * cx;
              const x2 = x * cy + z1 * sy, z2 = -x * sy + z1 * cy;
              p.push(px + x2, py + y1, pz + z2);
            }
            q.push({ p, uv: s.uv, c: s.c.map((c) => (c & 0xff000000) | (((((c >> 16) & 255) * ((col >> 16) & 255)) / 255) << 16) | (((((c >> 8) & 255) * ((col >> 8) & 255)) / 255) << 8) | (((c & 255) * (col & 255)) / 255)), n: s.n });
          }
        }
        bits.geometry.dispose();
        bits.geometry = geometry(K, q);
      }
    });
  }

  // ------------------------------------------------------------------ Time Control Bundle / Miku Bakano Bundle
  /* The worn items of the two anime bundles exactly as the mod draws them: its own models (assets/apex3d/<style>.js,
     tools/anime/export-launcher-3d.js) with ApexFx's animation – Kurumi's headdress (clock eye, twin tails), the clock on
     her back, the clock cat and the shadow clock aura; Bakano's headphones around the neck, the matcha can and the sound
     aura. Page space = skinview3d's model pixels (the page's player faces +z, feet at 0). */
  const animeP = {};
  function animeData(key) {
    return animeP[key] || (animeP[key] = new Promise((res, rej) => {
      const all = window.APEX3D_ANIME || {};
      if (all[key]) return res(all[key]);
      const s = document.createElement('script');
      s.src = `../../assets/apex3d/${key}.js`;
      s.onload = () => res((window.APEX3D_ANIME || {})[key]);
      s.onerror = rej;
      document.head.append(s);
    }));
  }

  /** The bundle style an item belongs to (kurumiclock_eis → "kurumi.eis", bakanocan → "bakano"), or null. */
  function animeKey(item) {
    const id = (item && item.id) || '';
    const u = id.indexOf('_'), base = u < 0 ? id : id.slice(0, u);
    const fam = id.startsWith('kurumi') ? 'kurumi' : id.startsWith('bakano') ? 'bakano' : A2_ID[base] || null;
    if (!fam) return null;
    return u < 0 ? fam : `${fam}.${id.slice(u + 1)}`;
  }

  // the second anime page (Elemental Realm / Sword Realm): item id → the page's bundle key, like Anime2Fx.bundle
  const A2_ID = {};
  for (const [fam, ids] of Object.entries({
    abyss: 'abysscrown abysswings abysscape abyssshield abyssarmor abyssaura',
    tide: 'tidediadem tidewings tidecape tideshield tidearmor tideaura',
    gale: 'galecrown galewings galecape galeshield galearmor galeaura',
    blade: 'twilighthood twilightblades twilightcoat twilightarmor twilightaura twilightfairy',
    lightning: 'rapierdiadem rapierhip rapiercape rapierarmor rapieraura',
    sniper: 'falconscarf falconrifle falconjacket falconarmor falconaura',
    knight: 'goldknighttiara goldknightsword goldknightcape goldknightarmor goldknightaura',
    frost: 'icerosecollar icerosesword icerosecoat icerosearmor iceroseaura',
  })) for (const id of ids.split(' ')) A2_ID[id] = fam;
  // <drop239-armors>
  for (const id of ["hypernovaarmor","koisamurai","celestialarmor","chromearmor","coralarmor","marblearmor","rangerarmor","melonarmor"]) A2_ID[id] = id;
  // </drop239-armors>
  const A2 = new Set(Object.values(A2_ID));
  /** Hood, scarf / ribbons, collar hang on the body (Anime2Fx.neck). */
  const A2_NECK = new Set(['blade', 'sniper', 'frost']);

  // model textures: the mod's UVs count v from the top
  const mtexCache = {};
  function mtex(K, name) {
    if (mtexCache[name]) return mtexCache[name];
    const img = new Image(), tex = new K.Tex(img);
    tex.colorSpace = 'srgb';
    tex.flipY = false;
    img.onload = () => { tex.needsUpdate = true; };
    img.src = `../../assets/apex3d/tex/${name}.png`;
    return (mtexCache[name] = tex);
  }

  /** A material per the mod's draw kinds: 0 solid (lit), 1 glowing, 2 see-through, 3 additive light. */
  function kindMat(K, me) {
    const map = me.tex ? mtex(K, me.tex) : null, op = me.op == null ? 1 : me.op;
    const m = me.kind === 0
      ? new K.Mat({ vertexColors: true, side: DOUBLE_SIDE, roughness: 0.9, metalness: 0, ...(map ? { map, transparent: true, alphaTest: 0.05 } : {}) })
      : unlit(K, { blending: me.kind === 3 ? ADDITIVE : 1, opacity: op, depthWrite: me.kind === 1, ...(map ? { map } : {}) });
    m.userData.op = op;
    return m;
  }

  /** ApexFx.Inst: a posable copy of a model – reset() to the rest pose each frame, then tag / rot / at / size / op. */
  function inst(K, model) {
    const groups = model.nodes.map((nd) => {
      const g = new K.Group();
      g.userData.rest = nd;
      g.userData.mats = [];
      for (const mi of nd.m) {
        const me = model.meshes[mi], mat = kindMat(K, me), mesh = new K.Mesh(geometry(K, meshQuads(me)), mat);
        mesh.frustumCulled = false;
        g.userData.mats.push(mat);
        g.add(mesh);
      }
      return g;
    });
    model.nodes.forEach((nd, i) => { if (nd.p >= 0) groups[nd.p].add(groups[i]); });
    const byTag = {};
    model.nodes.forEach((nd, i) => { if (nd.tag && !(nd.tag in byTag)) byTag[nd.tag] = groups[i]; });
    const I = {
      root: groups[0],
      tag: (t) => byTag[t] || null,
      ud: (g, k, def) => (g && g.userData.rest.ud && k in g.userData.rest.ud ? g.userData.rest.ud[k] : def),
      reset() {
        for (const g of groups) {
          const nd = g.userData.rest;
          g.position.set(...nd.pos); g.quaternion.set(...nd.q); g.scale.set(...nd.s);
          g.visible = Boolean(nd.vis);
          I.op(g, -1);
        }
      },
      rot(g, x, y, z) { if (g) g.rotation.set(x, y, z); },
      at(g, x, y, z) { if (g) g.position.set(x, y, z); },
      size(g, x, y, z) { if (g) g.scale.set(x, y, z); },
      op(g, v) { if (g) for (const m of g.userData.mats) m.opacity = v >= 0 ? v : m.userData.op; },
    };
    I.reset();
    return I;
  }

  const beat = (t) => Math.pow(Math.max(0, Math.cos(t * TAU * 1.87)), 5);
  const easeOutBack = (t) => 1 + 2.70158 * Math.pow(t - 1, 3) + 1.70158 * Math.pow(t - 1, 2);

  /** Rotation XYZ (three.js / JOML rotationXYZ: z first, then y, then x), scale, move. */
  function placeShape(out, quads, px, py, pz, rx, ry, rz, sc, col) {
    const cx = Math.cos(rx), sx = Math.sin(rx), cy = Math.cos(ry), sy = Math.sin(ry), cz = Math.cos(rz), sz = Math.sin(rz);
    for (const s of quads) {
      const p = [];
      for (let k = 0; k < 4; k++) {
        const x = s.p[k * 3] * sc, y = s.p[k * 3 + 1] * sc, z = s.p[k * 3 + 2] * sc;
        const x1 = x * cz - y * sz, y1 = x * sz + y * cz;
        const x2 = x1 * cy + z * sy, z2 = -x1 * sy + z * cy;
        const y3 = y1 * cx - z2 * sx, z3 = y1 * sx + z2 * cx;
        p.push(px + x2, py + y3, pz + z3);
      }
      out.push({ p, uv: s.uv, c: s.c.map((c) => (((((c >>> 24) * (col >>> 24)) / 255) << 24) | (((((c >> 16) & 255) * ((col >> 16) & 255)) / 255) << 16) | (((((c >> 8) & 255) * ((col >> 8) & 255)) / 255) << 8) | (((c & 255) * (col & 255)) / 255)) >>> 0), n: s.n });
    }
  }

  /** ApexFx.Particles: the bundle's particle shape falling / rising with flutter, landing on the floor (y 0). */
  function particles(K, parent, D) {
    const shape = (D.particle && D.particle.meshes) || [];
    const quads = shape.flatMap(meshQuads);
    const mesh = new K.Mesh(geometry(K, []), shape.length ? kindMat(K, { ...shape[0], tex: null }) : unlit(K, {}));
    mesh.frustumCulled = false;
    parent.add(mesh);
    const P = [];
    return {
      quads,
      spawn(x, y, z, vx, vy, vz, life, size, grav, flut, col, ground = NaN, drag = 0.8) {
        if (P.length >= 600) P.splice(Math.floor(Math.random() * P.length), 1);
        P.push({ x, y, z, vx, vy, vz, rx: rnd(0, 6.3), ry: rnd(0, 6.3), rz: rnd(0, 6.3), sx: rnd(-2.5, 2.5), sy: rnd(-2.5, 2.5), sz: rnd(-1.5, 1.5),
          life, max: life, size, grav, flut, drag, ph: rnd(0, 10), col: (col | 0xff000000) >>> 0, ground, land: false });
      },
      /** Moves them, then draws them (plus {@code extra(out)}: more shapes this frame, the aura's spiralling bits). */
      update(dt, t, extra) {
        for (let i = P.length - 1; i >= 0; i--) {
          const p = P[i];
          p.life -= dt;
          if (p.life <= 0) { P.splice(i, 1); continue; }
          if (p.land) continue;
          p.vy -= p.grav * dt;
          const dr = Math.max(0, 1 - p.drag * dt);
          p.vx *= dr; p.vy *= dr; p.vz *= dr;
          if (p.vy < -7) p.vy = -7;
          p.x += (p.vx + Math.sin(t * 2.1 + p.ph) * p.flut) * dt;
          p.y += p.vy * dt;
          p.z += (p.vz + Math.cos(t * 1.7 + p.ph * 1.3) * p.flut) * dt;
          p.rx += p.sx * dt; p.ry += p.sy * dt; p.rz += p.sz * dt;
          if (!Number.isNaN(p.ground) && p.y < p.ground + 0.12 && p.y > p.ground - 3) { p.y = p.ground + 0.12; p.land = true; p.rx = -Math.PI / 2; p.ry = 0; }
          if (p.y < -60) p.life = 0;
        }
        const q = [];
        for (const p of P) {
          const age = p.max - p.life, sc = p.size * Math.min(1, age / 0.25) * Math.min(1, p.life / 0.7);
          if (sc > 0.01) placeShape(q, quads, p.x, p.y, p.z, p.rx, p.ry, p.rz, sc, p.col);
        }
        if (extra) extra(q);
        mesh.geometry.dispose();
        mesh.geometry = geometry(K, q);
      },
    };
  }

  // the worn item's update, per family (ApexFx bandana / wings / kurumiAura / bakanoAura / updatePet)
  function bandanaUpd(I, fam, t) {
    for (let i = 0; i < 2; i++) I.rot(I.tag(`tails.${i}`), 0.25 + 0.12 * Math.sin(t * 2.2 + i), 0, (i === 1 ? 1 : -1) * (0.12 + 0.08 * Math.sin(t * 1.7 + i * 2)));
    if (fam === 'kurumi') {
      I.rot(I.tag('eye.0'), 0, 0, -Math.floor(t) * TAU / 12);
      I.rot(I.tag('eye.1'), 0, 0, -t * 0.15);
      for (let i = 0; i < 2; i++) {
        const s = i === 0 ? -1 : 1;
        for (let d = 1; ; d++) {
          const g = I.tag(`tail.${i}.${d}`);
          if (!g) break;
          I.rot(g, 0.06 * Math.sin(t * 1.9 - d * 0.7), 0, s * (0.04 + 0.05 * Math.sin(t * 1.4 - d * 0.6)));
        }
      }
    } else {
      const b = beat(t);
      for (let i = 0; i < 2; i++) I.size(I.tag(`led.${i}`), 1 + 0.4 * b, 1 + 0.4 * b, 1);
    }
  }

  function kurumiAuraUpd(I, t) {
    I.rot(I.tag('clock.min'), 0, 0, -t * 0.9);
    I.rot(I.tag('clock.hr'), 0, 0, -t * 0.08);
    I.rot(I.tag('clock'), -Math.PI / 2, 0, t * 0.08);
    const ring = I.tag('ring');
    if (ring) { ring.position.y = 1.5 + Math.sin(t * 1.4) * 1.2; I.op(ring, 0.55 + 0.3 * Math.sin(t * 3)); }
    for (let i = 0; ; i++) {
      const n = I.tag(`num.${i}`);
      if (!n) break;
      const a = I.ud(n, 'a', 0) - t * 0.5;
      I.at(n, Math.cos(a) * 11, I.ud(n, 'h', 6) + Math.sin(t * 1.6 + i) * 1.2, Math.sin(a) * 11);
      I.rot(n, 0, -a + Math.PI / 2, 0);
    }
    for (let i = 0; ; i++) {
      const s = I.tag(`smoke.${i}`);
      if (!s) break;
      const q = frac(t * I.ud(s, 'sp', 0.2) + I.ud(s, 'o', 0)), a = I.ud(s, 'a', 0) + q * 1.5, rr = I.ud(s, 'r', 10);
      I.at(s, Math.cos(a) * rr, q * 22, Math.sin(a) * rr);
      const sc = 1 + q * 3.5;
      I.size(s, sc, sc, sc);
      I.op(s, 0.45 * Math.sin(q * Math.PI));
    }
  }

  function bakanoAuraUpd(I, t) {
    const b = beat(t);
    for (let i = 0; ; i++) {
      const bar = I.tag(`bar.${i}`);
      if (!bar) break;
      bar.scale.y = Math.max(0.2, 1 + 0.8 * (2.2 + 2.2 * Math.sin(t * 6.1 + i * 1.9) + 1.6 * Math.sin(t * 9.7 - i * 0.7) + 4 * b * (0.5 + 0.5 * Math.sin(i * 2.3))));
    }
    const disc = I.tag('disc');
    I.rot(disc, -Math.PI / 2, 0, t * 0.25);
    if (disc) I.op(disc, 0.38 + 0.15 * b);
    for (let i = 0; ; i++) {
      const w = I.tag(`wave.${i}`);
      if (!w) break;
      const q = frac(t * 0.45 + I.ud(w, 'o', 0)), s = 1 + q * 2.4;
      I.size(w, s, s, s);
      w.position.y = 1 + q * 3;
      I.op(w, 0.75 * (1 - q));
    }
    for (let i = 0; ; i++) {
      const n = I.tag(`note.${i}`);
      if (!n) break;
      const a = I.ud(n, 'a', 0) + t * 0.7;
      I.at(n, Math.cos(a) * 9, I.ud(n, 'h', 10) + Math.sin(t * 2 + i) * 1.5, Math.sin(a) * 9);
      I.rot(n, 0, -a, Math.sin(t * 3 + i) * 0.25);
    }
  }

  /** The aura's sparks circling up (camera-facing dots) and the particle shapes spiralling around you (auraBits). */
  function auraBits(q, quads, sparks, D, t, R, U) {
    const sc0 = ((D.spark == null ? D.pcol[0] : D.spark) | 0xff000000) >>> 0;
    for (let i = 0; i < 70; i++) {
      const f = i / 70, a = t * (1.2 + f) + f * 40, hh = frac(t * 0.35 + f * 7.3), rr = 7 + 3 * Math.sin(f * 20 + t);
      sparks.card([Math.cos(a) * rr, hh * 34, Math.sin(a) * rr], R(0.8), U(0.8), sc0);
    }
    const cols = D.pcol.map((c) => (c | 0xff000000) >>> 0);
    for (let i = 0; i < 110; i++) {
      const life = 2.5 + 1.5 * h(i, 11), off = h(i, 12) * 40, age0 = t + off, cyc = Math.floor(age0 / life), age = age0 - cyc * life;
      const oa = h(i, cyc) * TAU, or = 6 + 3 * h(i, cyc + 7), oh = 3 * h(i, cyc + 13), ow = 1.4 + h(i, cyc + 17), orise = 5 + 3 * h(i, cyc + 19);
      const size = 0.8 + 0.5 * h(i, cyc + 23), sc = size * Math.min(1, age / 0.25) * Math.min(1, (life - age) / 0.7);
      if (sc <= 0.01) continue;
      const aa = oa + ow * age, rr = or + 0.6 * age;
      placeShape(q, quads, Math.cos(aa) * rr, oh + orise * age, Math.sin(aa) * rr, h(i, cyc + 29) * 6.3 + age * 2, h(i, cyc + 31) * 6.3 + age * 1.5, 0, sc, cols[Math.floor(h(i, cyc + 37) * cols.length) % cols.length]);
    }
  }

  // ------------------------------------------------------------------ the second anime page (Anime2Fx in the mod)
  /** The page frame's breathing for the real wings (abyss / tide / gale), the hip rapier's sway (ApexFx.wings). */
  function a2WingsUpd(I, fam, t) {
    for (let wi = 0; wi < 2; wi++) {
      const w = I.tag(`wings.${wi}`);
      if (!w) continue;
      const s = I.ud(w, 'side', wi === 0 ? 1 : -1);
      I.rot(w, -0.12, s * (0.5 + 0.07 * Math.sin(t * 1.5)), s * 0.06 * Math.sin(t * 1.5 + 0.8));
      for (let k = 0; ; k++) {
        const g = I.tag(`wings.${wi}.branches.${k}`);
        if (!g) break;
        const ph = I.ud(g, 'phase', k * 0.45);
        I.rot(g, 0.04 * Math.sin(t * 1.3 - ph), 0, s * 0.06 * Math.sin(t * 1.8 - ph));
      }
    }
    if (fam === 'lightning') I.rot(I.tag('hip'), -2.45, 0, 0.04 * Math.sin(t * 1.4));
  }

  /** Anime2Fx.bandanaTick (+ the generic tails): crown gem, diadem wings, the Sky Bow's ribbons. */
  function a2BandanaUpd(I, fam, key, t) {
    for (let i = 0; i < 2; i++) I.rot(I.tag(`tails.${i}`), 0.25 + 0.12 * Math.sin(t * 2.2 + i), 0, (i === 1 ? 1 : -1) * (0.12 + 0.08 * Math.sin(t * 1.7 + i * 2)));
    if (fam === 'abyss') { const s = 1 + 0.04 * Math.sin(t * 4); I.size(I.tag('gem'), s, s, s); }
    if (fam === 'tide') for (let i = 0; i < 2; i++) I.rot(I.tag(`dwing.${i}`), 0, (i ? -1 : 1) * 0.06 * Math.sin(t * 2.2), 0);
    if (key.endsWith('.himmel')) {
      for (let ci = 0; ci < 2; ci++) for (let k = 0; ; k++) {
        const sg = I.tag(`chain.${ci}.${k}`);
        if (!sg) break;
        I.rot(sg, (k ? 0.16 : 0.9) + 0.12 * Math.sin(t * 2.6 - k * 0.55 + ci), 0, (ci ? 1 : -1) * (k ? 0.05 : 0.25) + 0.06 * Math.sin(t * 1.9 - k * 0.5 + ci * 2));
      }
    }
  }

  /** Anime2Fx.aura: discs, rising rings, and each bundle's own parts. */
  function a2AuraUpd(I, fam, key, t) {
    for (let i = 0; ; i++) {
      const d = I.tag(`disc.${i}`);
      if (!d) break;
      I.rot(d, -Math.PI / 2, 0, t * I.ud(d, 'spd', 0.3));
      I.op(d, I.ud(d, 'op', 0.6) * (0.8 + 0.2 * Math.sin(t * 2.3 + I.ud(d, 'sz', 20))));
    }
    for (let i = 0; ; i++) {
      const m = I.tag(`ringh.${i}`);
      if (!m) break;
      const q = fam === 'tide' ? frac(t * 0.25 + i / 3) : frac(t * I.ud(m, 'spd', 1) * 0.25), s = 1 - (fam === 'tide' ? 0.3 : 0.25) * q;
      m.position.y = fam === 'tide' ? q * 30 : I.ud(m, 'h0', 0) + (I.ud(m, 'h1', 24) - I.ud(m, 'h0', 0)) * q;
      I.op(m, (fam === 'tide' ? 0.8 : 0.85) * Math.sin(q * Math.PI));
      I.size(m, s, s, s);
    }
    const each = (f) => { for (let i = 0; ; i++) { const m = I.tag(`p.${i}`); if (!m) break; f(m, i); } };
    if (fam === 'abyss') each((m, i) => { m.scale.y = Math.max(0.2, 0.7 + 0.4 * Math.sin(t * 11 + i * 1.9)); });
    else if (fam === 'tide') each((m) => {
      const q = frac(t * 0.2 + I.ud(m, 'o', 0)), a = I.ud(m, 'a', 0) + t * 0.6, s = 0.6 + q;
      I.at(m, Math.cos(a) * 9, q * 28, Math.sin(a) * 9); I.size(m, s, s, s); I.op(m, 0.5 * Math.sin(q * Math.PI));
    });
    else if (fam === 'gale') each((m, i) => {
      if (i < 3) { I.rot(m, 0, t * [2, -1.4, 2.6][i], 0); m.position.y = [5, 15, 25][i] + Math.sin(t * 1.2 + i) * 1.2; }
      else { const k = i - 3; I.rot(m, Math.PI / 2, 0, t * (2 + k) + k * 2); m.position.y = 4 + k * 9 + Math.sin(t + k) * 2; }
    });
    else if (fam === 'blade') each((m, i) => {
      const a = t * 0.9 + (i / 6) * TAU;
      I.at(m, Math.cos(a) * 10, 10 + Math.sin(t * 1.6 + i) * 3, Math.sin(a) * 10); I.rot(m, 0, -a, 0.4 * Math.sin(t + i));
    });
    else if (fam === 'lightning') each((m) => {
      const q = frac(t * 0.3 + I.ud(m, 'o', 0)), a = I.ud(m, 'a', 0) + t * 0.3;
      I.at(m, Math.cos(a) * 10, q * 30, Math.sin(a) * 10); I.op(m, 0.8 * Math.sin(q * Math.PI)); I.rot(m, 0, t * 3, 0);
    });
    else if (fam === 'sniper' && key.endsWith('.himmel')) each((m, i) => {
      const a = t * 0.8 + (i / 6) * TAU;
      I.at(m, Math.cos(a) * 11, 8 + i * 3 + Math.sin(t * 1.4 + i) * 1.5, Math.sin(a) * 11); I.rot(m, 0, -a + Math.PI, 0);
    });
    else if (fam === 'sniper') {
      const ch = I.tag('p.0');
      if (ch) {
        const a = t * 0.7, s = 1 + 0.15 * Math.sin(t * 5);
        I.at(ch, Math.cos(a) * 12, 14 + Math.sin(t * 1.3) * 4, Math.sin(a) * 12); I.rot(ch, 0, Math.atan2(-Math.cos(a), -Math.sin(a)), 0); I.size(ch, s, s, s);
      }
    } else if (fam === 'knight') each((m) => {
      const ua = I.ud(m, 'a', 0), q = frac(t * 0.25 + I.ud(m, 'o', 0)), a = ua + t * 0.9, rr = I.ud(m, 'r', 10);
      I.at(m, Math.cos(a) * rr, 2 + q * 26, Math.sin(a) * rr); I.rot(m, t * 2 + ua, t * 3, ua); I.op(m, 0.85 * Math.sin(q * Math.PI));
    });
    else if (fam === 'frost') each((m, i) => {
      const a = I.ud(m, 'a', 0) - t * 0.6;
      I.at(m, Math.cos(a) * 11, 6 + i * 2.4 + Math.sin(t * 1.5 + i) * 1.4, Math.sin(a) * 11); I.rot(m, 0, t * 2, 0);
    });
  }

  /** skinview3d's part groups for the armour's six body parts, and where the page's part pivot sits in them. */
  const A2_PARTS = { head: ['head', 0, 0], body: ['body', 0, 0], armR: ['rightArm', -1, 0], armL: ['leftArm', 1, 0], legR: ['rightLeg', -0.1, 0.1], legL: ['leftLeg', 0.1, 0.1] };

  /**
   * One anime item on the wardrobe's player. part: "bandanas" | "wings" | "companions" | "auras" | "capes" | "armors".
   * opts.left: the pet on the other side. opts.still: no time passing (icons), opts.at: the time to show.
   */
  function anime(K, viewer, item, d, part, opts) {
    const key = animeKey(item), fam = key.split('.')[0], a2 = A2.has(fam);
    const player = viewer.playerObject, V3 = player.position.constructor, skin = player.skin;
    const feetG = new K.Group();
    player.parent.add(feetG);
    d.parts.push(feetG);
    const zoom = { auras: 0.55, companions: 0.5, wings: 0.62 }[part];
    if (zoom) { d.zoom = viewer.zoom; viewer.zoom = Math.min(viewer.zoom, zoom); }
    const model = { bandanas: 'bandana', wings: 'wings', companions: 'pet', auras: 'aura', capes: 'cape', armors: 'armor.body' }[part];
    let I = null, D = null, P = null, sparks = null, last = 0, clockMin = 0, clockHr = 0;
    const side = (opts && opts.left ? 1 : -1);
    const pet = { mode: 'walk', timer: 0, next: 3 };
    const fairy = { pos: null, vel: new V3(), yaw: 0, mode: 'walk', timer: 0, next: 4 };
    const camQ = viewer.camera.quaternion.clone(), inv = feetG.quaternion.clone(), CR = new V3(), CU = new V3(), pt = new V3();
    const ready = animeData(key).then((data) => {
      if (viewer.__dress !== d || !data || !data[model]) return;
      D = data;
      if (part === 'armors') {
        // the armour slot: one model per body part, on skinview3d's part at the page's pivot (Anime2Fx.partBase)
        for (const [k, [grp, dx, dz]] of Object.entries(A2_PARTS)) {
          if (!D[`armor.${k}`] || !skin[grp]) continue;
          const J = inst(K, D[`armor.${k}`]), holder = new K.Group();
          holder.position.set(dx, 0, dz);
          skin[grp].add(holder);
          holder.add(J.root);
          d.parts.push(holder);
        }
        return;
      }
      I = inst(K, D[model]);
      if (part === 'capes') {
        // the cape's trims on skinview3d's cape (its hinge is the page's pivot; it is turned half around y), the cape
        // itself as long as the page's (coats are longer, the jacket shorter)
        const capeG = player.cape, mesh = capeG && capeG.cape;
        if (!capeG) return;
        const holder = new K.Group();
        holder.rotation.y = Math.PI;
        capeG.add(holder);
        holder.add(I.root);
        // the page's root sits at the pivot (0, 24, -2.05) – here the cape group's hinge already is that pivot
        I.root.position.set(0, 0, 0);
        d.parts.push(holder);
        const L = D.capeLen || 1;
        if (mesh && Math.abs(L - 1) > 0.01) {
          mesh.scale.y = L;
          mesh.position.y = -8 * L;
          d.cleanup.push(() => { mesh.scale.y = 1; mesh.position.y = -8; });
        }
        d.ticks.push(() => { holder.visible = capeG.visible; });
        return;
      }
      if (part === 'bandanas' || part === 'wings') {
        // bandana: the head's pivot is the neck (Bakano's headphones hang on the body, 6 above its centre);
        // wings: the page's root, the body group's centre is 18 above the feet
        const holder = new K.Group();
        const onBody = part === 'wings' || fam === 'bakano' || A2_NECK.has(fam);
        holder.position.set(0, part === 'wings' ? -18 : onBody ? 6 : 0, 0);
        (onBody ? skin.body : skin.head).add(holder);
        holder.add(I.root);
        d.parts.push(holder);
      } else feetG.add(I.root);
      P = particles(K, feetG, D);
      if (part === 'auras') sparks = batch(K, feetG, unlit(K, { map: texture(K, a2 ? 'a2_dot' : 'dot'), blending: ADDITIVE }));
    }).catch(() => {});
    const tick = (t) => {
      const dt = opts && opts.still ? 0 : last ? Math.min(0.05, t - last) : 0;
      last = t;
      const [fx, fy, fz] = feet(viewer, V3);
      feetG.position.set(fx, fy, fz);
      if (!I || part === 'capes') return;
      I.reset();
      const cols = D.pcol;
      const col = () => cols[Math.floor(Math.random() * cols.length)];
      let extra = null;
      if (a2 && part === 'bandanas') {
        a2BandanaUpd(I, fam, key, t);
        if (Math.random() < dt * 0.9) P.spawn(rnd(-4, 4), 30, rnd(-4, 4), 0, 0, 0, 4, 0.8, 2, 2.5, col(), 0);
      } else if (a2 && part === 'wings') {
        a2WingsUpd(I, fam, t);
        // the Ice Rose sword snows all the time (Anime2Fx.wingsFx); the others shed their bundle's bits now and then
        const g = fam === 'frost' ? I.tag('glow.0') : null;
        if (g && Math.random() < 0.08 * 60 * dt) {
          pt.set(0, rnd(2, 18), 0);
          g.localToWorld(pt); feetG.worldToLocal(pt);
          P.spawn(pt.x, pt.y, pt.z, 0, rnd(-1, 1), 0, rnd(0.8, 1.4), rnd(0.35, 0.6), 1, 1.5, Math.random() < 0.5 ? D.g1 : 0xffffff, 0, 1.2);
        }
      } else if (a2 && part === 'companions') {
        // the Blossom Fairy (Anime2Fx.fairy): flies beside you, a looping around you every 8–14 s
        if (!fairy.pos) fairy.pos = new V3(side * 12, 22, 3);
        if (fairy.mode !== 'trick' && t > fairy.next && !(opts && opts.still)) { fairy.mode = 'trick'; fairy.timer = 2; }
        const trick = fairy.mode === 'trick';
        let spin = 0, flip = 0;
        const target = new V3();
        if (trick) {
          fairy.timer -= dt;
          const k = clamp(1 - fairy.timer / 2), a = k * TAU * 1.5;
          target.set(Math.sin(a) * 11, 22 + Math.sin(k * Math.PI) * 12, Math.cos(a) * 11);
          spin = k * TAU * 2;
          flip = Math.sin(k * Math.PI) * TAU;
          if (Math.random() < dt * 60) P.spawn(fairy.pos.x, fairy.pos.y, fairy.pos.z, rnd(-2, 2), rnd(-2, 2), rnd(-2, 2), rnd(0.8, 1.6), rnd(0.3, 0.6), -0.5, 0.4, Math.random() < 0.5 ? 0xffbfe6ff : 0xffffffff);
          if (fairy.timer < 0) { fairy.mode = 'walk'; fairy.next = t + rnd(8, 14); }
        } else target.set(side * 12 + 1.5 * Math.sin(t * 0.7), 22 + 1.6 * Math.sin(t * 2.1), 3);
        if (opts && opts.at != null) { fairy.pos.copy(target); fairy.vel.set(0, 0, 0); }
        fairy.vel.addScaledVector(target.clone().sub(fairy.pos), dt * (trick ? 28 : 9));
        fairy.vel.multiplyScalar(Math.exp(-dt * (trick ? 6 : 3.6)));
        fairy.pos.addScaledVector(fairy.vel, dt);
        const hv = Math.hypot(fairy.vel.x, fairy.vel.z);
        const look = hv > 3 ? Math.atan2(fairy.vel.x, fairy.vel.z) : Math.atan2(-fairy.pos.x * 0.3, 30 - fairy.pos.z);
        fairy.yaw += wrap(look - fairy.yaw) * (1 - Math.exp(-dt * 5));
        I.at(I.root, fairy.pos.x, fairy.pos.y, fairy.pos.z);
        I.rot(I.root, 0, fairy.yaw + spin, 0);
        I.rot(I.tag('body'), Math.min(0.45, hv * 0.03) + flip, 0, Math.sin(t * 1.7) * 0.08);
        const fl = Math.sin(t * (trick ? 44 : 30));
        for (let i = 0; i < 4; i++) { const w = I.tag(`wings.${i}`); I.rot(w, 0.15, I.ud(w, 's', i < 2 ? 1 : -1) * (0.55 + 0.45 * fl), 0); }
        for (let i = 0; i < 2; i++) I.rot(I.tag(`arms.${i}`), -0.2 + 0.15 * Math.sin(t * 2 + i), 0, (i ? 1 : -1) * (0.35 + 0.15 * Math.sin(t * 2.6 + i)));
        I.rot(I.tag('head'), -0.08 + 0.06 * Math.sin(t * 1.3), Math.sin(t * 0.9) * 0.3, 0);
        I.rot(I.tag('hairB'), 0.15 + 0.06 * Math.sin(t * 3), 0, 0);
        // glitter falling off her
        if (Math.random() < dt * 9) P.spawn(fairy.pos.x + rnd(-1.5, 1.5), fairy.pos.y + rnd(1, 4), fairy.pos.z, 0, rnd(-1.5, 0.5), 0, rnd(0.8, 1.6), rnd(0.25, 0.45), 0.6, 0.6, Math.random() < 0.6 ? 0xffd2ecff : 0xffffffff);
      } else if (a2 && part === 'auras') {
        a2AuraUpd(I, fam, key, t);
        viewer.camera.getWorldQuaternion(camQ);
        feetG.parent.getWorldQuaternion(inv).invert();
        camQ.premultiply(inv);
        CR.set(1, 0, 0).applyQuaternion(camQ);
        CU.set(0, 1, 0).applyQuaternion(camQ);
        const R = (s) => [CR.x * s, CR.y * s, CR.z * s], U = (s) => [CU.x * s, CU.y * s, CU.z * s];
        extra = (q) => auraBits(q, P.quads, sparks, D, t, R, U);
      } else if (part === 'bandanas') {
        bandanaUpd(I, fam, t);
        // a petal / gear now and then, falling from above the head
        if (Math.random() < dt * 0.9) P.spawn(rnd(-4, 4), 30, rnd(-4, 4), 0, 0, 0, 4, 0.8, 2, 2.5, col(), 0);
      } else if (part === 'wings') {
        // Kurumi's back clock: its hands run (the mod races them backwards during a wing beat – you stand still here)
        clockMin = (clockMin + dt * 0.35) % (TAU * 1000);
        clockHr = (clockHr + dt * 0.03) % (TAU * 1000);
        if (opts && opts.at != null) { clockMin = 0.35 * opts.at; clockHr = 0.03 * opts.at + 1.2; }
        I.rot(I.tag('clock.min'), 0, 0, -clockMin);
        I.rot(I.tag('clock.hr'), 0, 0, -clockHr);
        I.rot(I.tag('clock'), 0, 0, Math.sin(t * 0.6) * 0.03);
      } else if (part === 'auras') {
        if (fam === 'kurumi') kurumiAuraUpd(I, t); else bakanoAuraUpd(I, t);
        viewer.camera.getWorldQuaternion(camQ);
        feetG.parent.getWorldQuaternion(inv).invert();
        camQ.premultiply(inv);
        CR.set(1, 0, 0).applyQuaternion(camQ);
        CU.set(0, 1, 0).applyQuaternion(camQ);
        const R = (s) => [CR.x * s, CR.y * s, CR.z * s], U = (s) => [CU.x * s, CU.y * s, CU.z * s];
        extra = (q) => auraBits(q, P.quads, sparks, D, t, R, U);
      } else {
        // the pet stands beside you on the floor, turned toward you a little; every 8–14 s it does its trick
        const cat = fam === 'kurumi';
        let k = -1, hop = 0, spin = 0;
        if (pet.mode !== 'trick' && t > pet.next) { pet.mode = 'trick'; pet.timer = 2.0; }
        if (pet.mode === 'trick') {
          pet.timer -= dt;
          k = 2.0 - pet.timer;
          if (pet.timer < 0) { pet.mode = 'walk'; pet.next = t + rnd(8, 14); }
        }
        if (opts && opts.at != null) k = -1;
        const px = side * 15, pz = 4, yaw = -side * 0.55;
        const body = I.tag('body');
        if (cat) {
          let ck = 0, sit = 0;
          if (k >= 0) {
            sit = smooth(0, 0.25, k) * (1 - smooth(1.0, 1.15, k));
            ck = easeOutBack(smooth(0.1, 0.5, k)) * (1 - smooth(1.6, 1.9, k));
            if (k > 1.1 && k < 1.75) { hop = Math.sin((k - 1.1) / 0.65 * Math.PI) * 5; spin = smooth(1.1, 1.75, k) * TAU; }
          }
          const clock = I.tag('clock');
          if (clock) { clock.visible = ck > 0.01; const cs = Math.max(0.001, ck); I.size(clock, cs, cs, cs); }
          I.rot(I.tag('clock.min'), 0, 0, -t * 6);
          I.rot(I.tag('clock.hr'), 0, 0, -t * 0.8);
          I.at(I.root, px, hop, pz);
          I.rot(I.root, 0, yaw + spin, 0);
          I.rot(body, -0.45 * sit, 0, 0);
          I.at(body, 0, 0, -1.2 * sit);
          for (let i = 0; i < 4; i++) I.rot(I.tag(`legs.${i}`), i > 1 ? -0.9 * sit : 0, 0, 0);
          I.rot(I.tag('head'), sit * 0.45 + 0.08 * Math.sin(t * 0.9), 0.35 * Math.sin(t * 0.6), 0.1 * Math.sin(t * 1.3));
          for (let i = 0; ; i++) {
            const s = I.tag(`tail.${i}`);
            if (!s) break;
            I.rot(s, i === 0 ? -0.7 : -0.12, 0, Math.sin(t * 2.4 - i * 0.6) * 0.22);
          }
          I.size(I.tag('eyes'), 1, frac(t * 0.4) < 0.04 ? 0.15 : 1, 1);
          I.rot(I.tag('eh'), 0, 0, -t * 2);
        } else {
          let shake = 0, armUp = 0, tab = 0, fountain = false;
          if (k >= 0) {
            shake = k < 0.9 ? Math.sin(k * 45) * 0.22 * smooth(0, 0.2, k) : 0;
            armUp = smooth(0.85, 1.0, k) * (1 - smooth(1.7, 2.0, k));
            tab = -1.3 * smooth(0.85, 0.95, k) * (1 - smooth(1.7, 2.0, k));
            if (k > 0.9 && k < 1.7) { hop = Math.sin((k - 0.9) / 0.8 * Math.PI) * 6; spin = smooth(0.9, 1.7, k) * TAU; fountain = true; }
          }
          I.rot(I.tag('tab'), tab, 0, 0);
          I.at(I.root, px, hop, pz);
          I.rot(I.root, 0, yaw + spin, 0);
          I.rot(body, 0, 0, Math.sin(t * 2) * 0.03 + shake);
          for (let i = 0; i < 2; i++) { const s = i === 1 ? 1 : -1; I.rot(I.tag(`arms.${i}`), 0, 0, s * (0.18 + 0.1 * Math.sin(t * 3 + i) + 2.4 * armUp)); }
          I.size(I.tag('eyes'), 1, frac(t * 0.55) < 0.05 ? 0.15 : 1, 1);
          I.rot(I.tag('hp'), 0, 0, Math.sin(t * TAU * 0.935) * 0.05);
          const b = beat(t);
          for (let i = 0; i < 2; i++) I.size(I.tag(`hp.led.${i}`), 1, 1 + 0.4 * b, 1 + 0.4 * b);
          I.root.updateMatrix();
          // the can's fizz: bubbles out of the top during the trick, a little steam all the time
          if (fountain && Math.random() < dt * 90) {
            pt.set(0, 11.4, 0).applyMatrix4(I.root.matrix);
            P.spawn(pt.x, pt.y, pt.z, rnd(-3, 3), rnd(10, 18), rnd(-3, 3), rnd(0.9, 1.5), rnd(0.5, 0.9), 16, 0.4, Math.random() < 0.5 ? 0xfff4ffe6 : 0xffffffff);
          }
          if (Math.random() < dt * 1.5) {
            pt.set(rnd(-1, 1), 11.6, rnd(-1, 1)).applyMatrix4(I.root.matrix);
            P.spawn(pt.x, pt.y, pt.z, 0, rnd(1, 2.5), 0, rnd(1, 2), rnd(0.5, 0.8), -0.6, 0.8, col());
          }
        }
      }
      P.update(dt, t, extra);
      if (sparks) sparks.flush();
    };
    d.ticks.push(tick);
    return ready;
  }

  window.Apex3D = { pet, smoke, anime, animeKey };
})();
