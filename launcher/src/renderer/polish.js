/* Slime Client – small motion everywhere: a soft ripple in the theme colour where you click a button or card, and cards
   that lean a little toward the mouse. Purely visual: it never stops a click or changes what an element does. */
(function () {
  const reduce = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (reduce) return;
  const CLICKABLE = '.btn, .icon-btn, .rail-btn, .seg button, .cos-card, .shop-item, .pack-card, .mod-card, .install-btn, .skin-btn, .switch-row, .import-option, .chip, .nt-chips button';
  const TILT = '.cos-card, .shop-item, .pack-card';

  const low = () => Boolean(window.Perf && Perf.low()); // Low launcher performance: no ripples, no leaning cards
  document.addEventListener('pointerdown', (e) => {
    if (e.button !== 0 || low()) return;
    const el = e.target.closest(CLICKABLE);
    if (!el || el.disabled || el.closest('#capri-breach, #celebrate')) return;
    const r = el.getBoundingClientRect();
    const size = Math.max(r.width, r.height) * 2.2;
    const dot = document.createElement('span');
    dot.className = 'fx-ripple';
    dot.style.cssText = `width:${size}px;height:${size}px;left:${e.clientX - r.left - size / 2}px;top:${e.clientY - r.top - size / 2}px`;
    // the ripple needs a positioned, clipped parent; only add that when the element has none
    const cs = getComputedStyle(el);
    if (cs.position === 'static') el.classList.add('fx-host');
    if (cs.overflow === 'visible') el.classList.add('fx-clip');
    el.append(dot);
    setTimeout(() => dot.remove(), 650);
  }, true);

  // cards lean toward the mouse (CSS `rotate` property, so the cards' own transform animations stay untouched)
  let tilted = null;
  document.addEventListener('pointermove', (e) => {
    if (low()) { if (tilted) { tilted.style.rotate = ''; tilted = null; } return; }
    const el = e.target.closest && e.target.closest(TILT);
    if (tilted && tilted !== el) { tilted.style.rotate = ''; tilted = null; }
    if (!el) return;
    const r = el.getBoundingClientRect();
    const x = (e.clientX - r.left) / r.width - 0.5, y = (e.clientY - r.top) / r.height - 0.5;
    const k = el.classList.contains('pack-card') ? 1.2 : 5;
    el.style.rotate = `${(-y).toFixed(3)} ${x.toFixed(3)} 0 ${k}deg`;
    el.style.setProperty('--mx', `${((x + 0.5) * 100).toFixed(1)}%`);
    el.style.setProperty('--my', `${((y + 0.5) * 100).toFixed(1)}%`);
    tilted = el;
  }, { passive: true });
  document.addEventListener('pointerleave', () => { if (tilted) { tilted.style.rotate = ''; tilted = null; } });
})();
