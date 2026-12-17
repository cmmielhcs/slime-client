/* Slime Client – 2.28: Emote Builder (Community → Emotes).
 * Players put poses on a timeline (each pose: the six body parts in Minecraft model angles, degrees) and save it as their
 * own emote. The mod plays the active one on its key (CustomEmote.java) – the same easing as here, so the preview is what
 * other players see. Server: community.js (/api/emotes/custom*). */
(() => {
  const req = async (m, p, b) => {
    const r = await api.account.request(m, p, b);
    if (r.account) { state.account = r.account; if (typeof renderAccount === 'function') renderAccount(); }
    return r.result;
  };
  const PARTS = [['h', 'Head'], ['b', 'Body'], ['ra', 'Right arm'], ['la', 'Left arm'], ['rl', 'Right leg'], ['ll', 'Left leg']];
  const AX = [['x', 'Forward / back'], ['y', 'Turn'], ['z', 'Sideways']];
  const Z = [0, 0, 0];
  const P = (o) => Object.fromEntries(PARTS.map(([k]) => [k, (o[k] || Z).slice()]));
  // the pose library (degrees; arm x -90 = pointing forward, -180 = straight up; right arm z + = out to the side)
  const POSES = [
    ['Stand', {}], ['T-pose', { ra: [0, 0, 90], la: [0, 0, -90] }], ['Hands up', { ra: [-180, 0, 10], la: [-180, 0, -10] }],
    ['Wave A', { ra: [0, 0, 125] }], ['Wave B', { ra: [0, 0, 165] }], ['Wave both', { ra: [0, 0, 150], la: [0, 0, -150] }],
    ['Point', { ra: [-90, 0, 0] }], ['Point up', { ra: [-170, 0, 0], h: [-20, 0, 0] }], ['Salute', { ra: [-125, 0, -50] }],
    ['Facepalm', { h: [20, 0, 0], ra: [-115, 0, -35] }], ['Think', { h: [10, 15, 0], ra: [-100, 0, -30] }],
    ['Clap open', { ra: [-75, 0, 10], la: [-75, 0, -10] }], ['Clap', { ra: [-80, 0, -22], la: [-80, 0, 22] }],
    ['Victory', { ra: [-160, 0, 25], la: [-160, 0, -25] }], ['Cheer', { ra: [-170, 0, 20], la: [-170, 0, -20], h: [-20, 0, 0] }],
    ['Shrug', { ra: [-20, 0, 25], la: [-20, 0, -25], h: [0, 0, 10] }], ['Bow', { b: [30, 0, 0], h: [35, 0, 0], ra: [-15, 0, 0], la: [-15, 0, 0] }],
    ['Crouch', { b: [28, 0, 0], ra: [-20, 0, 0], la: [-20, 0, 0] }], ['Zombie', { ra: [-90, 0, 0], la: [-90, 0, 0] }],
    ['Hug', { ra: [-80, 0, -30], la: [-80, 0, 30] }], ['Arms crossed', { ra: [-60, 0, -40], la: [-60, 0, 40] }],
    ['Hands on hips', { ra: [15, 0, 30], la: [15, 0, -30] }], ['Stretch', { ra: [-180, 0, -15], la: [-180, 0, 15], h: [-20, 0, 0] }],
    ['Pray', { ra: [-70, 0, -25], la: [-70, 0, 25], h: [25, 0, 0] }], ['Airplane', { ra: [0, 0, 90], la: [0, 0, -90], b: [0, 0, 15], h: [0, 0, 10] }],
    ['Run A', { ra: [45, 0, 0], la: [-45, 0, 0], rl: [-45, 0, 0], ll: [45, 0, 0] }], ['Run B', { ra: [-45, 0, 0], la: [45, 0, 0], rl: [45, 0, 0], ll: [-45, 0, 0] }],
    ['Dance A', { ra: [-140, 0, 30], la: [0, 0, -20], rl: [0, 0, 10], b: [0, 0, -8], h: [0, 0, -10] }],
    ['Dance B', { la: [-140, 0, -30], ra: [0, 0, 20], ll: [0, 0, -10], b: [0, 0, 8], h: [0, 0, 10] }],
    ['Floss A', { ra: [20, 0, 25], la: [-20, 0, 25], b: [0, 0, -6] }], ['Floss B', { ra: [-20, 0, -25], la: [20, 0, -25], b: [0, 0, 6] }],
    ['Dab', { h: [30, 30, 0], ra: [0, 0, 130], la: [-110, 0, 60] }], ['Kick', { rl: [-90, 0, 0], ra: [-30, 0, 20], la: [-30, 0, -20] }],
    ['Punch', { ra: [-90, 0, 0], la: [-30, 0, 10], b: [0, -15, 0] }], ['Chop up', { ra: [-150, 0, 0] }], ['Chop down', { ra: [-55, 0, 0], h: [15, 0, 0] }],
    ['Splits', { rl: [0, 0, 60], ll: [0, 0, -60], ra: [0, 0, 70], la: [0, 0, -70] }], ['One leg', { ll: [-60, 0, 0], ra: [0, 0, 80], la: [0, 0, -80] }],
    ['Flap up', { ra: [0, 0, 110], la: [0, 0, -110] }], ['Flap down', { ra: [0, 0, 55], la: [0, 0, -55] }],
    ['Look left', { h: [0, 40, 0] }], ['Look right', { h: [0, -40, 0] }], ['Look up', { h: [-35, 0, 0] }], ['Look down', { h: [35, 0, 0] }],
    ['Head tilt', { h: [0, 0, 20] }], ['Sleepy', { h: [25, 0, 30], ra: [5, 0, 5], la: [5, 0, -5] }],
  ].map(([name, o]) => ({ name, p: P(o) }));
  const STARTER = [{ d: 400, p: POSES[3].p, n: 'Wave A' }, { d: 400, p: POSES[4].p, n: 'Wave B' }, { d: 400, p: POSES[3].p, n: 'Wave A' }, { d: 500, p: POSES[4].p, n: 'Wave B' }];

  let data = null;            // the server's list
  let draft = null;           // { id, name, loop, frames: [{d, p, n}] }
  let sel = 0, part = 'ra', playing = true, viewer = null, startAt = 0, dirty = false;

  const clone = (f) => ({ d: f.d, n: f.n, p: P(f.p) });
  const newDraft = () => ({ id: null, name: '', loop: true, frames: STARTER.map(clone) });
  const total = () => draft.frames.reduce((s, f) => s + f.d, 0);
  const ease = (x) => x * x * (3 - 2 * x);

  /** The pose at `ms` – the same as CustomEmote.java: frame i moves to the next over its time; without loop the last one goes back to standing. */
  function poseAt(ms) {
    const fr = draft.frames, T = total();
    let t = draft.loop ? ms % T : Math.min(ms, T);
    for (let i = 0; i < fr.length; i++) {
      if (t <= fr[i].d || i === fr.length - 1) {
        const a = fr[i].p, b = i + 1 < fr.length ? fr[i + 1].p : draft.loop ? fr[0].p : P({});
        const k = ease(Math.max(0, Math.min(1, t / fr[i].d)));
        return Object.fromEntries(PARTS.map(([key]) => [key, [0, 1, 2].map((j) => a[key][j] + (b[key][j] - a[key][j]) * k)]));
      }
      t -= fr[i].d;
    }
    return P({});
  }

  /** Minecraft angles → skinview3d (x the same, y and z mirrored); the body turns about the neck like in the game. */
  function apply(player, pose) {
    const s = player.skin, R = Math.PI / 180;
    const set = (o, a) => o.rotation.set(a[0] * R, -a[1] * R, -a[2] * R);
    set(s.head, pose.h); set(s.rightArm, pose.ra); set(s.leftArm, pose.la); set(s.rightLeg, pose.rl); set(s.leftLeg, pose.ll);
    const ax = pose.b[0] * R, ay = -pose.b[1] * R, az = -pose.b[2] * R;
    s.body.rotation.set(ax, ay, az);
    const sz = Math.sin(az), cz = Math.cos(az), sy = Math.sin(ay), cy = Math.cos(ay), sx = Math.sin(ax), cx = Math.cos(ax);
    let x = 6 * sz, y = -6 * cz, z = 0;
    [x, z] = [x * cy + z * sy, -x * sy + z * cy];
    [y, z] = [y * cx - z * sx, y * sx + z * cx];
    s.body.position.set(x, y, z);
    s.head.position.set(0, 0, 0); s.rightArm.position.set(-5, -2, 0); s.leftArm.position.set(5, -2, 0);
    s.rightLeg.position.set(-1.9, -12, -0.1); s.leftLeg.position.set(1.9, -12, -0.1);
  }

  function makePreview(canvas) {
    if (viewer) { try { viewer.dispose(); } catch {} viewer = null; }
    viewer = makeViewer(canvas, { zoom: 0.78, rotation: 0.45 });
    viewer.autoRotate = false;
    if (state.skin) viewer.loadSkin(state.skin, { model: state.profile && state.profile.slim ? 'slim' : 'default' });
    startAt = performance.now();
    viewer.animation = new skinview3d.FunctionAnimation((player) => {
      if (!document.body.contains(canvas)) { // left the tab: stop drawing
        const v = viewer; if (v && v.canvas === canvas) { viewer = null; setTimeout(() => { try { v.dispose(); } catch {} }); }
        return;
      }
      if (!draft) return;
      const ms = performance.now() - startAt;
      apply(player, playing ? poseAt(ms) : draft.frames[sel].p);
      if (playing) {
        const bar = document.getElementById('eb-playhead');
        if (bar) bar.style.left = `${(draft.loop ? (ms % total()) : Math.min(ms, total())) / total() * 100}%`;
        if (!draft.loop && ms > total() + 900) startAt = performance.now(); // replay after a short rest
      }
    });
  }

  // ------------------------------------------------------------------ rendering
  let root = null;
  async function render(container) {
    root = container;
    if (!draft) draft = newDraft();
    root.innerHTML = '<div class="cm-loading">Loading…</div>';
    try { data = await req('GET', '/api/emotes/custom'); } catch (e) { root.innerHTML = `<div class="cm-card"><p>${esc(cleanError(e))}</p></div>`; return; }
    root.innerHTML = `
      <div class="eb">
        <div class="eb-stage cm-card">
          <div class="eb-view"><canvas id="eb-canvas"></canvas></div>
          <div class="eb-transport">
            <button class="btn" id="eb-play">${playing ? 'Pause' : 'Play'}</button>
            <span class="cm-muted" id="eb-len"></span>
            <label class="switch-row eb-loop">Loop<input type="checkbox" id="eb-loopin" ${draft.loop ? 'checked' : ''}><i class="switch"></i></label>
          </div>
        </div>
        <div class="eb-side">
          <div class="cm-card eb-top">
            <input class="input" id="eb-name" maxlength="24" placeholder="Name your emote" value="${esc(draft.name)}">
            <button class="btn" id="eb-new">New</button>
            <button class="btn btn-accent" id="eb-save">${draft.id ? 'Save' : 'Save emote'}</button>
          </div>
          <div class="cm-card">
            <h4>Timeline <small>click a pose to edit it · drag the time to make it faster or slower</small></h4>
            <div class="eb-line"><div class="eb-frames" id="eb-frames"></div><i id="eb-playhead"></i></div>
          </div>
          <div class="cm-grid2">
            <div class="cm-card">
              <h4>Pose library <small>adds after the selected pose</small></h4>
              <div class="eb-lib" id="eb-lib">${POSES.map((p, i) => `<button class="eb-pose" data-pose="${i}">${esc(p.name)}</button>`).join('')}</div>
            </div>
            <div class="cm-card" id="eb-edit"></div>
          </div>
        </div>
      </div>
      <div class="cm-card">
        <h4>My emotes <small>${data.emotes.length} / ${data.max}${data.max < data.maxPlus ? ` · ${data.maxPlus} with Slime+` : ''}</small></h4>
        <p>The <b>active</b> emote plays in game with the <b>Custom Emote</b> key (default <b>H</b>). Other Slime Client players see it too.</p>
        <div class="cm-list" id="eb-mine">${data.emotes.length ? data.emotes.map((e) => `
          <div class="cm-li ${data.active === e.id ? 'eb-active' : ''}"><b>${esc(e.name)}</b>
            <span>${e.frames.length} poses · ${(e.frames.reduce((s, f) => s + f.d, 0) / 1000).toFixed(1)} s${e.loop ? ' · loops' : ''}</span>
            ${data.active === e.id ? '<em class="eb-tag">Active</em>' : `<button class="btn" data-use="${e.id}">Make active</button>`}
            <button class="btn" data-edit="${e.id}">Edit</button>
            <button class="btn danger" data-del="${e.id}">Delete</button></div>`).join('') : '<div class="cm-muted">Nothing saved yet – build one above and press Save.</div>'}</div>
      </div>`;
    makePreview(root.querySelector('#eb-canvas'));
    frames(); editor(); lenText();
    wire();
  }

  function lenText() { const el = root.querySelector('#eb-len'); if (el) el.textContent = `${draft.frames.length} poses · ${(total() / 1000).toFixed(1)} s`; }

  function frames() {
    const T = total();
    root.querySelector('#eb-frames').innerHTML = draft.frames.map((f, i) => `
      <div class="eb-frame ${i === sel ? 'on' : ''}" data-f="${i}" style="flex:${f.d} 0 0">
        <b>${esc(f.n || `Pose ${i + 1}`)}</b>
        <span>${(f.d / 1000).toFixed(2)} s</span>
        <i class="eb-grip" data-grip="${i}" title="Drag to change the time"></i>
      </div>`).join('');
    root.querySelector('#eb-frames').title = `${(T / 1000).toFixed(1)} s`;
  }

  function editor() {
    const f = draft.frames[sel];
    root.querySelector('#eb-edit').innerHTML = `
      <h4>${esc(f.n || `Pose ${sel + 1}`)} <small>pose ${sel + 1} of ${draft.frames.length}</small></h4>
      <div class="eb-parts">${PARTS.map(([k, n]) => `<button class="chip ${k === part ? 'on' : ''}" data-part="${k}">${n}</button>`).join('')}</div>
      ${AX.map(([a, n], j) => `<label class="eb-slider"><span>${n}</span><input type="range" min="-180" max="180" step="1" value="${f.p[part][j]}" data-ax="${j}"><b>${f.p[part][j]}°</b></label>`).join('')}
      <label class="eb-slider"><span>Time to next pose</span><input type="range" min="50" max="3000" step="50" value="${f.d}" id="eb-d"><b>${(f.d / 1000).toFixed(2)} s</b></label>
      <div class="eb-tools">
        <button class="btn" data-t="left" ${sel ? '' : 'disabled'}>◀ Move</button>
        <button class="btn" data-t="right" ${sel < draft.frames.length - 1 ? '' : 'disabled'}>Move ▶</button>
        <button class="btn" data-t="dup">Duplicate</button>
        <button class="btn" data-t="mirror">Mirror</button>
        <button class="btn" data-t="reset">Reset part</button>
        <button class="btn danger" data-t="del" ${draft.frames.length > 2 ? '' : 'disabled'}>Remove</button>
      </div>`;
  }

  const touch = () => { dirty = true; lenText(); };
  const restart = () => { startAt = performance.now(); };

  function wire() {
    root.querySelector('#eb-play').onclick = (e) => { playing = !playing; e.target.textContent = playing ? 'Pause' : 'Play'; restart(); };
    root.querySelector('#eb-loopin').onchange = (e) => { draft.loop = e.target.checked; touch(); restart(); };
    root.querySelector('#eb-name').oninput = (e) => { draft.name = e.target.value; dirty = true; };
    root.querySelector('#eb-new').onclick = () => {
      if (dirty && !confirm('Start a new emote? Unsaved changes are lost.')) return;
      draft = newDraft(); sel = 0; dirty = false; render(root);
    };
    root.querySelector('#eb-save').onclick = save;
    root.querySelector('#eb-lib').onclick = (e) => {
      const b = e.target.closest('[data-pose]'); if (!b) return;
      if (draft.frames.length >= ((data && data.frames) || 24)) return toast(`An emote can have ${(data && data.frames) || 24} poses at most.`, 'error');
      const p = POSES[+b.dataset.pose];
      draft.frames.splice(sel + 1, 0, { d: 400, n: p.name, p: P(p.p) });
      sel++; touch(); frames(); editor();
    };
    const fr = root.querySelector('#eb-frames');
    fr.onclick = (e) => {
      if (e.target.closest('[data-grip]')) return;
      const b = e.target.closest('[data-f]'); if (!b) return;
      sel = +b.dataset.f; playing = false; root.querySelector('#eb-play').textContent = 'Play'; frames(); editor();
    };
    // drag the right edge of a pose to change its time
    fr.onpointerdown = (e) => {
      const g = e.target.closest('[data-grip]'); if (!g) return;
      e.preventDefault();
      const i = +g.dataset.grip, x0 = e.clientX, d0 = draft.frames[i].d, msPerPx = total() / fr.clientWidth;
      const move = (ev) => {
        draft.frames[i].d = Math.max(50, Math.min(3000, Math.round((d0 + (ev.clientX - x0) * msPerPx * 1.6) / 50) * 50));
        frames(); if (i === sel) editor(); touch();
      };
      const up = () => { window.removeEventListener('pointermove', move); window.removeEventListener('pointerup', up); };
      window.addEventListener('pointermove', move); window.addEventListener('pointerup', up);
    };
    const ed = root.querySelector('#eb-edit');
    ed.oninput = (e) => {
      const f = draft.frames[sel];
      if (e.target.dataset.ax != null) { f.p[part][+e.target.dataset.ax] = +e.target.value; e.target.nextElementSibling.textContent = `${e.target.value}°`; }
      else if (e.target.id === 'eb-d') { f.d = +e.target.value; e.target.nextElementSibling.textContent = `${(f.d / 1000).toFixed(2)} s`; frames(); }
      if (playing) { playing = false; root.querySelector('#eb-play').textContent = 'Play'; }
      touch();
    };
    ed.onclick = (e) => {
      const pb = e.target.closest('[data-part]');
      if (pb) { part = pb.dataset.part; return editor(); }
      const t = e.target.closest('[data-t]'); if (!t) return;
      const fs = draft.frames, f = fs[sel];
      switch (t.dataset.t) {
        case 'left': [fs[sel - 1], fs[sel]] = [fs[sel], fs[sel - 1]]; sel--; break;
        case 'right': [fs[sel + 1], fs[sel]] = [fs[sel], fs[sel + 1]]; sel++; break;
        case 'dup': if (fs.length < ((data && data.frames) || 24)) { fs.splice(sel + 1, 0, clone(f)); sel++; } break;
        case 'mirror': {
          // left ↔ right, and turns/sideways flip
          const m = (a) => [a[0], -a[1], -a[2]];
          f.p = { h: m(f.p.h), b: m(f.p.b), ra: m(f.p.la), la: m(f.p.ra), rl: m(f.p.ll), ll: m(f.p.rl) };
          break;
        }
        case 'reset': f.p[part] = [0, 0, 0]; break;
        case 'del': if (fs.length > 2) { fs.splice(sel, 1); sel = Math.min(sel, fs.length - 1); } break;
      }
      touch(); frames(); editor();
    };
    root.querySelector('#eb-mine').onclick = async (e) => {
      const b = e.target.closest('button'); if (!b) return;
      try {
        if (b.dataset.use) { data = await req('POST', '/api/emotes/custom/use', { id: b.dataset.use }); toast('Active emote changed.'); return render(root); }
        if (b.dataset.edit) {
          if (dirty && !confirm('Open this emote? Unsaved changes are lost.')) return;
          const em = data.emotes.find((x) => x.id === b.dataset.edit);
          draft = { id: em.id, name: em.name, loop: em.loop, frames: em.frames.map((f, i) => ({ d: f.d, n: `Pose ${i + 1}`, p: P(f.p) })) };
          sel = 0; dirty = false; playing = true; return render(root);
        }
        if (b.dataset.del) {
          const em = data.emotes.find((x) => x.id === b.dataset.del);
          if (!confirm(`Delete "${em.name}"? This cannot be undone.`)) return;
          data = await req('POST', '/api/emotes/custom/delete', { id: em.id });
          if (draft.id === em.id) { draft.id = null; }
          toast('Emote deleted.');
          return render(root);
        }
      } catch (err) { toast(cleanError(err), 'error'); }
    };
  }

  async function save() {
    const btn = root.querySelector('#eb-save');
    if ((draft.name || '').trim().length < 2) { root.querySelector('#eb-name').focus(); return toast('Give your emote a name first.', 'error'); }
    btn.disabled = true;
    try {
      const r = await req('POST', '/api/emotes/custom/save', { id: draft.id, name: draft.name.trim(), loop: draft.loop, frames: draft.frames.map((f) => ({ d: f.d, p: f.p })) });
      draft.id = r.saved; dirty = false;
      toast(r.active === r.saved ? 'Saved – press H in game to play it!' : 'Emote saved.');
      if (window.sfx) window.sfx.show('questclaim');
      render(root);
    } catch (e) { toast(cleanError(e), 'error'); btn.disabled = false; }
  }

  window.EB = { render, poseAt: (d, ms) => { const keep = draft; draft = d; try { return poseAt(ms); } finally { draft = keep; } }, POSES };
})();
