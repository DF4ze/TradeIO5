/* Fiche actif : rejeu des trades réels (PRU, frais, PnL, DCA fixe de référence) à partir d'une date de départ. Fonctions pures (aucun DOM). */
(function (g) {
  'use strict';
  const STABLES = ['USDC', 'USDT', 'DAI', 'FDUSD', 'TUSD', 'PYUSD', 'USDE', 'USD', 'ZUSD'];
  const EPS = 1e-12;
  const dayOf = (ts) => String(ts).slice(0, 10);

  /** Frais d'un trade : {base} = quantité prélevée sur un achat ; {usd} = valeur en dollars ; {known} = faux si devise non convertible. */
  function feeOf(t, sym) {
    const fee = Number(t.fee) || 0, cur = String(t.feeCurrency || '').toUpperCase(), price = Number(t.price);
    if (fee <= 0) return { base: 0, usd: 0, known: true };
    if (cur === String(sym).toUpperCase()) return t.side === 'BUY' ? { base: fee, usd: fee * price, known: true } : { base: 0, usd: fee * price, known: true };
    if (STABLES.includes(cur)) return { base: 0, usd: fee, known: true };
    return { base: 0, usd: 0, known: false };
  }

  /**
   * trades : BindingTradesDto.trades ; candles : [{day, close…}] croissantes ; start : 'AAAA-MM-JJ' ou nul (depuis le 1er trade) ;
   * walletQty : quantité détenue aujourd'hui (sert à la position d'ouverture quand une date de départ est choisie).
   * Retourne { byDay: {jour: stats du jour}, series: [{day, …}], summary } ou null sans trade ni position.
   */
  function compute(sym, trades, candles, start, walletQty) {
    const list = (trades || []).slice().sort((a, b) => (String(a.timestamp) < String(b.timestamp) ? -1 : 1));
    const from = start || (list.length ? dayOf(list[0].timestamp) : null);
    if (!from) return null;
    const kept = list.filter((t) => dayOf(t.timestamp) >= from);
    const days = candles.filter((c) => c.day >= from);
    if (!days.length) return null;
    let openQty = 0, mismatch = false;
    if (start && typeof walletQty === 'number' && Number.isFinite(walletQty)) {
      const net = kept.reduce((s, t) => s + (t.side === 'BUY' ? Number(t.quantity) - feeOf(t, sym).base : -Number(t.quantity)), 0);
      openQty = walletQty - net;
      mismatch = openQty < -1e-8; // plus acheté depuis la date que détenu : retraits ou ventes hors historique
      openQty = Math.max(0, openQty);
    }
    const openPrice = days[0].close, openValue = openQty * openPrice;
    let held = openQty, cost = openValue, realized = 0, soldCost = 0, bought = 0, sold = 0, fees = 0, unknownFees = 0, incomplete = false;
    const capital = kept.filter((t) => t.side === 'BUY').reduce((s, t) => s + Number(t.quantity) * Number(t.price), 0);
    const per = capital / days.length;
    let dcaQty = openQty, dcaSpent = openValue, k = 0;
    const byDay = {}, series = [];
    days.forEach((c, i) => {
      let d = null;
      const last = i === days.length - 1;
      // un trade d'un jour sans bougie (ou postérieur à la dernière) est rattaché à la bougie suivante (ou à la dernière)
      while (k < kept.length && (dayOf(kept[k].timestamp) <= c.day || last)) {
        const t = kept[k++], q = Number(t.quantity), p = Number(t.price), buy = t.side === 'BUY', f = feeOf(t, sym);
        d = d || { buy: side(), sell: side() };
        const s = buy ? d.buy : d.sell;
        s.n++; s.qty += q; s.amount += q * p; s.fees += f.usd; s.min = Math.min(s.min, p); s.max = Math.max(s.max, p); s.fills.push(t);
        fees += f.usd;
        if (!f.known) unknownFees++;
        if (buy) { bought += q * p; cost += q * p + (f.base ? 0 : f.usd); held += q - f.base; continue; }
        sold += q * p;
        const out = Math.min(q, held);
        if (q > held + EPS) incomplete = true;
        if (out <= EPS) continue;
        const avg = cost / held, gain = out * p - f.usd * (out / q) - out * avg;
        realized += gain; soldCost += out * avg; s.realized += gain; held -= out; cost -= out * avg;
        if (held <= EPS) { held = 0; cost = 0; }
      }
      dcaQty += per / c.close; dcaSpent += per;
      const value = held * c.close, latent = value - cost;
      const row = { day: c.day, close: c.close, qty: held, value, pru: held > EPS ? cost / held : null, latent, realized, total: realized + latent,
        bought, sold, invested: openValue + bought, fixedInvested: dcaSpent, fixedGain: dcaQty * c.close - dcaSpent };
      series.push(row);
      if (d) byDay[c.day] = Object.assign(d, row);
    });
    const last = series[series.length - 1];
    const base = openValue + bought;
    return {
      byDay, series,
      summary: { first: from, openQty, openPrice, openValue, mismatch, incomplete, unknownFees, bought, sold, net: bought - sold, fees,
        qty: last.qty, avg: last.pru, latent: last.latent, latentPct: last.qty > EPS && last.pru ? (last.close / last.pru - 1) * 100 : null,
        realized, realizedPct: soldCost > EPS ? realized / soldCost * 100 : null, base,
        dca: base > 0 ? { pnl: last.fixedGain, pct: last.fixedGain / last.fixedInvested * 100, days: days.length } : null },
    };
  }
  function side() { return { n: 0, qty: 0, amount: 0, fees: 0, min: Infinity, max: -Infinity, realized: 0, fills: [] }; }

  const api = { compute, feeOf };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else g.TIO.assetCore = api;
})(typeof window !== 'undefined' ? window : globalThis);
