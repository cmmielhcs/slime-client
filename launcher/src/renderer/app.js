/* Slime Client – launcher UI */
const api = window.slime;
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const STEVE = 'https://textures.minecraft.net/texture/1a4af718455d4aab528e7a61f86fa25e6a369d1768dcb13f7df319a713eb810b';
const CHECK = '<svg viewBox="0 0 24 24"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>';
const GIFT_ICON = '<svg viewBox="0 0 24 24"><path d="M4 11h16v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1zM3 7h18v4H3zM12 7v14M12 7S10.5 3 8 3a2 2 0 0 0 0 4M12 7s1.5-4 4-4a2 2 0 0 1 0 4"/></svg>';

const state = {
  profile: null, settings: null, info: null, catalog: null, versions: [], skin: null,
  busy: false, running: false,
  mods: { kind: 'mod', tab: 'discover', sort: 'relevance', source: 'all', query: '', offset: 0, total: 0, installed: [] },
  wardrobeTab: 'capes',
  account: null, // { online, user: { name, points, rank, owner, owned, equipped, plusPrice }, error }
  packs: { list: [], tab: 'mine', query: '', offset: 0, total: 0, loadedFor: null },
};

// ===================================================================== helpers
function toast(msg, type = 'ok') {
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.innerHTML = '<i></i><span></span>';
  el.querySelector('span').textContent = msg;
  $('#toasts').append(el);
  setTimeout(() => { el.classList.add('out'); setTimeout(() => el.remove(), 400); }, 3600);
}
const cleanError = (e) => String(e && e.message ? e.message : e).replace(/^Error invoking remote method '[^']+': (Error: )?/, '');
const fmt = (n) => (n >= 1e6 ? (n / 1e6).toFixed(1).replace(/\.0$/, '') + 'M' : n >= 1e3 ? Math.round(n / 1e3) + 'K' : String(n));
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const loadImage = (src) => new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = rej; i.src = src; });

async function saveSettings(patch) {
  state.settings = await api.settings.set(patch);
  return state.settings;
}

function initSeg(seg, onChange, attr = 'tab') {
  const pill = $('.seg-pill', seg);
  const move = () => {
    const a = $('button.active', seg);
    if (!a) return;
    pill.style.width = a.offsetWidth + 'px';
    pill.style.transform = `translateX(${a.offsetLeft}px)`;
  };
  $$('button', seg).forEach((b) => b.addEventListener('click', () => {
    if (b.classList.contains('active')) return;
    $$('button', seg).forEach((x) => x.classList.toggle('active', x === b));
    move();
    onChange(b.dataset[attr]);
  }));
  new ResizeObserver(move).observe(seg);
  seg.setActive = (v) => { $$('button', seg).forEach((x) => x.classList.toggle('active', x.dataset[attr] === v)); move(); };
  requestAnimationFrame(move);
  return seg;
}

// ===================================================================== background
// drawn by backgrounds.js (Settings → Background)

// ===================================================================== window chrome
$$('[data-win]').forEach((b) => b.addEventListener('click', () => api.window[b.dataset.win]()));

// ===================================================================== skin helpers
async function headFromSkin(src, size = 64) {
  const img = await loadImage(src);
  const c = document.createElement('canvas');
  c.width = c.height = size;
  const g = c.getContext('2d');
  g.imageSmoothingEnabled = false;
  g.drawImage(img, 8, 8, 8, 8, 0, 0, size, size);
  // old 64×32 skins often fill the hat layer with solid black – Minecraft ignores a hat without any
  // transparency on those, so do the same
  let hat = true;
  if (img.height === 32) {
    const t = document.createElement('canvas');
    t.width = t.height = 8;
    t.getContext('2d').drawImage(img, 40, 8, 8, 8, 0, 0, 8, 8);
    const px = t.getContext('2d').getImageData(0, 0, 8, 8).data;
    hat = px.some((v, i) => i % 4 === 3 && v < 255);
  }
  if (hat) g.drawImage(img, 40, 8, 8, 8, 0, 0, size, size);
  return c.toDataURL();
}

function makeViewer(canvas, opts = {}) {
  const parent = canvas.parentElement;
  const viewer = new skinview3d.SkinViewer({ canvas, width: parent.clientWidth, height: parent.clientHeight });
  viewer.fov = 38;
  viewer.zoom = opts.zoom ?? 0.82;
  viewer.autoRotate = true;
  viewer.autoRotateSpeed = opts.speed ?? 0.55;
  viewer.controls.enableZoom = false;
  viewer.controls.enablePan = false;
  viewer.animation = new skinview3d.IdleAnimation();
  viewer.globalLight.intensity = 2.6;
  viewer.cameraLight.intensity = 0.9;
  viewer.playerObject.rotation.y = opts.rotation ?? 0.5;
  new ResizeObserver(() => {
    const r = canvas.parentElement.getBoundingClientRect();
    const hgt = canvas.getBoundingClientRect().height || r.height;
    if (r.width > 0 && hgt > 0) viewer.setSize(r.width, hgt);
  }).observe(parent);
  return viewer;
}

let homeViewer, wardrobeViewer;

function capeById(id) { return state.catalog.capes.find((c) => c.id === id); }
function shieldById(id) { return state.catalog.shields.find((c) => c.id === id); }

let capeAnim = null;

// The vanilla elytra silhouette (same rule as the mod's ElytraShape.java / tools/elytra-shape.js): a cape texture whose
// elytra region (u 22-46, v 0-22) is empty or a filled block gets only the back face (u 36-46) painted in the wing
// shape from the back of the cape, with thin darker edges – instead of a fat block or nothing.
const ELYTRA_SHAPE = [
  '...........#########.......', '............##.............', '..............########.....', '..............#########....',
  '...............#########...', '...............#########...', '...............#########...', '...............##########..',
  '...............##########..', '...............##########..', '...............##########..', '..#.............##########.',
  '..#.............##########.', '..#.............##########.', '..#.............##########.', '..#.............##########.',
  '..#..............#########.', '..#..............#########.', '..#..............#########.', '..#...............########.',
  '..#...............########.', '..#................#######.',
];
/** Fixes the elytra of a cape texture on canvas `c` in place; `force` repaints it even when it looks fine. */
function shapeElytra(c, force) {
  const W = c.width, s = W / 64;
  if (!Number.isInteger(s) || c.height * 2 !== W) return false;
  const g = c.getContext('2d', { willReadFrequently: true }), im = g.getImageData(0, 0, W, c.height), d = im.data;
  const at = (x, y) => (y * W + x) * 4, inShape = (u, v) => ELYTRA_SHAPE[v][u - 20] === '#';
  let inside = 0, inOp = 0, outside = 0, outOp = 0;
  for (let v = 0; v < 22; v++) for (let u = 22; u < 46; u++) {
    const ins = inShape(u, v);
    for (let yy = 0; yy < s; yy++) for (let xx = 0; xx < s; xx++) {
      const op = d[at(u * s + xx, v * s + yy) + 3] > 16;
      if (ins) { inside++; if (op) inOp++; } else { outside++; if (op) outOp++; }
    }
  }
  if (!force && !(inOp < inside * 0.25 || outOp > outside * 0.12)) return false;
  let R = 0, G = 0, B = 0, n = 0;
  for (let y = s; y < 17 * s; y++) for (let x = s; x < 11 * s; x++) { const i = at(x, y); if (d[i + 3] > 100) { R += d[i]; G += d[i + 1]; B += d[i + 2]; n++; } }
  const ar = n ? (R / n) | 0 : 60, ag = n ? (G / n) | 0 : 60, ab = n ? (B / n) | 0 : 60;
  for (let v = 0; v < 22; v++) for (let u = 22; u < 46; u++) {
    const ins = inShape(u, v);
    for (let yy = 0; yy < s; yy++) for (let xx = 0; xx < s; xx++) {
      const i = at(u * s + xx, v * s + yy);
      if (!ins) { d[i] = d[i + 1] = d[i + 2] = d[i + 3] = 0; continue; }
      let r, gg, b;
      if (u < 36 || v < 2) { const f = u < 36 && v >= 2 ? 0.55 : 0.75; r = (ar * f) | 0; gg = (ag * f) | 0; b = (ab * f) | 0; }
      else {
        const fx = (u - 36) * s + xx, fy = (v - 2) * s + yy;
        const j = at(s + Math.min(10 * s - 1, fx), s + Math.min(16 * s - 1, Math.floor((fy * 16) / 20)));
        if (d[j + 3] > 100) { r = d[j]; gg = d[j + 1]; b = d[j + 2]; } else { r = ar; gg = ag; b = ab; }
        if (fy % (2 * s) === 0) { r = (r * 0.9) | 0; gg = (gg * 0.9) | 0; b = (b * 0.9) | 0; }
        if (fy < s * 0.75) { r += ((255 - r) * 0.18) | 0; gg += ((255 - gg) * 0.18) | 0; b += ((255 - b) * 0.18) | 0; }
      }
      d[i] = r; d[i + 1] = gg; d[i + 2] = b; d[i + 3] = 255;
    }
  }
  g.putImageData(im, 0, 0);
  return true;
}
/** A cape picture (url, image or canvas) with a proper elytra, for the 3D elytra previews (cached per picture). */
const elytraShaped = new Map();
function withElytraShape(src) {
  if (!elytraShaped.has(src)) {
    elytraShaped.set(src, (typeof src === 'string' ? loadImage(src) : Promise.resolve(src)).then((img) => {
      const c = document.createElement('canvas');
      c.width = img.naturalWidth || img.width; c.height = img.naturalHeight || img.height;
      c.getContext('2d').drawImage(img, 0, 0);
      return shapeElytra(c) ? c : img;
    }).catch(() => src));
    if (elytraShaped.size > 200) elytraShaped.delete(elytraShaped.keys().next().value);
  }
  return elytraShaped.get(src);
}

function applyCapeToViewers() {
  const cos = state.settings.cosmetics;
  const found = capeById(cos.cape);
  const cape = found && owns('capes', found) ? found : null;
  const load = (src) => {
    for (const v of [homeViewer, wardrobeViewer]) {
      if (!v) continue;
      const elytra = v === wardrobeViewer && $('#elytra-preview').checked;
      if (src && elytra) withElytraShape(src).then((s) => { if ($('#elytra-preview').checked) v.loadCape(s, { backEquipment: 'elytra' }); });
      else if (src) v.loadCape(src, { backEquipment: 'cape' });
      else v.loadCape(null);
    }
  };
  clearInterval(capeAnim);
  capeAnim = null;
  load(cape ? cape.image : null);
  if (cape && cape.images) {
    // mythic cape: play its frames on the 3D models too
    Promise.all(cape.images.map(loadImage)).then((frames) => {
      if (capeById(state.settings.cosmetics.cape) !== cape) return;
      const ms = cape.frameMs || FRAME_MS;
      capeAnim = setInterval(() => load(frames[Math.floor(Date.now() / ms) % frames.length]), ms);
    });
  }
  $('#home-cape').textContent = cape ? `${cape.name} cape` : 'No cape';
  dressHome();
}

// The home avatar wears everything you have on in game: wings, shield, bandana / halo, pet and aura
// (the cape comes from applyCapeToViewers). Death effects and emotes only play in game, so they are left out.
const HOME_WEAR = ['wings', 'shields', 'bandanas', 'companions', 'auras', 'capes', 'armors'];
let homeDressKey = '';
function dressHome() {
  if (!homeViewer || !window.dress || !state.catalog) return;
  const cos = state.settings.cosmetics || {};
  const list = [];
  for (const type of HOME_WEAR) {
    const id = cos[TYPE_KEY[type]];
    const item = id && id !== 'none' ? (state.catalog[type] || []).find((i) => i.id === id) : null;
    if (item && owns(type, item)) list.push([type, item]);
  }
  const key = list.map(([t, i]) => `${t}:${i.id}`).join(',') + '|' + (cos.companionLeft === true) + '|' + (cos.cape || '');
  if (key === homeDressKey) return;
  homeDressKey = key;
  window.dress(homeViewer, list.length ? 'bundle' : null, list, { left: cos.companionLeft === true });
}

async function showHead() {
  const head = state.skin ? await headFromSkin(state.skin) : state.catalog.icon;
  $('#rail-head').src = head;
  $('#account-head').src = head;
}

function showSkinOnViewers() {
  if (!state.skin) return;
  const model = state.profile.slim ? 'slim' : 'default';
  for (const v of [homeViewer, wardrobeViewer]) if (v) v.loadSkin(state.skin, { model });
}

// ===================================================================== skin changer
const skinPick = { image: null, variant: 'classic', name: '' };
let skinViewer = null;
const skinVariant = initSeg($('#skin-variant'), (v) => { skinPick.variant = v; previewPick(); }, 'v');

function previewPick() {
  if (skinPick.image) skinViewer.loadSkin(skinPick.image, { model: skinPick.variant === 'slim' ? 'slim' : 'default' });
  $('#skin-pick-name').textContent = skinPick.name;
  const current = skinPick.image === state.skin && (skinPick.variant === 'slim') === !!state.profile.slim;
  $('#skin-apply').disabled = !skinPick.image || current;
  $('span', $('#skin-apply')).textContent = current ? 'This is your skin' : 'Apply skin';
  $$('.skin-tile').forEach((t) => t.classList.toggle('active', t.skin.image === skinPick.image));
}

function pickSkin(image, variant, name) {
  Object.assign(skinPick, { image, variant, name });
  skinVariant.setActive(variant);
  previewPick();
}

async function renderSkinLibrary() {
  const lib = await api.skins.library().catch(() => []);
  const cur = state.skin ? [{ id: 'current', image: state.skin, variant: state.profile.slim ? 'slim' : 'classic', name: 'Current' }] : [];
  const items = [...cur, ...lib.filter((s) => s.image !== state.skin)];
  const box = $('#skin-library');
  box.innerHTML = '';
  for (const s of items) {
    const t = document.createElement('button');
    t.className = 'skin-tile';
    t.skin = s;
    t.innerHTML = `<img alt="" /><span></span>${s.id === 'current' ? '<i class="tag">ON</i>' : '<i class="rm" title="Remove"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></i>'}`;
    $('span', t).textContent = s.name;
    headFromSkin(s.image, 40).then((h) => ($('img', t).src = h));
    t.addEventListener('click', async (e) => {
      if (e.target.closest('.rm')) {
        await api.skins.forget(s.id);
        t.remove();
        return;
      }
      pickSkin(s.image, s.variant, s.name);
    });
    box.append(t);
  }
  if (!lib.length) box.insertAdjacentHTML('beforeend', '<div class="skin-empty">Skins you apply are kept here, so you can switch back in one click.</div>');
  previewPick();
}

function openSkin() {
  if (!state.profile) return;
  $('#skin-modal').classList.add('open');
  if (!skinViewer) {
    skinViewer = makeViewer($('#skin-preview'), { zoom: 0.84, speed: 0.6, rotation: 0.5 });
    skinViewer.autoRotate = true;
  }
  pickSkin(state.skin, state.profile.slim ? 'slim' : 'classic', 'Current skin');
  renderSkinLibrary();
}
const closeSkin = () => $('#skin-modal').classList.remove('open');
$$('[data-skin-open]').forEach((b) => b.addEventListener('click', openSkin));
$('#skin-close').addEventListener('click', closeSkin);
$('#skin-modal').addEventListener('mousedown', (e) => e.target.id === 'skin-modal' && closeSkin());

// Skindex: a window of its own; a skin picked there arrives here ready to apply
$('#skin-catalog').addEventListener('click', () => api.skins.catalog());

// 2.34: the pixel editor – change the skin shown here, or draw a new one; the result comes back ready to apply
const skinEditDone = (image, variant, name) => {
  pickSkin(image, variant, name);
  toast(`${name} is ready – hit Apply skin to wear it`);
};
$('#skin-edit').addEventListener('click', () => SkinEditor.open({ image: skinPick.image || state.skin, variant: skinPick.variant, name: skinPick.name }, skinEditDone));
$('#skin-new').addEventListener('click', () => SkinEditor.open({ variant: skinPick.variant }, skinEditDone));

/** Slim (3 px) arms leave the outer column of the right arm empty – that's how the skin tells us. */
async function guessVariant(image) {
  try {
    const img = await loadImage(image);
    if (img.height < 64) return 'classic';
    const c = document.createElement('canvas');
    c.width = 64; c.height = 64;
    const g = c.getContext('2d');
    g.drawImage(img, 0, 0);
    return g.getImageData(54, 20, 1, 1).data[3] === 0 ? 'slim' : 'classic';
  } catch {
    return skinPick.variant;
  }
}

api.skins.onPicked(async (p) => {
  if (p.error) return toast(p.error, 'error');
  if (!$('#skin-modal').classList.contains('open')) openSkin();
  pickSkin(p.image, await guessVariant(p.image), p.name);
  toast(`${p.name} from Skindex – hit Apply skin to wear it`);
});

$('#skin-upload').addEventListener('click', async () => {
  try {
    const r = await api.skins.pick();
    // a file does not say which arm model it was made for; keep the current choice
    if (r) pickSkin(r.image, skinPick.variant, r.name);
  } catch (e) {
    toast(cleanError(e), 'error');
  }
});

async function loadPlayerSkin() {
  const btn = $('#skin-player-go'), name = $('#skin-player').value.trim();
  if (!name || btn.classList.contains('loading')) return;
  btn.classList.add('loading');
  try {
    const r = await api.skins.player(name);
    pickSkin(r.image, r.variant, `${r.name}'s skin`);
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
}
$('#skin-player-go').addEventListener('click', (e) => { e.preventDefault(); loadPlayerSkin(); });
$('#skin-player').addEventListener('keydown', (e) => e.key === 'Enter' && loadPlayerSkin());

$('#skin-apply').addEventListener('click', async () => {
  const btn = $('#skin-apply');
  if (btn.classList.contains('loading') || !skinPick.image) return;
  btn.classList.add('loading');
  try {
    const name = skinPick.name.replace(/^Current skin$/, 'Skin');
    const prev = state.skin ? { image: state.skin, variant: state.profile.slim ? 'slim' : 'classic' } : null;
    const profile = await api.skins.apply(skinPick.image, skinPick.variant, name, prev);
    state.profile = profile || { ...state.profile, slim: skinPick.variant === 'slim' };
    state.skin = skinPick.image;
    showSkinOnViewers();
    await showHead();
    closeSkin();
    toast(state.running ? 'Skin changed – restart Minecraft to see it in-game.' : 'Skin changed!');
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
});

// ===================================================================== boot & login
async function boot() {
  const [catalog, settings, info] = await Promise.all([api.cosmetics.catalog(), api.settings.get(), api.app.info()]);
  // 2.41: Launcher performance (perf.js already started with the copy in localStorage; the saved setting wins)
  if (window.Perf && settings.launcherPerf) Perf.set(settings.launcherPerf);
  // 2.30: the start animation plays on the splash while the sign-in loads (startintro.js; 'off' = the plain logo)
  let intro = Promise.resolve();
  try { if (window.StartIntro) intro = StartIntro.boot(settings); } catch {}
  // the offline edition: no friends, quests or gifts (they need the Slime server); the rest stays
  document.body.classList.toggle('offline-edition', Boolean(info.offline));
  Object.assign(state, { catalog, settings, info });
  // 2.38: the chosen language first, so nothing shows in English for a moment
  if (window.I18N && settings.lang && settings.lang !== 'en') { try { await I18N.set(settings.lang); } catch {} }
  applyTheme(settings.theme);
  applyFont(settings.font);
  $$('.tb-logo, .brand-icon').forEach((i) => (i.src = catalog.icon));
  // only a splash shows while the saved sign-in loads – the sign-in screen appears only if there is none
  const profile = await api.auth.restore().catch(() => null);
  await intro;
  const splash = $('#splash');
  splash.classList.add('leaving');
  setTimeout(() => splash.classList.add('hidden'), 400);
  // 2.38: a brand-new player gets the welcome setup first (files, language, account, modules, mods, look); a player who
  // is already signed in never sees it
  if (profile) {
    if (!settings.welcomeDone) saveSettings({ welcomeDone: true });
    enterApp(profile);
  } else if (!settings.welcomeDone && window.Welcome) Welcome.open();
  else $('#login').classList.remove('hidden');
}

$('#login-btn').addEventListener('click', async () => {
  const btn = $('#login-btn');
  if (btn.classList.contains('loading')) return;
  btn.classList.add('loading');
  $('span', btn).textContent = 'Waiting for Microsoft...';
  try {
    const profile = await api.auth.login();
    enterApp(profile);
  } catch (e) {
    const msg = cleanError(e);
    toast(/cancel|closed/i.test(msg) ? 'Sign-in was cancelled.' : msg, 'error');
  } finally {
    btn.classList.remove('loading');
    $('span', btn).textContent = 'Sign in with Microsoft';
  }
});

async function enterApp(profile) {
  state.profile = profile;
  const login = $('#login');
  if (!login.classList.contains('hidden')) {
    login.classList.add('leaving');
    await sleep(500);
  }
  login.classList.add('hidden');
  login.classList.remove('leaving');
  $('#app').classList.remove('hidden');

  state.skin = await api.auth.skin(profile.skinUrl || STEVE).catch(() => null);
  await showHead();
  $('#account-name').textContent = profile.name;
  $('#home-name').textContent = profile.name;
  const hour = new Date().getHours();
  $('#greet').textContent = `${hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening'}, ${profile.name}`;

  if (!homeViewer) {
    homeViewer = makeViewer($('#home-skin'), { zoom: 0.78, rotation: 0.6 });
    wardrobeViewer = makeViewer($('#wardrobe-skin'), { zoom: 0.86, speed: 0.8, rotation: Math.PI * 0.85 });
    // "Spin": the wardrobe avatar turns by itself unless switched off (remembered on this PC)
    let spin = true;
    try { spin = localStorage.getItem('wardrobeSpin') !== '0'; } catch {}
    wardrobeViewer.autoRotate = spin;
    $('#spin-preview').checked = spin;
  }
  showSkinOnViewers();

  $('#stat-boost').textContent = state.info.boostMods.length;
  $('#app-version').textContent = 'v' + state.info.version;
  initSettings();
  const acc = await refreshAccount();
  applyCapeToViewers();
  // after the splash has faded: the daily bonus, then any gifts that arrived while you were away
  // the daily bonus is the login streak now: its own popup with the coming days and milestones
  if (acc.dailyBonus) setTimeout(() => (window.R ? R.streakPopup(acc.dailyBonus, showReceivedGifts) : celebrateDaily(acc.dailyBonus, showReceivedGifts)), 700);
  else setTimeout(showReceivedGifts, 900);
  // new quests this week: their own little show once the other ones are over
  setTimeout(checkNewQuests, acc.dailyBonus ? 7000 : 2600);
  // 2.30.1: a new player is offered the client tour once the welcome shows are over
  if (window.TOUR) setTimeout(() => TOUR.maybeOffer(state.settings), acc.dailyBonus ? 9000 : 4000);
  await loadPacks();
  loadVersions();
  state.running = await api.game.running();
  if (state.running) setPlay('running');
}

// ===================================================================== navigation
// 2.28: the rail has Home, four groups and Settings; a group's pages are tabs at the top of the page (#subnav)
const lastInGroup = {};
function go(page) {
  const sub = $(`#subnav [data-page="${page}"]`), group = sub ? sub.dataset.grp : null;
  // the rail indicator's place is read before anything changes, so it does not force a layout of the new page
  const btn = group ? $(`.rail-group[data-group="${group}"]`) : $(`.rail .rail-btn[data-page="${page}"]`);
  const btnTop = btn ? btn.offsetTop : 0;
  $$('.rail-btn[data-page]').forEach((b) => b.classList.toggle('active', b.dataset.page === page));
  $$('.rail-group').forEach((b) => b.classList.toggle('active', b.dataset.group === group));
  $$('#subnav .sub-btn').forEach((b) => b.classList.toggle('shown', b.dataset.grp === group));
  $('main').classList.toggle('has-sub', !!group);
  if (group) lastInGroup[group] = page;
  $$('.page').forEach((p) => p.classList.toggle('active', p.id === `page-${page}`));
  $('#rail-avatar').classList.toggle('active', page === 'profile');
  $('.rail-indicator').style.opacity = btn ? '' : '0';
  if (btn) $('.rail-indicator').style.transform = `translateY(${btnTop - 18}px)`;
  if (page !== 'wardrobe') capeSeenNow = null; // decided capes seen on this visit are hidden from the next one
  if (page === 'profile' && window.P) P.open();
  if (page === 'shop' && window.L) L.shopOpened();
  if (page === 'mods') refreshMods();
  if (page === 'shop' || page === 'wardrobe') refreshAccount(false, { quiet: true });
  if (page === 'friends') refreshFriends();
  if (page === 'quests') refreshQuests();
  if (page === 'packs') renderPacks();
  if (page === 'rewards' && window.R) R.openRewards();
  if (page === 'clips' && window.R) R.renderClips();
  if (page === 'servers' && window.SB) SB.open();
  if (page === 'hideout' && window.Hideouts) Hideouts.open();
  if (page === 'shop' && window.Hideouts) Hideouts.refreshShop();
  if (page === 'community' && window.CM) CM.open();
  if (page === 'quests' && window.ACH) ACH.load();
}
$$('[data-page]').forEach((b) => b.addEventListener('click', () => go(b.dataset.page)));
$$('.rail-group').forEach((b) => b.addEventListener('click', () => go(lastInGroup[b.dataset.group] || $(`#subnav [data-grp="${b.dataset.group}"]`).dataset.page)));
// a group shows a dot when one of its pages has one (friend requests, quests to claim …)
{
  const dots = () => $$('.rail-group').forEach((g) => {
    const on = $$(`#subnav [data-grp="${g.dataset.group}"] .rail-dot`).some((d) => !d.classList.contains('hidden'));
    $('.rail-dot', g).classList.toggle('hidden', !on);
  });
  const mo = new MutationObserver(dots);
  $$('#subnav .rail-dot').forEach((d) => mo.observe(d, { attributes: true, attributeFilter: ['class'] }));
  dots();
}

// ===================================================================== versions
async function loadVersions() {
  try {
    state.versions = await api.versions.list();
  } catch (e) {
    toast('Could not load the version list. Are you online?', 'error');
  }
  updateVersionUI();
}

function versionBadge(v) {
  if (!v) return '';
  if (v.slime) return '<span class="badge">Slime Mods</span>';
  if (v.fabric) return '<span class="badge alt">FPS Boost</span>';
  return '<span class="badge plain">Vanilla</span>';
}

function updateVersionUI() {
  const pack = selectedPack();
  const id = state.settings.version;
  const v = state.versions.find((x) => x.id === id) || { id, slime: state.info.slimeVersions.includes(id), fabric: true };
  $('#version-label').textContent = pack ? pack.name : id;
  $('.vb-text small').textContent = pack ? `Modpack · ${pack.mc}` : 'Version';
  const badge = $('#version-badge');
  badge.className = 'badge' + (pack ? ' pack' : v.slime ? '' : v.fabric ? ' alt' : ' plain');
  badge.textContent = pack ? LOADER_NAME[pack.loader] : v.slime ? 'Slime Mods' : v.fabric ? 'FPS Boost' : 'Vanilla';
  $$('.v-current').forEach((e) => (e.textContent = profileLabel()));
  showModuleCount(pack);
  refreshWavey();
}

/** "In-game modules": how many the Slime mod has on the picked version (a modpack: its version, if it has the mod). */
function showModuleCount(pack) {
  const el = $('#stat-modules');
  if (!el) return;
  let counts = {};
  try { counts = JSON.parse(el.dataset.counts || '{}'); } catch {}
  const mc = pack ? pack.mc : state.settings.version;
  const jar = (state.info.slimeJars || {})[mc];
  const n = pack && pack.slimeMod === false ? 0 : jar ? counts[jar] : 0;
  el.textContent = n == null ? el.textContent : n;
  el.parentElement.title = n ? `Slime Client modules on Minecraft ${mc}` : `The Slime mod isn't available on ${mc}`;
}

// ---------------------------------------------------------------- modpacks as the active instance
const LOADER_NAME = { fabric: 'Fabric', quilt: 'Quilt', forge: 'Forge', neoforge: 'NeoForge', vanilla: 'Vanilla' };
const selectedPack = () => (state.packs.list || []).find((p) => p.id === state.settings.pack) || null;
/** The instance the Mods page and Play work on: the selected modpack ("pack:<id>"), else the selected version. */
const profileKey = () => (selectedPack() ? `pack:${selectedPack().id}` : state.settings.version);
const profileLabel = () => (selectedPack() ? selectedPack().name : state.settings.version);
const profileLoader = () => (selectedPack() ? selectedPack().loader : 'fabric');

async function loadPacks() {
  try {
    const r = await api.packs.list();
    state.packs.list = r.packs;
    state.settings.pack = r.selected;
  } catch {
    state.packs.list = [];
  }
  $('#packs-count').textContent = state.packs.list.length;
}

/** Makes a modpack (or with null the plain version again) what Play starts and the Mods page edits. */
async function selectPack(id) {
  state.settings = await api.packs.select(id);
  updateVersionUI();
  state.mods.loadedFor = null;
  if ($('#page-packs').classList.contains('active') && state.packs.tab === 'mine') renderPacks();
}

// ---------------------------------------------------------------- Wavey Capes one-click add-on
const WAVEY_ID = 'kYuIpRLv'; // modrinth.com/mod/wavey-capes

async function refreshWavey() {
  const box = $('#addon-wavey'), btn = $('#addon-wavey-btn');
  const version = profileKey();
  const fabric = currentVersionInfo().fabric;
  box.classList.toggle('unavailable', !fabric);
  if (!fabric) {
    $('#addon-wavey-sub').textContent = `Needs a mod loader – not available for ${profileLabel()}`;
    btn.className = 'install-btn';
    $('span', btn).textContent = 'Install';
    return;
  }
  const installed = (await api.mods.installed(version)).some((m) => m.id === WAVEY_ID);
  if (version !== profileKey()) return;
  $('#addon-wavey-sub').textContent = installed ? `Installed for ${profileLabel()} – click to remove` : 'Capes that flow with physics – works with Slime capes';
  btn.className = 'install-btn' + (installed ? ' done' : '');
  btn.dataset.act = installed ? 'remove' : 'install';
  $('span', btn).textContent = installed ? 'Installed' : 'Install';
}

$('#addon-wavey-btn').addEventListener('click', async () => {
  const btn = $('#addon-wavey-btn');
  const version = profileKey();
  btn.classList.add('loading');
  try {
    if (btn.dataset.act === 'remove') {
      await api.mods.remove(WAVEY_ID, version);
      toast('Wavey Capes removed');
    } else {
      await api.mods.install(WAVEY_ID, version);
      toast(`Wavey Capes installed for ${profileLabel()}`);
    }
    state.mods.loadedFor = null;
  } catch (err) {
    toast(cleanError(err), 'error');
  }
  btn.classList.remove('loading');
  refreshWavey();
});

function renderVersionList() {
  const q = $('#version-search').value.trim();
  const list = state.versions.filter((v) => !q || v.id.includes(q));
  const featured = list.filter((v) => v.slime);
  const rest = list.filter((v) => !v.slime);
  const pack = selectedPack();
  const packs = (state.packs.list || []).filter((p) => !q || p.name.toLowerCase().includes(q.toLowerCase()) || p.mc.includes(q));
  const packItem = (p) => `
    <button class="version-item ${pack && pack.id === p.id ? 'selected' : ''}" data-pack="${esc(p.id)}">
      <b>${esc(p.name)}</b><small>${esc(p.mc)} · ${p.mods} mods</small>
      <span class="badge pack">${LOADER_NAME[p.loader]}</span>
      <svg class="vi-check" viewBox="0 0 24 24"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>
    </button>`;
  const item = (v) => `
    <button class="version-item ${!pack && v.id === state.settings.version ? 'selected' : ''}" data-v="${esc(v.id)}">
      <b>${esc(v.id)}</b><small>${new Date(v.released).toLocaleDateString('en-US', { year: 'numeric', month: 'short' })}${v.installed ? ' · Installed' : ''}</small>
      ${versionBadge(v)}
      <svg class="vi-check" viewBox="0 0 24 24"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>
    </button>`;
  $('#version-list').innerHTML =
    (packs.length ? `<div class="version-group">Your modpacks</div>${packs.map(packItem).join('')}` : '') +
    (featured.length ? `<div class="version-group">Recommended</div>${featured.map(item).join('')}` : '') +
    (rest.length ? `<div class="version-group">All releases</div>${rest.map(item).join('')}` : '') ||
    '<div class="empty"><b>No versions found</b>Try another search.</div>';
}

function openVersions() {
  if (state.busy || state.running) return toast('Wait until the game has closed to switch versions.');
  $('#version-search').value = '';
  renderVersionList();
  $('#version-modal').classList.add('open');
  setTimeout(() => $('#version-search').focus(), 50);
}
const closeVersions = () => $('#version-modal').classList.remove('open');
$('#version-btn').addEventListener('click', openVersions);
$('#version-close').addEventListener('click', closeVersions);
$('#version-modal').addEventListener('mousedown', (e) => e.target.id === 'version-modal' && closeVersions());
$('#version-search').addEventListener('input', renderVersionList);
addEventListener('keydown', (e) => e.key === 'Escape' && closeVersions());
$('#version-list').addEventListener('click', async (e) => {
  const b = e.target.closest('.version-item');
  if (!b) return;
  $$('.version-item').forEach((x) => x.classList.toggle('selected', x === b));
  if (b.dataset.pack) {
    await selectPack(b.dataset.pack);
    setTimeout(closeVersions, 180);
    return toast(`Switched to the modpack ${selectedPack() ? selectedPack().name : ''}`);
  }
  await saveSettings({ version: b.dataset.v, pack: null });
  updateVersionUI();
  state.mods.loadedFor = null;
  setTimeout(closeVersions, 180);
  toast(`Switched to Minecraft ${b.dataset.v}`);
});

// ===================================================================== play
function setStatus(text, pct) {
  $('#status-text').textContent = text;
  const bar = $('.progress');
  bar.classList.toggle('indeterminate', pct == null);
  $('#progress-fill').style.width = (pct ?? 0) + '%';
  $('#status-pct').textContent = pct == null ? '' : Math.round(pct) + '%';
}

function setPlay(mode) {
  const btn = $('#play-btn');
  btn.classList.toggle('busy', mode === 'busy');
  btn.classList.toggle('running', mode === 'running');
  btn.classList.toggle('stopping', mode === 'stopping');
  $('#play-label').textContent = mode === 'busy' ? 'LAUNCHING' : mode === 'running' ? 'STOP' : mode === 'stopping' ? 'CLOSING' : 'PLAY';
  if (mode === 'running') setStatus('Minecraft is running — press Stop to close it', 100);
  if (mode === 'stopping') setStatus('Closing Minecraft (saving your world)...', null);
  if (mode === 'idle') setStatus('Ready to play', 0);
}

$('#play-btn').addEventListener('click', async () => {
  // while the game runs the same button closes it (Minecraft saves the world on the way out)
  if (state.running && !state.busy) {
    if ($('#play-btn').classList.contains('stopping')) return;
    setPlay('stopping');
    state.stopping = true;
    if (!(await api.game.stop())) { state.stopping = false; setPlay('idle'); }
    return;
  }
  playGame(() => api.game.launch());
});

/** Starts the game with the Play button showing it; `start` launches it (Play, or straight onto a server). */
async function playGame(start) {
  if (state.busy || state.running) return;
  window.sfx.ui('launch');
  state.busy = true;
  setPlay('busy');
  setStatus('Preparing...', null);
  try {
    await start();
    state.running = true;
    setPlay('running');
    shareMyPack(false);
  } catch (e) {
    toast(cleanError(e), 'error');
    window.sfx.ui('error');
    setPlay('idle');
  } finally {
    state.busy = false;
  }
}

api.game.onProgress((p) => {
  if (!state.busy) return;
  setStatus(p.stage, p.percent == null ? null : Math.min(100, p.percent));
});

api.game.onExit(async ({ code, cosmetics, crash, canReport }) => {
  state.canReport = Boolean(canReport);
  state.running = false;
  state.busy = false;
  setPlay('idle');
  if (cosmetics) state.settings.cosmetics = cosmetics;
  await refreshAccount(); // also re-renders wardrobe and shop
  applyCapeToViewers();
  const stopped = state.stopping;
  state.stopping = false;
  if (crash && !stopped) return showCrash(crash);
  if (crashUi.open) closeCrashAssistant(null);
  if (code && code !== 0 && !stopped) {
    if (!state.canReport) return toast(`Minecraft closed unexpectedly (code ${code}).`, 'error');
    const pick = await askChoice({ title: 'Minecraft closed unexpectedly', text: `Exit code ${code}. Send the log to Slime Client so it can be fixed?`, icon: ICON_WARN, warn: true,
      choices: [{ value: 'send', label: 'Send crash report', sub: 'The log and your mod list go to the Slime Client team', primary: true }, { value: null, label: 'Not now', sub: '' }] });
    if (pick === 'send') sendCrashReport();
  }
});

/** Crash reporter: sends the crash report + log to the Slime server (the owner reads them in Settings). */
async function sendCrashReport() {
  try {
    await api.crash.send('');
    toast('Crash report sent – thank you!', 'ok');
  } catch (e) {
    toast(cleanError(e), 'error');
  }
}

// ---------------------------------------------------------------- Slime Crash Assistant (2.26.5)
// Opens the moment the game crashes ("Reading latest.log…"), shows what it read and checked, then the cause –
// a mod, the RAM, the disk, the graphics driver, Java, the PC – with how sure it is, and the fixes.
const crashUi = { open: false, resolve: null };
const CRASH_CAUSES = { mod: 'Cause: a mod', memory: 'Cause: RAM', disk: 'Cause: disk space', driver: 'Cause: graphics driver', overlay: 'Cause: overlay program', java: 'Cause: Java', loader: 'Cause: mod loader too old', pc: 'Cause: PC performance', world: 'Cause: world file', config: 'Cause: settings file', other: 'Cause: outside the game', unknown: 'Cause: unknown' };
const CRASH_CONF = { sure: 'Sure', likely: 'Likely', guess: 'Best guess', unknown: 'Not sure' };
const CRASH_STEPS = [['log', 'Reading latest.log'], ['report', 'Reading the crash report'], ['pc', 'Checking your PC'], ['fix', 'Finding the cause']];
api.game.onCrashCheck?.(() => openCrashAssistant());
function openCrashAssistant() {
  if (crashUi.open) return;
  crashUi.open = true;
  const logo = $('.tb-logo');
  if (logo && logo.src) $('#crash-logo').src = logo.src;
  $('#crash-sub').textContent = 'Minecraft crashed – finding out why…';
  $('#crash-result').classList.add('hidden');
  $('#crash-choices').classList.add('hidden');
  $('#crash-choices').innerHTML = '';
  const ul = $('#crash-steps');
  ul.innerHTML = '';
  CRASH_STEPS.forEach(([id, label], i) => {
    const li = document.createElement('li');
    li.dataset.step = id;
    li.style.animationDelay = `${i * 0.05}s`;
    li.innerHTML = '<i class="cs-ico"></i><b></b><span></span>';
    $('b', li).textContent = `${label}…`;
    ul.append(li);
  });
  $('#crash-modal').classList.add('open');
}
function closeCrashAssistant(value = null) {
  $('#crash-modal').classList.remove('open');
  crashUi.open = false;
  const r = crashUi.resolve;
  crashUi.resolve = null;
  if (r) r(value);
}
$('#crash-close').addEventListener('click', () => closeCrashAssistant(null));
$('#crash-modal').addEventListener('mousedown', (e) => e.target.id === 'crash-modal' && closeCrashAssistant(null));
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && crashUi.open) closeCrashAssistant(null); });
for (const [btn, act] of [['#crash-open-log', 'log'], ['#crash-open-report', 'report']]) {
  $(btn).addEventListener('click', async () => {
    try { const r = await api.game.crashFix(act); if (r && r.ok === false) toast('Could not open the file.', 'error'); } catch (e) { toast(cleanError(e), 'error'); }
  });
}
/** Fills in what was read and found (one step after another – instantly when the analysis was quick) and the choices. */
async function crashAssistant(c, choices) {
  openCrashAssistant();
  const step = (id, text, cls = 'done') => {
    const li = $(`#crash-steps li[data-step="${id}"]`);
    if (!li) return;
    li.className = cls;
    $('b', li).textContent = CRASH_STEPS.find((s) => s[0] === id)[1].replace(/^Reading/, 'Read').replace(/^Checking/, 'Checked').replace(/^Finding/, 'Found');
    $('span', li).textContent = text;
    $('span', li).title = text;
  };
  const wait = () => new Promise((r) => setTimeout(r, 140));
  const rd = c.read || {}, pc = c.pc || {};
  const n = (x) => Number(x || 0).toLocaleString('en-US');
  step('log', rd.latestLog ? `${n(rd.latestLines)} lines` : rd.outputLines ? `not written – read the game's output (${n(rd.outputLines)} lines)` : 'Minecraft wrote none', rd.latestLog || rd.outputLines ? 'done' : 'none');
  await wait();
  step('report', rd.report ? `found · ${n(rd.reportLines)} lines${rd.hsErr ? ' + Java crash file' : ''}` : rd.hsErr ? 'none – but a Java crash file' : 'Minecraft wrote none', rd.report || rd.hsErr ? 'done' : 'none');
  await wait();
  const pcBits = [pc.ramGb && `${pc.ramGb} GB RAM`, pc.allocGb && `${pc.allocGb} GB for Minecraft`, pc.diskFreeGb != null && `${pc.diskFreeGb} GB free disk`].filter(Boolean);
  step('pc', pcBits.join(' · ') || 'done', (c.notes || []).length || ['memory', 'disk', 'pc'].includes(c.cause) ? 'warn' : 'done');
  await wait();
  step('fix', c.cause === 'unknown' || !c.cause ? 'no clear cause' : `${CRASH_CAUSES[c.cause].replace('Cause: ', '')} · ${(CRASH_CONF[c.confidence] || 'Not sure').toLowerCase()}`, c.cause === 'unknown' || !c.cause ? 'none' : 'done');
  $('#crash-sub').textContent = c.cause === 'unknown' ? 'No clear cause found – here is what is known' : 'Here is what made Minecraft crash';
  const res = $('#crash-result');
  res.className = `crash-result c-${c.cause || 'unknown'}`;
  $('#crash-cause').textContent = CRASH_CAUSES[c.cause] || CRASH_CAUSES.unknown;
  const conf = $('#crash-conf');
  conf.className = `crash-conf ${c.confidence || 'unknown'}`;
  conf.textContent = CRASH_CONF[c.confidence] || 'Not sure';
  $('#crash-title').textContent = c.title || 'Minecraft crashed';
  $('#crash-detail').textContent = c.text || c.detail || '';
  const notes = $('#crash-notes');
  notes.innerHTML = '';
  for (const t of c.notes || []) { const li = document.createElement('li'); li.textContent = t; notes.append(li); }
  $('#crash-open-log').classList.toggle('hidden', !c.logFile);
  $('#crash-open-report').classList.toggle('hidden', !c.report);
  const list = $('#crash-choices');
  list.innerHTML = '';
  for (const ch of choices) {
    const b = document.createElement('button');
    b.className = `ask-choice${ch.primary ? ' primary' : ''}`;
    b.innerHTML = `<div><b></b>${ch.sub ? '<span></span>' : ''}</div>`;
    $('b', b).textContent = ch.label;
    if (ch.sub) $('span', b).textContent = ch.sub;
    b.addEventListener('click', () => closeCrashAssistant(ch.value));
    list.append(b);
  }
  list.classList.remove('hidden');
  return new Promise((r) => (crashUi.resolve = r));
}

/** Minecraft crashed: what Slime Client found, and the fix it suggests. */
async function showCrash(c) {
  const choices = [];
  let sus = c.suspects || (c.culprit ? [c.culprit] : []);
  // 2.22.8: "Incompatible mods found" – Fabric's own solution, read out and done with one click
  const fixes = c.fixes || [];
  if (fixes.length) {
    const what = { install: 'Downloads it from Modrinth', replace: 'Downloads the fitting version from Modrinth', remove: 'Turns it off (you can turn it back on)', compat: 'Checks each version on Modrinth and picks one that works' };
    choices.push(fixes.length > 1
      ? { value: 'fixAll', label: `Fix everything (${fixes.length} steps)`, sub: `Recommended · ${fixes.map((f) => f.label).join(' · ')}`, primary: true }
      : { value: 'fixAll', label: fixes[0].label, sub: `Recommended · ${what[fixes[0].kind]}`, primary: true });
    if (fixes.length > 1) fixes.forEach((f, i) => choices.push({ value: `fix:${i}`, label: f.label, sub: `Only this step · ${what[f.kind]}` }));
    sus = []; // the fixes already cover the mods to blame
  }
  if (c.install) choices.push({ value: 'install', label: `Install ${c.install.join(', ')}`, sub: 'Recommended · from Modrinth', primary: true });
  // 2.21: every suspect with why it looks guilty – one click takes it out (it can be turned back on in Mods → Installed)
  sus.slice(0, 3).forEach((s, i) => choices.push({
    value: `remove:${s.file}`, label: `Remove ${s.name}`,
    sub: `${i === 0 && !c.install ? 'Recommended · ' : ''}${s.reason || 'Looks like the cause'}`, primary: i === 0 && !c.install,
  }));
  if (sus.length > 1) choices.push({ value: 'removeAll', label: `Remove all ${Math.min(sus.length, 5)} suspects`, sub: 'The surest way to get the game starting again' });
  const added = (c.addedSince || []).filter((f) => !sus.some((s) => s.file === f));
  if ((c.addedSince || []).length && (added.length || !sus.length)) {
    const n = c.addedSince.length;
    choices.push({ value: 'removeAdded', label: `Go back to the mods that worked`, sub: `Turns off the ${n} mod${n > 1 ? 's' : ''} added since the game last started fine`, primary: !sus.length && !c.install });
  }
  if (c.memory) choices.push({ value: 'memory', label: c.memoryDown ? 'Give Minecraft less RAM' : 'Give Minecraft more RAM', sub: 'Opens Settings → Memory', primary: !choices.some((x) => x.primary) });
  if (c.java) choices.push({ value: 'settings', label: 'Set Java to Auto', sub: 'Opens Settings → Java', primary: !choices.some((x) => x.primary) });
  if (c.config) choices.push({ value: 'config', label: `Reset ${c.config.split('/').pop()}`, sub: 'Recommended · the broken file is kept as a backup', primary: !choices.some((x) => x.primary) });
  if (c.saves) choices.push({ value: 'saves', label: 'Open the worlds folder', sub: 'Each world has a backup (level.dat_old)' });
  if (state.canReport) choices.push({ value: 'send', label: 'Send crash report', sub: 'The report, log and mod list go to the Slime Client team' });
  choices.push({ value: null, label: 'Close', sub: 'Change nothing' });
  const text = c.incompatible && (c.details || []).length
    ? `Fabric says: ${c.details.slice(0, 3).join(' · ')}.${fixes.length ? ' Slime Client can fix this for you.' : ''}`
    : c.detail || '';
  const pick = await crashAssistant({ ...c, text }, choices);
  if (!pick) return;
  if (pick === 'send') return sendCrashReport();
  if (pick === 'memory' || pick === 'settings') { go('settings'); return; }
  if (pick === 'saves') { api.game.crashFix('saves').catch(() => {}); return; }
  if (pick === 'config') {
    try { await api.game.crashFix('config'); toast(`${c.config.split('/').pop()} was reset. Press Play to try again.`, 'ok'); } catch (e) { toast(cleanError(e), 'error'); }
    return;
  }
  try {
    if (/^fix/.test(pick)) {
      // the play button shows what is being downloaded meanwhile
      state.busy = true; setPlay('busy'); setStatus('Fixing your mods…', null);
      let r;
      try { r = await api.game.crashFix(pick); } finally { state.busy = false; setPlay('idle'); }
      refreshMods(true);
      if (r.failed.length) toast(`${r.done.length ? r.done.join(' · ') + ' – but: ' : ''}${r.failed.join(' · ')}`, r.done.length ? 'ok' : 'error');
      else toast(r.done.join(' · ') || 'Nothing to change', 'ok');
      if (!r.partly) return;
      const again = await askChoice({ title: r.failed.length ? 'Partly fixed – try again?' : 'Fixed – try again?', text: r.done.join(' · '), choices: [{ value: 'play', label: 'Play now', sub: 'Starts the game with the fix', primary: true }, { value: null, label: 'Later', sub: '' }] });
      if (again === 'play') $('#play-btn').click();
      return;
    }
    const r = await api.game.crashFix(pick);
    if (/^remove/.test(pick)) {
      const names = r.removed || [];
      toast(names.length ? `${names.length > 2 ? `${names.length} mods were` : `${names.join(' and ')} ${names.length > 1 ? 'were' : 'was'}`} turned off. Press Play to try again – turn ${names.length > 1 ? 'them' : 'it'} back on in Mods → Installed.` : 'Nothing was removed.', names.length ? 'ok' : 'error');
    }
    if (pick === 'install') toast(r.ok ? `Installed ${r.installed.join(', ')}. Press Play to try again.` : 'Could not find that mod on Modrinth.', r.ok ? 'ok' : 'error');
    if (pick !== 'report') refreshMods(true);
    // 2.21: a one-click fix → straight back into the game
    if (/^remove|^install/.test(pick) && r.ok !== false) {
      const again = await askChoice({ title: 'Fixed – try again?', text: 'Start Minecraft with the fix right away.', choices: [{ value: 'play', label: 'Play now', sub: 'Starts the game again', primary: true }, { value: null, label: 'Later', sub: '' }] });
      if (again === 'play') $('#play-btn').click();
    }
  } catch (e) {
    toast(e.message || String(e), 'error');
  }
}

// ===================================================================== mods
const modsTabs = initSeg($('#mods-tabs'), (tab) => {
  state.mods.tab = tab;
  syncModsSearch();
  refreshMods(true);
});

// 2.21: the search box searches Modrinth in Discover and your own mods in Installed (each keeps its own text)
function syncModsSearch() {
  const inst = state.mods.tab === 'installed';
  // Suggested: a short list – no search or sort, and only for mods
  $('#mods-toolbar').classList.toggle('hidden', state.mods.tab === 'suggested');
  $('#sugg-head').classList.toggle('hidden', state.mods.tab !== 'suggested');
  $('#mods-sort').classList.toggle('hidden', inst);
  $('#mods-source').classList.toggle('hidden', inst);
  const box = $('#mods-search');
  box.value = inst ? state.mods.installedQuery || '' : state.mods.query || '';
  box.placeholder = inst ? `Search your installed ${{ mod: 'mods', resourcepack: 'resource packs', shader: 'shaders' }[state.mods.kind]}...` : KIND_TEXT[state.mods.kind].search;
}

// Mods / Resource Packs / Shaders – same browser, different Modrinth project type
const KIND_TEXT = {
  mod: { title: 'Mods', sub: 'Modrinth and CurseForge in one search', search: 'Search all mods, or paste a link...' },
  resourcepack: { title: 'Resource Packs', sub: 'Installed packs are switched on automatically', search: 'Search resource packs, or paste a link...' },
  shader: { title: 'Shaders', sub: 'One click installs the shader and Iris, and turns it on', search: 'Search shaders, or paste a link...' },
};
initSeg($('#mods-kind'), (kind) => {
  state.mods.kind = kind;
  $('#mods-tabs [data-tab="suggested"]').classList.toggle('hidden', kind !== 'mod');
  if (kind !== 'mod' && state.mods.tab === 'suggested') { state.mods.tab = 'discover'; modsTabs.setActive('discover'); }
  const t = KIND_TEXT[kind];
  $('#mods-title').textContent = t.title;
  $('#mods-sub').innerHTML = `${esc(t.sub)} — for <b class="v-current">${esc(profileLabel())}</b>`;
  syncModsSearch();
  refreshMods(true);
}, 'kind');

// the sort order, and where to search (2.27: Modrinth and CurseForge together, or one of them)
for (const [sel, field] of [[$('#mods-sort'), 'sort'], [$('#mods-source'), 'source']]) {
  $('.select-btn', sel).addEventListener('click', (e) => { e.stopPropagation(); const open = sel.classList.contains('open'); $$('#mods-toolbar .select').forEach((s) => s.classList.remove('open')); sel.classList.toggle('open', !open); });
  addEventListener('click', () => sel.classList.remove('open'));
  $$('.select-menu button', sel).forEach((b) => b.addEventListener('click', () => {
    $$('.select-menu button', sel).forEach((x) => x.classList.toggle('active', x === b));
    $('.select-btn span', sel).textContent = b.textContent;
    state.mods[field] = b.dataset.v;
    refreshMods(true);
  }));
}

let searchTimer;
$('#mods-search').addEventListener('input', (e) => {
  clearTimeout(searchTimer);
  // your own mods are filtered right away, Modrinth is asked after a short pause
  if (state.mods.tab === 'installed') { state.mods.installedQuery = e.target.value.trim(); renderInstalled(); return; }
  searchTimer = setTimeout(() => { state.mods.query = e.target.value.trim(); refreshMods(true); }, 320);
});

/** `fabric` here means "can run mods": a version Fabric supports, or a modpack with any mod loader. */
function currentVersionInfo() {
  const pack = selectedPack();
  if (pack) return { fabric: pack.loader !== 'vanilla', pack };
  return state.versions.find((v) => v.id === state.settings.version) || { fabric: true };
}

function skeletons(n) {
  return Array.from({ length: n }, () => `
    <div class="mod-card skeleton"><div class="mod-icon"></div><div class="mod-body">
      <div class="sk" style="width:55%"></div><div class="sk" style="width:95%"></div><div class="sk" style="width:70%"></div>
    </div></div>`).join('');
}

const ICON_DL = '<svg viewBox="0 0 24 24"><path d="M12 4v11m0 0-4-4m4 4 4-4M5 20h14"/></svg>';
const ICON_HEART = '<svg viewBox="0 0 24 24"><path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"/></svg>';
const ICON_PLUS = '<svg viewBox="0 0 24 24"><path d="M12 5v14M5 12h14"/></svg>';

// 2.21: icons load through hydrateIcons – a picture that fails (slow CDN, hiccup) is tried again, and
// anything without one shows the initials instead of an empty box. Files without a Modrinth icon
// (added by hand, part of a modpack) get the picture inside the file (mods:fileIcons).
const initialsOf = (t) => (String(t || '').replace(/[^\p{L}\p{N}]+/gu, ' ').trim().split(/\s+/).map((w) => w[0]).join('').slice(0, 2) || '?').toUpperCase();
function iconBox(src, title, cls, file) {
  return `<div class="${cls} letters${src ? ' img-wait' : ''}"${src ? ` data-src="${esc(src)}"` : ''}${file ? ` data-icon-file="${esc(file)}"` : ''}>${esc(initialsOf(title))}</div>`;
}
function loadIcon(el, src, tries = 0) {
  const img = new Image();
  img.onload = () => {
    if (el.dataset.src !== src) return;
    el.style.backgroundImage = `url("${src.replace(/"/g, '%22')}")`;
    el.classList.remove('letters', 'img-wait');
    el.textContent = '';
  };
  img.onerror = () => {
    if (el.dataset.src !== src) return;
    if (tries < 2) setTimeout(() => el.isConnected && loadIcon(el, src, tries + 1), 1500 * (tries + 1));
    else el.classList.remove('img-wait');
  };
  img.src = tries ? `${src}${src.includes('?') ? '&' : '?'}retry=${tries}` : src;
}
function hydrateIcons(root = document) {
  for (const el of root.querySelectorAll('[data-src]:not([data-hyd])')) {
    el.dataset.hyd = '1';
    if (/^data:/.test(el.dataset.src)) { el.style.backgroundImage = `url("${el.dataset.src}")`; el.classList.remove('letters', 'img-wait'); el.textContent = ''; }
    else loadIcon(el, el.dataset.src);
  }
}
let hydrateQueued = false;
new MutationObserver(() => {
  if (hydrateQueued) return;
  hydrateQueued = true;
  requestAnimationFrame(() => { hydrateQueued = false; hydrateIcons(); });
}).observe(document.body, { childList: true, subtree: true });

const fileIconCache = new Map();
async function fillFileIcons(version, kind, disabled = false) {
  const els = [...$('#mod-grid').querySelectorAll(`${disabled ? '.mod-card.off' : '.mod-card:not(.off)'} [data-icon-file]:not([data-src])`)];
  if (!els.length) return;
  const key = (f) => `${version}|${kind}|${disabled ? 'off' : 'on'}|${f}`;
  const need = [...new Set(els.map((e) => e.dataset.iconFile))].filter((f) => !fileIconCache.has(key(f)));
  if (need.length) {
    try {
      const got = await api.mods.fileIcons(version, kind, need, disabled);
      for (const f of need) fileIconCache.set(key(f), got[f] || {});
    } catch { return; }
  }
  for (const el of els) {
    if (!el.isConnected) continue;
    const r = fileIconCache.get(key(el.dataset.iconFile)) || {};
    const card = el.closest('.mod-card');
    // a modpack's own file is named after the file – the mod's real name reads better
    if (r.name && card) {
      const m = state.mods.installed.find((x) => x.file === el.dataset.iconFile && (x.fromPack || x.manual));
      if (m && m.fromPack && m.title !== r.name) { m.title = r.name; $('.mod-title b', card).textContent = r.name; }
    }
    if (r.icon) { el.dataset.src = r.icon; hydrateIcons(card || el.parentNode); }
  }
}

function modCard(m, i) {
  const shot = state.mods.kind !== 'mod';
  return `
    <div class="mod-card${shot ? ' shot' : ''}" style="animation-delay:${Math.min(i, 12) * 30}ms" data-id="${esc(m.id)}">
      ${shot ? `<div class="mod-shot" style="${m.gallery ? `background-image:url('${esc(m.gallery)}')` : ''}"></div>` : ''}
      ${iconBox(m.icon, m.title, 'mod-icon', !m.icon && m.file)}
      <div class="mod-body">
        <div class="mod-title"><b>${esc(m.title)}</b>${m.author ? `<small>by ${esc(m.author)}</small>` : ''}</div>
        <div class="mod-desc">${esc(m.description)}</div>
        <div class="mod-foot">
          <div class="mod-meta">
            ${m.downloads != null ? `<span>${ICON_DL}${fmt(m.downloads)}</span>${m.follows ? `<span>${ICON_HEART}${fmt(m.follows)}</span>` : ''}` : ''}
            ${m.source === 'curseforge' ? '<span class="tag cf-tag">CurseForge</span>' : m.source === 'modrinth' && state.mods.tab === 'discover' ? '<span class="tag">Modrinth</span>' : ''}
            ${sideTag(m.side)}
            ${m.managedBy === 'boost' ? '<span class="tag">FPS Boost</span>' : ''}${m.dependency ? '<span class="tag">Dependency</span>' : ''}
            ${m.active ? '<span class="tag active-tag">Active</span>' : ''}
            ${m.installed && state.mods.tab === 'installed' && m.managedBy !== 'boost'
              ?`<button class="ver-chip${m.pinned ? ' pinned' : ''}" data-ver title="${m.pinned ? 'You picked this version – click to change it' : 'Change the version'} (${esc(m.versionNumber || 'unknown')})"><span class="vn">${esc(m.versionNumber || 'Version')}</span><svg viewBox="0 0 24 24"><path d="m6 9 6 6 6-6"/></svg></button>` : ''}
            ${m.installed && state.mods.tab === 'installed' && m.kind === 'mod' && m.file ? `<button class="ver-chip cfg-chip" data-cfg="${esc(m.file)}" title="Edit this mod's settings">⚙ Config</button>` : ''}
          </div>
          ${m.kind === 'shader' && m.installed ? `<button class="use-btn" data-use="${m.active ? 'off' : 'on'}">${m.active ? 'Turn off' : 'Use'}</button>` : ''}
          ${installButton(m)}
        </div>
      </div>
    </div>`;
}

/** 2.39.4: where the mod has to be installed – only on your game, only on a server, or on both. */
const SIDE_TAG = {
  client: ['Client-side', 'Only needed in your game – works on every server'],
  server: ['Server-side', 'Only does something when it is installed on the server'],
  both: ['Client & Server', 'Runs in your game and on the server – multiplayer servers may need it too'],
};
/** Modrinth knows the side better than many jars (Forge mods rarely say): look it up, then update the cards. */
const MOD_SIDES = {};
async function loadSides(version) {
  const apply = (map) => {
    for (const m of state.mods.installed) if (map[m.id]) m.side = map[m.id];
    for (const card of document.querySelectorAll('#mod-grid .mod-card[data-id]')) {
      const side = map[card.dataset.id], meta = card.querySelector('.mod-meta');
      if (!side || !meta || state.mods.tab !== 'installed') continue;
      const old = meta.querySelector('.side-tag');
      if (old) old.outerHTML = sideTag(side); else meta.insertAdjacentHTML('afterbegin', sideTag(side));
    }
  };
  if (MOD_SIDES[version]) apply(MOD_SIDES[version]);
  try { MOD_SIDES[version] = await api.mods.sides(version); apply(MOD_SIDES[version]); } catch {}
}
function sideTag(side) {
  const t = SIDE_TAG[side];
  return t ? `<span class="tag side-tag side-${side}" title="${t[1]}">${t[0]}</span>` : '';
}

function installButton(m) {
  if (m.managedBy === 'boost') return `<button class="install-btn done locked">${CHECK}Managed</button>`;
  if (m.installed) return `<button class="install-btn done" data-act="remove">${CHECK}<span>Installed</span><i class="spinner"></i></button>`;
  // a match for another Minecraft version or loader (Discover, below the results)
  if (m.fits === false) return `<span class="nofit-note" title="${esc(`${(m.loaders || []).map((l) => LOADER_NAME[l] || l).join(', ')}${(m.loaders || []).length ? ' · ' : ''}${releaseVersions(m.gameVersions).join(', ')}`)}">${esc(noFitText(m))}</span>`;
  // its author only allows downloads on curseforge.com
  if (m.manual) return `<button class="install-btn" data-act="manual" title="Only on curseforge.com – Slime Client opens the page and adds the download">${ICON_DL}<span>Get</span><i class="spinner"></i></button>`;
  return `<button class="install-btn" data-act="install">${ICON_PLUS}<span>Install</span><i class="spinner"></i></button>`;
}

/** Why a match can't be installed here: "Only Forge" or "1.12.2 – 1.20.1". */
function noFitText(m) {
  const vs = releaseVersions(m.gameVersions).sort((a, b) => a.localeCompare(b, undefined, { numeric: true }));
  if (state.mods.kind === 'mod' && vs.includes(state.mods.mc) && (m.loaders || []).length) return `Only ${m.loaders.map((l) => LOADER_NAME[l] || l).join(', ')}`;
  return vs.length ? (vs.length > 1 ? `${vs[0]} – ${vs[vs.length - 1]}` : `Only ${vs[0]}`) : 'Other version';
}

async function refreshMods(reset = false) {
  const version = profileKey();
  const grid = $('#mod-grid'), empty = $('#mods-empty'), more = $('#mods-more');
  const kind = state.mods.kind;
  if (reset || state.mods.tab !== 'discover') $('#mods-other').classList.add('hidden');
  if (state.mods.tab !== 'installed') $('#mods-upd').classList.add('hidden');
  state.mods.installed = await api.mods.installed(version, kind);
  $('#installed-count').textContent = state.mods.installed.length;
  if (kind === 'mod') loadSides(version);

  // resource packs work on every version; mods and shaders (Iris) need Fabric
  if (kind !== 'resourcepack' && !currentVersionInfo().fabric) {
    grid.innerHTML = '';
    more.classList.add('hidden');
    empty.classList.remove('hidden');
    empty.innerHTML = selectedPack()
      ? `<b>${kind === 'shader' ? 'Shaders' : 'Mods'} need a mod loader</b>${esc(profileLabel())} is a Vanilla modpack. Create one with Fabric, Quilt, Forge or NeoForge to add mods.`
      : `<b>${kind === 'shader' ? 'Shaders' : 'Mods'} need Fabric</b>Minecraft ${esc(version)} is too old for Fabric. Pick 1.14 or newer in the version picker.`;
    return;
  }
  empty.classList.add('hidden');

  if (state.mods.tab === 'installed') {
    more.classList.add('hidden');
    state.mods.disabled = kind === 'mod' ? await api.mods.disabled(version).catch(() => []) : [];
    renderInstalled();
    return;
  }
  if (state.mods.tab === 'suggested') {
    more.classList.add('hidden');
    await renderSuggested();
    return;
  }

  const key = `${kind}|${version}|${state.mods.query}|${state.mods.sort}|${state.mods.source}`;
  if (!reset && state.mods.loadedFor === key) return;
  state.mods.loadedFor = key;
  state.mods.offset = 0;
  grid.innerHTML = skeletons(8);
  more.classList.add('hidden');
  await loadModsPage(true, key);
}

/** Installed: your mods, filtered by the search box, and below them the ones that are turned off. */
function renderInstalled() {
  if (state.mods.tab !== 'installed') return;
  const grid = $('#mod-grid'), empty = $('#mods-empty'), kind = state.mods.kind;
  const q = (state.mods.installedQuery || '').toLowerCase();
  const hit = (...s) => !q || s.some((x) => String(x || '').toLowerCase().includes(q));
  const list = state.mods.installed.filter((m) => hit(m.title, m.description, m.author, m.file, m.id)).map((m) => ({ ...m, installed: true }));
  const off = (state.mods.disabled || []).filter((m) => hit(m.name, m.file));
  grid.innerHTML = list.map(modCard).join('') + (off.length ? `
    <div class="mods-off-head"><b>Turned off</b><span>Taken out by a crash fix or by you – turn them back on any time</span></div>
    ${off.map((m, i) => `
      <div class="mod-card off" style="animation-delay:${Math.min(i, 12) * 30}ms" data-file="${esc(m.file)}">
        <div class="mod-icon" data-icon-file="${esc(m.file)}"></div>
        <div class="mod-body">
          <div class="mod-title"><b>${esc(m.name)}</b></div>
          <div class="mod-desc">${esc(m.file)}</div>
          <div class="mod-foot"><div class="mod-meta"><span class="tag">Off</span></div>
            <button class="install-btn" data-enable>${ICON_PLUS}<span>Turn on</span><i class="spinner"></i></button></div>
        </div>
      </div>`).join('')}` : '');
  empty.classList.toggle('hidden', list.length + off.length > 0);
  if (!list.length && !off.length) {
    empty.innerHTML = q ? `<b>Nothing found</b>None of your installed ${kind === 'mod' ? 'mods' : kind === 'shader' ? 'shaders' : 'resource packs'} match “${esc(state.mods.installedQuery)}”.` : {
      mod: '<b>No mods yet</b>Install something from Discover — or just hit Play, FPS Boost sets up the essentials.',
      resourcepack: '<b>No resource packs yet</b>Pick one in Discover — it is switched on the next time you play.',
      shader: '<b>No shaders yet</b>Pick one in Discover — Slime Client installs Iris and turns it on for you.',
    }[kind];
  }
  const version = profileKey();
  fillFileIcons(version, kind).then(() => off.length && fillFileIcons(version, 'mod', true));
  renderUpdates();
}

// 2.28: newer builds of what is installed (versions and modpacks), found by the files' hashes on Modrinth
const updKey = () => `${profileKey()}|${state.mods.kind}`;
function renderUpdates() {
  const bar = $('#mods-upd'), inst = state.mods.tab === 'installed' && state.mods.installed.length > 0;
  bar.classList.toggle('hidden', !inst);
  if (!inst) return;
  const u = state.mods.upd && state.mods.upd.key === updKey() ? state.mods.upd : null;
  const what = { mod: 'mods', resourcepack: 'resource packs', shader: 'shaders' }[state.mods.kind];
  const list = (u && u.list) || [];
  bar.classList.toggle('has', list.length > 0);
  $('#mods-upd-title').textContent = !u ? 'Updates' : u.busy ? 'Looking for updates…' : list.length ? `${list.length} update${list.length === 1 ? '' : 's'} ready` : 'Everything is up to date';
  $('#mods-upd-sub').textContent = !u ? `Look for newer builds of your ${what} – versions you picked by hand stay as they are.`
    : u.busy ? 'Asking Modrinth…' : list.length ? list.map((x) => `${x.title} ${x.from} → ${x.to}`).join(' · ') : `All ${what} here are on their newest build for ${profileLabel()}.`;
  $('#mods-upd-all').classList.toggle('hidden', !list.length);
  $('#mods-upd-check').textContent = u && !u.busy ? 'Check again' : 'Check for updates';
  $('#mods-upd-check').disabled = Boolean(u && u.busy);
  const ids = new Map(list.map((x) => [x.id, x]));
  $$('#mod-grid .mod-card[data-id]').forEach((card) => {
    $('.upd-tag', card)?.remove();
    const x = ids.get(card.dataset.id);
    if (x) $('.mod-meta', card)?.insertAdjacentHTML('afterbegin', `<span class="tag upd-tag" title="${esc(`${x.from} → ${x.to}`)}">Update ${esc(x.to)}</span>`);
  });
}
async function checkUpdates() {
  const key = updKey(), version = profileKey(), kind = state.mods.kind;
  state.mods.upd = { key, busy: true, list: [] };
  renderUpdates();
  try {
    const list = await api.mods.updates(version, kind);
    if (updKey() === key) state.mods.upd = { key, list };
  } catch (e) {
    if (updKey() === key) state.mods.upd = null;
    toast(cleanError(e), 'error');
  }
  renderUpdates();
}
$('#mods-upd-check').addEventListener('click', checkUpdates);
$('#mods-upd-all').addEventListener('click', async () => {
  const u = state.mods.upd, key = updKey();
  if (!u || u.key !== key || !u.list.length) return;
  const btn = $('#mods-upd-all');
  btn.classList.add('loading'); btn.disabled = true;
  const stop = api.mods.onUpdateProgress((p) => { $('#mods-upd-sub').textContent = p.stage; });
  try {
    const r = await api.mods.applyUpdates(profileKey(), state.mods.kind, u.list.map((x) => x.id));
    if (r.done.length) toast(`Updated ${r.done.length === 1 ? r.done[0] : `${r.done.length} ${state.mods.kind === 'mod' ? 'mods' : 'files'}`}`, 'ok');
    if (r.failed.length) toast(`${r.failed[0].title}: ${r.failed[0].error}${r.failed.length > 1 ? ` (+${r.failed.length - 1} more)` : ''}`, 'error');
  } catch (e) { toast(cleanError(e), 'error'); }
  finally {
    if (typeof stop === 'function') stop();
    btn.classList.remove('loading'); btn.disabled = false;
  }
  await refreshMods();
  checkUpdates();
});

async function loadModsPage(replace, key) {
  const grid = $('#mod-grid'), more = $('#mods-more');
  try {
    const res = await api.mods.search({ query: state.mods.query, version: profileKey(), sort: state.mods.sort, source: state.mods.source, offset: state.mods.offset, kind: state.mods.kind });
    if (key !== state.mods.loadedFor) return;
    state.mods.total = res.total;
    state.mods.mc = res.mc;
    // the same mod can come up again on a later page of the other site
    if (replace) state.mods.seen = new Set();
    const nameOf = (h) => h.title.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
    const hits = res.hits.filter((h) => !state.mods.seen.has(nameOf(h)));
    hits.forEach((h) => state.mods.seen.add(nameOf(h)));
    const html = hits.map(modCard).join('');
    if (replace) grid.innerHTML = html;
    else grid.insertAdjacentHTML('beforeend', html);
    if (state.mods.kind === 'mod') suggestBars(hits.filter((h) => h.source === 'modrinth'));
    state.mods.offset = res.next;
    more.classList.toggle('hidden', !res.more);
    if (replace) {
      $('#mod-grid-other').innerHTML = res.other.map(modCard).join('');
      $('#mods-other').classList.toggle('hidden', !res.other.length);
      $$('#mods-other .v-current').forEach((el) => { el.textContent = `${LOADER_NAME[profileLoader()] && state.mods.kind === 'mod' ? `${LOADER_NAME[profileLoader()]} ` : ''}${res.mc}`; });
      if (res.failed.length) toast(`${res.failed.join(' and ')} can't be reached right now – showing the rest`, 'error');
    }
    if (!res.hits.length && replace) {
      $('#mods-empty').classList.remove('hidden');
      const what = { mod: `${LOADER_NAME[profileLoader()]} mods`, resourcepack: 'resource packs', shader: 'shaders' }[state.mods.kind];
      $('#mods-empty').innerHTML = `<b>Nothing found</b>No ${what} for ${esc(profileLabel())} match “${esc(state.mods.query)}”.`;
    }
  } catch (e) {
    grid.innerHTML = '';
    $('#mods-empty').classList.remove('hidden');
    $('#mods-empty').innerHTML = `<b>The mods can't be loaded</b>${esc(cleanError(e))} Check your internet connection and try again.`;
    state.mods.loadedFor = null;
  }
}

$('#mods-more').addEventListener('click', () => loadModsPage(false, state.mods.loadedFor));

// ===================================================================== Mods → Suggested (2.26.2)
// The owner's picks (server: /api/suggested-mods, Modrinth slugs). Everyone sees the ones made for the version or
// modpack they have picked; the owner adds and removes mods right here.
const ownerNow = () => { const a = state.account || {}; return Boolean(a.online && !a.test && a.user && a.user.owner); };
let suggested = null; // { mods: [slug], custom }
async function suggestedList(fresh = false) {
  if (!suggested || fresh) {
    // account.request answers { result, account }
    try { suggested = (await api.account.request('GET', '/api/suggested-mods')).result; if (!suggested || !Array.isArray(suggested.mods)) throw new Error('bad'); }
    catch { suggested = suggested || { mods: ['3dskinlayers', 'simple-voice-chat', 'chat-heads', 'particle-rain', 'better-stats', 'wavey-capes', 'better-ping-display-fabric', 'better-ping-display'], custom: false }; }
  }
  return suggested;
}
async function renderSuggested() {
  const grid = $('#mod-grid'), empty = $('#mods-empty'), owner = ownerNow();
  $('#sugg-owner').classList.toggle('hidden', !owner);
  $('.v-current', $('#sugg-head')).textContent = profileLabel();
  grid.innerHTML = skeletons(6);
  try {
    const list = await suggestedList();
    const res = await api.mods.projects({ entries: list.mods, version: profileKey(), kind: 'mod' });
    if (state.mods.tab !== 'suggested') return;
    state.mods.suggestedAll = res.all;
    state.mods.mc = res.mc;
    // the owner also sees the picks that don't fit this version (greyed), so each can be removed
    const shown = owner ? res.all : res.hits;
    grid.innerHTML = shown.map((m, i) => modCard(m, i)).join('');
    if (owner) {
      for (const m of shown) {
        const card = grid.querySelector(`.mod-card[data-id="${CSS.escape(m.id)}"]`);
        if (!card) continue;
        card.dataset.slug = m.slug;
        const scope = m.only ? `Only ${m.only.length > 3 ? `${m.only.length} versions` : m.only.join(', ')}` : 'All versions';
        $('.mod-meta', card).insertAdjacentHTML('beforeend', `<span class="tag" title="${esc(m.only ? m.only.join(', ') : 'Every version it is made for')}">${esc(scope)}</span>`);
        if (!m.fits) { card.classList.add('sugg-nofit'); $('.install-btn', card)?.remove(); $('.mod-meta', card).insertAdjacentHTML('beforeend', '<span class="tag">Not for this version</span>'); }
        card.insertAdjacentHTML('beforeend', '<button class="sugg-remove" title="Take it off the suggested list">×</button>');
      }
    }
    empty.classList.toggle('hidden', shown.length > 0);
    if (!shown.length) empty.innerHTML = `<b>No suggestions for ${esc(profileLabel())}</b>None of the suggested mods are made for this version – pick another version or modpack.`;
  } catch {
    grid.innerHTML = '';
    empty.classList.remove('hidden');
    empty.innerHTML = '<b>Modrinth is unreachable</b>Check your internet connection and try again.';
  }
}
async function saveSuggested(mods, reset = false) {
  try {
    suggested = (await api.account.request('POST', '/api/admin/suggested-mods', reset ? { reset: true } : { mods })).result;
    if (state.mods.tab === 'suggested') renderSuggested();
    return true;
  } catch (e) {
    toast(cleanError(e), 'error');
    return false;
  }
}
// An entry is a slug (every version the mod is made for) or { slug, mc: [Minecraft versions] } (only those).
const entrySlug = (e) => (typeof e === 'string' ? e : e && e.slug);
const findEntry = (list, slug) => list.find((e) => entrySlug(e) === slug);
/** 'all', 'here' (suggested for this Minecraft version only) or null */
function suggestState(list, slug, mc) {
  const e = findEntry(list, slug);
  if (!e) return null;
  if (typeof e === 'string') return 'all';
  return e.mc.includes(mc) ? 'here' : null;
}
/** Release versions a mod is made for ("1.21.4", "26.1" – no snapshots) */
const releaseVersions = (vs) => [...new Set((vs || []).filter((v) => /^\d+\.\d+(\.\d+)?$/.test(v)))];

/** Discover (owner only): "☆ Suggest" puts a mod on Suggested for this version, "All versions" for every version it has. */
function suggestBars(hits) {
  if (!ownerNow() || state.mods.tab !== 'discover') return;
  suggestedList().then((s) => {
    const grid = $('#mod-grid'), mc = state.mods.mc;
    for (const m of hits) {
      const card = grid.querySelector(`.mod-card[data-id="${CSS.escape(m.id)}"]`);
      if (!card || !m.slug) continue;
      card.dataset.slug = m.slug;
      card.dataset.gv = JSON.stringify(releaseVersions(m.gameVersions));
      drawSuggestBar(card, suggestState(s.mods, m.slug, mc));
    }
  }).catch(() => {});
}
function drawSuggestBar(card, st) {
  const multi = JSON.parse(card.dataset.gv || '[]').length > 1;
  let html;
  if (st === 'all') html = '<button class="on" data-sugg="off-all" title="Click to take it off Suggested in every version">★ Suggested · all versions</button>';
  else if (st === 'here') html = `<button class="on" data-sugg="off-here" title="Click to take it off Suggested for ${esc(state.mods.mc)}">★ Suggested · ${esc(state.mods.mc)}</button>${multi ? '<button data-sugg="all" title="Suggest it in every version it is made for">All versions</button>' : ''}`;
  else html = `<button data-sugg="here" title="Suggest it for ${esc(state.mods.mc)}">☆ Suggest</button>${multi ? '<button data-sugg="all" title="Suggest it in every version it is made for – no need to add it version by version">☆ All versions</button>' : ''}`;
  let bar = $('.sugg-bar', card);
  if (!bar) { bar = document.createElement('div'); bar.className = 'sugg-bar'; $('.mod-body', card).appendChild(bar); }
  bar.innerHTML = html;
}
async function changeSuggest(card, act) {
  const slug = card.dataset.slug, mc = state.mods.mc, title = $('.mod-title b', card).textContent;
  const list = [...(await suggestedList(true)).mods];
  const i = list.findIndex((e) => entrySlug(e) === slug), e = list[i];
  const only = (vs) => (vs.length ? { slug, mc: vs } : null);
  let next, msg;
  if (act === 'all') { next = slug; msg = `${title} is suggested in every version`; }
  else if (act === 'here') { next = e && typeof e === 'object' ? only([...new Set([...e.mc, mc])]) : only([mc]); msg = `${title} is suggested for ${mc}`; }
  else if (act === 'off-all') { next = null; msg = `${title} is no longer suggested`; }
  else if (act === 'off-here') {
    // a mod suggested everywhere keeps the other versions it is made for
    const from = typeof e === 'string' ? JSON.parse(card.dataset.gv || '[]') : (e && e.mc) || [];
    next = only(from.filter((v) => v !== mc));
    msg = `${title} is no longer suggested for ${mc}`;
  }
  if (i >= 0) { if (next) list[i] = next; else list.splice(i, 1); } else if (next) list.push(next);
  const ok = await saveSuggested(list, false, false);
  if (ok) toast(msg, act.startsWith('off') ? undefined : 'ok');
  return ok;
}
$('#sugg-discover-btn').addEventListener('click', () => { state.mods.tab = 'discover'; modsTabs.setActive('discover'); syncModsSearch(); refreshMods(true); });
$('#sugg-reset-btn').addEventListener('click', async () => {
  const ok = await askChoice({ title: 'Back to the standard list?', text: 'Your own suggested mods are replaced by the standard ones.', choices: [{ value: 'yes', label: 'Reset', primary: true }, { value: null, label: 'Cancel' }] });
  if (ok === 'yes' && (await saveSuggested(null, true))) toast('Suggested mods are back to the standard list', 'ok');
});
$('#mod-grid').addEventListener('click', async (e) => {
  const b = e.target.closest('.sugg-bar button[data-sugg]');
  if (b) {
    e.stopPropagation();
    const card = b.closest('.mod-card');
    $$('.sugg-bar button', card).forEach((x) => x.classList.add('busy'));
    if (await changeSuggest(card, b.dataset.sugg)) drawSuggestBar(card, suggestState(suggested.mods, card.dataset.slug, state.mods.mc));
    else $$('.sugg-bar button', card).forEach((x) => x.classList.remove('busy'));
    return;
  }
  const x = e.target.closest('.sugg-remove');
  if (!x) return;
  e.stopPropagation();
  const card = x.closest('.mod-card'), slug = card.dataset.slug, mc = state.mods.mc;
  const m = (state.mods.suggestedAll || []).find((p) => p.slug === slug) || {};
  card.dataset.gv = JSON.stringify(releaseVersions(m.gameVersions));
  const st = suggestState(suggested.mods, slug, mc);
  // in more than one version: ask whether it goes away here only or everywhere
  let act = 'off-all';
  const count = st === 'all' ? releaseVersions(m.gameVersions).length : ((findEntry(suggested.mods, slug) || {}).mc || []).length;
  if (st && count > 1 && m.fits) {
    act = await askChoice({ title: `Take ${m.title || slug} off Suggested?`, text: 'It is suggested in more than one version.', choices: [
      { value: 'off-here', label: `Only ${mc}`, primary: true }, { value: 'off-all', label: 'Every version' }, { value: null, label: 'Cancel' }] });
    if (!act) return;
  }
  await changeSuggest(card, act);
});

// ===================================================================== mod details (2.26.4)
// A click on a mod's picture, name or text opens its full Modrinth description and the gallery (in-game screenshots).
// The description is Markdown mixed with HTML: turned into HTML here, then cleaned to a short list of safe tags.
function mdInline(s) {
  return s
    .replace(/`([^`]+)`/g, (_, c) => `<code>${c.replace(/</g, '&lt;')}</code>`)
    .replace(/!\[([^\]]*)\]\(\s*<?([^)\s>]+)>?(?:\s+"[^"]*")?\s*\)/g, '<img alt="$1" src="$2">')
    .replace(/\[([^\]]+)\]\(\s*<?([^)\s>]+)>?(?:\s+"[^"]*")?\s*\)/g, '<a href="$2">$1</a>')
    .replace(/(^|[\s(])(https?:\/\/[^\s<>()]+[^\s<>().,!?:;])/g, '$1<a href="$2">$2</a>')
    .replace(/\*\*\*([^*\n]+)\*\*\*/g, '<b><i>$1</i></b>')
    .replace(/(\*\*|__)(?=\S)([^\n]*?\S)\1/g, '<b>$2</b>')
    .replace(/(^|[^\w*])\*(?=\S)([^*\n]*?\S)\*(?!\*)/g, '$1<i>$2</i>')
    .replace(/(^|[^\w_])_(?=\S)([^_\n]*?\S)_(?!\w)/g, '$1<i>$2</i>')
    .replace(/~~([^~\n]+)~~/g, '<s>$1</s>');
}
function mdToHtml(src) {
  const code = [];
  let text = String(src || '').replace(/\r\n?/g, '\n')
    .replace(/^```[^\n]*\n([\s\S]*?)^```[ \t]*$/gm, (_, c) => `\u0000${code.push(c) - 1}\u0000`);
  const lines = text.split('\n'), out = [];
  let para = [], list = null, quote = [];
  const flushPara = () => { if (para.length) out.push(`<p>${mdInline(para.join('\n')).replace(/ {2,}\n|\\\n/g, '<br>')}</p>`); para = []; };
  const flushList = () => { if (list) out.push(`<${list.tag}>${list.items.map((i) => `<li>${mdInline(i)}</li>`).join('')}</${list.tag}>`); list = null; };
  const flushQuote = () => { if (quote.length) out.push(`<blockquote>${mdToHtml(quote.join('\n'))}</blockquote>`); quote = []; };
  const flush = () => { flushPara(); flushList(); flushQuote(); };
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    let m;
    if (/^\s*>/.test(line)) { flushPara(); flushList(); quote.push(line.replace(/^\s*> ?/, '')); continue; }
    flushQuote();
    if (!line.trim()) { flushPara(); flushList(); continue; }
    if ((m = /^\u0000(\d+)\u0000$/.exec(line.trim()))) { flush(); out.push(`<pre><code>${code[m[1]].replace(/&/g, '&amp;').replace(/</g, '&lt;')}</code></pre>`); continue; }
    if ((m = /^(#{1,6})\s+(.*?)\s*#*$/.exec(line))) { flush(); const n = Math.min(6, m[1].length + 1); out.push(`<h${n}>${mdInline(m[2])}</h${n}>`); continue; }
    if (/^\s*([-*_])(\s*\1){2,}\s*$/.test(line)) { flush(); out.push('<hr>'); continue; }
    if (/^\s*\|.*\|\s*$/.test(line) && /^\s*\|?[\s:-]+\|[\s|:-]*$/.test(lines[i + 1] || '')) {
      flush();
      const cells = (l) => l.trim().replace(/^\||\|$/g, '').split('|').map((c) => mdInline(c.trim()));
      const head = cells(line);
      i++;
      const rows = [];
      while (i + 1 < lines.length && /^\s*\|.*\|\s*$/.test(lines[i + 1])) rows.push(cells(lines[++i]));
      out.push(`<table><thead><tr>${head.map((c) => `<th>${c}</th>`).join('')}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c) => `<td>${c}</td>`).join('')}</tr>`).join('')}</tbody></table>`);
      continue;
    }
    if ((m = /^\s*([-*+]|\d+[.)])\s+(.*)$/.exec(line))) {
      flushPara();
      const tag = /\d/.test(m[1]) ? 'ol' : 'ul';
      if (!list || list.tag !== tag) { flushList(); list = { tag, items: [] }; }
      list.items.push(m[2]);
      continue;
    }
    if (list && /^\s{2,}\S/.test(line)) { list.items[list.items.length - 1] += ' ' + line.trim(); continue; }
    flushList();
    // a line of plain HTML stays as it is
    if (/^\s*<\/?[a-z][^>]*>\s*$/i.test(line) && !para.length) { out.push(mdInline(line)); continue; }
    para.push(line);
  }
  flush();
  return out.join('\n').replace(/\u0000(\d+)\u0000/g, (_, n) => `<code>${code[n].replace(/</g, '&lt;')}</code>`);
}
const MD_TAGS = new Set(['P', 'BR', 'B', 'STRONG', 'I', 'EM', 'U', 'S', 'DEL', 'STRIKE', 'CODE', 'PRE', 'H1', 'H2', 'H3', 'H4', 'H5', 'H6', 'UL', 'OL', 'LI',
  'BLOCKQUOTE', 'HR', 'A', 'IMG', 'TABLE', 'THEAD', 'TBODY', 'TR', 'TH', 'TD', 'DETAILS', 'SUMMARY', 'SUB', 'SUP', 'KBD', 'MARK', 'SMALL']);
const MD_DROP = new Set(['SCRIPT', 'STYLE', 'IFRAME', 'OBJECT', 'EMBED', 'FORM', 'INPUT', 'BUTTON', 'TEXTAREA', 'SELECT', 'SVG', 'MATH', 'LINK', 'META', 'VIDEO', 'AUDIO', 'NOSCRIPT', 'TEMPLATE', 'FRAME', 'FRAMESET', 'BASE']);
function mdClean(html) {
  const doc = new DOMParser().parseFromString(`<div>${html}</div>`, 'text/html');
  const root = doc.body.firstChild;
  const walk = (el) => {
    for (const n of [...el.childNodes]) {
      if (n.nodeType === 3) continue;
      if (n.nodeType !== 1) { n.remove(); continue; }
      if (MD_DROP.has(n.tagName)) { n.remove(); continue; }
      walk(n);
      if (!MD_TAGS.has(n.tagName)) {
        // <center>, <div>, <span>, <font> …: keep what is inside; a block keeps its own line
        const block = /^(DIV|CENTER|SECTION|ARTICLE|HEADER|FOOTER|FIGURE)$/.test(n.tagName);
        if (block) n.after(doc.createElement('br'));
        n.replaceWith(...n.childNodes);
        continue;
      }
      const keep = {};
      if (n.tagName === 'A') { const h = n.getAttribute('href') || ''; if (/^https?:\/\//i.test(h)) keep.href = h; }
      if (n.tagName === 'IMG') {
        const s = n.getAttribute('src') || '';
        if (!/^https:\/\//i.test(s)) { n.remove(); continue; }
        keep.src = s; keep.alt = n.getAttribute('alt') || ''; keep.loading = 'lazy';
        const w = parseInt(n.getAttribute('width'), 10);
        if (w > 0 && w <= 1600) keep.width = String(w);
      }
      if (n.tagName === 'DETAILS' && n.hasAttribute('open')) keep.open = '';
      for (const a of [...n.attributes]) n.removeAttribute(a.name);
      for (const [k, v] of Object.entries(keep)) n.setAttribute(k, v);
    }
  };
  walk(root);
  return root.innerHTML;
}

const md = { data: null, view: 0 };
async function openModDetails(card) {
  const id = card.dataset.id;
  if (!id || /^file:/.test(id)) return;
  const title = $('.mod-title b', card)?.textContent || 'Mod', author = $('.mod-title small', card)?.textContent || '';
  const icon = $('.mod-icon', card);
  md.card = card;
  $('#md-title').textContent = title;
  $('#md-sub').textContent = author;
  const ic = $('#md-icon');
  ic.style.backgroundImage = icon && icon.style.backgroundImage || '';
  ic.textContent = ic.style.backgroundImage ? '' : initialsOf(title);
  ic.classList.toggle('letters', !ic.style.backgroundImage);
  $('#md-meta').innerHTML = '';
  $('#md-actions').innerHTML = '';
  $('#md-body').innerHTML = '<div class="md-loading"><i class="spinner"></i>Loading the description…</div>';
  $('#md-gallery').innerHTML = '';
  $('#md-gcount').textContent = '…';
  mdTab('desc');
  $('#md-modal').classList.add('open');
  try {
    const d = await api.mods.details(id);
    if (md.card !== card) return;
    md.data = d;
    if (!ic.style.backgroundImage && d.icon) { ic.style.backgroundImage = `url("${d.icon.replace(/"/g, '%22')}")`; ic.textContent = ''; ic.classList.remove('letters'); }
    const vs = d.gameVersions;
    $('#md-meta').innerHTML = [
      `<span>${ICON_DL}${fmt(d.downloads)}</span>`, d.follows ? `<span>${ICON_HEART}${fmt(d.follows)}</span>` : '',
      vs.length ? `<span class="tag" title="${esc(vs.join(', '))}">${esc(vs.length > 1 ? `${vs[0]} – ${vs[vs.length - 1]}` : vs[0])}</span>` : '',
      ...d.loaders.filter((l) => l !== 'minecraft').slice(0, 4).map((l) => `<span class="tag">${esc(LOADER_NAME[l] || l[0].toUpperCase() + l.slice(1))}</span>`),
      d.license ? `<span class="tag">${esc(d.license)}</span>` : '',
    ].join('');
    const btn = $('.install-btn', card);
    $('#md-actions').innerHTML = `<a class="btn btn-ghost" href="${esc(d.url)}" target="_blank" rel="noopener">${d.source === 'curseforge' ? 'CurseForge' : 'Modrinth'} page</a>${btn && !btn.classList.contains('locked') ? `<button class="btn ${btn.classList.contains('done') ? 'btn-ghost' : 'btn-accent'}" id="md-install">${btn.classList.contains('done') ? 'Installed' : 'Install'}</button>` : ''}`;
    $('#md-body').innerHTML = mdClean(d.html ? d.body : mdToHtml(d.body)) || `<p>${esc(d.description)}</p>`;
    $('#md-gcount').textContent = d.gallery.length;
    $('#md-gallery').innerHTML = d.gallery.length
      ? d.gallery.map((g, i) => `<button class="md-shot" data-i="${i}"><img src="${esc(g.url)}" alt="" loading="lazy">${g.title ? `<span>${esc(g.title)}</span>` : ''}</button>`).join('')
      : '<div class="md-empty">There are no pictures of this one.</div>';
    // a mod with pictures but hardly any text opens on the gallery
    if (d.gallery.length && $('#md-body').textContent.trim().length < 80) mdTab('gallery');
  } catch (e) {
    if (md.card !== card) return;
    $('#md-body').innerHTML = `<div class="md-empty"><b>The description can't be loaded</b>${esc(cleanError(e))}</div>`;
    $('#md-gcount').textContent = '0';
  }
}
function mdTab(tab) {
  $('#md-tabs').setActive && $('#md-tabs').setActive(tab);
  $('#md-body').classList.toggle('hidden', tab !== 'desc');
  $('#md-gallery').classList.toggle('hidden', tab !== 'gallery');
  $('#md-scroll').scrollTop = 0;
}
initSeg($('#md-tabs'), (tab) => mdTab(tab));
const closeModDetails = () => { $('#md-modal').classList.remove('open'); md.card = null; mdViewer(false); };
$('#md-close').addEventListener('click', closeModDetails);
$('#md-modal').addEventListener('mousedown', (e) => { if (e.target.id === 'md-modal') closeModDetails(); });
$('#md-actions').addEventListener('click', (e) => {
  if (!e.target.closest('#md-install') || !md.card) return;
  const btn = $('.install-btn', md.card);
  closeModDetails();
  btn && btn.click();
});
// links: Modrinth and CurseForge pages open in the browser, any other link is copied
$('#md-body').addEventListener('click', (e) => {
  const a = e.target.closest('a[href]');
  if (!a) {
    const img = e.target.closest('img');
    if (img && !img.closest('a')) { md.view = -1; mdViewer(true, img.src, img.alt); }
    return;
  }
  if (/^https:\/\/(modrinth|www\.curseforge)\.com\//.test(a.href)) return;
  e.preventDefault();
  navigator.clipboard.writeText(a.href).then(() => toast(`Link copied: ${a.href.length > 60 ? a.href.slice(0, 57) + '…' : a.href}`), () => {});
});
function mdViewer(show, src, cap) {
  $('#md-viewer').classList.toggle('hidden', !show);
  if (!show) return;
  $('#md-v-img').src = src;
  $('#md-v-cap').textContent = cap || '';
  const many = md.view >= 0 && md.data && md.data.gallery.length > 1;
  $('#md-v-prev').classList.toggle('hidden', !many);
  $('#md-v-next').classList.toggle('hidden', !many);
}
function mdShow(i) {
  const g = md.data.gallery, n = g.length;
  md.view = (i + n) % n;
  const s = g[md.view];
  mdViewer(true, s.raw, [s.title, s.description].filter(Boolean).join(' – '));
}
$('#md-gallery').addEventListener('click', (e) => { const b = e.target.closest('.md-shot'); if (b) mdShow(Number(b.dataset.i)); });
$('#md-v-prev').addEventListener('click', (e) => { e.stopPropagation(); mdShow(md.view - 1); });
$('#md-v-next').addEventListener('click', (e) => { e.stopPropagation(); mdShow(md.view + 1); });
$('#md-v-x').addEventListener('click', (e) => { e.stopPropagation(); mdViewer(false); });
$('#md-viewer').addEventListener('click', (e) => { if (e.target.id === 'md-viewer') mdViewer(false); });
addEventListener('keydown', (e) => {
  if ($('#md-viewer').classList.contains('hidden')) {
    if (e.key === 'Escape' && $('#md-modal').classList.contains('open')) closeModDetails();
    return;
  }
  if (e.key === 'Escape') mdViewer(false);
  else if (md.view >= 0 && e.key === 'ArrowLeft') mdShow(md.view - 1);
  else if (md.view >= 0 && e.key === 'ArrowRight') mdShow(md.view + 1);
});
$('#mods-scroll').addEventListener('click', (e) => {
  const hit = e.target.closest('.mod-icon, .mod-title b, .mod-desc, .mod-shot');
  if (!hit) return;
  const card = hit.closest('.mod-card');
  if (!card || card.classList.contains('off') || card.classList.contains('skeleton')) return;
  openModDetails(card);
});

/** 2.22.8: every version of an installed mod (this Minecraft first) – pick one and it is swapped in. */
const versionPicker = (() => {
  let cur = null, data = null, busy = false;
  const list = $('#ver-list');
  const fmtDate = (d) => new Date(d).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
  function render() {
    if (!data) return;
    const q = $('#ver-filter').value.trim().toLowerCase();
    const rows = data.versions.filter((v) => !q || `${v.number} ${v.name}`.toLowerCase().includes(q));
    if (!rows.length) { list.innerHTML = `<p class="ver-empty">${data.versions.length ? 'No version matches that.' : `No ${$('#ver-all').checked ? '' : `Minecraft ${esc(data.mc)} `}builds of this one.`}</p>`; return; }
    list.innerHTML = rows.slice(0, 200).map((v) => `
      <div class="ver-row${v.current ? ' current' : ''}" data-v="${esc(v.id)}">
        <div class="vi"><b>${esc(v.number)}</b><small>${esc(v.name && v.name !== v.number ? `${v.name} · ` : '')}${fmtDate(v.date)} · Minecraft ${esc(v.mc.slice(-3).join(', '))}${v.mc.length > 3 ? ' …' : ''}</small></div>
        ${v.fits ? '' : '<span class="vt other-mc">Other MC</span>'}<span class="vt ${esc(v.type)}">${esc(v.type)}</span>
        ${v.current ? '<span class="now">Installed</span>' : `<button class="btn ${v.fits ? 'btn-ghost' : 'btn-danger'}" data-use>Use</button>`}
      </div>`).join('');
  }
  async function load() {
    list.innerHTML = '<p class="ver-empty">Loading versions…</p>';
    try {
      data = await api.mods.versions(cur.id, profileKey(), $('#ver-all').checked);
      $('#ver-title').textContent = `${data.title} – versions`;
      $('#ver-sub').textContent = `For ${profileLabel()} · the newest is at the top. Pick any version and Slime Client swaps it in.`;
      render();
    } catch (e) {
      list.innerHTML = `<p class="ver-empty">${esc(cleanError(e))}</p>`;
    }
  }
  async function use(v) {
    if (busy) return;
    if (!v.fits) {
      const ok = await askChoice({ title: `Use ${v.number} anyway?`, text: `It is made for Minecraft ${v.mc.join(', ')}, not ${data.mc}. The game may not start with it – Slime Client will tell you if it doesn't.`, icon: ICON_WARN, warn: true,
        choices: [{ value: 'yes', label: 'Use it anyway', primary: true }, { value: null, label: 'Cancel' }] });
      if (ok !== 'yes') return;
    }
    busy = true;
    const btn = $(`.ver-row[data-v="${CSS.escape(v.id)}"] [data-use]`, list);
    if (btn) { btn.disabled = true; btn.textContent = 'Installing…'; }
    try {
      const r = await api.mods.setVersion(cur.id, profileKey(), v.id);
      toast(`${r.title} is now on version ${r.number || v.number}`, 'ok');
      close();
      refreshMods(true);
    } catch (e) {
      toast(cleanError(e), 'error');
      if (btn) { btn.disabled = false; btn.textContent = 'Use'; }
    } finally { busy = false; }
  }
  const close = () => $('#ver-modal').classList.remove('open');
  list.addEventListener('click', (e) => {
    const b = e.target.closest('[data-use]');
    if (!b) return;
    const v = data.versions.find((x) => x.id === b.closest('.ver-row').dataset.v);
    if (v) use(v);
  });
  $('#ver-filter').addEventListener('input', render);
  $('#ver-all').addEventListener('change', load);
  $('#ver-close').addEventListener('click', close);
  $('#ver-modal').addEventListener('mousedown', (e) => { if (e.target.id === 'ver-modal') close(); });
  return {
    open(id, title) {
      cur = { id }; data = null;
      $('#ver-title').textContent = `${title} – versions`;
      $('#ver-sub').textContent = '';
      $('#ver-filter').value = '';
      $('#ver-all').checked = false;
      $('#ver-modal').classList.add('open');
      load();
    },
  };
})();

$('#mod-grid').addEventListener('click', async (e) => {
  const cfg = e.target.closest('.cfg-chip[data-cfg]');
  if (cfg) {
    if (window.CFG) CFG.open(profileKey(), cfg.dataset.cfg, $('.mod-title b', cfg.closest('.mod-card')).textContent);
    return;
  }
  const ver = e.target.closest('.ver-chip[data-ver]');
  if (ver) {
    const card = ver.closest('.mod-card');
    versionPicker.open(card.dataset.id, $('.mod-title b', card).textContent);
    return;
  }
  const use = e.target.closest('.use-btn[data-use]');
  if (use) {
    const card = use.closest('.mod-card');
    await api.mods.useShader(use.dataset.use === 'on' ? card.dataset.id : null, profileKey());
    toast(use.dataset.use === 'on' ? `${$('.mod-title b', card).textContent} is now your shader` : 'Shaders turned off');
    refreshMods(true);
    return;
  }
  const on = e.target.closest('.install-btn[data-enable]');
  if (on) {
    const card = on.closest('.mod-card');
    on.classList.add('loading');
    try {
      await api.mods.enable(profileKey(), card.dataset.file);
      toast(`${$('.mod-title b', card).textContent} is back on`);
      refreshMods(true);
    } catch (err) {
      on.classList.remove('loading');
      toast(cleanError(err), 'error');
    }
    return;
  }
  const btn = e.target.closest('.install-btn[data-act]');
  if (!btn) return;
  const card = btn.closest('.mod-card');
  const id = card.dataset.id;
  const version = profileKey();
  const kind = state.mods.kind;
  const title = $('.mod-title b', card).textContent;
  btn.classList.add('loading');
  try {
    if (btn.dataset.act === 'install') {
      await api.mods.install(id, version, kind);
      toast({
        mod: `${title} installed`,
        resourcepack: `${title} installed and switched on`,
        shader: `${title} installed – it's on the next time you play`,
      }[kind]);
      btn.outerHTML = installButton({ installed: true });
    } else if (btn.dataset.act === 'manual') {
      const go = await askChoice({ title: `Get ${title} from CurseForge`, text: 'Its author only allows downloads on curseforge.com. Slime Client opens the page – when the download is in your Downloads folder, it is added by itself.',
        choices: [{ value: 'yes', label: 'Open CurseForge', primary: true }, { value: null, label: 'Cancel' }] });
      if (go !== 'yes') { btn.classList.remove('loading'); return; }
      const r = await api.mods.manual(id, version, kind);
      if (!r) { btn.classList.remove('loading'); toast(`${title} was not downloaded – click Get to try again`); return; }
      toast(`${title} installed`);
      btn.outerHTML = installButton({ installed: true });
    } else if (/^file:mod:/.test(id) && !selectedPack()) {
      // a mod you added by hand is only turned off (mods-disabled), so it is never lost
      await api.mods.disable(version, id.slice('file:mod:'.length));
      toast(`${title} turned off – turn it back on under Turned off`);
      refreshMods(true);
      return;
    } else {
      await api.mods.remove(id, version);
      toast(`${title} removed`);
      if (state.mods.tab === 'installed') {
        card.style.transition = 'opacity .3s, transform .3s';
        card.style.opacity = '0';
        card.style.transform = 'scale(.96)';
        await sleep(280);
      }
      btn.outerHTML = installButton({});
    }
    state.mods.installed = await api.mods.installed(version);
    $('#installed-count').textContent = state.mods.installed.length;
    if (state.mods.tab === 'installed') refreshMods();
  } catch (err) {
    btn.classList.remove('loading');
    toast(cleanError(err), 'error');
  }
});

// ===================================================================== modpacks page
const ICON_EXPORT = '<svg viewBox="0 0 24 24"><path d="M12 15V3"/><path d="m7 8 5-5 5 5"/><path d="M5 13v6a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-6"/></svg>';
const ICON_VERSIONS = '<svg viewBox="0 0 24 24"><path d="M4 7h10"/><path d="M18 7h2"/><circle cx="16" cy="7" r="2"/><path d="M4 17h2"/><path d="M10 17h10"/><circle cx="8" cy="17" r="2"/></svg>';
const ICON_FOLDER = '<svg viewBox="0 0 24 24"><path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/></svg>';
const ICON_TRASH = '<svg viewBox="0 0 24 24"><path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/></svg>';
const ICON_BOOST = '<svg viewBox="0 0 24 24"><path d="M13 2 4 14h7l-1 8 9-12h-7z"/></svg>';
const PLAY_SMALL = '<svg viewBox="0 0 24 24"><path d="M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5z"/></svg>';

initSeg($('#packs-tabs'), (tab) => {
  state.packs.tab = tab;
  $('#packs-mine-bar').classList.toggle('hidden', tab !== 'mine');
  $('#packs-browse-bar').classList.toggle('hidden', tab === 'mine' || tab === 'slime');
  $('#packs-slime-bar').classList.toggle('hidden', tab !== 'slime');
  $('#packs-search').placeholder = `Search modpacks on ${tab === 'curseforge' ? 'CurseForge' : 'Modrinth'}...`;
  renderPacks(true);
});

function packIcon(p, cls = 'pack-icon') {
  const initials = esc(p.name || p.title || '?').split(/\s+/).map((w) => w[0]).join('').slice(0, 2).toUpperCase();
  return p.icon ? `<div class="${cls} letters img-wait" data-src="${esc(p.icon)}">${initials}</div>` : `<div class="${cls} letters">${initials}</div>`;
}

// 2.21: your own picture for a modpack (cut to a square, 256px) – or back to the one it came with
async function changePackIcon(id) {
  const p = state.packs.list.find((x) => x.id === id);
  if (!p) return;
  let pick = 'new';
  if (p.icon) {
    const orig = p.iconOriginal && p.icon !== p.iconOriginal;
    pick = await askChoice({ title: `Picture for ${p.name}`, text: 'Any PNG or JPG works – it is cut to a square for you.', choices: [
      { value: 'new', label: 'Choose a new picture', sub: 'From your computer', primary: true },
      orig ? { value: 'original', label: 'Use the original picture', sub: 'The one the modpack came with' } : { value: 'remove', label: 'Remove the picture', sub: 'Shows the initials instead' },
      { value: null, label: 'Cancel', sub: '' },
    ] });
    if (!pick) return;
  }
  try {
    if (pick === 'new') {
      const icon = await api.packs.pickIcon();
      if (!icon) return;
      await api.packs.update(id, { icon });
    } else if (pick === 'original') await api.packs.update(id, { restoreIcon: true });
    else await api.packs.update(id, { icon: null });
    toast(`Picture of ${p.name} changed`);
    renderPacks();
  } catch (e) {
    toast(cleanError(e), 'error');
  }
}

function myPackCard(p, i) {
  const sel = state.settings.pack === p.id;
  return `
    <div class="pack-card${sel ? ' selected' : ''}" data-id="${esc(p.id)}" style="animation-delay:${Math.min(i, 12) * 30}ms">
      <div class="pack-icon-wrap" data-act="icon" title="Change the picture">${packIcon(p)}</div>
      <div class="pack-body">
        <b>${esc(p.name)}${sel ? ' <span class="tag active-tag">Selected</span>' : ''}</b>
        <small>Minecraft ${esc(p.mc)} · ${LOADER_NAME[p.loader]} · ${p.mods} mod${p.mods === 1 ? '' : 's'}${p.source && p.source.from ? ` · from ${esc(p.source.from)}` : p.source && p.source.type !== 'custom' ? ` · from ${p.source.type === 'curseforge' ? 'CurseForge' : 'Modrinth'}` : ''}</small>
        ${p.missing && p.missing.length ? `<span class="tag warn" title="${esc(p.missing.join('\n'))}">${p.missing.length} file${p.missing.length === 1 ? '' : 's'} could not be downloaded</span>` : ''}
        ${p.slimeMod === false && p.loader !== 'vanilla' && (state.info.slimeJars || {})[p.mc] ? `<button class="slime-again" data-act="slimeon" title="Adds the Slime mod (cosmetics, HUD and modules) to this pack on the next launch">
          <img src="${esc(state.catalog.icon || '')}" alt=""><span>Changed your mind?</span><b>Turn on Slime Mods</b></button>` : ''}
      </div>
      <div class="pack-actions">
        <button class="btn btn-accent" data-act="play">${PLAY_SMALL}Play</button>
        <button class="btn btn-ghost" data-act="mods" ${p.loader === 'vanilla' ? 'disabled title="Vanilla packs have no mods"' : ''}>Mods</button>
        ${p.loader === 'vanilla' ? '' : `<button class="icon-btn boost-btn${p.boost ? ' on' : ''}" data-act="boost" title="FPS Boost for this pack: ${p.boost ? 'on' : 'off'} – click to turn it ${p.boost ? 'off' : 'on'}">${ICON_BOOST}</button>`}
        <button class="icon-btn" data-act="versions" title="Change the Minecraft or ${p.loader === 'vanilla' ? 'game' : LOADER_NAME[p.loader]} version">${ICON_VERSIONS}</button>
        <button class="icon-btn" data-act="export" title="Export as .mrpack (share it, or play it in another launcher)">${ICON_EXPORT}</button>
        <button class="icon-btn" data-act="folder" title="Open folder">${ICON_FOLDER}</button>
        <button class="icon-btn danger" data-act="delete" title="Delete">${ICON_TRASH}</button>
      </div>
    </div>`;
}

function browseCard(h, i) {
  return `
    <div class="mod-card pack-browse" style="animation-delay:${Math.min(i, 12) * 30}ms" data-id="${esc(h.id)}" data-source="${esc(h.source)}">
      ${packIcon(h, 'mod-icon')}
      <div class="mod-body">
        <div class="mod-title"><b>${esc(h.title)}</b>${h.author ? `<small>by ${esc(h.author)}</small>` : ''}</div>
        <div class="mod-desc">${esc(h.description)}</div>
        <div class="mod-foot">
          <div class="mod-meta">
            <span>${ICON_DL}${fmt(h.downloads || 0)}</span>
            ${(h.versions || []).map((v) => `<span class="tag">${esc(v)}</span>`).join('')}
          </div>
          <button class="install-btn" data-act="install">${ICON_PLUS}<span>Install</span><i class="spinner"></i></button>
        </div>
      </div>
    </div>`;
}

async function renderPacks(reset = false) {
  const grid = $('#pack-grid'), empty = $('#packs-empty'), more = $('#packs-more');
  empty.classList.add('hidden');
  $('#pack-vanilla-btn').classList.toggle('hidden', !state.settings.pack);
  if (state.packs.tab === 'mine') {
    more.classList.add('hidden');
    await loadPacks();
    grid.className = 'pack-grid';
    grid.innerHTML = state.packs.list.map(myPackCard).join('');
    if (!state.packs.list.length) {
      empty.classList.remove('hidden');
      empty.innerHTML = '<b>No modpacks yet</b>Create one, import a .mrpack / CurseForge .zip, or install one from Modrinth or CurseForge.';
    }
    return;
  }
  if (state.packs.tab === 'slime') {
    more.classList.add('hidden');
    await renderSlimePacks();
    return;
  }
  const key = `${state.packs.tab}|${state.packs.query}`;
  if (!reset && state.packs.loadedFor === key) return;
  state.packs.loadedFor = key;
  state.packs.offset = 0;
  grid.className = 'mod-grid';
  grid.innerHTML = skeletons(8);
  more.classList.add('hidden');
  await loadPacksPage(true, key);
}

async function loadPacksPage(replace, key) {
  const grid = $('#pack-grid'), more = $('#packs-more'), empty = $('#packs-empty');
  try {
    const res = await api.packs.search(state.packs.tab, state.packs.query, state.packs.offset);
    if (key !== state.packs.loadedFor) return;
    const html = res.hits.map(browseCard).join('');
    if (replace) grid.innerHTML = html;
    else grid.insertAdjacentHTML('beforeend', html);
    state.packs.offset += res.hits.length;
    more.classList.toggle('hidden', state.packs.offset >= res.total || !res.hits.length);
    if (!res.hits.length && replace) {
      empty.classList.remove('hidden');
      empty.innerHTML = `<b>Nothing found</b>No modpacks match “${esc(state.packs.query)}”.`;
    }
  } catch (e) {
    grid.innerHTML = '';
    empty.classList.remove('hidden');
    empty.innerHTML = `<b>${state.packs.tab === 'curseforge' ? 'CurseForge' : 'Modrinth'} is unreachable</b>${esc(cleanError(e))}`;
    state.packs.loadedFor = null;
  }
}

let packSearchTimer;
$('#packs-search').addEventListener('input', (e) => {
  clearTimeout(packSearchTimer);
  packSearchTimer = setTimeout(() => { state.packs.query = e.target.value.trim(); renderPacks(true); }, 320);
});
$('#packs-more').addEventListener('click', () => loadPacksPage(false, state.packs.loadedFor));
$('#pack-vanilla-btn').addEventListener('click', async () => {
  await selectPack(null);
  toast(`Back to Minecraft ${state.settings.version}`);
  renderPacks();
});

// installing / importing: one at a time, with a progress bar
let packJob = false;
api.packs.onProgress((p) => {
  if (!packJob) return;
  $('#pack-progress').classList.remove('hidden');
  $('#pack-progress-text').textContent = p.stage;
  $('#pack-progress-pct').textContent = p.percent == null ? '' : `${Math.round(p.percent)}%`;
  $('#pack-progress-fill').style.width = `${p.percent || 0}%`;
});
async function packTask(run) {
  if (packJob) return toast('Another modpack is still installing – one moment.', 'error');
  packJob = true;
  try {
    const r = await run();
    if (!r) return; // the file dialog was cancelled
    await loadPacks();
    state.settings.pack = r.pack.id;
    updateVersionUI();
    state.mods.loadedFor = null;
    toast(r.missing && r.missing.length ? `${r.pack.name} installed – ${r.missing.length} file(s) could not be downloaded` : `${r.pack.name} installed and selected – hit Play!`, r.missing && r.missing.length ? 'error' : 'ok');
    $('#packs-tabs').setActive('mine');
    state.packs.tab = 'mine';
    $('#packs-mine-bar').classList.remove('hidden');
    $('#packs-browse-bar').classList.add('hidden');
    $('#packs-slime-bar').classList.add('hidden');
    renderPacks();
  } catch (e) {
    const msg = cleanError(e);
    toast(/Import stopped/.test(msg) ? 'Import stopped – nothing was installed.' : msg, /Import stopped/.test(msg) ? 'ok' : 'error');
  } finally {
    packJob = false;
    $('#pack-progress').classList.add('hidden');
  }
}
// ---------------------------------------------------------------- Slime Packs (2.26.4)
// Modpacks the owner suggests: everyone installs them with one click; the owner uploads one of their own packs with a
// name, description and picture, and can edit, update or remove it again.
let slimePackList = [];
const ICON_EDIT = '<svg viewBox="0 0 24 24"><path d="M4 20h4L19 9l-4-4L4 16z"/><path d="m14 6 4 4"/></svg>';
const ICON_UP = '<svg viewBox="0 0 24 24"><path d="M12 19V8m0 0-4 4m4-4 4 4M5 4h14"/></svg>';
const ICON_CHEV_L = '<svg viewBox="0 0 24 24"><path d="M15 6l-6 6 6 6"/></svg>';
const ICON_CHEV_R = '<svg viewBox="0 0 24 24"><path d="M9 6l6 6-6 6"/></svg>';
const ICON_PICS = '<svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="2"/><path d="m3 16 5-5 4 4 3-3 6 6"/><circle cx="15.5" cy="9.5" r="1.5"/></svg>';
const SP_MAX_PICS = 12;
function slimePackCard(p, i, owner) {
  const what = [`${p.mods} mod${p.mods === 1 ? '' : 's'}`, p.resourcepacks ? `${p.resourcepacks} resource pack${p.resourcepacks === 1 ? '' : 's'}` : '', p.shaders ? `${p.shaders} shader${p.shaders === 1 ? '' : 's'}` : ''].filter(Boolean).join(' · ');
  return `
    <div class="slsp-card" data-id="${esc(p.id)}" style="animation-delay:${Math.min(i, 12) * 40}ms">
      <div class="slsp-shots${p.images.length ? ' has' : ''}" data-shot="0"${p.images.length ? ' title="Look at the pictures"' : ''}>
        <div class="slsp-img${p.image ? ' img-wait' : ''}"${p.image ? ` data-src="${esc(p.image)}"` : ''}>${p.image ? '' : `<span>${esc(initialsOf(p.name))}</span>`}</div>
        ${p.images.length > 1 ? `<button class="slsp-nav prev" data-shotnav="-1" title="Previous picture">${ICON_CHEV_L}</button><button class="slsp-nav next" data-shotnav="1" title="Next picture">${ICON_CHEV_R}</button>
        <span class="slsp-count">${ICON_PICS}<em>1</em>/${p.images.length}</span>
        <div class="slsp-dots">${p.images.map((_, j) => `<i${j ? '' : ' class="on"'}></i>`).join('')}</div>` : ''}
      </div>
      <div class="slsp-body">
        <b>${esc(p.name)}</b>
        <small>Minecraft ${esc(p.mc)} · ${esc(LOADER_NAME[p.loader] || p.loader)} · ${esc(what)}</small>
        ${p.description ? `<p class="slsp-desc-text">${esc(p.description)}</p>` : ''}
        <div class="slsp-foot">
          <span class="slsp-dl">${ICON_DL}${fmt(p.downloads || 0)}</span>
          ${owner ? `<button class="icon-btn" data-sp="edit" title="Edit name, description and picture">${ICON_EDIT}</button>
            <button class="icon-btn" data-sp="update" title="Upload a newer version of the modpack">${ICON_UP}</button>
            <button class="icon-btn danger" data-sp="delete" title="Remove it from Slime Packs">${ICON_TRASH}</button>` : ''}
          <button class="install-btn" data-sp="install">${ICON_PLUS}<span>Install</span><i class="spinner"></i></button>
        </div>
      </div>
    </div>`;
}
async function renderSlimePacks() {
  const grid = $('#pack-grid'), empty = $('#packs-empty'), owner = ownerNow();
  $('#sp-upload-btn').classList.toggle('hidden', !owner);
  grid.className = 'slsp-grid';
  grid.innerHTML = skeletons(3);
  try {
    slimePackList = await api.slimePacks.list();
  } catch (e) {
    if (state.packs.tab !== 'slime') return;
    grid.innerHTML = '';
    empty.classList.remove('hidden');
    empty.innerHTML = `<b>The Slime server is unreachable</b>${esc(cleanError(e))}`;
    return;
  }
  if (state.packs.tab !== 'slime') return;
  grid.innerHTML = slimePackList.map((p, i) => slimePackCard(p, i, owner)).join('');
  empty.classList.toggle('hidden', slimePackList.length > 0);
  if (!slimePackList.length) empty.innerHTML = owner ? '<b>No Slime Packs yet</b>Upload one of your modpacks with “Upload modpack” – everyone sees it here.' : '<b>No Slime Packs yet</b>New modpacks from Slime Client show up here soon.';
}

// the upload / edit window (owner)
// 2.31.2: up to 12 pictures – { k, url } already on the server or { data } picked now; the first one is the cover.
const spForm = { mode: 'new', id: null, pics: [], picsChanged: false };
function spPics() {
  const box = $('#sp-pics'), n = spForm.pics.length;
  box.innerHTML = spForm.pics.map((pic, i) => `
    <div class="sp-thumb" draggable="true" data-i="${i}" style="background-image:url('${String(pic.data || pic.url).replace(/'/g, '%27')}')">
      ${i ? '' : '<span class="sp-cover">Cover</span>'}
      ${i ? `<button type="button" class="sp-thumb-btn left" data-pic="left" title="Move it forward">${ICON_CHEV_L}</button>` : ''}
      <button type="button" class="sp-thumb-btn del" data-pic="del" title="Remove this picture"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>
    </div>`).join('') + (n < SP_MAX_PICS ? `<button type="button" class="sp-thumb sp-add" data-pic="add">${ICON_PLUS}<span>${n ? 'Add more' : 'Add pictures'}</span></button>` : '');
  $('#sp-pics-count').textContent = `${n}/${SP_MAX_PICS}`;
}
function spMovePic(from, to) {
  if (from === to || from < 0 || to < 0 || from >= spForm.pics.length || to >= spForm.pics.length) return;
  const [x] = spForm.pics.splice(from, 1);
  spForm.pics.splice(to, 0, x);
  spForm.picsChanged = true;
  spPics();
}
async function spAddPics() {
  try {
    const free = SP_MAX_PICS - spForm.pics.length;
    if (free <= 0) return toast(`A Slime Pack has at most ${SP_MAX_PICS} pictures.`, 'error');
    const imgs = await api.slimePacks.pickImages(free);
    if (!imgs || !imgs.length) return;
    spForm.pics.push(...imgs.slice(0, free).map((data) => ({ data })));
    spForm.picsChanged = true;
    spPics();
  } catch (e) { toast(cleanError(e), 'error'); }
}
$('#sp-pics').addEventListener('click', (e) => {
  const b = e.target.closest('[data-pic]');
  if (!b) return;
  if (b.dataset.pic === 'add') return spAddPics();
  const i = Number(b.closest('.sp-thumb').dataset.i);
  if (b.dataset.pic === 'del') { spForm.pics.splice(i, 1); spForm.picsChanged = true; spPics(); }
  else if (b.dataset.pic === 'left') spMovePic(i, i - 1);
});
// drag a picture to another place (the first one is the cover)
let spDragFrom = -1;
$('#sp-pics').addEventListener('dragstart', (e) => { const t = e.target.closest('.sp-thumb[data-i]'); spDragFrom = t ? Number(t.dataset.i) : -1; if (t) t.classList.add('dragging'); });
$('#sp-pics').addEventListener('dragover', (e) => { if (spDragFrom >= 0 && e.target.closest('.sp-thumb[data-i]')) e.preventDefault(); });
$('#sp-pics').addEventListener('drop', (e) => { const t = e.target.closest('.sp-thumb[data-i]'); if (t && spDragFrom >= 0) { e.preventDefault(); spMovePic(spDragFrom, Number(t.dataset.i)); } spDragFrom = -1; });
$('#sp-pics').addEventListener('dragend', () => { spDragFrom = -1; for (const t of $('#sp-pics').querySelectorAll('.dragging')) t.classList.remove('dragging'); });
async function openSlimePackForm(mode, p) {
  await loadPacks();
  Object.assign(spForm, { mode, id: p ? p.id : null, pics: p ? p.images.map((im) => ({ k: im.k, url: im.url })) : [], picsChanged: false });
  const own = state.packs.list;
  if (mode !== 'edit' && !own.length) return toast('Create or install a modpack under My packs first – then upload it here.', 'error');
  $('#sp-modal-title').textContent = mode === 'new' ? 'Upload a Slime Pack' : mode === 'update' ? `New version of ${p.name}` : `Edit ${p.name}`;
  $('#sp-modal-sub').textContent = mode === 'update' ? 'Pick the modpack with the changes – players who install it from now on get this version.' : 'Everyone sees it under Modpacks → Slime Packs and can install it with one click.';
  $('#sp-source').innerHTML = own.map((x) => `<option value="${esc(x.id)}">${esc(x.name)} – ${esc(LOADER_NAME[x.loader] || x.loader)} ${esc(x.mc)}</option>`).join('');
  const sameName = p && own.find((x) => x.name === p.name);
  if (sameName) $('#sp-source').value = sameName.id;
  else if (state.settings.pack && own.some((x) => x.id === state.settings.pack)) $('#sp-source').value = state.settings.pack;
  $('#sp-source').classList.toggle('hidden', mode === 'edit');
  $('#sp-source-label').classList.toggle('hidden', mode === 'edit');
  const src = () => own.find((x) => x.id === $('#sp-source').value);
  $('#sp-name').value = p ? p.name : (src() || {}).name || '';
  $('#sp-desc').value = p ? p.description || '' : '';
  $('#sp-source').onchange = () => { if (mode === 'new') $('#sp-name').value = (src() || {}).name || ''; };
  spPics();
  $('#sp-save span').textContent = mode === 'edit' ? 'Save' : 'Upload';
  $('#sp-modal').classList.add('open');
  setTimeout(() => $('#sp-name').focus(), 60);
}
const closeSpModal = () => $('#sp-modal').classList.remove('open');
$('#sp-close').addEventListener('click', closeSpModal);
$('#sp-upload-btn').addEventListener('click', () => openSlimePackForm('new'));
$('#sp-save').addEventListener('click', async () => {
  const btn = $('#sp-save'), name = $('#sp-name').value.trim(), description = $('#sp-desc').value.trim();
  if (!name) return toast('Give the Slime Pack a name.', 'error');
  if (btn.classList.contains('loading')) return;
  btn.classList.add('loading');
  try {
    if (spForm.mode === 'edit') {
      await api.account.request('POST', '/api/admin/slimepacks', { id: spForm.id, name, description });
      if (spForm.picsChanged) await api.slimePacks.saveImages(spForm.id, spForm.pics.map((x) => (x.data ? { data: x.data } : { k: x.k })));
      toast(`${name} saved`, 'ok');
      closeSpModal();
    } else {
      if (packJob) return toast('Another modpack is still installing – one moment.', 'error');
      packJob = true;
      closeSpModal();
      try {
        await api.slimePacks.upload(`pack:${$('#sp-source').value}`, { id: spForm.id, name, description },
          spForm.picsChanged ? spForm.pics.map((x) => (x.data ? { data: x.data } : { k: x.k })) : null);
      } finally {
        packJob = false;
        $('#pack-progress').classList.add('hidden');
      }
      toast(spForm.mode === 'update' ? `${name} is updated – new installs get this version` : `${name} is now a Slime Pack – everyone can install it`, 'ok');
    }
    renderSlimePacks();
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
});

// 2.31.2: flip through a pack's pictures on its card, or open them big (arrows, thumbnails, ← → and Esc)
function spShowShot(shots, p, i) {
  const n = p.images.length;
  i = ((i % n) + n) % n;
  shots.dataset.shot = String(i);
  const el = shots.querySelector('.slsp-img'), url = p.images[i].url;
  el.dataset.src = url;
  loadIcon(el, url);
  const c = shots.querySelector('.slsp-count em');
  if (c) c.textContent = String(i + 1);
  shots.querySelectorAll('.slsp-dots i').forEach((d, j) => d.classList.toggle('on', j === i));
}
const spGal = { p: null, i: 0 };
function spGalShow(i) {
  const p = spGal.p, n = p.images.length;
  spGal.i = ((i % n) + n) % n;
  const big = $('#spg-img');
  big.classList.remove('in');
  void big.offsetWidth;
  big.src = p.images[spGal.i].url;
  big.classList.add('in');
  $('#spg-count').textContent = `${spGal.i + 1} / ${n}`;
  $('#spg-thumbs').querySelectorAll('button').forEach((t, j) => t.classList.toggle('on', j === spGal.i));
  const on = $('#spg-thumbs').querySelector('.on');
  if (on) on.scrollIntoView({ block: 'nearest', inline: 'center', behavior: 'smooth' });
}
function openSpGallery(p, i) {
  if (!p.images.length) return;
  spGal.p = p;
  $('#spg-title').textContent = p.name;
  $('#spg-sub').textContent = `Minecraft ${p.mc} · ${LOADER_NAME[p.loader] || p.loader}`;
  $('#spg-thumbs').innerHTML = p.images.length > 1 ? p.images.map((im, j) => `<button type="button" data-j="${j}" style="background-image:url('${String(im.url).replace(/'/g, '%27')}')"></button>`).join('') : '';
  $('#sp-gallery').classList.toggle('single', p.images.length < 2);
  $('#sp-gallery').classList.add('open');
  spGalShow(i || 0);
}
const closeSpGallery = () => $('#sp-gallery').classList.remove('open');
$('#spg-close').addEventListener('click', closeSpGallery);
$('#spg-prev').addEventListener('click', () => spGalShow(spGal.i - 1));
$('#spg-next').addEventListener('click', () => spGalShow(spGal.i + 1));
$('#spg-thumbs').addEventListener('click', (e) => { const t = e.target.closest('[data-j]'); if (t) spGalShow(Number(t.dataset.j)); });
$('#sp-gallery').addEventListener('click', (e) => { if (e.target.id === 'sp-gallery' || e.target.classList.contains('spg-stage')) closeSpGallery(); });
document.addEventListener('keydown', (e) => {
  if (!$('#sp-gallery').classList.contains('open')) return;
  if (e.key === 'Escape') { closeSpGallery(); e.stopPropagation(); }
  else if (e.key === 'ArrowLeft') spGalShow(spGal.i - 1);
  else if (e.key === 'ArrowRight') spGalShow(spGal.i + 1);
}, true);

$('#pack-grid').addEventListener('click', async (e) => {
  const shots = e.target.closest('.slsp-shots.has');
  if (shots) {
    const pk = slimePackList.find((x) => x.id === shots.closest('.slsp-card').dataset.id);
    if (!pk) return;
    const nav = e.target.closest('[data-shotnav]');
    if (nav) spShowShot(shots, pk, Number(shots.dataset.shot) + Number(nav.dataset.shotnav));
    else openSpGallery(pk, Number(shots.dataset.shot));
    return;
  }
  const b = e.target.closest('[data-sp]');
  if (!b) {
    // the description opens up on a click
    const d = e.target.closest('.slsp-desc-text');
    if (d) d.classList.toggle('open');
    return;
  }
  const card = b.closest('.slsp-card'), p = slimePackList.find((x) => x.id === card.dataset.id);
  if (!p) return;
  const act = b.dataset.sp;
  if (act === 'install') {
    const ok = await askChoice({ title: `Install ${p.name}?`, text: `Minecraft ${p.mc} · ${LOADER_NAME[p.loader] || p.loader}. It becomes a new modpack of your own with its own worlds and settings.`,
      choices: [{ value: 'yes', label: 'Install', sub: `${Math.max(1, Math.round((p.size || 0) / 1048576))} MB from the Slime server, the mods from Modrinth / CurseForge`, primary: true }, { value: null, label: 'Cancel' }] });
    if (ok !== 'yes') return;
    await packTask(() => api.slimePacks.install(p.id, p.name));
  } else if (act === 'edit' || act === 'update') openSlimePackForm(act, p);
  else if (act === 'delete') {
    const ok = await askChoice({ title: `Remove ${p.name}?`, text: 'It disappears from Slime Packs for everyone. Packs players already installed stay theirs.', choices: [{ value: 'yes', label: 'Remove', primary: true }, { value: null, label: 'Cancel' }] });
    if (ok !== 'yes') return;
    try {
      await api.account.request('POST', '/api/admin/slimepacks', { id: p.id, remove: true });
      toast(`${p.name} is no longer a Slime Pack`);
      renderSlimePacks();
    } catch (err) { toast(cleanError(err), 'error'); }
  }
});

// ---------------------------------------------------------------- import dialog
// Step 1: the launchers found on this PC (+ a pack file). Step 2: that launcher's modpacks – one click copies it over.
const IMPORT_FILE_ICON = '<svg viewBox="0 0 24 24"><path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z"/><path d="M14 3v5h5"/></svg>';
const IMPORT_CHEVRON = '<svg class="import-go" viewBox="0 0 24 24"><path d="M9 6l6 6-6 6"/></svg>';
const imp = { launchers: null, current: null, query: '' };

function importAgo(ms) {
  if (!ms) return '';
  const d = Math.floor((Date.now() - ms) / 86400000);
  return d <= 0 ? ' · played today' : d === 1 ? ' · played yesterday' : d < 60 ? ` · played ${d} days ago` : '';
}

function renderImport() {
  const list = $('#import-list');
  const l = imp.current && imp.launchers && imp.launchers.find((x) => x.id === imp.current);
  $('#import-back').classList.toggle('hidden', !l);
  $('#import-tools').classList.toggle('hidden', !l);
  if (!l) {
    $('#import-heading').textContent = 'Import a modpack';
    $('#import-sub').textContent = 'Pick the launcher it comes from.';
    if (!imp.launchers) {
      list.innerHTML = '<div class="import-note"><i class="spinner"></i>Looking for launchers on this PC…</div>';
      return;
    }
    const rows = imp.launchers.map((x) => {
      const ok = x.instances.filter((i) => !i.problem).length;
      return `<button class="version-item import-item" data-launcher="${esc(x.id)}">
        <div class="pack-icon letters import-logo">${esc(x.label.split(/\s+/).map((w) => w[0]).join('').slice(0, 2).toUpperCase())}</div>
        <div class="import-text"><b>${esc(x.label)}</b><small>${x.error ? esc(x.error) : `${ok} modpack${ok === 1 ? '' : 's'} found`}</small></div>${IMPORT_CHEVRON}
      </button>`;
    });
    if (!imp.launchers.length) rows.push('<div class="import-note">No Modrinth App, CurseForge or Prism Launcher found on this PC.</div>');
    rows.push(`<button class="version-item import-item" data-launcher="file">
      <div class="pack-icon letters import-logo">${IMPORT_FILE_ICON}</div>
      <div class="import-text"><b>From a file</b><small>Modrinth .mrpack or CurseForge .zip</small></div>${IMPORT_CHEVRON}
    </button>`);
    list.innerHTML = rows.join('');
    return;
  }
  $('#import-heading').textContent = l.label;
  $('#import-sub').textContent = 'Click a modpack – mods, settings and worlds are copied over.';
  const q = imp.query.toLowerCase();
  const items = l.instances.filter((i) => !q || i.name.toLowerCase().includes(q));
  list.innerHTML = items.length ? items.map((i) => `
    <button class="version-item import-item${i.problem ? ' disabled' : ''}" data-instance="${esc(i.id)}" ${i.problem ? `disabled title="${esc(i.problem)}"` : ''}>
      ${packIcon(i)}
      <div class="import-text"><b>${esc(i.name)}</b>
        <small>${i.problem ? esc(i.problem) : `Minecraft ${esc(i.mc)} · ${esc(LOADER_NAME[i.loader] || i.loader)} · ${i.mods} mod${i.mods === 1 ? '' : 's'}${importAgo(i.played)}`}</small></div>
      ${i.problem ? '' : '<span class="import-cta">Import</span>'}
    </button>`).join('') : `<div class="import-note">${l.instances.length ? 'No modpack matches your search.' : `No modpacks in ${esc(l.label)} yet.`}</div>`;
}

async function openImport() {
  imp.current = null;
  imp.query = '';
  imp.launchers = null;
  $('#import-search').value = '';
  renderImport();
  $('#import-modal').classList.add('open');
  try {
    imp.launchers = await api.packs.launchers();
  } catch (e) {
    imp.launchers = [];
    toast(cleanError(e), 'error');
  }
  renderImport();
}
const closeImport = () => $('#import-modal').classList.remove('open');

$('#pack-import-btn').addEventListener('click', () => {
  if (packJob) return toast('Another modpack is still installing – one moment.', 'error');
  openImport();
});
$('#import-close').addEventListener('click', closeImport);
$('#import-modal').addEventListener('mousedown', (e) => e.target.id === 'import-modal' && closeImport());
addEventListener('keydown', (e) => e.key === 'Escape' && closeImport());
$('#import-back').addEventListener('click', () => { imp.current = null; imp.query = ''; $('#import-search').value = ''; renderImport(); });
$('#import-search').addEventListener('input', (e) => { imp.query = e.target.value.trim(); renderImport(); });
$('#import-list').addEventListener('click', (e) => {
  const btn = e.target.closest('.import-item');
  if (!btn || btn.disabled) return;
  if (btn.dataset.launcher === 'file') {
    closeImport();
    return packTask(() => api.packs.importFile());
  }
  if (btn.dataset.launcher) {
    imp.current = btn.dataset.launcher;
    renderImport();
    setTimeout(() => $('#import-search').focus(), 50);
    return;
  }
  if (btn.dataset.instance) {
    closeImport();
    packTask(() => api.packs.importLauncher(btn.dataset.instance));
  }
});

$('#pack-grid').addEventListener('click', async (e) => {
  const btn = e.target.closest('[data-act]');
  const card = e.target.closest('.pack-card, .pack-browse');
  if (!card) return;
  const id = card.dataset.id;
  if (card.classList.contains('pack-browse')) {
    if (!btn) return;
    btn.classList.add('loading');
    await packTask(() => api.packs.install(card.dataset.source, id));
    btn.classList.remove('loading');
    return;
  }
  const act = btn ? btn.dataset.act : 'select';
  if (act === 'folder') return api.packs.folder(id);
  if (act === 'icon') return changePackIcon(id);
  if (act === 'versions') return openPackVersions(id);
  // 2.28.1: Slime Mods turned on afterwards for a pack made without them
  if (act === 'slimeon') {
    const p = state.packs.list.find((x) => x.id === id);
    if (!p) return;
    try {
      await api.packs.update(id, { slimeMod: true });
      p.slimeMod = true;
      toast(`Slime Mods on for ${p.name} – the Slime mod is added on the next launch.`, 'ok');
      renderPacks();
      if (state.settings.pack === id) showModuleCount(p);
    } catch (e) { toast(cleanError(e), 'error'); }
    return;
  }
  // 2.28: FPS Boost for this pack on / off
  if (act === 'boost') {
    const p = state.packs.list.find((x) => x.id === id);
    if (!p) return;
    try {
      await api.packs.update(id, { boost: !p.boost });
      toast(!p.boost ? `FPS Boost on for ${p.name} – performance mods install on next launch (ones the pack already has are skipped).` : `FPS Boost off for ${p.name} – its performance mods are removed on next launch.`);
      renderPacks();
    } catch (e) { toast(cleanError(e), 'error'); }
    return;
  }
  if (act === 'export') {
    if (packJob) return toast('Another modpack job is still running – one moment.', 'error');
    const format = await askChoice({
      title: 'Export modpack', text: 'Pick how you want to share it.', icon: ICON_EXPORT,
      choices: [
        { value: 'slime', primary: true, ico: `<img src="${esc(state.catalog.icon || '')}" alt="">`, label: 'Slime Pack (.slimepack)',
          sub: 'For Slime Client players – keeps your Slime modules, HUD and the pack icon.' },
        { value: 'modrinth', ico: 'MR', label: 'Modrinth Pack (.mrpack)', sub: 'Opens in any launcher: Modrinth App, Prism, CurseForge …' },
      ],
    });
    if (!format) return;
    packJob = true;
    btn.classList.add('busy');
    try {
      const r = await api.packs.exportPack(id, format);
      if (r) toast(`${format === 'slime' ? 'Slime pack' : 'Modrinth pack'} exported – ${r.linked} mod${r.linked === 1 ? '' : 's'} linked from Modrinth, ${r.included} file${r.included === 1 ? '' : 's'} packed in`, 'ok');
    } catch (err) {
      toast(cleanError(err), 'error');
    } finally {
      packJob = false;
      btn.classList.remove('busy');
      $('#pack-progress').classList.add('hidden');
    }
    return;
  }
  if (act === 'delete') {
    // a second click within 3 s deletes – the pack's worlds go with it
    if (!btn.classList.contains('confirm')) {
      btn.classList.add('confirm');
      btn.title = 'Click again to delete (worlds included)';
      toast('Click the bin again to delete this modpack – its worlds are deleted too.');
      setTimeout(() => btn.classList.remove('confirm'), 3000);
      return;
    }
    try {
      await api.packs.remove(id);
      await loadPacks();
      updateVersionUI();
      toast('Modpack deleted');
      renderPacks();
    } catch (err) { toast(cleanError(err), 'error'); }
    return;
  }
  if (state.settings.pack !== id) {
    await selectPack(id);
    if (act === 'select') toast(`${selectedPack().name} selected – Play starts it`);
  }
  if (act === 'mods') {
    state.mods.kind = 'mod';
    $('#mods-kind').setActive('mod');
    go('mods');
  }
  if (act === 'play') {
    go('home');
    $('#play-btn').click();
  }
});

// ---------------------------------------------------------------- create dialog
let packLoader = 'fabric';
const loaderSeg = initSeg($('#pack-loader'), (v) => { packLoader = v; packHint(); }, 'v');
/** 2.27: does the Slime mod have a build for this version on this loader? */
const slimeAvailable = (mc, loader) => ((state.info.slimeLoaders || {})[mc] || []).includes(loader);
let packSlimeWanted = true;
function packHint() {
  const mc = $('#pack-version').value;
  $('#pack-loader-hint').textContent = {
    fabric: 'Fabric – the biggest choice of performance and client mods.',
    quilt: 'Quilt – runs Fabric mods too.',
    forge: 'Forge – the classic loader for big content mods.',
    neoforge: 'NeoForge – the modern Forge, home of most big modpacks.',
    vanilla: 'No mods – just its own worlds, settings and resource packs.',
  }[packLoader];
  // "Use Slime Mods": on by default, off and locked where there is no Slime mod for this version + loader
  const row = $('#pack-slime-row'), box = $('#pack-slime'), ok = slimeAvailable(mc, packLoader);
  row.classList.toggle('hidden', packLoader === 'vanilla');
  row.classList.toggle('off', !ok);
  box.disabled = !ok;
  box.checked = ok && packSlimeWanted;
  $('#pack-slime-note').textContent = ok ? 'Cosmetics, HUD and modules in-game' : `Slime Mods not available on ${mc}${packLoader === 'fabric' ? '' : ` with ${LOADER_NAME[packLoader]}`}`;
  // 2.28: FPS Boost for the new pack (not for vanilla, which has no mods)
  $('#pack-boost-row').classList.toggle('hidden', packLoader === 'vanilla');
  $('#pack-boost-note').textContent = state.settings.fpsBoost === false ? 'FPS Boost is off in Settings' : `Performance mods for ${LOADER_NAME[packLoader] || 'this loader'}`;
}
$('#pack-slime').addEventListener('change', (e) => { packSlimeWanted = e.target.checked; });
$('#pack-version').addEventListener('change', packHint);
$('#pack-create-btn').addEventListener('click', () => {
  const sel = $('#pack-version');
  sel.innerHTML = state.versions.map((v) => `<option value="${esc(v.id)}">${esc(v.id)}${v.slime ? ' · Slime Mods' : ''}</option>`).join('');
  sel.value = state.versions.some((v) => v.id === state.settings.version) ? state.settings.version : (state.versions[0] || {}).id;
  $('#pack-name').value = '';
  setPackPic(null);
  loaderSeg.setActive('fabric');
  packLoader = 'fabric';
  packSlimeWanted = true;
  packHint();
  $('#pack-modal').classList.add('open');
  setTimeout(() => $('#pack-name').focus(), 50);
});
const closePackModal = () => $('#pack-modal').classList.remove('open');
$('#pack-close').addEventListener('click', closePackModal);
$('#pack-modal').addEventListener('mousedown', (e) => e.target.id === 'pack-modal' && closePackModal());
addEventListener('keydown', (e) => e.key === 'Escape' && closePackModal());
$('#pack-name').addEventListener('keydown', (e) => e.key === 'Enter' && $('#pack-create').click());
// 2.21: a picture for the new pack right away
let packPic = null;
function setPackPic(icon) {
  packPic = icon;
  const el = $('#pack-pic');
  el.style.backgroundImage = icon ? `url("${icon}")` : '';
  el.classList.toggle('letters', !icon);
  el.textContent = icon ? '' : initialsOf($('#pack-name').value || '?');
  $('#pack-pic-btn').textContent = icon ? 'Change picture' : 'Choose a picture';
  $('#pack-pic-clear').classList.toggle('hidden', !icon);
}
$('#pack-name').addEventListener('input', () => !packPic && setPackPic(null));
$('#pack-pic-btn').addEventListener('click', async () => {
  try { const icon = await api.packs.pickIcon(); if (icon) setPackPic(icon); } catch (e) { toast(cleanError(e), 'error'); }
});
$('#pack-pic-clear').addEventListener('click', () => setPackPic(null));
$('#pack-create').addEventListener('click', async () => {
  const btn = $('#pack-create');
  btn.classList.add('loading');
  try {
    const p = await api.packs.create({ name: $('#pack-name').value, mc: $('#pack-version').value, loader: packLoader, icon: packPic, slimeMod: $('#pack-slime').checked, boost: packLoader !== 'vanilla' && $('#pack-boost').checked });
    closePackModal();
    await loadPacks();
    await selectPack(p.id);
    renderPacks();
    toast(p.loader === 'vanilla' ? `${p.name} created and selected` : `${p.name} created – add mods to it in the Mods tab`);
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
});

// 2.38.1: change a pack's Minecraft and loader version after it was made. A new Minecraft version opens
// "Update mods": every mod gets its build for that version, mods that don't exist for it are turned off.
const pv = { id: null, busy: false, loaders: {} };
function pvPack() { return state.packs.list.find((x) => x.id === pv.id); }
async function pvFillLoaders() {
  const p = pvPack(), mc = $('#pv-mc').value, sel = $('#pv-loader');
  if (!p || p.loader === 'vanilla') return;
  sel.disabled = true;
  sel.innerHTML = '<option>Loading versions…</option>';
  let list = [];
  try { list = pv.loaders[`${p.loader}|${mc}`] || (pv.loaders[`${p.loader}|${mc}`] = await api.packs.loaderVersions(p.loader, mc)); } catch {}
  if ($('#pv-mc').value !== mc) return;
  const newest = (list.find((l) => l.stable) || list[0] || {}).version;
  sel.innerHTML = `<option value="">Automatic – newest${newest ? ` (${esc(newest)})` : ''}</option>`
    + list.map((l) => `<option value="${esc(l.version)}">${esc(l.version)}${l.stable ? '' : ' · beta'}</option>`).join('');
  sel.value = mc === p.mc && p.loaderVersion && list.some((l) => l.version === p.loaderVersion) ? p.loaderVersion : '';
  sel.disabled = !list.length && !newest;
  if (!list.length) sel.innerHTML = `<option value="">${LOADER_NAME[p.loader]} has no version for Minecraft ${esc(mc)}</option>`;
  pvHint();
}
function pvHint() {
  const p = pvPack(), mc = $('#pv-mc').value;
  if (!p) return;
  const moved = mc !== p.mc;
  $('#pv-hint').textContent = moved && p.mods && p.loader !== 'vanilla'
    ? `Your ${p.mods} mod${p.mods === 1 ? ' is' : 's are'} updated to the builds for Minecraft ${mc} – mods that don't exist for ${mc} are turned off (not deleted).`
    : moved ? `The pack plays Minecraft ${mc} from now on. Your worlds stay – back them up before opening them in another version.`
    : p.loader === 'vanilla' ? 'Pick another Minecraft version.' : `Pick the ${LOADER_NAME[p.loader]} version this pack starts with.`;
}
function openPackVersions(id) {
  pv.id = id;
  const p = pvPack();
  if (!p) return;
  $('#pv-title').textContent = 'Change versions';
  $('#pv-sub').textContent = `${p.name} · Minecraft ${p.mc} · ${LOADER_NAME[p.loader]}${p.loaderVersion ? ` ${p.loaderVersion}` : ''}`;
  const sel = $('#pv-mc');
  const ids = state.versions.map((v) => v.id);
  if (!ids.includes(p.mc)) ids.unshift(p.mc);
  sel.innerHTML = ids.map((v) => `<option value="${esc(v)}">${esc(v)}${(state.versions.find((x) => x.id === v) || {}).slime ? ' · Slime Mods' : ''}</option>`).join('');
  sel.value = p.mc;
  const vanilla = p.loader === 'vanilla';
  $('#pv-loader').classList.toggle('hidden', vanilla);
  $('#pv-loader-label').classList.toggle('hidden', vanilla);
  $('#pv-loader-label').textContent = `${LOADER_NAME[p.loader]} version`;
  $('#pv-form').classList.remove('hidden');
  $('#pv-mods').classList.add('hidden');
  $('#pv-modal').classList.add('open');
  pvHint();
  pvFillLoaders();
}
const closePackVersions = () => { if (!pv.busy) $('#pv-modal').classList.remove('open'); };
$('#pv-close').addEventListener('click', closePackVersions);
$('#pv-modal').addEventListener('mousedown', (e) => e.target.id === 'pv-modal' && closePackVersions());
addEventListener('keydown', (e) => e.key === 'Escape' && closePackVersions());
$('#pv-mc').addEventListener('change', () => { pvHint(); pvFillLoaders(); });
$('#pv-done').addEventListener('click', () => { pv.busy = false; closePackVersions(); });
api.packs.onProgress((p) => {
  if (!pv.busy) return;
  $('#pv-stage').textContent = p.stage;
  $('#pv-pct').textContent = `${Math.round(p.percent || 0)}%`;
  $('#pv-fill').style.width = `${p.percent || 0}%`;
});
$('#pv-save').addEventListener('click', async () => {
  const p = pvPack();
  if (!p || pv.busy) return;
  if (packJob) return toast('Another modpack job is still running – one moment.', 'error');
  const mc = $('#pv-mc').value, lv = $('#pv-loader').value || null, moved = mc !== p.mc;
  const patch = {};
  if (moved) patch.mc = mc;
  if (p.loader !== 'vanilla' && (moved || lv !== (p.loaderVersion || null))) patch.loaderVersion = lv;
  if (!Object.keys(patch).length) return closePackVersions();
  const btn = $('#pv-save');
  btn.classList.add('loading');
  try {
    await api.packs.update(p.id, patch);
  } catch (e) { btn.classList.remove('loading'); return toast(cleanError(e), 'error'); }
  btn.classList.remove('loading');
  await loadPacks();
  if (state.settings.pack === p.id) updateVersionUI();
  renderPacks();
  if (!moved || p.loader === 'vanilla' || !p.mods) {
    toast(moved ? `${p.name} now plays Minecraft ${mc}` : `${p.name} starts with ${LOADER_NAME[p.loader]} ${lv || '(newest)'}`, 'ok');
    pv.busy = false;
    return closePackVersions();
  }
  // "Update mods"
  pv.busy = true;
  packJob = true;
  $('#pv-title').textContent = 'Update mods';
  $('#pv-sub').textContent = `${p.name} · Minecraft ${p.mc} → ${mc}`;
  $('#pv-form').classList.add('hidden');
  $('#pv-mods').classList.remove('hidden', 'finished');
  $('#pv-done').classList.add('hidden');
  $('#pv-result').innerHTML = '';
  $('#pv-fill').style.width = '0%';
  let r;
  try {
    r = await api.packs.switchMods(p.id);
  } catch (e) {
    r = null;
    $('#pv-result').innerHTML = `<p class="pv-sum">The mods could not be checked: ${esc(cleanError(e))}. Your mods are unchanged – try again from the Mods tab with “Updates”.</p>`;
  } finally { packJob = false; $('#pack-progress').classList.add('hidden'); }
  if (r) {
    const group = (title, color, items, fmt = (x) => `<b>${esc(x)}</b>`) => items.length
      ? `<div class="pv-group" style="--c:${color}"><h4><i></i>${title} · ${items.length}</h4><ul>${items.map((x) => `<li>${fmt(x)}</li>`).join('')}</ul></div>` : '';
    const n = r.updated.length + r.fits.length + r.restored.length;
    $('#pv-result').innerHTML = `<p class="pv-sum">${n} mod${n === 1 ? '' : 's'} ready for Minecraft ${esc(r.mc)}${r.disabled.length ? ` · ${r.disabled.length} turned off` : ''}.</p>`
      + group('Updated', '#6ee66f', r.updated, (u) => `<b>${esc(u.title)}</b> ${esc(u.from || '')} → ${esc(u.to || '')}`)
      + group('Back on (they exist for this version now)', '#5cc8ff', r.restored)
      + group(`Turned off – not made for ${esc(r.mc)} yet`, '#ffb36b', r.disabled)
      + group('Not on Modrinth – kept, could not be checked', '#c9a0ff', r.unknown)
      + group('Already fit', '#7f8b82', r.fits)
      + group('Could not be updated', '#ff6b6b', r.failed, (f) => `<b>${esc(f.title)}</b> – ${esc(f.error)}`);
  }
  $('#pv-mods').classList.add('finished');
  $('#pv-done').classList.remove('hidden');
  await loadPacks();
  renderPacks();
});

// ===================================================================== account (Slimepoints & rank)
const TYPE_KEY = { capes: 'cape', shields: 'shield', wings: 'wings', bandanas: 'bandana', companions: 'companion', deaths: 'death', auras: 'aura', armors: 'armor', emotes: 'emote', nametags: 'tag' };
const TYPE_LABEL = { capes: 'cape', shields: 'shield', wings: 'wings', bandanas: 'bandana', companions: 'pet', deaths: 'death effect', auras: 'aura', armors: 'armor', emotes: 'emote', nametags: 'nametag' };
const ICON_LOCK = '<svg viewBox="0 0 24 24"><rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg>';
const pts = (n) => Number(n || 0).toLocaleString('en-US');
const user = () => state.account && state.account.user;
const isPlus = () => Boolean(user() && user().rank === 'plus');

function owns(type, item) {
  if (!item || item.id === 'none') return true;
  const u = user();
  if (u && u.owner) return true; // the owner has everything, even items newer than the server's list
  if (item.variantOf) return owns(type, (state.catalog[type] || []).find((i) => i.id === item.variantOf)); // versions come with the item
  if (item.ownedWith) {
    const [withType, withId] = item.ownedWith.split(':');
    if (owns(withType, (state.catalog[withType] || []).find((i) => i.id === withId))) return true;
  }
  if (item.discord) return Boolean(u && u.discord); // 2.39: comes with linking Discord
  if (u && item.rarity === 'exclusive') return u.rank === 'plus';
  if (u && u.owned && u.owned[TYPE_KEY[type]]) return u.owned[TYPE_KEY[type]].includes(item.id);
  return item.price === 0; // never connected: only free items
}

// ---- owner: the test account (a normal player on the Slime server, see slimeapi.testAccount)
// What you wear is a local setting the game reads too: while you test, the test account's outfit is shown and
// yours is kept here, and put back when you switch back (or on the next start, if the launcher was closed).
const TEST_KEEP = 'slime.ownerCosmetics';
async function restoreOwnerCosmetics() {
  let saved = null;
  try { saved = JSON.parse(localStorage.getItem(TEST_KEEP) || 'null'); } catch {}
  if (!saved) return;
  try { localStorage.removeItem(TEST_KEEP); } catch {}
  await saveSettings({ cosmetics: saved });
  homeDressKey = '';
  applyCapeToViewers();
  dressHome();
  renderWardrobe();
}
// 2.33: "Start over" plays the first start of a brand-new player (everything after the sign-in): the start animation,
// the first daily bonus, the welcome card and client tour, the sound picker and the offer to import another client's
// settings. Those answers are launcher settings, so the owner's / moderator's own are kept and put back afterwards.
const FIRST_KEYS = ['clientTour', 'soundPicked', 'soundStyle', 'clientImportOffered', 'welcomeDone'];
const FIRST_KEEP = 'slime.ownerFirstRun';
async function restoreOwnerFirstRun() {
  let saved = null;
  try { saved = JSON.parse(localStorage.getItem(FIRST_KEEP) || 'null'); } catch {}
  if (!saved) return;
  try { localStorage.removeItem(FIRST_KEEP); } catch {}
  document.querySelectorAll('.ctour, .ctour-offer, .snd-pick, .imp-offer').forEach((el) => el.remove());
  await saveSettings(saved);
  soundUi(state.settings);
}
async function replayFirstStart(a) {
  try {
    if (!localStorage.getItem(FIRST_KEEP)) {
      localStorage.setItem(FIRST_KEEP, JSON.stringify(Object.fromEntries(FIRST_KEYS.map((k) => [k, state.settings[k] === undefined ? (k === 'soundStyle' ? 'new' : k === 'clientTour' ? 'old' : false) : state.settings[k]]))));
    }
  } catch {}
  await saveSettings({ clientTour: 'new', soundPicked: false, soundStyle: 'new', clientImportOffered: false });
  soundUi(state.settings);
  if (window.TOUR && TOUR.reset) TOUR.reset();
  go('home');
  if (window.StartIntro) { try { await StartIntro.preview(state.settings.startIntro === 'off' ? 'core' : (state.settings.startIntro || 'core')); } catch {} }
  // 2.38: the welcome setup (signed in already, so its account step just shows the account)
  if (window.Welcome) { try { await Welcome.open({ replay: true }); } catch {} }
  if (!(state.account && state.account.test)) return; // switched back meanwhile
  // the same order as enterApp: daily bonus, gifts, new quests, then the tour; the import offer waits for all of it
  if (a.dailyBonus) setTimeout(() => (window.R ? R.streakPopup(a.dailyBonus, showReceivedGifts) : celebrateDaily(a.dailyBonus, showReceivedGifts)), 700);
  else setTimeout(showReceivedGifts, 900);
  setTimeout(checkNewQuests, a.dailyBonus ? 7000 : 2600);
  if (window.TOUR) setTimeout(() => TOUR.maybeOffer(state.settings), a.dailyBonus ? 9000 : 4000);
  if (window.ClientImport && ClientImport.arm) ClientImport.arm();
}
async function setTestAccount(on, reset) {
  const btn = on ? $('#test-on-btn') : $('#test-off-btn');
  btn.classList.add('loading'); btn.disabled = true;
  try {
    if (on) {
      if (!state.account || !state.account.test) {
        try { localStorage.setItem(TEST_KEEP, JSON.stringify(state.settings.cosmetics || {})); } catch {}
      }
      const a = await api.account.testAccount(true, reset);
      state.account = a;
      await saveSettings({ cosmetics: { ...state.settings.cosmetics, ...((a.user && a.user.equipped) || {}) } });
      homeDressKey = '';
      applyCapeToViewers();
      renderAccount();
      dressHome();
      go('home');
      toast(reset ? `Test account started over – you are ${a.user.name}, a brand-new player` : `You are ${a.user.name} now – Slime Client as a normal player sees it`);
      if (reset) replayFirstStart(a);
    } else {
      state.account = await api.account.testAccount(false);
      renderAccount(); // puts your own outfit back
      toast(state.account.user && state.account.user.moderator ? 'Back to your moderator account' : 'Back to your owner account');
    }
  } catch (e) {
    if (on && !(state.account && state.account.test)) { try { localStorage.removeItem(TEST_KEEP); } catch {} }
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading'); btn.disabled = false;
  }
}
$('#test-on-btn').addEventListener('click', () => setTestAccount(true, false));
$('#test-reset-btn').addEventListener('click', () => setTestAccount(true, true));
$('#test-off-btn').addEventListener('click', () => setTestAccount(false));
// give the test account Slimepoints, to try buying
async function addTestPoints() {
  const n = Math.round(Number($('#test-points').value));
  try {
    state.account = await api.account.testPoints(n);
    renderAccount();
    if (typeof bumpWallet === 'function') bumpWallet();
    toast(`+${n.toLocaleString('en-US')} Slimepoints for the test account`);
  } catch (e) {
    toast(cleanError(e), 'error');
  }
}
$('#test-points-btn').addEventListener('click', addTestPoints);
$('#test-points').addEventListener('keydown', (e) => { if (e.key === 'Enter') addTestPoints(); });

let lastAccountJson = '', lastAccountAt = 0;
async function refreshAccount(reconnect = false, { quiet = false } = {}) {
  try {
    state.account = await (reconnect ? api.account.reconnect() : api.account.state());
  } catch {
    state.account = { online: false, user: null };
  }
  // 2.41: opening the Shop or Wardrobe again within a minute with the same account does not build both pages again
  const json = JSON.stringify(state.account);
  if (quiet && json === lastAccountJson && Date.now() - lastAccountAt < 60000) return state.account;
  lastAccountJson = json; lastAccountAt = Date.now();
  renderAccount();
  if (window.HomeTournament) HomeTournament.refresh();
  return state.account;
}

function renderAccount() {
  const a = state.account || {};
  const u = a.user;
  const plus = isPlus();
  if (u) setTimeout(checkMillionaire, 0);
  $('#stat-points').textContent = u ? pts(u.points) : '—';
  $('#wallet-points').textContent = u ? pts(u.points) : '—';
  $('#rail-avatar').classList.toggle('plus', plus);
  $('#account-rank').innerHTML = u
    ? `<span class="rank-pill ${plus ? 'plus' : ''}">${plus ? '★ Slime+' : 'Member'}</span> &nbsp;${pts(u.points)} Slimepoints`
    : 'Microsoft account';
  $('#server-status').textContent = a.offline ? 'Offline edition – every cosmetic unlocked, owner rights on this PC'
    : a.online ? `Connected${u && u.owner ? ' · you are the owner' : u && u.moderator ? ' · you are a moderator' : ''}`
      : a.error ? a.error : 'Accounts, Slimepoints and cosmetics other players see.';
  if (a.offline) {
    $('#stat-points').textContent = '∞';
    $('#wallet-points').textContent = '∞';
    $('#account-rank').innerHTML = '<span class="rank-pill plus">★ Owner · Offline</span>';
    $('#owner-card .sc-head p').textContent = "You have the owner's rights on this PC – there is no one to give things to in the offline edition.";
  }
  $('#server-status').style.color = a.online ? 'var(--accent)' : a.error ? '#ffb86b' : '';
  // 2.33: moderators see the owner card too, but only the tools marked mod-ok
  const modNow = Boolean(u && u.moderator && !u.owner && !a.test && a.online);
  $('#owner-card').classList.toggle('hidden', !(u && (u.owner || modNow) && a.online));
  $$('#owner-card > :not(.sc-head)').forEach((el) => el.classList.toggle('mod-hide', modNow && !el.classList.contains('mod-ok')));
  $('#owner-card .sc-head h3').textContent = modNow ? 'Moderator tools' : 'Owner tools';
  if (!a.offline) $('#owner-card .sc-head p').textContent = modNow ? 'Tools the owner gave you as a moderator.' : 'Give Slimepoints or Slime+ to any player who has used Slime Client.';
  if (modNow) { try { localStorage.setItem('slime-mod-pc', '1'); } catch {} }
  // the Slime server address and the crash reports are for the owner only; a PC the owner signed in on keeps the
  // server card (so the address can still be fixed while the server is unreachable)
  if (u && u.owner && !a.test) { try { localStorage.setItem('slime-owner-pc', '1'); } catch {} }
  let ownerPc = false;
  try { ownerPc = localStorage.getItem('slime-owner-pc') === '1'; } catch {}
  const ownerNow = Boolean(u && u.owner && !a.test);
  $('#server-card').classList.toggle('hidden', !(ownerNow || a.offline || (ownerPc && !a.online)));
  if (!((ownerNow || modNow) && a.online)) $('#crash-card').classList.add('hidden');
  // the owner's test account: a banner to switch back (the owner tools are hidden while you are a normal player)
  $('#test-banner').classList.toggle('hidden', !a.test);
  if (a.test && u) $('#test-banner-name').textContent = u.name;
  if (!a.test) { restoreOwnerCosmetics(); restoreOwnerFirstRun(); }
  // the Discord Application ID is built in; only the owner sees the field to change it
  $('#discord-id-row').classList.toggle('hidden', !(u && u.owner));
  if (u && u.owner) { fillOwnerGifts(); fillRewardTests(); fillModerators(); }
  else if (u && u.moderator) fillRewardTests();
  $('#shop-offline').classList.toggle('hidden', Boolean(a.online));
  syncLauncherTheme();
  if (a.error) $('#shop-offline-msg').textContent = `${a.error} Check the server address in Settings.`;
  const card = $('#plus-card');
  card.classList.toggle('owned', plus);
  $('#plus-label').textContent = plus ? 'Slime+ active' : `Get Slime+ · ${pts(u ? u.plusPrice : state.catalog.plusPrice)} SP`;
  // 2.26.7: the big hover show only when you can really afford it
  $('#plus-buy').classList.toggle('afford', Boolean(!plus && u && a.online && u.points >= (u.plusPrice || state.catalog.plusPrice || 5000)));
  if (window.PlusUI) window.PlusUI.earnRow(plus);
  if (u && (u.owner || u.moderator) && a.online) {
    const n = (u.pendingCapes != null ? u.pendingCapes : null);
    $('#ocapes-count').textContent = n ? `${n} waiting` : '';
    const mob = $('#omob-list');
    if (mob && document.activeElement !== mob) mob.value = (u.mobHealthServers || []).join('\n');
  }
  if (window.CM && a.online) CM.onAccount();
  renderShop();
  renderWardrobe();
  mergeCustomCapes();
  showCapeNews();
  if (window.R) R.onAccount();
  if (window.L) L.onAccount();
  if (window.Hideouts) Hideouts.tiles();
}

// ===================================================================== cosmetic previews
// Mythic cosmetics animate: one shared ticker redraws every visible animated preview.
const FRAME_MS = 110;
const animated = new Set(); // { canvas, frames, draw, ms }
const TICK_MS = 40; // player capes from a GIF keep their own speed (ms), the others FRAME_MS
// 2.29.2: "View all" has hundreds of previews – they load once they come near the screen, and the animated ones
// (and the nametag effects, nametagfx.js) only redraw while they are on screen (el.__vis)
const lazyWaiting = new WeakMap();
const seenObserver = typeof IntersectionObserver === 'function' ? new IntersectionObserver((entries) => {
  for (const e of entries) {
    e.target.__vis = e.isIntersecting;
    const fn = e.isIntersecting && lazyWaiting.get(e.target);
    if (fn) { lazyWaiting.delete(e.target); fn(); }
  }
}, { rootMargin: '400px 0px' }) : null;
/** Runs fn once el is near the screen (at once without IntersectionObserver); keeps el.__vis up to date. */
function whenSeen(el, fn) {
  if (!seenObserver) { fn && fn(); return; }
  if (fn) lazyWaiting.set(el, fn);
  seenObserver.observe(el);
}
setInterval(() => {
  const now = Date.now();
  for (const a of animated) {
    if (!a.canvas.isConnected) { animated.delete(a); seenObserver && seenObserver.unobserve(a.canvas); continue; }
    if (a.canvas.__vis === false) continue;
    const k = Math.floor(now / (a.ms || FRAME_MS)) % a.frames.length;
    if (k !== a.k) { a.k = k; a.draw(a.frames[k]); }
  }
}, TICK_MS);

const PREVIEW_SIZE = { capes: [40, 64], shields: [48, 88], wings: [256, 128], bandanas: [128, 96], companions: [128, 128], deaths: [64, 64], auras: [128, 128], armors: [128, 128] };

const isRound = (item, type) => type === 'shields' && item.kind === 'blackhole';

// ===================================================================== nametag effects (nametagfx.js)
// The Item Shop nametags. Most take the wearer's theme colour: the game's Client Theme accent, or – while that is the
// default green – the launcher's accent (Settings → Colors). The server picks the same colour for everyone else.
const DEFAULT_ACCENT = '#7CFF6B';
function tagColor(item) {
  if (item && item.themed === false) return item.accent;
  const u = user(), game = u && u.theme && u.theme.game;
  if (game && game.toUpperCase() !== DEFAULT_ACCENT) return game;
  return (state.settings && state.settings.theme && state.settings.theme.accent) || DEFAULT_ACCENT;
}
const tagName = () => (state.profile && state.profile.name) || (user() && user().name) || 'PlayerName';
function nametagCanvas(item, unit = 2.4, className = 'tag-icon') {
  const c = NametagFx.canvas(item.fx, { name: tagName, color: () => tagColor(item), unit, className });
  whenSeen(c);
  return c;
}
/** Your nametag floating above the skin in a 3D preview (the wardrobe or the buy dialog). */
function floatTag(host, item) {
  $$('.tag-float', host).forEach((e) => e.remove());
  if (!item || item.id === 'none') return;
  const f = document.createElement('div');
  f.className = 'tag-float';
  f.append(nametagCanvas(item, 4, ''));
  host.append(f);
}

// Liquid Glass buttons (.btn.glass): the soft light inside follows the mouse; the colours come from the theme (styles.css)
document.addEventListener('pointermove', (e) => {
  const b = e.target.closest && e.target.closest('.btn.glass');
  if (!b) return;
  const r = b.getBoundingClientRect();
  b.style.setProperty('--mx', `${e.clientX - r.left}px`);
  b.style.setProperty('--my', `${e.clientY - r.top}px`);
}, { passive: true });

/** Tells the server the launcher's accent once it differs from what it has (the nametag effects use it). */
let themeSent = null;
function syncLauncherTheme() {
  const u = user(), accent = ((state.settings && state.settings.theme && state.settings.theme.accent) || DEFAULT_ACCENT).toUpperCase();
  if (!u || !state.account.online || state.account.offline || themeSent === accent) return;
  if (u.theme && (u.theme.launcher || '').toUpperCase() === accent) { themeSent = accent; return; }
  themeSent = accent;
  api.account.theme(accent).then((s) => { if (s && s.user) state.account = s; }).catch(() => { themeSent = null; });
}

// 2.39: animated card backgrounds for Ultra, Mythic, Legendary and the Exclusive items (Discord: under water, Slime+:
// gold) – rarityfx.css. Emotes and nametags keep their plain cards, so does everything below Legendary.
const RBG_TYPES = new Set(['capes', 'shields', 'wings', 'bandanas', 'companions', 'deaths', 'auras', 'armors']);
function rarityBg(el, item, type) {
  if (!item || !RBG_TYPES.has(type)) return;
  const kind = item.rarity === 'exclusive' ? (item.discord ? 'discord' : 'plus') : ['ultra', 'mythic', 'legendary'].includes(item.rarity) ? item.rarity : null;
  if (!kind) return;
  el.classList.add('has-rbg', `r-${kind}`);
  el.insertAdjacentHTML('afterbegin', `<i class="rbg rbg-${kind}">${'<b></b>'.repeat(4)}</i>`);
}
window.rarityBg = rarityBg;

function cosmeticCanvas(item, type) {
  if (type === 'emotes') return emoteIcon(item);
  if (type === 'nametags') return nametagCanvas(item);
  const c = document.createElement('canvas');
  // Apex Pass cosmetics (all but the animated capes) show their render from the bundle sheet
  // 2.37: every bandana shows a real 3D head wearing it (tools/heads/render-bandana-heads.js), not the flat strip
  const headTile = type === 'bandanas' && !(item.apex || item.render);
  const icon = headTile ? `../../assets/apex/${item.id}.png`
    : item.iconImage || ((item.apex || item.render) && type !== 'capes' ? `../../assets/apex/${item.id}.png` : null);
  [c.width, c.height] = icon ? [128, 128] : isRound(item, type) ? [88, 88] : PREVIEW_SIZE[type];
  const g = c.getContext('2d');
  g.imageSmoothingEnabled = false;
  const draw = (img) => {
    g.clearRect(0, 0, c.width, c.height);
    drawPreview(g, img, type, item);
  };
  if (icon) {
    // 3D pack cosmetics and auras: their rendered icon
    whenSeen(c, () => loadImage(icon).then((img) => { g.imageSmoothingEnabled = true; g.drawImage(img, 0, 0, 128, 128); }, () => {
      // no head render yet (a brand-new bandana): the flat picture like before
      if (!headTile) return;
      if (item.iconImage) return loadImage(item.iconImage).then((img) => { g.imageSmoothingEnabled = true; g.drawImage(img, 0, 0, 128, 128); });
      [c.width, c.height] = PREVIEW_SIZE[type];
      c.classList.remove('pet-icon'); c.classList.add('wide');
      g.imageSmoothingEnabled = false;
      return item.images ? loadImage(item.images[0]).then(draw) : loadImage(item.image).then(draw);
    }));
    c.classList.add('pet-icon');
    return c;
  }
  if (item.images) {
    whenSeen(c, () => Promise.all(item.images.map(loadImage)).then((frames) => {
      draw(frames[0]);
      animated.add({ canvas: c, frames, draw, ms: item.frameMs });
    }));
  } else {
    whenSeen(c, () => loadImage(item.image).then(draw));
  }
  if (type === 'wings' || type === 'bandanas') c.classList.add('wide');
  if (type === 'companions') c.classList.add('pet-icon');
  if (type === 'deaths') c.classList.add('death-icon');
  if (item.scale && item.scale < 1) c.classList.add('mini');
  return c;
}

function drawPreview(g, img, type, item = {}) {
  if (type === 'shields' && item.kind === 'shaped') {
    // mythic shield in its own shape: the front (transparent outside the outline)
    g.drawImage(img, 176, 112, 64, 96, 0, 8, 48, 72); // the flat preview region (3D parts painted in)
  } else if (type === 'bandanas' && (item.kind === 'halo' || item.kind === 'firering')) {
    // halo / ring of fire on a head silhouette
    const skin = g.createLinearGradient(0, 30, 0, 90);
    skin.addColorStop(0, '#c8946f'); skin.addColorStop(1, '#9a6c4f');
    g.fillStyle = skin; g.beginPath(); g.roundRect(34, 34, 52, 52, 7); g.fill();
    g.fillStyle = '#3b2a20'; g.fillRect(44, 62, 8, 6); g.fillRect(68, 62, 8, 6);
    g.fillStyle = '#ffffff'; g.fillRect(44, 62, 4, 6); g.fillRect(72, 62, 4, 6);
    if (item.kind === 'halo') {
      g.save(); g.shadowColor = '#ffe27a'; g.shadowBlur = 12; g.lineWidth = 5;
      g.strokeStyle = '#ffe9a0'; g.beginPath(); g.ellipse(60, 20, 30, 8, 0, 0, Math.PI * 2); g.stroke();
      g.lineWidth = 2; g.strokeStyle = '#fffbe0'; g.stroke(); g.restore();
    } else {
      g.imageSmoothingEnabled = true;
      for (let k = 0; k < 6; k++) g.drawImage(img, 32, 16, 32, 48, 30 + k * 10, 6 + (k % 2) * 4, 12, 32);
      g.imageSmoothingEnabled = false;
    }
  } else if (isRound(item, type)) {
    // the round ULTRA shield: its face-on black-hole disk
    g.imageSmoothingEnabled = true;
    g.drawImage(img, 0, 64, 128, 128, 0, 0, 88, 88);
  } else if (type === 'capes') {
    // the back of the cape, whatever size the texture is (player capes are 64 to 1024 wide)
    const s = img.width / 64, k = Math.max(1, Math.min(4, s / 4)); // HD pictures get a sharper canvas
    if (g.canvas.width !== 40 * k) { g.canvas.width = 40 * k; g.canvas.height = 64 * k; }
    g.imageSmoothingEnabled = s > 4;
    g.imageSmoothingQuality = 'high';
    g.drawImage(img, s, s, 10 * s, 16 * s, 0, 0, 40 * k, 64 * k);
    g.imageSmoothingEnabled = false;
  } else if (type === 'shields') {
    g.drawImage(img, 4, 4, 48, 88, 0, 0, 48, 88);
  } else if (type === 'wings' && item.kind === 'devil') {
    // ULTRA: four wings – a smaller pair below, angled down, behind the big pair angled up
    for (const [k, rot, y] of [[0.6, 0.8, 52], [0.92, -0.32, 22]]) {
      for (const side of [-1, 1]) {
        g.save();
        g.translate(128, y);
        g.scale(side, 1);
        g.rotate(rot);
        g.drawImage(img, 0, 0, 128, 128, 0, 0, 128 * k, 128 * k);
        g.restore();
      }
    }
  } else if (type === 'wings') {
    g.save(); g.translate(128, 0); g.scale(-1, 1); g.drawImage(img, 0, 0); g.restore();
    g.drawImage(img, 128, 0);
  } else if (type === 'deaths') {
    g.drawImage(img, 0, 0);
  } else if (type === 'companions') {
    g.imageSmoothingEnabled = true; // the icons are already anti-aliased renders
    g.drawImage(img, 0, 0);
  } else {
    // bandana worn on a head silhouette: band across the forehead, knot and tails flowing to the side
    const skin = g.createLinearGradient(0, 22, 0, 82);
    skin.addColorStop(0, '#c8946f');
    skin.addColorStop(1, '#9a6c4f');
    g.fillStyle = skin;
    g.beginPath(); g.roundRect(30, 22, 60, 60, 8); g.fill();
    g.fillStyle = '#3b2a20';
    g.fillRect(42, 54, 9, 7); g.fillRect(69, 54, 9, 7);
    g.fillStyle = '#ffffff';
    g.fillRect(42, 54, 4, 7); g.fillRect(74, 54, 4, 7);
    for (const [rot, dx] of [[0.55, 0], [0.95, 2]]) {
      g.save();
      g.translate(92 + dx, 36);
      g.rotate(-Math.PI / 2 + rot);
      g.drawImage(img, 0, 16, 32, 48, -7, 0, 14, 34);
      g.restore();
    }
    g.drawImage(img, 0, 0, 64, 16, 26, 30, 68, 14);
    g.drawImage(img, 32, 16, 32, 16, 86, 30, 12, 14);
  }
}

// ===================================================================== wardrobe
initSeg($('#wardrobe-tabs'), (tab) => { state.wardrobeTab = tab; renderWardrobe(); });

const selectedId = (type) => state.settings.cosmetics[TYPE_KEY[type]] || 'none';

function renderWardrobe() {
  if (!state.catalog || !state.settings) return;
  const type = state.wardrobeTab;
  const nt = type === 'nametag', bd = type === 'badge';
  $('#nt-editor').classList.toggle('hidden', !nt);
  $('#nametag-stage').classList.toggle('hidden', !nt && !bd);
  $('#nt-fx-title').classList.add('hidden');
  $('#viewer-controls').classList.toggle('hidden', nt || bd);
  $('#badge-editor').classList.toggle('hidden', !bd);
  if (!bd && window.BIO) BIO.hide();
  $('#nt-badge-wrap').classList.toggle('hidden', bd);
  $('#badge-preview').classList.toggle('hidden', !bd);
  $('#cos-grid').classList.toggle('hidden', bd);
  $('#cape-submit').classList.toggle('hidden', type !== 'capes' || !(state.account && state.account.online && !state.account.offline));
  renderCapeRequests(type === 'capes');
  if (bd) {
    floatTag($('#page-wardrobe .viewer'), null);
    $('#wardrobe-skin').classList.add('hidden');
    $('#shield-stage').classList.add('hidden');
    for (const id of ['#elytra-option', '#pet-side-option', '#capri-option']) $(id).classList.add('hidden');
    renderBadges();
    if (window.BIO) BIO.render();
    return;
  }
  if (nt) {
    floatTag($('#page-wardrobe .viewer'), null);
    $('#wardrobe-skin').classList.add('hidden');
    $('#shield-stage').classList.add('hidden');
    renderNametagEditor();
    // the nametags from the Item Shop are colours in the editor now – no cards here
    $('#cos-grid').innerHTML = '';
    $('#elytra-option').classList.add('hidden');
    $('#pet-side-option').classList.add('hidden');
    $('#capri-option').classList.add('hidden');
    return;
  }
  const items = fillCosGrid(type), list = items.slice(1), selected = selectedId(type);
  const selValid = list.some((x) => x.id === selected && owns(type, x));
  $('#elytra-option').classList.toggle('hidden', type !== 'capes');
  $('#cape-on-elytra').checked = state.settings.cosmetics.capeOnElytra !== false;
  $('#pet-side-option').classList.toggle('hidden', type !== 'companions');
  $('#pet-left').checked = state.settings.cosmetics.companionLeft === true;
  syncCapriOption(type);
  $('#elytra-row').classList.toggle('hidden', type !== 'capes');
  // every cosmetic is previewed on your own 3D skin
  $('#wardrobe-skin').classList.remove('hidden');
  $('#shield-stage').classList.add('hidden');
  const cur = (selValid && list.find((x) => x.id === selected)) || items[0];
  showCosmeticInfo(cur, type);
}

/** The wardrobe's card grid for one cosmetic type: only what you own; returns the items shown ("None" first). */
function fillCosGrid(type) {
  const list = (state.catalog[type] || []).filter((i) => !i.variantOf && owns(type, i));
  const selected = selectedId(type);
  const grid = $('#cos-grid');
  grid.innerHTML = '';
  if (!list.length) {
    // nothing of this kind yet: point to the shop
    const empty = document.createElement('div');
    empty.className = 'cos-empty';
    empty.innerHTML = `<b>You don't own any ${esc((TYPE_LABEL[type] || type).toLowerCase())} yet</b><span>Everything you buy or get as a gift shows up here.</span>
      <button class="btn btn-accent">Open the Item Shop</button>`;
    $('button', empty).addEventListener('click', () => go('shop'));
    queueMicrotask(() => grid.append(empty));
  }
  const items = [{ id: 'none', name: 'None', rarity: 'default', accent: '#7CFF6B' }, ...list];
  const selValid = list.some((x) => x.id === selected && owns(type, x));
  items.forEach((item, i) => {
    const el = document.createElement('button');
    const owned = owns(type, item);
    const isSel = owned && (item.id === selected || (item.id === 'none' && !selValid));
    el.className = 'cos-card' + (isSel ? ' selected' : '') + (owned ? '' : ' locked');
    el.dataset.id = item.id;
    el.style.setProperty('--c', item.accent);
    el.style.animationDelay = `${i * 35}ms`;
    rarityBg(el, item, type);
    if (item.id === 'none') el.innerHTML = '<div class="none-icon"><svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="m6 18 12-12"/></svg></div>';
    else el.append(cosmeticCanvas(item, type));
    const sub = owned
      ? `<span class="rarity ${item.rarity}">${item.rarity === 'default' ? 'Default' : item.rarity}</span>${limitedTag(item)}`
      : item.limited
        ? limitedTag(item)
        : item.discord
        ? '<span class="price discord-price">Link Discord</span>'
        : item.rarity === 'exclusive'
        ? '<span class="price gold">Slime+ only</span>'
        : item.apex
          ? '<span class="price apex-only"><span class="apex-gem sm"></span>Apex Pass</span>'
          : `<span class="price"><i class="coin"></i>${pts(item.price)}</span>`;
    el.insertAdjacentHTML('beforeend', `<b>${esc(item.name)}</b>${item.by ? `<small class="by">by ${esc(item.by)}${item.communityPick ? ' · ⭐ Community Pick' : ''}</small>` : ''}${sub}<span class="check">${CHECK}</span>`);
    if (!owned) el.insertAdjacentHTML('beforeend', `<span class="lock ${item.rarity === 'exclusive' ? 'gold' : ''}">${ICON_LOCK}</span>`);
    el.addEventListener('click', () => selectCosmetic(type, item));
    grid.append(el);
  });
  return items;
}

function showCosmeticInfo(item, type) {
  const noneName = { capes: 'No cape', shields: 'Vanilla shield', wings: 'No wings', bandanas: 'No bandana', companions: 'No pet', deaths: 'No death effect', auras: 'No aura', armors: 'No armor', nametags: 'No nametag effect' }[type];
  floatTag($('#page-wardrobe .viewer'), type === 'nametags' ? item : null);
  $('#cos-name').textContent = item.id === 'none' ? noneName : item.name;
  const r = $('#cos-rarity');
  r.className = `rarity ${item.rarity}`;
  r.textContent = item.rarity === 'default' ? 'Default' : item.rarity;
  // "Gifted by …" on things someone gave you
  const u = user();
  const g = u && u.giftedBy && u.giftedBy[`${TYPE_KEY[type]}:${item.id}`];
  $('#cos-gift').classList.toggle('hidden', !g);
  $('#cos-gift').classList.toggle('owner', Boolean(g && g.owner));
  if (g) $('#cos-gift').textContent = `Gifted by ${g.owner ? 'owner ' : ''}${g.from}`;
  else if (item.by) { $('#cos-gift').classList.remove('hidden'); $('#cos-gift').textContent = `Made by ${item.by}`; }
  window.dress(wardrobeViewer, type, item, { left: state.settings.cosmetics.companionLeft === true });
  if (type === 'capes') return;
  const stage = $('#shield-big');
  stage.innerHTML = '';
  stage.style.width = stage.style.height = '';
  if (item.id === 'none') {
    stage.innerHTML = '<div class="none-icon" style="width:150px;height:200px;display:grid;place-items:center;color:var(--mute)"><svg viewBox="0 0 24 24" style="width:64px;height:64px"><circle cx="12" cy="12" r="9"/><path d="m6 18 12-12"/></svg></div>';
    return;
  }
  const c = cosmeticCanvas(item, type);
  c.classList.remove('wide');
  c.classList.add('flat-big');
  if (type === 'shields') {
    if (isRound(item, type)) { c.style.width = c.style.height = '250px'; c.style.borderRadius = '50%'; }
    else if (item.kind === 'shaped') { c.style.width = '150px'; c.style.height = '275px'; c.style.borderRadius = '0'; }
    else { c.style.width = '150px'; c.style.height = '275px'; c.style.borderRadius = '8px'; }
  }
  if (type === 'wings') {
    const k = item.scale || 1; // mini wings preview smaller
    c.style.width = `${300 * k}px`; c.style.height = `${150 * k}px`; c.classList.add('wings');
    c.classList.remove('mini');
  }
  if (type === 'bandanas') { c.style.width = '240px'; c.style.height = '150px'; c.classList.add('bandana'); }
  if (type === 'companions') { c.style.width = c.style.height = '260px'; c.classList.add('pet'); }
  if (type === 'deaths') { c.style.width = c.style.height = '220px'; }
  if (item.iconImage) { c.style.width = c.style.height = '260px'; c.style.borderRadius = '0'; }
  stage.style.width = 'auto'; stage.style.height = 'auto';
  stage.append(c);
}

async function selectCosmetic(type, item) {
  if (!owns(type, item) && item.apex) { toast(`${item.name} only comes from the Apex Pass.`); return go('rewards'); }
  if (!owns(type, item)) return openBuy(type, item);
  const cos ={ ...state.settings.cosmetics, [TYPE_KEY[type]]: item.id };
  await saveSettings({ cosmetics: cos });
  $$('#cos-grid .cos-card').forEach((c) => c.classList.toggle('selected', c.dataset.id === item.id));
  // in "Custom Tag" the stage keeps showing the nametag editor's preview
  if (!(type === 'nametags' && state.wardrobeTab === 'nametag')) showCosmeticInfo(item, type);
  if (type === 'capes') applyCapeToViewers();
  else dressHome();
  if (type === 'companions') syncCapriOption(type);
  api.account.equip(cos).then((s) => { state.account = s; });
}

$('#elytra-preview').addEventListener('change', applyCapeToViewers);
$('#walk-preview').addEventListener('change', (e) => {
  wardrobeViewer.animation = e.target.checked ? new skinview3d.WalkingAnimation() : new skinview3d.IdleAnimation();
});
$('#spin-preview').addEventListener('change', (e) => {
  if (wardrobeViewer) wardrobeViewer.autoRotate = e.target.checked;
  try { localStorage.setItem('wardrobeSpin', e.target.checked ? '1' : '0'); } catch {}
});
$('#cape-on-elytra').addEventListener('change', async (e) => {
  await saveSettings({ cosmetics: { ...state.settings.cosmetics, capeOnElytra: e.target.checked } });
  api.account.equip(state.settings.cosmetics);
});
$('#pet-left').addEventListener('change', async (e) => {
  await saveSettings({ cosmetics: { ...state.settings.cosmetics, companionLeft: e.target.checked } });
  dressHome();
  api.account.equip(state.settings.cosmetics);
});

// Capri (the ULTRA pet): whether she talks – shown while she is the selected pet; the game reads it from the cosmetics file
function syncCapriOption(type) {
  const item = (state.catalog.companions || []).find((c) => c.id === 'capri');
  const capri = type === 'companions' && item && selectedId('companions') === 'capri' && owns('companions', item);
  $('#capri-option').classList.toggle('hidden', !capri);
  $('#capri-talks').checked = state.settings.cosmetics.capriTalks !== false;
}
$('#capri-talks').addEventListener('change', async (e) => {
  await saveSettings({ cosmetics: { ...state.settings.cosmetics, capriTalks: e.target.checked } });
});

// ===================================================================== Slime+ nametag
// Same effect maths as the mod's NametagStyle, so the preview matches the game exactly.
const NT_COLORS = [['white', 'White'], ['solid', 'Solid'], ['gradient', 'Gradient'], ['rainbow', 'Rainbow'],
  ['metallic_gold', 'Gold'], ['metallic_silver', 'Silver'], ['pulse', 'Pulse'], ['glitch', 'Glitch'], ['fire', 'Fire'], ['ice', 'Ice'],
  ['toxic', 'Toxic'], ['ocean', 'Ocean'], ['sunset', 'Sunset'], ['galaxy', 'Galaxy'], ['neon', 'Neon'], ['candy', 'Candy'], ['chromatic', 'Chromatic']];
// Chromatic is the reward for owning every ULTRA item (the server checks it too)
const ownsAllUltra = () => ['capes', 'shields', 'wings', 'bandanas', 'companions']
  .every((t) => (state.catalog[t] || []).filter((i) => i.rarity === 'ultra' && !i.variantOf).every((i) => owns(t, i)));
const NT_MOTIONS = [['none', 'None'], ['wave', 'Wave'], ['bounce', 'Bounce'], ['shake', 'Shake'], ['wobble', 'Wobble'], ['pop', 'Pop'],
  ['float', 'Float'], ['jelly', 'Jelly'], ['spiral', 'Spiral'], ['typewriter', 'Typewriter'], ['heartbeat', 'Heartbeat'], ['drop', 'Drop']];
const NT_DEFAULT = { color: 'rainbow', motion: 'wave', c1: '#7CFF6B', c2: '#3FA2FF', bold: false, speed: 1 };

function ntHash(a, b) {
  let h = (Math.imul(a, 374761393) + Math.imul(b, 668265263)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) & 0x7fffffff) / 0x7fffffff;
}
const rgb = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
const lerpRgb = (a, b, t) => { t = Math.max(0, Math.min(1, t)); return a.map((v, k) => Math.round(v + (b[k] - v) * t)); };
function hsb(h, s, v) {
  const i = Math.floor(h * 6), f = h * 6 - i, p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
  const [r, g, b] = [[v, t, p], [q, v, p], [p, v, t], [p, q, v], [t, p, v], [v, p, q]][i % 6];
  return [r * 255, g * 255, b * 255].map(Math.round);
}

function ntColor(st, i, n, t) {
  t *= st.speed;
  const f = n <= 1 ? 0 : i / (n - 1);
  switch (st.color) {
    case 'solid': return rgb(st.c1);
    case 'gradient': return lerpRgb(rgb(st.c1), rgb(st.c2), 0.5 + 0.5 * Math.sin(f * Math.PI * 2 - t * 2.2));
    case 'rainbow': return hsb((((t * 0.25 + i * 0.06) % 1) + 1) % 1, 0.62, 1);
    case 'metallic_gold': case 'metallic_silver': {
      const gold = st.color === 'metallic_gold';
      const dark = gold ? [176, 122, 24] : [126, 136, 148], mid = gold ? [240, 194, 74] : [201, 209, 217], hi = gold ? [255, 246, 210] : [255, 255, 255];
      const base = lerpRgb(mid, dark, 0.5 + 0.5 * Math.sin(i * 1.9));
      const pos = (((t * 0.7) % 1.8) - 0.4) * n;
      return lerpRgb(base, hi, Math.exp(-((i - pos) ** 2) / 2.5));
    }
    case 'pulse': return lerpRgb(rgb(st.c1).map((v) => v * 0.06), rgb(st.c1), 0.55 + 0.45 * Math.sin(t * 4 - i * 0.25));
    case 'glitch': return ntHash(i, Math.floor(t * 12)) < 0.1 ? rgb(st.c2) : rgb(st.c1);
    case 'fire': {
      const k = 0.5 + 0.5 * Math.sin(t * 7 - i * 0.9) * (0.6 + 0.4 * ntHash(i, Math.floor(t * 10)));
      return k < 0.5 ? lerpRgb([176, 18, 10], [255, 106, 16], k * 2) : lerpRgb([255, 106, 16], [255, 240, 160], (k - 0.5) * 2);
    }
    case 'ice': {
      const pos = (((t * 0.6) % 1.6) - 0.3) * n, band = Math.exp(-((i - pos) ** 2) / 1.8);
      return lerpRgb(lerpRgb([95, 200, 255], [191, 239, 255], 0.5 + 0.5 * Math.sin(i * 1.3 + t)), [255, 255, 255], band);
    }
    case 'toxic': {
      const bub = ntHash(i, Math.floor(t * 3)) < 0.25 ? Math.sin(((t * 3) % 1) * Math.PI) : 0;
      return lerpRgb(lerpRgb([46, 158, 26], [124, 255, 75], 0.5 + 0.5 * Math.sin(t * 2 + i * 0.7)), [230, 255, 176], bub);
    }
    case 'ocean': return lerpRgb([10, 79, 216], [63, 240, 224], 0.5 + 0.5 * Math.sin(t * 2.4 - i * 0.5) * Math.cos(t * 0.9 + i * 0.2));
    case 'sunset': {
      const k = ((((f * 0.8 + t * 0.18) % 1) + 1) % 1) * 3, P = [255, 79, 154], O = [255, 154, 60], V = [138, 76, 255];
      return k < 1 ? lerpRgb(P, O, k) : k < 2 ? lerpRgb(O, V, k - 1) : lerpRgb(V, P, k - 2);
    }
    case 'galaxy': {
      const base = lerpRgb([58, 26, 140], [42, 107, 255], 0.5 + 0.5 * Math.sin(t * 1.4 + i * 0.8));
      const tw = ntHash(i * 13, Math.floor(t * 4)) < 0.12 ? Math.sin(((t * 4) % 1) * Math.PI) : 0;
      return lerpRgb(base, [255, 255, 255], tw);
    }
    case 'neon': return ntHash(3, Math.floor(t * 9)) < 0.06 ? lerpRgb(rgb(st.c1), [16, 16, 16], 0.6) : lerpRgb(rgb(st.c1), [255, 255, 255], 0.18 + 0.12 * Math.sin(t * 8));
    case 'candy': return (Math.floor(i * 0.5 + t * 2.5) & 1) === 0 ? rgb(st.c1) : rgb(st.c2);
    case 'chromatic': return lerpRgb([255, 255, 255], hsb((((t * 0.12 + i * 0.04) % 1) + 1) % 1, 1, 1), 0.18);
    default: return [255, 255, 255];
  }
}

/** Pixels the red and cyan copies split from letter i (Chromatic only) – same maths as the mod. */
function ntSplit(st, i, t) {
  if (st.color !== 'chromatic') return 0;
  t *= st.speed;
  const jolt = ntHash(7, Math.floor(t * 6)) < 0.12 ? 0.9 + ntHash(i, Math.floor(t * 24)) * 0.8 : 0;
  return 0.6 + 0.35 * Math.sin(t * 3 + i * 0.5) + jolt;
}

function ntOffset(st, i, t, n = 1) {
  t *= st.speed;
  let o;
  switch (st.motion) {
    case 'wave': o = [0, Math.sin(t * 5 - i * 0.55) * 1.6, 1]; break;
    case 'bounce': o = [0, -Math.abs(Math.sin(t * 4 - i * 0.4)) * 2.4, 1]; break;
    case 'shake': { const fr = Math.floor(t * 20); o = [(ntHash(i, fr) - 0.5) * 1.3, (ntHash(i + 77, fr) - 0.5) * 1.3, 1]; break; }
    case 'wobble': o = [Math.sin(t * 6 + i) * 0.8, Math.cos(t * 5 + i * 1.3) * 0.8, 1]; break;
    case 'pop': o = [0, 0, 1 + 0.3 * Math.max(0, Math.sin(t * 3.5 - i * 0.45)) ** 6]; break;
    case 'float': o = [0, Math.sin(t * 1.6 - i * 0.15) * 1.2, 1]; break;
    case 'jelly': o = [0, 0, 1 + 0.16 * Math.sin(t * 6 - i * 0.7)]; break;
    case 'spiral': o = [Math.cos(t * 4 - i * 0.6) * 0.9, Math.sin(t * 4 - i * 0.6) * 0.9, 1]; break;
    case 'typewriter': { const cyc = ((t * 0.5) % 1) * (n + 6); o = [0, 0, cyc >= i ? Math.min(1, (cyc - i) * 3) : 0]; break; }
    case 'heartbeat': {
      const k = (t * 1.1) % 1;
      o = [0, 0, 1 + 0.22 * (Math.exp(-(((k - 0.1) / 0.05) ** 2)) + 0.7 * Math.exp(-(((k - 0.3) / 0.05) ** 2)))];
      break;
    }
    case 'drop': {
      const k = ((t * 0.45) % 1) * (n * 0.12 + 1.2) - i * 0.12;
      const y = k < 0 ? -6 : k < 0.3 ? -6 * (1 - (k / 0.3) ** 2) : k < 0.5 ? -1.4 * Math.sin(((k - 0.3) / 0.2) * Math.PI) : 0;
      o = [0, y, k < 0 ? 0 : 1];
      break;
    }
    default: o = [0, 0, 1];
  }
  if (st.color === 'glitch') {
    const ft = Math.floor(t * 12);
    if (ntHash(i, ft) < 0.1) o[0] += (ntHash(i + 5, ft) - 0.5) * 3;
  }
  return o;
}

/**
 * An Item Shop nametag with a motion, like the mod draws it (NametagFx.slices): the effect's frame cut into one slice per
 * letter, each moved and scaled by the motion.
 */
const ntFxFrame = document.createElement('canvas');
function drawFxTag(canvas, st, name, t, U) {
  const fx = st.color, item = (state.catalog.nametags || []).find((i) => i.fx === fx);
  const c1 = item && item.themed === false ? item.accent : st.c1;
  const { w, h } = NametagFx.measure(name, U), M = 8 * U, PAD = NametagFx.PAD;
  ntFxFrame.width = w; ntFxFrame.height = h;
  const fg = ntFxFrame.getContext('2d');
  fg.clearRect(0, 0, w, h);
  NametagFx.draw(fg, fx, name, t * st.speed, c1, U, true);
  if (canvas.width !== w + 2 * M || canvas.height !== h + 2 * M) { canvas.width = w + 2 * M; canvas.height = h + 2 * M; }
  const g = canvas.getContext('2d');
  g.clearRect(0, 0, canvas.width, canvas.height);
  const chars = [...name], n = chars.length;
  if (st.motion === 'none' || n < 2) { g.drawImage(ntFxFrame, M, M); return; }
  const cuts = [0];
  for (let i = 1; i < n; i++) cuts.push(PAD * U + NametagFx.measure(chars.slice(0, i).join(''), U).tw);
  cuts.push(w);
  const midY = (PAD + 3.5) * U;
  for (let i = 0; i < n; i++) {
    const [dx, dy, sc] = ntOffset(st, i, t, n);
    if (sc <= 0.001) continue;
    const a = cuts[i], b = cuts[i + 1], mid = (a + b) / 2;
    g.save();
    g.translate(M + mid + dx * U, M + midY + dy * U);
    g.scale(sc, sc);
    g.drawImage(ntFxFrame, a, 0, b - a, h, a - mid, -midY, b - a, h);
    g.restore();
  }
}

// CSS pixels per game pixel so an Item Shop nametag is as wide as the same name in the plain colours
let ntUnitCache = null;
function ntFxUnit(el, name) {
  const font = getComputedStyle(el).font;
  const key = font + '|' + name;
  if (ntUnitCache && ntUnitCache.key === key) return ntUnitCache.unit;
  const g = document.createElement('canvas').getContext('2d');
  g.font = font;
  const plain = g.measureText(name).width + Math.max(0, [...name].length - 1) * 0.02 * parseFloat(getComputedStyle(el).fontSize);
  const tw = NametagFx.measure(name, 1).tw || 1;
  const unit = Math.max(1, Math.min(6, plain / tw));
  ntUnitCache = { key, unit };
  return unit;
}

let ntFrame = null;
function ntAnimate() {
  cancelAnimationFrame(ntFrame);
  const el = $('#nt-name');
  const name = state.profile ? state.profile.name : 'Player';
  const letters = [...name];
  const isFx = (st) => st && st.color in NametagFx.LOOP;
  let fxMode = isFx(state.ntDraft), fxCanvas = null;
  if (fxMode) {
    el.innerHTML = '';
    fxCanvas = document.createElement('canvas');
    fxCanvas.className = 'nt-fx-canvas';
    el.append(fxCanvas);
  } else {
    el.innerHTML = letters.map((c) => `<i>${esc(c)}</i>`).join('');
  }
  const spans = $$('i', el);
  const px = 4.5; // one in-game pixel at this preview size
  const loop = () => {
    if (state.wardrobeTab !== 'nametag' || !$('#page-wardrobe').classList.contains('active')) { ntFrame = null; return; }
    const st = state.ntDraft, t = (performance.now() / 1000) % 1e6;
    if (isFx(st) !== fxMode) return ntAnimate(); // switched between an Item Shop nametag and a Slime+ colour
    if (fxMode) {
      // exactly as wide as the plain colours' text, drawn at the screen's own resolution so it stays sharp
      const dpr = window.devicePixelRatio || 1, unit = ntFxUnit(el, name), U = Math.max(1, Math.ceil(unit * dpr));
      drawFxTag(fxCanvas, st, name, t, U);
      const cssW = (fxCanvas.width * unit) / U + 'px', cssM = -8 * unit + 'px';
      if (fxCanvas.style.width !== cssW) fxCanvas.style.width = cssW;
      if (fxCanvas.style.margin !== cssM) fxCanvas.style.margin = cssM;
      ntFrame = requestAnimationFrame(loop);
      return;
    }
    el.style.fontWeight = st.bold ? 900 : 600;
    spans.forEach((s, i) => {
      const [r, g, b] = ntColor(st, i, spans.length, t), [dx, dy, sc] = ntOffset(st, i, t, spans.length);
      s.style.color = `rgb(${r},${g},${b})`;
      s.style.transform = `translate(${dx * px}px, ${dy * px}px) scale(${sc})`;
      const split = ntSplit(st, i, t) * px;
      s.style.textShadow = split ? `${-split}px 0 #ff2a55, ${split}px ${split * 0.25}px #2ae8ff` : '';
    });
    ntFrame = requestAnimationFrame(loop);
  };
  loop();
}

// ===================================================================== most used colours
// Under every colour picker: the five colours you use most (shared with the game's click GUI), one click to take one.
let recentColors = [];
function renderRecentColors() {
  for (const input of document.querySelectorAll('input[type="color"]')) {
    let row = input.parentElement.querySelector(':scope > .recent-colors');
    if (!row) {
      row = document.createElement('span');
      row.className = 'recent-colors';
      row.title = 'Your most used colours';
      input.after(row);
    }
    row.innerHTML = '';
    for (const hex of recentColors) {
      const b = document.createElement('button');
      b.type = 'button';
      b.style.background = hex;
      b.title = hex;
      b.classList.toggle('on', input.value.toUpperCase() === hex);
      b.addEventListener('click', (e) => {
        e.preventDefault();
        e.stopPropagation();
        input.value = hex.toLowerCase();
        input.dispatchEvent(new Event('input', { bubbles: true }));
        input.dispatchEvent(new Event('change', { bubbles: true }));
      });
      row.append(b);
    }
  }
}
document.addEventListener('change', (e) => {
  if (e.target.matches && e.target.matches('input[type="color"]')) {
    api.colors.use(e.target.value).then((top) => { recentColors = top; renderRecentColors(); }).catch(() => {});
  }
});
// colours picked in the game show up here too: read the shared list again when the window comes back
window.addEventListener('focus', () => api.colors.recent().then((top) => { recentColors = top; renderRecentColors(); }).catch(() => {}));
api.colors.recent().then((top) => { recentColors = top; renderRecentColors(); }).catch(() => {});

// ===================================================================== badges
// The logo next to your name: Slime, Slime+ and the ones the owner gives. Strips of 32x32 frames (tools/gen-badges.js),
// played like in the game: "shine" ones sweep now and then, the others loop.
const BADGES = [
  { id: 'slime', name: 'Slime', sub: 'Every Slime player', frames: 1 },
  { id: 'plus', name: 'Slime+', sub: 'Comes with Slime+', frames: 16, shine: true },
  { id: 'beta', name: 'Beta', sub: 'Beta testers', frames: 16, shine: true },
  { id: 'bughunter', name: 'Bug Hunter', sub: 'Found and reported bugs', frames: 24, ms: 95 },
  { id: 'designer', name: 'Designer', sub: 'Made art for Slime Client', frames: 32, ms: 80 },
  { id: 'partner', name: 'Partner', sub: 'Official Slime partners', frames: 48, ms: 65 },
  { id: 'apex', name: 'Apex', sub: 'Owns the Apex Battle Pass', frames: 48, ms: 60 },
  { id: 'apexmaster', name: 'Apex Master', sub: 'Level 100 of the Apex Battle Pass', frames: 48, ms: 60 },
  // 2.19: own every shop cosmetic of a rarity (the server takes it away again when a new one comes out)
  { id: 'collector_rare', name: 'Rare Collector', sub: 'Owns every Rare cosmetic', frames: 16, shine: true, collector: 'rare' },
  { id: 'collector_epic', name: 'Epic Collector', sub: 'Owns every Epic cosmetic', frames: 24, ms: 90, collector: 'epic' },
  { id: 'collector_legendary', name: 'Legendary Collector', sub: 'Owns every Legendary cosmetic', frames: 32, ms: 80, collector: 'legendary' },
  { id: 'collector_mythic', name: 'Mythic Collector', sub: 'Owns every Mythic cosmetic', frames: 48, ms: 65, collector: 'mythic' },
  { id: 'collector_ultra', name: 'ULTRA Collector', sub: 'Owns every ULTRA cosmetic', frames: 48, ms: 55, collector: 'ultra' },
  // 2.21: had 100,000 Slimepoints at once – kept for good
  { id: 'millionaire', name: 'Millionaire', sub: 'Had 100,000 Slimepoints at once', frames: 48, ms: 55, points: 100000 },
  // 2.25: had 500,000 / 1,000,000 Slimepoints at once – kept for good too
  { id: 'points500k', name: '500K Club', sub: 'Had 500,000 Slimepoints at once', frames: 48, ms: 55, points: 500000 },
  { id: 'points1m', name: 'Slime Tycoon', sub: 'Had 1,000,000 Slimepoints at once', frames: 64, ms: 50, points: 1000000 },
  // 2.25: played 500 / 1,000 hours with Slime Client
  { id: 'hours500', name: '500 Hours', sub: 'Played 500 hours with Slime Client', frames: 48, ms: 60, hours: 500 },
  { id: 'hours1000', name: '1000 Hours', sub: 'Played 1,000 hours with Slime Client', frames: 64, ms: 50, hours: 1000 },
  // 2.33: given and taken by the owner
  { id: 'moderator', name: 'Moderator', sub: 'Slime Client moderators', frames: 40, ms: 60 },
  { id: 'owner', name: 'Owner', sub: 'The owner of Slime Client', frames: 64, ms: 50 },
];
const badgeDef = (id) => BADGES.find((b) => b.id === id) || BADGES[0];
function badgeFrame(b, now = Date.now()) {
  if (b.frames <= 1) return 0;
  if (b.shine) { const t = now % 4600; return t >= 750 ? 0 : Math.min(b.frames - 1, 1 + Math.floor((t * (b.frames - 1)) / 750)); }
  return Math.floor(now / b.ms) % b.frames;
}
/** Turns an element into an animated badge. */
function badgeEl(el, id) {
  const b = badgeDef(id);
  el.classList.add('badge-anim');
  el.dataset.badge = b.id;
  el.style.backgroundImage = `url("${(state.catalog.badgeImages || {})[b.id] || ''}")`;
  el.style.backgroundSize = `100% ${b.frames * 100}%`;
  return el;
}
(function animateBadges() {
  const now = Date.now();
  for (const el of document.querySelectorAll('.badge-anim[data-badge]')) {
    if (!el.offsetParent) continue;
    const b = badgeDef(el.dataset.badge), f = badgeFrame(b, now);
    el.style.backgroundPosition = `0 ${b.frames > 1 ? (f / (b.frames - 1)) * 100 : 0}%`;
  }
  requestAnimationFrame(animateBadges);
})();
const myBadges = () => { const u = user(); return (u && u.badges) || ['slime', ...(isPlus() ? ['plus'] : [])]; };
const myBadge = () => { const u = user(); return (u && u.badge) || (u && u.owner ? 'owner' : isPlus() ? 'plus' : 'slime'); };

function renderBadges() {
  const u = user(), own = myBadges(), cur = myBadge();
  $('#nt-name').textContent = (u && u.name) || 'Player';
  $('#nt-name').style.cssText = '';
  badgeEl($('#badge-preview'), cur);
  const b = badgeDef(cur);
  $('#cos-name').textContent = `${b.name} badge`;
  $('#cos-rarity').className = `rarity ${b.id === 'owner' || b.id === 'partner' || b.id === 'hours1000' || b.id === 'points1m' ? 'ultra' : b.id === 'hours500' || b.id === 'points500k' ? 'mythic' : b.id === 'designer' ? 'mythic' : b.id === 'bughunter' ? 'legendary' : b.id === 'plus' ? 'exclusive' : 'rare'}`;
  $('#cos-rarity').textContent = b.sub;
  $('#cos-gift').classList.add('hidden');
  const grid = $('#badge-grid');
  grid.innerHTML = '';
  for (const d of BADGES) {
    const has = own.includes(d.id);
    const card = document.createElement('button');
    card.className = `badge-card tier-${d.id}${d.id === cur ? ' selected' : ''}${has ? '' : ' locked'}`;
    card.append(badgeEl(document.createElement('span'), d.id));
    $('span', card).classList.add('huge');
    const col = d.collector && ((u && u.collections) || []).find((c) => c.rarity === d.collector);
    const how = d.id === 'plus' ? 'Get Slime+' : d.id === 'owner' ? 'Only the owner' : d.id === 'moderator' ? 'Made moderator by the owner' : col ? `${col.owned} / ${col.total} owned` : d.collector ? 'Own every one of that rarity'
      : d.points ? `${pts(Math.min((u && u.points) || 0, d.points))} / ${pts(d.points)} Slimepoints`
      : d.hours ? `${pts(Math.min(Math.floor((((u && u.play && u.play.total) || 0)) / 3600000), d.hours))} / ${pts(d.hours)} hours played` : 'Given by the owner';
    card.insertAdjacentHTML('beforeend', `<b>${esc(d.name)}</b><small>${has ? esc(d.sub) : how}</small>`);
    if (col && !has) card.insertAdjacentHTML('beforeend', `<i class="badge-prog"><i style="width:${col.total ? Math.round((col.owned / col.total) * 100) : 0}%"></i></i>`);
    if (d.points && !has) card.insertAdjacentHTML('beforeend', `<i class="badge-prog"><i style="width:${Math.min(100, Math.round((((u && u.points) || 0) / d.points) * 100))}%"></i></i>`);
    if (d.hours && !has) card.insertAdjacentHTML('beforeend', `<i class="badge-prog"><i style="width:${Math.min(100, Math.round(((((u && u.play && u.play.total) || 0) / 3600000) / d.hours) * 100))}%"></i></i>`);
    card.addEventListener('click', async () => {
      if (!has) { if (d.id === 'plus') { go('shop'); openBuy('plus'); } return; }
      if (d.id === cur) return;
      try {
        state.account = await api.account.setBadge(d.id);
        renderBadges();
        toast(`${d.name} badge on – everyone sees it next to your name`, 'ok');
      } catch (e) { toast(cleanError(e), 'error'); }
    });
    grid.append(card);
  }
}

// ===================================================================== player capes
/** The front of a cape texture (the part you see on someone's back), drawn into a canvas. */
function capeFront(img, w, h) {
  const c = document.createElement('canvas');
  c.width = w; c.height = h;
  const g = c.getContext('2d');
  g.imageSmoothingEnabled = false;
  const s = img.width / 64; // 64x32 cape, or bigger in the same shape
  g.drawImage(img, 1 * s, 1 * s, 10 * s, 16 * s, 0, 0, w, h);
  return c;
}
const loadImg = (src) => new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = rej; i.src = src; });

/** The frames of an animated cape picture (frames under each other) as PNG data URLs. */
async function capeStripFrames(url, n) {
  const img = await loadImg(url), w = img.width, h = img.height / n, out = [];
  for (let i = 0; i < n; i++) {
    const c = document.createElement('canvas');
    c.width = w; c.height = h;
    c.getContext('2d').drawImage(img, 0, i * h, w, h, 0, 0, w, h);
    out.push(c.toDataURL('image/png'));
  }
  return out;
}

/**
 * The frames of a GIF (or animated WebP) as canvases plus how long each shows, at most CAPE_MAX_FRAMES (evenly
 * picked from longer ones). Null if the picture does not move.
 */
const CAPE_MAX_FRAMES = 48;
async function decodeAnimated(url) {
  if (!/^data:image\/(gif|webp);/.test(url) || typeof ImageDecoder === 'undefined') return null;
  const type = url.slice(5, url.indexOf(';'));
  const data = Uint8Array.from(atob(url.slice(url.indexOf(',') + 1)), (ch) => ch.charCodeAt(0));
  const dec = new ImageDecoder({ data, type });
  await dec.tracks.ready;
  const total = dec.tracks.selectedTrack ? dec.tracks.selectedTrack.frameCount : 1;
  if (total < 2) { dec.close(); return null; }
  const pick = Math.min(total, CAPE_MAX_FRAMES), frames = [];
  const keep = new Set(Array.from({ length: pick }, (_, j) => Math.floor((j * total) / pick)));
  let ms = 0;
  for (let i = 0; i < total; i++) {
    const { image } = await dec.decode({ frameIndex: i });
    ms += (image.duration || 100000) / 1000;
    // every frame is decoded (GIF frames build on each other), only the picked ones are kept
    if (keep.has(i)) {
      const c = document.createElement('canvas');
      c.width = image.displayWidth; c.height = image.displayHeight;
      c.getContext('2d').drawImage(image, 0, 0);
      frames.push(c);
    }
    image.close();
  }
  dec.close();
  return { frames, frameMs: Math.max(20, Math.min(1000, Math.round(ms / frames.length))) };
}

/** Approved player capes join the cape list (with "by <maker>"); their pictures come from the Slime server. */
let mergingCapes = false;
async function mergeCustomCapes() {
  const u = user();
  if (mergingCapes || !u || !Array.isArray(u.customCapes) || !state.catalog) return;
  const list = state.catalog.capes || (state.catalog.capes = []);
  // a player cape the owner removed: gone from the list (and from your back)
  let changed = false;
  for (let i = list.length - 1; i >= 0; i--) {
    if (list[i].custom && !u.customCapes.some((c) => c.id === list[i].id)) { list.splice(i, 1); changed = true; }
  }
  // a cape the owner renamed: take the new name (and price/rarity) over
  for (const c of u.customCapes) {
    const have = list.find((x) => x.id === c.id);
    if (have && (have.name !== c.name || have.price !== c.price || have.rarity !== c.rarity)) { Object.assign(have, { name: c.name, price: c.price, rarity: c.rarity }); changed = true; }
  }
  if (changed && $('#page-wardrobe').classList.contains('active')) renderWardrobe();
  const missing = u.customCapes.filter((c) => !list.some((x) => x.id === c.id));
  if (!missing.length) return;
  mergingCapes = true;
  try {
    for (const c of missing) {
      try {
        const image = await api.account.image(c.tex);
        // a cape from a GIF: its frames are under each other in one picture
        const images = c.frames > 1 ? await capeStripFrames(image, c.frames) : null;
        if (!list.some((x) => x.id === c.id)) list.push(images ? { ...c, image: images[0], images } : { ...c, image });
      } catch {}
    }
    if ($('#page-wardrobe').classList.contains('active')) renderWardrobe();
  } finally {
    mergingCapes = false;
  }
}

/** Your sent capes and what happened to them, above the cape grid. */
// 2.26.7: a decided cape (approved, rejected, removed) is listed once – the next time the wardrobe is opened it is
// gone; only capes still waiting for review stay
const capeSeenKey = 'slime-cape-seen';
const capeSig = (r) => `${r.id || r.name}|${r.status}`;
var capeSeenNow = null; // what was already seen before this wardrobe visit (var: go() may run before this line)
function renderCapeRequests(show) {
  const el = $('#cape-requests'), u = user(), all = (u && u.capeRequests) || [];
  let seen = [];
  try { seen = JSON.parse(localStorage.getItem(capeSeenKey) || '[]'); } catch {}
  if (!capeSeenNow) capeSeenNow = new Set(seen);
  const reqs = all.filter((r) => r.status === 'pending' || !capeSeenNow.has(capeSig(r)));
  // what is shown now counts as seen from the next visit on
  const decided = all.filter((r) => r.status !== 'pending').map(capeSig);
  if (show && decided.some((s) => !seen.includes(s))) {
    try { localStorage.setItem(capeSeenKey, JSON.stringify([...new Set([...seen, ...decided])].slice(-200))); } catch {}
  }
  const earned = (u && u.capeEarnings) || 0;
  el.classList.toggle('hidden', !show || (!reqs.length && !earned));
  if (!show) return;
  const label = { pending: 'Waiting for review', approved: 'Approved – it is yours', rejected: 'Rejected', removed: 'Removed by the owner' };
  el.innerHTML = (earned ? `<div class="cape-req cape-earned"><b>Earned from your capes</b><span class="st approved">${earned.toLocaleString()} SP</span></div>` : '') + reqs.slice().reverse().slice(0, 5).map((r) => `<div class="cape-req"><b>${esc(r.name)}</b>${(r.status === 'rejected' || r.status === 'removed') && r.reason ? `<em>${esc(r.reason)}</em>` : ''}`
    + (r.status === 'pending' && r.votes ? `<span class="votes">${voteLine(r.votes)}</span>` : '')
    + `<span class="st ${r.status}">${label[r.status] || r.status}</span></div>`).join('');
}

/** News about your capes: approved (with the cape) or rejected (with the owner's reason). Shown once. */
let capeNewsOpen = false;
async function showCapeNews() {
  const u = user();
  if (capeNewsOpen || !u || !((u.capeNotices || []).length || (u.royalties || []).length)) return;
  capeNewsOpen = true;
  try {
    // your 25 % from capes others bought or gifted since you last looked
    const roy = u.royalties || [];
    if (roy.length) {
      const sum = roy.reduce((s, r) => s + r.amount, 0);
      const byCape = {};
      for (const r of roy) byCape[r.cape] = (byCape[r.cape] || 0) + 1;
      const list = Object.entries(byCape).map(([n, c]) => `"${n}" ${c}×`).join(', ');
      const last = roy[roy.length - 1];
      await askChoice({
        title: `Your capes earned you ${sum.toLocaleString()} Slimepoints!`,
        text: roy.length === 1 ? `${last.from} ${last.gift ? 'gifted' : 'bought'} your cape "${last.cape}" – you get 25 % of its price.`
          : `Your capes were bought or gifted ${roy.length} times (${list}) – you get 25 % of every sale.`,
        icon: '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 7v10M9 9.5c0-1.4 1.3-2 3-2s3 .7 3 2-1.3 1.8-3 2.3-3 1-3 2.4 1.3 2.3 3 2.3 3-.8 3-2"/></svg>',
        choices: [{ value: 'ok', label: 'Nice!', primary: true }],
      });
    }
    for (const n of u.capeNotices) {
      if (n.status === 'removed' || n.status === 'refunded') {
        // a cape taken away after it was approved: the maker hears why, buyers get their Slimepoints back
        const maker = n.status === 'removed';
        await askChoice({
          title: maker ? `Your cape "${n.name}" was removed` : `The "${n.name}" cape was removed`,
          text: maker ? `The owner rejected it after all and took it out of the shop and every wardrobe. Reason from the owner: ${n.reason || 'No reason given.'}`
            : n.amount ? `It is no longer in the shop or any wardrobe. You get your Slimepoints back: +${n.amount.toLocaleString()} SP.`
              : 'It is no longer in your wardrobe or the shop. You got it as a gift, so whoever paid for it gets their Slimepoints back.',
          icon: maker ? ICON_WARN : '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 7v10M9 9.5c0-1.4 1.3-2 3-2s3 .7 3 2-1.3 1.8-3 2.3-3 1-3 2.4 1.3 2.3 3 2.3 3-.8 3-2"/></svg>',
          warn: maker,
          choices: [{ value: 'ok', label: 'OK', primary: true }],
        });
        continue;
      }
      const ok = n.status === 'approved';
      await askChoice({
        title: ok ? `Your cape "${n.name}" was approved!` : `Your cape "${n.name}" was rejected`,
        text: ok ? 'It is yours for free – find it in your wardrobe. Everyone else can buy it when it is in the shop, with your name under it, and you get 25 % of the price every time someone buys or gifts it.'
          : `Reason from the owner: ${n.reason || 'No reason given.'}`,
        icon: ok ? '<svg viewBox="0 0 24 24"><path d="m5 12 5 5L20 7"/></svg>' : ICON_WARN, warn: !ok,
        choices: [{ value: 'ok', label: ok ? 'Show me' : 'OK', primary: true }],
      }).then((v) => { if (ok && v === 'ok') { go('wardrobe'); $('#wardrobe-tabs').setActive('capes'); state.wardrobeTab = 'capes'; renderWardrobe(); } });
    }
    state.account = await api.account.capesSeen();
  } catch {} finally {
    capeNewsOpen = false;
  }
}

// submitting a cape
// capeGif: the frames of a picked GIF ({ frames: canvases, frameMs }); capeDraftAnim: what is sent with an animated draft
let capeDraft = null, capeSrc = null, capeGif = null, capeDraftAnim = null;
function openCapeModal() {
  capeDraft = null; capeSrc = null; capeGif = null; capeDraftAnim = null;
  $('#cape-name').value = '';
  $('#cape-preview').innerHTML = '<span>No picture yet</span>';
  $('#cape-me').textContent = (user() && user().name) || 'you';
  $('#cape-send').disabled = true;
  $('#cape-adjust').classList.add('hidden');
  capeEditor.close();
  $('#cape-modal').classList.add('open');
}
const capeReady = () => { $('#cape-send').disabled = !(capeDraft && $('#cape-name').value.trim().length >= 2); };
$('#cape-submit-btn').addEventListener('click', openCapeModal);

// 2.25 community voting: 👍 / 👎 on the capes other players sent in that wait for the owner
const VOTE_UP = '<svg viewBox="0 0 24 24"><path d="M7 11v9H4v-9h3zm2 9V10l4-7c1.2 0 2 1 2 2.2L14.5 9H19a2 2 0 0 1 2 2.3l-1.3 7A2 2 0 0 1 17.7 20H9z"/></svg>';
const VOTE_DOWN = '<svg viewBox="0 0 24 24" style="transform:rotate(180deg)"><path d="M7 11v9H4v-9h3zm2 9V10l4-7c1.2 0 2 1 2 2.2L14.5 9H19a2 2 0 0 1 2 2.3l-1.3 7A2 2 0 0 1 17.7 20H9z"/></svg>';
/** A cape front for a list: animated when the cape is (frames under each other), else still. */
async function capeThumb(r, w, h) {
  const url = await api.account.image(r.image);
  if (r.frames > 1) {
    const frames = await Promise.all((await capeStripFrames(url, r.frames)).map(loadImg));
    const c = document.createElement('canvas');
    c.width = w; c.height = h;
    const g = c.getContext('2d');
    const draw = (f) => { g.clearRect(0, 0, w, h); g.drawImage(capeFront(f, w, h), 0, 0); };
    draw(frames[0]);
    animated.add({ canvas: c, frames, draw, ms: r.frameMs || FRAME_MS });
    return { el: c, img: frames[0], anim: { frames, ms: r.frameMs || FRAME_MS } };
  }
  const img = await loadImg(url);
  return { el: capeFront(img, w, h), img, anim: null };
}
const voteLine = (v) => `<span class="vt-up">👍 ${v.up}</span><span class="vt-down">👎 ${v.down}</span>`;
async function openVoteModal() {
  const grid = $('#vote-grid');
  grid.innerHTML = '<p class="vote-empty">Loading…</p>';
  $('#vote-modal').classList.add('open');
  let res;
  try { res = await api.account.request('GET', '/api/capes/vote'); } catch (e) {
    grid.innerHTML = '<p class="vote-empty"></p>';
    $('.vote-empty', grid).textContent = /not found|404/i.test(String(e.message)) ? 'Your Slime server is too old for voting – update the server.' : cleanError(e);
    return;
  }
  grid.innerHTML = '';
  if (!res.capes.length) { grid.innerHTML = '<p class="vote-empty">No capes are waiting right now – check back later, or send in your own!</p>'; return; }
  for (const r of res.capes) {
    const card = document.createElement('div');
    card.className = 'vote-cape';
    card.innerHTML = `<div class="vc-thumb" title="Look at it up close"></div><div class="vc-info"><b></b><small></small></div>
      <div class="vc-pick hidden">COMMUNITY PICK</div>
      <div class="vc-btns"><button class="vc-up" title="I like it">${VOTE_UP}<span></span></button><button class="vc-down" title="Not for the shop">${VOTE_DOWN}<span></span></button></div>`;
    $('.vc-info b', card).textContent = r.name;
    $('.vc-info small', card).textContent = `by ${r.from}${r.frames > 1 ? ' · animated' : ''}`;
    let mine = r.mine, votes = r.votes;
    const paint = (pick) => {
      card.classList.toggle('up', mine > 0);
      card.classList.toggle('down', mine < 0);
      $('.vc-up span', card).textContent = votes.up;
      $('.vc-down span', card).textContent = votes.down;
      $('.vc-pick', card).classList.toggle('hidden', !pick);
    };
    paint(r.communityPick);
    let shown = null;
    capeThumb(r, 80, 128).then((t) => { shown = t; $('.vc-thumb', card).append(t.el); }).catch(() => {});
    $('.vc-thumb', card).addEventListener('click', () => { if (shown) capeZoom.open(shown.img, r.name, r.from, shown.anim); });
    const vote = async (v) => {
      const next = mine === v ? 0 : v; // a second click takes the vote back
      try {
        const out = await api.account.request('POST', '/api/capes/vote', { id: r.id, vote: next });
        mine = out.mine; votes = out.votes;
        paint(out.communityPick);
        if (next) window.sfx && window.sfx.ui && window.sfx.ui('click');
      } catch (e) { toast(cleanError(e), 'error'); }
    };
    $('.vc-up', card).addEventListener('click', () => vote(1));
    $('.vc-down', card).addEventListener('click', () => vote(-1));
    grid.append(card);
  }
}
$('#cape-vote-btn').addEventListener('click', openVoteModal);
$('#vote-close').addEventListener('click', () => $('#vote-modal').classList.remove('open'));
$('#cape-close').addEventListener('click', () => $('#cape-modal').classList.remove('open'));
$('#cape-name').addEventListener('input', capeReady);
/** The picture that will be sent (a ready cape texture as a PNG data URL). */
async function setCapeDraft(url, anim = null) {
  capeDraft = url;
  capeDraftAnim = anim;
  $('#cape-preview').innerHTML = '';
  if (anim) {
    // an animated cape: its frames play in the preview at the GIF's speed
    const frames = await Promise.all((await capeStripFrames(url, anim.frames)).map(loadImg));
    const c = document.createElement('canvas');
    c.width = 150; c.height = 240;
    const g = c.getContext('2d');
    const draw = (f) => { g.clearRect(0, 0, 150, 240); g.drawImage(capeFront(f, 150, 240), 0, 0); };
    draw(frames[0]);
    animated.add({ canvas: c, frames, draw, ms: anim.frameMs });
    $('#cape-preview').append(c);
  } else {
    $('#cape-preview').append(capeFront(await loadImg(url), 150, 240));
  }
  $('#cape-adjust').classList.toggle('hidden', !capeSrc);
  capeReady();
}
/** An animated cape: the frames (cape textures, W × W/2) under each other, small enough for the server (3 MB). */
function capeStrip(textures) {
  for (let W = Math.min(512, textures[0].width); ; W /= 2) {
    const out = document.createElement('canvas');
    out.width = W; out.height = (W / 2) * textures.length;
    const c = out.getContext('2d');
    c.imageSmoothingEnabled = W >= textures[0].width ? false : true;
    textures.forEach((t, i) => c.drawImage(t, 0, (i * W) / 2, W, W / 2));
    const url = out.toDataURL('image/png');
    if (url.length < 4_000_000 || W === 64) return url.length < 4_000_000 ? { url, W } : null;
  }
}
// what the server takes as it is: a PNG, 2:1, 64 to 1024 wide (a power of two), at most 512 KB
const CAPE_SIZES = [64, 128, 256, 512, 1024];
const capeTextureOk = (url, img) => /^data:image\/png;/.test(url) && img.width === img.height * 2 && CAPE_SIZES.includes(img.width) && url.length < 690000;
$('#cape-pick').addEventListener('click', async () => {
  try {
    const url = await api.account.pickCape();
    if (!url) return;
    // a GIF that moves becomes an animated cape: every frame is cut the same way
    capeGif = await decodeAnimated(url).catch(() => null);
    if (capeGif) {
      const f0 = capeGif.frames[0], n = capeGif.frames.length;
      capeSrc = f0;
      if (f0.width === f0.height * 2 && CAPE_SIZES.includes(f0.width)) {
        const s = capeStrip(capeGif.frames);
        if (s) return setCapeDraft(s.url, { frames: n, frameMs: capeGif.frameMs });
      }
      return capeEditor.open(f0, `An animated picture with ${n} frames – move and zoom the frame, every frame is cut the same way.`);
    }
    const img = await loadImg(url).catch(() => { throw new Error('That picture could not be opened.'); });
    capeSrc = img;
    if (capeTextureOk(url, img)) return setCapeDraft(url);
    // too big, the wrong shape or not a PNG: cut it to fit right here
    capeEditor.open(img, `${img.width}×${img.height} is not a cape texture (64×32, 128×64 … up to 1024×512) – move and zoom the frame to cut it to fit.`);
  } catch (e) { toast(cleanError(e), 'error'); }
});
$('#cape-adjust').addEventListener('click', () => { if (capeSrc) capeEditor.open(capeSrc); });

/**
 * The cape picture editor: cuts any picture into a cape texture.
 * "Whole cape texture": a 2:1 frame over the picture becomes the full texture (for cape textures in the wrong size).
 * "Picture on the cape": a 10:16 frame becomes the back of the cape (and the elytra); sides and lining are coloured to match.
 * Drag the frame to move it, scroll or use the slider to zoom.
 */
const capeEditor = (() => {
  const stage = $('#ce-stage'), g = stage.getContext('2d');
  const SW = stage.width, SH = stage.height, PAD = 18;
  let img = null, mode = 'tex', zoom = 1, cx = 0, cy = 0, size = 256, userSize = false, sharp = true, previewTimer = 0;
  const aspect = () => (mode === 'tex' ? 2 : 10 / 16);
  // zoom 1: the biggest frame that fits inside the picture; below 1 the frame reaches past it (see-through there)
  const coverW = () => Math.min(img.width, img.height * aspect());
  const containW = () => Math.max(img.width, img.height * aspect());
  // a whole texture may be zoomed out past the picture (see-through edges); a picture on the cape always fills it
  const minZoom = () => (mode === 'tex' ? coverW() / containW() : 1);
  const MAXZ = 24;
  const rect = () => { const w = coverW() / zoom, h = w / aspect(); return { x: cx - w / 2, y: cy - h / 2, w, h }; };
  const clampCenter = () => {
    const r = rect();
    const lim = (c, half, len) => { const a = Math.min(half, len - half), b = Math.max(half, len - half); return Math.max(a, Math.min(b, c)); };
    cx = lim(cx, r.w / 2, img.width); cy = lim(cy, r.h / 2, img.height);
  };
  // the stage shows the picture plus room for the biggest frame, so nothing jumps while you zoom
  const view = () => {
    const cw = mode === 'tex' ? containW() : img.width, ch = mode === 'tex' ? cw / aspect() : img.height;
    const k = Math.min((SW - PAD * 2) / cw, (SH - PAD * 2) / ch);
    return { k, ox: SW / 2 - (img.width / 2) * k, oy: SH / 2 - (img.height / 2) * k };
  };
  const autoSize = () => {
    if (userSize) return;
    const r = rect();
    const want = mode === 'tex' ? r.w : (r.w / 10) * 64; // pic: the frame's pixels become the 10-wide back
    size = CAPE_SIZES.reduce((best, s) => (s <= Math.max(64, want * 1.1) ? s : best), 64);
    $('#ce-size').value = size;
  };
  const zoomToSlider = () => { $('#ce-zoom').value = Math.round((Math.log(zoom / minZoom()) / Math.log(MAXZ / minZoom())) * 1000); };

  function draw() {
    const { k, ox, oy } = view();
    g.clearRect(0, 0, SW, SH);
    // checkerboard: see-through parts
    for (let y = 0; y < SH; y += 12) for (let x = 0; x < SW; x += 12) { g.fillStyle = ((x + y) / 12) % 2 ? '#2a2f2c' : '#212523'; g.fillRect(x, y, 12, 12); }
    g.imageSmoothingEnabled = !sharp;
    g.drawImage(img, ox, oy, img.width * k, img.height * k);
    const r = rect(), rx = ox + r.x * k, ry = oy + r.y * k, rw = r.w * k, rh = r.h * k;
    g.fillStyle = 'rgba(0,0,0,0.62)';
    g.beginPath(); g.rect(0, 0, SW, SH); g.rect(rx, ry, rw, rh); g.fill('evenodd');
    const accent = getComputedStyle(document.documentElement).getPropertyValue('--accent').trim() || '#7CFF6B';
    g.strokeStyle = accent; g.lineWidth = 2; g.strokeRect(rx, ry, rw, rh);
    g.setLineDash([5, 4]); g.lineWidth = 1; g.strokeStyle = 'rgba(255,255,255,0.75)';
    if (mode === 'tex') {
      // where the back of the cape (what people see) and the elytra are on the texture
      const u = rw / 64;
      g.strokeRect(rx + u, ry + u, 10 * u, 16 * u);
      g.strokeRect(rx + 22 * u, ry, 24 * u, 22 * u);
      g.font = '600 11px Segoe UI'; g.fillStyle = 'rgba(255,255,255,0.85)';
      if (u > 3) { g.fillText('cape', rx + u + 4, ry + u + 14); g.fillText('elytra', rx + 22 * u + 4, ry + 14); }
    } else {
      for (const t of [1 / 3, 2 / 3]) { g.beginPath(); g.moveTo(rx + rw * t, ry); g.lineTo(rx + rw * t, ry + rh); g.moveTo(rx, ry + rh * t); g.lineTo(rx + rw, ry + rh * t); g.stroke(); }
    }
    g.setLineDash([]);
    clearTimeout(previewTimer);
    previewTimer = setTimeout(preview, 60);
  }

  /** Draws the frame's part of the picture into (dx, dy, dw, dh) of `c` (mirrored if asked). */
  function drawCrop(c, dx, dy, dw, dh, mirror) {
    const r = rect(), s = dw / r.w;
    c.save();
    c.beginPath(); c.rect(dx, dy, dw, dh); c.clip();
    if (mirror) { c.translate(dx * 2 + dw, 0); c.scale(-1, 1); }
    c.drawImage(img, dx - r.x * s, dy - r.y * s, img.width * s, img.height * s);
    c.restore();
  }
  function render(W) {
    const out = document.createElement('canvas');
    out.width = W; out.height = W / 2;
    const c = out.getContext('2d');
    c.imageSmoothingEnabled = !sharp; c.imageSmoothingQuality = 'high';
    if (mode === 'tex') { drawCrop(c, 0, 0, W, W / 2); return out; }
    const u = W / 64;
    // the picture on the back of the cape, then its average colour (darker) for the sides, top and bottom
    drawCrop(c, u, u, 10 * u, 16 * u);
    const d = c.getImageData(u, u, 10 * u, 16 * u).data;
    let R = 0, G = 0, B = 0, n = 0;
    for (let i = 0; i < d.length; i += 16) if (d[i + 3] > 100) { R += d[i]; G += d[i + 1]; B += d[i + 2]; n++; }
    const edge = n ? `rgb(${(R / n) * 0.7 | 0},${(G / n) * 0.7 | 0},${(B / n) * 0.7 | 0})` : '#333';
    c.fillStyle = edge;
    c.fillRect(0, u, u, 16 * u); c.fillRect(11 * u, u, u, 16 * u); c.fillRect(1 * u, 0, 20 * u, u); // sides, top, bottom
    // the lining (towards the player): the picture mirrored and darkened
    drawCrop(c, 12 * u, u, 10 * u, 16 * u, true);
    c.fillStyle = 'rgba(0,0,0,0.45)'; c.fillRect(12 * u, u, 10 * u, 16 * u);
    // elytra: the vanilla wing shape, painted from the back of the cape (not a filled block)
    if (Number.isInteger(u)) shapeElytra(out, true);
    return out;
  }
  function preview() {
    if (!img) return;
    const p = $('#ce-preview');
    p.innerHTML = '';
    p.append(capeFront(render(size), 120, 192));
  }

  function setMode(m) {
    mode = m;
    for (const b of $$('#ce-modes button')) b.classList.toggle('on', b.dataset.mode === m);
    fit();
  }
  function fit() {
    zoom = mode === 'tex' ? minZoom() : 1; // a whole texture: all of it; a picture: as much as fills the cape
    cx = img.width / 2; cy = img.height / 2;
    clampCenter(); zoomToSlider(); autoSize(); draw();
  }
  function setZoom(z, ax = cx, ay = cy) {
    const old = zoom;
    zoom = Math.max(minZoom(), Math.min(MAXZ, z));
    // keep the point under the mouse in place
    cx = ax + (cx - ax) * (old / zoom); cy = ay + (cy - ay) * (old / zoom);
    clampCenter(); zoomToSlider(); autoSize(); draw();
  }

  // drag to move, scroll to zoom
  let drag = null;
  stage.addEventListener('mousedown', (e) => { drag = { x: e.clientX, y: e.clientY, cx, cy }; stage.classList.add('grab'); });
  window.addEventListener('mousemove', (e) => {
    if (!drag) return;
    const k = view().k * (stage.clientWidth / SW || 1);
    cx = drag.cx + (e.clientX - drag.x) / k; cy = drag.cy + (e.clientY - drag.y) / k;
    clampCenter(); draw();
  });
  window.addEventListener('mouseup', () => { drag = null; stage.classList.remove('grab'); });
  stage.addEventListener('wheel', (e) => {
    e.preventDefault();
    const { k, ox, oy } = view(), sc = SW / (stage.clientWidth || SW), b = stage.getBoundingClientRect();
    const ax = ((e.clientX - b.left) * sc - ox) / k, ay = ((e.clientY - b.top) * sc - oy) / k;
    setZoom(zoom * Math.exp(-e.deltaY * 0.0015), ax, ay);
  }, { passive: false });
  $('#ce-zoom').addEventListener('input', (e) => setZoom(minZoom() * Math.pow(MAXZ / minZoom(), e.target.value / 1000)));
  $('#ce-size').innerHTML = CAPE_SIZES.map((s) => `<option value="${s}">${s}×${s / 2}</option>`).join('');
  $('#ce-size').addEventListener('change', (e) => { size = +e.target.value; userSize = true; preview(); });
  $('#ce-sharp').addEventListener('change', (e) => { sharp = e.target.checked; draw(); });
  for (const b of $$('#ce-modes button')) b.addEventListener('click', () => setMode(b.dataset.mode));
  $('#ce-fit').addEventListener('click', fit);
  $('#ce-cancel').addEventListener('click', () => close());
  $('#ce-use').addEventListener('click', async () => {
    if (capeGif) {
      // every frame of the GIF through the same frame, then all of them under each other
      const keep = img, textures = capeGif.frames.map((f) => { img = f; return render(Math.min(size, 512)); });
      img = keep;
      const s = capeStrip(textures);
      if (!s) return toast('That animation is too detailed for a cape – try "Sharp pixels" or a smaller part.', 'error');
      if (s.W !== size) toast(`Made it ${s.W}×${s.W / 2} so the animation fits the 3 MB limit`, 'ok');
      close();
      return setCapeDraft(s.url, { frames: textures.length, frameMs: capeGif.frameMs });
    }
    // a PNG the server takes (512 KB at most): a smaller size when a big photo does not fit
    let W = size, url;
    for (;;) {
      url = render(W).toDataURL('image/png');
      if (url.length < 690000 || W === 64) break;
      W /= 2;
    }
    if (url.length >= 690000) return toast('That picture is too detailed for a cape – try "Sharp pixels" or a smaller part.', 'error');
    if (W !== size) toast(`Made it ${W}×${W / 2} so it fits the 512 KB limit`, 'ok');
    close();
    await setCapeDraft(url);
  });

  function open(image, hint) {
    img = image; userSize = false;
    sharp = image.width <= 256 && image.height <= 256; // small pictures are usually pixel art
    $('#ce-sharp').checked = sharp;
    $('#ce-hint').textContent = hint || 'Drag the frame to move it, scroll to zoom.';
    // a picture that already has the 2:1 cape shape is a texture; anything else is most likely art for the back
    const ratio = image.width / image.height;
    setMode(Math.abs(ratio - 2) < 0.15 ? 'tex' : 'pic');
    $('#cape-form').classList.add('hidden');
    $('#cape-editor').classList.remove('hidden');
    $('.cape-card').classList.add('editing');
  }
  function close() {
    $('#cape-editor').classList.add('hidden');
    $('#cape-form').classList.remove('hidden');
    $('.cape-card').classList.remove('editing');
  }
  return { open, close };
})();
$('#cape-send').addEventListener('click', async () => {
  const btn = $('#cape-send');
  btn.classList.add('loading'); btn.disabled = true;
  try {
    state.account = await api.account.capeRequest($('#cape-name').value.trim(), capeDraft, capeDraftAnim);
    $('#cape-modal').classList.remove('open');
    toast('Cape sent – you will be told when the owner has looked at it', 'ok');
    renderWardrobe();
  } catch (e) {
    toast(cleanError(e), 'error');
    btn.disabled = false;
  } finally {
    btn.classList.remove('loading');
  }
});

// owner: badges and cape reviews
async function ownerBadge(on) {
  const name = $('#obadge-name').value.trim(), badge = $('#obadge-id').value;
  if (!name) return toast('Enter a Minecraft name', 'error');
  try {
    await api.account.grantBadge(name, badge, on);
    toast(`${badgeDef(badge).name} badge ${on ? 'given to' : 'taken from'} ${name}`, 'ok');
  } catch (e) { toast(cleanError(e), 'error'); }
}
$('#obadge-give').addEventListener('click', () => ownerBadge(true));
$('#obadge-take').addEventListener('click', () => ownerBadge(false));
// 2.33 owner: moderators – given and taken by Minecraft name; the server takes the Moderator badge away with it
let modsLoaded = false;
function drawModerators(list) {
  const box = $('#omod-list');
  box.innerHTML = list.length ? '' : '<span class="hint">No moderators yet.</span>';
  for (const m of list) {
    const chip = document.createElement('span');
    chip.className = 'omod';
    chip.innerHTML = '<i class="badge-icon"></i><span></span><button title="Take moderator away">✕</button>';
    badgeEl($('i', chip), 'moderator');
    $('span', chip).textContent = m.name;
    $('button', chip).addEventListener('click', () => setModerator(m.name, false));
    box.append(chip);
  }
}
async function fillModerators(force) {
  if (modsLoaded && !force) return;
  modsLoaded = true;
  try { drawModerators((await api.account.request('GET', '/api/admin/moderators')).result.moderators || []); }
  catch (e) { modsLoaded = false; $('#omod-list').innerHTML = `<span class="hint">${/out of date|not found|404/i.test(String(e.message)) ? 'Your Slime server is too old for moderators – update the server.' : esc(cleanError(e))}</span>`; }
}
async function setModerator(name, on) {
  name = String(name || '').trim();
  if (!name) return toast('Enter a Minecraft name', 'error');
  if (!on) {
    const ok = await askChoice({ title: `Take moderator from ${name}?`, text: `${name} loses the moderator tools and the Moderator badge.`, icon: ICON_WARN, warn: true,
      choices: [{ value: 'no', label: 'Keep' }, { value: 'yes', label: 'Take away', primary: true }] });
    if (ok !== 'yes') return;
  }
  try {
    const r = (await api.account.request('POST', '/api/admin/moderators', { name, on })).result;
    drawModerators(r.moderators || []);
    $('#omod-name').value = '';
    toast(on ? `${r.name} is a moderator now` : `${r.name} is no longer a moderator – badge taken away`, 'ok');
  } catch (e) { toast(cleanError(e), 'error'); }
}
$('#omod-give').addEventListener('click', () => setModerator($('#omod-name').value, true));
$('#omod-take').addEventListener('click', () => setModerator($('#omod-name').value, false));
$('#omod-name').addEventListener('keydown', (e) => { if (e.key === 'Enter') setModerator($('#omod-name').value, true); });
// owner: servers where Mob Health may show
$('#omob-save').addEventListener('click', async () => {
  const servers = $('#omob-list').value.split(/[\s,;]+/).filter(Boolean);
  try {
    const r = (await api.account.request('POST', '/api/admin/mobhealth', { servers })).result;
    if (state.account && state.account.user) state.account.user.mobHealthServers = r.mobHealthServers;
    $('#omob-list').value = r.mobHealthServers.join('\n');
    toast(`Mob Health allowed on ${r.mobHealthServers.length} server${r.mobHealthServers.length === 1 ? '' : 's'}`, 'ok');
  } catch (e) { toast(cleanError(e), 'error'); }
});

const RARITIES = ['rare', 'epic', 'legendary', 'mythic', 'ultra'];
const RARITY_PRICE = { rare: 400, epic: 750, legendary: 1200, mythic: 2500, ultra: 10000 };
/** The average colour of a cape's front, for its card. */
function capeAccent(img) {
  const c = capeFront(img, 10, 16), d = c.getContext('2d').getImageData(0, 0, 10, 16).data;
  let r = 0, g = 0, b = 0, n = 0;
  for (let i = 0; i < d.length; i += 4) if (d[i + 3] > 100) { r += d[i]; g += d[i + 1]; b += d[i + 2]; n++; }
  if (!n) return '#7CFF6B';
  return '#' + [r, g, b].map((v) => Math.round(v / n).toString(16).padStart(2, '0')).join('').toUpperCase();
}
async function openOwnerCapes() {
  $('#ocapes-modal').classList.add('open');
  const list = $('#ocapes-list');
  list.innerHTML = '<p class="cape-hint">Loading…</p>';
  let reqs;
  let isBoss = true;
  try { const res = await api.account.adminCapes(); reqs = res.requests; isBoss = res.owner !== false; } catch (e) { list.innerHTML = ''; return toast(cleanError(e), 'error'); }
  list.innerHTML = reqs.length ? '' : '<p class="cape-hint">No capes sent in yet.</p>';
  for (const r of reqs) {
    const row = document.createElement('div');
    const live = r.status === 'approved';
    const stLabel = { approved: 'Approved', rejected: 'Rejected', removed: 'Removed' }[r.status] || esc(r.status);
    const who = r.reviewedBy ? `<div class="row reviewer"><span class="cape-req"><span class="st ${r.status}">${stLabel}</span></span> by <b>${esc(r.reviewedBy)}</b>${r.reason ? ` <em>${esc(r.reason)}</em>` : ''}</div>` : '';
    row.className = `ocape${r.status === 'pending' || live ? '' : ' done'}`;
    row.innerHTML = `<div class="cape-thumb" title="Look at it up close"></div><div class="info"><div class="row name-row"><input class="input name" maxlength="32" title="Cape name" ${r.status === 'pending' || live ? '' : 'disabled'} />${live ? '<button class="btn btn-ghost rename">Rename</button>' : ''}</div><small></small>${who}${live && isBoss ? `
      <div class="row remove-row"><input class="input reason" maxlength="200" placeholder="Reason for removing (shown to the maker)" /><button class="btn btn-danger remove">Remove cape</button></div>` : ''}${r.status === 'pending' ? `
      <div class="row"><select class="input rarity">${RARITIES.map((x) => `<option value="${x}">${x[0].toUpperCase() + x.slice(1)}</option>`).join('')}</select>
      <input class="input price" type="number" min="0" step="50" value="400" title="Price in Slimepoints" />
      <button class="btn btn-accent approve">Approve</button></div>
      <div class="row"><input class="input reason" maxlength="200" placeholder="Reason (shown to the player)" /><button class="btn btn-ghost reject">Reject</button></div>`
      : who ? '' : `<div class="row"><span class="cape-req"><span class="st ${r.status}">${r.status}</span>${r.reason ? ` <em>${esc(r.reason)}</em>` : ''}</span></div>`}</div>`;
    const nameIn = $('input.name', row);
    nameIn.value = r.name;
    $('.info > small', row).textContent = `by ${r.from} · ${new Date(r.at).toLocaleString()}${r.votes && (r.votes.up || r.votes.down) ? ` · 👍 ${r.votes.up}  👎 ${r.votes.down}` : ''}${r.communityPick ? ' · ⭐ Community Pick' : ''}`;
    list.append(row);
    let img = null, anim = null;
    api.account.image(r.image).then(async (url) => {
      if (r.frames > 1) {
        // an animated cape (frames under each other): review it frame by frame, playing
        const frames = await Promise.all((await capeStripFrames(url, r.frames)).map(loadImg));
        img = frames[0];
        anim = { frames, ms: r.frameMs || FRAME_MS };
        const c = document.createElement('canvas');
        c.width = 70; c.height = 112;
        const g = c.getContext('2d');
        const draw = (f) => { g.clearRect(0, 0, 70, 112); g.drawImage(capeFront(f, 70, 112), 0, 0); };
        draw(img);
        animated.add({ canvas: c, frames, draw, ms: anim.ms });
        $('.cape-thumb', row).append(c);
        $('.info > small', row).textContent += ` · animated, ${r.frames} frames`;
        return;
      }
      img = await loadImg(url);
      $('.cape-thumb', row).append(capeFront(img, 70, 112));
    }).catch(() => {});
    $('.cape-thumb', row).addEventListener('click', () => { if (img) capeZoom.open(img, nameIn.value.trim() || r.name, r.from, anim); });
    const newName = () => {
      const n = nameIn.value.trim();
      if (n.length < 2) { toast('The cape name needs 2 to 32 letters', 'error'); nameIn.focus(); return null; }
      return n;
    };
    // an older Slime server ignores the new name – say so instead of pretending
    const checkRenamed = (res, n) => { if (res && res.name !== n) toast('Your Slime server is too old to rename capes – update the server, then try again', 'error'); };
    if (r.status !== 'pending') {
      if (!live) continue;
      const remove = async () => {
        const reason = $('.remove-row .reason', row).value.trim();
        if (!reason) { toast('Write a reason – the maker sees it', 'error'); return $('.remove-row .reason', row).focus(); }
        const ok = await askChoice({
          title: `Remove "${r.name}"?`,
          text: `It leaves the shop and every wardrobe. ${r.from} is told it was removed (with your reason), and everyone who bought or gifted it gets their Slimepoints back. This can't be undone.`,
          icon: ICON_WARN, warn: true,
          choices: [{ value: 'no', label: 'Keep it' }, { value: 'yes', label: 'Remove and refund', primary: true }],
        });
        if (ok !== 'yes') return;
        try {
          const res = await api.account.removeCape(r.id, reason);
          toast(`"${r.name}" removed – ${res.refunded ? `${res.refunded} player${res.refunded === 1 ? '' : 's'} got ${res.paidBack.toLocaleString()} SP back` : 'nobody had paid for it'}`, 'ok');
          openOwnerCapes();
          refreshAccount();
        } catch (e) { toast(/out of date|not found|404/i.test(String(e.message)) ? 'Your Slime server is too old to remove capes – update the server, then try again' : cleanError(e), 'error'); }
      };
      if ($('.remove', row)) $('.remove', row).addEventListener('click', remove);
      const rename = async () => {
        const n = newName();
        if (!n || n === r.name) return;
        try {
          const res = await api.account.renameCape(r.id, n);
          if (res.name !== n) return checkRenamed(res, n);
          toast(`Renamed to "${n}"`, 'ok');
          r.name = n;
          refreshAccount();
        } catch (e) { toast(/out of date|not found|404/i.test(String(e.message)) ? 'Your Slime server is too old to rename capes – update the server, then try again' : cleanError(e), 'error'); }
      };
      $('.rename', row).addEventListener('click', rename);
      nameIn.addEventListener('keydown', (e) => { if (e.key === 'Enter') rename(); });
      continue;
    }
    const rarity = $('select.rarity', row), price = $('input.price', row);
    rarity.addEventListener('change', () => { price.value = RARITY_PRICE[rarity.value]; });
    const review = async (approve) => {
      const reason = $('input.reason', row).value.trim();
      if (!approve && !reason) return toast('Write a reason – the player sees it', 'error');
      const n = newName();
      if (!n) return;
      const named = n !== r.name ? { name: n } : {};
      try {
        const res = await api.account.reviewCape(approve ? { id: r.id, approve: true, rarity: rarity.value, price: Number(price.value) || 0, accent: img ? capeAccent(img) : undefined, ...named }
          : { id: r.id, approve: false, reason, ...named });
        if (named.name) checkRenamed(res, n);
        toast(approve ? `"${res && res.name || n}" approved – ${r.from} has it now` : `"${res && res.name || n}" rejected`, 'ok');
        openOwnerCapes();
        refreshAccount();
      } catch (e) { toast(cleanError(e), 'error'); }
    };
    $('.approve', row).addEventListener('click', () => review(true));
    $('.reject', row).addEventListener('click', () => review(false));
  }
}
/** A sent-in cape up close: on your 3D skin, and as sharp pixels you can zoom into (back of the cape or whole texture). */
const capeZoom = (() => {
  const stage = $('#ozoom-stage'), cv = $('#ozoom-canvas'), g = cv.getContext('2d');
  let img = null, mode = 'front', z = 1, x = 0, y = 0, viewer = null, drag = null;
  const MAX = 64;
  const minZ = () => Math.min(fitZ(), 1);
  function fitZ() { const r = stage.getBoundingClientRect(); return Math.min((r.width - 40) / cv.width, (r.height - 40) / cv.height); }
  function apply() {
    cv.style.transform = `translate(${x}px, ${y}px) scale(${z})`;
    $('#ozoom-pct').textContent = `${Math.round(z * 100)}%`;
  }
  function fit() {
    const r = stage.getBoundingClientRect();
    z = fitZ(); x = (r.width - cv.width * z) / 2; y = (r.height - cv.height * z) / 2;
    apply();
  }
  function zoomAt(nz, ax, ay) {
    nz = Math.max(minZ() * 0.5, Math.min(MAX, nz));
    x = ax - ((ax - x) / z) * nz; y = ay - ((ay - y) / z) * nz; z = nz;
    apply();
  }
  const zoomCenter = (k) => { const r = stage.getBoundingClientRect(); zoomAt(z * k, r.width / 2, r.height / 2); };
  let anim = null, timer = null, shapes = null;
  function paint() {
    const s = img.width / 64;
    const [sx, sy, w, h] = mode === 'front' ? [s, s, 10 * s, 16 * s] : [0, 0, img.width, img.height];
    if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; }
    g.imageSmoothingEnabled = false;
    g.clearRect(0, 0, w, h);
    g.drawImage(img, sx, sy, w, h, 0, 0, w, h);
  }
  function draw() {
    paint();
    for (const b of $$('#ozoom-modes button')) b.classList.toggle('on', b.dataset.mode === mode);
    requestAnimationFrame(fit);
  }
  function wear(i) {
    if (!viewer) return;
    if (!$('#ozoom-elytra').checked) return viewer.loadCape(i, { backEquipment: 'cape' });
    if (shapes && shapes.has(i)) return viewer.loadCape(shapes.get(i), { backEquipment: 'elytra' });
    withElytraShape(i).then((s) => {
      if (shapes) shapes.set(i, s);
      if (img === i && $('#ozoom-elytra').checked) viewer.loadCape(s, { backEquipment: 'elytra' });
    });
  }
  function show3d() {
    if (!viewer) {
      viewer = makeViewer($('#ozoom-skin'), { zoom: 0.75, speed: 0.7, rotation: Math.PI * 0.85 });
      viewer.controls.enableZoom = true;
    }
    if (state.skin) viewer.loadSkin(state.skin, { model: state.profile && state.profile.slim ? 'slim' : 'default' });
    wear(img);
  }
  /** An animated cape plays on the pixels and on the 3D skin at its own speed. */
  function play() {
    clearInterval(timer);
    timer = null;
    if (!anim) return;
    timer = setInterval(() => {
      if (!$('#ozoom-modal').classList.contains('open')) { clearInterval(timer); timer = null; return; }
      const f = anim.frames[Math.floor(Date.now() / anim.ms) % anim.frames.length];
      if (f === img) return;
      img = f;
      paint();
      wear(f);
    }, Math.max(20, Math.min(anim.ms, 100)));
  }
  stage.addEventListener('wheel', (e) => {
    e.preventDefault();
    const r = stage.getBoundingClientRect();
    zoomAt(z * Math.pow(1.0015, -e.deltaY), e.clientX - r.left, e.clientY - r.top);
  }, { passive: false });
  stage.addEventListener('pointerdown', (e) => { drag = { px: e.clientX, py: e.clientY, x, y }; stage.setPointerCapture(e.pointerId); stage.classList.add('drag'); });
  stage.addEventListener('pointermove', (e) => { if (!drag) return; x = drag.x + e.clientX - drag.px; y = drag.y + e.clientY - drag.py; apply(); });
  const stop = () => { drag = null; stage.classList.remove('drag'); };
  stage.addEventListener('pointerup', stop);
  stage.addEventListener('pointercancel', stop);
  stage.addEventListener('dblclick', fit);
  $('#ozoom-in').addEventListener('click', () => zoomCenter(1.5));
  $('#ozoom-out').addEventListener('click', () => zoomCenter(1 / 1.5));
  $('#ozoom-fit').addEventListener('click', fit);
  for (const b of $$('#ozoom-modes button')) b.addEventListener('click', () => { mode = b.dataset.mode; draw(); });
  $('#ozoom-elytra').addEventListener('change', () => { if (img) show3d(); });
  const close = () => $('#ozoom-modal').classList.remove('open');
  $('#ozoom-close').addEventListener('click', close);
  $('#ozoom-modal').addEventListener('mousedown', (e) => { if (e.target.id === 'ozoom-modal') close(); });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && $('#ozoom-modal').classList.contains('open')) { e.stopPropagation(); close(); } }, true);
  return {
    open(i, name, from, a = null) {
      img = i; mode = 'front'; anim = a; shapes = a ? new Map() : null;
      $('#ozoom-title').textContent = name;
      $('#ozoom-sub').textContent = `by ${from} · ${i.width}×${i.height} texture${a ? ` · ${a.frames.length} frames, ${a.ms} ms each` : ''}`;
      $('#ozoom-modal').classList.add('open');
      draw();
      requestAnimationFrame(show3d);
      play();
    },
  };
})();

$('#ocapes-btn').addEventListener('click', openOwnerCapes);
$('#ocapes-close').addEventListener('click', () => $('#ocapes-modal').classList.remove('open'));

function renderNametagEditor() {
  const u = user();
  const plus = isPlus();
  // the nametags bought in the Item Shop are colours too (Slime+ or not), and work with every motion
  const fxOwned = (state.catalog.nametags || []).filter((i) => owns('nametags', i));
  const unlocked = plus || fxOwned.length > 0;
  if (!state.ntDraft) state.ntDraft = { ...NT_DEFAULT, ...((u && u.nametag) || {}) };
  if (!plus && fxOwned.length && !fxOwned.some((i) => i.fx === state.ntDraft.color)) state.ntDraft = { ...state.ntDraft, color: fxOwned[0].fx, motion: 'none' };
  const st = state.ntDraft;
  $('#cos-name').textContent = 'Custom nametag';
  $('#cos-rarity').className = `rarity ${plus ? 'exclusive' : 'legendary'}`;
  $('#cos-rarity').textContent = plus ? 'Slime+' : 'Item Shop';
  $('#nt-badge').src = state.catalog.badgePlus;
  $('#nt-badge-wrap').style.setProperty('--mask', `url("${state.catalog.badgePlus}")`);
  $('#nt-lock-badge').src = state.catalog.badgePlus;
  $('#nt-lock').classList.toggle('hidden', unlocked);
  $('#nt-editor').classList.toggle('locked', !unlocked);
  const chroma = ownsAllUltra();
  const chips = (root, list, key) => {
    root.innerHTML = list.map(([id, label, kind]) => {
      const locked = id === 'chromatic' && !chroma;
      return `<button class="${st[key] === id ? 'active' : ''}${id === 'chromatic' ? ' nt-chroma' : ''}${kind ? ` nt-${kind}` : ''}${locked ? ' locked' : ''}" data-v="${id}"`
        + `${locked ? ' title="Own all 5 ULTRA items to unlock"' : ''}>${label}${locked ? ' <small>ULTRA</small>' : ''}</button>`;
    }).join('');
    $$('button', root).forEach((b) => b.addEventListener('click', () => {
      if (b.dataset.v === '+plus') { go('shop'); return openBuy('plus'); }
      if (b.classList.contains('locked')) return toast('Own all 5 ULTRA items to unlock the Chromatic nametag.');
      state.ntDraft = { ...state.ntDraft, [key]: b.dataset.v };
      renderNametagEditor();
    }));
  };
  const colors = [...fxOwned.map((i) => [i.fx, esc(i.name), 'fx']), ...(plus || !unlocked ? NT_COLORS : [])];
  if (!plus && fxOwned.length) colors.push(['+plus', 'More colours · Slime+', 'plus']);
  chips($('#nt-colors'), colors, 'color');
  chips($('#nt-motions'), NT_MOTIONS, 'motion');
  $('#nt-c1').value = st.c1.toLowerCase();
  $('#nt-c2').value = st.c2.toLowerCase();
  $('#nt-bold').checked = st.bold;
  $('#nt-speed').value = st.speed;
  $('#nt-speed-v').textContent = `${Number(st.speed).toFixed(2)}×`;
  $('#nt-speed').style.setProperty('--p', ((st.speed - 0.25) / 2.75) * 100 + '%');
  if (!ntFrame) ntAnimate();
}

$('#nt-c1').addEventListener('input', (e) => { state.ntDraft = { ...state.ntDraft, c1: e.target.value.toUpperCase() }; });
$('#nt-c2').addEventListener('input', (e) => { state.ntDraft = { ...state.ntDraft, c2: e.target.value.toUpperCase() }; });
$('#nt-bold').addEventListener('change', (e) => { state.ntDraft = { ...state.ntDraft, bold: e.target.checked }; });
$('#nt-speed').addEventListener('input', (e) => { state.ntDraft = { ...state.ntDraft, speed: Number(e.target.value) }; renderNametagEditor(); });
$('#nt-get-plus').addEventListener('click', () => { go('shop'); openBuy('plus'); });

async function saveNametag(style) {
  const btn = $('#nt-save');
  btn.classList.add('loading');
  try {
    state.account = await api.account.nametag(style);
    if (!style) state.ntDraft = { ...NT_DEFAULT };
    toast(style ? 'Nametag saved – everyone using Slime Client sees it' : 'Custom nametag removed');
    renderNametagEditor();
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
}
$('#nt-save').addEventListener('click', () => saveNametag(state.ntDraft));
$('#nt-remove').addEventListener('click', () => saveNametag(null));

// ===================================================================== shop
const SHOP_SECTIONS = [['companions', 'Pets', 'sit on your shoulder or fly beside you'], ['capes', 'Capes'], ['wings', 'Wings', 'flap in-game'],
  ['bandanas', 'Bandanas', 'flutter in-game'], ['shields', 'Shields'], ['deaths', 'Death Effects', 'play where you die – everyone sees them'],
  ['auras', 'Auras', 'pixel auras around your skin – everyone sees them'], ['armors', 'Armor', 'worn over your skin, its own slot – everyone sees it'], ['nametags', 'Nametags', 'colours for your nametag – with every motion, in the nametag editor'],
  ['emotes', 'Emotes', 'everyone sees you dance']];

/** One shop card: the cosmetic, its name and rarity, and buy / gift buttons. */
function shopCard(type, item, balance, n, extra = '') {
  const card = document.createElement('div');
  card.className = `shop-item ${extra}`;
  card.style.setProperty('--c', item.accent);
  card.style.animationDelay = `${Math.min(n, 16) * 25}ms`;
  rarityBg(card, item, type);
  card.append(cosmeticCanvas(item, type));
  let btn;
  if (owns(type, item)) btn = `<button class="btn owned">${CHECK} Owned</button>`;
  else if (item.discord) btn = '<button class="btn discord-only" data-discord>Link Discord</button>';
  else if (item.rarity === 'exclusive') btn = '<button class="btn plus-only" data-plus>Slime+ only</button>';
  else btn = `<button class="btn glass ${balance < salePrice(item.price) ? 'short' : ''}" data-buy><i class="coin" style="width:12px;height:12px"></i>${priceHtml(item.price)}</button>`;
  // anything with a price can be gifted – even what you already own
  const gift = item.price > 0 && item.rarity !== 'exclusive' ? `<button class="btn btn-ghost gift-btn" data-gift title="Gift it">${GIFT_ICON}</button>` : '';
  const kind =type === 'emotes' ? '<span class="shop-kind">Emote</span>' : `<span class="shop-kind">${esc(TYPE_LABEL[type])}</span>`;
  card.insertAdjacentHTML('beforeend', `<b>${esc(item.name)}</b>${item.by ? `<small class="by">by ${esc(item.by)}${item.communityPick ? ' · ⭐ Community Pick' : ''}</small>` : ''}${extra ? kind : ''}<span class="rarity ${item.rarity}">${item.rarity}</span>${limitedTag(item)}<div class="shop-btns">${btn}${gift}</div>`);
  if (item.limited) card.classList.add('limited');
  const b = $('[data-buy]', card);
  if (b) b.addEventListener('click', () => openBuy(type, item));
  const g = $('[data-gift]', card);
  if (g) g.addEventListener('click', () => openBuy(type, item, true));
  const p = $('[data-plus]', card);
  if (p) p.addEventListener('click', () => openBuy('plus'));
  const dl = $('[data-discord]', card);
  if (dl) dl.addEventListener('click', () => window.DiscordLink && DiscordLink.open());
  if (window.R) R.wishHeart(card, type, item);
  tryOnButton(card, type, item, b ? () => openBuy(type, item) : null);
  return card;
}

// 2.19 events: a Shop Sale / Bundle Bonanza takes a share off (the server works the price out the same way)
const saleOff = (kind = 'sale') => { const e = user() && user().event; return (e && e.effects && e.effects[kind]) || 0; };
const salePrice = (price, kind = 'sale') => { const s = saleOff(kind); return s && price > 0 ? Math.round((price * (1 - s)) / 5) * 5 : price; };
const priceHtml = (price, kind = 'sale') => (saleOff(kind) && price > 0 ? `<s class="was">${pts(price)}</s>${pts(salePrice(price, kind))} SP` : `${pts(price)} SP`);

// ===================================================================== daily item shop
// Like the old Fortnite shop: the server picks a few featured items, a few daily ones (with emotes) and a bundle
// every day at 00:00 UTC (user().shop). Only those can be bought or gifted; the rest waits for another day.
const FEATURED_RARITIES = ['ultra', 'mythic', 'legendary'];
const listOf = (serverType) => (serverType === 'emote' ? 'emotes' : LIST_OF[serverType]);
const fmtLeft = (ms) => {
  const m = Math.max(0, Math.ceil(ms / 60000)), h = Math.floor(m / 60);
  return h ? `${h}h ${String(m % 60).padStart(2, '0')}m` : `${m}m`;
};
let shopTimer = null;
function tickShopTimer() {
  const u = user(), el = $('#shop-reset');
  if (!u || !u.shopResetsAt || !el) return;
  const left = u.shopResetsAt - Date.now();
  el.textContent = fmtLeft(left);
  // a new day in the shop: fetch the new items once
  if (left <= 0 && !tickShopTimer.busy) {
    tickShopTimer.busy = true;
    setTimeout(() => refreshAccount().finally(() => { tickShopTimer.busy = false; }), 1500);
  }
}

// ===================================================================== holiday shop (LIMITED cosmetics)
// The holiday bundles are never in the daily shop: while their holiday runs the server sends user().holiday and they
// get their own section at the top of the shop. Everything of them carries a "Limited" label, everywhere.
const HOLIDAY_NAMES = { xmas: 'Christmas', halloween: 'Halloween', easter: 'Easter', oktoberfest: 'Oktoberfest', newyear: 'New Year 2027' };
const limitedTag = (item) => (item && item.limited ? `<span class="limited-tag" title="Limited – only in the shop while ${esc(HOLIDAY_NAMES[item.seasonal] || 'its holiday')} runs">Limited</span>` : '');
const fmtLeftLong = (ms) => {
  const h = Math.max(0, Math.ceil(ms / 3600000)), d = Math.floor(h / 24);
  return d ? `${d}d ${h % 24}h` : fmtLeft(ms);
};
function renderHolidayShop(root, u, balance) {
  const h = u.holiday;
  if (!h) return;
  const sec = document.createElement('div');
  sec.className = `shop-section holiday holiday-${h.id}`;
  sec.style.setProperty('--c', h.accent);
  sec.innerHTML = `<div class="holiday-head"><span class="holiday-icon">${esc(h.icon || '')}</span><div><h3>${esc(h.title)} <span class="limited-tag big">Limited</span></h3><p>${esc(h.greet)} – only for a short time, never in the daily shop.</p></div>
    <div class="shop-timer"><svg viewBox="0 0 24 24"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9 2h6"/></svg><span>Gone in</span><b>${fmtLeftLong(h.endsAt - Date.now())}</b></div></div>`;
  const bundles = renderBundles(balance, h.bundles || [], null, true);
  if ($('.bundle-card', bundles)) sec.append(bundles);
  const grid = document.createElement('div');
  grid.className = 'shop-grid';
  let n = 0;
  for (const { type: serverType, id } of h.items || []) {
    const type = listOf(serverType), item = (state.catalog[type] || []).find((i) => i.id === id);
    if (item) grid.append(shopCard(type, item, balance, n++, 'tagged'));
  }
  if (n) sec.append(grid);
  root.append(sec);
}

function renderDailyShop(root, u, balance) {
  const entries = [];
  for (const [serverType, ids] of Object.entries(u.shop)) {
    if (serverType === 'bundle') continue;
    const type = listOf(serverType);
    for (const id of ids) {
      const item = (state.catalog[type] || []).find((i) => i.id === id);
      // the holiday items have their own section (renderHolidayShop)
      if (item && !item.limited) entries.push([type, item]);
    }
  }
  const featured = entries.filter(([, i]) => FEATURED_RARITIES.includes(i.rarity));
  const daily = entries.filter(([, i]) => !FEATURED_RARITIES.includes(i.rarity));
  const head = document.createElement('div');
  head.className = 'shop-rotation';
  head.innerHTML = `<div><h3>Item Shop</h3><p>New items every day – grab them before they rotate out.</p></div>
    <button class="btn btn-ghost shop-viewall" id="shop-viewall"><svg viewBox="0 0 24 24"><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>View all</button>
    <div class="shop-timer"><svg viewBox="0 0 24 24"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9 2h6"/></svg><span>New items in</span><b id="shop-reset">—</b></div>`;
  $('#shop-viewall', head).addEventListener('click', () => { state.shopAll = true; renderShop(); $('#shop-scroll').scrollTop = 0; });
  root.append(head);
  renderHolidayShop(root, u, balance);
  if (window.L) L.shopHero(root, balance); // Item of the Day + the event running now
  const limitedIds = new Set((state.catalog.bundles || []).filter((b) => b.limited).map((b) => b.id));
  const bundles = renderBundles(balance, (u.shop.bundle || []).filter((id) => !limitedIds.has(id)));
  if ($('.bundle-card', bundles)) root.append(bundles);
  let n = 0;
  for (const [label, note, list, cls] of [['Featured', 'today\'s highlights', featured, 'featured'], ['Daily', 'cosmetics and emotes', daily, 'daily']]) {
    if (!list.length) continue;
    const sec = document.createElement('div');
    sec.className = `shop-section ${cls}`;
    sec.innerHTML = `<h4>${label} <small>${note}</small></h4><div class="shop-grid"></div>`;
    for (const [type, item] of list) $('.shop-grid', sec).append(shopCard(type, item, balance, n++, cls === 'featured' ? 'featured' : 'tagged'));
    root.append(sec);
  }
  clearInterval(shopTimer);
  shopTimer = setInterval(tickShopTimer, 15000);
  tickShopTimer();
  // the players whose capes sell best
  if (window.R) R.capeRanking(root);
}

function renderShop() {
  if (!state.catalog) return;
  $('#plus-badge').src = state.catalog.badgePlus;
  if (window.DiscordLink) DiscordLink.render();
  const u = user();
  const balance = u ? u.points : 0;
  if (u && u.shop && !state.shopAll) {
    const root = $('#shop-sections');
    root.innerHTML = '';
    renderDailyShop(root, u, balance);
    return;
  }
  // "View all" (or no daily shop: offline edition, not signed in): every cosmetic to look at; with a daily shop only
  // today's items can be bought or gifted
  const forSale = (type, item) => !(u && u.shop) || ((u.shop[TYPE_KEY[type]] || []).includes(item.id));
  const html = document.createDocumentFragment();
  if (u && u.shop) {
    const head = document.createElement('div');
    head.className = 'shop-rotation';
    head.innerHTML = `<div><h3>All cosmetics</h3><p>Look at everything – only what is in today's Item Shop can be bought or gifted.</p></div>
      <button class="btn btn-accent shop-viewall" id="shop-back"><svg viewBox="0 0 24 24"><path d="M15 6l-6 6 6 6"/></svg>Today's shop</button>`;
    $('#shop-back', head).addEventListener('click', () => { state.shopAll = false; renderShop(); $('#shop-scroll').scrollTop = 0; });
    html.append(head);
  }
  let n = 0;
  // ULTRA items first, then mythic (animated) ones, then everything else by type
  const all = SHOP_SECTIONS.flatMap(([type]) => (state.catalog[type] || []).filter((i) => !i.variantOf && !i.apex).map((item) => [type, item]));
  const ultra = all.filter(([, i]) => i.rarity === 'ultra');
  const mythic = all.filter(([, i]) => i.rarity === 'mythic');
  const sections = [['Ultra', 'the rarest of all', ultra, 'ultra'], ['Mythic', 'animated textures', mythic],
    ...SHOP_SECTIONS.map(([type, label, note]) => [label, note,
      (state.catalog[type] || []).filter((i) => i.rarity !== 'mythic' && i.rarity !== 'ultra' && !i.variantOf && !i.apex).map((item) => [type, item])])];
  for (const [label, note, entries, kind] of sections) {
    if (!entries.length) continue;
    const sec = document.createElement('div');
    sec.className = 'shop-section' + (kind ? ` ${kind}` : '');
    sec.innerHTML = `<h4>${label}${note ? ` <small>${note}</small>` : ''}</h4><div class="shop-grid"></div>`;
    const grid = $('.shop-grid', sec);
    for (const [type, item] of entries) {
      const card = document.createElement('div');
      card.className = 'shop-item';
      card.style.setProperty('--c', item.accent);
      card.style.animationDelay = `${Math.min(n++, 16) * 25}ms`;
      rarityBg(card, item, type);
      card.append(cosmeticCanvas(item, type));
      let btn;
      const sale = forSale(type, item);
      if (owns(type, item)) btn = `<button class="btn owned">${CHECK} Owned</button>`;
      else if (item.discord) btn = '<button class="btn discord-only" data-discord>Link Discord</button>';
      else if (item.rarity === 'exclusive') btn = '<button class="btn plus-only" data-plus>Slime+ only</button>';
      else if (!sale && item.limited) btn = `<button class="btn not-today" disabled title="Limited – only in the shop while ${esc(HOLIDAY_NAMES[item.seasonal] || 'its holiday')} runs">Back at ${esc(HOLIDAY_NAMES[item.seasonal] || 'its holiday')}</button>`;
      else if (!sale) btn = `<button class="btn not-today" disabled title="Not in today's Item Shop – it changes every day"><i class="coin" style="width:12px;height:12px"></i>${pts(item.price)} SP · not today</button>`;
      else btn = `<button class="btn btn-accent ${balance < item.price ? 'short' : ''}" data-buy><i class="coin" style="width:12px;height:12px"></i>${pts(item.price)} SP</button>`;
      // anything with a price can be gifted – even what you already own (with a daily shop: only today's items)
      const gift = item.price > 0 && item.rarity !== 'exclusive' && sale ? `<button class="btn btn-ghost gift-btn" data-gift title="Gift it">${GIFT_ICON}</button>` : '';
      card.insertAdjacentHTML('beforeend', `<b>${esc(item.name)}</b>${item.by ? `<small class="by">by ${esc(item.by)}${item.communityPick ? ' · ⭐ Community Pick' : ''}</small>` : ''}<span class="rarity ${item.rarity}">${item.rarity}</span>${limitedTag(item)}<div class="shop-btns">${btn}${gift}</div>`);
      if (sale && u && u.shop) card.classList.add('today');
      if (item.limited) card.classList.add('limited');
      const b = $('[data-buy]', card);
      if (b) b.addEventListener('click', () => openBuy(type, item));
      const g = $('[data-gift]', card);
      if (g) g.addEventListener('click', () => openBuy(type, item, true));
      const p = $('[data-plus]', card);
      if (p) p.addEventListener('click', () => openBuy('plus'));
      const dl = $('[data-discord]', card);
      if (dl) dl.addEventListener('click', () => window.DiscordLink && DiscordLink.open());
      if (window.R) R.wishHeart(card, type, item);
      tryOnButton(card, type, item, b ? () => openBuy(type, item) : null);
      grid.append(card);
    }
    html.append(sec);
  }
  const root = $('#shop-sections');
  root.innerHTML = '';
  root.append(html);
  // the bundles under the header (all of them; with a daily shop only today's can be bought)
  const bundles = renderBundles(balance, null, u && u.shop ? u.shop.bundle || [] : null);
  if (u && u.shop) root.firstChild.after(bundles); else root.prepend(bundles);
}

// ===================================================================== bundles
const bundleItems = (b) => b.items.map(({ type, id }) => [type, (state.catalog[type] || []).find((x) => x.id === id)]).filter(([, i]) => i);
/** Same rule as the server: 25 % off the items you don't own yet, rounded to 50 SP. */
function bundlePrice(b) {
  const missing = bundleItems(b).filter(([type, i]) => !owns(type, i));
  const full = missing.reduce((s, [, i]) => s + (i.price || 0), 0);
  return { missing, full, price: Math.round((full * (1 - (state.catalog.bundleDiscount ?? 0.25)) * (1 - saleOff('bundleSale'))) / 50) * 50 };
}

/** Bundles: `only` the ones listed (today's), or all of them; `today` (with all): only those can be bought. */
function renderBundles(balance, only, today, holiday = false) {
  const sec = document.createElement('div');
  sec.className = 'shop-section bundles';
  sec.innerHTML = `<h4>${holiday ? 'Limited bundle' : only ? 'Bundle of the day' : 'Bundles'} <small>25 % off everything inside</small></h4><div class="bundle-grid"></div>`;
  const grid = $('.bundle-grid', sec);
  // bundles of a series (the second anime page: Elemental Realm, Sword Realm) stand together under its name
  const seriesGrids = new Map();
  const gridFor = (b) => {
    if (!b.series) return grid;
    if (!seriesGrids.has(b.series)) {
      const box = document.createElement('div');
      box.className = 'bundle-series';
      box.innerHTML = `<h5>${esc(b.seriesName || (state.catalog.series || {})[b.series] || b.series)} <small>series</small></h5><div class="bundle-grid"></div>`;
      sec.append(box);
      seriesGrids.set(b.series, $('.bundle-grid', box));
    }
    return seriesGrids.get(b.series);
  };
  for (const b of state.catalog.bundles || []) {
    if (only && !only.includes(b.id)) continue;
    const items = bundleItems(b), { missing, full, price } = bundlePrice(b);
    const card = document.createElement('div');
    card.className = `bundle-card ${b.rarity}${b.limited ? ' limited' : ''}`;
    card.style.setProperty('--c', b.accent);
    card.innerHTML = `<div class="bundle-head"><b>${esc(b.name)}</b><span class="rarity ${b.rarity}">${b.rarity}</span>${limitedTag(b)}${b.series ? `<span class="bundle-series-chip">${esc(b.seriesName || b.series)}</span>` : ''}<i class="bundle-off">−25%</i></div>
      <div class="bundle-items"></div><div class="bundle-foot"></div>`;
    for (const [type, item] of items) {
      const cell = document.createElement('div');
      cell.className = 'bundle-item' + (owns(type, item) ? ' owned' : '');
      cell.title = `${item.name} ${TYPE_LABEL[type]}`;
      cell.append(cosmeticCanvas(item, type));
      cell.insertAdjacentHTML('beforeend', `<small>${esc(item.name)}</small>`);
      $('.bundle-items', card).append(cell);
    }
    const foot = $('.bundle-foot', card);
    const sale = !today || today.includes(b.id);
    const giftBtn = sale ? `<button class="btn btn-ghost gift-btn" data-gift title="Gift this bundle">${GIFT_ICON}</button>` : '';
    if (!missing.length) foot.innerHTML = `<button class="btn owned">${CHECK} Owned</button>${giftBtn}`;
    else if (!sale) foot.innerHTML = `<span class="bundle-price"><s>${pts(full)} SP</s><b><i class="coin" style="width:13px;height:13px"></i>${pts(price)} SP</b></span>
        <button class="btn not-today" disabled>${b.limited ? `Back at ${esc(HOLIDAY_NAMES[b.seasonal] || 'its holiday')}` : 'Not in today\'s shop'}</button>`;
    else {
      foot.innerHTML = `<span class="bundle-price"><s>${pts(full)} SP</s><b><i class="coin" style="width:13px;height:13px"></i>${pts(price)} SP</b></span>
        <span class="bundle-btns"><button class="btn glass ${balance < price ? 'short' : ''}" data-buy>Get bundle</button>${giftBtn}</span>`;
      $('[data-buy]', foot).addEventListener('click', () => openBuy('bundle', b));
    }
    const gb = $('[data-gift]', foot);
    if (gb) gb.addEventListener('click', () => openBuy('bundle', b, true));
    tryOnButton($('.bundle-head', card), 'bundle', b, $('[data-buy]', foot) ? () => openBuy('bundle', b) : null);
    gridFor(b).append(card);
  }
  return sec;
}

// ===================================================================== emotes
// A little pictogram per emote for the shop cards: head, body, arms and legs at the emote's angles
// (degrees from hanging down, + is outwards on that side), in the emote's colour.
const EMOTE_POSES = {
  twerk: { ra: 35, la: 35, rl: 32, ll: 32, squat: 1 }, spider: { ra: 172, la: 160, rl: 4, ll: 22, flip: 1 },
  floss: { ra: 45, la: -45, rl: 8, ll: 8, shift: -3 }, dab: { ra: 135, la: -110, rl: 8, ll: 8 },
  robot: { ra: 90, la: 0, rl: 6, ll: 6 }, disco: { ra: 155, la: 25, rl: 16, ll: 16 },
  headspin: { ra: 75, la: 75, rl: 36, ll: 36, flip: 1 }, backflip: { ra: 160, la: 160, rl: 20, ll: 20, tilt: -40 },
  guitar: { ra: 40, la: -60, rl: 18, ll: 18 }, levitate: { ra: 42, la: 42, rl: 75, ll: 75, lift: 8 },
  wave: { ra: 160, la: 10, rl: 6, ll: 6 }, tpose: { ra: 90, la: 90, rl: 4, ll: 4 }, chill: { ra: 30, la: 30, rl: 82, ll: 82, squat: 1.6 },
};
// 2.18.2's funny emotes: sold in the shop like the others since 2.19 (tools/add-fun-emotes.js)
const FUN_EMOTES = ['bighead', 'chair', 'pancake', 'noodle', 'headpop', 'helicopter'];
function emoteIcon(item) {
  const c = document.createElement('canvas');
  c.width = c.height = 96;
  c.className = 'emote-icon';
  const g = c.getContext('2d'), p = EMOTE_POSES[item.id] || EMOTE_POSES.tpose;
  if (item.apex || item.render) {
    // the Apex emotes (and the Shinigami one) have their own render
    const img = new Image();
    img.onload = () => { const k = Math.min(96 / img.width, 96 / img.height); g.drawImage(img, (96 - img.width * k) / 2, (96 - img.height * k) / 2, img.width * k, img.height * k); };
    img.src = `../../assets/apex/${item.id}.png`;
    return c;
  }
  if (FUN_EMOTES.includes(item.id)) {
    // the funny emotes use their in-game tile (224x126), cropped to the square around the figure
    const img = new Image();
    img.onload = () => g.drawImage(img, (img.width - img.height) / 2, 0, img.height, img.height, 0, 0, 96, 96);
    img.src = `../../assets/emotes/${item.id}.png`;
    return c;
  }
  const glow = g.createRadialGradient(48, 48, 4, 48, 48, 46);
  glow.addColorStop(0, `${item.accent}55`); glow.addColorStop(1, `${item.accent}00`);
  g.fillStyle = glow; g.fillRect(0, 0, 96, 96);
  g.save();
  g.translate(48 + (p.shift || 0), 48 - (p.lift || 0));
  if (p.flip) g.rotate(Math.PI);
  if (p.tilt) g.rotate((p.tilt * Math.PI) / 180);
  g.strokeStyle = item.accent; g.fillStyle = item.accent; g.lineCap = 'round'; g.lineJoin = 'round'; g.lineWidth = 6;
  g.shadowColor = item.accent; g.shadowBlur = 10;
  const drop = (p.squat || 0) * 6, neck = [0, -14 + drop], hip = [0, 8 + drop];
  const limb = (from, deg, len, side) => {
    const a = (deg * Math.PI) / 180;
    g.beginPath(); g.moveTo(...from); g.lineTo(from[0] + Math.sin(a) * len * side, from[1] + Math.cos(a) * len); g.stroke();
  };
  g.beginPath(); g.arc(0, -24 + drop, 8, 0, Math.PI * 2); g.fill();
  g.beginPath(); g.moveTo(...neck); g.lineTo(...hip); g.stroke();
  limb([0, -11 + drop], p.ra, 19, -1); limb([0, -11 + drop], p.la, 19, 1); // the viewer sees the right arm on the left
  limb(hip, p.rl, 22, -1); limb(hip, p.ll, 22, 1);
  g.restore();
  return c;
}

/**
 * The emote on your own skin in the buy dialog: a port of the limb angles of the mod's Emote.java to skinview3d
 * (model angles: x the same, y and z mirrored; whole-body moves in world space mirror x and y).
 */
/**
 * A recorded emote (emoteclips.js, from the mod's apex data) on the skin: per frame the six parts' pivots and angles
 * in Minecraft model space, and the player's root from the preview page (three.js space, like skinview3d).
 */
/** How the player stood before any emote moved it (kept on the player, so the next emote starts from there too). */
function restOf(player) {
  if (!player.userData.rest) player.userData.rest = { y: player.rotation.y, px: player.position.x, py: player.position.y, pz: player.position.z };
  return player.userData.rest;
}

function clipAnimation(clip) {
  // Minecraft's rest pivots of head, body, right arm, left arm, right leg, left leg, and skinview3d's
  const MC = [[0, 0, 0], [0, 0, 0], [-5, 2, 0], [5, 2, 0], [-1.9, 12, 0], [1.9, 12, 0]];
  const SV = [[0, 0, 0], [0, -6, 0], [-5, -2, 0], [5, -2, 0], [-1.9, -12, -0.1], [1.9, -12, -0.1]];
  const qmul = (a, b) => [a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1], a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
    a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3], a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]];
  let base = null;
  return new skinview3d.FunctionAnimation((player, time) => {
    const s = player.skin;
    if (!base) base = restOf(player);
    // the recording, then a short rest standing before it starts again
    const len = clip.n / clip.fps, t = time % (len + 1.2);
    const f = Math.min(clip.n - 1, Math.floor(Math.min(t, len) * clip.fps));
    const parts = [s.head, s.body, s.rightArm, s.leftArm, s.rightLeg, s.leftLeg];
    const B = clip.bones, R = clip.root, o = f * 36;
    const resting = t > len;
    for (let i = 0; i < 6; i++) {
      const p = parts[i], k = o + i * 6;
      if (resting) { p.rotation.set(0, 0, 0); p.position.set(...SV[i]); continue; }
      const ax = B[k + 3], ay = -B[k + 4], az = -B[k + 5];
      p.rotation.set(ax, ay, az);
      const d = [B[k] - MC[i][0], -(B[k + 1] - MC[i][1]), -(B[k + 2] - MC[i][2])];
      if (i === 1) {
        // skinview's body turns about its middle, Minecraft's about the neck: move the middle with the turn
        const sz = Math.sin(az), cz = Math.cos(az), sy = Math.sin(ay), cy = Math.cos(ay), sx = Math.sin(ax), cx = Math.cos(ax);
        let x = 6 * sz, y = -6 * cz, z = 0;
        [x, z] = [x * cy + z * sy, -x * sy + z * cy];
        [y, z] = [y * cx - z * sx, y * sx + z * cx];
        p.position.set(d[0] + x, d[1] + y, d[2] + z);
      } else p.position.set(SV[i][0] + d[0], SV[i][1] + d[1], SV[i][2] + d[2]);
    }
    // the root: rotation (matrix columns → quaternion), place and size, turned with the viewer's own yaw
    const r = resting ? [1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0] : R.slice(f * 12, f * 12 + 12);
    const sxl = Math.hypot(r[0], r[1], r[2]) || 1, syl = Math.hypot(r[3], r[4], r[5]) || 1, szl = Math.hypot(r[6], r[7], r[8]) || 1;
    const m00 = r[0] / sxl, m10 = r[1] / sxl, m20 = r[2] / sxl, m01 = r[3] / syl, m11 = r[4] / syl, m21 = r[5] / syl, m02 = r[6] / szl, m12 = r[7] / szl, m22 = r[8] / szl;
    let q;
    const tr = m00 + m11 + m22;
    if (tr > 0) { const w = Math.sqrt(tr + 1) * 2; q = [(m21 - m12) / w, (m02 - m20) / w, (m10 - m01) / w, 0.25 * w]; }
    else if (m00 > m11 && m00 > m22) { const w = Math.sqrt(1 + m00 - m11 - m22) * 2; q = [0.25 * w, (m01 + m10) / w, (m02 + m20) / w, (m21 - m12) / w]; }
    else if (m11 > m22) { const w = Math.sqrt(1 + m11 - m00 - m22) * 2; q = [(m01 + m10) / w, 0.25 * w, (m12 + m21) / w, (m02 - m20) / w]; }
    else { const w = Math.sqrt(1 + m22 - m00 - m11) * 2; q = [(m02 + m20) / w, (m12 + m21) / w, 0.25 * w, (m10 - m01) / w]; }
    const yaw = [0, Math.sin(base.y / 2), 0, Math.cos(base.y / 2)];
    player.quaternion.set(...qmul(yaw, q));
    const cyw = Math.cos(base.y), syw = Math.sin(base.y);
    player.position.set(base.px + r[9] * cyw + r[11] * syw, base.py + r[10], base.pz - r[9] * syw + r[11] * cyw);
    player.scale.set(sxl, syl, szl);
  });
}

function emoteAnimation(id) {
  const clip = window.EMOTE_CLIPS && window.EMOTE_CLIPS[id];
  if (clip) return clipAnimation(clip);
  const PI = Math.PI, HALF = PI / 2, wave = (hz, t) => Math.sin(2 * PI * hz * t);
  const ease = (x) => { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); };
  const back = (x) => { x = Math.max(0, Math.min(1, x)); return 1 + 2.70158 * (x - 1) ** 3 + 1.70158 * (x - 1) ** 2; };
  const spring = (t, from) => (t <= 0 ? from : 1 + (from - 1) * Math.exp(-t * 5.5) * Math.cos(t * 17));
  const LOOP = { bighead: 7, chair: 4, pancake: 4.6, headpop: 4.2, helicopter: 6.4 };
  let base = null;
  return new skinview3d.FunctionAnimation((player, time) => {
    const s = player.skin;
    if (!base) base = restOf(player);
    const set = (part, x = 0, y = 0, z = 0) => part.rotation.set(x, -y, -z);
    s.body.position.set(0, -6, 0); s.rightLeg.position.set(-1.9, -12, -0.1); s.leftLeg.position.set(1.9, -12, -0.1);
    for (const part of [s.head, s.body, s.rightArm, s.leftArm, s.rightLeg, s.leftLeg]) part.rotation.set(0, 0, 0);
    player.rotation.set(0, base.y, 0);
    player.position.set(base.px, base.py, base.pz);
    player.scale.set(1, 1, 1);
    // a pause between loops for the emotes that end
    const t = id === 'dab' || id === 'wave' ? time % 3 : id === 'backflip' ? time % 2.4 : LOOP[id] ? time % LOOP[id] : time % 8;
    s.head.scale.set(1, 1, 1); s.rightArm.scale.set(1, 1, 1); s.leftArm.scale.set(1, 1, 1);
    s.head.position.set(0, 0, 0); s.rightArm.position.set(-5, -2, 0); s.leftArm.position.set(5, -2, 0);
    switch (id) {
      // the funny emotes (Emote.java / FunFx.java)
      case 'bighead': {
        let sc = 1;
        for (let i = 0; i < 3; i++) sc += 0.55 * back((t - 0.3 - i * 0.65) / 0.35);
        if (t > 2.2) sc += 0.12 * Math.sin((t - 2.2) * 7);
        if (t > 4.8) sc = spring(t - 4.8, 0.55);
        const pump = t < 2.2 ? 0.5 + 0.5 * Math.sin(t * 9) : 0, hold = ease(t / 0.25) * (1 - ease((t - 2.2) / 0.3));
        set(s.rightArm, (-2.3 - 0.35 * pump) * hold, -0.4 * hold, 0.5 * hold); set(s.leftArm, (-2.3 - 0.35 * pump) * hold, 0.4 * hold, -0.5 * hold);
        if (t > 2.2 && t < 4.8) { const wob = wave(1.6, t); set(s.rightArm, 0, 0, 0.5 + wob * 0.3); set(s.leftArm, 0, 0, -0.5 + wob * 0.3); set(s.head, 0, 0, wob * 0.35); }
        sc = 1 + (sc - 1) * 0.6; // a bit smaller than in-game, so the head stays in the frame
        s.head.scale.set(sc, sc, sc);
        break;
      }
      case 'chair': {
        // tucked in, sitting (the game turns you into a chair – the preview only shows the sitting)
        const c = ease((t - 0.12) / 0.28);
        set(s.rightLeg, -1.5 * c); set(s.leftLeg, -1.5 * c); set(s.rightArm, -1.5 * c); set(s.leftArm, -1.5 * c);
        player.position.y = base.py - 6 * c;
        break;
      }
      case 'pancake': {
        const HIT = 0.55, LIFT = 2.4;
        if (t < HIT) { const up = ease(t / 0.3); set(s.head, -0.7 * up); set(s.rightArm, -2.6 * up, 0, 0.3 * up); set(s.leftArm, -2.6 * up, 0, -0.3 * up); }
        else if (t < LIFT) { const tw = wave(7, t) * 0.12; set(s.rightArm, 0, 0, 1.45 + tw); set(s.leftArm, 0, 0, -1.45 - tw); set(s.rightLeg, 0, 0, 0.5 - tw); set(s.leftLeg, 0, 0, -0.5 + tw); }
        else { const sh = (1 - ease((t - LIFT) / 1.1)) * wave(4.5, t); set(s.head, 0, sh * 0.6); set(s.rightArm, 0, 0, 0.3 + sh * 0.3); set(s.leftArm, 0, 0, -0.3 + sh * 0.3); }
        const y = t < HIT ? 1 : t < LIFT ? 1 + (0.16 - 1) * ease((t - HIT) / 0.05) : spring(t - LIFT, 0.16), xz = 1 + (1 / Math.sqrt(Math.max(0.05, y)) - 1) * 0.75;
        player.scale.set(xz, y, xz);
        player.position.y = base.py - 16 * (1 - y);
        break;
      }
      case 'noodle': {
        const a1 = Math.sin(t * 5.1), a2 = Math.sin(t * 3.7 + 1.3), a3 = Math.sin(t * 4.3 + 2.1), a4 = Math.sin(t * 6.2 + 0.4), on = ease(t / 0.6);
        set(s.rightArm, (a1 * 1.1 - 0.8) * on, a3 * 0.4 * on, (1.4 + a2) * on); set(s.leftArm, (a3 * 1.1 - 0.8) * on, a1 * 0.4 * on, (-1.4 + a4) * on);
        const len = 1 + (1.9 + 0.35 * Math.sin(t * 2.3)) * on;
        s.rightArm.scale.set(1, len, 1); s.leftArm.scale.set(1, len, 1);
        s.rightArm.position.y = -2 - 4 * (len - 1); s.leftArm.position.y = -2 - 4 * (len - 1);
        set(s.head, a2 * 0.25 * on, a1 * 0.3 * on, a4 * 0.2 * on); set(s.rightLeg, 0, 0, 0.12 + wave(2.5, t) * 0.06); set(s.leftLeg, 0, 0, -0.12 + wave(2.5, t) * 0.06);
        player.rotation.z = wave(1.3, t) * 0.12; player.position.y = base.py + Math.abs(wave(1.25, t)) * 1;
        break;
      }
      case 'headpop': {
        const x = (t - 0.15) / 1.45, up = x > 0 && x < 1 ? 4 * x * (1 - x) * 2.6 : 0;
        s.head.position.y = up * 16;
        if (up > 0) set(s.head, (t - 0.15) * 9, (t - 0.15) * 13);
        const grope = t > 0.2 && t < 1.6 ? 1 : 0, g1 = wave(3.1, t), g2 = wave(2.7, t + 0.4);
        set(s.rightArm, (-2.6 + g1 * 0.5) * grope, 0, (0.3 + g2 * 0.3) * grope); set(s.leftArm, (-2.6 + g2 * 0.5) * grope, 0, (-0.3 + g1 * 0.3) * grope);
        if (t > 1.6 && t < 2.4) set(s.head, 0, wave(5, t) * 0.5 * (1 - ease((t - 1.6) / 0.8)));
        break;
      }
      case 'helicopter': {
        const air = ease((t - 1.3) / 1.3) * (1 - ease((t - 4.5) / 0.45));
        set(s.rightArm, 0, 0, HALF * ease(t / 0.4)); set(s.leftArm, 0, 0, -HALF * ease(t / 0.4));
        set(s.rightLeg, -0.25 * air + wave(3, t) * 0.15 * air, 0, 0.1 * air); set(s.leftLeg, -0.25 * air - wave(3, t) * 0.15 * air, 0, -0.1 * air); set(s.head, 0.15 * air);
        let spin = Math.min(t, 2) ** 2 * 2.6;
        if (t > 2) spin += (Math.min(t, 4.4) - 2) * 10.4;
        if (t > 4.4) { const d = Math.min(t, 5.4) - 4.4; spin += 10.4 * d - 5.2 * d * d; }
        player.rotation.y = base.y + spin;
        player.rotation.z = wave(1.1, t) * 0.08 * air;
        // in-game it lifts 1.6 blocks; the preview stays in the frame
        player.position.y = base.py + (air * 0.35 + wave(0.9, t) * 0.05 * air) * 16;
        break;
      }
      // the four Apex Pass emotes
      case 'blossomswing': {
        const sw = wave(0.45, t);
        set(s.rightArm, -2.75, 0, 0.12); set(s.leftArm, -2.75, 0, -0.12);
        set(s.rightLeg, -1.45 - sw * 0.25, 0, 0.05); set(s.leftLeg, -1.45 - sw * 0.25, 0, -0.05); set(s.head, -sw * 0.2);
        player.rotation.x = sw * 0.45; player.position.y = base.py + 4 + Math.abs(sw) * 3;
        break;
      }
      case 'armrepair': {
        const k = t % 10.2, zip = (k > 0.9 && k < 1.3) || (k > 7.1 && k < 7.5), buzz = zip ? wave(30, t) * 0.06 : wave(3, t) * 0.08;
        set(s.leftArm, -1.45, 0.35, -0.1); set(s.rightArm, -1.2 + buzz, -0.5, 0.25); set(s.head, 0.45, -0.25);
        player.rotation.z = zip ? wave(20, t) * 0.02 : 0;
        break;
      }
      case 'aciddrink': {
        const k = t % 5.2, lift = ease(k / 0.5) * (1 - ease((k - 3.6) / 0.4)), shake = k > 4.2 ? wave(14, t) * 0.25 * (1 - ease((k - 4.6) / 0.6)) : 0;
        set(s.rightArm, -2.55 * lift, 0.35 * lift, -0.2 * lift); set(s.head, -0.55 * lift + shake * 0.4, shake);
        set(s.leftArm, shake * 1.5, 0, -0.3 - Math.abs(shake)); player.rotation.z = shake * 0.3;
        break;
      }
      case 'demonform': {
        const k = t % 6.5, grow = ease((k - 1.2) / 1.6), roar = k > 3 && k < 4.6 ? 1 : 0;
        set(s.rightArm, -0.6 * grow - roar * 0.9, 0, 0.9 * grow); set(s.leftArm, -0.6 * grow - roar * 0.9, 0, -0.9 * grow);
        set(s.rightLeg, 0, 0, 0.18 * grow); set(s.leftLeg, 0, 0, -0.18 * grow); set(s.head, (0.35 - roar * 0.8) * grow);
        player.rotation.x = 0.25 * grow * (1 - roar); player.rotation.z = roar * wave(18, t) * 0.03;
        const sc = 1 + 0.25 * grow; player.scale.set(sc, sc, sc);
        break;
      }
      case 'twerk': {
        const side = wave(1.5, t), bounce = wave(3, t + 1 / 12);
        player.rotation.x = 0.55 + bounce * 0.08; player.rotation.z = -side * 0.1; player.position.y = base.py - 3 + bounce * 0.6;
        set(s.rightLeg, -1.0, 0, 0.12); set(s.leftLeg, -1.0, 0, -0.12);
        set(s.rightArm, -0.9, 0, 0.1); set(s.leftArm, -0.9, 0, -0.1); set(s.head, -0.5);
        break;
      }
      case 'spider': {
        const h = ease((t - 0.5) / 0.6), reach = ease(t / 0.2) * (1 - h), sway = wave(0.21, t) * 0.08;
        set(s.rightArm, -PI * reach - PI * h + sway, 0, 0.12 * (reach + h)); set(s.leftArm, -PI * h - sway, 0, -0.16 * h);
        set(s.leftLeg, 0.42 * h, 0, -0.03 * h); set(s.head, -0.5 * reach + 0.35 * h);
        player.rotation.x = -PI * h; player.position.y = base.py + h * 20;
        break;
      }
      case 'floss': {
        const sw = Math.tanh(1.7 * wave(64 / 60, t)) / Math.tanh(1.7);
        for (const [arm, z] of [[s.rightArm, 0.44 * Math.tanh(6 * (sw - 0.45))], [s.leftArm, 0.44 * Math.tanh(6 * (-sw - 0.45))]]) {
          const len = Math.hypot(sw * 0.8, 0.6, z);
          set(arm, Math.asin(z / len), 0, Math.atan2(sw * 0.8, 0.6));
        }
        player.position.x = base.px - sw * 1.4; player.rotation.y = base.y - sw * 0.11; player.rotation.z = -sw * 0.075;
        break;
      }
      case 'dab': {
        const d = ease(t / 0.14);
        set(s.rightArm, -0.55 * d, 0, 2.15 * d); set(s.leftArm, -1.75 * d, 0.2 * d, 1.0 * d); set(s.head, 0.55 * d, 0.72 * d);
        break;
      }
      case 'robot': {
        const beat = Math.floor(t / 0.469) % 6, arms = [[-HALF, 0], [0, -HALF], [-HALF, -HALF], [-PI + 0.2, 0], [0, -PI + 0.2], [-HALF, -1]];
        set(s.rightArm, arms[beat][0]); set(s.leftArm, arms[beat][1]); set(s.head, 0, ((beat % 3) - 1) * 0.7);
        set(s.rightLeg, 0, 0, 0.05); set(s.leftLeg, 0, 0, -0.05);
        break;
      }
      case 'disco': {
        const bar = Math.abs(((t / 0.984) % 2) - 1), point = ease(bar * 1.4 - 0.2);
        set(s.rightArm, -0.5, 0, 0.4 + point * 2.3); set(s.leftArm, -0.4 - wave(2.03, t) * 0.2, 0, -0.5);
        set(s.rightLeg, 0, 0, 0.14 + wave(1.02, t) * 0.08); set(s.leftLeg, 0, 0, -0.14 + wave(1.02, t) * 0.08);
        set(s.head, wave(2.03, t) * 0.12, 0, 0.14 - point * 0.28); player.rotation.z = wave(1.02, t) * 0.09;
        break;
      }
      case 'headspin': {
        const inn = ease(t / 0.6), spin = t < 0.6 ? 0 : Math.min((t - 0.6) * (t - 0.6) * 2.2, 17.9) + Math.max(0, t - 3.45) * 12.57;
        set(s.rightArm, 0, 0, 1.3 * inn); set(s.leftArm, 0, 0, -1.3 * inn); set(s.rightLeg, 0, 0, 0.62 * inn); set(s.leftLeg, 0, 0, -0.62 * inn);
        player.rotation.x = -PI * inn; player.rotation.y = base.y - spin; player.position.y = base.py + inn * 12;
        break;
      }
      case 'backflip': {
        const air = ease((t - 0.2) / 0.2) * (1 - ease((t - 1.15) / 0.2)), x = Math.max(0, Math.min(1, (t - 0.24) / 1.02));
        set(s.rightArm, -PI * 0.9 * air, 0, 0.2 * air); set(s.leftArm, -PI * 0.9 * air, 0, -0.2 * air);
        set(s.rightLeg, -0.75 * air); set(s.leftLeg, -0.75 * air);
        player.position.y = base.py + 4 * x * (1 - x) * 1.5 * 16; player.rotation.x = -2 * PI * ease(x);
        break;
      }
      case 'guitar': {
        const strum = wave(5, t);
        set(s.rightArm, -0.72 + strum * 0.34, 0.2, -0.34); set(s.leftArm, -1.25, 0.25, -0.32);
        set(s.head, 0.25 + wave(2.5, t) * 0.38); set(s.rightLeg, 0, 0, 0.26); set(s.leftLeg, 0, 0, -0.26);
        player.rotation.x = -(0.16 + wave(2.5, t) * 0.04);
        break;
      }
      case 'levitate': {
        const inn = ease(t / 0.9);
        set(s.rightLeg, -1.4 * inn, 0.55 * inn, 0.05 * inn); set(s.leftLeg, -1.4 * inn, -0.55 * inn, -0.05 * inn);
        set(s.rightArm, -0.82 * inn, 0, 0.32 * inn); set(s.leftArm, -0.82 * inn, 0, -0.32 * inn); set(s.head, 0.12 * inn);
        player.position.y = base.py + (inn * 0.75 + wave(0.4, t) * 0.07) * 16;
        break;
      }
      case 'wave': {
        const up = ease(t / 0.2) * (1 - ease((t - 2.4) / 0.2));
        set(s.rightArm, 0, 0, up * (2.55 + wave(2.4, t) * 0.34)); set(s.head, 0, 0, up * 0.08);
        break;
      }
      case 'chill': {
        const sit = ease(t / 0.8), beat = (t * 80) / 60;
        set(s.rightLeg, -1.29 * sit, 0.08 * sit); set(s.leftLeg, -1.12 * sit, -0.1 * sit);
        set(s.rightArm, 0.75 * sit, 0, 0.25 * sit); set(s.leftArm, 0.75 * sit, 0, -0.25 * sit);
        set(s.head, (0.14 * Math.abs(Math.sin(beat * PI)) - 0.1) * sit, 0.15 * Math.sin(beat * HALF) * sit);
        player.position.y = base.py - 10.6 * sit; player.rotation.x = -0.28 * sit;
        break;
      }
      default: // tpose
        set(s.rightArm, 0, 0, HALF); set(s.leftArm, 0, 0, -HALF);
    }
  });
}

/** Puts the buy dialog's viewer back to standing idle (after an emote preview). */
function resetBuyPose() {
  if (!buyViewer || !buyViewer.emoting) return;
  const p = buyViewer.playerObject;
  buyViewer.animation = new skinview3d.IdleAnimation();
  for (const part of [p.skin.head, p.skin.body, p.skin.rightArm, p.skin.leftArm, p.skin.rightLeg, p.skin.leftLeg]) part.rotation.set(0, 0, 0);
  p.rotation.set(0, buyViewer.emoting.y, 0);
  p.position.set(buyViewer.emoting.px, buyViewer.emoting.py, p.position.z);
  buyViewer.emoting = null;
}

function buyEmotePreview(item) {
  const wrap = buySkinPreview('capes', { image: null }); // the bare skin: no cape, nothing else dressed
  const p = buyViewer.playerObject;
  buyViewer.emoting = { y: p.rotation.y, py: p.position.y, px: p.position.x };
  buyViewer.animation = emoteAnimation(item.id);
  return wrap;
}

let pending = null; // { type, item } being bought

// The buy dialog shows the item on your own 3D skin (one viewer, reused for every item).
let buyViewer = null, buyWrap = null, buyCapeAnim = null;
function buySkinPreview(type, item) {
  if (!buyWrap) {
    buyWrap = document.createElement('div');
    buyWrap.className = 'buy-skin';
    buyWrap.append(document.createElement('canvas'));
  }
  $('#buy-preview').append(buyWrap);
  floatTag(buyWrap, null);
  if (!buyViewer) buyViewer = makeViewer($('canvas', buyWrap), { zoom: 0.6, speed: 0.9, rotation: Math.PI * 0.85 });
  resetBuyPose();
  if (state.skin) buyViewer.loadSkin(state.skin, { model: state.profile && state.profile.slim ? 'slim' : 'default' });
  clearInterval(buyCapeAnim);
  buyViewer.loadCape(type === 'capes' ? item.image : null);
  if (type === 'capes' && item.images) {
    Promise.all(item.images.map(loadImage)).then((frames) => {
      if (!pending) return; // (in a bundle the pending item is the bundle, not the cape)
      const ms = item.frameMs || FRAME_MS;
      buyCapeAnim = setInterval(() => buyViewer.loadCape(frames[Math.floor(Date.now() / ms) % frames.length]), ms);
    });
  }
  window.dress(buyViewer, type, item, { left: state.settings.cosmetics.companionLeft === true });
  return buyWrap;
}

/** The bundle on your 3D skin: the cape, plus every other item of it at once. */
function buyBundlePreview(b) {
  buySkinPreview('capes', bundleItems(b).find(([t]) => t === 'capes')?.[1] || { image: null });
  window.dress(buyViewer, 'bundle', bundleItems(b), { left: state.settings.cosmetics.companionLeft === true });
  return buyWrap;
}

// ===================================================================== shop: try it on
// An eye button on every shop card and bundle: the item (or the whole bundle) on your own 3D skin, before you buy.
const EYE_ICON = '<svg viewBox="0 0 24 24"><path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg>';
let tryViewer = null, tryWrap = null, tryModal = null, tryCapeAnim = null;
function tryOnButton(card, type, item, buy) {
  if (type === 'nametags' || type === 'plus') return;
  const b = document.createElement('button');
  b.className = 'try-on-btn';
  b.title = 'Preview on your skin';
  b.innerHTML = `${EYE_ICON}<span>Preview</span>`;
  b.addEventListener('click', (e) => { e.stopPropagation(); openTryOn(type, item, buy); });
  card.append(b);
}
function closeTryOn() {
  if (!tryModal) return;
  tryModal.classList.remove('open');
  clearInterval(tryCapeAnim);
  if (tryViewer) {
    tryViewer.animation = new skinview3d.IdleAnimation();
    const p = tryViewer.playerObject;
    for (const part of [p.skin.head, p.skin.body, p.skin.rightArm, p.skin.leftArm, p.skin.rightLeg, p.skin.leftLeg]) part.rotation.set(0, 0, 0);
    if (tryViewer.base) { p.rotation.set(0, tryViewer.base.y, 0); p.position.set(tryViewer.base.px, tryViewer.base.py, p.position.z); }
  }
}
function openTryOn(type, item, buy) {
  if (!tryModal) {
    tryModal = document.createElement('div');
    tryModal.className = 'modal try-modal';
    tryModal.innerHTML = `<div class="modal-card try-card">
        <button class="icon-btn try-x" title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>
        <span class="rarity try-rarity"></span><h3 class="try-title"></h3>
        <div class="try-stage"><div class="try-skin"><canvas></canvas></div></div>
        <p class="try-note">Most cosmetics look better in-game – our preview is sadly not that good.</p>
        <p class="try-hint">Drag to turn your skin around.</p>
        <div class="try-btns"><button class="btn btn-ghost try-close">Close</button><button class="btn btn-accent try-buy">Buy</button></div>
      </div>`;
    document.body.append(tryModal);
    tryWrap = $('.try-skin', tryModal);
    tryModal.addEventListener('mousedown', (e) => e.target === tryModal && closeTryOn());
    $('.try-x', tryModal).addEventListener('click', closeTryOn);
    $('.try-close', tryModal).addEventListener('click', closeTryOn);
    document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && tryModal.classList.contains('open')) closeTryOn(); });
  }
  tryModal.classList.add('open');
  tryModal.style.setProperty('--c', item.accent || 'var(--accent)');
  const bundle = type === 'bundle';
  $('.try-rarity', tryModal).className = `rarity try-rarity ${item.rarity}`;
  $('.try-rarity', tryModal).textContent = bundle ? `${item.rarity} bundle` : item.rarity;
  $('.try-title', tryModal).textContent = bundle ? item.name : `${item.name} ${TYPE_LABEL[type] || ''}`;
  const buyBtn = $('.try-buy', tryModal);
  buyBtn.classList.toggle('hidden', !buy);
  buyBtn.onclick = () => { closeTryOn(); buy(); };
  // the viewer exists once the modal is visible, so it gets its real size
  requestAnimationFrame(() => {
    if (!tryViewer) {
      tryViewer = makeViewer($('canvas', tryWrap), { zoom: 0.62, speed: 0.9, rotation: Math.PI * 0.85 });
      const p = tryViewer.playerObject;
      tryViewer.base = { y: p.rotation.y, px: p.position.x, py: p.position.y };
    }
    closeTryOn(); tryModal.classList.add('open');
    if (state.skin) tryViewer.loadSkin(state.skin, { model: state.profile && state.profile.slim ? 'slim' : 'default' });
    const left = { left: state.settings.cosmetics.companionLeft === true };
    const items = bundle ? bundleItems(item) : [[type, item]];
    const cape = items.find(([t]) => t === 'capes');
    tryViewer.loadCape(cape ? cape[1].image : null);
    if (cape && cape[1].images) {
      Promise.all(cape[1].images.map(loadImage)).then((frames) => {
        const ms = cape[1].frameMs || FRAME_MS;
        clearInterval(tryCapeAnim);
        tryCapeAnim = setInterval(() => tryViewer.loadCape(frames[Math.floor(Date.now() / ms) % frames.length]), ms);
      });
    }
    const rest = items.filter(([t]) => t !== 'emotes' && t !== 'nametags');
    if (bundle) window.dress(tryViewer, 'bundle', rest, left);
    else window.dress(tryViewer, rest.length ? type : null, rest.length ? item : null, left);
    const emote = items.find(([t]) => t === 'emotes');
    if (emote && !bundle) tryViewer.animation = emoteAnimation(emote[1].id);
  });
}

const serverType = (type) => (type === 'plus' || type === 'bundle' ? type : TYPE_KEY[type]);
/** What a gift costs before the receiver is known: the full price (a bundle as if they own none of it). */
function listPrice(type, item) {
  if (type === 'plus') return user() ? user().plusPrice : state.catalog.plusPrice;
  if (type !== 'bundle') return item.price;
  const full = bundleItems(item).reduce((s, [, i]) => s + (i.price || 0), 0);
  return Math.round((full * (1 - (state.catalog.bundleDiscount ?? 0.25))) / 50) * 50;
}

function openBuy(type, item, gift = false) {
  const u = user();
  const plus = type === 'plus', bundle = type === 'bundle';
  const price = plus ? (u ? u.plusPrice : state.catalog.plusPrice) : bundle ? bundlePrice(item).price : salePrice(item.price);
  if (!plus && item.discord) return window.DiscordLink && DiscordLink.open(); // 2.39: linking Discord, not buying
  if (!plus && item.rarity === 'exclusive') return openBuy('plus', undefined, gift);
  // 2.26.7: Slime+ for yourself has its own window
  if (plus && !gift && window.PlusUI && !isPlus()) return window.PlusUI.openBuy();
  // a Lucky Wheel coupon (the best one) is used by default for one item or bundle
  const cps = !plus && u && u.coupons ? [...u.coupons].sort((a, b) => b.pct - a.pct) : [];
  pending = { type, item, price, gift: false, coupon: cps[0] || null };
  const prev = $('#buy-preview');
  prev.innerHTML = '';
  prev.style.setProperty('--c', plus ? '#FFC94D' : item.accent);
  if (plus) {
    const img = document.createElement('img');
    img.src = state.catalog.badgePlus;
    prev.append(img);
  } else {
    prev.append(bundle ? buyBundlePreview(item) : type === 'emotes' ? buyEmotePreview(item) : buySkinPreview(type, item));
    if (type === 'nametags') floatTag(buyWrap, item); // the nametag above your own skin
  }
  $('#buy-note').classList.toggle('hidden', plus || type === 'nametags');
  $('#buy-rarity').className = `rarity ${plus ? 'exclusive' : item.rarity}`;
  $('#buy-rarity').textContent = plus ? 'Rank' : bundle ? `${item.rarity} bundle` : item.rarity;
  $('#buy-title').textContent = plus ? 'Slime+' : bundle ? item.name : `${item.name} ${TYPE_LABEL[type]}`;
  $('#buy-desc').textContent = plus
    ? 'Golden badge, the Slime+ cape, shield & bandana, custom nametags, your song on your nametag, 2× Slimepoints, 35 % off Apex and more profile card options.'
    : bundle
      ? `${bundleItems(item).map(([t, i]) => i.name + ' ' + TYPE_LABEL[t]).join(', ')} – 25 % off${bundlePrice(item).missing.length < item.items.length ? ' (you only pay for what you don\'t own yet)' : ''}.`
      : type === 'emotes'
        ? 'Yours forever – play it in-game from the emote wheel, and every Slime Client player sees it.'
        : type === 'nametags'
          ? `Yours forever – every Slime Client player sees it above your head and in chat${item.themed === false ? '' : ', in the colour of your client theme'}.`
          : 'Yours forever — and everyone using Slime Client sees it in-game.';
  $('#gift-name').value = '';
  $('#gift-note').value = '';
  setGiftMode(gift);
  $('#buy-modal').classList.add('open');
  if (gift) setTimeout(() => $('#gift-name').focus(), 60);
}

/** Buy for yourself, or – with the gift button – for another player, paid from your Slimepoints. */
function setGiftMode(on) {
  if (!pending) return;
  pending.gift = on;
  pending.quote = null;
  $('#gift-to').classList.toggle('hidden', !on);
  $('#gift-note-row').classList.toggle('hidden', !on);
  $('#buy-gift').classList.toggle('active', on);
  $('#buy-gift').title = on ? 'Buy it for yourself instead' : 'Gift it to another player';
  $('#buy-modal .buy-card').classList.toggle('gifting', on);
  if (on) quoteGift();
  updateBuyTotals();
}

function updateBuyTotals() {
  const u = user();
  const { type, item, gift, quote } = pending;
  const plus = type === 'plus';
  const balance = u ? u.points : 0;
  const name = $('#gift-name').value.trim();
  const price = gift ? (quote && quote.ok ? quote.price : listPrice(type, item)) : couponPrice(pending.price, pending.coupon);
  renderBuyCoupon();
  $('#buy-balance').textContent = `${pts(balance)} SP`;
  $('#buy-after-label').textContent = gift ? 'After gift' : 'After purchase';
  const online = state.account && state.account.online;
  const owned = !gift && (plus ? isPlus() : type === 'bundle' ? !bundlePrice(item).missing.length : owns(type, item));
  // something you already own costs nothing more: no negative "after purchase"
  $('#buy-after').textContent = `${pts(owned ? balance : balance - price)} SP`;
  const short = !owned && balance < price;
  $('.buy-balance.after').classList.toggle('short', short);
  const confirm = $('#buy-confirm');
  confirm.className = `btn ${plus ? 'btn-gold' : 'glass'}`;
  let label;
  if (!online) label = 'Server offline';
  else if (owned) label = 'Already yours';
  else if (gift && !name) label = 'Enter a player name';
  else if (gift && quote && quote.name === name && !quote.ok) label = quote.error;
  else if (gift && (!quote || quote.name !== name)) label = 'Checking player…';
  else if (short) label = `Need ${pts(price - balance)} more SP`;
  else label = gift ? 'Send gift' : `Buy for ${pts(price)} SP`; // (the price is right above)
  confirm.disabled = !online || owned || short || (gift && !(quote && quote.ok && quote.name === name));
  $('#buy-label').textContent = label;
}

/** Same rounding as the server: the coupon's % off, to 5 SP. */
const couponPrice = (price, c) => (c ? Math.max(0, Math.round((price * (1 - c.pct / 100)) / 5) * 5) : price);
/** The Lucky Wheel coupons in the buy window: click one to use it, click again to keep it for later. */
function renderBuyCoupon() {
  const box = $('#buy-coupon');
  const u = user();
  const list = pending && !pending.gift && pending.type !== 'plus' && u && u.coupons ? [...u.coupons].sort((a, b) => b.pct - a.pct) : [];
  box.classList.toggle('hidden', !list.length);
  if (!list.length) { box.innerHTML = ''; return; }
  const days = (c) => Math.max(1, Math.ceil((c.until - Date.now()) / 86400000));
  box.innerHTML = '<span>Coupon</span>' + list.map((c) => `<button class="cp${pending.coupon && pending.coupon.id === c.id ? ' on' : ''}" data-cp="${c.id}" title="From the Lucky Wheel · ${days(c)} day${days(c) > 1 ? 's' : ''} left">🎟 −${c.pct}%</button>`).join('')
    + (pending.coupon ? `<s>${pts(pending.price)} SP</s>` : '');
  for (const b of box.querySelectorAll('[data-cp]')) b.addEventListener('click', () => {
    pending.coupon = pending.coupon && pending.coupon.id === b.dataset.cp ? null : list.find((c) => c.id === b.dataset.cp);
    updateBuyTotals();
  });
}

// asks the server what the gift costs this player (and whether they can get it at all)
let quoteTimer = null;
function quoteGift() {
  clearTimeout(quoteTimer);
  quoteTimer = setTimeout(async () => {
    if (!pending || !pending.gift) return;
    const name = $('#gift-name').value.trim();
    if (!name) return updateBuyTotals();
    const p = pending;
    try {
      const r = await api.account.gift(name, serverType(p.type), p.item ? p.item.id : undefined, true);
      if (pending === p) p.quote = { name, ok: true, price: r.price, to: r.to };
    } catch (e) {
      if (pending === p) p.quote = { name, ok: false, error: cleanError(e) };
    }
    if (pending === p) updateBuyTotals();
  }, 350);
}
$('#gift-name').addEventListener('input', () => { if (pending) { pending.quote = null; updateBuyTotals(); quoteGift(); } });
$('#gift-name').addEventListener('keydown', (e) => e.key === 'Enter' && !$('#buy-confirm').disabled && $('#buy-confirm').click());
$('#buy-gift').addEventListener('click', () => {
  if (!pending) return;
  setGiftMode(!pending.gift);
  if (pending.gift) $('#gift-name').focus();
});

const closeBuy = () => { $('#buy-modal').classList.remove('open'); pending = null; clearInterval(buyCapeAnim); resetBuyPose(); };
$('#buy-cancel').addEventListener('click', closeBuy);
$('#buy-modal').addEventListener('mousedown', (e) => e.target.id === 'buy-modal' && closeBuy());
addEventListener('keydown', (e) => e.key === 'Escape' && closeBuy());

$('#buy-confirm').addEventListener('click', async () => {
  if (!pending) return;
  const btn = $('#buy-confirm');
  const { type, item } = pending;
  btn.classList.add('loading');
  if (pending.gift) {
    try {
      const note = $('#gift-note').value.trim();
      const to = $('#gift-name').value.trim();
      const r = note ? await api.account.giftNote(to, serverType(type), item ? item.id : undefined, note)
        : await api.account.gift(to, serverType(type), item ? item.id : undefined);
      state.account = r;
      closeBuy();
      celebrateGiftSent(type, item, r.to);
      renderAccount();
      bumpWallet();
    } catch (e) {
      toast(cleanError(e), 'error');
    } finally {
      btn.classList.remove('loading');
    }
    return;
  }
  try {
    state.account = await api.account.buy(type === 'plus' ? 'plus' : type === 'bundle' ? 'bundle' : TYPE_KEY[type], type === 'plus' ? undefined : item.id, pending.coupon ? pending.coupon.id : undefined);
    closeBuy();
    if (type === 'plus') {
      celebratePlus();
    } else if (type === 'bundle') {
      celebrateBundle(item);
      // wear the whole set right away
      for (const [t, i] of bundleItems(item)) if (t !== 'emotes') await selectCosmetic(t, i); // emotes are played, not worn
    } else if (type === 'emotes') {
      celebratePurchase(type, item); // emotes aren't worn – they are played in game
    } else {
      celebratePurchase(type, item);
      // nametag effects live in the "Custom Tag" tab
      state.wardrobeTab = type === 'nametags' ? 'nametag' : type;
      $('#wardrobe-tabs').setActive(state.wardrobeTab);
      await selectCosmetic(type, item); // equip right away
    }
    renderAccount();
    $('#wallet').classList.remove('bump');
    void $('#wallet').offsetWidth;
    $('#wallet').classList.add('bump');
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
});

// ===================================================================== celebrations (celebrate.js)
const bumpWallet = () => {
  $('#wallet').classList.remove('bump');
  void $('#wallet').offsetWidth;
  $('#wallet').classList.add('bump');
};

function celebrateDaily(amount, onClose) {
  celebrate({ tier: 'daily', amount, sub: 'Daily bonus – come back tomorrow for more Slimepoints!', onAmount: bumpWallet, onClose });
}

// New gifts can arrive any time: look for them every minute (quietly – no re-render without news).
setInterval(async () => {
  if (!state.account || !state.account.online || showReceivedGifts.busy) return;
  const a = await api.account.state().catch(() => null);
  if (a && a.user && a.user.gifts && a.user.gifts.length) {
    state.account = a;
    renderAccount();
    showReceivedGifts();
  }
}, 60000);

/** A piece of The Chosen One bundle: it gets the bundle's own show. */
const isChosen = (type, item) => (state.catalog.bundles || []).some((b) => b.chosen && b.items.some((i) => i.type === type && i.id === item.id));

function celebratePurchase(type, item) {
  // Capri breaks the launcher on her way in (capribreach.js)
  if (type === 'companions' && item.kind === 'capri' && window.capriBreach) return window.capriBreach({ item });
  const item$ = type === 'nametags' ? nametagCanvas(item, 6) : cosmeticCanvas(item, type);
  if (isChosen(type, item)) {
    celebrate({ tier: 'chosen', item: item$, accent: item.accent, rarity: 'The Chosen One', title: `${item.name} ${TYPE_LABEL[type]}`,
      sub: 'Light answers you now. Unlocked and equipped – everyone using Slime Client sees it in-game.' });
    return;
  }
  const tier = ['rare', 'epic', 'legendary', 'mythic', 'ultra'].includes(item.rarity) ? item.rarity : 'rare';
  celebrate({
    tier, item: item$, accent: item.accent, rarity: item.rarity,
    title: `${item.name} ${TYPE_LABEL[type]}`,
    sub: tier === 'ultra' ? 'Something from beyond the event horizon is yours now.'
      : type === 'emotes' ? 'Unlocked – play it in-game from the emote wheel.' : 'Unlocked and equipped – everyone using Slime Client sees it in-game.',
  });
}

function celebrateBundle(b) {
  // the bundle's items side by side
  const row = document.createElement('div');
  row.className = 'cel-bundle';
  for (const [type, item] of bundleItems(b)) row.append(cosmeticCanvas(item, type));
  if (b.chosen) {
    celebrate({ tier: 'chosen', item: row, accent: b.accent, rarity: 'The Chosen One', title: b.name,
      sub: `You have been chosen. ${bundleItems(b).length} divine items unlocked and equipped – everyone using Slime Client sees them in-game.` });
    return;
  }
  const show = BUNDLE_SHOWS[b.id];
  celebrate({
    tier: bundleTier(b), item: row, accent: b.accent, rarity: `${b.rarity} bundle`, title: b.name, skin: state.skin,
    sub: (show && show.sub) || `${bundleItems(b).length} items unlocked and equipped – everyone using Slime Client sees them in-game.`,
  });
}

/** The ULTRA bundles with a show of their own (celebrate.js); the rest get the black hole. */
const BUNDLE_SHOWS = {
  fallenangel: { tier: 'fallen', sub: 'Cast out of heaven, and it lands on you. Unlocked and equipped – everyone using Slime Client sees it in-game.' },
  phoenix: { tier: 'phoenix', sub: 'Out of the ashes of a burning city – reborn as yours. Unlocked and equipped for everyone to see.' },
  icedragon: { tier: 'frost', sub: 'You broke the ice. The Frost Dragon is yours – unlocked and equipped for everyone to see.' },
  knight: { tier: 'knight', sub: 'The last knight fell at sunset. His oath and his sword are yours now – rise, knight.' },
  shinigami: { tier: 'shinigami', sub: 'Your name was written. Your heart stopped. Now the shinigami walk with you – unlocked and equipped for everyone to see.' },
  timecontrol: { tier: 'timecontrol', sub: 'You turned back time – and the clock struck twelve. Unlocked and equipped for everyone to see.' },
  bakano: { tier: 'bakano', sub: 'I love you! The Miku Bakano Bundle is yours – unlocked and equipped for everyone to see.' },
  // 2.28: the holiday bundles
  xmasbundle: { tier: 'xmas', sub: 'The lights are on and the present is open – your Christmas cosmetics are unlocked and equipped for everyone to see.' },
  hallobundle: { tier: 'halloween', sub: 'The Halloween Bundle is yours – unlocked and equipped for everyone to see.' },
  easterbundle: { tier: 'easter', sub: 'The egg is open! Your Easter cosmetics are unlocked and equipped for everyone to see.' },
  oktobundle: { tier: 'oktoberfest', sub: 'Prost! Your Oktoberfest cosmetics are unlocked and equipped for everyone to see.' },
  nybundle: { tier: 'newyear', sub: 'Welcome to 2027! Your New Year cosmetics are unlocked and equipped for everyone to see.' },
  // 2.29.2: the realm bundles
  twilightbundle: { tier: 'twilight', sub: 'Two blades, one promise. Unlocked and equipped – everyone using Slime Client sees it in-game.' },
  rapierbundle: { tier: 'rapier', sub: 'Side by side until the last sunset. Unlocked and equipped for everyone to see.' },
  falconbundle: { tier: 'falcon', sub: 'One shot, one perfect headshot. Unlocked and equipped for everyone to see.' },
  goldknightbundle: { tier: 'goldknight', sub: 'The golden blossom has chosen its knight. Unlocked and equipped for everyone to see.' },
  icerosebundle: { tier: 'iceblade', sub: 'His sword is yours now – fight on for him. Unlocked and equipped for everyone to see.' },
  abyssbundle: { tier: 'abyss', sub: 'You read the forbidden page. The abyss answered. Unlocked and equipped for everyone to see.' },
  tidebundle: { tier: 'tide', sub: 'The sea answered your call. Unlocked and equipped for everyone to see.' },
  galebundle: { tier: 'gale', sub: 'The storm crowned you. Unlocked and equipped for everyone to see.' },
};
const bundleTier = (b) => (BUNDLE_SHOWS[b.id] ? BUNDLE_SHOWS[b.id].tier : b.rarity === 'ultra' ? 'ultra' : 'mythic');

/** The picture of a gift: Slime+ badge, a bundle's items in a row, or the cosmetic itself. */
function giftVisual(type, item) {
  if (type === 'plus') {
    const img = document.createElement('img');
    img.src = state.catalog.badgePlus;
    return img;
  }
  if (type === 'bundle') {
    const row = document.createElement('div');
    row.className = 'cel-bundle';
    for (const [t, i] of bundleItems(item)) row.append(cosmeticCanvas(i, t));
    return row;
  }
  return cosmeticCanvas(item, type);
}
const giftName = (type, item) => (type === 'plus' ? 'Slime+' : type === 'bundle' ? item.name : `${item.name} ${TYPE_LABEL[type]}`);

function giftTier(type, item) {
  if (type === 'plus') return 'plus';
  if (type === 'bundle' ? item.chosen : isChosen(type, item)) return 'chosen';
  if (type === 'bundle') return bundleTier(item);
  return ['rare', 'epic', 'legendary', 'mythic', 'ultra'].includes(item.rarity) ? item.rarity : 'rare';
}

function celebrateGiftSent(type, item, to) {
  celebrate({
    tier: giftTier(type, item), item: giftVisual(type, item), accent: type === 'plus' ? '#FFC94D' : item.accent, rarity: 'Gift sent',
    title: giftName(type, item), sub: `${to} got it – they'll see it came from you.`,
  });
}

// Gifts someone sent you while you were away: one celebration each, then they're marked as seen.
const LIST_OF = { cape: 'capes', shield: 'shields', wings: 'wings', bandana: 'bandanas', companion: 'companions', death: 'deaths', aura: 'auras', armor: 'armors', emote: 'emotes', tag: 'nametags' };
async function showReceivedGifts() {
  const u = user();
  const gifts = (u && u.gifts) || [];
  if (!gifts.length || showReceivedGifts.busy) return;
  showReceivedGifts.busy = true;
  await api.account.giftsSeen().catch(() => {});
  for (const g of gifts) {
    let type = g.type, item;
    if (type === 'bundle') item = (state.catalog.bundles || []).find((b) => b.id === g.id);
    else if (type !== 'plus') { type = LIST_OF[g.type]; item = (state.catalog[type] || []).find((i) => i.id === g.id); }
    if (type !== 'plus' && !item) continue;
    const from = g.owner ? `owner ${g.from}` : g.from;
    await new Promise((done) => celebrateGiftReceived(type, item, from, done, g.message));
  }
  showReceivedGifts.busy = false;
  refreshAccount();
}

/** A received gift gets the same show as buying it (Capri's breach, Chosen light, the item's own tier), "from X" on it. */
function celebrateGiftReceived(type, item, from, onClose, message) {
  // the giver's message, if they wrote one, in quotes under the title
  const sub = message ? `“${message}” – ${from}` : `Gifted by ${from} – it's in your wardrobe now.`;
  if (type === 'companions' && item.kind === 'capri' && window.capriBreach) {
    return window.capriBreach({ item, rarity: `GIFT FROM ${String(from).toUpperCase()}`, sub: `Gifted by ${from} – she's yours now, and everyone using Slime Client sees her in-game.`, onClose });
  }
  const tier = giftTier(type, item), chosen = tier === 'chosen';
  celebrate({
    tier, item: giftVisual(type, item), accent: type === 'plus' ? '#FFC94D' : item.accent,
    rarity: chosen ? `The Chosen One · gift from ${from}` : `Gift from ${from}`, title: giftName(type, item), sub, onClose,
  });
}

// A new badge gets its own show – the rarer the badge, the bigger (celebrate.js SHOWS.badge, levels 1–5).
// Which badges this PC has celebrated is kept per account; the first time an account is seen, the badges it already
// has are only noted (no flood of shows) – except on the owner's test account, where every badge shows.
const BADGE_SHOW = {
  plus: [3, '#FFC94D', 'Comes with Slime+ – the golden logo next to your name in game.'],
  beta: [2, '#C77DFF', 'You helped test Slime Client before everyone else. Thank you!'],
  bughunter: [2, '#FF6B4D', 'For finding and reporting bugs – Slime Client is better because of you.'],
  designer: [2, '#C77DFF', 'For the art you made for Slime Client.'],
  partner: [3, '#FFB347', 'An official Slime Client partner.'],
  apex: [3, '#7FE9FF', 'You own the Apex Battle Pass.'],
  apexmaster: [4, '#FF4DD8', 'Level 100 of the Apex Battle Pass – the very top.'],
  collector_rare: [1, '#4DB8FF', 'You own every Rare cosmetic.'],
  collector_epic: [2, '#C77DFF', 'You own every Epic cosmetic.'],
  collector_legendary: [3, '#FFB347', 'You own every Legendary cosmetic.'],
  collector_mythic: [4, '#FF4DD8', 'You own every Mythic cosmetic.'],
  collector_ultra: [5, '#FF3B5C', 'You own every single ULTRA cosmetic. Almost nobody gets here.'],
  millionaire: [4, '#FFD54A', '100,000 Slimepoints at once – that is real money. Yours for good, even when you spend them.'],
  points500k: [4, '#5CFFB0', 'Half a million Slimepoints at once! Yours for good, even when you spend them.'],
  points1m: [5, '#FFE27A', 'ONE MILLION Slimepoints at once – a true Slime Tycoon. Yours for good.'],
  hours500: [4, '#8FB4FF', '500 hours played with Slime Client. That is dedication!'],
  hours1000: [5, '#B48CFF', '1,000 hours played with Slime Client – a true legend.'],
};
const badgeQueue = [];
function checkMillionaire() { checkNewBadges(); } // (older name, still called from renderAccount)
function checkNewBadges() {
  const a = state.account, u = user();
  if (!a || !a.online || !u || u.owner || !u.uuid) return;
  const key = `slime.badgesSeen.${u.uuid}`;
  let seen = null;
  try { seen = JSON.parse(localStorage.getItem(key) || 'null'); } catch {}
  const have = (u.badges || []).filter((b) => BADGE_SHOW[b]);
  if (!seen) {
    seen = a.test ? [] : have.slice();
    // the Millionaire show of 2.21 already played on this PC
    try { if (localStorage.getItem(`slime.millionaire.${u.uuid}`) && !seen.includes('millionaire')) seen.push('millionaire'); } catch {}
  }
  const fresh = have.filter((b) => !seen.includes(b));
  try { localStorage.setItem(key, JSON.stringify([...new Set([...seen, ...fresh])])); } catch {}
  // the rarest last, as the finale
  fresh.sort((x, y) => BADGE_SHOW[x][0] - BADGE_SHOW[y][0]);
  for (const b of fresh) if (!badgeQueue.includes(b)) badgeQueue.push(b);
  runBadgeQueue();
}
async function runBadgeQueue() {
  if (runBadgeQueue.busy) return;
  runBadgeQueue.busy = true;
  const visible = (sel) => { const el = document.querySelector(sel); return el && !el.hidden; };
  const busy = () => document.querySelector('#capri-breach') || document.querySelector('.crate-show') || visible('#celebrate') || visible('#pass-show') || visible('#apex-fx');
  try {
    while (badgeQueue.length) {
      await new Promise((r) => setTimeout(r, 900));
      while (busy()) await new Promise((r) => setTimeout(r, 400)); // after a purchase's own show
      const id = badgeQueue.shift();
      await new Promise((done) => celebrateBadge(id, done));
    }
  } finally {
    runBadgeQueue.busy = false;
  }
}
function celebrateBadge(id, onClose) {
  const d = badgeDef(id), [lvl, accent, sub] = BADGE_SHOW[id] || [1, '#7CFF6B', ''];
  const b = document.createElement('span');
  badgeEl(b, id);
  b.className += ' rw-badge xl';
  celebrate({ tier: `badge${lvl}`, item: b, accent, rarity: 'New badge', title: d.name,
    sub: `${sub} Pick it in the Wardrobe under Badge.`, onClose });
}
function celebrateMillionaire() { celebrateBadge('millionaire'); }

function celebratePlus() {
  const img = document.createElement('img');
  img.src = state.catalog.badgePlus;
  celebrate({ tier: 'plus', item: img, sub: 'Golden badge, Slime+ cosmetics, custom nametags, your song on your nametag, 2× Slimepoints, 35 % off Apex and more – all yours.' });
}

$('#plus-buy').addEventListener('click', () => !isPlus() && openBuy('plus'));
$('#plus-gift').addEventListener('click', () => openBuy('plus', undefined, true));
$('#shop-retry').addEventListener('click', async () => {
  const s = await refreshAccount(true);
  toast(s.online ? 'Connected to the Slime server' : 'Still unreachable', s.online ? 'ok' : 'error');
});


// ===================================================================== friends
const friendHeads = new Map(); // name → head image (their skin, or Steve's face – never the Slime logo)
async function friendHead(name, img) {
  const key = String(name || '').toLowerCase();
  if (!friendHeads.has(key)) {
    // 2.26.7: a failed load is not remembered – the next time the head is shown it is tried again
    friendHeads.set(key, api.skins.head(name).then((s) => headFromSkin(s)).catch((e) => { friendHeads.delete(key); throw e; }));
  }
  try { img.src = await friendHeads.get(key); } catch {}
}

const hours = (ms) => {
  const m = Math.round((ms || 0) / 60000);
  return m < 60 ? `${m} min` : `${(m / 60).toFixed(m < 600 ? 1 : 0).replace(/\.0$/, '')} h`;
};
function ago(t) {
  if (!t) return 'never online';
  const m = Math.round((Date.now() - t) / 60000);
  return m < 60 ? `${Math.max(1, m)} min ago` : m < 1440 ? `${Math.round(m / 60)} h ago` : `${Math.round(m / 1440)} d ago`;
}

/** What a friend is doing right now, in words. */
function activityText(a) {
  if (!a) return 'Hasn\'t added you back yet';
  const v = a.version ? ` · ${a.version}` : '';
  switch (a.state) {
    case 'offline': return `Offline · last seen ${ago(a.lastSeen)}`;
    case 'launcher': return 'In the launcher';
    case 'menu': return `In the main menu${v}`;
    case 'singleplayer': return `Playing singleplayer${v}`;
    case 'server': return `On ${a.server}${v}`;
    default: return `Playing Minecraft${v}`;
  }
}

/** Playtime as a card: total, singleplayer vs multiplayer, and the servers played most. */
function playStats(p, title) {
  p = p || { total: 0, singleplayer: 0, multiplayer: 0, servers: {} };
  const top = Object.entries(p.servers || {}).sort((a, b) => b[1] - a[1]).slice(0, 5);
  const max = top.length ? top[0][1] : 1;
  const sp = p.total ? (p.singleplayer / p.total) * 100 : 0, mp = p.total ? (p.multiplayer / p.total) * 100 : 0;
  return `<div class="play-stats">
    ${title ? `<h4>${title}</h4>` : ''}
    <div class="play-total"><b>${hours(p.total)}</b><span>played in total</span></div>
    <div class="play-split"><i class="sp" style="width:${sp}%"></i><i class="mp" style="width:${mp}%"></i></div>
    <div class="play-legend"><span><i class="sp"></i>Singleplayer <b>${hours(p.singleplayer)}</b></span><span><i class="mp"></i>Multiplayer <b>${hours(p.multiplayer)}</b></span></div>
    ${top.length ? `<div class="play-servers">${top.map(([host, ms]) => `<div class="play-server"><span>${esc(host)}</span><i style="width:${(ms / max) * 100}%"></i><b>${hours(ms)}</b></div>`).join('')}</div>`
      : '<p class="hint">No server time yet.</p>'}
  </div>`;
}

let friendsData = null;
async function refreshFriends() {
  const online = state.account && state.account.online;
  $('#friends-offline').classList.toggle('hidden', Boolean(online));
  if (!online) return;
  try {
    friendsData = await api.friends.list();
  } catch (e) {
    $('#friend-list').innerHTML = `<div class="empty">${esc(cleanError(e))}</div>`;
    return;
  }
  renderFriends();
}

function renderFriends() {
  const d = friendsData;
  if (!d) return;
  $('#my-play').innerHTML = playStats(d.play, 'Your playtime') + '<button class="btn btn-ghost stats-all" id="stats-all">All server stats · K/D, wins, sessions</button>';
  $('#stats-all').addEventListener('click', () => window.R && R.openStats());
  // requests: players who added you
  const req = $('#friend-requests');
  req.classList.toggle('hidden', !d.requests.length);
  req.innerHTML = d.requests.length ? `<h4>Friend requests</h4>${d.requests.map((n) => `<div class="friend-req"><img alt="" data-head="${esc(n)}" /><b>${esc(n)}</b>
    <button class="btn btn-accent" data-accept="${esc(n)}">Add back</button></div>`).join('')}` : '';
  $('#friends-dot').classList.toggle('hidden', !d.requests.length);
  // online first, then by name
  const order = { server: 0, singleplayer: 1, menu: 1, game: 1, launcher: 2, offline: 3 };
  const list = [...d.friends].sort((a, b) => (order[a.activity ? a.activity.state : 'offline'] ?? 4) - (order[b.activity ? b.activity.state : 'offline'] ?? 4) || a.name.localeCompare(b.name));
  const root = $('#friend-list');
  if (!list.length) {
    root.innerHTML = '<div class="empty friends-empty"><b>No friends yet</b><span>Add someone by their Minecraft name – once they add you back you see what they play.</span></div>';
  } else {
    root.innerHTML = '';
    for (const f of list) {
      const a = f.activity;
      const st = !f.mutual ? 'pending' : a.state === 'offline' ? 'offline' : a.state === 'launcher' ? 'idle' : 'playing';
      const el = document.createElement('div');
      el.className = `friend ${st}`;
      el.innerHTML = `<div class="friend-row">
          <span class="friend-head"><img alt="" data-head="${esc(f.name)}" /><i class="status-dot"></i></span>
          <div class="friend-text"><b>${esc(f.name)}${f.rank === 'plus' ? ' <span class="rank-pill plus">★ Slime+</span>' : ''}${f.pass ? ` <span class="pass-chip ${f.pass.apex ? 'apex' : 'lite'}" title="Battle Pass ${f.pass.apex ? 'Apex' : 'Lite'} · level ${f.pass.level}">${f.pass.apex ? '◆ Apex' : 'Lite'} · Lv ${f.pass.level}</span>` : ''}</b><span>${esc(activityText(f.mutual ? a : null))}</span></div>
          ${f.mutual && f.hosting ? `<button class="btn btn-accent join-btn" data-world title="${esc(f.hosting.world)}">${PLAY_ICON}Join world</button>` : ''}
          ${f.mutual && !f.hosting && a.state === 'server' ? `<button class="btn btn-accent join-btn" data-join="${esc(a.server)}">${PLAY_ICON}Join</button>` : ''}
          ${f.mutual ? '<button class="icon-btn" data-party title="Invite to your party"><svg viewBox="0 0 24 24"><circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6M19 8v6M16 11h6"/></svg></button>' : ''}
          ${f.mutual && f.look ? '<button class="icon-btn" data-tryon title="Try on their outfit"><svg viewBox="0 0 24 24"><path d="M8 3 3 6l2 5 2-1v11h10V10l2 1 2-5-5-3a4 4 0 0 1-8 0z"/></svg></button>' : ''}
          ${f.mutual ? '<button class="icon-btn" data-card title="Profile card & wishlist"><svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="2.5"/><circle cx="9" cy="11" r="2.2"/><path d="M5.8 16.2c.6-1.6 1.8-2.4 3.2-2.4s2.6.8 3.2 2.4M14.5 10h4M14.5 13.5h3"/></svg></button>' : ''}
          ${f.mutual ? '<button class="icon-btn" data-stats title="Playtime"><svg viewBox="0 0 24 24"><path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/></svg></button>' : ''}
          <button class="icon-btn" data-remove title="Remove friend"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>
        </div>
        ${f.mutual ? sharedPackRow(f) : ''}
        <div class="friend-stats hidden">${f.mutual ? playStats(f.play) : ''}</div>`;
      const copyPack = $('[data-copy-pack]', el);
      if (copyPack) copyPack.addEventListener('click', () => copyFriendPack(f));
      const join = $('[data-join]', el);
      if (join) join.addEventListener('click', () => joinFriend(f.name, a.server));
      const world = $('[data-world]', el);
      if (world) world.addEventListener('click', () => joinWorld(f));
      if (f.mutual && f.hosting) $('.friend-text span', el).textContent = `Hosting "${f.hosting.world}" – join with one click`;
      const stats = $('[data-stats]', el);
      if (stats) stats.addEventListener('click', () => $('.friend-stats', el).classList.toggle('hidden'));
      const cardBtn = $('[data-card]', el);
      if (cardBtn) {
        cardBtn.addEventListener('click', () => window.P && P.openCard(f.name));
        $('.friend-head', el).style.cursor = 'pointer';
        $('.friend-head', el).addEventListener('click', () => window.P && P.openCard(f.name));
      }
      const party = $('[data-party]', el);
      if (party) party.addEventListener('click', () => window.R && R.partyInvite(f.name));
      const tryon = $('[data-tryon]', el);
      if (tryon) tryon.addEventListener('click', () => window.R && R.tryOn(f));
      $('[data-remove]', el).addEventListener('click', async () => {
        await api.friends.remove(f.name).catch((e) => toast(cleanError(e), 'error'));
        refreshFriends();
      });
      root.append(el);
    }
  }
  $$('[data-head]').forEach((img) => friendHead(img.dataset.head, img));
  $$('[data-accept]', req).forEach((b) => b.addEventListener('click', () => addFriend(b.dataset.accept)));
}
const PLAY_ICON = '<svg viewBox="0 0 24 24"><path d="M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5z"/></svg>';

// ===================================================================== friends' modpacks (2.26.2)
// Settings → "Share my modpack with friends" (off by default): what you play goes to the Slime server when you start
// the game (only when it changed); friends who added you back see it in their list and copy it with one click.
const LOADER_LABEL = { vanilla: 'Vanilla', fabric: 'Fabric', quilt: 'Quilt', forge: 'Forge', neoforge: 'NeoForge' };
async function shareMyPack(force, loud = false) {
  if (!state.settings.sharePack || !(state.account && state.account.online) || state.account.test) return;
  try {
    const r = await api.packs.shareNow(profileKey(), force);
    if (loud && r.shared) toast(`Friends can now see and copy “${r.name}”`, 'ok');
  } catch (e) {
    toast(`Sharing your modpack didn't work: ${cleanError(e)}`, 'error');
  }
}
(() => {
  const box = $('#set-share-pack');
  const sync = () => { box.checked = Boolean(state.settings && state.settings.sharePack); };
  const wait = setInterval(() => { if (state.settings) { clearInterval(wait); sync(); } }, 300);
  box.addEventListener('change', async () => {
    await saveSettings({ sharePack: box.checked });
    if (box.checked) {
      toast('Sharing your modpack… friends see it in a moment');
      shareMyPack(true, true);
    } else {
      try { await api.packs.shareOff(); toast('Your modpack is no longer shared'); } catch (e) { toast(cleanError(e), 'error'); }
    }
  });
})();
/** The line under a friend's name: the modpack they share, and the copy button. */
function sharedPackRow(f) {
  const s = f.sharedPack;
  if (!s) return '';
  const what = [s.mods ? `${s.mods} mod${s.mods > 1 ? 's' : ''}` : '', s.resourcepacks ? `${s.resourcepacks} resource pack${s.resourcepacks > 1 ? 's' : ''}` : '', s.shaders ? `${s.shaders} shader${s.shaders > 1 ? 's' : ''}` : ''].filter(Boolean).join(' · ');
  return `<div class="friend-pack">
      <svg viewBox="0 0 24 24"><path d="M21 8 12 3 3 8v8l9 5 9-5z"/><path d="m3 8 9 5 9-5M12 13v8"/></svg>
      <div><b>${esc(s.name)}</b><span>${esc(LOADER_LABEL[s.loader] || s.loader)} ${esc(s.mc)}${what ? ` · ${esc(what)}` : ''}</span></div>
      <button class="btn btn-ghost" data-copy-pack>Copy modpack</button>
    </div>`;
}
async function copyFriendPack(f) {
  const s = f.sharedPack;
  const ok = await askChoice({
    title: `Copy ${f.name}'s modpack?`,
    text: `“${s.name}” – ${LOADER_LABEL[s.loader] || s.loader} ${s.mc}. It becomes a new modpack of your own, exactly as ${f.name} has it (mods, resource packs, shaders, settings).`,
    choices: [{ value: 'yes', label: 'Copy modpack', sub: `${Math.max(1, Math.round((s.size || 0) / 1048576))} MB from the Slime server, the rest from Modrinth / CurseForge`, primary: true }, { value: null, label: 'Cancel' }],
  });
  if (ok !== 'yes') return;
  go('packs');
  await packTask(() => api.packs.copyFriend(f.name));
}

async function addFriend(name) {
  name = String(name || '').trim();
  if (!name) return toast('Enter a Minecraft name first.', 'error');
  const btn = $('#friend-add-btn');
  btn.classList.add('loading');
  try {
    const r = await api.friends.add(name);
    toast(r.mutual ? `You and ${r.name} are friends now` : `Added ${r.name} – you see what they play once they add you back`);
    $('#friend-name').value = '';
    await refreshFriends();
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
}
$('#friend-add-btn').addEventListener('click', () => addFriend($('#friend-name').value));
$('#friend-name').addEventListener('keydown', (e) => e.key === 'Enter' && addFriend(e.target.value));

/** Join: start the selected version straight onto the friend's server. */
async function joinFriend(name, server) {
  if (state.running) return toast('Minecraft is already running – join from the multiplayer menu.', 'error');
  if (state.busy) return;
  toast(`Joining ${name} on ${server}…`);
  go('home');
  state.busy = true;
  setPlay('busy');
  setStatus('Preparing...', null);
  try {
    await api.friends.join(server);
    state.running = true;
    setPlay('running');
  } catch (e) {
    setPlay('idle');
    toast(cleanError(e), 'error');
  } finally {
    state.busy = false;
  }
}

// ===================================================================== weekly quests
const QUEST_ICONS = {
  sword: '<svg viewBox="0 0 24 24"><path d="M14.5 17.5 3 6V3h3l11.5 11.5"/><path d="m13 19 6-6M16 16l4 4M19 21l2-2"/></svg>',
  clock: '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></svg>',
  skull: '<svg viewBox="0 0 24 24"><path d="M12 3a8 8 0 0 0-5 14.2V20h10v-2.8A8 8 0 0 0 12 3z"/><circle cx="9" cy="11" r="1.6"/><circle cx="15" cy="11" r="1.6"/><path d="M10 20v-2M14 20v-2"/></svg>',
  dragon: '<svg viewBox="0 0 24 24"><path d="M3 18c4 0 6-2 7-5l2-6 3 3 6-1-3 4 2 4c-3 1-6 0-8-2-1 3-4 4-9 3z"/><circle cx="16.5" cy="9.5" r="0.6"/></svg>',
  boot: '<svg viewBox="0 0 24 24"><path d="M7 3h5v8l6 3a3 3 0 0 1 2 3v2H5V3z"/><path d="M5 15h15"/></svg>',
  globe: '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18"/></svg>',
  game: '<svg viewBox="0 0 24 24"><path d="M6 8h12a4 4 0 0 1 4 4v2a3 3 0 0 1-5.4 1.8L15 14H9l-1.6 1.8A3 3 0 0 1 2 14v-2a4 4 0 0 1 4-4z"/><path d="M7 11v3M5.5 12.5h3M16 12h.01M18 13.5h.01"/></svg>',
  calendar: '<svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/></svg>',
};
const questLeft = (t) => {
  const ms = Math.max(0, t - Date.now()), d = Math.floor(ms / 86400000), h = Math.floor(ms / 3600000) % 24, m = Math.floor(ms / 60000) % 60;
  return d ? `${d}d ${h}h` : `${h}h ${m}m`;
};
let questTimer = null;

function questCard(q) {
  const pct = Math.min(100, (q.progress / q.goal) * 100);
  const unit = q.unit === 'min' ? ' min' : q.unit === 'm' ? ' m' : '';
  const amount = q.unit === 'm' && q.goal >= 1000 ? `${(q.progress / 1000).toFixed(1)} / ${q.goal / 1000} km`
    : q.unit === 'min' && q.goal >= 120 ? `${(q.progress / 60).toFixed(1)} / ${q.goal / 60} h` : `${q.progress}${unit} / ${q.goal}${unit}`;
  const side = q.claimed ? '<span class="claimed-tag">✓ Claimed</span>'
    : q.done ? `<button class="btn btn-accent" data-claim="${esc(q.id)}">Claim</button>`
      : q.join ? `<button class="btn btn-ghost" data-join="${esc(q.join)}">Join ${esc(q.join)}</button>` : '';
  return `<div class="quest${q.done ? ' done' : ''}${q.claimed ? ' claimed' : ''}">
    <div class="quest-icon">${QUEST_ICONS[q.icon] || QUEST_ICONS.clock}</div>
    <div class="quest-body"><h3>${esc(q.title)}</h3><p>${esc(q.desc || '')}</p>
      <div class="quest-bar"><i style="width:${pct}%"></i></div>
      <div class="quest-meta"><span>${q.done ? 'Done!' : amount}</span><span>${Math.round(pct)} %</span></div></div>
    <div class="quest-side"><span class="quest-reward">+${pts(q.reward)} SP</span>${q.xp ? `<span class="quest-xp">+${pts(q.xp)} XP</span>` : ''}${side}</div>
  </div>`;
}

async function refreshQuests() {
  if (document.body.classList.contains('offline-edition')) return null; // quests need the Slime server
  let q;
  try {
    q = await api.quests.list();
  } catch (e) {
    $('#quests-offline').classList.remove('hidden');
    $('#quest-list').innerHTML = '';
    return null;
  }
  $('#quests-offline').classList.add('hidden');
  state.quests = q;
  // daily (easy), weekly (medium) and monthly (hard) – each with Slimepoints and Battle Pass XP
  const groups = [['daily', 'Daily', 'easy – new every day', q.daily], ['weekly', 'Weekly', 'new every Monday', { endsAt: q.endsAt, quests: q.quests }],
    ['monthly', 'Monthly', 'hard – the biggest rewards', q.monthly]].filter(([, , , g]) => g && g.quests);
  $('#quest-list').innerHTML = groups.map(([k, name, note, g]) => `<div class="quest-group q-${k}"><h4>${name} quests <small>${note}</small><span class="qg-timer" data-ends="${g.endsAt}">${questLeft(g.endsAt)}</span></h4>
    ${g.quests.map(questCard).join('')}</div>`).join('');
  $$('#quest-list .quest').forEach((el, i) => { el.style.animationDelay = `${i * 50}ms`; });
  $$('#quest-list [data-claim]').forEach((b) => b.addEventListener('click', () => claimQuest(b.dataset.claim, b)));
  $$('#quest-list [data-join]').forEach((b) => b.addEventListener('click', () => joinFriend(b.dataset.join, b.dataset.join)));
  const all = groups.flatMap(([, , , g]) => g.quests);
  $('#quests-dot').classList.toggle('hidden', !all.some((x) => x.done && !x.claimed) && !(state.account && state.account.user && state.account.user.achievementsReady > 0));
  clearInterval(questTimer);
  const tick = () => {
    $('#quest-timer').textContent = questLeft(q.endsAt);
    $$('#quest-list .qg-timer').forEach((el) => { el.textContent = `ends in ${questLeft(Number(el.dataset.ends))}`; });
  };
  tick();
  questTimer = setInterval(tick, 30000);
  return q;
}

async function claimQuest(id, btn) {
  btn.disabled = true;
  try {
    const r = await api.quests.claim(id);
    state.account = r.account;
    renderAccount();
    window.sfx.show('questclaim');
    toast(`+${pts(r.reward)} Slimepoints${r.xp ? ` · +${pts(r.xp)} Battle Pass XP` : ''} · ${r.title}`);
    await refreshQuests();
  } catch (e) {
    btn.disabled = false;
    toast(cleanError(e), 'error');
  }
}

/** Once per week: the new quests fly in with a fanfare. */
async function checkNewQuests() {
  // 2.34.1: never in the middle of the client tour – it waits until the tour (and its sound picker) is done
  if (window.TOUR && TOUR.busy && TOUR.busy()) { setTimeout(checkNewQuests, 1500); return; }
  const q = await refreshQuests();
  if (!q) return;
  // kept in the settings file: browser storage can come back empty, which replayed the show on every start
  const week = String(q.week);
  const saved = await api.settings.get().catch(() => null);
  let seen = saved?.questWeek ?? null;
  try { seen = seen ?? localStorage.getItem('slime.questWeek'); } catch {}
  if (seen !== null && String(seen) !== saved?.questWeek) await api.settings.set({ questWeek: String(seen) }).catch(() => {});
  if (week === String(seen) || document.getElementById('quest-show')) return;
  await api.settings.set({ questWeek: week }).catch(() => {});
  const el = document.createElement('div');
  el.id = 'quest-show';
  el.innerHTML = `<div class="qs-inner"><div class="qs-title">New weekly quests</div><div class="qs-sub">Three new quests until next Monday</div>
    <div class="qs-cards">${q.quests.map((x, i) => `<div class="qs-card" style="animation-delay:${1.0 + i * 0.25}s">
      <div class="quest-icon">${QUEST_ICONS[x.icon] || QUEST_ICONS.clock}</div><h3>${esc(x.title)}</h3><p>${esc(x.desc || '')}</p><b>+${pts(x.reward)} SP</b></div>`).join('')}</div>
    <button class="btn btn-accent qs-go">Let's go</button></div>`;
  document.body.append(el);
  window.sfx.show('quests');
  const close = () => { el.classList.add('out'); setTimeout(() => el.remove(), 380); go('quests'); };
  el.querySelector('.qs-go').addEventListener('click', close);
  el.addEventListener('click', (e) => { if (e.target === el) close(); });
}

/** A friend's hosted world: through the Slime server's tunnel, no ports to open. */
async function joinWorld(f) {
  if (state.busy) return;
  if (state.running) {
    // the game is already open: join from its multiplayer menu
    try {
      const r = await api.friends.joinWorld(f.uuid, false);
      navigator.clipboard.writeText(r.address).catch(() => {});
      toast(`Minecraft is open – Multiplayer → Direct Connection → ${r.address} (copied)`);
    } catch (e) {
      toast(cleanError(e), 'error');
    }
    return;
  }
  toast(`Joining ${f.name}'s world "${f.hosting.world}"…`);
  go('home');
  state.busy = true;
  setPlay('busy');
  setStatus('Preparing...', null);
  try {
    await api.friends.joinWorld(f.uuid, true);
    state.running = true;
    setPlay('running');
  } catch (e) {
    setPlay('idle');
    toast(cleanError(e), 'error');
  } finally {
    state.busy = false;
  }
}

// keep the list live while it's open; check for new requests now and then
setInterval(() => {
  if ($('#page-friends').classList.contains('active')) refreshFriends();
  if ($('#page-quests').classList.contains('active') || state.running) refreshQuests(); // progress while you play
}, 20000);
setInterval(async () => {
  if (!state.account || !state.account.online || $('#page-friends').classList.contains('active')) return;
  const d = await api.friends.list().catch(() => null);
  if (d) $('#friends-dot').classList.toggle('hidden', !d.requests.length);
}, 120000);

// ===================================================================== colours
// The launcher's colours (Settings → Colors): accent, background and text; everything else is mixed from them.
const THEME_DEFAULT = { accent: '#7cff6b', bg: '#060908', text: '#eef4f0' };
const THEME_PRESETS = [['#7cff6b', '#060908', '#eef4f0'], ['#4db8ff', '#05080d', '#eef3f8'], ['#ff4dd8', '#0b060b', '#f7eef5'], ['#ffc94d', '#0a0805', '#f8f3ea'],
  ['#ff5d6c', '#0b0606', '#f8eeee'], ['#b47cff', '#08060d', '#f2eefa'], ['#4dffe0', '#050b0a', '#eef8f6'], ['#ffffff', '#0a0a0a', '#f2f2f2']];
const hexRgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const mixHex = (a, b, t) => { const A = hexRgb(a), B = hexRgb(b); return '#' + A.map((v, i) => Math.round(v + (B[i] - v) * t).toString(16).padStart(2, '0')).join(''); };

function applyTheme(theme) {
  const t = { ...THEME_DEFAULT, ...(theme || {}) }, r = document.documentElement.style;
  r.setProperty('--accent', t.accent);
  r.setProperty('--accent-rgb', hexRgb(t.accent).join(', '));
  r.setProperty('--accent-2', mixHex(t.accent, '#000000', 0.25));
  r.setProperty('--accent-ink', mixHex(t.accent, '#000000', 0.85));
  // the partner colour of the Liquid Glass buttons and the nametag effects (same rule as the mod)
  r.setProperty('--accent-alt-rgb', hexRgb(NametagFx.alt(t.accent)).join(', '));
  r.setProperty('--bg', t.bg);
  r.setProperty('--panel', `rgba(${hexRgb(mixHex(t.bg, t.text, 0.06)).join(', ')}, 0.66)`);
  r.setProperty('--panel-solid', mixHex(t.bg, t.text, 0.05));
  r.setProperty('--text', t.text);
  r.setProperty('--sub', mixHex(t.text, t.bg, 0.42));
  r.setProperty('--mute', mixHex(t.text, t.bg, 0.62));
}

// ===================================================================== font
// The launcher's font (Settings → Font): Slime's own, a blocky Minecraft-style pixel font, your system's font, a few
// others, or any font installed on your PC by its name.
const FONTS = [
  { id: 'slime', name: 'Slime', sub: 'Inter + Outfit', body: "'Inter', 'Segoe UI', system-ui, sans-serif", display: "'Outfit', 'Segoe UI', system-ui, sans-serif" },
  // 2.25: Tiny5 instead of Pixelify Sans – its C, 0, 1, 2 and 5 can't be mixed up (Pixelify's C looked like an O)
  { id: 'minecraft', name: 'Minecraft', sub: 'Blocky pixel letters', body: "'Tiny5', monospace", display: "'Tiny5', monospace", google: 'Tiny5' },
  { id: 'system', name: 'System', sub: 'Your Windows font', body: "system-ui, 'Segoe UI', sans-serif", display: "system-ui, 'Segoe UI', sans-serif" },
  { id: 'kanit', name: 'Kanit', sub: 'Like the nametags', body: "'SlimeKanit', sans-serif", display: "'SlimeKanit', sans-serif", local: 'fonts/kanit.ttf' },
  { id: 'rounded', name: 'Rounded', sub: 'Nunito', body: "'Nunito', sans-serif", display: "'Nunito', sans-serif", google: 'Nunito:wght@400;600;700;800;900' },
  { id: 'mono', name: 'Mono', sub: 'JetBrains Mono', body: "'JetBrains Mono', monospace", display: "'JetBrains Mono', monospace", google: 'JetBrains+Mono:wght@400;500;600;700;800' },
];
const loadedFonts = new Set();
function loadFont(f) {
  if (!f || loadedFonts.has(f.id)) return;
  loadedFonts.add(f.id);
  if (f.google) {
    const l = document.createElement('link');
    l.rel = 'stylesheet';
    l.href = `https://fonts.googleapis.com/css2?family=${f.google}&display=swap`;
    document.head.append(l);
  }
  if (f.local) new FontFace('SlimeKanit', `url(${f.local})`).load().then((ff) => document.fonts.add(ff)).catch(() => {});
}
function applyFont(font) {
  const sel = font || {}, r = document.documentElement.style;
  const custom = sel.id === 'custom' && String(sel.custom || '').trim().replace(/["';{}<>\\]/g, '');
  const f = custom ? { body: `"${custom}", 'Segoe UI', sans-serif`, display: `"${custom}", 'Segoe UI', sans-serif` } : FONTS.find((x) => x.id === sel.id) || FONTS[0];
  loadFont(f);
  r.setProperty('--font', f.body);
  r.setProperty('--display', f.display);
  document.documentElement.dataset.font = custom ? 'custom' : f.id;
  // a pixel font has one weight: a made-up bold smears its pixels together
  document.documentElement.style.fontSynthesis = f.id === 'minecraft' ? 'none' : '';
}
let fontReady = false;
function initFont() {
  const sel = state.settings.font || { id: 'slime' };
  const grid = $('#font-grid');
  if (!fontReady) {
    fontReady = true;
    for (const f of FONTS) {
      loadFont(f);
      const b = document.createElement('button');
      b.className = 'font-choice';
      b.dataset.id = f.id;
      b.innerHTML = '<b></b><span></span>';
      $('b', b).textContent = f.name;
      $('b', b).style.fontFamily = f.display;
      $('span', b).textContent = f.sub;
      b.addEventListener('click', () => { applyFont({ id: f.id }); saveSettings({ font: { id: f.id, custom: $('#font-custom').value } }).then(initFont); });
      grid.append(b);
    }
    const save = () => {
      const name = $('#font-custom').value.trim();
      const font = name ? { id: 'custom', custom: name } : { id: 'slime' };
      applyFont(font);
      saveSettings({ font }).then(initFont);
    };
    $('#font-custom').addEventListener('change', save);
    $('#font-custom').addEventListener('keydown', (e) => { if (e.key === 'Enter') e.target.blur(); });
  }
  $('#font-custom').value = sel.id === 'custom' ? sel.custom || '' : '';
  $$('.font-choice', grid).forEach((b) => b.classList.toggle('active', b.dataset.id === sel.id || (!sel.id && b.dataset.id === 'slime')));
}

let themeReady = false;
function initTheme() {
  const t = { ...THEME_DEFAULT, ...(state.settings.theme || {}) };
  $('#set-accent').value = t.accent;
  $('#set-bgcolor').value = t.bg;
  $('#set-textcolor').value = t.text;
  if (themeReady) return;
  themeReady = true;
  const current = () => ({ accent: $('#set-accent').value, bg: $('#set-bgcolor').value, text: $('#set-textcolor').value });
  for (const id of ['#set-accent', '#set-bgcolor', '#set-textcolor']) {
    $(id).addEventListener('input', () => applyTheme(current()));
    $(id).addEventListener('change', () => saveSettings({ theme: current() }).then(syncLauncherTheme));
  }
  const presets = $('#theme-presets');
  for (const [accent, bg, text] of THEME_PRESETS) {
    const b = document.createElement('button');
    b.style.background = `linear-gradient(135deg, ${accent} 55%, ${bg} 55%)`;
    b.addEventListener('click', () => { applyTheme({ accent, bg, text }); saveSettings({ theme: { accent, bg, text } }).then(initTheme).then(syncLauncherTheme); });
    presets.append(b);
  }
  $('#theme-reset').addEventListener('click', () => { applyTheme(THEME_DEFAULT); saveSettings({ theme: THEME_DEFAULT }).then(initTheme).then(syncLauncherTheme); });
}
// ===================================================================== askChoice
/**
 * A small dialog of big buttons. Resolves with the picked choice's value, or null when closed.
 * { title, text, icon (svg), warn, choices: [{ value, label, sub, ico (html), primary, danger }] }
 */
let askResolve = null;
function askChoice({ title, text = '', icon = '', warn = false, choices, details = [] }) {
  if (askResolve) askResolve(null);
  $('#ask-heading').textContent = title;
  $('#ask-text').textContent = text;
  // a list under the text (e.g. which mods clash and why)
  let det = $('#ask-details');
  if (!det) { det = document.createElement('ul'); det.id = 'ask-details'; $('#ask-text').after(det); }
  det.innerHTML = '';
  det.classList.toggle('hidden', !details.length);
  for (const d of details) {
    const li = document.createElement('li');
    li.innerHTML = '<b></b><span></span>';
    $('b', li).textContent = d.title;
    $('span', li).textContent = d.text || '';
    det.append(li);
  }
  const ic = $('#ask-icon');
  ic.innerHTML = icon;
  ic.classList.toggle('warn', warn);
  const list = $('#ask-choices');
  list.innerHTML = '';
  for (const c of choices) {
    const b = document.createElement('button');
    b.className = `ask-choice${c.primary ? ' primary' : ''}${c.danger ? ' danger' : ''}`;
    b.innerHTML = `${c.ico ? `<div class="ac-ico">${c.ico}</div>` : ''}<div><b></b>${c.sub ? '<span></span>' : ''}</div>`;
    $('b', b).textContent = c.label;
    if (c.sub) $('span', b).textContent = c.sub;
    b.addEventListener('click', () => closeAsk(c.value));
    list.append(b);
  }
  const m = $('#ask-modal');
  m.classList.remove('ask-modal-in');
  void m.offsetWidth;
  m.classList.add('open', 'ask-modal-in');
  return new Promise((r) => (askResolve = r));
}
function closeAsk(value = null) {
  $('#ask-modal').classList.remove('open');
  const r = askResolve;
  askResolve = null;
  if (r) r(value);
}
$('#ask-close').addEventListener('click', () => closeAsk(null));
$('#ask-modal').addEventListener('mousedown', (e) => e.target.id === 'ask-modal' && closeAsk(null));
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && askResolve) closeAsk(null); });
const ICON_WARN = '<svg viewBox="0 0 24 24"><path d="M12 3 2 21h20z"/><path d="M12 10v5M12 18v.01"/></svg>';

// questions from the launcher's main side (for now: a modpack with mods from unknown places)
api.ask.onOpen(async (q) => {
  let value = null;
  if (q.kind === 'unknownMods') {
    const list = q.mods.slice(0, 8).join(', ') + (q.mods.length > 8 ? ` and ${q.mods.length - 8} more` : '');
    value = await askChoice({
      title: `${q.mods.length === 1 ? 'A mod' : `${q.mods.length} mods`} in "${q.pack}" ${q.mods.length === 1 ? 'is' : 'are'} not on Modrinth or CurseForge`,
      text: `${list}. Slime Client could not find ${q.mods.length === 1 ? 'this mod' : 'these mods'} on Modrinth or CurseForge, so nobody has checked ${q.mods.length === 1 ? 'it' : 'them'}. Mods from unknown places can be dangerous (they can contain malware). Only continue if you trust whoever made this modpack.`,
      icon: ICON_WARN, warn: true,
      choices: [
        { value: 'stop', label: 'Stop importing', sub: 'Recommended · nothing is installed', primary: true },
        { value: 'continue', label: 'Continue', sub: 'Import the modpack anyway', danger: true },
      ],
    });
  }
  if (q.kind === 'modConflicts') {
    const n = q.list.length;
    value = await askChoice({
      title: n === 1 ? `${q.list[0].name} would crash your game` : `${n} mods would crash your game`,
      text: `Slime Client checked your mods${q.pack ? ` in "${q.pack}"` : ''} for Minecraft ${q.mc} before starting. ${n === 1 ? 'This mod does' : 'These mods do'} not work like this:`,
      details: q.list.map((c) => ({ title: c.name, text: c.why })),
      icon: ICON_WARN, warn: true,
      choices: [
        { value: 'disable', label: n === 1 ? 'Take it out and start' : 'Take them out and start', sub: 'Recommended · moved to mods-disabled, you can put them back any time', primary: true },
        { value: 'start', label: 'Start anyway', sub: 'Not asked again until your mods change', danger: true },
        { value: 'stop', label: 'Don\'t start', sub: 'Nothing is changed' },
      ],
    });
  }
  api.ask.answer(q.id, value);
});

// ===================================================================== settings
let settingsReady = false;
function initSettings() {
  const s = state.settings;
  $('#set-boost').checked = s.fpsBoost;
  $('#set-tune').checked = s.tuneOptions;
  $('#set-far').checked = s.farRender === true;
  renderBoostList();
  const mem = $('#set-mem');
  const maxMb = Math.max(2048, Math.min(16384, Math.floor(state.info.totalGb * 0.75) * 1024));
  mem.max = maxMb;
  mem.value = s.memoryMb;
  $('#mem-max').textContent = `${Math.round(maxMb / 1024)} GB`;
  const rec = state.info.totalGb >= 16 ? 6 : state.info.totalGb >= 8 ? 4 : 2;
  $('#mem-hint').textContent = `Recommended: ${rec} GB · Your PC has ${state.info.totalGb} GB`;
  ramHint();
  updateMem();
  $('#set-java').value = s.javaPath || '';
  $('#set-server').value = s.serverUrl || '';
  $('#set-discord').checked = s.discordRpc !== false;
  $('#set-discord-id').value = s.discordClientId || '';
  $('#set-sounds').checked = s.sounds !== false;
  window.sfx.enabled = s.sounds !== false;
  window.sfx.off = new Set(s.soundOff || []);
  $$('[data-snd]').forEach((b) => { b.checked = !window.sfx.off.has(b.dataset.snd); });
  $('#sound-list').classList.toggle('off', s.sounds === false);
  soundUi(s);
  refreshDiscordStatus();
  initTheme();
  initFont();
  if (settingsReady) { $('#set-after').setActive(s.afterLaunch); return; }
  settingsReady = true;
  initSeg($('#set-after'), (v) => saveSettings({ afterLaunch: v }), 'v').setActive(s.afterLaunch);
}

/** FPS Boost's mods, each with its own switch (a mod that needs another one is off while that one is). */
function renderBoostList() {
  const s = state.settings, off = new Set(s.boostOff || []);
  $('#boost-list').innerHTML = state.info.boostMods.map((m) => {
    const blocked = m.needs && off.has(m.needs);
    const on = !off.has(m.slug) && !blocked;
    const base = blocked ? state.info.boostMods.find((x) => x.slug === m.needs) : null;
    return `<label class="boost-item${on ? '' : ' disabled'}" title="${blocked ? `Needs ${esc(base ? base.name : m.needs)}` : ''}">
      <div><b>${esc(m.name)}</b><span>${esc(blocked ? `Needs ${base ? base.name : m.needs}` : m.why)}</span></div>
      <input type="checkbox" data-boost="${esc(m.slug)}" ${on ? 'checked' : ''} ${blocked ? 'disabled' : ''} /><i class="switch mini"></i></label>`;
  }).join('');
  $('#boost-list').classList.toggle('off', !s.fpsBoost);
  const n = state.info.boostMods.length - state.info.boostMods.filter((m) => off.has(m.slug) || (m.needs && off.has(m.needs))).length;
  $('#boost-count').textContent = `${n} of ${state.info.boostMods.length} on`;
}
$('#boost-list').addEventListener('change', async (e) => {
  const box = e.target.closest('[data-boost]');
  if (!box) return;
  const slug = box.dataset.boost, mod = state.info.boostMods.find((m) => m.slug === slug);
  const off = new Set(state.settings.boostOff || []);
  if (!box.checked) {
    box.checked = true; // stays on until the warning is answered
    const deps = state.info.boostMods.filter((m) => m.needs === slug && !off.has(m.slug)).map((m) => m.name);
    const pick = await askChoice({
      title: `Turn off ${mod.name}?`, warn: true, icon: ICON_WARN,
      text: `We recommend keeping these mods enabled for more FPS and better performance!${deps.length ? ` ${deps.join(' and ')} need${deps.length === 1 ? 's' : ''} ${mod.name} and will be turned off too.` : ''}${slug === 'sodium' ? ' Shaders need Sodium, so it stays while you use shaders.' : ''}`,
      choices: [
        { value: 'keep', primary: true, label: `Keep ${mod.name} on`, sub: 'Recommended – more FPS and a smoother game.' },
        { value: 'off', danger: true, label: 'Turn it off anyway', sub: 'It is removed the next time you play.' },
      ],
    });
    if (pick !== 'off') return;
    off.add(slug);
  } else off.delete(slug);
  await saveSettings({ boostOff: [...off] });
  renderBoostList();
  toast(off.has(slug) ? `${mod.name} off — it is removed on next launch.` : `${mod.name} on — it installs on next launch.`);
});

function updateMem() {
  const mem = $('#set-mem');
  const gb = mem.value / 1024;
  $('#mem-value').textContent = `${gb % 1 ? gb.toFixed(1) : gb} GB`;
  mem.style.setProperty('--p', ((mem.value - mem.min) / (mem.max - mem.min)) * 100 + '%');
}

// 2.28: what the selected version or modpack needs (its mods, loader, shaders, resource packs)
async function ramHint() {
  let a;
  try { a = await api.mods.ramAdvice(); } catch { return; }
  const gb = (mb) => { const g = mb / 1024; return g % 1 ? g.toFixed(1) : String(g); };
  const cur = Number(state.settings.memoryMb) || 0, hint = $('#mem-hint');
  const why = a.reasons.length ? ` (${a.reasons.join(', ')})` : '';
  const off = Math.abs(cur - a.mb) >= 1024;
  hint.innerHTML = `${esc(profileLabel())} needs about <b>${gb(a.mb)} GB</b>${esc(why)} · Your PC has ${a.pcGb} GB`
    + (off ? ` <button class="btn btn-ghost mem-use" data-mb="${a.mb}">Use ${gb(a.mb)} GB</button>` : ' <span class="mem-ok">✓ fits</span>')
    + (cur > a.mb + 2048 ? '<br><small>More than it needs makes Java pause longer to clean up – that can stutter.</small>' : '')
    + (a.capped ? '<br><small>Your PC has little memory for this – close other programs while you play.</small>' : '');
}
$('#mem-hint').addEventListener('click', async (e) => {
  const b = e.target.closest('.mem-use');
  if (!b) return;
  const mb = Math.min(Number($('#set-mem').max), Number(b.dataset.mb));
  $('#set-mem').value = mb;
  updateMem();
  await saveSettings({ memoryMb: mb });
  ramHint();
  toast(`Memory set to ${mb / 1024} GB`, 'ok');
});
$('#set-mem').addEventListener('change', () => setTimeout(ramHint, 50));
$('#set-mem').addEventListener('input', updateMem);
$('#set-mem').addEventListener('change', (e) => saveSettings({ memoryMb: Number(e.target.value) }));
$('#set-boost').addEventListener('change', async (e) => {
  await saveSettings({ fpsBoost: e.target.checked });
  renderBoostList();
  toast(e.target.checked ? 'FPS Boost on — performance mods install on next launch.' : 'FPS Boost off — performance mods are removed on next launch.');
});
$('#set-tune').addEventListener('change', (e) => saveSettings({ tuneOptions: e.target.checked }));
$('#set-far').addEventListener('change', async (e) => {
  await saveSettings({ farRender: e.target.checked });
  toast(e.target.checked ? 'Far Render on — Distant Horizons installs on next launch (not on 1.8.9).' : 'Far Render off — Distant Horizons is removed on next launch.');
});
$('#set-sounds').addEventListener('change', (e) => {
  window.sfx.enabled = e.target.checked;
  saveSettings({ sounds: e.target.checked });
  $('#sound-list').classList.toggle('off', !e.target.checked);
  if (e.target.checked) window.sfx.show('rare'); // a little sample
});
$('#sound-list').addEventListener('change', (e) => {
  const box = e.target.closest('[data-snd]');
  if (!box) return;
  const off = new Set(state.settings.soundOff || []);
  if (box.checked) off.delete(box.dataset.snd); else off.add(box.dataset.snd);
  window.sfx.off = off;
  saveSettings({ soundOff: [...off] });
  box.closest('.snd-row').classList.toggle('muted', !box.checked);
  // a little sample of what was switched on
  if (box.checked) soundSample(box.dataset.snd);
});

/**
 * 2.28 Settings → Sounds: New (recorded) or Legacy (the synth sounds from before 2.28), a main volume and a volume per
 * group. Legacy reaches the game through game.js (no recordings copied for the mod).
 */
function soundUi(s) {
  const STYLE_NOTE = {
    new: 'Real recorded sounds – in the launcher and in game (minigames, emote sounds and emote music).',
    legacy: 'The sounds from before 2.28, made by the launcher and the game themselves. In game from the next start.',
  };
  const style = s.soundStyle === 'legacy' ? 'legacy' : 'new';
  window.sfx.legacy = style === 'legacy';
  window.sfx.master = (s.soundMaster ?? 100) / 100;
  window.sfx.level = Object.fromEntries(Object.entries(s.soundLevel || {}).map(([k, v]) => [k, v / 100]));
  $$('#snd-style button').forEach((b) => b.classList.toggle('active', b.dataset.style === style));
  $('#snd-style-note').textContent = STYLE_NOTE[style];
  const m = $('#snd-master');
  m.value = s.soundMaster ?? 100;
  rangeFill(m); $('#snd-master-val').textContent = `${m.value} %`;
  $$('[data-vol]').forEach((r) => {
    r.value = (s.soundLevel || {})[r.dataset.vol] ?? 100;
    rangeFill(r);
    r.nextElementSibling.textContent = `${r.value} %`;
  });
  $$('[data-snd]').forEach((b) => b.closest('.snd-row').classList.toggle('muted', !b.checked));
}
function rangeFill(r) { r.style.setProperty('--p', ((r.value - r.min) / (r.max - r.min)) * 100 + '%'); }
function soundSample(group) {
  const sfx = window.sfx;
  if (group === 'open') sfx.open(window.Seasonal && window.Seasonal.current() ? window.Seasonal.current().id : null);
  else if (group === 'celebrate') sfx.show('rare');
  else if (group === 'apex') sfx.show('apex');
  else if (group === 'plus') sfx.plus('count');
  else if (group === 'ui') sfx.ui('equip');
  else if (group === 'wheel' && window.WheelUI && window.WheelUI.sample) window.WheelUI.sample();
  else sfx.show('rare');
}
$('#snd-style').addEventListener('click', (e) => {
  const b = e.target.closest('[data-style]');
  if (!b) return;
  const legacy = b.dataset.style === 'legacy';
  if (legacy === window.sfx.legacy) return;
  saveSettings({ soundStyle: b.dataset.style });
  soundUi({ ...state.settings, soundStyle: b.dataset.style });
  window.sfx.show('rare'); // hear the difference
});
$('#sound-list').addEventListener('input', (e) => {
  const r = e.target;
  if (r.id === 'snd-master') { window.sfx.master = r.value / 100; $('#snd-master-val').textContent = `${r.value} %`; }
  else if (r.dataset.vol) { window.sfx.level[r.dataset.vol] = r.value / 100; r.nextElementSibling.textContent = `${r.value} %`; }
  else return;
  rangeFill(r);
});
$('#sound-list').addEventListener('change', (e) => {
  const r = e.target;
  if (r.id === 'snd-master') { saveSettings({ soundMaster: +r.value }); soundSample('celebrate'); }
  else if (r.dataset.vol) {
    saveSettings({ soundLevel: { ...(state.settings.soundLevel || {}), [r.dataset.vol]: +r.value } });
    if (+r.value > 0) soundSample(r.dataset.vol);
  }
});

// soft plops for the interface: buttons, cards and tabs plop, switches pop on and off (Play has its own)
document.addEventListener('click', (e) => {
  const el = e.target.closest('button, a, .nav-item, .shop-item, .cos-card, .mod-card, .pack-card');
  if (!el || el.disabled || el.closest('#play-btn') || el.closest('[data-quiet]')) return; // the sound picker plays its own
  window.sfx.ui('click');
}, true);
document.addEventListener('change', (e) => {
  if (e.target.matches('input[type=checkbox]') && e.target.id !== 'set-sounds') window.sfx.ui(e.target.checked ? 'on' : 'off');
}, true);
$('#set-java').addEventListener('change', (e) => saveSettings({ javaPath: e.target.value.trim() }));
$('#apply-preset').addEventListener('click', async () => {
  await api.app.applyFpsPreset();
  toast(`FPS preset applied to ${state.settings.version}`);
});
$$('[data-folder]').forEach((b) => b.addEventListener('click', () => api.app.openFolder(b.dataset.folder)));

$('#server-connect').addEventListener('click', async () => {
  const btn = $('#server-connect');
  btn.disabled = true;
  await saveSettings({ serverUrl: $('#set-server').value.trim() });
  const s = await refreshAccount(true);
  btn.disabled = false;
  applyCapeToViewers();
  toast(s.online ? 'Connected to the Slime server' : s.error || 'Could not connect', s.online ? 'ok' : 'error');
});

async function refreshDiscordStatus() {
  if (window.DiscordLink) DiscordLink.render();
  const st = await api.discord.status().catch(() => null);
  if (!st) return;
  const el = $('#discord-status');
  el.textContent = !st.enabled ? 'Off.'
    : !st.configured ? 'Discord status is not set up.'
      : st.error ? st.error
      : st.connected ? 'Connected – your Discord profile shows Slime Client.' : 'Waiting for Discord to be running…';
  el.style.color = st.enabled && st.connected ? 'var(--accent)' : '';
}
$('#set-discord').addEventListener('change', async (e) => {
  await saveSettings({ discordRpc: e.target.checked });
  setTimeout(refreshDiscordStatus, 1200);
});
$('#discord-save').addEventListener('click', async () => {
  await saveSettings({ discordClientId: $('#set-discord-id').value.trim() });
  toast('Discord status updated');
  setTimeout(refreshDiscordStatus, 1500);
});

async function grant(plus) {
  const name = $('#grant-name').value.trim();
  const points = Number($('#grant-points').value) || 0;
  if (!name) return toast('Enter a Minecraft name first.', 'error');
  if (!plus && !points) return toast('Enter how many points to give.', 'error');
  try {
    const u = await api.account.grant(name, plus ? 0 : points, plus ? true : undefined);
    toast(plus ? `${u.name} now has Slime+` : `${u.name} now has ${pts(u.points)} Slimepoints`);
    $('#grant-points').value = '';
    refreshAccount();
  } catch (e) {
    toast(cleanError(e), 'error');
  }
}
$('#grant-points-btn').addEventListener('click', () => grant(false));
$('#grant-plus-btn').addEventListener('click', () => grant(true));

// Owner: every reward animation, played for a look only (nothing is bought, given or counted).
function rewardTests() {
  const c = state.catalog || {};
  const types = ['companions', 'wings', 'capes', 'shields', 'bandanas', 'auras', 'deaths'];
  const first = (pred) => { for (const t of types) { const i = (c[t] || []).find(pred); if (i) return [t, i]; } return null; };
  const tests = [['Daily bonus', () => celebrateDaily(150)]];
  for (const r of ['rare', 'epic', 'legendary', 'mythic', 'ultra']) {
    const hit = first((i) => i.rarity === r && !isChosen(types.find((t) => (c[t] || []).includes(i)), i));
    if (hit) tests.push([`${r[0].toUpperCase()}${r.slice(1)} cosmetic`, () => celebratePurchase(hit[0], hit[1])]);
  }
  const chosenItem = first((i) => i.id === 'chosen');
  if (chosenItem) tests.push(['The Chosen One item', () => celebratePurchase(chosenItem[0], chosenItem[1])]);
  const capri = (c.companions || []).find((i) => i.kind === 'capri');
  if (capri) {
    tests.push(['Capri (ULTRA pet – breach)', () => celebratePurchase('companions', capri)]);
    tests.push(['Capri gift received', () => celebrateGiftReceived('companions', capri, 'Steve')]);
  }
  for (const b of c.bundles || []) tests.push([`${b.name}`, () => celebrateBundle(b)]);
  // 2.28: the holiday bundle shows, even outside their holiday (a stand-in when the catalog has no such bundle)
  for (const [id, name] of [['xmasbundle', 'Christmas'], ['hallobundle', 'Halloween'], ['easterbundle', 'Easter'], ['oktobundle', 'Oktoberfest'], ['nybundle', 'New Year 2027']]) {
    const b = (c.bundles || []).find((x) => x.id === id) || { id, name: `${name} Bundle`, rarity: 'limited', items: [] };
    tests.push([`Holiday · ${name} bundle bought`, () => celebrateBundle(b)]);
  }
  tests.push(['Slime+', () => celebratePlus()]);
  for (const [id, lvl] of [['collector_rare', 1], ['beta', 2], ['plus', 3], ['millionaire', 4], ['collector_ultra', 5]]) {
    tests.push([`New badge · level ${lvl} (${badgeDef(id).name})`, () => celebrateBadge(id)]);
  }
  const gift = first((i) => i.rarity === 'mythic');
  if (gift) {
    tests.push(['Gift sent', () => celebrateGiftSent(gift[0], gift[1], 'Steve')]);
    tests.push(['Gift received', () => celebrateGiftReceived(gift[0], gift[1], 'Steve')]);
  }
  if (chosenItem) tests.push(['Chosen gift received', () => celebrateGiftReceived(chosenItem[0], chosenItem[1], 'Steve')]);
  const bundle = (c.bundles || [])[0];
  if (bundle) tests.push(['Bundle gift received', () => celebrateGiftReceived('bundle', bundle, 'Steve')]);
  if (window.R && R.testCrate) {
    for (const t of ['slime', 'rare', 'epic', 'legendary', 'mythic', 'ultra']) tests.push([`Crate opening · ${t}`, () => R.testCrate(t)]);
    tests.push(['Apex Pass bought', () => R.testPass('unlock')]);
    tests.push(['Apex Pass gifted by owner', () => R.testPass('gifted')]);
    tests.push(['Pass milestone', () => R.testPass('milestone')]);
    tests.push(['Pass level 100 (Apex Master)', () => R.testPass('mega')]);
    const fin = { blossom: ['wings', 'blossomwings'], tech: ['wings', 'thrusterwings'], acid: ['capes', 'toxicwaste'], demon: ['wings', 'demonwings'] };
    const label = { blossom: 'Cherry Blossom', tech: 'Tech', acid: 'Acid', demon: 'Demon' };
    for (const [k, [t, id]] of Object.entries(fin)) {
      const it = (c[t] || []).find((i) => i.id === id) || { id, name: id };
      tests.push([`Apex finale · ${label[k]} bundle`, () => R.finale(k, it)]);
    }
  }
  return tests;
}
function fillRewardTests() {
  const sel = $('#otest-show');
  if (sel.options.length || !state.catalog) return;
  rewardTests().forEach(([label], i) => sel.append(new Option(label, String(i))));
}
$('#otest-btn').addEventListener('click', () => {
  const t = rewardTests()[Number($('#otest-show').value) || 0];
  if (t) t[1]();
});
// one after the other: the next starts when the current one is closed (click) or ends by itself
$('#otest-all').addEventListener('click', async () => {
  const btn = $('#otest-all');
  if (btn.disabled) return;
  btn.disabled = true;
  try {
    for (const [, play] of rewardTests()) {
      play();
      await new Promise((r) => setTimeout(r, 400));
      const visible = (sel) => { const el = document.querySelector(sel); return el && !el.hidden; };
      const busy = () => document.querySelector('#capri-breach') || document.querySelector('.crate-show') || visible('#celebrate') || visible('#pass-show') || visible('#apex-fx');
      while (busy()) await new Promise((r) => setTimeout(r, 250));
      await new Promise((r) => setTimeout(r, 600));
    }
  } finally {
    btn.disabled = false;
  }
});

// Owner gifts: any cosmetic or bundle, free – the receiver sees "Gifted by owner …".
function fillOwnerGifts() {
  const sel = $('#ogift-item');
  if (sel.options.length || !state.catalog) return;
  const groups = [['Bundles', (state.catalog.bundles || []).map((b) => ['bundle', b])],
    ...SHOP_SECTIONS.map(([type, label]) => [label, (state.catalog[type] || []).filter((i) => !i.variantOf && (i.price > 0 || i.rarity === 'exclusive')).map((i) => [type, i])])];
  const apex = SHOP_SECTIONS.flatMap(([type]) => (state.catalog[type] || []).filter((i) => i.apex).map((i) => [type, i]));
  if (apex.length) groups.push(['Apex Pass only (owner)', apex]);
  for (const [label, entries] of groups) {
    const og = document.createElement('optgroup');
    og.label = label;
    for (const [type, it] of entries) og.append(new Option(`${it.name} · ${it.rarity}`, `${serverType(type)}:${it.id}`));
    sel.append(og);
  }
}
$('#ogift-btn').addEventListener('click', async () => {
  const name = $('#ogift-name').value.trim();
  if (!name) return toast('Enter a Minecraft name first.', 'error');
  const [type, id] = $('#ogift-item').value.split(':');
  const btn = $('#ogift-btn');
  btn.classList.add('loading');
  try {
    const r = await api.account.adminGift(name, type, id);
    toast(`${r.to} got ${r.label} – gifted by owner`);
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
});

// Owner: the Apex Pass – gift it (they get the unlock show with "Gifted by owner"), take it back, or set a pass level.
async function ownerPass(action, btn) {
  const to = $('#opass-name').value.trim();
  if (!to) return toast('Enter a Minecraft name first.', 'error');
  const body = { to, action };
  if (action === 'level') {
    const lvl = Number($('#opass-level').value);
    if (!Number.isFinite(lvl) || $('#opass-level').value === '') return toast('Enter a level from 0 to 100.', 'error');
    body.level = lvl;
  }
  if (action === 'revoke' && (await askChoice({ title: `Take the Apex Pass from ${to}?`, text: 'Their Apex claims of this season are reset. Cosmetics they already claimed stay theirs.',
    choices: [{ value: 'yes', label: 'Revoke', sub: '', primary: true }, { value: null, label: 'Cancel', sub: '' }] })) !== 'yes') return;
  btn.classList.add('loading');
  try {
    const r = await api.account.request('POST', '/api/admin/pass', body);
    if (r.account) { state.account = r.account; renderAccount(); }
    const res = r.result || {};
    toast(action === 'gift' ? `${res.to} has the Apex Pass now – gifted by owner` : action === 'revoke' ? `${res.to} no longer has the Apex Pass` : `${res.to} is on pass level ${res.pass ? res.pass.level : body.level} now`);
  } catch (e) {
    toast(cleanError(e), 'error');
  } finally {
    btn.classList.remove('loading');
  }
}
$('#opass-gift').addEventListener('click', (e) => ownerPass('gift', e.currentTarget));
$('#opass-revoke').addEventListener('click', (e) => ownerPass('revoke', e.currentTarget));
$('#opass-level-btn').addEventListener('click', (e) => ownerPass('level', e.currentTarget));

$('#logout-btn').addEventListener('click', async () => {
  await api.auth.logout();
  state.profile = null;
  state.account = null;
  $('#app').classList.add('hidden');
  $('#login').classList.remove('hidden');
  go('home');
  toast('Signed out');
});

// ===================================================================== launcher updates
// The card shows up when a new Slime Client version is published: Update → download → Restart.
let updateDismissed = null; // version the player closed the card for
let updateStatus = { state: 'idle' };

function renderUpdate(s = updateStatus) {
  updateStatus = s;
  const card = $('#update-card'), btn = $('#update-btn');
  const show = s.state === 'available' || s.state === 'downloading' || s.state === 'ready';
  card.classList.toggle('hidden', !show || (s.state === 'available' && updateDismissed === s.version));
  if (!show) return;
  $('#update-bar').classList.toggle('hidden', s.state !== 'downloading');
  $('#update-fill').style.width = `${s.percent || 0}%`;
  if (s.state === 'available') {
    $('#update-title').textContent = `Update available · ${s.version}`;
    $('#update-sub').textContent = s.error ? `Download failed – ${s.error}` : 'One click and Slime Client is up to date.';
    btn.textContent = 'Update';
    btn.disabled = false;
  } else if (s.state === 'downloading') {
    $('#update-title').textContent = `Downloading ${s.version}`;
    $('#update-sub').textContent = `${s.percent || 0}% – you can keep using the launcher`;
    btn.textContent = 'Update';
    btn.disabled = true;
  } else {
    $('#update-title').textContent = `Slime Client ${s.version} is ready`;
    $('#update-sub').textContent = state.running ? 'Close Minecraft first, then restart the launcher.' : 'Restart to finish the update.';
    btn.textContent = 'Restart';
    btn.disabled = state.running;
  }
}

$('#update-btn').addEventListener('click', async () => {
  if (updateStatus.state === 'available') renderUpdate(await api.update.download());
  else if (updateStatus.state === 'ready' && !state.running) {
    $('#update-sub').textContent = 'Installing – Slime Client starts again in a moment…';
    $('#update-btn').disabled = true;
    api.update.install();
  }
});
$('#update-later').addEventListener('click', () => {
  updateDismissed = updateStatus.version;
  $('#update-card').classList.add('hidden');
});
api.update.onStatus(renderUpdate);
api.update.status().then(renderUpdate);

// ===================================================================== what's new (Settings)
// tools/changelog.json → changelog.js (tools/gen-changelog.py), the same list as in game (More → What's new)
(function renderChangelog() {
  const list = $('#changelog-list'), log = window.SLIME_CHANGELOG || [];
  if (!list) return;
  if (!log.length) { $('#changelog-card').classList.add('hidden'); return; }
  list.innerHTML = log.map((e, i) => `
    <div class="cl-version${i === 0 ? ' newest' : ''}">
      <div class="cl-head"><span class="cl-pill">${esc(e.version)}</span>${i === 0 ? '<span class="cl-new">Newest</span>' : ''}<small>${esc(e.date)}</small></div>
      <ul>${e.changes.map((c) => `<li>${esc(c)}</li>`).join('')}</ul>
    </div>`).join('');
})();
api.game.onExit(() => renderUpdate());

boot();
