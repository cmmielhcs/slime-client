// 2.26: cloud backup. Puts the player's settings on the Slime server and brings them back on any PC:
//  - the launcher's own settings (colours, font, memory, FPS Boost choices, cosmetics, seasonal looks …)
//  - per version / modpack: the mod's settings (modules, HUD layout, emote wheel, waypoints, Pack Mixer + presets)
//    and the keybinds from options.txt (only the key_ lines – video settings stay per PC).
// Never the Slime account file (it holds the session) or anything else. Restoring first copies what is there now to
// <root>/backup-before-restore/<time>/, so a restore can be undone by hand.
const fs = require('fs');
const path = require('path');
const os = require('os');
const store = require('./store');

const LAUNCHER_KEYS = ['theme', 'font', 'memoryMb', 'fpsBoost', 'boostOff', 'farRender', 'tuneOptions', 'afterLaunch', 'discordRpc', 'cosmetics', 'seasonal', 'cloudBackup', 'sounds', 'soundOff', 'soundStyle', 'soundLevel', 'soundMaster','background', 'startIntro'];
const MOD_FILES = ['slimeclient.json', 'slimeclient-emotewheel.json', 'slimeclient-packmix.json', 'slimeclient-waypoints.json', 'slimeclient-sortlayout.json'];
const PRESET_DIR = 'slimeclient-packmix-presets';
const MAX_FILE = 256 * 1024;

/** Every version / modpack folder: [key, dir]. */
function places() {
  const out = [];
  for (const [kind, prefix] of [['instances', ''], ['packs', 'pack:']]) {
    let names = [];
    try { names = fs.readdirSync(path.join(store.paths.root, kind), { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name); } catch {}
    for (const n of names) if (/^[\w.-]{1,60}$/.test(n)) out.push([prefix + n, path.join(store.paths.root, kind, n)]);
  }
  return out;
}
const readSmall = (f) => { try { const st = fs.statSync(f); return st.isFile() && st.size <= MAX_FILE ? fs.readFileSync(f, 'utf8') : null; } catch { return null; } };

/** What goes up: { launcher: {…}, files: { "<version>/<file>": text } }. */
function collect() {
  const s = store.load();
  const launcher = {};
  for (const k of LAUNCHER_KEYS) if (s[k] !== undefined) launcher[k] = s[k];
  const files = {};
  for (const [key, dir] of places()) {
    const cfg = path.join(dir, 'config');
    for (const f of MOD_FILES) { const t = readSmall(path.join(cfg, f)); if (t !== null) files[`${key}/${f}`] = t; }
    try {
      for (const f of fs.readdirSync(path.join(cfg, PRESET_DIR)).filter((x) => /^[\w .()-]{1,80}\.json$/.test(x))) {
        const t = readSmall(path.join(cfg, PRESET_DIR, f));
        if (t !== null) files[`${key}/${PRESET_DIR}/${f}`] = t;
      }
    } catch {}
    const opts = readSmall(path.join(dir, 'options.txt'));
    if (opts) {
      const keys = opts.split(/\r?\n/).filter((l) => /^key_[\w.]+:/.test(l));
      if (keys.length) files[`${key}/options.keys`] = keys.join('\n');
    }
  }
  return { launcher, files };
}

/** Writes a backup into place. Returns { versions, files }. */
function restore(data) {
  if (!data || typeof data !== 'object') throw new Error('That backup is empty.');
  const root = store.paths.root;
  const safety = path.join(root, 'backup-before-restore', new Date().toISOString().replace(/[:.]/g, '-'));
  const keep = (file) => {
    if (!fs.existsSync(file)) return;
    const to = path.join(safety, path.relative(root, file));
    fs.mkdirSync(path.dirname(to), { recursive: true });
    fs.copyFileSync(file, to);
  };
  // the launcher's settings
  const patch = {};
  for (const k of LAUNCHER_KEYS) if (data.launcher && data.launcher[k] !== undefined) patch[k] = data.launcher[k];
  keep(path.join(root, 'launcher-settings.json'));
  if (Object.keys(patch).length) store.save(patch);
  // the files, each into its version's folder
  const versions = new Set();
  let n = 0;
  for (const [k, text] of Object.entries(data.files || {})) {
    const m = /^(pack:)?([\w.-]{1,60})\/(.+)$/.exec(k);
    if (!m || typeof text !== 'string') continue;
    const dir = path.join(root, m[1] ? 'packs' : 'instances', m[2]);
    const rest = m[3];
    let target;
    if (rest === 'options.keys') target = path.join(dir, 'options.txt');
    else if (MOD_FILES.includes(rest)) target = path.join(dir, 'config', rest);
    else if (new RegExp(`^${PRESET_DIR}/[\\w .()-]{1,80}\\.json$`).test(rest)) target = path.join(dir, 'config', ...rest.split('/'));
    else continue;
    if (path.relative(root, target).startsWith('..')) continue;
    keep(target);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    if (rest === 'options.keys') {
      if (!fs.existsSync(target)) try { require('./game').ensureOptions((m[1] || '') + m[2]); } catch {}
      // only the keybinds change; a version that was never started gets them on top of the Slime defaults later
      const old = fs.existsSync(target) ? fs.readFileSync(target, 'utf8').split(/\r?\n/).filter((l) => l && !/^key_[\w.]+:/.test(l)) : [];
      fs.writeFileSync(target, [...old, ...text.split(/\r?\n/).filter((l) => /^key_[\w.]+:/.test(l))].join('\n') + '\n');
    } else fs.writeFileSync(target, text);
    versions.add((m[1] || '') + m[2]);
    n++;
  }
  return { versions: [...versions], files: n, safety: fs.existsSync(safety) ? safety : null };
}

const device = () => `${os.hostname()}`.slice(0, 40);
module.exports = { collect, restore, device };
