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

  TIO.macro = { META, IMPACT, NOTICE, stats, events, tips: (indicators) => indicators.map((i) => META[i.code][2]) };
})(window);
