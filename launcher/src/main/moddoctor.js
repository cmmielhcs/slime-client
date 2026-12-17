// Mod doctor: reads the mods of an instance (Fabric, Quilt, Forge and NeoForge metadata) to
//  - install mods that other mods need and that are missing (looked up on Modrinth) before the game starts, and
//  - work out why Minecraft crashed (crash report / log) and which mod is to blame, with a fix to offer.
const fs = require('fs');
const path = require('path');
const AdmZip = require('adm-zip');
const { paths } = require('./store');

// ids that are not mods you can download: the game, Java and the loaders themselves
const BUILTIN = new Set(['minecraft', 'java', 'fabricloader', 'fabric-loader', 'quilt_loader', 'quilt_base', 'forge', 'neoforge',
  'javafml', 'lowcodefml', 'mixinextras', 'mixin', 'fml', 'mcp', 'mod_menu_badges']);
// mods that are never the one to blame (the loaders, Fabric API, Slime Client itself)
const NOT_CULPRIT = new Set(['minecraft', 'fabricloader', 'fabric-api', 'fabric', 'quilt_loader', 'forge', 'neoforge', 'slimeclient', 'java', 'mixinextras']);
// packages that belong to no mod you can remove
const LIB_PACKAGES = /^(java|javax|jdk|sun|com\.sun|net\.minecraft|com\.mojang|net\.fabricmc|org\.quiltmc|net\.minecraftforge|net\.neoforged|cpw|org\.spongepowered|org\.lwjgl|io\.netty|com\.google|org\.apache|it\.unimi|org\.slf4j|org\.objectweb|com\.llamalad7|net\.slimeclient)\./;

const modsDir = (key) => path.join(paths.instance(key), 'mods');

/** Mod info from one jar (and the jars nested in it). */
function readJar(file) {
  const out = { file: path.basename(file), ids: [], name: null, requires: [], packages: new Set(), incompatible: [] };
  let zip;
  try { zip = new AdmZip(file); } catch { return out; }
  const read = (z, name) => { const e = z.getEntry(name); return e ? z.readAsText(e) : null; };
  const parseInto = (z, top) => {
    // Fabric
    const fj = read(z, 'fabric.mod.json');
    if (fj) {
      try {
        const j = JSON.parse(fj.replace(/^﻿/, '').replace(/[\u0000-\u001F]+/g, ' '));
        if (j.id) out.ids.push(String(j.id));
        for (const p of j.provides || []) out.ids.push(String(p));
        if (top) {
          out.name = j.name || j.id;
          out.id = j.id ? String(j.id) : null;
          out.version = j.version ? String(j.version) : null;
          out.mcSpec = j.depends && j.depends.minecraft != null ? j.depends.minecraft : null;
          out.breaks = j.breaks && typeof j.breaks === 'object' ? j.breaks : {};
          out.depends = j.depends && typeof j.depends === 'object' ? j.depends : {};
          for (const id of Object.keys(j.depends || {})) out.requires.push(id);
          for (const id of Object.keys(j.breaks || {})) out.incompatible.push(id);
        }
        for (const n of j.jars || []) {
          const e = z.getEntry(n.file);
          if (e) { try { parseInto(new AdmZip(z.readFile(e)), false); } catch {} }
        }
      } catch {}
    }
    // Quilt
    const qj = read(z, 'quilt.mod.json');
    if (qj) {
      try {
        const q = JSON.parse(qj).quilt_loader || {};
        if (q.id) out.ids.push(String(q.id));
        for (const p of q.provides || []) out.ids.push(String(typeof p === 'string' ? p : p.id));
        if (top) {
          out.name = out.name || (q.metadata && q.metadata.name) || q.id;
          for (const d of q.depends || []) {
            if (typeof d === 'string') out.requires.push(d);
            else if (d && d.id && !d.optional) out.requires.push(d.id);
          }
        }
      } catch {}
    }
    // Forge / NeoForge
    const toml = read(z, 'META-INF/neoforge.mods.toml') || read(z, 'META-INF/mods.toml');
    if (toml) {
      for (const m of toml.matchAll(/\[\[mods\]\]([\s\S]*?)(?=\[\[|$)/g)) {
        const id = /modId\s*=\s*"([^"]+)"/.exec(m[1]);
        if (id) out.ids.push(id[1]);
        const dn = /displayName\s*=\s*"([^"]+)"/.exec(m[1]);
        if (top && dn && !out.name) out.name = dn[1];
      }
      if (top) {
        for (const d of toml.matchAll(/\[\[dependencies\.[^\]]+\]\]([\s\S]*?)(?=\[\[|$)/g)) {
          const id = /modId\s*=\s*"([^"]+)"/.exec(d[1]);
          const required = /mandatory\s*=\s*true/.test(d[1]) || /type\s*=\s*"required"/i.test(d[1]);
          const side = /side\s*=\s*"SERVER"/i.test(d[1]);
          if (id && required && !side) out.requires.push(id[1]);
        }
      }
    }
    if (top) {
      for (const e of z.getEntries()) {
        const m = /^(.+)\/[^/]+\.class$/.exec(e.entryName);
        if (m && !m[1].startsWith('META-INF')) out.packages.add(m[1].replace(/\//g, '.'));
      }
    }
  };
  parseInto(zip, true);
  if (!out.name) out.name = out.file.replace(/\.jar$/i, '');
  return out;
}

/** Every mod jar of an instance. */
function scan(key) {
  const dir = modsDir(key);
  let files = [];
  try { files = fs.readdirSync(dir).filter((f) => /\.jar$/i.test(f)); } catch {}
  return files.map((f) => {
    const m = readJar(path.join(dir, f));
    try { m.mtime = fs.statSync(path.join(dir, f)).mtimeMs; } catch { m.mtime = 0; }
    return m;
  });
}

// 2.21: the mods of the last launch that worked, so a crash can point at the ones added since
const goodFile = (key) => path.join(paths.instance(key), '.slime-good-mods.json');
/** The game ran fine with these mods: remember them. */
function rememberGood(key) {
  try {
    const files = fs.readdirSync(modsDir(key)).filter((f) => /\.jar$/i.test(f));
    fs.writeFileSync(goodFile(key), JSON.stringify({ at: Date.now(), files }));
  } catch {}
}
function lastGood(key) {
  try { return new Set(JSON.parse(fs.readFileSync(goodFile(key), 'utf8')).files || []); } catch { return null; }
}

/** The jars in mods-disabled (taken out by the crash fix or by hand): [{ file, name }]. */
function disabledMods(key) {
  const dir = path.join(paths.instance(key), 'mods-disabled');
  let files = [];
  try { files = fs.readdirSync(dir).filter((f) => /\.jar$/i.test(f)); } catch {}
  return files.map((f) => ({ file: f, name: readJar(path.join(dir, f)).name }));
}

/** Puts a mod from mods-disabled back into mods. */
function enableMod(key, file) {
  if (!file || file.includes('/') || file.includes('\\')) throw new Error('Not a mod file.');
  const from = path.join(paths.instance(key), 'mods-disabled', file);
  if (!fs.existsSync(from)) throw new Error('That mod is not in mods-disabled any more.');
  fs.mkdirSync(modsDir(key), { recursive: true });
  fs.renameSync(from, path.join(modsDir(key), file));
}

/** The required mods nobody in the folder provides: [{ id, neededBy: [names] }]. */
function missingDeps(mods) {
  const have = new Set(mods.flatMap((m) => m.ids));
  const missing = new Map();
  for (const m of mods) {
    for (let id of m.requires) {
      if (BUILTIN.has(id) || have.has(id)) continue;
      // Fabric API's modules (fabric-xyz-v1) and its old id all come with Fabric API
      if (id === 'fabric' || /^fabric-.+-v\d+$/.test(id) || /^fabric-(api|rendering|networking|lifecycle|resource)/.test(id)) {
        if (have.has('fabric-api') || have.has('fabric') || have.has('quilted_fabric_api')) continue;
        id = 'fabric-api';
      }
      if (!missing.has(id)) missing.set(id, []);
      missing.get(id).push(m.name);
    }
  }
  return [...missing].map(([id, neededBy]) => ({ id, neededBy }));
}

/** A mod id to its Modrinth project, or null. */
async function findOnModrinth(modrinth, id, key) {
  const norm = (s) => String(s).toLowerCase().replace(/[^a-z0-9]/g, '');
  for (const slug of new Set([id, id.replace(/_/g, '-')])) {
    try {
      const p = await modrinth.api(`/project/${encodeURIComponent(slug)}`);
      if (p && p.project_type === 'mod') return p.id;
    } catch {}
  }
  try {
    const t = modrinth.target ? modrinth.target(key, 'mod') : null;
    const facets = [['project_type:mod']];
    if (t) { facets.push(t.loaders.map((l) => `categories:${l}`)); facets.push([`versions:${t.mc}`]); }
    const r = await modrinth.api(`/search?${new URLSearchParams({ query: id, limit: '10', facets: JSON.stringify(facets) })}`);
    const hit = (r.hits || []).find((h) => norm(h.slug) === norm(id) || norm(h.title) === norm(id));
    return hit ? hit.project_id : null;
  } catch {
    return null;
  }
}

/**
 * Installs what the instance's mods need and don't have. Returns { installed: [names], unresolved: [{ id, neededBy }] }.
 * Safe to run before every launch: with nothing missing it only reads the jars.
 */
async function fixMissingDeps(key, progress = () => {}) {
  const modrinth = require('./modrinth');
  const result = { installed: [], unresolved: [] };
  const seen = new Set();
  for (let round = 0; round < 4; round++) {
    const missing = missingDeps(scan(key)).filter((m) => !seen.has(m.id));
    if (!missing.length) break;
    for (const m of missing) {
      seen.add(m.id);
      progress({ stage: `Installing ${m.id} (needed by ${m.neededBy[0]})`, percent: 100 });
      const pid = await findOnModrinth(modrinth, m.id, key);
      if (!pid) { result.unresolved.push(m); continue; }
      try {
        await modrinth.install(pid, key, { managedBy: 'user', dependency: true });
        result.installed.push(m.id);
      } catch {
        result.unresolved.push(m);
      }
    }
  }
  return result;
}

// ------------------------------------------------------------------------------------------------ incompatible mods (2.22.8)
// Fabric stops with "Incompatible mods found!" and usually prints its own solution:
//   - Install fabric-api, version 0.100.0 or later.
//   - Replace mod 'Sodium' (sodium) 0.6.0+mc1.21.1 with version 0.5.11 or later but earlier than 0.6.0.
//   - Remove mod 'Iris' (iris) 1.8.0.
// and the details behind it ("Mod 'X' (x) 1.0 requires any version of fabric-api, which is missing!").
// Each line becomes a fix Slime Client can do: install / replace with a fitting version / remove.

/** The numbers of a mod version: "0.6.0+mc1.21.1" → [0, 6, 0]; "mc1.21.4-0.6.5-fabric" → [0, 6, 5]. */
function versionCore(s, mc) {
  let t = String(s || '').toLowerCase().replace(/\+.*$/, '').replace(/^v/, '');
  t = t.replace(/mc\d+(?:\.\d+)*/g, ' ');
  if (mc) t = t.split(mc).join(' ');
  const m = /\d+(?:\.\d+)*/.exec(t);
  return m ? m[0].split('.').map(Number) : null;
}
function cmp(a, b) {
  for (let i = 0; i < Math.max(a.length, b.length); i++) { const d = (a[i] || 0) - (b[i] || 0); if (d) return d; }
  return 0;
}
/** Does a version number fit Fabric's wording of a range ("any version", "version 1.2.x", "version 1.2 or later but earlier than 2.0", ">=1.2")? */
function fitsSpec(number, spec, mc) {
  spec = String(spec || '').toLowerCase();
  // "any version" (also "any version that is compatible with …") has no range to check – the list is already for this Minecraft
  if (!spec || /any version/.test(spec) && !/between|or later|or earlier|later than|earlier than|[<>=~^]\s*\d|version \d/.test(spec.replace(/compatible with[\s\S]*$/, ''))) return true;
  const v = versionCore(number, mc);
  if (!v) return false;
  const num = (s) => versionCore(s, mc) || [0];
  let ok = true, any = false;
  // Fabric 0.16+: "any version between 0.105.0 (inclusive) and 0.110.0 (exclusive)"
  for (const [, a, ai, b, bi] of spec.matchAll(/between ([^\s(]+) \((inclusive|exclusive)\) and ([^\s(]+) \((inclusive|exclusive)\)/g)) {
    any = true;
    const lo = cmp(v, num(a)), hi = cmp(v, num(b));
    ok = ok && (ai === 'inclusive' ? lo >= 0 : lo > 0) && (bi === 'inclusive' ? hi <= 0 : hi < 0);
  }
  for (const [, x] of spec.matchAll(/version ([^\s,]+) or later/g)) { any = true; ok = ok && cmp(v, num(x)) >= 0; }
  for (const [, x] of spec.matchAll(/version ([^\s,]+) or earlier/g)) { any = true; ok = ok && cmp(v, num(x)) <= 0; }
  for (const [, x] of spec.matchAll(/earlier than ([^\s,]+)/g)) { any = true; ok = ok && cmp(v, num(x)) < 0; }
  for (const [, x] of spec.matchAll(/(?<!or )later than ([^\s,]+)/g)) { any = true; ok = ok && cmp(v, num(x)) > 0; }
  for (const [, op, x] of spec.matchAll(/(>=|<=|>|<|=)\s*(\d[^\s,]*)/g)) {
    any = true; const d = cmp(v, num(x));
    ok = ok && ({ '>=': d >= 0, '<=': d <= 0, '>': d > 0, '<': d < 0, '=': d === 0 })[op];
  }
  const wild = /version (\d+(?:\.\d+)*)\.[x*]/.exec(spec) || /[~^](\d+(?:\.\d+)*)/.exec(spec);
  if (wild) { any = true; const p = wild[1].split('.').map(Number); ok = ok && p.every((n, i) => v[i] === n); }
  if (!any) {
    const exact = /version (\d[^\s,]*)/.exec(spec);
    if (exact) { const p = num(exact[1]); ok = p.every((n, i) => (v[i] || 0) === n); }
  }
  return ok;
}

/** Fabric's incompatible-mods message → { fixes: [{ kind, id, name, spec, label }], details: [lines], mcNeeded }, or null. */
function parseIncompatible(text) {
  if (!/Incompatible mods? found|Some of your mods are incompatible|A potential solution has been determined|which is missing!|but only the wrong version is present/i.test(text)) return null;
  const fixes = [], details = [], seen = new Set();
  const add = (f) => { const k = `${f.kind}:${f.id}`; if (seen.has(k) || BUILTIN.has(f.id) && f.id !== 'minecraft') return; seen.add(k); fixes.push(f); };
  const clean = (s) => s.replace(/^\s*-\s*/, '').replace(/[.!]\s*$/, '').trim();
  // a mod id as a name, when Fabric gives only the id ("fabric-api" → "Fabric API")
  const nice = (name, id) => name || { 'fabric-api': 'Fabric API', fabric: 'Fabric API', 'fabric-language-kotlin': 'Fabric Language Kotlin', cloth: 'Cloth Config', 'cloth-config': 'Cloth Config', modmenu: 'Mod Menu' }[id]
    || id.replace(/[-_]+/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase());
  // Fabric's range wording, short: "any version between 0.105.0 (inclusive) and 0.110.0 (exclusive)" → "0.105.0 up to below 0.110.0"
  const human = (spec) => String(spec)
    .replace(/^any version between (\S+) \(inclusive\) and (\S+) \(exclusive\)/i, '$1 up to below $2')
    .replace(/^any version between (\S+) \(inclusive\) and (\S+) \(inclusive\)/i, '$1 up to $2')
    .replace(/^any version between (\S+) \(exclusive\) and (\S+) \(exclusive\)/i, 'above $1, below $2')
    .replace(/^version (\S+) or later but earlier than (\S+)/i, '$1 up to below $2')
    .replace(/^version (\S+) or later/i, '$1 or newer').replace(/^version (\S+) or earlier/i, '$1 or older')
    .replace(/^version /i, '');
  // names may hold an apostrophe ("Xaero's Minimap"), so a name runs up to the "' (id)" after it
  const N = "'(.+?)' \\(([\\w.-]+)\\)";
  // Fabric's own solution: the "- …" lines under its heading, up to "More details:"
  let mcNeeded = null;
  const head = text.search(/A potential solution has been determined[^\n]*\n/i);
  if (head >= 0) {
    let top = null; // the indent of the solution's own "- " lines; deeper ones belong to the line above
    for (const raw of text.slice(head).split('\n').slice(1)) {
      if (/More details/i.test(raw) || !/^\s*-\s/.test(raw)) break;
      const indent = /^\s*/.exec(raw)[0].replace(/\t/g, '    ').length;
      if (top === null) top = indent;
      if (indent > top) {
        // "… with any version that is compatible with:" and then the mods it has to work with
        const last = fixes[fixes.length - 1], sub = clean(raw);
        if (last && last.kind === 'replace') {
          last.with = [...(last.with || []), sub];
          last.spec = `any version that is compatible with: ${last.with.join(', ')}`;
          last.label = `Get a version of ${last.name} that works with ${last.with.map((w) => { const [id, v] = w.split(' '); return `${nice(null, id)}${v ? ' ' + v.replace(/\+.*$/, '') : ''}`; }).join(' and ')}`;
        }
        continue;
      }
      const l = clean(raw);
      let m;
      if ((m = new RegExp(`^Install (?:mod )?(?:${N}|([\\w.-]+)),? ?(.*)$`, 'i').exec(l))) {
        const id = m[2] || m[3], spec = m[4] || 'any version', name = nice(m[1], id);
        if (id === 'minecraft') { mcNeeded = spec; continue; }
        add({ kind: 'install', id, name, spec, label: `Install ${name}${/^any version$/i.test(spec) ? '' : ` ${human(spec)}`}` });
      } else if ((m = new RegExp(`^(?:Replace|Upgrade|Downgrade) (?:mod )?${N}(?: (\\S+))? (?:with|to) (.+)$`, 'i').exec(l))) {
        const toMc = /compatible with minecraft/i.test(m[4]);
        add({ kind: 'replace', id: m[2], name: m[1], current: m[3] || null, spec: m[4], label: toMc ? `Get the ${m[1]} build for this Minecraft version` : `Change ${m[1]} to ${human(m[4])}` });
      } else if ((m = new RegExp(`^Remove (?:mod )?${N}`, 'i').exec(l))) {
        add({ kind: 'remove', id: m[2], name: m[1], label: `Remove ${m[1]}` });
      } else details.push(l);
    }
  }
  // the details (also the only clue on older Fabric versions)
  for (const m of text.matchAll(new RegExp(`Mod ${N} ?(\\S*) requires (any version|version [^\\n]*?) of (?:mod )?(?:${N}|([\\w.-]+)),? which is missing`, 'gi'))) {
    const id = m[6] || m[7], name = nice(m[5], id);
    details.push(`${m[1]} needs ${name}, which is missing`);
    if (id === 'minecraft') continue;
    add({ kind: 'install', id, name, spec: m[4], label: `Install ${name}` });
  }
  for (const m of text.matchAll(new RegExp(`Mod ${N} ?(\\S*) requires (version [^\\n]*?|any version[^\\n]*?) of (?:mod )?(?:${N}|([\\w.-]+)), but only the wrong version is present: ([^!\\n]+)`, 'gi'))) {
    const id = m[6] || m[7], name = nice(m[5], id);
    if (id === 'minecraft') {
      details.push(`${m[1]} is made for Minecraft ${m[4].replace(/^version /, '')}, not ${m[8].trim()}`);
      // made for another Minecraft: get the build of that mod for this version
      add({ kind: 'replace', id: m[2], name: m[1], current: m[3] || null, spec: 'any version compatible with this Minecraft', label: `Get the ${m[1]} build for this Minecraft version` });
    } else {
      details.push(`${m[1]} needs ${name} ${human(m[4])}, but ${m[8].trim()} is installed`);
      if (!fixes.some((f) => f.id === id || f.id === m[2])) add({ kind: 'replace', id, name, current: m[8].trim(), spec: m[4], label: `Change ${name} to ${human(m[4])}` });
    }
  }
  for (const m of text.matchAll(new RegExp(`Mod ${N}[^\\n]*?is incompatible with[^\\n]*?(?:mod )?${N}`, 'gi'))) {
    details.push(`${m[1]} does not work together with ${m[3]}`);
    if (!fixes.some((f) => (f.kind === 'remove' || f.kind === 'replace') && (f.id === m[2] || f.id === m[4]))) add({ kind: 'remove', id: m[2], name: m[1], label: `Remove ${m[1]}`, why: `Does not work together with ${m[3]}` });
  }
  if (!fixes.length && !details.length && !mcNeeded) return null;
  return { fixes, details: [...new Set(details)].slice(0, 8), mcNeeded };
}

/** The jar in the mods folder that is this mod id (or provides it). */
function jarFor(key, id) {
  return scan(key).find((m) => m.ids.includes(id)) || null;
}

/** A Modrinth version of a project for this instance that fits Fabric's spec (newest release first), or null. */
async function pickVersion(modrinth, pid, key, spec) {
  const t = modrinth.target(key, 'mod');
  const list = await modrinth.api(`/project/${pid}/version?${new URLSearchParams({ loaders: JSON.stringify(t.loaders), game_versions: JSON.stringify([t.mc]) })}`);
  const fit = list.filter((v) => fitsSpec(v.version_number, spec, t.mc) || (v.name && fitsSpec(v.name, spec, t.mc)));
  const pool = fit.length ? fit : /any version/i.test(spec || '') ? list : [];
  return pool.find((v) => v.version_type === 'release') || pool[0] || null;
}

/**
 * Does the fixes ("all" or one index) for an incompatible-mods stop. Removing first, then replacing, then installing,
 * then whatever the new versions need. Returns { done: [text], failed: [text] }.
 */
/** 2.39.3: Maven / NeoForge version ranges – "[4.5.3,)", "(,4.5.3)", "[1.0,2.0)", "(,1.0],[1.2,)", or a bare version
 * (NeoForge: that version or newer). → true / false, or null when it can't be told. */
function inMavenRange(version, range) {
  const v = versionCore(version);
  if (!v || range == null) return null;
  const r = String(range).trim();
  if (!r || r === '*') return true;
  if (!/[[\]()]/.test(r)) { const n = versionCore(r); return n ? cmp(v, n) >= 0 : null; }
  for (const m of r.matchAll(/([[(])\s*([^,\])]*)\s*(?:,\s*([^\])]*))?\s*([\])])/g)) {
    const lo = m[2] ? versionCore(m[2]) : null, single = m[3] === undefined, hi = single ? lo : m[3] ? versionCore(m[3]) : null;
    const okLo = !lo || (m[1] === '[' ? cmp(v, lo) >= 0 : cmp(v, lo) > 0);
    const okHi = !hi || (m[4] === ']' ? cmp(v, hi) <= 0 : cmp(v, hi) < 0);
    if (okLo && okHi) return true;
  }
  return false;
}
/** a NeoForge / Forge jar's dependencies (its own mods.toml and the jars inside it): [{ of, modId, type, range }] */
function tomlDeps(buf) {
  const out = [];
  const walk = (zip, depth) => {
    for (const name of ['META-INF/neoforge.mods.toml', 'META-INF/mods.toml']) {
      const e = zip.getEntry(name);
      if (!e) continue;
      const t = zip.readAsText(e);
      for (const blk of t.split(/\[\[\s*dependencies\.([\w-]+)\s*\]\]/).reduce((acc, part, i, arr) => (i % 2 ? acc.concat([[part, arr[i + 1] || '']]) : acc), [])) {
        const [of, body] = blk;
        const get = (k) => { const m = new RegExp(`^\\s*${k}\\s*=\\s*["']([^"'\\n]*)["']`, 'm').exec(body.split(/\n\s*\[/)[0]); return m ? m[1] : null; };
        const modId = get('modId');
        if (!modId) continue;
        const mandatory = /^\s*mandatory\s*=\s*true/m.test(body);
        out.push({ of, modId, type: (get('type') || (mandatory ? 'required' : 'optional')).toLowerCase(), range: get('versionRange') });
      }
    }
    if (depth > 1) return;
    for (const e of zip.getEntries()) {
      if (/^META-INF\/jarjar\/[^/]+\.jar$/i.test(e.entryName)) { try { walk(new AdmZip(zip.readFile(e)), depth + 1); } catch {} }
    }
  };
  try { walk(new AdmZip(buf), 0); } catch {}
  return out;
}
/** does this build of a mod accept `other` at `otherVersion`? true / false / null (it says nothing) */
function acceptsVersion(buf, other, otherVersion) {
  const deps = tomlDeps(buf).filter((d) => d.modId === other);
  if (!deps.length) return null;
  for (const d of deps) {
    const hit = inMavenRange(otherVersion, d.range);
    if (d.type === 'incompatible' && hit === true) return false;
    if ((d.type === 'required' || d.type === 'optional') && d.range && hit === false) return false;
  }
  return true;
}
/** the jar that carries a mod inside it (NeoForge jar-in-jar), e.g. Veil inside Create Aeronautics */
function bundledIn(key, id) {
  const want = String(id).toLowerCase().replace(/[^a-z0-9]/g, '');
  for (const f of fs.readdirSync(modsDir(key)).filter((x) => /\.jar$/i.test(x))) {
    let zip; try { zip = new AdmZip(path.join(modsDir(key), f)); } catch { continue; }
    const hit = zip.getEntries().find((e) => /^META-INF\/jarjar\/[^/]+\.jar$/i.test(e.entryName) && nameKey(e.entryName.split('/').pop()).startsWith(want));
    if (hit) return { file: f, inner: hit.entryName.split('/').pop() };
  }
  return null;
}
/** a jar for a mod id: by its mod id, else by its file name (wrapper jars like Sodium's NeoForge one have no own id) */
function jarForAny(key, id) {
  const want = String(id).toLowerCase().replace(/[^a-z0-9]/g, '');
  return jarFor(key, id) || scan(key).find((m) => nameKey(m.file) === want || nameKey(m.file).startsWith(want)) || null;
}

async function applyFixes(key, fixes, progress = () => {}) {
  const modrinth = require('./modrinth');
  const done = [], failed = [];
  const order = { remove: 0, replace: 1, compat: 1, install: 2 };
  for (const f of [...fixes].sort((a, b) => order[a.kind] - order[b.kind])) {
    try {
      if (f.kind === 'remove') {
        const jar = jarFor(key, f.id);
        if (!jar) { done.push(`${f.name} was already gone`); continue; }
        disableMod(key, jar.file);
        done.push(`Turned off ${f.name}`);
        continue;
      }
      if (f.kind === 'compat') {
        // 2.39.3: a version of this mod that accepts the other one as it is (Sodium that works with the Veil inside
        // Create Aeronautics) – each build's own mods.toml is read, newest first
        progress({ stage: `Finding a ${f.name} that works with ${f.otherName} ${f.otherVersion}`, percent: 100 });
        const jar = jarForAny(key, f.id);
        let pid = null;
        if (jar) { try { const v = await modrinth.identify(key, 'mod', jar.file); if (v) pid = v.project_id; } catch {} }
        if (!pid) pid = await findOnModrinth(modrinth, f.id, key);
        if (!pid) { failed.push(`${f.name} is not on Modrinth`); continue; }
        const t = modrinth.target(key, 'mod');
        const list = await modrinth.api(`/project/${pid}/version?${new URLSearchParams({ loaders: JSON.stringify(t.loaders), game_versions: JSON.stringify([t.mc]) })}`);
        let pick = null, tried = 0;
        for (const v of list) {
          const file = (v.files || []).find((x) => x.primary) || (v.files || [])[0];
          if (!file || (jar && file.filename === jar.file)) continue;
          if (++tried > 20) break;
          try {
            const res = await fetch(file.url);
            if (!res.ok) continue;
            const ok = acceptsVersion(Buffer.from(await res.arrayBuffer()), f.other, f.otherVersion);
            if (ok !== false) { pick = v; break; } // a build without a rule for the other mod doesn't block it
          } catch {}
        }
        if (!pick) { failed.push(`No version of ${f.name} works with ${f.otherName} ${f.otherVersion}`); continue; }
        await modrinth.install(pid, key, { managedBy: 'user', versionId: pick.id, pinned: true, replaceFile: jar ? jar.file : undefined });
        done.push(`Changed ${f.name} to ${pick.version_number} (works with ${f.otherName} ${f.otherVersion})`);
        continue;
      }
      progress({ stage: `${f.kind === 'install' ? 'Installing' : 'Changing'} ${f.name}`, percent: 100 });
      const jar = f.kind === 'replace' ? jarFor(key, f.id) : null;
      let pid = null;
      if (jar) { const v = await modrinth.identify(key, 'mod', jar.file); if (v) pid = v.project_id; }
      if (!pid) pid = await findOnModrinth(modrinth, f.id, key);
      if (!pid) {
        // a mod to swap that Modrinth does not know: taking it out is the other way to get the game starting
        if (jar) { disableMod(key, jar.file); done.push(`Turned off ${f.name} (no other version of it on Modrinth)`); } else failed.push(`${f.name} is not on Modrinth`);
        continue;
      }
      const v = await pickVersion(modrinth, pid, key, f.spec);
      if (!v) {
        // no build that fits: a replace falls back to taking the mod out, so the game starts
        if (jar) { disableMod(key, jar.file); done.push(`Turned off ${f.name} (no fitting version for this Minecraft)`); } else failed.push(`No fitting version of ${f.name} for this Minecraft`);
        continue;
      }
      await modrinth.install(pid, key, { managedBy: 'user', dependency: f.kind === 'install', versionId: v.id, pinned: f.kind === 'replace', replaceFile: jar ? jar.file : undefined });
      done.push(`${f.kind === 'install' ? 'Installed' : 'Changed'} ${f.name} ${v.version_number}`);
    } catch (e) {
      failed.push(`${f.name}: ${e.message}`);
    }
  }
  try {
    const more = await fixMissingDeps(key, progress);
    for (const id of more.installed) done.push(`Installed ${id} (needed by the new versions)`);
  } catch {}
  return { done, failed };
}

// ------------------------------------------------------------------------------------------------ crash analysis
function newest(dir, since, re) {
  try {
    return fs.readdirSync(dir).filter((f) => re.test(f)).map((f) => ({ f: path.join(dir, f), t: fs.statSync(path.join(dir, f)).mtimeMs }))
      .filter((x) => x.t >= since - 2000).sort((a, b) => b.t - a.t)[0]?.f || null;
  } catch {
    return null;
  }
}

// 2.26.5 Slime Crash Assistant: what the PC itself has to offer – RAM, free disk space, CPU
function pcInfo(inst, memoryMb) {
  const os = require('os');
  const gb = (b) => Math.round((b / 1024 ** 3) * 10) / 10;
  let diskFreeGb = null;
  try { const s = fs.statfsSync(inst); diskFreeGb = gb(Number(s.bavail) * Number(s.bsize)); } catch {}
  const cpus = os.cpus() || [];
  return {
    ramGb: gb(os.totalmem()), freeRamGb: gb(os.freemem()), allocGb: memoryMb ? Math.round((memoryMb / 1024) * 10) / 10 : null,
    diskFreeGb, cores: cpus.length, cpu: (cpus[0] && cpus[0].model || '').replace(/\s+/g, ' ').trim(),
  };
}

// Windows exit codes that tell something on their own (signed and unsigned)
const EXIT_CODES = {
  3221225477: 'access', // 0xC0000005 access violation – native code (graphics driver, overlay, Java itself) crashed
  3221226505: 'access', // 0xC0000409 stack buffer overrun – same family
  3221225725: 'stack', // 0xC00000FD stack overflow
  3489660927: 'hang', // 0xCFFFFFFF Windows ended a game that stopped responding
  3221225786: 'killed', // 0xC000013A closed with Ctrl+C / console closed
};

/** The part of the logs that belongs to the crash itself – not the harmless errors Minecraft logs while it runs. */
function fatalPart(reportText, logText) {
  if (reportText) return reportText.split(/-- System Details --/)[0];
  const lines = logText.split('\n');
  const marks = /---- Minecraft Crash Report ----|(?:Reported|Unreported) exception thrown|Exception in thread "|Uncaught exception in thread|Exception in server tick loop|Failed to start the minecraft server|A critical error has occurred|Encountered an unexpected exception/;
  for (let i = lines.length - 1; i >= Math.max(0, lines.length - 3000); i--) if (marks.test(lines[i])) return lines.slice(i, i + 300).join('\n');
  // no crash marker: the errors in the log are ones Minecraft kept running with – no stack trace to blame
  const end = lines.slice(-60).join('\n');
  return /\n\s*at [\w.$]+\(/.test(end) ? '' : end;
}

/**
 * Slime Crash Assistant: reads the crash report, latest.log, the game's own last lines and a JVM crash file (hs_err),
 * checks the PC (RAM, disk space), and says honestly what made the game crash – a mod, the memory, the disk, the
 * graphics driver, Java, the PC or the world – and how sure it is ('sure' | 'likely' | 'guess' | 'unknown').
 * `log` is the game's own output (the last lines), `since` the launch time.
 */
function analyzeCrash(key, since, log = '', { code = 1, memoryMb = 0 } = {}) {
  const inst = paths.instance(key);
  const reportFile = newest(path.join(inst, 'crash-reports'), since, /\.txt$/i);
  const hsFile = newest(inst, since, /^hs_err_pid\d+\.log$/i);
  const latestFile = path.join(inst, 'logs', 'latest.log');
  const read = { latestLog: null, latestLines: 0, report: reportFile, reportLines: 0, hsErr: hsFile, outputLines: log ? log.split('\n').length : 0 };
  // chat lines never count – anyone could type "OutOfMemoryError" in chat
  const noChat = (s) => s.split('\n').filter((l) => !/\[CHAT\]/i.test(l)).join('\n');
  let reportText = '', latestText = '', hsText = '';
  try { if (reportFile) { reportText = fs.readFileSync(reportFile, 'utf8'); read.reportLines = reportText.split('\n').length; } } catch {}
  try {
    if (fs.statSync(latestFile).mtimeMs >= since - 2000) {
      latestText = noChat(fs.readFileSync(latestFile, 'utf8').slice(-400000));
      read.latestLog = latestFile; read.latestLines = latestText.split('\n').length;
    }
  } catch {}
  try { if (hsFile) hsText = fs.readFileSync(hsFile, 'utf8').slice(0, 60000); } catch {}
  const output = noChat(log);
  let text = [reportText, latestText, output].join('\n');
  const fatal = fatalPart(reportText, latestText + '\n' + output);
  const pc = pcInfo(inst, memoryMb);
  const gpu = /Graphics card #0 name: ([^\n]+)/.exec(reportText) || /GL_RENDERER[:= ]+([^\n]+)/.exec(text) || /OpenGL Renderer: ([^\n]+)/i.exec(text);
  if (gpu) pc.gpu = gpu[1].trim();
  const javaV = /Java Version: ([^\n,]+)/.exec(reportText) || /Java is ([^\n,]+)/.exec(text) || /JRE version: [^\n(]*\(([\d.+_-]+)/.exec(hsText);
  if (javaV) pc.java = javaV[1].trim();
  const u = code < 0 ? code + 2 ** 32 : code;
  const exitKind = EXIT_CODES[u] || null;
  const meta = { read, pc, exitCode: code, logFile: read.latestLog || (fs.existsSync(latestFile) ? latestFile : null) };
  const result = analyzeText(key, text, fatal, hsText, pc, exitKind, reportFile);
  // honest extra hints about the PC – only things that are really true right now
  const notes = [];
  if (pc.diskFreeGb != null && pc.diskFreeGb < 2 && result.cause !== 'disk') notes.push(`Only ${pc.diskFreeGb} GB free on the drive with Minecraft – that is very little.`);
  if (pc.allocGb && pc.ramGb && pc.allocGb > pc.ramGb - 2 && result.cause !== 'memory') notes.push(`Minecraft gets ${pc.allocGb} of your ${pc.ramGb} GB RAM – Windows needs about 2–3 GB for itself.`);
  if (pc.ramGb && pc.ramGb < 6 && ['memory', 'pc', 'unknown'].includes(result.cause)) notes.push(`Your PC has ${pc.ramGb} GB RAM – big modpacks need 8 GB or more.`);
  if (pc.cores && pc.cores <= 2 && ['pc', 'unknown'].includes(result.cause)) notes.push(`Your CPU has ${pc.cores} cores – heavy mods and shaders may be too much for it.`);
  return { ...result, ...meta, notes };
}

/** The diagnosis itself, from all the text that was read. */
function analyzeText(key, text, fatal, hsText, pc, exitKind, reportFile) {
  if (!text.trim() && !hsText) text = '';

  const mods = scan(key);
  const byId = new Map();
  for (const m of mods) for (const id of m.ids) if (!byId.has(id)) byId.set(id, m);
  const blame = (m, why) => {
    if (!m || m.ids.some((id) => NOT_CULPRIT.has(id)) || m.file === 'slimeclient.jar') return null;
    return { file: m.file, name: m.name, why };
  };
  // 2.21: every mod that looks guilty, best guess first – each one can be taken out with a click
  const suspects = [];
  const suspect = (m, why, reason, score) => {
    const b = blame(m, why);
    if (!b) return null;
    const had = suspects.find((s) => s.file === b.file);
    if (had) { had.score += score; if (score > had.top) { had.top = score; had.reason = reason; had.why = why; } return had; }
    const s = { ...b, reason, score, top: score };
    suspects.push(s);
    return s;
  };
  const ranked = () => suspects.sort((a, b) => b.score - a.score).slice(0, 5).map(({ file, name, why, reason }) => ({ file, name, why, reason }));
  // clues that do not end the search: mods added since the game last worked, the same mod twice, mods for another loader
  const good = lastGood(key);
  const added = good ? mods.filter((m) => !good.has(m.file)) : [];
  for (const m of added) suspect(m, 'new', 'Added since the last time the game started fine', 2);
  const seenIds = new Map();
  for (const m of [...mods].sort((a, b) => b.mtime - a.mtime)) {
    const id = m.ids[0];
    if (!id) continue;
    if (seenIds.has(id)) suspect(m, 'duplicate', `${m.name} is in the mods folder twice – this is the older copy`, 5);
    else seenIds.set(id, m);
  }
  const fabricLike = mods.some((m) => m.ids.includes('fabricloader') || m.ids.includes('fabric-api'));
  for (const m of mods) {
    if (!fabricLike) break;
    let zip; try { zip = new AdmZip(path.join(modsDir(key), m.file)); } catch { continue; }
    if (!zip.getEntry('fabric.mod.json') && !zip.getEntry('quilt.mod.json') && (zip.getEntry('META-INF/mods.toml') || zip.getEntry('META-INF/neoforge.mods.toml'))) {
      suspect(m, 'loader', 'Made for Forge / NeoForge – it cannot run on Fabric', 6);
    }
  }
  // Fabric names mods built for another Minecraft version
  for (const v of text.matchAll(/Mod '([^']+)' \(([\w.-]+)\)[^\n]*?requires[^\n]*?of (?:mod )?'?minecraft'?/gi)) {
    suspect(byId.get(v[2]), 'version', 'Made for a different Minecraft version', 8);
  }
  const out = { report: reportFile };
  const withSuspects = (r) => {
    let list = ranked();
    if (r.culprit) list = [list.find((s) => s.file === r.culprit.file) || { file: r.culprit.file, name: r.culprit.name, why: r.culprit.why, reason: r.culprit.reason }, ...list.filter((s) => s.file !== r.culprit.file)].slice(0, 5);
    return { cause: 'mod', confidence: 'likely', ...r, suspects: list, culprit: r.culprit || list[0] || null, addedSince: added.map((m) => m.file).filter((f) => f !== 'slimeclient.jar') };
  };
  // not a mod: no mod is blamed or offered to be removed
  const sys = (cause, confidence, title, detail, extra = {}) => ({ ...out, cause, confidence, title, detail, ...extra, suspects: [], culprit: null, addedSince: [] });
  const all = text + '\n' + hsText;
  const gb = (n) => `${n} GB`;

  // 2.39.3: NeoForge / Forge stop with "Module X reads more than one module named Y" when one mod is in the folder twice.
  // Jars without a normal mod id (Essential, libraries) slip past the id check above – match them by file name instead.
  const modDup = /reads more than one module named ([\w.$-]+)|[Mm]odules? ([\w.$-]+) and ([\w.$-]+) export package/.exec(all);
  if (modDup) {
    const names = modDup[1] ? [modDup[1]] : [modDup[2], modDup[3]];
    const flat = (s) => String(s).toLowerCase().replace(/[^a-z0-9]/g, '');
    const head = (n) => (String(n).split(/[._-]/).find((t) => /[a-z]{3}/i.test(t)) || '').toLowerCase();
    let same = [];
    for (const n of names) {
      const h = head(n);
      if (h.length < 3) continue;
      // the file name's first word must be exactly the module's (Essential_1-5-2… yes, essentialpatcher-… no)
      const hit = mods.filter((m) => flat(String(m.file).split(/[._\- ]/)[0]) === h);
      if (hit.length >= 2) { same = hit; break; }
    }
    if (same.length >= 2) {
      // keep the newest version (by the numbers in the file name, else the newer file); the rest goes
      const nums = (f) => (f.match(/\d+/g) || []).map(Number);
      const newer = (a, b) => { const x = nums(a.file), y = nums(b.file); for (let i = 0; i < Math.max(x.length, y.length); i++) { if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) - (y[i] || 0); } return (a.mtime || 0) - (b.mtime || 0); };
      same.sort((a, b) => newer(b, a));
      const keep = same[0], base = String(keep.file).replace(/\.jar$/i, ''), label = keep.name && keep.name !== base ? keep.name : base.split(/[._\- ]/)[0];
      for (const m of same.slice(1)) {
        const sp = suspect(m, 'duplicate', `${label} is in the mods folder twice – this is the older copy (keep ${keep.file})`, 9);
        if (sp && !sp.name) sp.name = m.file;
      }
      const old = same.slice(1).map((m) => m.file);
      const culprit = suspects.find((x) => x.file === old[0]);
      if (culprit) {
        return withSuspects({ ...out, confidence: 'sure', title: `${label} is installed ${same.length === 2 ? 'twice' : `${same.length} times`}`,
          detail: `The game found more than one copy of ${label} (${same.map((m) => m.file).join(', ')}) and cannot start with more than one. Remove ${old.join(', ')} and keep ${keep.file}.`, culprit });
      }
    }
  }

  // ---- causes outside the mods that are certain from the logs alone
  if (/No space left on device|There is not enough space on the disk|not enough space on the disk|Not enough disk space/i.test(all)) {
    return sys('disk', 'sure', 'Your disk is full', `Minecraft could not save its files because the drive is full${pc.diskFreeGb != null ? ` (${gb(pc.diskFreeGb)} free)` : ''}. Free up a few GB (empty the recycle bin, delete old downloads), then start again – no mod is to blame.`, { disk: true });
  }
  if (pc.diskFreeGb != null && pc.diskFreeGb < 0.3) {
    return sys('disk', 'likely', 'Your disk is almost full', `Only ${gb(pc.diskFreeGb)} is free on the drive with Minecraft. Minecraft needs room for worlds, logs and caches – free up a few GB, then start again.`, { disk: true });
  }
  if (/Could not reserve enough space for (?:\d+\w* )?object heap|Invalid maximum heap size|Initial heap size set to a larger value than the maximum/i.test(all)) {
    return sys('memory', 'sure', 'Minecraft could not get its RAM', `Minecraft should get ${pc.allocGb ? gb(pc.allocGb) : 'more RAM'}${pc.ramGb ? ` but your PC has ${gb(pc.ramGb)} (${gb(pc.freeRamGb)} free right now)` : ''}. Lower the RAM in Settings → Memory and close other programs.`, { memory: true, memoryDown: true });
  }
  if (/insufficient memory for the Java Runtime|Native memory allocation \(m(?:alloc|map)\) failed|OutOfMemoryError: unable to create native thread|OutOfMemoryError: Direct buffer memory|Cannot allocate memory|Out of system memory/i.test(all)) {
    const tooMuch = pc.allocGb && pc.ramGb && pc.allocGb > pc.ramGb - 3;
    return sys('memory', 'sure', 'Your PC ran out of RAM', `Not Minecraft's own memory was full, but the whole PC's${pc.ramGb ? ` (${gb(pc.ramGb)} in total)` : ''}. Close other programs (browser, Discord, recording apps)${tooMuch ? `, and give Minecraft less in Settings → Memory – it gets ${gb(pc.allocGb)}, Windows needs the rest` : ''}.`, { memory: tooMuch, memoryDown: tooMuch });
  }
  if (/java\.lang\.OutOfMemoryError/.test(all)) {
    const room = pc.ramGb && pc.allocGb ? pc.ramGb - pc.allocGb : 0;
    if (pc.allocGb && room >= 4) {
      const want = Math.min(pc.ramGb - 3, Math.max(pc.allocGb + 2, 6));
      return sys('memory', 'sure', 'Minecraft ran out of memory', `It has ${gb(pc.allocGb)} RAM and needed more. Your PC has ${gb(pc.ramGb)}, so give it about ${gb(want)} in Settings → Memory.`, { memory: true });
    }
    return sys('memory', 'sure', 'Minecraft ran out of memory', pc.ramGb
      ? `It already gets ${gb(pc.allocGb || 0)} of your ${gb(pc.ramGb)} RAM – more is not possible on this PC. Use fewer or lighter mods, a lower render distance, or no shaders.`
      : 'Give it more RAM in Settings → Memory, or use fewer / lighter mods.', { memory: Boolean(pc.allocGb && room >= 3) });
  }
  if (/GLFW error 6554[23]|WGL: The driver does not appear to support OpenGL|Pixel format not accelerated|WGL_ARB_create_context_profile is unavailable|Minecraft requires OpenGL|requires OpenGL 3\.[23]|Failed to create the GLFW window|GL_ARB_\w+ is not supported/i.test(all)) {
    return sys('driver', 'sure', 'Your graphics driver is missing or too old', `Minecraft could not start OpenGL${pc.gpu ? ` on ${pc.gpu}` : ''}. Install the newest driver from NVIDIA, AMD or Intel. If it still fails, the graphics card is too old for this Minecraft version – no mod is to blame.`, { driver: true });
  }
  // the JVM's own crash file: which program code crashed
  const frame = /# Problematic frame:\s*\n#\s*\w+\s+\[([^\]+]+)/.exec(hsText);
  if (frame) {
    const dll = frame[1].trim();
    if (/^(atio6axx|atioglxx|amdxx|amdvlk|nvoglv|nvd3d|nvwgf|ig\w*icd|igxelp|igc|igd\w+|opengl32|vulkan)/i.test(dll)) {
      return sys('driver', 'sure', 'Your graphics driver crashed', `The crash happened inside ${dll}, a file of the graphics driver${pc.gpu ? ` (${pc.gpu})` : ''}. Update the driver from NVIDIA, AMD or Intel. Shaders and very high settings make this more likely.`, { driver: true });
    }
    if (/^(RTSSHooks|GameOverlay|DiscordHook|graphics-hook|obs|nvspcap|ReShade|d3d|dxgi|Overwolf|MSIAfterburner|SteamOverlay)/i.test(dll)) {
      return sys('overlay', 'likely', 'An overlay program crashed the game', `The crash happened inside ${dll} – that belongs to an overlay or recording program (Discord overlay, OBS, MSI Afterburner, Steam, ReShade…). Turn its overlay off for Minecraft, then try again.`);
    }
    if (/^(jvm|java|ntdll|kernel)/i.test(dll)) {
      return sys('java', 'guess', 'Java itself crashed', `The crash happened inside ${dll}. That is rare – it can come from unstable RAM / overclocking, an old Java, or antivirus software. Set Java to Auto in Settings and try again; if it keeps happening, it is the PC, not a mod.`);
    }
    if (/lwjgl|glfw|openal/i.test(dll)) {
      return sys('driver', 'likely', 'The graphics or sound driver crashed', `The crash happened inside ${dll}, which talks to the graphics and sound drivers. Update the graphics driver, then try again.`, { driver: true });
    }
  }

  // 2.38.1: the mods need a newer Fabric / Quilt loader than the one that started (an old pinned pack loader).
  // Not a mod's fault: the launcher picks a loader new enough on the next start by itself.
  const oldLoader = /Replace mod '(Fabric Loader|Quilt Loader)' \((?:fabricloader|quilt_loader)\) (\S+) with version (\S+)/i.exec(text)
    || /requires version (\S+) or later of (?:mod )?'(Fabric Loader|Quilt Loader)' \((?:fabricloader|quilt_loader)\), but only the wrong version is present: ([^!\n]+)/i.exec(text);
  if (oldLoader) {
    const [name, have, want] = /^Replace/i.test(oldLoader[0]) ? [oldLoader[1], oldLoader[2], oldLoader[3]] : [oldLoader[2], oldLoader[3].trim(), oldLoader[1]];
    const many = (text.match(/of (?:mod )?'(?:Fabric|Quilt) Loader' \((?:fabricloader|quilt_loader)\), but only the wrong version/gi) || []).length;
    return sys('loader', 'sure', `${name} ${have} is too old for your mods`,
      `${many > 1 ? `${many} mods need` : 'A mod needs'} ${name} ${want} or newer. No mod is broken – press Play again: Slime Client now picks a ${name} that is new enough by itself.`);
  }
  // 2.39.3: NeoForge's own wording – "Mod sodium is incompatible with veil below 4.5.3 / Currently, veil is 4.3.2"
  const neo = /Mod ([\w.-]+) is incompatible with ([\w.-]+) ([^\n]*?)\s*\n\s*Currently, \2 is ([^\s\n]+)(?:[\s\S]{0,300}?The reason is: ([^\n]+))?/.exec(text);
  if (neo && !BUILTIN.has(neo[1]) && !BUILTIN.has(neo[2])) {
    const [, id, other, want, have, reason] = neo;
    const nice = (x) => { const m = jarForAny(key, x); return (m && m.name && !/\.jar$/i.test(m.name) && m.name !== m.file.replace(/\.jar$/i, '') ? m.name : x.replace(/[-_]+/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase())); };
    const name = nice(id), otherName = nice(other);
    const host = jarForAny(key, other) ? null : bundledIn(key, other);
    const wanted = want.replace(/^below /i, '').replace(/^above /i, '');
    const mine = jarForAny(key, id);
    if (mine) suspect(mine, 'incompatible', `Needs ${otherName} ${/below/i.test(want) ? `${wanted} or newer` : want}, but ${have} is installed`, 10);
    const fixes = [{ kind: 'compat', id, name, other, otherName, otherVersion: have, label: `Get a ${name} version that works with ${otherName} ${have}` }];
    return withSuspects({ ...out, confidence: 'sure', title: `${name} does not work with ${otherName} ${have}`,
      detail: `${name} needs ${otherName} ${/below/i.test(want) ? `${wanted} or newer` : want}, but ${otherName} ${have} is installed${host ? ` – it comes built into ${host.file}` : ''}. ${reason ? `${reason.trim()} ` : ''}Slime Client can switch ${name} to a version that works with ${otherName} ${have}${host ? `, or update ${host.file.replace(/[-_]\d.*$/, '')} when a version with a newer ${otherName} is out` : ''}.`,
      fixes, details: [`${name} is incompatible with ${otherName} ${want}`, `Installed: ${otherName} ${have}${host ? ` (inside ${host.file})` : ''}`], incompatible: true, culprit: mine ? suspects.find((x) => x.file === mine.file) : undefined });
  }
  // 0) Fabric's "Incompatible mods found": its own solution, as one-click fixes (2.22.8)
  const inc0 = parseIncompatible(text);
  if (inc0 && (inc0.fixes.length || inc0.mcNeeded)) {
    for (const f of inc0.fixes) if (f.kind === 'remove') suspect(byId.get(f.id), 'incompatible', f.why || 'Fabric says to remove it', 10);
    const n = inc0.fixes.length;
    const detail = n ? `Slime Client read Fabric's error and found ${n === 1 ? 'the fix' : `${n} fixes`}: ${inc0.fixes.map((f) => f.label).join(' · ')}.`
      : `This setup needs Minecraft ${inc0.mcNeeded.replace(/^version /, '')}. Pick that version, or remove the mods made for it.`;
    return withSuspects({ ...out, confidence: 'sure', title: 'Incompatible mods found', detail, fixes: inc0.fixes, details: inc0.details, incompatible: true });
  }
  // 1) a mod needs another one that is missing
  const need =[...text.matchAll(/requires (?:any version|version [^\n]*?) of (?:mod )?'?([^'\n(]+?)'? ?\(([\w.-]+)\)[^\n]*?which is missing/gi)].map((m) => m[2]);
  const need2 = [...text.matchAll(/Could not find required mod: \w+ requires \{?([\w.-]+)/g)].map((m) => m[1]);
  const need3 = [...text.matchAll(/Mod ID: '([\w.-]+)', Requested by: '([\w.-]+)'/g)].map((m) => m[1]);
  const install = [...new Set([...need, ...need2, ...need3])].filter((id) => !BUILTIN.has(id) && id !== 'minecraft');
  if (install.length) {
    return withSuspects({ ...out, confidence: 'sure', title: 'A mod needs another mod', detail: `Missing: ${install.join(', ')}. Slime Client can install ${install.length > 1 ? 'them' : 'it'} for you.`, install });
  }
  // 2) two mods that don't work together
  const inc = /Mod '([^']+)' \(([\w.-]+)\)[^\n]*?is incompatible with[^\n]*?'([^']+)' \(([\w.-]+)\)/i.exec(text)
    || /Incompatible mods? found[\s\S]{0,400}?Mod '([^']+)' \(([\w.-]+)\)[\s\S]{0,200}?'([^']+)' \(([\w.-]+)\)/i.exec(text);
  if (inc && !BUILTIN.has(inc[2]) && !BUILTIN.has(inc[4])) {
    const a = suspect(byId.get(inc[2]), 'incompatible', `Does not work together with ${inc[3]}`, 10);
    const b = suspect(byId.get(inc[4]), 'incompatible', `Does not work together with ${inc[1]}`, 9);
    const culprit = a || b;
    if (culprit) return withSuspects({ ...out, confidence: 'sure', title: `${inc[1]} and ${inc[3]} don't work together`, detail: `Take one of them out to start the game again – ${culprit.name} is the safer one to remove.`, culprit });
  }
  // 2.39.4: Sodium's options screen – two mods change the same option and Sodium stops the start
  // ("Multiple overlays for option 'sodium:quality.filtering_mode'! Sources: iris and vitrail")
  const ov = /Multiple overlays for option '([^']+)'! Sources: ([\w.-]+) and ([\w.-]+)/.exec(text);
  if (ov) {
    const BASE = new Set(['iris', 'sodium', 'sodium-extra']);
    const [first, second] = BASE.has(ov[2]) && !BASE.has(ov[3]) ? [ov[2], ov[3]] : [ov[3], ov[2]];
    const keep = byId.get(first), drop = byId.get(second);
    const nameOf = (m, id) => (m && m.name) || id;
    const option = ov[1].replace(/^[\w-]+:/, '').split('.').pop().replace(/_/g, ' ');
    const culprit = suspect(drop, 'incompatible', `Changes the same Sodium setting (${option}) as ${nameOf(keep, first)}`, 10)
      || suspect(keep, 'incompatible', `Changes the same Sodium setting (${option}) as ${nameOf(drop, second)}`, 9);
    suspect(keep, 'incompatible', `Changes the same Sodium setting (${option}) as ${nameOf(drop, second)}`, 8);
    if (culprit) {
      return withSuspects({ ...out, confidence: 'sure', title: `${nameOf(keep, first)} and ${nameOf(drop, second)} don't work together`,
        detail: `Both change the same Sodium video setting (${option}), so Sodium stops the start. Take one of them out – ${culprit.name} is the one to remove.`,
        culprit, incompatible: true });
    }
  }
  // a mod that needs a newer Java than the one Minecraft runs with
  const needJava = /Mod '([^']+)' \(([\w.-]+)\)[^\n]*?requires (?:any )?version[^\n]*?(\d{2})[^\n]*? of (?:mod )?'?java'?/i.exec(text);
  if (needJava) {
    const s = suspect(byId.get(needJava[2]), 'java', `Needs Java ${needJava[3]} or newer`, 9);
    return withSuspects({ ...out, cause: 'java', confidence: 'sure', title: `${needJava[1]} needs a newer Java`, detail: `It needs Java ${needJava[3]}. Set Java to Auto in Settings (Slime Client then picks the right one), or remove the mod if it is made for a newer Minecraft.`, culprit: s, java: true });
  }
  // a mod for another Minecraft version (found above)
  const wrongVersion = suspects.find((s) => s.why === 'version');
  if (wrongVersion) {
    return withSuspects({ ...out, confidence: 'sure', title: `${wrongVersion.name} is for another Minecraft version`, detail: 'Remove it, or get the build of it for this version in Mods → Discover.', culprit: wrongVersion });
  }
  // 4) a mixin of a mod failed to apply
  // the classes of the mods, to find whose code is in the crash
  const pkgOwner = [];
  for (const m of mods) for (const p of m.packages) pkgOwner.push([p, m]);
  pkgOwner.sort((a, b) => b[0].length - a[0].length);
  const ownerOf = (cls) => {
    if (LIB_PACKAGES.test(cls + '.')) return null;
    const pkg = cls.slice(0, cls.lastIndexOf('.'));
    const o = pkgOwner.find(([p]) => pkg === p || pkg.startsWith(p + '.'));
    return o ? o[1] : null;
  };
  // a class built for a newer Java = a mod made for a newer Minecraft
  const ucv = /UnsupportedClassVersionError: ([\w/$.]+) has been compiled by a more recent version[^\n]*?class file version (\d+)/.exec(text);
  if (ucv || /UnsupportedClassVersionError/.test(text)) {
    const owner = ucv && ownerOf(ucv[1].replace(/\//g, '.'));
    const javaNeeded = ucv ? Number(ucv[2]) - 44 : null;
    const s = owner && suspect(owner, 'java', `Built for Java ${javaNeeded} – made for a newer Minecraft`, 9);
    return withSuspects({ ...out, cause: s ? 'mod' : 'java', confidence: s ? 'sure' : 'likely', title: s ? `${s.name} is made for a newer Minecraft` : 'A mod is made for a newer Java',
      detail: s ? `It needs Java ${javaNeeded}, so it belongs to a newer Minecraft version. Remove it, or get the build for this version in Mods → Discover.`
        : `Something needs Java ${javaNeeded || 'newer'}. Set Java to Auto in Settings; if that does not help, a mod is made for a newer Minecraft.`, culprit: s || null, java: !s });
  }
  // 4) a mixin of a mod failed to apply (only errors that stopped the game, not the warnings Minecraft keeps running with)
  const mix = /Mixin apply for mod ([\w.-]+) failed/.exec(text) || /mixins?\.json:[\w.$]+ from mod ([\w.-]+)\][^\n]*\n?[^\n]*(?:InvalidInjection|InjectionError|MixinApplyError|MixinTransformerError|failed)/i.exec(text)
    || /from mod ([\w.-]+)\][^\n]*\n[^\n]*(?:InvalidInjection|InjectionError|MixinApplyError|crash)/i.exec(fatal);
  let lead = null;
  if (mix) {
    const s = suspect(byId.get(mix[1]), 'mixin', 'Its code failed to load into Minecraft (mixin error)', 9);
    if (s) lead = lead || { confidence: 'sure', title: `${s.name} crashed the game`, detail: 'Its code could not be loaded into this Minecraft – it does not fit this version or clashes with another mod. Removing it fixes the crash.', culprit: s };
  }
  // 5) Forge's own guess
  const sus = /Suspected Mods?:\s*([^\n]+)/i.exec(text);
  if (sus && !/NONE|Minecraft \(minecraft\)$/i.test(sus[1].trim())) {
    for (const id of sus[1].matchAll(/\(([\w.-]+)\)/g)) {
      const s = suspect(byId.get(id[1]), 'suspected', 'The crash report names it as a suspect', 7);
      if (s) lead = lead || { confidence: 'likely', title: `${s.name} crashed the game`, detail: 'The crash report points at this mod. Removing it should fix the crash.', culprit: s };
    }
  }
  // 6) the stack trace of the crash itself (not of harmless errors logged earlier): the first mod in it is the most likely
  const frames = [...fatal.matchAll(/\n\s*at ([\w.$]+)\.[\w$<>]+\(/g)].slice(0, 80).map((m) => m[1]);
  let rank = 0;
  for (const cls of frames) {
    const owner = ownerOf(cls);
    if (!owner) continue;
    const s = suspect(owner, 'stack', rank === 0 ? 'Its code is the first in the crash' : 'Its code is in the crash', rank === 0 ? 6 : 3);
    if (s) {
      lead = lead || { confidence: rank === 0 && frames.indexOf(cls) < 12 ? 'likely' : 'guess', title: `${s.name} probably crashed the game`, detail: 'Its code is the first one in the crash. Removing it should fix the crash.', culprit: s };
      rank++;
    }
  }
  // mixins of a mod in the crash's stack trace ("…[mixins.json:X from mod Y]"): that mod changed the code that crashed
  if (!lead) {
    const mixFrame = /from mod ([\w.-]+)\]/.exec(fatal);
    const s = mixFrame && suspect(byId.get(mixFrame[1]), 'stack', 'It changed the Minecraft code that crashed', 5);
    if (s) lead = { confidence: 'guess', title: `${s.name} may have crashed the game`, detail: 'It changes the part of Minecraft that crashed. Removing it is the best first try.', culprit: s };
  }
  // the world froze: Minecraft stops it after 60 s
  const hang = /A single server tick took ([\d.]+) seconds|ServerHangWatchdog|Watching Server/i.test(fatal);
  if (hang) {
    if (lead) return withSuspects({ ...out, ...lead, confidence: 'guess', title: `The world froze – ${lead.culprit.name} was running`, detail: `Minecraft stopped because the world did not move for 60 seconds, and ${lead.culprit.name} was busy at that moment. Remove it to test, or make the world lighter (fewer farms / entities).` });
    return sys('pc', 'likely', 'The world froze for too long', 'Minecraft stopped because the world did not move for 60 seconds. That comes from a very heavy world (huge farms, lots of entities), a weak PC, or the PC going to sleep – no mod showed up in the crash.');
  }
  if (lead) return withSuspects({ ...out, ...lead });
  // a mod the game cannot even load: the same mod twice, or one made for Forge
  const broken = suspects.find((s) => s.why === 'duplicate' || s.why === 'loader');
  if (broken) {
    return withSuspects({ ...out, confidence: 'sure', title: broken.why === 'duplicate' ? `${broken.name} is installed twice` : `${broken.name} is not a Fabric mod`, detail: broken.reason + '. Removing it should fix the crash.', culprit: broken });
  }
  // 7) the graphics driver (native crash in a driver file)
  if (/EXCEPTION_ACCESS_VIOLATION[\s\S]{0,3000}(?:atio6axx|atioglxx|nvoglv|ig\w*icd|amdxx)/i.test(text)) {
    return sys('driver', 'sure', 'Your graphics driver crashed', 'The crash happened inside the graphics driver. Update it from NVIDIA, AMD or Intel, then try again. Shaders and very high settings make this more likely.', { driver: true });
  }
  // a damaged world file
  const world = /(?:Exception reading|Failed to (?:load|read)(?: level)?)[^\n]*?(?:level\.dat|\.mca|level data)|Failed to load level/i.exec(fatal);
  if (world) {
    return sys('world', 'likely', 'A world file seems damaged', 'Minecraft crashed while reading a world. Try another world: if that one works, the world is damaged (Minecraft keeps a backup as level.dat_old in the world folder).', { saves: true });
  }
  // a config file the game cannot read
  const cfg = /(?:JsonSyntaxException|MalformedJsonException|ParsingException|TomlParseException|ParseException|Failed to (?:load|parse|read) (?:the )?config(?:uration)?)[\s\S]{0,400}?(config[\\/][^\s'":)\]]+\.(?:json5?|toml|properties|txt|cfg|yml|yaml))/i.exec(fatal);
  if (cfg) {
    const rel = cfg[1].replace(/\\/g, '/');
    if (fs.existsSync(path.join(paths.instance(key), rel))) {
      return sys('config', 'likely', 'A settings file is broken', `${rel} cannot be read. Slime Client can reset it – the mod then makes a fresh one with its normal settings.`, { config: rel });
    }
  }
  // the exit code alone
  if (exitKind === 'access') return sys('driver', 'guess', 'A program on the PC crashed the game', 'Minecraft was ended by Windows because native code crashed – mostly the graphics driver or an overlay (Discord overlay, OBS, MSI Afterburner, ReShade). Update the graphics driver and turn overlays off. The logs do not show a mod.', { driver: true });
  if (exitKind === 'hang') return sys('pc', 'likely', 'Minecraft stopped responding', 'It froze, and Windows (or you) closed it. That happens when the PC is overloaded – too little free RAM, a heavy modpack, or high settings. The logs do not show a mod.');
  if (exitKind === 'killed') return sys('other', 'likely', 'Minecraft was closed from outside', 'The game was ended by another program or the console was closed – it did not crash by itself.');
  if (exitKind === 'stack') return withSuspects({ ...out, confidence: 'guess', title: 'Minecraft crashed (stack overflow)', detail: 'Some code called itself without end – mostly two mods that clash. Remove the mods you added last to find it.' });
  // nothing clear, but some mods are new since the game last worked
  if (added.length) {
    return withSuspects({ ...out, confidence: 'guess', title: 'Minecraft crashed after you added mods', detail: `The logs do not name a cause, but it worked before ${added.length === 1 ? added[0].name + ' was' : `these ${added.length} mods were`} added. Take ${added.length === 1 ? 'it' : 'them'} out to get back to the setup that worked.`, culprit: null });
  }
  if (!text.trim() && !hsText) return sys('unknown', 'unknown', 'Minecraft closed without a log', 'It ended before it could write anything, so there is nothing to read. Try again; if it keeps happening, set Java to Auto in Settings and update the graphics driver.');
  return sys('unknown', 'unknown', 'The cause is not clear', `Slime Client read ${reportFile ? 'the crash report and ' : ''}the log but found no clear cause – it will not guess. Open latest.log${reportFile ? ' or the crash report' : ''} for the details, or send the crash report so it can be looked at.`);
}
/** Takes a mod out without deleting it: it moves to mods-disabled (put it back by moving it into mods). */
// ------------------------------------------------------------------------------------------------ conflicts before the start (2.25)
// What would crash the game or make Fabric stop, seen before Minecraft starts: two copies of one mod, mods that say they
// break each other, mods made for another Minecraft, and mods known not to work together with others.

/** Mods known to clash that do not say so themselves: with every other mod (no "with"), or with the ones listed. */
const KNOWN_CONFLICTS = [
  { id: 'optifabric', why: 'OptiFine on Fabric breaks Sodium, Iris and most client mods (Slime Client has its own FPS boost and zoom)' },
  { id: 'canvas', with: ['sodium', 'iris', 'indium'], why: 'Canvas replaces the same renderer as Sodium – the game crashes when both are in' },
  { id: 'vulkanmod', with: ['sodium', 'iris', 'immediatelyfast'], why: 'VulkanMod replaces the whole renderer and crashes together with Sodium-based mods' },
  { id: 'rubidium', why: 'Rubidium is a Forge mod and cannot load on Fabric' },
];

/** Does a mod version fit a fabric.mod.json range (">=1.21.4", "1.21.x", "~1.21", "*", ["1.21.4", "1.21.5"])? null = can't tell. */
function fitsRange(version, spec) {
  if (spec == null) return null;
  if (Array.isArray(spec)) {
    const r = spec.map((s) => fitsRange(version, s));
    return r.includes(true) ? true : r.includes(null) ? null : false;
  }
  const v = versionCore(version);
  if (!v) return null;
  const parts = String(spec).trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return true;
  for (let p of parts) {
    if (p === '*' || p === 'x') continue;
    const m = /^(>=|<=|>|<|=|~|\^)?(\d+(?:\.(?:\d+|x|\*))*)(?:[-+].*)?$/.exec(p);
    if (!m) return null;
    const op = m[1] || '', raw = m[2].split('.');
    const wildAt = raw.findIndex((x) => x === 'x' || x === '*');
    const n = (wildAt < 0 ? raw : raw.slice(0, wildAt)).map(Number);
    if (wildAt >= 0 || op === '~' || op === '^') {
      // a prefix that has to match: 1.21.x, ~1.21.4 (1.21.*), ^1.2 (1.*)
      const keep = wildAt >= 0 ? n.length : op === '~' ? Math.min(n.length, 2) : 1;
      if (!n.slice(0, keep).every((x, i) => v[i] === x)) return false;
      if ((op === '~' || op === '^') && cmp(v, n) < 0) return false;
      continue;
    }
    const d = cmp(v, n);
    if (!({ '': d === 0, '=': d === 0, '>=': d >= 0, '<=': d <= 0, '>': d > 0, '<': d < 0 })[op]) return false;
  }
  return true;
}

/**
 * The problems in an instance's mods folder before a start: [{ file, name, why, other }], one per mod to take out.
 * Slime Client itself and the mods the launcher manages are never the one to take out when a mod of the player's is
 * the other half.
 */
/** 2.39.3: a jar's name without its version parts and loader words (Essential_1-5-2_neoforge_1-21-1 → essential) –
 * to find the same mod twice when the jar has no normal mod id. */
const NAME_NOISE = /^(?:neo|neoforge|forge|fabric|quilt|mc|minecraft|universal|all|client|server|common|release|beta|alpha|snapshot|rev|patch|v|build)$/i;
function nameKey(file) {
  return String(file).replace(/\.jar$/i, '').split(/[^A-Za-z0-9]+/).filter((t) => t && !/\d/.test(t) && !NAME_NOISE.test(t)).join('').toLowerCase();
}
function conflicts(key, mc, { dupOnly = false } = {}) {
  const all = scan(key);
  const mods = all.filter((m) => m.ids.length);
  let db = {};
  try { db = require('./modrinth').readDb(key); } catch {}
  const managed = new Set(Object.values(db).filter((m) => m.managedBy && m.managedBy !== 'user').map((m) => m.file));
  const ours = (m) => m.file === 'slimeclient.jar' || NOT_CULPRIT.has(m.id) || managed.has(m.file);
  const byId = new Map();
  for (const m of mods) if (m.id && !byId.has(m.id)) byId.set(m.id, m);
  const out = new Map();
  const add = (m, why, other) => {
    if (!m || out.has(m.file)) return;
    out.set(m.file, { file: m.file, name: m.name, why, other: other ? other.name : null });
  };
  // the one to take out of a pair: the player's own mod, else the newer one
  const pick = (a, b) => (ours(a) && !ours(b) ? b : ours(b) && !ours(a) ? a : (a.mtime || 0) >= (b.mtime || 0) ? a : b);

  // two copies of one mod (Fabric stops with "duplicate mod")
  const seen = new Map();
  for (const m of mods) {
    if (!m.id) continue;
    const first = seen.get(m.id);
    if (!first) { seen.set(m.id, m); continue; }
    // keep the newer version of the two (the newer file when the versions can't be told apart)
    const va = versionCore(first.version), vb = versionCore(m.version), d = va && vb ? cmp(va, vb) : 0;
    const drop = d > 0 ? m : d < 0 ? first : pick(first, m);
    add(drop, `${m.name} is in the mods folder twice – the game only starts with one copy`, drop === m ? first : m);
  }
  // 2.39.3: jars without a mod id (Essential, some libraries) – the same name without the version numbers twice
  const byName = new Map();
  for (const m of all) {
    if (m.ids.length || m.file === 'slimeclient.jar') continue;
    const k = nameKey(m.file);
    if (k.length < 3) continue;
    if (!byName.has(k)) byName.set(k, []);
    byName.get(k).push(m);
  }
  const nums = (f) => (String(f).match(/\d+/g) || []).map(Number);
  const newer = (a, b) => { const x = nums(a.file), y = nums(b.file); for (let i = 0; i < Math.max(x.length, y.length); i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) - (y[i] || 0); return (a.mtime || 0) - (b.mtime || 0); };
  for (const list of byName.values()) {
    if (list.length < 2) continue;
    list.sort((a, b) => newer(b, a));
    const keep = list[0], label = String(keep.file).replace(/\.jar$/i, '').split(/[._\- ]/)[0];
    for (const m of list.slice(1)) {
      if (out.has(m.file)) continue;
      out.set(m.file, { file: m.file, name: m.name || label, why: `${label} is in the mods folder twice – keep ${keep.file}, this is the older copy`, other: keep.file });
    }
  }
  for (const c of out.values()) c.kind = 'duplicate';
  if (dupOnly) return [...out.values()];
  // mods made for another Minecraft
  if (mc) {
    for (const m of mods) {
      if (ours(m) || m.mcSpec == null) continue;
      if (fitsRange(mc, m.mcSpec) === false) add(m, `Made for Minecraft ${[].concat(m.mcSpec).join(' / ')}, not ${mc}`);
    }
  }
  // mods that say they break another one that is here (in that version)
  for (const m of mods) {
    for (const [id, spec] of Object.entries(m.breaks || {})) {
      const o = byId.get(id);
      if (!o || o === m) continue;
      const hit = fitsRange(o.version, spec);
      if (hit === false) continue;
      if (hit === null && spec !== '*' && !(Array.isArray(spec) && spec.includes('*'))) continue;
      const drop = pick(m, o);
      add(drop, `${m.name} does not work together with ${o.name}${o.version ? ` ${o.version}` : ''}`, drop === m ? o : m);
    }
  }
  // 2.30.1: mods that need another version of a mod that is here (Nvidium needs one exact Sodium) – Fabric stops
  // with "requires version … of sodium". The mod that needs it is the one to take out, never the one it needs.
  for (const m of mods) {
    if (m.file === 'slimeclient.jar') continue;
    for (const [id, spec] of Object.entries(m.depends || {})) {
      const o = byId.get(id);
      if (!o || o === m || !o.version) continue;
      if (fitsRange(o.version, spec) !== false) continue;
      add(m, `${m.name} needs ${o.name} ${[].concat(spec).join(' / ')}, but ${o.name} ${o.version} is installed`, o);
    }
  }
  // known clashes
  for (const k of KNOWN_CONFLICTS) {
    const m = byId.get(k.id);
    if (!m) continue;
    if (!k.with) { add(m, k.why); continue; }
    const o = k.with.map((id) => byId.get(id)).find(Boolean);
    if (o) add(pick(m, o), k.why, pick(m, o) === m ? o : m);
  }
  return [...out.values()];
}

// "Start anyway" for one exact set of problems: not asked again until the mods change
const conflictsOkFile = (key) => path.join(paths.instance(key), '.slime-conflicts-ok.json');
const conflictsSig = (list) => list.map((c) => `${c.file}|${c.why}`).sort().join('\n');
function conflictsAccepted(key, list) {
  try { return JSON.parse(fs.readFileSync(conflictsOkFile(key), 'utf8')).sig === conflictsSig(list); } catch { return false; }
}
function acceptConflicts(key, list) {
  try { fs.writeFileSync(conflictsOkFile(key), JSON.stringify({ at: Date.now(), sig: conflictsSig(list) })); } catch {}
}

function disableMod(key, file) {
  if (!file || file.includes('/') || file.includes('\\') || file === 'slimeclient.jar') throw new Error('Not a mod file.');
  const from = path.join(modsDir(key), file);
  const toDir = path.join(paths.instance(key), 'mods-disabled');
  fs.mkdirSync(toDir, { recursive: true });
  fs.renameSync(from, path.join(toDir, file));
  try {
    const modrinth = require('./modrinth');
    const db = modrinth.readDb(key);
    for (const [id, m] of Object.entries(db)) if (m.file === file) delete db[id];
    modrinth.writeDb(key, db);
  } catch {}
}

module.exports = { acceptsVersion, inMavenRange, scan, missingDeps, fixMissingDeps, analyzeCrash, disableMod, findOnModrinth, rememberGood, lastGood, disabledMods, enableMod, readJar,
  parseIncompatible, fitsSpec, applyFixes, conflicts, conflictsAccepted, acceptConflicts, fitsRange };
