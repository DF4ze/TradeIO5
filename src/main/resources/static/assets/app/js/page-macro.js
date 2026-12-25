/* Page Macro (1er jet) : valeurs du moment, historique d'un an (1 / 3 / 12 mois, une seule tuile de graphiques TradingView redimensionnables) et agenda. Lecture seule, aucun effet sur les ordres. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt, M = TIO.macro, LW = g.LightweightCharts;
  const { SENTIMENT, HORIZON, ARROW, synthesis, liquidityView } = M;
  const PERIODS = [{ value: '31', label: '1 M' }, { value: '92', label: '3 M' }, { value: '366', label: '1 A' }];

  const css = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  const HEIGHT = { min: 44, max: 800, mobile: 130, fitMax: 220, step: 20, axis: 26 };
  const PAGE_CHROME = 115, ROW_CHROME = 28; // px hors tracés : en-tête de tuile et dates ; titre et poignée de chaque ligne
  /** Sur PC, hauteur qui fait tenir tous les graphiques dans la fenêtre ; une hauteur réglée à la main est gardée. */
  function readHeight(code, count) {
    let saved = 0;
    try { saved = Number(g.localStorage.getItem('tio.macro.row.' + code)); } catch (e) { /* préférence facultative */ }
    if (saved) return saved;
    if (!g.matchMedia('(min-width: 900px)').matches) return HEIGHT.mobile;
    return Math.min(HEIGHT.fitMax, Math.max(HEIGHT.min, Math.floor((g.innerHeight - PAGE_CHROME) / count) - ROW_CHROME));
  }
  const saveHeight = (code, px) => { try { g.localStorage.setItem('tio.macro.row.' + code, String(px)); } catch (e) { /* préférence facultative */ } };

  /** Poignée sous un graphique : glisser (ou flèches haut / bas) change la hauteur du graphique du dessus. extra : place des dates. */
  function splitter(box, code, label, extra) {
    const handle = h('div', { class: 'macro-split', role: 'separator', 'aria-orientation': 'horizontal', 'aria-label': 'Hauteur du graphique ' + label, tabindex: '0' });
    const resize = (px) => { box.style.height = Math.round(Math.min(HEIGHT.max, Math.max(HEIGHT.min, px))) + extra + 'px'; };
    const current = () => box.clientHeight - extra;
    let start = null;
    const stop = () => { if (start) { start = null; saveHeight(code, current()); } };
    handle.addEventListener('pointerdown', (e) => { start = { y: e.clientY, height: current() }; handle.setPointerCapture(e.pointerId); e.preventDefault(); });
    handle.addEventListener('pointermove', (e) => { if (start) resize(start.height + e.clientY - start.y); });
    handle.addEventListener('pointerup', stop);
    handle.addEventListener('pointercancel', stop);
    handle.addEventListener('keydown', (e) => {
      if (e.key !== 'ArrowUp' && e.key !== 'ArrowDown') return;
      e.preventDefault();
      resize(current() + (e.key === 'ArrowDown' ? HEIGHT.step : -HEIGHT.step));
      saveHeight(code, current());
    });
    return handle;
  }

  /** data : tous les jours de l'axe commun (sans valeur les jours où la série ne cote pas) ; dates affichées sur le dernier seulement. */
  function draw(box, data, format, last, code) {
    const line = css('--line'), accent = css('--accent');
    const chart = LW.createChart(box, {
      autoSize: true,
      // le logo TradingView (attribution de la licence) est gardé sur le graphique du bas
      layout: { background: { type: 'solid', color: 'transparent' }, textColor: css('--muted'), fontFamily: 'Manrope, system-ui, sans-serif', fontSize: 11, attributionLogo: last },
      grid: { vertLines: { color: line }, horzLines: { color: line } },
      // même largeur d'échelle partout : les dates des graphiques restent alignées
      rightPriceScale: { borderColor: line, minimumWidth: 88, scaleMargins: { top: 0.1, bottom: 0.1 } },
      timeScale: { borderColor: line, fixLeftEdge: true, fixRightEdge: true, visible: last },
      // la molette et le glissement vertical au doigt restent au défilement de la page
      handleScroll: { mouseWheel: false, vertTouchDrag: false }, handleScale: { mouseWheel: false },
      localization: { locale: 'fr-FR', priceFormatter: format },
    });
    // le funding se lit à la 4e décimale
    const area = chart.addAreaSeries({ lineColor: accent, topColor: 'transparent', bottomColor: 'transparent', lineWidth: 2,
      priceFormat: { type: 'custom', formatter: format, minMove: code === 'FUNDING_RATE' ? 0.0001 : 0.01 } });
    area.setData(data);
    // seuil d'équilibre entre acheteurs et vendeurs
    const balance = { FUNDING_RATE: 0, LONG_SHORT_RATIO: 1 }[code];
    if (balance != null) area.createPriceLine({ price: balance, color: css('--muted'), lineWidth: 1, lineStyle: 2, axisLabelVisible: false });
    ui.autoScaleButton(chart, box);
    requestAnimationFrame(() => requestAnimationFrame(() => chart.timeScale().fitContent()));
    return chart;
  }

  /** Zoom ou déplacement d'un graphique => même plage sur les autres. */
  function syncRanges(charts) {
    let busy = false;
    charts.forEach((source) => source.timeScale().subscribeVisibleLogicalRangeChange((range) => {
      if (busy || !range) return;
      busy = true;
      charts.forEach((other) => { if (other !== source) other.timeScale().setVisibleLogicalRange(range); });
      busy = false;
    }));
  }

  /** Une ligne de la tuile (titre, dernier mouvement, graphique, poignée) ; renvoie { node, chart }. */
  function seriesRow(series, byDay, axis, count, isLast) {
    const [short, format, tip] = M.META[series.code];
    // la série est la capitalisation elle-même, pas l'écart à 7 jours affiché « En ce moment »
    const label = series.code === 'STABLECOIN_MARKET_CAP' ? 'Stablecoins (capitalisation)' : short;
    const info = ui.info();
    const values = axis.filter((d) => byDay.has(d)).map((d) => byDay.get(d));
    const head = h('div', { class: 'macro-head' }, h('span', { class: 'macro-name', tabindex: '0' }, label, info));
    let box = null, handle = null;
    if (!LW || values.length < 2) head.appendChild(h('span', { class: 'muted small' }, series.code === 'STABLECOIN_MARKET_CAP' ? 'Historique en cours de construction (un relevé par jour)' : 'Historique indisponible'));
    else {
      const first = values[0], last = values[values.length - 1];
      // un taux ou un indice 0-100 s'exprime en écart de points, pas en pourcentage de lui-même
      const digits = { REAL_YIELD: 2, FEAR_GREED: 0, FUNDING_RATE: 4, LONG_SHORT_RATIO: 2 }[series.code];
      const change = digits != null ? (last >= first ? '+' : '') + F.num(last - first, digits) + ' pt' : F.signedPct((last / first - 1) * 100);
      head.appendChild(h('span', { class: 'num' }, format(last)));
      head.appendChild(h('span', { class: 'muted small num' }, change));
      box = h('div', { class: 'macro-chart' });
      const extra = isLast ? HEIGHT.axis : 0;
      box.style.height = readHeight(series.code, count) + extra + 'px';
      handle = splitter(box, series.code, label, extra);
    }
    const node = h('div', { class: 'macro-row' }, head, box, handle);
    const [up, down] = M.IMPACT[series.code];
    info.set([tip, '▲ En hausse : ' + up, '▼ En baisse : ' + down,
      series.code === 'DXY' ? 'Courbe : indice DXY publié (Yahoo) ; la valeur du moment est recalculée depuis le marché des devises.' : null]);
    const data = axis.map((d) => (byDay.has(d) ? { time: d, value: byDay.get(d) } : { time: d }));
    return { node, chart: box ? () => draw(box, data, format, isLast, series.code) : null };
  }

  function digestView(d) {
    if (!d.summary) return null;
    return h('div', { class: 'stack' }, h('div', null, d.summary),
      bullets('Désaccords', d.disagreements),
      h('div', { class: 'muted small' }, 'Résumé rédigé le ' + F.dateTime(d.createdAt) + ' sur ' + d.videos + ' vidéos.'));
  }
  function details(list) {
    return h('details', null, h('summary', null, 'Détail par vidéo (' + list.length + ')'), videoList(list));
  }
  function bullets(title, lines) {
    return lines.length ? h('div', null, h('strong', null, title), h('ul', null, lines.map((l) => h('li', null, l)))) : null;
  }
  const STATUS = { PENDING: ['en attente', 'warn'], ERROR: ['erreur', 'down'], IRRELEVANT: ['sans avis', 'plain'] };
  /** En-tête sur une ligne, puis résumé, niveaux et scénarios côte à côte (empilés sur mobile) ; sans avis : résumé replié. */
  function videoList(videos) {
    if (!videos.length) return ui.empty('Aucune vidéo récente', 'Aucune vidéo ingérée sur les 14 derniers jours.');
    return h('div', null, videos.map((v) => {
      const state = STATUS[v.status];
      const columns = [v.summary ? h('div', null, v.summary) : null,
        bullets('Niveaux clés', v.keyLevels.map((l) => l.symbol + ' ' + l.level + ' : ' + l.label)),
        bullets('Scénarios', v.scenarios)];
      const topics = v.topics.length ? h('span', { class: 'muted small' }, 'Sujets : ' + v.topics.join(', ')) : null;
      let body = null;
      if (v.claims.length) body = h('div', { class: 'yt-body small' }, columns);
      else if (v.summary) body = h('details', { class: 'small' }, h('summary', null, 'Résumé'), h('div', { class: 'yt-body' }, columns));
      return h('div', { class: 'yt-video' },
        h('div', { class: 'yt-head' },
          h('a', { href: v.url, target: '_blank', rel: 'noopener noreferrer' }, v.title),
          h('span', { class: 'muted small' }, v.channel + ' · ' + F.dateTime(v.publishedAt)),
          topics,
          h('div', { class: 'chips' }, state ? ui.chip(state[0] + (v.error ? ' : ' + v.error : ''), state[1]) : null,
            v.claims.map((c) => ui.chip(c.symbol + ' ' + ARROW[c.sentiment] + ' ' + HORIZON[c.horizon], SENTIMENT[c.sentiment][1])))),
        body);
    }));
  }

  /** Cours et plus gros murs relevés jour par jour ; box doit être dans la page avant l'appel du dessin. */
  function wallsHistory(data) {
    if (!LW || data.price.length < 2) return { node: h('div', { class: 'muted small' }, 'Évolution des murs : historique en cours de construction (' + data.price.length + ' jour relevé, 2 minimum).') };
    const box = h('div', { class: 'macro-chart liq-history' });
    // murs à plus de 1 % du cours (relevés côté serveur)
    const lines = [[data.ask, '--down', 'Mur de vente'], [data.price, '--accent', 'Cours'], [data.bid, '--up', 'Mur d\'achat']];
    const paint = () => {
      const line = css('--line');
      const chart = LW.createChart(box, { autoSize: true, layout: { background: { type: 'solid', color: 'transparent' }, textColor: css('--muted'), fontSize: 11 },
        grid: { vertLines: { color: line }, horzLines: { color: line } }, rightPriceScale: { borderColor: line }, timeScale: { borderColor: line, fixLeftEdge: true, fixRightEdge: true },
        handleScroll: { mouseWheel: false, vertTouchDrag: false }, handleScale: { mouseWheel: false }, localization: { locale: 'fr-FR', priceFormatter: (v) => F.num(v, 0) } });
      lines.forEach(([points, color, title]) => chart.addLineSeries({ color: css(color), lineWidth: 2, title }).setData(points.map((p) => ({ time: p.day, value: p.value }))));
      ui.autoScaleButton(chart, box);
      chart.timeScale().fitContent();
    };
    return { node: box, paint };
  }

  /** Noms des courbes dans l'échelle de droite, à droite de la valeur : hors du tracé, ils ne masquent pas la fin des courbes. */
  function axisNames(chart, box, series) {
    const OFFSET = 40, GAP = 18; // px : largeur de la valeur ; écart mini entre deux noms (la lib écarte aussi les valeurs)
    const tags = series.map((s) => h('span', { class: 'axis-name', style: 'background:' + s.line.options().color }, s.title));
    tags.forEach((tag) => box.appendChild(tag));
    const place = () => g.requestAnimationFrame(() => {
      if (!box.isConnected) return;
      const range = chart.timeScale().getVisibleLogicalRange();
      const left = box.clientWidth - chart.priceScale('right').width() + OFFSET;
      const shown = series.map((s, i) => {
        const bar = range && s.line.dataByIndex(Math.floor(range.to), LW.MismatchDirection.NearestLeft);
        const y = bar ? s.line.priceToCoordinate(bar.value) : null;
        tags[i].hidden = y == null;
        return { tag: tags[i], y };
      }).filter((t) => t.y != null).sort((a, b) => a.y - b.y);
      for (let i = 1; i < shown.length; i++) {
        const overlap = GAP - (shown[i].y - shown[i - 1].y);
        if (overlap > 0) { shown[i - 1].y -= overlap / 2; shown[i].y += overlap / 2; }
      }
      shown.forEach((t) => { t.tag.style.left = left + 'px'; t.tag.style.top = t.y + 'px'; });
    });
    chart.timeScale().subscribeVisibleLogicalRangeChange(place);
    chart.timeScale().subscribeSizeChange(place);
    ['pointermove', 'pointerup', 'wheel', 'dblclick', 'touchend', 'click'].forEach((t) => box.addEventListener(t, place, { passive: true }));
    place();
  }

  /** Jauges Macro (rejouée sur un an) et Crypto (relevée chaque soir) ; box doit être dans la page avant le dessin. */
  function gaugesHistory(macro, reports) {
    const crypto = reports.filter((r) => TIO.isNum(r.cryptoScore)).map((r) => ({ day: r.day, value: r.cryptoScore }));
    if (!LW || macro.length < 2) return { node: null };
    const box = h('div', { class: 'macro-chart liq-history' });
    const paint = () => {
      const line = css('--line');
      const chart = LW.createChart(box, { autoSize: true, layout: { background: { type: 'solid', color: 'transparent' }, textColor: css('--muted'), fontSize: 11 },
        grid: { vertLines: { color: line }, horzLines: { color: line } }, rightPriceScale: { borderColor: line, minimumWidth: 88 }, timeScale: { borderColor: line, fixLeftEdge: true, fixRightEdge: true },
        handleScroll: { mouseWheel: false, vertTouchDrag: false }, handleScale: { mouseWheel: false }, localization: { locale: 'fr-FR', priceFormatter: (v) => F.num(v, 2) } });
      const series = [[macro, '--accent', 'Macro'], [crypto, '--up', 'Crypto']].map(([points, color, title]) => {
        const added = chart.addLineSeries({ color: css(color), lineWidth: 2, pointMarkersVisible: points.length < 2 });
        added.setData(points.map((p) => ({ time: p.day, value: p.value })));
        return { line: added, title };
      });
      ui.autoScaleButton(chart, box);
      chart.timeScale().fitContent();
      axisNames(chart, box, series);
    };
    return { node: h('div', null, h('strong', null, 'Jauges Macro et Crypto (-1 à +1)'), box), paint };
  }

  /** Note archivée jour par jour, puis les rapports, du plus récent au plus ancien. */
  function reportsView(list) {
    if (!list.length) return { node: h('div', { class: 'muted small' }, 'Aucun rapport encore : le premier sera rédigé ce soir.') };
    const scored = list.filter((r) => TIO.isNum(r.score));
    const box = LW && scored.length > 1 ? h('div', { class: 'macro-chart liq-history' }) : null;
    const paint = box && (() => draw(box, scored.map((r) => ({ time: r.day, value: r.score })), (v) => F.num(v, 2), true, 'SCORE'));
    const rows = list.slice().reverse().slice(0, 60).map((r) => h('details', null,
      h('summary', null, h('span', { class: 'num' }, F.day(r.day)), ' · ', (SENTIMENT[r.sentiment] || ['—'])[0],
        r.headline ? ' · ' + r.headline : ''),
      h('div', { class: 'stack small' }, r.report ? h('div', null, r.report) : h('div', { class: 'muted' }, 'Texte non rédigé ce jour-là.'),
        bullets('Ce qui a changé', r.changes),
        h('div', { class: 'muted' }, 'Note ' + (TIO.isNum(r.score) ? F.num(r.score, 2) : '—') + (TIO.isNum(r.macroScore) ? ' · Macro ' + F.num(r.macroScore, 2) : '') + (TIO.isNum(r.cryptoScore) ? ' · Crypto ' + F.num(r.cryptoScore, 2) : '') + (TIO.isNum(r.price) ? ' · BTC ' + F.num(r.price, 0) + ' $' : '')))));
    const title = box ? h('strong', null, 'Note de marché quotidienne (-1 à +1)') : null;
    return { node: h('div', { class: 'stack' }, title ? h('div', null, title, box) : null, rows), paint };
  }

  function insightCards() {
    const info = ui.info();
    const reports = ui.widget('Rapports journaliers', () => Promise.all([TIO.get('/api/macro/reports'), TIO.get('/api/macro/scores/macro')]), ([list, macro]) => {
      const views = [gaugesHistory(macro, list), reportsView(list)];
      views.forEach((view) => view.paint && requestAnimationFrame(view.paint));
      return h('div', { class: 'stack' }, views.map((view) => view.node));
    });
    const weather = ui.widget('Météo du marché (BTC)', () => TIO.get('/api/macro/insight'), (d) => {
      info.set(M.INSIGHT_TIP);
      const write = d.admin ? h('button', { class: 'btn', type: 'button', onclick: async (e) => {
        e.target.disabled = true; e.target.textContent = 'Rédaction…';
        try { await TIO.post('/api/admin/macro/report'); reports.reload(); e.target.textContent = 'Rapport du jour rédigé'; }
        catch (err) { e.target.textContent = 'Échec : réessayer'; e.target.disabled = false; }
      } }, 'Rédiger le rapport du jour') : null;
      return [M.mood(d.assessment), M.gauges(d.assessment), M.brief(d.brief, true), M.blocks(d.assessment),
        h('div', null, h('strong', null, 'Points à surveiller'), M.watchList(d.assessment.watch.map((w) => w.text))), write];
    }, { info });
    return [weather, reports];
  }

  TIO.start(function (root) {
    let days = '92', history = null;
    const nowInfo = ui.info();
    const now = ui.widget('En ce moment', () => TIO.getOnce('/api/macro'), (m) => {
      nowInfo.set(M.tips(m.indicators).concat(['Flèche : variation depuis la valeur précédente. ' + M.NOTICE]));
      return M.stats(m.indicators);
    }, { info: nowInfo });
    const agenda = ui.widget('Agenda (7 jours, fort impact)', () => TIO.getOnce('/api/macro'), (m) => M.events(m.events));
    const videoInfo = ui.info();
    const videos = ui.widget('YouTube (14 jours)', () => Promise.all([TIO.get('/api/macro/views'), TIO.get('/api/macro/videos'), TIO.get('/api/macro/summary')]), ([views, list, digest]) => {
      videoInfo.set(['Avis extraits automatiquement des vidéos suivies : ils peuvent se tromper et ne sont pas un conseil.', 'Synthèse : par actif et horizon (CT court, MT moyen, LT long terme), les avis récents pèsent plus ; entre parenthèses, le nombre de chaînes (une voix par chaîne, son avis le plus récent).']);
      const more = h('a', { class: 'small', href: '/app/macro/videos' }, 'Suivi dans le temps →');
      return views.length ? h('div', { class: 'yt' }, digestView(digest), synthesis(views), more, details(list)) : h('div', { class: 'yt' }, more, videoList(list));
    }, { info: videoInfo });
    const liqInfo = ui.info();
    const liquidity = ui.widget('Zones de liquidité BTC', () => TIO.get('/api/macro/liquidity'), (data) => {
      liqInfo.set(['Ordres en attente sur le carnet Binance BTC/USDC, cumulés par tranche de prix (± 10 % du cours). Photo du moment : un mur peut être retiré à tout instant.',
        '▲ Mur au-dessus du cours (vente) : résistance ; s\'il est absorbé, le mouvement peut accélérer.',
        '▼ Mur sous le cours (achat) : support ; s\'il cède, la baisse peut accélérer.']);
      return liquidityView(data);
    }, { info: liqInfo });
    const wallsBox = h('div');
    ui.load(wallsBox, () => TIO.get('/api/macro/liquidity/history'), (data) => {
      const view = wallsHistory(data);
      if (view.paint) requestAnimationFrame(view.paint);
      return view.node;
    });
    liquidity.appendChild(wallsBox);
    const rows = h('div');
    let charts = [];
    const box = h('div');
    const paint = () => {
      charts.forEach((c) => c.remove());
      const from = new Date(Date.now() - Number(days) * 86400000).toISOString().slice(0, 10);
      const maps = history.series.map((s) => new Map(s.points.filter((p) => p.day >= from).map((p) => [p.day, p.value])));
      // la bibliothèque exige des jours uniques et croissants
      const axis = [...new Set(maps.flatMap((m) => [...m.keys()]))].sort();
      const lastShown = maps.reduce((last, m, i) => (m.size > 1 ? i : last), -1);
      const built = history.series.map((s, i) => seriesRow(s, maps[i], axis, history.series.length, i === lastShown));
      TIO.mount(rows, built.map((r) => r.node));
      charts = built.filter((r) => r.chart).map((r) => r.chart());
      syncRanges(charts);
    };
    const board = h('section', { class: 'card', 'aria-label': 'Historique' },
      h('div', { class: 'row row--between' }, h('strong', null, 'Historique'), ui.periods(PERIODS, days, (v) => { days = v; if (history) paint(); })), rows);
    ui.load(box, () => TIO.get('/api/macro/history'), (data) => { history = data; paint(); return board; });
    const fred = h('p', { class: 'note', lang: 'en' }, 'This product uses the FRED® API but is not endorsed or certified by the Federal Reserve Bank of St. Louis. ',
      h('a', { href: 'https://fred.stlouisfed.org/docs/api/terms_of_use.html', target: '_blank', rel: 'noopener noreferrer' }, 'FRED® API Terms of Use'));
    TIO.mount(root, ui.pageHeader('Macro'), ui.demoBanner(), insightCards(), now, agenda, videos, box, liquidity, fred);
  });
})(window);
