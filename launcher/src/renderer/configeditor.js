/* Slime Client – 2.28: the mod config editor (Mods → Installed → ⚙ Config). Lists the mod's files in the config
   folder. "Simple" shows every on/off, number and text setting it can find as a switch or a box – the file is changed
   line by line, so comments and order stay exactly as they were. "Text" is the whole file. The first version is kept as
   a backup, "Undo all changes" puts it back. */
(() => {
  const modal = $('#cfg-modal');
  if (!modal) return;
  const filesEl = $('#cfg-files'), simple = $('#cfg-simple'), area = $('#cfg-text'), saveBtn = $('#cfg-save'), stateEl = $('#cfg-state');
  let version = null, files = [], cur = null, text = '', saved = '', view = 'simple';

  // key = value  (toml, properties, cfg, ini; Forge's "B:name=true" too)  ·  "key": value  (json, json5)
  const KV = /^(\s*)((?:[BIDS]:)?"?[\w.\-$ ]{1,80}?"?)(\s*[=:]\s*)(true|false|-?\d+(?:\.\d+)?|"[^"\n]*"|'[^'\n]*')(\s*[,;]?\s*(?:(?:#|\/\/).*)?)$/;
  const SECTION = /^\s*(?:\[([^\]]+)\]|"?([\w.\- ]+)"?\s*[:=]\s*\{\s*)$/;
  const COMMENT = /^\s*(?:#|\/\/|;)\s?(.*)$/;

  function parse(t) {
    const lines = t.split('\n'), out = [];
    let section = '', note = [];
    lines.forEach((line, i) => {
      const s = SECTION.exec(line);
      if (s) { section = (s[1] || s[2] || '').trim(); note = []; return; }
      const c = COMMENT.exec(line);
      if (c && !KV.test(line)) { if (c[1].trim()) note.push(c[1].trim()); return; }
      const m = KV.exec(line);
      if (m) {
        const raw = m[4];
        const type = raw === 'true' || raw === 'false' ? 'bool' : /^-?\d/.test(raw) ? 'num' : 'str';
        const key = m[2].replace(/^[BIDS]:/, '').replace(/^"|"$/g, '').trim();
        out.push({ i, key, section, type, raw, note: note.slice(-2).join(' ').slice(0, 160) });
      }
      if (line.trim()) note = [];
    });
    return out;
  }
  const label = (k) => k.replace(/[_.-]+/g, ' ').replace(/([a-z])([A-Z])/g, '$1 $2').replace(/^./, (c) => c.toUpperCase());

  function setLine(i, value) {
    const lines = text.split('\n');
    const m = KV.exec(lines[i]);
    if (!m) return;
    lines[i] = m[1] + m[2] + m[3] + value + m[5];
    text = lines.join('\n');
    dirty();
  }
  function dirty() {
    saveBtn.disabled = text === saved;
    stateEl.textContent = text === saved ? '' : 'Not saved yet';
  }

  function renderSimple() {
    const q = $('#cfg-search').value.trim().toLowerCase();
    const list = parse(text).filter((s) => !q || [s.key, s.section, s.note].some((x) => x.toLowerCase().includes(q)));
    if (!list.length) {
      simple.innerHTML = `<div class="cfg-none">${q ? 'No setting matches that.' : 'No simple settings in this file – use <b>Text</b>.'}</div>`;
      return;
    }
    let last = null;
    simple.innerHTML = list.map((s) => {
      const head = s.section !== last ? `<div class="cfg-sec">${esc(label(s.section || 'General'))}</div>` : '';
      last = s.section;
      const quote = s.type === 'str' ? s.raw[0] : '';
      const ctl = s.type === 'bool' ? `<label class="switch-row"><input type="checkbox" data-i="${s.i}" ${s.raw === 'true' ? 'checked' : ''}><i class="switch"></i></label>`
        : s.type === 'num' ? `<input class="input cfg-in" type="number" step="any" data-i="${s.i}" value="${esc(s.raw)}">`
          : `<input class="input cfg-in" data-i="${s.i}" data-q="${esc(quote)}" value="${esc(s.raw.slice(1, -1))}">`;
      return `${head}<div class="cfg-row"><div><b>${esc(label(s.key))}</b>${s.note ? `<small>${esc(s.note)}</small>` : ''}</div>${ctl}</div>`;
    }).join('');
  }
  simple.addEventListener('change', (e) => {
    const el = e.target.closest('[data-i]');
    if (!el) return;
    const i = Number(el.dataset.i);
    if (el.type === 'checkbox') setLine(i, el.checked ? 'true' : 'false');
    else if (el.type === 'number') { if (el.value.trim() !== '' && Number.isFinite(Number(el.value))) setLine(i, el.value.trim()); }
    else { const q = el.dataset.q || '"'; setLine(i, q + el.value.replace(new RegExp(q === '"' ? '"' : "'", 'g'), '') + q); }
  });
  area.addEventListener('input', () => { text = area.value; dirty(); });
  $('#cfg-search').addEventListener('input', () => view === 'simple' && renderSimple());

  function setView(v) {
    view = v;
    $$('#cfg-view button').forEach((b) => b.classList.toggle('active', b.dataset.v === v));
    simple.classList.toggle('hidden', v !== 'simple');
    area.classList.toggle('hidden', v !== 'text');
    $('#cfg-search').closest('label').classList.toggle('hidden', v !== 'simple');
    if (v === 'text') area.value = text; else renderSimple();
  }
  $('#cfg-view').addEventListener('click', (e) => { const b = e.target.closest('button'); if (b) setView(b.dataset.v); });

  function renderFiles() {
    filesEl.innerHTML = files.map((f) => `<button class="${cur === f.path ? 'active' : ''}" data-p="${esc(f.path)}" title="${esc(f.path)}">${esc(f.path.split('/').pop())}${f.path.includes('/') ? `<small>${esc(f.path.split('/').slice(0, -1).join('/'))}</small>` : ''}</button>`).join('');
  }
  async function openFile(p) {
    if (text !== saved && !confirm('Your changes are not saved – drop them?')) return;
    try {
      const r = await api.mods.readConfig(version, p);
      cur = p; text = saved = r.text.replace(/\r\n/g, '\n');
      renderFiles(); dirty(); setView(parse(text).length ? view : 'text');
    } catch (e) { toast(cleanError(e), 'error'); }
  }
  filesEl.addEventListener('click', (e) => { const b = e.target.closest('[data-p]'); if (b) openFile(b.dataset.p); });

  saveBtn.addEventListener('click', async () => {
    saveBtn.classList.add('loading');
    try {
      await api.mods.writeConfig(version, cur, text);
      saved = text; dirty();
      toast('Saved – it is used the next time you play', 'ok');
    } catch (e) { toast(cleanError(e), 'error'); }
    finally { saveBtn.classList.remove('loading'); }
  });
  $('#cfg-restore').addEventListener('click', async () => {
    if (!cur || !confirm('Put this file back the way it was before you first changed it here?')) return;
    try {
      const r = await api.mods.restoreConfig(version, cur);
      text = saved = r.text.replace(/\r\n/g, '\n');
      dirty(); setView(view);
      toast('The old version is back', 'ok');
    } catch (e) { toast(cleanError(e), 'error'); }
  });
  function close() {
    if (text !== saved && !confirm('Your changes are not saved – close anyway?')) return;
    modal.classList.remove('open');
  }
  $('#cfg-close').addEventListener('click', close);
  modal.addEventListener('mousedown', (e) => { if (e.target === modal) close(); });

  async function open(v, file, title) {
    version = v; cur = null; text = saved = ''; files = [];
    $('#cfg-title').textContent = `${title} – settings`;
    $('#cfg-search').value = '';
    simple.innerHTML = '<div class="cfg-none">Looking for its config files…</div>';
    filesEl.innerHTML = '';
    dirty();
    modal.classList.add('open');
    try { files = await api.mods.configs(v, file); } catch (e) { files = []; toast(cleanError(e), 'error'); }
    if (!files.length) {
      simple.innerHTML = `<div class="cfg-none"><b>No config file yet</b>Most mods make theirs the first time the game starts with them – play once, then look again.</div>`;
      area.classList.add('hidden'); simple.classList.remove('hidden');
      return;
    }
    renderFiles();
    view = 'simple';
    openFile(files[0].path);
  }
  window.CFG = { open };
})();
