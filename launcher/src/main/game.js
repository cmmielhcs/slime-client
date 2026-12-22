// Version list, Java runtime, Fabric install, FPS Boost and the actual game launch.
const fs = require('fs');
const path = require('path');
const { app } = require('electron');
const AdmZip = require('adm-zip');
const { Client } = require('minecraft-launcher-core');
const store = require('./store');
const modrinth = require('./modrinth');
const packs = require('./packs');
const { paths } = store;
const moddoctor = require('./moddoctor');
let stopping = false;

// Minecraft versions the Slime in-game mod supports → the jar built for them (26.1 hotfixes share one)
const SLIME_MOD_JARS = { '1.8.9': '1.8.9', '1.21.1': '1.21.1', '1.21.4': '1.21.4', '1.21.5': '1.21.5', '1.21.6': '1.21.8', '1.21.7': '1.21.8', '1.21.8': '1.21.8', '1.21.9': '1.21.10', '1.21.10': '1.21.10', '1.21.11': '1.21.11', '26.1': '26.1', '26.1.1': '26.1', '26.1.2': '26.1', '26.2': '26.2', '26.3': '26.3', '26.4': '26.4' };
const SLIME_MOD_VERSIONS = Object.keys(SLIME_MOD_JARS);
/** Versions that run on Legacy Fabric (its own loader meta, no Fabric API or extras). */
const LEGACY_FABRIC = ['1.8.9'];

// Performance mods FPS Boost installs (Modrinth slugs). Missing builds for a version are skipped. Each one can be
// switched off on its own (settings.boostOff); "needs": a mod that only works with another one goes with it.
const BOOST_MODS = [
  { slug: 'sodium', name: 'Sodium', why: 'Modern renderer, often 2-3x FPS' },
  { slug: 'sodium-extra', name: 'Sodium Extra', why: 'More video settings for Sodium', needs: 'sodium' },
  { slug: 'reeses-sodium-options', name: "Reese's Sodium Options", why: 'A cleaner video settings menu', needs: 'sodium' },
  { slug: 'lithium', name: 'Lithium', why: 'Faster game logic & physics' },
  { slug: 'c2me-fabric', name: 'C2ME', why: 'Faster chunk loading on all cores' },
  { slug: 'scalablelux', name: 'ScalableLux', why: 'Faster light updates' },
  { slug: 'ferrite-core', name: 'FerriteCore', why: 'Much lower memory use' },
  { slug: 'immediatelyfast', name: 'ImmediatelyFast', why: 'Faster HUD & text rendering' },
  { slug: 'entityculling', name: 'Entity Culling', why: 'Skips hidden entities' },
  { slug: 'obe', name: 'Optimized Block Entities', why: 'Chests, signs & beds render faster' },
  { slug: 'moreculling', name: 'More Culling', why: 'Skips hidden block faces' },
  { slug: 'badoptimizations', name: 'BadOptimizations', why: 'Lighter lightmap & sky work' },
  { slug: 'dynamic-fps', name: 'Dynamic FPS', why: 'Saves power when tabbed out' },
  { slug: 'modernfix', name: 'ModernFix', why: 'Faster loading, less memory' },
  { slug: 'debugify', name: 'Debugify', why: 'Fixes many vanilla bugs' },
  { slug: 'packet-fixer', name: 'Packet Fixer', why: 'No kicks from oversized packets' },
  { slug: 'fast-ip-ping', name: 'Fast IP Ping', why: 'Server list pings instantly' },
  // 2.28
  { slug: 'krypton', name: 'Krypton', why: 'Faster networking, smoother on full servers' },
  { slug: 'noisium', name: 'Noisium', why: 'Faster world generation' },
  { slug: 'clumps', name: 'Clumps', why: 'Groups XP orbs – less lag at farms' },
  { slug: 'cull-less-leaves', name: 'Cull Less Leaves', why: 'Cheaper leaves that still look good' },
  // 2.38
  { slug: 'windows-priority-boost', name: 'Windows Priority Boost', why: 'Windows treats Minecraft as a game: steadier FPS', os: 'win32' },
  { slug: 'tekst', name: 'Tekst', why: 'Much faster text rendering', needs: 'sodium' },
  { slug: 'sciophobia', name: 'Sciophobia', why: 'Lighter, configurable text shadows' },
  { slug: 'rendertweaks', name: 'Render Tweaks', why: 'Turn off costly world effects you do not need' },
  // only offered on PCs with an NVIDIA graphics card (it does nothing on others)
  { slug: 'nvidium', name: 'Nvidium', why: 'Huge FPS at far render distances (NVIDIA)', needs: 'sodium', gpu: 'nvidia' },
];

// 2.38: mods every Slime instance comes with (Modrinth slugs); a version without a build skips the mod
const PREINSTALLED_MODS = [
  { slug: 'borderless-fullscreen', name: 'Borderless Fullscreen' },
];

// 2.28: the graphics card(s) of this PC, read once from Chromium ('nvidia' / 'amd' / 'intel' ...)
let gpuVendors = null;
const VENDORS = { 0x10de: 'nvidia', 0x1002: 'amd', 0x1022: 'amd', 0x8086: 'intel' };
async function detectGpu() {
  if (gpuVendors) return gpuVendors;
  try {
    const info = await app.getGPUInfo('basic');
    gpuVendors = [...new Set(((info && info.gpuDevice) || []).map((d) => VENDORS[d.vendorId]).filter(Boolean))];
  } catch {
    gpuVendors = [];
  }
  return gpuVendors;
}
/** The FPS Boost list for this PC: mods for another graphics card are left out. */
async function boostMods() {
  const gpus = await detectGpu();
  return BOOST_MODS.filter((m) => (!m.gpu || gpus.includes(m.gpu)) && (!m.os || m.os === process.platform));
}
/** The boost mods a player wants: all but the ones switched off (and those whose base mod is off). */
async function boostWanted(off = [], list = null) {
  const no = new Set(Array.isArray(off) ? off : []);
  return (list || (await boostMods())).filter((m) => !no.has(m.slug) && !(m.needs && no.has(m.needs)));
}

// 2.28: FPS Boost for modpacks, per loader. Fabric / Quilt packs take the normal list; Forge and NeoForge get the mods
// that exist for them. `has`: files that mean the pack already has this mod (or one that does the same job) – then it
// is left out, so a pack never gets two renderers or two copies.
const FML_BOOST = {
  neoforge: [
    { slug: 'sodium', name: 'Sodium', has: /^(sodium(?![-_ ]?(extra|options))|embeddium(?![-_ ]?extra)|rubidium|xenon)/i },
    { slug: 'sodium-extra', name: 'Sodium Extra', needs: 'sodium', has: /sodium[-_ ]?extra|embeddium[-_ ]?extra/i },
    { slug: 'lithium', name: 'Lithium', has: /lithium|canary|radium/i },
    { slug: 'ferrite-core', name: 'FerriteCore', has: /ferrite/i },
    { slug: 'modernfix', name: 'ModernFix', has: /modernfix/i },
    { slug: 'immediatelyfast', name: 'ImmediatelyFast', has: /immediatelyfast/i },
    { slug: 'entityculling', name: 'Entity Culling', has: /entityculling|entity[-_ ]culling/i },
    { slug: 'moreculling', name: 'More Culling', has: /moreculling|more[-_ ]culling/i },
    { slug: 'scalablelux', name: 'ScalableLux', has: /scalablelux|starlight/i },
    { slug: 'badoptimizations', name: 'BadOptimizations', has: /badoptimizations/i },
    { slug: 'dynamic-fps', name: 'Dynamic FPS', has: /dynamic[-_ ]?fps/i },
    { slug: 'fast-ip-ping', name: 'Fast IP Ping', has: /fast[-_ ]?ip[-_ ]?ping/i },
    { slug: 'packet-fixer', name: 'Packet Fixer', has: /packet[-_ ]?fixer/i },
    { slug: 'clumps', name: 'Clumps', has: /clumps/i },
    { slug: 'noisium', name: 'Noisium', has: /noisium/i },
  ],
  forge: [
    { slug: 'entityculling', name: 'Entity Culling', has: /entityculling|entity[-_ ]culling/i },
    { slug: 'immediatelyfast', name: 'ImmediatelyFast', has: /immediatelyfast/i },
    { slug: 'dynamic-fps', name: 'Dynamic FPS', has: /dynamic[-_ ]?fps/i },
    { slug: 'fast-ip-ping', name: 'Fast IP Ping', has: /fast[-_ ]?ip[-_ ]?ping/i },
    { slug: 'clumps', name: 'Clumps', has: /clumps/i },
  ],
};
// a pack file that starts with the mod's name (sodium-…jar, but sodium-extra-…jar is not Sodium)
const slugRe = (slug) => new RegExp(`^${slug.replace(/-(fabric)$/, '').replace(/[-_]/g, '[-_ ]?')}(?![-_ ]?(extra|options|addon))`, 'i');

// Far Render: Distant Horizons draws far-away chunks as cheap simplified models (levels of detail), so the
// view reaches hundreds of chunks for little FPS. Installed while the setting is on, removed when it is off.
const FAR_RENDER_MOD = { slug: 'distanthorizons', name: 'Distant Horizons' };

// Mods every Slime instance gets once (on versions they exist for). Removed ones stay removed.
const SLIME_EXTRAS = [
  { slug: 'appleskin', name: 'AppleSkin' },
  { slug: 'skyboxify', name: 'Skyboxify' },
  { slug: 'vmp-fabric', name: 'Very Many Players' },
  { slug: 'complete-shield-fixes', name: 'Shield Fixes' },
];

// G1 tuning for a smooth client with short GC pauses.
const JVM_FLAGS = [
  '-XX:+UnlockExperimentalVMOptions', '-XX:+UseG1GC', '-XX:G1NewSizePercent=20', '-XX:G1ReservePercent=20',
  '-XX:MaxGCPauseMillis=50', '-XX:G1HeapRegionSize=32M', '-XX:+ParallelRefProcEnabled',
  '-XX:+DisableExplicitGC', '-XX:+PerfDisableSharedMem',
];

// Tuned options.txt for new instances.
const FPS_OPTIONS = {
  maxFps: '260', enableVsync: 'false', graphicsMode: '0', renderClouds: '"fast"', entityShadows: 'false',
  particles: '1', biomeBlendRadius: '1', renderDistance: '12', simulationDistance: '8', mipmapLevels: '2',
  entityDistanceScaling: '0.75', prioritizeChunkUpdates: '0', // 2.38: 1 waits for chunk builds on the render thread (stutter)
};

// Slime Client defaults for every new instance.
const SLIME_DEFAULTS = { soundCategory_music: '0.0', bobView: 'false' };

let manifestCache = null;
let fabricGames = null;

async function json(url) {
  const res = await fetch(url, { headers: { 'User-Agent': 'SlimeClient/1.0.0' } });
  if (!res.ok) throw new Error(`Request failed: ${url} (${res.status})`);
  return res.json();
}

async function manifest() {
  if (!manifestCache) manifestCache = await json('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json');
  return manifestCache;
}

async function versions() {
  const [m, fab] = await Promise.all([
    manifest(),
    fabricGames ? fabricGames : json('https://meta.fabricmc.net/v2/versions/game').then((g) => (fabricGames = g)),
  ]);
  const fabricSet = new Set(fab.map((g) => g.version));
  const releases = m.versions.filter((v) => v.type === 'release');
  const cut = releases.findIndex((v) => v.id === '1.8.9');
  return releases.slice(0, cut >= 0 ? cut + 1 : 60).map((v) => ({
    id: v.id,
    released: v.releaseTime,
    fabric: fabricSet.has(v.id) || LEGACY_FABRIC.includes(v.id),
    slime: SLIME_MOD_VERSIONS.includes(v.id),
    installed: fs.existsSync(path.join(paths.root, 'versions', v.id, `${v.id}.json`)),
  }));
}

// ----------------------------------------------------------------- Java
async function javaFor(versionId, progress) {
  const s = store.load();
  if (s.javaPath && fs.existsSync(s.javaPath)) return s.javaPath;
  const m = await manifest();
  const entry = m.versions.find((v) => v.id === versionId);
  const vjson = await json(entry.url);
  let major = vjson.javaVersion ? vjson.javaVersion.majorVersion : 8;
  if (major === 16) major = 17;
  const dir = path.join(paths.runtime, `java-${major}`);
  const find = () => {
    if (!fs.existsSync(dir)) return null;
    for (const sub of fs.readdirSync(dir)) {
      const exe = path.join(dir, sub, 'bin', 'javaw.exe');
      if (fs.existsSync(exe)) return exe;
    }
    return null;
  };
  const existing = find();
  if (existing) return existing;

  progress({ stage: `Downloading Java ${major}`, percent: 0 });
  const url = `https://api.adoptium.net/v3/binary/latest/${major}/ga/windows/x64/jre/hotspot/normal/eclipse`;
  const res = await fetch(url);
  if (!res.ok) throw new Error(`Could not download Java ${major}.`);
  const total = Number(res.headers.get('content-length')) || 0;
  const chunks = [];
  let got = 0;
  for await (const chunk of res.body) {
    chunks.push(chunk);
    got += chunk.length;
    if (total) progress({ stage: `Downloading Java ${major}`, percent: (got / total) * 100 });
  }
  progress({ stage: `Installing Java ${major}`, percent: 100 });
  fs.mkdirSync(dir, { recursive: true });
  new AdmZip(Buffer.concat(chunks)).extractAllTo(dir, true);
  const exe = find();
  if (!exe) throw new Error('Java was downloaded but could not be found.');
  return exe;
}

// ----------------------------------------------------------------- Fabric, Quilt, Forge, NeoForge
/** "0.19.5" vs "0.18.4": <0, 0 or >0 (numbers only, "+build" and "-beta" tails ignored). */
function cmpVer(a, b) {
  const x = String(a).split(/[+-]/)[0].split('.').map(Number), y = String(b).split(/[+-]/)[0].split('.').map(Number);
  for (let i = 0; i < Math.max(x.length, y.length); i++) {
    const d = (x[i] || 0) - (y[i] || 0);
    if (d) return d;
  }
  return 0;
}

/**
 * 2.38.1: the lowest Fabric Loader every mod in the folder accepts, read from each jar's fabric.mod.json
 * ("fabricloader": ">=0.19.5"). A modpack can keep an old pinned loader (copied from a pack for an older Minecraft)
 * while its mods need a newer one – then Fabric stops with "Incompatible mods found".
 */
function fabricLoaderNeed(modsDir) {
  let need = null;
  let files = [];
  try { files = fs.readdirSync(modsDir).filter((n) => n.endsWith('.jar')); } catch { return null; }
  for (const n of files) {
    try {
      const e = new AdmZip(path.join(modsDir, n)).getEntry('fabric.mod.json');
      if (!e) continue;
      const dep = (JSON.parse(e.getData().toString('utf8').replace(/^\uFEFF/, '')).depends || {}).fabricloader;
      for (const spec of [].concat(dep || [])) {
        const m = /(?:>=|\^|~|=)?\s*(\d+\.\d+(?:\.\d+)?)/.exec(String(spec));
        if (m && !/^\s*</.test(String(spec)) && (!need || cmpVer(m[1], need) > 0)) need = m[1];
      }
    } catch {}
  }
  return need;
}

/**
 * 2.38.1: every version of a loader for one Minecraft version, newest first: [{ version, stable }].
 * The modpack's version picker shows them; picking none (null) means "the newest stable one".
 */
async function loaderVersions(loader, mc) {
  if (loader === 'fabric') {
    const meta = LEGACY_FABRIC.includes(mc) ? 'https://meta.legacyfabric.net' : 'https://meta.fabricmc.net';
    return (await json(`${meta}/v2/versions/loader/${mc}`)).map((l) => ({ version: l.loader.version, stable: l.loader.stable !== false }));
  }
  if (loader === 'quilt') {
    const all = (await json(`https://meta.quiltmc.org/v3/versions/loader/${mc}`)).map((l) => l.loader.version);
    return all.sort((a, b) => b.localeCompare(a, undefined, { numeric: true })).map((v) => ({ version: v, stable: /^[\d.]+$/.test(v) }));
  }
  if (loader === 'forge') {
    const xml = await (await fetch('https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml')).text();
    const promos = (await json('https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json').catch(() => ({ promos: {} }))).promos || {};
    const good = new Set([promos[`${mc}-recommended`], promos[`${mc}-latest`]].filter(Boolean));
    const list = [...xml.matchAll(/<version>([^<]+)<\/version>/g)].map((m) => m[1]).filter((v) => v.startsWith(`${mc}-`)).map((v) => v.slice(mc.length + 1));
    return list.sort((a, b) => b.localeCompare(a, undefined, { numeric: true })).map((v) => ({ version: v, stable: good.has(v) || !/beta|alpha|pre|rc/i.test(v) }));
  }
  if (loader === 'neoforge') {
    const prefix = mc.replace(/^1\./, '') + (/^\d{2}\.\d+$/.test(mc) ? '.0.' : '.');
    const all = ((await json('https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge')).versions || []).filter((v) => v.startsWith(prefix));
    return all.reverse().map((v) => ({ version: v, stable: !/beta|alpha/i.test(v) }));
  }
  return [];
}

async function installFabric(versionId, wanted, modsDir) {
  const meta = LEGACY_FABRIC.includes(versionId) ? 'https://meta.legacyfabric.net' : 'https://meta.fabricmc.net';
  const loaders = await json(`${meta}/v2/versions/loader/${versionId}`);
  const newest = (loaders.find((l) => l.loader.stable) || loaders[0]).loader.version;
  let loader = wanted && loaders.some((l) => l.loader.version === wanted) ? wanted : newest;
  // the pack's own loader is too old for its mods: take the newest stable one (or the first one new enough)
  const need = modsDir && !LEGACY_FABRIC.includes(versionId) ? fabricLoaderNeed(modsDir) : null;
  if (need && cmpVer(loader, need) < 0) {
    const ok = loaders.map((l) => l.loader).filter((l) => cmpVer(l.version, need) >= 0);
    const pick = ok.find((l) => l.stable) || ok[0];
    if (pick) { console.log(`[fabric] pack loader ${loader} is too old for its mods (need ${need}): using ${pick.version}`); loader = pick.version; }
  }
  const id = `fabric-loader-${loader}-${versionId}`;
  const file = path.join(paths.root, 'versions', id, `${id}.json`);
  if (!fs.existsSync(file)) {
    const profile = await json(`${meta}/v2/versions/loader/${versionId}/${loader}/profile/json`);
    // natives-only jars (Legacy Fabric's lwjgl-platform) would land on the classpath empty; the vanilla natives are used
    profile.libraries = profile.libraries.filter((l) => !l.natives);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, JSON.stringify(profile, null, 2));
  }
  return id;
}

/** The newest stable Quilt loader (the list from meta.quiltmc.org isn't in order). */
function newestQuilt(loaders) {
  const all = loaders.map((l) => l.loader.version).sort((a, b) => b.localeCompare(a, undefined, { numeric: true }));
  return all.find((v) => /^[\d.]+$/.test(v)) || all[0];
}

async function installQuilt(versionId, wanted) {
  const loaders = await json(`https://meta.quiltmc.org/v3/versions/loader/${versionId}`);
  if (!loaders.length) throw new Error(`Quilt doesn't support Minecraft ${versionId}.`);
  const loader = wanted && loaders.some((l) => l.loader.version === wanted) ? wanted : newestQuilt(loaders);
  const id = `quilt-loader-${loader}-${versionId}`;
  const file = path.join(paths.root, 'versions', id, `${id}.json`);
  if (!fs.existsSync(file)) {
    const profile = await json(`https://meta.quiltmc.org/v3/versions/loader/${versionId}/${loader}/profile/json`);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, JSON.stringify(profile, null, 2));
  }
  return id;
}

/**
 * The Forge / NeoForge installer for a version (downloaded once). minecraft-launcher-core runs it through
 * ForgeWrapper on the first launch.
 */
async function forgeInstaller(loader, mc, wanted, progress) {
  let ver = wanted, url;
  if (loader === 'forge') {
    if (!ver) {
      const promos = (await json('https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json')).promos;
      ver = promos[`${mc}-recommended`] || promos[`${mc}-latest`];
      if (!ver) throw new Error(`Forge doesn't support Minecraft ${mc}.`);
    }
    url = `https://maven.minecraftforge.net/net/minecraftforge/forge/${mc}-${ver}/forge-${mc}-${ver}-installer.jar`;
  } else {
    if (!ver) {
      // NeoForge versions are named after the game: 1.21.1 → 21.1.x, 26.1 → 26.1.x
      // (26.1 itself is 26.1.0.x – "26.1." alone would pick the newer 26.1.2.x, which needs Minecraft 26.1.2)
      const prefix = mc.replace(/^1\./, '') + (/^\d{2}\.\d+$/.test(mc) ? '.0.' : '.');
      const all = (await json('https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge')).versions || [];
      ver = all.filter((v) => v.startsWith(prefix) && !/beta|alpha/.test(v)).pop() || all.filter((v) => v.startsWith(prefix)).pop();
      if (!ver) throw new Error(`NeoForge doesn't support Minecraft ${mc}.`);
    }
    url = `https://maven.neoforged.net/releases/net/neoforged/neoforge/${ver}/neoforge-${ver}-installer.jar`;
  }
  const file = path.join(paths.root, 'loaders', path.basename(url));
  // minecraft-launcher-core caches the version it builds from an installer per Minecraft version
  // (forge/<mc>/version.json) – a Forge and a NeoForge pack on the same version would share it.
  // Remember which installer made it and start over when that changes.
  const cache = path.join(paths.root, 'forge', mc), mark = path.join(cache, 'slime-installer.txt');
  let made = null;
  try { made = fs.readFileSync(mark, 'utf8'); } catch {}
  if (made !== path.basename(file)) {
    fs.rmSync(path.join(cache, 'version.json'), { force: true });
    fs.mkdirSync(cache, { recursive: true });
    fs.writeFileSync(mark, path.basename(file));
  }
  if (!fs.existsSync(file)) {
    progress({ stage: `Downloading ${loader === 'forge' ? 'Forge' : 'NeoForge'} ${ver}`, percent: 0 });
    const res = await fetch(url, { headers: { 'User-Agent': 'SlimeClient/1.17' } });
    if (!res.ok) throw new Error(`Could not download ${loader === 'forge' ? 'Forge' : 'NeoForge'} ${ver} (${res.status}).`);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file + '.part', Buffer.from(await res.arrayBuffer()));
    fs.renameSync(file + '.part', file);
  }
  return file;
}

/**
 * 2.27: installs Forge / NeoForge with its own installer (headless, like the official launcher would) and returns the
 * version it made plus that version's own JVM arguments. New NeoForge (21.9+) has no ModLauncher any more, so the
 * ForgeWrapper route can't start it. null when the installer can't do it (very old Forge) – then ForgeWrapper is used.
 */
async function installForgeVersion(loader, installer, javaPath, progress) {
  const AdmZip = require('adm-zip');
  let id = null;
  try {
    const profile = JSON.parse(new AdmZip(installer).readAsText('install_profile.json'));
    id = profile.version || (profile.versionInfo && profile.versionInfo.id) || null;
  } catch {}
  if (!id) return null;
  const json = path.join(paths.root, 'versions', id, `${id}.json`);
  if (!fs.existsSync(json)) {
    const profiles = path.join(paths.root, 'launcher_profiles.json');
    if (!fs.existsSync(profiles)) {
      fs.mkdirSync(paths.root, { recursive: true });
      fs.writeFileSync(profiles, JSON.stringify({ profiles: {} }));
    }
    progress({ stage: `Installing ${loader === 'forge' ? 'Forge' : 'NeoForge'}`, percent: 0 });
    const flag = loader === 'neoforge' ? '--install-client' : '--installClient';
    const ok = await new Promise((resolve) => {
      require('child_process').execFile(javaPath, ['-jar', installer, flag, paths.root], { windowsHide: true, maxBuffer: 64 * 1024 * 1024, timeout: 15 * 60000 },
        (err) => resolve(!err && fs.existsSync(json)));
    });
    if (!ok) return null;
  }
  const vj = JSON.parse(fs.readFileSync(json, 'utf8'));
  const vars = { library_directory: path.join(paths.root, 'libraries'), classpath_separator: path.delimiter, version_name: id };
  const jvm = ((vj.arguments && vj.arguments.jvm) || []).filter((a) => typeof a === 'string')
    .map((a) => a.replace(/\$\{(\w+)\}/g, (m, k) => (k in vars ? vars[k] : m)));
  return { id, jvm };
}

// 2.38: look mods the player picks in the game's first-start setup; the game writes ~/.slimeclient/look-mods.json
const LOOK_MODS = [
  { slug: 'wavey-capes', name: 'Wavy Capes', key: 'wavyCapes' },
  { slug: '3dskinlayers', name: '3D Skin Layers', key: 'skinLayers' },
];
function lookWanted() {
  let on = {};
  try { on = JSON.parse(fs.readFileSync(path.join(require('os').homedir(), '.slimeclient', 'look-mods.json'), 'utf8')) || {}; } catch {}
  return LOOK_MODS.filter((m) => on[m.key] === true).map((m) => ({ ...m, managedBy: 'look' }));
}

// ----------------------------------------------------------------- Mods & options
async function prepareMods(versionId, progress) {
  const s = store.load();
  const db = modrinth.readDb(versionId);
  const wantsBoost = s.fpsBoost;
  const legacy = LEGACY_FABRIC.includes(versionId);
  const needsApi = SLIME_MOD_VERSIONS.includes(versionId) && !legacy;

  // Remove boost-managed mods when FPS Boost was switched off (or that one mod was), Distant Horizons when Far
  // Render was. Dependencies a boost mod pulled in stay unless their mod is in the list and switched off.
  const wanted = wantsBoost ? await boostWanted(s.boostOff) : [];
  const wantedSlugs = new Set(wanted.map((m) => m.slug));
  // shaders (Iris) need Sodium: it stays while Iris is installed
  if (Object.values(db).some((m) => m.slug === 'iris')) wantedSlugs.add('sodium');
  const listed = new Set(BOOST_MODS.map((m) => m.slug));
  for (const [id, m] of Object.entries(db)) {
    if (m.managedBy === 'boost' && !wantedSlugs.has(m.slug) && (!wantsBoost || listed.has(m.slug))) modrinth.remove(id, versionId);
  }
  if (!s.farRender) {
    for (const [id, m] of Object.entries(db)) if (m.managedBy === 'farrender') modrinth.remove(id, versionId);
  }
  // 2.38: Wavy Capes / 3D Skin Layers, switched on in the game's first-start setup (~/.slimeclient/look-mods.json)
  const look = legacy ? [] : lookWanted();
  const lookSlugs = new Set(look.map((m) => m.slug));
  for (const [id, m] of Object.entries(db)) if (m.managedBy === 'look' && !lookSlugs.has(m.slug)) modrinth.remove(id, versionId);

  const queue = [];
  if (needsApi) queue.push({ slug: 'fabric-api', name: 'Fabric API' });
  // 2.38: mods every instance starts with. Installed once per version – a player who removes one keeps it removed.
  const pre = (s.preinstalled && typeof s.preinstalled === 'object') ? s.preinstalled : {};
  const preNew = [];
  if (!legacy) {
    for (const m of PREINSTALLED_MODS) {
      if ((pre[versionId] || []).includes(m.slug)) continue;
      queue.push({ ...m, managedBy: 'user' });
      preNew.push(m.slug);
    }
  }
  if (wantsBoost && !legacy) queue.push(...wanted);
  if (s.farRender && !legacy) queue.push({ ...FAR_RENDER_MOD, managedBy: 'farrender' });
  queue.push(...look);
  const fresh = modrinth.readDb(versionId);
  const have = new Set(Object.values(fresh).map((m) => m.slug));
  const skip = boostSkips(versionId);
  let i = 0;
  for (const mod of queue) {
    i++;
    if (have.has(mod.slug) || skip.has(mod.slug)) continue;
    progress({ stage: `Optimizing · ${mod.name}`, percent: (i / queue.length) * 100 });
    try {
      await modrinth.install(mod.slug, versionId, { managedBy: mod.managedBy || (mod.slug === 'fabric-api' ? 'user' : 'boost') });
    } catch {
      // Not every performance mod exists for every version – skip it.
    }
  }

  if (preNew.length) store.save({ preinstalled: { ...pre, [versionId]: [...(pre[versionId] || []), ...preNew] } });
  if (needsApi) await installExtras(versionId, progress);
  placeSlimeMod(versionId, versionId, needsApi || legacy);
  dropClashingBoost(versionId, versionId);
}

/**
 * A boost mod that clashes with another mod in that version (e.g. More Culling with Sodium 0.9.3 on 26.3) is taken
 * out again by the launcher itself – never a crash warning for a mod the player did not pick. It stays out of that
 * instance while the mod it clashes with is unchanged (.slime-boost-skip.json: slug -> that mod's file).
 */
const boostSkipFile = (key) => path.join(paths.instance(key), '.slime-boost-skip.json');
function boostSkips(key) {
  let list = {};
  try { list = JSON.parse(fs.readFileSync(boostSkipFile(key), 'utf8')) || {}; } catch {}
  let files = [];
  try { files = fs.readdirSync(modrinth.modsDir(key)); } catch {}
  return new Set(Object.entries(list).filter(([, other]) => !other || files.includes(other)).map(([slug]) => slug));
}
function dropClashingBoost(key, mc) {
  try {
    const moddoctor = require('./moddoctor');
    const db = modrinth.readDb(key);
    const boost = new Map(Object.entries(db).filter(([, m]) => m.managedBy === 'boost').map(([id, m]) => [m.file, { id, ...m }]));
    if (!boost.size) return;
    let list = {};
    try { list = JSON.parse(fs.readFileSync(boostSkipFile(key), 'utf8')) || {}; } catch {}
    const files = fs.readdirSync(modrinth.modsDir(key));
    let changed = false;
    for (const c of moddoctor.conflicts(key, mc)) {
      const m = boost.get(c.file);
      if (!m) continue;
      const other = c.other ? moddoctor.scan(key).find((x) => x.name === c.other) : null;
      modrinth.remove(m.id, key);
      list[m.slug] = other && files.includes(other.file) ? other.file : '';
      changed = true;
      console.log(`[boost] left out ${m.slug} on ${key}: ${c.why}`);
    }
    if (changed) fs.writeFileSync(boostSkipFile(key), JSON.stringify(list, null, 2));
  } catch (e) {
    console.warn('[boost] clash check failed', e.message);
  }
}

/**
 * 2.28: the recorded in-game sounds (assets/sounds/{game,emote,music,hit,ui}_*.wav) go to ~/.slimeclient/sounds once,
 * where every Slime mod build reads them (net.slimeclient.util.SoundBank). Only changed files are copied.
 */
function syncSounds() {
  try {
    const src = path.join(__dirname, '..', '..', 'assets', 'sounds');
    const dst = path.join(require('os').homedir(), '.slimeclient', 'sounds');
    fs.mkdirSync(dst, { recursive: true });
    const want = new Set();
    // Legacy sounds (Settings → Sounds): no recordings, so the mod plays its own synthesised ones like before 2.28 –
    // only the Hit Sound module keeps its sounds (it is new in 2.28 and has no older ones)
    const legacy = store.load().soundStyle === 'legacy';
    for (const f of fs.readdirSync(src)) {
      if (!(legacy ? /^hit_[a-z0-9_]+\.wav$/ : /^(game|emote|music|hit|mod)_[a-z0-9_]+\.wav$/).test(f)) continue;
      want.add(f);
      const a = path.join(src, f), b = path.join(dst, f);
      let same = false;
      try { same = fs.statSync(b).size === fs.statSync(a).size; } catch {}
      if (!same) fs.writeFileSync(b, fs.readFileSync(a));
    }
    // sounds a newer launcher dropped are removed, so the mod falls back to its own
    for (const f of fs.readdirSync(dst)) if (/\.wav$/.test(f) && !want.has(f)) fs.rmSync(path.join(dst, f), { force: true });
  } catch {
    // no sounds: the mod plays the ones it makes itself
  }
}

/**
 * 2.38: the pictures of real Minecraft places behind the "Slime Client" main menu (assets/scenes/*.jpg, taken with the
 * 26.2 dev tool -Pscenetest) go to ~/.slimeclient/scenes, where every mod build reads them (gui/home/HomeScenes).
 */
function syncScenes() {
  try {
    const src = path.join(__dirname, '..', '..', 'assets', 'scenes');
    const dst = path.join(require('os').homedir(), '.slimeclient', 'scenes');
    fs.mkdirSync(dst, { recursive: true });
    for (const f of fs.readdirSync(src)) {
      if (!/^[a-z0-9_]+\.jpg$/.test(f)) continue;
      const a = path.join(src, f), b = path.join(dst, f);
      let same = false;
      try { same = fs.statSync(b).size === fs.statSync(a).size; } catch {}
      if (!same) fs.writeFileSync(b, fs.readFileSync(a));
    }
  } catch {
    // no pictures: the menu shows the Minecraft panorama
  }
}

/** AppleSkin, Skyboxify, Very Many Players and Shield Fixes, tried once per instance (a mod the player removes stays out). */
async function installExtras(key, progress) {
  const mark = path.join(paths.instance(key), '.slime-extras.json');
  let done = [];
  try { done = JSON.parse(fs.readFileSync(mark, 'utf8')); } catch {}
  const todo = SLIME_EXTRAS.filter((m) => !done.includes(m.slug));
  if (!todo.length) return;
  for (const mod of todo) {
    progress({ stage: `Installing · ${mod.name}`, percent: 100 });
    try {
      await modrinth.install(mod.slug, key, { managedBy: 'user' });
      done.push(mod.slug);
    } catch {
      // no build for this version (yet) – try again next launch
    }
  }
  fs.mkdirSync(path.dirname(mark), { recursive: true });
  fs.writeFileSync(mark, JSON.stringify(done));
}

/**
 * 2.27: the Slime mod build for a version and loader – resources/slimeclient-<v>.jar for Fabric and Quilt,
 * slimeclient-<v>-neoforge.jar / -forge.jar for NeoForge and Forge. null when there is none.
 */
function slimeJar(mc, loader = 'fabric') {
  const v = SLIME_MOD_JARS[mc];
  if (!v || !['fabric', 'quilt', 'forge', 'neoforge'].includes(loader)) return null;
  if (loader === 'quilt' && LEGACY_FABRIC.includes(mc)) return null;
  const suffix = loader === 'forge' || loader === 'neoforge' ? `-${loader}` : '';
  const src = path.join(app.isPackaged ? process.resourcesPath : path.join(__dirname, '..', '..'), 'resources', `slimeclient-${v}${suffix}.jar`);
  return fs.existsSync(src) ? src : null;
}

/** Which loaders have the Slime mod on each supported version: { '1.21.11': ['fabric', 'quilt', 'neoforge', 'forge'], … } */
function slimeLoaders() {
  const out = {};
  for (const mc of SLIME_MOD_VERSIONS) out[mc] = ['fabric', 'quilt', 'neoforge', 'forge'].filter((l) => slimeJar(mc, l));
  return out;
}

/** The Slime Client in-game mod in an instance's mods folder (or taken out again). */
function placeSlimeMod(key, mc, wanted, loader = 'fabric') {
  const dir = modrinth.modsDir(key);
  fs.mkdirSync(dir, { recursive: true });
  const target = path.join(dir, 'slimeclient.jar');
  const src = wanted ? slimeJar(mc, loader) : null;
  if (!src) fs.rmSync(target, { force: true });
  else if (loader === 'forge' || loader === 'neoforge') buildLoaderJar(src, slimeJar(mc), target);
  else fs.copyFileSync(src, target);
}

/**
 * The Forge / NeoForge builds come without their assets (the same 58 MB as in the Fabric jar of that version, see
 * tools/slim-loader-jars.js): the mod's jar is the build plus the Fabric jar's assets. Made once per build and instance.
 */
function buildLoaderJar(src, fabric, target) {
  const sig = [src, fabric].map((f) => { const s = fs.statSync(f); return `${path.basename(f)} ${s.size} ${Math.round(s.mtimeMs)}`; }).join(' | ');
  const mark = path.join(path.dirname(target), '..', '.slimemod'); // next to the mods folder
  try { if (fs.readFileSync(mark, 'utf8') === `${sig} | ${fs.statSync(target).size}`) return; } catch {}
  const AdmZip = require('adm-zip');
  const code = new AdmZip(src), zip = new AdmZip(fabric);
  for (const e of zip.getEntries()) if (!e.entryName.startsWith('assets/')) zip.deleteEntry(e.entryName, false);
  for (const e of code.getEntries()) {
    if (e.isDirectory) continue;
    if (zip.getEntry(e.entryName)) zip.deleteEntry(e.entryName, false);
    zip.addFile(e.entryName, e.getData());
  }
  fs.writeFileSync(target + '.part', zip.toBuffer());
  fs.renameSync(target + '.part', target);
  fs.writeFileSync(mark, `${sig} | ${fs.statSync(target).size}`);
}

/**
 * A modpack keeps its own mods (no FPS Boost set). Packs on a version and loader the Slime mod has a build for
 * get it too (unless "Use Slime Mods" is off) – Fabric and Quilt with Fabric API, which it needs there.
 */
async function preparePackMods(prof, progress) {
  const wanted = prof.pack.slimeMod !== false && Boolean(slimeJar(prof.mc, prof.loader));
  if (wanted && ['fabric', 'quilt'].includes(prof.loader)) {
    let files = [];
    try { files = fs.readdirSync(modrinth.modsDir(prof.key)); } catch {}
    if (!files.some((f) => /^(fabric-api|qfapi|quilted[-_]fabric[-_]api)/i.test(f))) {
      progress({ stage: 'Optimizing · Fabric API', percent: 50 });
      try { await modrinth.install('fabric-api', prof.key, { managedBy: 'user' }); } catch {}
    }
  }
  await preparePackBoost(prof, progress);
  placeSlimeMod(prof.key, prof.mc, wanted, prof.loader);
  if (prof.pack.boost === true) dropClashingBoost(prof.key, prof.mc);
}

/**
 * 2.28: FPS Boost for a modpack (pack.boost, set when it is created). Uses the player's FPS Boost switches; mods the pack
 * already has (or a mod doing the same job) are skipped. Switched off: only the mods FPS Boost put in are removed.
 */
async function preparePackBoost(prof, progress) {
  const s = store.load();
  const on = prof.pack.boost === true && s.fpsBoost !== false && prof.loader !== 'vanilla';
  const list = ['forge', 'neoforge'].includes(prof.loader) ? FML_BOOST[prof.loader] : await boostMods();
  const wanted = on ? await boostWanted(s.boostOff, list) : [];
  const db = modrinth.readDb(prof.key);
  const keep = new Set(wanted.map((m) => m.slug));
  for (const [id, m] of Object.entries(db)) if (m.managedBy === 'boost' && !keep.has(m.slug)) modrinth.remove(id, prof.key);
  if (!wanted.length) return;
  const mine = new Set(Object.values(modrinth.readDb(prof.key)).filter((m) => m.managedBy === 'boost').map((m) => m.slug));
  const others = () => {
    const ours = new Set(Object.values(modrinth.readDb(prof.key)).filter((m) => m.managedBy === 'boost').map((m) => m.file));
    try { return fs.readdirSync(modrinth.modsDir(prof.key)).filter((f) => /\.jar$/i.test(f) && !ours.has(f) && f !== 'slimeclient.jar'); } catch { return []; }
  };
  let i = 0, skipped = new Set();
  const clash = boostSkips(prof.key);
  for (const mod of wanted) {
    i++;
    if (mine.has(mod.slug)) continue;
    if (clash.has(mod.slug)) { skipped.add(mod.slug); continue; }
    if (mod.needs && skipped.has(mod.needs)) { skipped.add(mod.slug); continue; }
    const re = mod.has || slugRe(mod.slug);
    if (others().some((f) => re.test(f))) { skipped.add(mod.slug); continue; }
    progress({ stage: `Optimizing · ${mod.name}`, percent: (i / wanted.length) * 100 });
    try { await modrinth.install(mod.slug, prof.key, { managedBy: 'boost' }); } catch { skipped.add(mod.slug); }
  }
}

/** New instance: Slime defaults (menu music and view bobbing off) plus the FPS preset if enabled. */
function ensureOptions(versionId) {
  const file = path.join(paths.instance(versionId), 'options.txt');
  if (fs.existsSync(file)) return;
  fs.mkdirSync(path.dirname(file), { recursive: true });
  // 2.28.1: a new version starts with the settings of the one played last (GUI scale, FOV, keys, sounds, Slime colours …)
  if (carryOverSettings(versionId)) return;
  const opts = { ...SLIME_DEFAULTS, ...(store.load().tuneOptions ? FPS_OPTIONS : {}) };
  // 2.31: settings imported from another client (Lunar, Feather …) when no Slime version had been played yet
  if (!oldMc(versionId)) { const imp = require('./clientimport').seed(); if (imp) for (const [k, v] of imp) opts[k] = v; }
  fs.writeFileSync(file, Object.entries(opts).map(([k, v]) => `${k}:${v}`).join('\n') + '\n');
}

// Slime mod settings that belong to the player, not to one version (modules, HUD, colours, emote wheel, sort layout)
const CARRY_CONFIGS = ['slimeclient.json', 'slimeclient-home.json', 'slimeclient-emotewheel.json', 'slimeclient-sortlayout.json'];
// options.txt lines that point at files of the old instance
const CARRY_SKIP = /^(resourcePacks|incompatibleResourcePacks):/;
// old versions (1.8.9 …) write keys and settings in another format: never copied to or from them
const oldMc = (k) => /^1\.([0-9]|1[0-2])(\.|$)/.test(k);

/** The instance (version or pack) whose options.txt was changed last, other than `key`. */
function lastPlayedInstance(key) {
  const own = path.resolve(paths.instance(key));
  let best = null;
  for (const dir of ['instances', 'packs']) {
    let names = [];
    try { names = fs.readdirSync(path.join(paths.root, dir)); } catch {}
    for (const n of names) {
      const inst = path.join(paths.root, dir, n);
      if (path.resolve(inst) === own || (dir === 'instances' && oldMc(n))) continue;
      try {
        const t = fs.statSync(path.join(inst, 'options.txt')).mtimeMs;
        if (!best || t > best.t) best = { inst, t };
      } catch {}
    }
  }
  return best ? best.inst : null;
}

/**
 * Copies the last played instance's options.txt (without its resource pack list) and Slime settings into `key`.
 * With force the current ones are replaced (a backup goes to .slime-settings-backup/). Returns true when copied.
 */
function carryOverSettings(key, { force = false } = {}) {
  // old versions (1.8.9 …) write keys and settings in another format, and packs keep the settings they came with
  if (String(key).startsWith('pack:') || oldMc(key)) return false;
  const from = lastPlayedInstance(key);
  if (!from) return false;
  const dir = paths.instance(key);
  try {
    if (force) {
      const bak = path.join(dir, '.slime-settings-backup');
      fs.mkdirSync(bak, { recursive: true });
      for (const f of ['options.txt', ...CARRY_CONFIGS.map((c) => path.join('config', c))]) {
        try { fs.copyFileSync(path.join(dir, f), path.join(bak, path.basename(f))); } catch {}
      }
    }
    const lines = fs.readFileSync(path.join(from, 'options.txt'), 'utf8').split(/\r?\n/).filter((l) => l && !CARRY_SKIP.test(l));
    fs.mkdirSync(path.join(dir, 'config'), { recursive: true });
    fs.writeFileSync(path.join(dir, 'options.txt'), lines.join('\n') + '\n');
    for (const c of CARRY_CONFIGS) {
      const src = path.join(from, 'config', c), dst = path.join(dir, 'config', c);
      if (fs.existsSync(src) && (force || !fs.existsSync(dst))) fs.copyFileSync(src, dst);
    }
    console.log(`[settings] ${key} took its settings from ${path.basename(from)}`);
    return true;
  } catch (e) {
    console.warn('[settings] carry over failed', e.message);
    return false;
  }
}
// installing a resource pack before the first launch must not skip these defaults
modrinth.setOptionsInit(ensureOptions);

// 2.38: choices from the welcome setup (and Settings → Language) that every instance takes over once:
// the game language (options.txt "lang", which the Slime mod follows too) and the module preset (on/off per module).
// Each instance remembers what it got in config/slimeclient-welcome.json, so a later change in-game is never undone.
const MC_LANG = { en: 'en_us', de: 'de_de', es: 'es_es', fr: 'fr_fr' };

// 2.38: the other way round – a language picked in the game (Minecraft's language screen or the Slime setup) becomes the
// launcher's language too. Only a change made while the game runs counts, so an old instance still on English never
// switches a German launcher back.
let langListener = null;
function onLangChange(fn) { langListener = fn; }
/** The launcher language for the instance's options.txt "lang" (de_de → de …), null when the launcher has none for it. */
function gameLangOf(key) {
  try {
    const m = /^lang:(\w+)/m.exec(fs.readFileSync(path.join(paths.instance(key), 'options.txt'), 'utf8'));
    if (!m) return null;
    const id = m[1].toLowerCase().split('_')[0];
    return MC_LANG[id] ? id : null;
  } catch { return null; }
}
function followGameLang(key, before) {
  const id = gameLangOf(key);
  if (!id || id === before) return before;
  const s = store.load();
  if (s.lang !== id) {
    // every other instance follows at its next start (applyPlayerChoices), like a switch in the launcher's settings
    store.save({ lang: id, gameLang: id, gameLangAt: Date.now() });
    if (langListener) try { langListener(id); } catch {}
  }
  return id;
}
function applyPlayerChoices(key, mc) {
  const s = store.load(), dir = paths.instance(key);
  const mark = path.join(dir, 'config', 'slimeclient-welcome.json');
  let done = {};
  try { done = JSON.parse(fs.readFileSync(mark, 'utf8')); } catch {}
  let changed = false;
  if (s.gameLang && MC_LANG[s.gameLang] && (done.langAt || 0) < (s.gameLangAt || 1)) {
    try {
      const file = path.join(dir, 'options.txt');
      // 1.8.9 … 1.10 write the code as en_US
      const code = oldMc(String(key).replace(/^pack:.*/, '')) ? MC_LANG[s.gameLang].replace(/_(\w+)$/, (m, c) => '_' + c.toUpperCase()) : MC_LANG[s.gameLang];
      const lines = fs.existsSync(file) ? fs.readFileSync(file, 'utf8').split(/\r?\n/).filter((l) => l && !/^lang:/.test(l)) : [];
      lines.push(`lang:${code}`);
      fs.writeFileSync(file, lines.join('\n') + '\n');
      done.langAt = s.gameLangAt || 1;
      changed = true;
    } catch (e) { console.warn('[welcome] language', e.message); }
  }
  const wm = s.welcomeModules;
  if (wm && wm.modules && (done.modulesAt || 0) < (wm.at || 1)) {
    try {
      const file = path.join(dir, 'config', 'slimeclient.json');
      let cfg = {};
      try { cfg = JSON.parse(fs.readFileSync(file, 'utf8')); } catch {}
      cfg.modules = cfg.modules || {};
      for (const [name, on] of Object.entries(wm.modules)) cfg.modules[name] = { ...(cfg.modules[name] || {}), enabled: Boolean(on) };
      fs.writeFileSync(file, JSON.stringify(cfg, null, 2));
      done.modulesAt = wm.at || 1;
      changed = true;
    } catch (e) { console.warn('[welcome] modules', e.message); }
  }
  // 2.38: Minecraft 26.2+ has its own Vulkan renderer – switched on for more FPS. Minecraft falls back to OpenGL by itself
  // when the graphics card can't do Vulkan. Iris (shaders) only runs on OpenGL, so with Iris in the mods folder it stays
  // OpenGL. The launcher only changes a value it wrote itself: a player who picks something else in-game keeps it.
  // Modpacks are left alone: their own mods may only work with OpenGL.
  if (mc && VULKAN_MC(mc) && !String(key).startsWith('pack:')) {
    try {
      const file = path.join(dir, 'options.txt');
      const lines = fs.existsSync(file) ? fs.readFileSync(file, 'utf8').split(/\r?\n/).filter(Boolean) : [];
      const cur = lines.find((l) => /^preferredGraphicsBackend:/.test(l));
      const now = cur ? cur.replace(/^preferredGraphicsBackend:\s*"?([^"]*)"?\s*$/, '$1') : 'default';
      let iris = false;
      try { iris = fs.readdirSync(path.join(dir, 'mods')).some((n) => /^(iris|oculus)[-_]/i.test(n) && n.endsWith('.jar')); } catch {}
      const want = iris ? 'default' : 'vulkan';
      // ours: never set before (and still the game's default), or still exactly what the launcher wrote last time
      const ours = done.vulkanSet ? now === done.vulkanSet : now === 'default';
      if (ours && now !== want) {
        fs.writeFileSync(file, lines.filter((l) => l !== cur).concat(`preferredGraphicsBackend:"${want}"`).join('\n') + '\n');
      }
      if (ours && done.vulkanSet !== want) { done.vulkanSet = want; changed = true; }
      if (!ours && done.vulkanSet !== 'player') { done.vulkanSet = 'player'; changed = true; } // the player chose: hands off
    } catch (e) { console.warn('[welcome] vulkan', e.message); }
  }
  if (changed) fs.writeFileSync(mark, JSON.stringify(done));
}

/** Minecraft versions with the built-in Vulkan renderer (26.2 and newer). */
function VULKAN_MC(mc) {
  const m = /^(\d+)\.(\d+)/.exec(String(mc));
  return Boolean(m) && (+m[1] > 26 || (+m[1] === 26 && +m[2] >= 2));
}

/**
 * 2.38: OneConfig (Polyfrost) and the mods built on it bring their own keybinds (Ctrl+E, Ctrl+F, Ctrl+H, Ctrl+Z …, the
 * OneConfig menu itself), which clash with the game's and Slime's keys. Every one of them starts unbound. The launcher
 * remembers which keybinds it cleared, so one the player sets again later is left alone. OneConfig writes its files
 * next to the game folder (the launcher root, the working directory) or into the instance's config folder.
 */
function unbindOneConfig(key) {
  const dir = paths.instance(key);
  let mods = [];
  try { mods = fs.readdirSync(path.join(dir, 'mods')); } catch {}
  if (!mods.some((n) => /oneconfig/i.test(n) && n.endsWith('.jar'))) return 0;
  const mark = path.join(dir, 'config', 'slimeclient-oneconfig.json');
  let done = {};
  try { done = JSON.parse(fs.readFileSync(mark, 'utf8')); } catch {}
  let cleared = 0;
  for (const base of [path.join(paths.root, 'config'), path.join(dir, 'config')]) {
    let files = [];
    try { files = fs.readdirSync(base).filter((n) => n.endsWith('.json') && !/^(compat-|slimeclient)/.test(n)); } catch {}
    for (const n of files) {
      const file = path.join(base, n);
      let text;
      try { text = fs.readFileSync(file, 'utf8'); } catch { continue; }
      if (!text.includes('OneConfigKeybind')) continue;
      let data;
      try { data = JSON.parse(text); } catch { continue; }
      const id = path.relative(paths.root, file).replace(/\\/g, '/');
      const seen = new Set(done[id] || []);
      let changed = false;
      const walk = (o, p) => {
        if (!o || typeof o !== 'object') return;
        if (typeof o.class === 'string' && o.class.endsWith('.OneConfigKeybind')) {
          if (!seen.has(p)) {
            if (Array.isArray(o.keyCodes) && o.keyCodes.length) { delete o.keyCodes; delete o.mods; changed = true; cleared++; }
            seen.add(p);
          }
          return;
        }
        for (const [k, v] of Object.entries(o)) walk(v, p + '/' + k);
      };
      walk(data, '');
      if (changed) {
        // OneConfig writes tabs; keep the look of its file
        try { fs.writeFileSync(file, JSON.stringify(data, null, '\t')); } catch (e) { console.warn('[oneconfig]', e.message); }
      }
      done[id] = [...seen];
    }
  }
  try {
    fs.mkdirSync(path.dirname(mark), { recursive: true });
    fs.writeFileSync(mark, JSON.stringify(done));
  } catch {}
  if (cleared) console.log(`[oneconfig] ${cleared} keybinds unbound for ${key}`);
  return cleared;
}

function prepareOptions(versionId, account, mc) {
  const s = store.load();
  const dir = paths.instance(versionId);
  fs.mkdirSync(path.join(dir, 'config'), { recursive: true });
  ensureOptions(versionId);
  applyPlayerChoices(versionId, mc);
  unbindOneConfig(versionId);
  // Hand the cosmetic selection and the cached Slime account to the in-game mod.
  fs.writeFileSync(path.join(dir, 'config', 'slimeclient-cosmetics.json'), JSON.stringify(s.cosmetics, null, 2));
  const user = account ? account.user : s.slimeAccount;
  if (user) fs.writeFileSync(path.join(dir, 'config', 'slimeclient-account.json'), JSON.stringify(user, null, 2));
}

/** Reads back cosmetic changes made in-game. */
function syncCosmeticsFromGame(versionId) {
  try {
    const file = path.join(paths.instance(versionId), 'config', 'slimeclient-cosmetics.json');
    const c = JSON.parse(fs.readFileSync(file, 'utf8'));
    store.save({ cosmetics: { ...store.load().cosmetics, ...c } });
  } catch {}
}

// Performance profiles (Settings → Performance): video settings for a weak PC up to the best looks.
const PERF_PROFILES = {
  low: { maxFps: '120', enableVsync: 'false', graphicsMode: '0', renderClouds: '"false"', entityShadows: 'false', particles: '2',
    biomeBlendRadius: '0', renderDistance: '6', simulationDistance: '5', mipmapLevels: '0', entityDistanceScaling: '0.5',
    prioritizeChunkUpdates: '0', ao: 'false', smoothLighting: 'false' },
  balanced: { ...FPS_OPTIONS },
  fps: { maxFps: '260', enableVsync: 'false', graphicsMode: '0', renderClouds: '"false"', entityShadows: 'false', particles: '2',
    biomeBlendRadius: '0', renderDistance: '8', simulationDistance: '6', mipmapLevels: '0', entityDistanceScaling: '0.6',
    prioritizeChunkUpdates: '0', ao: 'false' },
  quality: { maxFps: '260', enableVsync: 'false', graphicsMode: '1', renderClouds: '"fancy"', entityShadows: 'true', particles: '0',
    biomeBlendRadius: '3', renderDistance: '18', simulationDistance: '10', mipmapLevels: '4', entityDistanceScaling: '1.0',
    prioritizeChunkUpdates: '1', ao: 'true', smoothLighting: 'true' },
};
/** Writes a performance profile into an instance's options.txt (keeps everything else). */
function applyPerfProfile(versionId, profile) {
  const opts = PERF_PROFILES[profile];
  if (!opts) throw new Error('Unknown profile.');
  const file = path.join(paths.instance(versionId), 'options.txt');
  const map = new Map();
  if (fs.existsSync(file)) {
    for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
      const i = line.indexOf(':');
      if (i > 0) map.set(line.slice(0, i), line.slice(i + 1));
    }
  } else Object.entries(SLIME_DEFAULTS).forEach(([k, v]) => map.set(k, v));
  for (const [k, v] of Object.entries(opts)) map.set(k, v);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, [...map].map(([k, v]) => `${k}:${v}`).join('\n') + '\n');
}

/** Applies the FPS preset to an existing instance's options.txt. */
function applyFpsPreset(versionId) {
  const file = path.join(paths.instance(versionId), 'options.txt');
  const map = new Map();
  if (fs.existsSync(file)) {
    for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
      const i = line.indexOf(':');
      if (i > 0) map.set(line.slice(0, i), line.slice(i + 1));
    }
  }
  for (const [k, v] of Object.entries(FPS_OPTIONS)) map.set(k, v);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, [...map].map(([k, v]) => `${k}:${v}`).join('\n') + '\n');
}

// ----------------------------------------------------------------- Launch
let running = null;
let socketDir = null;

/**
 * Java creates internal loopback sockets in the temp folder and fails when that path contains a space
 * (e.g. a Windows username like "Max Mustermann"). Hand it a space-free folder: the 8.3 short path.
 */
function javaSocketDir() {
  if (socketDir !== null) return socketDir;
  const dir = path.join(paths.root, 'tmp');
  fs.mkdirSync(dir, { recursive: true });
  socketDir = dir;
  if (/\s/.test(dir) && process.platform === 'win32') {
    try {
      const out = require('child_process').execSync(`cmd /d /c for %I in ("${dir}") do @echo %~sI`, { encoding: 'utf8', windowsHide: true }).trim();
      socketDir = out && !/\s/.test(out) ? out : '';
    } catch {
      socketDir = '';
    }
    // 8.3 names can be disabled on a drive: fall back to a spaceless system temp or ProgramData.
    if (!socketDir) {
      const tmp = require('os').tmpdir();
      const fallback = /\s/.test(tmp) ? path.join(process.env.ProgramData || 'C:\\ProgramData', 'SlimeClient') : tmp;
      try {
        fs.mkdirSync(fallback, { recursive: true });
        if (!/\s/.test(fallback)) socketDir = fallback;
      } catch {}
    }
  }
  return socketDir;
}

/** Quick Play exists from 1.20 on; older versions take the legacy --server/--port flags. */
function quickPlayFor(versionId, address) {
  const [major, minor] = versionId.split('.').map(Number);
  const modern = major > 1 || minor >= 20;
  const identifier = /:\d+$/.test(address) ? address : `${address}:25565`;
  return { type: modern ? 'multiplayer' : 'legacy', identifier };
}

async function launch(auth, { onProgress, onLog, onExit, onCrashCheck, slimeArgs, join, onConflicts, benchmark, hideout, friendWorld }) {
  if (running) throw new Error('Minecraft is already running.');
  const s = store.load();
  // a modpack (its own folder, version and loader) or a plain version
  const prof = packs.profile(s.pack ? `pack:${s.pack}` : s.version);
  const versionId = prof.mc, key = prof.key;
  const progress = (p) => onProgress(p);
  const list = await versions();
  const info = list.find((v) => v.id === versionId) || { fabric: false };

  progress({ stage: 'Preparing Java', percent: 0 });
  const javaPath = await javaFor(versionId, progress);
  syncSounds();
  syncScenes();

  let custom, forge, loaderJvm = [];
  if (prof.pack) {
    const loader = prof.loader, name = { fabric: 'Fabric', quilt: 'Quilt', forge: 'Forge', neoforge: 'NeoForge' }[loader];
    if (name) progress({ stage: `Installing ${name}`, percent: 0 });
    if (loader === 'fabric') custom = await installFabric(versionId, prof.pack.loaderVersion, path.join(prof.dir, 'mods'));
    if (loader === 'quilt') custom = await installQuilt(versionId, prof.pack.loaderVersion);
    if (loader === 'forge' || loader === 'neoforge') {
      const installer = await forgeInstaller(loader, versionId, prof.pack.loaderVersion, progress);
      // 2.27: the loader's own installer first; ForgeWrapper only when that can't do it
      let made = null;
      try { made = await installForgeVersion(loader, installer, javaPath, progress); } catch (e) { onLog(`[Slime] ${name} installer: ${e.message}`); }
      if (made) { custom = made.id; loaderJvm = made.jvm; } else forge = installer;
    }
    await preparePackMods(prof, progress);
    packs.update(prof.pack.id, { played: Date.now() });
  } else if (info.fabric) {
    progress({ stage: 'Installing Fabric', percent: 0 });
    custom = await installFabric(versionId);
    await prepareMods(versionId, progress);
  }
  // mods that other mods need (also ones added by hand or by a modpack): installed from Modrinth when missing
  if (prof.pack || info.fabric) {
    try {
      const fix = await moddoctor.fixMissingDeps(key, progress);
      if (fix.installed.length) onLog(`[Slime] Installed missing mods: ${fix.installed.join(', ')}`);
    } catch (e) {
      onLog(`[Slime] Could not check mod dependencies: ${e.message}`);
    }
    // 2.25: mods that would crash the game or make Fabric stop – the player decides before Minecraft starts
    // 2.39.3: Forge / NeoForge modpacks get the duplicate check too (two copies of a mod stop them before the window opens)
    if (onConflicts) {
      const full = !prof.pack || ['fabric', 'quilt'].includes(prof.loader);
      let list = [];
      try { list = moddoctor.conflicts(key, versionId, { dupOnly: !full }); } catch (e) { onLog(`[Slime] Could not check for mod conflicts: ${e.message}`); }
      if (list.length && !moddoctor.conflictsAccepted(key, list)) {
        progress({ stage: 'Checking your mods', percent: 100 });
        const answer = await onConflicts(list, { key, mc: versionId });
        if (answer === 'disable') {
          for (const c of list) {
            try { moddoctor.disableMod(key, c.file); onLog(`[Slime] Took out ${c.file}: ${c.why}`); } catch (e) { onLog(`[Slime] Could not take out ${c.file}: ${e.message}`); }
          }
        } else if (answer === 'start') {
          moddoctor.acceptConflicts(key, list);
        } else {
          throw new Error('Start cancelled – your mods were not changed.');
        }
      }
    }
  }
  prepareOptions(key, slimeArgs, versionId);
  // 2.22.9: the same multiplayer servers in every version and modpack
  require('./serverlist').beforeLaunch(key);

  const launcher = new Client();
  launcher.on('progress', (e) => {
    const label = { assets: 'Downloading assets', natives: 'Downloading natives', classes: 'Downloading libraries' }[e.type] || 'Downloading game files';
    progress({ stage: label, percent: e.total ? (e.task / e.total) * 100 : 0 });
  });
  launcher.on('download-status', (e) => {
    if (e.type === 'version-jar' && e.total) progress({ stage: 'Downloading Minecraft', percent: (e.current / e.total) * 100 });
  });
  launcher.on('debug', (e) => onLog(String(e)));
  launcher.on('data', (e) => {
    const line = String(e);
    onLog(line);
    if (/Setting user:|LWJGL|Backend library/.test(line)) progress({ stage: 'Starting Minecraft', percent: 100, started: true });
  });

  const max = s.memoryMb;
  const proc = await launcher.launch({
    authorization: auth,
    root: paths.root,
    version: { number: versionId, type: 'release', ...(custom ? { custom } : {}) },
    ...(forge ? { forge } : {}),
    memory: { max: `${max}M`, min: `${Math.min(max, 1024)}M` },
    javaPath,
    customArgs: [
      ...loaderJvm,
      ...JVM_FLAGS,
      ...(javaSocketDir() ? [`-Djdk.net.unixdomain.tmpdir=${javaSocketDir()}`] : []),
      // the in-game menus show the Slime Client version, which is the launcher's
      `-Dslimeclient.version=${app.getVersion()}`,
      // the in-game skin changer shows (and adds to) the launcher's skin library
      `-Dslimeclient.skins=${path.join(paths.root, 'skins')}`,
      // the Clips module saves its recordings here; the launcher's Clips page shows them
      `-Dslimeclient.clips=${path.join(paths.root, 'clips')}`,
      ...(slimeArgs ? [`-Dslimeclient.api=${slimeArgs.api}`, `-Dslimeclient.token=${slimeArgs.token}`] : []),
      // the offline edition: no online features in the game either (no Host World)
      ...(require('./edition').offline ? ['-Dslimeclient.offline=true'] : []),
      // 2.25 FPS test: the mod runs it and writes the result here
      ...(benchmark ? [`-Dslimeclient.benchmark=${benchmark}`] : []),
      // 2.43: straight into a Slime Hideout; whose world a joined friend's world is
      ...(hideout ? [`-Dslimeclient.hideout=${hideout}`] : []),
      ...(friendWorld ? [`-Dslimeclient.friendworld=${friendWorld}`] : []),
    ],
    overrides: { gameDirectory: paths.instance(key), detached: false, maxSockets: 16 },
    // joining a friend: straight onto their server
    ...(join ? { quickPlay: quickPlayFor(versionId, join) } : {}),
  });
  if (!proc) throw new Error('Minecraft failed to start. Check the logs in Settings.');
  running = proc;
  stopping = false;
  const since = Date.now();
  // the last lines the game printed, for the crash analysis
  const tail = [];
  // 2.21: a mod list that works (the game closed normally, or ran 5 minutes past loading) is remembered, so a later
  // crash can point at the mods added after it
  let goodTimer = null, incompatTimer = null;
  launcher.on('data', (e) => {
    const line = String(e);
    tail.push(line); if (tail.length > 400) tail.shift();
    // 2.22.8: Fabric found incompatible mods – it would only show its own error window. Let it finish printing
    // the solution, then close the game (and that window) so Slime Client can show the fix straight away.
    // Only while the game is still loading (Fabric stops before the sound engine starts) and never from a chat
    // line – otherwise anyone could close everyone's game by typing that sentence in chat.
    if (!incompatTimer && !goodTimer && !/\[CHAT\]/i.test(line)
      && /Incompatible mods? found|Some of your mods are incompatible with the game or each other/i.test(line)) {
      incompatTimer = setTimeout(() => {
        if (running !== proc) return;
        const { execFile } = require('child_process');
        if (process.platform === 'win32') execFile('taskkill', ['/PID', String(proc.pid), '/T', '/F'], { windowsHide: true }, () => {});
        else proc.kill('SIGKILL');
      }, 2500);
    }
    if (!goodTimer && /Sound engine started|OpenAL initialized/.test(line)) goodTimer = setTimeout(() => { if (running === proc) moddoctor.rememberGood(key); }, 5 * 60000);
  });
  progress({ stage: 'Starting Minecraft', percent: 100 });
  // 2.38: the game's language → the launcher's (options.txt is written when the player picks a language)
  let langNow = gameLangOf(key);
  const optionsFile = path.join(paths.instance(key), 'options.txt');
  const langWatch = () => { langNow = followGameLang(key, langNow); };
  fs.watchFile(optionsFile, { interval: 2000 }, langWatch);
  proc.on('close', (code) => {
    running = null;
    fs.unwatchFile(optionsFile, langWatch);
    try { unbindOneConfig(key); } catch {} // OneConfig made its files during this first session: clear them for next time
    langWatch();
    syncCosmeticsFromGame(key);
    require('./serverlist').afterExit(key); // servers added / removed in game → every other version too
    let crash = null;
    clearTimeout(goodTimer);
    clearTimeout(incompatTimer);
    if (code === 0 || (stopping && goodTimer)) moddoctor.rememberGood(key);
    const finish = () => {
      // for the crash reporter: the report file (if any) and the last lines of the log
      onExit(code || (crash ? 1 : 0), crash, !stopping && code !== 0 ? { log: tail.join('\n').slice(-120000), report: crash && crash.report, mc: versionId } : null);
    };
    if (!stopping && (code !== 0 || incompatTimer)) {
      // 2.26.5: the Slime Crash Assistant opens right away ("Reading latest.log…") while the logs are read
      if (onCrashCheck) try { onCrashCheck(); } catch {}
      // Minecraft may still be writing its crash report for a moment after the process ended
      return setTimeout(() => {
        try { crash = moddoctor.analyzeCrash(key, since, tail.join('\n'), { code, memoryMb: max }); } catch (e) { console.error('crash analysis failed', e); }
        if (crash) crash.key = key;
        finish();
      }, 400);
    }
    finish();
  });
  return true;
}

function isRunning() {
  return Boolean(running);
}

/** The running game's process id, for the Discord status. */
function pid() {
  return running ? running.pid : undefined;
}

/**
 * Closes the running game like its window's close button would (Minecraft saves the world on the way out);
 * only if it hangs for 20 s is it ended hard.
 */
function stop() {
  const proc = running;
  if (!proc) return false;
  stopping = true;
  const { execFile } = require('child_process');
  if (process.platform === 'win32') execFile('taskkill', ['/PID', String(proc.pid), '/T'], { windowsHide: true }, () => {});
  else proc.kill('SIGTERM');
  setTimeout(() => {
    if (running !== proc) return;
    if (process.platform === 'win32') execFile('taskkill', ['/PID', String(proc.pid), '/T', '/F'], { windowsHide: true }, () => {});
    else proc.kill('SIGKILL');
  }, 20000);
  return true;
}

module.exports = { loaderVersions, fabricLoaderNeed, cmpVer, unbindOneConfig, ensureOptions, versions, launch, isRunning, pid, stop, applyFpsPreset, applyPerfProfile, PERF_PROFILES, BOOST_MODS, boostMods, detectGpu, preparePackBoost, SLIME_MOD_VERSIONS, SLIME_MOD_JARS, slimeJar, slimeLoaders, newestQuilt,
  dropClashingBoost, boostSkips, carryOverSettings, onLangChange, followGameLang };
