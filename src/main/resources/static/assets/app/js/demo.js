/* TradeIO — mode démo (?demo=1) : jeu de données FICTIF, même forme que l'API, lecture seule, jamais d'appel réseau.
   Les écritures de réglages restent en mémoire du navigateur ; l'exécution (interrupteur, 1er ordre, clés) est refusée. */
(function (g) {
  'use strict';
  const TIO = g.TIO;
  if (!TIO.demo) return;

  const DAY = 86400000;
  const now = new Date();
  const todayUtc = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
  const iso = (offset) => new Date(todayUtc + offset * DAY).toISOString().slice(0, 10);
  function rng(seed) { let s = seed >>> 0; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }
  const r2 = (n) => Math.round(n * 100) / 100;

  const ASSETS = {
    BTC: { id: 1, price: 68400, qty: 0.0825, invested: 4900, avg: 59400, base: 25, ex: 'OKX', wallet: 1, action: 'BUY', amount: 31.4 },
    ETH: { id: 2, price: 2480, qty: 1.42, invested: 3300, avg: 2330, base: 15, ex: 'OKX', wallet: 1, action: 'NONE', amount: 0 },
    PAXG: { id: 3, price: 2650, qty: 0.75, invested: 1900, avg: 2480, base: 10, ex: 'KRAKEN', wallet: 2, action: 'BLOCKED', amount: 0 },
  };
  const bySymbol = (s) => ASSETS[String(s).toUpperCase()];
  const byId = (id) => Object.entries(ASSETS).find(([, a]) => a.id === Number(id));

  let homeLayout = null;   // accueil personnalisé : en mémoire de page seulement, jamais persisté en démo

  let countingStarts = {};
  let prefs = { theme: 'DARK', displayMode: 'SIMPLE', startingProfile: 'BALANCED', caps: { maxOrderUsd: null, maxDayUsd: null, absoluteMaxOrderUsd: 500 }, warnings: [] };
  let modulation = { profile: 'BALANCED', settings: { exposureMin: 5, exposureMax: 95, power: 1, bias: 0, regulationMarginPct: null }, limits: { minBandWidthPts: 10, powerMin: 0.5, powerMax: 2, biasMax: 0.5, marginDefaultPct: 25, marginMinPct: 5, marginMaxPct: 50, drawdownCapsPct: { PRUDENT: -15, BALANCED: -25, DYNAMIC: -40, FULL: -60 } } };

  /** Extrait de la matrice de notifications (lecture seule en démo). */
  function notificationMatrix() {
    const cell = (on, locked) => ({ enabled: on, locked: !!locked, defaultEnabled: on });
    const row = (code, label, app, tg, mail, recap) => ({ code, label, help: null, cells: { ON_APP: cell(app !== 0, app === 2), TELEGRAM: cell(!!tg), MAIL: cell(!!mail), RECAP: cell(!!recap) } });
    return { sections: [{ flow: 'USER',
      columns: [['ON_APP', 'App'], ['TELEGRAM', 'Telegram'], ['MAIL', 'E-mail'], ['RECAP', 'Récap']].map(([channel, label]) => ({ channel, label, configured: channel !== 'TELEGRAM', reason: channel === 'TELEGRAM' ? 'Telegram non lié.' : null })),
      groups: [{ label: 'Exécution', rows: [row('PLAN_PROBLEM', 'Plan bloqué ou en échec', 2, 1, 1, 1), row('PLAN_INCOMPLETE', 'Plan partiel ou expiré', 1, 1, 0, 1)] },
        { label: 'Liens et actifs', rows: [row('BUY_BLOCKED', 'Achat bloqué : cash insuffisant', 1, 1, 0, 1), row('BAND_LIMIT', 'Borne d\'exposition atteinte', 1, 0, 0, 1)] }] }] };
  }

  function summary(period) {
    const n = { '7d': 7, '30d': 30, '90d': 90, '1y': 365, all: 200 }[period] || 30;
    const rand = rng(42);
    const points = [];
    let total = 11800;
    for (let i = n - 1; i >= 0; i--) {
      total *= 1 + (rand() - 0.46) * 0.018;
      const exposure = TIO.clamp(52 + Math.sin((n - i) / 9) * 9 + (rand() - 0.5) * 3, 25, 80);
      points.push({ day: iso(-i), total: r2(total), stable: r2(total * (1 - exposure / 100)), assets: r2(total * exposure / 100), exposurePct: r2(exposure) });
    }
    const first = points[0], last = points[points.length - 1];
    return { period, from: first.day, to: last.day, current: last, series: points,
      pnl: { amount: r2(last.total - first.total), pct: r2((last.total / first.total - 1) * 100), since: first.day }, autonomyDays: 142, flowsIncluded: false };
  }
  function portfolioAssets() {
    return Object.entries(ASSETS).map(([symbol, a]) => {
      const value = r2(a.qty * a.price), pnl = r2(value - a.invested);
      const lat = r2(a.qty * (a.price - a.avg)), rz = r2(a.qty * 0.1 * (a.price - a.avg));
      return { assetSymbol: symbol, quantity: a.qty, price: a.price, value, investedNet: a.invested, pnl: lat, pnlPct: r2((a.price / a.avg - 1) * 100), avgBuyPrice: a.avg,
        realizedPnl: rz, realizedPct: r2((a.price / a.avg - 1) * 100), totalPnl: r2(lat + rz), fees: r2(a.qty * a.price * 0.002), volume: r2(a.qty * a.price * 1.6), bought: r2(a.invested), sells: 2, incomplete: false, parts: [] };
    });
  }
  const binding = ([symbol, a]) => ({ id: a.id, assetSymbol: symbol, affectationId: 10 + a.id, affectationName: 'Trend Mix ' + symbol, walletId: a.wallet, walletName: 'Wallet ' + a.ex,
    exchange: a.ex, bagPercent: 100, priority: a.id, baseAmount: a.base, tradability: symbol === 'PAXG' ? 'TRADABLE_VIA_INTERMEDIARY' : 'OK', quoteMember: 'USDC', routeKey: symbol + '-USDC', preferredRoute: null,
    feeTestRoute: symbol === 'PAXG' ? 'USDC>BTC>PAXG' : 'USDC>' + symbol, feeTestPct: symbol === 'PAXG' ? 0.62 : 0.13, feeTestLevel: symbol === 'PAXG' ? 'WARNING' : 'GREEN', feeTestAmount: a.base, feeTestAt: new Date(Date.now() - 86400000).toISOString(),
    executionEnabled: symbol !== 'PAXG', firstLiveArmed: symbol !== 'PAXG', firstLiveConfirmed: symbol === 'BTC', executionMode: symbol === 'PAXG' ? 'SIMULATION' : 'ACTIVE', minBuyUsd: null });
  function modulationJournal(a, d) {
    const signal = a.base * (1 + (d % 4) * 0.35);
    const bandBuy = 0.8 + (d % 3) * 0.15;
    const product = r2(1 * bandBuy);
    return { signalBuyUsd: r2(signal), signalSellQty: 0, power: 1, bias: 0, sideBuy: 1, sideSell: 1, bandMin: 30, bandMax: 70, exposureStatus: 'OK', exposureBefore: r2(48 + (d % 7)),
      lHigh: 1, lLow: 1, bandBuy, bandSell: 1, productBuy: product, productSell: 1, productCapped: false, hardCap: false, marginPct: 10, sellBoostMax: 1.5, productMax: 3,
      modulatedBuyUsd: r2(signal * product), modulatedSellQty: 0, action: 'BUY', finalAmountUsd: r2(signal * product), finalQuantity: r2(signal * product / a.price * 1e6) / 1e6, exposureAfter: r2(49 + (d % 7)) };
  }
  /** État de machine fictif (varie selon l'actif et le jour) pour la colonne « État » du Journal. */
  function demoState(a, d, action) {
    const close = a.price || 100, k = (d + a.id) % 5;
    const base = { close, down2: close * 0.8, zone: 3, activeSet: null, trendRegime: null, buyLocked: false, cooldownDays: null, armedDays: null, referencePrice: null, triggerPrice: null };
    if (action === 'BUY') return Object.assign(base, { kind: 'WATCHING', buyKind: (d + a.id) % 6 === 0 ? 'TRIGGERED' : 'ZONE', multZone: (d + a.id) % 6 === 0 ? 3 : 1 });
    if (k === 0) return Object.assign(base, { kind: 'BUY_TRAILING', referencePrice: close * 0.97, triggerPrice: close * 0.97 * 1.05, armedDays: 2 });
    if (k === 1) return Object.assign(base, { kind: 'LOCKED_UNTIL_DOWN2', buyLocked: true });
    if (k === 2) return Object.assign(base, { kind: 'COOLDOWN', cooldownDays: 3, buyLocked: true });
    if (k === 3) return Object.assign(base, { kind: 'SELL_TRAILING', referencePrice: close * 1.08, triggerPrice: close * 1.08 * 0.9, armedDays: 1 });
    return Object.assign(base, { kind: 'WATCHING' });
  }
  function decisions() {
    const out = [];
    for (const [symbol, a] of Object.entries(ASSETS)) {
      for (let d = 0; d < 30; d++) {
        const k = (d * 7 + a.id * 3) % 10;
        const action = d === 0 ? a.action : k < 4 ? 'BUY' : k < 5 && symbol === 'PAXG' ? 'BLOCKED' : symbol === 'ETH' && d % 9 === 4 ? 'SELL' : 'NONE';
        const mod = modulationJournal(a, d);
        const buy = action === 'BUY';
        out.push({ bindingId: a.id, assetSymbol: symbol, walletId: a.wallet, day: iso(-d), status: 'OK', action,
          amountUsdc: buy ? mod.finalAmountUsd : null, quantity: buy ? mod.finalQuantity : null,
          blockReason: action === 'BLOCKED' ? 'INSUFFICIENT_CASH' : null, modulation: JSON.stringify(Object.assign({}, mod, buy ? {} : { action, finalAmountUsd: 0, finalQuantity: 0 })),
          computedAt: new Date(todayUtc - d * DAY + 85500000).toISOString(), strategyState: demoState(a, d, action) });
      }
    }
    return out.sort((x, y) => (y.day < x.day ? -1 : y.day > x.day ? 1 : 0));
  }
  function plans() {
    const out = [];
    for (let d = 0; d < 12; d++) {
      const executed = d > 0;
      const assets = Object.entries(ASSETS).map(([symbol, a]) => {
        const k = (d * 7 + a.id * 3) % 10;
        const buy = (d === 0 ? a.action === 'BUY' : k < 4);
        const carry = symbol === 'ETH' && d % 5 === 2;
        const sell = symbol === 'ETH' && d % 9 === 4 && !buy;
        const below = symbol === 'ETH' && d % 5 === 1 && !sell;   // achat sous le minimum de l'exchange : reporté au jour suivant
        return { assetSymbol: symbol, action: sell ? 'SELL' : buy || below ? 'BUY' : 'NONE', outcome: below ? 'BLOCKED' : buy || sell ? 'OK' : 'NO_ACTION', blockReason: below ? 'BELOW_MIN' : null, costPct: buy ? 0.18 : null, feeTestLevel: buy ? 'GREEN' : null, warning: null,
          walletId: a.wallet, carryInUsd: carry ? 4.2 : 0, carryOutUsd: symbol === 'ETH' && d % 5 === 1 ? 4.2 : 0, simulated: symbol === 'PAXG',
          steps: buy && !below ? [{ rank: 1, instId: symbol + '-USDC', side: 'BUY', ordType: 'market', sz: null, px: null, quoteAmount: a.base, clOrdId: 'demo' + d + symbol, feePct: 0.08, spreadPct: 0.02, slippagePct: 0.03,
            estimation: null, status: executed ? 'FILLED' : 'PLANNED', filledSz: executed ? r2(a.base / a.price * 1e6) / 1e6 : null, avgFillPx: executed ? a.price : null, feeAmount: executed ? 0.02 : null, feeCurrency: 'USDC',
            receivedAmount: null, receivedCurrency: symbol, realSlippagePct: executed ? 0.04 : null, lastError: null }] : [] };
      });
      out.push({ id: 100 - d, day: iso(-d), revision: 1, status: executed ? 'EXECUTED' : 'PLANNED', mode: 'DRY_RUN', totalCostPct: 0.18, feeTestLevel: 'GREEN', blockReason: null,
        createdAt: new Date(todayUtc - d * DAY + 85600000).toISOString(), expiresAt: new Date(todayUtc - d * DAY + 85600000 + 6 * 3600000).toISOString(),
        executionBlockReason: null, executionStartedAt: null, executionFinishedAt: null, assets });
    }
    return out;
  }
  function bands(id, period, simulated) {
    const entry = byId(id);
    if (!entry) throw new TIO.ApiError(404, 'Lien introuvable');
    const [symbol, a] = entry;
    const n = { '7d': 7, '30d': 30, '90d': 90, '1y': 365, all: 365 }[period] || 90;
    const rand = rng(7 + a.id);
    let close = a.price * 0.82;
    const pts = [], hist = [];
    for (let i = n - 1; i >= 0; i--) {
      close *= 1 + (rand() - 0.47) * 0.03;
      hist.push(close); const w = hist.slice(-20); const sma = w.reduce((a, b) => a + b, 0) / w.length, atr = sma * 0.035;
      const zone = Math.max(0, Math.min(5, Math.round(2 + (close - sma) / atr)));
      pts.push({ day: iso(-i), close: r2(close), sma: r2(sma), atr: r2(atr), boundDown2: r2(sma - 2 * atr), boundDown1: r2(sma - atr), boundUp1: r2(sma + atr), boundUp2: r2(sma + 2 * atr), boundUp3: r2(sma + 3 * atr),
        zone, activeSet: 'BULL', trendRegime: 'BULL', action: i % 23 === 5 ? 'BUY' : i % 41 === 7 ? 'SELL' : null,
        ath: r2(Math.max(...hist)), moonEntry: simulated && i === 12, buyAmount: simulated && i % 23 === 5 ? 50 : null, sellAmount: simulated && i % 41 === 7 ? 120 : null });
    }
    return { bindingId: a.id, assetSymbol: symbol, affectationName: 'Trend Mix ' + symbol, simulated: !!simulated, points: pts };
  }
  function transactions(id) {
    const entry = byId(id);
    if (!entry) throw new TIO.ApiError(404, 'Lien introuvable');
    const [symbol, a] = entry;
    const rand = rng(99 + a.id);
    const trades = [];
    for (let i = 0; i < 14; i++) {
      const px = a.avg * (0.85 + rand() * 0.3), usd = a.base * (0.8 + rand() * 0.8);
      trades.push({ id: 1000 + i, timestamp: new Date(todayUtc - (i * 6 + 1) * DAY + 3600000).toISOString().slice(0, 19), side: 'BUY', quantity: r2(usd / px * 1e6) / 1e6, price: r2(px), fee: 0.02, feeCurrency: 'USDC' });
    }
    return { bindingId: a.id, assetSymbol: symbol, avgBuyPrice: a.avg, trades };
  }
  function liveWallet() {
    const entries = Object.entries(ASSETS).concat([['BTC', Object.assign({}, ASSETS.BTC, { id: 4, ex: 'KRAKEN', wallet: 2, action: 'NONE', amount: 0, base: 10 })]]);
    return entries.map(([symbol, a]) => {
      const mod = modulationJournal(a, 0);
      const blocked = a.action === 'BLOCKED';
      return { assetSymbol: symbol, bindingId: a.id, affectationId: 10 + a.id, affectationName: 'Trend Mix ' + symbol, walletId: a.wallet, walletName: 'Wallet ' + a.ex, exchange: a.ex, bagPercent: 100, priority: a.id,
        tradability: symbol === 'PAXG' ? 'TRADABLE_VIA_INTERMEDIARY' : 'OK', tradabilityMessage: null, executionEnabled: symbol !== 'PAXG', firstLiveArmed: symbol !== 'PAXG', firstLiveConfirmed: symbol === 'BTC', executionMode: symbol === 'PAXG' ? 'SIMULATION' : 'ACTIVE', routeKey: symbol + '-USDC', transit: [],
        snapshot: { day: iso(0), status: 'OK', fetchedAt: new Date().toISOString(), cashUsd: 4180, cashByMember: { USDC: 4180 }, positionQty: a.qty, tradableQty: a.qty, cashReserved: 0,
          blockReason: blocked ? 'INSUFFICIENT_CASH' : 'NONE', liveActionType: a.action, liveActionAmountUsdc: a.action === 'BUY' ? a.amount : null, liveActionQuantity: a.action === 'BUY' ? r2(a.amount / a.price * 1e6) / 1e6 : null,
          modulation: JSON.stringify(a.action === 'BUY' ? Object.assign({}, mod, { finalAmountUsd: a.amount, modulatedBuyUsd: a.amount }) : mod) } };
    });
  }
  const WALLETS = { 1: { name: 'Wallet OKX', ex: 'OKX', bal: { BTC: 0.0625, ETH: 1.42, USDC: 2100 } }, 2: { name: 'Wallet KRAKEN', ex: 'KRAKEN', bal: { PAXG: 0.75, BTC: 0.02, USDT: 1500 } } };
  const STABLE = new Set(['USDC', 'USDT']);
  function holdings(walletId) {
    const ids = walletId ? [Number(walletId)] : [1, 2];
    const lines = new Map();
    ids.forEach((id) => Object.entries(WALLETS[id].bal).forEach(([sym, qty]) => {
      const price = STABLE.has(sym) ? 1 : ASSETS[sym].price;
      if (!lines.has(sym)) lines.set(sym, { assetSymbol: sym, quantity: 0, price, value: 0, stable: STABLE.has(sym), parts: [] });
      const l = lines.get(sym);
      l.quantity += qty; l.value += qty * price;
      l.parts.push({ walletId: id, walletName: WALLETS[id].name, exchange: WALLETS[id].ex, quantity: qty, value: r2(qty * price) });
    }));
    const list = [...lines.values()].sort((a, b) => b.value - a.value);
    const total = list.reduce((t, l) => t + l.value, 0), stable = list.filter((l) => l.stable).reduce((t, l) => t + l.value, 0);
    list.forEach((l) => { l.value = r2(l.value); l.sharePct = r2(l.value / total * 100); });
    return { walletId: walletId ? Number(walletId) : null, fetchedAt: new Date().toISOString(), total: r2(total), stable: r2(stable), assetsValue: r2(total - stable),
      exposurePct: r2((total - stable) / total * 100), partial: false, assets: list, unavailable: [] };
  }
  function history(walletId, period) {
    const s = summary(period), k = walletId ? (walletId === '1' ? 0.62 : 0.38) : 1;
    const series = s.series.map((p) => ({ day: p.day, total: r2(p.total * k), stable: r2(p.stable * k), assets: r2(p.assets * k), exposurePct: p.exposurePct }));
    const first = series[0], last = series[series.length - 1];
    return { walletId: walletId ? Number(walletId) : null, period, from: s.from, to: s.to, estimated: true, flowsIncluded: false,
      pnl: { amount: r2(last.total - first.total), pct: r2((last.total / first.total - 1) * 100), since: first.day }, series };
  }
  function allTransactions(walletId) {
    const out = [];
    Object.entries(ASSETS).forEach(([symbol, a]) => {
      if (walletId && Number(walletId) !== a.wallet) return;
      transactions(a.id).trades.forEach((t) => out.push({ id: t.id, timestamp: t.timestamp, side: t.side, assetSymbol: symbol, quantity: t.quantity, price: t.price,
        notional: r2(t.quantity * t.price), fee: t.fee, feeCurrency: t.feeCurrency, walletId: a.wallet, walletName: WALLETS[a.wallet].name, exchange: a.ex, quoteCurrency: 'USDC', origin: (t.id % 3 === 0) ? 'MANUAL' : 'TRADEIO' }));
    });
    return out.sort((x, y) => (y.timestamp < x.timestamp ? -1 : 1));
  }
  const refuse = (what) => { throw new TIO.ApiError(400, what + " : indisponible en mode démo."); };

  TIO.demoApi = async function (method, url, body) {
    const u = new URL(url, g.location.origin), p = u.pathname, q = u.searchParams;
    await new Promise((r) => g.setTimeout(r, 60));
    let m;
    if (method === 'GET') {
      if (p === '/api/portfolio/summary') return summary(q.get('period') || '30d');
      if (p === '/api/portfolio/assets') return portfolioAssets();
      if (p === '/api/portfolio/asset-performance') return portfolioAssets().map((a) => Object.assign({}, a, { investedNet: a.investedNet }));
      if (p === '/api/macro/insight') {
        const b = (code, label, verdict, weight, phrase) => ({ code, label, verdict, weight, phrase });
        return { admin: false, assessment: { asOf: iso(0), score: 0.2, sentiment: 'BULLISH', gauges: [{ code: 'MACRO', label: 'Macro', value: 0.12, detail: ['VIX 16,4 => +1,00'] }, { code: 'CRYPTO', label: 'Crypto / BTC', value: 0.31, detail: ['Fear & Greed 54 => -0,11'] }], blocks: [b('MACRO', 'Macro', 0, 30, 'VIX 16,4'),
          b('DERIVATIVES', 'Dérivés BTC', 0, 20, 'funding +0,0100 %'), b('LIQUIDITY', 'Liquidité', 1, 15, 'stablecoins +1,15 % sur 7 j'), b('MEDIA', 'Avis YouTube', 1, 15, 'avis sur 14 j'),
          b('WALLS', 'Murs BTC', 0, 10, 'à ± 5 % du cours'), b('SENTIMENT', 'Fear & Greed', 0, 10, 'indice 54 / 100')], watch: [{ key: 'e', text: 'Annonce à fort impact sous 48 h : USD CPI' }] },
          brief: { createdAt: iso(0), headline: 'Un marché calme, légèrement favorable.', text: 'Exemple de démonstration.', watch: ['L\'annonce de l\'inflation américaine.'], pending: false } };
      }
      if (p === '/api/macro/scores/macro') return Array.from({ length: 200 }, (_, k) => ({ day: iso(k - 199).slice(0, 10), value: r2(Math.sin(k / 23) * 0.6) }));
      if (p === '/api/macro/reports') return [1, 0].map((n) => ({ macroScore: 0.12, cryptoScore: 0.31, day: iso(-n).slice(0, 10), score: n ? 0.1 : 0.2, sentiment: n ? 'NEUTRAL' : 'BULLISH', price: 100000, headline: 'Rapport d\'exemple', report: 'Exemple de démonstration.', changes: [] }));
      if (p === '/api/macro') {
        const i = (code, value, previous) => ({ code, value, previous, readAt: iso(0) });
        return { asOf: iso(0), indicators: [i('VIX', 16.4, 17.1), i('REAL_YIELD', 1.92, 1.88), i('DXY', 103.2, 103.6), i('NASDAQ', 19840, 19710), i('SP500', 6120, 6098),
          i('STABLECOIN_MARKET_CAP', 2.61e11, 2.58e11), i('FEAR_GREED', 54, 49)], events: [{ title: 'CPI', country: 'USD', dateTime: iso(2).slice(0, 10) + 'T13:30:00Z' }] };
      }
      if (p === '/api/macro/history') {
        const serie = (code, base, amp) => ({ code, points: Array.from({ length: 260 }, (_, k) => ({ day: iso(Math.round((k - 259) * 1.4)).slice(0, 10),
          value: r2(base + amp * (Math.sin(k / 17) + Math.sin(k / 5) / 3)) })) });
        return { asOf: iso(0), series: [serie('VIX', 17, 3), serie('REAL_YIELD', 1.9, 0.2), serie('DXY', 103, 2), serie('NASDAQ', 19000, 900), serie('SP500', 5900, 220), serie('FEAR_GREED', 50, 18), serie('OPEN_INTEREST', 92000, 8000), { code: 'FUNDING_RATE', points: serie('F', 40, 90).points.map((p) => ({ day: p.day, value: p.value / 10000 })) }, serie('LONG_SHORT_RATIO', 1.3, 0.4), serie('STABLECOIN_MARKET_CAP', 2.6e11, 6e9)] };
      }
      if (p === '/api/macro/liquidity') {
        const walls = (from) => Array.from({ length: 8 }, (_, k) => ({ price: from + k * 250, amount: 1e6 * (2 + ((k * 7) % 11)) }));
        return { asOf: iso(0), price: 61120, step: 250, bids: walls(59000), asks: walls(61250) };
      }
      if (p === '/api/macro/liquidity/history') {
        const line = (base) => Array.from({ length: 30 }, (_, k) => ({ day: iso(k - 29).slice(0, 10), value: r2(base + 600 * Math.sin(k / 4)) }));
        return { price: line(61100), bid: line(59800), ask: line(62400) };
      }
      if (p === '/api/macro/views') {
        return [{ symbol: 'BTC', views: [{ horizon: 'COURT_TERME', sentiment: 'BEARISH', score: -0.3, channels: 3, bullish: 1, bearish: 2, disagreement: true }, { horizon: 'MOYEN_TERME', sentiment: 'BULLISH', score: 0.5, channels: 2, bullish: 1, bearish: 0, disagreement: false }] }];
      }
      if (p.startsWith('/api/macro/video-history')) {
        const day = (n) => iso(-n).slice(0, 10);
        return { themes: [{ name: 'Quantique', tags: ['Quantique'], points: [{ day: day(3), value: 1 }, { day: day(2), value: 2 }, { day: day(1), value: 3 }] }],
          opinions: [{ day: day(2), channel: 'Chaîne démo', symbol: 'BTC', horizon: 'COURT_TERME', sentiment: 'BULLISH' }],
          journal: [{ createdAt: iso(-1), videos: 3, summary: 'Résumé global de démonstration.', disagreements: [] }],
          btc: { price: [{ day: day(3), value: 58000 }, { day: day(2), value: 56500 }, { day: day(1), value: 57200 }],
            scores: { COURT_TERME: [{ day: day(3), value: 0.2 }, { day: day(2), value: -0.4 }, { day: day(1), value: -0.1 }] } } };
      }
      if (p === '/api/macro/summary') {
        return { createdAt: iso(-1), videos: 3, summary: 'Résumé global de démonstration.', disagreements: ['Chaîne A voit un rebond, chaîne B une baisse.'] };
      }
      if (p === '/api/macro/videos') {
        return [{ title: 'Vidéo de démonstration : point marché', channel: 'Chaîne démo', url: 'https://www.youtube.com/', publishedAt: iso(-1).slice(0, 10) + 'T18:00:00Z', status: 'PROCESSED', error: null,
          claims: [{ symbol: 'BTC', sentiment: 'BULLISH', horizon: 'MOYEN_TERME' }, { symbol: 'ETH', sentiment: 'NEUTRAL', horizon: 'COURT_TERME' }],
          summary: 'Résumé de démonstration.', keyLevels: [{ symbol: 'BTC', level: '58 000', label: 'support' }], scenarios: ['Au-dessus de 58 000 => reprise.'], topics: ['ETF', 'Fed / taux'] }];
      }
      if (p === '/api/portfolio/pnl') {
        const list = portfolioAssets(), sum = (k) => r2(list.reduce((s, a) => s + a[k], 0)), cost = list.reduce((s, a) => s + a.quantity * a.avgBuyPrice, 0);
        const rz = sum('realizedPnl'), lat = sum('pnl'), inP = r2(rz * 0.4);
        return { period: q.get('period') || '30d', from: iso(-30), realized: rz, realizedPct: 10, realizedInPeriod: inP, realizedInPeriodPct: 4, sellsInPeriod: 3, unrealized: lat,
          unrealizedPct: r2(lat / cost * 100), total: r2(rz + lat), totalPct: r2((rz + lat) / cost * 100), fees: sum('fees'), feesInPeriod: r2(sum('fees') * 0.25), volume: sum('volume'), bought: sum('bought'), incomplete: false, partial: false };
      }
      if (p === '/api/portfolio/holdings') return holdings(q.get('walletId'));
      if (p === '/api/portfolio/history') return history(q.get('walletId'), q.get('period') || '30d');
      if (p === '/api/portfolio/transactions') return allTransactions(q.get('walletId'));
      if (p === '/api/rainbow-live/execution-state') return { mode: 'DRY_RUN', liveExecution: false, killSwitch: true };
      if (p === '/api/rainbow-live/next-pass') return { enabled: true, nextRunAt: new Date(Date.now() + 5 * 3600000 + 20 * 60000).toISOString() };
      if (p === '/api/rainbow-live/live-wallet') return liveWallet();
      if (p === '/api/rainbow-live/bindings') return Object.entries(ASSETS).map(binding);
      if (p === '/api/rainbow-live/onboarding/path-routes') { const t = q.get('asset') || 'BTC', d = t !== 'PAXG';
        return [{ walletId: 1, walletName: 'Wallet OKX', exchange: 'OKX', tradeKey: true, error: null, defaultRoute: d ? 'USDC>' + t : 'USDC>BTC>' + t,
            routes: d ? [{ routeKey: 'USDC>' + t, direct: true, chosen: true }, { routeKey: 'USDC>ETH>' + t, direct: false, chosen: false }] : [{ routeKey: 'USDC>BTC>' + t, direct: false, chosen: true }] },
          { walletId: 2, walletName: 'Wallet KRAKEN', exchange: 'KRAKEN', tradeKey: false, error: null, defaultRoute: 'USDC>BTC>' + t, routes: [{ routeKey: 'USDC>BTC>' + t, direct: false, chosen: true }] }]; }
      if (p === '/api/rainbow-live/onboarding/path-quotes') { const t = q.get('asset') || 'BTC', a = Number(q.get('amount')) || 10;
        const leg = (id, side, c) => ({ instId: id, side, sz: 1, refPrice: 1, feePct: c, spreadPct: 0.02, slippagePct: 0.01, costPct: c + 0.03, belowMin: false });
        return [{ walletId: 1, walletName: 'Wallet OKX', exchange: 'OKX', tradeKey: true, error: null, quote: { status: 'OK', source: 'USDC', target: t, amount: a, legs: [leg(t + '-USDC', 'BUY', 0.1)], totalCostPct: 0.13, feeTestLevel: 'GREEN', estimation: 'BOOK', underfunded: false, routeKey: 'USDC>' + t, routes: [{ routeKey: 'USDC>' + t, source: 'USDC', legs: [leg(t + '-USDC', 'BUY', 0.1)], totalCostPct: 0.13, feeTestLevel: 'GREEN', status: 'OK', estimation: 'BOOK', chosen: true, warnings: [] }, { routeKey: 'USDC>ETH>' + t, source: 'USDC', legs: [leg('ETH-USDC', 'BUY', 0.1), leg(t + '-ETH', 'BUY', 0.1)], totalCostPct: 0.26, feeTestLevel: 'WARNING', status: 'OK', estimation: 'BOOK', chosen: false, warnings: ['Intermédiaire exposé : ETH détenu entre les deux jambes (risque de prix)'] }], warning: null } },
          { walletId: 2, walletName: 'Wallet KRAKEN', exchange: 'KRAKEN', tradeKey: false, error: null, quote: { status: 'OK', source: 'USDC', target: t, amount: a, legs: [leg('BTC-USDC', 'BUY', 0.25), leg(t + '-BTC', 'BUY', 0.25)], totalCostPct: 0.62, feeTestLevel: 'WARNING', estimation: 'BOOK', underfunded: false, routeKey: 'USDC>BTC>' + t, routes: [{ routeKey: 'USDC>BTC>' + t, source: 'USDC', legs: [leg('BTC-USDC', 'BUY', 0.25), leg(t + '-BTC', 'BUY', 0.25)], totalCostPct: 0.62, feeTestLevel: 'WARNING', status: 'OK', estimation: 'BOOK', chosen: true, warnings: [] }], warning: 'Coût du chemin 0.62 % : au-dessus du seuil d\'alerte (0.2 %)' } }]; }
      if (p === '/api/exchanges') return { exchanges: [
        { provider: 'OKX', needsPassphrase: true, read: { configured: true, enabled: true, hint: 'a3f9' }, trade: { configured: true, enabled: true, hint: null }, walletId: 1, linkedAssets: ['BTC', 'ETH'] },
        { provider: 'KRAKEN', needsPassphrase: false, read: { configured: true, enabled: true, hint: '51bc' }, trade: { configured: false, enabled: false, hint: null }, walletId: 2, linkedAssets: ['PAXG'] }],
        supported: [{ provider: 'KRAKEN', needsPassphrase: false }, { provider: 'OKX', needsPassphrase: true }], serverIp: '203.0.113.10' };
      if (p === '/api/rainbow-live/wallets') return [{ id: 1, name: 'Wallet OKX', exchange: 'OKX' }, { id: 2, name: 'Wallet KRAKEN', exchange: 'KRAKEN' }];
      if (p === '/api/rainbow-live/decisions') { const s = q.get('assetSymbol'); return decisions().filter((d) => !s || d.assetSymbol === s); }
      if (p === '/api/rainbow-live/execution-plans') return plans();
      if (p === '/api/rainbow-live/execution-plans/latest') return plans()[0];
      if ((m = p.match(/^\/api\/rainbow-live\/execution-plans\/(\d+)\/events$/))) return { page: 0, size: 50, totalElements: 0, items: [] };
      if ((m = p.match(/^\/api\/rainbow-live\/bindings\/(\d+)\/bands$/))) return bands(m[1], q.get('period') || '90d', q.get('simulated') === 'true');
      if ((m = p.match(/^\/api\/rainbow-live\/bindings\/(\d+)\/candles$/))) return bands(m[1], 'all', false).points.map((x, i, a) => {
        const open = i ? a[i - 1].close : x.close;
        return { day: x.day, open, high: Math.max(open, x.close) * 1.01, low: Math.min(open, x.close) * 0.99, close: x.close };
      });
      if (p === '/api/user/ui-prefs/asset.countingStart') return { key: 'asset.countingStart', value: { starts: countingStarts } };
      if ((m = p.match(/^\/api\/rainbow-live\/bindings\/(\d+)\/transactions$/))) return transactions(m[1]);
      if ((m = p.match(/^\/api\/rainbow-live\/bindings\/(\d+)\/check$/))) return { status: 'OK', message: 'Prêt', ok: true, executable: true, blocked: false, quoteMember: 'USDC', routeKey: 'X-USDC' };
      if (p === '/api/rainbow-live/assets/eligible') { const n = (q.get('q') || '').toUpperCase(), lim = Number(q.get('limit')) || 50;
        return ['BTC', 'ETH', 'SOL', 'XRP', 'DOGE', 'ADA', 'LINK', 'AVAX', 'DOT', 'LTC', 'TRX', 'PAXG', 'ATOM', 'UNI'].map((s, i) => ({ symbol: s, provider: 'OKX', volumeUsd: 9e9 / (i + 1), volumeVerified: i !== 6,
          alreadyLinked: ['BTC', 'ETH', 'PAXG'].includes(s), state: ['BTC', 'ETH', 'PAXG'].includes(s) ? 'CALIBRE' : 'EN_ATTENTE_VALIDATION' })).filter((a) => !n || a.symbol.includes(n)).slice(0, lim); }
      if ((m = p.match(/^\/api\/exchanges\/(\w+)\/assets$/))) return { provider: m[1], fetchedAt: new Date().toISOString(), assets: ['BTC', 'ETH', 'SOL', 'XRP', 'DOGE', 'PAXG'].map((s, i) => ({ symbol: s, provider: m[1],
        volumeUsd: 9e9 / (i + 1), volumeVerified: true, alreadyLinked: i < 2, state: i < 2 ? 'CALIBRE' : 'EN_ATTENTE_VALIDATION' })) };
      if (p === '/api/rainbow-live/defaults') return { assets: ['BTC', 'ETH', 'PAXG'], cashCurrency: 'USDC', baseAmount: 10 };
      if (p === '/api/rainbow-live/affectations') return [{ id: 11, assetSymbol: q.get('asset') || 'BTC', name: 'Trend de base', enabled: true, complete: true }];
      if (p === '/api/user/preferences') return prefs;
      if (p === '/api/user/ui-prefs/home.layout') { if (!homeLayout) throw new TIO.ApiError(404, 'Aucune préférence'); return { key: 'home.layout', value: homeLayout }; }
      if (p === '/api/user/ui-prefs/home.touchHint') return { key: 'home.touchHint', value: { dismissed: true } };
      if (p === '/api/user/notifications/preferences') return notificationMatrix();
      if (p === '/api/user/modulation-settings') return modulation;
      if (p === '/api/user/modulation-settings/macro') return { mode: 'OFF', intensity: 0, state: 'OBSERVE', intensityMax: 0.5, score: -0.4 };
      if (p === '/api/user/modulation-settings/history') return [
        { at: new Date(Date.now() - 2 * 86400000).toISOString(), source: 'MANUAL', profileBefore: 'BALANCED', profileAfter: 'CUSTOM',
          before: { exposureMin: 30, exposureMax: 70, power: 1, bias: 0, regulationMarginPct: 25 }, after: { exposureMin: 20, exposureMax: 80, power: 1.2, bias: 0, regulationMarginPct: 25 } },
        { at: new Date(Date.now() - 9 * 86400000).toISOString(), source: 'PROFILE', profileBefore: null, profileAfter: 'BALANCED',
          before: { exposureMin: 0, exposureMax: 100, power: 1, bias: 0, regulationMarginPct: 25 }, after: { exposureMin: 30, exposureMax: 70, power: 1, bias: 0, regulationMarginPct: 25 } }];
      if (p === '/api/user/alerts') return [
        { type: 'BUY_BLOCKED', severity: 'WARNING', assetSymbol: 'PAXG', bindingId: 3, message: 'Achat PAXG bloqué : cash insuffisant sur Wallet KRAKEN.', day: iso(0) }];
    }
    if (method === 'PUT') {
      if (p === '/api/user/ui-prefs/asset.countingStart') { countingStarts = body.value.starts; return { key: 'asset.countingStart', value: body.value }; }
      if (p === '/api/user/ui-prefs/home.layout') { homeLayout = body.value; return { key: 'home.layout', value: homeLayout }; }
      if (p === '/api/user/ui-prefs/home.touchHint') return { key: 'home.touchHint', value: body.value };
      if (p === '/api/user/preferences') { prefs = Object.assign({}, prefs, body, { caps: Object.assign({}, prefs.caps, { maxOrderUsd: body.maxOrderUsd ?? null, maxDayUsd: body.maxDayUsd ?? null }) }); return prefs; }
      if (p === '/api/user/preferences/profile') { const R = { PRUDENT: [20, 50], BALANCED: [30, 70], DYNAMIC: [40, 90], FULL: [0, 100] }[body.profile]; modulation.settings.exposureMin = R[0]; modulation.settings.exposureMax = R[1]; prefs.startingProfile = body.profile; modulation.profile = body.profile; return { profile: body.profile, modulation: modulation.settings }; }
      if (p === '/api/user/modulation-settings') { modulation = Object.assign({}, modulation, { profile: 'CUSTOM', settings: Object.assign({}, modulation.settings, body) }); prefs.startingProfile = 'CUSTOM'; return modulation; }
      if (/\/execution$/.test(p)) refuse("Interrupteur d'exécution");
    }
    if (method === 'DELETE' && p === '/api/user/ui-prefs/home.layout') { homeLayout = null; return null; }
    if (method === 'DELETE' && /\/api\/rainbow-live\/bindings\/\d+$/.test(p)) refuse("Retrait d'un actif");
    if (method === 'DELETE' && p.startsWith('/api/exchanges')) refuse('Suppression');
    if (method === 'POST') {
      if (p === '/api/portfolio/transactions/sync') return { imported: 0, tradeio: 0, manual: 0, failedWallets: [] };
      if (/confirm-first-live/.test(p)) refuse('Confirmation du premier ordre');
      if (/\/fee-test$/.test(p)) refuse('Recalcul du Fee Test');
      if (p.startsWith('/api/credentials')) refuse('Enregistrement de clé');
      if (/^\/api\/exchanges\/\w+\/test$/.test(p)) refuse('Test de connexion');
      if (/^\/api\/exchanges\/\w+\/discover$/.test(p)) refuse('Découverte des actifs');
      if (p === '/api/rainbow-live/bindings') refuse("Création d'un lien");
    }
    throw new TIO.ApiError(404, 'Non disponible en mode démo : ' + method + ' ' + p);
  };
  TIO.demoSymbols = Object.keys(ASSETS);
  TIO.demoBySymbol = bySymbol;
})(window);
