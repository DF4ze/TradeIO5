/* Espace Expert · onglet Simulateur : rejeu libre (type FULL) des liens du wallet sur bougies D1.
   Formulaire (wallet, capital, bande/puissance/biais/marge, frais, plage, liens), graphiques synchronisés, tableau repliable
   (épisodes de la plage visible, agrégat zone × régime, répartition du gain) recalculé côté serveur sur la plage visible. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt, X = TIO.expert;
  const API = '/api/expert';

  TIO.start(function (root) {
    if (TIO.demo) { TIO.mount(root, ui.pageHeader('Espace Expert'), ui.empty('Pas de démo', "L'Espace Expert n'a pas de mode démo.")); return; }
    const st = { def: null, walletId: null, cash: '', min: '', max: '', power: '', bias: '', margin: '', macroMode: '', macroPct: '', costs: true, presets: {}, links: {}, range: { mode: '24m', from: null, to: null }, res: null, lastKey: null, job: null, rangeSeq: 0, rangeTimer: null, rangeBusy: false, rangePending: null };
    const formBox = h('div', { class: 'stack' }), statusBox = h('div', { class: 'stack' }), resBox = h('div', { class: 'stack' }), rangeBox = h('div');
    const tableBox = h('div', { class: 'stack' });
    const assetBar = h('div', { class: 'row' }), rbBox = h('div', { class: 'xchart' }), paramBox = h('div', { class: 'stack' });
    const btn = h('button', { type: 'button', class: 'btn btn--primary' }, 'Simuler');
    const cancel = h('button', { type: 'button', class: 'btn', hidden: true }, 'Annuler');
    const stale = h('span', { class: 'chip chip--warn', hidden: true }, 'Résultat périmé : entrées modifiées depuis la simulation');
    let rb = null;

    const num = (v) => (v === '' || v === null || v === undefined || isNaN(Number(v)) ? null : Number(v));
    /** Id de preset surchargé : seulement s'il diffère du preset de l'Affectation du lien (sinon null = inchangé). */
    const pid = (l, k) => (l[k] && l[k] !== l['def' + k] ? Number(l[k]) : null);
    function body() {
      const rp = X.rangeParams(st.range);
      const full = { walletId: st.walletId, from: rp.from, to: rp.to, cash0: num(st.cash), exposureMin: num(st.min), exposureMax: num(st.max), power: num(st.power),
        bias: num(st.bias), regulationMarginPct: num(st.margin), withCosts: st.costs,
        macroMode: st.macroMode || null, macroIntensity: num(st.macroPct) === null ? null : num(st.macroPct) / 100,
        links: Object.keys(st.links).map((id) => ({ bindingId: Number(id), enabled: st.links[id].enabled, baseAmount: num(st.links[id].baseAmount), bagPercent: num(st.links[id].bagPercent), minBuyUsd: num(st.links[id].minBuy),
          trendPresetId: pid(st.links[id], 'trend'), rainbowUpId: pid(st.links[id], 'up'), rainbowDownId: pid(st.links[id], 'down') })) };
      return { type: 'FULL', full };
    }
    const key = () => JSON.stringify(body());
    const touch = () => { stale.hidden = !(st.res && key() !== st.lastKey); };
    const anyLink = () => Object.values(st.links).some((l) => l.enabled);

    // ------------------------------------------------------------ formulaire
    function field(label, k, ph, hint, tip, step) {
      const i = h('input', { type: 'number', step: step || 'any', placeholder: ph, value: st[k], 'aria-label': label });
      i.addEventListener('input', () => { st[k] = i.value; touch(); });
      i.dataset.err = k;
      return ui.field(tip ? ui.labelTip(label, tip) : label, i, hint);
    }
    // nom du wallet, suivi de l'exchange seulement s'il apporte une information (« OKX · OKX » → « OKX »)
    const walletLabel = (w) => (w.exchange && String(w.name || '').trim().toLowerCase() !== String(w.exchange).trim().toLowerCase() ? w.name + ' · ' + w.exchange : (w.name || w.exchange || 'Wallet ' + w.walletId));
    function renderForm() {
      const d = st.def, m = d.modulation, lim = d.limits;
      const wsel = h('select', { 'aria-label': 'Wallet' }, d.wallets.map((w) => h('option', { value: String(w.walletId) }, walletLabel(w))));
      wsel.value = String(st.walletId);
      wsel.addEventListener('change', () => { st.walletId = Number(wsel.value); load(); });
      const real = d.wallet ? F.usd(d.wallet.total, 0) : null;
      const costs = h('input', { type: 'checkbox', checked: st.costs });
      costs.addEventListener('change', () => { st.costs = costs.checked; touch(); });
      const psel = (l, kind, key, label) => {
        const s = st.links[l.bindingId], slot = key === 'up' ? 'UP' : key === 'down' ? 'DOWN' : null;
        // Rainbow : seuls les presets taggés du régime (ou non taggés) ; le preset courant reste toujours listé
        const list = (st.presets[kind + ':' + l.asset] || []).filter((p) => !slot || !p.regime || p.regime === slot || String(p.id) === s[key]);
        const i = h('select', { 'aria-label': label + ' ' + l.asset, disabled: !l.usable }, s[key] === '' ? h('option', { value: '' }, '—') : null,
          list.map((p) => h('option', { value: String(p.id) }, p.name + (String(p.id) === s['def' + key] ? X.AFFECTED : ''))));
        i.value = s[key];
        i.addEventListener('change', () => { s[key] = i.value; touch(); });
        return i;
      };
      const macro = h('select', { 'aria-label': 'Influence macro' }, [['', 'Mon réglage'], ['OFF', 'Off'], ['BRAKE', 'A · Frein achat'], ['BRAKE_SELL', 'B · Frein + vente'], ['SYMMETRIC', 'C · Symétrique'], ['CONTRARIAN', 'D · Contrarien (test)'], ['CEILING', 'E · Plafond d\'expo (test)'], ['CEILING_SELL', 'F · Plafond + vente du surplus (test)'], ['CEILING_SMOOTH', 'G · E lissé 10 j (test)'], ['CEILING_SELL_SMOOTH', 'H · F lissé 10 j (test)']].map((o) => h('option', { value: o[0] }, o[1])));
      macro.value = st.macroMode;
      // L'intensité n'agit qu'avec un mode A/B/C : champ grisé sinon, pré-rempli à 50 % si rien n'est réglé.
      const pct = h('input', { type: 'number', min: 0, max: 100, step: 5, placeholder: String(Math.round((m.macroIntensity || 0) * 100)), value: st.macroPct, 'aria-label': 'Intensité macro (%)' });
      pct.addEventListener('input', () => { st.macroPct = pct.value; touch(); });
      const syncMacro = () => { pct.disabled = (st.macroMode || m.macroMode || 'OFF') === 'OFF'; };
      macro.addEventListener('change', () => {
        st.macroMode = macro.value; syncMacro();
        if (!pct.disabled && !st.macroPct && !m.macroIntensity) { st.macroPct = pct.value = '50'; }
        touch();
      });
      syncMacro();
      const links = d.links.map((l) => {
        const s = st.links[l.bindingId];
        const on = h('input', { type: 'checkbox', checked: s.enabled, disabled: !l.usable });
        on.addEventListener('change', () => { s.enabled = on.checked; btn.disabled = !anyLink() || !!st.job; touch(); });
        const base = h('input', { type: 'number', step: 'any', value: s.baseAmount, placeholder: 'base', 'aria-label': 'Montant de base ' + l.asset });
        base.addEventListener('input', () => { s.baseAmount = base.value; touch(); });
        const bag = h('input', { type: 'number', step: 'any', value: s.bagPercent, placeholder: 'bag %', 'aria-label': 'Bag % ' + l.asset });
        bag.addEventListener('input', () => { s.bagPercent = bag.value; touch(); });
        const mn = h('input', { type: 'number', step: 'any', min: '0', value: s.minBuy, placeholder: 'exchange', 'aria-label': 'Mise minimale ' + l.asset });
        mn.addEventListener('input', () => { s.minBuy = mn.value; touch(); });
        base.dataset.err = 'links[' + l.bindingId + '].baseAmount';
        bag.dataset.err = 'links[' + l.bindingId + '].bagPercent';
        mn.dataset.err = 'links[' + l.bindingId + '].minBuyUsd';
        return h('tr', { 'data-err': 'links[' + l.bindingId + ']' }, h('td', null, on), h('td', null, l.asset, h('div', { class: 'small muted' }, (l.affectationName ? l.affectationName + X.AFFECTED : '—') + ' · ' + (l.source || '—'))),
          h('td', { class: 'num' }, l.priority), h('td', null, psel(l, 'trend', 'trend', 'Trend')), h('td', null, psel(l, 'rainbow', 'up', 'Rainbow UP')), h('td', null, psel(l, 'rainbow', 'down', 'Rainbow DOWN')), h('td', null, base), h('td', null, bag), h('td', null, mn),
          h('td', { class: 'small muted' }, l.usable ? '' : (l.unusableReason || 'inutilisable')));
      });
      macro.dataset.err = 'macroMode';
      pct.dataset.err = 'macroIntensity';
      TIO.mount(formBox,
        h('fieldset', { class: 'xgroup' }, h('legend', null, 'Wallet & capital'), h('div', { class: 'xgrid' },
          ui.field(ui.labelTip('Wallet', 'Wallet réel simulé. Sa valeur actuelle sert de capital de départ par défaut ; les liens listés plus bas en dépendent.'), wsel, d.wallet ? 'Valeur réelle : ' + real + (d.wallet.asOf ? ' (au ' + F.dayLong(d.wallet.asOf) + ')' : '') : 'Valeur réelle inconnue'),
          field('Capital de départ (USDC)', 'cash', d.wallet ? String(Math.round(d.wallet.total * 100) / 100) : '', 'Vide = valeur du wallet réel. Départ 100 % USDC, position initiale nulle.', 'Valeur de départ du wallet simulé, en USDC. Vide = valeur du wallet réel. La simulation démarre 100 % en USDC, sans position.'),
        )),
        h('fieldset', { class: 'xgroup' }, h('legend', null, 'Période & coûts'), rangeBox,
        h('label', { class: 'row' }, costs, ui.labelTip('Avec frais', "Estimation des frais et des minimums d'ordre du provider. Indicatif, non garanti."), h('span', { class: 'small muted' }, '(estimation : frais/minimums du provider, non garantis)')),
        ),
        h('fieldset', { class: 'xgroup' }, h('legend', null, 'Bande & modulation'), h('div', { class: 'xgrid' },
          field('Exposition min (%)', 'min', String(m.exposureMin), 'Bande du wallet', "Plancher de la bande : part minimale d'actifs (hors USDC) dans le wallet. Près de cette borne, les achats sont amplifiés et les ventes freinées ; jamais de vente sous le plancher."), field('Exposition max (%)', 'max', String(m.exposureMax), null, "Plafond de la bande : part maximale d'actifs dans le wallet. Près de cette borne, les achats sont freinés et les ventes amplifiées ; jamais d'achat au-dessus du plafond."),
          field('Puissance', 'power', String(m.power), lim ? 'Entre ' + lim.powerMin + ' et ' + lim.powerMax : null, 'Multiplicateur global des quantités demandées par le Rainbow (1 = neutre). Au-dessus de 1 : achats et ventes amplifiés ; en dessous : réduits. Borné par les limites admin.'),
          field('Biais', 'bias', String(m.bias), lim ? '± ' + lim.biasMax : null, "Penche vers l'achat (+) ou la vente (−) : achats × (1 + biais), ventes × (1 − biais). 0 = neutre. Borné par les limites admin."),
          field('Marge de régulation (%)', 'margin', m.regulationMarginPct === null || m.regulationMarginPct === undefined ? String(lim ? lim.regulationMarginPct : '') : String(m.regulationMarginPct), null, "Zone de transition à l'intérieur de chaque borne, en % de la largeur de la bande. La modulation y monte progressivement ; hors zone, quantités du signal inchangées. Vide = défaut admin."),
          ui.field(ui.labelTip('Influence macro', 'Effet de la jauge Macro sur les quantités. Dès qu\'un mode est actif, le résultat compare Off et toutes les variantes (A à H, D à H = tests) à la même intensité.'), macro, m.macroMode && m.macroMode !== 'OFF' ? 'Mon réglage : ' + m.macroMode : 'Mon réglage : Off'),
          ui.field('Intensité macro (%)', pct, 'Active avec A, B ou C · plafond admin 50 % par défaut'),
        )),
        h('fieldset', { class: 'xgroup' }, h('legend', null, 'Liens & jeu de réglages'),
        h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' }, h('thead', null, h('tr', null, [['Actif'], ['Lien', 'Affectation jouée par le lien et source des bougies.'], ['Prio', "Priorité du lien : les liens du wallet sont servis par priorité croissante (1 d'abord) et se partagent le cash et l'exposition."], ['Trend', "Preset Trend joué par ce lien dans la simulation (définit le régime UP/DOWN). Par défaut : celui de l'Affectation du lien."], ['Rainbow UP', "Jeu Rainbow joué en régime UP (haussier). Par défaut : celui de l'Affectation du lien."], ['Rainbow DOWN', "Jeu Rainbow joué en régime DOWN (baissier). Par défaut : celui de l'Affectation du lien."], ['Montant de base', "Montant d'achat de référence du lien, en USDC. Vide = montant du preset Rainbow. Met les achats à l'échelle ; les ventes n'en dépendent pas."], ['Bag %', 'Part de la position réelle que TradeIO peut gérer (0–100 %). Les ventes sont plafonnées à cette part.'], ['Mise min. ($)', "Vide = minimum de l'exchange seul. Renseignée : mise minimale de ce lien, en $ ; un achat en dessous n'est pas passé, il est reporté et cumulé avec le suivant (carry). Le minimum de l'exchange s'applique toujours en plus. Sans « Avec frais », aucun minimum.\n\nRègles des exchanges :\n• OKX : quantité minimale de crypto (le montant en $ varie avec le cours).\n• Kraken : quantité minimale de crypto, et au moins 0,5 $.\n• Bitvavo : au moins 5 $ et une quantité minimale de crypto (le plus élevé des deux).\n• Revolut X : montant fixe très bas (0,1 $).\n• One Trading : montant fixe (10 $).\n\nSeuils susceptibles de changer ; le simulateur applique ceux d'aujourd'hui à tout l'historique."], ['']].map((t) => h('th', null, t[1] ? ui.labelTip(t[0], t[1]) : t[0])))), h('tbody', null, links)))));
      btn.disabled = !anyLink() || !!st.job;
    }

    // ------------------------------------------------------------ simulation
    function setIdle() { btn.disabled = !anyLink(); cancel.hidden = true; }
    /** Met en rouge les champs refusés par le serveur (clés de la validation FULL) ; {} efface. */
    function markErrors(map) {
      formBox.querySelectorAll('.is-invalid').forEach((el) => { el.classList.remove('is-invalid'); el.removeAttribute('title'); });
      const byName = { cash0: ['cash'] };
      // « modulation » : un seul message serveur, le champ se déduit du libellé
      const modulation = [[/bande/i, ['min', 'max']], [/puissance/i, ['power']], [/biais/i, ['bias']], [/marge/i, ['margin']]];
      let first = null;
      Object.entries(map || {}).forEach(([key, msg]) => {
        const names = key === 'modulation' ? modulation.filter(([re]) => re.test(msg)).flatMap((m) => m[1]) : byName[key] || [key];
        const targets = key === 'from' ? [...rangeBox.querySelectorAll('input[type=date]')]
          : [...formBox.querySelectorAll('[data-err]')].filter((el) => names.includes(el.dataset.err));
        targets.forEach((el) => { el.classList.add('is-invalid'); el.title = msg; first = first || el; });
      });
      if (first) first.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }
    function run() {
      if (st.job || !anyLink()) return;
      const b = body(), k = JSON.stringify(b);
      btn.disabled = true; cancel.hidden = false;
      markErrors({});
      const prog = h('div', { class: 'row small muted' }); TIO.mount(statusBox, prog);
      st.job = X.simulate(b, {
        onProgress: (t, pct) => TIO.mount(prog, t + ' ' + pct + ' %', ui.bar(pct)),
        onDone: (res) => { st.job = null; setIdle(); TIO.mount(statusBox); st.res = res; st.lastKey = k; stale.hidden = true; btn.textContent = 'Relancer'; showResult(res);
          X.memory.set('FULL', st.walletId, '', { range: st.range, cash: st.cash, min: st.min, max: st.max, power: st.power, bias: st.bias, margin: st.margin, macroMode: st.macroMode, macroPct: st.macroPct, costs: st.costs, links: st.links }); },
        onError: (e) => { st.job = null; setIdle(); TIO.mount(statusBox, h('div', { class: 'banner banner--down', role: 'alert' }, X.errorText(e)));
          if (e.code === 'VALIDATION') markErrors(e.details); },
      });
    }
    btn.addEventListener('click', run);
    cancel.addEventListener('click', () => { if (st.job) { st.job.cancel(); st.job = null; } setIdle(); TIO.mount(statusBox, h('div', { class: 'small muted' }, 'Simulation annulée.')); });

    /** Avertissements : fenêtre repliable, croix par ligne + « Tout fermer » ; disparaît à 0 (réapparaît au prochain run). */
    function warnPanel(list) {
      if (!list.length) return null;
      const panel = h('div', { class: 'warnbox', role: 'region', 'aria-label': 'Avertissements' });
      const body = h('div', { class: 'warnbox__list' });
      const count = h('span', { class: 'warnbox__count' });
      const refresh = () => { const n = body.children.length; if (!n) { panel.remove(); return; } count.textContent = n + (n > 1 ? ' avertissements' : ' avertissement'); };
      list.forEach((w) => {
        const row = h('div', { class: 'warnbox__item' }, h('span', { class: 'warnbox__txt' }, w),
          h('button', { type: 'button', class: 'warnbox__x', 'aria-label': 'Fermer cet avertissement', onclick: () => { row.remove(); refresh(); } }, '×'));
        body.appendChild(row);
      });
      panel.append(h('div', { class: 'warnbox__head' }, h('span', { class: 'warnbox__title' }, '⚠ ', count),
        h('button', { type: 'button', class: 'warnbox__all', onclick: () => panel.remove() }, 'Tout fermer')), body);
      refresh();
      return panel;
    }

    function showResult(res) {
      const m = res.meta;
      const ddChip = h('span', { class: 'chip', role: 'status' });
      TIO.mount(resBox,
        h('div', { class: 'small muted' }, F.dayLong(m.from) + ' → ' + F.dayLong(m.to) + ' · capital ' + F.usd(m.cash0, 0) + ' · ' + m.links.map((l) => l.asset + ' (' + l.usedSource + ', ' + l.candles + ' bougies)').join(' · ')),
        res.drawdown ? h('div', { class: 'row' }, ddChip) : null,
        warnPanel(m.warnings || []),
        recapTable(res),
        macroBlock(res));
      showAssets(res);
      renderParams(res);
      const paintVerdict = () => {
        const p = rb && rb.profile(), v = p && res.drawdown && res.drawdown.verdicts.find((x) => x.profile === p);
        ddChip.className = 'chip' + (v ? (v.respected ? ' chip--up' : ' chip--down') : '');
        ddChip.textContent = TIO.expertChart.verdictText(res, p) + ' (signalement seul, aucun effet sur les ordres)';
      };
      if (rb) {
        rb.onProfile(paintVerdict);
        rb.onRange(onVisibleRange);
        rb.onEpisodeHover((e) => { rb.highlight(e); markRow(e); });
        rb.onEpisodeClick((e) => { selectAsset(e.asset); rb.zoomTo(e.from, e.to); });
      }
      paintVerdict();
      renderReport(res.episodes, null);
    }


    // ------------------------------------------------------------ récapitulatif : une colonne par actif, puis le total
    const RECAP_FMT = { $: (v) => F.usd(v, Math.abs(v) >= 1000 ? 0 : 2), '%': (v) => F.pct(v, 1), q: F.qty, px: F.price, j: (v) => F.num(v, 0) + ' j', '': (v) => F.num(v, 0) };
    const RECAP_SIGNED = ['pnl', 'fixedPnl', 'gain', 'gainPct', 'return', 'fixedReturn', 'returnOnBought'];
    // lignes groupées discrètement (la 2e sous la 1re) ; % : part de l'actif dans le wallet (colonnes actif), évolution vs capital (Total)
    const RECAP_GROUPS = [['final', 'finalCash'], ['fixedFinal', 'fixedFinalCash'], ['pnl', 'fixedPnl'], ['gain', 'gainPct'], ['return', 'fixedReturn']];
    const RECAP_SUB = new Set(RECAP_GROUPS.map((g) => g[1]));
    const RECAP_HEAD = new Set(RECAP_GROUPS.map((g) => g[0]));
    function recapExtra(l, c, total, ctx) {
      if (!c || c.value === null || c.value === undefined || !ctx.cap) return null;
      const ref = l.key === 'final' ? ctx.fin : l.key === 'fixedFinal' ? ctx.fix : 0;
      if (l.key !== 'final' && l.key !== 'fixedFinal') return null;
      if (total) {
        const p = (c.value / ctx.cap - 1) * 100;
        return h('span', { class: 'xrecap__pct ' + TIO.sign(p) }, (p > 0 ? '▲ ' : p < 0 ? '▼ ' : '') + F.pct(p, 1));
      }
      return ref > 0 ? h('span', { class: 'xrecap__pct muted' }, F.pct(c.value / ref * 100, 1) + ' du wallet') : null;
    }
    function recapCell(l, c, total, ctx) {
      const has = c && c.value !== null && c.value !== undefined;
      const txt = c && c.text;
      const extra = recapExtra(l, c, total, ctx);
      return h('td', { class: 'num' + (total ? ' xrecap__total' : '') + (has && RECAP_SIGNED.includes(l.key) ? ' ' + TIO.sign(c.value) : '') },
        has ? (RECAP_FMT[l.unit] || ((v) => F.num(v, 2)))(c.value) + (txt ? ' · ' + txt : '') : (txt || F.dash), extra);
    }
    function recapTable(res) {
      const assets = [...new Set(res.meta.links.map((l) => l.asset))];
      const trs = [];
      let theme = null;
      const byKey = {}; (res.lines || []).forEach((l) => { byKey[l.key] = l; });
      const ctx = { cap: byKey.capital && byKey.capital.value, fin: byKey.final && byKey.final.value, fix: byKey.fixedFinal && byKey.fixedFinal.value };
      (res.lines || []).forEach((l) => {
        if (l.theme !== theme) { theme = l.theme; trs.push(h('tr', { class: 'xrecap__theme' }, h('th', { colspan: assets.length + 2, scope: 'colgroup' }, theme))); }
        trs.push(h('tr', { class: RECAP_SUB.has(l.key) ? 'xrecap__sub' : RECAP_HEAD.has(l.key) ? 'xrecap__head' : '' }, h('td', { class: 'muted' }, l.label),
          assets.map((a) => recapCell(l, (l.assets || {})[a], false, ctx)), recapCell(l, l, true, ctx)));
      });
      return h('div', { class: 'scroll-x' }, h('table', { class: 'tbl xrecap' },
        h('thead', null, h('tr', null, h('th', null, ''), assets.map((a) => h('th', { class: 'num' }, a)), h('th', { class: 'num xrecap__total' }, 'Total'))),
        h('tbody', null, trs)));
    }

    // ------------------------------------------------------------ influence macro : variantes (la courbe du score est un panneau de expert-chart.js)
    const VARIANTS = { OFF: 'Off', BRAKE: 'A · Frein', BRAKE_SELL: 'B · Frein + vente', SYMMETRIC: 'C · Symétrique', CONTRARIAN: 'D · Contrarien (test)', CEILING: 'E · Plafond d\'expo (test)', CEILING_SELL: 'F · Plafond + vente du surplus (test)', CEILING_SMOOTH: 'G · E lissé 10 j (test)', CEILING_SELL_SMOOTH: 'H · F lissé 10 j (test)' };
    function macroBlock(res) {
      const mc = res.macro;
      if (!mc) return null;
      return h('div', { class: 'stack' }, h('h4', null, 'Influence macro · intensité ' + F.pct(mc.intensity * 100, 0)),
        h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' },
          h('thead', null, h('tr', null, ['Variante', 'Valeur finale', 'Drawdown max', 'Exposition moyenne', 'Acheté', 'Vendu', 'Ordres'].map((t) => h('th', null, t)))),
          h('tbody', null, mc.variants.map((v) => h('tr', { class: v.mode === res.meta.modulation.macroMode ? 'is-hl' : '' }, h('td', null, VARIANTS[v.mode]), h('td', { class: 'num' }, F.usd(v.finalValue, 0)),
            h('td', { class: 'num' }, F.pct(v.maxDrawdownPct, 1)), h('td', { class: 'num' }, F.pct(v.avgExposurePct, 1)), h('td', { class: 'num' }, F.usd(v.boughtUsd, 0)), h('td', { class: 'num' }, F.usd(v.soldUsd, 0)), h('td', { class: 'num' }, v.orders)))))),
        h('div', { class: 'small muted' }, 'Un frein baisse l\'exposition : comparer les drawdowns à exposition moyenne proche. Courbe du score : panneau « Score macro » des graphiques.'));
    }

    // ------------------------------------------------------------ graphique Rainbow de l'actif (même composant que l'onglet Rainbow)
    const assetSel = h('select', { 'aria-label': 'Actif affiché' });
    assetSel.addEventListener('change', () => selectAsset(assetSel.value));
    function showAssets(res) {
      const list = res.assets.filter((a) => a.chart);
      if (!list.length) { TIO.mount(assetBar); TIO.mount(rbBox); return; }
      const keep = list.some((a) => a.asset === assetSel.value) ? assetSel.value : list[0].asset;
      TIO.mount(assetSel, list.map((a) => h('option', { value: a.asset }, a.asset)));
      assetSel.value = keep;
      TIO.mount(assetBar, h('span', { class: 'small muted' }, 'Actif affiché'), assetSel, h('span', { class: 'small muted' }, 'Graphiques de l’onglet Rainbow : cours, bornes, ATH, To the moon, ordres (« bloqué » = ordre voulu non passé), bag, PnL, exposition.'));
      if (!rb) rb = TIO.expertChart(rbBox, { kind: 'full' });
      selectAsset(keep);
    }
    function selectAsset(sym) {
      if (!st.res || !rb) return;
      const a = st.res.assets.find((x) => x.asset === sym && x.chart); if (!a) return;
      assetSel.value = sym;
      rb.update(a.chart);
      rb.setWallet(st.res);
      const lk = (st.res.meta.links || []).find((x) => x.asset === sym);
      rb.setForeign(lk && lk.foreignUntil, st.res.meta.foreignUntil);
      rb.setEpisodes((st.report || st.res.episodes).episodes, sym);
    }
    // ------------------------------------------------------------ paramétrage rejoué (détail)
    const L = {
      type: 'Type de Trend', bearMultiplier: 'Seuil ATR vers Bear', bullMultiplier: 'Seuil ATR vers Bull', confirmBull: 'Clôtures pour passer Bull', confirmBear: 'Clôtures pour passer Bear', confirmSmaBull: 'Clôtures SMA pour passer Bull', confirmSmaBear: 'Clôtures SMA pour passer Bear',
      shortWindow: 'Fenêtre courte (j)', mediumWindow: 'Fenêtre moyenne (j)', longWindow: 'Fenêtre longue (j)', slopeScale: 'Échelle de pente', enter: 'Seuil ENTER', exit: 'Seuil EXIT',
      confirm: 'Confirmation (jours)', smaPeriod: 'SMA (période)', dualSma: '2 SMA', agreeSma: '2 SMA d’accord', atrPeriod: 'ATR (période)', atrMultiplier: 'k × ATR (SMA)', wickDown: 'Mèche basse', wickUp: 'Mèche haute',
      atrMultDown2: 'ATR × down2', atrMultDown1: 'ATR × down1', atrMultUp1: 'ATR × up1', atrMultUp2: 'ATR × up2', atrMultUp3: 'ATR × up3',
      buyReentryMode: 'Réarmement achat', sellReentryMode: 'Réarmement vente', trailingStopBuyPct: 'Stop suiveur achat (%)', trailingStopSellPct: 'Stop suiveur vente (%)',
      cooldownDays: 'Délai (jours)', fixedDelayDays: 'Délai fixe (jours)', sellFraction: 'Fraction vendue', allowSellDuringCooldown: 'Vente autorisée pendant le délai',
      cooldownAfterSellOn: 'Délai après vente', blockBuyAfterSellUntilDown2: 'Achat bloqué après vente jusqu’à down2',
      sellAllOnBearSwitch: 'Bull → Bear : vendre tout', bearSwitchCooldownDays: 'Bull → Bear : jours sans achat', bullSwitchRebuyCashPct: 'Bear → Bull : rachat du cash (%)', bullSwitchRebuyModulated: 'Rachat modulé par la Trend', bullSwitchRebuyVariationPct: 'Variation max. du rachat (%)',
      athOn: 'Modulation ATH', athRefDdBuyPct: 'ATH : drawdown de référence achat (%)', athRefDdSellPct: 'ATH : drawdown de référence vente (%)', athBuyMin: 'ATH : facteur achat min',
      athBuyMax: 'ATH : facteur achat max', athSellMax: 'ATH : facteur vente max', athSellMin: 'ATH : facteur vente min', moonOn: 'To the moon', moonReservePct: 'Réserve moon (%)',
      moonReserveRatchet: 'Réserve à cliquet', moonTrailingStopPct: 'Stop suiveur moon (%)', moonStopSellPct: 'Vente au stop moon (%)', multX2: 'Multiplicateur X2', multX1: 'Multiplicateur X1',
      multX0_5: 'Multiplicateur X0,5', multTriggered: 'Multiplicateur déclenché', baseAmount: 'Montant de base',
    };
    const fv = (v) => (v === null || v === undefined ? F.dash : typeof v === 'boolean' ? (v ? 'oui' : 'non') : typeof v === 'number' ? String(Math.round(v * 10000) / 10000) : typeof v === 'object' ? JSON.stringify(v) : String(v));
    /** Tableau libellé / valeur(s) : une colonne par objet (ex. jeu UP, jeu DOWN), lignes = union des clés. */
    function kvTable(cols) {
      const keys = []; cols.forEach((c) => Object.keys(c.obj || {}).forEach((k) => { if (c.obj[k] !== undefined && !keys.includes(k)) keys.push(k); }));
      return h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' }, h('thead', null, h('tr', null, [''].concat(cols.map((c) => c.title)).map((t) => h('th', null, t)))),
        h('tbody', null, keys.map((k) => h('tr', null, h('td', { class: 'muted' }, L[k] || k), cols.map((c) => h('td', { class: 'num' }, fv((c.obj || {})[k]))))))));
    }
    function renderParams(res) {
      const m = res.meta, mod = m.modulation || {};
      TIO.mount(paramBox,
        h('div', { class: 'small muted' }, 'Ce qui a été rejoué : une seule configuration (formulaire + affectation de chaque lien au lancement), pas un classement de plusieurs essais.'),
        h('h4', null, 'Wallet'),
        kvTable([{ title: 'Valeur', obj: { capital: F.usd(m.cash0, 0), frais: m.withCosts ? 'estimés' : 'sans', expositionMin: mod.exposureMin, expositionMax: mod.exposureMax, puissance: mod.power, biais: mod.bias, margeRegulation: mod.regulationMarginPct, plage: F.dayLong(m.from) + ' → ' + F.dayLong(m.to) } }]),
        (m.links || []).map((l) => {
          const pr = l.params; if (!pr) return null;
          return h('div', { class: 'stack' }, h('h4', null, l.asset + ' · ' + (l.affectationName || '—') + ' · ' + l.usedSource + (l.substituted ? ' (substitué)' : '')),
            h('div', { class: 'small muted' }, 'Priorité ' + l.priority + ' · bag ' + l.bagPercent + ' % · montant de base ' + (l.baseAmount === null || l.baseAmount === undefined ? 'du jeu' : l.baseAmount) + ' · fenêtre d’analyse ' + pr.analysisWindowMonths + ' mois · correspondance régime → jeu : ' + fv(pr.rangeMapping)),
            kvTable(pr.trend && pr.trend.bull
              ? [{ title: 'Trend Mix · SMA Bear', obj: Object.assign({}, pr.trend, { bull: undefined }) }, { title: 'SMA Bull', obj: pr.trend.bull }]
              : [{ title: 'Trend Mix', obj: pr.trend }]),
            kvTable((pr.sets || []).map((x) => ({ title: 'Jeu ' + x.name + ' · bornes / mécanisme', obj: x.tuning }))),
            kvTable((pr.sets || []).map((x) => ({ title: 'Jeu ' + x.name + ' · ATH / moon / multiplicateurs', obj: x.globals }))));
        }));
    }

    // ------------------------------------------------------------ tableau : épisodes / agrégat / gain
    const rows = new Map();
    function markRow(e) { rows.forEach((tr, ep) => tr.classList.toggle('is-hl', ep === e)); }
    const usd = (v) => F.usd(v, Math.abs(v) >= 1000 ? 0 : 2);
    const gainCells = (gn) => [gn.exposure, gn.timing, gn.fees, gn.total].map((v) => h('td', { class: 'num ' + TIO.sign(v) }, usd(v)));
    function renderReport(rep, state) {
      rows.clear();
      const stateEl = state ? (state.kind === 'error' ? h('div', { class: 'banner banner--down', role: 'alert' }, state.text) : h('div', { class: 'small muted' }, state.text)) : null;
      if (!rep) { TIO.mount(tableBox, stateEl); return; }
      const eps = rep.episodes || [];
      const epTable = eps.length ? h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' },
        h('thead', null, h('tr', null, ['Actif', 'Régime', 'Zone', 'Début', 'Fin', 'Jours', 'Acheté', 'Vendu', 'PnL réalisé', 'PnL latent', 'PnL total'].map((t) => h('th', null, t)))),
        h('tbody', null, eps.map((e) => {
          const tr = h('tr', { class: 'xsim__row' }, h('td', null, e.asset), h('td', null, e.regime), h('td', null, e.zoneLabel), h('td', null, F.dayLong(e.from)), h('td', null, F.dayLong(e.to)), h('td', { class: 'num' }, e.days),
            h('td', { class: 'num' }, usd(e.boughtUsdc)), h('td', { class: 'num' }, usd(e.soldUsdc)), h('td', { class: 'num ' + TIO.sign(e.pnlRealized) }, usd(e.pnlRealized)),
            h('td', { class: 'num ' + TIO.sign(e.pnlLatent) }, usd(e.pnlLatent)), h('td', { class: 'num ' + TIO.sign(e.pnlTotal) }, usd(e.pnlTotal)));
          tr.addEventListener('mouseenter', () => rb && rb.highlight(e)); tr.addEventListener('mouseleave', () => rb && rb.highlight(null));
          tr.addEventListener('click', () => rb && (selectAsset(e.asset), rb.zoomTo(e.from, e.to)));
          rows.set(e, tr); return tr;
        })))) : h('div', { class: 'small muted' }, 'Aucun épisode sur cette plage.');
      const agg = (rep.aggregates || []).length ? h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' },
        h('thead', null, h('tr', null, ['Régime', 'Zone', 'Épisodes', 'Jours', 'Acheté', 'Vendu', 'PnL total', 'Gain total'].map((t) => h('th', null, t)))),
        h('tbody', null, rep.aggregates.map((a) => h('tr', null, h('td', null, a.regime), h('td', null, a.zoneLabel), h('td', { class: 'num' }, a.episodes), h('td', { class: 'num' }, a.days),
          h('td', { class: 'num' }, usd(a.boughtUsdc)), h('td', { class: 'num' }, usd(a.soldUsdc)), h('td', { class: 'num ' + TIO.sign(a.pnlTotal) }, usd(a.pnlTotal)),
          h('td', { class: 'num ' + TIO.sign(a.gain.total) }, usd(a.gain.total))))))) : null;
      const gain = rep.gain ? h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' },
        h('thead', null, h('tr', null, ['', 'Exposition', 'Timing', 'Frais', 'Total'].map((t) => h('th', null, t)))),
        h('tbody', null, h('tr', null, h('td', null, h('strong', null, 'Total')), gainCells(rep.gain.total)),
          (rep.gain.assets || []).map((a) => h('tr', null, h('td', null, a.asset), gainCells(a.gain)))))) : null;
      TIO.mount(tableBox, stateEl, h('div', { class: 'small muted' }, F.dayLong(rep.from) + ' → ' + F.dayLong(rep.to) + ' · PnL total ' + usd(rep.pnlTotal)),
        epTable, agg ? h('h4', null, 'Agrégat zone × régime') : null, agg, gain ? h('h4', null, 'Répartition du gain (stratégie − DCA fixe)') : null, gain,
        (rep.notes || []).map((n) => h('div', { class: 'small muted' }, n)));
    }

    // recalcul serveur sur la plage visible : rebond ~400 ms, une requête à la fois, la dernière gagne
    function onVisibleRange(v) {
      if (!st.res || !st.res.episodes) return;
      g.clearTimeout(st.rangeTimer);
      st.rangeTimer = g.setTimeout(() => fetchRange(v), 400);
    }
    async function fetchRange(v) {
      if (st.rangeBusy) { st.rangePending = v; return; }
      st.rangeBusy = true;
      const id = st.res.episodes.resultId;
      renderReport(st.report || st.res.episodes, { kind: 'info', text: 'Recalcul sur la plage visible…' });
      try {
        const rep = await X.req('GET', API + '/simulations/episodes/' + encodeURIComponent(id) + '?from=' + v.from + '&to=' + v.to);
        st.report = rep;
        renderReport(rep, null);
        if (rb) rb.setEpisodes(rep.episodes, assetSel.value);
      } catch (e) {
        const gone = e && e.status === 404;
        renderReport(st.report || st.res.episodes, { kind: 'error', text: gone ? 'Résultat expiré : relancez la simulation.' : X.errorText(e) });
      } finally {
        st.rangeBusy = false;
        if (st.rangePending) { const p = st.rangePending; st.rangePending = null; fetchRange(p); }
      }
    }

    // ------------------------------------------------------------ chargement des défauts
    async function load() {
      TIO.mount(formBox, ui.loading(3));
      try {
        const d = await X.req('GET', API + '/simulations/full/defaults' + (st.walletId ? '?walletId=' + st.walletId : ''));
        st.def = d; st.walletId = d.walletId; st.withCosts = d.withCosts;
        const mem = X.memory.get('FULL', st.walletId, '');
        st.links = {}; st.presets = {};
        const assets = [...new Set(d.links.map((l) => l.asset))];
        await Promise.all(assets.flatMap((a) => ['trend', 'rainbow'].map((k) => X.presets(k, a).then((r) => { st.presets[k + ':' + a] = r || []; }).catch(() => { st.presets[k + ':' + a] = []; }))));
        d.links.forEach((l) => {
          const old = mem && mem.links && mem.links[l.bindingId];
          const dt = l.trendPresetId == null ? '' : String(l.trendPresetId), du = l.rainbowUpId == null ? '' : String(l.rainbowUpId), dd = l.rainbowDownId == null ? '' : String(l.rainbowDownId);
          st.links[l.bindingId] = { enabled: old ? old.enabled && l.usable : l.usable, baseAmount: old ? old.baseAmount : '', bagPercent: old ? old.bagPercent : '', minBuy: old && old.minBuy ? old.minBuy : '',
            deftrend: dt, defup: du, defdown: dd,
            trend: dt, up: du, down: dd };   // au chargement : toujours les presets affectés au lien
        });
        if (mem) { st.range = mem.range || st.range; ['cash', 'min', 'max', 'power', 'bias', 'margin', 'macroMode', 'macroPct'].forEach((k) => { st[k] = mem[k] || ''; }); st.costs = mem.costs !== false; btn.textContent = 'Relancer'; }
        else { st.costs = d.withCosts; btn.textContent = 'Simuler'; }
        renderForm();
        TIO.mount(rangeBox, X.rangeControl(st.range, touch));
      } catch (e) { TIO.mount(formBox, ui.error(e, load)); }
    }

    root.classList.add('tio-main--wide');
    TIO.mount(root, ui.pageHeader('Espace Expert', 'Simulateur'), X.mobileNotice(), X.tabs('simulateur'),
      h('div', { class: 'grid' }, ui.card('Paramètres', formBox, ui.cardOpts({ span: true })),
        ui.card('Simulation', h('div', { class: 'row' }, btn, cancel, stale), statusBox, resBox, assetBar, rbBox, ui.cardOpts({ span: true })),
        h('details', { class: 'card card--span xsim__details', open: true }, h('summary', { class: 'small' }, 'Paramétrage rejoué (détail)'), paramBox),
        h('details', { class: 'card card--span xsim__details' }, h('summary', { class: 'small' }, 'Épisodes · agrégat · répartition du gain'), tableBox)));
    load();
  });
})(window);
