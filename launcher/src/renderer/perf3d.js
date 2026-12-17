/* Slime Client – 2.41 Low launcher performance for every 3D skin preview (skinview3d). Loaded right after the
   skinview3d bundle, before anything makes a viewer.
   In Low a viewer only draws when something changes – a skin or cape loads, it is resized, or you drag it – and stands
   still otherwise (a turning 3D model was the biggest cost of the launcher on weak PCs). Normal/High: untouched. */
(() => {
  if (!window.skinview3d || !window.Perf) return;
  const Orig = skinview3d.SkinViewer;
  const viewers = new Set();
  const low = () => Perf.low();

  /** let the viewer draw for a moment (so textures that just loaded show up), then stand still again */
  function pulse(v, ms = 700) {
    if (!low() || v.__slimeDisposed) return;
    // a still model faces you (it would otherwise stop wherever the turning was)
    if (v.autoRotate) { v.__slimeAuto = true; v.autoRotate = false; if (v.playerWrapper) v.playerWrapper.rotation.y = 0; }
    v.renderPaused = false;
    clearTimeout(v.__slimeHold);
    v.__slimeHold = setTimeout(() => { if (low() && !v.__slimeDrag) v.renderPaused = true; }, ms);
  }

  class SlimeViewer extends Orig {
    constructor(opts) {
      super(opts);
      viewers.add(this);
      const c = this.canvas;
      if (c) {
        c.addEventListener('pointerdown', () => { this.__slimeDrag = true; pulse(this, 60000); });
        const up = () => { if (this.__slimeDrag) { this.__slimeDrag = false; pulse(this, 500); } };
        window.addEventListener('pointerup', up);
        c.addEventListener('wheel', () => pulse(this, 500), { passive: true });
      }
      pulse(this, 1500);
    }
    dispose() { this.__slimeDisposed = true; viewers.delete(this); return super.dispose(); }
  }
  // whatever changes the picture draws once more
  for (const m of ['loadSkin', 'loadCape', 'loadEars', 'loadPanorama', 'loadBackground', 'setSize', 'resetSkin', 'resetCape', 'resetCameraPose']) {
    if (typeof Orig.prototype[m] !== 'function') continue;
    SlimeViewer.prototype[m] = function (...a) {
      const r = Orig.prototype[m].apply(this, a);
      pulse(this);
      if (r && typeof r.then === 'function') r.then(() => pulse(this), () => {});
      return r;
    };
  }
  skinview3d.SkinViewer = SlimeViewer;

  Perf.on((m) => {
    for (const v of viewers) {
      if (m === 'low') pulse(v, 300);
      else { clearTimeout(v.__slimeHold); if (v.__slimeAuto) { v.autoRotate = true; v.__slimeAuto = false; } v.renderPaused = false; }
    }
  });
})();
