// Launcher self-update: new versions are published to the Slime server (/updates/), the launcher
// finds them on start, every 10 minutes and when its window comes back to the front, and the player
// installs them with one click. What it found also goes to ~/.slimeclient/update.json, so the game
// (net.slimeclient.net.UpdateNotice) can show a notification while you play – no restart needed.
const { app, ipcMain } = require('electron');
const fs = require('fs');
const os = require('os');
const path = require('path');

const CHECK_EVERY = 10 * 60 * 1000;
const ON_FOCUS_AFTER = 2 * 60 * 1000;
const SHARED = path.join(os.homedir(), '.slimeclient', 'update.json');

let updater = null;
let win = null;
let lastCheck = 0;
let status = { state: 'idle', version: null, percent: 0, error: null };

function share() {
  try {
    fs.mkdirSync(path.dirname(SHARED), { recursive: true });
    const tmp = SHARED + '.tmp';
    fs.writeFileSync(tmp, JSON.stringify({ state: status.state, version: status.version, current: app.getVersion(), at: Date.now() }));
    fs.renameSync(tmp, SHARED);
  } catch { /* the game just won't hear about it */ }
}

function send() {
  if (win && !win.isDestroyed()) win.webContents.send('update:status', status);
}

function set(patch) {
  const before = status.state + status.version;
  status = { ...status, ...patch };
  send();
  if (status.state + status.version !== before) share();
}

function check() {
  if (!updater || status.state === 'downloading' || status.state === 'ready') return;
  lastCheck = Date.now();
  updater.checkForUpdates().catch((e) => set({ state: status.state === 'available' ? 'available' : 'idle', error: e.message }));
}

/** Call once the main window exists. Dev runs (not packaged) never update themselves. */
function init(window) {
  win = window;
  ipcMain.handle('update:status', () => status);
  ipcMain.handle('update:download', () => {
    if (!updater || status.state !== 'available') return status;
    set({ state: 'downloading', percent: 0, error: null });
    updater.downloadUpdate().catch((e) => set({ state: 'available', error: e.message }));
    return status;
  });
  // silent install, then the new launcher starts by itself
  ipcMain.handle('update:install', () => {
    if (updater && status.state === 'ready') setImmediate(() => updater.quitAndInstall(true, true));
  });
  if (!app.isPackaged && !process.env.SLIME_UPDATE_TEST) return;
  if (process.windowsStore) return; // the Microsoft Store installs updates itself (and its packages can't be replaced from inside)
  share(); // this launcher is up to date until the check says otherwise (no stale notice from before an update)

  ({ autoUpdater: updater } = require('electron-updater'));
  updater.autoDownload = false;
  updater.autoInstallOnAppQuit = true; // a downloaded update also installs when the launcher is closed
  if (process.env.SLIME_UPDATE_TEST) updater.forceDevUpdateConfig = !app.isPackaged;
  updater.on('update-available', (info) => set({ state: 'available', version: info.version, error: null }));
  updater.on('update-not-available', () => set({ state: 'idle', version: null }));
  updater.on('download-progress', (p) => set({ state: 'downloading', percent: Math.round(p.percent) }));
  updater.on('update-downloaded', (info) => set({ state: 'ready', version: info.version, percent: 100 }));
  updater.on('error', (e) => set({ state: status.state === 'downloading' ? 'available' : status.state, error: e ? e.message : 'Update failed' }));

  win.webContents.once('did-finish-load', () => setTimeout(check, 3000));
  win.on('focus', () => { if (Date.now() - lastCheck > ON_FOCUS_AFTER) check(); });
  setInterval(check, CHECK_EVERY).unref();
}

module.exports = { init };
