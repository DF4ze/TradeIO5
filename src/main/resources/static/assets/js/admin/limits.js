/* Onglet Plafonds : GET/PUT /api/admin/limits. Trois catégories, un champ par paramètre (défaut + borne haute affichés). */
(function () {
  'use strict';
  const core = window.AdminCore;
  if (!core) { return; }
  const { el, api, run, byId } = core;

  /* Catégories -> réglages. L'impact de chaque réglage est détaillé (OrderExecutor.capBlock, FeeTest, UserPreferencesService). */
  const CATEGORIES = [
    { title: 'Plafond d\'achat (USD) — dernier filet de sécurité',
      intro: 'Les plafonds ne portent que sur les achats : une vente n\'est jamais limitée. Un achat DCA est aussi borné par le maximum calculé depuis le preset joué.',
      fields: [
        { key: 'absoluteMaxOrderUsd', label: 'Plafond d\'achat par ordre (USD)', step: '1',
          what: 'Montant maximal d\'un achat, en USD (cotation assimilée à l\'USD). Achat DCA au-delà : bloqué (CAP_ABSOLUTE_ORDER). Rachat au switch au-delà : limité au plafond. Borne aussi le plafond par ordre des utilisateurs et le testeur d\'ordre (achat).',
          up: 'Des achats plus gros deviennent possibles, en réel.',
          down: 'Les achats DCA au-dessus sont bloqués dès le prochain run ; une paire dont le minimum dépasse ce plafond ne peut plus être achetée.',
          example: 'Plafond 30, achat prévu 45 USD : bloqué ; avec 50, il part.' }
      ] },
    { title: 'Frais (Fee Test)',
      intro: 'Seuils appliqués au coût total estimé d\'un chemin d\'achat (frais + écart du carnet), en % du montant.',
      fields: [
        { key: 'feeWarnPct', label: 'Seuil d\'avertissement (% de coût total)', step: '0.05',
          what: 'En dessous : VERT. À partir de ce seuil : ORANGE, un avertissement est affiché au plan et dans les devis de liaison. Ne bloque jamais rien.',
          up: 'Moins d\'avertissements : on tolère des coûts plus élevés sans alerte.',
          down: 'Plus de chemins signalés en orange.',
          example: 'Seuil 0,2 : un chemin à 0,15 % est vert, à 0,4 % orange.' },
        { key: 'feeRedPct', label: 'Seuil bloquant (% de coût total)', step: '0.05',
          what: 'Au-delà de ce coût : ROUGE. Au plan, simple avertissement ; à l\'exécution, une étape dont le coût re-devisé dépasse ce seuil n\'est PAS envoyée (COST_RED). Doit rester ≥ seuil d\'avertissement.',
          up: 'On accepte d\'exécuter des étapes plus chères : risque de payer plus de frais ou de glissement.',
          down: 'Plus d\'étapes non envoyées à l\'exécution ; trop bas, presque aucun ordre ne part.',
          example: 'Seuil 0,8 : une étape re-devisée à 0,9 % n\'est pas envoyée ; à 0,8 % elle part (orange).' }
      ] }
  ];

  const ALL = CATEGORIES.flatMap((c) => c.fields);
  let params = {};

  function help(f, p) {
    const line = (title, text) => el('p', { class: 'adm-mod-line' }, el('strong', { text: title + ' ' }), text);
    return el('div', { class: 'adm-mod-help' },
      el('p', { class: 'adm-mod-line', text: f.what }),
      line('▲ Si vous augmentez :', f.up),
      line('▼ Si vous diminuez :', f.down),
      line('Exemple :', f.example),
      el('p', { class: 'adm-mod-range', text: 'Défaut ' + p.defaultValue + ' · maximum ' + p.max }));
  }

  function field(f) {
    const p = params[f.key] || {};
    const input = el('input', { type: 'number', class: 'form-control', id: 'adm-lim-' + f.key, step: f.step,
      min: f.key.startsWith('fee') ? '0' : f.step, max: p.max, required: true, value: p.value });
    return el('div', { class: 'col-12 col-lg-6 adm-mod-field' },
      el('label', { class: 'form-label', for: 'adm-lim-' + f.key, text: f.label }), input, help(f, p));
  }

  function category(c) {
    return el('div', { class: 'col-12' },
      el('h6', { class: 'mt-2', text: c.title }),
      el('p', { class: 'small text-muted', text: c.intro }),
      el('div', { class: 'row g-3' }, ...c.fields.map(field)));
  }

  function render(dto) {
    params = dto.parameters;
    byId('adm-lim-fields').replaceChildren(...CATEGORIES.map(category));
    byId('adm-lim-meta').textContent = dto.updatedBy ? 'Dernière modification : ' + core.fmtDate(dto.updatedAt) + ' par ' + dto.updatedBy : '';
  }

  /* Retour dans la bande : interrupteur + plafonds dédiés (GET/PUT /api/admin/return-limits). */
  function renderReturn(r) {
    byId('adm-ret-enabled').checked = !!r.enabled;
    byId('adm-ret-order').value = r.maxOrderUsd;
    byId('adm-ret-day').value = r.maxDayUsd;
    byId('adm-ret-min').value = r.minLinkValueUsd;
  }

  /* Paliers de l'alerte cash bas (GET/PUT /api/admin/cash-alert). */
  function renderCash(c) {
    byId('adm-cash-early').value = c.earlyDays;
    byId('adm-cash-mid').value = c.midDays;
    byId('adm-cash-urgent').value = c.urgentDays;
  }

  /* Surveillance du plafond : liens réels qui le dépassent (ou l'approchent) et valeur proposée, à valider d'un clic. */
  function renderProposal(p) {
    const box = byId('adm-lim-proposal');
    box.classList.toggle('d-none', !p.lines.length);
    if (!p.lines.length) { box.replaceChildren(); return; }
    const apply = el('button', { type: 'button', class: 'btn btn-sm btn-primary', text: 'Appliquer ' + p.proposedCapUsd + ' USD' });
    apply.addEventListener('click', () => run(apply, async () => {
      const next = body(false);
      next.absoluteMaxOrderUsd = p.proposedCapUsd;
      render(await api('PUT', '/api/admin/limits', next));
      renderProposal(await api('GET', '/api/admin/limits/proposal'));
    }));
    box.replaceChildren(
      el('strong', { text: 'Configurations proches du plafond (' + p.currentCapUsd + ' USD) ou au-dessus' }),
      el('ul', { class: 'mb-2' }, ...p.lines.map((l) => el('li', { text: l.username + ' ' + l.asset + ' : DCA ' + l.dcaUsd
        + ' USD, rachat ' + l.rebuyUsd + ' USD (' + l.rebuyPct + ' % de ' + l.walletTotalUsd + ')' }))),
      apply);
  }

  async function load() {
    render(await api('GET', '/api/admin/limits'));
    renderReturn(await api('GET', '/api/admin/return-limits'));
    renderProposal(await api('GET', '/api/admin/limits/proposal'));
    renderCash(await api('GET', '/api/admin/cash-alert'));
  }

  function body(useDefaults) {
    const out = {};
    ALL.forEach(({ key }) => { out[key] = useDefaults ? params[key].defaultValue : Number(byId('adm-lim-' + key).value); });
    return out;
  }

  byId('adm-lim-form').addEventListener('submit', (e) => {
    e.preventDefault();
    run(byId('adm-lim-save'), async () => render(await api('PUT', '/api/admin/limits', body(false))));
  });
  byId('adm-lim-defaults').addEventListener('click', (e) => {
    run(e.currentTarget, async () => render(await api('PUT', '/api/admin/limits', body(true))));
  });

  byId('adm-ret-form').addEventListener('submit', (e) => {
    e.preventDefault();
    run(byId('adm-ret-save'), async () => renderReturn(await api('PUT', '/api/admin/return-limits', {
      enabled: byId('adm-ret-enabled').checked, maxOrderUsd: Number(byId('adm-ret-order').value), maxDayUsd: Number(byId('adm-ret-day').value),
      minLinkValueUsd: Number(byId('adm-ret-min').value) })));
  });

  byId('adm-cash-form').addEventListener('submit', (e) => {
    e.preventDefault();
    run(byId('adm-cash-save'), async () => renderCash(await api('PUT', '/api/admin/cash-alert', {
      earlyDays: Number(byId('adm-cash-early').value), midDays: Number(byId('adm-cash-mid').value),
      urgentDays: Number(byId('adm-cash-urgent').value) })));
  });

  core.register('limits', { load: () => run(null, load), show: () => run(null, load) });
})();
