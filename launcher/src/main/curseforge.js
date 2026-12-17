// 2.27: CurseForge next to Modrinth on the Mods page – search, details, install (with required dependencies) and
// version changes for mods, resource packs and shaders. Installed files are tracked in the same slime-mods.json as
// Modrinth's, under the id "cf:<project id>".
// CurseForge's own API needs a key; curse.tools mirrors it. Some authors only allow downloads on curseforge.com
// (allowModDistribution: false): for those the page is opened and the finished download is picked up (waitFor).
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const API = 'https://api.curse.tools/v1';
const HEADERS = { 'User-Agent': 'SlimeClient/1.3 (launcher)', Accept: 'application/json' };
const CLASS = { mod: 6, resourcepack: 12, shader: 6552 };
const KIND_OF_CLASS = { 6: 'mod', 12: 'resourcepack', 6552: 'shader' };
const LOADER = { forge: 1, fabric: 4, quilt: 5, neoforge: 6 };
const LOADER_NAME = { 1: 'forge', 4: 'fabric', 5: 'quilt', 6: 'neoforge' };
const SORT = { downloads: 6, follows: 2, newest: 11, updated: 3 };
const RELEASE = { 1: 'release', 2: 'beta', 3: 'alpha' };
const PAGE = 24, MAX = 10000; // CurseForge answers the first 10,000 results of a search
const isCf = (id) => /^cf:\d+$/.test(String(id));
const num = (id) => Number(String(id).replace(/^cf:/, ''));
const norm = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9]/g, '');

async function api(url) {
  const res = await fetch(API + url, { headers: HEADERS, signal: AbortSignal.timeout(20000) });
  if (!res.ok) throw new Error(`CurseForge request failed (${res.status})`);
  return res.json();
}

const isVersion = (v) => /^\d+\.\d+(\.\d+)?$/.test(v);

/** Whether one of a project's newest files is for this target (its Minecraft version and, for mods, its loader). */
function fits(m, t, kind) {
  return (m.latestFilesIndexes || []).some((f) => f.gameVersion === t.mc && (kind !== 'mod' || !f.modLoader || t.loaders.includes(LOADER_NAME[f.modLoader])));
}

/** 'client' | 'server' | 'both' from the environment tags on the mod's latest files, or null when it has none. */
function cfSide(m) {
  const tags = new Set((m.latestFiles || []).flatMap((f) => f.gameVersions || []));
  const c = tags.has('Client'), sv = tags.has('Server');
  return c && sv ? 'both' : c ? 'client' : sv ? 'server' : null;
}

/** A search result, in the shape of the Modrinth ones. */
function view(m, t, kind) {
  const shot = (m.screenshots || [])[0];
  const idx = m.latestFilesIndexes || [];
  return {
    id: `cf:${m.id}`, source: 'curseforge', slug: m.slug, title: m.name, author: (m.authors && m.authors[0] && m.authors[0].name) || '',
    description: m.summary, icon: (m.logo && (m.logo.thumbnailUrl || m.logo.url)) || null, gallery: shot ? shot.thumbnailUrl || shot.url : null,
    downloads: m.downloadCount, follows: m.thumbsUpCount || 0, categories: (m.categories || []).map((c) => c.slug),
    gameVersions: [...new Set(idx.map((f) => f.gameVersion).filter(isVersion))],
    loaders: [...new Set(idx.map((f) => LOADER_NAME[f.modLoader]).filter(Boolean))],
    fits: fits(m, t, kind),
    // 2.39.4: CurseForge tags newer files with "Client" / "Server"
    side: kind === 'mod' ? cfSide(m) : null,
    // the author only allows downloads on curseforge.com
    manual: m.allowModDistribution === false,
  };
}

async function search({ query = '', target: t, sort = 'relevance', offset = 0, kind = 'mod', all = false, limit = PAGE }) {
  if (offset + limit > MAX) return { total: MAX, hits: [] };
  const q = new URLSearchParams({
    gameId: '432', classId: String(CLASS[kind]), searchFilter: query, pageSize: String(limit), index: String(offset),
    sortField: String(SORT[sort] || (query ? 1 : 2)), sortOrder: 'desc',
  });
  if (!all) {
    q.set('gameVersion', t.mc);
    if (kind === 'mod') {
      const ids = t.loaders.map((l) => LOADER[l]).filter(Boolean);
      if (ids.length === 1) q.set('modLoaderType', String(ids[0]));
      else if (ids.length) q.set('modLoaderTypes', `[${ids.join(',')}]`);
    }
  }
  const data = await api(`/mods/search?${q}`);
  const hits = (data.data || []).filter((m) => m.isAvailable !== false).map((m) => ({ ...view(m, t, kind), ...(all ? {} : { fits: true }) }));
  return { total: Math.min((data.pagination && data.pagination.totalCount) || 0, MAX), hits, count: (data.data || []).length };
}

/** The project with exactly this address (curseforge.com/minecraft/mc-mods/<slug>) or number, or null. */
async function exact(slugOrId, t, kind) {
  try {
    const m = /^\d+$/.test(slugOrId)
      ? (await api(`/mods/${slugOrId}`)).data
      : ((await api(`/mods/search?${new URLSearchParams({ gameId: '432', classId: String(CLASS[kind]), slug: slugOrId })}`)).data || [])[0];
    return m && m.gameId === 432 && m.classId === CLASS[kind] ? view(m, t, kind) : null;
  } catch { return null; }
}

const project = async (id) => (await api(`/mods/${num(id)}`)).data;

/** Everything the details window shows (same shape as modrinth.details). */
async function details(id) {
  const [m, d] = await Promise.all([project(id), api(`/mods/${num(id)}/description`).catch(() => ({ data: '' }))]);
  const idx = m.latestFilesIndexes || [];
  const kind = KIND_OF_CLASS[m.classId] || 'mod';
  // CurseForge links go through its own /linkout page: put the real address back
  const body = String(d.data || '').replace(/href="[^"]*\/linkout\?remoteUrl=([^"]+)"/g, (all, u) => {
    try { return `href="${decodeURIComponent(decodeURIComponent(u)).replace(/"/g, '%22')}"`; } catch { return all; }
  });
  return {
    id: `cf:${m.id}`, source: 'curseforge', slug: m.slug, title: m.name, description: m.summary, body, html: true,
    icon: m.logo && (m.logo.thumbnailUrl || m.logo.url), type: kind, downloads: m.downloadCount, follows: m.thumbsUpCount || 0,
    categories: (m.categories || []).map((c) => c.slug), loaders: [...new Set(idx.map((f) => LOADER_NAME[f.modLoader]).filter(Boolean))],
    gameVersions: [...new Set(idx.map((f) => f.gameVersion).filter(isVersion))].sort((a, b) => a.localeCompare(b, undefined, { numeric: true })),
    updated: m.dateReleased, license: null,
    gallery: (m.screenshots || []).map((s) => ({ url: s.thumbnailUrl || s.url, raw: s.url, title: s.title || '', description: s.description || '' })),
    url: (m.links && m.links.websiteUrl) || `https://www.curseforge.com/projects/${m.id}`,
  };
}

/** A project's files for this instance, newest first (all: for any Minecraft version, still this loader). */
async function files(id, t, kind, all = false, deep = false) {
  const out = [];
  const loaders = kind === 'mod' ? t.loaders : [null];
  for (const l of loaders) {
    const q = new URLSearchParams({ pageSize: '50' });
    if (!all) q.set('gameVersion', t.mc);
    if (l) q.set('modLoaderType', String(LOADER[l]));
    for (let index = 0; index < 200; index += 50) {
      q.set('index', String(index));
      const r = await api(`/mods/${num(id)}/files?${q}`);
      for (const f of r.data || []) if (f.isAvailable !== false && !f.isServerPack && !out.some((x) => x.id === f.id)) out.push(f);
      // a newest release is usually on the first page; the version list wants the older ones too
      if (index + 50 >= ((r.pagination && r.pagination.totalCount) || 0) || (!deep && out.some((f) => f.releaseType === 1))) break;
    }
  }
  return out.sort((a, b) => new Date(b.fileDate) - new Date(a.fileDate));
}

async function bestFile(id, t, kind) {
  let list = await files(id, t, kind);
  // resource packs and shaders rarely depend on the exact game version, so fall back to their newest file
  if (!list.length && kind !== 'mod') list = await files(id, t, kind, true);
  return list.find((f) => f.releaseType === 1) || list[0] || null;
}

const sha1Of = (f) => { const h = (f.hashes || []).find((x) => x.algo === 1); return h ? String(h.value).toLowerCase() : null; };

/** The safe name of a CurseForge file inside its folder. */
function fileName(f) {
  const n = path.basename(String(f.fileName || '').replace(/\\/g, '/'));
  if (!/\.(jar|zip)$/i.test(n)) throw new Error('That file is not a mod, resource pack or shader.');
  return n;
}

function check(buf, f) {
  const want = sha1Of(f);
  if (want && crypto.createHash('sha1').update(buf).digest('hex') !== want) throw new Error('The downloaded file is damaged – please try again.');
  return buf;
}

async function download(f, dest) {
  const res = await fetch(f.downloadUrl, { headers: { 'User-Agent': HEADERS['User-Agent'] } });
  if (!res.ok) throw new Error(`Download failed (${res.status})`);
  const buf = check(Buffer.from(await res.arrayBuffer()), f);
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  fs.writeFileSync(dest + '.part', buf);
  fs.renameSync(dest + '.part', dest);
}

/** Whether the instance already has this project (from either site, or as a jar of its own). */
function has(m, version, kind) {
  const modrinth = require('./modrinth');
  const db = modrinth.readDb(version);
  const names = [norm(m.slug), norm(m.name)];
  if (db[`cf:${m.id}`]) return true;
  if (Object.values(db).some((x) => (x.kind || 'mod') === kind && (names.includes(norm(x.slug)) || names.includes(norm(x.title))))) return true;
  if (kind !== 'mod') return false;
  try { return require('./moddoctor').scan(version).some((j) => [j.name, j.id, ...(j.ids || [])].some((x) => names.includes(norm(x)))); } catch { return false; }
}

/** Puts a project into slime-mods.json and switches it on (resource packs, shaders), then installs what it needs. */
async function track(m, f, version, kind, opts, seen) {
  const modrinth = require('./modrinth');
  const id = `cf:${m.id}`, twin = modrinth.twinId(version, id, m.slug, m.name, kind);
  if (twin) modrinth.dropTwin(twin, version, fileName(f));
  const db = modrinth.readDb(version), existing = db[id];
  const shot = (m.screenshots || [])[0];
  db[id] = {
    slug: m.slug, title: m.name, icon: m.logo && (m.logo.thumbnailUrl || m.logo.url), description: m.summary, gallery: shot ? shot.thumbnailUrl : null,
    source: 'curseforge', kind, file: fileName(f), versionNumber: f.displayName || f.fileName, versionId: String(f.id),
    managedBy: 'user', dependency: opts.dependency && !existing ? true : (existing && existing.dependency) || false,
    ...(opts.pinned ? { pinned: true } : {}),
  };
  modrinth.writeDb(version, db);
  if (kind === 'mod') {
    for (const d of f.dependencies || []) {
      if (d.relationType !== 3) continue; // 3 = required
      try {
        await install(`cf:${d.modId}`, version, { kind: 'mod', dependency: true }, seen);
      } catch (e) {
        if (!opts.dependency) throw new Error(`${m.name} is installed, but it also needs another mod: ${e.message}`);
      }
    }
  }
  await modrinth.activate(version, kind, fileName(f));
}

/** Installs a project and its required dependencies (opts: kind, dependency, fileId, pinned, replaceFile). */
async function install(id, version, opts = {}, seen = new Set()) {
  const modrinth = require('./modrinth');
  if (seen.has(id)) return;
  seen.add(id);
  const kind = opts.kind || 'mod', t = modrinth.target(version, kind);
  const m = await project(id);
  if (opts.dependency && has(m, version, kind)) return;
  // a dependency that is also on Modrinth under the same name comes from there
  if (opts.dependency && m.allowModDistribution === false) {
    let p = null;
    try { p = await modrinth.api(`/project/${encodeURIComponent(m.slug)}`); } catch {}
    if (p && p.project_type === 'mod' && norm(p.title) === norm(m.name)) return modrinth.install(p.id, version, { managedBy: 'user', dependency: true });
  }
  const f = opts.fileId ? (await api(`/mods/${num(id)}/files/${Number(opts.fileId)}`)).data : await bestFile(id, t, kind);
  // the same mod from Modrinth: good enough as a dependency or when Slime Client manages it, otherwise this one takes its place
  const twin = modrinth.twinId(version, id, m.slug, m.name, kind);
  if (twin && (opts.dependency || modrinth.readDb(version)[twin].managedBy === 'boost')) return;
  if (!f) throw new Error(`${m.name} has no ${kind === 'mod' ? `${t.loaders[0]} ` : ''}file for Minecraft ${t.mc}.`);
  if (!f.downloadUrl || m.allowModDistribution === false) throw new Error(`${m.name} can only be downloaded on curseforge.com (its author decided that) – search for it here and click Get.`);
  const dir = modrinth.dirFor(kind, version), name = fileName(f), dest = path.join(dir, name);
  const existing = modrinth.readDb(version)[id];
  if (!existing || existing.file !== name || !fs.existsSync(dest)) await download(f, dest);
  if (existing && existing.file !== name) fs.rmSync(path.join(dir, existing.file), { force: true });
  if (opts.replaceFile && opts.replaceFile !== name && !/[\\/]/.test(opts.replaceFile)) fs.rmSync(path.join(dir, opts.replaceFile), { force: true });
  await track(m, f, version, kind, opts, seen);
}

/**
 * A project its author only offers on curseforge.com: where to download it. The launcher opens that page, and
 * waitFor() picks the file up from the Downloads folder when it is there (checked by its SHA-1).
 */
async function manualInfo(id, version, kind = 'mod', fileId) {
  const t = require('./modrinth').target(version, kind);
  const m = await project(id);
  const f = fileId ? (await api(`/mods/${num(id)}/files/${Number(fileId)}`)).data : await bestFile(id, t, kind);
  if (!f) throw new Error(`${m.name} has no file for Minecraft ${t.mc}.`);
  const site = (m.links && m.links.websiteUrl) || '';
  if (!/^https:\/\/www\.curseforge\.com\/minecraft\//.test(site)) throw new Error('That project has no page on curseforge.com.');
  return { mod: m, file: f, url: `${site}/download/${f.id}` };
}

const waiting = new Map();
async function waitFor(info, version, kind, folder, opts = {}, ms = 600000) {
  const key = `${version}|${info.mod.id}`, run = {};
  waiting.set(key, run);
  const want = sha1Of(info.file), name = fileName(info.file);
  const stem = name.replace(/\.(jar|zip)$/i, ''), ext = path.extname(name);
  const end = Date.now() + ms;
  while (Date.now() < end && waiting.get(key) === run) {
    let list = [];
    // "name (1).jar": the browser's name for a second download of the same file
    try { list = fs.readdirSync(folder).filter((n) => n === name || (n.startsWith(`${stem} (`) && n.endsWith(ext))); } catch {}
    for (const n of list) {
      try {
        const buf = fs.readFileSync(path.join(folder, n));
        if (want ? crypto.createHash('sha1').update(buf).digest('hex') !== want : buf.length !== info.file.fileLength) continue;
        const modrinth = require('./modrinth');
        const dir = modrinth.dirFor(kind, version), id = `cf:${info.mod.id}`, existing = modrinth.readDb(version)[id];
        fs.mkdirSync(dir, { recursive: true });
        fs.writeFileSync(path.join(dir, name), buf);
        if (existing && existing.file !== name) fs.rmSync(path.join(dir, existing.file), { force: true });
        waiting.delete(key);
        await track(info.mod, info.file, version, kind, opts, new Set([id]));
        return { title: info.mod.name };
      } catch (e) { if (!waiting.has(key)) throw e; }
    }
    await new Promise((r) => setTimeout(r, 1500));
  }
  if (waiting.get(key) === run) waiting.delete(key);
  return null;
}

/** Every file of an installed project (same shape as modrinth.versions). */
async function versions(id, version, all = false) {
  const modrinth = require('./modrinth');
  const entry = modrinth.readDb(version)[id];
  if (!entry) throw new Error('That is not installed.');
  const kind = entry.kind || 'mod', t = modrinth.target(version, kind);
  const list = await files(id, t, kind, all, true);
  return {
    projectId: id, title: entry.title, file: entry.file, kind, mc: t.mc, current: entry.versionId,
    versions: list.map((f) => {
      const mc = (f.gameVersions || []).filter(isVersion);
      return {
        id: String(f.id), number: f.displayName || f.fileName, name: f.fileName, type: RELEASE[f.releaseType] || 'release', date: f.fileDate,
        mc, fits: mc.includes(t.mc), file: f.fileName, current: String(f.id) === entry.versionId, manual: !f.downloadUrl,
      };
    }),
  };
}

module.exports = { isCf, search, exact, details, install, versions, manualInfo, waitFor, norm, PAGE };
