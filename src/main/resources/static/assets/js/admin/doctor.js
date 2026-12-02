/* Onglet Diagnostic (alarmes SYSTEM) : GET /api/admin/doctor (rapport), /alarms?category=SYSTEM, /jobs ; POST /run, /alarms/{id}/ack|snooze. Observateur uniquement. Rendu partagé : alarms.js. Maintient aussi la pastille de l'onglet Stratégie. */
(function () {
  'use strict';
  const core = window.AdminCore;
  if (!core) { return; }
  const { el, api, run, byId } = core;

  const JOBS_PAGE_SIZE = 15;
  const REFRESH_MS = 60000;
  let jobsPage = 0;
  let timer = null;

  const { SEV_CLASS, setTabBadge, renderChecks, alarmCard } = window.AdminAlarms;
  const JOB_CLASS = { OK: 'success', PARTIAL: 'warning', FAILED: 'danger' };

  function renderBadge(report) {
    const worst = byId('adm-doctor-worst');
    worst.className = 'badge text-bg-' + (SEV_CLASS[report.worst] || 'secondary');
    worst.textContent = report.worst;
    byId('adm-doctor-runat').textContent = report.runAt ? 'Dernière passe : ' + core.fmtDate(report.runAt) + ' UTC · ' + report.activeCrit + ' CRIT, ' + report.activeWarn + ' WARN ouvertes' : 'Aucune passe';
    setTabBadge('adm-doctor-badge', report.activeCrit, report.activeWarn);
    setTabBadge('adm-strategy-badge', report.strategyCrit, report.strategyWarn);
  }

  const systemResults = (report) => (report.results || []).filter((r) => r.category === 'SYSTEM');
  const showChecks = (report) => renderChecks(byId('adm-doctor-checks'), systemResults(report), 'Aucun résultat (première passe en attente).');

  async function act(button, path, body) {
    await run(button, async () => { await api('POST', path, body); await load(); document.dispatchEvent(new CustomEvent('tio:alarms-changed')); });
  }

  async function loadAlarms() {
    const all = byId('adm-doctor-showresolved').checked;
    const list = await api('GET', '/api/admin/doctor/alarms?category=SYSTEM' + (all ? '&state=ALL' : ''));
    byId('adm-doctor-alarms').replaceChildren(...(list.length ? list.map((a) => alarmCard(a, act))
      : [core.empty('Aucune alarme ouverte.')]));
  }

  async function loadJobs() {
    const d = await api('GET', '/api/admin/doctor/jobs?page=' + jobsPage + '&size=' + JOBS_PAGE_SIZE);
    byId('adm-doctor-jobs').replaceChildren(...(d.items.length ? d.items.map((j) => el('tr', null,
      el('td', { text: core.fmtDate(j.startedAt) }), el('td', { text: j.jobName }), el('td', { text: j.trigger }),
      el('td', null, el('span', { class: 'badge text-bg-' + (JOB_CLASS[j.status] || 'secondary'), text: j.status })),
      el('td', { text: j.durationMs + ' ms' }), el('td', { text: j.errors }),
      el('td', { class: 'small', text: j.errorMessage || j.summary || '' })))
      : [el('tr', null, el('td', { colspan: 7 }, core.empty('Aucun job journalisé.')))]));
    const pages = Math.max(1, Math.ceil(d.total / d.size));
    byId('adm-doctor-jobs-page').textContent = 'Page ' + (d.page + 1) + ' / ' + pages;
    byId('adm-doctor-jobs-prev').disabled = d.page <= 0;
    byId('adm-doctor-jobs-next').disabled = d.page + 1 >= pages;
  }

  async function load() {
    const report = await api('GET', '/api/admin/doctor');
    renderBadge(report);
    showChecks(report);
    await Promise.all([loadAlarms(), loadJobs()]);
  }

  const reload = () => run(null, load);

  byId('adm-doctor-run').addEventListener('click', (e) => run(e.currentTarget, async () => {
    const report = await api('POST', '/api/admin/doctor/run');
    renderBadge(report);
    showChecks(report);
    await Promise.all([loadAlarms(), loadJobs()]);
  }));
  byId('adm-doctor-showresolved').addEventListener('change', () => run(null, loadAlarms));
  byId('adm-doctor-jobs-prev').addEventListener('click', () => { jobsPage = Math.max(0, jobsPage - 1); run(null, loadJobs); });
  byId('adm-doctor-jobs-next').addEventListener('click', () => { jobsPage += 1; run(null, loadJobs); });

  /* Badge d'onglet maintenu à jour même quand l'onglet n'est pas ouvert. */
  async function pollBadge() {
    try { renderBadge(await api('GET', '/api/admin/doctor')); } catch (e) { /* silencieux */ }
  }
  timer = setInterval(pollBadge, REFRESH_MS);
  pollBadge();

  core.register('doctor', { load: reload, show: reload });
})();
