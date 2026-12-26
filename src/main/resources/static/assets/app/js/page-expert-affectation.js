/* Espace Expert · onglet Affectation : Affectations nommées d'un actif (Système en lecture seule, les vôtres créées / renommées / supprimées), choix des presets
   Trend / Rainbow UP / Rainbow DOWN, écarts de provider, état (jouée si un lien la référence),
   simulation « Affectation » (phases UP / DOWN colorées, preset Rainbow actif sur chaque phase). */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, X = TIO.expert;
  const API = '/api/expert';

  TIO.start(function (root) {
    if (TIO.demo) { TIO.mount(root, ui.pageHeader('Espace Expert'), ui.empty('Pas de démo', "L'Espace Expert n'a pas de mode démo.")); return; }
    const st = { assets: [], asset: null, provider: X.param('provider') || '', trends: [], rainbows: [], affs: [], name: '', saved: null, sel: { trend: null, up: null, down: null }, range: { mode: '24m', from: null, to: null }, one: false };
    const selBox = h('div', { class: 'xgrid' }), affBox = h('div', { class: 'stack' }), rangeBox = h('div');
    const sameSel = () => !!st.saved && st.sel.trend === (st.saved.trend ? st.saved.trend.id : null) && st.sel.up === (st.saved.rainbowUp ? st.saved.rainbowUp.id : null) && st.sel.down === (st.saved.rainbowDown ? st.saved.rainbowDown.id : null);
    const isSystem = () => !!(st.saved && st.saved.system);
    // l'admin est reconnu aux presets système qu'il peut éditer ; il modifie les presets de l'Affectation Système (jamais son nom), côté serveur : /api/admin/system-affectations
    const isAdmin = () => st.trends.concat(st.rainbows).some((p) => p.origin === 'SYSTEM' && p.editable);
    const sysAdmin = () => isSystem() && isAdmin();
    const same = () => st.saved && st.name === (st.saved.name || '') && st.sel.trend === (st.saved.trend ? st.saved.trend.id : null) && st.sel.up === (st.saved.rainbowUp ? st.saved.rainbowUp.id : null) && st.sel.down === (st.saved.rainbowDown ? st.saved.rainbowDown.id : null);
    const isDirty = () => !!st.saved && !same();
    X.guard.dirty = isDirty;
    const assetInfo = () => st.assets.find((a) => a.symbol === st.asset) || null;
    const complete = () => st.sel.trend && st.sel.up && st.sel.down;

    const sim = X.simPanel({
      type: 'AFFECTATION', kind: 'affectation',
      build() {
        if (!complete()) return null;
        const rp = X.rangeParams(st.range);
        const body = { type: 'AFFECTATION', assetSymbol: st.asset, provider: st.provider || null, from: rp.from, to: rp.to,
          trend: { id: st.sel.trend }, rainbowUp: { id: st.sel.up }, rainbowDown: { id: st.sel.down } };
        return { body, key: JSON.stringify(body) };
      },
      onDone: () => X.memory.set('AFFECTATION', st.asset, '', { provider: st.provider, range: st.range }),
    });

    const isOne = () => !!st.sel.up && st.sel.up === st.sel.down;

    function refresh() { renderAffectation(); sim.setEnabled(!!complete()); sim.touch(); }

    async function loadAsset() {
      const [trends, rainbows, affs] = await Promise.all([X.presets('trend', st.asset), X.presets('rainbow', st.asset),
        X.req('GET', API + '/affectations?asset=' + encodeURIComponent(st.asset))]);
      st.affs = affs;
      const keep = affs.find((a) => a.id === st.affId);
      st.cur = X.currentOf(affs);
      const aff = keep || st.cur.main || null;
      st.affId = aff ? aff.id : null;
      st.trends = trends; st.rainbows = rainbows; st.saved = aff || { trend: null, rainbowUp: null, rainbowDown: null, enabled: false, complete: false, providerGaps: [] };
      st.name = st.saved.name || '';
      st.sel = { trend: st.saved.trend ? st.saved.trend.id : null, up: st.saved.rainbowUp ? st.saved.rainbowUp.id : null, down: st.saved.rainbowDown ? st.saved.rainbowDown.id : null };
      st.one = isOne();
      const mem = X.memory.get('AFFECTATION', st.asset, '');
      if (mem) { st.range = mem.range || st.range; if (!X.param('provider') && mem.provider !== undefined) st.provider = mem.provider; sim.setLabel('Relancer'); } else sim.setLabel('Simuler');
      renderSelectors(); TIO.mount(rangeBox, X.rangeControl(st.range, () => sim.touch())); refresh();
    }
    async function switchAsset(sym) {
      if (isDirty() && !(await X.confirm('Sélection non enregistrée', ['La sélection de presets en cours sera perdue.'], 'Abandonner', true))) { renderSelectors(); return; }
      st.asset = sym; st.affId = null; X.setParam('asset', sym);
      if (!X.hasProvider(assetInfo(), st.provider)) { st.provider = ''; X.setParam('provider', ''); }
      try { await loadAsset(); } catch (e) { TIO.mount(affBox, ui.error(e, () => switchAsset(sym))); }
    }
    function renderSelectors() {
      TIO.mount(selBox, X.selectField('Actif', X.assetOptions(st.assets), st.asset, switchAsset),
        X.selectField('Provider', X.providerOptions(assetInfo()), st.provider, (v) => { st.provider = v; X.setParam('provider', v); sim.touch(); }, 'Source des bougies de la simulation', (v) => X.foreignWarning(assetInfo(), v)));
    }
    /** Rainbow : seuls les presets du bon régime (UP / DOWN, ou non tagués) ; Affectation Système : presets système seulement. */
    const eligible = (list, key) => list.filter((p) => (key === 'trend' || !p.regime || (key !== 'one' && p.regime === (key === 'up' ? 'UP' : 'DOWN'))) && (!sysAdmin() || p.origin === 'SYSTEM'));
    function presetField(label, all, key) {
      const list = eligible(all, key);
      const affected = (id) => (key === 'one' ? st.cur.up.has(id) || st.cur.down.has(id) : st.cur[key].has(id));
      const mk = (ps) => ps.map((p) => h('option', { value: String(p.id) }, p.name + (affected(p.id) ? X.AFFECTED : '')));
      const sys = list.filter((p) => p.origin === 'SYSTEM'), mine = list.filter((p) => p.origin !== 'SYSTEM');
      const sel = h('select', null, h('option', { value: '' }, '— à choisir —'), sys.length ? h('optgroup', { label: 'Système' }, mk(sys)) : null, mine.length ? h('optgroup', { label: 'Mes presets' }, mk(mine)) : null);
      const cur = key === 'one' ? (isOne() ? st.sel.up : null) : st.sel[key];
      sel.value = cur ? String(cur) : '';
      sel.disabled = isSystem() && !sysAdmin();
      sel.addEventListener('change', () => {
        const id = sel.value ? Number(sel.value) : null;
        if (key === 'one') { st.sel.up = id; st.sel.down = id; } else st.sel[key] = id;
        refresh();
      });
      return ui.field(label, sel);
    }
    /** 1 Rainbow = le même preset (non tagué) en UP et en DOWN ; 2 Rainbows = un preset par régime. */
    function countField() {
      const sel = h('select', null, h('option', { value: '1' }, '1 Rainbow (Bull et Bear)'), h('option', { value: '2' }, '2 Rainbows (Bull / Bear)'));
      sel.value = st.one ? '1' : '2';
      sel.disabled = isSystem() && !sysAdmin();
      sel.addEventListener('change', () => {
        st.one = sel.value === '1';
        const savedUp = st.saved.rainbowUp ? st.saved.rainbowUp.id : null, savedDown = st.saved.rainbowDown ? st.saved.rainbowDown.id : null;
        if (st.one) {
          const shared = eligible(st.rainbows, 'one').find((p) => p.id === st.sel.up || p.id === st.sel.down);
          st.sel.up = st.sel.down = shared ? shared.id : null;
        } else { st.sel.up = st.sel.up || savedUp; st.sel.down = st.sel.down || savedDown; }
        refresh();
      });
      return ui.field('Nombre de Rainbows', sel);
    }
    function renderAffectation() {
      const s = st.saved;
      const gaps = (s.providerGaps || []).filter((x) => x.gap).map((x) => h('li', null, x.role.replace('RAINBOW_', 'Rainbow ').replace('TREND', 'Trend') + ' « ' + x.presetName + ' » : provider de référence ' + (x.referenceProvider || '—') + ', liens : ' + ((x.bindingProviders || []).join(', ') || 'aucun')));
      const isNew = !s.id;
      const nameInput = h('input', { type: 'text', maxlength: '64', value: st.name, placeholder: 'Nom de l’Affectation', 'aria-label': 'Nom de l’Affectation', disabled: isSystem() });
      let saveBtn = null;
      nameInput.addEventListener('input', () => { st.name = nameInput.value; if (saveBtn) saveBtn.disabled = !complete() || !st.name.trim() || same(); });
      const affSel = h('select', { 'aria-label': 'Affectation' }, st.affs.map((a) => h('option', { value: String(a.id) }, a.name + (a.system ? ' (Système)' : '') + (st.cur.list.some((c) => c.id === a.id) ? X.AFFECTED : ''))),
        isNew ? h('option', { value: 'new' }, '+ Nouvelle (non enregistrée)') : null, h('option', { value: '__new' }, '+ Nouvelle Affectation…'));
      affSel.value = isNew ? 'new' : String(s.id);
      affSel.addEventListener('change', () => pickAff(affSel.value));
      const engine = h('div', { class: 'row' }, ui.chip(s.enabled ? 'Jouée (lien actif)' : 'Non jouée (aucun lien)', s.enabled ? 'ok' : 'plain'),
        st.saved.name ? h('span', { class: 'small' }, st.saved.name + (st.saved.system ? ' (Système)' : '') + (st.cur.list.some((c) => c.id === st.saved.id) ? X.AFFECTED : '')) : null,
        h('a', { class: 'small', href: TIO.href('/app/assets') }, 'Rattacher à l’actif (Actifs gérés)'),
        h('a', { class: 'small', href: '/app/assets/' + encodeURIComponent(st.asset) }, 'Fiche de l’actif'));
      TIO.mount(affBox, ui.field('Affectation', affSel), ui.field('Nom', nameInput), engine,
        h('div', { class: 'xgrid' }, presetField('Trend', st.trends, 'trend'), countField(),
          st.one ? presetField('Rainbow (Bull et Bear)', st.rainbows, 'one')
            : [presetField('Rainbow UP (Bull)', st.rainbows, 'up'), presetField('Rainbow DOWN (Bear)', st.rainbows, 'down')]),
        st.one && !eligible(st.rainbows, 'one').length ? h('div', { class: 'banner' }, 'Aucun preset unique : dans l’onglet Rainbow, mets le régime d’un preset sur « Unique (Up et Down) ».') : null,
        complete() ? null : h('div', { class: 'banner banner--warn' }, 'Affectation incomplète : choisis un preset Trend et le ou les presets Rainbow.'),
        gaps.length ? h('div', { class: 'banner' }, h('div', null, 'Écart de provider (information) :'), h('ul', null, gaps)) : null,
        sysAdmin() ? h('div', { class: 'banner banner--warn' }, 'Affectation Système (commune à tous) : tu peux changer ses presets (presets système uniquement) ; son nom reste fixe. Un changement réinitialise le moteur de chaque utilisateur concerné.') : null,
        isSystem() && !sysAdmin() ? h('div', { class: 'banner' }, 'Affectation Système : commune à tous, lecture seule ici (nom compris). ',
          document.querySelector('a[href="/admin"]')
            ? h('span', null, 'La modifier se fait dans la zone Admin : ', h('a', { href: '/admin#systemAffectations' }, 'Administration → Affectations'), '. Pour une Affectation à toi, crée-en une nouvelle.')
            : 'Seul l’administrateur peut la modifier ; crée la tienne pour la personnaliser.') : null,
        h('div', { class: 'row' },
          isSystem() && !sysAdmin() ? null : (saveBtn = h('button', { type: 'button', class: 'btn btn--primary', disabled: !complete() || !st.name.trim() || same(), onclick: sysAdmin() ? assignSystem : assign }, isNew ? 'Créer' : 'Enregistrer')),
          !isNew && !isSystem() ? h('button', { type: 'button', class: 'btn btn--danger', onclick: remove }, 'Supprimer') : null,
          isDirty() ? ui.chip('Modifications non enregistrées', 'warn') : null));
    }
    async function pickAff(v) {
      if (v === 'new') return;
      if (isDirty() && !(await X.confirm('Modifications non enregistrées', ['Les modifications en cours seront perdues.'], 'Abandonner', true))) { renderAffectation(); return; }
      if (v === '__new') {
        const base = st.affs.find((a) => a.system) || st.saved;
        st.affId = null;
        st.saved = { id: null, name: '', system: false, enabled: false, complete: false, trend: null, rainbowUp: null, rainbowDown: null, providerGaps: [] };
        st.name = ''; st.sel = { trend: base && base.trend ? base.trend.id : null, up: base && base.rainbowUp ? base.rainbowUp.id : null, down: base && base.rainbowDown ? base.rainbowDown.id : null };
        st.one = isOne();
        refresh(); return;
      }
      st.affId = Number(v);
      try { await loadAsset(); } catch (e) { TIO.toast(X.errorText(e), true); }
    }
    async function remove() {
      if (!(await X.confirm('Supprimer', ['Supprimer l’Affectation « ' + st.saved.name + ' » ? Impossible si un lien l’a utilisée.'], 'Supprimer', true))) return;
      try { await X.req('DELETE', API + '/affectations/' + st.saved.id); TIO.toast('Affectation supprimée'); st.affId = null; await loadAsset(); } catch (e) { TIO.toast(X.errorText(e), true); }
    }
    async function assignSystem() {
      let impact;
      try { impact = (await X.req('GET', '/api/admin/system-affectations')).find((e) => e.asset === st.asset); } catch (e) { TIO.toast(X.errorText(e), true); return; }
      const lines = ['Modifier l’Affectation Système « ' + st.saved.name + ' » (' + st.asset + ') : ' + (impact ? impact.users + ' utilisateur(s), ' + impact.activeLinks + ' lien(s) actif(s) concerné(s)' : 'tous les utilisateurs') + '.'];
      if (!sameSel()) lines.push({ warn: true, text: 'Le changement de presets réinitialise le moteur de chaque utilisateur concerné (rejeu sur l’historique à la prochaine passe).' });
      if (!(await X.confirm('Affectation Système', lines, 'Enregistrer'))) return;
      try {
        await X.req('PUT', '/api/admin/system-affectations/' + encodeURIComponent(st.asset), { name: st.saved.name, trendPresetId: st.sel.trend, rainbowUpId: st.sel.up, rainbowDownId: st.sel.down });
        TIO.toast('Affectation Système enregistrée');
        await loadAsset();
      } catch (e) { TIO.toast(X.errorText(e), true); }
    }
    async function assign() {
      const lines = [];
      const create = !st.saved.id;
      if (create) lines.push('Créer l’Affectation « ' + st.name.trim() + ' » sur ' + st.asset + ' ?');
      else if (st.saved.enabled && !sameSel()) lines.push({ warn: true, text: 'Affectation jouée (un lien la référence) : changer ses presets réinitialise son moteur, rejoué sur l’historique à la prochaine passe.' });
      else lines.push('Enregistrer « ' + st.name.trim() + ' » ?');
      if (!(await X.confirm('Affectation', lines, create ? 'Créer' : 'Enregistrer'))) return;
      try {
        const body = { name: st.name.trim(), trendPresetId: st.sel.trend, rainbowUpId: st.sel.up, rainbowDownId: st.sel.down };
        if (create) { const made = await X.req('POST', API + '/affectations', Object.assign({ assetSymbol: st.asset }, body)); st.affId = made.id; }
        else await X.req('PUT', API + '/affectations/' + st.saved.id, body);
        TIO.toast('Affectation enregistrée');
        await loadAsset();
      } catch (e) { TIO.toast(X.errorText(e), true); }
    }

    root.classList.add('tio-main--wide');
    // pastille « i » à côté du titre : ici on crée les Affectations, le rattachement à un actif se fait dans Actifs gérés
    const affCard = ui.card('Affectation', affBox, ui.cardOpts({ span: true })), affInfo = ui.info();
    affInfo.set(['Ici, tu crées et modifies tes Affectations (Trend + Rainbow Up + Rainbow Down).',
      'Une Affectation n\u2019est pas rattachée à un actif ici : le choix de l\u2019Affectation jouée se fait dans Actifs gérés, dans les réglages du lien de l\u2019actif (champ « Affectation »).']);
    affCard.querySelector('.card-title').appendChild(affInfo);
    TIO.mount(root, ui.pageHeader('Espace Expert', 'Affectation'), X.mobileNotice(), X.tabs('affectation'),
      h('div', { class: 'grid' }, ui.card('Sélection', selBox, ui.cardOpts({ span: true })), affCard,
        ui.card('Simulation', rangeBox, sim.el, ui.cardOpts({ span: true }))));
    TIO.mount(affBox, ui.loading(3));
    (async () => {
      try {
        st.assets = await X.loadAssets();
        if (!st.assets.length) { TIO.mount(affBox, ui.empty('Aucun actif', 'Aucun actif disponible.')); return; }
        st.asset = (X.param('asset') && st.assets.find((a) => a.symbol === X.param('asset'))) ? X.param('asset') : (st.assets.find((a) => a.simulable) || st.assets[0]).symbol;
        X.setParam('asset', st.asset);
        await loadAsset();
      } catch (e) { TIO.mount(affBox, ui.error(e, () => g.location.reload())); }
    })();
  });
})(window);
