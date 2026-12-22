// Client for the Slime server: Slimepoints, the shop, Slime+ and cosmetic syncing.
// The session is created from the Minecraft access token, which the server verifies with Mojang.
const store = require('./store');

let session = null; // { token, user }
let ownerSession = null; // while the owner uses the test account: the owner's own session, to switch back to
let lastError = null;
let pendingBonus = 0;

/** Remembers the account for the next start – never the test account (a restart signs in as the owner). */
const keep = (u) => { if (!ownerSession) store.save({ slimeAccount: u }); };

const base = () => (store.load().serverUrl || '').replace(/\/+$/, '');

async function call(method, path, body) {
  const url = base();
  if (!url) throw new Error('No Slime server configured.');
  // the simulated test account has no session on the server: only the public lists are asked for
  if (session && session.local && !(method === 'GET' && /^\/api\/(catalog|shop|health)\b/.test(path))) {
    throw new Error('Not on the test account – this needs the updated Slime server (server.js).');
  }
  let res;
  try {
    res = await fetch(url + path, {
      method,
      headers: { 'Content-Type': 'application/json', ...(session ? { Authorization: `Bearer ${session.token}` } : {}) },
      body: body ? JSON.stringify(body) : undefined,
      signal: AbortSignal.timeout(8000),
    });
  } catch {
    throw new Error('The Slime server is unreachable.');
  }
  const data = await res.json().catch(() => ({}));
  // an unknown route means the server process is older than this launcher
  if (res.status === 404 && data.error === 'Not found') {
    throw new Error('Your Slime server is out of date – close its window and start it again (server/start-server.cmd).');
  }
  if (!res.ok) throw new Error(data.error || `Slime server error ${res.status}`);
  return data;
}

/** Signs in with a Minecraft access token (or a dev name against a SLIME_DEV server). */
async function login({ accessToken, devName }) {
  ownerSession = null; // a fresh sign-in is always you again
  try {
    const r = await call('POST', '/api/login', devName ? { devName } : { accessToken });
    session = { token: r.token, user: r.user };
    lastError = null;
    pendingBonus = r.dailyBonus || 0;
    keep(r.user);
    return state();
  } catch (e) {
    session = null;
    lastError = e.message;
    return state();
  }
}

/** Current account state; a daily bonus from the last login is reported once. */
function state() {
  const dailyBonus = pendingBonus;
  pendingBonus = 0;
  return { online: Boolean(session), user: session ? session.user : store.load().slimeAccount || null, error: lastError, dailyBonus, test: Boolean(ownerSession) };
}

/**
 * Owner only: switch the launcher to the owner's test account – a normal player on the Slime server – and back.
 * Nothing about it is saved: a restart of the launcher signs in as the owner again. reset: start the test account over.
 */
async function testAccount(on, reset) {
  if (on) {
    const owner = ownerSession || session;
    if (!owner || !owner.user || !(owner.user.owner || owner.user.moderator)) throw new Error('Only the owner and moderators can use the test account.');
    const prev = session;
    session = owner;
    try {
      const r = await call('POST', '/api/admin/testaccount', { reset: Boolean(reset) });
      ownerSession = owner;
      session = { token: r.token, user: r.user };
      pendingBonus = r.dailyBonus || 0;
    } catch (e) {
      // a Slime server without the test-account route: the launcher plays the test account itself
      if (!/out of date/.test(e.message)) { session = prev; throw e; }
      try {
        const user = await localTestUser(owner.user, reset);
        ownerSession = owner;
        session = { token: null, user, local: true };
      } catch (e2) {
        session = prev;
        throw e2;
      }
    }
  } else if (ownerSession) {
    session = ownerSession;
    ownerSession = null;
    keep(session.user);
    return refresh();
  }
  return state();
}

// ---- the test account on a Slime server that does not have it (older server.js): simulated here, on this PC.
// A brand-new normal player: the starting 500 Slimepoints, only the free items. Buying and equipping change only this
// local account (kept in the launcher's settings until "Start over"); nothing reaches the server or your real account.
const TYPES = { cape: 'capes', shield: 'shields', wings: 'wings', bandana: 'bandanas', companion: 'companions', death: 'deaths', aura: 'auras', armor: 'armors', emote: 'emotes', tag: 'nametags' };
const START_POINTS = 500;
let testCatalog = null;
function localOwns(u, type, id, cat) {
  if (id === 'none') return true;
  const it = (cat[TYPES[type]] || []).find((i) => i.id === id);
  if (!it) return false;
  if (it.variantOf) return localOwns(u, type, it.variantOf, cat);
  if (it.ownedWith) { const [t, i] = it.ownedWith.split(':'); if (localOwns(u, t, i, cat)) return true; }
  if (it.rarity === 'exclusive') return u.rank === 'plus';
  return it.price === 0 || (u.bought[type] || []).includes(id);
}
// the badges, worked out like the server does (server.js badgesOf, extras.js collectionView)
const BADGE_ORDER = ['slime', 'plus', 'beta', 'bughunter', 'designer', 'partner', 'apex', 'apexmaster',
  'collector_rare', 'collector_epic', 'collector_legendary', 'collector_mythic', 'collector_ultra', 'millionaire', 'points500k', 'points1m', 'hours500', 'hours1000', 'moderator', 'owner'];
const HOUR_BADGES = { hours500: 500, hours1000: 1000 };
const POINT_BADGES = { points500k: 500000, points1m: 1000000 };
// Millionaire and the bigger point badges: once that many Slimepoints at the same time – kept for good
function markRich(u) {
  if (!u.millionaire && (u.points || 0) >= 100000) u.millionaire = Date.now();
  for (const [id, at] of Object.entries(POINT_BADGES)) {
    if ((u.points || 0) >= at && !(u.pointBadges && u.pointBadges[id])) u.pointBadges = { ...(u.pointBadges || {}), [id]: Date.now() };
  }
}
const RARITIES = ['rare', 'epic', 'legendary', 'mythic', 'ultra'];
const COLLECTOR = { rare: 'Rare Collector', epic: 'Epic Collector', legendary: 'Legendary Collector', mythic: 'Mythic Collector', ultra: 'ULTRA Collector' };
function localCollections(u, cat) {
  return RARITIES.map((r) => {
    const all = [];
    for (const type of Object.keys(TYPES)) {
      for (const it of cat[TYPES[type]] || []) {
        if (it.variantOf || it.apex || it.ownedWith || it.custom || it.rarity !== r || !(it.price > 0)) continue;
        all.push([type, it.id]);
      }
    }
    const have = all.filter(([t, i]) => localOwns(u, t, i, cat)).length;
    return { rarity: r, owned: have, total: all.length, done: all.length > 0 && have >= all.length, badge: `collector_${r}`, name: COLLECTOR[r] };
  });
}
function localView(u, cat) {
  const owned = {};
  for (const type of Object.keys(TYPES)) owned[type] = (cat[TYPES[type]] || []).filter((c) => localOwns(u, type, c.id, cat)).map((c) => c.id);
  const collections = localCollections(u, cat);
  const done = collections.filter((c) => c.done).map((c) => c.badge);
  const hours = ((u.play && u.play.total) || 0) / 3600000;
  const badges = BADGE_ORDER.filter((b) => b === 'slime' || (b === 'plus' && u.rank === 'plus') || done.includes(b) || (b === 'millionaire' && u.millionaire)
    || (POINT_BADGES[b] && u.pointBadges && u.pointBadges[b]) || (HOUR_BADGES[b] && hours >= HOUR_BADGES[b]));
  const badge = badges.includes(u.badge) ? u.badge : u.rank === 'plus' ? 'plus' : 'slime';
  return { ...u, owned, collections, badges, badge };
}
async function localTestUser(owner, reset) {
  testCatalog = await call('GET', '/api/catalog');
  let u = reset ? null : store.load().localTestAccount;
  if (!u) {
    u = {
      uuid: `localtest-${Date.now().toString(36)}`, name: `${owner.name}_test`.slice(0, 16), points: START_POINTS, rank: 'default', owner: false, localTest: true,
      bought: {}, equipped: { cape: 'slime', shield: 'none', wings: 'none', bandana: 'none', companion: 'none', death: 'none', aura: 'none', armor: 'none', capeOnElytra: true, companionLeft: false },
      colors: {}, plusPrice: testCatalog.plusPrice, nametag: null, giftedBy: {}, gifts: [], badges: ['slime'], badge: 'slime',
      capeRequests: [], capeNotices: [], royalties: [], capeEarnings: 0,
    };
  }
  // what the shop shows today comes from the owner's account view (the server's daily shop)
  for (const k of ['shop', 'shopResetsAt', 'shopDay', 'itemOfDay', 'theme', 'play']) if (owner[k] !== undefined) u[k] = owner[k];
  markRich(u);
  delete u.badges; delete u.owned; delete u.collections; // worked out by localView
  store.save({ localTestAccount: u });
  return localView(u, testCatalog);
}
const localSave = (u) => {
  const { owned, collections, badges, ...raw } = u;
  markRich(raw);
  store.save({ localTestAccount: raw });
  session.user = localView(raw, testCatalog);
  return state();
};
function localBuy(type, id) {
  const u = { ...session.user, bought: { ...session.user.bought } };
  let price, add = [];
  if (type === 'plus') {
    if (u.rank === 'plus') throw new Error('You have Slime+ already.');
    price = u.plusPrice;
  } else if (type === 'bundle') {
    const b = (testCatalog.bundles || []).find((x) => x.id === id);
    if (!b) throw new Error('Unknown bundle.');
    // like the server: the items you don't own yet, their sum 25 % off (catalog.bundleDiscount), rounded to 50 SP
    const serverType = Object.fromEntries(Object.entries(TYPES).map(([k, v]) => [v, k]));
    add = (b.items || []).map((i) => [serverType[i.type] || i.type, i.id]).filter(([t, i]) => !localOwns(u, t, i, testCatalog));
    if (!add.length) throw new Error('You already own everything in this bundle.');
    const sum = add.reduce((s, [t, i]) => s + (((testCatalog[TYPES[t]] || []).find((x) => x.id === i) || {}).price || 0), 0);
    price = Math.round((sum * (1 - (testCatalog.bundleDiscount ?? 0.25))) / 50) * 50;
  } else {
    const it = (testCatalog[TYPES[type]] || []).find((i) => i.id === id);
    if (!it) throw new Error('Unknown item.');
    if (localOwns(u, type, id, testCatalog)) throw new Error('You own this already.');
    price = it.price;
    add = [[type, id]];
  }
  if (!(price >= 0)) throw new Error('This cannot be bought.');
  if (u.points < price) throw new Error(`Not enough Slimepoints – you need ${price - u.points} more.`);
  u.points -= price;
  if (type === 'plus') u.rank = 'plus';
  for (const [t, i] of add) u.bought[t] = [...new Set([...(u.bought[t] || []), i])];
  return localSave(u);
}

/** Owner: give the test account Slimepoints, to try buying things (only while it is in use). */
async function testPoints(amount) {
  const n = Math.round(Number(amount));
  if (!ownerSession) throw new Error('Switch to the test account first.');
  if (!(n > 0 && n <= 1000000)) throw new Error('Enter between 1 and 1,000,000 Slimepoints.');
  if (session.local) return localSave({ ...session.user, points: session.user.points + n });
  // a real test account on the server: the owner gives them, like to any player
  const test = session;
  session = ownerSession;
  try {
    await call('POST', '/api/admin/grant', { name: test.user.name, points: n });
  } finally {
    session = test;
  }
  return refresh();
}

async function refresh() {
  if (!session) return state();
  if (session.local) return state();
  try {
    session.user = await call('GET', '/api/me');
    keep(session.user);
  } catch (e) {
    lastError = e.message;
  }
  return state();
}

async function buy(type, id, coupon) {
  if (!session) throw new Error('Connect to the Slime server to shop.');
  if (session.local) return localBuy(type, id);
  session.user = await call('POST', '/api/buy', coupon ? { type, id, coupon } : { type, id });
  keep(session.user);
  return state();
}

async function equip(cosmetics) {
  if (!session) return state();
  if (session.local) {
    const eq = { ...session.user.equipped };
    for (const [k, v] of Object.entries(cosmetics || {})) if (k in eq) eq[k] = v;
    return localSave({ ...session.user, equipped: eq });
  }
  try {
    const body = { ...cosmetics };
    delete body.chargedColor; delete body.chargedOpacity; delete body.capriTalks;
    session.user = await call('POST', '/api/equip', body);
    keep(session.user);
  } catch (e) {
    lastError = e.message;
  }
  return state();
}

/** Slime+ custom nametag (null removes it). */
async function nametag(style) {
  if (!session) throw new Error('Connect to the Slime server first.');
  session.user = await call('POST', '/api/nametag', { nametag: style });
  keep(session.user);
  return state();
}

/** The launcher's accent colour (Settings → Colors): the nametag effects use it while the game's Client Theme is the default. */
async function theme(launcher) {
  if (!session) return state();
  try {
    session.user = await call('POST', '/api/theme', { launcher });
    keep(session.user);
  } catch (e) {
    lastError = e.message;
  }
  return state();
}

async function grant(name, points, plus) {
  if (!session) throw new Error('Not connected.');
  return call('POST', '/api/admin/grant', { name, points, ...(typeof plus === 'boolean' ? { plus } : {}) });
}

/**
 * Gifts a cosmetic, bundle or Slime+ to another player, paid with your own Slimepoints. With `quote` it
 * only asks what it would cost them ({ to, price }).
 */
async function gift(to, type, id, quote) {
  if (!session) throw new Error('Connect to the Slime server to send gifts.');
  if (quote) return call('POST', '/api/gift', { to, type, id, quote: true });
  const r = await call('POST', '/api/gift', { to, type, id });
  session.user = r.me;
  keep(session.user);
  return { ...state(), to: r.to, label: r.label };
}

async function adminGift(to, type, id) {
  if (!session) throw new Error('Not connected.');
  return call('POST', '/api/admin/gift', { to, type, id });
}

// ---------------------------------------------------------------- badges and player capes
/** Account calls that return the updated account: saved like every other change. */
async function accountCall(method, path, body) {
  if (!session) throw new Error('Connect to the Slime server first.');
  session.user = await call(method, path, body);
  keep(session.user);
  return state();
}
const setBadge = (badge) => {
  if (session && session.local) {
    if (!(session.user.badges || []).includes(badge)) throw new Error('You do not have that badge yet.');
    return localSave({ ...session.user, badge });
  }
  return accountCall('POST', '/api/badge', { badge });
};
// 2.30.1 partners: { text, pos, style } – a short bio above / below the nametag (style needs Slime+)
const bio = (body) => accountCall('POST', '/api/bio', body);
// anim: { frames, frameMs } for an animated cape (a GIF) – the image is then its frames under each other
const capeRequest = (name, image, anim) => accountCall('POST', '/api/capes/request',
  anim && anim.frames > 1 ? { name, image, frames: anim.frames, frameMs: anim.frameMs } : { name, image });
const capesSeen = () => accountCall('POST', '/api/capes/seen');

/** Owner: give or take a badge (beta, bughunter, designer, partner). */
async function grantBadge(name, badge, on) {
  if (!session) throw new Error('Not connected.');
  return call('POST', '/api/admin/grant', { name, badge, badgeOn: on });
}
/** Owner: every cape players sent in (waiting ones first). */
async function adminCapes() {
  if (!session) throw new Error('Not connected.');
  return call('GET', '/api/admin/capes');
}
/** Owner: approve (rarity, price, accent) or reject (reason) a cape. */
async function reviewCape(review) {
  if (!session) throw new Error('Not connected.');
  return call('POST', '/api/admin/capes/review', review);
}
/** Owner: give a sent-in cape (and the shop cape, if approved) a new name. */
async function renameCape(id, name) {
  if (!session) throw new Error('Not connected.');
  return call('POST', '/api/admin/capes/rename', { id, name });
}
/** Owner: take an approved cape away again (everyone who paid gets their Slimepoints back). */
async function removeCape(id, reason) {
  if (!session) throw new Error('Not connected.');
  return call('POST', '/api/admin/capes/remove', { id, reason });
}

/** A picture from the Slime server (/capes/…) as a data URL, kept for the session. */
const images = new Map();
async function image(p) {
  if (!/^\/capes\/[a-z0-9]+\.png$/.test(String(p))) throw new Error('Bad picture path.');
  if (images.has(p)) return images.get(p);
  const res = await fetch(base() + p, { signal: AbortSignal.timeout(10000) });
  if (!res.ok) throw new Error(`Picture not found (${res.status})`);
  const url = `data:image/png;base64,${Buffer.from(await res.arrayBuffer()).toString('base64')}`;
  images.set(p, url);
  return url;
}

/** Marks the gifts the launcher just showed as seen. */
async function giftsSeen() {
  if (!session) return state();
  try {
    session.user = await call('POST', '/api/gifts/seen');
    keep(session.user);
  } catch (e) {
    lastError = e.message;
  }
  return state();
}

async function friends() {
  if (!session) throw new Error('Connect to the Slime server to see your friends.');
  return call('GET', '/api/friends');
}

async function addFriend(name) {
  if (!session) throw new Error('Connect to the Slime server first.');
  return call('POST', '/api/friends/add', { name });
}

async function removeFriend(name) {
  if (!session) throw new Error('Connect to the Slime server first.');
  return call('POST', '/api/friends/remove', { name });
}

/** Tells the server what you are doing (launcher, menu, singleplayer, server) – it books your playtime. */
async function activity(state, server, version) {
  if (!session) return null;
  try {
    return await call('POST', '/api/activity', { state, server, version });
  } catch {
    return null; // presence is best-effort
  }
}

/** This week's quests with your progress. */
async function quests() {
  if (!session) throw new Error('Connect to the Slime server to see the quests.');
  return call('GET', '/api/quests');
}

/** Claims a finished quest's Slimepoints. */
async function claimQuest(id) {
  if (!session) throw new Error('Connect to the Slime server first.');
  const r = await call('POST', '/api/quests/claim', { id });
  session.user = r.user;
  keep(session.user);
  return { ...r, account: state() };
}

// ---------------------------------------------------------------- 2.18: pass, streak, crates, outfits, party, waypoints, stats
// One allowlisted call for the newer routes. When the answer is (or carries) the account, it is saved like every other change.
const ROUTES = [
  // 2.43: Slime Hideouts and their decorations
  'GET /api/decos', 'GET /api/hideout', 'POST /api/deco/buy', 'POST /api/hideout/settings', 'POST /api/hideout/builder', 'POST /api/hideout/template',
  'POST /api/hideout/find', 'POST /api/hideout/tv', 'POST /api/hideout/tv/get', 'POST /api/admin/hideout/block',
  'POST /api/wishlist', 'GET /api/streak', 'POST /api/streak/seen', 'POST /api/crates/open', 'GET /api/crates/odds',
  'GET /api/pass', 'POST /api/pass/buy', 'POST /api/pass/claim', 'POST /api/pass/seen', 'POST /api/pass/gift-seen', 'POST /api/admin/pass',
  'POST /api/outfits/save', 'POST /api/outfits/rename', 'POST /api/outfits/delete', 'POST /api/outfits/apply',
  'GET /api/party', 'POST /api/party/invite', 'POST /api/party/accept', 'POST /api/party/decline', 'POST /api/party/leave',
  'POST /api/party/kick', 'POST /api/party/promote', 'POST /api/party/warp', 'POST /api/party/chat',
  'POST /api/waypoints/share', 'GET /api/stats', 'GET /api/capes/ranking', 'POST /api/crash',
  'GET /api/admin/crashes', 'POST /api/admin/crash', 'GET /api/crash/mine', 'POST /api/crash/seen',
  // 2.19: events, profile cards, shared clips, party emotes
  'GET /api/events', 'POST /api/events/seen', 'POST /api/admin/event', 'GET /api/profile', 'POST /api/profile',
  'GET /api/clips/mine', 'POST /api/clips/delete', 'POST /api/clips/send', 'POST /api/clips/seen', 'POST /api/party/emote', 'GET /api/me',
  // 2.26: the Lucky Wheel
  'GET /api/wheel', 'POST /api/wheel/spin',
  // 2.26: cloud backup
  'GET /api/backup', 'POST /api/backup', 'POST /api/backup/get',
  // 2.26.2: Mods → Suggested (the owner edits it), friends' modpacks
  'GET /api/suggested-mods', 'POST /api/admin/suggested-mods', 'POST /api/sharedpack/off', 'POST /api/admin/slimepacks',
  // 2.28: servers where Mob Health may show (the owner edits it)
  'POST /api/admin/mobhealth',
  // 2.33: moderators (the owner gives and takes them)
  'GET /api/admin/moderators', 'POST /api/admin/moderators',
  // 2.28: server browser, achievements
  'GET /api/servers', 'POST /api/admin/servers', 'GET /api/achievements', 'POST /api/achievements/claim',
  // 2.28: community – invites, clans, tournaments, trading, polls, notices
  'GET /api/invite', 'POST /api/invite/use',
  'GET /api/clan', 'POST /api/clan/create', 'POST /api/clan/invite', 'POST /api/clan/answer', 'POST /api/clan/leave', 'POST /api/clan/kick',
  'POST /api/clan/edit', 'POST /api/clan/disband', 'POST /api/clan/showtag', 'POST /api/clan/style',
  // 2.35: roles, chat, join requests, the clan browser, Clan Wars
  'GET /api/clans', 'POST /api/clan/join', 'POST /api/clan/join/cancel', 'POST /api/clan/requests', 'POST /api/clan/role',
  'GET /api/clan/chat', 'POST /api/clan/chat', 'POST /api/clan/chat/delete', 'POST /api/clan/war/request', 'POST /api/clan/war/answer', 'POST /api/clan/war/cancel',
  // 2.29.1: owner clan moderation (ban a clan's name + tag, own blocked words)
  'GET /api/admin/clans', 'POST /api/admin/clans/ban', 'POST /api/admin/clans/words',
  'GET /api/tournaments', 'GET /api/tournaments/featured', 'POST /api/admin/tournament/push', 'POST /api/tournaments/join', 'POST /api/admin/tournament', 'POST /api/admin/tournament/status',
  'POST /api/admin/tournament/results', 'POST /api/admin/tournament/delete',
  'GET /api/trade', 'POST /api/trade/start', 'POST /api/trade/offer', 'POST /api/trade/ready', 'POST /api/trade/confirm', 'POST /api/trade/cancel',
  'GET /api/polls', 'POST /api/polls/vote', 'POST /api/admin/poll', 'POST /api/admin/poll/close', 'POST /api/notices/seen',
  'POST /api/discord/start', 'GET /api/discord/status', 'POST /api/discord/unlink',
  'GET /api/emotes/custom', 'POST /api/emotes/custom/save', 'POST /api/emotes/custom/delete', 'POST /api/emotes/custom/use',
];
async function request(method, path, body) {
  if (!ROUTES.includes(`${method} ${String(path).split('?')[0]}`)) throw new Error('Unknown request.');
  if (!session) throw new Error('Connect to the Slime server first.');
  const r = await call(method, path, body);
  const u = r && r.uuid && r.points !== undefined ? r : r && r.user && r.user.uuid ? r.user : null;
  if (u) {
    session.user = u;
    keep(u);
  }
  return { result: r, account: u ? state() : null };
}
/** Uploads a WebM (bytes) as a shared clip: { clip: { id, url, video, … } }. The body is the video itself. */
async function uploadClip(bytes, title) {
  if (!session) throw new Error('Connect to the Slime server to share clips.');
  const url = base();
  let res;
  try {
    res = await fetch(`${url}/api/clips/upload?title=${encodeURIComponent(String(title || '').slice(0, 60))}`, {
      method: 'POST', headers: { 'Content-Type': 'video/webm', Authorization: `Bearer ${session.token}` },
      body: Buffer.from(bytes), signal: AbortSignal.timeout(120000),
    });
  } catch {
    throw new Error('The Slime server is unreachable.');
  }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `Slime server error ${res.status}`);
  return data;
}
/**
 * 2.26.2 "Share my modpack with friends": uploads the .slimepack of what you play (bytes) with what it is (meta:
 * name, mc, loader, counts, hash). Only friends who added you back can download it, and only while sharing is on.
 */
async function uploadSharedPack(bytes, meta) {
  if (!session) throw new Error('Connect to the Slime server to share your modpack.');
  const q = new URLSearchParams(Object.entries(meta).map(([k, v]) => [k, String(v == null ? '' : v)]));
  let res;
  try {
    res = await fetch(`${base()}/api/sharedpack/upload?${q}`, {
      method: 'POST', headers: { 'Content-Type': 'application/zip', Authorization: `Bearer ${session.token}` },
      body: Buffer.from(bytes), signal: AbortSignal.timeout(300000),
    });
  } catch {
    throw new Error('The Slime server is unreachable.');
  }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `Slime server error ${res.status}`);
  return data;
}
// ---------------------------------------------------------------- 2.26.4: Slime Packs (the owner's suggested modpacks)
/** Everyone: the list, picture links made absolute. Works without signing in. */
async function slimePacks() {
  const url = base();
  if (!url) throw new Error('No Slime server configured.');
  let res;
  try { res = await fetch(`${url}/api/slimepacks`, { signal: AbortSignal.timeout(8000) }); } catch { throw new Error('The Slime server is unreachable.'); }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `Slime server error ${res.status}`);
  return (data.packs || []).map((p) => {
    // servers before 2.31.2 only know one picture
    const images = Array.isArray(p.images) ? p.images.map((im) => ({ k: String(im.k || ''), url: url + im.url })) : p.image ? [{ k: '', url: url + p.image }] : [];
    return { ...p, image: images[0] ? images[0].url : null, images };
  });
}
async function ownerUpload(pathQ, bytes, type, timeout) {
  if (!session || session.local) throw new Error('Connect to the Slime server first.');
  let res;
  try {
    res = await fetch(`${base()}${pathQ}`, { method: 'POST', headers: { 'Content-Type': type, Authorization: `Bearer ${session.token}` }, body: bytes instanceof Blob ? bytes : Buffer.from(bytes), signal: AbortSignal.timeout(timeout) }); // a Blob (fs.openAsBlob) streams from the disk
  } catch (e) {
    throw new Error(e && e.name === 'TimeoutError' ? 'The upload took too long – try again on a faster connection.' : 'The Slime server is unreachable.');
  }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `Slime server error ${res.status}`);
  return data;
}
/** Owner: a pack file with what it is (meta: id to replace, name, description, mc, loader, counts). */
const uploadSlimePack = (bytes, meta) => ownerUpload(`/api/admin/slimepacks/upload?${new URLSearchParams(Object.entries(meta).filter(([, v]) => v != null).map(([k, v]) => [k, String(v)]))}`, bytes, 'application/zip', 2 * 60 * 60 * 1000); // 2.33: big packs (up to 2 GB) on slow upload
const uploadSlimePackImage = (id, bytes, add) => ownerUpload(`/api/admin/slimepacks/image?id=${encodeURIComponent(id)}${add ? '&add=1' : ''}`, bytes, 'application/octet-stream', 60000);
async function downloadSlimePack(id) {
  let res;
  try { res = await fetch(`${base()}/slimepacks/${encodeURIComponent(id)}.slimepack`, { signal: AbortSignal.timeout(2 * 60 * 60 * 1000) }); } catch { throw new Error('The Slime server is unreachable.'); }
  if (!res.ok) throw new Error(res.status === 404 ? 'That Slime Pack is no longer there.' : `Slime server error ${res.status}`);
  return Buffer.from(await res.arrayBuffer());
}

/** A friend's shared modpack file (a .slimepack) as bytes. */
async function downloadSharedPack(name) {
  if (!session) throw new Error('Connect to the Slime server first.');
  let res;
  try {
    res = await fetch(`${base()}/sharedpack/${encodeURIComponent(name)}`, { headers: { Authorization: `Bearer ${session.token}` }, signal: AbortSignal.timeout(600000) });
  } catch {
    throw new Error('The Slime server is unreachable.');
  }
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.error || `Slime server error ${res.status}`);
  }
  return Buffer.from(await res.arrayBuffer());
}
/** A gift with a short message for the receiver. */
async function giftNote(to, type, id, message) {
  if (!session) throw new Error('Connect to the Slime server to send gifts.');
  const r = await call('POST', '/api/gift', { to, type, id, message });
  session.user = r.me;
  keep(session.user);
  return { ...state(), to: r.to, label: r.label };
}

function logout() {
  session = null;
  ownerSession = null;
  store.save({ slimeAccount: null });
}

/** What the game needs to talk to the server itself. */
function gameArgs() {
  // the game always plays as you (your Minecraft account), also while the launcher shows the test account
  const s = ownerSession || session;
  return s ? { api: base(), token: s.token, user: s.user } : null;
}

// ---------------------------------------------------------------- offline edition
// No Slime server: a local account that owns everything and has the owner's rights on this PC. Shop, gifts,
// friends, quests and world hosting are not there (they need other players); equipping and nametags stay local.
const offlineApi = (() => {
  const blank = { total: 0, singleplayer: 0, multiplayer: 0, menu: 0, servers: {} };
  const user = () => {
    const s = store.load(), prev = s.slimeAccount || {};
    return {
      uuid: prev.uuid || 'offline', name: prev.name || 'Player', points: 999999, rank: 'plus', owner: true, offline: true,
      owned: {}, equipped: s.cosmetics, plusPrice: 0, nametag: prev.nametag || null, giftedBy: {}, gifts: [], play: prev.play || blank,
    };
  };
  const st = () => ({ online: true, offline: true, user: user(), error: null, dailyBonus: 0 });
  const save = (patch) => { store.save({ slimeAccount: { ...user(), ...patch } }); return st(); };
  const nope = async () => { throw new Error('Not in the offline edition – it has no Slime server.'); };
  return {
    async login({ accessToken }) {
      // the Minecraft name, for the account shown in the launcher (Mojang only – no Slime server)
      if (accessToken) {
        try {
          const r = await fetch('https://api.minecraftservices.com/minecraft/profile', { headers: { Authorization: `Bearer ${accessToken}` }, signal: AbortSignal.timeout(8000) });
          if (r.ok) { const p = await r.json(); return save({ uuid: p.id, name: p.name }); }
        } catch {}
      }
      return save({});
    },
    refresh: async () => st(),
    state: st,
    buy: async () => { throw new Error('Offline edition: everything is yours already.'); },
    equip: async (cosmetics) => { store.save({ cosmetics: { ...store.load().cosmetics, ...cosmetics } }); return save({}); },
    nametag: async (style) => save({ nametag: style }),
    theme: async () => st(),
    grant: nope, gift: nope, adminGift: nope, friends: nope, addFriend: nope, removeFriend: nope, quests: nope, claimQuest: nope,
    setBadge: nope, bio: nope, capeRequest: nope, grantBadge: nope, adminCapes: nope, reviewCape: nope, renameCape: nope, removeCape: nope, image: nope, capesSeen: async () => st(),
    giftsSeen: async () => st(),
    activity: async () => null,
    request: nope, giftNote: nope, uploadClip: nope, testAccount: nope, testPoints: nope,
    logout() { store.save({ slimeAccount: null }); },
    // the game gets no server address: the mod runs offline and reads the owner account from its cache file
    gameArgs: () => null,
  };
})();

module.exports = require('./edition').offline ? offlineApi : {
  login, refresh, buy, equip, nametag, theme, grant, logout, state, gameArgs, testAccount, testPoints,
  gift, adminGift, giftsSeen, friends, addFriend, removeFriend, activity, quests, claimQuest,
  setBadge, bio, capeRequest, capesSeen, grantBadge, adminCapes, reviewCape, renameCape, removeCape, image, request, giftNote, uploadClip, uploadSharedPack, downloadSharedPack, slimePacks, uploadSlimePack, uploadSlimePackImage, downloadSlimePack,
};
