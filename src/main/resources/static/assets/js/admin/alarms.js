/* Rendu partagé des alarmes du Docteur (onglets Diagnostic = SYSTEM et Stratégie = STRATEGY) : badge de gravité, carte d'alarme, actions, contrôles par famille. */
(function () {
  'use strict';
  const core = window.AdminCore;
  if (!core) { return; }
  const { el, byId } = core;

  const SNOOZE_HOURS = [1, 24, 168];
  const SEV_CLASS = { OK: 'success', INFO: 'info', WARN: 'warning', CRIT: 'danger', UNKNOWN: 'secondary' };
  const sev = (s) => el('span', { class: 'badge text-bg-' + (SEV_CLASS[s] || 'secondary'), text: s });

  /** Pastille d'onglet : CRIT + WARN ouvertes (INFO jamais comptée), rouge s'il y a un CRIT, masquée à 0. */
  function setTabBadge(id, crit, warn) {
    const tab = byId(id);
    if (!tab) { return; }
    const n = crit + warn;
    tab.className = 'badge text-bg-' + (crit > 0 ? 'danger' : 'warning') + (n === 0 ? ' d-none' : '');
    tab.textContent = n;
  }

  /** Contrôles à un sujet par clé, affichés en une seule brique : checkId → nom de l'unité comptée. */
  const AGGREGATED = { KEY_REJECTED: 'clés acceptées' };
  const RANK = ['OK', 'INFO', 'UNKNOWN', 'WARN', 'CRIT'];

  /** Une brique par contrôle agrégé : pire statut, compteur, puis le détail des seuls sujets hors OK. */
  function aggregate(results) {
    const groups = new Map();
    const rows = [];
    results.forEach((r) => {
      if (!AGGREGATED[r.checkId]) { rows.push(r); return; }
      if (!groups.has(r.checkId)) { groups.set(r.checkId, []); rows.push(r.checkId); }
      groups.get(r.checkId).push(r);
    });
    return rows.map((row) => {
      if (typeof row !== 'string') { return row; }
      const all = groups.get(row);
      const bad = all.filter((r) => r.status !== 'OK');
      const worst = all.reduce((w, r) => (RANK.indexOf(r.status) > RANK.indexOf(w) ? r.status : w), 'OK');
      const count = (all.length - bad.length) + '/' + all.length + ' ' + AGGREGATED[row];
      return { family: all[0].family, label: all[0].label, status: worst,
        message: [count, ...bad.map((r) => r.subject + ' : ' + r.message)].join(' · ') };
    });
  }

  function renderChecks(box, results, emptyText) {
    const families = new Map();
    aggregate(results || []).forEach((r) => {
      if (!families.has(r.family)) { families.set(r.family, []); }
      families.get(r.family).push(r);
    });
    if (!families.size) { box.replaceChildren(core.empty(emptyText)); return; }
    box.replaceChildren(...[...families.entries()].map(([fam, rows]) => el('div', null,
      el('div', { class: 'dr-fam fw-bold text-uppercase text-muted', text: fam }),
      el('div', { class: 'dr-checks' }, rows.map((r) => el('div', { class: 'dr-check' },
        el('div', { class: 'd-flex align-items-center gap-2' }, sev(r.status),
          el('span', { class: 'fw-semibold', text: r.label }),
          r.subject && r.subject !== '-' ? el('span', { class: 'text-muted small', text: r.subject }) : null),
        r.message ? el('div', { class: 'dr-msg text-muted', text: r.message }) : null))))));
  }

  /** @param act (bouton, chemin, corps) => Promise : appelé par les boutons Acquitter / Reporter, recharge l'onglet appelant. */
  function alarmActions(a, act) {
    if (a.state === 'RESOLVED') { return null; }
    const wrap = el('div', { class: 'dr-actions' });
    if (a.state === 'ACTIVE') {
      const ack = el('button', { type: 'button', class: 'btn btn-outline-primary', text: 'Acquitter' });
      ack.addEventListener('click', () => {
        const comment = window.prompt('Commentaire (facultatif)', '');
        if (comment === null) { return; }
        act(ack, '/api/admin/doctor/alarms/' + a.id + '/ack', { comment });
      });
      wrap.append(ack);
    }
    wrap.append(el('span', { class: 'text-muted small ms-1', text: 'Reporter' }));
    SNOOZE_HOURS.forEach((h) => {
      const b = el('button', { type: 'button', class: 'btn btn-outline-secondary', text: h < 24 ? h + ' h' : (h / 24) + ' j' });
      b.addEventListener('click', () => act(b, '/api/admin/doctor/alarms/' + a.id + '/snooze', { hours: h, comment: '' }));
      wrap.append(b);
    });
    return wrap;
  }

  function alarmCard(a, act) {
    const range = core.fmtDate(a.firstSeen) + ' → ' + core.fmtDate(a.lastSeen) + ' UTC';
    let state = a.state === 'ACKED' ? 'Acquittée' : (a.state === 'RESOLVED' ? 'Résolue' : 'Active');
    if (a.state === 'ACKED') {
      state += (a.ackedBy ? ' par ' + a.ackedBy : '') + (a.snoozeUntil ? ' · reportée jusqu\'au ' + core.fmtDate(a.snoozeUntil) : '');
    }
    return el('div', { class: 'dr-alarm sev-' + a.severity + ' st-' + a.state },
      el('div', { class: 'dr-main' },
        el('div', { class: 'd-flex align-items-center gap-2 flex-wrap' }, sev(a.severity),
          el('span', { class: 'dr-title', text: a.checkId + ' · ' + a.subject }),
          el('span', { class: 'badge text-bg-light border', text: state })),
        el('div', { class: 'dr-msg', text: a.message || '' }),
        el('div', { class: 'dr-meta', text: range + ' · ' + a.occurrences + ' occurrence(s)' + (a.ackComment ? ' · « ' + a.ackComment + ' »' : '') })),
      alarmActions(a, act));
  }

  window.AdminAlarms = { SEV_CLASS, sev, setTabBadge, renderChecks, alarmCard };
})();
