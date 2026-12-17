// Microsoft / Minecraft sign-in via msmc. The refresh token is stored encrypted with
// Electron's safeStorage (Windows DPAPI), so it never sits on disk in plain text.
const fs = require('fs');
const { safeStorage } = require('electron');
const { Auth } = require('msmc');
const { paths } = require('./store');
const slime = require('./slimeapi');

let current = null; // { mc, profile }

function persist(token) {
  if (!token) {
    fs.rmSync(paths.accounts, { force: true });
    return;
  }
  const data = safeStorage.isEncryptionAvailable() ? safeStorage.encryptString(token) : null;
  if (data) {
    fs.mkdirSync(paths.root, { recursive: true });
    fs.writeFileSync(paths.accounts, data);
  }
}

function readSaved() {
  try {
    if (!safeStorage.isEncryptionAvailable()) return null;
    return safeStorage.decryptString(fs.readFileSync(paths.accounts));
  } catch {
    return null;
  }
}

async function finish(xbox) {
  const mc = await xbox.getMinecraft();
  if (!mc.profile) throw new Error('This Microsoft account does not own Minecraft: Java Edition.');
  persist(xbox.save());
  current = { mc, profile: mc.profile };
  // Slime account (Slimepoints, Slime+, owned cosmetics). A failure is recorded, never thrown,
  // so sign-in still works while the server is down.
  await slime.login({ accessToken: mc.mcToken });
  return publicProfile();
}

function publicProfile() {
  if (!current) return null;
  const p = current.profile;
  const skin = (p.skins || []).find((s) => s.state === 'ACTIVE') || (p.skins || [])[0];
  // Mojang hands out http:// texture links; the launcher only fetches over https
  const skinUrl = skin ? skin.url.replace(/^http:/, 'https:') : null;
  return { name: p.name, uuid: p.id, skinUrl, slim: skin ? skin.variant === 'SLIM' : false };
}

/** Puts a new skin on the Minecraft account. Returns the updated public profile. */
async function setSkin(buf, variant) {
  if (process.env.SLIME_PREVIEW && !require('electron').app.isPackaged) return null; // dev preview: no real account
  if (!current) throw new Error('Not signed in.');
  if (!current.mc.validate()) await current.mc.refresh(true);
  const profile = await require('./skins').upload(current.mc.mcToken, buf, variant);
  current.profile = { ...current.profile, ...profile };
  return publicProfile();
}

async function login() {
  const auth = new Auth('select_account');
  const xbox = await auth.launch('electron', {
    width: 520,
    height: 680,
    resizable: false,
    title: 'Sign in with Microsoft',
    backgroundColor: '#0b0f0c',
    autoHideMenuBar: true,
  });
  return finish(xbox);
}

// 2.38: sign-in in the player's own browser (welcome setup). Microsoft's device sign-in with the same Microsoft app msmc
// uses: Slime Client opens login.live.com (code already filled in), the player picks the account there, Microsoft shows
// "you're signed in – you can close this window", and the launcher picks the tokens up by asking every few seconds.
const MS_CLIENT = '00000000402b5328';
let browserLogin = null; // { cancelled }
let browserLink = null;
async function loginBrowser(onStatus = () => {}) {
  if (browserLogin) browserLogin.cancelled = true;
  const me = (browserLogin = { cancelled: false });
  const form = (o) => Object.entries(o).map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join('&');
  const post = (url, body) => fetch(url, { method: 'POST', body: form(body), headers: { 'Content-Type': 'application/x-www-form-urlencoded' } });
  const r = await post('https://login.live.com/oauth20_connect.srf', { client_id: MS_CLIENT, scope: 'XboxLive.signin offline_access', response_type: 'device_code' });
  if (!r.ok) throw new Error('Microsoft sign-in is not reachable right now. Check your internet connection.');
  const dc = await r.json();
  const link = `https://login.live.com/oauth20_remoteconnect.srf?otc=${encodeURIComponent(dc.user_code)}`;
  browserLink = link;
  require('electron').shell.openExternal(link);
  onStatus({ state: 'waiting', code: dc.user_code, link });
  const until = Date.now() + (dc.expires_in || 900) * 1000;
  let wait = Math.max(2, dc.interval || 5) * 1000;
  while (Date.now() < until) {
    await new Promise((res) => setTimeout(res, wait));
    if (me.cancelled) throw new Error('Sign-in was cancelled.');
    let t;
    try {
      t = await (await post('https://login.live.com/oauth20_token.srf', { client_id: MS_CLIENT, grant_type: 'urn:ietf:params:oauth:grant-type:device_code', device_code: dc.device_code })).json();
    } catch { continue; } // a short network hiccup: ask again
    if (t.refresh_token) {
      if (me.cancelled) throw new Error('Sign-in was cancelled.');
      onStatus({ state: 'finishing' });
      // msmc turns the Microsoft token into Xbox and Minecraft tokens (the same path as a saved sign-in)
      const xbox = await new Auth('select_account').refresh(t.refresh_token);
      browserLogin = null;
      return finish(xbox);
    }
    if (t.error === 'slow_down') wait += 2000;
    else if (t.error && t.error !== 'authorization_pending') throw new Error(t.error === 'expired_token' ? 'The sign-in link ran out. Please try again.' : 'Sign-in was cancelled.');
  }
  throw new Error('The sign-in link ran out. Please try again.');
}
function reopenBrowserLogin() {
  if (browserLogin && browserLink) require('electron').shell.openExternal(browserLink);
}
function cancelBrowserLogin() {
  if (browserLogin) browserLogin.cancelled = true;
  browserLogin = null;
}

async function restore() {
  // Dev-only UI preview without a real account (never active in a packaged build).
  if (process.env.SLIME_PREVIEW && !require('electron').app.isPackaged) {
    const name = process.env.SLIME_PREVIEW_NAME || 'SlimeDev';
    await slime.login({ devName: name });
    return { name, uuid: '00000000000000000000000000000000', skinUrl: null, slim: false };
  }
  const token = readSaved();
  if (!token) return null;
  // a hiccup right after boot (Wi-Fi not up yet) must not send a signed-in player back to the sign-in screen
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const xbox = await new Auth().refresh(token);
      return await finish(xbox);
    } catch {
      if (attempt < 2) await new Promise((r) => setTimeout(r, 1500 * (attempt + 1)));
    }
  }
  return null;
}

function logout() {
  current = null;
  persist(null);
  slime.logout();
}

/** Fresh MCLC authorization object (refreshes the Minecraft token if it expired). */
async function launchAuth() {
  if (!current) throw new Error('Not signed in.');
  if (!current.mc.validate()) await current.mc.refresh(true);
  if (!slime.state().online) await slime.login({ accessToken: current.mc.mcToken }); // retry if it was down at sign-in
  return current.mc.mclc();
}

/** Reconnects to the Slime server (e.g. after the server URL changed). */
async function reconnectSlime() {
  if (process.env.SLIME_PREVIEW && !require('electron').app.isPackaged) {
    return slime.login({ devName: process.env.SLIME_PREVIEW_NAME || 'SlimeDev' });
  }
  if (!current) return slime.state();
  return slime.login({ accessToken: current.mc.mcToken });
}

module.exports = { login, loginBrowser, cancelBrowserLogin, reopenBrowserLogin, restore, logout, launchAuth, publicProfile, reconnectSlime, setSkin };
