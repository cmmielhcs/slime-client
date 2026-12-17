// 2.30.1 partner bio: partners put a short line (max 32 characters – their Twitch name, say) above or below their
// nametag. Partners with Slime+ style it like the nametag: colour effect, two colours, motion, speed, bold, letters,
// icon and size. Lives in the Wardrobe's Badges tab; the preview is drawn with the nametag's own maths (ntColor /
// ntOffset in app.js), so it moves exactly like in the game.
(function () {
  const MAX = 32;
  const COLORS = [['solid', 'Solid'], ['gradient', 'Gradient'], ['rainbow', 'Rainbow'], ['metallic_gold', 'Gold'], ['metallic_silver', 'Silver'],
    ['pulse', 'Pulse'], ['glitch', 'Glitch'], ['fire', 'Fire'], ['ice', 'Ice'], ['toxic', 'Toxic'], ['ocean', 'Ocean'], ['sunset', 'Sunset'],
    ['galaxy', 'Galaxy'], ['neon', 'Neon'], ['candy', 'Candy'], ['white', 'White']];
  const FONTS = [['Minecraft', 'Minecraft'], ['Small Caps', 'Small Caps'], ['Wide', 'Wide'], ['Bubble', 'Bubble'], ['Upside Down', 'Upside Down']];
  const ICONS = [['None', 'None'], ['★', '★'], ['✦', '✦'], ['♥', '♥'], ['♫', '♫'], ['♪', '♪'], ['♬', '♬']];
  const PLAIN = { color: 'solid', motion: 'none', c1: '#D9C8FF', c2: '#B98CFF', bold: false, speed: 1, font: 'Minecraft', icon: 'None', size: 0.8 };
  const STYLED = { color: 'gradient', motion: 'wave', c1: '#9146FF', c2: '#FF4FD8', bold: true, speed: 1, font: 'Minecraft', icon: '★', size: 0.85 };
  let draft = null, frame = null;

  const me = () => (typeof user === 'function' ? user() : null);
  const plus = () => (typeof isPlus === 'function' ? isPlus() : false);
  const partner = () => Boolean(me() && me().partner);

  function fromAccount() {
    const b = (me() && me().bio) || null;
    return {
      text: (b && b.text) || '',
      pos: (b && b.pos) || 'below',
      style: { ...(plus() ? STYLED : PLAIN), ...((b && b.style) || {}) },
    };
  }

  // the mod's SlimeExtras.letters, in JS
  const SMALL = 'ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ', UPSIDE = 'ɐqɔpǝɟƃɥᴉɾʞlɯuodbɹsʇnʌʍxʎz';
  function letters(text, font) {
    if (!font || font === 'Minecraft') return text;
    let out = '';
    for (const ch of text) {
      const cp = ch.codePointAt(0), lower = cp >= 65 && cp <= 90 ? cp + 32 : cp;
      if (font === 'Small Caps') out += lower >= 97 && lower <= 122 ? SMALL[lower - 97] : ch;
      else if (font === 'Wide') out += cp === 32 ? '　' : cp > 32 && cp < 127 ? String.fromCodePoint(cp + 0xfee0) : ch;
      else if (font === 'Bubble') out += cp >= 65 && cp <= 90 ? String.fromCodePoint(0x24b6 + cp - 65) : cp >= 97 && cp <= 122 ? String.fromCodePoint(0x24d0 + cp - 97)
        : cp >= 49 && cp <= 57 ? String.fromCodePoint(0x2460 + cp - 49) : cp === 48 ? '⓪' : ch;
      else if (font === 'Upside Down') out += lower >= 97 && lower <= 122 ? UPSIDE[lower - 97] : ch === '!' ? '¡' : ch === '?' ? '¿' : ch;
      else out += ch;
    }
    return font === 'Upside Down' ? [...out].reverse().join('') : out;
  }
  const line = () => {
    const st = draft.style, t = letters(draft.text || 'twitch.tv/you', st.font);
    return st.icon && st.icon !== 'None' ? `${st.icon} ${t}` : t;
  };

  // ------------------------------------------------------------------ the editor
  function chips(list, key, cur) {
    return list.map(([id, label]) => `<button class="${cur === id ? 'active' : ''}" data-k="${key}" data-v="${esc(id)}">${esc(label)}</button>`).join('');
  }

  function render() {
    const root = $('#bio-editor');
    if (!partner()) { hide(); return; }
    if (!draft) draft = fromAccount();
    const st = draft.style, p = plus(), saved = (me() && me().bio) || null;
    root.classList.remove('hidden');
    root.innerHTML = `
      <div class="bio-head">
        <span class="bio-badge" id="bio-badge"></span>
        <div><b>Partner bio</b><span>A short line above or below your name – your Twitch name, for example. Everyone using Slime Client sees it.</span></div>
      </div>
      <div class="bio-input">
        <input id="bio-text" maxlength="${MAX}" spellcheck="false" placeholder="twitch.tv/yourname" value="${esc(draft.text)}" />
        <span class="bio-count${[...draft.text].length >= MAX ? ' full' : ''}" id="bio-count">${[...draft.text].length}/${MAX}</span>
      </div>
      <div class="nt-group"><h5>Position</h5><div class="nt-chips">${chips([['above', 'Above my name'], ['below', 'Below my name']], 'pos', draft.pos)}</div></div>
      <div class="bio-style${p ? '' : ' locked'}">
        ${p ? '' : `<div class="bio-lock"><b>Style it with Slime+</b><span>Colours, animations, letters and icons for your bio – like your nametag.</span><button class="btn btn-gold" id="bio-plus">Get Slime+</button></div>`}
        <div class="nt-group"><h5>Color</h5><div class="nt-chips">${chips(COLORS, 'color', st.color)}</div></div>
        <div class="nt-group"><h5>Motion</h5><div class="nt-chips">${chips(NT_MOTIONS, 'motion', st.motion)}</div></div>
        <div class="nt-group"><h5>Letters</h5><div class="nt-chips">${chips(FONTS, 'font', st.font)}</div></div>
        <div class="nt-group"><h5>Icon</h5><div class="nt-chips bio-icons">${chips(ICONS, 'icon', st.icon)}</div></div>
        <div class="nt-row">
          <label class="nt-color"><span>Color 1</span><input type="color" id="bio-c1" value="${st.c1.toLowerCase()}" /></label>
          <label class="nt-color"><span>Color 2</span><input type="color" id="bio-c2" value="${st.c2.toLowerCase()}" /></label>
          <label class="switch-row"><span>Bold</span><input type="checkbox" id="bio-bold" ${st.bold ? 'checked' : ''} /><i class="switch"></i></label>
          <label class="nt-speed"><span>Speed <b>${Number(st.speed).toFixed(2)}×</b></span><input type="range" class="range" id="bio-speed" min="0.25" max="3" step="0.25" value="${st.speed}" style="--p:${((st.speed - 0.25) / 2.75) * 100}%" /></label>
          <label class="nt-speed"><span>Size <b>${Math.round(st.size * 100)}%</b></span><input type="range" class="range" id="bio-size" min="0.5" max="1.2" step="0.05" value="${st.size}" style="--p:${((st.size - 0.5) / 0.7) * 100}%" /></label>
        </div>
      </div>
      <div class="bio-obs">
        <div><b>OBS overlay</b><span>A small animated "Download Slime Client" card for your stream. Add it as a Browser Source (460 × 140).</span></div>
        <button class="btn btn-ghost" id="bio-obs">Copy link</button>
      </div>
      <div class="nt-actions">
        <button class="btn btn-ghost" id="bio-remove" ${saved ? '' : 'disabled'}>Remove</button>
        <button class="btn btn-accent" id="bio-save"><span>Save bio</span><i class="spinner"></i></button>
      </div>`;
    if (typeof badgeEl === 'function') badgeEl($('#bio-badge'), 'partner');
    const text = $('#bio-text');
    text.addEventListener('input', () => {
      let v = text.value.replace(/[\u0000-\u001F§]/g, '');
      if ([...v].length > MAX) v = [...v].slice(0, MAX).join('');
      if (v !== text.value) text.value = v;
      draft.text = v;
      const n = [...v].length;
      $('#bio-count').textContent = `${n}/${MAX}`;
      $('#bio-count').classList.toggle('full', n >= MAX);
      preview(true);
    });
    text.addEventListener('keydown', (e) => { if (e.key === 'Enter') save(); });
    for (const b of root.querySelectorAll('.nt-chips button')) {
      b.addEventListener('click', () => {
        if (b.dataset.k === 'pos') draft.pos = b.dataset.v;
        else draft.style = { ...draft.style, [b.dataset.k]: b.dataset.v };
        render();
      });
    }
    const set = (id, k, f) => $(id).addEventListener('input', (e) => { draft.style = { ...draft.style, [k]: f(e.target) }; if (k === 'speed' || k === 'size') render(); else preview(true); });
    set('#bio-c1', 'c1', (t) => t.value.toUpperCase());
    set('#bio-c2', 'c2', (t) => t.value.toUpperCase());
    set('#bio-bold', 'bold', (t) => t.checked);
    set('#bio-speed', 'speed', (t) => Number(t.value));
    set('#bio-size', 'size', (t) => Number(t.value));
    const gp = $('#bio-plus');
    if (gp) gp.addEventListener('click', () => { go('shop'); openBuy('plus'); });
    $('#bio-obs').addEventListener('click', async () => {
      const n = (me() && me().name) || '';
      const url = `https://slimeclient.fly.dev/obs${n ? `?name=${encodeURIComponent(n)}` : ''}`;
      try { await navigator.clipboard.writeText(url); toast('OBS overlay link copied – paste it into a Browser Source', 'ok'); }
      catch { toast(url); }
    });
    $('#bio-save').addEventListener('click', save);
    $('#bio-remove').addEventListener('click', remove);
    preview(true);
  }

  async function save() {
    const btn = $('#bio-save');
    const text = (draft.text || '').trim();
    if (!text) return toast('Write your bio first – up to 32 characters.', 'error');
    btn.classList.add('loading');
    try {
      state.account = await api.account.bio({ text, pos: draft.pos, ...(plus() ? { style: draft.style } : {}) });
      draft = fromAccount();
      toast(`Bio saved – everyone sees it ${draft.pos} your name`, 'ok');
      render();
    } catch (e) {
      toast(cleanError(e), 'error');
    } finally {
      btn.classList.remove('loading');
    }
  }

  async function remove() {
    try {
      state.account = await api.account.bio({ text: '' });
      draft = fromAccount();
      toast('Bio removed');
      render();
    } catch (e) {
      toast(cleanError(e), 'error');
    }
  }

  // ------------------------------------------------------------------ the preview (over / under the name on the stage)
  function preview(rebuild) {
    const el = $('#nt-bio'), stage = $('#nametag-stage');
    if (!el || !draft) return;
    el.classList.remove('hidden');
    stage.classList.toggle('bio-below', draft.pos === 'below');
    const st = { ...draft.style };
    el.classList.toggle('placeholder', !draft.text);
    if (rebuild || el.dataset.text !== line()) {
      el.dataset.text = line();
      el.innerHTML = [...line()].map((c) => `<i>${c === ' ' ? '&nbsp;' : esc(c)}</i>`).join('');
    }
    // up to 32 characters: long lines get smaller so they stay inside the stage (in game they're simply wider)
    const n = [...line()].length;
    el.style.fontSize = `${Math.round(30 * st.size * Math.min(1, 18 / Math.max(18, n)))}px`;
    el.style.fontWeight = st.bold ? 900 : 600;
    if (!frame) animate();
  }

  function animate() {
    const loop = () => {
      const el = $('#nt-bio');
      if (!el || el.classList.contains('hidden') || !$('#page-wardrobe').classList.contains('active') || !draft) { frame = null; return; }
      const st = draft.style, spans = el.querySelectorAll('i'), t = (performance.now() / 1000) % 1e6, px = 4.5 * st.size;
      spans.forEach((s, i) => {
        const [r, g, b] = ntColor(st, i, spans.length, t), [dx, dy, sc] = ntOffset(st, i, t, spans.length);
        s.style.color = `rgb(${r},${g},${b})`;
        s.style.transform = `translate(${dx * px}px, ${dy * px}px) scale(${sc})`;
      });
      frame = requestAnimationFrame(loop);
    };
    frame = requestAnimationFrame(loop);
  }

  function hide() {
    const r = $('#bio-editor'), el = $('#nt-bio');
    if (r) r.classList.add('hidden');
    if (el) el.classList.add('hidden');
    const stage = $('#nametag-stage');
    if (stage) stage.classList.remove('bio-below');
  }

  window.BIO = { render, hide, letters, reset() { draft = null; } };
})();
