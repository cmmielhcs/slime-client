/* Slime Client – 2.31: Settings → "Switching from another client?". Finds the options.txt of Lunar Client, Feather /
   Dawn, NoRisk Client, the Modrinth App, CurseForge, Prism and the vanilla launcher (also used by Badlion), and copies
   the player's keybinds, FOV, GUI scale, sensitivity, sounds and the like into every Slime version. Resource packs,
   servers, worlds and accounts are never touched. Before writing, each instance's options.txt is saved, so it can be
   undone. New versions created later start with the imported settings too (imported-options.txt, see ensureOptions). */
const fs = require('fs');
const path = require('path');
const os = require('os');
const { app } = require('electron');
const { paths } = require('./store');

const appData = () => app.getPath('appData');
const home = () => os.homedir();
const SEED = () => path.join(paths.root, 'imported-options.txt');
const BACKUP = '.slime-settings-backup';
// old Slime instances (1.8.9 …) use another key format and are left alone
const oldMc = (k) => /^1\.([0-9]|1[0-2])(\.|$)/.test(k);

function readMap(file) {
  const map = new Map();
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    const i = line.indexOf(':');
    if (i > 0) map.set(line.slice(0, i), line.slice(i + 1));
  }
  return map;
}
const statSafe = (f) => { try { const s = fs.statSync(f); return s.isFile() && s.size > 0 ? s : null; } catch { return null; } };
const dirs = (d) => { try { return fs.readdirSync(d, { withFileTypes: true }).filter((e) => e.isDirectory()).map((e) => e.name); } catch { return []; } };

/** A few values shown on the card, so the player recognises their own setup. */
function summary(m) {
  const key = (k) => {
    let v = m.get(`key_key.${k}`);
    if (v && /^-?\d+$/.test(v)) v = LWJGL2[v];
    return v ? v.replace(/^key\.(keyboard|mouse)\./, '').replace(/^(left|right)\./, '') : null;
  };
  const fov = Number(m.get('fov'));
  const gui = m.get('guiScale');
  return { inventory: key('inventory'), drop: key('drop'), sprint: key('sprint'), fov: Number.isFinite(fov) ? Math.round(70 + 40 * fov) : null,
    gui: gui == null ? null : gui === '0' ? 'Auto' : gui, sens: m.has('mouseSensitivity') ? Math.round(Number(m.get('mouseSensitivity')) * 200) : null };
}

/** Feather (and Dawn, its successor) keep the game folder in settings.json → mcPath; it is .minecraft unless changed. */
function featherGameDirs() {
  const out = [];
  for (const name of ['.feather', '.dawn', 'Dawn', 'dawn', 'DawnClient', '.dawnclient', 'Dawn Launcher']) {
    const base = path.join(appData(), name);
    let mc = null;
    try { mc = JSON.parse(fs.readFileSync(path.join(base, 'settings.json'), 'utf8')).mcPath; } catch {}
    const client = /dawn/i.test(name) ? 'Dawn Client' : 'Feather Client';
    if (mc) out.push({ client, dir: path.normalize(mc) });
    // profiles kept in the client's own folder
    for (const sub of ['profiles', 'instances', 'game']) for (const p of dirs(path.join(base, sub))) out.push({ client, dir: path.join(base, sub, p), profile: p });
    if (statSafe(path.join(base, 'options.txt'))) out.push({ client, dir: base });
  }
  return out;
}

/** Every options.txt of another client on this PC, newest first. */
function scan() {
  const found = [];
  const add = (client, dir, profile) => {
    const file = path.join(dir, 'options.txt');
    const st = statSafe(file);
    if (!st) return;
    let keys = 0, sum = null;
    try {
      const m = readMap(file);
      keys = [...m.keys()].filter((k) => k.startsWith('key_')).length;
      sum = summary(m);
    } catch { return; }
    if (!keys) return;
    found.push({ id: path.resolve(file), client, profile: profile || '', at: st.mtimeMs, keys, ...sum });
  };
  const profiles = (client, base, inner = '') => { for (const p of dirs(base)) add(client, path.join(base, p, inner), p); };

  profiles('Lunar Client', path.join(home(), '.lunarclient', 'profiles'));
  for (const f of featherGameDirs()) add(f.client, f.dir, f.profile);
  profiles('NoRisk Client', path.join(appData(), 'norisk', 'NoRiskClientV3', 'data', 'profiles'));
  profiles('NoRisk Client', path.join(appData(), 'norisk', 'data', 'profiles'));
  profiles('Modrinth App', path.join(appData(), 'ModrinthApp', 'profiles'));
  profiles('Modrinth App', path.join(appData(), 'com.modrinth.theseus', 'profiles'));
  profiles('CurseForge', path.join(home(), 'curseforge', 'minecraft', 'Instances'));
  for (const inner of ['.minecraft', 'minecraft']) profiles('Prism Launcher', path.join(appData(), 'PrismLauncher', 'instances'), inner);
  add('Minecraft Launcher', path.join(appData(), '.minecraft'));

  // one entry per file: .minecraft is shared by the vanilla launcher, Badlion and (by default) Feather
  const byId = new Map();
  for (const f of found) {
    const o = byId.get(f.id);
    if (!o) byId.set(f.id, f);
    else if (!o.client.split(' / ').includes(f.client)) o.client = `${f.client} / ${o.client}`;
  }
  for (const f of byId.values()) {
    if (f.id === path.resolve(path.join(appData(), '.minecraft', 'options.txt')) && fs.existsSync(path.join(appData(), 'Badlion Client'))) f.client += ' / Badlion';
  }
  return [...byId.values()].sort((a, b) => b.at - a.at);
}

// ------------------------------------------------------------------ what gets copied
const VIDEO = ['fov', 'guiScale', 'gamma', 'renderDistance', 'simulationDistance', 'maxFps', 'enableVsync', 'graphicsMode', 'renderClouds',
  'particles', 'entityShadows', 'ao', 'biomeBlendRadius', 'mipmapLevels', 'fovEffectScale', 'screenEffectScale', 'bobView', 'attackIndicator',
  'chatScale', 'chatWidth', 'chatHeightFocused', 'chatHeightUnfocused', 'chatOpacity', 'chatLineSpacing', 'textBackgroundOpacity',
  'backgroundForChatOnly', 'showSubtitles', 'damageTiltStrength', 'darknessEffectScale', 'glintStrength', 'glintSpeed', 'hideLightningFlashes',
  'menuBackgroundBlurriness', 'entityDistanceScaling', 'cloudRange', 'prioritizeChunkUpdates', 'highContrast', 'darkMojangStudiosBackground'];
// settings that mean the same in 1.8 – 1.12 (their other video options have changed)
const VIDEO_OLD = ['fov', 'guiScale', 'gamma', 'renderDistance', 'maxFps', 'bobView', 'chatScale', 'chatWidth', 'chatOpacity', 'chatHeightFocused', 'chatHeightUnfocused'];
const CONTROLS = ['mouseSensitivity', 'invertYMouse', 'rawMouseInput', 'discrete_mouse_scroll', 'mouseWheelSensitivity', 'autoJump', 'toggleCrouch',
  'toggleSprint', 'mainHand', 'lang', 'chatVisibility', 'chatColors', 'chatLinks', 'chatLinksPrompt', 'narrator', 'advancedItemTooltips',
  'pauseOnLostFocus', 'heldItemTooltips', 'autoSuggestions', 'reducedDebugInfo', 'showAutosaveIndicator', 'chatDelay', 'hideMatchedNames',
  'notificationDisplayTime', 'operatorItemsTab', 'sprintWindow'];
const isSound = (k) => k.startsWith('soundCategory_') || k === 'soundDevice' || k === 'directionalAudio';
const isSkin = (k) => k.startsWith('modelPart_');

// LWJGL 2 key codes (Minecraft 1.8 – 1.12 write numbers) → today's names
const LWJGL2 = (() => {
  const m = { 1: 'escape', 12: 'minus', 13: 'equal', 14: 'backspace', 15: 'tab', 26: 'left.bracket', 27: 'right.bracket', 28: 'enter',
    29: 'left.control', 39: 'semicolon', 40: 'apostrophe', 41: 'grave.accent', 42: 'left.shift', 43: 'backslash', 51: 'comma', 52: 'period',
    53: 'slash', 54: 'right.shift', 55: 'keypad.multiply', 56: 'left.alt', 57: 'space', 58: 'caps.lock', 69: 'num.lock', 70: 'scroll.lock',
    71: 'keypad.7', 72: 'keypad.8', 73: 'keypad.9', 74: 'keypad.subtract', 75: 'keypad.4', 76: 'keypad.5', 77: 'keypad.6', 78: 'keypad.add',
    79: 'keypad.1', 80: 'keypad.2', 81: 'keypad.3', 82: 'keypad.0', 83: 'keypad.decimal', 87: 'f11', 88: 'f12', 156: 'keypad.enter',
    157: 'right.control', 181: 'keypad.divide', 183: 'print.screen', 184: 'right.alt', 197: 'pause', 199: 'home', 200: 'up', 201: 'page.up',
    203: 'left', 205: 'right', 207: 'end', 208: 'down', 209: 'page.down', 210: 'insert', 211: 'delete', 219: 'left.win', 220: 'right.win', 221: 'menu' };
  '1234567890'.split('').forEach((c, i) => { m[2 + i] = c; });
  'qwertyuiop'.split('').forEach((c, i) => { m[16 + i] = c; });
  'asdfghjkl'.split('').forEach((c, i) => { m[30 + i] = c; });
  'zxcvbnm'.split('').forEach((c, i) => { m[44 + i] = c; });
  for (let i = 0; i < 10; i++) m[59 + i] = `f${i + 1}`;
  const out = {};
  for (const [k, v] of Object.entries(m)) out[k] = `key.keyboard.${v}`;
  Object.assign(out, { 0: 'key.keyboard.unknown', '-100': 'key.mouse.left', '-99': 'key.mouse.right', '-98': 'key.mouse.middle' });
  for (let b = 3; b < 8; b++) out[String(-100 + b)] = `key.mouse.${b + 1}`;
  return out;
})();

/** The lines of `file` that are imported, already in today's format. */
function pick(file, what = {}) {
  const src = readMap(file);
  const old = (Number(src.get('version')) || 0) < 1139; // before 1.13
  const want = { keys: what.keys !== false, video: what.video !== false, controls: what.controls !== false };
  const out = new Map();
  for (const [k, v] of src) {
    if (k.startsWith('key_')) {
      if (!want.keys) continue;
      let val = v;
      if (/^-?\d+$/.test(v)) { val = LWJGL2[v]; if (!val) continue; }
      if (!/^key\.(keyboard|mouse)\./.test(val)) continue;
      out.set(k, val);
    } else if (want.video && (old ? VIDEO_OLD : VIDEO).includes(k)) out.set(k, v);
    else if (want.controls && (CONTROLS.includes(k) || isSound(k) || isSkin(k))) out.set(k, k === 'lang' ? v.toLowerCase() : v);
  }
  // old versions save the brightness slider and chat visibility the same way, but sensitivity also stays 0..1 – nothing to convert
  return out;
}

/** Slime instances that get the import (versions and packs that have been started once). */
function targets() {
  const list = [];
  for (const [dir, prefix] of [['instances', ''], ['packs', 'pack:']]) {
    for (const n of dirs(path.join(paths.root, dir))) {
      if (!prefix && oldMc(n)) continue;
      const file = path.join(paths.root, dir, n, 'options.txt');
      if (statSafe(file)) list.push({ key: prefix + n, file });
    }
  }
  return list;
}

function writeMerged(file, picked) {
  const map = fs.existsSync(file) ? readMap(file) : new Map();
  for (const [k, v] of picked) map.set(k, v);
  fs.writeFileSync(file, [...map].map(([k, v]) => `${k}:${v}`).join('\n') + '\n');
}

/** Copies the chosen client's settings into every Slime version. */
function importFrom(id, what) {
  const file = path.resolve(String(id || ''));
  if (path.basename(file) !== 'options.txt' || !statSafe(file)) throw new Error('That settings file is gone.');
  if (file.startsWith(path.resolve(paths.root) + path.sep)) throw new Error('These are Slime Client settings already.');
  const picked = pick(file, what);
  if (!picked.size) throw new Error('Nothing to import from that file.');
  const done = [];
  for (const t of targets()) {
    try {
      const bak = path.join(path.dirname(t.file), BACKUP);
      fs.mkdirSync(bak, { recursive: true });
      // a second import keeps the first backup: Undo always goes back to the settings from before any import
      const saved = path.join(bak, 'options-before-import.txt');
      if (!statSafe(saved)) fs.copyFileSync(t.file, saved);
      writeMerged(t.file, picked);
      done.push(t.key);
    } catch (e) { console.warn('[import]', t.key, e.message); }
  }
  // versions made later start with these too
  fs.writeFileSync(SEED(), [...picked].map(([k, v]) => `${k}:${v}`).join('\n') + '\n');
  const keys = [...picked.keys()].filter((k) => k.startsWith('key_')).length;
  console.log(`[import] ${picked.size} settings (${keys} keys) from ${file} into ${done.length} instances`);
  return { settings: picked.size, keys, instances: done.length, inventory: picked.get('key_key.inventory') || null };
}

/** Puts back what every instance had before the last import. */
function undo() {
  let n = 0;
  for (const t of targets()) {
    const bak = path.join(path.dirname(t.file), BACKUP, 'options-before-import.txt');
    if (!statSafe(bak)) continue;
    try { fs.copyFileSync(bak, t.file); fs.rmSync(bak, { force: true }); n++; } catch {}
  }
  try { fs.rmSync(SEED(), { force: true }); } catch {}
  return { instances: n };
}

function canUndo() {
  return fs.existsSync(SEED()) || targets().some((t) => statSafe(path.join(path.dirname(t.file), BACKUP, 'options-before-import.txt')));
}

/** For ensureOptions: lines a brand new instance gets on top of the Slime defaults. */
function seed() {
  try { return readMap(SEED()); } catch { return null; }
}

/** A file the player picked by hand (any other launcher). */
function describe(file) {
  const st = statSafe(file);
  if (!st) throw new Error('That file is empty.');
  const m = readMap(file);
  const keys = [...m.keys()].filter((k) => k.startsWith('key_')).length;
  if (!keys) throw new Error('That is not a Minecraft options.txt.');
  return { id: path.resolve(file), client: 'Other client', profile: path.basename(path.dirname(file)), at: st.mtimeMs, keys, ...summary(m) };
}

module.exports = { scan, importFrom, undo, canUndo, seed, pick, describe };
