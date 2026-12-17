// 2.21: pictures for mods / resource packs that have no Modrinth icon (added by hand, part of a modpack):
// the icon is read out of the file itself (fabric.mod.json / quilt.mod.json "icon", mods.toml "logoFile",
// pack.png) and cached on disk in <instance>/.slime-icons so the next look is instant.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const AdmZip = require('adm-zip');
const { nativeImage } = require('electron');

const MAX = 600 * 1024; // icons bigger than this are skipped (some mods ship huge banners)
const memo = new Map();

const clean = (s) => String(s || '').replace(/^﻿/, '').replace(/[\u0000-\u001F]+/g, ' ');
const json = (s) => { try { return JSON.parse(clean(s)); } catch { return null; } };

/** The picture path a mod / pack names inside its own file (or the usual spots). */
function candidates(zip) {
  const read = (n) => { const e = zip.getEntry(n); return e ? zip.readAsText(e) : null; };
  const out = [];
  const fab = json(read('fabric.mod.json'));
  if (fab && fab.icon) {
    if (typeof fab.icon === 'string') out.push(fab.icon);
    else if (typeof fab.icon === 'object') {
      // sizes → paths: the one closest to 128px
      const sizes = Object.keys(fab.icon).map(Number).filter(Boolean).sort((a, b) => Math.abs(a - 128) - Math.abs(b - 128));
      for (const s of sizes) out.push(fab.icon[s]);
    }
  }
  const q = json(read('quilt.mod.json'));
  const qi = q && q.quilt_loader && q.quilt_loader.metadata && q.quilt_loader.metadata.icon;
  if (qi) out.push(typeof qi === 'string' ? qi : Object.values(qi)[0]);
  for (const n of ['META-INF/neoforge.mods.toml', 'META-INF/mods.toml']) {
    const t = read(n);
    const m = t && /^\s*logoFile\s*=\s*["']([^"']+)["']/m.exec(t);
    if (m) out.push(m[1]);
  }
  out.push('pack.png', 'icon.png', 'logo.png');
  return out.filter((p) => typeof p === 'string').map((p) => p.replace(/^\/+/, ''));
}

function extract(file) {
  let zip;
  try { zip = new AdmZip(file); } catch { return null; }
  for (const p of candidates(zip)) {
    const e = zip.getEntry(p);
    if (!e || e.header.size > MAX) continue;
    let buf;
    try { buf = zip.readFile(e); } catch { continue; }
    if (!buf || !buf.length) continue;
    // shrink big pictures (a 1024px logo would make the card list heavy)
    let img = nativeImage.createFromBuffer(buf);
    if (img.isEmpty()) continue;
    const { width, height } = img.getSize();
    if (width > 128 || height > 128) img = img.resize({ width: Math.min(128, width), quality: 'good' });
    return img.toDataURL();
  }
  return null;
}

/** data: URL of the picture inside a .jar / .zip, or null. Cached by file name, size and date. */
function iconOf(file, cacheDir) {
  let st;
  try { st = fs.statSync(file); } catch { return null; }
  const key = crypto.createHash('sha1').update(`${path.basename(file)}|${st.size}|${st.mtimeMs}`).digest('hex').slice(0, 20);
  if (memo.has(key)) return memo.get(key);
  const disk = cacheDir && path.join(cacheDir, key + '.txt');
  if (disk) {
    try { const v = fs.readFileSync(disk, 'utf8'); memo.set(key, v || null); return v || null; } catch {}
  }
  const v = extract(file);
  memo.set(key, v);
  if (disk) { try { fs.mkdirSync(cacheDir, { recursive: true }); fs.writeFileSync(disk, v || ''); } catch {} }
  return v;
}

module.exports = { iconOf };
