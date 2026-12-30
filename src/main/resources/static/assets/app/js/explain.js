/* Explication d'une décision : frise Signal → Modulation → Plafonds → Plan → Exécution → Résultat et « Pourquoi ce montant ? ». */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt;

  const eps = 0.005;
  const stage = (title, text, kind) => h('div', { class: 'st ' + (kind || '') }, h('div', { class: 't' }, title), h('div', { class: 'd' }, text));
  const calc = (label, value, hint) => h('div', { class: 'row row--between' }, h('div', null, h('div', null, label), hint ? h('div', { class: 'muted small' }, hint) : null), h('div', { class: 'num' }, value));

  const num = (v) => (v === null || v === undefined || v === '' ? 0 : Number(v) || 0);
  const assetOf = (sym, plan) => (plan && (plan.assets || []).find((a) => a.assetSymbol === sym)) || null;

  /** Carry d'une ligne du plan : reprise (carry + achat du jour = mise visée), plafond par ordre atteint, reliquat reporté. Null si aucun carry. */
  function carryParts(pa, today) {
    if (!pa) return null;
    const cin = num(pa.carryInUsd), cout = num(pa.carryOutUsd), cap = num(pa.capUsd), spent = num(ui.planSpent(pa));
    const day = TIO.isNum(today) ? today : 0, wanted = cin + day;
    const short = spent > 0 && wanted - spent >= 0.5, clamped = short && cap > 0; // plafond connu seulement pour les exécutions enregistrées depuis V46
    if (!(cin > 0 || cout > 0 || short)) return null;
    const lines = [];
    if (cin > 0) lines.push('Carry repris : ' + F.usd(cin) + ' + achat du jour ' + F.usd(day) + ' = ' + F.usd(wanted) + '.');
    if (short) lines.push((clamped ? 'Plafond par ordre atteint (' + F.usd(cap) + ') : ' : 'Ordre exécuté en partie : ') + F.usd(spent) + ' dépensés sur ' + F.usd(wanted) + (cout > 0 ? ', ' + F.usd(cout) + ' reportés au prochain achat.' : ', reste non reporté.'));
    else if (cout > 0) lines.push(F.usd(cout) + ' reportés au prochain achat.');
    return { cin, cout, cap, spent, wanted, day, clamped, short, lines };
  }

  const switchTitle = (m) => m.switch === 'FULL_EXIT' ? 'Switch Bull → Bear : vente de tout le bag' : 'Switch Bear → Bull : rachat d\'une part du cash';
  const switchText = (m) => !TIO.isNum(m.finalAmountUsd) ? (m.rebuy && !m.rebuy.demandedPct ? 'aucun rachat demandé' : 'Bloqué par le plafond de bande') : F.usd(m.finalAmountUsd);
  /** Détail du rachat au retour Bull (absent des anciennes décisions) : référence, score, mode, demandé, calculé, retenu. */
  function rebuyText(r) {
    if (!r) return null;
    const pct = (v) => F.num(v, 1) + ' %';
    const parts = ['Rachat de référence ' + pct(r.basePct)];
    if (r.mode === 'TREND_SCORE') {
      parts.push(TIO.isNum(r.score) ? 'score ' + (r.score > 0 ? '+' : '') + F.num(r.score, 2) : 'score indisponible : part de référence utilisée', 'variation ± ' + pct(r.variationPct));
    } else parts.push('mode fixe');
    parts.push('rachat demandé ' + pct(r.demandedPct) + ' du cash');
    if (TIO.isNum(r.cashUsd)) parts.push('cash du calcul ' + F.usd(r.cashUsd));
    if (TIO.isNum(r.wantedUsd)) parts.push('montant demandé ' + F.usd(r.wantedUsd));
    if (r.capped) parts.push('réduit par les limites');
    if (r.blockReason && r.blockReason !== 'NONE') parts.push(TIO.blockLabel(r.blockReason));
    return parts.join(' · ');
  }

  const MACRO = { BRAKE: 'A · frein', BRAKE_SELL: 'B · frein + vente', SYMMETRIC: 'C · symétrique' };
  /** Ligne « macro » du journal : mode, score, multiplicateur du côté concerné ; en observation, rien n'est appliqué. */
  function macroLine(m, sell) {
    if (!m.macroMode) return null;
    const hint = (MACRO[m.macroMode] || m.macroMode) + ' · ' + (TIO.isNum(m.macroScore) ? 'score ' + (m.macroScore > 0 ? '+' : '') + F.num(m.macroScore, 2) : 'score indisponible') + (m.macroApplied ? '' : ' · observation : non appliqué');
    return calc('Influence macro', '× ' + F.num(sell ? m.macroSell : m.macroBuy, 2), hint);
  }

  /** Frise Signal → Modulation → Plafonds → Plan → Exécution → Résultat pour une décision (et le plan du même jour). */
  function pipeline(sym, d, plan) {
    const m = TIO.parseMod(d.modulation);
    const pa = assetOf(sym, plan);
    const steps = (pa && pa.steps) || [];
    const buy = m && m.signalBuyUsd > 0, sell = m && m.signalSellQty > 0;
    const final = m ? (TIO.isNum(m.finalAmountUsd) ? m.finalAmountUsd : m.modulatedBuyUsd) : null;
    const reduced = m && buy && TIO.isNum(final) && final < m.modulatedBuyUsd - eps;
    const sw = m && m.switch;

    const sSignal = sw ? stage('Signal', switchTitle(m) + (m.rebuy ? ' · ' + rebuyText(m.rebuy) : ''), 'ok') : m ? stage('Signal', buy ? 'Achat de base ' + F.usd(m.signalBuyUsd) : sell ? 'Vente ' + F.qty(m.signalSellQty) + ' ' + sym : 'Aucun signal aujourd\'hui', buy || sell ? 'ok' : '') : stage('Signal', F.dash, 'unknown');
    const sMod = sw ? stage('Modulation', 'Non appliquée à un ordre de switch') : m ? (m.exposureStatus === 'UNKNOWN'
      ? stage('Modulation', 'Exposition inconnue : bande ignorée · × ' + F.num(m.sideBuy, 2) + ' = ' + F.usd(m.modulatedBuyUsd), 'warn')
      : stage('Modulation', '× ' + F.num(m.sideBuy, 2) + (m.macroApplied ? ' (puissance, biais, macro) × ' : ' (puissance) × ') + F.num(m.bandBuy, 2) + ' (bande) = ' + F.usd(m.modulatedBuyUsd) + (m.productCapped ? ' · produit plafonné' : ''), 'ok')) : stage('Modulation', F.dash, 'unknown');
    let capText = 'Aucun plafond atteint', capKind = 'ok';
    if (d.blockReason) { capText = TIO.blockLabel(d.blockReason); capKind = TIO.statusKind(d.blockReason) === 'unknown' ? 'warn' : TIO.statusKind(d.blockReason); }
    else if (sw && !TIO.isNum(m.finalAmountUsd)) { capText = 'Plafond de bande atteint'; capKind = 'warn'; }
    else if (m && m.hardCap) { capText = 'Plafond de bande atteint · ' + F.usd(final); capKind = 'warn'; }
    else if (reduced) { capText = 'Réduit à ' + F.usd(final) + ' (cash, position ou plafonds)'; capKind = 'warn'; }
    const cp = carryParts(pa, TIO.isNum(final) ? final : 0);
    if (cp && cp.clamped && !d.blockReason) { capText = 'Plafond par ordre ' + F.usd(cp.cap) + ' atteint : ' + F.usd(cp.spent) + ' dépensés sur ' + F.usd(cp.wanted); capKind = 'warn'; }
    const sCap = m || d.blockReason ? stage('Plafonds', capText, capKind) : stage('Plafonds', F.dash, 'unknown');
    const sPlan = pa ? stage('Plan', (cp && cp.cin > 0 ? 'Carry ' + F.usd(cp.cin) + ' + achat ' + F.usd(cp.day) + ' = ' + F.usd(cp.wanted) + ' · ' : '') + (TIO.labels.plan[plan.status] || plan.status) + ' · ' + (pa.outcome || '') + (TIO.isNum(Number(pa.costPct)) && pa.costPct !== null ? ' · coût ' + F.pct(Number(pa.costPct), 2) : '') + (pa.blockReason ? ' · ' + TIO.blockLabel(pa.blockReason) : ''),
      pa.outcome === 'OK' ? 'ok' : pa.outcome === 'BLOCKED' ? 'down' : pa.outcome === 'DISABLED' ? 'warn' : '') : stage('Plan', plan ? 'Aucune ligne pour cet actif' : F.dash, 'unknown');
    const filled = steps.filter((s) => s.status === 'FILLED').length;
    const bad = steps.some((s) => ['REJECTED', 'CANCELED', 'UNKNOWN'].includes(s.status));
    const sExec = plan ? (steps.length
      ? stage('Exécution', filled + '/' + steps.length + ' ordre(s) exécuté(s)' + (plan.mode ? ' · ' + plan.mode : ''), bad ? 'down' : filled === steps.length ? 'ok' : 'warn')
      : stage('Exécution', plan.executionBlockReason ? TIO.blockLabel(plan.executionBlockReason) : 'Aucun ordre à envoyer', plan.executionBlockReason ? 'warn' : '')) : stage('Exécution', F.dash, 'unknown');
    const qty = steps.reduce((t, s) => t + (Number(s.filledSz) || 0), 0), fee = steps.reduce((t, s) => t + (Number(s.feeAmount) || 0), 0);
    const carryOut = pa && Number(pa.carryOutUsd) > 0 ? Number(pa.carryOutUsd) : 0;
    const sRes = filled ? stage('Résultat', F.qty(qty) + ' ' + sym + ' reçus · frais ' + F.usd(fee) + (carryOut ? ' · reporté ' + F.usd(carryOut) : ''), 'ok')
      : carryOut ? stage('Résultat', 'Reporté ' + F.usd(carryOut) + ' au jour suivant', 'warn') : stage('Résultat', F.dash, 'unknown');
    return h('div', { class: 'pipe' }, [sSignal, sMod, sCap, sPlan, sExec, sRes]);
  }

  /** « Pourquoi ce montant ? » : Simple = une phrase ; Avancé = chaîne de calcul ; Expert = journal brut. */
  function why(sym, d, pa) {
    const m = TIO.parseMod(d.modulation);
    if (!m) return ui.empty('Pas de détail pour ce jour', 'Le détail du calcul est conservé à partir de la première passe.');
    if (d.blockReason === 'ASSET_CAP') return [h('p', null, 'Achat annulé : le plafond fixé pour cet actif (Proportions entre actifs) est atteint.')];
    if (d.blockReason === 'BAND_LIMIT') return [h('p', null, TIO.bandLimitText(d.modulation) || TIO.blockLabel('BAND_LIMIT'))];
    const final = TIO.isNum(m.finalAmountUsd) ? m.finalAmountUsd : m.modulatedBuyUsd;
    if (m.switch) return [h('p', null, switchTitle(m) + ' : ' + switchText(m) + '. Ni puissance ni biais ne s\'appliquent.'), m.rebuy ? h('p', { class: 'muted' }, rebuyText(m.rebuy)) : null];
    const ret = m.return;
    if (ret && ret.applied) {
      const sell = ret.direction === 'SELL';
      return [h('p', null, 'Retour dans la bande : ' + (sell ? 'vente' : 'achat') + ' de ' + F.usd(ret.appliedUsd) + ' pour ramener l\'exposition dans la bande. Ni puissance ni biais ne s\'appliquent.'),
        ret.signalOpposite ? h('p', { class: 'muted' }, 'Le signal du jour allait dans l\'autre sens : le retour est prioritaire.') : null,
        TIO.modeAtLeast('advanced') ? h('div', { class: 'stack' },
          calc('Écart à la borne', F.usd(ret.gapUsd), 'montant à vendre / acheter pour atteindre la borne'),
          calc('Marge', F.usd(ret.marginUsd), 'plancher de l\'ordre du jour'),
          calc('Ordre du wallet', F.usd(ret.walletOrderUsd), ret.capped ? 'limité par le plafond de retour du jour (' + F.usd(ret.dayCapUsd, 0) + ')' : 'moitié de l\'écart, au moins la marge'),
          calc('Part de ce lien', F.usd(ret.linkOrderUsd), 'prorata de la valeur tradable des liens du wallet · plafond par ordre ' + F.usd(ret.orderCapUsd, 0))) : null];
    }
    const out = [];
    const st = d.strategyState, trend = st && TIO.trendLabel(st.trendRegime);
    const athPct = st && TIO.isNum(st.athDistance) ? st.athDistance * 100 : null;
    const facBuy = st && TIO.isNum(st.buyFactor) ? st.buyFactor : null;
    // Pourquoi ce signal : tendance, jeu de paramètres, zone du cours, distance à l'ATH.
    const why1 = st ? [trend ? 'Tendance ' + trend : null, st.activeSet ? 'jeu « ' + st.activeSet + ' »' : null, 'cours en ' + TIO.zoneLabel(st.zone),
      athPct !== null ? F.pct(athPct, 0) + ' sous l\'ATH' + (facBuy !== null && m.signalBuyUsd > 0 ? ' (facteur ATH × ' + F.num(facBuy, 2) + ')' : '') : null].filter(Boolean).join(' · ') : null;
    out.push(h('p', null, m.signalBuyUsd > 0
      ? 'Le signal du jour proposait ' + F.usd(m.signalBuyUsd) + '. Après vos réglages et les plafonds : ' + F.usd(final) + '.'
      : m.signalSellQty > 0 ? 'Le signal du jour proposait de vendre ' + F.qty(m.signalSellQty) + ' ' + sym + '.' : 'Le signal du jour ne proposait aucun achat.'));
    const cp = carryParts(pa, final);
    if (cp) cp.lines.forEach((l) => out.push(h('p', { class: 'carry-note' }, l)));
    if (why1) out.push(h('p', { class: 'muted' }, 'Signal : ' + why1 + '.'));
    if (TIO.modeAtLeast('advanced') && st) {
      const mach = TIO.stateText(st);
      out.push(h('div', { class: 'stack' },
        trend ? calc('Tendance', trend, st.activeSet ? 'jeu de paramètres ' + st.activeSet : null) : null,
        calc('Zone du cours', TIO.zoneLabel(st.zone), TIO.isNum(st.close) ? 'clôture ' + F.price(st.close) + (TIO.isNum(st.down2) ? ' · Down2 ' + F.price(st.down2) : '') : null),
        athPct !== null ? calc('Distance à l\'ATH', F.pct(athPct, 1), 'facteur achat × ' + F.num(facBuy, 2) + ' · vente × ' + F.num(st.sellFactor, 2)) : null,
        m.signalBuyUsd > 0 && facBuy > 0 ? calc('Montant de zone (avant ATH)', F.usd(m.signalBuyUsd / facBuy), 'signal ÷ facteur ATH = base × multiplicateur de zone') : null,
        mach ? calc('Machine', mach.label, mach.detail) : null));
    }
    if (TIO.modeAtLeast('advanced') && m.signalBuyUsd > 0) {
      out.push(h('div', { class: 'stack' },
        calc('Signal du jour', F.usd(m.signalBuyUsd)),
        calc(m.macroApplied ? '× Puissance, biais et macro' : '× Puissance et biais', F.num(m.sideBuy, 2), 'puissance ' + F.num(m.power, 2) + ' · biais ' + F.num(m.bias, 2)),
        macroLine(m, false),
        calc('× Facteur de bande', F.num(m.bandBuy, 2), m.exposureStatus === 'UNKNOWN' ? 'exposition inconnue : bande ignorée' : 'exposition globale ' + F.pct(m.exposureBefore, 0) + ' · bande ' + F.pct(m.bandMin, 0) + ' – ' + F.pct(m.bandMax, 0)),
        calc('= Montant modulé', F.usd(m.modulatedBuyUsd), m.productCapped ? 'produit plafonné à ' + F.num(m.productMax, 1) + '×' : null),
        TIO.isNum(m.cashBrakeFromUsd) ? calc('Frein cash', 'actif', F.usd(m.cashBrakeFromUsd) + ' demandés : achat limité au cash du wallet ÷ diviseur, sans report') : null,
        TIO.isNum(m.assetCapFromUsd) ? calc("Plafond de l'actif", 'actif', F.usd(m.assetCapFromUsd) + ' demandés : achat limité à la part fixée pour cet actif') : null,
        calc('Après plafonds', F.usd(final), m.hardCap ? 'plafond de bande atteint' : 'cash, position, plafonds'),
        cp && cp.cin > 0 ? calc('+ Carry repris', F.usd(cp.cin), 'reliquat non dépensé des jours précédents') : null,
        cp && cp.cin > 0 ? calc('= Mise visée', F.usd(cp.wanted)) : null,
        cp && cp.cap > 0 ? calc('Plafond par ordre', F.usd(cp.cap), cp.clamped ? 'atteint · dépensé ' + F.usd(cp.spent) : null) : null,
        cp && cp.cout > 0 ? calc('Reporté au prochain achat', F.usd(cp.cout)) : null,
        TIO.isNum(m.exposureBefore) && TIO.isNum(m.exposureAfter) ? calc('Exposition globale', F.pct(m.exposureBefore, 1) + ' → ' + F.pct(m.exposureAfter, 1), 'tous les portefeuilles') : null));
    }
    if (TIO.modeAtLeast('expert')) {
      out.push(h('details', null, h('summary', null, 'Journal brut'), h('table', { class: 'tbl' }, h('tbody', null,
        Object.entries(m).map(([k, v]) => h('tr', null, h('td', { class: 'muted' }, k), h('td', null, String(v))))))));
    }
    return out;
  }

  TIO.explain = { pipeline, why, assetOf, carryParts };
})(window);
