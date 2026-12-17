// Persistent launcher settings and the shared data directory layout.
const fs = require('fs');
const path = require('path');
const os = require('os');
const { app } = require('electron');

// SLIME_ROOT lets dev runs (screenshots, tests) keep their data out of the real launcher folder.
// the offline edition keeps its own folder, so its unlocked owner account never mixes with the online one
const ROOT = process.env.SLIME_ROOT && !app.isPackaged ? process.env.SLIME_ROOT : path.join(app.getPath('appData'), require('./edition').offline ? '.slimeclient-offline' : '.slimeclient');
const FILE = path.join(ROOT, 'launcher-settings.json');

const totalGb = Math.floor(os.totalmem() / 1024 ** 3);

// The shared Slime server everyone connects to (Fly.io). Older installs defaulted to a server on
// their own PC; those are moved over, since a local server only ever sees its own player.
const HOSTED_SERVER = 'https://slime-server-ayman.fly.dev';
const OLD_LOCAL_DEFAULT = 'http://localhost:8787';

const DEFAULTS = {
  version: '1.21.1',
  pack: null, // the selected modpack's id – Play starts it instead of the version
  questWeek: null, // the weekly quests the new-week show last ran for
  memoryMb: totalGb >= 16 ? 6144 : totalGb >= 8 ? 4096 : 2048,
  fpsBoost: true,
  boostOff: [], // FPS Boost mods (Modrinth slugs) the player switched off one by one
  farRender: false,
  tuneOptions: true,
  afterLaunch: 'hide', // 'hide' | 'keep'
  javaPath: '',
  serverUrl: process.env.SLIME_SERVER || HOSTED_SERVER,
  slimeAccount: null, // last known Slime account (rank, points, owned) for offline use
  discordRpc: true,
  cloudBackup: true, // 2.26: back the settings up to the Slime server after playing
  seasonal: true, // 2.26: holiday looks (Christmas, Halloween, Easter, Oktoberfest, New Year)
  soundOff: [], // 2.26: sound groups switched off one by one ('open', 'celebrate', 'apex', 'plus', 'ui', 'wheel')
  soundStyle: 'new', // 2.28: 'new' = the recorded sounds, 'legacy' = the synthesised ones from before 2.28 (launcher and game)
  soundLevel: {}, // 2.28: volume per sound group in percent (0–100, missing = 100)
  soundMaster: 100, // 2.28: all launcher sounds, in percent
  sharePack: false, // 2.26.2: friends see and copy the modpack you play (off until you turn it on)
  background: 'slime', // 2.26: the launcher's animated background (renderer/backgrounds.js)
  startIntro: 'core', // 2.30: start animation – 'core' | 'sweet' | 'time' | 'off' (renderer/startintro.js)
  launcherPerf: 'normal', // 2.41: launcher performance – 'low' (weak PCs, nothing animated) | 'normal' | 'high' (every effect) – renderer/perf.js
  discordClientId: '',
  clientTour: 'new', // 2.30.1: 'new' = offer the client tour, 'done' / 'skipped' = answered, 'old' = was here before the tour
  cosmetics: { cape: 'slime', shield: 'none', wings: 'none', bandana: 'none', companion: 'none', death: 'none', aura: 'none', armor: 'none', capeOnElytra: true, companionLeft: false },
};

let cache = null;

function load() {
  if (cache) return cache;
  try {
    const saved = JSON.parse(fs.readFileSync(FILE, 'utf8'));
    // players from before 2.30.1 already know the launcher: no tour offer for them (Settings still has it)
    if (saved && !('clientTour' in saved)) saved.clientTour = 'old';
    cache = { ...DEFAULTS, ...saved };
    cache.cosmetics = { ...DEFAULTS.cosmetics, ...(cache.cosmetics || {}) };
    if (!process.env.SLIME_SERVER && (!cache.serverUrl || cache.serverUrl.replace(/\/+$/, '') === OLD_LOCAL_DEFAULT)) {
      cache.serverUrl = HOSTED_SERVER;
    }
  } catch {
    cache = structuredClone(DEFAULTS);
  }
  return cache;
}

function save(patch = {}) {
  const cur = load();
  Object.assign(cur, patch);
  fs.mkdirSync(ROOT, { recursive: true });
  fs.writeFileSync(FILE, JSON.stringify(cur, null, 2));
  return cur;
}

const paths = {
  root: ROOT,
  // a Minecraft version (instances/<v>) or a modpack ("pack:<id>" → packs/<id>, see packs.js)
  instance: (v) => (String(v).startsWith('pack:') ? path.join(ROOT, 'packs', String(v).slice(5)) : path.join(ROOT, 'instances', v)),
  runtime: path.join(ROOT, 'runtime'),
  accounts: path.join(ROOT, 'accounts.bin'),
};

module.exports = { load, save, paths, totalGb };
