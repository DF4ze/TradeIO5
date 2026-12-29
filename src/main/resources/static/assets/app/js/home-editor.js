/* Accueil personnalisable : mode édition (déplacer, redimensionner S / M / L, retirer), catalogue en tiroir, glisser animé (Pointer Events + FLIP).
   Le layout est une liste ordonnée ; la grille CSS dense réassemble les widgets, FLIP anime le réassemblage. Enregistré au « Terminé » seulement.
   Accessible : poignée focusable (flèches ↑ ↓ ← → = monter / descendre), annonces aria-live, mouvement réduit respecté. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h;
  const L = TIO.homeLayout;
  const FLIP_MS = 220, LONG_PRESS_MS = 550, SWAP_GAP_MS = 110;

  let home = null, state = null, grid = null;
  let editBtn = null, bar = null, drawer = null, live = null;
  const HINT_URL = '/api/user/ui-prefs/home.touchHint';
  let hint = null, hintNeeded = false;
  let snapshot = null, undo = null, undoTimer = null, lastFocus = null;

  const reduced = () => !!(g.matchMedia && g.matchMedia('(prefers-reduced-motion: reduce)').matches);
  const tiles = () => Array.from(grid.children).filter((c) => c.classList.contains('hw') && !c.classList.contains('hw--ph') && !c.classList.contains('hw-empty'));
  const titleOf = (id) => home.BY_ID[id].title;
  const announce = (text) => { live.textContent = ''; g.setTimeout(() => { live.textContent = text; }, 30); };

  /** FLIP : mémorise la position des tuiles, applique `mutate`, puis fait glisser chaque tuile déplacée de son ancienne vers sa nouvelle place. */
  function flip(mutate) {
    const items = Array.from(grid.children).filter((c) => !c.classList.contains('hw--drag'));
    const before = new Map(items.map((c) => [c, c.getBoundingClientRect()]));
    mutate();
    if (reduced()) return;
    items.forEach((c) => {
      if (!c.isConnected || !c.animate) return;
      const a = before.get(c), b = c.getBoundingClientRect();
      const dx = a.left - b.left, dy = a.top - b.top;
      if (Math.abs(dx) < 1 && Math.abs(dy) < 1) return;
      c.animate([{ transform: 'translate(' + dx + 'px,' + dy + 'px)' }, { transform: 'none' }], { duration: FLIP_MS, easing: 'cubic-bezier(.2,.8,.2,1)' });
    });
  }

  /** L'ordre du DOM fait foi après un déplacement : on le reporte dans le layout. */
  function syncOrder() {
    state.widgets = tiles().map((t) => home.entry(t.dataset.id)).filter(Boolean);
  }

  // ---------- surcouche d'édition d'une tuile ----------
  function decorate(tile) {
    if (tile.querySelector(':scope > .hw-edit')) return;
    const id = tile.dataset.id, def = home.BY_ID[id];
    const grip = h('button', { class: 'hw-grip', type: 'button', 'aria-label': 'Déplacer ' + def.title + ' (flèches pour monter ou descendre)', title: 'Glisser pour déplacer' }, '⋮⋮');
    grip.addEventListener('keydown', (e) => keyMove(e, tile, grip));
    const del = h('button', { class: 'hw-del', type: 'button', 'aria-label': 'Retirer ' + def.title, title: 'Retirer de l\'accueil' }, '✕');
    del.addEventListener('click', () => removeTile(tile));
    const seg = def.sizes.length > 1 ? h('div', { class: 'seg', role: 'group', 'aria-label': 'Taille de ' + def.title }) : null;
    if (seg) {
      def.sizes.forEach((sz) => {
        const b = h('button', { type: 'button', 'aria-pressed': String(sz === tile.dataset.size), 'aria-label': home.SIZE_LABEL[sz], title: home.SIZE_LABEL[sz] }, sz);
        b.addEventListener('click', () => resize(tile, sz));
        seg.appendChild(b);
      });
    }
    const ov = h('div', { class: 'hw-edit' }, h('div', { class: 'hw-edit-top' }, grip, h('span', { class: 'hw-name' }, def.title), del), seg ? h('div', { class: 'hw-edit-size' }, seg) : null);
    // les commandes ne lancent pas un glisser ; la souris glisse depuis toute la surface, le tactile depuis la poignée seule (le défilement reste possible)
    [del, seg].forEach((el) => { if (el) el.addEventListener('pointerdown', (e) => e.stopPropagation()); });
    ov.addEventListener('pointerdown', (e) => {
      if (e.button !== undefined && e.button !== 0) return;
      if (e.pointerType !== 'mouse' && !e.target.closest('.hw-grip')) return;
      startDrag(e, tile);
    });
    tile.appendChild(ov);
  }
  const decorateAll = () => tiles().forEach(decorate);
  const undecorateAll = () => tiles().forEach((t) => { const ov = t.querySelector(':scope > .hw-edit'); if (ov) ov.remove(); });

  function refreshSeg(tile) {
    tile.querySelectorAll('.hw-edit .seg button').forEach((b) => b.setAttribute('aria-pressed', String(b.textContent === tile.dataset.size)));
  }

  function resize(tile, size) {
    const id = tile.dataset.id;
    if (tile.dataset.size === size) return;
    state.widgets = L.resized(state.widgets, id, size);
    flip(() => { home.rebuildTile(tile, home.entry(id)); });
    refreshSeg(tile);
    announce(titleOf(id) + ' : taille ' + home.SIZE_LABEL[size].toLowerCase());
  }

  // ---------- retirer / annuler ----------
  function removeTile(tile) {
    const id = tile.dataset.id, idx = state.widgets.findIndex((w) => w.id === id);
    if (idx < 0) return;
    const entry = state.widgets[idx];
    const gone = () => {
      flip(() => tile.remove());
      state.widgets = L.without(state.widgets, id);
      if (!state.widgets.length) { home.renderAll(); }
    };
    if (reduced() || !tile.animate) gone();
    else tile.animate([{ opacity: 1, transform: 'scale(1)' }, { opacity: 0, transform: 'scale(.94)' }], { duration: 150, easing: 'ease-in' }).finished.then(gone, gone);
    undo = { entry, idx };
    undoToast('« ' + titleOf(id) + ' » retiré');
    announce(titleOf(id) + ' retiré de l\'accueil');
  }
  function undoToast(text) {
    g.clearTimeout(undoTimer);
    document.querySelectorAll('.toast').forEach((t) => t.remove());
    const btn = h('button', { class: 'btn', type: 'button' }, 'Annuler');
    const t = h('div', { class: 'toast toast--undo', role: 'status' }, text, btn);
    btn.addEventListener('click', () => { t.remove(); restore(); });
    document.body.appendChild(t);
    undoTimer = g.setTimeout(() => { t.remove(); undo = null; }, 5000);
  }
  function restore() {
    if (!undo) return;
    const { entry, idx } = undo; undo = null;
    if (!state.widgets.length) { state.widgets = [entry]; home.renderAll(); decorateAll(); return; }
    state.widgets.splice(Math.min(idx, state.widgets.length), 0, entry);
    insertTile(entry, idx);
  }
  /** Insère une tuile construite à la position `idx` du layout (annulation d'un retrait, ajout depuis le catalogue). */
  function insertTile(entry, idx) {
    const tile = home.buildTile(entry);
    const ref = tiles()[idx] || null;
    flip(() => { grid.insertBefore(tile, ref); decorate(tile); });
    tile.classList.add('hw--new');
    g.setTimeout(() => tile.classList.remove('hw--new'), 1400);
    tile.scrollIntoView({ behavior: reduced() ? 'auto' : 'smooth', block: 'nearest' });
    return tile;
  }

  // ---------- clavier ----------
  function keyMove(e, tile, grip) {
    const back = e.key === 'ArrowUp' || e.key === 'ArrowLeft', fwd = e.key === 'ArrowDown' || e.key === 'ArrowRight';
    if (!back && !fwd) return;
    e.preventDefault();
    const list = tiles(), i = list.indexOf(tile), j = i + (back ? -1 : 1);
    if (j < 0 || j >= list.length) return;
    flip(() => grid.insertBefore(tile, back ? list[j] : list[j].nextSibling));
    syncOrder();
    grip.focus();
    announce(titleOf(tile.dataset.id) + ', position ' + (j + 1) + ' sur ' + list.length);
  }

  // ---------- glisser ----------
  function startDrag(e, tile) {
    const sx = e.clientX, sy = e.clientY;
    let dragging = false, ph = null, off = null, lx = sx, ly = sy, lastSwap = 0, raf = 0;

    const begin = () => {
      dragging = true;
      const r = tile.getBoundingClientRect();
      off = { x: sx - r.left, y: sy - r.top };
      ph = h('div', { class: 'hw hw--ph hw--' + tile.dataset.size.toLowerCase(), 'aria-hidden': 'true' });
      ph.style.minHeight = r.height + 'px';
      grid.insertBefore(ph, tile);
      tile.classList.add('hw--drag');
      Object.assign(tile.style, { width: r.width + 'px', height: r.height + 'px', left: r.left + 'px', top: r.top + 'px' });
      grid.classList.add('dragging');
      raf = g.requestAnimationFrame(tick);
    };
    const place = (x, y, force) => {
      const now = Date.now();
      if (!force && now - lastSwap < SWAP_GAP_MS) return;
      const el = document.elementFromPoint(x, y), t = el && el.closest('.hw');
      if (!t || t === ph || t === tile || t.parentNode !== grid || t.classList.contains('hw-empty')) return;
      const r = t.getBoundingClientRect(), p = ph.getBoundingClientRect();
      const sameRow = r.top < p.bottom - 4 && r.bottom > p.top + 4;
      const before = sameRow ? x < r.left + r.width / 2 : y < r.top + r.height / 2;
      if (before ? t.previousElementSibling === ph : t.nextElementSibling === ph) return;
      lastSwap = now;
      flip(() => grid.insertBefore(ph, before ? t : t.nextSibling));
    };
    // défilement automatique près des bords + repositionnement pendant le défilement
    const tick = () => {
      if (!dragging) return;
      const edge = 80, vh = g.innerHeight;
      const dy = ly < edge ? -Math.ceil((1 - ly / edge) * 18) : ly > vh - edge ? Math.ceil((1 - (vh - ly) / edge) * 18) : 0;
      if (dy) { g.scrollBy(0, dy); place(lx, ly, false); }
      raf = g.requestAnimationFrame(tick);
    };
    const move = (ev) => {
      lx = ev.clientX; ly = ev.clientY;
      if (!dragging) { if (Math.hypot(lx - sx, ly - sy) < 6) return; begin(); }
      ev.preventDefault();
      tile.style.left = (lx - off.x) + 'px';
      tile.style.top = (ly - off.y) + 'px';
      place(lx, ly, false);
    };
    const end = () => {
      g.removeEventListener('pointermove', move); g.removeEventListener('pointerup', end); g.removeEventListener('pointercancel', end);
      g.removeEventListener('keydown', esc);
      if (!dragging) return;
      dragging = false; g.cancelAnimationFrame(raf);
      const r0 = tile.getBoundingClientRect();
      grid.insertBefore(tile, ph); ph.remove();
      tile.classList.remove('hw--drag');
      ['width', 'height', 'left', 'top'].forEach((p) => tile.style.removeProperty(p));
      grid.classList.remove('dragging');
      const r1 = tile.getBoundingClientRect();
      if (!reduced() && tile.animate) tile.animate([{ transform: 'translate(' + (r0.left - r1.left) + 'px,' + (r0.top - r1.top) + 'px)' }, { transform: 'none' }], { duration: FLIP_MS, easing: 'cubic-bezier(.2,.8,.2,1)' });
      syncOrder();
      announce(titleOf(tile.dataset.id) + ', position ' + (tiles().indexOf(tile) + 1) + ' sur ' + tiles().length);
    };
    const esc = (ev) => { if (ev.key === 'Escape') end(); };
    g.addEventListener('pointermove', move, { passive: false });
    g.addEventListener('pointerup', end);
    g.addEventListener('pointercancel', end);
    g.addEventListener('keydown', esc);
    e.preventDefault();
  }

  // ---------- astuce tactile (poignée), jusqu'à « Compris » ----------
  const touch = () => !!(g.matchMedia && g.matchMedia('(pointer: coarse)').matches);
  /** 404 = jamais lue ; toute autre erreur => pas d'astuce. */
  async function loadHint() {
    if (!touch()) return;
    try {
      const res = await TIO.get(HINT_URL);
      hintNeeded = !(res && res.value && res.value.dismissed);
    } catch (e) { hintNeeded = !!e && e.status === 404; }
    if (hintNeeded && state.editing) showHint();
  }
  function showHint() {
    if (hint) return;
    hint = h('div', { class: 'hw-hint', role: 'note' }, h('span', null, 'Pour déplacer une tuile, faites glisser sa poignée ⋮⋮.'),
      h('button', { class: 'btn btn--primary', type: 'button', onclick: dismissHint }, 'Compris'));
    document.body.appendChild(hint);
    grid.classList.add('hinting');
  }
  function hideHint() {
    if (hint) { hint.remove(); hint = null; }
    grid.classList.remove('hinting');
  }
  async function dismissHint() {
    hintNeeded = false;
    hideHint();
    try { await TIO.put(HINT_URL, { value: { dismissed: true } }); } catch (e) { /* non enregistré : l'astuce reviendra */ }
  }

  // ---------- entrée / sortie du mode édition ----------
  function enter() {
    if (state.editing) return;
    state.editing = true;
    snapshot = L.clone(state.widgets);
    grid.classList.add('editing');
    document.body.classList.add('home-editing');
    decorateAll();
    editBtn.hidden = true;
    bar.hidden = false;
    if (hintNeeded) showHint();
    announce('Mode personnalisation : glissez les widgets ou utilisez les flèches sur la poignée.');
  }
  function leave() {
    state.editing = false;
    snapshot = null; undo = null;
    g.clearTimeout(undoTimer);
    closeDrawer();
    hideHint();
    undecorateAll();
    grid.classList.remove('editing', 'dragging');
    document.body.classList.remove('home-editing');
    document.querySelectorAll('.toast--undo').forEach((t) => t.remove());
    bar.hidden = true;
    editBtn.hidden = false;
  }
  async function done() {
    if (L.same(snapshot, state.widgets)) { leave(); return; }
    try {
      await home.persist();
      leave();
      TIO.toast('Accueil enregistré');
    } catch (e) {
      TIO.toast(e.message || 'Enregistrement impossible', true);
    }
  }
  function cancel() {
    state.widgets = snapshot;
    leave();
    home.renderAll();
  }

  // ---------- catalogue (tiroir) ----------
  function pictogram(sizes) {
    return h('span', { class: 'hw-pic', 'aria-hidden': 'true' }, ['S', 'M', 'L'].map((sz) => h('i', { class: 'hw-pic-' + sz.toLowerCase() + (sizes.includes(sz) ? ' on' : '') }, sz)));
  }
  function openDrawer() {
    if (drawer) return;
    lastFocus = document.activeElement;
    const list = h('div', { class: 'hw-cat-list' });
    const draw = () => {
      const present = new Set(state.widgets.map((w) => w.id));
      TIO.mount(list, home.WIDGETS.map((d) => {
        const on = present.has(d.id);
        const btn = h('button', { class: 'btn' + (on ? '' : ' btn--primary'), type: 'button', disabled: on, 'aria-label': (on ? 'Déjà sur l\'accueil : ' : 'Ajouter ') + d.title }, on ? 'Déjà sur l\'accueil' : 'Ajouter');
        btn.addEventListener('click', () => { addWidget(d.id); draw(); });
        return h('div', { class: 'hw-cat-item' }, h('div', { class: 'grow' }, h('strong', null, d.title), h('div', { class: 'muted small' }, d.desc), pictogram(d.sizes)), btn);
      }));
    };
    draw();
    const resetBox = h('div', { class: 'hw-cat-reset' });
    const showReset = () => TIO.mount(resetBox, h('button', { class: 'btn btn--danger', type: 'button', onclick: confirmReset }, 'Réinitialiser l\'accueil'),
      h('span', { class: 'muted small' }, 'Revient au modèle du mode d\'affichage.'));
    const confirmReset = () => TIO.mount(resetBox, h('span', { class: 'small' }, 'Remplacer votre accueil par le modèle ?'),
      h('button', { class: 'btn btn--danger', type: 'button', onclick: doReset }, 'Confirmer'), h('button', { class: 'btn', type: 'button', onclick: showReset }, 'Garder'));
    const doReset = async () => {
      try {
        await home.resetLayout();
        snapshot = L.clone(state.widgets);   // l'état réinitialisé est enregistré côté serveur (DELETE) : « Annuler » ne le défait pas
        decorateAll(); draw(); showReset();
        TIO.toast('Accueil réinitialisé');
      } catch (e) { TIO.toast(e.message || 'Réinitialisation impossible', true); }
    };
    showReset();
    const close = h('button', { class: 'btn', type: 'button', 'aria-label': 'Fermer le catalogue', onclick: closeDrawer }, 'Fermer');
    drawer = h('aside', { class: 'hw-drawer', role: 'dialog', 'aria-label': 'Ajouter un widget' },
      h('div', { class: 'hw-drawer-head' }, h('h2', null, 'Ajouter un widget'), close), list, resetBox);
    drawer.addEventListener('keydown', (e) => { if (e.key === 'Escape') { e.stopPropagation(); closeDrawer(); } });
    document.body.appendChild(drawer);
    close.focus();
  }
  function closeDrawer() {
    if (!drawer) return;
    drawer.remove(); drawer = null;
    if (lastFocus && lastFocus.isConnected) lastFocus.focus();
  }
  function addWidget(id) {
    if (state.widgets.some((w) => w.id === id)) return;
    const def = home.BY_ID[id];
    const entry = { id, size: def.defaultSize };
    const wasEmpty = !state.widgets.length;
    state.widgets = state.widgets.concat([entry]);
    if (wasEmpty) { home.renderAll(); decorateAll(); } else insertTile(entry, state.widgets.length - 1);
    announce(def.title + ' ajouté à l\'accueil');
  }

  // ---------- appui long (tactile) pour entrer en édition ----------
  function watchLongPress() {
    let timer = 0, sx = 0, sy = 0;
    const cancelPress = () => { g.clearTimeout(timer); timer = 0; };
    grid.addEventListener('pointerdown', (e) => {
      if (state.editing || e.pointerType === 'mouse' || e.target.closest('a,button,input,select,summary,[role="button"],.cal')) return;
      sx = e.clientX; sy = e.clientY;
      timer = g.setTimeout(() => {
        timer = 0;
        if (g.navigator.vibrate) g.navigator.vibrate(15);
        const eat = (ev) => { ev.preventDefault(); ev.stopPropagation(); };
        g.addEventListener('contextmenu', eat, { capture: true, once: true });
        g.addEventListener('click', eat, { capture: true, once: true });
        g.setTimeout(() => { g.removeEventListener('contextmenu', eat, true); g.removeEventListener('click', eat, true); }, 700);
        enter();
      }, LONG_PRESS_MS);
    });
    grid.addEventListener('pointermove', (e) => { if (timer && Math.hypot(e.clientX - sx, e.clientY - sy) > 10) cancelPress(); });
    ['pointerup', 'pointercancel'].forEach((t) => grid.addEventListener(t, cancelPress));
    g.addEventListener('scroll', cancelPress, { passive: true });
  }

  /** Branche l'éditeur : bouton « Personnaliser » dans la barre d'outils, barre d'édition fixe, zone d'annonces. */
  function attach(homeApi, toolsEl) {
    home = homeApi; state = home.state; grid = state.grid;
    live = h('div', { class: 'sr-only', role: 'status', 'aria-live': 'polite' });
    editBtn = h('button', { class: 'btn home-edit-btn', type: 'button', onclick: enter }, '✎ Personnaliser');
    bar = h('div', { class: 'hw-bar', role: 'toolbar', 'aria-label': 'Personnalisation de l\'accueil', hidden: true },
      h('button', { class: 'btn', type: 'button', onclick: cancel }, 'Annuler'),
      h('button', { class: 'btn', type: 'button', onclick: openDrawer }, '+ Ajouter un widget'),
      h('button', { class: 'btn btn--primary', type: 'button', onclick: done }, 'Terminé'));
    toolsEl.appendChild(h('span', { class: 'grow' }));
    toolsEl.appendChild(editBtn);
    toolsEl.appendChild(live);
    document.body.appendChild(bar);
    watchLongPress();
    loadHint();
    home.editor = { open: (catalog) => { enter(); if (catalog) openDrawer(); } };
  }

  TIO.homeEditor = { attach };
})(window);
