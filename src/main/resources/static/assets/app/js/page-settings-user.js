/* Réglages utilisateur : mode d'affichage, notifications (matrice événement × canal), compte. (Les réglages de stratégie sont sur une autre page.) */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui;
  const MODES = [{ value: 'SIMPLE', label: 'Simple' }, { value: 'ADVANCED', label: 'Avancé' }, { value: 'EXPERT', label: 'Expert' }];
  const PREFS_URL = '/api/user/notifications/preferences';
  const fail = (e) => TIO.toast(e.message, true);
  const TOKENS_URL = '/api/user/mcp-tokens';

  function displayCard(state, rebuild) {
    const link = h('p', { class: 'note' });
    TIO.mount(link, state.prefs.displayMode === 'EXPERT' ? ['Espace Expert : stratégies, presets et modulation détaillée sur ', h('a', { href: '/app/expert' }, 'la page Expert'), '.'] : '');
    return ui.card('Mode d\'affichage',
      ui.segmented(MODES, state.prefs.displayMode, async (v) => {
        try { state.prefs = await ui.savePrefs(state.prefs, { displayMode: v }); document.body.dataset.mode = v.toLowerCase(); const nav = document.getElementById('tio-nav-expert'); if (nav) nav.hidden = v !== 'EXPERT'; TIO.toast('Mode ' + MODES.find((m) => m.value === v).label + ' enregistré'); rebuild(); } catch (e) { fail(e); }
      }, 'Mode d\'affichage'),
      h('div', { class: 'note' }, 'Simple : décisions et PnL. Avancé : + bande d\'exposition, puissance, biais, plafonds, part vendable et achat minimum. Expert : + paramètres de stratégie (page Expert).'), link);
  }

  const SECTION_TITLES = { USER: 'Notifications', ADMIN: 'Notifications : administration' };

  /** Case de la matrice : ✔ / · (bouton), cadenas si forcée, tiret si la case n'existe pas ; grisée si le canal n'est pas configuré. */
  function matrixCell(row, column, save) {
    const cell = row.cells[column.channel];
    const wrap = (child) => h('td', { class: 'mx-cell' }, child);
    if (!cell) return wrap(h('span', { class: 'mx-none', title: 'Non proposé', 'aria-label': 'Non proposé' }, '—'));
    const name = row.label + ' : ' + column.label;
    if (cell.locked) return wrap(h('span', { role: 'img', title: 'Toujours actif (événement critique)', 'aria-label': name + ', toujours actif' }, '🔒'));
    const btn = h('button', { class: 'mx-btn', type: 'button', 'aria-pressed': String(cell.enabled), 'aria-label': name, disabled: !column.configured }, cell.enabled ? '✔' : '·');
    btn.addEventListener('click', () => save({ code: row.code, channel: column.channel, enabled: !cell.enabled }, btn));
    return wrap(btn);
  }

  /** Tableau d'une section (flux user ou admin) : lignes = événements groupés par thème, colonnes = canaux. Tout vient de l'API. */
  function matrixCard(section, redraw) {
    const save = async (change, btn) => {
      btn.disabled = true;
      try { redraw(await TIO.put(PREFS_URL, { changes: [change] })); TIO.toast('Enregistré'); } catch (e) { fail(e); btn.disabled = false; }
    };
    const head = h('thead', null, h('tr', null, h('th', { scope: 'col' }, 'Événement'),
      section.columns.map((c) => h('th', { scope: 'col', class: 'mx-cell' + (c.configured ? '' : ' mx-off'), title: c.reason || null }, c.label + (c.configured ? '' : ' *')))));
    const body = section.groups.map((g) => h('tbody', null,
      h('tr', null, h('th', { class: 'mx-theme', colspan: String(section.columns.length + 1), scope: 'colgroup' }, g.label)),
      g.rows.map((r) => h('tr', null, h('th', { scope: 'row', class: 'mx-event' }, r.label, r.help ? h('span', { class: 'note' }, r.help) : null),
        section.columns.map((c) => matrixCell(r, c, save))))));
    const reasons = section.columns.filter((c) => !c.configured).map((c) => h('div', { class: 'note' }, '* ' + c.label + ' : ' + c.reason + ' Réglages conservés.'));
    return ui.card(SECTION_TITLES[section.flow], h('table', { class: 'mx' }, head, body), reasons);
  }

  /** Matrices événement × canal (user, puis administration pour un admin), légende et retour aux défauts (confirmé par un second clic). */
  function matrixBlock(matrix) {
    const box = h('div', { class: 'stack span-all' });
    const redraw = (data) => {
      const reset = h('button', { class: 'btn', type: 'button' }, 'Rétablir les défauts');
      let armed = false;
      reset.addEventListener('click', async () => {
        if (!armed) { armed = true; reset.textContent = 'Confirmer : effacer mes réglages'; reset.classList.add('btn--danger'); return; }
        try { redraw(await TIO.post(PREFS_URL + '/reset')); TIO.toast('Défauts rétablis'); } catch (e) { fail(e); }
      });
      TIO.mount(box, data.sections.map((s) => matrixCard(s, redraw)),
        h('div', { class: 'note' }, '✔ activé · désactivé 🔒 toujours actif (événement critique) — non proposé. Hors application, les messages ne contiennent ni montant ni solde.'),
        h('div', { class: 'row' }, reset));
    };
    redraw(matrix);
    return box;
  }

  const BOT_LABELS = { system: ['Alarmes système (administrateur)', 'Lignes « Administration » du tableau'], user: ['Événements de votre compte', 'Lignes cochées dans la colonne Telegram'] };

  /** Carte « Telegram » : lier / délier chaque bot (lien à usage unique, 15 min). Masquée si aucun bot n'est configuré. */
  function telegramCard(tg) {
    const bots = tg.bots.filter((b) => b.available);
    if (!bots.length) return null;
    const rows = bots.map((b) => {
      const out = h('div', { class: 'note' });
      const status = ui.chip(b.linked ? 'Lié' : 'Non lié', b.linked ? 'ok' : 'warn');
      const btn = h('button', { class: 'btn', type: 'button' }, b.linked ? 'Délier' : 'Lier Telegram');
      btn.addEventListener('click', async () => {
        try {
          if (b.linked) { await TIO.api('DELETE', '/api/user/telegram/' + b.role); TIO.toast('Telegram délié'); location.reload(); return; }
          const t = await TIO.post('/api/user/telegram/' + b.role + '/link');
          const mins = Math.max(1, Math.round((new Date(t.expiresAt) - Date.now()) / 60000));
          TIO.mount(out, ['Ouvrez ce lien dans Telegram, puis appuyez sur Démarrer (valable ', mins + ' min, usage unique) : ', h('a', { href: t.url, target: '_blank', rel: 'noopener' }, t.url)]);
        } catch (e) { fail(e); }
      });
      const test = tg.testEnabled && b.linked ? h('button', { class: 'btn', type: 'button' }, 'Tester l\'envoi') : null;
      if (test) test.addEventListener('click', async () => {
        try { await TIO.post('/api/user/telegram/' + b.role + '/test'); TIO.toast('Message de test envoyé'); } catch (e) { fail(e); }
      });
      return h('div', null, ui.setting(BOT_LABELS[b.role][0], BOT_LABELS[b.role][1], h('div', { class: 'row' }, status, test, btn)), out);
    });
    return ui.card('Telegram', rows, h('div', { class: 'note' }, '/stop dans le chat délie aussi le compte.'));
  }

  const ADDRESS_STATES = { PLACEHOLDER: ['Adresse provisoire', 'warn'], UNVERIFIED: ['Non vérifiée', 'warn'], VERIFIED: ['Vérifiée', 'ok'] };

  /** Bouton de renvoi du lien de vérification, grisé jusqu'à {@code m.nextResendAt}. */
  function resendControl(m) {
    const btn = h('button', { class: 'btn', type: 'button' }, 'Renvoyer le lien');
    const note = h('div', { class: 'note', role: 'status' });
    let timer = null;
    const refresh = () => {
      clearTimeout(timer);
      const next = m.nextResendAt ? new Date(m.nextResendAt) : null;
      const wait = next ? next - Date.now() : 0;
      btn.disabled = wait > 0;
      const day = wait > 0 && next.toDateString() !== new Date().toDateString() ? 'le ' + next.toLocaleDateString('fr-FR') + ' ' : '';
      note.textContent = wait > 0 ? 'Prochain envoi possible ' + day + 'à ' + next.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) + '.' : '';
      if (wait > 0) timer = setTimeout(refresh, wait + 500);
    };
    btn.addEventListener('click', async () => {
      btn.disabled = true;
      try {
        Object.assign(m, await TIO.post('/api/user/mail/verification'));
        TIO.toast('Lien envoyé : seul le dernier e-mail reçu est valable');
      } catch (e) {
        fail(e);
        try { Object.assign(m, await TIO.get('/api/user/mail')); } catch (ignored) { /* état conservé */ }
      }
      refresh();
    });
    refresh();
    return h('div', null, h('div', { class: 'row' }, btn), note);
  }

  /** Carte « E-mail » : adresse et état de vérification (lecture seule), renvoi du lien. */
  function mailCard(m) {
    const [stateLabel, tone] = ADDRESS_STATES[m.addressState] || ['', 'warn'];
    const chip = ui.chip(stateLabel + (m.verifiedAt ? ' le ' + new Date(m.verifiedAt).toLocaleDateString('fr-FR') : ''), tone);
    const status = m.addressState === 'VERIFIED' ? null : h('div', { class: 'note' }, 'Aucune notification n\'est envoyée tant que l\'adresse n\'est pas vérifiée. Pour la changer : demander à l\'administrateur.');
    const test = m.available && m.testEnabled ? h('button', { class: 'btn', type: 'button' }, 'Tester l\'envoi') : null;
    if (test) test.addEventListener('click', async () => {
      try { await TIO.post('/api/user/mail/test'); TIO.toast('E-mail de test envoyé'); } catch (e) { fail(e); }
    });
    return ui.card('E-mail', ui.setting('Adresse', null, h('div', { class: 'row' }, h('strong', null, m.address || ''), chip, test)), status,
      m.available && m.addressState === 'UNVERIFIED' ? resendControl(m) : null,
      m.available ? h('div', { class: 'note' }, 'Chaque e-mail contient un lien pour ne plus recevoir l\'événement concerné.') : null);
  }

  const pad = (n) => String(n).padStart(2, '0');
  const hhmm = (min) => pad(Math.floor(min / 60)) + ':' + pad(min % 60);

  /** Sélecteur d'heure (minutes depuis minuit, heure de Paris) ; {@code none} ajoute l'entrée « Aucune » (valeur nulle). */
  function timeSelect(value, step, none, label, onChange) {
    const opts = [];
    if (none) opts.push(h('option', { value: '', selected: value == null }, 'Aucune'));
    for (let m = 0; m < 1440; m += step) opts.push(h('option', { value: String(m), selected: value === m }, hhmm(m)));
    const sel = h('select', { class: 'input', 'aria-label': label }, opts);
    sel.addEventListener('change', () => onChange(sel.value === '' ? null : Number(sel.value)));
    return sel;
  }

  function daysSelect(value, onChange) {
    const list = [3, 5, 7, 10, 14, 21, 30];
    if (!list.includes(value)) list.push(value);
    const sel = h('select', { class: 'input', 'aria-label': 'Seuil d\'alerte cash' }, list.sort((a, b) => a - b).map((d) => h('option', { value: String(d), selected: d === value }, d + ' jours')));
    sel.addEventListener('change', () => onChange(Number(sel.value)));
    return sel;
  }

  function zoneSelect(value, zones, onChange) {
    const list = zones.includes(value) ? zones : [value].concat(zones);
    const sel = h('select', { class: 'input', 'aria-label': 'Fuseau horaire' }, list.map((z) => h('option', { value: z, selected: z === value }, z.replace(/_/g, ' '))));
    sel.addEventListener('change', () => onChange(sel.value));
    return sel;
  }

  /** Carte « Récap et heures calmes » : heure du récap et plage pendant laquelle Telegram / e-mail sont différés, dans le fuseau du user. */
  function recapCard(s, zones) {
    const save = async (patch) => {
      try { Object.assign(s, await TIO.put('/api/user/notifications/settings', Object.assign({}, s, patch))); TIO.toast('Enregistré'); } catch (e) { fail(e); }
    };
    return ui.card('Récap quotidien et heures calmes',
      ui.setting('Fuseau horaire', 'Utilisé pour l\'heure du récap et les heures calmes.', zoneSelect(s.timeZone, zones, (v) => save({ timeZone: v }))),
      ui.setting('Heure du récap', 'Aucun envoi s\'il n\'y a rien à dire.', timeSelect(s.recapMinute, 15, false, 'Heure du récap', (v) => save({ recapMinute: v }))),
      h('div', { class: 'note' }, 'Le récap regroupe les événements de la colonne Récap, sans montant. Ses canaux : ligne « Récap quotidien » du tableau.'),
      ui.setting('Heures calmes : début', 'Telegram et e-mail différés pendant la plage, puis regroupés en un message par canal ; l\'application est inchangée.', timeSelect(s.quietStartMin, 30, true, 'Début des heures calmes', (v) => save({ quietStartMin: v, quietEndMin: v == null ? null : (s.quietEndMin == null ? 420 : s.quietEndMin) }))),
      ui.setting('Heures calmes : fin', null, timeSelect(s.quietEndMin, 30, true, 'Fin des heures calmes', (v) => save({ quietEndMin: v, quietStartMin: v == null ? null : (s.quietStartMin == null ? 1320 : s.quietStartMin) }))),
      ui.setting('Alerte cash bas', 'Prévenir quand un wallet ne couvre plus ce nombre de jours d\'achats.', daysSelect(s.cashAlertDays, (v) => save({ cashAlertDays: v }))),
      h('div', { class: 'note' }, 'Les alarmes système critiques (administrateurs) ne sont jamais différées.'));
  }

  /** Carry : remise à zéro de tous les liens (le reset d'un seul lien est sur sa ligne, Actifs et exchanges / Fiche Actif / Journal). */
  function carryCard() {
    return ui.card('Carry (achats reportés)', ui.setting('Remise à zéro', 'Un achat sous le minimum du provider, ou non dépensé en entier (plafond, arrondi), est reporté au prochain achat. Remettre à zéro abandonne ces montants pour tous vos liens, dès le prochain plan.',
      ui.resetCarryButton(null, null)));
  }
  function accountCard() {
    return ui.card('Compte', h('div', { class: 'row' }, h('span', { class: 'avatar', 'aria-hidden': 'true' }, (document.body.dataset.user || '?').slice(0, 1).toUpperCase()), h('strong', null, document.body.dataset.user || '')),
      h('div', { class: 'row' }, h('a', { class: 'btn', href: '/api/auth/signoutForm' }, 'Se déconnecter'), h('a', { class: 'btn', href: TIO.demo ? '/app/settings/user' : '/app?demo=1' }, TIO.demo ? 'Quitter la démo' : 'Voir la démo'),
        h('a', { class: 'btn', href: TIO.href('/app/onboarding') }, 'Assistant de démarrage'), h('a', { class: 'btn', href: TIO.href('/app/exchanges') }, 'Mes exchanges')));
  }

  const PASSWORD_MIN = 8;

  /** Carte « Mot de passe » : changement (actuel exigé) ou, s'il est oublié, lien de réinitialisation envoyé à l'adresse du compte. */
  function passwordCard() {
    const field = (id, label, autocomplete) => {
      const input = h('input', { id, type: 'password', autocomplete, required: true, minlength: autocomplete === 'new-password' ? String(PASSWORD_MIN) : null });
      return { input, el: h('div', { class: 'field' }, h('label', { for: id }, label), input) };
    };
    const current = field('pwd-current', 'Mot de passe actuel', 'current-password');
    const next = field('pwd-new', 'Nouveau mot de passe', 'new-password');
    const confirm = field('pwd-confirm', 'Confirmation', 'new-password');
    const submit = h('button', { class: 'btn btn--primary', type: 'submit' }, 'Changer le mot de passe');
    const forgot = h('button', { class: 'btn', type: 'button' }, 'Mot de passe oublié : recevoir un lien');
    const form = h('form', { class: 'stack' }, current.el, next.el, confirm.el, h('div', { class: 'row' }, submit, forgot));
    form.addEventListener('submit', async (ev) => {
      ev.preventDefault();
      submit.disabled = true;
      try {
        await TIO.post('/api/user/password', { currentPassword: current.input.value, newPassword: next.input.value, confirmation: confirm.input.value });
        form.reset();
        TIO.toast('Mot de passe modifié');
      } catch (e) { fail(e); }
      submit.disabled = false;
    });
    forgot.addEventListener('click', async () => {
      forgot.disabled = true;
      try { await TIO.post('/api/user/password/reset-link'); TIO.toast('Lien envoyé à votre adresse e-mail'); } catch (e) { fail(e); }
      forgot.disabled = false;
    });
    return ui.card('Mot de passe', form, h('div', { class: 'note' }, PASSWORD_MIN + ' caractères minimum. Vos autres sessions seront déconnectées.'));
  }

  /** Carte « Accès agents » : tokens MCP (un par agent). Le token n'est affiché qu'à sa création. */
  function agentsCard() {
    const url = g.location.origin + '/mcp';
    const list = h('div', { class: 'stack' });
    const reveal = h('div', { class: 'stack' });
    const day = (d) => new Date(d).toLocaleDateString('fr-FR');
    const copy = async (text, done) => {
      try { await g.navigator.clipboard.writeText(text); TIO.toast(done); } catch (e) { TIO.toast('Copie impossible : sélectionnez le texte', true); }
    };
    const revokeButton = (t) => {
      const btn = h('button', { class: 'btn', type: 'button' }, 'Révoquer');
      let armed = false;
      btn.addEventListener('click', async () => {
        if (!armed) { armed = true; btn.textContent = 'Confirmer la révocation'; btn.classList.add('btn--danger'); return; }
        try { await TIO.api('DELETE', TOKENS_URL + '/' + t.id); TIO.toast('Accès révoqué'); TIO.clear(reveal); await refresh(); } catch (e) { fail(e); }
      });
      return btn;
    };
    const refresh = async () => {
      try {
        const tokens = await TIO.get(TOKENS_URL);
        TIO.mount(list, tokens.length
          ? tokens.map((t) => ui.setting(t.name, t.prefix + '… · créé le ' + day(t.createdAt) + ' · ' + (t.lastUsedAt ? 'utilisé le ' + day(t.lastUsedAt) : 'jamais utilisé'), revokeButton(t)))
          : h('div', { class: 'note' }, 'Aucun accès.'));
      } catch (e) { fail(e); }
    };
    const block = (label, value, rows, done) => {
      const area = h('textarea', { class: 'input', readonly: true, rows: String(rows), spellcheck: 'false' });
      area.value = value;
      return [ui.field(label, area), h('div', { class: 'row' }, h('button', { class: 'btn', type: 'button', onclick: () => copy(value, done) }, 'Copier'))];
    };
    const name = h('input', { type: 'text', maxlength: '60', required: true, placeholder: 'ex. Claude sur mon PC' });
    const submit = h('button', { class: 'btn btn--primary', type: 'submit' }, 'Créer un accès');
    const form = h('form', { class: 'stack' }, ui.field('Nom de l\'agent', name), h('div', { class: 'row' }, submit));
    form.addEventListener('submit', async (ev) => {
      ev.preventDefault();
      submit.disabled = true;
      try {
        const created = await TIO.post(TOKENS_URL, { name: name.value });
        const config = JSON.stringify({ mcpServers: { tradeio: { type: 'http', url, headers: { Authorization: 'Bearer ' + created.token } } } }, null, 2);
        TIO.mount(reveal, h('div', { class: 'note', role: 'status' }, 'Copiez le token maintenant : il ne sera plus jamais affiché.'),
          block('Token', created.token, 2, 'Token copié'), block('Exemple de configuration du client', config, 11, 'Configuration copiée'));
        form.reset();
        await refresh();
      } catch (e) { fail(e); }
      submit.disabled = false;
    });
    refresh();
    return ui.card('Accès agents', h('div', { class: 'note' }, 'Permet à un agent (MCP) de se connecter à ' + url + ' avec votre compte, en lecture seule.'), list, form, reveal);
  }

  TIO.start(function (root) {
    const holder = h('div', { class: 'grid grid--2' });
    const build = () => ui.load(holder, () => Promise.all([TIO.get('/api/user/preferences'), TIO.demo ? null : TIO.get('/api/user/telegram').catch(() => null), TIO.demo ? null : TIO.get('/api/user/mail').catch(() => null), TIO.demo ? null : TIO.get('/api/user/notifications/settings').catch(() => null), TIO.demo ? [] : TIO.get('/api/user/notifications/settings/time-zones').catch(() => []), TIO.get(PREFS_URL)]), ([prefs, tg, mail, recap, zones, matrix]) => {
      const state = { prefs };
      return [displayCard(state, build), carryCard(), accountCard(), TIO.demo ? null : passwordCard(), TIO.demo ? null : agentsCard(), mail ? mailCard(mail) : null, tg ? telegramCard(tg) : null, matrixBlock(matrix), recap ? recapCard(recap, zones) : null].filter(Boolean);
    });
    build();
    TIO.mount(root, ui.pageHeader('Réglages utilisateur', 'Votre compte et votre affichage.'), ui.demoBanner(), ui.settingsTabs('user'), holder);
  });
})(window);
