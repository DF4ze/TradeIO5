/* Macro : libellés, formats et explications communs au widget d'accueil et à la page /app/macro. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt;
  const META = {
    VIX: ['VIX', (v) => F.num(v, 1), 'VIX : volatilité attendue du S&P 500 à 30 jours. Sous 15 = calme, au-delà de 30 = stress.'],
    REAL_YIELD: ['Taux réel US 10 ans', (v) => F.num(v, 2) + ' %', 'Taux réel : taux d\'intérêt moins inflation attendue. En hausse, il pèse sur les actifs risqués.'],
    DXY: ['Dollar (DXY)', (v) => F.num(v, 1), 'DXY : force du dollar. En hausse, plutôt défavorable aux cryptos.'],
    NASDAQ: ['Nasdaq', (v) => F.num(v, 0), 'Nasdaq : actions technologiques US, baromètre de l\'appétit pour le risque.'],
    SP500: ['S&P 500', (v) => F.num(v, 0), 'S&P 500 : grandes actions US.'],
    STABLECOIN_MARKET_CAP: ['Stablecoins (7 j)', (v) => F.num(v / 1e9, 0) + ' Md$', 'Capitalisation totale des stablecoins, comparée à 7 jours avant : liquidités prêtes à entrer.'],
    FEAR_GREED: ['Fear & Greed', (v) => F.num(v, 0) + ' / 100', 'Fear & Greed : humeur du marché crypto, 0 = peur extrême, 100 = euphorie.'],
    OPEN_INTEREST: ['Open Interest BTC', (v) => F.num(v / 1000, 1) + ' k BTC', 'Open Interest : contrats perpétuels BTC encore ouverts (Binance), donc le levier en place.'],
    FUNDING_RATE: ['Funding BTC', (v) => F.num(v, 4) + ' %', 'Funding : frais périodiques entre longs et shorts du perpétuel BTC (Binance). Positif = les longs paient, la foule est acheteuse ; négatif = elle est vendeuse.'],
    LONG_SHORT_RATIO: ['Ratio long / short BTC', (v) => F.num(v, 2), 'Comptes à l\'achat divisés par les comptes à la vente sur le perpétuel BTC (Binance). Au-dessus de 1 : plus de comptes acheteurs. Il compte les comptes, pas les montants.'],
  };
  // lecture d'une série à la hausse / à la baisse (infobulles de la page Macro)
  const IMPACT = {
    VIX: ['stress en hausse, les actifs risqués (cryptos) sont souvent vendus.', 'marché calme, favorable à la prise de risque ; très bas = complaisance.'],
    REAL_YIELD: ['les obligations rapportent plus, pression sur les cryptos et la tech.', 'argent moins cher, soutien aux actifs risqués.'],
    DXY: ['dollar fort, liquidité mondiale plus rare, plutôt défavorable au BTC.', 'dollar faible, plutôt favorable au BTC.'],
    NASDAQ: ['appétit pour le risque, les cryptos suivent souvent.', 'aversion au risque, les cryptos reculent souvent davantage.'],
    SP500: ['contexte actions porteur.', 'contexte actions dégradé, risque de contagion aux cryptos.'],
    FEAR_GREED: ['optimisme ; au-delà de 75, euphorie et risque de correction.', 'peur ; sous 25, capitulation, historiquement souvent des zones d\'achat.'],
    STABLECOIN_MARKET_CAP: ['des liquidités arrivent, carburant pour les achats.', 'des capitaux sortent du marché crypto.'],
    FUNDING_RATE: ['les longs s\'entassent et paient ; très élevé = risque de purge à la baisse.', 'les shorts dominent ; très négatif = risque de rachat forcé, donc de rebond.'],
    LONG_SHORT_RATIO: ['plus de comptes parient sur la hausse ; excès = signal contraire possible.', 'plus de comptes parient sur la baisse ; excès = rebond possible.'],
    OPEN_INTEREST: ['plus de levier : mouvement alimenté, mais risque de liquidations en cascade.', 'positions fermées ou liquidées : marché purgé, mouvements moins amplifiés.'],
  };
  const NOTICE = 'Information seule : aucun effet sur les ordres.';

  function stats(indicators) {
    return h('div', { class: 'stats' }, indicators.map((i) => {
      const [label, format] = META[i.code];
      const known = TIO.isNum(i.value);
      const arrow = !known || !TIO.isNum(i.previous) ? '' : i.value > i.previous ? ' ▲' : i.value < i.previous ? ' ▼' : ' =';
      return ui.stat(label, known ? format(i.value) + arrow : '—');
    }));
  }
  // glossaire de l'agenda : [motif du titre, de quoi il s'agit, effet si au-dessus des attentes, effet si en dessous] ; le premier motif qui correspond gagne
  const HOT = 'taux élevés plus longtemps attendus, dollar fort => plutôt baissier crypto.';
  const COOL = 'baisses de taux plus probables => plutôt haussier crypto.';
  const SOLID = 'économie solide ; la Fed peut rester ferme => souvent baissier crypto à court terme.';
  const WEAK = 'économie qui ralentit => espoir de baisse des taux, plutôt haussier ; si très faible, peur de récession => baissier.';
  const GLOSSARY = [
    [/cpi|consumer price|inflation rate/i, 'Inflation : évolution des prix payés par les ménages.', HOT, COOL],
    [/pce/i, 'Inflation PCE : la mesure des prix que la Fed suit en priorité.', HOT, COOL],
    [/ppi|producer price/i, 'Prix à la production : inflation côté entreprises, avant qu\'elle n\'atteigne les ménages.', HOT, COOL],
    [/press conference|speaks|speech|testifies|minutes/i, 'Discours ou compte rendu de banque centrale : indices sur les futurs taux.', 'ton ferme (taux maintenus hauts) => plutôt baissier crypto.', 'ton souple (baisses envisagées) => plutôt haussier crypto.'],
    [/federal funds|rate decision|interest rate|cash rate|bank rate|refinancing rate|policy rate|fomc|rate statement/i, 'Décision de taux : le prix de l\'argent fixé par la banque centrale.', 'taux plus haut que prévu => argent cher, baissier crypto.', 'taux plus bas que prévu => argent moins cher, haussier crypto.'],
    [/unemployment claims|jobless claims/i, 'Inscriptions hebdomadaires au chômage.', WEAK, SOLID],
    [/unemployment rate/i, 'Taux de chômage.', WEAK, SOLID],
    [/non-?farm|nfp|employment change|jolts|job openings/i, 'Emploi : créations ou offres de postes, thermomètre de l\'économie.', SOLID, WEAK],
    [/hourly earnings|wage|earnings index/i, 'Salaires : leur hausse entretient l\'inflation.', HOT, COOL],
    [/gdp/i, 'PIB : croissance de l\'économie.', SOLID, WEAK],
    [/retail sales/i, 'Ventes au détail : consommation des ménages.', SOLID, WEAK],
    [/pmi|ism /i, 'Enquête auprès des directeurs d\'achat : au-dessus de 50 l\'activité progresse, en dessous elle recule.', SOLID, WEAK],
    [/consumer confidence|consumer sentiment/i, 'Moral des ménages, qui annonce la consommation.', SOLID, WEAK],
    [/durable goods/i, 'Commandes de biens durables : investissement et industrie.', SOLID, WEAK],
  ];
  function eventTip(e) {
    const found = GLOSSARY.find((g) => g[0].test(e.title));
    if (!found) return 'Évènement non répertorié : publication à fort impact, volatilité possible autour de l\'heure indiquée.';
    const us = /^(US|USD)$/i.test(e.country);
    return [found[1]].concat(us ? ['▲ Au-dessus des attentes : ' + found[2], '▼ En dessous : ' + found[3]]
      : ['Hors États-Unis : effet sur les cryptos en général faible et indirect (via le dollar).']).join('\n\n');
  }
  const events = (list) => (list.length
    ? h('div', { class: 'list' }, list.map((e) => h('div', { class: 'item small' }, h('span', { class: 'num' }, F.dateTime(e.dateTime)), h('span', null, e.country + ' · ', ui.labelTip(e.title, eventTip(e))))))
    : h('div', { class: 'muted small' }, 'Aucun évènement connu.'));

  // ---------- lecture du marché (/api/macro/insight) ----------
  const VERDICT = { '1': ['▲ favorable', 'ok'], '0': ['= neutre', 'plain'], '-1': ['▽ défavorable', 'down'] };
  const MOOD = { BULLISH: ['▲ Plutôt favorable', 'ok'], BEARISH: ['▽ Plutôt défavorable', 'down'], NEUTRAL: ['= Neutre', 'plain'] };
  /** Chip de sentiment et note sur une piste de -1 à +1 (rond = position actuelle). */
  function mood(a) {
    const [label, tone] = TIO.isNum(a.score) ? MOOD[a.sentiment] : ['Données indisponibles', 'unknown'];
    const dot = h('span', { class: 'mood-dot' });
    if (TIO.isNum(a.score)) dot.style.left = ((a.score + 1) * 50).toFixed(1) + '%';
    return h('div', { class: 'stack' },
      h('div', { class: 'row row--between' }, ui.chip(label, tone), TIO.isNum(a.score) ? h('span', { class: 'num' }, F.num(a.score, 2)) : null),
      h('div', { class: 'mood-track', role: 'img', 'aria-label': 'Note de -1 à +1 : ' + (TIO.isNum(a.score) ? F.num(a.score, 2) : 'inconnue') }, TIO.isNum(a.score) ? dot : null));
  }
  const track = (value, label) => {
    const dot = h('span', { class: 'mood-dot' });
    if (TIO.isNum(value)) dot.style.left = ((value + 1) * 50).toFixed(1) + '%';
    return h('div', { class: 'mood-track', role: 'img', 'aria-label': label + ' de -1 à +1 : ' + (TIO.isNum(value) ? F.num(value, 2) : 'inconnu') }, TIO.isNum(value) ? dot : null);
  };
  /** Les jauges continues Macro et Crypto ; le détail des entrées est dans l'infobulle. */
  const gauges = (a) => h('div', { class: 'stack' }, (a.gauges || []).map((g) => h('div', { class: 'stack' },
    h('div', { class: 'row row--between small' }, ui.labelTip(g.label, g.detail.join('\n') || 'Données indisponibles'),
      h('span', { class: 'num' }, TIO.isNum(g.value) ? F.num(g.value, 2) : '—')), track(g.value, g.label))));
  const blockRow = (b) => {
    const [label, tone] = b.verdict === null || b.verdict === undefined ? ['indisponible', 'unknown'] : VERDICT[b.verdict];
    return h('div', { class: 'item' }, ui.labelTip(b.label, b.phrase + '\nPoids dans la note : ' + b.weight + ' %'), h('span', { class: 'grow' }), ui.chip(label, tone));
  };
  const blocks = (a) => h('div', { class: 'list' }, a.blocks.map(blockRow));
  const watchList = (lines) => (lines.length ? h('ul', { class: 'small' }, lines.map((l) => h('li', null, l))) : h('div', { class: 'muted small' }, 'Rien de particulier.'));
  /** Version vulgarisée ; full : avec les points à suivre. */
  function brief(b, full) {
    if (!b.text) return h('div', { class: 'muted small' }, b.pending ? 'Explication en cours de rédaction : revenez dans une minute.' : 'Explication pas encore disponible.');
    return h('div', { class: 'stack' }, h('strong', null, b.headline), full ? h('div', null, b.text) : null,
      full && b.watch.length ? h('div', null, h('span', { class: 'muted small' }, 'À suivre'), watchList(b.watch)) : null,
      h('div', { class: 'muted small' }, 'Rédigé par IA le ' + F.dateTime(b.createdAt) + (b.pending ? ' · mise à jour en cours' : '')));
  }
  const INSIGHT_TIP = ['Verdicts et note calculés par règles à partir des indicateurs (BTC et macro) ; l\'explication est rédigée par une IA et peut se tromper.', 'Note de -1 (défavorable) à +1 (favorable). ' + NOTICE];

  const SENTIMENT = { BULLISH: ['▲ haussier', 'ok'], BEARISH: ['▽ baissier', 'down'], NEUTRAL: ['= neutre', 'plain'] };
  const HORIZON = { COURT_TERME: 'court terme', MOYEN_TERME: 'moyen terme', LONG_TERME: 'long terme' };
  const ARROW = { BULLISH: '▲', BEARISH: '▽', NEUTRAL: '=' };
  /** Une ligne par actif : horizons puis désaccords. Pas de carte : la tuile YouTube en est déjà une. */
  function synthesis(rows) {
    return h('div', { class: 'yt-sum' }, rows.map((r) => [h('strong', null, r.symbol), h('div', { class: 'chips' },
      r.views.map((v) => ui.chip(HORIZON[v.horizon] + ' ' + ARROW[v.sentiment] + ' (' + v.channels + ')', SENTIMENT[v.sentiment][1])),
      r.views.filter((v) => v.disagreement).map((v) => ui.chip('⚠ ' + HORIZON[v.horizon] + ' : ' + v.bullish + ' ▲ / ' + v.bearish + ' ▽', 'warn')))]).flat());
  }
  /** Les {count} plus gros murs de chaque côté du cours, du prix le plus haut au plus bas. */
  function liquidityView(data, count) {
    if (!TIO.isNum(data.price)) return ui.empty('Carnet indisponible', 'La source ne répond pas.');
    const top = (walls) => walls.slice().sort((a, b) => b.amount - a.amount).slice(0, count || 5).sort((a, b) => b.price - a.price);
    const asks = top(data.asks), bids = top(data.bids);
    const max = Math.max(1, ...asks.concat(bids).map((w) => w.amount));
    const row = (side) => (w) => {
      const bar = h('span', { class: 'liq-bar liq-bar--' + side });
      bar.style.width = (w.amount / max * 100).toFixed(1) + '%';
      return h('div', { class: 'liq-row num' }, h('span', null, F.num(w.price, 0) + ' – ' + F.num(w.price + data.step, 0)),
        h('span', { class: 'liq-track' }, bar), h('span', null, F.num(w.amount / 1e6, 1) + ' M$'),
        h('span', { class: 'muted' }, F.signedPct((w.price + data.step / 2) / data.price * 100 - 100)));
    };
    return h('div', null, asks.map(row('ask')), h('div', { class: 'liq-price num' }, 'Cours ' + F.num(data.price, 0) + ' · ' + F.dateTime(data.asOf)), bids.map(row('bid')));
  }

  TIO.macro = { META, IMPACT, NOTICE, SENTIMENT, HORIZON, ARROW, stats, events, synthesis, liquidityView, mood, gauges, blocks, brief, watchList, INSIGHT_TIP,
    tips: (indicators) => indicators.map((i) => META[i.code][2]) };
})(window);
