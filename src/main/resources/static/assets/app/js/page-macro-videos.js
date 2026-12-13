/* Suivi YouTube : intérêt par thème (nombre de chaînes sur 7 jours), avis par chaîne et semaine, résumés successifs. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt, LW = g.LightweightCharts;
  const PERIODS = [{ value: '31', label: '1 M' }, { value: '92', label: '3 M' }, { value: '180', label: '6 M' }];
  const HORIZONS = [{ value: 'COURT_TERME', label: 'Court' }, { value: 'MOYEN_TERME', label: 'Moyen' }, { value: 'LONG_TERME', label: 'Long terme' }];
  const SENTIMENT = { BULLISH: ['▲', 'ok'], BEARISH: ['▽', 'down'], NEUTRAL: ['=', 'plain'] };
  const COLORS = ['#8b7cf6', '#3ecf8e', '#f06a6a', '#f5b942', '#4cc3f0', '#f783ac', '#b8d45a', '#c9c9d6'];
  const SHOWN = 5;
  const css = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

  /** Courbes par thème ; la légende masque / affiche une courbe. box doit être dans la page avant le dessin. */
  function themes(list) {
    if (!list.length) return { node: ui.empty('Pas encore de thème', 'Il faut au moins deux chaînes sur un même sujet.') };
    const box = h('div', { class: 'macro-chart yt-chart' });
    const visible = new Set(list.slice(0, SHOWN).map((t) => t.name));
    const series = new Map();
    const legend = h('div', { class: 'chips' }, list.map((t, i) => {
      const dot = h('span', { class: 'yt-dot', style: { background: COLORS[i % COLORS.length] } });
      const button = h('button', { class: 'pchip', type: 'button', 'aria-pressed': String(visible.has(t.name)), title: t.tags.join(', ') }, dot, t.name);
      button.addEventListener('click', () => {
        const on = button.getAttribute('aria-pressed') !== 'true';
        button.setAttribute('aria-pressed', String(on));
        if (on) visible.add(t.name); else visible.delete(t.name);
        if (series.has(t.name)) series.get(t.name).applyOptions({ visible: on });
      });
      return button;
    }));
    const paint = () => {
      if (!LW) return;
      const line = css('--line');
      const chart = LW.createChart(box, { autoSize: true, layout: { background: { type: 'solid', color: 'transparent' }, textColor: css('--muted'), fontSize: 11 },
        grid: { vertLines: { color: line }, horzLines: { color: line } }, rightPriceScale: { borderColor: line }, timeScale: { borderColor: line, fixLeftEdge: true, fixRightEdge: true },
        handleScroll: { mouseWheel: false, vertTouchDrag: false }, handleScale: { mouseWheel: false }, localization: { locale: 'fr-FR', priceFormatter: (v) => F.num(v, 0) } });
      list.forEach((t, i) => {
        const s = chart.addLineSeries({ color: COLORS[i % COLORS.length], lineWidth: 2, visible: visible.has(t.name), priceLineVisible: false, lastValueVisible: false });
        s.setData(t.points.map((p) => ({ time: p.day, value: p.value })));
        series.set(t.name, s);
      });
      chart.timeScale().fitContent();
    };
    return { node: h('div', { class: 'yt' }, legend, box, h('div', { class: 'muted small' }, 'Nombre de chaînes ayant abordé le thème sur les 7 jours précédents.')), paint };
  }

  /** Cours BTC en haut, score des avis en bas (-1 à +1), même axe de dates. box doit être dans la page avant le dessin. */
  function versus(btc) {
    if (btc.price.length < 2) return { node: ui.empty('Cours indisponible', 'La source ne répond pas.') };
    const box = h('div', { class: 'macro-chart yt-versus' });
    let horizon = 'COURT_TERME', score = null;
    const points = () => (btc.scores[horizon] || []).map((p) => ({ time: p.day, value: p.value }));
    const pick = ui.segmented(HORIZONS, horizon, (v) => { horizon = v; if (score) score.setData(points()); }, 'Horizon');
    const paint = () => {
      if (!LW) return;
      const line = css('--line');
      const chart = LW.createChart(box, { autoSize: true, layout: { background: { type: 'solid', color: 'transparent' }, textColor: css('--muted'), fontSize: 11 },
        grid: { vertLines: { color: line }, horzLines: { color: line } }, rightPriceScale: { borderColor: line, scaleMargins: { top: 0.05, bottom: 0.42 } },
        leftPriceScale: { visible: true, borderColor: line, scaleMargins: { top: 0.65, bottom: 0.03 } }, timeScale: { borderColor: line, fixLeftEdge: true, fixRightEdge: true },
        handleScroll: { mouseWheel: false, vertTouchDrag: false }, handleScale: { mouseWheel: false }, localization: { locale: 'fr-FR' } });
      chart.addLineSeries({ color: css('--accent'), lineWidth: 2, title: 'BTC', priceFormat: { type: 'custom', minMove: 1, formatter: (v) => F.num(v, 0) } })
        .setData(btc.price.map((p) => ({ time: p.day, value: p.value })));
      score = chart.addBaselineSeries({ priceScaleId: 'left', baseValue: { type: 'price', price: 0 }, lineWidth: 2, priceLineVisible: false,
        topLineColor: css('--up'), bottomLineColor: css('--down'), autoscaleInfoProvider: () => ({ priceRange: { minValue: -1, maxValue: 1 } }),
        priceFormat: { type: 'custom', minMove: 0.01, formatter: (v) => (Math.abs(v) > 1.001 ? '' : F.num(v, 2)) } });
      score.setData(points());
      chart.timeScale().fitContent();
    };
    return { node: h('div', { class: 'yt' }, pick, box, h('div', { class: 'muted small' },
      'Score : avis BTC des chaînes sur 14 jours, de -1 (tous baissiers) à +1 (tous haussiers). Peu de chaînes : une tendance, pas une preuve.')), paint };
  }

  const monday = (day) => {
    const d = new Date(day + 'T00:00:00Z');
    d.setUTCDate(d.getUTCDate() - (d.getUTCDay() + 6) % 7);
    return d.toISOString().slice(0, 10);
  };

  /** Chaînes en lignes, semaines en colonnes : dernier avis de la semaine pour l'actif et l'horizon choisis. */
  function frieze(opinions) {
    if (!opinions.length) return ui.empty('Aucun avis', 'Rien sur la période.');
    const count = {};
    opinions.forEach((o) => { count[o.symbol] = (count[o.symbol] || 0) + 1; });
    const symbols = Object.keys(count).sort((a, b) => count[b] - count[a]).slice(0, 5);
    let symbol = symbols[0], horizon = 'COURT_TERME';
    const table = h('div', { class: 'yt-scroll' });
    const paint = () => {
      const rows = opinions.filter((o) => o.symbol === symbol && o.horizon === horizon);
      if (!rows.length) return TIO.mount(table, ui.empty('Aucun avis', 'Aucun avis ' + symbol + ' à cet horizon.'));
      // semaines continues : un trou dans la frise est un silence, pas une colonne absente
      const sorted = rows.map((o) => monday(o.day)).sort();
      const weeks = [];
      for (let t = Date.parse(sorted[0]); t <= Date.parse(sorted[sorted.length - 1]); t += 7 * 86400000) weeks.push(new Date(t).toISOString().slice(0, 10));
      const channels = [...new Set(rows.map((o) => o.channel))].sort();
      const last = new Map(rows.map((o) => [o.channel + '|' + monday(o.day), o.sentiment]));
      TIO.mount(table, h('table', { class: 'yt-frieze small' },
        h('thead', null, h('tr', null, h('th', null, ''), weeks.map((w) => h('th', { class: 'muted' }, w.slice(8) + '/' + w.slice(5, 7))))),
        h('tbody', null, channels.map((c) => h('tr', null, h('th', null, c), weeks.map((w) => {
          const s = last.get(c + '|' + w);
          return h('td', null, s ? ui.chip(SENTIMENT[s][0], SENTIMENT[s][1]) : '');
        }))))));
    };
    paint();
    return h('div', { class: 'yt' }, h('div', { class: 'row' },
      ui.segmented(symbols.map((s) => ({ value: s, label: s })), symbol, (v) => { symbol = v; paint(); }, 'Actif'),
      ui.segmented(HORIZONS, horizon, (v) => { horizon = v; paint(); }, 'Horizon')), table);
  }

  function journal(entries) {
    if (!entries.length) return ui.empty('Aucun résumé', 'Le premier sera rédigé après la prochaine extraction.');
    return h('div', null, entries.map((e, i) => h('details', { class: 'yt-video', open: i === 0 ? '' : null },
      h('summary', null, F.dateTime(e.createdAt) + ' · ' + e.videos + ' vidéos'),
      h('div', null, e.summary),
      e.disagreements.length ? h('ul', null, e.disagreements.map((d) => h('li', null, d))) : null)));
  }

  TIO.start(function (root) {
    let days = '92';
    const body = h('div', { class: 'yt' });
    const card = (title, content) => h('section', { class: 'card', 'aria-label': title }, h('strong', null, title), content);
    const load = () => ui.load(body, () => TIO.get('/api/macro/video-history?days=' + days), (data) => {
      const curves = themes(data.themes);
      if (curves.paint) requestAnimationFrame(curves.paint);
      const price = versus(data.btc);
      if (price.paint) requestAnimationFrame(price.paint);
      return h('div', { class: 'yt' }, card('Intérêt par thème', curves.node), card('Avis face au cours BTC', price.node), card('Avis par chaîne et par semaine', frieze(data.opinions)),
        card('Journal des résumés', journal(data.journal)));
    });
    TIO.mount(root, ui.pageHeader('Suivi YouTube'), ui.demoBanner(),
      h('div', { class: 'row row--between' }, h('a', { href: '/app/macro' }, '← Macro'), ui.periods(PERIODS, days, (v) => { days = v; load(); })), body);
    load();
  });
})(window);
