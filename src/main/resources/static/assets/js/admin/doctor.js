/* Onglet Diagnostic (alarmes SYSTEM) : GET /api/admin/doctor (rapport), /alarms?category=SYSTEM, /jobs/summary, /jobs?job= ; POST /run, /alarms/{id}/ack|snooze. Observateur uniquement. Rendu partagé : alarms.js. Maintient aussi la pastille de l'onglet Stratégie. */
(function () {
  'use strict';
  const core = window.AdminCore;
  if (!core) { return; }
  const { el, api, run, byId } = core;

  const JOBS_PAGE_SIZE = 10;
  const REFRESH_MS = 60000;
  /** Job déplié (un au plus) -> page d'historique affichée. */
  const openJobs = new Map();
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

  const jobBadge = (status) => el('span', { class: 'badge text-bg-' + (JOB_CLASS[status] || 'secondary'), text: status });
  const fmtDuration = (ms) => (ms < 1000 ? ms + ' ms' : (ms / 1000).toFixed(1).replace('.', ',') + ' s');
  const runTitle = (j) => core.fmtDate(j.startedAt) + ' · ' + j.status + ' · ' + fmtDuration(j.durationMs);

  /** Historique paginé d'un job déplié ; la page courante est conservée dans openJobs. */
  async function loadHistory(name, box) {
    const page = openJobs.get(name) || 0;
    const d = await api('GET', '/api/admin/doctor/jobs?job=' + encodeURIComponent(name) + '&page=' + page + '&size=' + JOBS_PAGE_SIZE);
    const pages = Math.max(1, Math.ceil(d.total / d.size));
    const nav = (label, target, disabled) => {
      const b = el('button', { type: 'button', class: 'btn btn-sm btn-outline-secondary', text: label });
      b.disabled = disabled;
      b.addEventListener('click', () => { openJobs.set(name, target); run(b, () => loadHistory(name, box)); });
      return b;
    };
    box.replaceChildren(
      el('div', { class: 'table-responsive' }, el('table', { class: 'table table-sm align-middle' },
        el('thead', null, el('tr', null, ['Début (UTC)', 'Déclencheur', 'Statut', 'Durée', 'Erreurs', 'Détail'].map((t) => el('th', { text: t })))),
        el('tbody', null, d.items.map((j) => el('tr', null,
          el('td', { text: core.fmtDate(j.startedAt) }), el('td', { text: j.trigger }), el('td', null, jobBadge(j.status)),
          el('td', { text: fmtDuration(j.durationMs) }), el('td', { text: j.errors }),
          el('td', { text: j.errorMessage || j.summary || '' })))))),
      pages > 1 ? el('div', { class: 'dr-job-nav d-flex align-items-center gap-2' },
        nav('Plus récentes', page - 1, page <= 0),
        el('span', { class: 'small', text: 'Page ' + (page + 1) + ' / ' + pages }),
        nav('Plus anciennes', page + 1, page + 1 >= pages)) : '');
  }

  /** Un seul job déplié à la fois. */
  function closeAll() {
    openJobs.clear();
    const box = byId('adm-doctor-jobs');
    box.querySelectorAll('.dr-job-hist').forEach((h) => h.classList.add('d-none'));
    box.querySelectorAll('.dr-job-row').forEach((r) => r.setAttribute('aria-expanded', 'false'));
  }

  function jobItem(s) {
    const history = el('div', { class: 'dr-job-hist d-none' });
    const row = el('button', { type: 'button', class: 'dr-job-row', 'aria-expanded': 'false' },
      el('span', null, el('div', { class: 'dr-job-name', text: s.jobName }),
        el('div', { class: 'text-muted small', text: s.runs24h + ' run(s) / 24 h · ' + s.issues7d + ' en défaut / 7 j' })),
      el('span', { class: 'dr-strip', 'aria-hidden': 'true' },
        s.recent.slice().reverse().map((j) => el('i', { class: 'st-' + j.status, title: runTitle(j) }))),
      el('span', null, el('div', { text: core.fmtDate(s.last.startedAt) }),
        el('div', { class: 'text-muted small', text: fmtDuration(s.last.durationMs) })),
      el('span', null, jobBadge(s.last.status)));
    const show = (open) => {
      history.classList.toggle('d-none', !open);
      row.setAttribute('aria-expanded', String(open));
    };
    row.addEventListener('click', () => {
      if (openJobs.has(s.jobName)) { openJobs.delete(s.jobName); show(false); return; }
      closeAll();
      openJobs.set(s.jobName, 0);
      show(true);
      run(null, () => loadHistory(s.jobName, history));
    });
    const item = el('div', { class: 'dr-job' }, row, history);
    if (openJobs.has(s.jobName)) { show(true); run(null, () => loadHistory(s.jobName, history)); }
    return item;
  }

  async function loadJobs() {
    const jobs = await api('GET', '/api/admin/doctor/jobs/summary');
    byId('adm-doctor-jobs').replaceChildren(...(jobs.length ? jobs.map(jobItem)
      : [el('div', { class: 'p-2' }, core.empty('Aucun job journalisé.'))]));
  }

  async function loadReport() {
    const report = await api('GET', '/api/admin/doctor');
    renderBadge(report);
    showChecks(report);
  }

  /** Charge une section sans attendre les autres ; « Chargement… » tant qu'elle est vide. */
  async function section(id, loader) {
    const box = byId(id);
    if (!box.children.length) { box.replaceChildren(core.empty('Chargement…')); }
    try {
      await loader();
    } catch (e) {
      box.replaceChildren(core.empty('Chargement impossible.'));
      throw e;
    }
  }

  /* Le rapport peut attendre une passe complète des contrôles (sondes réseau) : il ne retarde ni les alarmes ni les jobs. */
  const load = () => Promise.all([
    section('adm-doctor-jobs', loadJobs),
    section('adm-doctor-alarms', loadAlarms),
    section('adm-doctor-checks', loadReport)
  ]);

  const reload = () => run(null, load);

  byId('adm-doctor-run').addEventListener('click', (e) => run(e.currentTarget, async () => {
    const report = await api('POST', '/api/admin/doctor/run');
    renderBadge(report);
    showChecks(report);
    await Promise.all([loadAlarms(), loadJobs()]);
  }));
  byId('adm-doctor-showresolved').addEventListener('change', () => run(null, loadAlarms));

  /* Badge d'onglet maintenu à jour même quand l'onglet n'est pas ouvert. */
  async function pollBadge() {
    try { renderBadge(await api('GET', '/api/admin/doctor')); } catch (e) { /* silencieux */ }
  }
  timer = setInterval(pollBadge, REFRESH_MS);
  pollBadge();

  core.register('doctor', { load: reload, show: reload });
})();
