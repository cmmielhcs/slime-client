const { app, BrowserWindow, ipcMain, shell, Menu, dialog, nativeImage } = require('electron');
const fs = require('fs');
const path = require('path');
const store = require('./store');
const auth = require('./auth');
const game = require('./game');
const modrinth = require('./modrinth');
const slime = require('./slimeapi');
const hosting = require('./hosting');
const discord = require('./discord');
const updater = require('./updater');
const skins = require('./skins');
const packs = require('./packs');
const launchers = require('./launchers');

const ASSETS = path.join(__dirname, '..', '..', 'assets');
if (process.env.SLIME_SHOTS && !app.isPackaged) {
  // SLIME_SHOTS_GPU=1: keep the GPU (frame-time measurements); screenshots are steadier without it
  if (!process.env.SLIME_SHOTS_GPU) app.disableHardwareAcceleration();
  // a covered window stops painting on Windows – the screenshots would show old frames
  app.commandLine.appendSwitch('disable-features', 'CalculateNativeWinOcclusion');
  app.commandLine.appendSwitch('disable-renderer-backgrounding');
  app.commandLine.appendSwitch('disable-background-timer-throttling');
}
// celebration sounds may start without a click (the daily bonus plays right after start-up)
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');
let win;

function createWindow() {
  Menu.setApplicationMenu(null);
  const storeShots = process.env.SLIME_SHOTS_STORE && !app.isPackaged; // Microsoft Store screenshots need 1366Ã—768+
  // SLIME_SHOTS_SIZE=1920x1040: check the layout of a maximised window
  const [bigW, bigH] = !app.isPackaged && /^\d+x\d+$/.test(process.env.SLIME_SHOTS_SIZE || '') ? process.env.SLIME_SHOTS_SIZE.split('x').map(Number) : [];
  win = new BrowserWindow({
    width: bigW || (storeShots ? 1366 : 1180),
    height: bigH || (storeShots ? 768 : 720),
    minWidth: 980,
    minHeight: 620,
    frame: false,
    show: false,
    backgroundColor: '#070a08',
    title: 'Slime Client',
    icon: path.join(ASSETS, 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, '..', 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });
  win.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));
  win.once('ready-to-show', () => win.show());
  win.on('maximize', () => win.webContents.send('win:state', { maximized: true }));
  win.on('unmaximize', () => win.webContents.send('win:state', { maximized: false }));
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https:\/\/(modrinth\.com|www\.curseforge\.com|www\.minecraft\.net)\//.test(url)) shell.openExternal(url);
    // shared clips (2.19): the clip page on the Slime server
    else if (/^https?:\/\/[^/]+\/c\/[\w-]{4,16}$/.test(url) && url.startsWith(String(require('./store').load().serverUrl || '').replace(/\/+$/, '') + '/c/')) shell.openExternal(url);
    return { action: 'deny' };
  });
}

const send = (ch, data) => win && !win.isDestroyed() && win.webContents.send(ch, data);
// 2.38: a language picked in the game switches the launcher too
game.onLangChange((id) => send('lang:changed', id));
const dataUrl = (file) => `data:image/png;base64,${fs.readFileSync(file).toString('base64')}`;

// ---------------------------------------------------------------- window
ipcMain.on('win:minimize', () => win.minimize());
ipcMain.on('win:maximize', () => (win.isMaximized() ? win.unmaximize() : win.maximize()));
ipcMain.on('win:close', () => win.close());

// 2.36: the song playing now (title, artist, cover) for the Interactive background "Cover Beat"
const nowPlaying = require('./nowplaying');
ipcMain.on('np:watch', (_e, on) => (on ? nowPlaying.start((t) => send('np:track', t)) : nowPlaying.stop()));
// 2.36: the sound your PC plays (spectrum + wave only) for the Interactive backgrounds
const loopback = require('./loopback');
ipcMain.on('loop:watch', (_e, on) => (on ? loopback.start((f) => send('loop:frame', f)) : loopback.stop()));
app.on('will-quit', () => { nowPlaying.stop(); loopback.stop(); });

// ---------------------------------------------------------------- account
ipcMain.handle('auth:restore', () => auth.restore());
ipcMain.handle('auth:login', () => auth.login());
// 2.38: welcome setup – sign in through the player's own browser; the status (code, finishing) goes to the window
ipcMain.handle('auth:loginBrowser', (e) => auth.loginBrowser((st) => { try { e.sender.send('auth:browserStatus', st); } catch {} }));
ipcMain.handle('auth:cancelBrowser', () => auth.cancelBrowserLogin());
ipcMain.handle('auth:reopenBrowser', () => auth.reopenBrowserLogin());
ipcMain.handle('welcome:modules', () => { try { return JSON.parse(require('fs').readFileSync(require('path').join(__dirname, '../renderer/modules.json'), 'utf8')); } catch { return null; } });
ipcMain.handle('auth:logout', () => auth.logout());

// ---------------------------------------------------------------- Slime account & shop
ipcMain.handle('slime:state', () => slime.refresh());
ipcMain.handle('slime:reconnect', () => auth.reconnectSlime());
ipcMain.handle('slime:buy', (_e, type, id, coupon) => slime.buy(type, id, coupon));
ipcMain.handle('slime:equip', (_e, cosmetics) => slime.equip(cosmetics));
ipcMain.handle('slime:nametag', (_e, style) => slime.nametag(style));
ipcMain.handle('slime:theme', (_e, accent) => slime.theme(accent));
ipcMain.handle('slime:grant', (_e, name, points, plus) => slime.grant(name, points, plus));
ipcMain.handle('slime:gift', (_e, to, type, id, quote) => slime.gift(to, type, id, quote));
ipcMain.handle('slime:adminGift', (_e, to, type, id) => slime.adminGift(to, type, id));
ipcMain.handle('slime:testAccount', (_e, on, reset) => slime.testAccount(Boolean(on), Boolean(reset)));
ipcMain.handle('slime:testPoints', (_e, n) => slime.testPoints(n));
ipcMain.handle('slime:giftsSeen', () => slime.giftsSeen());
ipcMain.handle('slime:setBadge', (_e, badge) => slime.setBadge(badge));
ipcMain.handle('slime:bio', (_e, body) => slime.bio(body));
ipcMain.handle('slime:grantBadge', (_e, name, badge, on) => slime.grantBadge(name, badge, on));
ipcMain.handle('slime:capeRequest', (_e, name, image, anim) => slime.capeRequest(name, image, anim));
ipcMain.handle('slime:capesSeen', () => slime.capesSeen());
ipcMain.handle('slime:adminCapes', () => slime.adminCapes());
ipcMain.handle('slime:reviewCape', (_e, review) => slime.reviewCape(review));
ipcMain.handle('slime:renameCape', (_e, id, name) => slime.renameCape(id, name));
ipcMain.handle('slime:removeCape', (_e, id, reason) => slime.removeCape(id, reason));
ipcMain.handle('slime:image', (_e, p) => slime.image(p));
ipcMain.handle('slime:request', (_e, method, p, body) => slime.request(method, p, body));
ipcMain.handle('slime:giftNote', (_e, to, type, id, message) => slime.giftNote(to, type, id, message));
ipcMain.handle('slime:uploadClip', (_e, bytes, title) => slime.uploadClip(bytes, title));
// a cape picture for "Submit a cape": picked here, checked (PNG, 2:1) by the server
// The colours you pick most, shared with the game (RecentColors.java) through one file in your user folder, so the
// same five show under every colour picker in the launcher and the click GUI.
const RECENT_COLORS = path.join(require('os').homedir(), '.slimeclient', 'recent-colors.json');
function readRecentColors() {
  try {
    const j = JSON.parse(fs.readFileSync(RECENT_COLORS, 'utf8'));
    return Array.isArray(j.colors) ? j.colors.filter((e) => e && /^#[0-9A-F]{6}$/.test(e.c)) : [];
  } catch {
    return [];
  }
}
const topColors = (list) => list.slice().sort((a, b) => (b.n || 0) - (a.n || 0) || (b.t || 0) - (a.t || 0)).slice(0, 5).map((e) => e.c);
ipcMain.handle('colors:recent', () => topColors(readRecentColors()));
ipcMain.handle('colors:use', (_e, hex) => {
  hex = String(hex || '').toUpperCase();
  if (!/^#[0-9A-F]{6}$/.test(hex)) return topColors(readRecentColors());
  const list = readRecentColors();
  const e = list.find((x) => x.c === hex);
  if (e) { e.n = (e.n || 0) + 1; e.t = Date.now(); } else list.push({ c: hex, n: 1, t: Date.now() });
  // keep the list short: the 40 most used
  const keep = list.sort((a, b) => b.n - a.n || b.t - a.t).slice(0, 40);
  try {
    fs.mkdirSync(path.dirname(RECENT_COLORS), { recursive: true });
    fs.writeFileSync(RECENT_COLORS, JSON.stringify({ colors: keep }, null, 1));
  } catch {}
  return topColors(keep);
});

ipcMain.handle('slime:pickCape', async () => {
  // any picture: one that is not a ready cape texture (wrong shape, too big, not a PNG) is cut to fit in the launcher
  const pick = await dialog.showOpenDialog(win, { title: 'Choose your cape picture', properties: ['openFile'],
    filters: [{ name: 'Pictures', extensions: ['png', 'jpg', 'jpeg', 'webp', 'gif', 'bmp'] }] });
  if (pick.canceled || !pick.filePaths[0]) return null;
  const buf = fs.readFileSync(pick.filePaths[0]);
  if (buf.length > 25 * 1024 * 1024) throw new Error('That picture is too big (25 MB at most).');
  const ext = path.extname(pick.filePaths[0]).slice(1).toLowerCase();
  const mime = { jpg: 'jpeg', jpeg: 'jpeg', webp: 'webp', gif: 'gif', bmp: 'bmp' }[ext] || 'png';
  return `data:image/${mime};base64,${buf.toString('base64')}`;
});

// ---------------------------------------------------------------- friends & presence
ipcMain.handle('friends:list', () => slime.friends());
ipcMain.handle('quests:list', () => slime.quests());
ipcMain.handle('quests:claim', (_e, id) => slime.claimQuest(id));
ipcMain.handle('friends:add', (_e, name) => slime.addFriend(name));
ipcMain.handle('friends:remove', (_e, name) => slime.removeFriend(name));

// What you are doing, for your friends and your playtime stats. Sent on every change and every minute
// while playing, every two minutes while only the launcher is open.
let presence = { state: 'launcher' };
let presenceTimer = null;
function report(next) {
  if (next) {
    const same = next.state === presence.state && next.server === presence.server;
    presence = next;
    if (same) return;
  }
  clearTimeout(presenceTimer);
  slime.activity(presence.state, presence.server, presence.version);
  presenceTimer = setTimeout(report, presence.state === 'launcher' ? 120000 : 60000);
}
app.whenReady().then(() => setTimeout(report, 5000));

ipcMain.handle('skin:get', async (_e, url) => {
  url = String(url || '').replace(/^http:/, 'https:');
  if (!/^https:\/\/textures\.minecraft\.net\//.test(url)) return null;
  const res = await fetch(url);
  if (!res.ok) return null;
  return `data:image/png;base64,${Buffer.from(await res.arrayBuffer()).toString('base64')}`;
});

// ---------------------------------------------------------------- skin changer
ipcMain.handle('skin:pick', async () => {
  const r = await dialog.showOpenDialog(win, { title: 'Choose a skin', filters: [{ name: 'Minecraft skin', extensions: ['png'] }], properties: ['openFile'] });
  if (r.canceled || !r.filePaths[0]) return null;
  const buf = skins.checkSkin(fs.readFileSync(r.filePaths[0]));
  return { image: skins.toDataUrl(buf), name: path.basename(r.filePaths[0], path.extname(r.filePaths[0])) };
});
ipcMain.handle('skin:player', (_e, name) => skins.ofPlayer(name));
ipcMain.handle('skin:head', (_e, name) => skins.headSkin(name));

// Skindex (minecraftskins.com) in a window of its own: it has no API and sits behind a browser check, so
// the real site is shown. Every skin page gets a "Use in Slime Client" button, and any skin downloaded
// there goes straight into the Change skin dialog instead of the Downloads folder.
const { blockAds, AD_CSS } = require('./skindex-adblock');
const SKINDEX = 'https://www.minecraftskins.com';
let skindexWin = null, skindexHooked = false;
const SKINDEX_BUTTON = `(() => {
  if (!/^\\/skin\\/\\d+/.test(location.pathname) || document.getElementById('slime-use-skin')) return;
  const id = location.pathname.split('/')[2];
  const b = document.createElement('button');
  b.id = 'slime-use-skin';
  b.textContent = 'Use in Slime Client';
  b.style.cssText = 'position:fixed;right:24px;bottom:24px;z-index:2147483647;padding:14px 22px;border:0;border-radius:14px;font:700 16px system-ui,sans-serif;color:#0b1a0e;background:linear-gradient(135deg,#9dff8c,#4fe36a);box-shadow:0 10px 30px rgba(79,227,106,.45);cursor:pointer';
  b.onclick = () => {
    const a = [...document.querySelectorAll('a[href*="/download"]')].find((x) => x.href.includes(id)) || document.querySelector('a[href*="/download"]');
    location.href = a ? a.href : '/skin/download/' + id;
  };
  document.body.append(b);
})();`;

function openSkindex() {
  if (skindexWin && !skindexWin.isDestroyed()) {
    skindexWin.focus();
    return true;
  }
  skindexWin = new BrowserWindow({
    width: 1200, height: 820, minWidth: 800, minHeight: 560, parent: win, title: 'Skindex â€“ pick a skin',
    autoHideMenuBar: true, backgroundColor: '#0b100c', icon: path.join(ASSETS, 'icon.png'),
    webPreferences: { partition: 'persist:skindex', sandbox: true, contextIsolation: true, nodeIntegration: false },
  });
  const wc = skindexWin.webContents;
  // stay on Skindex: pop-ups and links elsewhere open in the normal browser
  wc.setWindowOpenHandler(({ url }) => {
    if (url.startsWith(SKINDEX)) wc.loadURL(url);
    else if (/^https?:/.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  wc.on('will-navigate', (e, url) => {
    if (!url.startsWith(SKINDEX) && !/challenges\.cloudflare\.com/.test(url)) { e.preventDefault(); if (/^https?:/.test(url)) shell.openExternal(url); }
  });
  wc.on('dom-ready', () => wc.insertCSS(AD_CSS).catch(() => {}));
  wc.on('did-finish-load', () => wc.executeJavaScript(SKINDEX_BUTTON).catch(() => {}));
  wc.on('did-navigate-in-page', () => wc.executeJavaScript(SKINDEX_BUTTON).catch(() => {}));
  if (!skindexHooked) {
    skindexHooked = true;
    blockAds(wc.session);
    wc.session.on('will-download', (_e, item) => {
      const file = path.join(app.getPath('temp'), `slime-skindex-${Date.now()}.png`);
      item.setSavePath(file);
      const name = item.getFilename().replace(/\.png$/i, '').replace(/[-_]\d+$/, '').replace(/[-_]+/g, ' ').trim() || 'Skindex skin';
      item.once('done', (_d, st) => {
        if (st !== 'completed') return;
        try {
          const buf = skins.checkSkin(fs.readFileSync(file));
          send('skin:picked', { image: skins.toDataUrl(buf), name: name.slice(0, 32) });
          if (win && !win.isDestroyed()) win.focus();
        } catch (err) {
          send('skin:picked', { error: err.message });
        } finally {
          fs.rmSync(file, { force: true });
        }
      });
    });
  }
  skindexWin.on('closed', () => { skindexWin = null; });
  skindexWin.loadURL(`${SKINDEX}/`);
  return true;
}
ipcMain.handle('skin:catalog', () => openSkindex());
ipcMain.handle('skin:library', () => skins.library());
ipcMain.handle('skin:forget', (_e, id) => skins.forget(id));
ipcMain.handle('skin:apply', async (_e, image, variant, name, prev) => {
  const buf = skins.fromDataUrl(image);
  const profile = await auth.setSkin(buf, variant);
  // keep the skin that was on before too, so switching back is one click
  if (prev && prev.image) {
    try {
      skins.remember(skins.fromDataUrl(prev.image), prev.variant, 'Previous', true);
    } catch {}
  }
  skins.remember(buf, variant, name);
  return profile;
});

// ---------------------------------------------------------------- settings & info
ipcMain.handle('settings:get', () => store.load());
ipcMain.handle('settings:set', (_e, patch) => {
  const s = store.save(patch);
  if ('discordRpc' in patch || 'discordClientId' in patch) discord.restart();
  return s;
});
ipcMain.handle('discord:status', () => discord.status());
// 2.39 Link your Discord: only Discord's own sign-in page opens in the browser
ipcMain.handle('discord:openLink', (_e, url) => {
  if (typeof url !== 'string' || !url.startsWith('https://discord.com/oauth2/authorize?')) return false;
  if (process.env.SLIME_SHOTS && !app.isPackaged) return true; // UI tests never open the real browser
  shell.openExternal(url);
  return true;
});

// 2.42: a tournament's Discord server – only invite links, checked by the Slime server and again here
ipcMain.handle('discord:openInvite', (_e, url) => {
  if (typeof url !== 'string' || !/^https:\/\/discord\.gg\/[\w-]{2,40}$/.test(url)) return false;
  if (process.env.SLIME_SHOTS && !app.isPackaged) return true; // UI tests never open the real browser
  shell.openExternal(url);
  return true;
});

// Discord status while the game runs, fed by the mod's "[SlimeRPC]" log lines.
function gameActivity(version, line) {
  const m = /\[SlimeRPC\] (\S+)/.exec(line);
  if (!m) return;
  const v = m[1];
  const state = v === 'menu' ? 'In the main menu' : v === 'singleplayer' ? 'Playing singleplayer' : `On ${v.slice(7)}`;
  discord.setActivity({ details: `Playing Minecraft ${version}`, state, start: gameStart, pid: game.pid() });
  if (v === 'menu' || v === 'singleplayer') report({ state: v, version });
  else if (v.startsWith('server:')) report({ state: 'server', server: v.slice(7), version });
}
let gameStart = null;
ipcMain.handle('app:info', async () => ({
  offline: require('./edition').offline,
  totalGb: store.totalGb,
  boostMods: await game.boostMods(),
  slimeVersions: game.SLIME_MOD_VERSIONS,
  slimeJars: game.SLIME_MOD_JARS,
  slimeLoaders: game.slimeLoaders(),
  version: app.getVersion(),
}));
ipcMain.handle('app:openFolder', (_e, which) => {
  const s = store.load();
  const dir = which === 'instance' ? store.paths.instance(s.pack ? `pack:${s.pack}` : s.version)
    : which === 'clips' ? path.join(store.paths.root, 'clips') : store.paths.root;
  fs.mkdirSync(dir, { recursive: true });
  shell.openPath(dir);
});
ipcMain.handle('app:applyFpsPreset', () => game.applyFpsPreset(store.load().version));
// a picture of the window as it is now (the Capri purchase scene breaks it into shards)
ipcMain.handle('app:snapshot', async (e) => (await e.sender.capturePage()).toDataURL());

ipcMain.handle('cosmetics:catalog', () => {
  const dir = path.join(ASSETS, 'cosmetics');
  const manifest = JSON.parse(fs.readFileSync(path.join(dir, 'manifest.json'), 'utf8'));
  for (const type of ['capes', 'shields', 'wings', 'bandanas', 'deaths', 'auras', 'armors']) {
    for (const c of manifest[type] || []) {
      const tex = c.base || c.id; // variants (mini wings) reuse their base item's textures
      c.image = dataUrl(path.join(dir, type, `${tex}.png`));
      // mythic cosmetics: every animation frame
      if (c.frames) c.images = Array.from({ length: c.frames }, (_, k) => dataUrl(path.join(dir, type, tex, `${k}.png`)));
      // 3D pack cosmetics and auras: an icon rendered from the cosmetics preview page (tools/angel)
      if (c.icon) c.iconImage = dataUrl(path.join(dir, 'icons', type, `${c.id}.png`));
    }
  }
  // companions preview as animated icons rendered from the in-game model (tools/companion-previews.ps1)
  for (const c of manifest.companions || []) {
    const icons = path.join(dir, 'companions', 'icons', c.id);
    // (a missing frame must never stop the catalog from loading: fall back to the Apex render / the first frame)
    const frame = (k) => { try { return dataUrl(path.join(icons, `${k}.png`)); } catch { try { return dataUrl(path.join(ASSETS, 'apex', `${c.id}.png`)); } catch { return null; } } };
    c.images = Array.from({ length: 16 }, (_, k) => frame(k));
    c.image = c.images[0];
    // the model's texture atlas, for the 3D pet in the launcher's previews (companion.js)
    // style variants (minibot_overdrive, …) share their base pet's atlas; a missing file must never block the launcher
    const tex = fs.existsSync(path.join(dir, 'companions', `${c.id}.png`)) ? c.id : c.base || c.id;
    try { c.atlas = dataUrl(path.join(dir, 'companions', `${tex}.png`)); } catch { c.atlas = null; }
    if (c.frames) c.atlasFrames = Array.from({ length: c.frames }, (_, k) => { try { return dataUrl(path.join(dir, 'companions', tex, `${k}.png`)); } catch { return null; } });
  }
  // death effects: the sprite atlas their previews are drawn from (deathfx.js)
  const deathAtlas = dataUrl(path.join(dir, 'deaths', 'fx.png'));
  // the four pack deaths (packdeath.js) also need their feathers, the phoenix, the emerald and the pack's wings + halo
  const packTex = Object.fromEntries(['feathers', 'flames', 'phoenix', 'emerald'].map((k) => [k, dataUrl(path.join(dir, 'deaths', `death_${k}.png`))]));
  const PACK = { ascension: ['fallenangel', 'brokenhalo'], rebirth: ['phoenixplume', 'flamering'] };
  for (const c of manifest.deaths || []) {
    c.atlas = deathAtlas;
    if (!['ascension', 'rebirth', 'void', 'emerald'].includes(c.kind)) continue;
    c.packTex = packTex;
    if (PACK[c.kind]) {
      c.packWings = dataUrl(path.join(dir, 'wings', `${PACK[c.kind][0]}.png`));
      c.packHalo = dataUrl(path.join(dir, 'bandanas', `${PACK[c.kind][1]}.png`));
    }
  }
  manifest.icon = dataUrl(path.join(ASSETS, 'icon.png'));
  manifest.badgePlus = dataUrl(path.join(ASSETS, 'badge-plus.png'));
  // the badges as frame strips (tools/gen-badges.js), animated by the launcher like in the game
  manifest.badgeImages = Object.fromEntries(['slime', 'plus', 'beta', 'bughunter', 'designer', 'partner', 'apex', 'apexmaster', 'collector_rare', 'collector_epic', 'collector_legendary', 'collector_mythic', 'collector_ultra', 'millionaire', 'points500k', 'points1m', 'hours500', 'hours1000', 'moderator', 'owner']
    .map((id) => [id, dataUrl(path.join(ASSETS, 'badges', `${id}.png`))]));
  return manifest;
});

// ---------------------------------------------------------------- modpacks
ipcMain.handle('packs:list', () => ({ packs: packs.list(), selected: store.load().pack || null }));
ipcMain.handle('packs:create', (_e, opts) => packs.create(opts));
ipcMain.handle('packs:update', (_e, id, patch) => packs.update(id, patch));
// 2.38.1: the loader versions for the pack's version picker, and moving the mods along after a Minecraft change
ipcMain.handle('packs:loaderVersions', (_e, loader, mc) => require('./game').loaderVersions(loader, mc));
ipcMain.handle('packs:switchMods', (e, id) => require('./modrinth').switchMods(`pack:${id}`, (p) => e.sender.send('packs:progress', p)));
// 2.21: a picture of your own for a modpack – cut to a square from the middle and made 256px
ipcMain.handle('packs:pickIcon', async () => {
  const pick = await dialog.showOpenDialog(win, { title: 'Choose a picture for the modpack', properties: ['openFile'],
    filters: [{ name: 'Pictures', extensions: ['png', 'jpg', 'jpeg'] }] });
  if (pick.canceled || !pick.filePaths[0]) return null;
  let img = nativeImage.createFromPath(pick.filePaths[0]);
  if (img.isEmpty()) throw new Error('That picture could not be opened – use a PNG or JPG.');
  const { width, height } = img.getSize(), side = Math.min(width, height);
  img = img.crop({ x: Math.floor((width - side) / 2), y: Math.floor((height - side) / 2), width: side, height: side });
  if (side > 256) img = img.resize({ width: 256, height: 256, quality: 'best' });
  return img.toDataURL();
});
ipcMain.handle('packs:remove', (_e, id) => {
  if (game.isRunning() && store.load().pack === id) throw new Error('Close Minecraft first.');
  packs.remove(id);
  if (store.load().pack === id) store.save({ pack: null });
  return true;
});
// null = play the plain version again
ipcMain.handle('packs:select', (_e, id) => store.save({ pack: id && packs.get(id) ? id : null }));
ipcMain.handle('packs:folder', (_e, id) => shell.openPath(packs.dir(id)));
ipcMain.handle('packs:search', (_e, source, query, offset) => packs.search(source, query, offset));
// imports report progress on "packs:progress"; the new pack is selected right away
const packProgress = (p) => send('packs:progress', p);
// a question for the player from here (main): the launcher shows it in its own dialog and answers on "ask:answer"
const asks = new Map();
let askSeq = 0;
function askRenderer(payload) {
  return new Promise((resolve) => {
    const id = ++askSeq;
    asks.set(id, resolve);
    send('ask:open', { id, ...payload });
  });
}
ipcMain.handle('ask:answer', (_e, id, value) => {
  const r = asks.get(id);
  asks.delete(id);
  if (r) r(value);
});
// mods that are on neither Modrinth nor CurseForge: warn, then Continue or Stop importing
packs.setConfirm(({ pack, mods }) => askRenderer({ kind: 'unknownMods', pack, mods }).then((v) => v === 'continue'));
ipcMain.handle('packs:install', async (_e, source, id) => {
  const r = await packs.install(source, id, packProgress);
  store.save({ pack: r.pack.id });
  return r;
});
ipcMain.handle('packs:importFile', async () => {
  const pick = await dialog.showOpenDialog(win, {
    title: 'Import a modpack', properties: ['openFile'],
    filters: [{ name: 'Modpack (Slime .slimepack, Modrinth .mrpack, CurseForge .zip)', extensions: ['slimepack', 'mrpack', 'zip'] }],
  });
  if (pick.canceled || !pick.filePaths[0]) return null;
  const r = await packs.importFile(pick.filePaths[0], packProgress);
  store.save({ pack: r.pack.id });
  return r;
});
// a pack saved as a .slimepack (for Slime players: with its Slime setup) or a .mrpack (any launcher)
ipcMain.handle('packs:export', async (_e, id, format) => {
  const p = packs.get(String(id || ''));
  if (!p) throw new Error('That modpack does not exist anymore.');
  const slime = format === 'slime', ext = slime ? 'slimepack' : 'mrpack';
  const pick = await dialog.showSaveDialog(win, {
    title: slime ? 'Export as Slime pack' : 'Export as Modrinth pack',
    defaultPath: path.join(app.getPath('downloads'), `${p.name.replace(/[\\/:*?"<>|]+/g, '').trim() || 'modpack'}.${ext}`),
    filters: [{ name: slime ? 'Slime Client modpack' : 'Modrinth modpack', extensions: [ext] }],
  });
  if (pick.canceled || !pick.filePath) return null;
  const r = await packs.exportPack(p.id, pick.filePath, packProgress, slime ? 'slime' : 'modrinth');
  shell.showItemInFolder(r.file);
  return r;
});
// modpacks from other launchers on this PC (Modrinth App, CurseForge, Prism Launcher)
// 2.26.2: friends' modpacks. "Share my modpack with friends" (off by default) uploads what you play when you start the
// game – only when it changed since the last upload; friends who added you back copy it with one click.
const SHARED_FILE = () => path.join(store.paths.root, 'shared-pack.json');
let shareBusy = false;
ipcMain.handle('packs:shareNow', async (_e, key, force) => {
  if (shareBusy || !slime.uploadSharedPack) return { skipped: true };
  key = String(key || '');
  const sig = packs.signature(key);
  let last = {};
  try { last = JSON.parse(fs.readFileSync(SHARED_FILE(), 'utf8')); } catch {}
  if (!force && last.key === key && last.sig === sig) return { skipped: true };
  shareBusy = true;
  const tmp = path.join(app.getPath('temp'), `slime-share-${Date.now()}.slimepack`);
  try {
    const r = await packs.exportShare(key, tmp);
    const size = fs.statSync(tmp).size;
    if (size > 80 * 1024 * 1024) throw new Error(`Your modpack is too big to share (${Math.round(size / 1048576)} MB of files that are not on Modrinth or CurseForge – at most 80 MB).`);
    await slime.uploadSharedPack(fs.readFileSync(tmp), { ...r.pack, mods: r.mods, resourcepacks: r.resourcepacks, shaders: r.shaders, hash: sig });
    fs.writeFileSync(SHARED_FILE(), JSON.stringify({ key, sig, at: Date.now() }));
    return { shared: true, name: r.pack.name, size };
  } finally {
    shareBusy = false;
    fs.rmSync(tmp, { force: true });
  }
});
ipcMain.handle('packs:shareOff', async () => {
  fs.rmSync(SHARED_FILE(), { force: true });
  return slime.request('POST', '/api/sharedpack/off', {});
});
/** A friend's shared modpack, copied 1:1 as a new modpack of your own (and selected). */
ipcMain.handle('packs:copyFriend', async (_e, name) => {
  if (!slime.downloadSharedPack) throw new Error('Sharing modpacks needs the Slime server.');
  packProgress({ stage: `Downloading ${name}'s modpack`, percent: 1 });
  const buf = await slime.downloadSharedPack(String(name || ''));
  const tmp = path.join(app.getPath('temp'), `slime-friend-${Date.now()}.slimepack`);
  fs.writeFileSync(tmp, buf);
  try {
    const r = await packs.importFile(tmp, packProgress);
    r.pack = packs.update(r.pack.id, { name: `${r.pack.name} (${name})`.slice(0, 40) });
    store.save({ pack: r.pack.id });
    return r;
  } finally {
    fs.rmSync(tmp, { force: true });
  }
});
// 2.26.4: Slime Packs – modpacks the owner suggests (Modpacks → Slime Packs). Everyone installs them, the owner uploads.
ipcMain.handle('slimepacks:list', () => slime.slimePacks());
/** 2.31.2: pictures for a Slime Pack (several at once, at most `max`): each at most 1280 px wide, as JPEG data URLs. */
ipcMain.handle('slimepacks:pickImages', async (_e, max) => {
  const pick = await dialog.showOpenDialog(win, { title: 'Choose pictures for the Slime Pack', properties: ['openFile', 'multiSelections'],
    filters: [{ name: 'Pictures', extensions: ['png', 'jpg', 'jpeg', 'webp'] }] });
  if (pick.canceled || !pick.filePaths.length) return [];
  const out = [];
  for (const f of pick.filePaths.slice(0, Math.max(0, Math.min(12, Number(max) || 12)))) {
    let img = nativeImage.createFromPath(f);
    if (img.isEmpty()) continue;
    if (img.getSize().width > 1280) img = img.resize({ width: 1280, quality: 'best' });
    out.push(`data:image/jpeg;base64,${img.toJPEG(86).toString('base64')}`);
  }
  if (!out.length) throw new Error('Those pictures could not be opened – use PNG or JPG.');
  return out;
});
const dataUrlBytes = (u) => Buffer.from(String(u).replace(/^data:[^,]*,/, ''), 'base64');
/** Owner: the pack's pictures in order – [{ k }] keeps one already on the server, [{ data }] uploads a new one. */
async function saveSlimePackImages(id, items) {
  const list = (Array.isArray(items) ? items : []).filter((it) => it && (it.data || typeof it.k === 'string')).slice(0, 12);
  // the removed ones go first, so there is room for the new ones (12 at most on the server)
  await slime.request('POST', '/api/admin/slimepacks', { id, images: list.filter((it) => !it.data).map((it) => it.k) });
  const keys = [];
  for (const it of list) keys.push(it.data ? (await slime.uploadSlimePackImage(id, dataUrlBytes(it.data), true)).key : it.k);
  await slime.request('POST', '/api/admin/slimepacks', { id, images: keys });
  return (await slime.slimePacks()).find((p) => p.id === id) || null; // with full picture URLs
}
ipcMain.handle('slimepacks:saveImages', (_e, id, items) => saveSlimePackImages(String(id), items));
/** Owner: uploads one of your modpacks (key "pack:<id>") as a Slime Pack – new, or as the new file of `meta.id`. */
ipcMain.handle('slimepacks:upload', async (_e, key, meta, images) => {
  const tmp = path.join(app.getPath('temp'), `slime-sp-${Date.now()}.slimepack`);
  try {
    packProgress({ stage: 'Packing the modpack', percent: 5 });
    const r = await packs.exportShare(String(key || ''), tmp, packProgress);
    packProgress({ stage: 'Uploading to the Slime server', percent: 80 });
    // 2.33: streamed from the disk (big packs with 185+ mods), not read into memory first
    let out = await slime.uploadSlimePack(await fs.openAsBlob(tmp, { type: 'application/zip' }), {
      id: meta.id || null, name: meta.name, description: meta.description, mc: r.pack.mc, loader: r.pack.loader,
      mods: r.mods, resourcepacks: r.resourcepacks, shaders: r.shaders,
    });
    if (Array.isArray(images)) {
      packProgress({ stage: 'Uploading the pictures', percent: 92 });
      return (await saveSlimePackImages(out.pack.id, images)) || out.pack;
    }
    packProgress({ stage: 'Done', percent: 100 });
    return out.pack;
  } finally {
    fs.rmSync(tmp, { force: true });
  }
});
/** Everyone: installs a Slime Pack as a new modpack of your own (and selects it). */
ipcMain.handle('slimepacks:install', async (_e, id, name) => {
  packProgress({ stage: `Downloading ${name}`, percent: 1 });
  const buf = await slime.downloadSlimePack(String(id || ''));
  const tmp = path.join(app.getPath('temp'), `slime-sp-${Date.now()}.slimepack`);
  fs.writeFileSync(tmp, buf);
  try {
    const r = await packs.importFile(tmp, packProgress);
    r.pack = packs.update(r.pack.id, { name: String(name || r.pack.name).slice(0, 40) });
    store.save({ pack: r.pack.id });
    return r;
  } finally {
    fs.rmSync(tmp, { force: true });
  }
});
ipcMain.handle('packs:launchers', () => launchers.scan());
ipcMain.handle('packs:importLauncher', async (_e, id) => {
  const r = await launchers.importInstance(String(id || ''), packProgress);
  store.save({ pack: r.pack.id });
  return r;
});

// ---------------------------------------------------------------- versions & launch
ipcMain.handle('versions:list', () => game.versions());

ipcMain.handle('game:launch', () => startGame());
// a friend's hosted world: a local port into the Slime server's tunnel, then straight into the game (or the address,
// when the game is already open)
ipcMain.handle('host:join', async (_e, hostUuid, launch) => {
  const port = await hosting.joinWorld(String(hostUuid || ''));
  const address = `127.0.0.1:${port}`;
  if (!launch || game.isRunning()) return { address, running: true };
  // 2.43: the game knows whose world this is (party pings and the chest search work there)
  await startGame(address, { friendWorld: `${String(hostUuid)}@${address}` });
  return { address, running: false };
});
// 2.28: the server browser – live status pings, and adding a server to the shared list
ipcMain.handle('servers:ping', (_e, address) => require('./serverping').ping(address));
ipcMain.handle('servers:mine', () => require('./serverlist').addresses());
ipcMain.handle('servers:add', (_e, address, name) => require('./serverlist').add(address, name));
// a friend's Join button: launch straight onto their server
ipcMain.handle('game:join', (_e, address) => {
  const a = String(address || '').trim();
  if (!/^[\w.-]+(:\d{1,5})?$/.test(a)) throw new Error('That server address is not valid.');
  return startGame(a);
});

// 2.43: the Hideout page – the game starts right in a hideout (u:<player> or c:<clan>)
ipcMain.handle('game:hideout', (_e, key) => {
  if (!/^[uc]:[A-Za-z0-9-]{1,40}$/.test(String(key))) throw new Error('That hideout does not exist.');
  return startGame(null, { hideout: String(key) });
});

/** The mod polls for this file; written under another name first, so it never reads half an answer. */
async function answerJoin(gameDir, { host, id }) {
  let answer;
  try {
    answer = { id, port: await hosting.joinWorld(host) };
  } catch (e) {
    answer = { id, error: e.message || 'Could not join that world.' };
  }
  try {
    const file = path.join(gameDir, 'config', 'slimeclient-join.json');
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(`${file}.tmp`, JSON.stringify(answer));
    fs.renameSync(`${file}.tmp`, file);
  } catch (e) {
    console.error('Could not answer the game\'s join request:', e.message);
  }
}

async function startGame(join, opts = {}) {  const authorization = await auth.launchAuth();
  const s = store.load();
  // a modpack plays its own Minecraft version; the Slime mod is in it when there is a build for its loader (2.27)
  const prof = packs.profile(s.pack ? `pack:${s.pack}` : s.version), mc = prof.mc;
  const slimeMod = game.SLIME_MOD_VERSIONS.includes(mc) && (!prof.pack || (Boolean(game.slimeJar(mc, prof.loader)) && prof.pack.slimeMod !== false));
  if (opts.benchmark && !slimeMod) throw new Error(`The FPS test needs the Slime mod – this version or loader doesn't have it (or "Use Slime Mods" is off).`);
  if (opts.hideout && !slimeMod) throw new Error(`Hideouts need the Slime mod – this version or loader doesn't have it (or "Use Slime Mods" is off).`);
  await game.launch(authorization, {
    slimeArgs: slime.gameArgs(),
    join,
    benchmark: opts.benchmark || null,
    hideout: opts.hideout || null,
    friendWorld: opts.friendWorld || null,
    // 2.25: mods that would crash the game – take them out, start anyway or stop
    onConflicts: (list, where) => askRenderer({ kind: 'modConflicts', list, mc: where.mc, pack: prof.pack ? prof.pack.name : null }),
    onProgress: (p) => {
      send('game:progress', p);
      if (p.started && !gameStart) {
        gameStart = Date.now();
        discord.setActivity({ details: `Playing Minecraft ${mc}`, state: 'Starting the game', start: gameStart, pid: game.pid() });
        // versions with the Slime mod report what they do themselves ([SlimeRPC]); others just "in game"
        report({ state: slimeMod ? 'menu' : 'game', version: mc });
      }
      if (p.started && s.afterLaunch === 'hide' && win.isVisible()) win.hide();
    },
    onLog: (line) => {
      send('game:log', line);
      gameActivity(mc, line);
      // the mod opened (or closed) its world for friends: run the tunnel to the Slime server
      const h = hosting.onGameLog(line);
      if (h) Promise.resolve(h).then((r) => send('host:status', r));
      // the player pressed Join in the game: open the tunnel and hand the mod its local port
      const j = hosting.joinRequest(line);
      if (j) answerJoin(store.paths.instance(prof.key), j);
    },
    onCrashCheck: () => {
      if (!win.isVisible()) win.show();
      send('game:crashCheck');
    },
    onExit: async (code, crash, crashLog) => {
      lastCrash = crash || null;
      lastCrashLog = crashLog ? { ...crashLog, version: app.getVersion(), at: Date.now() } : null;
      gameStart = null;
      hosting.stopHosting();
      discord.setActivity({ details: 'In the launcher', state: 'Getting ready to play' });
      report({ state: 'launcher' });
      if (!win.isVisible()) win.show();
      await slime.refresh(); // points earned and purchases made in-game
      send('game:exit', { code, cosmetics: store.load().cosmetics, crash: crash || null, canReport: Boolean(lastCrashLog && slime.gameArgs()) });
      setTimeout(() => autoBackup('after playing'), 4000); // 2.26: the settings changed in game go to the cloud
      if (opts.benchmark) send('bench:result', benchFinished(opts.benchmark, prof, s));
    },
  });
  return true;
}

// ---------------------------------------------------------------- FPS test (2.25)
// The mod (-Dslimeclient.benchmark=<file>) makes a test world with a fixed seed, flies the same 30 s route and writes
// its frame times there; the launcher keeps the last runs, each with what was set, so you can compare them.
const benchFile = () => path.join(store.paths.root, 'fps-test.json');
function benchFinished(file, prof, s) {
  let r;
  try { r = JSON.parse(fs.readFileSync(file, 'utf8')); } catch { return { error: 'The FPS test did not finish – the game was closed before the 30 seconds were over.' }; }
  try { fs.unlinkSync(file); } catch {}
  if (!r || !r.frames) return { error: 'The FPS test did not measure anything.' };
  let mods = 0;
  try { mods = fs.readdirSync(path.join(prof.dir, 'mods')).filter((f) => f.endsWith('.jar')).length; } catch {}
  const PROFILE = { low: 'Low-end PC', balanced: 'Balanced', fps: 'Max FPS', quality: 'Quality' };
  const entry = {
    at: Date.now(), avg: r.avg, low1: r.low1, low01: r.low01, min: r.min, max: r.max, frames: r.frames, seconds: r.seconds,
    mc: prof.mc, pack: prof.pack ? prof.pack.name : null, renderDistance: r.renderDistance || null, shader: r.shader || null,
    profile: s.perfProfile ? PROFILE[s.perfProfile] || s.perfProfile : null, boost: s.fpsBoost !== false, mods, memoryMb: s.memoryMb,
  };
  const list = [entry, ...(store.load().benchmarks || [])].slice(0, 20);
  store.save({ benchmarks: list });
  return { result: entry, previous: list[1] || null };
}
ipcMain.handle('bench:list', () => store.load().benchmarks || []);
ipcMain.handle('bench:clear', () => { store.save({ benchmarks: [] }); return []; });
ipcMain.handle('bench:run', async () => {
  if (game.isRunning()) throw new Error('Close Minecraft first – the FPS test starts its own game.');
  const file = benchFile();
  try { fs.unlinkSync(file); } catch {}
  await startGame(null, { benchmark: file });
  return true;
});
// the fix the crash analysis offered: take the mod out (to mods-disabled), install what was missing, or open the report
let lastCrash = null;
// Crash reporter: sends the crash report (or the end of the log) and the mod list to the Slime server, where the owner reads it.
let lastCrashLog = null;
ipcMain.handle('crash:send', async (_e, note) => {
  const c = lastCrashLog;
  if (!c) throw new Error('There is no crash to send.');
  let report = '';
  try { if (c.report) report = fs.readFileSync(c.report, 'utf8').slice(0, 250000); } catch {}
  let mods = [];
  try {
    const s = store.load();
    mods = fs.readdirSync(path.join(store.paths.instance(s.pack ? `pack:${s.pack}` : s.version), 'mods')).filter((f) => f.endsWith('.jar'));
  } catch {}
  const text = [report || '(no crash-reports file)', '', '---- mods ----', mods.join('\n'), '', '---- last log lines ----', c.log || ''].join('\n');
  // 2.31.3: what the Crash Assistant found here goes along, so the owner's summary says it too
  let analysis = null;
  try {
    const s = store.load(), a = lastCrash, os = require('os');
    const pack = s.pack ? (packs.list().find((p) => p.id === s.pack) || null) : null;
    analysis = {
      ...(a ? { cause: a.cause, confidence: a.confidence, title: a.title, detail: a.detail, notes: a.notes, addedSince: a.addedSince, exitCode: a.exitCode,
        suspects: (a.suspects || []).map((x) => ({ name: x.name, file: x.file, reason: x.reason })) } : {}),
      pc: { ...((a && a.pc) || {}), os: `${os.type()} ${os.release()}` },
      loader: pack ? pack.loader : 'fabric', pack: pack ? pack.name : null,
    };
  } catch {}
  const r = await slime.request('POST', '/api/crash', { text, version: c.version, mc: c.mc, note: String(note || '').slice(0, 300), analysis });
  lastCrashLog = null;
  return r.result;
});

// ---------------------------------------------------------------- clips (recorded by the Clips module in game)
// <root>/clips/<id>/ holds frame0000.jpg â€¦ and clip.json ({ fps, frames, width, height, at, server }), plus clip.avi.
const clipsDir = () => path.join(store.paths.root, 'clips');
const clipPath = (id) => {
  if (!/^[\w-]{1,64}$/.test(String(id))) throw new Error('Bad clip.');
  return path.join(clipsDir(), id);
};
ipcMain.handle('clips:list', () => {
  let dirs = [];
  try { dirs = fs.readdirSync(clipsDir(), { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name); } catch { return []; }
  const out = [];
  for (const id of dirs) {
    try {
      const meta = JSON.parse(fs.readFileSync(path.join(clipPath(id), 'clip.json'), 'utf8'));
      // 2.39.2: a clip saved as a video keeps only thumb.jpg (its first frame) next to clip.webm
      const thumb = ['thumb.jpg', 'frame0000.jpg'].map((f) => path.join(clipPath(id), f)).find((f) => fs.existsSync(f)) || '';
      // 2.39.3: how much room the clip takes, and whether its frames are still there (not saved as a video yet)
      let bytes = 0, hasFrames = false;
      for (const f of fs.readdirSync(clipPath(id))) {
        try { bytes += fs.statSync(path.join(clipPath(id), f)).size; } catch {}
        if (!hasFrames && /^frame\d+\.jpg$/.test(f)) hasFrames = true;
      }
      out.push({ id, ...meta, bytes, hasFrames, thumb: fs.existsSync(thumb) ? `data:image/jpeg;base64,${fs.readFileSync(thumb).toString('base64')}` : null,
        hasVideo: ['clip.mp4', 'clip.webm'].some((f) => fs.existsSync(path.join(clipPath(id), f))) });
    } catch {}
  }
  return out.sort((a, b) => (b.at || 0) - (a.at || 0));
});
/** Every frame of a clip as file URLs, for the player and the WebM export. 2.37: no longer data URLs – a 60 FPS clip has
 * thousands of frames, and reading them all into base64 first froze the launcher for a long time. */
ipcMain.handle('clips:frames', (_e, id) => {
  const dir = clipPath(id);
  return fs.readdirSync(dir).filter((f) => /^frame\d+\.jpg$/.test(f)).sort()
    .map((f) => require('url').pathToFileURL(path.join(dir, f)).href);
});
/** 2.37: the voice chat recorded with a clip (clip.wav, 48 kHz mono), or null. */
ipcMain.handle('clips:audio', (_e, id) => {
  const f = path.join(clipPath(id), 'clip.wav');
  try { return fs.existsSync(f) ? new Uint8Array(fs.readFileSync(f)) : null; } catch { return null; }
});
/** 2.39.2: a clip that was saved as a video plays from clip.webm */
ipcMain.handle('clips:videoUrl', (_e, id) => {
  const f = ['clip.mp4', 'clip.webm'].map((n) => path.join(clipPath(id), n)).find((n) => fs.existsSync(n));
  return f ? require('url').pathToFileURL(f).href : null;
});
ipcMain.handle('clips:open', (_e, id) => {
  const dir = clipPath(id);
  const video = ['clip.mp4', 'clip.webm', 'clip.avi'].map((f) => path.join(dir, f)).find((f) => fs.existsSync(f));
  if (video) shell.showItemInFolder(video); else shell.openPath(dir);
  return true;
});
// a clip saved in game (clip.json is written last) shows up in the launcher right away, without a restart
let clipsWatch = null, clipsTimer = null;
function watchClips() {
  if (clipsWatch) return;
  try {
    fs.mkdirSync(clipsDir(), { recursive: true });
    clipsWatch = fs.watch(clipsDir(), { recursive: true }, (_ev, file) => {
      if (file && !/clip\.(json|webm)$/i.test(String(file)) && String(file).includes(path.sep)) return; // frames being written
      clearTimeout(clipsTimer);
      clipsTimer = setTimeout(() => send('clips:changed'), 400);
    });
    clipsWatch.on('error', () => { try { clipsWatch.close(); } catch {} clipsWatch = null; setTimeout(watchClips, 5000); });
  } catch { clipsWatch = null; }
}
app.whenReady().then(watchClips);
ipcMain.handle('clips:remove', (_e, id) => { fs.rmSync(clipPath(id), { recursive: true, force: true }); return true; });
/** The launcher's WebM export (recorded from the frames) is kept next to the clip. */
ipcMain.handle('clips:saveVideo', (_e, id, data, ext) => {
  // 2.39.3: MP4 (H.264 + AAC) when the PC can make it, else WebM; an older video of the other kind goes
  const kind = ext === 'mp4' ? 'mp4' : 'webm';
  const file = path.join(clipPath(id), `clip.${kind}`);
  for (const f of ['clip.mp4', 'clip.webm', 'clip.avi']) if (f !== `clip.${kind}`) fs.rmSync(path.join(clipPath(id), f), { force: true });
  const dir = clipPath(id);
  fs.writeFileSync(file, Buffer.from(data));
  // 2.39.2: only the video stays – the frames and clip.wav are inside it now (a 30 s clip: ~360 MB → ~35 MB)
  try {
    const first = path.join(dir, 'frame0000.jpg');
    if (fs.existsSync(first)) fs.copyFileSync(first, path.join(dir, 'thumb.jpg'));
    const metaFile = path.join(dir, 'clip.json');
    const meta = JSON.parse(fs.readFileSync(metaFile, 'utf8'));
    delete meta.audio;
    meta.video = `clip.${kind}`;
    fs.writeFileSync(metaFile, JSON.stringify(meta));
    for (const f of fs.readdirSync(dir)) if (/^frame\d+\.jpg$/.test(f) || f === 'clip.wav') fs.rmSync(path.join(dir, f), { force: true });
  } catch (e) { console.warn('clip cleanup', e && e.message); }
  if (!process.env.SLIME_SHOTS_SCRIPT) shell.showItemInFolder(file);
  return file;
});

// ---------------------------------------------------------------- 2.26: screenshot gallery
// Every screenshot of every version and modpack (<root>/instances/*/screenshots, <root>/packs/*/screenshots), newest
// first. An id is the file's path relative to the root (base64url), so nothing outside those folders can be touched.
const IMG_RE = /\.(png|jpe?g)$/i;
const galleryDirs = () => {
  const out = [];
  for (const kind of ['instances', 'packs']) {
    let names = [];
    try { names = fs.readdirSync(path.join(store.paths.root, kind), { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name); } catch {}
    for (const n of names) out.push({ dir: path.join(store.paths.root, kind, n, 'screenshots'), version: kind === 'packs' ? `pack:${n}` : n });
  }
  return out;
};
const galleryId = (file) => Buffer.from(path.relative(store.paths.root, file)).toString('base64url');
function galleryFile(id) {
  const rel = Buffer.from(String(id), 'base64url').toString('utf8');
  const file = path.resolve(store.paths.root, rel);
  const parts = path.relative(store.paths.root, file).split(path.sep);
  if (parts[0] === '..' || !['instances', 'packs'].includes(parts[0]) || parts[2] !== 'screenshots' || !IMG_RE.test(file)) throw new Error('Bad screenshot.');
  return file;
}
ipcMain.handle('gallery:list', () => {
  const out = [];
  for (const { dir, version } of galleryDirs()) {
    let files = [];
    try { files = fs.readdirSync(dir).filter((f) => IMG_RE.test(f)); } catch { continue; }
    for (const f of files) {
      try {
        const file = path.join(dir, f), st = fs.statSync(file);
        out.push({ id: galleryId(file), name: f, version, at: st.mtimeMs, size: st.size, photo: /^photo_/i.test(f), edit: /_edit(\d+)?\.png$/i.test(f) });
      } catch {}
    }
  }
  return out.sort((a, b) => b.at - a.at).slice(0, 2000);
});
const thumbCache = new Map();
/** A small JPEG of a screenshot for the grid (kept in memory). */
ipcMain.handle('gallery:thumb', (_e, id) => {
  const file = galleryFile(id);
  const key = `${id}:${fs.statSync(file).mtimeMs}`;
  if (thumbCache.has(key)) return thumbCache.get(key);
  const img = nativeImage.createFromPath(file);
  if (img.isEmpty()) return null;
  const { width, height } = img.getSize();
  const url = `data:image/jpeg;base64,${img.resize({ width: Math.min(400, width), quality: 'good' }).toJPEG(82).toString('base64')}`;
  if (thumbCache.size > 600) thumbCache.delete(thumbCache.keys().next().value);
  thumbCache.set(key, { url, width, height });
  return { url, width, height };
});
ipcMain.handle('gallery:image', (_e, id) => {
  const file = galleryFile(id);
  const ext = path.extname(file).toLowerCase() === '.png' ? 'png' : 'jpeg';
  return `data:image/${ext};base64,${fs.readFileSync(file).toString('base64')}`;
});
ipcMain.handle('gallery:reveal', (_e, id) => { shell.showItemInFolder(galleryFile(id)); return true; });
/** Into the Windows recycle bin, so a mistake can be undone there. */
ipcMain.handle('gallery:trash', async (_e, id) => { await shell.trashItem(galleryFile(id)); return true; });
ipcMain.handle('gallery:copy', (_e, idOrData) => {
  const s = String(idOrData);
  const img = s.startsWith('data:') ? nativeImage.createFromDataURL(s) : nativeImage.createFromPath(galleryFile(s));
  require('electron').clipboard.writeImage(img);
  return true;
});
/** An edited copy (PNG bytes) next to the original: name_edit.png, name_edit2.png … */
ipcMain.handle('gallery:save', (_e, id, bytes) => {
  const file = galleryFile(id);
  const base = file.replace(/(_edit\d*)?\.(png|jpe?g)$/i, '');
  let out = `${base}_edit.png`;
  for (let n = 2; fs.existsSync(out); n++) out = `${base}_edit${n}.png`;
  fs.writeFileSync(out, Buffer.from(bytes));
  return { id: galleryId(out), name: path.basename(out) };
});

// ---------------------------------------------------------------- 2.26: cloud backup (cloudbackup.js)
const cloud = require('./cloudbackup');
async function backupNow() {
  const data = cloud.collect();
  const r = await slime.request('POST', '/api/backup', { data, device: cloud.device() });
  return r.result.backup;
}
let backupBusy = false;
/** After playing and once a day: only when it is switched on and an account is signed in; failures stay quiet. */
async function autoBackup(why) {
  if (backupBusy || store.load().cloudBackup === false) return;
  backupBusy = true;
  try { const b = await backupNow(); send('backup:done', { backup: b, why }); } catch {} finally { backupBusy = false; }
}
app.whenReady().then(() => setTimeout(async () => {
  try {
    const r = await slime.request('GET', '/api/backup');
    const b = r.result.backup;
    if (!b || Date.now() - b.at > 24 * 3600 * 1000) autoBackup('daily');
  } catch {}
}, 45000));
ipcMain.handle('backup:status', async () => (await slime.request('GET', '/api/backup')).result.backup);
ipcMain.handle('backup:now', async () => { backupBusy = true; try { return await backupNow(); } finally { backupBusy = false; } });
ipcMain.handle('backup:restore', async (_e, previous) => {
  const r = await slime.request('POST', '/api/backup/get', { previous: previous === true });
  const done = cloud.restore(r.result.data);
  return { ...done, settings: store.load(), backup: r.result.backup };
});
ipcMain.handle('backup:preview', () => { const d = cloud.collect(); return { files: Object.keys(d.files).length, versions: [...new Set(Object.keys(d.files).map((k) => k.split('/')[0]))], size: JSON.stringify(d).length }; });

// ---------------------------------------------------------------- 2.31: settings from another client
ipcMain.handle('import:scan', () => ({ found: require('./clientimport').scan(), canUndo: require('./clientimport').canUndo() }));
ipcMain.handle('import:run', (_e, id, what) => {
  if (game.isRunning()) throw new Error('Close Minecraft first – it would overwrite the imported settings when it quits.');
  return require('./clientimport').importFrom(id, what);
});
ipcMain.handle('import:undo', () => {
  if (game.isRunning()) throw new Error('Close Minecraft first.');
  return require('./clientimport').undo();
});
ipcMain.handle('import:pick', async () => {
  const r = await dialog.showOpenDialog(BrowserWindow.getFocusedWindow(), { title: 'Choose the options.txt of your old client', properties: ['openFile'], filters: [{ name: 'options.txt', extensions: ['txt'] }] });
  if (r.canceled || !r.filePaths[0]) return null;
  const f = r.filePaths[0];
  if (path.basename(f) !== 'options.txt') throw new Error('Pick the file called options.txt (in the client\'s game folder).');
  return require('./clientimport').describe(f);
});

// ---------------------------------------------------------------- performance profiles
ipcMain.handle('perf:apply', (_e, profile) => {
  const s = store.load();
  game.applyPerfProfile(s.pack ? `pack:${s.pack}` : s.version, profile);
  store.save({ perfProfile: profile });
  return true;
});
ipcMain.handle('crash:fix', async (_e, action) => {
  const c = lastCrash;
  if (!c) throw new Error('Nothing to fix.');
  const moddoctor = require('./moddoctor');
  if (action === 'remove' && c.culprit) { moddoctor.disableMod(c.key, c.culprit.file); return { ok: true, removed: [c.culprit.name] }; }
  // 2.21: any one suspect, all of them, or every mod added since the game last worked
  const take = (files) => {
    const removed = [];
    for (const f of [...new Set(files)]) {
      try { moddoctor.disableMod(c.key, f); removed.push(((c.suspects || []).find((s) => s.file === f) || {}).name || f.replace(/\.jar$/i, '')); } catch {}
    }
    return { ok: removed.length > 0, removed };
  };
  const one = /^remove:(.+)$/.exec(String(action));
  if (one && (c.suspects || []).some((s) => s.file === one[1])) return take([one[1]]);
  if (action === 'removeAll' && (c.suspects || []).length) return take(c.suspects.map((s) => s.file));
  if (action === 'removeAdded' && (c.addedSince || []).length) return take(c.addedSince);
  if (action === 'install' && c.install) {
    const done = [];
    for (const id of c.install) {
      const pid = await moddoctor.findOnModrinth(modrinth, id, c.key);
      if (pid) { await modrinth.install(pid, c.key, { managedBy: 'user', dependency: true }); done.push(id); }
    }
    return { ok: done.length > 0, installed: done };
  }
  if (action === 'report' && c.report) { await shell.openPath(c.report); return { ok: true }; }
  // 2.26.5 Slime Crash Assistant: the log itself, the world folder, a broken settings file reset
  if (action === 'log' && c.logFile) { const err = await shell.openPath(c.logFile); return { ok: !err }; }
  if (action === 'saves') { await shell.openPath(path.join(store.paths.instance(c.key), 'saves')); return { ok: true }; }
  if (action === 'config' && c.config) {
    const file = path.join(store.paths.instance(c.key), c.config);
    if (!path.resolve(file).startsWith(path.resolve(store.paths.instance(c.key), 'config'))) throw new Error('Unknown file.');
    fs.renameSync(file, `${file}.broken-${Date.now()}`);
    return { ok: true };
  }
  // 2.22.8: the fixes read out of Fabric's "Incompatible mods found" – all of them, or one
  const fx = /^fix:(\d+)$/.exec(String(action));
  if ((action === 'fixAll' || fx) && (c.fixes || []).length) {
    const list = action === 'fixAll' ? c.fixes : [c.fixes[Number(fx[1])]].filter(Boolean);
    const r = await moddoctor.applyFixes(c.key, list, (p) => send('game:progress', p));
    return { ok: r.done.length > 0 && !r.failed.length, partly: r.done.length > 0, ...r };
  }
  throw new Error('Unknown fix.');
});
ipcMain.handle('game:running', () => game.isRunning());
ipcMain.handle('game:stop', () => game.stop());

// ---------------------------------------------------------------- mods
ipcMain.handle('mods:search', (_e, q) => modrinth.search(q));
ipcMain.handle('mods:projects', (_e, q) => modrinth.projects(q));
ipcMain.handle('mods:details', (_e, id) => modrinth.details(id));
ipcMain.handle('mods:install', (_e, id, version, kind) => modrinth.install(id, version, { kind }));
// a CurseForge mod its author only offers on curseforge.com: open its page and pick the file up when it is downloaded
ipcMain.handle('mods:manual', async (_e, id, version, kind = 'mod') => {
  const cf = require('./curseforge');
  if (!cf.isCf(id)) throw new Error('Not a CurseForge project.');
  const info = await cf.manualInfo(id, version, kind);
  await shell.openExternal(info.url);
  return cf.waitFor(info, version, kind, app.getPath('downloads'));
});
ipcMain.handle('mods:remove', (_e, id, version) => modrinth.remove(id, version));
ipcMain.handle('mods:installed', (_e, version, kind) => modrinth.installed(version, kind));
ipcMain.handle('mods:sides', (_e, version) => modrinth.sides(version));
// 2.21: mods taken out (by a crash fix or the Turn off button) – they can be put back
// 2.22.8: every version of an installed mod, and switching to one exact version
ipcMain.handle('mods:versions', (_e, id, version, all) => modrinth.versions(id, version, undefined, all));
ipcMain.handle('mods:setVersion', (_e, id, version, versionId) => modrinth.setVersion(id, version, versionId));
// 2.28: the mod config editor
ipcMain.handle('configs:forMod', (_e, version, file) => require('./configs').forMod(version, file));
ipcMain.handle('configs:read', (_e, version, rel) => require('./configs').read(version, rel));
ipcMain.handle('configs:write', (_e, version, rel, text) => {
  if (game.isRunning()) throw new Error('Close Minecraft first – it would overwrite the file when it closes.');
  return require('./configs').write(version, rel, text);
});
ipcMain.handle('configs:restore', (_e, version, rel) => require('./configs').restore(version, rel));
// 2.28: how much memory the selected version or modpack wants
ipcMain.handle('game:ramAdvice', () => { const s = store.load(); return require('./configs').ramAdvice(s.pack ? `pack:${s.pack}` : s.version); });
// 2.28: newer builds for the installed mods (packs too) – found again here, so only real updates are installed
ipcMain.handle('mods:updates', (_e, version, kind) => modrinth.updates(version, kind));
ipcMain.handle('mods:applyUpdates', async (e, version, kind, ids) => {
  const want = Array.isArray(ids) ? new Set(ids) : null;
  const list = (await modrinth.updates(version, kind)).filter((u) => !want || want.has(u.id));
  return modrinth.applyUpdates(version, list, (p) => e.sender.send('mods:updateProgress', p));
});
ipcMain.handle('mods:disabled', (_e, version) => require('./moddoctor').disabledMods(version));
ipcMain.handle('mods:enable', (_e, version, file) => require('./moddoctor').enableMod(version, file));
ipcMain.handle('mods:disable', (_e, version, file) => require('./moddoctor').disableMod(version, file));
// 2.21: pictures (and real names) read out of the files themselves, for content without a Modrinth icon.
// One file at a time with a breather in between, so a big modpack never freezes the launcher.
ipcMain.handle('mods:fileIcons', async (_e, version, kind, files, disabled) => {
  const { iconOf } = require('./fileicons');
  const inst = store.paths.instance(version);
  const dir = path.join(inst, disabled ? 'mods-disabled' : { mod: 'mods', resourcepack: 'resourcepacks', shader: 'shaderpacks' }[kind] || 'mods');
  const out = {};
  for (const f of (Array.isArray(files) ? files : []).slice(0, 400)) {
    if (typeof f !== 'string' || /[\\/]/.test(f) || !/\.(jar|zip)$/i.test(f)) continue;
    const file = path.join(dir, f);
    const r = { icon: iconOf(file, path.join(inst, '.slime-icons')) };
    if (kind === 'mod') { try { r.name = require('./moddoctor').readJar(file).name || null; } catch {} }
    out[f] = r;
    await new Promise((res) => setImmediate(res));
  }
  return out;
});
ipcMain.handle('mods:useShader', (_e, id, version) => modrinth.useShader(id, version));

// Dev-only: SLIME_SHOTS=<dir> captures every page to PNG and quits (used to review the UI).
async function captureShots(dir) {
  const wc = win.webContents;
  // Without GPU acceleration the first capture can return the previous frame, so take two.
  const shot = async (name) => {
    await wc.capturePage();
    await new Promise((r) => setTimeout(r, 350));
    fs.writeFileSync(path.join(dir, `${name}.png`), (await wc.capturePage()).toPNG());
  };
  const js = (code) => wc.executeJavaScript(code);
  fs.mkdirSync(dir, { recursive: true });
  await new Promise((r) => setTimeout(r, 4500));
  await shot('1-home');
  if (process.env.SLIME_SHOTS_NEWS) {
    // 2.18.4: the update popup (top left), What's new in Settings, an Item Shop nametag at full size
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`document.querySelector('#app').classList.contains('hidden') ? enterApp({ name: 'SlimeTester', id: '0', skinUrl: null }).catch(() => {}) : 0`);
    await wait(2500);
    await js(`renderUpdate({ state: 'available', version: '2.18.5', percent: 0, error: null })`);
    await wait(900);
    await shot('n1-update-popup');
    await js(`document.querySelector('#update-later').click(); document.querySelector('.rail-btn[data-page="settings"]').click()`);
    await wait(1200);
    await js(`document.querySelector('#changelog-card').scrollIntoView({ block: 'start' })`);
    await wait(700);
    await shot('n2-whats-new');
    await js(`document.querySelector('.rail-btn[data-page="wardrobe"]').click()`);
    await wait(1200);
    await js(`document.querySelector('#wardrobe-tabs [data-tab="nametag"]').click()`);
    await wait(1200);
    await shot('n3-tag-plain');
    await js(`(() => { const fx = Object.keys(NametagFx.LOOP)[0]; state.ntDraft = { ...state.ntDraft, color: fx, motion: 'none', speed: 1 }; ntAnimate(); })()`);
    await wait(1200);
    await shot('n4-tag-fx');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_TRY) {
    // 2.26: the shop's Preview buttons – an item and a bundle on your own skin
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`document.querySelector('#app').classList.contains('hidden') ? enterApp({ name: 'SlimeTester', id: '0', skinUrl: null }).catch(() => {}) : 0`);
    await wait(2500);
    await js(`document.querySelectorAll('.modal.open [data-x], .modal.open .icon-btn').forEach((b) => b.click()); document.querySelector('.rail-btn[data-page="shop"]').click()`);
    await wait(1800);
    await shot('t1-shop');
    await js(`[...document.querySelectorAll('.shop-item .try-on-btn')].find((b) => b.closest('.shop-item').querySelector('canvas'))?.click()`);
    await wait(2200);
    await shot('t2-item');
    await js(`document.querySelector('.try-close').click(); document.querySelector('.bundle-head .try-on-btn')?.click()`);
    await wait(2200);
    await shot('t3-bundle');
    await js(`document.querySelector('.try-close').click(); [...document.querySelectorAll('.shop-item')].find((c) => /Emote/.test(c.textContent))?.querySelector('.try-on-btn')?.click()`);
    await wait(2000);
    await shot('t4-emote');
    // every kind of emote: recorded (holiday / anime) and the funny ones, each at two moments
    for (const [id, a, b] of [['nyfirework', 1500, 2500], ['oktoprost', 1200, 2200], ['kurumiqueen', 1500, 2000], ['bighead', 1600, 2400], ['helicopter', 3000, 600], ['noodle', 1500, 600], ['pancake', 1200, 600]]) {
      await js(`document.querySelector('.try-close')?.click(); openTryOn('emotes', { id: '${id}', name: '${id}', rarity: 'epic' })`);
      await wait(a);
      await shot(`te-${id}-1`);
      await wait(b);
      await shot(`te-${id}-2`);
    }
    await js(`document.querySelector('.try-close')?.click()`);
    // Owner tools → Holiday launcher test
    await js(`document.querySelector('.rail-btn[data-page="settings"]').click(); document.querySelector('#owner-card').classList.remove('hidden')`);
    await wait(900);
    await js(`document.querySelector('#season-test').scrollIntoView({ block: 'center' }); document.querySelector('#season-test [data-season="halloween"]').click()`);
    await wait(2200);
    await shot('ts-halloween');
    await js(`document.querySelector('#season-test [data-season=""]').click()`);
    await wait(1200);
    await shot('ts-off');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_SUGG) {
    // 2.26.2: Mods → Suggested (player and owner), Settings → Share my modpack, a friend sharing a modpack
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`document.querySelector('#app').classList.contains('hidden') ? enterApp({ name: 'SlimeTester', id: '0', skinUrl: null }).catch(() => {}) : 0`);
    await wait(2500);
    await js(`document.querySelectorAll('.modal.open [data-x], .modal.open .icon-btn').forEach((b) => b.click()); document.querySelector('.rail-btn[data-page="mods"]').click()`);
    await wait(900);
    await js(`document.querySelector('#mods-tabs [data-tab="suggested"]').click()`);
    await wait(4500);
    await shot('s1-suggested');
    await js(`state.account = { ...(state.account || {}), online: true, test: false, user: { ...((state.account && state.account.user) || {}), name: 'SlimeTester', owner: true } }; renderSuggested()`);
    await wait(4500);
    await shot('s2-suggested-owner');
    await js(`document.querySelector('.rail-btn[data-page="settings"]').click()`);
    await wait(900);
    await js(`document.querySelector('#share-pack-card').scrollIntoView({ block: 'center' })`);
    await wait(700);
    await shot('s3-share-setting');
    await js(`friendsData = { requests: [], play: null, friends: [{ name: 'Notch', uuid: 'x', mutual: true, rank: 'plus', activity: { state: 'game', version: 'Horror Pack' }, play: null,
      sharedPack: { name: 'Horror Pack', mc: '1.20.1', loader: 'forge', mods: 61, resourcepacks: 2, shaders: 1, size: 9437184, at: Date.now() } },
      { name: 'jeb_', uuid: 'y', mutual: true, rank: 'default', activity: { state: 'launcher' }, play: null }] };
      document.querySelector('.rail-btn[data-page="friends"]').click(); setTimeout(() => { document.querySelector('#friends-offline').classList.add('hidden'); renderFriends(); }, 300)`);
    await wait(1800);
    await shot('s4-friend-pack');
    await js(`document.querySelector('[data-copy-pack]').click()`);
    await wait(900);
    await shot('s5-copy-ask');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_BG) {
    // 2.26: Settings → Background and Sounds, then a few backgrounds behind the home page
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`document.querySelector('#app').classList.contains('hidden') ? enterApp({ name: 'SlimeTester', id: '0', skinUrl: null }).catch(() => {}) : 0`);
    await wait(2500);
    await js(`document.querySelectorAll('.modal.open [data-x], .modal.open .icon-btn').forEach((b) => b.click()); document.querySelector('.rail-btn[data-page="settings"]').click()`);
    await wait(1200);
    await js(`document.querySelector('#bg-grid').scrollIntoView({ block: 'start' })`);
    await wait(900);
    await shot('b1-bg-card');
    await js(`document.querySelector('#sound-list').scrollIntoView({ block: 'center' })`);
    await wait(700);
    await shot('b2-sounds');
    await js(`document.querySelector('.rail-btn[data-page="home"]').click()`);
    for (const k of ['stars', 'aurora', 'synthwave', 'matrix', 'blocks', 'network']) {
      await js(`Backgrounds.set('${k}')`);
      await wait(2200);
      await shot(`b3-${k}`);
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_SHOP) {
    // the daily item shop: top, featured, daily, then an emote's buy dialog playing on the skin
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`document.querySelector('.rail-btn[data-page="shop"]').click()`);
    await wait(1500);
    await shot('shop-1-top');
    for (const [i, y] of [[2, 560], [3, 1100], [4, 99999]]) {
      await js(`document.querySelector('#shop-scroll').scrollTop = ${y}`);
      await wait(700);
      await shot(`shop-${i}`);
    }
    await js(`(() => { const c = [...document.querySelectorAll('.shop-item')].find((x) => x.querySelector('.emote-icon'));
      if (c) (c.querySelector('[data-buy]') || c.querySelector('[data-gift]')).click(); })()`);
    for (const k of ['a', 'b', 'c']) {
      await wait(900);
      await shot(`shop-5-emote-${k}`);
    }
    // a nametag effect's buy dialog: the name floating above the skin
    await js(`document.querySelector('#buy-cancel').click(); (() => { const c = [...document.querySelectorAll('.shop-item')].find((x) => x.querySelector('.tag-icon'));
      if (c) { c.scrollIntoView({ block: 'center' }); (c.querySelector('[data-buy]') || c.querySelector('[data-gift]')).click(); } })()`);
    for (const k of ['a', 'b']) {
      await wait(1600);
      await shot(`shop-6-tag-${k}`);
    }
    // the mouse over a Liquid Glass buy button
    await js("document.querySelector('#buy-cancel').click()");
    await wait(500);
    const at = await js(`(() => { const b = [...document.querySelectorAll('.shop-item .btn.glass')].find((x) => x.getBoundingClientRect().top > 80);
      if (!b) return null; const r = b.getBoundingClientRect(); return [r.left + r.width * 0.3, r.top + r.height / 2]; })()`);
    if (at) {
      for (let k = 0; k <= 6; k++) {
        wc.sendInputEvent({ type: 'mouseMove', x: Math.round(at[0] + k * 6), y: Math.round(at[1]) });
        await wait(60);
      }
      await wait(250);
      await shot('shop-7-glass-hover');
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_APEX) {
    // the Apex Pass bundles: overview, chapters, a real finale claim, the other three finales, gift + owner tools
    try { await apexShots(js, shot); } catch (e) { console.log('ERR', e && e.message); }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_SCRIPT) {
    // dev only: a script file `module.exports = async ({ js, shot, wait, ready }) => {…}` drives the launcher
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    const ready = async () => { for (let i = 0; i < 60 && !(await js(`typeof user === 'function' && !!user() && !document.querySelector('#app').classList.contains('hidden')`)); i++) await wait(500); };
    try { await require(path.resolve(process.env.SLIME_SHOTS_SCRIPT))({ js, shot, wait, ready, win }); } catch (e) { console.log('ERR', e && e.stack); }
    app.exit(0);
    return;
  }
  async function apexShots(js, shot) {
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    const name = process.env.SLIME_PREVIEW_NAME || 'SlimeDev';
    const admin = (body) => js(`api.account.request('POST', '/api/admin/pass', ${JSON.stringify({ to: name, ...body })}).then(() => 'ok', (e) => String(e && e.message))`);
    for (let i = 0; i < 60 && !(await js(`typeof user === 'function' && !!user() && !document.querySelector('#app').classList.contains('hidden')`)); i++) await wait(500);
    await wait(1500);
    const only = process.env.SLIME_SHOTS_APEX;
    if (['blossom', 'tech', 'acid', 'demon'].includes(only)) {
      // just one finale, densely: SLIME_SHOTS_APEX=demon
      await js(`go('rewards')`);
      await wait(1500);
      await js(`void R.finale(${JSON.stringify(only)}, { id: ${JSON.stringify({ blossom: 'blossomwings', tech: 'thrusterwings', acid: 'toxicwaste', demon: 'demonwings' }[only])}, name: 'Preview' })`);
      for (let i = 0; i < 12; i++) { await wait(520); await shot(`f-${only}-${String(i).padStart(2, '0')}`); }
      return;
    }
    if (only === 'crate') {
      // the three-hit crate: drop, hit 1-3, charge, burst, reveal – then is the launcher still clickable?
      await js(`(() => { const b = document.querySelector('.streak-pop [data-close]'); if (b) b.click(); const q = document.querySelector('#quest-show .qs-go'); if (q) q.click(); })()`);
      await js(`go('rewards')`);
      await wait(1200);
      await js(`void R.testCrate(${JSON.stringify(process.env.SLIME_CRATE_TIER || 'mythic')})`);
      for (let i = 0; i < 4; i++) { await wait(250); await shot('c0-drop' + i); }
      await wait(900); await shot('c1-ready');
      for (let i = 1; i <= 3; i++) {
        await js(`document.querySelector('.crate-show').click()`);
        await wait(110); await shot(`c2-hit${i}-a`);
        await wait(i === 3 ? 450 : 500); await shot(`c2-hit${i}-b`);
      }
      await wait(500); await shot('c3-burst-a');
      await wait(250); await shot('c3-burst-b');
      await wait(700); await shot('c4-after');
      await wait(2500); await shot('c5-reveal');
      await js(`document.querySelectorAll('#celebrate').forEach((e) => e.click())`);
      await wait(1500);
      console.log('top elem', await js(`(() => { const e = document.elementFromPoint(innerWidth / 2, innerHeight / 2); return e ? (e.id || e.className) : null; })()`));
      return;
    }
    if (only === 'buy') {
      // a real Apex purchase through the button and the confirm dialog, then: can we still click things?
      await js(`(() => { const b = document.querySelector('.streak-pop [data-close]'); if (b) b.click(); const q = document.querySelector('#quest-show .qs-go'); if (q) q.click(); })()`);
      console.log('reset', await admin({ action: 'revoke' }));
      await js(`go('rewards')`);
      await wait(2500);
      await shot('b0-before');
      console.log('buy btn', await js(`(() => { const b = document.querySelector('#apex-buy'); if (b) b.click(); return !!b; })()`));
      await wait(900);
      await shot('b1-confirm');
      console.log('choice', await js(`(() => { const b = document.querySelector('#ask-choices .ask-choice.primary'); if (b) b.click(); return b ? b.outerHTML.slice(0, 120) : null; })()`));
      for (let i = 0; i < 6; i++) { await wait(800); await shot(`b2-show-${i}`); }
      console.log('overlays', await js(`[...document.querySelectorAll('body > *')].filter((e) => { const s = getComputedStyle(e); return !e.hidden && s.display !== 'none' && (s.position === 'fixed' || s.position === 'absolute') && s.pointerEvents !== 'none'; }).map((e) => (e.id || e.className) + ':' + getComputedStyle(e).zIndex).join(' | ')`));
      await js(`document.querySelector('#pass-show') && document.querySelector('#pass-show').click()`);
      await wait(1500);
      await shot('b3-after-close');
      console.log('overlays2', await js(`[...document.querySelectorAll('body > *')].filter((e) => { const s = getComputedStyle(e); return !e.hidden && s.display !== 'none' && (s.position === 'fixed' || s.position === 'absolute') && s.pointerEvents !== 'none'; }).map((e) => (e.id || e.className) + ':' + getComputedStyle(e).zIndex + ':' + e.getBoundingClientRect().width).join(' | ')`));
      console.log('top elem', await js(`(() => { const e = document.elementFromPoint(innerWidth / 2, innerHeight / 2); return e ? (e.id || e.className) + ' < ' + (e.parentElement && (e.parentElement.id || e.parentElement.className)) : null; })()`));
      return;
    }
    await js(`(() => { const b = document.querySelector('.streak-pop [data-close]'); if (b) b.click(); const q = document.querySelector('#quest-show .qs-go'); if (q) q.click(); })()`);
    console.log('reset', await admin({ action: 'revoke' }));
    console.log('level', await admin({ action: 'level', level: 26 }));
    await js(`go('rewards')`);
    await wait(2500);
    await shot('a1-pass-top');
    await js(`document.querySelector('.pass-track-wrap').scrollIntoView({ block: 'center' })`);
    await wait(600);
    await shot('a2-pass-track');
    await js(`document.querySelector('.pass-track').scrollLeft = 7400`);
    await wait(700);
    await shot('a3-track-tech');
    console.log('gift', await admin({ action: 'gift' }));
    await js(`R.openRewards()`);
    await wait(2000);
    await js(`void R.testPass('gifted')`);
    await wait(2600);
    await shot('a4-gifted');
    await js(`document.querySelector('#pass-show').click()`);
    await wait(1500);
    // the real thing: claim the Cherry Blossom finale at level 25
    await js(`document.querySelector('#rewards-body').scrollTop = 330; (() => { const c = document.querySelector('.pl-col[data-level="25"] .pl-cell.apex'); if (c) { c.scrollIntoView({ inline: 'center' }); c.click(); } })()`);
    for (const [k, ms] of [['a', 900], ['b', 1300], ['c', 1500], ['d', 1600], ['e', 1500]]) { await wait(ms); await shot(`a5-blossom-${k}`); }
    await js(`document.querySelector('#apex-fx').click()`);
    await wait(1500);
    for (const kind of ['tech', 'acid', 'demon']) {
      await js(`void R.finale(${JSON.stringify(kind)}, { id: ${JSON.stringify({ tech: 'thrusterwings', acid: 'toxicwaste', demon: 'demonwings' }[kind])}, name: 'Preview' })`);
      for (const [k, ms] of [['a', 700], ['b', 1100], ['c', 1100], ['d', 1100], ['e', 1300]]) { await wait(ms); await shot(`a6-${kind}-${k}`); }
      await js(`document.querySelector('#apex-fx').click()`);
      await wait(1200);
    }
    await js(`void R.testCrate('mythic')`);
    await wait(1200);
    await shot('a7-crate');
    await wait(2500);
    await shot('a7b-crate-reward');
    await js(`document.querySelectorAll('#celebrate, .crate-show').forEach((e) => e.click())`);
    await wait(1200);
    await js(`go('settings'); (() => { const c = document.querySelector('#owner-card'); if (c) c.scrollIntoView({ block: 'start' }); })()`);
    await wait(1200);
    await shot('a8-owner-tools');
    await js(`go('wardrobe'); document.querySelector('#wardrobe-tabs').setActive('bandanas'); state.wardrobeTab = 'bandanas'; renderWardrobe(); (() => { const c = document.querySelector('.cos-card[data-id="demonhorns"]'); if (c) c.click(); })()`);
    await wait(2500);
    await shot('a9-wardrobe-horns');
    await js(`document.querySelector('#wardrobe-tabs').setActive('companions'); state.wardrobeTab = 'companions'; renderWardrobe(); (() => { const c = document.querySelector('.cos-card[data-id="minibot"]'); if (c) c.click(); })()`);
    await wait(2500);
    await shot('a9b-wardrobe-robot');
  }
  if (process.env.SLIME_SHOTS_REWARDS) {
    // 2.18: streak popup, Battle Pass, streak + crates tabs, a claim, crate opening, party, outfits, settings
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    const click = (sel) => js(`(() => { const b = document.querySelector(${JSON.stringify(sel)}); if (b) b.click(); return !!b; })()`);
    await shot('r0-start');
    for (let i = 0; i < 1; i++) {
      await js(`(() => { const q = document.querySelector('#quest-show .qs-go'); if (q) q.click(); const b = document.querySelector('.streak-pop [data-close]'); if (b) b.click(); })()`);
      await wait(1500);
      await shot(`r0-popup-${i}`);
    }
    // the preview login can hand its bonus out before the page asks: show the streak popup by hand
    await js(`window.R && R.streakPopup(230, () => {})`);
    await wait(1800);
    await shot('r0-streak-popup');
    await js(`(() => { const b = document.querySelector('.streak-pop [data-close]'); if (b) b.click(); })()`);
    await wait(800);
    await click('.rail-btn[data-page="rewards"]');
    await wait(1800);
    await shot('r1-pass');
    await js(`document.querySelector('.pass-track').scrollLeft = 1800`);
    await wait(500);
    await shot('r1b-pass-track');
    await js(`document.querySelector('#page-rewards .scroll, #rewards-body').scrollTop = 9999`);
    await wait(500);
    await shot('r1c-pass-info');
    await js(`document.querySelector('#page-rewards .scroll, #rewards-body').scrollTop = 0; document.querySelector('.pass-track').scrollLeft = 0`);
    await click('.pl-cell.claimable');
    await wait(250);
    await shot('r2-claim');
    await wait(1600);
    await shot('r2b-after-claim');
    await click('.pl-col.milestone .pl-cell.claimable');
    await wait(1400);
    await shot('r3-milestone-show');
    await wait(2200);
    await shot('r3b-milestone-show');
    await js(`document.querySelector('#pass-show') && document.querySelector('#pass-show').click()`);
    await wait(900);
    await click('.apex-buy');
    await wait(700);
    await shot('r4-buy-confirm');
    await js(`(() => { const b = document.querySelector('.modal.open .btn.primary, .modal.open [data-v="yes"], .modal.open button.primary'); if (b) b.click(); })()`);
    await wait(1500);
    await shot('r4b-unlock');
    await wait(2500);
    await shot('r4c-unlock');
    await js(`document.querySelector('#pass-show') && document.querySelector('#pass-show').click()`);
    await wait(1200);
    await shot('r4d-apex-on');
    await click('#rewards-tabs [data-tab="streak"]');
    await wait(900);
    await shot('r5-streak');
    await click('#rewards-tabs [data-tab="crates"]');
    await wait(900);
    await shot('r6-crates');
    await click('.crate-card .btn');
    await wait(1100);
    await shot('r6b-crate-open');
    await wait(2200);
    await shot('r6c-crate-reward');
    await js(`document.querySelectorAll('#pass-show, .crate-show').forEach((e) => e.click())`);
    await wait(900);
    await click('.rail-btn[data-page="friends"]');
    await wait(1500);
    await shot('r7-friends');
    await click('.rail-btn[data-page="wardrobe"]');
    await wait(1500);
    await shot('r8-wardrobe');
    await click('.rail-btn[data-page="quests"]');
    await wait(1500);
    await shot('r9-quests');
    await click('.rail-btn[data-page="clips"]');
    await wait(900);
    await shot('r10-clips');
    await click('.rail-btn[data-page="settings"]');
    await wait(1200);
    await js(`(() => { const p = document.querySelector('#perf-card'); if (p) p.scrollIntoView({ block: 'start' }); })()`);
    await wait(600);
    await shot('r11-settings-perf');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_UPDATE_TEST) {
    // update notice â†’ download â†’ "Restart" (never installs: the test quits before that)
    const until = async (cond, secs) => {
      for (let i = 0; i < secs * 2 && !(await js(cond)); i++) await new Promise((r) => setTimeout(r, 500));
    };
    await until(`!document.querySelector('#update-card').classList.contains('hidden')`, 30);
    await shot('u1-update-available');
    await js(`document.querySelector('#update-btn').click()`);
    await new Promise((r) => setTimeout(r, 2500));
    await shot('u2-downloading');
    await until(`document.querySelector('#update-btn').textContent === 'Restart'`, 300);
    await shot('u3-ready');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_SKIN) {
    // skin changer: open, copy a player's skin, apply (dev preview: local only), reopen with the library
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`document.querySelector('[data-skin-open]').click()`);
    await wait(1500);
    await shot('s1-skin-open');
    await js(`document.querySelector('#skin-player').value = 'jeb_'; document.querySelector('#skin-player-go').click()`);
    for (let i = 0; i < 40 && (await js(`document.querySelector('#skin-player-go').classList.contains('loading')`)); i++) await wait(500);
    await wait(800);
    await shot('s2-skin-player');
    await js(`document.querySelector('#skin-apply').click()`);
    await wait(1500);
    await shot('s3-home-new-skin');
    await js(`document.querySelector('[data-skin-open]').click()`);
    await wait(1500);
    await shot('s4-skin-library');
    await js(`api.skins.library().then((l) => Promise.all(l.map((s) => api.skins.forget(s.id))))`); // leave no test data behind
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SFX) {
    // renders every celebration sound to WAV files and reports their peak level
    for (const tier of ['daily', 'rare', 'epic', 'legendary', 'mythic', 'ultra', 'plus']) {
      const r = await js(`window.sfx.render('${tier}', 8).then((x) => ({ peak: x.peak, wav: Array.from(x.wav) }))`);
      fs.writeFileSync(path.join(dir, `sfx-${tier}.wav`), Buffer.from(r.wav));
      console.log(`SFX ${tier}: peak ${r.peak.toFixed(3)}`);
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_SHOP2) {
    // 2.17.2: the wardrobe with only what you own, the nametag editor with an Item Shop nametag, "View all" in the shop
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`if (!state.profile) enterApp({ name: 'Slimey', id: '00000000000000000000000000000000' })`);
    await wait(8000);
    await js(`window.__fake = () => {
      const u = user() || {};
      state.account = { ...state.account, online: true, offline: false, user: { ...u, name: u.name || 'Slimey', owner: false, rank: 'default', points: 3200,
        owned: { cape: ['oceanwaves'], shield: [], wings: [], bandana: [], companion: [], death: [], aura: [], emote: [], tag: ['echo', 'lava'] },
        nametag: { color: 'echo', motion: 'wave', c1: '#FF4FD8', c2: '#3FA2FF', bold: false, speed: 1 },
        shop: u.shop || { cape: ['oceanwaves', 'matrixcode'], wings: [], bundle: [] }, shopResetsAt: Date.now() + 5 * 3600e3 } };
    }; refreshAccount = async () => {}; __fake();
      state.ntDraft = null;
      go('wardrobe'); document.querySelector('#wardrobe-tabs').setActive('capes'); state.wardrobeTab = 'capes'; renderWardrobe();`);
    await wait(1500);
    await shot('w1-capes-owned');
    await js(`__fake(); document.querySelector('#wardrobe-tabs').setActive('wings'); state.wardrobeTab = 'wings'; renderWardrobe()`);
    await wait(900);
    await shot('w2-wings-empty');
    await js(`__fake(); document.querySelector('#wardrobe-tabs').setActive('nametag'); state.wardrobeTab = 'nametag'; renderWardrobe()`);
    await wait(1500);
    await shot('w3-nametag-fx');
    await js(`__fake(); state.ntDraft = { ...state.ntDraft, motion: 'bounce' }; renderNametagEditor()`);
    await wait(700);
    await shot('w4-nametag-bounce');
    await js(`__fake(); go('shop'); state.shopAll = false; renderShop()`);
    await wait(1500);
    await shot('w5-shop');
    await js(`__fake(); document.querySelector('#shop-viewall').click()`);
    await wait(1500);
    await shot('w6-viewall');
    await js(`document.querySelector('#shop-scroll').scrollTop = 900`);
    await wait(800);
    await shot('w7-viewall-scrolled');
    await js(`document.querySelector('#shop-scroll').scrollTop = 3200`);
    await wait(800);
    await shot('w8-viewall-items');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_CAPEEDIT) {
    // the cape picture editor: a too-big picture in both modes, then the result in the submit form
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`(async () => {
      const c = document.createElement('canvas'); c.width = 1400; c.height = 900; const g = c.getContext('2d');
      const gr = g.createLinearGradient(0, 0, 1400, 900); gr.addColorStop(0, '#1b0b3a'); gr.addColorStop(0.5, '#6a1b9a'); gr.addColorStop(1, '#ff7043'); g.fillStyle = gr; g.fillRect(0, 0, 1400, 900);
      g.fillStyle = '#ffd54f'; g.beginPath(); g.arc(700, 420, 220, 0, 7); g.fill(); g.fillStyle = '#7CFF6B'; g.font = '900 120px Segoe UI'; g.fillText('SLIME', 520, 820);
      openCapeModal(); $('#cape-name').value = 'Sunset Slime';
      capeSrc = await loadImg(c.toDataURL('image/jpeg', 0.9));
      capeEditor.open(capeSrc, '1400Ã—900 is not a cape texture (64Ã—32, 128Ã—64 â€¦ up to 1024Ã—512) â€“ move and zoom the frame to cut it to fit.');
    })()`);
    await wait(1200);
    await shot('ce1-picture');
    await js(`$('#ce-zoom').value = 300; $('#ce-zoom').dispatchEvent(new Event('input'))`);
    await wait(600);
    await shot('ce2-zoomed');
    await js(`$('#ce-modes [data-mode="tex"]').click()`);
    await wait(600);
    await shot('ce3-texture');
    await js(`$('#ce-modes [data-mode="pic"]').click(); $('#ce-use').click()`);
    await wait(1200);
    await shot('ce4-form');
    console.log('DRAFT', await js(`capeDraft ? capeDraft.length + ' ' + capeDraft.slice(0, 22) : 'none'`), await js(`loadImg(capeDraft).then((i) => i.width + 'x' + i.height)`));
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_PACKS) {
    // modpacks: import a pack file, then the page, both stores, the create dialog, the picker and its mods
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    if (process.env.SLIME_PACK_FILE) {
      const r = await packs.importFile(process.env.SLIME_PACK_FILE, (p) => console.log('[pack]', p.stage, Math.round(p.percent || 0)));
      store.save({ pack: r.pack.id });
      console.log('PACK_IMPORTED', r.pack.id, r.pack.mc, r.pack.loader, 'missing', r.missing.length);
      await js('loadPacks().then(updateVersionUI)');
    }
    await js(`go('packs')`);
    await wait(1500);
    await shot('p1-mine');
    await js(`document.querySelector('#packs-tabs [data-tab="modrinth"]').click()`);
    await wait(3500);
    await shot('p2-modrinth');
    await js(`document.querySelector('#packs-tabs [data-tab="curseforge"]').click()`);
    await wait(4500);
    await shot('p3-curseforge');
    await js(`document.querySelector('#packs-tabs [data-tab="mine"]').click(); document.querySelector('#pack-create-btn').click(); document.querySelector('#pack-name').value = 'Survival Plus'; document.querySelector('#pack-loader [data-v="neoforge"]').click()`);
    await wait(900);
    await shot('p4-create');
    await js(`closePackModal(); go('home')`);
    await wait(900);
    await shot('p5-home');
    await js(`openVersions()`);
    await wait(900);
    await shot('p6-picker');
    await js(`closeVersions(); go('mods'); document.querySelector('#mods-tabs [data-tab="installed"]').click()`);
    await wait(2500);
    await shot('p7-pack-mods');
    await js(`document.querySelector('#mods-tabs [data-tab="discover"]').click()`);
    await wait(3500);
    await shot('p8-pack-discover');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_PACK) {
    // Fallen Angel / Phoenix pack and auras on the wardrobe avatar, then the shop's aura and bundle sections
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`go('wardrobe')`);
    await wait(800);
    const LIST = process.env.SLIME_SHOTS_PACK === 'set2'
      ? [['wings', 'icedragon'], ['wings', 'knightsword'], ['bandanas', 'icehorns'], ['bandanas', 'knighthelm'], ['shields', 'dragonscale'], ['auras', 'ice'], ['auras', 'knight'],
        ['companions', 'raven'], ['companions', 'warhorse'], ['wings', 'fallenangel']]
      : [['wings', 'fallenangel'], ['wings', 'phoenixplume'], ['bandanas', 'brokenhalo'], ['bandanas', 'flamering'],
        ['shields', 'featherward'], ['shields', 'phoenixguard'], ['auras', 'fallen'], ['auras', 'phoenix'], ['auras', 'matrix'], ['auras', 'void'], ['auras', 'gambler'],
        ['capes', 'oceanwaves'], ['companions', 'raven']];
    for (const [type, id] of LIST) {
      await js(`document.querySelector('#wardrobe-tabs').setActive('${type}'); state.wardrobeTab = '${type}'; renderWardrobe(); showCosmeticInfo(state.catalog.${type}.find((d) => d.id === '${id}'), '${type}')`);
      await wait(1400);
      await shot(`pk-${type}-${id}`);
      if (process.env.SLIME_DEBUG) { for (const r of [0.6, 2.4]) { await js(`wardrobeViewer.autoRotate = false; wardrobeViewer.playerObject.rotation.y = ${r}`); await wait(500); await shot(`pk-${type}-${id}-r${r}`); } }
      if (process.env.SLIME_DEBUG) console.log('DBG', type, id, await js(`JSON.stringify({ s2: window.__set2 && (() => { const g = window.__set2.mk.group, V = g.position.constructor, w = g.getWorldPosition(new V()); return { part: window.__set2.part, parent: g.parent && g.parent.type, inScene: !!(function up(o){ return o && (o.type === 'Scene' || up(o.parent)); })(g), n: g.children.map((c) => c.geometry.attributes.position ? c.geometry.attributes.position.count : -1), vis: g.children.map((c) => c.visible + '/' + c.material.visible), bb: (() => { const m = g.children[0]; m.geometry.computeBoundingBox(); const b = m.geometry.boundingBox.clone().applyMatrix4(m.matrixWorld); return [b.min.x, b.min.y, b.min.z, b.max.x, b.max.y, b.max.z].map((v) => Math.round(v)); })(), mat: (() => { const m = g.children[0].material; return [m.type, m.side, m.alphaTest, m.opacity, m.transparent, !!m.map && !!m.map.image && m.map.image.width]; })(), anc: (() => { const a = []; let o = g; while (o) { a.push(o.type + ':' + o.visible + ':' + (o.scale ? o.scale.x.toFixed(2) : '')); o = o.parent; } return a.join(' > '); })(), w: [w.x, w.y, w.z] }; })(), err: window.__dressError || null, dressed: [...document.querySelectorAll('canvas')].length })`));
    }
    await js(`go('shop')`);
    await wait(1200);
    for (const re of ['Aura', 'Bundle']) {
      await js(`(() => { const h = [...document.querySelectorAll('.shop-section h4, h3, h4')].find((e) => /${re}/.test(e.textContent)); h && h.scrollIntoView(); })()`);
      await wait(800);
      await shot(`pk-shop-${re.toLowerCase()}`);
    }
    console.log('DRESS_ERROR', await js('window.__dressError || "none"'));
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_QUESTS) {
    // weekly quests: the new-week show, then the quests page
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`try { localStorage.removeItem('slime.questWeek') } catch {} ; api.settings.set({ questWeek: null }).then(checkNewQuests)`);
    await wait(900);
    await shot('q-show-a');
    await wait(1800);
    await shot('q-show-b');
    await js(`document.querySelector('#quest-show .qs-go')?.click()`);
    await wait(1200);
    await shot('q-page');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_CAPES) {
    // the pack capes: their cards in the wardrobe and each one on the avatar
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`go('wardrobe'); document.querySelector('#wardrobe-tabs').setActive('capes'); state.wardrobeTab = 'capes'; renderWardrobe()`);
    await wait(1200);
    await shot('c-grid');
    for (const id of ['fallenangel', 'phoenixfire', 'chosen', 'singularity']) {
      for (const ely of [false, true]) {
        await js(`owns = () => true; state.settings.cosmetics.cape = '${id}'; $('#elytra-preview').checked = ${ely}; wardrobeViewer.autoRotate = false; wardrobeViewer.playerObject.rotation.y = Math.PI; applyCapeToViewers()`);
        await wait(1200);
        await shot(`c-${id}${ely ? '-elytra' : ''}`);
      }
    }
    await js(`go('shop')`);
    await wait(1500);
    await shot('c-shop');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_DEATH) {
    // death effects: each one previewed on the avatar in the wardrobe, then the shop section
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`go('wardrobe'); document.querySelector('#wardrobe-tabs').setActive('deaths'); state.wardrobeTab = 'deaths'; renderWardrobe()`);
    await wait(800);
    const PACK_SHOTS = [['ascension', 1800], ['ascension', 3350], ['ascension', 5000], ['rebirth', 1500], ['rebirth', 4300], ['rebirth', 5400],
      ['void', 2600], ['void', 4300], ['emerald', 1600], ['emerald', 3200]];
    const SET2_SHOTS = [['frostgrave', 1000], ['frostgrave', 2000], ['frostgrave', 2900], ['lastoath', 800], ['lastoath', 2000], ['lastoath', 3000], ['lastoath', 3600]];
    for (const [id, at] of (process.env.SLIME_SHOTS_DEATH === 'pack' ? PACK_SHOTS : process.env.SLIME_SHOTS_DEATH === 'set2' ? SET2_SHOTS : process.env.SLIME_SHOTS_DEATH === 'chips' ? [['chips', 1100], ['chips', 2600]] :[['dragon', 2600], ['dragon', 4700], ['thunder', 900], ['firework', 1900], ['soul', 1900], ['slime', 1000], ['chips', 1100], ['chips', 2600]])) {
      await js(`showCosmeticInfo(state.catalog.deaths.find((d) => d.id === '${id}'), 'deaths')`);
      await wait(at);
      await shot(`d-${id}-${at}`);    }
    await js(`go('shop')`);
    await wait(1200);
    await js(`(() => { const h = [...document.querySelectorAll('.shop-section h4')].find((e) => /Death/.test(e.textContent)); h && h.scrollIntoView(); })()`);
    await wait(700);
    await shot('d-shop');
    console.log('DRESS_ERROR', await js('window.__dressError || "none"'));
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_SOCIAL) {
    // gifts and friends: received-gift celebration, friends page, gift buttons, gift dialog, owner gift form
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await shot('s1-gift-received');
    await js(`document.querySelector('.celebrate, #celebrate')?.dispatchEvent(new MouseEvent('mousedown'))`);
    await wait(5000);
    await js(`go('friends')`);
    await wait(2500);
    await shot('s2-friends');
    await js(`document.querySelector('[data-stats]')?.click()`);
    await wait(600);
    await shot('s3-friend-stats');
    await js(`go('shop')`);
    await wait(1500);
    await js(`document.querySelector('#shop-scroll').scrollTop = 420`);
    await wait(600);
    await shot('s4-shop-gift-buttons');
    await js(`document.querySelector('.shop-item [data-gift]').click()`);
    await wait(800);
    await js(`(() => { const i = document.querySelector('#gift-name'); i.value = 'BobTest'; i.dispatchEvent(new Event('input')); })()`);
    await wait(1500);
    await shot('s5-gift-dialog');
    await js(`document.querySelector('#buy-cancel').click(); go('wardrobe')`);
    await wait(1500);
    await js(`showCosmeticInfo(state.catalog.capes.find((c) => c.id === 'matrixcode'), 'capes')`);
    await wait(1200);
    await shot('s6-wardrobe-gifted');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_DEBUG_JS) {
    // dev: runs one expression in the page and prints its result
    await new Promise((r) => setTimeout(r, 1500));
    console.log('DEBUG_JS', JSON.stringify(await js(process.env.SLIME_DEBUG_JS)));
    await new Promise((r) => setTimeout(r, 800));
    await shot('debug');
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_HOME) {
    // the home avatar wearing a full outfit (front and back)
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`document.querySelector('#app').classList.contains('hidden') ? enterApp({ name: 'SlimeTester', id: '0', skinUrl: null }).catch(() => {}) : 0`);
    await wait(2500);
    await js(`(() => { const u = state.account && state.account.user; if (u) u.owner = true; else state.account = { user: { owner: true } };
      const pick = (t) => (state.catalog[t] || []).find((i) => i.id !== 'none' && !i.variantOf);
      state.settings.cosmetics = { ...state.settings.cosmetics, cape: pick('capes').id, wings: pick('wings').id, bandana: pick('bandanas').id, companion: pick('companions').id, aura: pick('auras') ? pick('auras').id : 'none', shield: pick('shields').id };
      go('home'); applyCapeToViewers(); homeViewer.autoRotate = false; })()`);
    for (const [name, a] of [['front', 0.5], ['back', Math.PI - 0.4]]) {
      await js(`homeViewer.playerObject.rotation.y = ${a}`);
      await wait(1500);
      await shot(`home-${name}`);
    }
    await js(`String(window.__dressError || '')`).then((e) => e && fs.writeFileSync(path.join(dir, 'dress-error.txt'), e));
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_DRESS) {
    // cosmetics worn by the 3D skin in the wardrobe, each from the front, the side and the back
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    // SLIME_SHOTS_DRESS=wings:gilded,wings:black_mini picks the looks
    const picked = process.env.SLIME_SHOTS_DRESS.includes(':') ? process.env.SLIME_SHOTS_DRESS.split(',').map((x) => x.split(':')) : null;
    const looks = picked || [['wings', 'devil'], ['wings', 'nightshade'], ['shields', 'thunderstrike'], ['shields', 'eventhorizon'], ['shields', 'cosmic'],
      ['bandanas', 'tiger'], ['bandanas', 'halo'], ['bandanas', 'inferno'], ['companions', 'blackhole'], ['companions', 'ember'], ['companions', 'slime']];
    await js(`go('wardrobe')`);
    for (const [tab, id] of looks) {
      await js(`document.querySelector('#wardrobe-tabs [data-tab=${tab}]').click()`);
      await wait(800);
      await js(`showCosmeticInfo(state.catalog['${tab}'].find((x) => x.id === '${id}'), '${tab}'); wardrobeViewer.autoRotate = false`);
      for (const [name, a] of [['front', 0.35], ['side', 1.4], ['back', Math.PI - 0.4]]) {
        await js(`wardrobeViewer.playerObject.rotation.y = ${a}`);
        await wait(700);
        await shot(`d-${tab}-${id}-${name}`);
      }
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_BREACH) {
    // the Capri purchase scene, frame by frame
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`go('shop')`);
    await wait(2000);
    // SLIME_SHOTS_BREACH=gift: the same scene as a gift someone sent (plus the owner test list, for a look)
    if (process.env.SLIME_SHOTS_BREACH === 'gift') {
      fs.writeFileSync(path.join(dir, 'reward-tests.txt'), String(await js(`rewardTests().map((t) => t[0]).join('\\n')`)));
      await js(`celebrateGiftReceived('companions', state.catalog.companions.find((x) => x.kind === 'capri'), 'Steve')`);
    } else await js(`window.capriBreach({ item: state.catalog.companions.find((x) => x.kind === 'capri') })`);
    const t0 = Date.now();
    for (const at of [400, 1300, 2100, 2500, 3000, 3450, 3800, 4600, 6500, 8000]) {
      await wait(Math.max(0, at - (Date.now() - t0)));
      fs.writeFileSync(path.join(dir, `breach-${at}.png`), (await wc.capturePage()).toPNG());
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_ULTRA) {
    // the ULTRA row in the shop and the ULTRA wings / shield in the wardrobe
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`go('shop')`);
    await wait(1500);
    await js(`document.querySelector('#page-shop .scroll').scrollTop = 0`);
    await wait(2500);
    await shot('x1-shop-ultra');
    for (const tab of ['wings', 'shields']) {
      await js(`go('wardrobe'); document.querySelector('#wardrobe-tabs [data-tab=${tab}]').click()`);
      await wait(1500);
      await js(`(() => { const t = '${tab}'; const it = state.catalog[t].find((x) => x.rarity === 'ultra'); showCosmeticInfo(it, t); })()`);
      await wait(2500);
      await shot(`x2-wardrobe-${tab}`);
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_OWNER) {
    // owner tools: the reward-animation tester (its list, one show, then "Play all" for a while)
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`go('settings'); document.querySelector('#owner-card').classList.remove('hidden'); fillRewardTests(); document.querySelector('#owner-card').scrollIntoView()`);
    await wait(900);
    await shot('ow-card');
    console.log('REWARD_TESTS', await js(`JSON.stringify(rewardTests().map((t) => t[0]))`));
    await js(`document.querySelector('#otest-show').value = '5'; document.querySelector('#otest-btn').click()`);
    await wait(2000);
    await shot('ow-play-ultra');
    await js(`document.querySelector('#celebrate').dispatchEvent(new MouseEvent('mousedown'))`);
    await wait(800);
    await js(`document.querySelector('#otest-all').click()`);
    await wait(2500);
    await shot('ow-all-1');
    await js(`document.querySelector('#celebrate').dispatchEvent(new MouseEvent('mousedown'))`);
    await wait(1600);
    await shot('ow-all-2');
    console.log('JS_ERRORS', await js('window.__errors ? JSON.stringify(window.__errors) : "none"'));
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_CHOSEN) {
    // The Chosen One: its pieces on the wardrobe avatar, the bundle in the shop, the purchase show and the blessed launcher
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`go('wardrobe')`);
    await wait(800);
    for (const [type, id] of [['wings', 'chosen'], ['shields', 'trinity'], ['capes', 'chosen'], ['companions', 'chosen'], ['auras', 'chosen']]) {
      await js(`document.querySelector('#wardrobe-tabs').setActive('${type}'); state.wardrobeTab = '${type}'; renderWardrobe(); showCosmeticInfo(state.catalog.${type}.find((d) => d.id === '${id}'), '${type}')`);
      await wait(1400);
      await shot(`ch-${type}`);
    }
    await js(`go('shop')`);
    await wait(1200);
    await js(`(() => { const h = [...document.querySelectorAll('.shop-section h4, h3, h4')].find((e) => /Bundle/.test(e.textContent)); h && h.scrollIntoView(); })()`);
    await wait(800);
    await shot('ch-shop-bundles');
    await js(`celebrateBundle(state.catalog.bundles.find((b) => b.chosen))`);
    const t0 = Date.now();
    for (const t of [700, 1500, 2200, 2850, 3600, 5200]) {
      await wait(Math.max(0, t - (Date.now() - t0)));
      fs.writeFileSync(path.join(dir, `ch-show-${t}.png`), (await wc.capturePage()).toPNG());
    }
    console.log('CEL_ITEMS', await js(`JSON.stringify([...document.querySelectorAll('#celebrate .cel-item *')].map((c) => [c.tagName, c.className, getComputedStyle(c).display, getComputedStyle(c).position, Math.round(c.getBoundingClientRect().left), Math.round(c.getBoundingClientRect().width)]))`));
    await js(`document.querySelector('#celebrate').dispatchEvent(new MouseEvent('mousedown'))`);
    await wait(1600);
    fs.writeFileSync(path.join(dir, 'ch-blessed.png'), (await wc.capturePage()).toPNG());
    console.log('DRESS_ERROR', await js('window.__dressError || "none"'));
    if (process.env.SLIME_SHOTS_WAV) {
      // the sound track, rendered offline, to check the mix
      const r = await js(`sfx.render('chosen', 11).then((x) => ({ peak: x.peak, wav: Array.from(x.wav) }))`);
      fs.writeFileSync(path.join(dir, 'chosen.wav'), Buffer.from(r.wav));
      console.log('WAV_PEAK', r.peak);
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_SWALLOW) {
    // ULTRA purchase: the window falls into the black hole, then comes back when the show is closed
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    await js(`celebratePurchase('companions', state.catalog.companions.find((x) => x.rarity === 'ultra'))`);
    const t0 = Date.now();
    for (const t of [400, 1100, 1700, 2150, 3200, 4200]) {
      await wait(Math.max(0, t - (Date.now() - t0)));
      fs.writeFileSync(path.join(dir, `w-${t}.png`), (await wc.capturePage()).toPNG());
    }
    await js(`document.querySelector('#celebrate').dispatchEvent(new MouseEvent('mousedown'))`);
    await wait(250);
    fs.writeFileSync(path.join(dir, 'w-return-250.png'), (await wc.capturePage()).toPNG());
    await wait(1100);
    fs.writeFileSync(path.join(dir, 'w-return-done.png'), (await wc.capturePage()).toPNG());
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_CELEBRATE) {
    // every celebration, captured at a few moments of its timeline
    const pickItem = (rarity) => `(() => { for (const t of ['companions','wings','capes','shields','bandanas']) { const i = (state.catalog[t] || []).find((x) => x.rarity === '${rarity}'); if (i) return celebratePurchase(t, i); } })()`;
    const shows = [
      ['daily', 'celebrateDaily(100)', [500, 1300, 2000]],
      ['rare', pickItem('rare'), [350, 900]],
      ['epic', pickItem('epic'), [350, 900]],
      ['legendary', pickItem('legendary'), [350, 1100]],
      ['mythic', pickItem('mythic'), [450, 1300]],
      ['ultra', pickItem('ultra'), [900, 2100, 2650, 3700]],
      ['plus', 'celebratePlus()', [450, 900, 2200, 3300]],
    ];
    for (const [name, code, times] of shows) {
      await js(code);
      let last = 0;
      for (const t of times) {
        await new Promise((r) => setTimeout(r, t - last));
        last = t;
        fs.writeFileSync(path.join(dir, `c-${name}-${t}.png`), (await wc.capturePage()).toPNG());
      }
      await new Promise((r) => setTimeout(r, 300));
    }
    app.exit(0);
    return;
  }
  if (process.env.SLIME_SHOTS_WAVEY) {
    await js(`document.querySelector('#addon-wavey-btn').click()`);
    for (let i = 0; i < 60 && !(await js(`document.querySelector('#addon-wavey-btn').classList.contains('done')`)); i++) {
      await new Promise((r) => setTimeout(r, 500));
    }
    await shot('1b-home-wavey');
  }
  await js(`document.querySelector('#version-btn').click()`);
  await new Promise((r) => setTimeout(r, 900));
  await shot('2-versions');
  await js(`document.querySelector('#version-close').click(); document.querySelector('.rail-btn[data-page=mods]').click()`);
  await new Promise((r) => setTimeout(r, 4000));
  await shot('3-mods');
  // resource packs + shaders; SLIME_SHOTS_INSTALL also installs the first of each
  const waitDone = async () => {
    for (let i = 0; i < 120 && (await js(`!!document.querySelector('#mod-grid .install-btn.loading')`)); i++) await new Promise((r) => setTimeout(r, 500));
  };
  for (const kind of ['resourcepack', 'shader']) {
    await js(`document.querySelector('#mods-kind [data-kind=${kind}]').click()`);
    await new Promise((r) => setTimeout(r, 4000));
    await shot(`3-${kind}`);
    if (process.env.SLIME_SHOTS_INSTALL) {
      await js(`document.querySelector('#mod-grid .install-btn[data-act=install]').click()`);
      await new Promise((r) => setTimeout(r, 600));
      await waitDone();
      await js(`document.querySelector('#mods-tabs [data-tab=installed]').click()`);
      await new Promise((r) => setTimeout(r, 1500));
      await shot(`3-${kind}-installed`);
      await js(`document.querySelector('#mods-tabs [data-tab=discover]').click()`);
    }
  }
  await js(`document.querySelector('#mods-kind [data-kind=mod]').click()`);
  await js(`document.querySelector('.rail-btn[data-page=wardrobe]').click()`);
  await new Promise((r) => setTimeout(r, 2500));
  await shot('4-wardrobe');
  await js(`document.querySelector('#wardrobe-tabs [data-tab=shields]').click()`);
  await new Promise((r) => setTimeout(r, 1500));
  await shot('5-shields');
  await js(`document.querySelector('#wardrobe-tabs [data-tab=wings]').click()`);
  await new Promise((r) => setTimeout(r, 1500));
  await shot('5b-wings');
  await js(`document.querySelector('#wardrobe-tabs [data-tab=bandanas]').click()`);
  await new Promise((r) => setTimeout(r, 1500));
  await shot('5c-bandanas');
  await js(`document.querySelector('#wardrobe-tabs [data-tab=companions]').click()`);
  await new Promise((r) => setTimeout(r, 1800));
  await shot('5f-pets');
  await js(`document.querySelectorAll('#cos-grid .cos-card')[8] && document.querySelectorAll('#cos-grid .cos-card')[8].click()`);
  await new Promise((r) => setTimeout(r, 1200));
  await shot('5g-pet-buy');
  await js(`document.querySelector('#buy-cancel') && document.querySelector('#buy-cancel').click()`);
  await js(`document.querySelector('#wardrobe-tabs [data-tab=nametag]').click()`);
  await new Promise((r) => setTimeout(r, 1500));
  await shot('5d-nametag');
  await js(`document.querySelector('#wardrobe-tabs [data-tab=wings]').click(); document.querySelector('#cos-grid').parentElement.scrollTop = 400`);
  await new Promise((r) => setTimeout(r, 1500));
  await shot('5e-mini-wings');
  await js(`document.querySelector('.rail-btn[data-page=shop]').click()`);
  await new Promise((r) => setTimeout(r, 1800));
  await shot('7-shop');
  await js(`document.querySelector('#shop-scroll').scrollTop = 520`);
  await new Promise((r) => setTimeout(r, 900));
  await shot('7b-shop-items');
  await js(`document.querySelector('#shop-scroll').scrollTop = 0`);
  await new Promise((r) => setTimeout(r, 900));
  await shot('7a-shop-top');
  await js(`document.querySelector('#shop-scroll').scrollTop = 1100`);
  await new Promise((r) => setTimeout(r, 900));
  await shot('7c-shop-wings');
  await js(`(document.querySelector('.shop-item [data-buy]') || document.querySelector('#plus-buy')).click()`);
  await new Promise((r) => setTimeout(r, 900));
  await shot('8-buy');
  await js(`document.querySelector('#buy-cancel').click(); document.querySelector('.rail-btn[data-page=settings]').click()`);
  await new Promise((r) => setTimeout(r, 1200));
  await shot('6-settings');
  await js(`document.querySelector('.page.active .scroll').scrollTop = 9999`);
  await new Promise((r) => setTimeout(r, 700));
  await shot('6b-settings-bottom');
  app.quit();
}

// Dev-only: SLIME_E2E=1 runs the whole launch pipeline with an offline test account and quits
// once the Slime mod reports it has loaded.
async function e2e() {
  const { Authenticator } = require('minecraft-launcher-core');
  const name = process.env.SLIME_PREVIEW_NAME || 'SlimeDev';
  const authorization = await Authenticator.getAuth(name);
  // SLIME_E2E_PACK=<id>: launch that modpack instead of the selected version
  if (process.env.SLIME_E2E_PACK) store.save({ pack: process.env.SLIME_E2E_PACK });
  const acc = await slime.login({ devName: name }); // needs a SLIME_DEV server
  console.log(`[e2e] slime server: ${acc.online ? `connected as ${acc.user.name} (${acc.user.rank}, ${acc.user.points} SP)` : acc.error}`);
  let child = null, loaded = false, fixed = false;
  const finish = async (code, crash) => {
    // SLIME_E2E_FIX=1: a start that stops with a crash / "Incompatible mods found" gets the mod doctor's fixes, then a second try
    if (process.env.SLIME_E2E_FIX && !loaded && !fixed && crash) {
      fixed = true;
      console.log('[e2e] crash:', JSON.stringify({ title: crash.title, detail: crash.detail, fixes: crash.fixes, details: crash.details }));
      if ((crash.fixes || []).length) {
        const r = await require('./moddoctor').applyFixes(crash.key, crash.fixes, (p) => console.log(`[e2e] ${p.stage}`));
        console.log('[e2e] fix result:', JSON.stringify(r));
        return start();
      }
    }
    console.log(`[e2e] result: ${loaded ? 'PASS' : 'FAIL'} (exit ${code})`); app.exit(loaded ? 0 : 1);
  };
  const start = () => game.launch(authorization, {
    slimeArgs: slime.gameArgs(),
    onProgress: (p) => console.log(`[e2e] ${p.stage} ${p.percent != null ? Math.round(p.percent) + '%' : ''}`),
    onLog: (l) => {
      if (process.env.SLIME_E2E_VERBOSE || /Slime Client .* loaded|ERROR|Exception|Incompatible|crash|potential solution|^\s*- /i.test(l)) console.log('[game]', l.trim().slice(0, process.env.SLIME_E2E_VERBOSE ? 20000 : 300));
      if (/Slime Client .* loaded/.test(l)) loaded = true;
      if (loaded && /Sound engine started|Created: .*atlas/.test(l) && !child) {
        child = setTimeout(() => require('child_process').exec('taskkill /F /T /FI "WINDOWTITLE eq Slime Client*"'), 6000);
      }
    },
    onExit: finish,
  });
  if (process.env.SLIME_E2E_FIX) {
    try { await start(); } catch (e) { console.log('[e2e] launch error:', e); app.exit(1); }
    return;
  }
  try {
    await game.launch(authorization, {
      slimeArgs: slime.gameArgs(),
      onProgress: (p) => console.log(`[e2e] ${p.stage} ${p.percent != null ? Math.round(p.percent) + '%' : ''}`),
      onLog: (l) => {
        if (process.env.SLIME_E2E_VERBOSE || /Slime Client .* loaded|ERROR|Exception|Incompatible|crash/i.test(l)) console.log('[game]', l.trim().slice(0, process.env.SLIME_E2E_VERBOSE ? 20000 : 300));
        if (/Slime Client .* loaded/.test(l)) loaded = true;
        // a modpack without the Slime mod (Forge, NeoForge, Vanilla): the game getting this far is enough
        if (process.env.SLIME_E2E_PACK && /Sound engine started/.test(l)) loaded = true;
        if (loaded && /Sound engine started|Created: .*atlas/.test(l) && !child) {
          child = setTimeout(() => require('child_process').exec('taskkill /F /T /FI "WINDOWTITLE eq Slime Client*"'), 6000);
        }
      },
      onExit: finish,
    });
  } catch (e) {
    console.log('[e2e] launch error:', e);
    app.exit(1);
  }
}

/**
 * Windows: the installer keeps an existing desktop / start menu shortcut on updates, so a shortcut whose icon path
 * got broken (garbled text) kept showing a blank icon. Point every Slime Client shortcut's icon back at this exe.
 */
function fixShortcuts() {
  if (process.platform !== 'win32' || !app.isPackaged) return;
  const fs = require('fs'), path = require('path'), exe = process.execPath;
  const dirs = [app.getPath('desktop'), path.join(app.getPath('appData'), 'Microsoft', 'Windows', 'Start Menu', 'Programs')];
  for (const dir of dirs) {
    const lnk = path.join(dir, 'Slime Client.lnk');
    try {
      if (!fs.existsSync(lnk)) continue;
      const s = shell.readShortcutLink(lnk);
      if (path.resolve(s.target || '').toLowerCase() !== exe.toLowerCase()) continue; // someone else's shortcut
      if (s.icon && path.resolve(s.icon).toLowerCase() === exe.toLowerCase()) continue;
      shell.writeShortcutLink(lnk, 'update', { icon: exe, iconIndex: 0 });
    } catch {}
  }
}

app.whenReady().then(() => {
  if (process.env.SLIME_E2E && !app.isPackaged) return e2e();
  // dev: SLIME_PACK_INSTALL=<modrinth|curseforge>:<project id> installs that modpack and quits
  if (process.env.SLIME_PACK_INSTALL && !app.isPackaged) {
    const [source, id] = process.env.SLIME_PACK_INSTALL.split(':');
    return packs.install(source, id, (p) => console.log('[pack]', p.stage, Math.round(p.percent || 0)))
      .then((r) => console.log('PACK_INSTALLED', JSON.stringify({ id: r.pack.id, mc: r.pack.mc, loader: r.pack.loader, loaderVersion: r.pack.loaderVersion, missing: r.missing })))
      .catch((e) => console.log('PACK_FAILED', e.message))
      .finally(() => app.exit(0));
  }
  createWindow();
  // the offline edition never asks the Slime server for updates
  if (!require('./edition').offline) updater.init(win);
  else ipcMain.handle('update:status', () => ({ state: 'idle' }));
  discord.setActivity({ details: 'In the launcher', state: 'Getting ready to play' });
  discord.connect();
  fixShortcuts();
  if (process.env.SLIME_SHOTS && !app.isPackaged) win.webContents.once('did-finish-load', () => captureShots(process.env.SLIME_SHOTS));
});
app.on('window-all-closed', () => {
  if (!game.isRunning()) app.quit();
});
