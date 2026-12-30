/* Journal : cœur partagé (Journal et widget « Journal de décisions » de l'Accueil). Fusionne décisions + plans + liens en jours × lignes
 * (une ligne par lien : actif × wallet), puis classe chaque ligne et chaque jour. Pas de rendu ici, pas d'accès réseau : fonctions pures. */
(function (g) {
  'use strict';
  const TIO = g.TIO;

  const isoDay = (offset) => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);
  const num = (v) => (v === null || v === undefined || v === '' ? null : Number(v));

  // ---------- fusion décisions + plans + liens : jour -> lignes ----------
  function buildDays(plans, decisions, bindings) {
    const byWallet = new Map(), byId = new Map();
    bindings.forEach((b) => { byId.set(b.id, b); byWallet.set(b.assetSymbol + '|' + b.walletId, b); });
    const days = new Map();
    const dayOf = (d) => { if (!days.has(d)) days.set(d, { day: d, plan: null, rows: new Map() }); return days.get(d); };
    const rowOf = (day, symbol, walletId) => {
      const key = symbol + '|' + walletId;
      if (!day.rows.has(key)) {
        const b = byWallet.get(key);
        day.rows.set(key, { symbol, walletId, bindingId: b ? b.id : null, exchange: b ? b.exchange : null, wallet: b ? b.walletName : null, mode: b ? b.executionMode : null, decision: null, planAsset: null, plan: null });
      }
      return day.rows.get(key);
    };
    decisions.forEach((d) => {
      const day = dayOf(d.day), row = rowOf(day, d.assetSymbol, d.walletId);
      row.decision = d;
      row.bindingId = d.bindingId;
      const b = byId.get(d.bindingId);
      if (b) { row.exchange = b.exchange; row.wallet = b.walletName; row.mode = b.executionMode; }
    });
    plans.forEach((p) => {
      const day = dayOf(p.day);
      if (!day.plan) {
        day.plan = p;
        (p.assets || []).forEach((a) => { const r = rowOf(day, a.assetSymbol, a.walletId); r.planAsset = a; r.plan = p; });
      }
    });
    return [...days.values()].sort((a, b) => (a.day < b.day ? 1 : -1)).map((d) => {
      d.rows = [...d.rows.values()].sort((a, b) => (a.symbol === b.symbol ? String(a.exchange).localeCompare(String(b.exchange)) : a.symbol.localeCompare(b.symbol)));
      d.rows.forEach(enrich);
      return d;
    });
  }
  function enrich(r) {
    const pa = r.planAsset, d = r.decision;
    r.action = (pa && pa.action) || (d && d.action) || 'NONE';
    r.state = d ? d.strategyState : null;
    const fee = pa && pa.feeTestLevel;
    const reason = (pa && pa.blockReason && pa.blockReason !== 'NONE') ? pa.blockReason : (d && d.blockReason && d.blockReason !== 'NONE') ? d.blockReason : null;
    const step = pa && (pa.steps || [])[0];
    const carryIn = pa ? num(pa.carryInUsd) : 0;
    // Mise réellement visée par l'ordre (jour + carry repris) et incident d'exécution (plafond, exécution partielle) : orange, un ordre est passé.
    const wanted = step && num(step.quoteAmount) > 0 ? num(step.quoteAmount) : null;
    const spent = TIO.ui.planSpent(pa);
    const clamped = !!(r.plan && /CAP_(ABSOLUTE_)?ORDER_CLAMPED/.test(String(r.plan.executionBlockReason || '')) && String(r.plan.executionBlockReason).includes(r.symbol));
    const hasCap = pa && pa.capUsd !== null && pa.capUsd !== undefined;
    r.incident = wanted !== null && spent !== null && wanted - spent >= 0.5
      ? { label: hasCap || clamped ? 'Plafond atteint' : 'Exécuté en partie', wanted, spent, cap: hasCap ? num(pa.capUsd) : null, rest: wanted - spent, carried: pa ? num(pa.carryOutUsd) : 0 } : null;
    r.alert = fee === 'RED' ? { kind: 'down', label: TIO.labels.fee.RED } : fee === 'WARNING' ? { kind: 'warn', label: TIO.labels.fee.WARNING }
      : reason ? { kind: reason === 'BELOW_MIN' ? 'warn' : 'down', label: TIO.blockLabel(reason) }
        : r.incident ? { kind: 'warn', label: r.incident.label } : pa && pa.warning ? { kind: 'warn', label: 'Avertissement' } : null;
    r.carryIn = carryIn;
    r.amount = d && num(d.amountUsdc) > 0 ? num(d.amountUsdc) : wanted;
    // Montant réellement visé : le jour + le carry repris (l'ordre porte la somme).
    r.wanted = wanted !== null ? wanted : r.amount !== null && r.amount !== undefined ? r.amount + carryIn : null;
    // Le Journal montre ce qui s'est réellement passé : le dépensé quand un ordre est passé, sinon la mise visée.
    r.effective = spent !== null ? spent : r.wanted;
    classify(r, reason);
    r.flow = flowOf(r);
  }

  // ---------- montants et frais ----------
  const executed = (s) => (s.status === 'FILLED' || s.status === 'PARTIAL') && Number(s.filledSz) > 0 && Number(s.avgFillPx) > 0;
  const usdcLeg = (steps, side) => steps.find((s) => s.side === side && String(s.instId).endsWith('-USDC'));

  /** Frais réel d'un ordre en USDC ; null si sa devise ne se convertit pas avec les prix de la chaîne. */
  function stepFeeUsd(s, chain) {
    const fee = Number(s.feeAmount) || 0, ccy = String(s.feeCurrency || '').toUpperCase();
    if (!fee || ccy === 'USDC') return fee;
    const [base, quote] = String(s.instId).split('-');
    const bridge = quote === 'USDC' ? null : chain.find((x) => x.instId === quote + '-USDC' && executed(x));
    const rate = quote === 'USDC' ? 1 : bridge ? Number(bridge.avgFillPx) : null;
    if (rate === null) return null;
    return ccy === base ? fee * Number(s.avgFillPx) * rate : ccy === quote ? fee * rate : null;
  }

  /**
   * Ce qu'une ligne a échangé : { sim, side, amount, fee, partialFee } (USDC), ou null. Réel = ordres exécutés uniquement ;
   * simulation = lignes de plan prêtes, frais estimés d'après le taux de chaque jambe.
   */
  function flowOf(r) {
    const pa = r.planAsset;
    if (!pa || (r.action !== 'BUY' && r.action !== 'SELL')) return null;
    const steps = pa.steps || [], side = r.action, leg = usdcLeg(steps, side);
    if (pa.simulated) {
      // le statut du plan (expiré, annulé...) ne concerne que les ordres réels : une simulation reste affichée
      if (pa.outcome !== 'OK') return null;
      const amount = side === 'BUY' ? r.effective : leg ? num(leg.quoteAmount) : null;
      if (!(amount > 0)) return null;
      return { sim: true, side, amount, fee: steps.reduce((t, s) => t + amount * (Number(s.feePct) || 0) / 100, 0), partialFee: false };
    }
    let amount = side === 'BUY' ? TIO.ui.planSpent(pa) : null;
    if (amount === null && leg && executed(leg)) amount = Number(leg.filledSz) * Number(leg.avgFillPx);
    const fees = steps.filter(executed).map((s) => stepFeeUsd(s, steps));
    if (!(amount > 0) && !fees.length) return null;
    return { sim: false, side, amount: amount || 0, fee: fees.reduce((t, v) => t + (v || 0), 0), partialFee: fees.includes(null) };
  }

  /** Totaux d'un ensemble de lignes, réel et simulation séparés : [{ sim, buy, sell, fee, pct, partialFee }] (vide si rien). */
  function totals(rows) {
    return [false, true].map((sim) => {
      const list = rows.map((r) => r.flow).filter((x) => x && x.sim === sim);
      if (!list.length) return null;
      const sum = (f) => list.reduce((t, x) => t + f(x), 0);
      const buy = sum((x) => (x.side === 'BUY' ? x.amount : 0)), sell = sum((x) => (x.side === 'SELL' ? x.amount : 0)), fee = sum((x) => x.fee);
      return { sim, buy, sell, fee, pct: buy + sell > 0 ? fee / (buy + sell) * 100 : null, partialFee: list.some((x) => x.partialFee) };
    }).filter(Boolean);
  }

  // ---------- classement d'une ligne ----------
  /** Catégories d'un jour, de la plus prioritaire à la moins prioritaire (hors « empty »). */
  const CATEGORIES = [
    { key: 'sell', label: 'Vente' },
    { key: 'blocked', label: 'Bloqué' },
    { key: 'boost', label: 'Renforcé' },
    { key: 'buy', label: 'Achat' },
    { key: 'carry', label: 'Reporté' },
    { key: 'none', label: 'Sans action' },
  ];
  const LABEL = { empty: 'Pas de décision' };
  CATEGORIES.forEach((c) => { LABEL[c.key] = c.label; });
  const ORDER = CATEGORIES.map((c) => c.key);
  const PLAN_NOT_PLAYED = new Set(['EXPIRED', 'FAILED', 'CANCELLED']);

  /**
   * r.cat : sell | blocked | boost | buy | carry | none, et r.note (texte du cas particulier : plan expiré, simulation, carry repris...).
   * - vente : action SELL ; achat : action BUY non bloquée ; renforcé : achat déclenché ×3 (state.buyKind TRIGGERED) ;
   * - reporté : achat sous le minimum de l'exchange, mise cumulée au jour suivant (carry sortant) ;
   * - bloqué : action BLOCKED, signal ramené à 0 par la bande (BAND_LIMIT) ou ligne de plan bloquée ;
   * - sans action : rien à faire, lien désactivé, ou achat voulu mais plan expiré / en échec / annulé (précisé dans la note).
   */
  function classify(r, reason) {
    const pa = r.planAsset, d = r.decision, plan = r.plan, st = r.state;
    const outcome = pa && pa.outcome;
    const carryOut = pa ? Number(pa.carryOutUsd) || 0 : 0;
    const notes = [];
    if (pa && pa.simulated) notes.push('simulation');
    if (pa && Number(pa.carryInUsd) > 0) notes.push('carry repris ' + TIO.fmt.usd(pa.carryInUsd));
    let cat;
    if (r.action === 'SELL') cat = outcome === 'BLOCKED' ? 'blocked' : outcome === 'DISABLED' ? 'none' : 'sell';
    else if (r.action === 'BUY') {
      if (outcome === 'DISABLED') { cat = 'none'; notes.push('exécution désactivée'); }
      else if (outcome === 'BLOCKED' && reason === 'BELOW_MIN' && carryOut > 0) cat = 'carry';
      else if (outcome === 'BLOCKED') cat = 'blocked';
      else if (plan && PLAN_NOT_PLAYED.has(plan.status) && !(plan.status === 'EXPIRED' && pa && pa.simulated)) { cat = 'none'; notes.push('plan ' + (TIO.labels.plan[plan.status] || plan.status).toLowerCase()); }
      else cat = st && st.buyKind === 'TRIGGERED' ? 'boost' : 'buy';
    } else if (r.action === 'BLOCKED' || (d && (d.blockReason === 'BAND_LIMIT' || d.blockReason === 'ASSET_CAP')) || outcome === 'BLOCKED') cat = 'blocked';
    else cat = 'none';
    r.cat = cat;
    r.note = notes.join(' · ');
    r.reason = cat === 'blocked' || cat === 'carry' ? reason : null;
  }

  /**
   * Catégorie d'un jour : { cats: [c] ou [c1, c2], label }. Une vente et un achat (ou renforcé) le même jour donnent deux catégories
   * (case coupée en diagonale : achat en haut à gauche, vente en bas à droite) ; sinon la plus prioritaire (vente > bloqué > renforcé >
   * achat > reporté > sans action) ; aucune ligne : « empty ».
   */
  function classifyDay(rows) {
    const has = (k) => rows.some((r) => r.cat === k);
    if (!rows.length) return { cats: ['empty'], label: LABEL.empty };
    if (has('sell') && (has('boost') || has('buy'))) {
      const b = has('boost') ? 'boost' : 'buy';
      return { cats: [b, 'sell'], label: LABEL[b] + ' et ' + LABEL.sell.toLowerCase() };
    }
    const top = ORDER.find(has);
    return { cats: [top], label: LABEL[top] };
  }

  const isSim = (r) => (r.planAsset ? !!r.planAsset.simulated : !!r.mode && r.mode !== 'ACTIVE');

  /** Le statut du plan n'est montré que sur une vraie anomalie : échec, blocage à l'exécution, ou ordre réel non exécuté. */
  function planProblem(plan) {
    if (!plan) return false;
    if (plan.status === 'FAILED' || plan.status === 'EXECUTING' || plan.executionBlockReason) return true;
    if (!['EXPIRED', 'PARTIAL', 'CANCELLED'].includes(plan.status)) return false;
    return (plan.assets || []).some((a) => !a.simulated && (a.steps || []).some((s) => s.status !== 'FILLED'));
  }

  /** Ligne d'un actif réellement sous gestion : lien en exécution réelle (ACTIVE) et ligne de plan non simulée. */
  const isManaged = (r) => r.mode === 'ACTIVE' && !(r.planAsset && r.planAsset.simulated);

  /** Fenêtre de n jours finissant aujourd'hui (UTC), du plus ancien au plus récent : [{ day, rows, cats, label }]. */
  function window(model, n, keep) {
    const byDay = new Map(model.map((d) => [d.day, d]));
    const out = [];
    for (let i = n - 1; i >= 0; i--) {
      const day = isoDay(-i), src = byDay.get(day);
      const rows = src ? src.rows.filter(keep || (() => true)) : [];
      out.push(Object.assign({ day, rows, plan: src ? src.plan : null }, classifyDay(rows)));
    }
    return out;
  }

  TIO.journalCore = { isoDay, num, buildDays, enrich, classify, classifyDay, totals, isSim, planProblem, window, isManaged, CATEGORIES, LABEL };
})(window);
