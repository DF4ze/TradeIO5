/* Onglet Affectations : GET /api/admin/system-affectations, PUT /{actif} (nom, Trend, Rainbow Up, Rainbow Down).
   Une carte par actif ; l'enregistrement demande une confirmation chiffrée (utilisateurs et liens actifs touchés, reset moteur si le trio change). */
(function () {
  'use strict';

  /** Libellés du récapitulatif de confirmation (pur, testable). */
  function confirmLines(a, trioChanged, nameChanged) {
    const lines = ['Affectation Système de ' + a.asset + ' : commune à tous les utilisateurs.'];
    lines.push(a.users + ' utilisateur(s) concerné(s), dont ' + a.activeLinks + ' avec un lien actif.');
    if (trioChanged) {
      lines.push('Le Trend ou un Rainbow change : le moteur de chacun est réinitialisé et rejoue l\'historique à la prochaine passe.');
    } else if (nameChanged) {
      lines.push('Renommage seul : les moteurs ne sont pas touchés.');
    }
    return lines;
  }

  if (typeof module !== 'undefined' && module.exports) { module.exports = { confirmLines }; }
  const core = typeof window !== 'undefined' ? window.AdminCore : null;
  if (!core) { return; }
  const { el, api, run, byId } = core;

  function select(presets, value, label) {
    const s = el('select', { class: 'form-select form-select-sm', 'aria-label': label },
      presets.map((p) => el('option', { value: String(p.id), text: p.name + (p.baseRole ? ' (base)' : '') })));
    if (value != null) { s.value = String(value.id); }
    return s;
  }

  function field(label, control) {
    return el('div', { class: 'col-12 col-md-6 col-xl-3' }, el('label', { class: 'form-label small mb-1', text: label }), control);
  }

  function card(a) {
    const name = el('input', { type: 'text', class: 'form-control form-control-sm', maxlength: '64', required: true, value: a.name, 'aria-label': 'Nom' });
    const trend = select(a.trendPresets, a.trend, 'Trend');
    const up = select(a.rainbowPresets.filter((p) => !p.regime || p.regime === 'UP'), a.rainbowUp, 'Rainbow Up (Bull)');
    const down = select(a.rainbowPresets.filter((p) => !p.regime || p.regime === 'DOWN'), a.rainbowDown, 'Rainbow Down (Bear)');
    const save = el('button', { type: 'submit', class: 'btn btn-primary btn-sm', text: 'Enregistrer' });
    const complete = a.trend && a.rainbowUp && a.rainbowDown;
    const badge = a.defined ? el('span', { class: 'badge text-bg-success ms-2', text: 'Définie' })
      : el('span', { class: 'badge text-bg-secondary ms-2', text: complete ? 'Presets de base' : 'Non définie' });
    const meta = a.defined && a.updatedBy ? ' · modifiée par ' + a.updatedBy : '';
    const form = el('form', { class: 'row g-2 align-items-end', novalidate: true },
      field('Nom', name), field('Trend', trend), field('Rainbow Up (Bull)', up), field('Rainbow Down (Bear)', down),
      el('div', { class: 'col-12' }, save));
    form.addEventListener('submit', (e) => {
      e.preventDefault();
      run(save, async () => {
        const body = { name: name.value.trim(), trendPresetId: Number(trend.value), rainbowUpId: Number(up.value), rainbowDownId: Number(down.value) };
        const same = (p, id) => p && p.id === id;
        const trioChanged = !(same(a.trend, body.trendPresetId) && same(a.rainbowUp, body.rainbowUpId) && same(a.rainbowDown, body.rainbowDownId));
        const nameChanged = body.name !== a.name;
        if (a.users > 0 && (trioChanged || nameChanged)) {
          if (!await core.askConfirm('Modifier l\'Affectation Système ' + a.asset, confirmLines(a, trioChanged, nameChanged), 'OK', 'Enregistrer')) { return; }
        }
        await api('PUT', '/api/admin/system-affectations/' + encodeURIComponent(a.asset), body);
        await load();
      });
    });
    return el('div', { class: 'card' }, el('div', { class: 'card-body' },
      el('h6', { class: 'card-title mb-1' }, a.asset, badge),
      el('p', { class: 'small text-muted' }, a.users + ' utilisateur(s) · ' + a.activeLinks + ' lien(s) actif(s)' + meta),
      complete || a.trendPresets.length ? form : el('p', { class: 'small text-danger mb-0', text: 'Aucun preset système pour ' + a.asset + '.' })));
  }

  async function load() {
    const list = await api('GET', '/api/admin/system-affectations');
    byId('adm-sa-list').replaceChildren(...(list.length ? list.map(card) : [el('p', { class: 'text-muted small', text: 'Aucun actif.' })]));
  }

  core.register('systemAffectations', { load: () => run(null, load), show: () => run(null, load) });
})();
