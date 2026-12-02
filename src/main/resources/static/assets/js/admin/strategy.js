/* Onglet Stratégie (alarmes STRATEGY) : déroulement de la stratégie, pas une panne. GET /api/admin/doctor (rapport), /alarms?category=STRATEGY ; POST /run, /alarms/{id}/ack|snooze. Rendu partagé : alarms.js ; la pastille de l'onglet est maintenue par doctor.js (polling 60 s). */
(function () {
  'use strict';
  const core = window.AdminCore;
  if (!core) { return; }
  const { api, run, byId } = core;
  const { setTabBadge, renderChecks, alarmCard } = window.AdminAlarms;

  const strategyResults = (report) => (report.results || []).filter((r) => r.category === 'STRATEGY');

  function render(report) {
    byId('adm-strategy-counts').textContent = report.runAt
      ? 'Dernière passe : ' + core.fmtDate(report.runAt) + ' UTC · ' + report.strategyCrit + ' CRIT, ' + report.strategyWarn + ' WARN, ' + report.strategyInfo + ' INFO ouvertes'
      : 'Aucune passe';
    setTabBadge('adm-strategy-badge', report.strategyCrit, report.strategyWarn);
    renderChecks(byId('adm-strategy-checks'), strategyResults(report), 'Aucun résultat (première passe en attente).');
  }

  async function act(button, path, body) {
    await run(button, async () => { await api('POST', path, body); await load(); document.dispatchEvent(new CustomEvent('tio:alarms-changed')); });
  }

  async function loadAlarms() {
    const all = byId('adm-strategy-showresolved').checked;
    const list = await api('GET', '/api/admin/doctor/alarms?category=STRATEGY' + (all ? '&state=ALL' : ''));
    byId('adm-strategy-alarms').replaceChildren(...(list.length ? list.map((a) => alarmCard(a, act))
      : [core.empty('Aucune alarme de stratégie ouverte.')]));
  }

  async function load() {
    render(await api('GET', '/api/admin/doctor'));
    await loadAlarms();
  }

  const reload = () => run(null, load);

  byId('adm-strategy-run').addEventListener('click', (e) => run(e.currentTarget, async () => {
    render(await api('POST', '/api/admin/doctor/run'));
    await loadAlarms();
  }));
  byId('adm-strategy-showresolved').addEventListener('change', () => run(null, loadAlarms));

  core.register('strategy', { load: reload, show: reload });
})();
