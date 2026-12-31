/* Fiche actif : graphique (cours, bandes Rainbow, achats/ventes détaillés, bag, PnL), bilan à date de départ réglable, frise de décision, « Pourquoi ce montant ? ». */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt;
  const PERIODS = [{ value: '7d', label: '7 j' }, { value: '30d', label: '30 j' }, { value: '90d', label: '90 j' }, { value: '1y', label: '1 an' }, { value: 'all', label: 'Tout' }];

  const { pipeline, why } = TIO.explain;
  const PREF = '/api/user/ui-prefs/asset.countingStart';
  const num2 = (v) => (v === null || v === undefined || v === '' ? null : Number(v));

  function decisionRow(d, selected, onPick, where, pa) {
    const t = d.action;
    const chip = t === 'BUY' ? ui.chip('▲ Achat ' + F.usd(d.amountUsdc), 'ok') : t === 'SELL' ? ui.chip('▽ Vente', 'down')
      : t === 'BLOCKED' ? ui.chip('Bloqué · ' + TIO.blockLabel(d.blockReason), 'warn') : ui.chip('Sans action', 'plain');
    if (d.blockReason === 'BAND_LIMIT') { const tip = TIO.bandLimitText(d.modulation); if (tip) chip.setAttribute('data-tip', tip); }
    const carry = pa && ui.carryLabel(pa.carryInUsd, pa.carryOutUsd);
    return h('button', { class: 'item', type: 'button', 'aria-pressed': String(selected), style: { background: 'transparent', border: '0', 'border-top': '1px solid var(--line)', width: '100%', 'text-align': 'left', cursor: 'pointer', color: 'inherit' }, onclick: onPick },
      h('span', { class: 'num', style: { width: '64px' } }, F.day(d.day)), chip, carry ? h('span', { class: 'muted small' }, 'report ' + carry) : null, h('span', { class: 'grow' }), selected ? h('span', { class: 'chip chip--accent chip--plain' }, 'Détail ci-dessous') : null);
  }

  async function loadAll(sym) {
    const bindings = await TIO.get('/api/rainbow-live/bindings');
    const wallet = new URLSearchParams(g.location.search).get('wallet'); // exchange précis quand l'actif est sur plusieurs
    const b = bindings.find((x) => x.assetSymbol === sym && wallet && String(x.walletId) === wallet) || bindings.find((x) => x.assetSymbol === sym);
    if (!b) return { b: null };
    const [perf, decisions, plans, live, trades, candles, pref] = await Promise.all([
      TIO.safe(TIO.get('/api/portfolio/assets'), []),
      TIO.safe(TIO.get('/api/rainbow-live/decisions' + TIO.qs({ assetSymbol: sym })), []),
      TIO.safe(TIO.get('/api/rainbow-live/execution-plans'), []),
      TIO.safe(TIO.get('/api/rainbow-live/live-wallet'), []),
      TIO.safe(TIO.get('/api/rainbow-live/bindings/' + b.id + '/transactions'), null),
      TIO.safe(TIO.get('/api/rainbow-live/bindings/' + b.id + '/candles'), []),
      TIO.safe(TIO.get(PREF), null),
    ]);
    return { b, links: bindings.filter((x) => x.assetSymbol === sym), perf: (() => { const agg = perf.find((p) => p.assetSymbol === sym) || null; const part = agg && (agg.parts || []).find((x) => x.walletId === b.walletId); return part ? { ...agg, quantity: part.quantity, avgBuyPrice: part.avgBuyPrice, pnl: part.pnl, pnlPct: part.pnlPct, realizedPnl: part.realizedPnl, realizedPct: part.realizedPct, totalPnl: part.totalPnl, fees: part.fees, sells: part.sells, incomplete: part.incomplete } : agg; })(), decisions, plans, live: live.find((l) => l.assetSymbol === sym) || null, trades, candles, starts: (pref && pref.value && pref.value.starts) || {} };
  }

  const qtyTxt = (v) => F.num(v, v >= 1 ? 4 : 6);
  const signed = (v) => (v > 0 ? '+' : '') + F.usd(v, 2);
  const TREND = { UP: 'Haussier', BULL: 'Haussier', DOWN: 'Baissier', BEAR: 'Baissier', RANGE: 'Indécis' };
  const ORIGIN = { TRADEIO: 'TradeIO', MANUAL: 'manuel' };

  /** Lignes détaillées d'un jour (infobulle : résumé ; détail : en plus, chaque exécution). */
  function dayRows(st, candle, band, decision) {
    const tr = (l, v, cls) => h('tr', null, h('td', { class: 'muted' }, l), h('td', { class: 'num' + (cls ? ' ' + cls : '') }, v));
    const rows = [tr('Clôture', F.price(candle && candle.close))];
    const block = (label, s) => {
      if (!s.n) return;
      const avg = s.amount / s.qty, vsClose = candle && candle.close ? (avg / candle.close - 1) * 100 : null;
      const uniq = (fn) => [...new Set(s.fills.map(fn))].join(', ');
      rows.push(tr(label, s.n + ' exéc. · ' + qtyTxt(s.qty) + ' = ' + F.usd(s.amount, 2)),
        tr('  prix moyen', F.price(avg) + (vsClose === null ? '' : ' (' + F.signedPct(vsClose) + ' vs clôture)')),
        s.n > 1 ? tr('  min → max', F.price(s.min) + ' → ' + F.price(s.max)) : null,
        tr('  frais', F.usd(s.fees, 2) + (s.amount ? ' (' + F.num(s.fees / s.amount * 100, 2) + ' %)' : '')),
        tr('  exchange', uniq((t) => t.provider || '—')), tr('  origine', uniq((t) => ORIGIN[t.origin] || '—')),
        tr('  heures (UTC)', uniq((t) => String(t.timestamp).slice(11, 16))));
    };
    if (st) {
      block('▲ Achats', st.buy);
      block('▽ Ventes', st.sell);
      if (st.sell.n) rows.push(tr('  gain réalisé', signed(st.sell.realized), TIO.sign(st.sell.realized)));
      rows.push(tr('Position après', qtyTxt(st.qty) + ' ≈ ' + F.usd(st.value, 0)), tr('Prix moyen après', F.price(st.pru)),
        tr('Gain latent / réalisé', h('span', null, h('span', { class: TIO.sign(st.latent) }, signed(st.latent)), ' / ', h('span', { class: TIO.sign(st.realized) }, signed(st.realized)))));
    }
    if (band) rows.push(tr('Zone · tendance', (TIO.isNum(band.zone) ? band.zone : F.dash) + ' · ' + (TREND[band.trendRegime] || F.dash)), tr('SMA / ATR', F.price(band.sma) + ' / ' + F.price(band.atr)));
    if (decision) rows.push(tr('Décision moteur', decision.action === 'BUY' ? 'Achat ' + F.usd(decision.amountUsdc, 2) : decision.action === 'SELL' ? 'Vente'
      : decision.action === 'BLOCKED' ? 'Bloqué · ' + TIO.blockLabel(decision.blockReason) : 'Sans action'));
    return rows;
  }

  function fillsTable(st) {
    const fills = st.buy.fills.concat(st.sell.fills).sort((a, b) => (String(a.timestamp) < String(b.timestamp) ? -1 : 1));
    return h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' },
      h('thead', null, h('tr', null, ['Heure (UTC)', 'Sens', 'Exchange', 'Origine', 'Quantité', 'Prix', 'Montant', 'Frais'].map((t) => h('th', null, t)))),
      h('tbody', null, fills.map((t) => h('tr', null, h('td', null, String(t.timestamp).slice(11, 19)), h('td', null, t.side === 'BUY' ? '▲ Achat' : '▽ Vente'),
        h('td', null, t.provider || F.dash), h('td', null, ORIGIN[t.origin] || F.dash), h('td', { class: 'num' }, qtyTxt(Number(t.quantity))),
        h('td', { class: 'num' }, F.price(Number(t.price))), h('td', { class: 'num' }, F.usd(Number(t.quantity) * Number(t.price), 2)),
        h('td', { class: 'num' }, Number(t.fee) ? String(Number(t.fee)) + ' ' + (t.feeCurrency || '') : F.dash))))));
  }

  /** Données du graphique de simulation construites depuis le réel (bougies, bandes, rejeu des trades). */
  function chartDto(candles, bands, calc) {
    const byBand = new Map(((bands && bands.points) || []).map((p) => [p.day, p]));
    const rows = new Map(((calc && calc.series) || []).map((r) => [r.day, r]));
    const col = (fn) => candles.map((c) => { const v = fn(c); return v === undefined ? null : v; });
    const bandCol = (k) => col((c) => (byBand.has(c.day) ? byBand.get(c.day)[k] : null));
    const rowCol = (k) => col((c) => (rows.has(c.day) ? rows.get(c.day)[k] : null));
    const dayCol = (fn) => col((c) => { const st = calc && calc.byDay[c.day]; return st ? fn(st) : 0; });
    const cols = { o: col((c) => c.open), h: col((c) => c.high), l: col((c) => c.low), c: col((c) => c.close),
      sma: bandCol('sma'), atr: bandCol('atr'), down2: bandCol('boundDown2'), down1: bandCol('boundDown1'), up1: bandCol('boundUp1'), up2: bandCol('boundUp2'), up3: bandCol('boundUp3'),
      buyKind: dayCol((s) => (s.buy.n ? 1 : 0)), buyN: dayCol((s) => s.buy.n), buyAmt: dayCol((s) => s.buy.amount), buyQty: dayCol((s) => s.buy.qty),
      sellKind: dayCol((s) => (s.sell.n ? 1 : 0)), sellN: dayCol((s) => s.sell.n), sellProc: dayCol((s) => s.sell.amount), sellQty: dayCol((s) => s.sell.qty),
      ath: bandCol('ath'), moonEntry: col((c) => (byBand.has(c.day) && byBand.get(c.day).moonEntry ? 1 : 0)) };
    if (calc) {
      Object.assign(cols, { pos: rowCol('qty'), reserve: col(() => null), bagValue: rowCol('value'), pru: rowCol('pru'), potential: rowCol('latent'),
        realized: rowCol('realized'), total: rowCol('total'), invested: rowCol('invested'), fixedInvested: rowCol('fixedInvested'), fixedGain: rowCol('fixedGain') });
    }
    const trend = candles.map((c) => { const r = byBand.has(c.day) ? byBand.get(c.day).trendRegime : null; return r === 'UP' ? 1 : r === 'DOWN' ? 2 : 0; });
    return { d: candles.map((c) => c.day), trend, active: candles.map(() => true), cols, wallet: null, sets: [] };
  }

  /** Premier jour affiché pour une période. */
  function periodStart(period, candles, trades, bands) {
    const days = { '7d': 7, '30d': 30, '90d': 90, '1y': 365 }[period];
    if (days) return new Date(Date.now() - (days - 1) * 86400000).toISOString().slice(0, 10);
    const firsts = [((trades && trades.trades) || []).map((t) => String(t.timestamp).slice(0, 10)).sort()[0], bands && bands.points && bands.points.length ? bands.points[0].day : null].filter(Boolean).sort();
    return firsts.length ? new Date(Date.parse(firsts[0] + 'T00:00:00Z') - 30 * 86400000).toISOString().slice(0, 10) : candles.length ? candles[0].day : '';
  }

  function render(sym, data) {
    const { b, links, perf, decisions, plans, trades, candles, starts } = data;
    if (!b) return ui.empty('Actif non suivi', sym + ' n\'est relié à aucun exchange.', h('a', { class: 'btn btn--primary', href: TIO.href('/app/onboarding') }, 'Démarrer'));

    const state = { period: '90d', selected: decisions[0] || null, chart: null, start: starts[b.id] || null, bands: null, candles, shownDays: [] };
    const planFor = (d) => (d ? plans.find((p) => p.day === d.day) || null : null);

    // --- carry en cours du lien (dernier plan) + reset ---
    const carryLine = plans.flatMap((p) => (p.assets || []).filter((x) => x.assetSymbol === sym && x.walletId === b.walletId && !x.simulated))
      .map((x) => num2(x.carryOutUsd)).find((v) => v !== null);
    const carryNode = carryLine > 0 ? h('div', { class: 'row small' }, h('span', { class: 'carry', 'aria-hidden': 'true' }),
      h('span', null, 'Report en cours : ' + F.usd(carryLine) + ', repris au prochain achat.'), ui.resetCarryButton(b.id, () => g.location.reload())) : null;

    // --- en-tête ---
    const headCard = ui.card(null, h('div', { class: 'row' }, ui.coin(sym), h('div', { class: 'grow' }, h('div', { class: 'num value-lg' }, sym), h('div', { class: 'muted small' }, TIO.walletTitle(b.exchange, b.walletName))),
      ui.statusChip(b.tradability, null)),
      h('div', { class: 'stats' }, ui.stat('Cours', F.price(perf && perf.price)), ui.stat('Position', F.qty(perf && perf.quantity)), ui.stat('Valeur', F.usd(perf && perf.value, 0)),
        ui.stat('Latent', h('span', null, ui.profit(perf && perf.pnl), perf && TIO.isNum(perf.pnlPct) ? ' (' + F.signedPct(perf.pnlPct) + ')' : '')), ui.stat('Réalisé', ui.profit(perf && perf.realizedPnl)), ui.stat('Total', ui.profit(perf && perf.totalPnl)), ui.stat('Prix moyen', F.price(perf && perf.avgBuyPrice))),
      carryNode, TIO.charts.priceVsAvg(perf && perf.price, perf && perf.avgBuyPrice), ui.cardOpts({ hero: true, span: true }));

    // --- graphique ---
    const simTrades = plans.flatMap((p) => (p.assets || []).filter((a) => a.simulated && a.assetSymbol === sym && a.walletId === b.walletId && a.outcome === 'OK' && (a.action === 'BUY' || a.action === 'SELL')).map((a) => ({ day: p.day, side: a.action })));
    const chartBox = h('div', { tabindex: '0', 'aria-label': 'Graphique du cours ' + sym });
    const status = h('div', { class: 'row small muted' });
    const summaryBox = h('div', { class: 'stack' });
    const walletQty = perf ? Number(perf.quantity) : null;
    const compute = () => TIO.assetCore.compute(sym, (trades && trades.trades) || [], candles, state.start, walletQty);
    let calc = compute();
    const decisionOf = (day) => decisions.find((d) => d.day === day) || null;
    const bandOf = (day) => ((state.bands && state.bands.points) || []).find((p) => p.day === day) || null;
    const candleOf = (day) => state.candles.find((c) => c.day === day) || null;
    const statsOf = (day) => (calc && calc.byDay[day]) || null;
    /** Position simulée d'un jour : valeurs figées du moteur (montant de sa décision), sinon rejeu. */
    const simOf = (day) => {
      const p = bandOf(day), d = decisionOf(day);
      const planned = simTrades.find((t) => t.day === day);
      const side = planned ? planned.side : p && (p.action === 'BUY' || p.action === 'SELL') ? p.action : null;
      if (!side) return null;
      const own = side === 'BUY' && d && d.action === 'BUY' && Number(d.amountUsdc) > 0 ? Number(d.amountUsdc) : null;
      const replayed = p ? (side === 'BUY' ? p.buyAmount : p.sellAmount) : null;
      return { side, amount: own !== null ? own : TIO.isNum(replayed) ? replayed : null };
    };
    const simRow = (s) => (s ? h('tr', null, h('td', { class: 'muted' }, 'Simulé'), h('td', { class: 'num' }, (s.side === 'BUY' ? '▲ Achat ' : '▽ Vente ') + (s.amount === null ? '' : F.usd(s.amount, 2)))) : null);
    const chartOpts = {
      kind: 'asset',
      dayTip: (day, o) => {
        const st = statsOf(day), sim = o.sim ? simOf(day) : null;
        if (!st && !sim && !bandOf(day)) return null;
        return [h('div', { class: 'xsim__tiphead' }, h('strong', null, F.dayLong(day))), h('table', { class: 'tbl' }, h('tbody', null, dayRows(st, candleOf(day), bandOf(day), decisionOf(day)), simRow(sim)))];
      },
      detail: (day, o) => {
        const st = statsOf(day);
        return [h('div', { class: 'small muted' }, 'Détail du ' + F.dayLong(day) + ' (survol ou clic)'), st ? fillsTable(st) : null,
          h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' }, h('tbody', null, dayRows(st, candleOf(day), bandOf(day), decisionOf(day)), simRow(o.sim ? simOf(day) : null))))];
      },
      extraMarkers: (o) => {
        if (!o.sim) return [];
        const color = getComputedStyle(document.documentElement).getPropertyValue('--accent').trim();
        return state.shownDays.map((day) => {
          const s = simOf(day);
          if (!s) return null;
          const sell = s.side === 'SELL', amt = s.amount === null ? '' : (sell ? '-' : '+') + F.num(s.amount, s.amount < 10 ? 1 : 0);
          return { time: day, position: sell ? 'aboveBar' : 'belowBar', shape: sell ? 'arrowDown' : 'arrowUp', color, text: amt, size: 0.8 };
        }).filter(Boolean);
      },
      legend: (o, dot, C) => {
        const total = (list) => F.usd(list.reduce((t, v) => t + v, 0), 0) + ' (' + list.length + ')';
        const real = (side) => total(state.shownDays.map(statsOf).filter((s) => s && s[side].n).map((s) => s[side].amount));
        const sims = state.shownDays.map(simOf).filter(Boolean);
        const sim = (side) => total(sims.filter((s) => s.side === side).map((s) => s.amount || 0));
        return [o.markers ? [dot(C.up, 'acheté ' + real('buy')), dot(C.down, 'vendu ' + real('sell'))] : null,
          o.sim ? dot(C.accent, 'simulé : acheté ' + sim('BUY') + ' · vendu ' + sim('SELL')) : null,
          o.pru ? dot(C.text, 'prix moyen') : null,
          o.bands ? [dot(C.muted, 'SMA'), dot(C.s3, 'DOWN2 / DOWN1'), dot(C.s1, 'UP1'), dot(C.s0, 'UP2 / UP3')] : null,
          o.athMoon ? dot(C.warn, 'ATH · MOON') : null].flat(2).filter(Boolean);
      },
    };
    const draw = () => {
      const first = periodStart(state.period, state.candles, trades, state.bands);
      const shown = state.candles.filter((c) => c.day >= first);
      state.shownDays = shown.map((c) => c.day);
      if (state.chart) state.chart.update(chartDto(shown, state.bands, calc));
    };
    const noCandles = () => TIO.mount(status, state.candles.length ? null : 'Bougies indisponibles.');
    // bandes recalculées sur toute la période ; là où le moteur a réellement joué, ses valeurs figées priment
    const refreshBands = async () => {
      TIO.mount(status, 'Chargement…');
      try {
        const url = (simulated) => '/api/rainbow-live/bindings/' + b.id + '/bands' + TIO.qs({ period: state.period, simulated: simulated ? 'true' : null });
        const [frozen, sim] = await Promise.all([TIO.get(url(false)), TIO.get(url(true))]);
        const byDay = new Map(sim.points.map((p) => [p.day, p]));
        frozen.points.forEach((p) => {
          const s = byDay.get(p.day) || {};
          byDay.set(p.day, Object.assign({}, p, { ath: s.ath, moonEntry: s.moonEntry, buyAmount: s.buyAmount, sellAmount: s.sellAmount }));
        });
        state.bands = { points: [...byDay.values()].sort((x, y) => (x.day < y.day ? -1 : 1)) };
        draw();
        noCandles();
      } catch (e) { TIO.mount(status, ui.error(e, refreshBands)); }
    };
    // bougies d'un autre exchange de l'utilisateur (affichage seul : trades, bandes et bilan restent ceux de ce lien)
    const cache = { [b.id]: candles };
    const pickCandles = async (id) => {
      TIO.mount(status, 'Chargement…');
      try {
        cache[id] = cache[id] || await TIO.get('/api/rainbow-live/bindings/' + id + '/candles');
        state.candles = cache[id];
        draw();
        noCandles();
      } catch (e) { TIO.mount(status, ui.error(e, () => pickCandles(id))); }
    };
    let providerPick = null;
    if (links.length > 1) {
      const sel = h('select', { class: 'pick' }, links.map((l) => h('option', { value: String(l.id) }, TIO.walletTitle(l.exchange, l.walletName))));
      sel.value = String(b.id);
      sel.addEventListener('change', () => pickCandles(Number(sel.value)));
      providerPick = h('label', { class: 'row small' }, h('span', null, 'Bougies'), sel);
    }
    const chartCard = ui.card('Cours, achats / ventes et gain',
      h('div', { class: 'row row--between' }, ui.periods(PERIODS, state.period, (v) => { state.period = v; refreshBands(); }), providerPick),
      status, chartBox,
      h('p', { class: 'note' }, 'Simulé = ce que le moteur aurait fait (montant de référence du preset, rien d\'envoyé) ; avant son premier passage, rejoué à froid depuis le début de la période.'),
      ui.cardOpts({ span: true }));

    // --- bilan, à partir d'une date de départ réglable ---
    const pct = (n) => (TIO.isNum(n) ? ' (' + F.signedPct(n) + ')' : '');
    const startInput = h('input', { type: 'date', max: new Date().toISOString().slice(0, 10), 'aria-label': 'Date de départ du comptage' });
    const startError = h('span', { class: 'small down' });
    const saveStart = async (value) => {
      const next = Object.assign({}, starts);
      if (value) next[b.id] = value; else delete next[b.id];
      try {
        await TIO.api('PUT', PREF, { value: { starts: next } });
        if (value) starts[b.id] = value; else delete starts[b.id];
        state.start = value || null;
        calc = compute();
        TIO.mount(startError);
        paintSummary();
        draw();
      } catch (e) { TIO.mount(startError, 'Date non enregistrée : ' + e.message); }
    };
    startInput.addEventListener('change', () => saveStart(startInput.value));
    const paintSummary = () => {
      const sm = calc && calc.summary;
      startInput.value = state.start || (sm ? sm.first : '');
      const picker = h('div', { class: 'row small' }, h('span', null, 'Compter depuis le'), startInput,
        state.start ? h('button', { type: 'button', class: 'btn', onclick: () => saveStart(null) }, 'Depuis le 1er achat') : null, startError);
      if (!sm) { TIO.mount(summaryBox, picker, ui.empty('Rien à compter', 'Aucune transaction sur ce lien (ou aucune bougie depuis la date choisie).')); return; }
      // sans date choisie : position et PnL du serveur (inchangé) ; avec date : rejeu local depuis la position d'ouverture
      const own = !!state.start;
      const last = own ? (perf && TIO.isNum(perf.price) ? perf.price : calc.series[calc.series.length - 1].close) : null;
      const latent = own && sm.avg ? sm.qty * (last - sm.avg) : own ? 0 : null;
      const remaining = own ? sm.qty * last : perf && TIO.isNum(perf.price) ? perf.quantity * perf.price : null;
      const gain = remaining === null ? null : sm.sold + remaining - sm.bought - sm.openValue;
      TIO.mount(summaryBox, picker, h('div', { class: 'stats' },
        own ? ui.stat('Position de départ (au cours du jour)', qtyTxt(sm.openQty) + ' × ' + F.price(sm.openPrice) + ' = ' + F.usd(sm.openValue, 0)) : null,
        ui.stat('Total investi (achats − ventes)', F.usd(sm.net, 0)), ui.stat('Total achats', F.usd(sm.bought, 0)), ui.stat('Total ventes', F.usd(sm.sold, 0)),
        ui.stat('Valeur position restante', F.usd(remaining, 0)),
        ui.stat('Gain total', h('span', null, ui.profit(gain), pct(gain !== null && sm.base > 0 ? gain / sm.base * 100 : null))),
        ui.stat('Réalisé', h('span', null, ui.profit(own ? sm.realized : perf && perf.realizedPnl), pct(own ? sm.realizedPct : perf && perf.realizedPct))),
        ui.stat('Gain latent', h('span', null, ui.profit(own ? latent : perf && perf.pnl), pct(own ? (sm.avg ? (last / sm.avg - 1) * 100 : null) : perf && perf.pnlPct))),
        ui.stat('Frais', F.usd(sm.fees, 2) + (sm.unknownFees ? ' (+' + sm.unknownFees + ' non convertis)' : '')),
        ui.stat('Gain d\'un DCA fixe (même capital, ' + (sm.dca ? sm.dca.days + ' j' : '—') + ')', sm.dca ? h('span', null, ui.profit(sm.dca.pnl), pct(sm.dca.pct)) : F.dash)),
        own ? h('p', { class: 'note' }, 'Position de départ = quantité détenue aujourd\'hui − achats + ventes depuis cette date. Un transfert ou retrait fait après la date fausse encore le calcul.') : null,
        sm.mismatch || sm.incomplete ? h('p', { class: 'note' }, 'Historique incohérent avec la quantité détenue (transfert ou retrait non suivi).') : null);
    };
    paintSummary();
    const summaryCard = ui.card('Bilan', summaryBox, ui.cardOpts({ span: true }));

    // --- décisions / frise / pourquoi ---
    const pipeBox = h('div', { class: 'stack' }), whyBox = h('div', { class: 'stack' }), listBox = h('div', { class: 'list' });
    const paint = () => {
      const d = state.selected;
      TIO.mount(listBox, decisions.slice(0, 10).map((x) => decisionRow(x, x === d, () => { state.selected = x; paint(); }, TIO.walletName(b.walletName), TIO.explain.assetOf(sym, planFor(x)))));
      TIO.mount(pipeBox, d ? [h('div', { class: 'muted small' }, 'Décision du ' + F.dayLong(d.day)), pipeline(sym, d, planFor(d))] : ui.empty('Aucune décision', 'La première décision arrive après la prochaine passe.'));
      TIO.mount(whyBox, d ? why(sym, d, TIO.explain.assetOf(sym, planFor(d))) : ui.empty('Aucune décision'));
    };
    paint();

    const grid = h('div', { class: 'grid grid--2 span-all' },
      ui.card('Dernières décisions', listBox, decisions.length ? null : ui.empty('Aucune décision', 'Elles apparaissent après la première passe.')),
      ui.card('Pourquoi ce montant ?', whyBox),
      ui.card('Frise de décision', pipeBox, ui.cardOpts({ span: true })));

    g.requestAnimationFrame(() => { state.chart = TIO.expertChart(chartBox, chartOpts); refreshBands(); });
    return [headCard, summaryCard, chartCard, grid,
      TIO.modeAtLeast('expert') ? h('p', { class: 'note span-all' }, 'Stratégie et presets de cet actif : ', h('a', { href: '/app/expert' }, 'espace Expert')) : null];
  }

  TIO.start(function (root) {
    const sym = document.body.dataset.symbol;
    const box = h('div', { class: 'grid' });
    ui.load(box, () => loadAll(sym), (data) => render(sym, data));
    TIO.mount(root, ui.pageHeader(sym), ui.demoBanner(), h('a', { href: TIO.href('/app/assets'), class: 'small' }, '← Actifs gérés'), box);
  });
})(window);
