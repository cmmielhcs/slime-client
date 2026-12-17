/* Slime Client – 2.38 languages: English (as written in the code), Deutsch, Español, Français.
   The launcher is written in English; lang/<id>.json maps each English text to its translation ("{0}" stands for a
   number or name inside a sentence). Every text on screen – also the ones made later by code, toasts, tooltips and
   placeholders – is translated as it appears, and switching the language puts the English back and translates again. */
(() => {
  const LANGS = ['en', 'de', 'es', 'fr'];
  const ATTRS = ['title', 'placeholder', 'data-tip', 'aria-label', 'data-tooltip'];
  const SKIP = new Set(['SCRIPT', 'STYLE', 'TEXTAREA', 'CODE', 'PRE', 'CANVAS', 'SVG', 'svg']);
  let lang = 'en', dict = null, pats = [];
  const cache = {};
  const textRec = new WeakMap(); // Text node → { en, out }
  const attrRec = new WeakMap(); // Element → { [attr]: { en, out } }

  async function load(id) {
    if (id === 'en') return null;
    if (!cache[id]) {
      try { cache[id] = await (await fetch(`lang/${id}.json`)).json(); } catch { cache[id] = {}; }
    }
    return cache[id];
  }
  const reEsc = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  function compile(d) {
    pats = [];
    for (const [k, v] of Object.entries(d || {})) {
      if (!/\{\d\}/.test(k)) continue;
      const parts = k.split(/(\{\d\})/);
      const order = [];
      const re = new RegExp('^' + parts.map((p) => { const m = /^\{(\d)\}$/.exec(p); if (m) { order.push(+m[1]); return '([^·]+?)'; } return reEsc(p); }).join('') + '$', 's');
      const lit = parts.filter((p) => !/^\{\d\}$/.test(p)).sort((a, b) => b.length - a.length)[0] || '';
      pats.push({ re, order, v, lit, all: parts.filter((p) => !/^\{\d\}$/.test(p)).join('').length });
    }
    pats.sort((a, b) => b.lit.length - a.lit.length || b.all - a.all); // the most specific pattern first
  }

  /** The translation of one English text (the text itself when there is none). */
  function t(s) {
    if (!dict || s == null) return s;
    const str = String(s), key = str.trim();
    if (!key || key.length > 600) return str;
    let v = dict[key];
    if (v == null && /[a-z]/i.test(key)) {
      for (const p of pats) {
        if (p.lit && !key.includes(p.lit)) continue;
        const m = p.re.exec(key);
        if (!m) continue;
        const vals = [];
        p.order.forEach((n, i) => { vals[n] = m[i + 1]; });
        v = p.v.replace(/\{(\d)\}/g, (_, n) => { const x = vals[+n]; return x == null ? '' : (dict[x.trim()] != null ? dict[x.trim()] : x); });
        break;
      }
    }
    // "name · 7 days ago": two texts joined with " · " – translate each part
    if ((v == null || v === '') && key.includes(' · ')) {
      const parts = key.split(' · '), done = parts.map((p) => t(p));
      if (done.some((p, i) => p !== parts[i])) v = done.join(' · ');
    }
    if (v == null || v === '') return str;
    return key === str ? v : str.replace(key, v);
  }

  // ------------------------------------------------------------------ the page
  const skipped = (el) => { for (let e = el; e && e !== document.body; e = e.parentElement) { if (SKIP.has(e.tagName) || (e.classList && e.classList.contains('no-i18n')) || e.isContentEditable) return true; } return false; };

  function doText(n) {
    const rec = textRec.get(n), cur = n.data;
    let en = cur;
    if (rec && cur === rec.out) en = rec.en; // ours: translate the English again
    if (!/[A-Za-z]/.test(en)) { if (rec) textRec.delete(n); return; }
    const out = dict ? t(en) : en;
    textRec.set(n, { en, out });
    if (out !== cur) n.data = out;
  }
  function doAttrs(el) {
    if (!el.getAttribute) return;
    for (const a of ATTRS) {
      if (!el.hasAttribute(a)) continue;
      let recs = attrRec.get(el);
      const cur = el.getAttribute(a), rec = recs && recs[a];
      const en = rec && cur === rec.out ? rec.en : cur;
      if (!/[A-Za-z]/.test(en)) continue;
      const out = dict ? t(en) : en;
      if (!recs) attrRec.set(el, (recs = {}));
      recs[a] = { en, out };
      if (out !== cur) el.setAttribute(a, out);
    }
  }
  function walk(root) {
    if (!root) return;
    if (root.nodeType === 3) { if (!skipped(root.parentElement)) doText(root); return; }
    if (root.nodeType !== 1 || skipped(root)) return;
    doAttrs(root);
    const w = document.createTreeWalker(root, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT, {
      acceptNode: (n) => (n.nodeType === 1 ? (SKIP.has(n.tagName) || (n.classList && n.classList.contains('no-i18n')) || n.isContentEditable ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT) : NodeFilter.FILTER_ACCEPT),
    });
    let n;
    while ((n = w.nextNode())) { if (n.nodeType === 3) doText(n); else doAttrs(n); }
  }

  let observer = null, busy = false;
  function watch() {
    if (observer) return;
    observer = new MutationObserver((list) => {
      if (busy || !dict) return;
      busy = true;
      try {
        for (const m of list) {
          if (m.type === 'characterData') { if (!skipped(m.target.parentElement)) doText(m.target); }
          else if (m.type === 'attributes') { if (!skipped(m.target)) doAttrs(m.target); }
          else for (const a of m.addedNodes) walk(a);
        }
      } finally { busy = false; }
    });
    observer.observe(document.documentElement, { subtree: true, childList: true, characterData: true, attributes: true, attributeFilter: ATTRS });
  }

  async function set(id) {
    const next = LANGS.includes(id) ? id : 'en';
    const d = await load(next);
    lang = next; dict = d; compile(d);
    document.documentElement.lang = next;
    busy = true;
    try { walk(document.body); } finally { busy = false; }
    watch();
    document.dispatchEvent(new CustomEvent('slime-lang', { detail: next }));
    return next;
  }

  // ------------------------------------------------------------------ Settings → Language
  const NAMES = { en: 'English', de: 'Deutsch', es: 'Español', fr: 'Français' };
  function card() {
    const grid = document.querySelector('#page-settings .settings-grid');
    if (!grid || document.getElementById('lang-card')) return false;
    const el = document.createElement('div');
    el.className = 'card setting-card';
    el.id = 'lang-card';
    el.innerHTML = `<div class="sc-head"><div class="sc-icon"><svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c2.5 2.6 3.8 5.6 3.8 9s-1.3 6.4-3.8 9c-2.5-2.6-3.8-5.6-3.8-9S9.5 5.6 12 3"/></svg></div>
        <div><h3>Language</h3><p>The launcher, Minecraft and the Slime Client modules in-game.</p></div></div>
      <div class="lang-row no-i18n">${LANGS.map((l) => `<button class="lang-btn${l === lang ? ' on' : ''}" data-l="${l}">${NAMES[l]}</button>`).join('')}</div>`;
    grid.prepend(el);
    el.addEventListener('click', async (e) => {
      const b = e.target.closest('[data-l]');
      if (!b) return;
      await set(b.dataset.l);
      el.querySelectorAll('.lang-btn').forEach((x) => x.classList.toggle('on', x.dataset.l === lang));
      if (typeof saveSettings === 'function') await saveSettings({ lang, gameLang: lang, gameLangAt: Date.now() });
      if (typeof toast === 'function') toast(t('Language changed. Minecraft switches the next time you press Play.'), 'ok');
    });
    walk(el);
    return true;
  }
  const wait = setInterval(() => { if (card()) clearInterval(wait); }, 600);

  // 2.38: a language picked in the game switches the launcher (the main process already saved it)
  if (window.slime && slime.lang && slime.lang.onChange) {
    slime.lang.onChange(async (id) => {
      await set(id);
      document.querySelectorAll('#lang-card .lang-btn').forEach((x) => x.classList.toggle('on', x.dataset.l === lang));
      if (typeof toast === 'function') toast(t('The launcher now speaks the language you picked in Minecraft.'), 'ok');
    });
  }

  window.I18N = { set, t, apply: (root) => { if (dict) { busy = true; try { walk(root); } finally { busy = false; } } }, lang: () => lang, langs: () => LANGS.slice() };
})();
