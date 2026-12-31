/* Espace Expert : graphique de simulation (Lightweight Charts v4), dérivé du gabarit de rejeu Java (tools/rainbow-replay/replay-template.html).
   Alimenté par un ChartDto (d, trend, active, cols, wallet, sets) : prix + bornes ATR / ATH, marqueurs, phases UP / DOWN, zones inactives grisées,
   puis panneaux taille du bag, PnL, exposition (graphiques empilés, échelles de temps synchronisées). Couleurs lues dans la charte (variables CSS). */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, F = TIO.fmt;
  const LW = g.LightweightCharts;
  const ZONES = ['Extrême bas', 'X2', 'X1', 'X0,5', "Pas d'achat", 'Extrême haut'];
  const TRENDS = ['—', 'UP', 'DOWN'];
  const STATES = ['—', 'UP', 'DOWN', 'RANGE'];
  const DEFAULTS = { bands: true, markers: true, phases: true, fixed: true, ath: true, bagQty: true, reserve: true, pru: true, sim: true, athMoon: false, panels: { bag: true, pnl: true, expo: true, wallet: true, dd: true, macro: true, epi: true, score: true, sub: true, raw: true, sma: true }, ols: true };

  const PROFILE_LABELS = { PRUDENT: 'Prudent', BALANCED: 'Équilibré', DYNAMIC: 'Dynamique', FULL: 'Full' };
  const SIDE_MIN = 72; // largeur minimale commune des échelles de prix (px)
  const css = (n) => getComputedStyle(document.documentElement).getPropertyValue(n).trim();
  function rgba(hex, a) {
    const m = /^#([0-9a-f]{6})$/i.exec(hex.trim());
    if (!m) return hex;
    const n = parseInt(m[1], 16);
    return 'rgba(' + (n >> 16) + ',' + ((n >> 8) & 255) + ',' + (n & 255) + ',' + a + ')';
  }
  function loadOpts(kind) {
    try {
      const raw = g.localStorage.getItem('tio.expert.chart.v2.' + kind);
      if (raw) { const o = JSON.parse(raw); return Object.assign({}, DEFAULTS, o, { panels: Object.assign({}, DEFAULTS.panels, o.panels) }); }
    } catch (e) { /* stockage indisponible : valeurs par défaut */ }
    return Object.assign({}, DEFAULTS, { panels: Object.assign({}, DEFAULTS.panels) });
  }
  function saveOpts(kind, o) { try { g.localStorage.setItem('tio.expert.chart.v2.' + kind, JSON.stringify(o)); } catch (e) { /* ignoré */ } }

  /** Fond : zones inactives grisées (hors régime) puis phases UP / DOWN en teinte légère. */
  class ShadePrimitive {
    constructor(chart, days, trend, active, colors) {
      this.chart = chart; this.days = days; this.trend = trend; this.active = active; this.colors = colors;
      this.opts = { inactive: true, phases: true };
      const self = this;
      this.view = { zOrder: () => 'bottom', renderer: () => ({ draw: (target) => self.draw(target) }) };
    }
    attached() {}
    detached() {}
    updateAllViews() {}
    paneViews() { return [this.view]; }
    draw(target) {
      const ts = this.chart.timeScale();
      const n = this.days.length;
      if (!n) return;
      const key = (i) => (!this.active[i] ? 'off' : this.trend[i] === 1 ? 'up' : this.trend[i] === 2 ? 'down' : 'none');
      target.useMediaCoordinateSpace(({ context: ctx, mediaSize }) => {
        let start = 0;
        for (let i = 1; i <= n; i++) {
          if (i < n && key(i) === key(start)) continue;
          const k = key(start);
          const fill = k === 'off' ? (this.opts.inactive ? this.colors.off : null) : k === 'up' ? (this.opts.phases ? this.colors.up : null) : k === 'down' ? (this.opts.phases ? this.colors.down : null) : null;
          if (fill) {
            const x0 = ts.timeToCoordinate(this.days[start]);
            const x1 = i < n ? ts.timeToCoordinate(this.days[i]) : ts.timeToCoordinate(this.days[n - 1]);
            if (x0 !== null && x1 !== null) {
              ctx.fillStyle = fill;
              ctx.fillRect(Math.min(x0, x1), 0, Math.max(1, Math.abs(x1 - x0) + (i === n ? 4 : 0)), mediaSize.height);
            }
          }
          start = i;
        }
      });
    }
  }

  /** Voile gris sur les jours calculés avec des bougies d'un autre provider (jusqu'au jour {@code until} inclus) : on ne conclut pas dessus. */
  class ForeignPrimitive {
    constructor(chart, days, until, color) {
      this.chart = chart; this.days = days; this.until = until; this.color = color;
      const self = this;
      this.view = { zOrder: () => 'top', renderer: () => ({ draw: (target) => self.draw(target) }) };
    }
    attached() {}
    detached() {}
    updateAllViews() {}
    paneViews() { return [this.view]; }
    draw(target) {
      let last = -1;
      for (let i = 0; i < this.days.length && this.days[i] <= this.until; i++) last = i;
      if (last < 0) return;
      const x1 = this.chart.timeScale().timeToCoordinate(this.days[last]);
      if (x1 === null) return;
      target.useMediaCoordinateSpace(({ context: ctx, mediaSize }) => {
        const half = this.days.length > 1 ? Math.abs(this.chart.timeScale().timeToCoordinate(this.days[Math.min(1, this.days.length - 1)]) - this.chart.timeScale().timeToCoordinate(this.days[0])) / 2 : 2;
        ctx.fillStyle = this.color;
        ctx.fillRect(0, 0, Math.min(mediaSize.width, x1 + (last === this.days.length - 1 ? 4 : half)), mediaSize.height);
      });
    }
  }

  /** Droites OLS de la bougie survolée, dessinées sur le canvas (aucun setData : pas de réentrance ni d'effet sur l'échelle de prix). */
  class OlsPrimitive {
    constructor(chart, series, getState) {
      this.chart = chart; this.series = series; this.getState = getState; this.requestUpdate = null;
      const self = this;
      this.view = { zOrder: () => 'top', renderer: () => ({ draw: (target) => self.draw(target) }) };
    }
    attached(param) { this.requestUpdate = param.requestUpdate; }
    detached() { this.requestUpdate = null; }
    updateAllViews() {}
    paneViews() { return [this.view]; }
    draw(target) {
      const st = this.getState();
      if (!st || !st.lines.length) return;
      const ts = this.chart.timeScale();
      target.useMediaCoordinateSpace(({ context: ctx }) => {
        ctx.lineWidth = 2; ctx.lineCap = 'round';
        st.lines.forEach((l) => {
          const x0 = ts.timeToCoordinate(l.t0), x1 = ts.timeToCoordinate(l.t1), y0 = this.series.priceToCoordinate(l.v0), y1 = this.series.priceToCoordinate(l.v1);
          if (x0 === null || x1 === null || y0 === null || y1 === null) return;
          ctx.strokeStyle = l.color; ctx.beginPath(); ctx.moveTo(x0, y0); ctx.lineTo(x1, y1); ctx.stroke();
        });
      });
    }
  }


  /** Losanges d'armement des trailing-stops (comme le pine) : achat au plus bas de la bougie, vente au plus haut. Dessin canvas (setMarkers n'a pas de losange). */
  class ArmDiamondPrimitive {
    constructor(chart, series, getState) {
      this.chart = chart; this.series = series; this.getState = getState; this.requestUpdate = null;
      const self = this;
      this.view = { zOrder: () => 'top', renderer: () => ({ draw: (target) => self.draw(target) }) };
    }
    attached(param) { this.requestUpdate = param.requestUpdate; }
    detached() { this.requestUpdate = null; }
    updateAllViews() {}
    paneViews() { return [this.view]; }
    draw(target) {
      const st = this.getState();
      if (!st) return;
      const ts = this.chart.timeScale(), c = st.cols, r = 5;
      target.useMediaCoordinateSpace(({ context: ctx }) => {
        ctx.lineWidth = 1; ctx.strokeStyle = 'rgba(15,18,28,0.9)';
        const diamond = (x, y, color) => {
          ctx.fillStyle = color; ctx.beginPath();
          ctx.moveTo(x, y - r); ctx.lineTo(x + r, y); ctx.lineTo(x, y + r); ctx.lineTo(x - r, y); ctx.closePath(); ctx.fill(); ctx.stroke();
        };
        for (let i = 0; i < st.days.length; i++) {
          const buy = c.buyArmNow[i], sell = c.sellArmNow[i];
          if (!buy && !sell) continue;
          const x = ts.timeToCoordinate(st.days[i]);
          if (x === null) continue;
          if (buy) { const y = this.series.priceToCoordinate(c.l[i]); if (y !== null) diamond(x, y, st.colors.buy); }
          if (sell) { const y = this.series.priceToCoordinate(c.h[i]); if (y !== null) diamond(x, y, st.colors.sell); }
        }
      });
    }
  }


  /** Outils de lecture sur le graphique de prix : mesure (Shift+clic, avec totaux achats / ventes de la période) et totaux achats / ventes d'une zone (Ctrl+clic ×2). Dessin canvas pur. */
  class MeasurePrimitive {
    constructor(chart, series, getState) {
      this.chart = chart; this.series = series; this.getState = getState; this.requestUpdate = null;
      const self = this;
      this.view = { zOrder: () => 'top', renderer: () => ({ draw: (target) => self.draw(target) }) };
    }
    attached(param) { this.requestUpdate = param.requestUpdate; }
    detached() { this.requestUpdate = null; }
    updateAllViews() {}
    paneViews() { return [this.view]; }
    draw(target) {
      const st = this.getState();
      if (!st || (!st.measure && !st.zone)) return;
      const ts = this.chart.timeScale();
      target.useMediaCoordinateSpace(({ context: ctx, mediaSize }) => {
        const SEP = '---'; // ligne de séparation fine dans les bulles
        const label = (lines, x, y, color) => {
          ctx.font = '600 11px Manrope, system-ui, sans-serif';
          const hOf = (l) => (l === SEP ? 7 : 16);
          const w = Math.max(...lines.filter((l) => l !== SEP).map((l) => ctx.measureText(l).width)) + 16, hgt = lines.reduce((t, l) => t + hOf(l), 0) + 10;
          const bx = Math.max(4, Math.min(mediaSize.width - w - 4, x)), by = Math.max(4, Math.min(mediaSize.height - hgt - 4, y));
          ctx.fillStyle = 'rgba(15,18,28,0.92)'; ctx.strokeStyle = color; ctx.lineWidth = 1;
          ctx.beginPath(); ctx.roundRect(bx, by, w, hgt, 6); ctx.fill(); ctx.stroke();
          ctx.fillStyle = '#e8ecf6'; ctx.textBaseline = 'middle';
          let cy = by + 5;
          lines.forEach((l) => {
            if (l === SEP) { ctx.strokeStyle = 'rgba(232,236,246,0.22)'; ctx.beginPath(); ctx.moveTo(bx + 8, cy + 3.5); ctx.lineTo(bx + w - 8, cy + 3.5); ctx.stroke(); }
            else ctx.fillText(l, bx + 8, cy + 8);
            cy += hOf(l);
          });
        };
        const z = st.zone;
        if (z) {
          const xa = ts.timeToCoordinate(st.days[z.i0]), xb = ts.timeToCoordinate(st.days[z.i1]);
          if (xa !== null && xb !== null) {
            const x0 = Math.min(xa, xb), w = Math.max(2, Math.abs(xb - xa));
            ctx.fillStyle = st.colors.zone; ctx.fillRect(x0, 0, w, mediaSize.height);
            ctx.strokeStyle = st.colors.zoneLine; ctx.lineWidth = 1; ctx.setLineDash([4, 3]);
            ctx.strokeRect(x0 + 0.5, 0.5, w, mediaSize.height - 1); ctx.setLineDash([]);
            label(z.lines, x0 + w + 8, 8, st.colors.zoneLine);
          }
        }
        const m = st.measure;
        if (m) {
          const xa = ts.timeToCoordinate(st.days[m.i0]), xb = ts.timeToCoordinate(st.days[m.i1]), ya = this.series.priceToCoordinate(m.p0), yb = this.series.priceToCoordinate(m.p1);
          if (xa !== null && xb !== null && ya !== null && yb !== null) {
            const col = m.p1 >= m.p0 ? st.colors.up : st.colors.down;
            ctx.fillStyle = col.fill; ctx.fillRect(Math.min(xa, xb), Math.min(ya, yb), Math.abs(xb - xa), Math.abs(yb - ya));
            ctx.strokeStyle = col.line; ctx.lineWidth = 1; ctx.strokeRect(Math.min(xa, xb) + 0.5, Math.min(ya, yb) + 0.5, Math.abs(xb - xa), Math.abs(yb - ya));
            ctx.beginPath(); ctx.moveTo(xa, ya); ctx.lineTo(xb, yb); ctx.stroke();
            label(m.lines, Math.max(xa, xb) + 8, Math.min(ya, yb), col.line);
          }
        }
      });
    }
  }

  /**
   * Monte le graphique dans `container`. opts : { kind } (clé de mémorisation des options d'affichage), { summary } (nœud facultatif entre graphiques et détail du jour).
   * Mode réel (fiche actif) : { dayTip(jour, état) } infobulle au survol, { detail(jour, état) }, { extraMarkers(état) }, { legend(état, pastille, couleurs) } ; état = interrupteurs (sim, markers…).
   * Retourne { update(chartDto), destroy() }.
   */
  TIO.expertChart = function (container, opts) {
    const kind = (opts && opts.kind) || 'rainbow';
    if (!LW) { TIO.mount(container, TIO.ui.error(new Error('Bibliothèque de graphique indisponible'))); return null; }
    const state = loadOpts(kind);
    const real = opts && opts.dayTip ? opts : null;
    const C = { text: css('--text'), muted: css('--muted'), line: css('--line'), up: css('--up'), down: css('--down'), warn: css('--warn'), sim: css('--sim'), accent: css('--accent'),
      s0: css('--s0'), s1: css('--s1'), s3: css('--s3'), s4: css('--s4') };
    const legend = h('div', { class: 'row small muted xc-legend' });
    const panelsBox = h('div', { class: 'xc-panels' });
    const detail = h('div', { class: 'xc-detail' });
    const credit = h('div', { class: 'small muted xc-credit' }, 'Graphiques : ', h('a', { href: 'https://www.tradingview.com/', target: '_blank', rel: 'noopener' }, 'TradingView Lightweight Charts™'));
    // opts.summary : bloc de résultats globaux, placé sous les graphiques et avant le détail du jour
    TIO.mount(container, legend, panelsBox, (opts && opts.summary) || null, detail, credit);

    const baseOptions = () => ({
      autoSize: true,
      layout: { attributionLogo: false, background: { type: 'solid', color: 'transparent' }, textColor: C.muted, fontFamily: 'Manrope, system-ui, sans-serif', fontSize: 11 },
      grid: { vertLines: { color: C.line }, horzLines: { color: C.line } },
      // mêmes largeurs d'échelles gauche / droite sur tous les graphiques : les zones de tracé (donc le temps, les zones grises) restent alignées
      leftPriceScale: { visible: true, borderVisible: false, minimumWidth: SIDE_MIN },
      rightPriceScale: { borderColor: C.line, minimumWidth: SIDE_MIN }, timeScale: { borderColor: C.line, timeVisible: false, rightOffset: 2 },
      crosshair: { mode: LW.CrosshairMode.Normal },
    });
    const panels = {};
    function panel(name, title, height) {
      const hkey = 'tio.expert.chart.v2.h.' + kind + '.' + name;
      let saved = null;
      try { saved = Number(g.localStorage.getItem(hkey)); } catch (e) { /* ignoré */ }
      const body = h('div', { class: 'xc-body', style: { height: (saved >= 60 && saved <= 1200 ? saved : height) + 'px' } });
      const grip = h('div', { class: 'xc-resize', role: 'separator', 'aria-orientation': 'horizontal', tabindex: '0', title: 'Glisser pour agrandir / réduire (double-clic : taille par défaut)' }, h('i'));
      const setH = (v) => { body.style.height = Math.max(60, Math.min(1200, Math.round(v))) + 'px'; };
      const persist = () => { try { g.localStorage.setItem(hkey, String(body.offsetHeight)); } catch (e) { /* ignoré */ } };
      grip.addEventListener('pointerdown', (e) => {
        e.preventDefault(); grip.setPointerCapture(e.pointerId); grip.classList.add('xc-resize--drag');
        const y0 = e.clientY, h0 = body.offsetHeight;
        const move = (ev) => setH(h0 + ev.clientY - y0);
        const up = () => { grip.classList.remove('xc-resize--drag'); grip.removeEventListener('pointermove', move); grip.removeEventListener('pointerup', up); grip.removeEventListener('pointercancel', up); persist(); };
        grip.addEventListener('pointermove', move); grip.addEventListener('pointerup', up); grip.addEventListener('pointercancel', up);
      });
      grip.addEventListener('dblclick', () => { setH(height); try { g.localStorage.removeItem(hkey); } catch (e) { /* ignoré */ } });
      grip.addEventListener('keydown', (e) => {
        if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return;
        e.preventDefault(); setH(body.offsetHeight + (e.key === 'ArrowDown' ? 40 : -40)); persist();
      });
      const box = h('section', { class: 'xc-panel', 'aria-label': title }, h('div', { class: 'xc-title small muted' }, title), body, grip);
      panelsBox.appendChild(box);
      if (name === 'price') box.insertBefore(h('div', { class: 'small muted xc-hint' }, 'Shift+clic = mesurer (2 clics) · Ctrl+clic (début) puis Ctrl+clic (fin) = totaux achats / ventes de la zone · clic ou Échap = effacer'), grip);
      const chart = LW.createChart(body, baseOptions());
      if (height >= 60) TIO.ui.autoScaleButton(chart, body); // pas sur les pistes (régimes, épisodes) : échelle fixe
      panels[name] = { name, box, body, chart, series: {} };
      return panels[name];
    }
    /** Piste de régime (comme les 2 barres du bas du pine) : une barre colorée par bougie, sans échelle lisible. */
    function track(name, title) {
      const p = panel(name, title, 22);
      p.box.querySelector('.xc-resize').remove();
      p.chart.applyOptions({ timeScale: { visible: false }, rightPriceScale: { borderVisible: false, minimumWidth: SIDE_MIN }, localization: { priceFormatter: () => '' },
        crosshair: { horzLine: { visible: false, labelVisible: false } } });
      p.series.bar = p.chart.addHistogramSeries({ priceLineVisible: false, lastValueVisible: false, priceFormat: { type: 'volume' },
        autoscaleInfoProvider: () => ({ priceRange: { minValue: 0, maxValue: 1 } }) });
      return p;
    }
    const price = panel('price', 'Cours', 360), score = panel('score', 'Score de régression [−1 ; +1] (seuils ENTER / EXIT)', 130),
      rawT = track('rawT', 'Régime de régression · brut (avant confirmation)'), regT = track('regT', 'Régime de régression · appliqué'),
      smaRawT = track('smaRawT', 'Régime SMA · brut (prix vs SMA ± k × ATR, avant confirmation)'), smaT = track('smaT', 'Régime SMA · appliqué'), compT = track('compT', 'Verdict composé · brut (avant confirmation Bull / Bear)'),
      dirT = panel('dirT', 'Score directionnel Trend [−1 ; +1]', 110), bag = panel('bag', 'Taille du bag : quantité et réserve moon (axe droit) · valeur $ et coût de revient $ (axe gauche) : valeur au-dessus du coût = gain latent', 150),
      pnl = panel('pnl', 'PnL ($ à gauche, % du capital à droite)', 170), expo = panel('expo', 'Exposition ($ à gauche, % du capital à droite)', 160),
      wal = panel('wallet', 'Wallet stratégie vs DCA fixe (USDC)', 200), ddp = panel('dd', 'Drawdown (%) · signalement seul, aucun effet sur les ordres', 140),
      mac = panel('macro', 'Score macro [−1 défavorable ; +1 favorable]', 120),
      epi = track('epi', 'Épisodes (couleur = PnL · survol = détail de la zone)');
    dirT.series.hist = dirT.chart.addHistogramSeries({ priceLineVisible: false, lastValueVisible: false, priceFormat: { type: 'price', precision: 2, minMove: 0.01 },
      autoscaleInfoProvider: () => ({ priceRange: { minValue: -1, maxValue: 1 } }) });
    mac.series.hist = mac.chart.addHistogramSeries({ priceLineVisible: false, lastValueVisible: false, priceFormat: { type: 'price', precision: 2, minMove: 0.01 },
      autoscaleInfoProvider: () => ({ priceRange: { minValue: -1, maxValue: 1 } }) });
    (function scoreInfo() {
      const ttl = score.box.querySelector('.xc-title'), txt = h('span', { class: 'xc-ttext' }, ttl.textContent), inf = TIO.ui.info();
      inf.set([
        'Chaque barre = score de régression du jour : pente des clôtures sur 3 fenêtres (14 / 30 / 60 j), pondérée par la qualité de la droite (r²), moyennée. > 0 : le prix monte de façon cohérente, < 0 : il baisse, ≈ 0 : bruit / plat. Proche de ±1 : pente forte et propre.',
        'ENTER (tirets) : le score doit franchir ce seuil pour passer en UP (vert) ou DOWN (rouge). EXIT (pointillés) : tant que le score ne repasse pas ce seuil, on reste dans la tendance ; en dessous, retour en RANGE (gris).',
        'Deux seuils volontairement différents (hystérésis) : entrée exigeante, sortie tolérante, donc peu d’allers-retours quand le score oscille. Ensuite, le régime brut subit la confirmation (jours consécutifs) puis se combine à la SMA.',
      ]);
      ttl.classList.add('xc-title--row');
      TIO.mount(ttl, [txt, inf]);
    })();
    const line = (p, color, w, style, title, scaleId) => p.chart.addLineSeries(Object.assign({ color, lineWidth: w || 1, lineStyle: style || 0, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false, title: title || '' },
      scaleId ? { priceScaleId: scaleId, priceFormat: { type: 'price', precision: 0, minMove: 1 } } : {}));
    // PnL et Exposition : $ à gauche (courbes), % du capital à droite (jumelles invisibles : mêmes valeurs × 100 / capital, pour que l'échelle de droite suive celle de gauche)
    const pctFmt = { type: 'custom', minMove: 0.1, formatter: (v) => v.toFixed(Math.abs(v) < 10 ? 1 : 0) + ' %' };
    const twin = (p, key) => { p.series[key + 'Pct'] = p.chart.addLineSeries({ color: 'rgba(0,0,0,0)', lineWidth: 1, priceScaleId: 'right', priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false, priceFormat: pctFmt }); };
    const S = price.series;
    S.candle = price.chart.addCandlestickSeries({ upColor: C.up, downColor: C.down, borderVisible: false, wickUpColor: C.up, wickDownColor: C.down, priceLineVisible: false });
    const bandSpec = [['sma', C.muted, 1, 0], ['down2', C.s3, 2, 0], ['down1', rgba(C.s3, 0.65), 1, 0], ['up1', rgba(C.s1, 0.7), 1, 0], ['up2', rgba(C.s0, 0.8), 1, 0], ['up3', C.s0, 2, 0], ['ath', C.warn, 1, 2],
      // jeu non éligible : pointillés légers
      ['offSma', rgba(C.muted, 0.45), 1, 1], ['offDown2', rgba(C.s3, 0.35), 1, 1], ['offDown1', rgba(C.s3, 0.35), 1, 1], ['offUp1', rgba(C.s1, 0.35), 1, 1], ['offUp2', rgba(C.s0, 0.35), 1, 1], ['offUp3', rgba(C.s0, 0.35), 1, 1]];
    bandSpec.forEach(([k, c, w, st]) => { S[k] = line(price, c, w, st); });
    S.pru = line(price, C.text, 2, 2); // prix de revient moyen de la position détenue
    const WIN_COLORS = ['#2a78d6', '#eb6834', '#6250d6'];
    score.series.hist = score.chart.addHistogramSeries({ priceLineVisible: false, lastValueVisible: false, priceFormat: { type: 'price', precision: 2, minMove: 0.01 },
      autoscaleInfoProvider: () => ({ priceRange: { minValue: -scoreRange, maxValue: scoreRange } }) });
    let scoreRange = 1;
    score.series.sub = WIN_COLORS.map((c) => line(score, c, 1, 0));
    let scoreLines = [];
    // Trend seul : SMA et bandes SMA ± k × ATR
    const trendBandSpec = [['tSma', C.muted, 2, 0], ['tUp', rgba(C.up, 0.8), 1, 0], ['tDn', rgba(C.down, 0.8), 1, 0],
      // 2 SMA, jeu non éligible : pointillés légers
      ['tSmaOff', rgba(C.muted, 0.45), 1, 1], ['tUpOff', rgba(C.up, 0.35), 1, 1], ['tDnOff', rgba(C.down, 0.35), 1, 1]];
    trendBandSpec.forEach(([k, c, w, st]) => { S[k] = line(price, c, w, st); });
    bag.chart.applyOptions({ leftPriceScale: { visible: true, borderVisible: true, borderColor: C.line, minimumWidth: SIDE_MIN } });
    bag.series.value = bag.chart.addLineSeries({ priceScaleId: 'left', color: C.up, lineWidth: 1, lineStyle: 0, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false, title: 'valeur $', priceFormat: { type: 'price', precision: 0, minMove: 1 } });
    bag.series.cost = line(bag, C.text, 1, 2, 'coût $', 'left'); // même axe que la valeur : leur croisement ne dépend pas du zoom
    bag.series.pos = line(bag, C.accent, 2, 0, 'bag'); bag.series.reserve = line(bag, C.warn, 1, 2, 'réserve moon');
    pnl.series.realized = line(pnl, C.up, 2, 0, 'réalisé', 'left'); pnl.series.potential = line(pnl, C.sim, 2, 0, 'potentiel', 'left');
    pnl.series.total = line(pnl, C.text, 2, 0, 'total', 'left'); pnl.series.fixed = line(pnl, C.muted, 1, 2, 'DCA fixe', 'left');
    expo.series.asset = line(expo, C.accent, 2, 0, 'en actif', 'left'); expo.series.stable = line(expo, C.up, 2, 0, 'en stable', 'left');
    expo.series.total = line(expo, C.text, 2, 0, 'total', 'left'); expo.series.capital = line(expo, C.muted, 1, 2, 'capital', 'left');
    ['realized', 'potential', 'total', 'fixed'].forEach((k) => twin(pnl, k));
    pnl.series.total.createPriceLine({ price: 0, color: C.muted, lineWidth: 1, lineStyle: 1, axisLabelVisible: false, title: '' }); // repère du 0
    ['asset', 'stable', 'total', 'capital'].forEach((k) => twin(expo, k));
    // Simulateur : wallet stratégie vs DCA fixe et drawdown (séries du wallet entier, ré-échantillonnées sur les jours de l'actif par setWallet)
    wal.series.strategy = line(wal, C.accent, 2, 0, 'Stratégie', 'left'); wal.series.fixed = line(wal, C.muted, 1, 0, 'DCA fixe', 'left');
    ddp.series.base = ddp.chart.addBaselineSeries({ baseValue: { type: 'price', price: -100 }, topLineColor: C.accent, topFillColor1: rgba(C.accent, 0.20), topFillColor2: rgba(C.accent, 0.02),
      bottomLineColor: C.down, bottomFillColor1: rgba(C.down, 0.50), bottomFillColor2: rgba(C.down, 0.15), lineWidth: 2, priceLineVisible: false, lastValueVisible: false, title: 'Stratégie', priceScaleId: 'left' });
    ddp.series.fixed = line(ddp, C.muted, 1, 0, 'DCA fixe', 'left');
    ddp.series.cap = ddp.chart.addLineSeries({ color: C.down, lineWidth: 1, lineStyle: 2, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false, title: 'Plafond', priceScaleId: 'left' });
    const profSel = h('select', { 'aria-label': 'Profil de plafond' }), ddInfo = h('span', { class: 'small muted' });
    let walletX = null, profile = null, profileCb = null;
    // ---- piste d'épisodes (Simulateur) : segments DOM posés sur un graphique-piste synchronisé, vignette au survol
    epi.body.style.height = '30px';
    const epiLayer = h('div', { class: 'xc-epi' }), epiTip = h('div', { class: 'xsim__tip', hidden: true, role: 'tooltip' });
    epi.body.appendChild(epiLayer); epi.box.appendChild(epiTip);
    let epiList = [], epiAsset = null, epiHl = null, hoverCb = null, clickCb = null, rangeCb = null;
    const epiSegs = new Map();

    let foreignPrims = [];
    let data = null, shade = null, panelShades = [], byDay = {}, olsIdx = null, olsState = null;
    const olsPrim = new OlsPrimitive(price.chart, S.candle, () => (data && data.cols.tSma && state.ols ? olsState : null));
    S.candle.attachPrimitive(olsPrim);
    const ARM_COLORS = { buy: '#4dd0e1', sell: C.down };
    const armPrim = new ArmDiamondPrimitive(price.chart, S.candle, () => (data && state.markers && data.cols.buyArmNow && data.cols.sellArmNow ? { days: data.d, cols: data.cols, colors: ARM_COLORS } : null));
    S.candle.attachPrimitive(armPrim);

    // ---- outils de lecture : Shift+clic = mesure (clic de départ, puis clic de fin) ; Ctrl+clic (début) puis Ctrl+clic (fin) = totaux achats / ventes de la zone ; clic simple ou Échap = effacer
    const tools = { measure: null, zone: null };
    const toolPrim = new MeasurePrimitive(price.chart, S.candle, () => (data ? { measure: tools.measure, zone: tools.zone, days: data.d,
      colors: { up: { fill: rgba(C.up, 0.14), line: C.up }, down: { fill: rgba(C.down, 0.14), line: C.down }, zone: rgba(C.accent, 0.12), zoneLine: C.accent } } : null));
    S.candle.attachPrimitive(toolPrim);
    const repaintTools = () => { if (toolPrim.requestUpdate) toolPrim.requestUpdate(); };
    const clearTools = () => { if (tools.measure || tools.zone) { tools.measure = null; tools.zone = null; repaintTools(); } };
    const paneXY = (e) => {
      const r = price.body.getBoundingClientRect(), ts = price.chart.timeScale();
      const x = e.clientX - r.left - price.chart.priceScale('left').width(), y = e.clientY - r.top;
      const lg = ts.coordinateToLogical(x), n = data ? data.d.length : 0;
      return n && lg !== null ? { i: Math.max(0, Math.min(n - 1, Math.round(lg))), p: S.candle.coordinateToPrice(y) } : null;
    };
    const fx = (v, dg) => F.num(v, dg == null ? 0 : dg);
    const signed = (v, dg) => (v > 0 ? '+' : '') + fx(v, dg);
    function measureOf(a, b) {
      const [i0, i1] = a.i <= b.i ? [a.i, b.i] : [b.i, a.i];
      const pa = a.i <= b.i ? a.p : b.p, pb = a.i <= b.i ? b.p : a.p;
      const days = Math.round((Date.parse(data.d[i1]) - Date.parse(data.d[i0])) / 86400000);
      const pct = pa ? (pb - pa) / pa * 100 : 0;
      return { i0, i1, p0: pa, p1: pb, lines: [signed(pct, 2) + ' %  (' + signed(pb - pa, 0) + ')', (i1 - i0) + ' barres · ' + days + ' j', fx(pa, 0) + ' -> ' + fx(pb, 0)].concat(tradeLines(i0, i1)) };
    }
    /** Lignes achats / ventes cumulés sur les barres i0..i1 (vide si la série n'a pas d'ordres). */
    function tradeLines(i0, i1) {
      const c = data.cols;
      if (!c.buyAmt) return [];
      const sumOf = (k, f) => { let t = 0, n = 0; for (let i = i0; i <= i1; i++) if (f(i)) { t += c[k][i] || 0; n++; } return [t, n]; };
      const [ba, bn] = sumOf('buyAmt', (i) => c.buyKind[i] > 0), [bq] = sumOf('buyQty', (i) => c.buyKind[i] > 0);
      const [sp, sn] = sumOf('sellProc', (i) => c.sellKind[i] > 0), [sq] = sumOf('sellQty', (i) => c.sellKind[i] > 0);
      return ['---', 'Achats : ' + bn + ' · ' + fx(ba, 0) + ' $ · ' + fx(bq, 6) + ' qté', 'Prix moyen d\'achat : ' + (bq ? fx(ba / bq, 2) + ' $' : '—'), '---', 'Ventes : ' + sn + ' · ' + fx(sp, 0) + ' $ · ' + fx(sq, 6) + ' qté', 'Prix moyen de vente : ' + (sq ? fx(sp / sq, 2) + ' $' : '—'), '---', 'Net investi : ' + signed(ba - sp, 0) + ' $'];
    }
    function zoneOf(a, b) {
      const i0 = Math.min(a, b), i1 = Math.max(a, b), c = data.cols;
      const days = Math.round((Date.parse(data.d[i1]) - Date.parse(data.d[i0])) / 86400000);
      const pct = c.c[i0] ? (c.c[i1] - c.c[i0]) / c.c[i0] * 100 : 0;
      return { i0, i1, lines: [F.dayLong(data.d[i0]) + ' -> ' + F.dayLong(data.d[i1]), (i1 - i0 + 1) + ' barres · ' + days + ' j · prix ' + signed(pct, 2) + ' %'].concat(tradeLines(i0, i1)) };
    }
    price.body.addEventListener('mousedown', (e) => {
      if (e.button !== 0 || !data) return;
      const shift = e.shiftKey, ctrl = e.ctrlKey || e.metaKey;
      if (!shift && !ctrl) { clearTools(); return; }
      const a = paneXY(e);
      if (!a) return;
      e.preventDefault(); e.stopPropagation();
      if (ctrl) {
        tools.measure = null;
        if (tools.zone && tools.zone.live) { tools.zone = Object.assign(zoneOf(tools.zone.a, a.i), { live: false }); repaintTools(); return; }
        tools.zone = Object.assign(zoneOf(a.i, a.i), { live: true, a: a.i }); repaintTools();
        return;
      }
      tools.zone = null;
      if (tools.measure && tools.measure.live) { tools.measure.live = false; repaintTools(); return; }
      tools.measure = Object.assign(measureOf(a, a), { live: true, a }); repaintTools();
    }, true);
    price.body.addEventListener('mousemove', (e) => {
      if (tools.zone && tools.zone.live) { const z = paneXY(e); if (z) { tools.zone = Object.assign(zoneOf(tools.zone.a, z.i), { live: true, a: tools.zone.a }); repaintTools(); } return; }
      if (!tools.measure || !tools.measure.live) return;
      const b = paneXY(e);
      if (b) { tools.measure = Object.assign(measureOf(tools.measure.a, b), { live: true, a: tools.measure.a }); repaintTools(); }
    });
    const onKey = (e) => { if (e.key === 'Escape') clearTools(); };
    g.addEventListener('keydown', onKey);
    // ---- synchronisation des échelles de temps et du curseur ----
    const all = Object.values(panels);
    // si un libellé d'échelle dépasse la largeur commune, on élargit toutes les échelles à ce maximum (jamais de rétrécissement)
    let sideL = SIDE_MIN, sideR = SIDE_MIN, alignTimer = null;
    function alignScales() {
      let l = sideL, r = sideR;
      all.forEach((p) => {
        if (p.box.hidden || p.box.classList.contains('xc-off')) return;
        l = Math.max(l, p.chart.priceScale('left').width()); r = Math.max(r, p.chart.priceScale('right').width());
      });
      if (l === sideL && r === sideR) return;
      sideL = l; sideR = r;
      all.forEach((p) => p.chart.applyOptions({ leftPriceScale: { minimumWidth: sideL }, rightPriceScale: { minimumWidth: sideR } }));
      g.setTimeout(drawEpisodes, 0);
    }
    // ligne verticale du curseur reproduite sur tous les graphiques ; la ligne horizontale (prix) reste sur le graphique survolé seul
    const anchorOf = (p) => p.series.candle || p.series.hist || p.series.bar || p.series.value || p.series.total || p.series.strategy || p.series.base;
    // seul le graphique réellement survolé pilote les autres : les événements de crosshair émis (en différé) par setCrosshairPosition
    // sur les graphiques suiveurs ne doivent pas repartir en sens inverse (sinon l'horizontale du graphique survolé saute)
    let crossSrc = null, crossBusy = false, hoverSrc = null;
    function syncCrosshair(src, ev) {
      if (crossBusy || src !== hoverSrc) return;
      crossBusy = true;
      try {
        if (crossSrc !== src) {
          crossSrc = src;
          all.forEach((q) => { if (!/T$/.test(q.name)) q.chart.applyOptions({ crosshair: { horzLine: { visible: q === src, labelVisible: q === src } } }); });
        }
        all.forEach((q) => {
          if (q === src || q.box.hidden || q.box.classList.contains('xc-off')) return;
          const a = anchorOf(q);
          if (ev.time && a) {
            // lightweight-charts 4.2.3 : pas de timeToIndex ; seule la verticale compte, l'ordonnée (dernier point de la série) est un support
            const dt = a.data(), d = dt.length ? dt[dt.length - 1] : null;
            const v = d ? (d.value !== undefined ? d.value : d.close) : 0;
            q.chart.setCrosshairPosition(Number.isFinite(v) ? v : 0, ev.time, a);
          } else q.chart.clearCrosshairPosition();
        });
      } finally { crossBusy = false; }
    }
    const scheduleAlign = () => { clearTimeout(alignTimer); alignTimer = setTimeout(alignScales, 120); };
    let syncing = false;
    all.forEach((p) => {
      p.box.addEventListener('pointerenter', () => { hoverSrc = p; });
      p.box.addEventListener('pointerleave', () => {
        if (hoverSrc === p) hoverSrc = null;
        crossSrc = null;
        all.forEach((q) => { if (q !== p) q.chart.clearCrosshairPosition(); });
      });
      p.chart.timeScale().subscribeVisibleLogicalRangeChange((r) => {
        if (syncing || !r) return;
        scheduleAlign();
        syncing = true;
        all.forEach((q) => { if (q !== p && !q.box.hidden) q.chart.timeScale().setVisibleLogicalRange(r); });
        syncing = false;
      });
      p.chart.subscribeCrosshairMove((ev) => {
        syncCrosshair(p, ev);
        if (!ev.time || p !== hoverSrc) return;
        const i = byDay[typeof ev.time === 'string' ? ev.time : ''];
        if (i !== undefined) { showDay(i); drawOls(i); }
      });
      p.chart.subscribeClick((ev) => { if (ev.time && typeof ev.time === 'string' && byDay[ev.time] !== undefined) { showDay(byDay[ev.time]); drawOls(byDay[ev.time]); } });
    });

    // ---- options d'affichage (mémorisées) ----
    function sw(label, get, set, need) {
      const s = TIO.ui.switchEl({ label, checked: get(), onChange: (on) => { set(on); saveOpts(kind, state); apply(); } });
      return h('label', { class: 'row small', 'data-need': need || '' }, s.el, h('span', null, label));
    }
    /** Interrupteurs placés dans l'en-tête de chaque graphique (à droite du titre). Un graphique désactivé garde son en-tête (pour le réactiver) et masque son corps. */
    function buildToolbar() {
      const place = (pn, ...items) => {
        const ttl = pn.box.querySelector('.xc-title');
        ttl.classList.add('xc-title--row');
        ttl.appendChild(h('span', { class: 'xc-sws' }, ...items));
      };
      place(price,
        sw('SMA et Bandes', () => state.bands, (v) => { state.bands = v; }, 'band'),
        real ? sw('ATH / To the moon', () => state.athMoon, (v) => { state.athMoon = v; }, 'rb')
          : sw('Ligne ATH', () => state.ath, (v) => { state.ath = v; }, 'rb'),
        sw('Prix de revient', () => state.pru, (v) => { state.pru = v; }, 'rb'),
        sw(real ? 'Mes achats / ventes' : 'Marqueurs', () => state.markers, (v) => { state.markers = v; }),
        ...(real ? [sw('Positions simulées', () => state.sim, (v) => { state.sim = v; })] : []),
        sw('Phases UP / DOWN', () => state.phases, (v) => { state.phases = v; }),
        sw('Droites de régression au survol', () => state.ols, (v) => { state.ols = v; }, 'reg'));
      place(score,
        sw('Sous-scores 14 / 30 / 60', () => state.panels.sub, (v) => { state.panels.sub = v; }, 'tb'),
        sw('Afficher', () => state.panels.score, (v) => { state.panels.score = v; }, 'tb'));
      place(rawT, sw('Afficher', () => state.panels.raw, (v) => { state.panels.raw = v; }, 'tb'));
      place(smaT, sw('Afficher', () => state.panels.sma, (v) => { state.panels.sma = v; }, 'tb'));
      place(compT, sw('Afficher', () => state.panels.comp, (v) => { state.panels.comp = v; }, 'tb'));
      place(dirT, sw('Afficher', () => dirOn(), (v) => { state.panels.dir = v; }, 'dir'));
      place(bag,
        sw('Bag', () => state.bagQty, (v) => { state.bagQty = v; }, 'rb'),
        sw('Réserve moon', () => state.reserve, (v) => { state.reserve = v; }, 'rb'),
        sw('Afficher', () => state.panels.bag, (v) => { state.panels.bag = v; }, 'rb'));
      place(pnl,
        sw('Courbe DCA fixe (budget égal)', () => state.fixed, (v) => { state.fixed = v; }, 'rb'),
        sw('Afficher', () => state.panels.pnl, (v) => { state.panels.pnl = v; }, 'rb'));
      place(expo, sw('Afficher', () => state.panels.expo, (v) => { state.panels.expo = v; }, 'wallet'));
      place(mac, sw('Afficher', () => state.panels.macro, (v) => { state.panels.macro = v; }, 'sim'));
      place(epi, sw('Afficher', () => state.panels.epi, (v) => { state.panels.epi = v; }, 'sim'));
      place(wal, sw('Afficher', () => state.panels.wallet, (v) => { state.panels.wallet = v; }, 'sim'));
      place(ddp, profSel, ddInfo, sw('Afficher', () => state.panels.dd, (v) => { state.panels.dd = v; }, 'sim'));
    }
    /** Graphique Trend dont la régression participe au verdict (masquée en SMA seule). */
    function hasReg() { return !!(data && data.cols.tSma) && !(data.trendParams && data.trendParams.noRegression); }
    function dot(color, label) { return h('span', { class: 'row' }, h('i', { class: 'xc-dot', style: { background: color } }), label); }
    function buildLegend() {
      const rb = data && data.cols && data.cols.sma;
      const items = [];
      if (rb) items.push(dot(C.muted, data.cols.offSma ? 'jeu actif (plein) / autre jeu (pointillés) · SMA' : 'SMA'), dot(C.s3, 'DOWN2 / DOWN1'), dot(C.s1, 'UP1'), dot(C.s0, 'UP2 / UP3'), dot(C.warn, 'ATH'), dot(C.text, 'prix de revient moyen'),
        dot(C.up, 'achat zone'), dot(C.sim, 'achat déclenché'), dot(C.down, 'vente'), dot(C.warn, 'To the moon'), dot(C.s1, 'stop moon'),
        h('span', { class: 'row' }, h('i', { class: 'xc-dot xc-diamond', style: { background: ARM_COLORS.buy } }), 'trailing-stop achat armé'),
        h('span', { class: 'row' }, h('i', { class: 'xc-dot xc-diamond', style: { background: ARM_COLORS.sell } }), 'trailing-stop vente armé'));
      if (data && data.cols && data.cols.tSma) items.push(dot(C.muted, data.cols.tSmaOff ? 'SMA active (pleine) / autre SMA (pointillés)' : 'SMA'), dot(C.up, 'SMA + k Bull × ATR'), dot(C.down, 'SMA − k Bear × ATR'), dot(C.muted, '? = bascule en attente'), dot(C.up, 'régime UP'), dot(C.down, 'régime DOWN'), dot(rgba(C.muted, 0.6), 'RANGE / indécis'),
        ...(hasReg() && data.trendParams && data.trendParams.shortWindow ? [dot(WIN_COLORS[0], 'droite ' + data.trendParams.shortWindow + ' j'), dot(WIN_COLORS[1], 'droite ' + data.trendParams.mediumWindow + ' j'), dot(WIN_COLORS[2], 'droite ' + data.trendParams.longWindow + ' j')] : []));
      if (real) { TIO.mount(legend, real.legend(state, dot, C)); return; }
      items.push(dot(rgba(C.up, 0.5), 'phase UP'), dot(rgba(C.down, 0.5), 'phase DOWN'), dot(rgba(C.muted, 0.6), 'inactif (hors régime)'));
      if (data && data.sets && data.sets.length > 1) data.sets.forEach((s, i) => items.push(h('span', null, (i ? 'Bull' : 'Bear') + ' : ' + s.name)));
      TIO.mount(legend, items);
    }

    function markers() {
      const d = data, cols = d.cols, out = [];
      const f = (x, dg) => F.num(x, dg == null ? 0 : dg);
      const amt = (x) => f(x, Math.abs(x) < 10 && Math.round(x * 10) % 10 !== 0 ? 1 : 0); // petits montants : 0,1 près, sans ",0"
      const times = (n, i) => (n && n[i] > 1 ? ' ×' + n[i] : '');
      for (let i = 0; i < d.d.length; i++) {
        const t = d.d[i];
        if (cols.set && i > 0 && cols.set[i] !== cols.set[i - 1]) out.push({ time: t, position: 'belowBar', shape: 'square', color: cols.set[i] ? C.up : C.down, text: cols.set[i] ? 'Bull' : 'Bear', size: 0.6 });
        if (!cols.set && (!real || state.phases) && i > 0 && d.trend[i] !== d.trend[i - 1] && d.trend[i]) out.push({ time: t, position: 'belowBar', shape: 'square', color: d.trend[i] === 1 ? C.up : C.down, text: TRENDS[d.trend[i]], size: 0.6 });
        // début d'un signal en attente de confirmation (la confirmation réelle est marquée par la bascule du régime)
        if (cols.tPending && cols.tPending[i] && cols.tCount[i] === 1 && cols.tNeed[i] > 1) {
          out.push({ time: t, position: 'aboveBar', shape: 'circle', color: C.muted, text: '? ' + STATES[cols.tPending[i]], size: 0.5 });
        }
        if (cols.tSmaPending && cols.tSmaPending[i] && cols.tSmaCount[i] === 1 && cols.tSmaNeed[i] > 1) {
          out.push({ time: t, position: 'aboveBar', shape: 'circle', color: C.muted, text: '? SMA ' + STATES[cols.tSmaPending[i]], size: 0.5 });
        }
        if (!cols.buyKind) continue;
        const sw = cols.sw ? cols.sw[i] : 0;
        if (sw) {
          const sell = sw < 3, done = sw === 1 || sw === 3;
          out.push({ time: t, position: sell ? 'aboveBar' : 'belowBar', shape: done ? (sell ? 'arrowDown' : 'arrowUp') : 'circle', color: done ? C.text : C.muted, size: done ? 2 : 0.8,
            text: sw === 1 ? '-' + amt(cols.sellProc[i]) : sw === 3 ? '+' + amt(cols.buyAmt[i]) : sw === 2 ? 'bag vide' : 'cash 0' });
        }
        if (cols.blocked && cols.blocked[i]) {
          const b = cols.blocked[i], sell = b === 2;
          out.push({ time: t, position: sell ? 'aboveBar' : 'belowBar', shape: sell ? 'arrowDown' : 'arrowUp', color: C.muted,
            text: (b === 3 ? 'sous min ' : 'bloqué ' + (sell ? '-' : '+')) + amt(cols.blockedAmt[i]) });
        }
        if (cols.moonEntry[i] && (!real || state.athMoon)) out.push({ time: t, position: 'aboveBar', shape: 'arrowDown', color: C.warn, text: 'MOON' });
        if (real && !state.markers) continue;
        if (sw !== 1 && cols.sellKind[i] === 2) out.push({ time: t, position: 'aboveBar', shape: 'arrowDown', color: C.s1, text: 'STOP MOON -' + amt(cols.sellProc[i]) });
        else if (sw !== 1 && cols.sellKind[i] === 1) out.push({ time: t, position: 'aboveBar', shape: 'arrowDown', color: C.down, text: '-' + amt(cols.sellProc[i]) + times(cols.sellN, i) });
        if (sw !== 3 && cols.buyKind[i] === 2) out.push({ time: t, position: 'belowBar', shape: 'arrowUp', color: C.sim, text: '+' + amt(cols.buyAmt[i]) });
        else if (sw !== 3 && cols.buyKind[i] === 1) out.push({ time: t, position: 'belowBar', shape: 'arrowUp', color: C.up, text: '+' + amt(cols.buyAmt[i]) + times(cols.buyN, i) });
      }
      if (real) return out.concat(real.extraMarkers(state)).sort((a, b) => (a.time < b.time ? -1 : a.time > b.time ? 1 : 0));
      return out;
    }

    // jour sans valeur => point vide (jamais retiré) : les graphiques se synchronisent par index, tous doivent couvrir les mêmes jours
    const series = (arr) => data.d.map((t, i) => (arr[i] === null || arr[i] === undefined ? { time: t } : { time: t, value: arr[i] }));

    /**
     * Prix de revient moyen pondéré = coût de la position / quantité ; une vente ne le change pas. Position nulle : courbe coupée
     * (lightweight-charts relie par-dessus les jours sans valeur : le dernier point avant le trou est rendu transparent).
     */
    function pruSeries(c) {
      const out = [];
      let last = -1;
      data.d.forEach((t, i) => {
        const q = c.pos[i], v = c.bagValue[i], pot = c.potential[i];
        // c.pru : prix de revient aux cours réels (simulation, où la valorisation peut s'écarter du cours) ; sinon coût / quantité (actif réel)
        const pru = c.pru ? c.pru[i] : q > 1e-12 && v !== null && v !== undefined && pot !== null && pot !== undefined ? (v - pot) / q : null;
        if (pru === null || pru === undefined) return;
        if (out.length && last !== i - 1) out[out.length - 1].color = 'rgba(0,0,0,0)';
        out.push({ time: t, value: pru });
        last = i;
      });
      return out;
    }

    // score directionnel : masqué par défaut sur Trend, affiché sur Rainbow
    function dirOn() { return data && data.cols.tSma ? !!state.panels.dir : state.panels.dir !== false; }

    function apply() {
      if (!data) return;
      const cols = data.cols, hasRb = !!cols.sma, hasWallet = !!data.wallet, hasTb = !!cols.tSma;
      bandSpec.forEach(([k]) => S[k].applyOptions({ visible: state.bands && hasRb && (k !== 'ath' || (real ? state.athMoon : state.ath)) }));
      trendBandSpec.forEach(([k]) => S[k].applyOptions({ visible: state.bands && hasTb }));
      S.candle.setMarkers(state.markers || real ? markers() : []);
      if (real) buildLegend();
      if (armPrim.requestUpdate) armPrim.requestUpdate();
      if (shade) { shade.opts.phases = state.phases; price.chart.timeScale().applyOptions({}); }
      panelShades.forEach((x) => { x.prim.opts.phases = false; });
      const P = state.panels;
      // panneau indisponible => masqué ; désactivé => en-tête seul (xc-off)
      const show = (pn, avail, on) => { pn.box.hidden = !avail; pn.box.classList.toggle('xc-off', !on); };
      // réel sans transaction : ni position ni gain à tracer
      const hasPos = hasRb && (!real || !!(cols.pos && cols.pos.some(Number.isFinite)));
      show(bag, hasPos, P.bag); show(pnl, hasPos, P.pnl); show(expo, hasWallet, P.expo);
      show(wal, !!walletX, P.wallet); show(ddp, !!(walletX && walletX.drawdown), P.dd); show(epi, !!walletX && epiList.length > 0, P.epi);
      show(mac, !!(walletX && walletX.macro), P.macro);
      const reg = hasReg();
      show(score, reg, P.score); show(rawT, reg, P.raw); show(smaRawT, hasTb, P.sma); show(smaT, hasTb, P.sma);
      show(compT, hasTb, !!P.comp); show(dirT, !!cols.tDir, dirOn());
      regT.box.hidden = !(reg && (P.score || P.raw));
      score.series.sub.forEach((q) => q.applyOptions({ visible: reg && P.sub }));
      S.pru.applyOptions({ visible: hasRb && !!state.pru });
      bag.series.pos.applyOptions({ visible: !!state.bagQty }); bag.series.reserve.applyOptions({ visible: !!state.reserve });
      pnl.series.fixed.applyOptions({ visible: !!state.fixed }); pnl.series.fixedPct.applyOptions({ visible: !!state.fixed });
      drawOls(olsIdx);
      const has = { band: hasRb || hasTb, rb: hasRb, wallet: hasWallet, tb: hasTb, reg, dir: !!cols.tDir, sim: !!walletX };
      panelsBox.querySelectorAll('label[data-need]').forEach((l) => { const nd = l.dataset.need; l.hidden = !!nd && !has[nd]; });
      if (real) panelsBox.querySelectorAll('label.row').forEach((l) => { if (/Réserve moon/.test(l.textContent)) l.hidden = true; });
      all.forEach((p) => { if (!p.box.hidden) p.chart.applyOptions({}); });
      // forcer le redessin des primitives
      const r = price.chart.timeScale().getVisibleLogicalRange();
      if (r) price.chart.timeScale().setVisibleLogicalRange(r);
    }

    /** 3 droites OLS (fenêtres courte / moyenne / longue) de la bougie i, calculées côté serveur ; début ramené au 1er jour tracé si la fenêtre le déborde. */
    function drawOls(i) {
      olsIdx = i;
      olsState = { lines: [] };
      if (hasReg() && state.ols && i !== null && i !== undefined) {
        const c = data.cols, tp = data.trendParams || {}, wins = [tp.shortWindow, tp.mediumWindow, tp.longWindow];
        wins.forEach((w, k) => {
          const a = c['tOlsS' + k][i], b = c['tOlsE' + k][i];
          if (a === null || b === null || !w || w < 2) return;
          const j = i - w + 1, slope = (b - a) / (w - 1);
          olsState.lines.push({ t0: data.d[Math.max(0, j)], t1: data.d[i], v0: j < 0 ? a + slope * -j : a, v1: b, color: WIN_COLORS[k] });
        });
      }
      if (olsPrim.requestUpdate) olsPrim.requestUpdate();
    }
    function row(label, value) { return h('tr', null, h('td', { class: 'muted' }, label), h('td', { class: 'num' }, value)); }
    function showDay(i) {
      if (!data || i === undefined) return;
      if (real) { TIO.mount(detail, real.detail(data.d[i], state)); return; }
      const c = data.cols, d = data.d, cl = (k) => (c[k] ? c[k][i] : null);
      const rows = [row('Jour', F.dayLong(d[i])), row('Régime Trend', TRENDS[data.trend[i]] + (data.active[i] ? '' : ' · inactif')), row('Clôture', F.price(cl('c')))];
      if (c.tSma) {
        const fx = (v) => (v === null || v === undefined ? '—' : F.num(v, 2));
        if (hasReg()) {
          rows.push(row('Régression (appliqué / brut)', STATES[cl('tReg')] + ' / ' + STATES[cl('tRaw')]), row('Score de régression', fx(cl('tScore'))),
            row('Sous-scores 14 / 30 / 60', fx(cl('tSub0')) + ' / ' + fx(cl('tSub1')) + ' / ' + fx(cl('tSub2'))));
        }
        rows.push(row('SMA (appliqué / brut)', STATES[cl('tSmaReg')] + ' / ' + STATES[cl('tSmaRaw')]),
          row('SMA en attente', cl('tSmaPending') ? STATES[cl('tSmaPending')] + ' ' + cl('tSmaCount') + '/' + cl('tSmaNeed') : '—'), row('SMA', F.num(cl('tSma'), 2)),
          row('Bande basse / haute', F.num(cl('tDn'), 2) + ' / ' + F.num(cl('tUp'), 2)),
          row('Verdict composé (brut)', STATES[cl('tComposed')] || '—'),
          row('En attente de confirmation', cl('tPending') ? STATES[cl('tPending')] + ' ' + cl('tCount') + '/' + cl('tNeed') : '—'),
          row('Score directionnel', cl('tDir') === null ? 'indisponible' : (cl('tDir') > 0 ? '+' : '') + F.num(cl('tDir'), 2)));
      }
      if (c.tDir && !c.tSma) rows.push(row('Score directionnel', cl('tDir') === null ? 'indisponible' : (cl('tDir') > 0 ? '+' : '') + F.num(cl('tDir'), 2)));
      if (c.sma) {
        const set = data.sets && data.sets[cl('set')];
        const sig = [];
        if (cl('sw')) sig.push(['SWITCH : vente totale', 'SWITCH : vente totale demandée, bag vide', 'SWITCH : rachat du cash', 'SWITCH : rachat demandé, cash 0'][cl('sw') - 1]);
        if (cl('buyKind')) sig.push((cl('buyKind') === 2 ? 'ACHAT déclenché ' : 'ACHAT zone ') + '+' + F.num(cl('buyAmt'), 2) + ' (×' + F.num(cl('multZone'), 2) + ' zone × ' + F.num(cl('buyFac'), 2) + ' ATH)');
        if (cl('sellKind')) sig.push((cl('sellKind') === 2 ? 'STOP MOON ' : 'VENTE ') + F.num(cl('sellFrac') * 100, 1) + ' % = ' + F.num(cl('sellProc'), 2));
        if (cl('blocked')) sig.push((cl('blocked') === 3 ? 'ORDRE SOUS LE MINIMUM ' : cl('blocked') === 2 ? 'VENTE BLOQUÉE ' : 'ACHAT BLOQUÉ ') + F.num(cl('blockedAmt'), 2));
        if (cl('sellArmNow')) sig.push('armement vente');
        if (cl('buyArmNow')) sig.push('armement achat');
        if (cl('moonEntry')) sig.push('entrée To the moon');
        const flags = [cl('buyArmed') && 'achat armé', cl('sellArmed') && 'vente armée', cl('locked') && 'achat verrouillé', cl('cooldown') > 0 && ('délai ' + cl('cooldown') + ' j'), cl('moon') && 'MOON'].filter(Boolean).join(', ') || '—';
        const stable = data.wallet ? data.wallet.stable[i] : null;
        rows.push(row('Jeu actif', set ? set.name : '—'), row('Zone', ZONES[cl('zone')] || '—'), row('SMA / ATR', F.num(cl('sma'), 2) + ' / ' + F.num(cl('atr'), 2)),
          row('DOWN2 / DOWN1', F.num(cl('down2'), 2) + ' / ' + F.num(cl('down1'), 2)), row('UP1 / UP2 / UP3', F.num(cl('up1'), 2) + ' / ' + F.num(cl('up2'), 2) + ' / ' + F.num(cl('up3'), 2)),
          row('ATH / distance', F.num(cl('ath'), 2) + ' / -' + F.num(cl('athDist') * 100, 1) + ' %'), row('Facteurs ATH achat / vente', F.num(cl('buyFac'), 2) + ' / ' + F.num(cl('sellFac'), 2)),
          row('Signaux', sig.length ? sig.join(' · ') : '—'), row('États', flags),
          row('Position (bag)', F.num(cl('pos'), 6) + ' ≈ ' + F.num(cl('bagValue'), 0) + ' $ (réserve moon ' + F.num(cl('reserve'), 6) + ')'),
          row('Wallet actif / stable / total', data.wallet ? F.num(data.wallet.asset[i], 0) + ' / ' + F.num(stable, 0) + ' / ' + F.num(data.wallet.total[i], 0) : '—'),
          row('Investi / vendu', F.num(cl('invested'), 0) + ' / ' + F.num(cl('proceeds'), 0)),
          row('Réalisé', h('span', { class: TIO.sign(cl('realized')) }, F.num(cl('realized'), 0))), row('Potentiel', h('span', { class: TIO.sign(cl('potential')) }, F.num(cl('potential'), 0))),
          row('Total', h('span', { class: TIO.sign(cl('total')) }, F.num(cl('total'), 0))), row('DCA fixe, budget égal (gain)', h('span', { class: TIO.sign(cl('fixedGainEq')) }, F.num(cl('fixedGainEq'), 0))));
      }
      const ms = walletX && walletX.macro ? walletX.macro.get(d[i]) : undefined;
      if (ms !== undefined && ms !== null) rows.push(row('Score macro', (ms > 0 ? '+' : '') + F.num(ms, 2)));
      TIO.mount(detail, h('div', { class: 'small muted' }, 'Détail du jour (survol ou clic)'), h('div', { class: 'scroll-x' }, h('table', { class: 'tbl' }, h('tbody', null, rows))));
    }

    /** Plafond du profil choisi : ligne horizontale + zone colorée au-delà ; sans profil, ni l'un ni l'autre. */
    const usd = (v) => F.usd(v, Math.abs(v) >= 1000 ? 0 : 2);
    const signedUsd = (v) => (v > 0 ? '+' : '') + usd(v);
    const pnlColor = (v, max) => { const k = Math.min(1, Math.abs(v) / (max || 1)), a = (0.25 + 0.65 * k).toFixed(2); return v >= 0 ? 'rgba(38,166,154,' + a + ')' : 'rgba(239,83,80,' + a + ')'; };
    const tipRow = (label, value, cls) => h('tr', null, h('td', { class: 'muted' }, label), h('td', { class: 'num' + (cls ? ' ' + cls : '') }, value));
    function priceOn(day) {
      if (!data) return null;
      const d = String(day).slice(0, 10);
      let i = byDay[d]; if (i === undefined) i = data.d.findIndex((x) => x >= d);
      return i >= 0 && data.cols.c[i] !== null && data.cols.c[i] !== undefined ? Number(data.cols.c[i]) : null;
    }
    function tipContent(e) {
      const p0 = priceOn(e.from), p1 = priceOn(e.to), mv = p0 && p1 ? (p1 / p0 - 1) * 100 : null, g = e.gain || {};
      const q = (v) => F.num(v, v >= 1 ? 4 : 6);
      return [h('div', { class: 'xsim__tiphead' }, h('strong', null, e.asset), ' · ', e.regime, ' · zone ', h('strong', null, e.zoneLabel)),
        h('div', { class: 'small muted' }, F.dayLong(e.from) + ' → ' + F.dayLong(e.to) + ' · ' + e.days + ' j'),
        h('table', { class: 'tbl xsim__tiptbl' }, h('tbody', null,
          p0 && p1 ? tipRow('Cours début → fin', F.price(p0) + ' → ' + F.price(p1) + ' (' + (mv > 0 ? '+' : '') + F.num(mv, 1) + ' %)') : null,
          tipRow('Acheté', usd(e.boughtUsdc) + ' · ' + q(e.boughtQty)), tipRow('Vendu', usd(e.soldUsdc) + ' · ' + q(e.soldQty)),
          tipRow('Net investi', signedUsd(e.boughtUsdc - e.soldUsdc)),
          e.avgCostEnd === null || e.avgCostEnd === undefined ? null : tipRow('Prix de revient fin', F.price(e.avgCostEnd)),
          tipRow('PnL de la zone', signedUsd(e.pnlTotal), TIO.sign(e.pnlTotal)), tipRow('  dont réalisé', signedUsd(e.pnlRealized), TIO.sign(e.pnlRealized)),
          tipRow('  dont latent', signedUsd(e.pnlLatent), TIO.sign(e.pnlLatent)),
          e.exposureStartPct === null || e.exposureStartPct === undefined ? null : tipRow('Exposition début → fin', F.num(e.exposureStartPct, 1) + ' % → ' + (e.exposureEndPct === null || e.exposureEndPct === undefined ? '—' : F.num(e.exposureEndPct, 1) + ' %')),
          tipRow('Gain vs DCA fixe', signedUsd(g.total || 0), TIO.sign(g.total || 0)),
          tipRow('  exposition / timing / frais', signedUsd(g.exposure || 0) + ' / ' + signedUsd(g.timing || 0) + ' / ' + signedUsd(g.fees || 0))))];
    }
    function showTip(e, seg) {
      TIO.mount(epiTip, tipContent(e)); epiTip.hidden = false;
      const box = epi.box.getBoundingClientRect(), r = seg.getBoundingClientRect(), w = epiTip.offsetWidth;
      epiTip.style.left = Math.max(0, Math.min(box.width - w, r.left + r.width / 2 - box.left - w / 2)) + 'px';
      epiTip.style.bottom = (box.bottom - r.top + 6) + 'px';
    }
    const hideTip = () => { epiTip.hidden = true; };
    function xOfDay(day) {
      if (!data) return null;
      const d = String(day).slice(0, 10);
      let i = byDay[d]; if (i === undefined) { i = data.d.findIndex((x) => x >= d); if (i < 0) i = data.d.length - 1; }
      return epi.chart.timeScale().timeToCoordinate(data.d[i]);
    }
    /** Redessine les segments (ne jamais l'appeler au survol : cela détruirait le segment survolé et fermerait la vignette). */
    function drawEpisodes() {
      epiLayer.textContent = ''; epiSegs.clear();
      if (!data || epi.box.hidden || epi.box.classList.contains('xc-off')) return;
      const left0 = epi.chart.priceScale('left').width(), w = epi.body.clientWidth - left0 - epi.chart.priceScale('right').width();
      const list = epiList.filter((e) => !epiAsset || e.asset === epiAsset), max = Math.max(1e-9, ...list.map((e) => Math.abs(e.pnlTotal)));
      list.forEach((e) => {
        const x0 = xOfDay(e.from), x1 = xOfDay(e.to); if (x0 === null || x1 === null) return;
        const left = Math.min(x0, x1), width = Math.max(2, Math.abs(x1 - x0) + 3);
        if (left + width < 0 || left > w) return;
        const seg = h('div', { class: 'xsim__seg' + (epiHl === e ? ' is-hl' : ''), style: { left: (left0 + left) + 'px', width: width + 'px', background: pnlColor(e.pnlTotal, max) }, 'aria-label': e.asset + ' · ' + e.regime + ' · ' + e.zoneLabel });
        seg.addEventListener('mouseenter', () => { showTip(e, seg); if (hoverCb) hoverCb(e); });
        seg.addEventListener('mouseleave', () => { hideTip(); if (hoverCb) hoverCb(null); });
        seg.addEventListener('click', () => clickCb && clickCb(e));
        epiSegs.set(e, seg); epiLayer.appendChild(seg);
      });
    }
    function visibleDays() {
      if (!data) return null;
      const r = price.chart.timeScale().getVisibleLogicalRange(); if (!r) return null;
      const a = Math.max(0, Math.ceil(r.from)), b = Math.min(data.d.length - 1, Math.floor(r.to));
      return b >= a ? { from: data.d[a], to: data.d[b] } : null;
    }
    epi.chart.timeScale().subscribeVisibleLogicalRangeChange(() => drawEpisodes());
    price.chart.timeScale().subscribeVisibleLogicalRangeChange(() => { const v = visibleDays(); if (v && rangeCb) rangeCb(v); });
    if (g.ResizeObserver) new g.ResizeObserver(() => drawEpisodes()).observe(epi.body);

    /** Dézoom maximal (toute la courbe visible), ou zoom {@code range} conservé ; rejoué après mise en page (largeurs connues). */
    function fitAll(range) {
      const fit = () => { all.forEach((p) => { if (p.box.hidden) return; if (range) p.chart.timeScale().setVisibleLogicalRange(range); else p.chart.timeScale().fitContent(); }); drawEpisodes(); };
      fit(); g.requestAnimationFrame(fit); g.setTimeout(fit, 120);
    }
    function paintCap() {
      const dd = walletX && walletX.drawdown; if (!dd || !data) return;
      const v = profile && dd.verdicts.find((x) => x.profile === profile);
      ddp.series.base.applyOptions({ baseValue: { type: 'price', price: v ? v.capPct : -100 } });
      ddp.series.cap.setData(v ? data.d.map((t) => ({ time: t, value: v.capPct })) : []);
      ddp.series.cap.applyOptions({ title: v ? 'Plafond ' + PROFILE_LABELS[v.profile] : 'Plafond' });
    }
    profSel.addEventListener('change', () => { profile = profSel.value || null; paintCap(); if (profileCb) profileCb(profile); });
    const pctTxt = (v) => F.pct(v, 1);
    [wal, ddp].forEach((p) => p.chart.subscribeCrosshairMove((ev) => {
      const i = ev.time && walletX ? walletX.idx.get(String(ev.time)) : undefined;
      ddInfo.textContent = i === undefined || !walletX.drawdown ? '' : ' · ' + F.dayLong(String(ev.time)) + ' : stratégie ' + pctTxt(walletX.drawdown.strategy[i]) + ' · DCA fixe ' + pctTxt(walletX.drawdown.fixed[i]);
    }));
    /** Séries du wallet entier (res.series, res.drawdown) ré-échantillonnées sur les jours du graphique de l'actif (jours du lien ⊂ jours du wallet). */
    function setWallet(res) {
      if (!data || !res || !res.series) { walletX = null; apply(); return; }
      const idx = new Map(res.series.d.map((t, i) => [String(t).slice(0, 10), i]));
      const scores = res.macro && res.macro.scores;
      walletX = { idx, drawdown: res.drawdown || null, macro: scores ? new Map(res.series.d.map((t, i) => [String(t).slice(0, 10), scores[i]])) : null };
      const pick = (arr) => data.d.map((t) => { const i = idx.get(t), v = i === undefined ? null : arr[i]; return v === null || v === undefined ? { time: t } : { time: t, value: Number(v) }; });
      mac.series.hist.setData(scores ? pick(scores).map((p) => (p.value === undefined ? p : Object.assign(p, { color: p.value >= 0 ? rgba(C.up, 0.85) : rgba(C.down, 0.85) }))) : []);
      wal.series.strategy.setData(pick(res.series.wallet)); wal.series.fixed.setData(pick(res.series.fixed));
      const dd = res.drawdown;
      if (dd) {
        ddp.series.base.setData(pick(dd.strategy)); ddp.series.fixed.setData(pick(dd.fixed));
        profile = dd.defaultProfile || null;
        TIO.mount(profSel, [h('option', { value: '' }, 'Profil : aucun')].concat(dd.verdicts.map((v) => h('option', { value: v.profile }, PROFILE_LABELS[v.profile] + ' ' + pctTxt(v.capPct)))));
        profSel.value = profile || '';
        paintCap();
      }
      apply();
      fitAll();
      scheduleAlign();
    }

    buildToolbar();
    if (real) { // infobulle du jour survolé (ou touché) sur le graphique de prix
      const tip = h('div', { class: 'xsim__tip xc-daytip', hidden: true, role: 'tooltip' });
      price.body.style.position = 'relative';
      price.body.appendChild(tip);
      price.chart.subscribeCrosshairMove((ev) => {
        if (hoverSrc !== price) return;
        const node = ev.point && typeof ev.time === 'string' ? real.dayTip(ev.time, state) : null;
        tip.hidden = !node;
        if (!node) return;
        TIO.mount(tip, node);
        const x0 = ev.point.x + price.chart.priceScale('left').width(), w = tip.offsetWidth;
        tip.style.left = Math.max(0, x0 + 16 + w > price.body.clientWidth ? x0 - w - 16 : x0 + 16) + 'px';
        tip.style.top = '8px';
      });
      price.box.addEventListener('pointerleave', () => { tip.hidden = true; });
    }
    return {
      setWallet,
      /** Grise les jours calculés sur des données d'un autre provider : {@code assetUntil} (cours, bag, PnL, exposition), {@code walletUntil} (wallet, drawdown) ; jour 'YYYY-MM-DD' ou nul. */
      setForeign(assetUntil, walletUntil) {
        foreignPrims.forEach((x) => x.series.detachPrimitive(x.prim)); foreignPrims = [];
        if (!data) return;
        const col = rgba(C.muted, 0.10);
        [[S.candle, price, assetUntil], [bag.series.value, bag, assetUntil], [pnl.series.total, pnl, assetUntil], [expo.series.total, expo, assetUntil],
          [wal.series.strategy, wal, walletUntil], [ddp.series.base, ddp, walletUntil]].forEach(([sr, pn, until]) => {
          if (!until) return;
          const prim = new ForeignPrimitive(pn.chart, data.d, String(until).slice(0, 10), col);
          sr.attachPrimitive(prim);
          foreignPrims.push({ series: sr, prim });
        });
      },
      /** Épisodes du rejeu (liste d'EpisodeDto) pour l'actif {@code asset} ; aucune requête, aucun calcul. */
      setEpisodes(list, asset) { epiList = list || []; epiAsset = asset || null; epiHl = null; hideTip(); apply(); drawEpisodes(); },
      /** Surligne un épisode sans redessiner (la vignette reste ouverte). */
      highlight(e) { epiHl = e; epiSegs.forEach((sg, ep) => sg.classList.toggle('is-hl', ep === e)); },
      onEpisodeHover(cb) { hoverCb = cb; }, onEpisodeClick(cb) { clickCb = cb; },
      onRange(cb) { rangeCb = cb; },
      visible: visibleDays,
      zoomTo(from, to) {
        if (!data) return;
        const a = Math.max(0, data.d.findIndex((x) => x >= String(from).slice(0, 10)));
        let b = data.d.findIndex((x) => x > String(to).slice(0, 10)); b = b < 0 ? data.d.length - 1 : b - 1;
        const pad = Math.max(3, Math.round((b - a) * 0.15));
        price.chart.timeScale().setVisibleLogicalRange({ from: a - pad, to: b + pad });
      },
      profile: () => profile,
      onProfile(cb) { profileCb = cb; },
      update(dto, keepZoom) {
        const zoom = keepZoom && data ? price.chart.timeScale().getVisibleLogicalRange() : null;
        data = dto && dto.d && dto.d.length ? dto : null;
        walletX = null;
        tools.measure = null; tools.zone = null;
        if (shade) { S.candle.detachPrimitive(shade); shade = null; }
        panelShades.forEach((x) => x.series.detachPrimitive(x.prim)); panelShades = [];
        foreignPrims.forEach((x) => x.series.detachPrimitive(x.prim)); foreignPrims = [];
        if (!data) { all.forEach((p) => { p.box.hidden = true; }); TIO.mount(detail); TIO.mount(legend); return; }
        price.box.hidden = false;
        const c = data.cols;
        byDay = {}; data.d.forEach((t, i) => { byDay[t] = i; });
        S.candle.setData(data.d.map((t, i) => ({ time: t, open: c.o[i], high: c.h[i], low: c.l[i], close: c.c[i] })));
        bandSpec.forEach(([k]) => { if (c[k]) S[k].setData(series(c[k])); else S[k].setData([]); });
        if (c.tSma) {
          trendBandSpec.forEach(([k]) => S[k].setData(c[k] ? series(c[k]) : []));
          const bars = (arr) => data.d.map((t, i) => ({ time: t, value: 1, color: arr[i] === 1 ? rgba(C.up, 0.85) : arr[i] === 2 ? rgba(C.down, 0.85) : arr[i] === 3 ? rgba(C.muted, 0.45) : 'rgba(0,0,0,0)' }));
          regT.series.bar.setData(bars(c.tReg)); rawT.series.bar.setData(bars(c.tRaw)); smaT.series.bar.setData(bars(c.tSmaReg)); smaRawT.series.bar.setData(bars(c.tSmaRaw));
          compT.series.bar.setData(bars(c.tComposed));
          dirT.series.hist.setData(data.d.map((t, i) => (c.tDir[i] === null ? { time: t } : { time: t, value: c.tDir[i], color: c.tDir[i] >= 0 ? rgba(C.up, 0.85) : rgba(C.down, 0.85) })));
          score.series.hist.setData(data.d.map((t, i) => (c.tScore[i] === null ? { time: t } : { time: t, value: c.tScore[i], color: c.tReg[i] === 1 ? rgba(C.up, 0.85) : c.tReg[i] === 2 ? rgba(C.down, 0.85) : rgba(C.muted, 0.55) })));
          score.series.sub.forEach((q, k) => q.setData(series(c['tSub' + k])));
          scoreLines.forEach((l) => score.series.hist.removePriceLine(l)); scoreLines = [];
          const tp = data.trendParams || {};
          [[tp.enter, 'ENTER', 2], [-tp.enter, '', 2], [tp.exit, 'EXIT', 1], [-tp.exit, '', 1]].forEach(([v, t, st]) => {
            if (Number.isFinite(v)) scoreLines.push(score.series.hist.createPriceLine({ price: v, color: C.muted, lineWidth: 1, lineStyle: st, axisLabelVisible: false, title: '' }));
          });
          const maxAbs = c.tScore.reduce((m, v) => (v === null ? m : Math.max(m, Math.abs(v))), 0);
          scoreRange = Math.min(1, Math.max(0.2, Math.ceil(Math.max((tp.enter || 0) * 1.4, maxAbs * 1.08) * 20) / 20));
          const ttl = score.box.querySelector('.xc-title');
          if (ttl) (ttl.querySelector('.xc-ttext') || ttl).textContent = 'Score de régression · seuils ENTER ±' + F.num(tp.enter, 2) + ' (tirets), EXIT ±' + F.num(tp.exit, 2) + ' (pointillés)';
        } else { trendBandSpec.forEach(([k]) => S[k].setData([])); regT.series.bar.setData([]); rawT.series.bar.setData([]); smaT.series.bar.setData([]); smaRawT.series.bar.setData([]); compT.series.bar.setData([]); dirT.series.hist.setData([]); score.series.hist.setData([]); score.series.sub.forEach((q) => q.setData([])); }
        if (c.tDir && !c.tSma) dirT.series.hist.setData(data.d.map((t, i) => (c.tDir[i] === null ? { time: t } : { time: t, value: c.tDir[i], color: c.tDir[i] >= 0 ? rgba(C.up, 0.85) : rgba(C.down, 0.85) })));
        S.pru.setData(c.pos ? pruSeries(c) : []);
        if (c.pos) {
          bag.series.pos.setData(series(c.pos)); bag.series.reserve.setData(series(c.reserve)); bag.series.value.setData(series(c.bagValue));
          // coût de revient de la position détenue = valeur − gain latent
          bag.series.cost.setData(series(c.bagValue.map((v, i) => (v === null || v === undefined || c.potential[i] === null || c.potential[i] === undefined ? null : v - c.potential[i]))));
          // l'axe du bag est en unités de l'actif (ex. 0,0034 BTC) : 2 décimales fixes l'affichaient « 0.00 »
          const bagMax = Math.max(0, ...c.pos.filter(Number.isFinite), ...c.reserve.filter(Number.isFinite));
          const prec = bagMax >= 100 ? 0 : bagMax >= 1 ? 2 : bagMax >= 0.01 ? 4 : bagMax >= 0.0001 ? 6 : 8;
          const pf = { type: 'price', precision: prec, minMove: Math.pow(10, -prec) };
          bag.series.pos.applyOptions({ priceFormat: pf }); bag.series.reserve.applyOptions({ priceFormat: pf });
          pnl.series.realized.setData(series(c.realized)); pnl.series.potential.setData(series(c.potential)); pnl.series.total.setData(series(c.total));
          // % du capital (capital du wallet, sinon plus haut montant investi) : même facteur sur toutes les courbes
          const capPnl = (data.wallet && data.wallet.capital) || Math.max(0, ...c.invested.filter(Number.isFinite));
          // DCA fixe à budget égal : gain × (capital Rainbow / total investi par le DCA fixe), comparable au Rainbow en $ comme en %
          const fixedTotal = Math.max(0, ...c.fixedInvested.filter(Number.isFinite));
          const eq = fixedTotal > 0 && capPnl > 0 ? capPnl / fixedTotal : 1;
          c.fixedGainEq = c.fixedGain.map((v) => (v === null || v === undefined ? null : v * eq));
          pnl.series.fixed.setData(series(c.fixedGainEq));
          const kp = capPnl > 0 ? 100 / capPnl : 0;
          const pct = (arr) => series(arr.map((v) => (v === null || v === undefined ? null : v * kp)));
          [['realized', 'realized'], ['potential', 'potential'], ['total', 'total'], ['fixed', 'fixedGainEq']].forEach(([k, col]) => pnl.series[k + 'Pct'].setData(kp ? pct(c[col]) : []));
        }
        if (data.wallet) {
          expo.series.asset.setData(series(data.wallet.asset)); expo.series.stable.setData(series(data.wallet.stable)); expo.series.total.setData(series(data.wallet.total));
          expo.series.capital.setData(data.d.map((t) => ({ time: t, value: data.wallet.capital })));
          const ke = data.wallet.capital > 0 ? 100 / data.wallet.capital : 0;
          const pe = (arr) => series(arr.map((v) => (v === null || v === undefined ? null : v * ke)));
          [['asset', data.wallet.asset], ['stable', data.wallet.stable], ['total', data.wallet.total]].forEach(([k, arr]) => expo.series[k + 'Pct'].setData(ke ? pe(arr) : []));
          expo.series.capitalPct.setData(ke ? data.d.map((t) => ({ time: t, value: 100 })) : []);
        }
        epi.series.bar.setData(data.d.map((t) => ({ time: t, value: 1, color: 'rgba(0,0,0,0)' })));
        shade = new ShadePrimitive(price.chart, data.d, data.trend, data.active, { off: rgba(C.muted, 0.16), up: rgba(C.up, 0.07), down: rgba(C.down, 0.07) });
        S.candle.attachPrimitive(shade);
        // zones hors régime testé grisées aussi sur Bag / PnL / Exposition (la vue Affectation n'en a aucune : rien n'est dessiné)
        [[bag, bag.series.value], [pnl, pnl.series.total], [expo, expo.series.total]].forEach(([pn, sr]) => {
          const prim = new ShadePrimitive(pn.chart, data.d, data.trend, data.active, { off: rgba(C.muted, 0.16), up: null, down: null });
          prim.opts.phases = false;
          sr.attachPrimitive(prim);
          panelShades.push({ series: sr, prim });
        });
        buildLegend();
        apply();
        scheduleAlign();
        showDay(data.d.length - 1);
        drawOls(data.d.length - 1);
        fitAll(zoom);
      },
      mainChart: () => price.chart,
      destroy() { g.removeEventListener('keydown', onKey); all.forEach((p) => p.chart.remove()); },
    };
  };
  /** Texte du verdict du profil choisi (verdicts calculés par le serveur ; aucun recalcul ici). */
  TIO.expertChart.verdictText = function (res, profile) {
    const dd = res && res.drawdown; if (!dd) return '';
    const m = dd.strategyMeasure, p = (v) => F.pct(v, 1);
    const head = 'Drawdown max ' + p(m.maxPct) + (m.troughDay ? ' le ' + F.dayLong(m.troughDay) : '');
    const v = profile && dd.verdicts.find((x) => x.profile === profile);
    if (!v) return head + ' · choisissez un profil pour comparer au plafond';
    return head + ', plafond ' + PROFILE_LABELS[v.profile] + ' ' + p(v.capPct) + ' : ' + (v.respected ? 'respecté' : 'dépassé le ' + F.dayLong(v.firstBreachDay) + ' (jusqu\'à ' + F.num(v.maxOverrunPts, 1) + ' pts au-delà)');
  };
})(window);
