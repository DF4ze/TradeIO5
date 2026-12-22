/* Espace Expert · Rainbow : simulation de référence (📌). Un seul emplacement (réglages + résultats globaux), conservé dans localStorage.
   La référence mémorise aussi le Trend joué (ses écarts sont listés) ; elle n'est comparable que si l'en-tête (actif, provider, régime, plage) est identique ; sinon elle est inactive
   et la prochaine simulation l'efface. Bandeau d'indicateurs collant, restauration des réglages, marquage des champs différents. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, F = TIO.fmt, X = TIO.expert;
  const KEY = 'tio.expert.ref.rainbow';
  /** Indicateurs du bandeau (clés des lignes de résultats) ; `better` : écart coloré seulement si « plus haut = mieux ». */
  const KPIS = [['invested'], ['saleProceeds'], ['currentValue'], ['totalGain', true], ['realizedGain', true], ['realizedPercent', true], ['potentialPercent', true], ['fixedPnlPercent']]
    .map(([key, better]) => ({ key, better: !!better }));
  const isNum = (v) => typeof v === 'number' && isFinite(v);
  const fmt = (v, unit) => (!isNum(v) ? F.dash : unit === '$' ? F.usd(v, Math.abs(v) >= 1000 ? 0 : 2) : unit === '%' ? F.pct(v, 1) : F.num(v, 2));

  /** Écarts du preset Trend { id, name, settings: { trend, rangeMapping } } par rapport à celui de la référence. */
  function trendDiffs(old, cur) {
    if (!old || !cur) return [];
    const at = (o, path) => path.reduce((v, k) => (v === null || v === undefined ? v : v[k]), o);
    const show = (f, v) => (v === null || v === undefined || v === '' ? F.dash : f.type === 'bool' ? (v ? 'oui' : 'non')
      : f.options ? (f.options.find((op) => op[0] === String(v)) || [v, v])[1] : String(v));
    const out = old.id === cur.id ? [] : [{ label: 'Preset Trend', ref: old.name, cur: cur.name }];
    X.TREND_FIELDS.forEach((f) => {
      if (f.showIf && !f.showIf(old.settings) && !f.showIf(cur.settings)) return;
      const a = show(f, at(old.settings, f.path)), b = show(f, at(cur.settings, f.path));
      if (a !== b) out.push({ label: 'Trend · ' + f.label, ref: a, cur: b });
    });
    return out;
  }

  X.reference = function (cfg) {
    const load = () => {
      try {
        const r = JSON.parse(g.localStorage.getItem(KEY));
        if (r && r.header) delete r.header.trendId; // ancien format : le Trend faisait partie de l'en-tête
        return r;
      } catch (e) { return null; }
    };
    let ref = load();
    const store = () => { try { if (ref) g.localStorage.setItem(KEY, JSON.stringify(ref)); else g.localStorage.removeItem(KEY); } catch (e) { /* ignoré */ } };
    const matches = () => !!ref && JSON.stringify(ref.header) === JSON.stringify(cfg.header());

    const api = {
      get: () => ref,
      /** Référence comparable avec l'en-tête courant, sinon null. */
      active: () => (matches() ? ref : null),
      /** Avant une simulation : l'en-tête a changé, la référence est effacée. */
      beforeRun() { if (ref && !matches()) { ref = null; store(); TIO.toast('Référence effacée : en-tête modifié'); } },
      pin(result) {
        const settings = cfg.snapshot();
        if (!result || !settings) return;
        ref = { header: cfg.header(), at: Date.now(), lines: result.lines || [], settings, trend: cfg.trend() };
        store();
      },
      clear() { ref = null; store(); },
      restore: () => (ref ? cfg.restore(ref.settings, ref.trend) : null),
      /** Marque les champs qui diffèrent de la référence ; retourne [{ label, ref, cur }]. */
      mark: () => {
        const diffs = cfg.mark(matches() ? ref.settings : null);
        return matches() ? trendDiffs(ref.trend, cfg.trend()).concat(diffs) : diffs;
      },
    };

    /** Écart actuel − référence : « +12,30 $ » ou « +2,1 pt ». */
    api.delta = function (cur, old, unit, better) {
      if (!isNum(cur) || !isNum(old)) return null;
      const d = cur - old, flat = Math.abs(d) < 0.005;
      const text = flat ? '=' : (d > 0 ? '▲ +' : '▼ −') + (unit === '%' ? F.num(Math.abs(d), 1) + ' pt' : fmt(Math.abs(d), unit));
      return { text, cls: better && !flat ? TIO.sign(d) : '' };
    };

    /** Bandeau : indicateurs (actuel, écart, référence) et actions. `result` peut être nul (référence seule après rechargement). */
    api.strip = function (result, pinBtn, actions) {
      if (!result && !ref) { api.mark(); return null; }
      const on = matches();
      const lines = (result && result.lines) || [], olds = (ref && ref.lines) || [];
      const tiles = KPIS.map((k) => {
        const l = lines.find((x) => x.key === k.key), o = olds.find((x) => x.key === k.key);
        if (!l && !o) return null;
        const unit = (l || o).unit, d = on && l && o ? api.delta(l.value, o.value, unit, k.better) : null;
        return h('div', { class: 'xref__tile' }, h('div', { class: 'xref__label' }, (l || o).label), h('div', { class: 'xref__val' }, l ? fmt(l.value, unit) : F.dash),
          on && o ? h('div', { class: 'xref__old' }, h('span', { class: d ? d.cls : '' }, d ? d.text : ''), h('span', { class: 'muted' }, ' 📌 ' + fmt(o.value, unit))) : null);
      });
      const diffs = api.mark();
      const when = ref ? new Date(ref.at).toLocaleString('fr-FR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' }) : '';
      const btn = (label, fn) => h('button', { type: 'button', class: 'btn', onclick: fn }, label);
      return h('div', { class: 'xref', role: 'region', 'aria-label': 'Résultats globaux et référence' },
        h('div', { class: 'row xref__bar' }, pinBtn,
          ref ? h('span', { class: on ? 'chip' : 'chip chip--warn' }, on ? '📌 Référence du ' + when : 'Référence inactive (en-tête différent) : effacée à la prochaine simulation') : null,
          ref && on ? btn('↩ Restaurer ses réglages', actions.restore) : null,
          ref ? btn('✕ Oublier', actions.clear) : null,
          result ? btn('Détail ▾', actions.detail) : null),
        h('div', { class: 'xref__tiles' }, tiles),
        on && diffs.length ? h('details', { class: 'small', open: actions.open, ontoggle: (e) => actions.toggle(e.target.open) },
          h('summary', null, diffs.length + (diffs.length > 1 ? ' réglages différents' : ' réglage différent') + ' de la référence'),
          h('ul', { class: 'xref__diffs' }, diffs.map((d) => h('li', null, d.label + ' : ' + d.ref + ' → ' + d.cur)))) : null);
    };
    return api;
  };
})(window);
