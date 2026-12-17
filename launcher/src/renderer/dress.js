/* Slime Client – puts a cosmetic onto the 3D skin in a skinview3d viewer (wardrobe, buy dialog).
   window.dress(viewer, type, item) shows the item on the player; dress(viewer, null) takes it off again.
   Capes use skinview3d's own cape; wings, shields, bandanas (and the halo / fire crown) and pets are built
   here from simple boxes. skinview3d does not export three.js, so the classes are taken from the meshes
   it already made. */
(function () {
  const NEAREST = 1003, DOUBLE_SIDE = 2, FRAME_MS = 110;
  let K = null;
  const dressed = new Set();

  function classes(viewer) {
    if (K) return K;
    const mesh = viewer.playerObject.skin.head.innerLayer;
    K = {
      Mesh: mesh.constructor,
      Box: mesh.geometry.constructor,
      Mat: mesh.material.constructor,
      Group: Object.getPrototypeOf(viewer.playerObject.skin.head.constructor),
      Tex: mesh.material.map.constructor,
      attr: mesh.geometry.attributes.position.constructor,
    };
    return K;
  }

  const loadImg = (src) => new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = rej; i.src = src; });

  /** A texture showing region (sx, sy, sw, sh) of the item's images; animated items keep swapping frames. */
  function regionTexture(item, sx, sy, sw, sh, anims) {
    const c = document.createElement('canvas');
    c.width = sw; c.height = sh;
    const g = c.getContext('2d');
    g.imageSmoothingEnabled = false;
    const tex = new K.Tex(c);
    tex.magFilter = NEAREST; tex.minFilter = NEAREST; tex.colorSpace = 'srgb';
    const srcs = item.images && item.images.length ? item.images : [item.image];
    Promise.all(srcs.map(loadImg)).then((frames) => {
      const draw = (img) => { g.clearRect(0, 0, sw, sh); g.drawImage(img, sx, sy, sw, sh, 0, 0, sw, sh); tex.needsUpdate = true; };
      draw(frames[0]);
      let shown = 0;
      if (frames.length > 1) anims.push(() => {
        const k = Math.floor(Date.now() / FRAME_MS) % frames.length;
        if (k !== shown) { shown = k; draw(frames[k]); }
      });
    }).catch(() => {});
    return tex;
  }

  function material(tex, glow, extra = {}) {
    const m = new K.Mat({ map: tex, transparent: true, alphaTest: 0.06, side: DOUBLE_SIDE, ...extra });
    if (glow && m.emissive) { m.emissive.setHex(0xffffff); m.emissiveMap = tex; m.emissiveIntensity = 0.85; }
    return m;
  }

  const plane = (w, h, mat) => new K.Mesh(new K.Box(w, h, 0.02), mat);

  /**
   * skinview3d's layout (skinview3d/libs/model.js), in model pixels with y up and the face toward +z – the
   * mirror of Minecraft's model space, where the face looks toward -z:
   *   head group at the neck, head 0..8 high; body group 6 below the neck (body -6..6), back at z -2 (outer layer -2.25);
   *   left arm group at (5, -2), the arm hangs from x 1, y -4 (shoulder 2, hand -10).
   */
  const A = { bodyTop: 6, back: -2.25, headTop: 8, hatHalf: 4.5, handY: -9, armX: 1 };

  /**
   * The Fallen Angel / Phoenix pack (packfx.js, 1:1 from the cosmetics preview). Its page space is skinview3d's,
   * with the feet at 0 and the neck at 24: the body group's origin is 18 above the feet, the head group sits at the neck,
   * the left arm group 2 below the shoulder top with the arm 1 px further out.
   */
  function packPart(viewer, item, d, part) {
    const skin = viewer.playerObject.skin, P = window.PackFx;
    const fx = part === 'wings' ? P.wings(K, item.set, item.image) : part === 'halo' ? P.halo(K, item.set, item.image) : P.shield(K, item.set, item.image);
    if (part === 'wings') {
      fx.group.position.y = -18;
      skin.body.add(fx.group);
      d.zoom = viewer.zoom;
      viewer.zoom = Math.min(viewer.zoom, 0.58);
    } else if (part === 'halo') {
      skin.head.add(fx.group);
    } else {
      const hold = new K.Group();
      hold.position.set(0.6 + A.armX, -9.5, 3.2);
      hold.rotation.set(0.22, -0.12, 0);
      hold.add(fx.group);
      skin.leftArm.add(hold);
      d.parts.push(hold);
    }
    if (part !== 'shield') d.parts.push(fx.group);
    d.ticks.push((t) => fx.tick(t, 0));
  }

  /**
   * The second preview page's sets (packs2.js, the mod's IcePack / KnightPack / RavenPet): quads rebuilt every frame in
   * the page's space – on the body (ice dragon wings with the tail and snow, the knight's sword), the head (horns, helm),
   * the left arm (dragon-scale shield) or at the feet (the raven circling and landing on the shoulder, the war horse).
   */
  function set2Part(viewer, item, d, part) {
    const P = window.Packs2, player = viewer.playerObject, skin = player.skin, V3 = player.position.constructor;
    const mk = P.mesh(K, item.atlas || item.image);
    d.parts.push(mk.group);
    let last = 0, frame = 0;
    const cam = new V3();
    /** A matrix at (x, y, z) in the group's space facing the camera (snowflakes). */
    const faceCam = (x, y, z) => {
      const dx = cam.x - x, dy = cam.y - y, dz = cam.z - z;
      return new P.M().t(x, y, z).ry(Math.atan2(dx, dz)).rx(-Math.atan2(dy, Math.hypot(dx, dz)));
    };
    let build;
    if (part === 'icewings') {
      const st = P.Ice.state(), idle = new P.WingIdle();
      mk.group.position.y = -18;
      skin.body.add(mk.group);
      d.zoom = viewer.zoom;
      viewer.zoom = Math.min(viewer.zoom, 0.56);
      build = (t, dt) => {
        st.dt = dt;
        const wo = idle.step(t, dt, 0, true), q = [], o = new P.Shapes.Out(q);
        P.Ice.wings(st, o, new P.M(), t, 0, 0, 1, wo);
        P.Ice.tail(st, o, new P.M(), t, 0, 0, 1);
        return q.concat(P.Ice.snow(st, dt, 0, wo.burst, faceCam));
      };
    } else if (part === 'sword') {
      mk.group.position.y = -18;
      skin.body.add(mk.group);
      // the sword lies on the cape and swings with it (skinview3d tilts its cape away from the back)
      build = (t) => {
        const q = [], cape = Boolean(player.cape && player.cape.visible);
        P.Knight.sword(new P.Shapes.Out(q), new P.M(), t, 0, 0, cape, cape ? player.cape.rotation.x : undefined);
        return q;
      };
    } else if (part === 'horns' || part === 'helm') {
      skin.head.add(mk.group);
      build = (t) => { const q = [], o = new P.Shapes.Out(q); if (part === 'horns') P.Ice.horns(o, new P.M()); else P.Knight.helm(o, new P.M(), t, 0, 0); return q; };
    } else if (part === 'iceshield') {
      const hold = new K.Group();
      hold.position.set(0.6 + A.armX, -9.5, 3.2);
      hold.rotation.set(0.22, -0.12, 0);
      hold.add(mk.group);
      skin.leftArm.add(hold);
      d.parts.push(hold);
      build = (t) => P.Ice.shield(t, new P.M());
    } else {
      // at the feet, in the player's own space (the wardrobe turns the camera, not the player)
      player.updateMatrixWorld(true);
      const foot = player.parent.worldToLocal(skin.leftLeg.localToWorld(new V3(0, -12, 0)));
      mk.group.position.set(player.position.x, foot.y, player.position.z);
      player.parent.add(mk.group);
      d.zoom = viewer.zoom;
      viewer.zoom = Math.min(viewer.zoom, part === 'raven' ? 0.42 : 0.5);
      if (part === 'raven') {
        // the launcher has no kills: the soul harvest plays every 18 s
        const st = P.Raven.state();
        let next = 6;
        build = (t, dt) => {
          const kill = t > next;
          if (kill) next = t + 18;
          P.Raven.update(st, t, dt, 0, kill, 1);
          return P.Raven.quads(st, t);
        };
      } else {
        build = (t) => {
          const q = [], amp = 0.15 + 0.1 * Math.sin(t * 0.37);
          P.Knight.horse(new P.Shapes.Out(q), new P.M().t(13 + Math.sin(t * 0.23) * 1.6, 0, -6 + Math.sin(t * 0.37) * 1.4).ry(0.22 * Math.sin(t * 0.23 + 1.0)), t, t * 2.2, amp, 1);
          return q;
        };
      }
    }
    const tick = (t) => {
      const dt = last ? Math.min(0.05, t - last) : 0;
      last = t;
      if (viewer.camera) { mk.group.updateMatrixWorld(true); viewer.camera.getWorldPosition(cam); mk.group.worldToLocal(cam); }
      // the static parts only need building once
      if ((part === 'horns') && frame++ > 0) return;
      mk.set(build(t, dt));
    };
    tick(performance.now() / 1000);
    d.ticks.push(tick);
  }

  /**
   * Aura: glowing sparks and ribbons of light (aurafx.js, the same effect as in game), drawn additively on a 2D
   * overlay projected through the viewer's camera. Light behind the player is dimmed, so the body stays in front.
   */
  function auraPart(viewer, item, d) {
    // Shinigami: the mod's smoke aura (apex3d.js)
    if (item.id === 'shadowsmoke' && window.Apex3D) return window.Apex3D.smoke(K, viewer, item, d);
    // Time Control / Miku Bakano: the mod's aura models (apex3d.js)
    if (window.Apex3D && window.Apex3D.animeKey(item)) return window.Apex3D.anime(K, viewer, item, d, 'auras');
    const canvas = viewer.canvas || viewer.renderer.domElement;
    const host = canvas.parentElement;
    if (getComputedStyle(host).position === 'static') host.style.position = 'relative';
    const layer = document.createElement('canvas');
    layer.className = 'aura-overlay';
    layer.style.cssText = 'position:absolute;pointer-events:none;mix-blend-mode:screen;z-index:2';
    host.append(layer);
    d.cleanup.push(() => layer.remove());
    d.zoom = viewer.zoom;
    viewer.zoom = Math.min(viewer.zoom, 0.62);
    const player = viewer.playerObject, V3 = player.position.constructor;
    const anchor = new K.Group();
    player.parent.add(anchor);
    d.parts.push(anchor);
    const v = new V3(), camPos = new V3(), mid = new V3();
    d.ticks.push((t) => {
      const W = canvas.clientWidth, H = canvas.clientHeight, dpr = window.devicePixelRatio || 1;
      if (layer.width !== Math.round(W * dpr) || layer.height !== Math.round(H * dpr)) { layer.width = Math.round(W * dpr); layer.height = Math.round(H * dpr); }
      layer.style.left = `${canvas.offsetLeft}px`; layer.style.top = `${canvas.offsetTop}px`;
      layer.style.width = `${W}px`; layer.style.height = `${H}px`;
      const g = layer.getContext('2d');
      g.clearRect(0, 0, layer.width, layer.height);
      if (!window.AuraFx) return;
      // the feet: the bottom of a leg (skinview3d's leg groups hang 12 px from the hip); one block = 16 model pixels
      player.updateMatrixWorld(true);
      const foot = player.parent.worldToLocal(player.skin.leftLeg.localToWorld(new V3(0, -12, 0)));
      anchor.position.set(player.position.x, foot.y, player.position.z);
      anchor.scale.setScalar(16);
      anchor.updateMatrixWorld(true);
      const cam = viewer.camera;
      cam.getWorldPosition(camPos);
      anchor.localToWorld(mid.set(0, 0.9, 0));
      const midDist = mid.distanceTo(camPos);
      const project = (x, y, z) => {
        v.set(x, y, z);
        anchor.localToWorld(v);
        const dist = v.distanceTo(camPos);
        v.project(cam);
        return [((v.x + 1) / 2) * W * dpr, ((1 - v.y) / 2) * H * dpr, dist - midDist];
      };
      const [, y0] = project(0, 0, 0), [, y1] = project(0, 1, 0);
      window.AuraFx.draw(g, item.kind, t, 7, project, Math.abs(y0 - y1), (depth) => (depth > 0.15 ? 0.4 : 1));
    });
  }

  function wings(viewer, item, d) {
    if (item.kind === 'angelkit') return packPart(viewer, item, d, 'wings');
    // Kurumi's back clock: the mod's model (apex3d.js)
    if (window.Apex3D && window.Apex3D.animeKey(item)) return window.Apex3D.anime(K, viewer, item, d, 'wings');
    if (item.set === 'ice' || item.set === 'knight') return set2Part(viewer, item, d, item.set === 'ice' ? 'icewings' : 'sword');
    const sc = item.scale || 1, glow = !!item.glow;
    const tex = regionTexture(item, 0, 0, 128, 128, d.anims), mat = material(tex, glow);
    // spread wings are much wider than the player: zoom out a little so the tips stay in the frame
    d.zoom = viewer.zoom;
    viewer.zoom = Math.min(viewer.zoom, item.kind === 'devil' ? 0.6 : 0.68 + (1 - sc) * 0.2);
    mat.vertexColors = true;
    // the same pairs as the mod's CosmeticFeatureRenderer.wingPair: scale, root drop (px), roll, flap lag, extra spread
    const pairs = item.kind === 'devil'
      ? [{ k: 1.12, rootY: 0, roll: -16, lag: 0, spread: 0 }, { k: 0.74, rootY: 5.5, roll: 30, lag: 0.9, spread: 10 }]
      : [{ k: 1, rootY: 0, roll: -8, lag: 0, spread: 0 }];
    const body = viewer.playerObject.skin.body;
    const cape = () => Boolean(viewer.playerObject.cape && viewer.playerObject.cape.visible);
    for (const p of pairs) {
      const s = sc * p.k, w = 22 * s, wi = w * WING_ELBOW, wo = w - wi, top = -9 * s, bottom = 11 * s;
      const billow = 1.6 * s, thick = 1.2 * s;
      for (const side of [-1, 1]) {
        // Minecraft's body space (y down from the neck, the back toward +z) is skinview3d's turned half around x:
        // (x, y, z) -> (x, 6 - y, -z) in the body group, and every turn about y or z changes sign.
        const pivot = new K.Group(), roll = new K.Group(), elbow = new K.Group();
        pivot.add(roll);
        roll.rotation.z = -side * p.roll * Math.PI / 180;
        roll.add(new K.Mesh(wingGeometry(side, wi, top, bottom, 0, WING_ELBOW, billow, thick, item.sheer), mat));
        elbow.position.x = side * wi;
        roll.add(elbow);
        elbow.add(new K.Mesh(wingGeometry(side, wo, top, bottom, WING_ELBOW, 1, billow * 1.3, thick, item.sheer), mat));
        body.add(pivot);
        d.parts.push(pivot);
        d.ticks.push((t) => {
          // standing still in the wardrobe: the mod's resting flap (1.7 rad/s, 6°, spread 14°, tips tucked 26°)
          const phase = t * 1.7, amp = 6, flap = Math.sin(phase - p.lag) * amp;
          const tip = 26 + Math.sin(phase - p.lag - 0.9) * amp * 0.55;
          const rootZ = (cape() ? 3.4 : 2.2) + thick / 2;
          // 6 px lower than the mod's hinge: in the wardrobe's camera they otherwise sat too high on the back
          pivot.position.set(side * 1.2, 6 - (8.5 + p.rootY * sc), -rootZ);
          pivot.rotation.y = side * (14 + p.spread + flap) * Math.PI / 180;
          elbow.rotation.y = side * tip * Math.PI / 180;
        });
      }
    }
  }

  /** Texture split between the inner and outer wing part (the generator's and the mod's ELBOW). */
  const WING_ELBOW = 0.42, WING_LAYERS = 22, WING_RIM = 0x3c / 255;

  /**
   * One wing part as the mod builds it (WingModel.part): a curved membrane anchored at the root, the hinge and
   * the top bone that bulges backwards, given real thickness by a dense stack of sheets – the outer two in full
   * colour, the ones between in one dark rim tone. Built in Minecraft's model space, mapped to skinview3d's.
   */
  function wingGeometry(side, len, top, bottom, u0, u1, billow, thick, sheer) {
    const NX = 5, NY = 6, h = bottom - top, layers = sheer ? 1 : WING_LAYERS;
    const pos = [], nrm = [], uv = [], col = [];
    const zAt = (a, b) => billow * Math.sin(Math.PI * a) * Math.sin(Math.PI * 0.5 * b);
    const nAt = (a, b) => {
      const sa = Math.sin(Math.PI * a), sb = Math.sin(Math.PI * 0.5 * b);
      const x = -(billow * Math.PI * Math.cos(Math.PI * a) * sb) / (side * len), y = -(billow * sa * Math.PI * 0.5 * Math.cos(Math.PI * 0.5 * b)) / h;
      const n = Math.hypot(x, y, 1);
      return [x / n, y / n, 1 / n];
    };
    for (let l = 0; l < layers; l++) {
      const off = layers === 1 ? 0 : (l / (layers - 1) - 0.5) * thick, facing = l === 0 && layers > 1 ? -1 : 1;
      const c = l === 0 || l === layers - 1 ? 1 : WING_RIM;
      for (let j = 0; j < NY; j++) for (let i = 0; i < NX; i++) {
        const corners = [[i, j], [i + 1, j], [i + 1, j + 1], [i, j + 1]].map(([ci, cj]) => {
          const a = ci / NX, b = cj / NY, n = nAt(a, b);
          // Minecraft (x, y, z) -> skinview3d (x, 6 - y, -z); normals (x, -y, -z)
          return { p: [side * len * a, 6 - (top + h * b), -(zAt(a, b) + off)], n: [facing * n[0], -facing * n[1], -facing * n[2]], uv: [u0 + (u1 - u0) * a, 1 - b] };
        });
        for (const k of [0, 1, 2, 0, 2, 3]) {
          pos.push(...corners[k].p); nrm.push(...corners[k].n); uv.push(...corners[k].uv); col.push(c, c, c);
        }
      }
    }
    const G = Object.getPrototypeOf(K.Box), g = new G();
    g.setAttribute('position', new K.attr(new Float32Array(pos), 3));
    g.setAttribute('normal', new K.attr(new Float32Array(nrm), 3));
    g.setAttribute('uv', new K.attr(new Float32Array(uv), 2));
    g.setAttribute('color', new K.attr(new Float32Array(col), 3));
    return g;
  }

  function shield(viewer, item, d) {
    if (item.kind === 'feather') return packPart(viewer, item, d, 'shield');
    if (item.set === 'ice') return set2Part(viewer, item, d, 'iceshield');
    // 2.20.1: a real shield, like the dragon scale one – a board with thickness, its own back and the grip the hand
    // holds, not a flat picture. The textures use Minecraft's shield layout at 4x: board 12×22×1 at (0,0), grip 2×6×6 at (26,0).
    const R = (x, y, w, h) => regionTexture(item, x, y, w, h, d.anims);
    const box = (w, h, dep, faces) => new K.Mesh(new K.Box(w, h, dep), faces);
    const m = new K.Group();
    const T = 1.2; // board thickness
    let w, h, gripFaces;
    const wood = new K.Mat({ color: 0x5b3a22 });
    if (item.kind === 'blackhole' || item.kind === 'wheel' || item.kind === 'knightshield' || item.kind === 'shaped') {
      // shaped art: the outline cut out of the picture, stacked through the board's thickness so the edge is solid
      let front, back;
      if (item.kind === 'knightshield') { w = h = 19; front = R(0, 0, 128, 128); }
      else if (item.kind === 'shaped') { w = 16; h = 24; front = R(176, 112, 64, 96); back = R(64, 96, 64, 96); }
      else { w = h = item.kind === 'wheel' ? 19 : 18; front = R(0, 64, 128, 128); }
      const glow = item.kind === 'blackhole';
      const layers = 16;
      for (let i = 0; i < layers; i++) {
        const k = i / (layers - 1), z = -T / 2 + k * T;
        const mat = i === layers - 1 ? material(front, glow)
          : i === 0 ? material(back || front, false, back ? {} : { color: 0x3a3440 })
          : material(front, false, { color: 0x4a4250 });
        const p = plane(w, h, mat);
        p.position.z = z;
        m.add(p);
      }
      gripFaces = item.kind === 'knightshield' ? wood : null;
    } else {
      w = 12; h = 22;
      // the plain shield board: front, back and all four edges from the texture
      const board = box(w, h, T, [R(52, 4, 4, 88), R(0, 4, 4, 88), R(4, 0, 48, 4), R(52, 0, 48, 4), R(4, 4, 48, 88), R(56, 4, 48, 88)]
        .map((t, i) => (i === 4 ? material(t, false) : new K.Mat({ map: t }))));
      m.add(board);
    }
    if (!gripFaces) gripFaces = [R(136, 24, 24, 24), R(104, 24, 24, 24), R(128, 0, 8, 24), R(136, 0, 8, 24), R(128, 24, 8, 24), R(160, 24, 8, 24)].map((t) => new K.Mat({ map: t }));
    // the grip behind the board, where the hand closes around it
    const grip = box(2, 6, 6, gripFaces);
    grip.position.z = -T / 2 - 3;
    m.add(grip);
    // 2.20: held like a real shield in third person – in front of the hand, the face forward (turned a little out),
    // the top near the shoulder and the inner edge reaching over the body; it swings with the arm
    const hold = new K.Group();
    hold.position.set(A.armX - 1.2, A.handY + 3.6, 4.4);
    hold.rotation.set(0.06, 0.28, 0);
    m.scale.setScalar(0.62);
    hold.add(m);
    viewer.playerObject.skin.leftArm.add(hold);
    d.parts.push(hold);
  }

  function bandana(viewer, item, d) {
    if (item.kind === 'angelhalo') return packPart(viewer, item, d, 'halo');
    // Kurumi's headdress / Bakano's headphones: the mod's models (apex3d.js)
    if (window.Apex3D && window.Apex3D.animeKey(item)) return window.Apex3D.anime(K, viewer, item, d, 'bandanas');
    if (item.set === 'ice' || item.set === 'knight') return set2Part(viewer, item, d, item.set === 'ice' ? 'horns' : 'helm');
    const head = viewer.playerObject.skin.head;
    if (item.kind === 'chip') {
      // the poker chip floating above the head: a thick coin, turning and tilting
      const faceTex = regionTexture(item, 0, 16, 32, 32, d.anims), edgeTex = regionTexture(item, 0, 0, 128, 8, d.anims);
      const face = material(faceTex, true), edge = material(edgeTex, false);
      const chip = new K.Mesh(new K.Box(6.8, 6.8, 1.1), [edge, edge, edge, edge, face, face]);
      head.add(chip);
      d.parts.push(chip);
      d.ticks.push((t) => { chip.position.set(0, A.headTop + 4.4 + Math.sin(t * 1.8) * 0.45, 0); chip.rotation.set(0.5 + 0.12 * Math.sin(t * 0.9), t * 1.4, 0); });
      return;
    }
    if (item.kind === 'halo') {
      const ring = new K.Group();
      const mat = new K.Mat({ color: 0xffd65a, emissive: 0xffc23d, emissiveIntensity: 0.9, metalness: 0.3, roughness: 0.4 });
      for (let i = 0; i < 28; i++) {
        const a = (i / 28) * Math.PI * 2, seg = new K.Mesh(new K.Box(1.2, 0.8, 0.9), mat);
        seg.position.set(Math.cos(a) * 4.4, 0, Math.sin(a) * 4.4);
        seg.rotation.y = -a;
        ring.add(seg);
      }
      ring.position.set(0, A.headTop + 2.6, 0);
      head.add(ring);
      d.parts.push(ring);
      d.ticks.push((t) => { ring.position.y = A.headTop + 2.6 + Math.sin(t * 1.8) * 0.4; ring.rotation.set(Math.sin(t * 0.9) * 0.12, t * 0.5, Math.cos(t * 0.7) * 0.1); });
      return;
    }
    if (item.kind === 'hat' || item.kind === 'hathorns') {
      // Apex Pass head pieces (HeadFx.java): a hat-layer box in the skin's 64×64 layout (drawn at 2× in a 128 texture),
      // the demon horns as ridged voxel curves out of the lower free cells
      const r = (x, y) => material(regionTexture(item, x, y, 16, 16, d.anims), true);
      const none = new K.Mat({ transparent: true, opacity: 0 });
      const hat = new K.Mesh(new K.Box(9.6, 9.6, 9.6), [r(96, 16), r(64, 16), r(80, 0), none, r(80, 16), r(112, 16)]);
      hat.position.set(0, A.headTop - 4, 0);
      head.add(hat);
      d.parts.push(hat);
      if (item.kind === 'hathorns') {
        const horn = r(0, 112), ridge = r(16, 112), tip = r(32, 112), ember = r(48, 112);
        const base = A.headTop - 8, horns = new K.Group(), embers = [];
        for (const s of [-1, 1]) {
          const n = 9;
          for (let i = 0; i < n; i++) {
            const k = i / (n - 1), w = 2.3 - 1.6 * k;
            const c = new K.Mesh(new K.Box(w, w, w), k > 0.82 ? tip : i % 2 ? ridge : horn);
            c.position.set(s * (2.6 + 2.2 * k + 1.6 * k * k), base + 8.4 + 6.2 * k - 1.4 * k * k * k, -(-1.2 + 0.8 * k + 2.6 * k * k));
            horns.add(c);
          }
          for (let e = 0; e < 3; e++) { const m = new K.Mesh(new K.Box(0.5, 0.5, 0.5), ember); horns.add(m); embers.push([m, s, e]); }
        }
        head.add(horns);
        d.parts.push(horns);
        d.ticks.push((t) => {
          for (const [m, s, e] of embers) {
            const f = (t * 0.6 + e / 3) % 1;
            m.position.set(s * 6.4 + Math.sin(t * 3 + e) * 0.4, base + 14 + f * 4, 2.6);
            m.scale.setScalar(1 - f);
          }
        });
      }
      return;
    }
    if (item.kind === 'firering') {
      const tex = regionTexture(item, 32, 16, 32, 48, d.anims), mat = material(tex, true);
      const crown = new K.Group();
      const flames = [];
      for (let i = 0; i < 11; i++) {
        const a = (i / 11) * Math.PI * 2;
        for (const cross of [0, Math.PI / 2]) {
          const f = plane(1.8, 4.6, mat);
          f.position.set(Math.cos(a) * 5.3, 2.3, Math.sin(a) * 5.3);
          f.rotation.y = -a + cross;
          crown.add(f);
          flames.push([f, i]);
        }
      }
      crown.position.set(0, A.headTop - 0.6, 0);
      head.add(crown);
      d.parts.push(crown);
      d.ticks.push((t) => { crown.rotation.y = t * 0.25; for (const [f, i] of flames) f.scale.y = 0.75 + 0.25 * Math.sin(t * 9 + i * 2.3); });
      return;
    }
    // a band around the head (sides only – top and bottom stay open), plus two tails at the back. It must sit
    // outside the skin's hat layer (9 px), or the hat hides it – like the mod, which sits on the head's surface.
    const bandTex = regionTexture(item, 0, 0, 128, 16, d.anims), side = material(bandTex, false), none = new K.Mat({ transparent: true, opacity: 0 });
    const band = new K.Mesh(new K.Box(9.5, 2.2, 9.5), [side, side, none, none, side, side]);
    band.position.set(0, A.headTop - 2, 0);
    head.add(band);
    d.parts.push(band);
    const tailTex = regionTexture(item, 0, 16, 32, 48, d.anims), tailMat = material(tailTex, false);
    for (const s of [-1, 1]) {
      const tail = plane(1.2, 4.2, tailMat);
      const pivot = new K.Group();
      pivot.position.set(s * 0.6, A.headTop - 2, -A.hatHalf - 0.35);
      tail.position.set(0, -2.1, 0);
      pivot.add(tail);
      head.add(pivot);
      d.parts.push(pivot);
      d.ticks.push((t) => { pivot.rotation.set(-0.35 + Math.sin(t * 4.4 + s) * 0.12, 0, s * 0.28); });
    }
  }

  /**
   * The pet's real 3D model (companion.js, a port of the mod's CompanionModel), rebuilt every other frame so
   * it animates like in game, sitting on the shoulder or flying beside the head on the chosen side.
   */
  /**
   * Capri (the mod's CapriPet): her artwork as a picture that always turns to the camera, hovering beside the head
   * with a red glow, glitching now and then (torn sideways with red / green ghosts). The launcher has no kills, so
   * every 8 s she shows off her laser: the hand charges, red lightning flickers down beside her, then a column of
   * white light with red lightning along it comes down from the sky.
   */
  function capriPart(viewer, item, d, opts) {
    const LINEAR = 1006, ADDITIVE = 2;
    const tex = regionTexture({ image: item.atlas || item.image }, 28, 46, 201, 420, d.anims);
    tex.magFilter = LINEAR; tex.minFilter = LINEAR;
    const H = 21, W = H * 201 / 420;
    const pic = (tint, opacity) => {
      const m = new K.Mat({ map: tex, transparent: true, alphaTest: 0.04, side: DOUBLE_SIDE, opacity, depthWrite: !tint });
      if (m.emissive) { m.emissive.setHex(tint || 0xffffff); m.emissiveMap = tex; m.emissiveIntensity = tint ? 1 : 0.6; }
      if (tint) m.color.setHex(tint);
      const mesh = new K.Mesh(new K.Box(W, H, 0.01), m);
      mesh.position.y = H / 2;
      return mesh;
    };
    const glowCanvas = document.createElement('canvas');
    glowCanvas.width = glowCanvas.height = 64;
    const gg = glowCanvas.getContext('2d'), rg = gg.createRadialGradient(32, 32, 0, 32, 32, 32);
    rg.addColorStop(0, 'rgba(255,255,255,1)'); rg.addColorStop(0.4, 'rgba(255,255,255,0.4)'); rg.addColorStop(1, 'rgba(255,255,255,0)');
    gg.fillStyle = rg; gg.fillRect(0, 0, 64, 64);
    const glowTex = new K.Tex(glowCanvas);
    glowTex.needsUpdate = true;
    const light = (color, opacity) => {
      const m = new K.Mat({ map: glowTex, transparent: true, opacity, depthWrite: false, blending: ADDITIVE, side: DOUBLE_SIDE });
      if (m.emissive) { m.color.setHex(0x000000); m.emissive.setHex(color); m.emissiveMap = glowTex; } else m.color.setHex(color);
      return m;
    };
    const root = new K.Group(), turn = new K.Group(), flip = new K.Group();
    const side = (opts && opts.left ? 1 : -1) * 17;
    root.position.set(side, -2, 1);
    root.add(turn);
    turn.add(flip);
    const halo = new K.Mesh(new K.Box(W * 2.6, H * 1.3, 0.01), light(0xff1e46, 0.35));
    halo.renderOrder = -1;
    halo.position.set(0, H * 0.5, -0.2);
    const red = pic(0xff1e50, 0.6), green = pic(0x30ff9a, 0.5), main = pic(0, 1);
    red.visible = green.visible = false;
    main.renderOrder = 2; red.renderOrder = green.renderOrder = 3;
    const handX = (10 / 201 - 0.5) * W, handY = (1 - 212 / 420) * H;
    const orb = new K.Mesh(new K.Box(1, 1, 0.01), light(0xff2a50, 1));
    orb.position.set(handX, handY, 0.3);
    flip.add(halo, red, green, main, orb);
    // the strike from the sky, beside her (away from the player)
    const SKY = 150, FLOOR = -26, strike = new K.Group();
    strike.position.set(Math.sign(side) * 14, 0, -1);
    const colMesh = (w, color, op) => {
      const m = new K.Mesh(new K.Box(w, SKY - FLOOR, 0.01), light(color, op));
      m.position.y = (SKY + FLOOR) / 2;
      return m;
    };
    const haze = colMesh(26, 0xff1440, 0.5), column = colMesh(12, 0xfff2ea, 1), hot = colMesh(4, 0xffffff, 1);
    const boltCanvas = document.createElement('canvas');
    boltCanvas.width = 96; boltCanvas.height = 384;
    const bc = boltCanvas.getContext('2d'), boltTex = new K.Tex(boltCanvas);
    const boltMat = new K.Mat({ map: boltTex, transparent: true, depthWrite: false, blending: ADDITIVE, side: DOUBLE_SIDE });
    if (boltMat.emissive) { boltMat.color.setHex(0x000000); boltMat.emissive.setHex(0xffffff); boltMat.emissiveMap = boltTex; }
    const bolts = new K.Mesh(new K.Box(34, SKY - FLOOR, 0.01), boltMat);
    bolts.position.y = (SKY + FLOOR) / 2;
    const pool = new K.Mesh(new K.Box(30, 30, 0.01), light(0xffe0d8, 1));
    pool.position.set(0, FLOOR, 0.4);
    strike.add(haze, column, hot, bolts, pool);
    strike.visible = false;
    turn.add(strike);
    let nextBolt = 0;
    const drawBolts = (n, centered) => {
      bc.clearRect(0, 0, 96, 384);
      bc.lineCap = 'round'; bc.lineJoin = 'round';
      for (let i = 0; i < n; i++) {
        let x = centered ? 48 + (Math.random() - 0.5) * 30 : 10 + Math.random() * 76;
        const pts = [[x, 0]];
        for (let y = 24; y <= 384; y += 16 + Math.random() * 14) { x = Math.max(4, Math.min(92, x + (Math.random() - 0.5) * 22)); pts.push([x, Math.min(384, y)]); }
        for (const [wid, col] of [[7, 'rgba(255,20,60,0.45)'], [3, 'rgba(255,60,90,0.9)'], [1.2, 'rgba(255,225,230,1)']]) {
          bc.strokeStyle = col; bc.lineWidth = wid; bc.beginPath();
          pts.forEach(([px, py], j) => (j ? bc.lineTo(px, py) : bc.moveTo(px, py)));
          bc.stroke();
        }
      }
      boltTex.needsUpdate = true;
    };
    viewer.playerObject.skin.body.parent.add(root);
    d.parts.push(root);
    d.zoom = viewer.zoom;
    viewer.zoom = Math.min(viewer.zoom, 0.5);
    const V3 = viewer.playerObject.position.constructor, cam = new V3();
    let glitchUntil = 0, nextGlitch = 2;
    d.ticks.push((t) => {
      root.position.y = -2 + Math.sin(t * 1.7) * 0.9;
      turn.rotation.z = Math.sin(t * 0.9) * 0.04;
      // turn to the camera, the hand pointing away from the player
      if (viewer.camera) { root.parent.updateMatrixWorld(true); viewer.camera.getWorldPosition(cam); root.parent.worldToLocal(cam); }
      const ry = Math.atan2(cam.x - root.position.x, cam.z - root.position.z);
      turn.rotation.y = ry;
      const towardPlayer = -root.position.x * Math.cos(ry) + root.position.z * Math.sin(ry);
      flip.scale.x = towardPlayer > 0 ? 1 : -1;
      // glitch
      if (t > nextGlitch) { glitchUntil = t + 0.3; nextGlitch = t + 3.5 + Math.random() * 3; }
      const gl = t < glitchUntil;
      red.visible = green.visible = gl;
      main.position.x = gl ? (Math.random() - 0.5) * 1.6 : 0;
      red.position.x = main.position.x - 0.7;
      green.position.x = main.position.x + 0.7;
      // the laser show: she calls it down, lightning flickers, then the column of light
      const k = t < 3 ? -1 : (t - 3) % 8;
      const charge = k > 0 && k < 0.6 ? k / 0.6 : k >= 0.6 && k < 0.8 ? 1 - (k - 0.6) / 0.2 : 0;
      const firing = k >= 0.6 && k < 2.3, locking = k > 0 && k < 0.6;
      const s = charge * 3 + (charge > 0 ? Math.sin(t * 40) * 0.4 : 0);
      orb.scale.set(Math.max(0.001, s), Math.max(0.001, s), 1);
      orb.visible = charge > 0;
      strike.visible = locking || firing;
      if (strike.visible) {
        const on = firing ? Math.min(1, (k - 0.6) / 0.08) * (k > 1.9 ? 1 - (k - 1.9) / 0.4 : 1) : 0;
        const w = 1 + 0.12 * Math.sin(t * 61) + (k > 1.6 && k < 1.9 ? 0.6 : 0);
        haze.visible = column.visible = pool.visible = firing;
        hot.visible = firing || k > 0.45;
        haze.scale.x = column.scale.x = w;
        haze.material.opacity = 0.45 * on;
        column.material.opacity = 0.85 * on;
        hot.material.opacity = firing ? on : (k - 0.45) / 0.15;
        pool.material.opacity = on;
        pool.scale.set(w, w * 0.35, 1);
        if (t >= nextBolt) { nextBolt = t + 0.06; drawBolts(firing ? 3 : (Math.random() < 0.55 ? 1 : 0), firing); }
        boltMat.opacity = firing ? on : 1;
      }
      halo.material.opacity = 0.3 + 0.08 * Math.sin(t * 2.3) + (firing ? 0.3 : 0);
    });
  }

  function pet(viewer, item, d, opts) {
    if (item.kind === 'capri') return capriPart(viewer, item, d, opts);
    if (item.kind === 'raven' || item.kind === 'horse') return set2Part(viewer, item, d, item.kind);
    // Shinigami (Kuro / Shiro): the mod's model and animation (apex3d.js)
    if ((item.base || item.id) === 'shinigamipet' && window.Apex3D) return window.Apex3D.pet(K, viewer, item, d, opts);
    // the clock cat / matcha can: the mod's models (apex3d.js)
    if (window.Apex3D && window.Apex3D.animeKey(item)) return window.Apex3D.anime(K, viewer, item, d, 'companions', opts);
    const atlas = { image: item.atlas || item.image, images: item.atlasFrames };
    const tex = regionTexture(atlas, 0, 0, 128, 128, d.anims);
    tex.flipY = false; // the mod's UVs count v from the top of the atlas; three.js flips textures by default
    const mat = new K.Mat({ map: tex, vertexColors: true, transparent: true, alphaTest: 0.02, side: DOUBLE_SIDE });
    if (mat.emissive) { mat.emissive.setHex(0x444444); mat.emissiveMap = tex; }
    const Geo = Object.getPrototypeOf(K.Box), Attr = K.attr;
    const mesh = new K.Mesh(new Geo(), mat);
    const place = window.companionPlacement(item.kind), left = opts && opts.left;
    const root = new K.Group();
    // the mod's model space: +x is the player's left like here, but its face looks toward -z – mirror z
    root.scale.set(1, 1, -1);
    const side = (left ? 1 : -1) * Math.min(place.side, 15); // pulled in a little, so the preview frame shows it
    root.position.set(side, place.shoulder ? 0 : 9, place.shoulder ? -0.3 : -1.5);
    root.add(mesh);
    // flying pets sit well beside the head: zoom out while one is shown, so it stays in the frame
    if (!place.shoulder) { d.zoom = viewer.zoom; viewer.zoom = Math.min(viewer.zoom, item.kind === 'blackhole' ? 0.46 : 0.56); }
    viewer.playerObject.skin.body.parent.add(root); // on the skin, so it turns with the player
    d.parts.push(root);
    let frame = 0;
    const build = (t) => {
      const quads = window.companionModel(item.kind, t, 0, false, 0);
      const n = quads.length, pos = new Float32Array(n * 12), uv = new Float32Array(n * 8), col = new Float32Array(n * 16), nrm = new Float32Array(n * 12), idx = [];
      quads.forEach((q, i) => {
        pos.set(q.pos, i * 12);
        uv.set(q.uv, i * 8);
        const a = ((q.color >>> 24) & 255) / 255, r = ((q.color >>> 16) & 255) / 255, g = ((q.color >>> 8) & 255) / 255, b = (q.color & 255) / 255;
        for (let k = 0; k < 4; k++) { col.set([r, g, b, a], i * 16 + k * 4); nrm.set(q.n, i * 12 + k * 3); }
        const o = i * 4;
        idx.push(o, o + 1, o + 2, o, o + 2, o + 3);
      });
      const geo = new Geo();
      geo.setAttribute('position', new Attr(pos, 3));
      geo.setAttribute('uv', new Attr(uv, 2));
      geo.setAttribute('color', new Attr(col, 4));
      geo.setAttribute('normal', new Attr(nrm, 3));
      geo.setIndex(idx);
      mesh.geometry.dispose();
      mesh.geometry = geo;
    };
    build(performance.now() / 1000); // right away, not only from the next animation frame
    d.ticks.push((t) => { if (frame++ % 2 === 0) build(t); });
  }

  // Casino Chips: the 8 chip kinds (value, colour) – the same as the mod's atlas cells 16-23
  const CHIPS = [[1, '#d63a3a'], [5, '#2f9e55'], [25, '#2f6fd6'], [50, '#7a3fc4'], [100, '#e060a8'], [500, '#d4a62a'], [1000, '#22b8c4'], [5000, '#1c1c22']];
  const CHIP_EDGE = CHIPS.map(([, c]) => {
    const n = parseInt(c.slice(1), 16), k = 0.72;
    return `rgb(${Math.round(((n >> 16) & 255) * k)},${Math.round(((n >> 8) & 255) * k)},${Math.round((n & 255) * k)})`;
  });
  const chipFaces = [];
  /** A chip's value face: colour, white rim marks, silver ring and the number. */
  function chipFace(k) {
    if (chipFaces[k]) return chipFaces[k];
    const [num, col] = CHIPS[k];
    const cv = document.createElement('canvas');
    cv.width = cv.height = 128;
    const c = cv.getContext('2d');
    c.beginPath(); c.arc(64, 64, 64, 0, Math.PI * 2); c.clip();
    c.fillStyle = col; c.fillRect(0, 0, 128, 128);
    c.save(); c.translate(64, 64); c.fillStyle = '#f4f4f6';
    for (let i = 0; i < 8; i++) { c.rotate(Math.PI / 4); c.fillRect(-9, -64, 18, 16); }
    c.restore();
    c.strokeStyle = '#d5d9e0'; c.lineWidth = 5; c.beginPath(); c.arc(64, 64, 44, 0, Math.PI * 2); c.stroke();
    c.fillStyle = col; c.beginPath(); c.arc(64, 64, 40, 0, Math.PI * 2); c.fill();
    const s = String(num);
    c.fillStyle = '#fff'; c.textAlign = 'center'; c.textBaseline = 'middle';
    c.font = `bold ${s.length > 3 ? 30 : s.length > 2 ? 36 : 44}px sans-serif`;
    c.fillText(s, 64, 66);
    return (chipFaces[k] = cv);
  }

  /** The death-effect atlas tinted with one colour (cached): like the game multiplies the sprite by it. */
  const tints = new Map();
  function tinted(atlas, rgb) {
    const key = rgb;
    if (tints.has(key)) return tints.get(key);
    const c = document.createElement('canvas');
    c.width = atlas.width; c.height = atlas.height;
    const g = c.getContext('2d');
    g.drawImage(atlas, 0, 0);
    if (rgb !== 0xffffff) {
      g.globalCompositeOperation = 'multiply';
      g.fillStyle = `#${rgb.toString(16).padStart(6, '0')}`;
      g.fillRect(0, 0, c.width, c.height);
      g.globalCompositeOperation = 'destination-in';
      g.drawImage(atlas, 0, 0);
    }
    tints.set(key, c);
    return c;
  }

  /**
   * A death effect: the player keels over like in game, the body vanishes and the effect (deathfx.js, a
   * port of the mod's DeathFx) plays where they fell – then they stand up again and it repeats. The effect
   * is drawn on 2D overlays projected through the viewer's camera: the glows blend additively (like in
   * game), which skinview3d's lit materials can't do.
   */
  function death(viewer, item, d) {
    if (window.PackDeath && window.PackDeath.handles(item.kind)) return packDeath(viewer, item, d);
    const canvas = viewer.canvas || viewer.renderer.domElement;
    const host = canvas.parentElement;
    if (getComputedStyle(host).position === 'static') host.style.position = 'relative';
    const layers = ['normal', 'screen'].map((blend) => {
      const c = document.createElement('canvas');
      c.className = 'death-overlay';
      c.style.cssText = `position:absolute;pointer-events:none;mix-blend-mode:${blend};z-index:2`;
      host.append(c);
      return c;
    });
    d.cleanup.push(() => layers.forEach((c) => c.remove()));
    d.zoom = viewer.zoom;
    viewer.zoom = Math.min(viewer.zoom, 0.42); // rays and fireworks reach well past the player

    const player = viewer.playerObject, V3 = player.position.constructor;
    player.updateMatrixWorld(true);
    // the feet: the bottom of a leg (skinview3d's leg groups hang 12 px from the hip)
    const footWorld = player.skin.leftLeg.localToWorld(new V3(0, -12, 0));
    const foot = player.worldToLocal(footWorld.clone());
    const anchor = new K.Group();
    player.parent.add(anchor);
    anchor.position.copy(player.parent.worldToLocal(footWorld.clone()));
    anchor.position.x = player.position.x;
    anchor.position.z = player.position.z;
    anchor.scale.setScalar(16); // the effect is in blocks, the model in pixels
    d.parts.push(anchor);
    const base = player.position.clone(), baseRot = player.rotation.z;
    d.cleanup.push(() => { player.position.copy(base); player.rotation.z = baseRot; player.visible = true; });

    let atlas = null;
    loadImg(item.atlas).then((img) => { atlas = img; }).catch(() => {});
    let fx = null, cycle = -0.6, last = 0;
    const v = new V3(), up = new V3();

    d.ticks.push((t) => {
      const dt = last ? Math.min(0.1, t - last) : 0;
      last = t;
      cycle += dt;
      // 0 → fall over (about the feet, onto the side), 1 s → the body is gone, effect → stand up again
      if (cycle >= 0 && !fx) fx = window.deathFx(item.kind);
      // Casino Chips: the body doesn't fall over – it bursts into the chips and is gone at once
      const burst = item.kind === 'chips';
      const fall = cycle < 0 || burst ? 0 : Math.min(1, Math.sqrt(cycle / 0.55));
      const th = -fall * Math.PI / 2;
      player.rotation.z = baseRot + th;
      const c = Math.cos(th), s = Math.sin(th);
      player.position.set(base.x + foot.x - (foot.x * c - foot.y * s), base.y + foot.y - (foot.x * s + foot.y * c), base.z);
      player.visible = cycle < (burst ? 0.12 : 1);
      if (fx) fx.step(dt);
      if (fx && fx.done && cycle > fx.life + 0.4) { fx = null; cycle = -0.9; }

      // draw
      const W = canvas.clientWidth, H = canvas.clientHeight, dpr = window.devicePixelRatio || 1;
      for (const c of layers) {
        if (c.width !== Math.round(W * dpr) || c.height !== Math.round(H * dpr)) { c.width = Math.round(W * dpr); c.height = Math.round(H * dpr); }
        c.style.left = `${canvas.offsetLeft}px`; c.style.top = `${canvas.offsetTop}px`;
        c.style.width = `${W}px`; c.style.height = `${H}px`;
        c.getContext('2d').clearRect(0, 0, c.width, c.height);
      }
      if (!fx || !atlas) return;
      const cam = viewer.camera;
      anchor.updateMatrixWorld(true);
      up.setFromMatrixColumn(cam.matrixWorld, 1).normalize();
      const scr = (x, y, z) => {
        v.set(x, y, z);
        anchor.localToWorld(v);
        v.project(cam);
        return [((v.x + 1) / 2) * W * dpr, ((1 - v.y) / 2) * H * dpr, v.z];
      };
      const { sprites, polys, discs = [] } = fx.draw();
      const solid = layers[0].getContext('2d'), glow = layers[1].getContext('2d');
      glow.globalCompositeOperation = 'lighter';
      for (const p of polys) {
        const pts = p.pts.map(([x, y, z]) => scr(x, y, z));
        const [c0, c1] = [p.colors[0], p.colors[1]];
        const mx = (pts[1][0] + pts[pts.length - 1][0]) / 2, my = (pts[1][1] + pts[pts.length - 1][1]) / 2;
        const grad = glow.createLinearGradient(pts[0][0], pts[0][1], mx, my);
        grad.addColorStop(0, `rgba(${c0[0]},${c0[1]},${c0[2]},${c0[3]})`);
        grad.addColorStop(1, `rgba(${c1[0]},${c1[1]},${c1[2]},${c1[3]})`);
        glow.fillStyle = pts.length === 4 ? `rgba(${c0[0]},${c0[1]},${c0[2]},${c0[3]})` : grad;
        glow.beginPath();
        pts.forEach(([x, y], i) => (i ? glow.lineTo(x, y) : glow.moveTo(x, y)));
        glow.closePath();
        glow.fill();
      }
      // casino chips: tilted discs, farthest first – the striped edge as stacked ellipses, then the value face
      if (discs.length) {
        const camPos = cam.getWorldPosition(new V3());
        const list = discs.map((d) => { const w = anchor.localToWorld(new V3(d.c[0], d.c[1], d.c[2])); return { d, w, dist: w.distanceTo(camPos) }; });
        list.sort((a, b) => b.dist - a.dist);
        for (const { d, w } of list) {
          const c0 = scr(d.c[0], d.c[1], d.c[2]);
          const at = (o) => { const p = scr(d.c[0] + o[0], d.c[1] + o[1], d.c[2] + o[2]); return [p[0] - c0[0], p[1] - c0[1]]; };
          const U = at(d.u), V = at(d.v), N = at(d.n);
          const nw = anchor.localToWorld(new V3(d.c[0] + d.n[0], d.c[1] + d.n[1], d.c[2] + d.n[2])).sub(w);
          const sgn = nw.dot(camPos.clone().sub(w)) >= 0 ? 1 : -1;
          solid.fillStyle = CHIP_EDGE[d.kind];
          for (const k of [-1, -0.33, 0.33]) {
            solid.setTransform(U[0], U[1], V[0], V[1], c0[0] + N[0] * k * sgn, c0[1] + N[1] * k * sgn);
            solid.beginPath(); solid.arc(0, 0, 1, 0, Math.PI * 2); solid.fill();
          }
          solid.setTransform(U[0], U[1], V[0], V[1], c0[0] + N[0] * sgn, c0[1] + N[1] * sgn);
          solid.drawImage(chipFace(d.kind), -1, -1, 2, 2);
        }
        solid.setTransform(1, 0, 0, 1, 0, 0);
      }
      for (const sp of sprites) {
        if (sp.alpha <= 0.004) continue;
        const [x, y] = scr(sp.x, sp.y, sp.z);
        // on-screen size: the sprite's world size measured along the camera's up axis
        const [x2, y2] = scr(sp.x + (up.x * sp.size) / 2, sp.y + (up.y * sp.size) / 2, sp.z + (up.z * sp.size) / 2);
        const r = Math.max(1, Math.hypot(x2 - x, y2 - y));
        const g = sp.glow ? glow : solid;
        g.save();
        g.globalAlpha = Math.min(1, sp.alpha);
        g.translate(x, y);
        g.rotate(sp.rot);
        g.imageSmoothingEnabled = true;
        g.drawImage(tinted(atlas, sp.rgb), (sp.cell % 8) * 32, Math.floor(sp.cell / 8) * 32, 32, 32, -r, -r, r * 2, r * 2);
        g.restore();
      }
    });
  }

  /**
   * The four pack deaths (packdeath.js, a port of the mod's PackDeath): the player itself is posed – it rises and
   * bursts into feathers, burns away, is swallowed by the void or shatters into emeralds – and stays gone, like in
   * game. After a pause it pops back in and the effect repeats. The effect is drawn on the same projected overlays
   * as the other deaths.
   */
  function packDeath(viewer, item, d) {
    const canvas = viewer.canvas || viewer.renderer.domElement;
    const host = canvas.parentElement;
    if (getComputedStyle(host).position === 'static') host.style.position = 'relative';
    const layers = ['normal', 'screen'].map((blend) => {
      const c = document.createElement('canvas');
      c.className = 'death-overlay';
      c.style.cssText = `position:absolute;pointer-events:none;mix-blend-mode:${blend};z-index:2`;
      host.append(c);
      return c;
    });
    d.cleanup.push(() => layers.forEach((c) => c.remove()));
    d.zoom = viewer.zoom;
    viewer.zoom = Math.min(viewer.zoom, item.kind === 'ascension' ? 0.4 : 0.48); // the angel rises two blocks

    const player = viewer.playerObject, skin = player.skin, V3 = player.position.constructor;
    player.updateMatrixWorld(true);
    const footWorld = skin.leftLeg.localToWorld(new V3(0, -12, 0));
    const footY = player.worldToLocal(footWorld.clone()).y;
    const anchor = new K.Group();
    player.parent.add(anchor);
    anchor.position.copy(player.parent.worldToLocal(footWorld.clone()));
    anchor.position.x = player.position.x;
    anchor.position.z = player.position.z;
    d.parts.push(anchor);

    // the idle animation would fight the pose: pause it while the effect owns the rig
    const anim = viewer.animation;
    viewer.animation = null;
    const limbs = ['head', 'body', 'rightArm', 'leftArm', 'rightLeg', 'leftLeg'];
    const rest = limbs.map((l) => skin[l].rotation.clone());
    const base = { pos: player.position.clone(), rot: player.rotation.clone(), scale: player.scale.clone() };
    const mats = new Set();
    player.traverse((o) => { if (o.material && o.material.emissive) mats.add(o.material); });
    d.cleanup.push(() => {
      player.position.copy(base.pos); player.rotation.copy(base.rot); player.scale.copy(base.scale); player.visible = true;
      limbs.forEach((l, i) => skin[l].rotation.copy(rest[i]));
      for (const m of mats) m.emissive.setRGB(0, 0, 0);
      viewer.animation = anim;
    });

    // the pack's wings and halo ride along until the burst
    const set = window.PackDeath.set(item.kind), parts = [];
    if (set && item.packWings) {
      const w = window.PackFx.wings(K, set, item.packWings);
      w.group.position.y = -18;
      skin.body.add(w.group);
      d.parts.push(w.group);
      parts.push(w);
    }
    if (set && item.packHalo) {
      const h = window.PackFx.halo(K, set, item.packHalo);
      skin.head.add(h.group);
      d.parts.push(h.group);
      parts.push(h);
    }

    const imgs = {};
    for (const [k, src] of Object.entries(item.packTex || {})) loadImg(src).then((i) => { imgs[k] = i; }).catch(() => {});
    let atlas = null;
    loadImg(item.atlas).then((img) => { atlas = img; }).catch(() => {});

    let fx = null, cycle = -0.5, last = 0, gone = 0;
    const v = new V3(), up = new V3(), camLocal = new V3();
    d.ticks.push((t) => {
      const dt = last ? Math.min(0.1, t - last) : 0;
      last = t;
      cycle += dt;
      for (const part of parts) part.tick(t, 0);
      if (cycle >= 0 && !fx) fx = window.PackDeath.create(item.kind);
      // small steps: a slow frame must not slow the effect down (each step is capped like in game)
      if (fx) for (let left = dt; left > 1e-4; left -= 0.05) fx.step(Math.min(0.05, left));
      // after the effect: a moment of nothing, then the player pops back in and it starts over
      if (fx && fx.done) { gone += dt; if (gone > 1.1) { fx = null; gone = 0; cycle = -1.2; } }

      const p = fx ? fx.pose() : null;
      const pop = !fx && cycle < 0 && cycle > -1.2 ? Math.max(0.0001, Math.min(1.1, easeBackOut(Math.min(1, (cycle + 1.2) / 0.45)))) : 1;
      player.visible = fx ? p.bodyVisible && !fx.done : true;
      player.rotation.order = 'ZXY';
      if (p) {
        player.rotation.set(base.rot.x + p.rx, base.rot.y + p.ry, base.rot.z + p.rz);
        player.scale.set(p.sx, p.sy, p.sz);
        // the page rotates about the feet; skinview3d's player about its own origin (footY above the feet)
        const off = new V3(0, -footY * p.sy, 0).applyEuler(player.rotation);
        player.position.set(base.pos.x + p.px + off.x, base.pos.y + footY + p.py + off.y, base.pos.z + p.pz + off.z);
        skin.head.rotation.set(rest[0].x + p.headX, rest[0].y + p.headY, rest[0].z);
        skin.rightArm.rotation.set(p.armRX, 0, p.armRZ);
        skin.leftArm.rotation.set(p.armLX, 0, p.armLZ);
        skin.rightLeg.rotation.set(p.legRX, 0, 0);
        skin.leftLeg.rotation.set(p.legLX, 0, 0);
        for (const m of mats) m.emissive.setRGB(p.er, p.eg, p.eb);
        for (const part of parts) part.group.scale.setScalar(Math.max(0.0001, p.cs));
      } else {
        player.rotation.copy(base.rot);
        player.scale.setScalar(pop);
        player.position.set(base.pos.x, base.pos.y + footY - footY * pop, base.pos.z);
        limbs.forEach((l, i) => skin[l].rotation.copy(rest[i]));
        for (const m of mats) m.emissive.setRGB(0, 0, 0);
        for (const part of parts) part.group.scale.setScalar(1);
      }

      // draw
      const W = canvas.clientWidth, H = canvas.clientHeight, dpr = window.devicePixelRatio || 1;
      for (const c of layers) {
        if (c.width !== Math.round(W * dpr) || c.height !== Math.round(H * dpr)) { c.width = Math.round(W * dpr); c.height = Math.round(H * dpr); }
        c.style.left = `${canvas.offsetLeft}px`; c.style.top = `${canvas.offsetTop}px`;
        c.style.width = `${W}px`; c.style.height = `${H}px`;
        c.getContext('2d').clearRect(0, 0, c.width, c.height);
      }
      if (!fx || !atlas) return;
      const cam = viewer.camera;
      anchor.updateMatrixWorld(true);
      up.setFromMatrixColumn(cam.matrixWorld, 1).normalize();
      camLocal.copy(cam.getWorldPosition(new V3()));
      anchor.worldToLocal(camLocal);
      const scr = (x, y, z) => {
        v.set(x, y, z);
        anchor.localToWorld(v);
        v.project(cam);
        return [((v.x + 1) / 2) * W * dpr, ((1 - v.y) / 2) * H * dpr, v.z];
      };
      const { polys, sprites } = fx.draw([camLocal.x, camLocal.y, camLocal.z]);
      const solid = layers[0].getContext('2d'), glow = layers[1].getContext('2d');
      glow.globalCompositeOperation = 'lighter';
      for (const q of polys) {
        const g = q.solid ? solid : glow, c = q.colors[0];
        g.fillStyle = `rgba(${c[0]},${c[1]},${c[2]},${c[3]})`;
        g.beginPath();
        q.pts.forEach(([x, y, z], i) => { const s = scr(x, y, z); i ? g.lineTo(s[0], s[1]) : g.moveTo(s[0], s[1]); });
        g.closePath();
        g.fill();
      }
      for (const sp of sprites) {
        if (sp.alpha <= 0.004) continue;
        const [x, y] = scr(sp.x, sp.y, sp.z);
        const [x2, y2] = scr(sp.x + (up.x * sp.size) / 2, sp.y + (up.y * sp.size) / 2, sp.z + (up.z * sp.size) / 2);
        const r = Math.max(0.5, Math.hypot(x2 - x, y2 - y));
        const g = sp.glow ? glow : solid;
        g.save();
        g.globalAlpha = Math.min(1, sp.alpha);
        g.translate(x, y);
        g.rotate(sp.rot);
        if (sp.fill) {
          g.fillStyle = sp.fill;
          g.beginPath();
          if (sp.round) g.arc(0, 0, r, 0, Math.PI * 2); else g.rect(-r, -r, r * 2, r * 2);
          g.fill();
        } else if (sp.img) {
          const img = imgs[sp.img];
          if (img) {
            const [sx, sy, sw, sh] = sp.src, h = r * 2, w = (h * sw) / sh;
            g.imageSmoothingEnabled = sp.img !== 'emerald';
            g.scale(sp.squash || 1, 1);
            g.drawImage(img, sx, sy, sw, sh, -w / 2, -h / 2, w, h);
          }
        } else {
          g.imageSmoothingEnabled = true;
          g.drawImage(tinted(atlas, sp.rgb), (sp.cell % 8) * 32, Math.floor(sp.cell / 8) * 32, 32, 32, -r, -r, r * 2, r * 2);
        }
        g.restore();
      }
    });
  }
  const easeBackOut = (u) => 1 + 2.7 * Math.pow(u - 1, 3) + 1.7 * Math.pow(u - 1, 2);

  function undress(viewer) {
    const d = viewer.__dress;
    if (!d) return;
    for (const f of d.cleanup) f();
    for (const p of d.parts) p.parent && p.parent.remove(p);
    for (const p of d.sceneParts) viewer.scene.remove(p);
    if (d.zoom) viewer.zoom = d.zoom;
    dressed.delete(viewer);
    viewer.__dress = null;
  }

  window.dress = function dress(viewer, type, item, opts) {
    if (!viewer) return;
    undress(viewer);
    if (!type || !item || item.id === 'none') return;
    // the three.js classes come from the skin's own mesh: wait until its texture exists (a new viewer loads it async)
    if (!K && !viewer.playerObject.skin.head.innerLayer.material.map) {
      const tries = (opts && opts.tries) || 0;
      if (tries < 50) setTimeout(() => window.dress(viewer, type, item, { ...opts, tries: tries + 1 }), 100);
      return;
    }
    classes(viewer);
    const d = { parts: [], sceneParts: [], ticks: [], anims: [], cleanup: [] };
    viewer.__dress = d;
    // capes: only the second anime page's coats need more than the skin's cape (trims, their length); armours: its armour slot
    const a2 = (part) => (viewer, it, dd) => window.Apex3D && window.Apex3D.animeKey(it) && window.Apex3D.anime(K, viewer, it, dd, part);
    const builders = { wings, shields: shield, bandanas: bandana, companions: pet, deaths: death, auras: auraPart, capes: a2('capes'), armors: a2('armors') };
    // a bundle: item is a list of [type, item], all worn at once (the zoom each wants: the smallest wins)
    const list = type === 'bundle' ? item : [[type, item]];
    const orig = viewer.zoom;
    let zoom = orig;
    for (const [t, it] of list) {
      viewer.zoom = orig;
      builders[t]?.(viewer, it, d, opts);
      zoom = Math.min(zoom, viewer.zoom);
    }
    viewer.zoom = zoom;
    d.zoom = zoom < orig ? orig : 0; // undress() puts the original zoom back
    dressed.add(viewer);
  };

  // one loop drives every dressed viewer: flapping, bobbing, flickering and texture frames
  (function loop() {
    const t = performance.now() / 1000;
    for (const v of dressed) {
      const d = v.__dress;
      if (!d) continue;
      for (const tick of d.ticks) {
        try { tick(t); } catch (e) { window.__dressError = String(e && e.stack || e); }
      }
      for (const a of d.anims) a();
    }
    requestAnimationFrame(loop);
  })();
})();
