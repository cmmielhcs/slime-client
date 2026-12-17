// Modrinth integration: search, install (with required dependencies) and removal of mods,
// resource packs and shaders per Minecraft version. Installed content is tracked in
// <instance>/slime-mods.json (entries without a `kind` are mods).
const fs = require('fs');
const path = require('path');
const { paths } = require('./store');
const packs = require('./packs');

const API = 'https://api.modrinth.com/v2';
const HEADERS = { 'User-Agent': 'SlimeClient/1.3 (launcher)' };

// kind → Modrinth project type, loaders to accept and the instance folder the files go to (mods follow the
// instance's loader: Fabric for plain versions, the pack's own for modpacks)
const KINDS = {
  mod: { type: 'mod', loaders: ['fabric'], facet: ['categories:fabric'], dir: 'mods' },
  resourcepack: { type: 'resourcepack', loaders: ['minecraft'], facet: null, dir: 'resourcepacks' },
  // Iris also runs OptiFine shaders
  shader: { type: 'shader', loaders: ['iris', 'optifine'], facet: ['categories:iris', 'categories:optifine'], dir: 'shaderpacks' },
};
const IRIS = 'YL57xq9U'; // modrinth.com/mod/iris – runs shaders, pulled in with the first shader

async function api(url) {
  const res = await fetch(API + url, { headers: HEADERS });
  if (!res.ok) throw new Error(`Modrinth request failed (${res.status})`);
  return res.json();
}

async function download(url, dest) {
  const res = await fetch(url, { headers: HEADERS });
  if (!res.ok) throw new Error(`Download failed (${res.status})`);
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  const tmp = dest + '.part';
  fs.writeFileSync(tmp, Buffer.from(await res.arrayBuffer()));
  fs.renameSync(tmp, dest);
}

const kindOf = (m) => m.kind || 'mod';
const dirFor = (kind, v) => path.join(paths.instance(v), KINDS[kind].dir);
const modsDir = (v) => dirFor('mod', v);
const dbFile = (v) => path.join(paths.instance(v), 'slime-mods.json');

function readDb(v) {
  try {
    return JSON.parse(fs.readFileSync(dbFile(v), 'utf8'));
  } catch {
    return {};
  }
}

function writeDb(v, db) {
  fs.mkdirSync(paths.instance(v), { recursive: true });
  fs.writeFileSync(dbFile(v), JSON.stringify(db, null, 2));
}

/** Loaders a project must support for this instance, and its Minecraft version. */
function target(key, kind) {
  const p = packs.profile(key);
  if (kind !== 'mod') return { mc: p.mc, loaders: KINDS[kind].loaders, facet: KINDS[kind].facet };
  // Quilt runs Fabric mods too
  const loaders = p.loader === 'quilt' ? ['quilt', 'fabric'] : [p.loader];
  return { mc: p.mc, loaders, facet: loaders.map((l) => `categories:${l}`) };
}

/** Modrinth's search (all: every Minecraft version and loader, not just this instance's). */
async function searchModrinth({ query = '', target: t, sort = 'relevance', offset = 0, kind = 'mod', all = false, limit = 24 }) {
  const facets = JSON.stringify([[`project_type:${KINDS[kind].type}`], ...(t.facet && !all ? [t.facet] : []), ...(all ? [] : [[`versions:${t.mc}`]])]);
  const data = await api(`/search?${new URLSearchParams({ query, facets, index: sort, offset: String(offset), limit: String(limit) })}`);
  return {
    total: data.total_hits,
    count: data.hits.length,
    hits: data.hits.map((h) => ({
      source: 'modrinth',
      gameVersions: h.versions || [],
      loaders: (h.categories || []).filter((c) => MOD_LOADERS.includes(c)),
      fits: !all || ((h.versions || []).includes(t.mc) && (kind !== 'mod' || (h.categories || []).some((c) => t.loaders.includes(c)))),
      id: h.project_id,
      slug: h.slug,
      title: h.title,
      author: h.author,
      description: h.description,
      icon: h.icon_url,
      gallery: h.featured_gallery || (h.gallery && h.gallery[0]) || null,
      downloads: h.downloads,
      follows: h.follows,
      categories: h.display_categories || h.categories,
      side: kind === 'mod' ? sideOf(h.client_side, h.server_side) : null,
    })),
  };
}

const MOD_LOADERS = ['fabric', 'quilt', 'forge', 'neoforge'];

// ---------------------------------------------------------------- 2.39.4: where a mod runs (Client / Server / Client & Server)
/** Modrinth's client_side / server_side ("required", "optional", "unsupported", "unknown") → 'client' | 'server' | 'both' | null. */
function sideOf(client, server) {
  const on = (v) => v === 'required' || v === 'optional';
  if (on(client) && on(server)) return 'both';
  if (on(client) && server === 'unsupported') return 'client';
  if (on(server) && client === 'unsupported') return 'server';
  return null;
}
const SIDE_CACHE = new Map();
/** The side a mod jar declares itself: fabric.mod.json "environment", quilt "minecraft.environment", Forge/NeoForge displayTest. */
function jarSide(file) {
  let st;
  try { st = fs.statSync(file); } catch { return null; }
  const key = `${file}|${st.size}|${st.mtimeMs}`;
  if (SIDE_CACHE.has(key)) return SIDE_CACHE.get(key);
  let side = null;
  try {
    const zip = new (require('adm-zip'))(file);
    const read = (n) => { const e = zip.getEntry(n); return e ? zip.readAsText(e) : null; };
    const fj = read('fabric.mod.json'), qj = read('quilt.mod.json'), toml = read('META-INF/neoforge.mods.toml') || read('META-INF/mods.toml');
    if (fj) {
      const env = String(JSON.parse(fj.replace(/^﻿/, '').replace(/[\u0000-\u001F]+/g, ' ')).environment || '*');
      side = env === 'client' ? 'client' : env === 'server' ? 'server' : 'both';
    } else if (qj) {
      const env = String(((JSON.parse(qj).minecraft || {}).environment) || '*');
      side = env === 'client' ? 'client' : env === 'dedicated_server' ? 'server' : 'both';
    } else if (toml) {
      // IGNORE_SERVER_VERSION: the mod is only needed on the client; everything else must be on both sides
      const dt = (toml.match(/displayTest\s*=\s*"(\w+)"/) || [])[1];
      side = dt === 'IGNORE_SERVER_VERSION' ? 'client' : dt === 'IGNORE_ALL_VERSION' ? null : 'both';
    }
  } catch {}
  SIDE_CACHE.set(key, side);
  return side;
}

/** The project with exactly this Modrinth address (modrinth.com/mod/<slug>) or id, or null. */
async function exactModrinth(slug, t, kind) {
  if (!/^[\w!@$().+,"'-]{2,64}$/.test(slug)) return null;
  try {
    const p = await api(`/project/${encodeURIComponent(slug)}`);
    if (p.project_type !== KINDS[kind].type) return null;
    return {
      source: 'modrinth', id: p.id, slug: p.slug, title: p.title, author: '', description: p.description, icon: p.icon_url,
      gallery: (p.gallery && p.gallery[0] && p.gallery[0].url) || null, downloads: p.downloads, follows: p.followers, categories: p.categories,
      gameVersions: p.game_versions || [], loaders: (p.loaders || []).filter((c) => MOD_LOADERS.includes(c)),
      fits: (p.game_versions || []).includes(t.mc) && (kind !== 'mod' || (p.loaders || []).some((l) => t.loaders.includes(l))),
      side: kind === 'mod' ? sideOf(p.client_side, p.server_side) : null,
    };
  } catch { return null; }
}

/** The same mod on both sites: the same name, or the same address and a name that starts alike. */
function sameProject(a, b) {
  const x = norm(a.title), y = norm(b.title);
  if (!x || !y) return false;
  return x === y || (norm(a.slug) === norm(b.slug) && (x.startsWith(y) || y.startsWith(x)));
}

/** The id under which the same mod is installed from the other site, or null (two copies of a mod stop the game). */
function twinId(version, id, slug, title, kind = 'mod') {
  const cf = require('./curseforge');
  const hit = Object.entries(readDb(version)).find(([k, m]) => k !== id && cf.isCf(k) !== cf.isCf(id) && kindOf(m) === kind && sameProject(m, { slug, title })
    && fs.existsSync(path.join(dirFor(kind, version), m.file)));
  return hit ? hit[0] : null;
}

/** Takes out the copy from the other site; its file stays when the new one has the same name. */
function dropTwin(id, version, newFile) {
  const db = readDb(version);
  if (!db[id]) return;
  if (db[id].file !== newFile) return remove(id, version);
  delete db[id];
  writeDb(version, db);
}

/** Marks the results this instance already has (from either site, or as a file of its own – then that one's id). */
function markInstalled(hits, version, kind) {
  const db = readDb(version);
  const entries = Object.entries(db).filter(([, m]) => kindOf(m) === kind);
  // a modpack's own files aren't in the database: recognise them by their file name (sodium-fabric-….jar)
  const own = String(version).startsWith('pack:') ? packFiles(version, kind) : [];
  return hits.map((h) => {
    if (db[h.id]) return { ...h, installed: true };
    // the same mod from the other site
    const twin = entries.find(([, m]) => sameProject(m, h));
    if (twin) return { ...h, id: twin[0], source: twin[1].source || 'modrinth', installed: true };
    const file = norm(h.slug) && own.find((f) => norm(f).startsWith(norm(h.slug)));
    return file ? { ...h, id: `file:${kind}:${file}`, installed: true } : { ...h, installed: false };
  });
}

/** One list from both sites: alternating, and a mod that is on both only once (Modrinth's). */
function merge(a, b, query) {
  const out = [], key = (h) => norm(h.title);
  const twin = (h) => a.some((x) => key(x) === key(h) || (norm(x.slug) === norm(h.slug) && norm(x.author) === norm(h.author)));
  const rest = b.filter((h) => !twin(h));
  for (let i = 0; i < Math.max(a.length, rest.length); i++) { if (a[i]) out.push(a[i]); if (rest[i]) out.push(rest[i]); }
  if (query) {
    // the exact name first, then names that start with it
    const q = norm(query), rank = (h) => (key(h) === q || norm(h.slug) === q ? 0 : q && key(h).startsWith(q) ? 1 : 2);
    return out.map((h, i) => [rank(h), i, h]).sort((x, y) => x[0] - y[0] || x[1] - y[1]).map((x) => x[2]);
  }
  return out;
}

/** A pasted project link: { site, slug }, or null. */
function parseLink(q) {
  let m = /modrinth\.com\/(?:mod|plugin|datapack|resourcepack|shader|project)\/([^/?#\s]+)/i.exec(q);
  if (m) return { site: 'modrinth', slug: decodeURIComponent(m[1]) };
  m = /curseforge\.com\/(?:minecraft\/(?:mc-mods|texture-packs|shaders)|projects)\/([\w-]+)/i.exec(q);
  return m ? { site: 'curseforge', slug: m[1] } : null;
}

/**
 * 2.27: the Mods page's search, on Modrinth and CurseForge (source: 'all' | 'modrinth' | 'curseforge').
 * `hits` fit this instance; `other` (first page of a search) are the matches made for other versions or loaders, so
 * nothing that exists stays hidden. `next` / `more`: for "Load more". `failed`: the site that did not answer.
 */
async function search({ query = '', version, sort = 'relevance', offset = 0, kind = 'mod', source = 'all' }) {
  const cf = require('./curseforge'), t = target(version, kind);
  const useM = source !== 'curseforge', useC = source !== 'modrinth';
  const link = parseLink(query);
  if (link) {
    const hit = link.site === 'modrinth' ? await exactModrinth(link.slug, t, kind) : await cf.exact(link.slug, t, kind);
    const list = hit ? markInstalled([hit], version, kind) : [];
    return { total: list.length, mc: t.mc, hits: list.filter((h) => h.fits), other: list.filter((h) => !h.fits), next: 1, more: false, failed: [] };
  }
  const text = query.trim(), first = !offset && text.length > 1;
  const ask = (fn, on, extra) => (on ? fn({ query: text, target: t, sort, offset, kind, ...extra }) : Promise.resolve(null));
  const slug = text.toLowerCase().replace(/['’.]/g, '').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
  const [m, c, mAll, cAll, mExact, cExact] = await Promise.allSettled([
    ask(searchModrinth, useM), ask(cf.search, useC),
    ask(searchModrinth, useM && first, { all: true }), ask(cf.search, useC && first, { all: true }),
    useM && first && slug ? exactModrinth(slug, t, kind) : null, useC && first && slug ? cf.exact(slug, t, kind) : null,
  ]);
  const ok = (r) => (r.status === 'fulfilled' ? r.value : null);
  const failed = [...(useM && m.status === 'rejected' ? ['Modrinth'] : []), ...(useC && c.status === 'rejected' ? ['CurseForge'] : [])];
  if (failed.length === Number(useM) + Number(useC)) throw new Error(`${failed.join(' and ')} can't be reached right now.`);
  const list = (r) => (ok(r) ? ok(r).hits : []);
  const withExact = (hits, e) => { const x = ok(e); return x && x.fits && !hits.some((h) => h.id === x.id) ? [x, ...hits] : hits; };
  const hits = merge(withExact(list(m), mExact), withExact(list(c), cExact), text);
  const seen = new Set(hits.map((h) => norm(h.title)));
  const others = (r, e) => [...(ok(e) && !ok(e).fits ? [ok(e)] : []), ...list(r)].filter((h, i, all) => !h.fits && !seen.has(norm(h.title)) && all.findIndex((x) => x.id === h.id) === i);
  const other = first ? merge(others(mAll, mExact), others(cAll, cExact), text).slice(0, 24) : [];
  const total = (r) => (ok(r) ? ok(r).total : 0);
  const next = offset + 24;
  return {
    total: total(m) + total(c), mc: t.mc, failed,
    hits: markInstalled(hits, version, kind), other: markInstalled(other, version, kind),
    next, more: next < total(m) || next < total(c),
  };
}

/**
 * Mods → Suggested: the given Modrinth projects that have a build for this instance, in that order.
 * Entries are a slug (every version it is made for) or { slug, mc: [Minecraft versions] } (only those).
 */
async function projects({ ids = [], entries, version, kind = 'mod' }) {
  const raw = (entries || ids).map((e) => (typeof e === 'string' ? { slug: e } : e || {}));
  const only = new Map(raw.filter((e) => Array.isArray(e.mc)).map((e) => [String(e.slug), e.mc.map(String)]));
  const list = raw.map((e) => String(e.slug || '')).filter((s) => /^[\w.-]{1,64}$/.test(s)).slice(0, 120);
  const t = target(version, kind);
  if (!list.length) return { total: 0, hits: [], all: [], mc: t.mc };
  const data = await api(`/projects?ids=${encodeURIComponent(JSON.stringify(list))}`);
  const db = readDb(version);
  const own = String(version).startsWith('pack:') ? packFiles(version, kind) : [];
  const ownFile = (slug) => own.find((f) => norm(f).startsWith(norm(slug)));
  const order = (p) => { const i = list.indexOf(p.slug); return i < 0 ? list.indexOf(p.id) : i; };
  const onlyFor = (p) => only.get(p.slug) || only.get(p.id) || null;
  const fits = (p) => (p.game_versions || []).includes(t.mc) && (kind !== 'mod' || (p.loaders || []).some((l) => t.loaders.includes(l)))
    && (!onlyFor(p) || onlyFor(p).includes(t.mc));
  const view = (p) => ({
    id: p.id, slug: p.slug, title: p.title, author: '', description: p.description, icon: p.icon_url,
    gallery: (p.gallery && p.gallery[0] && p.gallery[0].url) || null, downloads: p.downloads, follows: p.followers,
    categories: p.categories, fits: fits(p), only: onlyFor(p), gameVersions: p.game_versions || [],
    side: kind === 'mod' ? sideOf(p.client_side, p.server_side) : null,
    installed: Boolean(db[p.id]) || Boolean(ownFile(p.slug)),
    ...(ownFile(p.slug) && !db[p.id] ? { id: `file:${kind}:${ownFile(p.slug)}` } : {}),
  });
  const all = data.sort((a, b) => order(a) - order(b)).map(view);
  const hits = all.filter((h) => h.fits);
  return { total: hits.length, hits, all, mc: t.mc };
}

/** 2.26.4: everything the details window shows – the full description (Markdown / HTML) and the gallery. */
async function details(id) {
  if (require('./curseforge').isCf(id)) return require('./curseforge').details(id);
  if (!/^[\w.-]{1,64}$/.test(String(id))) throw new Error('Unknown project.');
  const p = await api(`/project/${encodeURIComponent(id)}`);
  const gallery = (p.gallery || []).slice().sort((a, b) => (b.featured - a.featured) || (a.ordering || 0) - (b.ordering || 0))
    .map((g) => ({ url: g.url, raw: g.raw_url || g.url, title: g.title || '', description: g.description || '' }));
  return {
    id: p.id, slug: p.slug, title: p.title, description: p.description, body: p.body || '', icon: p.icon_url, type: p.project_type,
    downloads: p.downloads, follows: p.followers, categories: p.categories || [], loaders: p.loaders || [],
    gameVersions: (p.game_versions || []).filter((v) => /^\d+\.\d+(\.\d+)?$/.test(v)), updated: p.updated, license: p.license && p.license.id,
    gallery, url: `https://modrinth.com/${p.project_type || 'mod'}/${p.slug}`,
  };
}

const norm = (s) => String(s).toLowerCase().replace(/[^a-z0-9]/g, '');
function packFiles(version, kind) {
  try {
    const known = new Set(Object.values(readDb(version)).map((m) => m.file));
    return fs.readdirSync(dirFor(kind, version)).filter((f) => !known.has(f) && /\.(jar|zip)$/i.test(f));
  } catch {
    return [];
  }
}

async function bestVersion(projectId, version, kind = 'mod') {
  const t = target(version, kind);
  const loaders = JSON.stringify(t.loaders);
  const q = new URLSearchParams({ loaders, game_versions: JSON.stringify([t.mc]) });
  let versions = await api(`/project/${projectId}/version?${q}`);
  // shaders rarely depend on the exact game version, so fall back to their newest build
  if (!versions.length && kind === 'shader') versions = await api(`/project/${projectId}/version?${new URLSearchParams({ loaders })}`);
  return versions.find((v) => v.version_type === 'release') || versions[0] || null;
}

/**
 * Installs a project and its required dependencies.
 * @param {object} opts { managedBy: 'user' | 'boost', kind: 'mod' | 'resourcepack' | 'shader' }
 */
async function install(idOrSlug, version, opts = {}, seen = new Set()) {
  if (require('./curseforge').isCf(idOrSlug)) return require('./curseforge').install(idOrSlug, version, { ...opts, fileId: opts.versionId }, seen);
  if (seen.has(idOrSlug)) return;
  seen.add(idOrSlug);
  const kind = opts.kind || 'mod';
  // a version you picked by hand is kept when another mod pulls this one in again
  const pinned = !opts.versionId && readDb(version)[idOrSlug];
  if (pinned && pinned.pinned && fs.existsSync(path.join(dirFor(kindOf(pinned), version), pinned.file))) return;
  // 2.22.8: one exact version (picked in the version list, or by the mod doctor) instead of the newest
  let v = opts.versionId ? await api(`/version/${encodeURIComponent(opts.versionId)}`) : await bestVersion(idOrSlug, version, kind);
  // 2.30.1: a build that needs one exact version of a mod that is already here in another version (Nvidium needs one
  // exact Sodium): an older build that fits the installed one is taken instead. FPS Boost leaves the mod out when none fits.
  if (v && !opts.versionId && !opts.dependency && kind === 'mod') {
    const have = readDb(version);
    const clash = (x) => (x.dependencies || []).some((d) => d.dependency_type === 'required' && d.version_id && d.project_id
      && have[d.project_id] && have[d.project_id].versionId && have[d.project_id].versionId !== d.version_id);
    if (clash(v)) {
      const t = target(version, kind);
      const q = new URLSearchParams({ loaders: JSON.stringify(t.loaders), game_versions: JSON.stringify([t.mc]) });
      const fit = (await api(`/project/${v.project_id}/version?${q}`)).filter((x) => !clash(x));
      const pick = fit.find((x) => x.version_type === 'release') || fit[0];
      if (pick) v = pick;
      else if (opts.managedBy === 'boost') throw new Error(`No build of this mod fits the installed version of a mod it needs.`);
    }
  }
  if (v && opts.versionId && kind === 'mod') {
    const t = target(version, kind);
    if (!v.loaders.some((l) => t.loaders.includes(l))) throw new Error(`Version ${v.version_number} is not made for ${t.loaders[0]}.`);
  }
  if (!v) {
    const p = packs.profile(version), name = { fabric: 'Fabric', quilt: 'Quilt', forge: 'Forge', neoforge: 'NeoForge' }[p.loader] || p.loader;
    throw new Error(kind === 'mod' ? `No ${name} build for Minecraft ${p.mc}.` : `Not available for Minecraft ${p.mc}.`);
  }
  const projectId = v.project_id;
  seen.add(projectId);
  const db = readDb(version);
  const file = v.files.find((f) => f.primary) || v.files[0];
  const dir = dirFor(kind, version);

  const existing = db[projectId];
  const dest = path.join(dir, file.filename);
  let meta = existing;
  if (!meta || !meta.title || !meta.slug) {
    const project = await api(`/project/${projectId}`);
    const shot = (project.gallery || []).find((g) => g.featured) || (project.gallery || [])[0];
    meta = { slug: project.slug, title: project.title, icon: project.icon_url, description: project.description, gallery: shot ? shot.url : null };
  }
  // the same mod from CurseForge: good enough as a dependency, otherwise this one takes its place
  const twin = existing ? null : twinId(version, projectId, meta.slug, meta.title, kind);
  if (twin && opts.dependency) return;
  if (!existing || existing.file !== file.filename || !fs.existsSync(dest)) {
    await download(file.url, dest);
    if (existing && existing.file !== file.filename) fs.rmSync(path.join(dir, existing.file), { force: true });
  }
  // the file this one replaces when it was not tracked yet (added by hand, or part of a modpack)
  if (opts.replaceFile && opts.replaceFile !== file.filename && !/[\\/]/.test(opts.replaceFile)) fs.rmSync(path.join(dir, opts.replaceFile), { force: true });

  if (twin) dropTwin(twin, version, file.filename);
  const fresh = readDb(version);
  fresh[projectId] = {
    ...meta,
    kind,
    file: file.filename,
    versionNumber: v.version_number,
    versionId: v.id,
    managedBy: existing?.managedBy === 'user' ? 'user' : opts.managedBy || 'user',
    dependency: opts.dependency && !existing ? true : existing?.dependency || false,
    // a version picked by hand stays as it is
    ...(opts.versionId && opts.pinned ? { pinned: true } : {}),
  };
  if (opts.versionId && !opts.pinned) delete fresh[projectId].pinned;
  writeDb(version, fresh);

  if (kind === 'mod') {
    for (const dep of v.dependencies || []) {
      if (dep.dependency_type !== 'required') continue;
      let pid = dep.project_id;
      // some dependencies name only a version: its project is the one to install (in this game version's build)
      if (!pid && dep.version_id) { try { pid = (await api(`/version/${dep.version_id}`)).project_id; } catch {} }
      if (!pid) continue;
      try {
        await install(pid, version, { managedBy: opts.managedBy, dependency: true }, seen);
      } catch (e) {
        if (!opts.dependency) throw new Error(`${meta.title || 'This mod'} needs another mod that has no build for this version: ${e.message}`);
      }
    }
  }
  await activate(version, kind, file.filename, seen);
}

/** Switches a newly installed resource pack or shader on. */
async function activate(version, kind, filename, seen = new Set()) {
  if (kind === 'resourcepack') enableResourcePack(version, filename);
  if (kind === 'shader') {
    // shaders need Iris; then make the new shader the active one
    if (!readDb(version)[IRIS]) await install(IRIS, version, { dependency: true }, seen);
    setShader(version, filename);
  }
}

function remove(projectId, version) {
  // a modpack's own file ("file:<kind>:<name>", see installed)
  const own = /^file:(\w+):(.+)$/.exec(projectId);
  if (own && KINDS[own[1]] && !own[2].includes('/') && !own[2].includes('\\')) {
    fs.rmSync(path.join(dirFor(own[1], version), own[2]), { force: true });
    if (own[1] === 'resourcepack') disableResourcePack(version, own[2]);
    if (own[1] === 'shader' && currentShader(version) === own[2]) setShader(version, null);
    return;
  }
  const db = readDb(version);
  const m = db[projectId];
  if (m) {
    const kind = kindOf(m);
    fs.rmSync(path.join(dirFor(kind, version), m.file), { force: true });
    if (kind === 'resourcepack') disableResourcePack(version, m.file);
    if (kind === 'shader') {
      // switch to another installed shader, or turn shaders off
      const next = Object.entries(db).find(([id, x]) => id !== projectId && kindOf(x) === 'shader');
      if (currentShader(version) === m.file) setShader(version, next ? next[1].file : null);
    }
  }
  delete db[projectId];
  writeDb(version, db);
}

function installed(version, kind) {
  const db = readDb(version);
  const list = Object.entries(db)
    .filter(([, m]) => (!kind || kindOf(m) === kind) && fs.existsSync(path.join(dirFor(kindOf(m), version), m.file)))
    .map(([id, m]) => ({ id, ...m, kind: kindOf(m), active: kindOf(m) === 'shader' && currentShader(version) === m.file }));
  // a modpack also brings files of its own (from the .mrpack / CurseForge import): list those by file name
  if (String(version).startsWith('pack:')) {
    const known = new Set(Object.values(db).map((m) => m.file));
    for (const k of kind ? [kind] : Object.keys(KINDS)) {
      let files = [];
      try { files = fs.readdirSync(dirFor(k, version)); } catch {}
      for (const f of files) {
        if (known.has(f) || !/\.(jar|zip)$/i.test(f) || (k === 'mod' && !f.endsWith('.jar'))) continue;
        const title = f.replace(/\.(jar|zip)$/i, '').replace(/[-_+]/g, ' ');
        list.push({ id: `file:${k}:${f}`, kind: k, file: f, title, description: 'Part of the modpack', fromPack: true, active: k === 'shader' && currentShader(version) === f });
      }
    }
  } else if (!kind || kind === 'mod') {
    // 2.21: mods dropped into the folder by hand show up too (by their own name), so they can be found and removed
    const known = new Set(Object.values(db).map((m) => m.file));
    let files = [];
    try { files = fs.readdirSync(dirFor('mod', version)); } catch {}
    for (const f of files) {
      if (known.has(f) || !/\.jar$/i.test(f) || /^slimeclient/i.test(f)) continue;
      let title = f.replace(/\.jar$/i, '').replace(/[-_+]/g, ' ');
      try { title = require('./moddoctor').readJar(path.join(dirFor('mod', version), f)).name || title; } catch {}
      list.push({ id: `file:mod:${f}`, kind: 'mod', file: f, title, description: `Added by hand · ${f}`, manual: true });
    }
  }
  for (const m of list) if (m.kind === 'mod' && m.file) m.side = jarSide(path.join(dirFor('mod', version), m.file));
  return list;
}

/**
 * 2.39.4: the side of every installed mod – Modrinth's client_side / server_side (by project id, or by the file's hash
 * for hand-added / modpack / CurseForge files), else what the jar says. { [installed id]: 'client' | 'server' | 'both' }.
 */
const PROJECT_SIDE = new Map(), HASH_PROJECT = new Map();
async function sides(version) {
  const list = installed(version, 'mod').filter((m) => m.file);
  const dir = dirFor('mod', version);
  const chunk = (arr, n) => (arr.length ? [arr.slice(0, n), ...chunk(arr.slice(n), n)] : []);
  const pid = {};
  const toHash = [];
  for (const m of list) {
    if (!/^(file|cf):/.test(m.id)) pid[m.id] = m.id;
    else {
      try {
        const st = fs.statSync(path.join(dir, m.file)), key = `${m.file}|${st.size}|${st.mtimeMs}`;
        if (HASH_PROJECT.has(key)) pid[m.id] = HASH_PROJECT.get(key);
        else toHash.push({ m, key, hash: sha1(path.join(dir, m.file)) });
      } catch {}
    }
  }
  for (const part of chunk(toHash, 200)) {
    let found = {};
    try { found = await post('/version_files', { hashes: part.map((x) => x.hash), algorithm: 'sha1' }); } catch {}
    for (const x of part) {
      const v = found[x.hash];
      HASH_PROJECT.set(x.key, v ? v.project_id : null);
      if (v) pid[x.m.id] = v.project_id;
    }
  }
  const ask = [...new Set(Object.values(pid).filter((p) => p && !PROJECT_SIDE.has(p)))];
  for (const part of chunk(ask, 100)) {
    try { for (const p of await api(`/projects?ids=${encodeURIComponent(JSON.stringify(part))}`)) PROJECT_SIDE.set(p.id, sideOf(p.client_side, p.server_side)); } catch {}
  }
  const out = {};
  for (const m of list) {
    const s = (pid[m.id] && PROJECT_SIDE.get(pid[m.id])) || m.side;
    if (s) out[m.id] = s;
  }
  return out;
}

// ---------------------------------------------------------------- resource pack + shader activation
// options.txt: resourcePacks:["vanilla","file/Pack.zip"] – later entries are applied on top.
let optionsInit = () => {};
const setOptionsInit = (fn) => { optionsInit = fn; };

function editOptions(version, key, edit) {
  optionsInit(version);
  const file = path.join(paths.instance(version), 'options.txt');
  let lines = [];
  try { lines = fs.readFileSync(file, 'utf8').split(/\r?\n/); } catch {}
  const i = lines.findIndex((l) => l.startsWith(key + ':'));
  let list = [];
  try { if (i >= 0) list = JSON.parse(lines[i].slice(key.length + 1)); } catch {}
  const next = edit(Array.isArray(list) ? list : []);
  const line = `${key}:${JSON.stringify(next)}`;
  if (i >= 0) lines[i] = line;
  else lines.splice(lines.length && lines[lines.length - 1] === '' ? lines.length - 1 : lines.length, 0, line);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, lines.join('\n'));
}

function enableResourcePack(version, filename) {
  const id = `file/${filename}`;
  editOptions(version, 'resourcePacks', (l) => [...(l.includes('vanilla') ? [] : ['vanilla']), ...l.filter((x) => x !== id), id]);
}

function disableResourcePack(version, filename) {
  const id = `file/${filename}`;
  editOptions(version, 'resourcePacks', (l) => l.filter((x) => x !== id));
  editOptions(version, 'incompatibleResourcePacks', (l) => l.filter((x) => x !== id));
}

const irisFile = (v) => path.join(paths.instance(v), 'config', 'iris.properties');

function currentShader(version) {
  try {
    const txt = fs.readFileSync(irisFile(version), 'utf8');
    if (/^enableShaders=false/m.test(txt)) return null;
    const m = txt.match(/^shaderPack=(.*)$/m);
    return m ? m[1].trim() : null;
  } catch {
    return null;
  }
}

/** Makes {@code filename} the active Iris shader pack (null turns shaders off). */
function setShader(version, filename) {
  const file = irisFile(version);
  let txt = '';
  try { txt = fs.readFileSync(file, 'utf8'); } catch {}
  const set = (k, val) => {
    const re = new RegExp(`^${k}=.*$`, 'm');
    txt = re.test(txt) ? txt.replace(re, `${k}=${val}`) : `${txt}${txt && !txt.endsWith('\n') ? '\n' : ''}${k}=${val}\n`;
  };
  if (filename) set('shaderPack', filename);
  set('enableShaders', filename ? 'true' : 'false');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, txt);
}

/** Turns shaders on with the given installed shader (or off with null). */
function useShader(projectId, version) {
  const m = projectId && readDb(version)[projectId];
  setShader(version, m ? m.file : null);
}

// ---------------------------------------------------------------- versions (2.22.8)
const sha1 = (file) => require('crypto').createHash('sha1').update(fs.readFileSync(file)).digest('hex');

/** Which Modrinth project and version a file in the instance is (by its hash), or null. */
async function identify(version, kind, file) {
  if (!file || /[\\/]/.test(file)) return null;
  const f = path.join(dirFor(kind, version), file);
  if (!fs.existsSync(f)) return null;
  try { return await api(`/version_file/${sha1(f)}?algorithm=sha1`); } catch { return null; }
}

/**
 * Every version of an installed project that fits this instance (its loader, and its Minecraft version unless `all`):
 * { projectId, title, file, current, versions: [{ id, number, name, type, date, mc, file, current }] }.
 * `id` is a Modrinth project id or a "file:<kind>:<name>" entry (looked up by its hash).
 */
async function versions(id, version, kind = 'mod', all = false) {
  if (require('./curseforge').isCf(id)) return require('./curseforge').versions(id, version, all);
  const db = readDb(version);
  let projectId = id, file = null, currentId = null;
  const own = /^file:(\w+):(.+)$/.exec(id);
  if (own) {
    kind = own[1]; file = own[2];
    const v = await identify(version, kind, file);
    if (!v) throw new Error('This file is not on Modrinth, so Slime Client cannot change its version.');
    projectId = v.project_id; currentId = v.id;
  } else {
    const m = db[id];
    if (!m) throw new Error('That is not installed.');
    kind = kindOf(m); file = m.file; currentId = m.versionId || null;
    if (!currentId) { const v = await identify(version, kind, m.file); if (v) currentId = v.id; }
  }
  const t = target(version, kind);
  const q = new URLSearchParams({ loaders: JSON.stringify(t.loaders), ...(all ? {} : { game_versions: JSON.stringify([t.mc]) }) });
  const list = await api(`/project/${projectId}/version?${q}`);
  let title = db[projectId] && db[projectId].title;
  if (!title) { try { title = (await api(`/project/${projectId}`)).title; } catch {} }
  return {
    projectId, title: title || id, file, kind, mc: t.mc,
    current: currentId,
    versions: list.map((v) => ({
      id: v.id, number: v.version_number, name: v.name, type: v.version_type, date: v.date_published,
      mc: v.game_versions, fits: v.game_versions.includes(t.mc),
      file: ((v.files.find((f) => f.primary) || v.files[0]) || {}).filename, current: v.id === currentId,
    })),
  };
}

/** Switches an installed project (or a file added by hand) to one exact version. */
async function setVersion(id, version, versionId) {
  const info = await versions(id, version);
  const newest = info.versions.find((v) => v.fits && v.type === 'release') || info.versions[0];
  await install(info.projectId, version, { kind: info.kind, versionId, pinned: !newest || newest.id !== versionId, replaceFile: info.file });
  return { title: info.title, number: (info.versions.find((v) => v.id === versionId) || {}).number };
}

// ---------------------------------------------------------------- updates (2.28)
async function post(url, body) {
  const res = await fetch(API + url, { method: 'POST', headers: { ...HEADERS, 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
  if (!res.ok) throw new Error(`Modrinth request failed (${res.status})`);
  return res.json();
}

/**
 * Newer builds for everything of this kind in an instance (mods you installed, and a modpack's own files), found by
 * the files' hashes: [{ id, title, file, from, to, versionId, projectId, type }]. Versions picked by hand stay as they are;
 * a beta only replaces a beta.
 */
async function updates(version, kind = 'mod') {
  const dir = dirFor(kind, version), db = readDb(version);
  const pinned = new Set(Object.values(db).filter((m) => m.pinned && kindOf(m) === kind).map((m) => m.file));
  const list = installed(version, kind).filter((m) => !pinned.has(m.file) && !/^slimeclient/i.test(m.file));
  const byHash = {};
  for (const m of list) { try { byHash[sha1(path.join(dir, m.file))] = m; } catch {} }
  const hashes = Object.keys(byHash);
  if (!hashes.length) return [];
  const t = target(version, kind);
  const [current, latest] = await Promise.all([
    post('/version_files', { hashes, algorithm: 'sha1' }),
    post('/version_files/update', { hashes, algorithm: 'sha1', loaders: t.loaders, ...(kind === 'shader' ? {} : { game_versions: [t.mc] }) }),
  ]);
  const out = [];
  for (const h of hashes) {
    const cur = current[h], next = latest[h], m = byHash[h];
    if (!cur || !next || next.id === cur.id || next.project_id !== cur.project_id) continue;
    if (new Date(next.date_published) <= new Date(cur.date_published)) continue;
    if (cur.version_type === 'release' && next.version_type !== 'release') continue;
    out.push({ id: m.id, title: m.title || cur.name, file: m.file, from: cur.version_number, to: next.version_number, versionId: next.id, projectId: cur.project_id, type: next.version_type, kind });
  }
  return out.sort((a, b) => String(a.title).localeCompare(String(b.title)));
}

/** Installs the newer builds `updates` found (all, or the ones in `only`): { done: [titles], failed: [{ title, error }] }. */
async function applyUpdates(version, list, progress = () => {}) {
  const done = [], failed = [];
  for (let i = 0; i < list.length; i++) {
    const u = list[i];
    progress({ stage: `Updating ${u.title}`, percent: Math.round((i / list.length) * 100) });
    try {
      if (/[\\/]/.test(u.file || '')) throw new Error('Bad file name.');
      await install(u.projectId, version, { kind: u.kind || 'mod', versionId: u.versionId, replaceFile: u.file });
      done.push(u.title);
    } catch (e) { failed.push({ title: u.title, error: e.message }); }
  }
  progress({ stage: 'Done', percent: 100 });
  return { done, failed };
}

/**
 * 2.38.1: after a modpack changed its Minecraft version, every mod is brought along:
 *  - Modrinth has a build for the new version → that build replaces the old file ("updated"),
 *  - the file already is that build → kept ("fits"),
 *  - Modrinth knows the mod but has nothing for the new version → moved to mods-disabled ("disabled"),
 *  - Modrinth does not know the file → its own fabric.mod.json decides; no answer there → kept ("unknown").
 * Mods this put aside earlier (mods-disabled) come back when a build for the new version exists ("restored").
 * Returns { mc, updated: [{title, from, to}], fits, disabled, restored, unknown: [titles], failed: [{title, error}] }.
 */
async function switchMods(key, progress = () => {}) {
  const doctor = require('./moddoctor');
  const t = target(key, 'mod');
  const dir = dirFor('mod', key), offDir = path.join(paths.instance(key), 'mods-disabled');
  const out = { mc: t.mc, updated: [], fits: [], disabled: [], restored: [], unknown: [], failed: [] };
  const jars = (d) => { try { return fs.readdirSync(d).filter((f) => /\.jar$/i.test(f) && !/^slimeclient/i.test(f)); } catch { return []; } };
  const files = [...jars(dir).map((f) => ({ f, off: false })), ...jars(offDir).map((f) => ({ f, off: true }))];
  if (!files.length) return out;
  progress({ stage: 'Looking up your mods', percent: 2 });
  const byHash = {};
  for (const x of files) { try { byHash[sha1(path.join(x.off ? offDir : dir, x.f))] = x; } catch {} }
  const hashes = Object.keys(byHash);
  const chunk = (arr, n) => arr.length ? [arr.slice(0, n), ...chunk(arr.slice(n), n)] : [];
  const current = {}, next = {};
  for (const part of chunk(hashes, 200)) {
    const [c, n] = await Promise.all([
      post('/version_files', { hashes: part, algorithm: 'sha1' }).catch(() => ({})),
      post('/version_files/update', { hashes: part, algorithm: 'sha1', loaders: t.loaders, game_versions: [t.mc] }).catch(() => ({})),
    ]);
    Object.assign(current, c); Object.assign(next, n);
  }
  // the mod's real name: Modrinth's project title, else the name inside the jar, else the file name
  const titles = {};
  const pids = [...new Set(Object.values(current).map((c) => c && c.project_id).filter(Boolean))];
  for (const part of chunk(pids, 100)) {
    try { for (const pr of await api(`/projects?ids=${encodeURIComponent(JSON.stringify(part))}`)) titles[pr.id] = pr.title; } catch {}
  }
  const titleOf = (x, cur) => {
    if (cur && titles[cur.project_id]) return titles[cur.project_id];
    try { const n = doctor.readJar(path.join(x.off ? offDir : dir, x.f)).name; if (n) return n; } catch {}
    return x.f.replace(/\.jar$/i, '');
  };
  let i = 0;
  for (const h of hashes) {
    const x = byHash[h], cur = current[h], nx = next[h];
    const title = titleOf(x, cur);
    progress({ stage: `Checking ${title}`, percent: 5 + Math.round((i++ / hashes.length) * 90) });
    try {
      if (x.off) {
        // only the ones that have a build now come back; the rest stay put aside
        if (!nx) continue;
        await install(nx.project_id, key, { kind: 'mod', versionId: nx.id, dependency: true });
        try { fs.unlinkSync(path.join(offDir, x.f)); } catch {}
        out.restored.push(title);
        continue;
      }
      if (cur && nx && nx.id === cur.id) { out.fits.push(title); continue; }
      if (cur && nx) {
        await install(nx.project_id, key, { kind: 'mod', versionId: nx.id, replaceFile: x.f });
        out.updated.push({ title, from: cur.version_number, to: nx.version_number });
        continue;
      }
      // not on Modrinth for the new version: does the jar itself say which Minecraft it is for?
      const spec = (() => { try { return doctor.readJar(path.join(dir, x.f)).mcSpec; } catch { return null; } })();
      const fits = spec == null ? null : doctor.fitsRange(t.mc, spec);
      if (cur || fits === false) {
        doctor.disableMod(key, x.f);
        out.disabled.push(title);
      } else out[fits ? 'fits' : 'unknown'].push(title);
    } catch (e) { out.failed.push({ title, error: e.message }); }
  }
  // disableMod edits the list itself; read it again before saving ours
  const fresh = readDb(key);
  for (const id of Object.keys(fresh)) if (!fs.existsSync(path.join(dir, fresh[id].file)) && kindOf(fresh[id]) === 'mod') delete fresh[id];
  writeDb(key, fresh);
  progress({ stage: 'Done', percent: 100 });
  return out;
}

module.exports = { sides, switchMods, search, projects, details, install, remove, installed, readDb, writeDb, bestVersion, modsDir, useShader, setOptionsInit, api, target, dirFor, activate, twinId, dropTwin, versions, setVersion, identify, updates, applyUpdates };
