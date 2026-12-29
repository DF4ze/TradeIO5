/* Accueil personnalisable : une liste de widgets (taille S / M / L) lue depuis le layout de l'utilisateur (home-layout.js), à défaut le template du mode d'affichage.
   Chaque widget est une fonction `xxxCard(size, ctx)` dont le contenu varie avec la taille ; le registre WIDGETS (en bas) les décrit pour la grille, le mode
   édition et le catalogue (home-editor.js). Un widget en échec n'empêche pas les autres. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt;

  const PERIODS = [{ value: '7d', label: '7 j' }, { value: '30d', label: '30 j' }, { value: '90d', label: '90 j' }, { value: '1y', label: '1 an' }, { value: 'all', label: 'Tout' }];
  const summary = (period) => TIO.get('/api/portfolio/summary?period=' + period);
  const settings = () => TIO.getOnce('/api/user/modulation-settings');
  const liveWallet = () => TIO.getOnce('/api/rainbow-live/live-wallet');
  const link = (symbol) => TIO.href('/app/assets/' + encodeURIComponent(symbol));

  // ---------- portefeuille sélectionné (null = tous) ----------
  const sel = { wallet: null, listeners: [] };
  const exchangeName = (c) => (c ? TIO.providerName(c) : F.dash);
  const walletQs = () => TIO.qs({ walletId: sel.wallet });
  const holdings = () => TIO.getOnce('/api/portfolio/holdings' + walletQs());
  const history = (period) => TIO.getOnce('/api/portfolio/history' + TIO.qs({ walletId: sel.wallet, period }));
  const onSelect = (card) => sel.listeners.push(card);
  const reloadSelected = () => { sel.listeners = sel.listeners.filter((c) => c.isConnected); sel.listeners.forEach((c) => c.reload()); };

  function selector() {
    const box = h('div', { class: 'toolbar' });
    TIO.safe(TIO.getOnce('/api/rainbow-live/wallets'), []).then((wallets) => {
      if (wallets.length < 2) return;
      const options = [{ value: '', label: 'Tous les portefeuilles' }].concat(wallets.map((w) => ({ value: String(w.id), label: w.name })));
      box.appendChild(h('span', { class: 'lbl' }, 'Portefeuille'));
      box.appendChild(ui.pchips(options, '', (v) => { sel.wallet = v === '' ? null : Number(v); reloadSelected(); }, 'Portefeuille'));
    });
    return box;
  }

  function unavailableNote(list) {
    return list && list.length ? ui.note('Soldes indisponibles : ' + list.map((u) => TIO.walletName(u.walletName) + ' (' + u.reason + ')').join(', ') + '. Ils ne sont pas comptés.') : null;
  }


  function patrimoineCard(size, ctx) {
    const period = { v: ctx.param('period', '30d') };
    let card;
    const aside = size === 'S' ? null : ui.periods(PERIODS, period.v, (v) => { period.v = v; ctx.setParam('period', v); card.reload(); });
    card = ui.widget('Patrimoine', () => Promise.all([holdings(), TIO.safe(history(period.v), null)]), ([hold, hist]) => {
      const pnl = hist && hist.pnl;
      const chart = hist ? TIO.charts.area((hist.series || []).map((p) => ({ x: p.day, y: p.total })), { label: 'Patrimoine', compact: size === 'S' }) : null;
      return [
        h('div', { class: 'row row--between', style: 'flex-wrap:wrap;align-items:baseline' },
          h('div', { class: 'num value-xl' }, F.usd(hold.total, 0)),
          pnl ? h('div', { class: 'row', style: 'align-items:baseline' },
            h('span', { class: 'num value-md ' + TIO.sign(pnl.amount), title: 'Variation du patrimoine depuis le ' + F.day(pnl.since) }, (pnl.amount > 0 ? '▲ ' : pnl.amount < 0 ? '▽ ' : '') + F.signedUsd(pnl.amount, 0)),
            h('span', { class: 'num ' + TIO.sign(pnl.pct) }, F.signedPct(pnl.pct)))
            : h('div', { class: 'muted', title: 'Historique indisponible' }, 'Variation : ' + F.dash)),
        pnl && size !== 'S' ? h('div', { class: 'row' }, h('span', { class: 'muted small' }, 'variation du patrimoine depuis le ' + F.day(pnl.since)), ui.pnlNote()) : null,
        chart || (size === 'S' ? null : ui.empty('Historique indisponible', 'Aucun trade enregistré ni cours disponible sur cette période.')),
        size === 'L' && chart ? ui.note('Courbe estimée : soldes actuels remontés à rebours à partir des trades enregistrés, valorisés au cours du jour. Les dépôts et retraits ne sont pas pris en compte.') : null,
        hold.partial ? ui.note('Certains actifs n\'ont pas de cours : ils ne sont pas comptés dans le total.') : null,
        size === 'L' ? unavailableNote(hold.unavailable) : null,
      ];
    }, { hero: true, aside });
    onSelect(card);
    return card;
  }

  /** Profits réels (ventes) et latents (positions), frais inclus ; réalisé sur la période choisie, total cumulé depuis le premier trade. */

  function profitsCard(size, ctx) {
    const period = { v: ctx.param('period', '30d') };
    let card;
    const aside = size === 'S' ? null : ui.periods(PERIODS, period.v, (v) => { period.v = v; ctx.setParam('period', v); card.reload(); });
    const info = ui.info();
    card = ui.widget('Profits', () => TIO.getOnce('/api/portfolio/pnl' + TIO.qs({ walletId: sel.wallet, period: period.v })), (p) => {
      if (p.total === null && !(p.realized > 0 || p.realized < 0)) {
        return ui.empty('Aucun profit à afficher', 'Aucune vente ni position valorisable avec un prix moyen d\'achat.');
      }
      const label = (PERIODS.find((x) => x.value === period.v) || {}).label || '';
      const pct = (n) => (TIO.isNum(n) ? ' ' + F.signedPct(n, 1) : '');
      info.set([
        'Réalisé cumulé ' + F.signedUsd(p.realized, 0) + pct(p.realizedPct) + ' · ' + p.sellsInPeriod + ' vente(s) sur la période · frais cumulés ' + F.usd(p.fees, 2),
        'Réalisé = gains des ventes, net de frais, contre le prix moyen d\'achat. Latent = positions actuelles contre leur prix moyen d\'achat. Total = réalisé cumulé + latent.',
        p.incomplete ? '⚠ Historique incomplet : des ventes dépassent les achats enregistrés (dépôts ou transferts non suivis) ; elles sont plafonnées à la quantité connue.' : null,
        p.partial ? '⚠ Certains actifs n\'ont pas de cours ou de prix moyen : ils sont exclus du latent.' : null,
      ], p.incomplete || p.partial);
      const total = ui.stat('Total depuis le début', h('span', null, ui.profit(p.total), h('span', { class: 'small muted' }, pct(p.totalPct))));
      if (size === 'S') return h('div', { class: 'stats' }, total);
      return h('div', { class: 'stats' },
        ui.stat('Réalisé · ' + label, h('span', null, ui.profit(p.realizedInPeriod), h('span', { class: 'small muted' }, pct(p.realizedInPeriodPct)))),
        ui.stat('Latent', h('span', null, ui.profit(p.unrealized), h('span', { class: 'small muted' }, pct(p.unrealizedPct)))),
        total,
        size === 'L' ? ui.stat('Ventes · ' + label, String(p.sellsInPeriod)) : null,
        size === 'L' ? ui.stat('Frais · ' + label, F.usd(p.feesInPeriod, 2)) : null);
    }, { hero: true, aside, info });
    onSelect(card);
    return card;
  }

  /** Frais payés (courtage) : poids face au capital investi, au volume échangé et aux gains bruts ; répartition par provider et par actif. */
  function feesCard(size) {
    const card = ui.widget('Frais', () => Promise.all([TIO.getOnce('/api/portfolio/pnl' + TIO.qs({ walletId: sel.wallet, period: 'all' })),
      TIO.safe(TIO.getOnce('/api/portfolio/asset-performance' + walletQs()), [])]), ([p, assets]) => {
      if (!(p.fees > 0)) return ui.empty('Aucun frais enregistré', 'Les frais apparaissent dès qu\'un trade en comporte.');
      const ratio = (a, b) => (b > 0 ? F.pct(a / b * 100, 2) : F.dash);
      const gross = TIO.isNum(p.total) ? p.total + p.fees : null;
      const byProvider = new Map();
      assets.forEach((a) => (a.parts || []).forEach((x) => {
        const k = x.walletId, e = byProvider.get(k) || { name: TIO.walletTitle(x.exchange, x.walletName || ('wallet ' + k)), fees: 0, volume: 0 };
        e.fees += x.fees; e.volume += x.volume; byProvider.set(k, e);
      }));
      const row = (name, fees, volume) => h('div', { class: 'hold-row' }, h('div', { class: 'grow' }, h('div', { class: 'num' }, name),
        h('div', { class: 'muted small' }, ratio(fees, volume) + ' du volume échangé')),
        h('div', { class: 'r' }, h('div', { class: 'num' }, F.usd(fees, 2)), h('div', { class: 'muted small' }, F.pct(fees / p.fees * 100, 0) + ' des frais')));
      const providers = [...byProvider.values()].filter((e) => e.fees > 0).sort((a, b) => b.fees - a.fees);
      const top = assets.filter((a) => a.fees > 0).sort((a, b) => b.fees - a.fees).slice(0, 5);
      const stats = h('div', { class: 'stats' },
        ui.stat('Frais cumulés', F.usd(p.fees, 2)),
        ui.stat('Du capital investi', ratio(p.fees, p.bought)),
        ui.stat('Du volume échangé', ratio(p.fees, p.volume)),
        ui.stat('Des gains bruts', gross !== null && gross > 0 ? F.pct(p.fees / gross * 100, 1) : F.dash));
      if (size === 'M') return stats;
      return [
        stats,
        providers.length > 1 ? h('div', { class: 'stack' }, h('div', { class: 'muted small' }, 'Par provider'), providers.map((e) => row(e.name, e.fees, e.volume))) : null,
        top.length ? h('div', { class: 'stack' }, h('div', { class: 'muted small' }, 'Par actif'), top.map((a) => row(a.assetSymbol, a.fees, a.volume))) : null,
        ui.note('Gains bruts = total (réalisé + latent) + frais. Frais pris en compte : stable, devise de cotation, actif acheté ou devise avec cours ; les autres sont ignorés.'),
      ];
    });
    onSelect(card);
    return card;
  }

  function holdingRow(line, total) {
    const multi = (line.parts || []).length > 1;
    const head = h('div', { class: 'hold-row' }, ui.coin(line.assetSymbol),
      h('div', { class: 'grow' }, h('div', { class: 'num' }, line.assetSymbol), h('div', { class: 'muted small' }, F.qty(line.quantity) + (TIO.isNum(line.price) ? ' × ' + F.price(line.price) : ' · cours indisponible'))),
      h('div', { class: 'r' }, h('div', { class: 'num' }, F.usd(line.value)), h('div', { class: 'muted small' }, F.pct(line.sharePct, 1))),
      multi ? h('span', { class: 'chev', 'aria-hidden': 'true' }, '›') : null);
    if (!multi) return head;
    const body = h('div', { class: 'fold-body' }, line.parts.map((p) => h('div', { class: 'hold-row' },
      h('div', { class: 'grow' }, h('span', { class: 'muted small' }, TIO.walletTitle(p.exchange, p.walletName))),
      h('div', { class: 'r num small' }, F.qty(p.quantity) + ' · ' + F.usd(p.value)))));
    const d = h('details', { class: 'fold' }, h('summary', null, head), body);
    return d;
  }
  function holdingsCard(size) {
    const card = ui.widget('Détail par actif', holdings, (hold) => {
      const assets = hold.assets.filter((l) => !l.stable), stables = hold.assets.filter((l) => l.stable);
      if (!hold.assets.length) return ui.empty('Aucun solde', 'Aucun solde lisible sur ce portefeuille. Vérifiez la clé de lecture dans les réglages.',
        h('a', { class: 'btn', href: TIO.href('/app/settings') }, 'Réglages'));
      const shown = size === 'S' ? assets.slice(0, 5) : assets;
      const rows = shown.map((l) => holdingRow(l, hold.total));
      if (stables.length) {
        const stableValue = stables.reduce((t, l) => t + (l.value || 0), 0);
        const sum = h('div', { class: 'hold-row' }, h('span', { class: 'coin', 'aria-hidden': 'true' }, '$'),
          h('div', { class: 'grow' }, h('div', { class: 'num' }, 'Stablecoins'), h('div', { class: 'muted small' }, stables.map((l) => l.assetSymbol).join(', '))),
          h('div', { class: 'r' }, h('div', { class: 'num' }, F.usd(stableValue)), h('div', { class: 'muted small' }, F.pct(hold.total > 0 ? stableValue / hold.total * 100 : null, 1))),
          stables.length > 1 ? h('span', { class: 'chev', 'aria-hidden': 'true' }, '›') : null);
        rows.push(stables.length > 1 ? h('details', { class: 'fold' }, h('summary', null, sum),
          h('div', { class: 'fold-body' }, stables.map((l) => h('div', { class: 'hold-row' }, h('div', { class: 'grow num small' }, l.assetSymbol), h('div', { class: 'r num small' }, F.usd(l.value)))))) : sum);
      }
      return [h('div', null, rows), size === 'S' && assets.length > shown.length ? h('div', { class: 'muted small' }, '+ ' + (assets.length - shown.length) + ' autres actifs') : null, unavailableNote(hold.unavailable)];
    });
    onSelect(card);
    return card;
  }

  const DONUT_MIN_PCT = 0.1;   // sous ce poids dans le patrimoine, l'actif n'est pas affiché dans l'exposition

  function donutCard(size) {
    const info = ui.info();
    const card = ui.widget('Exposition', () => Promise.all([holdings(), TIO.safe(settings(), null), TIO.safe(TIO.getOnce('/api/rainbow-live/wallets'), [])]), ([hold, m, wallets]) => {
      const priced = hold.assets.filter((l) => TIO.isNum(l.value) && l.value > 0 && hold.total > 0 && l.value / hold.total * 100 >= DONUT_MIN_PCT);
      if (!priced.length) return ui.empty('Aucune position valorisée', 'La répartition apparaît dès qu\'un solde est lisible.');
      const assets = priced.filter((l) => !l.stable).sort((a, b) => b.value - a.value), stables = priced.filter((l) => l.stable);
      const segments = assets.map((l, i) => ({ label: l.assetSymbol, value: l.value, pct: l.value / hold.total * 100, color: 'var(--s' + (i % 7) + ')', group: 'assets' }))
        .concat(stables.map((l, i) => ({ label: l.assetSymbol, value: l.value, pct: l.value / hold.total * 100, color: 'color-mix(in srgb, var(--muted) ' + Math.max(35, 85 - i * 20) + '%, var(--surface))', group: 'stable' })));
      const donut = TIO.charts.donut(segments, { label: 'Répartition actifs et stablecoins', centerValue: F.pct(hold.exposurePct, 0), centerLabel: 'en actifs', valueFmt: (s) => F.usd(s.value, 0) });
      const rows = size === 'S' ? segments.slice(0, 4) : segments;
      const legend = h('div', size === 'S' ? { class: 'stack donut-legend' } : { class: 'stack', style: { flex: '1 1 140px' } }, rows.map((s) => h('div', { class: 'row' },
        h('i', { class: 'dot', style: { '--c': s.color } }), h('span', { class: 'num' }, s.label), h('span', { class: 'grow' }),
        h('span', { class: 'num muted' }, F.pct(s.value / hold.total * 100, 1)))),
      rows.length < segments.length ? h('div', { class: 'muted small' }, '+ ' + (segments.length - rows.length) + (segments.length - rows.length > 1 ? ' autres' : ' autre')) : null);
      const main = h('div', { class: 'donut-wrap' + (size === 'S' ? ' donut-wrap--col' : '') }, donut, legend);
      const xd = size === 'L' ? null : exchangeDetail(m, wallets);
      if (size === 'S') return [main, xd];
      const lim = m && m.settings && TIO.isNum(m.settings.exposureMin) && TIO.isNum(m.settings.exposureMax) ? m.settings : null;
      if (size === 'M') {
        // limites en lecture seule sur une piste : barres = Min / Max, rond = exposition actuelle (réglables dans Réglages › Stratégie)
        return [main, lim ? ui.limitsBar({ min: lim.exposureMin, max: lim.exposureMax, value: hold.exposurePct }) : null, xd];
      }
      // L : + bande d'exposition (zone libre, marges) et détail par exchange
      return [main].concat(m ? zoneNodes(hold, m, wallets, info, true) : []);
    }, size === 'L' ? { info } : {});
    onSelect(card);
    return card;
  }

  function originChip(t) {
    return t.origin === 'TRADEIO' ? ui.chip('TradeIO', 'accent') : t.origin === 'DCA' ? ui.chip('DCA', 'plain') : ui.chip('Manuel', 'plain');
  }
  const money = (n, quote) => (!quote || /^(USD|USDC|USDT)$/.test(quote) ? F.usd(Number(n)) : F.num(Number(n), 2) + ' ' + quote);
  // Importe d'abord les trades récents des exchanges (lecture seule, espacé de 5 min côté serveur), puis les lit.
  const syncFlag = { force: false };
  const syncThenList = () => TIO.safe(TIO.post('/api/portfolio/transactions/sync' + TIO.qs({ walletId: sel.wallet, force: syncFlag.force ? 'true' : null })), null)
    .then((r) => { syncFlag.force = false; return r; }).then(() => TIO.get('/api/portfolio/transactions' + walletQs()));
  const TX_PAGE = 10;
  const TX_MERGE_MS = 5 * 60 * 1000;
  /** Regroupe les exécutions d'un même ordre fractionné : même exchange, actif, sens, origine et cotation, chacune à moins de 5 min de la précédente. */
  /** Frais en dollars d'une ou plusieurs exécutions (« 0,42 $ ») ; vide sans frais ou cours inconnu. */
  const feeSpan = (fills) => {
    const n = fills.reduce((a, f) => a + (f.feeUsd != null ? Number(f.feeUsd) : 0), 0);
    return h('span', { class: 'tx-fee nw', title: 'Frais' }, n > 0 ? 'frais ' + F.usd(n, 2) : '');
  };
  function mergeFills(trades) {
    const out = [];
    const open = new Map();   // clé → groupe en cours (le plus ancien membre sert de référence au chaînage)
    trades.forEach((t) => {   // du plus récent au plus ancien
      const key = [t.exchange, t.assetSymbol, t.side, t.origin, t.quoteCurrency].join('|');
      const time = new Date(t.timestamp).getTime();
      const g = open.get(key);
      if (g && g.oldest - time <= TX_MERGE_MS) {
        g.fills.push(t); g.oldest = time;
        g.quantity += Number(t.quantity); g.notional += Number(t.notional);
      } else {
        const ng = { key, latest: t.timestamp, oldest: time, exchange: t.exchange, assetSymbol: t.assetSymbol, side: t.side, origin: t.origin,
          quoteCurrency: t.quoteCurrency, quantity: Number(t.quantity), notional: Number(t.notional), fills: [t] };
        open.set(key, ng); out.push(ng);
      }
    });
    out.forEach((g) => { g.price = g.quantity > 0 ? g.notional / g.quantity : null; });
    return out;
  }
  function txRow(g, count) {
    return h('div', { class: 'tx-row' },
      h('span', { class: 'when' }, F.dateTime(g.latest)),
      h('span', { class: 'prov' }, exchangeName(g.exchange)),
      h('span', { class: 'side' }, ui.chip(g.side === 'BUY' ? '▲ Achat' : '▽ Vente', g.side === 'BUY' ? 'ok' : 'down')),
      h('span', { class: 'orig' }, originChip(g)),
      h('span', { class: 'asset' }, ui.coin(g.assetSymbol), h('span', { class: 'num' }, g.assetSymbol)),
      h('span', { class: 'cnt' }, count > 1 ? ui.tag(count + ' exéc.') : ''),
      h('span', { class: 'num small muted nw qp' }, F.qty(g.quantity) + ' × ' + money(g.price, g.quoteCurrency)),
      h('span', { class: 'num nw amt' }, money(g.notional, g.quoteCurrency)),
      feeSpan(g.fills),
      h('span', { class: 'chev', 'aria-hidden': 'true' }, count > 1 ? '›' : ''));
  }
  function transactionsCard() {
    const card = ui.widget('Transactions', syncThenList, (trades) => {
      if (!trades.length) return ui.empty('Aucune transaction', 'Les achats et ventes réalisés sur vos exchanges, à la main ou par TradeIO, apparaissent ici.');
      // un seul fil chronologique (plus récent d'abord), tous exchanges confondus ; exécutions rapprochées fusionnées (dépliables)
      const groups = mergeFills(trades);
      const body = h('div', { class: 'tx-list' });
      const foot = h('div', { class: 'row' });
      let shown = TX_PAGE;
      const draw = () => {
        TIO.mount(body, groups.slice(0, shown).map((g) => {
          if (g.fills.length === 1) return txRow(g, 1);
          const detail = h('div', { class: 'fold-body' }, g.fills.map((f) => h('div', { class: 'tx-row tx-row--sub' },
            h('span', { class: 'when' }, F.dateTime(f.timestamp)),
            h('span', { class: 'prov' }), h('span', { class: 'side' }), h('span', { class: 'orig' }), h('span', { class: 'asset' }), h('span', { class: 'cnt' }),
            h('span', { class: 'num small muted nw qp' }, F.qty(Number(f.quantity)) + ' × ' + money(f.price, f.quoteCurrency)),
            h('span', { class: 'num nw amt' }, money(f.notional, f.quoteCurrency)), feeSpan([f]), h('span', { class: 'chev' }))));
          return h('details', { class: 'fold' }, h('summary', null, txRow(g, g.fills.length)), detail);
        }));
        TIO.mount(foot, shown < groups.length
          ? h('button', { class: 'btn', type: 'button', onclick: () => { shown += TX_PAGE; draw(); } }, 'Afficher ' + Math.min(TX_PAGE, groups.length - shown) + ' de plus')
          : null, h('span', { class: 'muted small' }, Math.min(shown, groups.length) + ' sur ' + groups.length));
      };
      draw();
      return [body, foot];
    }, { aside: h('button', { class: 'btn', type: 'button', onclick: () => { syncFlag.force = true; card.reload(); } }, 'Actualiser') });
    onSelect(card);
    return card;
  }

  function actionChip(item) {
    const s = item.snapshot;
    if (!s) return ui.chip('Pas encore de passe', 'unknown');
    if (s.status && s.status !== 'OK') return ui.chip(s.status === 'UNAVAILABLE' ? 'Données indisponibles' : 'Non tradable', s.status === 'UNAVAILABLE' ? 'unknown' : 'down');
    const t = s.liveActionType;
    if (t === 'BUY') return ui.chip('▲ Achat ' + F.usd(s.liveActionAmountUsdc), 'ok');
    if (t === 'SELL') return ui.chip('▽ Vente ' + F.qty(s.liveActionQuantity) + ' ' + item.assetSymbol, 'down');
    if (t === 'BLOCKED') return ui.chip('Bloqué · ' + TIO.blockLabel(s.blockReason), 'warn');
    return ui.chip('Rien à faire', 'plain');
  }
  /** Pastille agrégée d'un actif joué sur plusieurs exchanges : somme si tous achètent / vendent, sinon état commun ou « Mixte ». */
  function groupChip(items) {
    const types = items.map((it) => (it.snapshot ? (it.snapshot.status && it.snapshot.status !== 'OK' ? 'STATUS' : it.snapshot.liveActionType) : 'NOPASS'));
    const all = (t) => types.every((x) => x === t);
    if (all('BUY')) return ui.chip('▲ Achat ' + F.usd(items.reduce((t, it) => t + (it.snapshot.liveActionAmountUsdc || 0), 0)), 'ok');
    if (all('SELL')) return ui.chip('▽ Vente ' + F.qty(items.reduce((t, it) => t + (it.snapshot.liveActionQuantity || 0), 0)) + ' ' + items[0].assetSymbol, 'down');
    if (all('NONE')) return ui.chip('Rien à faire', 'plain');
    if (all('BLOCKED')) return ui.chip('Bloqué', 'warn');
    if (all('NOPASS')) return ui.chip('Pas encore de passe', 'unknown');
    return ui.chip('Mixte', 'plain');
  }
  /** Mode d'exécution du lien en clair (lien sans mode explicite : dérivé de l'interrupteur). */
  const execText = (it) => ((it.executionMode || (it.executionEnabled ? 'ACTIVE' : 'DISABLED')) === 'ACTIVE' ? 'Exécution activée'
    : it.executionMode === 'SIMULATION' ? 'Simulation (rien n\'est envoyé)' : 'Désactivé (rien n\'est joué)');
  function decisionRow(it, label) {
    return h('a', { class: 'item card-link', href: link(it.assetSymbol), style: { 'text-decoration': 'none', color: 'inherit' } },
      label ? h('div', { class: 'grow' }, h('div', { class: 'small' }, label), h('div', { class: 'muted small' }, execText(it)))
        : [ui.coin(it.assetSymbol), h('div', { class: 'grow' }, h('div', { class: 'num' }, it.assetSymbol), h('div', { class: 'muted small' }, exchangeName(it.exchange) + ' · ' + execText(it)))],
      actionChip(it));
  }
  function decisionsCard(size) {
    return ui.widget('Décisions du jour', liveWallet, (items) => {
      if (!items.length) return ui.empty('Aucun actif suivi', 'Reliez un actif et un exchange pour recevoir une décision chaque jour.',
        h('a', { class: 'btn btn--primary', href: TIO.href('/app/onboarding') }, 'Démarrer'));
      const byAsset = new Map();
      items.forEach((it) => { if (!byAsset.has(it.assetSymbol)) byAsset.set(it.assetSymbol, []); byAsset.get(it.assetSymbol).push(it); });
      return h('div', { class: 'list' }, [...byAsset.entries()].map(([symbol, list]) => {
        if (list.length === 1) return decisionRow(list[0]);
        const head = h('div', { class: 'item' }, ui.coin(symbol),
          h('div', { class: 'grow' }, h('div', { class: 'num' }, symbol), h('div', { class: 'muted small' }, list.length + ' exchanges')),
          groupChip(list), h('span', { class: 'chev', 'aria-hidden': 'true' }, '›'));
        return h('details', { class: 'fold', open: size === 'M' }, h('summary', null, head),
          h('div', { class: 'fold-body' }, h('div', { class: 'list' }, list.map((it) => decisionRow(it, TIO.walletTitle(it.exchange, it.walletName))))));
      }));
    });
  }
  // ---------- Journal de décisions (calendrier : un jour par case) ----------
  const JOURNAL_DAYS = 30;
  const SPLIT_COLOR = { buy: 'var(--s3)', boost: 'var(--s5)', sell: 'var(--s0)' };   // mêmes jetons que les cases pleines (.cal .buy / .boost / .sell)
  const CAT_CHIP = { sell: 'down', blocked: 'warn', boost: 'accent', buy: 'ok', carry: 'accent', none: 'plain' };
  const CAT_GLYPH = { blocked: '✕' };   // le sens n'est pas porté par la couleur seule
  const journalHref = (day) => TIO.href('/app/journal?day=' + encodeURIComponent(day));
  const lineHref = (row) => TIO.href('/app/assets/' + encodeURIComponent(row.symbol) + (row.walletId ? '?wallet=' + encodeURIComponent(row.walletId) : ''));

  /** « Achat BTC, ETH ; Vente PAXG » : texte lu par les lecteurs d'écran (et titre de la case) ; sans action = pas de liste. */
  function journalText(cell) {
    const LABEL = TIO.journalCore.LABEL;
    const parts = TIO.journalCore.CATEGORIES.map((c) => c.key).filter((k) => k !== 'none')
      .map((k) => [k, cell.rows.filter((r) => r.cat === k).map((r) => r.symbol)]).filter((x) => x[1].length)
      .map((x) => LABEL[x[0]] + ' ' + [...new Set(x[1])].join(', '));
    return F.dayLong(cell.day) + ' : ' + (parts.length ? parts.join(' ; ') : cell.label);
  }
  /** Détail d'un jour : une ligne par lien sous gestion réelle (actif, exchange, catégorie, montant, raison, carry) + lien vers le Journal du jour. */
  function journalDetail(cell) {
    const rows = cell.rows.map((r) => {
      const pa = r.planAsset, carry = pa && ui.carryLabel(pa.carryInUsd, pa.carryOutUsd);
      return h('div', { class: 'stack' },
        h('div', { class: 'row' }, ui.coin(r.symbol), h('a', { href: lineHref(r) }, h('strong', null, r.symbol)), r.exchange ? ui.providerTag(r.exchange) : null,
          ui.chip(TIO.journalCore.LABEL[r.cat], CAT_CHIP[r.cat]), h('span', { class: 'grow' }),
          r.amount !== null ? h('span', { class: 'num' }, F.usd(r.amount)) : null),
        r.reason ? h('div', { class: 'warn small' }, TIO.blockLabel(r.reason)) : null,
        carry ? h('div', { class: 'small' }, h('span', { class: 'carry', 'aria-hidden': 'true' }), ' Carry : ' + carry) : null,
        r.note ? h('div', { class: 'muted small' }, r.note) : null);
    });
    return h('div', { class: 'stack' }, h('strong', null, F.dayLong(cell.day) + ' · ' + cell.label),
      rows.length ? rows : h('div', { class: 'muted small' }, 'Aucune décision enregistrée ce jour-là.'),
      h('div', null, h('a', { class: 'btn', href: journalHref(cell.day) }, 'Voir ce jour dans le Journal →')));
  }
  function journalCell(cell, today) {
    const text = journalText(cell);
    if (cell.cats[0] === 'empty') return h('i', { class: 'empty', role: 'img', 'aria-label': text, title: text });
    const split = cell.cats.length === 2;
    const attrs = { class: 'cell ' + (split ? 'split' : cell.cats[0]), type: 'button', 'aria-label': text, title: text };
    if (split) attrs.style = { '--a': SPLIT_COLOR[cell.cats[0]], '--b': SPLIT_COLOR[cell.cats[1]] };
    if (cell.day === today) attrs['aria-current'] = 'date';
    const b = h('button', attrs, split ? null : CAT_GLYPH[cell.cats[0]] || null);
    b.addEventListener('click', () => ui.bubble(b, journalDetail(cell), F.day(cell.day)));
    return b;
  }
  /** Formats du widget : un seul pour l'instant (calendrier). Le rendu ne lit que les jours déjà classés, un autre format s'ajoute ici sans toucher au chargement. */
  const JOURNAL_FORMATS = {
    calendar: (cells, size) => {
      const today = TIO.journalCore.isoDay(0);
      return [h('div', { class: 'cal' }, cells.map((c) => journalCell(c, today))),
        size === 'S' ? null : h('ul', { class: 'cal-leg note' }, [['k-buy', 'Achat'], ['k-boost', 'Renforcé'], ['k-sell', 'Vente'], ['k-carry', 'Reporté'], ['k-blocked', 'Bloqué'], ['', 'Sans action'], ['k-empty', 'Pas de décision']]
          .map((x) => h('li', null, h('i', { class: x[0] || null, 'aria-hidden': 'true' }), x[1]))),
        size === 'L' ? ui.note('Un jour regroupe tous les liens. Case coupée en deux : un achat (ou renforcé) et une vente le même jour. Renforcé : achat déclenché ×3.') : null];
    },
  };
  const journalView = (cells, format, size) => (JOURNAL_FORMATS[format] || JOURNAL_FORMATS.calendar)(cells, size);

  function journalCard(size) {
    const days = size === 'S' ? 20 : JOURNAL_DAYS;
    const card = ui.widget('Journal de décisions', () => {
      const range = { from: TIO.journalCore.isoDay(-(days - 1)), to: TIO.journalCore.isoDay(0) };
      return Promise.all([TIO.get('/api/rainbow-live/execution-plans' + TIO.qs(range)), TIO.get('/api/rainbow-live/decisions' + TIO.qs(Object.assign({ walletId: sel.wallet }, range))),
        TIO.safe(TIO.get('/api/rainbow-live/bindings'), [])]).then(([plans, decisions, bindings]) => TIO.journalCore.buildDays(plans, decisions, bindings));
    }, (model) => {
      const cells = TIO.journalCore.window(model, days, (r) => TIO.journalCore.isManaged(r) && (sel.wallet === null || Number(r.walletId) === sel.wallet));
      if (!cells.some((c) => c.rows.length)) return ui.empty('Aucune décision', 'Le calendrier se remplit à chaque passe quotidienne.');
      return journalView(cells, 'calendar', size);
    });
    onSelect(card);
    return card;
  }
  // Cash (stablecoins) réparti par wallet : somme des parts stables de /holdings ; sous 0,1 % du cash, la part n'est pas affichée.
  function cashByWallet(hold) {
    const m = new Map();
    ((hold && hold.assets) || []).filter((l) => l.stable).forEach((l) => (l.parts || []).forEach((p) => {
      if (!TIO.isNum(p.value) || p.value <= 0) return;
      const e = m.get(p.walletId) || { label: TIO.walletTitle(p.exchange, p.walletName), value: 0 };
      e.value += p.value;
      m.set(p.walletId, e);
    }));
    const total = Array.from(m.values()).reduce((t, e) => t + e.value, 0);
    return Array.from(m.values()).filter((e) => total > 0 && e.value / total * 100 >= DONUT_MIN_PCT).sort((a, b) => b.value - a.value).map((e, i) => ({ label: e.label, value: e.value, pct: e.value / total * 100, color: 'var(--s' + (i % 7) + ')', group: 'assets' }));
  }
  function cashCard(size) {
    const card = ui.widget('Cash et autonomie', () => Promise.all([TIO.get('/api/portfolio/autonomy' + walletQs()), TIO.safe(holdings(), null)]), (res) => {
      const a = res[0], segments = cashByWallet(res[1]);
      const days = a.days;
      const split = size !== 'S' && segments.length > 1 ? h('div', { class: 'donut-wrap' },
        TIO.charts.donut(segments, { label: 'Cash par wallet', centerValue: F.usd(a.cash, 0), centerLabel: 'de cash', valueFmt: (s) => F.usd(s.value, 0) }),
        h('div', { class: 'stack', style: { flex: '1 1 160px' } }, segments.map((s) => h('div', { class: 'row' },
          h('i', { class: 'dot', style: { '--c': s.color } }), h('span', { class: 'num' }, s.label), h('span', { class: 'grow' }),
          h('span', { class: 'num muted' }, F.usd(s.value, 0) + ' · ' + F.pct(s.pct, 0)))))) : null;
      return [h('div', { class: 'num value-lg' }, F.usd(a.cash, 0)),
        split,
        h('div', { class: 'row row--between' }, h('span', { class: 'muted' }, 'Autonomie'), h('span', { class: 'num' }, F.days(days))),
        TIO.isNum(days) ? ui.bar(Math.min(100, days / 365 * 100)) : null,
        size === 'S' ? null : ui.note(TIO.isNum(days)
          ? 'Stablecoins disponibles (camembert : par wallet) ; autonomie = nombre de jours d\'achats de base qu\'ils couvrent (' + F.usd(a.dailySpend, 0) + ' par jour en moyenne).'
          : 'Stablecoins disponibles. L\'autonomie se calcule dès qu\'un actif est lié avec un montant de base.')];
    });
    onSelect(card);
    return card;
  }
  /** Taille S : la liste prend la hauteur laissée par les tuiles voisines (sans l'imposer), au moins FIT_MIN lignes ; « + N autres actifs » déplie tout. */
  const FIT_MIN = 3;
  function fitList(list, state) {
    const rows = Array.from(list.children);
    const view = h('div', { class: 'fit-view' }, list);
    const more = h('button', { class: 'fit-more small', type: 'button' });
    const box = h('div', { class: 'fit' }, view, rows.length > FIT_MIN ? more : null);
    const bottom = (row) => row.offsetTop + row.offsetHeight;
    const fit = () => {
      if (!view.clientWidth) return;
      if (!state.open) view.style.minHeight = bottom(rows[Math.min(FIT_MIN, rows.length) - 1]) + 'px';
      let hidden = 0;
      rows.forEach((row) => {
        const out = !state.open && bottom(row) > view.clientHeight + 1;
        row.style.visibility = out ? 'hidden' : '';
        if (out) hidden++;
      });
      more.textContent = state.open ? 'Réduire' : '+ ' + hidden + (hidden > 1 ? ' autres actifs' : ' autre actif');
      more.setAttribute('aria-expanded', String(state.open));
      more.style.visibility = state.open || hidden ? '' : 'hidden';
    };
    more.addEventListener('click', () => { state.open = !state.open; box.classList.toggle('open', state.open); fit(); });
    box.classList.toggle('open', state.open);
    new g.ResizeObserver(fit).observe(view);
    return box;
  }

  function priceCard(size) {
    const fitState = { open: false };
    const card = ui.widget('Prix moyen vs cours', () => TIO.get('/api/portfolio/asset-performance' + walletQs()), (assets) => {
      const all = assets.filter((a) => TIO.isNum(a.price) && TIO.isNum(a.avgBuyPrice) && a.avgBuyPrice > 0);
      const rows = all;
      if (!rows.length) return ui.empty('Pas encore d\'achat', 'Le prix moyen vient de vos achats enregistrés sur l\'exchange (manuels ou TradeIO).');
      const list = h('div', { class: 'pva-list' }, rows.map((a) => {
        const diff = (a.price / a.avgBuyPrice - 1) * 100;
        return h('div', { class: 'pva' },
          h('div', { class: 'pva-head' }, ui.coin(a.assetSymbol), h('span', { class: 'num pva-sym' }, a.assetSymbol),
            h('span', { class: 'num pva-vals' }, h('span', { class: TIO.sign(diff) }, F.price(a.avgBuyPrice)), ' / ' + F.price(a.price)),
            h('span', { class: 'num pva-diff ' + TIO.sign(diff) }, (diff > 0 ? '▲ ' : diff < 0 ? '▽ ' : '') + F.signedPct(diff))),
          TIO.charts.priceVsAvg(a.price, a.avgBuyPrice, { bare: true }));
      }));
      return size === 'S' ? fitList(list, fitState) : list;
    });
    if (size === 'S') card.classList.add('card--fit');
    onSelect(card);
    return card;
  }

  // ---------- zone libre / modulation ----------
  /** Bande d'exposition du portefeuille sélectionné ; avec `detail`, « Détail par exchange » déplie une ligne par wallet (la bande s'applique à chacun séparément). */
  function zoneNodes(hold, m, wallets, info, detail) {
    const min = m.settings.exposureMin, max = m.settings.exposureMax;
    const marginPct = TIO.isNum(m.settings.regulationMarginPct) ? m.settings.regulationMarginPct : m.limits.marginDefaultPct;
    const multi = sel.wallet === null && wallets.length > 1;
    const band = ui.exposureBand({ min, max, marginPct, value: hold.exposurePct, ghost: multi });
    const st = band.status;
    info.set(ui.exposureBandTip(min, max, marginPct).concat(multi ? ['Tous les portefeuilles : exposition agrégée, indicative (non régulée). Le détail par exchange montre celle que TradeIO régule.'] : []));
    const chip = st ? ui.chip(multi ? 'Total · ' + st[0] : st[0], st[1]) : null;
    if (chip && !multi) chip.setAttribute('data-tip', st[2] + '.');
    const head = st ? h('div', { class: 'row' }, chip, h('span', { class: 'muted small' }, 'Exposition ' + (multi ? 'totale ' : '') + F.pct(hold.exposurePct, 0)))
      : h('div', { class: 'muted small' }, 'Exposition inconnue (aucun solde lisible).');
    const det = detail ? exchangeDetail(m, wallets) : null;
    return det ? [head, band, det] : [head, band];
  }
  /** « Détail par exchange » : une ligne d'exposition par wallet (la bande s'applique à chacun séparément) ; null hors vue « tous les portefeuilles » ou avec un seul wallet. */
  function exchangeDetail(m, wallets) {
    if (!(sel.wallet === null && wallets.length > 1) || !m) return null;
    const min = m.settings.exposureMin, max = m.settings.exposureMax;
    const marginPct = TIO.isNum(m.settings.regulationMarginPct) ? m.settings.regulationMarginPct : m.limits.marginDefaultPct;
    const body = h('div', { class: 'xdet-grid' }, ui.loading(2));
    const det = h('details', { class: 'xdetail' }, h('summary', null, 'Détail par exchange'), body);
    // chargé à la première ouverture seulement (une lecture de soldes par wallet)
    det.addEventListener('toggle', () => {
      if (!det.open || det.dataset.loaded) return;
      det.dataset.loaded = '1';
      Promise.all(wallets.map((w) => TIO.safe(TIO.getOnce('/api/portfolio/holdings' + TIO.qs({ walletId: w.id })), null)))
        .then((hs) => TIO.mount(body, wallets.map((w, i) => ui.exposureRow({ compact: true, name: ui.walletLabel(w, wallets), min, max, marginPct, value: hs[i] ? hs[i].exposurePct : null }))));
    });
    return det;
  }
  function freeZoneCard(size) {
    const info = ui.info();
    const card = ui.widget('Zone libre', () => Promise.all([holdings(), settings(), TIO.safe(TIO.getOnce('/api/rainbow-live/wallets'), [])]),
      ([hold, m, wallets]) => zoneNodes(hold, m, wallets, info, size === 'M'), { info });
    onSelect(card);
    return card;
  }
  function powerCard(size) {
    return ui.widget('Puissance', settings, (m) => {
      const sl = ui.slider({ min: m.limits.powerMin, max: m.limits.powerMax, step: 0.05, value: m.settings.power, marker: 1, label: 'Puissance', disabled: true });
      return [h('div', { class: 'num value-lg', title: 'Multiplicateur appliqué aux montants d\'achat et de vente (1× = montant de base).' }, F.num(m.settings.power, 2) + '×'),
        h('div', { title: 'Puissance : réglée entre ' + F.num(m.limits.powerMin, 1) + '× et ' + F.num(m.limits.powerMax, 1) + '×, repère à 1×.' }, sl.el,
          h('div', { class: 'row row--between small muted' }, h('span', null, F.num(m.limits.powerMin, 1) + '×'), h('span', null, '1×'), h('span', null, F.num(m.limits.powerMax, 1) + '×'))),
        size === 'S' ? null : h('a', { href: TIO.href('/app/settings'), title: 'Modifier la puissance dans les réglages' }, 'Ajuster dans les réglages')];
    });
  }
  function biasCard(size) {
    return ui.widget('Biais achat / vente', settings, (m) => {
      const b = m.settings.bias;
      const sl = ui.slider({ min: -m.limits.biasMax, max: m.limits.biasMax, step: 0.05, value: b, marker: 0, label: 'Biais', disabled: true });
      const tip = b > 0 ? 'Plutôt achat : achats amplifiés, ventes atténuées.' : b < 0 ? 'Plutôt vente : ventes amplifiées, achats atténués.' : 'Neutre : achats et ventes à égalité.';
      return [h('div', { class: 'num value-lg', title: tip }, (b > 0 ? '+' : '') + F.num(b, 2)),
        h('div', { title: tip }, sl.el,
          h('div', { class: 'row row--between small muted' }, h('span', null, '▽ vente'), h('span', null, '0'), h('span', null, '▲ achat'))),
        size === 'S' ? null : h('a', { href: TIO.href('/app/settings'), title: 'Modifier le biais dans les réglages' }, 'Ajuster dans les réglages')];
    });
  }
  function carryCard(size) {
    return ui.widget('Reporté (carry)', () => TIO.safe(TIO.getOnce('/api/rainbow-live/execution-plans/latest'), null), (plan) => {
      if (!plan) return ui.empty('Aucun plan', 'Le reporté apparaît dès qu\'un plan d\'ordres existe.');
      const out = (plan.assets || []).filter((a) => a.carryOutUsd > 0), inn = (plan.assets || []).filter((a) => a.carryInUsd > 0);
      const total = out.reduce((t, a) => t + Number(a.carryOutUsd), 0);
      if (!out.length && !inn.length) return ui.empty('Rien de reporté', 'Les montants trop petits pour l\'exchange sont reportés au jour suivant.');
      return [h('div', { class: 'num value-lg warn', title: 'À reporter au prochain jour : montants sous le minimum de l\'exchange.' }, F.usd(total)),
        h('div', { class: 'list' }, out.concat(inn.filter((a) => !out.includes(a))).slice(0, size === 'S' ? 3 : 99).map((a) => h('div', { class: 'item' }, h('span', { class: 'carry', 'aria-hidden': 'true' }), h('span', { class: 'num' }, a.assetSymbol),
          h('span', { class: 'grow' }), h('span', { class: 'small muted' }, ui.carryLabel(a.carryInUsd, a.carryOutUsd)))))];
    });
  }

  // ---------- macro (lecture seule, aucun effet sur les ordres) ----------
  function macroCard(size) {
    const info = ui.info();
    return ui.widget('Macro', () => TIO.getOnce('/api/macro'), (m) => {
      const shown = m.indicators.slice(0, size === 'S' ? 3 : 99);
      info.set(TIO.macro.tips(shown).concat(['Flèche : variation depuis la valeur précédente. ' + TIO.macro.NOTICE]));
      const out = [TIO.macro.stats(shown)];
      if (size === 'L') out.push(h('div', { class: 'muted small' }, 'Évènements à fort impact (7 jours)'), TIO.macro.events(m.events));
      if (size !== 'S') out.push(h('a', { href: TIO.href('/app/macro') }, 'Voir la page Macro'));
      return out;
    }, { info });
  }

  // ---------- lecture du marché ----------
  const insight = () => TIO.getOnce('/api/macro/insight');
  const macroLink = () => h('a', { class: 'small', href: TIO.href('/app/macro') }, 'Détail sur la page Macro');

  function weatherCard(size) {
    const info = ui.info();
    return ui.widget('Météo du marché', insight, (d) => {
      info.set(TIO.macro.INSIGHT_TIP);
      return [TIO.macro.mood(d.assessment), TIO.macro.brief(d.brief, size !== 'S'),
        size === 'S' ? null : TIO.macro.gauges(d.assessment), size === 'L' ? TIO.macro.blocks(d.assessment) : null, size === 'S' ? null : macroLink()];
    }, { info });
  }
  function watchCard(size) {
    return ui.widget('À surveiller', insight, (d) => [
      TIO.macro.watchList(d.assessment.watch.slice(0, size === 'S' ? 3 : 99).map((w) => w.text)), size === 'S' ? null : macroLink()]);
  }
  function wallsCard(size) {
    const info = ui.info();
    return ui.widget('Murs BTC', () => TIO.getOnce('/api/macro/liquidity'), (data) => {
      info.set(['Ordres en attente sur le carnet Binance BTC/USDC, cumulés par tranche de prix. Photo du moment : un mur peut être retiré à tout instant.', TIO.macro.NOTICE]);
      return TIO.macro.liquidityView(data, size === 'S' ? 3 : 5);
    }, { info });
  }
  function derivativesCard(size) {
    const info = ui.info();
    const codes = ['FUNDING_RATE', 'LONG_SHORT_RATIO', 'OPEN_INTEREST'];
    return ui.widget('Dérivés BTC', () => TIO.getOnce('/api/macro/history'), (data) => {
      info.set(codes.map((c) => TIO.macro.META[c][2]).concat(['Flèche : variation sur un jour. ' + TIO.macro.NOTICE]));
      const items = codes.map((code) => {
        const points = ((data.series.find((s) => s.code === code) || {}).points || []).slice(-2);
        const last = points[points.length - 1];
        return { code, value: last ? last.value : null, previous: points.length > 1 ? points[0].value : null };
      });
      return [TIO.macro.stats(items), size === 'S' ? null : macroLink()];
    }, { info });
  }
  function opinionsCard(size) {
    return ui.widget('Avis YouTube', () => Promise.all([TIO.getOnce('/api/macro/views'), TIO.getOnce('/api/macro/summary')]), ([views, digest]) => {
      if (!views.length) return ui.empty('Aucun avis récent', 'Aucune vidéo avec avis sur les 14 derniers jours.');
      return [TIO.macro.synthesis(views.slice(0, size === 'S' ? 1 : size === 'M' ? 3 : 99)),
        size === 'L' && digest.summary ? h('div', { class: 'small' }, digest.summary) : null, size === 'S' ? null : macroLink()];
    });
  }

  // ---------- registre des widgets ----------
  /** Un widget = id stable, libellé et description (catalogue), tailles supportées, taille par défaut, constructeur build(size, ctx).
   *  Taille = variante de contenu ET largeur dans la grille (S = 1/3, M = 2/3, L = pleine largeur sur PC). */
  const WIDGETS = [
    { id: 'patrimoine', title: 'Patrimoine', desc: 'Valeur totale, variation et courbe du patrimoine.', sizes: ['S', 'M', 'L'], defaultSize: 'L', build: patrimoineCard },
    { id: 'profits', title: 'Profits', desc: 'Gains réalisés, latents et total depuis le début.', sizes: ['S', 'M', 'L'], defaultSize: 'L', build: profitsCard },
    { id: 'holdings', title: 'Détail par actif', desc: 'Soldes et valeur de chaque actif, par exchange.', sizes: ['S', 'M'], defaultSize: 'M', build: holdingsCard },
    { id: 'exposure', title: 'Exposition', desc: 'Répartition actifs / stablecoins, limites, bande d\'exposition et détail par exchange.', sizes: ['S', 'M', 'L'], defaultSize: 'S', build: donutCard },
    { id: 'price', title: 'Prix moyen vs cours', desc: 'Votre prix moyen d\'achat face au cours, actif par actif.', sizes: ['S', 'M'], defaultSize: 'M', build: priceCard },
    { id: 'transactions', title: 'Transactions', desc: 'Achats et ventes par exchange, manuels et TradeIO.', sizes: ['L'], defaultSize: 'L', build: transactionsCard },
    { id: 'decisions', title: 'Décisions du jour', desc: 'Ce que TradeIO fait aujourd\'hui, actif par actif.', sizes: ['S', 'M'], defaultSize: 'S', build: decisionsCard },
    { id: 'journal', title: 'Journal de décisions', desc: 'Calendrier des décisions, un jour par case.', sizes: ['S', 'M', 'L'], defaultSize: 'M', build: journalCard },
    { id: 'cash', title: 'Cash et autonomie', desc: 'Stablecoins disponibles et jours d\'achats couverts.', sizes: ['S', 'M'], defaultSize: 'S', build: cashCard },
    { id: 'freezone', title: 'Zone libre', desc: 'Bande d\'exposition : marges de régulation et zone libre.', sizes: ['S', 'M'], defaultSize: 'S', build: freeZoneCard },
    { id: 'power', title: 'Puissance', desc: 'Multiplicateur des montants d\'achat et de vente.', sizes: ['S', 'M'], defaultSize: 'S', build: powerCard },
    { id: 'bias', title: 'Biais achat / vente', desc: 'Penchant de la stratégie vers l\'achat ou la vente.', sizes: ['S', 'M'], defaultSize: 'S', build: biasCard },
    { id: 'carry', title: 'Reporté (carry)', desc: 'Montants trop petits pour l\'exchange, reportés au jour suivant.', sizes: ['S', 'M'], defaultSize: 'S', build: carryCard },
    { id: 'macro', title: 'Macro', desc: 'VIX, taux réels, dollar, indices et évènements à venir.', sizes: ['S', 'M', 'L'], defaultSize: 'M', build: macroCard },
    { id: 'weather', title: 'Météo du marché', desc: 'Sentiment BTC et macro, expliqué simplement.', sizes: ['S', 'M', 'L'], defaultSize: 'M', build: weatherCard },
    { id: 'watch', title: 'À surveiller', desc: 'Les points d\'attention du moment.', sizes: ['S', 'M'], defaultSize: 'S', build: watchCard },
    { id: 'walls', title: 'Murs BTC', desc: 'Plus gros ordres en attente autour du cours.', sizes: ['S', 'M'], defaultSize: 'M', build: wallsCard },
    { id: 'derivatives', title: 'Dérivés BTC', desc: 'Funding, ratio long / short et Open Interest.', sizes: ['S', 'M'], defaultSize: 'S', build: derivativesCard },
    { id: 'opinions', title: 'Avis YouTube', desc: 'Sens des avis des chaînes suivies, par actif.', sizes: ['S', 'M', 'L'], defaultSize: 'M', build: opinionsCard },
    { id: 'fees', title: 'Frais', desc: 'Poids des frais face au capital, au volume et aux gains.', sizes: ['M', 'L'], defaultSize: 'L', build: feesCard },
  ];
  const BY_ID = Object.fromEntries(WIDGETS.map((w) => [w.id, w]));
  const META = Object.fromEntries(WIDGETS.map((w) => [w.id, { sizes: w.sizes, defaultSize: w.defaultSize }]));

  // ---------- état de l'accueil ----------
  const L = TIO.homeLayout;
  const state = { widgets: [], custom: false, editing: false, grid: null, saveTimer: null };
  const home = TIO.home = { WIDGETS, BY_ID, META, state, SIZE_LABEL: { S: 'Petit', M: 'Moyen', L: 'Grand' } };

  /** Construit la tuile (cellule de grille) d'une entrée du layout. Les choix faits dans le widget (période) sont relus de l'entrée et réécrits dans le layout. */
  home.buildTile = function (entry) {
    const def = BY_ID[entry.id];
    const ctx = { param: (k, d) => (entry.params && entry.params[k] !== undefined ? entry.params[k] : d), setParam: (k, v) => home.setParam(entry.id, k, v) };
    const tile = h('div', { class: 'hw hw--' + entry.size.toLowerCase(), dataset: { id: entry.id, size: entry.size } });
    try { tile.appendChild(def.build(entry.size, ctx)); } catch (e) { tile.appendChild(ui.error(e)); }
    return tile;
  };
  /** Remplace le contenu d'une tuile (changement de taille) en gardant la cellule. */
  home.rebuildTile = function (tile, entry) {
    const fresh = home.buildTile(entry);
    tile.className = fresh.className;
    tile.dataset.size = entry.size;
    Array.from(tile.children).filter((c) => !c.classList.contains('hw-edit')).forEach((c) => c.remove());
    Array.from(fresh.children).forEach((c) => tile.insertBefore(c, tile.firstChild));
    return tile;
  };
  home.renderAll = function () {
    sel.listeners = [];
    if (!state.widgets.length) {
      TIO.mount(state.grid, h('div', { class: 'hw hw--l hw-empty' }, ui.empty('Accueil vide', 'Ajoutez les widgets que vous voulez voir ici.',
        h('button', { class: 'btn btn--primary', type: 'button', onclick: () => home.editor && home.editor.open(true) }, 'Ajouter un widget'))));
      return;
    }
    TIO.mount(state.grid, state.widgets.map(home.buildTile));
  };
  const entryOf = (id) => state.widgets.find((w) => w.id === id);
  home.entry = entryOf;
  /** Enregistre le layout (au « Terminé », ou, hors édition, à chaque choix de widget pour un layout déjà personnalisé). */
  home.persist = async function () {
    const layout = { version: 1, widgets: L.clone(state.widgets) };
    await L.save(layout);
    state.custom = true;
  };
  home.setParam = function (id, key, value) {
    state.widgets = L.withParam(state.widgets, id, key, value);
    if (!state.custom || state.editing) return;   // layout non personnalisé : le choix reste pour la session, il ne fige pas le template du mode
    g.clearTimeout(state.saveTimer);
    state.saveTimer = g.setTimeout(() => { home.persist().catch(() => {}); }, 800);
  };
  /** Retour au template du mode d'affichage (DELETE côté serveur). */
  home.resetLayout = async function () {
    await L.reset();
    state.custom = false;
    state.widgets = L.template(TIO.modeAtLeast('advanced')).widgets;
    home.renderAll();
  };

  TIO.start(function (root) {
    const user = document.body.dataset.user || '';
    const advanced = TIO.modeAtLeast('advanced');
    const cached = L.sanitize(L.readCache(), META);
    state.custom = !!cached;
    state.widgets = (cached || L.template(advanced)).widgets;
    state.grid = h('div', { class: 'home-grid', id: 'home-grid' });
    home.renderAll();
    const tools = h('div', { class: 'home-tools' }, selector());
    if (TIO.homeEditor) TIO.homeEditor.attach(home, tools);
    TIO.mount(root, ui.pageHeader('Bonjour' + (user ? ', ' + user : '')), ui.demoBanner(), ui.alerts(), tools, state.grid);
    // le serveur fait foi : layout enregistré (ou absence = template du mode) ; pas de remplacement pendant une édition
    L.load().then((raw) => {
      if (state.editing) return;
      const lay = L.sanitize(raw, META);
      if (lay) {
        L.writeCache(lay);
        if (!state.custom || !L.same(lay.widgets, state.widgets)) { state.custom = true; state.widgets = lay.widgets; home.renderAll(); }
      } else if (state.custom) {
        L.writeCache(null);
        state.custom = false; state.widgets = L.template(advanced).widgets; home.renderAll();
      }
    }).catch(() => { /* hors ligne : on garde le cache / le template */ });
  });
})(window);
