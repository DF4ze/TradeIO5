/* Journal : une carte repliable par jour (le plus récent déployé), une ligne par lien (actif × exchange) avec la décision, l'état de la
 * stratégie (attente d'un trailing-stop, verrou jusqu'à Down2, cooldown...), le montant prévu et l'alerte. Le détail (ordres, frais,
 * pourquoi ce montant, audit) s'ouvre dans une info-bulle (PC) ou une feuille en bas d'écran (mobile). Filtres côté navigateur. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui, F = TIO.fmt;
  const PERIODS = [{ value: '7', label: '7 j' }, { value: '30', label: '30 j' }, { value: '90', label: '90 j' }];
  const STATE_KINDS = [['MOON_ACTIVE', 'To the moon actif'], ['SELL_TRAILING', 'Trailing-stop de vente'], ['COOLDOWN', 'Cooldown'],
    ['LOCKED_UNTIL_DOWN2', 'Attente sous Down2'], ['BUY_TRAILING', "Trailing-stop d'achat"], ['WATCHING', 'En surveillance']];
  const WAITING = new Set(['MOON_ACTIVE', 'SELL_TRAILING', 'COOLDOWN', 'LOCKED_UNTIL_DOWN2', 'BUY_TRAILING']);

  const { isoDay, num, buildDays, totals, isSim, planProblem } = TIO.journalCore;
  const plural = (n, one, many) => n + ' ' + (n > 1 ? many : one);

  const stateText = TIO.stateText;

  /** Puces du réel, une par catégorie ; toute la simulation tient dans une seule puce. */
  function summary(day) {
    const real = day.rows.filter((r) => !isSim(r)), sim = day.rows.filter(isSim);
    const count = (f) => real.filter(f).length;
    const traded = (rows, side) => rows.filter((r) => r.flow && r.flow.side === side && r.flow.amount > 0).length;
    const buys = traded(real, 'BUY'), sells = traded(real, 'SELL'), blocked = count((r) => r.action === 'BLOCKED');
    const waiting = count((r) => r.action === 'NONE' && r.state && WAITING.has(r.state.kind));
    const idle = count((r) => r.action === 'NONE' && !(r.state && WAITING.has(r.state.kind)));
    const alerts = count((r) => r.alert && r.alert.kind === 'down'), warns = count((r) => r.alert && r.alert.kind !== 'down');
    const simBuys = traded(sim, 'BUY'), simSells = traded(sim, 'SELL'), simBlocked = sim.filter((r) => r.action === 'BLOCKED').length;
    const simText = [simBuys ? plural(simBuys, 'achat', 'achats') : '', simSells ? plural(simSells, 'vente', 'ventes') : '',
      simBlocked ? plural(simBlocked, 'bloqué', 'bloqués') : ''].filter(Boolean).join(' · ');
    return [buys ? ui.chip(plural(buys, 'achat', 'achats'), 'ok') : null, sells ? ui.chip(plural(sells, 'vente', 'ventes'), 'down') : null,
      blocked ? ui.chip(plural(blocked, 'bloqué', 'bloqués'), 'warn') : null, waiting ? ui.chip(waiting + ' en attente', 'accent') : null,
      idle ? ui.chip(idle + ' rien à faire', 'plain') : null, warns ? ui.chip(plural(warns, 'avertissement', 'avertissements'), 'warn') : null,
      alerts ? ui.chip(plural(alerts, 'alerte', 'alertes'), 'down') : null,
      sim.length ? ui.chip('Simu : ' + (simText || 'rien à faire'), 'sim') : null];
  }

  // ---------- totaux ----------
  const feeUsd = (v) => (v > 0 && v < 0.01 ? F.num(v, 4) + ' $' : F.usd(v));
  const feeText = (fee, pct, sim) => (sim ? '≈ ' : '') + feeUsd(fee) + (pct !== null ? ' · ' + F.pct(pct, 2) : '');
  const figure = (cls, label, value) => h('span', { class: 'jr-fig ' + cls }, h('span', { class: 'jr-fig-lbl' }, label), h('span', { class: 'jr-money' }, value));
  /** Une ligne par mode (Réel / Simu) : acheté, vendu, frais ($ et % du volume échangé). */
  function totalsNode(rows) {
    const list = totals(rows);
    if (!list.length) return null;
    return h('div', { class: 'jr-totals' }, list.map((t) => h('div', { class: 'jr-total' + (t.sim ? ' jr-total--sim' : '') },
      h('span', { class: 'jr-total-mode' }, t.sim ? 'Simu' : 'Réel'),
      t.buy > 0 ? figure('jr-fig--buy', '▲ Acheté', F.usd(t.buy)) : null,
      t.sell > 0 ? figure('jr-fig--sell', '▽ Vendu', F.usd(t.sell)) : null,
      figure('jr-fig--fee', 'Frais', feeText(t.fee, t.pct, t.sim) + (t.partialFee ? ' (partiel)' : '')))));
  }

  // ---------- détail d'une ligne ----------
  function stepLine(s) {
    const done = s.status === 'FILLED' || s.status === 'PARTIAL';
    const amount = num(s.quoteAmount) > 0 ? h('span', null, F.usd(num(s.quoteAmount))) : num(s.sz) > 0 ? h('span', null, F.qty(num(s.sz)))
      : s.rank > 1 ? h('span', { class: 'muted' }, 'selon la jambe précédente') : null;
    return h('div', { class: 'row small' }, ui.chip(TIO.labels.step[s.status] || s.status, TIO.statusKind(s.status)),
      h('span', { class: 'num' }, (s.side === 'SELL' ? '▽ ' : '▲ ') + s.instId), amount,
      done ? h('span', { class: 'muted' }, F.qty(Number(s.filledSz)) + ' @ ' + F.price(Number(s.avgFillPx))) : null,
      TIO.isNum(Number(s.feeAmount)) && s.feeAmount !== null ? h('span', { class: 'muted' }, 'frais ' + F.num(Number(s.feeAmount), 4) + ' ' + (s.feeCurrency || '')) : null,
      s.realSlippagePct !== null && s.realSlippagePct !== undefined ? h('span', { class: 'muted' }, 'slippage ' + F.pct(Number(s.realSlippagePct), 2)) : null,
      s.lastError ? h('span', { class: 'down' }, s.lastError) : null);
  }
  function eventsBlock(plan) {
    const box = h('div', { class: 'stack' });
    const d = h('details', null, h('summary', { class: 'small' }, 'Audit (évènements)'), box);
    let loaded = false;
    d.addEventListener('toggle', () => {
      if (!d.open || loaded) return;
      loaded = true;
      ui.load(box, () => TIO.get('/api/rainbow-live/execution-plans/' + plan.id + '/events'), (page) => (page.items && page.items.length
        ? h('div', { class: 'list' }, page.items.map((e) => h('div', { class: 'item small' }, h('span', { class: 'num', style: { width: '90px' } }, F.dateTime(e.createdAt)), h('strong', null, e.type), h('span', { class: 'muted', style: { 'overflow-wrap': 'anywhere' } }, String(e.payload || '').slice(0, 300)))))
        : ui.empty('Aucun évènement')));
    });
    return d;
  }
  const ficheHref = (row) => TIO.href('/app/assets/' + encodeURIComponent(row.symbol) + (row.walletId ? '?wallet=' + encodeURIComponent(row.walletId) : ''));
  const usd = (v) => F.usd(num(v));
  /** Carry repris / reporté : « Carry 8,00 $ + achat du jour 8,00 $ = 16,00 $ », reste reporté, et reset du lien. */
  function carryBlock(row, day) {
    const pa = row.planAsset;
    if (!pa || !(num(pa.carryInUsd) > 0 || num(pa.carryOutUsd) > 0)) return null;
    const lines = [];
    if (num(pa.carryInUsd) > 0) {
      const today = row.amount !== null && row.amount !== undefined ? row.amount : (row.wanted || 0) - num(pa.carryInUsd);
      lines.push(h('div', null, h('strong', null, 'Carry repris : '), usd(pa.carryInUsd) + ' + achat du jour ' + usd(today) + ' = ' + usd(num(pa.carryInUsd) + today)));
    }
    if (num(pa.carryOutUsd) > 0) {
      lines.push(h('div', null, h('strong', null, 'Reporté au prochain achat : '), usd(pa.carryOutUsd)));
    }
    return h('div', { class: 'small' }, h('span', { class: 'carry', 'aria-hidden': 'true' }), lines,
      h('div', { class: 'muted' }, 'Un achat sous le minimum du provider, ou non dépensé en entier (plafond, arrondi au lot), est reporté au jour suivant.'),
      row.bindingId ? h('div', null, ui.resetCarryButton(row.bindingId, () => g.location.reload())) : null);
  }
  /** Petit texte gris sous le montant : volonté du jour + carry = volonté totale, limite éventuelle → achat réel, reporté au prochain achat. */
  function amountNotes(row) {
    const pa = row.planAsset, i = row.incident;
    const cin = num(row.carryIn), cout = pa ? num(pa.carryOutUsd) : 0;
    if (row.wanted === null || row.wanted === undefined || !(cin > 0 || i || cout > 0)) return null;
    const day = row.amount !== null && row.amount !== undefined ? row.amount : row.wanted - cin;
    const lines = [cin > 0 ? usd(day) + ' du jour + ' + usd(cin) + ' de carry = ' + usd(row.wanted) + ' voulus' : usd(row.wanted) + ' voulus'];
    if (i) lines.push((i.cap !== null ? 'plafond de ' + usd(i.cap) + ' sur ' + usd(i.wanted) + ' atteint' : i.label === 'Plafond atteint' ? 'plafond atteint sur ' + usd(i.wanted) : 'exécution partielle sur ' + usd(i.wanted)) + ' → ' + usd(i.spent) + ' acheté');
    if (cout > 0) lines.push('report de ' + usd(cout) + ' en carry');
    return h('div', { class: 'muted small' }, lines.map((l) => h('div', null, l)));
  }
  /** Incident à l'achat alors qu'un ordre est passé (plafond atteint, exécution partielle) : orange, avec voulu / plafond / dépensé. */
  function incidentBlock(row) {
    const i = row.incident;
    if (!i) return null;
    return h('div', { class: 'warn small' }, h('strong', null, i.label + ' : '),
      'voulu ' + F.usd(i.wanted) + (i.cap !== null ? ', plafond par ordre ' + F.usd(i.cap) : '') + ', dépensé ' + F.usd(i.spent)
      + '. Reste ' + F.usd(i.rest) + (i.carried > 0 ? ', reporté au prochain achat.' : ', non reporté.'));
  }
  function detailNode(row, day) {
    const pa = row.planAsset, st = stateText(row.state), plan = row.plan;
    return h('div', { class: 'stack' },
      h('div', { class: 'row' }, ui.coin(row.symbol), h('strong', null, row.symbol), row.exchange ? ui.providerTag(row.exchange) : null, h('span', { class: 'muted small' }, F.dayLong(day.day))),
      h('div', null, h('a', { class: 'btn', href: ficheHref(row) }, 'Voir sur la courbe →')),
      st ? h('div', { class: 'small' }, h('strong', null, st.label), h('div', { class: 'muted' }, st.detail)) : null,
      row.alert ? h('div', { class: 'warn small' }, row.alert.label + (pa && TIO.isNum(num(pa.costPct)) ? ' · coût du chemin ' + F.pct(num(pa.costPct), 2) : '')) : null,
      carryBlock(row, day),
      incidentBlock(row),
      pa && pa.simulated ? h('div', { class: 'muted small' }, 'Simulation : le plan est chiffré comme un vrai, mais rien n\'est envoyé à l\'exchange.') : null,
      pa && pa.warning ? h('div', { class: 'warn small' }, pa.warning) : null,
      pa && pa.steps && pa.steps.length ? h('div', { class: 'stack' }, h('strong', { class: 'small' }, 'Ordres'), pa.steps.map(stepLine)) : null,
      row.decision && (row.decision.action === 'BUY' || row.decision.action === 'SELL') ? h('details', null, h('summary', { class: 'small' }, 'Pourquoi ce montant ?'), h('div', { class: 'stack' }, TIO.explain.why(row.symbol, row.decision, TIO.walletName(row.wallet) || TIO.providerName(row.exchange) || null, row.planAsset))) : null,
      plan ? eventsBlock(plan) : null);
  }

  // ---------- rendu ----------
  function rowNode(row, day) {
    const st = stateText(row.state);
    const decisionChip = row.action === 'BUY' ? ui.chip('▲ Achat', 'ok') : row.action === 'SELL' ? ui.chip('▽ Vente', 'down')
      : row.action === 'BLOCKED' ? ui.chip('Bloqué', 'warn') : ui.chip('Rien à faire', 'plain');
    const out = row.planAsset && row.planAsset.outcome;
    const sim = row.planAsset && row.planAsset.simulated;
    const carry = row.planAsset && ui.carryLabel(row.planAsset.carryInUsd, row.planAsset.carryOutUsd);
    const outChip = out === 'DISABLED' ? ui.chip('Désactivé', 'warn') : sim ? ui.chip('Simulation', 'sim') : out === 'OK' ? ui.chip('Prêt', 'ok') : null;
    const info = h('button', { class: 'btn jr-info', type: 'button', 'aria-label': 'Détail ' + row.symbol + (row.exchange ? ' ' + TIO.providerName(row.exchange) : '') }, 'ⓘ');
    info.addEventListener('click', () => TIO.ui.bubble(info, detailNode(row, day), 'Détail ' + row.symbol));
    return h('div', { class: 'jr-row' },
      h('div', { class: 'jr-asset' },
        h('a', { class: 'jr-coin', href: ficheHref(row), tabindex: '-1', 'aria-hidden': 'true' }, ui.coin(row.symbol)),
        h('div', { class: 'jr-asset-txt' },
          h('a', { class: 'jr-link', href: ficheHref(row), title: 'Voir ' + row.symbol + ' sur la courbe' }, h('strong', null, row.symbol)),
          row.exchange ? null : h('span', { class: 'muted small' }, TIO.walletName(row.wallet) || F.dash))),
      h('div', { class: 'jr-dec' }, decisionChip, outChip, carry ? ui.chip(carry, 'accent') : null),
      h('div', { class: 'jr-state' }, st ? h('span', { class: 'jr-dot jr-dot--' + st.tone, 'aria-hidden': 'true' }) : null,
        st ? h('div', null, h('strong', null, st.label), h('div', { class: 'muted small' }, st.detail)) : h('span', { class: 'muted' }, F.dash)),
      h('div', { class: 'jr-amt num' }, row.effective !== null && row.effective !== undefined
        ? [h('div', { class: 'jr-money ' + (row.action === 'BUY' ? 'jr-money--buy' : row.action === 'SELL' ? 'jr-money--sell' : '') }, F.usd(row.effective)), amountNotes(row)]
        : h('span', { class: 'muted' }, F.dash),
        row.flow ? h('div', { class: 'jr-fee' }, 'Frais ' + feeText(row.flow.fee, row.flow.amount > 0 ? row.flow.fee / row.flow.amount * 100 : null, row.flow.sim)) : null),
      h('div', { class: 'jr-alert' }, row.alert ? ui.chip(row.alert.label, row.alert.kind) : null, info));
  }
  /** Lignes regroupées par provider, avec l'en-tête « xgrp » des Réglages (Actifs et exchanges). */
  const isOff = (r) => !!(r.planAsset && (r.planAsset.simulated || r.planAsset.outcome === 'DISABLED'));
  function providerGroups(rows, day) {
    const groups = new Map();
    rows.forEach((r) => { const k = r.exchange || ''; if (!groups.has(k)) groups.set(k, []); groups.get(k).push(r); });
    const name = (k) => (k ? TIO.providerName(k) : 'Autre');
    return [...groups.entries()].sort((a, b) => (!a[0] ? 1 : !b[0] ? -1 : name(a[0]).localeCompare(name(b[0])))).map(([k, list]) =>
      h('section', { class: 'xgrp', 'aria-label': name(k) },
        h('div', { class: 'xgrp-head jr-grp-head' }, h('span', null, name(k)), h('span', { class: 'muted small' }, plural(list.length, 'actif', 'actifs')), totalsNode(list)),
        h('div', { class: 'jr-rows jr-rows--grp' }, list.map((r) => rowNode(r, day)))));
  }
  function dayNode(day, rows, open, onToggle) {
    const p = day.plan;
    const head = h('summary', { class: 'jr-day-head' }, h('span', { class: 'chev', 'aria-hidden': 'true' }, '▸'), h('span', { class: 'num value-md' }, F.day(day.day)),
      planProblem(p) ? ui.chip(TIO.labels.plan[p.status] || p.status, TIO.statusKind(p.status)) : null, p && p.mode && p.mode !== 'LIVE' ? ui.chip(p.mode, 'plain') : null,
      h('span', { class: 'jr-sum' }, summary(day)), totalsNode(day.rows));
    const body = h('div', { class: 'fold-body jr-body' },
      planProblem(p) && p.expiresAt ? h('div', { class: 'muted small' }, (p.status === 'EXPIRED' ? 'Expiré ' : 'Expire ') + F.dateTime(p.expiresAt)) : null,
      TIO.planMessages(p && p.blockReason).concat(TIO.planMessages(p && p.executionBlockReason).filter((m) => !(p && p.blockReason && p.blockReason.includes(m.code))))
        .map((m) => h('div', { class: (m.kind === 'down' ? 'down' : 'warn') + ' small' }, (m.kind === 'down' ? '⛔ ' : '⚠️ ') + m.text.charAt(0).toUpperCase() + m.text.slice(1) + '.')),
      rows.length ? providerGroups(rows, day) : h('div', { class: 'muted small' }, 'Aucune ligne ne correspond aux filtres.'));
    const d = h('details', { class: 'fold jr-day card', id: 'jour-' + day.day, open: open ? true : null }, head, body);
    d.addEventListener('toggle', () => onToggle(day.day, d.open));
    return d;
  }

  TIO.start(function (root) {
    const f = { days: '30', asset: '', provider: '', state: '', alertsOnly: false, hideIdle: false, hideOff: false };
    const opened = new Map();
    const asked = new URLSearchParams(g.location.search).get('day');   // lien depuis le widget de l'Accueil
    const wanted = asked && /^\d{4}-\d{2}-\d{2}$/.test(asked) ? asked : null;
    if (wanted) {
      opened.set(wanted, true);
      const age = Math.ceil((Date.now() - new Date(wanted + 'T00:00:00Z').getTime()) / 86400000);
      f.days = age > 30 ? '90' : '30';
    }
    let model = [];
    const list = h('div', { class: 'stack' });
    const selects = h('div', { class: 'jr-selects' });
    const select = (label, options, key) => {
      const el = h('select', null, options.map((o) => h('option', { value: o[0] }, o[1])));
      el.addEventListener('change', () => { f[key] = el.value; paint(); });
      return ui.field(label, el);
    };
    const paintSelects = (bindings) => TIO.mount(selects,
      select('Actif', [['', 'Tous']].concat([...new Set(bindings.map((b) => b.assetSymbol))].map((s) => [s, s])), 'asset'),
      select('Provider', [['', 'Tous']].concat([...new Set(bindings.map((b) => b.exchange).filter(Boolean))].map((s) => [s, TIO.providerName(s)])), 'provider'),
      select('État', [['', 'Tous']].concat(STATE_KINDS), 'state'));
    function paint() {
      TIO.ui.closeBubble();
      const none = !f.asset && !f.provider && !f.state && !f.alertsOnly && !f.hideIdle && !f.hideOff;
      const keep = (r) => (!f.asset || r.symbol === f.asset) && (!f.provider || r.exchange === f.provider) && (!f.state || (r.state && r.state.kind === f.state))
        && (!f.alertsOnly || r.alert) && (!f.hideIdle || r.action !== 'NONE' || r.alert) && (!f.hideOff || !isOff(r));
      const shown = model.map((d, i) => ({ d, i, rows: d.rows.filter(keep) })).filter((x) => none || x.rows.length);
      TIO.mount(list, shown.length ? shown.map((x) => dayNode(x.d, x.rows, opened.has(x.d.day) ? opened.get(x.d.day) : !wanted && x.i === 0, (k, v) => opened.set(k, v)))
        : ui.empty('Aucune ligne', 'Rien ne correspond à ces filtres sur la période.'));
    }
    const box = h('div');
    const load = () => ui.load(box, () => {
      const range = TIO.qs({ from: isoDay(-Number(f.days)), to: isoDay(0) });
      return Promise.all([TIO.get('/api/rainbow-live/execution-plans' + range), TIO.get('/api/rainbow-live/decisions' + range),
        TIO.safe(TIO.get('/api/rainbow-live/bindings'), [])]).then(([plans, decisions, bindings]) => {
        model = buildDays(plans, decisions, bindings);
        paintSelects(bindings);
        return model;
      });
    }, () => { paint(); setTimeout(() => { const el = wanted && document.getElementById('jour-' + wanted); if (el) el.scrollIntoView({ block: 'start' }); }, 0); return list; });
    const toggle = (label, key) => {
      const b = h('button', { class: 'pchip', type: 'button', 'aria-pressed': String(f[key]) }, label);
      b.addEventListener('click', () => { f[key] = !f[key]; b.setAttribute('aria-pressed', String(f[key])); paint(); });
      return b;
    };
    const filters = h('div', { class: 'card stack' }, h('div', { class: 'row row--between' },
      h('div', { class: 'chips' }, toggle('Alertes seulement', 'alertsOnly'), toggle('Masquer « Rien à faire »', 'hideIdle'), toggle('Masquer simulation / désactivés', 'hideOff')),
      ui.periods(PERIODS, f.days, (v) => { f.days = v; load(); })), selects);
    load();
    TIO.mount(root, ui.pageHeader('Journal'), ui.demoBanner(), ui.alerts(), filters, box);
  });
})(window);
