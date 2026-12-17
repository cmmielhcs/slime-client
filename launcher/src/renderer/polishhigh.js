/* Slime Client – 2.41 High launcher performance: the parts of the extra polish that need JavaScript (the looks are in
   perf.css). Does nothing unless Settings → Launcher performance is High.
   - a light that follows the mouse over the launcher (#hi-glow) and over the card under it (--mx / --my)
   - cards that come in one after another when a page opens or a list is filled */
(() => {
  const CARDS = '.card, .cos-card, .shop-item, .mod-card, .pack-card';
  const on = () => window.Perf && Perf.high() && !matchMedia('(prefers-reduced-motion: reduce)').matches;

  const glow = document.createElement('div');
  glow.id = 'hi-glow';
  glow.setAttribute('aria-hidden', 'true');
  const bg = document.getElementById('bg');
  if (bg) bg.after(glow); else document.body.prepend(glow);

  // ------------------------------------------------------------------ the mouse light (one style write per frame)
  let mx = 0, my = 0, card = null, queued = false;
  function paint() {
    queued = false;
    glow.style.setProperty('--gx', `${mx}px`);
    glow.style.setProperty('--gy', `${my}px`);
    if (card && card.isConnected) {
      const r = card.getBoundingClientRect();
      card.style.setProperty('--mx', `${mx - r.left}px`);
      card.style.setProperty('--my', `${my - r.top}px`);
    }
  }
  document.addEventListener('pointermove', (e) => {
    if (!on()) return;
    mx = e.clientX; my = e.clientY;
    card = e.target.closest ? e.target.closest(CARDS) : null;
    if (!queued) { queued = true; requestAnimationFrame(paint); }
  }, { passive: true });

  // ------------------------------------------------------------------ cards come in one after another
  function stagger(list) {
    let i = 0;
    for (const el of list) {
      if (el.classList.contains('hi-in') || !el.getClientRects().length) continue;
      const r = el.getBoundingClientRect();
      if (r.top > innerHeight + 40 || r.bottom < -40) continue; // only what you see; the rest is just there
      el.style.setProperty('--hi-i', String(i++));
      el.classList.add('hi-in');
      el.addEventListener('animationend', function done(ev) {
        if (ev.target !== el) return;
        el.classList.remove('hi-in');
        el.removeEventListener('animationend', done);
      });
    }
  }
  // a page that turns active: its cards
  const pages = document.querySelectorAll('.page');
  const pageObs = new MutationObserver((recs) => {
    if (!on()) return;
    for (const r of recs) {
      const p = r.target;
      if (p.classList.contains('active') && !(r.oldValue || '').split(/\s+/).includes('active')) {
        requestAnimationFrame(() => stagger(p.querySelectorAll(CARDS)));
      }
    }
  });
  pages.forEach((p) => pageObs.observe(p, { attributes: true, attributeFilter: ['class'], attributeOldValue: true }));
  // cards added to a list later (shop, mods, packs …): collected and run once per frame
  let fresh = [], freshQueued = false;
  const addObs = new MutationObserver((recs) => {
    if (!on()) return;
    for (const r of recs) {
      for (const n of r.addedNodes) {
        if (n.nodeType !== 1) continue;
        if (n.matches(CARDS)) fresh.push(n);
        else if (n.querySelectorAll && n.childElementCount) fresh.push(...n.querySelectorAll(CARDS));
      }
    }
    if (fresh.length && !freshQueued) {
      freshQueued = true;
      requestAnimationFrame(() => { freshQueued = false; const list = fresh; fresh = []; stagger(list.slice(0, 60)); });
    }
  });
  const main = document.querySelector('main') || document.body;
  addObs.observe(main, { childList: true, subtree: true });

  if (window.Perf) Perf.on((m) => {
    if (m !== 'high') document.querySelectorAll('.hi-in').forEach((el) => el.classList.remove('hi-in'));
    else { const p = document.querySelector('.page.active'); if (p) stagger(p.querySelectorAll(CARDS)); }
  });
})();
