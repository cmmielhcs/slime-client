// Read-only SQLite access for other launchers' databases (the Modrinth App keeps its profiles in app.db).
// sql.js (SQLite compiled to WebAssembly) opens an in-memory copy, so the other launcher's file is never
// locked or written. A database in WAL mode keeps its newest changes in "<db>-wal" until a checkpoint;
// those committed pages are laid over the copy here so freshly made profiles show up too.
const fs = require('fs');
const path = require('path');

let sqlPromise = null;
function sqlJs() {
  if (!sqlPromise) {
    const initSqlJs = require('sql.js');
    const wasm = path.join(path.dirname(require.resolve('sql.js')), 'sql-wasm.wasm');
    sqlPromise = initSqlJs({ wasmBinary: fs.readFileSync(wasm) });
  }
  return sqlPromise;
}

/** Lays the committed frames of a WAL file over the database bytes (https://sqlite.org/fileformat.html#the_write_ahead_log). */
function applyWal(db, wal) {
  if (!wal || wal.length < 32) return db;
  const magic = wal.readUInt32BE(0);
  if (magic !== 0x377f0682 && magic !== 0x377f0683) return db;
  const pageSize = wal.readUInt32BE(8) || 65536;
  const salt1 = wal.readUInt32BE(16), salt2 = wal.readUInt32BE(20);
  const pending = new Map(); // page -> frame offset, since the last commit
  const committed = new Map();
  let dbPages = Math.ceil(db.length / pageSize);
  for (let off = 32; off + 24 + pageSize <= wal.length; off += 24 + pageSize) {
    if (wal.readUInt32BE(off + 8) !== salt1 || wal.readUInt32BE(off + 12) !== salt2) break; // old frames from an earlier cycle
    pending.set(wal.readUInt32BE(off), off + 24);
    const commitSize = wal.readUInt32BE(off + 4);
    if (commitSize) {
      for (const [pg, at] of pending) committed.set(pg, at);
      pending.clear();
      dbPages = commitSize;
    }
  }
  if (!committed.size) return db;
  const out = Buffer.alloc(dbPages * pageSize);
  db.copy(out, 0, 0, Math.min(db.length, out.length));
  for (const [pg, at] of committed) if (pg <= dbPages) wal.copy(out, (pg - 1) * pageSize, at, at + pageSize);
  return out;
}

/** Runs one SELECT on a copy of the database file and returns the rows as objects. */
async function query(file, sql) {
  const SQL = await sqlJs();
  let bytes = fs.readFileSync(file);
  try { bytes = applyWal(bytes, fs.readFileSync(file + '-wal')); } catch {}
  // a WAL-mode header (read/write version 2) would make SQLite look for the -wal file: switch the copy to rollback mode
  if (bytes[18] === 2) { bytes[18] = 1; bytes[19] = 1; }
  const db = new SQL.Database(bytes);
  try {
    const res = db.exec(sql);
    if (!res.length) return [];
    const { columns, values } = res[0];
    return values.map((v) => Object.fromEntries(columns.map((c, i) => [c, v[i]])));
  } finally {
    db.close();
  }
}

module.exports = { query };
