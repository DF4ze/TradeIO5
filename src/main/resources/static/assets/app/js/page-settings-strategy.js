/* Réglages stratégiques : modulation (bande, puissance, biais, marge)
 * et son historique, retour dans la bande (aperçu, lancement, annulation), plafonds de dépense, puis par actif et exchange : mode d'exécution, part vendable, achat minimum. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt, EM = TIO.execMode;
  const PREF = '/api/user/preferences', MOD = '/api/user/modulation-settings', BIND = '/api/rainbow-live/bindings';
  // libellés de l'historique (le choix d'un profil n'est plus proposé sur cette page)
  const PROFILE_LABELS = { PRUDENT: 'Prudent', BALANCED: 'Équilibré', DYNAMIC: 'Dynamique', FULL: 'Full', CUSTOM: 'Custom' };
  const profileLabel = (p) => PROFILE_LABELS[p] || F.dash;
  const fail = (e) => TIO.toast(e.message, true);

  /** Exposition actuelle par exchange (lecture seule, tous wallets) : part en actifs de chacun, la bande restant globale. */
  function exchangeExposure(holdings) {
    if (!holdings) return null;
    const wallets = new Map();
    const of = (w) => wallets.get(w.walletId) || wallets.set(w.walletId, { name: w.walletName, exchange: w.exchange, assets: 0, cash: 0 }).get(w.walletId);
    holdings.assets.forEach((line) => line.parts.forEach((part) => { if (TIO.isNum(part.value)) of(part)[line.stable ? 'cash' : 'assets'] += part.value; }));
    (holdings.unavailable || []).forEach((w) => { of(w).unreadable = true; });
    const all = [...wallets.values()];
    if (!all.length) return null;
    return h('details', { class: 'xdetail' }, h('summary', null, 'Détail par exchange'), h('div', { class: 'list' }, all.map((w) => {
      const total = w.assets + w.cash;
      return h('div', { class: 'item small' }, h('span', { class: 'grow' }, ui.walletLabel(w, all)),
        h('span', { class: 'muted num' }, w.unreadable ? 'illisible' : 'actifs ' + F.usd(w.assets) + ' · cash ' + F.usd(w.cash)),
        h('strong', { class: 'num' }, !w.unreadable && total > 0 ? F.pct(w.assets / total * 100, 0) : '—'));
    })));
  }

  function modulationCard(state) {
    const info = ui.info();
    // la bande porte sur l'exposition globale (tous les exchanges réunis)
    const loader = () => Promise.all([TIO.get(MOD), TIO.safe(TIO.get('/api/portfolio/holdings'), null)])
      .then(([m, holdings]) => [m, holdings]);
    const card = ui.widget('Modulation', loader, ([m, holdings]) => {
      const mark = holdings ? holdings.exposurePct : null;
      const L = m.limits, S = m.settings;
      const cur = { min: S.exposureMin, max: S.exposureMax, power: S.power, bias: S.bias, margin: TIO.isNum(S.regulationMarginPct) ? S.regulationMarginPct : L.marginDefaultPct };
      const out = (id) => h('span', { class: 'num', id });
      const minOut = out(), maxOut = out(), marOut = out(), powOut = out(), biasOut = out();
      const bar = h('div');
      const paint = () => {
        minOut.textContent = F.pct(cur.min, 0); maxOut.textContent = F.pct(cur.max, 0); marOut.textContent = F.pct(cur.margin, 0); powOut.textContent = F.num(cur.power, 2) + '×'; biasOut.textContent = (cur.bias > 0 ? '+' : '') + F.num(cur.bias, 2);
        TIO.mount(bar, ui.exposureBand({ min: cur.min, max: cur.max, marginPct: cur.margin, value: mark }));
        info.set(ui.exposureBandTip(cur.min, cur.max, cur.margin).concat(['Chaque changement enregistré est ajouté à l\'historique.']));
      };
      const sMin = ui.slider({ min: 0, max: 100, step: 1, value: cur.min, label: 'Exposition minimale', onInput: (v) => { cur.min = Math.min(v, cur.max - L.minBandWidthPts); sMin.set(cur.min); paint(); } });
      const sMax = ui.slider({ min: 0, max: 100, step: 1, value: cur.max, label: 'Exposition maximale', onInput: (v) => { cur.max = Math.max(v, cur.min + L.minBandWidthPts); sMax.set(cur.max); paint(); } });
      const sMar = ui.slider({ min: L.marginMinPct, max: L.marginMaxPct, step: 1, value: cur.margin, marker: L.marginDefaultPct, label: 'Marge de régulation', onInput: (v) => { cur.margin = v; paint(); } });
      const sPow = ui.slider({ min: L.powerMin, max: L.powerMax, step: 0.05, value: cur.power, marker: 1, label: 'Puissance', onInput: (v) => { cur.power = v; paint(); } });
      const sBias = ui.slider({ min: -L.biasMax, max: L.biasMax, step: 0.05, value: cur.bias, marker: 0, label: 'Biais', onInput: (v) => { cur.bias = v; paint(); } });
      paint();
      // explications en infobulle sur le libellé (pas de texte permanent)
      const row = (label, o, s, hint) => h('div', { class: 'stack' }, h('div', { class: 'row row--between' }, hint ? ui.labelTip(h('span', { class: 'lbl muted' }, label), hint) : h('span', { class: 'lbl muted' }, label), o), s.el);
      // réglages d'abord ; l'aperçu (lecture seule) suit, pour ne pas confondre ses repères avec des curseurs
      return [h('div', { class: 'grid grid--3' }, row('Exposition minimale', minOut, sMin, 'Sous cette part en actifs, les achats sont amplifiés.'), row('Exposition maximale', maxOut, sMax, 'Au-dessus, les achats sont freinés et les ventes amplifiées. Écart minimal ' + F.num(L.minBandWidthPts, 0) + ' pts.'),
        row('Marge de régulation', marOut, sMar, 'Largeur de la zone de transition près de chaque borne, en % de la bande (défaut ' + F.num(L.marginDefaultPct, 0) + ' %). Plus elle est grande, plus la zone libre est étroite et la régulation précoce.')),
        h('div', { class: 'stack band-preview' }, h('div', { class: 'muted small' }, 'Aperçu de la bande et exposition globale actuelle'), bar, exchangeExposure(holdings)),
        h('div', { class: 'grid grid--2' }, row('Puissance', powOut, sPow, 'Multiplie tous les montants (repère 1×).'), row('Biais achat / vente', biasOut, sBias, '+ : achats favorisés, − : ventes favorisées.')),
        h('div', { class: 'row' }, h('button', { class: 'btn btn--primary', type: 'button', onclick: async () => {
          try {
            await TIO.put(MOD, { exposureMin: cur.min, exposureMax: cur.max, power: cur.power, bias: cur.bias, regulationMarginPct: cur.margin });
            TIO.toast('Modulation enregistrée'); state.reloadModulation(); state.reloadHistory();
          } catch (e) { fail(e); }
        } }, 'Enregistrer'))];
    }, { span: true, info });
    state.reloadModulation = () => card.reload();
    return card;
  }

  /** Proportions : plafond facultatif par actif, en % de l'exposition max (vide = libre). Ne bloque que les achats. */
  function proportionsCard() {
    const loader = () => Promise.all([TIO.safe(TIO.get(MOD + '/asset-caps'), null), TIO.safe(TIO.get('/api/portfolio/holdings'), null)]);
    const card = ui.widget('Proportions entre actifs', loader, ([d, holdings]) => {
      card.hidden = !d || !d.assets.length;
      if (card.hidden) return null;
      const inputs = d.assets.map((asset) => [asset, h('input', { class: 'input', type: 'number', min: '0', max: '100', step: 'any', inputmode: 'decimal', placeholder: 'libre', 'aria-label': 'Plafond ' + asset,
        value: TIO.isNum(d.caps[asset]) ? String(d.caps[asset]) : '' })]);
      // même unité que le plafond : valeur détenue (tous exchanges) en % de (expo max x total)
      const room = holdings ? holdings.total * d.exposureMax / 100 : 0;
      const current = (asset) => {
        if (!(room > 0)) return '';
        const line = holdings.assets.find((l) => l.assetSymbol === asset);
        if (line && !TIO.isNum(line.value)) return '';
        return ' · actuel ' + F.pct((line ? line.value : 0) / room * 100, 0);
      };
      /** Infobulle : valeur de l'actif détenue sur chaque exchange. */
      const holders = (asset) => {
        if (!holdings) return 'Soldes indisponibles.';
        const line = holdings.assets.find((l) => l.assetSymbol === asset);
        const parts = line ? line.parts : [];
        const wallets = parts.map((p) => ({ name: p.walletName, exchange: p.exchange }));
        // répartition entre exchanges : seulement s'il y en a plusieurs et un cours
        const held = parts.reduce((sum, p) => sum + (TIO.isNum(p.value) ? p.value : 0), 0);
        const rows = parts.map((p, i) => ui.walletLabel(wallets[i], wallets) + ' : ' + (TIO.isNum(p.value) ? F.usd(p.value) + (parts.length > 1 && held > 0 ? ' (' + F.pct(p.value / held * 100, 0) + ')' : '') : 'sans cours'));
        if (!rows.length) rows.push('Aucun exchange ne détient ' + asset + '.');
        const down = (holdings.unavailable || []).map((w) => ui.walletLabel({ name: w.walletName, exchange: w.exchange }, wallets));
        if (down.length) rows.push('Illisible : ' + down.join(', '));
        return rows.join('\n');
      };
      return [h('div', { class: 'note' }, 'Plafond par actif, en % de votre exposition maximale (' + F.pct(d.exposureMax, 0) + '). Vide : pas de limite. Un plafond atteint bloque les achats de cet actif, sans rien vendre.'),
        h('div', { class: 'grid grid--3' }, inputs.map(([asset, input]) => ui.field(h('span', null, ui.labelTip(asset, holders(asset)), current(asset)), input))),
        h('div', { class: 'row' }, h('button', { class: 'btn btn--primary', type: 'button', onclick: async () => {
          const caps = {};
          Object.entries(d.caps).forEach(([asset, pct]) => { if (!d.assets.includes(asset)) caps[asset] = pct; });
          inputs.forEach(([asset, input]) => { if (input.value !== '') caps[asset] = Number(input.value); });
          try { await TIO.put(MOD + '/asset-caps', { caps }); TIO.toast('Proportions enregistrées'); card.reload(); } catch (e) { fail(e); }
        } }, 'Enregistrer'))];
    }, { span: true });
    return card;
  }

  const RET = '/api/user/return-requests';
  const RET_STATUS = { ACTIVE: ['En cours', 'accent'], DONE: ['Terminé', 'ok'], CANCELLED: ['Annulé', 'warn'] };
  const RET_END = { IN_BAND: 'exposition revenue dans la bande', BAND_CHANGED: 'bande modifiée', CANCELLED_BY_USER: 'annulé par vous', NO_ELIGIBLE_LINK: 'aucun lien au-dessus du seuil des petits montants' };

  /** Résumé chiffré d'un aperçu : écart, premier ordre, plafonds, durée estimée (cours constant). */
  function previewSummary(p) {
    const sell = p.direction === 'SELL';
    return h('div', { class: 'stack' },
      h('div', { class: 'note' }, (sell ? 'Vente' : 'Achat') + ' pour ramener l\'exposition globale (' + F.pct(p.exposurePct, 1) + ') dans la bande ' + F.pct(p.bandMin, 0) + ' – ' + F.pct(p.bandMax, 0) + '.'),
      h('div', { class: 'row row--between' }, h('span', { class: 'muted' }, 'Écart à la borne'), h('span', { class: 'num' }, F.usd(p.gapUsd))),
      h('div', { class: 'row row--between' }, h('span', { class: 'muted' }, 'Premier ordre (tous liens)'), h('span', { class: 'num' }, F.usd(p.firstDayUsd))),
      h('div', { class: 'row row--between' }, h('span', { class: 'muted' }, 'Plafonds de retour'), h('span', { class: 'num' }, F.usd(p.orderCapUsd, 0) + ' / ordre · ' + F.usd(p.dayCapUsd, 0) + ' / jour')),
      p.noEligibleLink ? h('div', { class: 'banner banner--warn', role: 'status' }, 'Aucun lien éligible : tous sont sous le seuil des petits montants (' + F.usd(p.minLinkValueUsd, 0) + '). Le retour ne peut pas être lancé.') : null,
      (p.excludedLinks || []).length ? h('div', { class: 'note' }, 'Seuil des petits montants : ' + F.usd(p.minLinkValueUsd, 0) + ' de valeur tradable par lien. Exclus du retour : ' + p.excludedLinks.map((l) => l.asset + ' (' + F.usd(l.valueUsd, 2) + ')').join(', ') + '.') : null,
      TIO.isNum(p.estimatedDays) ? h('div', { class: 'row row--between' }, h('span', { class: 'muted' }, 'Étalement estimé'), h('span', { class: 'num' }, '≈ ' + F.usd(p.estimatedTotalUsd, 0) + ' sur ' + p.estimatedDays + (p.estimatedDays > 1 ? ' jours' : ' jour'))) : null,
      (p.legs || []).map((l) => h('div', { class: 'row row--between small' }, h('span', { class: 'muted' }, l.asset + ' : prix limite'), h('span', { class: 'num' }, F.price(l.limitPrice)))),
      (p.warnings || []).map((w) => h('div', { class: 'banner banner--warn', role: 'status' }, w)));
  }

  /** Une demande (en cours ou passée) : statut, bande, montants par jour ; annulation si en cours. */
  function requestView(r, reload) {
    const [label, kind] = RET_STATUS[r.status] || [r.status, ''];
    const days = (r.days || []).slice(-5).reverse();
    return h('div', { class: 'stack' },
      h('div', { class: 'row' }, ui.chip(label, kind), h('strong', null, (r.direction === 'SELL' ? 'Vente' : 'Achat') + ' · ' + (r.mode === 'LIMIT_PRICE' ? 'prix limite' + (TIO.isNum(r.limitPct) ? ' (' + F.pct(r.limitPct, 0) + ')' : '') : 'immédiat')),
        h('span', { class: 'muted small' }, 'bande ' + F.pct(r.bandMin, 0) + ' – ' + F.pct(r.bandMax, 0) + ' · depuis le ' + F.day(r.startDay)),
        r.endReason ? h('span', { class: 'muted small' }, '(' + (RET_END[r.endReason] || r.endReason) + ')') : null),
      days.length ? h('div', { class: 'list' }, days.map((d) => h('div', { class: 'item small' }, h('span', { class: 'num', style: { width: '120px' } }, F.day(d.day)), h('div', { class: 'grow' }, 'Ordre du jour : ' + F.usd(d.amountUsd))))) : null,
      r.status === 'ACTIVE' ? h('div', { class: 'row' }, h('button', { class: 'btn', type: 'button', onclick: async () => {
        try { await TIO.api('DELETE', RET + '/' + r.id); TIO.toast('Retour annulé'); reload(); } catch (e) { fail(e); }
      } }, 'Annuler le retour')) : null,
      r.status === 'ACTIVE' ? h('div', { class: 'note' }, 'Le détail du calcul de chaque ordre est dans « Pourquoi ce montant ? » du Journal. Annulation automatique quand l\'exposition est dans la bande ou si vous changez la bande.') : null);
  }

  /** Nouvelle demande : mode, aperçu (aucune écriture), confirmation. */
  function newRequest(reload) {
    const st = { mode: 'IMMEDIATE' };
    const pct = h('input', { type: 'number', min: '0', max: '99', step: 'any', value: '10', inputmode: 'decimal' });
    const out = h('div', { class: 'stack' }), limitBox = h('div'), actions = h('div', { class: 'row' });
    const body = () => ({ mode: st.mode, limitPct: st.mode === 'LIMIT_PRICE' ? Number(pct.value) : null });
    const paintMode = () => TIO.mount(limitBox, st.mode === 'LIMIT_PRICE' ? ui.field('Mouvement limite du cours (%)', pct, 'Le retour se fait au fil du mouvement du cours, jusqu\'à ce prix limite.') : null);
    const seg = ui.segmented([{ value: 'IMMEDIATE', label: 'Immédiat' }, { value: 'LIMIT_PRICE', label: 'Prix limite' }], st.mode, (v) => { st.mode = v; paintMode(); TIO.mount(out, null); TIO.mount(actions, previewBtn); }, 'Mode du retour');
    const previewBtn = h('button', { class: 'btn', type: 'button', onclick: async () => {
      try {
        const p = await TIO.post(RET + '/preview', body());
        TIO.mount(out, previewSummary(p));
        TIO.mount(actions, [p.noEligibleLink ? null : h('button', { class: 'btn btn--primary', type: 'button', onclick: async () => {
          try { await TIO.post(RET, body()); TIO.toast('Retour dans la bande lancé'); reload(); } catch (e) { fail(e); }
        } }, 'Confirmer le retour'), previewBtn]);
      } catch (e) { TIO.mount(out, h('div', { class: 'banner banner--warn', role: 'status' }, e.message)); TIO.mount(actions, previewBtn); }
    } }, 'Aperçu');
    paintMode(); TIO.mount(actions, previewBtn);
    return h('div', { class: 'stack' }, h('div', { class: 'note' }, 'Hors bande, ramène l\'exposition dans la bande par des ordres étalés, sans attendre un signal. Les plafonds de retour s\'appliquent.'), seg, limitBox, out, actions);
  }

  /** Retour dans la bande (exposition globale) ; masqué tant que l'interrupteur admin est coupé (sans demande en cours). */
  function returnCard() {
    const card = ui.widget('Retour dans la bande', () => TIO.safe(TIO.get(RET), null), (state) => {
      const shown = state && (state.enabled || state.active || (state.history || []).length);
      card.hidden = !shown; // rien à montrer (retour coupé, aucune demande) : le bloc n'apparaît pas
      if (!shown) return null;
      const reload = () => card.reload();
      return [state.active ? requestView(state.active, reload) : state.enabled ? newRequest(reload) : h('div', { class: 'note' }, 'Le retour dans la bande n\'est pas activé.'),
        (state.history || []).filter((r) => r.status !== 'ACTIVE').slice(0, 3).map((r) => requestView(r, reload))];
    }, { span: true });
    return card;
  }

  const MACRO_MODES = [{ value: 'OFF', label: 'Off' }, { value: 'BRAKE', label: 'A · Frein' }, { value: 'BRAKE_SELL', label: 'B · Frein + vente' }, { value: 'SYMMETRIC', label: 'C · Symétrique' }];
  const macroLabel = (v) => (MACRO_MODES.find((x) => x.value === v) || MACRO_MODES[0]).label;
  const MACRO_HELP = { OFF: 'La macro n\'agit pas sur les montants.', BRAKE: 'Macro défavorable : les achats sont réduits.',
    BRAKE_SELL: 'Macro défavorable : les achats sont réduits et les ventes augmentées.', SYMMETRIC: 'Macro défavorable : achète moins, vend plus. Macro favorable : achète plus, vend moins.' };

  /** Multiplicateurs du jour, même calcul que le serveur (MacroInfluence). */
  function macroFactors(mode, k, s) {
    if (mode === 'OFF' || !TIO.isNum(s)) return [1, 1];
    const bad = Math.max(0, -s);
    if (mode === 'BRAKE') return [1 - k * bad, 1];
    if (mode === 'BRAKE_SELL') return [1 - k * bad, 1 + k * bad];
    return [1 + k * s, 1 - k * s];
  }

  /** Influence de la jauge Macro : mode, intensité et effet du jour. */
  function macroCard(state) {
    const card = ui.widget('Influence macro', () => TIO.get(MOD + '/macro'), (m) => {
      const cur = { mode: m.mode, intensity: m.intensity || m.intensityMax / 2 };
      const out = h('span', { class: 'num' }), help = h('div', { class: 'note' }), today = h('div', { class: 'note' });
      const paint = () => {
        out.textContent = F.pct(cur.intensity * 100, 0);
        help.textContent = MACRO_HELP[cur.mode];
        const f = macroFactors(cur.mode, cur.intensity, m.score);
        today.textContent = TIO.isNum(m.score) ? 'Score macro du jour ' + (m.score > 0 ? '+' : '') + F.num(m.score, 2) + ' → achat × ' + F.num(f[0], 2) + ' · vente × ' + F.num(f[1], 2) : 'Score macro indisponible aujourd\'hui : aucun effet.';
      };
      const seg = ui.segmented(MACRO_MODES, cur.mode, (v) => { cur.mode = v; paint(); }, 'Mode d\'influence macro');
      const slider = ui.slider({ min: 0, max: m.intensityMax * 100, step: 5, value: cur.intensity * 100, label: 'Intensité', onInput: (v) => { cur.intensity = v / 100; paint(); } });
      paint();
      return [m.state === 'ACTIVE' ? null : h('div', { class: 'banner banner--warn', role: 'status' }, m.state === 'OFF' ? 'Coupée par l\'administrateur : aucun effet sur les ordres.' : 'En observation : l\'effet est calculé et journalisé, les ordres ne changent pas.'),
        seg, h('div', { class: 'row row--between' }, h('span', { class: 'lbl muted' }, 'Intensité (max ' + F.pct(m.intensityMax * 100, 0) + ')'), out), slider.el, help, today,
        h('div', { class: 'row' }, h('button', { class: 'btn btn--primary', type: 'button', onclick: async () => {
          try {
            await TIO.put(MOD + '/macro', { mode: cur.mode, intensity: cur.intensity });
            TIO.toast('Influence macro enregistrée'); card.reload(); state.reloadHistory();
          } catch (e) { fail(e); }
        } }, 'Enregistrer'))];
    }, { span: true });
    return card;
  }

  const changeParts = (b, a) => {
    const parts = [];
    if (b.exposureMin !== a.exposureMin || b.exposureMax !== a.exposureMax) parts.push('Bande ' + F.pct(b.exposureMin, 0) + ' – ' + F.pct(b.exposureMax, 0) + ' → ' + F.pct(a.exposureMin, 0) + ' – ' + F.pct(a.exposureMax, 0));
    if (b.power !== a.power) parts.push('Puissance ' + F.num(b.power, 2) + '× → ' + F.num(a.power, 2) + '×');
    if (b.bias !== a.bias) parts.push('Biais ' + F.num(b.bias, 2) + ' → ' + F.num(a.bias, 2));
    const macroOf = (v) => (v.macroMode && v.macroMode !== 'OFF' ? macroLabel(v.macroMode) + ' ' + F.pct((v.macroIntensity || 0) * 100, 0) : 'Off');
    if (macroOf(b) !== macroOf(a)) parts.push('Macro ' + macroOf(b) + ' → ' + macroOf(a));
    if (b.regulationMarginPct !== a.regulationMarginPct) parts.push('Marge ' + F.pct(b.regulationMarginPct, 0) + ' → ' + F.pct(a.regulationMarginPct, 0));
    return parts;
  };
  function historyCard(state) {
    const card = ui.widget('Historique de la modulation', () => TIO.get(MOD + '/history'), (items) => {
      if (!items.length) return ui.empty('Aucun changement', 'Chaque profil choisi ou réglage modifié sera listé ici.');
      return h('div', { class: 'list' }, items.map((e) => {
        const title = e.source === 'PROFILE' ? 'Profil ' + profileLabel(e.profileAfter) : 'Modification manuelle → ' + profileLabel(e.profileAfter);
        const parts = changeParts(e.before, e.after);
        return h('div', { class: 'item small' }, h('span', { class: 'num', style: { width: '120px' } }, F.dateTime(e.at)),
          h('div', { class: 'grow' }, h('strong', null, title), h('div', { class: 'muted' }, parts.length ? parts.join(' · ') : 'Profil changé, valeurs inchangées')));
      }));
    });
    state.reloadHistory = () => card.reload();
    return card;
  }

  function capsCard(state) {
    const c = state.prefs.caps;
    const order = h('input', { type: 'number', min: '0', step: 'any', value: c.maxOrderUsd ?? '', inputmode: 'decimal' });
    const day = h('input', { type: 'number', min: '0', step: 'any', value: c.maxDayUsd ?? '', inputmode: 'decimal' });
    const warn = h('div', { class: 'stack' });
    const paintWarn = () => TIO.mount(warn, (state.prefs.warnings || []).map((w) => h('div', { class: 'banner banner--warn', role: 'status' }, w)));
    paintWarn();
    const num = (el) => (el.value === '' ? null : Number(el.value));
    return ui.card('Plafonds de dépense',
      h('div', { class: 'note' }, 'Vos plafonds ne portent que sur les achats (les ventes ne sont jamais limitées). Par ordre : au plus ' + F.usd(c.absoluteMaxOrderUsd, 0) + ' (plafond du serveur) ; l\'achat est alors réduit, y compris un rachat au retour en tendance haussière. Par jour : au-delà, plus d\'achat. Vide = pas de plafond personnel.'),
      ui.field('Par ordre ($)', order), ui.field('Par jour ($)', day), warn,
      h('div', { class: 'row' }, h('button', { class: 'btn btn--primary', type: 'button', onclick: async () => {
        try { state.prefs = await ui.savePrefs(state.prefs, { maxOrderUsd: num(order), maxDayUsd: num(day) }); paintWarn(); TIO.toast('Plafonds enregistrés'); } catch (e) { fail(e); }
      } }, 'Enregistrer')));
  }

  /** Widget large : par exchange, la liste des actifs avec leur mode (Désactivé / Simulation / Actif) puis, en Avancé, part vendable et achat minimum. */
  function assetsWidget() {
    let widget;
    const refresh = () => widget.reload();
    const load = async () => {
      const [bindings, presets] = await Promise.all([TIO.get(BIND), TIO.safe(TIO.get('/api/rainbow-live/affectations'), [])]);
      const presetBase = Object.fromEntries(presets.map((p) => [p.id, p.globals && p.globals.baseAmount]));
      return bindings.map((b) => ({ b, presetBase: presetBase[b.affectationId] }));
    };
    const render = (items) => {
      if (!items.length) return ui.empty('Aucun actif géré', 'Reliez un actif à un exchange pour régler son mode et ses limites.', h('a', { class: 'btn btn--primary', href: TIO.href('/app/onboarding') }, 'Démarrer'));
      const groups = new Map();
      items.forEach((it) => { const k = it.b.exchange || 'Autre'; if (!groups.has(k)) groups.set(k, []); groups.get(k).push(it); });
      return [h('div', { class: 'note' }, 'Désactivé : rien n\'est joué. Simulation : toute la chaîne est jouée et chiffrée jusqu\'au plan d\'ordres (tag « Simulation » au Journal, dans Actifs gérés et sur les graphiques), sans rien envoyer. Actif : ordres réels (validation du premier ordre).'),
        ...[...groups.entries()].sort((x, y) => (x[0] < y[0] ? -1 : 1)).map(([name, list]) => h('section', { class: 'xgrp', 'aria-label': TIO.providerName(name) },
          h('div', { class: 'xgrp-head' }, h('span', null, TIO.providerName(name)), h('span', { class: 'muted small' }, list.length + (list.length > 1 ? ' actifs' : ' actif'))),
          list.sort((x, y) => x.b.priority - y.b.priority).map((it) => {
            const zone = h('div', { class: 'xzone stack' });
            return h('div', { class: 'xrow' }, h('div', { class: 'xid' }, ui.coin(it.b.assetSymbol), h('strong', { class: 'num' }, it.b.assetSymbol), EM.chip(it.b)),
              EM.control(it, refresh, zone), EM.limitsInline(it, refresh), zone);
          })))];
    };
    widget = ui.widget('Actifs et exchanges', load, render, { span: true });
    return widget;
  }

  /** Carry : remise à zéro de tous les liens (le reset d'un seul lien est sur sa ligne, Actifs et exchanges / Fiche Actif / Journal). */
  function carryCard() {
    return ui.card('Carry (achats reportés)', ui.setting('Remise à zéro', 'Un achat sous le minimum du provider, ou non dépensé en entier (plafond, arrondi), est reporté au prochain achat. Remettre à zéro abandonne ces montants pour tous vos liens, dès le prochain plan.',
      ui.resetCarryButton(null, null)));
  }

  TIO.start(function (root) {
    const holder = h('div', { class: 'grid grid--2' });
    const build = () => ui.load(holder, () => TIO.get(PREF), (prefs) => {
      const state = { prefs, reloadModulation() {}, reloadHistory() {} };
      const advanced = TIO.modeAtLeast('advanced');
      const mod = advanced ? modulationCard(state) : null;
      const hist = advanced ? historyCard(state) : null;
      return [mod, advanced ? proportionsCard() : null, advanced ? macroCard(state) : null, returnCard(), assetsWidget(), carryCard(), advanced ? capsCard(state) : null, hist];
    });
    build();
    TIO.mount(root, ui.pageHeader('Réglages stratégiques', 'Comment TradeIO achète et vend pour vous.'), ui.demoBanner(), ui.settingsTabs('strategy'), holder);
  });
})(window);
