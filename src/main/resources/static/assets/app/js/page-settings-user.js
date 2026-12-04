/* Réglages utilisateur : mode d'affichage, notifications, compte. (Les réglages de stratégie sont sur une autre page.) */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui;
  const MODES = [{ value: 'SIMPLE', label: 'Simple' }, { value: 'ADVANCED', label: 'Avancé' }, { value: 'EXPERT', label: 'Expert' }];
  const ALERTS = ['BUY_BLOCKED', 'DATA_UNAVAILABLE', 'NOT_TRADABLE', 'CREDENTIAL_PROBLEM', 'PLAN_PROBLEM', 'TRANSIT_STOCK', 'LINK_SUSPENDED'];
  const fail = (e) => TIO.toast(e.message, true);

  function displayCard(state, rebuild) {
    const link = h('p', { class: 'note' });
    TIO.mount(link, state.prefs.displayMode === 'EXPERT' ? ['Espace Expert : stratégies, presets et modulation détaillée sur ', h('a', { href: '/app/expert' }, 'la page Expert'), '.'] : '');
    return ui.card('Mode d\'affichage',
      ui.segmented(MODES, state.prefs.displayMode, async (v) => {
        try { state.prefs = await ui.savePrefs(state.prefs, { displayMode: v }); document.body.dataset.mode = v.toLowerCase(); TIO.toast('Mode ' + MODES.find((m) => m.value === v).label + ' enregistré'); rebuild(); } catch (e) { fail(e); }
      }, 'Mode d\'affichage'),
      h('div', { class: 'note' }, 'Simple : décisions et PnL. Avancé : + bande d\'exposition, puissance, biais, plafonds, part vendable et achat minimum. Expert : + paramètres de stratégie (page Expert).'), link);
  }

  /** Section « Notifications » : canal On App (cloche) et types de notifications actifs (les types coupés ne génèrent plus de notification). */
  function notificationsCard(state) {
    const off = new Set(state.prefs.alertsDisabled || []);
    return ui.card('Notifications',
      ui.setting('Dans l\'application', 'Cloche de l\'en-tête', ui.chip('Actif', 'ok')),
      h('div', { class: 'note' }, 'Événements à notifier :'),
      ALERTS.map((t) => ui.setting(TIO.labels.alert[t], null, ui.switchEl({ label: TIO.labels.alert[t], checked: !off.has(t), onChange: async (on, input) => {
        if (on) off.delete(t); else off.add(t);
        try { state.prefs = await ui.savePrefs(state.prefs, { alertsDisabled: [...off] }); } catch (e) { fail(e); if (on) off.add(t); else off.delete(t); input.checked = !on; }
      } }).el)),
      h('div', { class: 'note' }, 'Une notification est émise quand la situation apparaît, pas à chaque vérification. Autres canaux : e-mail et Telegram ci-dessous.'));
  }

  const BOT_LABELS = { system: ['Alarmes système (administrateur)', 'Alarmes Docteur critiques et actifs à valider'], user: ['Événements de votre compte', 'Types cochés ci-dessous'] };

  /** Carte « Telegram » : lier / délier chaque bot (lien à usage unique, 15 min) et choisir les types envoyés. Masquée si aucun bot n'est configuré. */
  function telegramCard(tg) {
    const bots = tg.bots.filter((b) => b.available);
    if (!bots.length) return null;
    const wanted = new Set(tg.types || []);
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
    const userBot = bots.find((b) => b.role === 'user');
    const types = userBot ? [h('div', { class: 'note' }, 'Types envoyés sur Telegram (le texte ne contient ni montant ni solde, le détail est dans l\'application) :'),
      ALERTS.map((t) => ui.setting(TIO.labels.alert[t], null, ui.switchEl({ label: TIO.labels.alert[t] + ' sur Telegram', checked: wanted.has(t), onChange: async (on, input) => {
        if (on) wanted.add(t); else wanted.delete(t);
        try { await TIO.put('/api/user/telegram/types', { types: [...wanted] }); } catch (e) { fail(e); if (on) wanted.delete(t); else wanted.add(t); input.checked = !on; }
      } }).el))] : [];
    return ui.card('Telegram', rows, types, h('div', { class: 'note' }, '/stop dans le chat délie aussi le compte. Les types coupés dans la section Notifications restent coupés.'));
  }

  const ADMIN_MAIL_LABELS = { DOCTOR_ALARM: 'Alarmes système critiques', ASSET_TO_VALIDATE: 'Actif à valider' };

  const ADDRESS_STATES = { PLACEHOLDER: ['Adresse provisoire', 'warn'], UNVERIFIED: ['Non vérifiée', 'warn'], VERIFIED: ['Vérifiée', 'ok'] };

  /** Carte « E-mail » : adresse et état de vérification (lecture seule), puis types envoyés par mail si un relais SMTP est configuré. */
  function mailCard(m) {
    const [stateLabel, tone] = ADDRESS_STATES[m.addressState] || ['', 'warn'];
    const chip = ui.chip(stateLabel + (m.verifiedAt ? ' le ' + new Date(m.verifiedAt).toLocaleDateString('fr-FR') : ''), tone);
    const status = m.addressState === 'VERIFIED' ? null : h('div', { class: 'note' }, 'Aucun e-mail n\'est envoyé tant que l\'adresse n\'est pas vérifiée. Pour la changer ou recevoir un nouveau lien : demander à l\'administrateur.');
    const address = (extra) => ui.setting('Adresse', null, h('div', { class: 'row' }, h('strong', null, m.address || ''), chip, extra || null));
    if (!m.available) return ui.card('E-mail', address(), status);
    const wanted = new Set(m.types || []);
    const label = (t) => TIO.labels.alert[t] || ADMIN_MAIL_LABELS[t] || t;
    const test = m.testEnabled ? h('button', { class: 'btn', type: 'button' }, 'Tester l\'envoi') : null;
    if (test) test.addEventListener('click', async () => {
      try { await TIO.post('/api/user/mail/test'); TIO.toast('E-mail de test envoyé'); } catch (e) { fail(e); }
    });
    const row = (t, suffix) => ui.setting(label(t), null, ui.switchEl({ label: label(t) + suffix, checked: wanted.has(t), onChange: async (on, input) => {
      if (on) wanted.add(t); else wanted.delete(t);
      try { await TIO.put('/api/user/mail/types', { types: [...wanted] }); } catch (e) { fail(e); if (on) wanted.delete(t); else wanted.add(t); input.checked = !on; }
    } }).el);
    return ui.card('E-mail',
      address(test), status,
      h('div', { class: 'note' }, 'Types envoyés par e-mail (le texte ne contient ni montant ni solde, le détail est dans l\'application) :'),
      ALERTS.map((t) => row(t, ' par e-mail')),
      (m.adminTypes || []).length ? [h('div', { class: 'note' }, 'Administration :'), m.adminTypes.map((t) => row(t, ' par e-mail'))] : null,
      h('div', { class: 'note' }, 'Chaque e-mail contient aussi un lien pour ne plus recevoir ce type. Les types coupés dans la section Notifications restent coupés.'));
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

  function zoneSelect(value, zones, onChange) {
    const list = zones.includes(value) ? zones : [value].concat(zones);
    const sel = h('select', { class: 'input', 'aria-label': 'Fuseau horaire' }, list.map((z) => h('option', { value: z, selected: z === value }, z.replace(/_/g, ' '))));
    sel.addEventListener('change', () => onChange(sel.value));
    return sel;
  }

  /** Carte « Récap et heures calmes » : récap quotidien (heure, canaux) et plage pendant laquelle Telegram / e-mail sont différés, dans le fuseau du user. */
  function recapCard(s, zones, tg, mail) {
    const save = async (patch, input, undo) => {
      const next = Object.assign({}, s, patch);
      try { Object.assign(s, await TIO.put('/api/user/notifications/settings', next)); TIO.toast('Enregistré'); } catch (e) { fail(e); if (undo) undo(); if (input) input.checked = !input.checked; }
    };
    const sw = (key, text) => ui.setting(text, null, ui.switchEl({ label: text, checked: !!s[key], onChange: (on, input) => save({ [key]: on }, input) }).el);
    return ui.card('Récap quotidien et heures calmes',
      ui.setting('Fuseau horaire', 'Utilisé pour l\'heure du récap et les heures calmes.', zoneSelect(s.timeZone, zones, (v) => save({ timeZone: v }))),
      sw('recapEnabled', 'Récap quotidien'),
      ui.setting('Heure du récap', 'Aucun envoi s\'il n\'y a rien à dire.', timeSelect(s.recapMinute, 15, false, 'Heure du récap', (v) => save({ recapMinute: v }))),
      mail && mail.available ? sw('recapMail', 'Récap par e-mail') : null,
      tg ? sw('recapTelegram', 'Récap sur Telegram') : null,
      h('div', { class: 'note' }, 'Le récap regroupe les ordres réels exécutés (non notifiés à l\'unité) et les événements du jour, sans montant. Toujours visible dans l\'application.'),
      ui.setting('Heures calmes : début', 'Telegram et e-mail différés pendant la plage, puis regroupés en un message par canal ; l\'application est inchangée.', timeSelect(s.quietStartMin, 30, true, 'Début des heures calmes', (v) => save({ quietStartMin: v, quietEndMin: v == null ? null : (s.quietEndMin == null ? 420 : s.quietEndMin) }))),
      ui.setting('Heures calmes : fin', null, timeSelect(s.quietEndMin, 30, true, 'Fin des heures calmes', (v) => save({ quietEndMin: v, quietStartMin: v == null ? null : (s.quietStartMin == null ? 1320 : s.quietStartMin) }))),
      h('div', { class: 'note' }, 'Les alarmes système critiques (administrateurs) ne sont jamais différées.'));
  }

  function accountCard() {
    return ui.card('Compte', h('div', { class: 'row' }, h('span', { class: 'avatar', 'aria-hidden': 'true' }, (document.body.dataset.user || '?').slice(0, 1).toUpperCase()), h('strong', null, document.body.dataset.user || '')),
      h('div', { class: 'row' }, h('a', { class: 'btn', href: '/api/auth/signoutForm' }, 'Se déconnecter'), h('a', { class: 'btn', href: TIO.demo ? '/app/settings/user' : '/app?demo=1' }, TIO.demo ? 'Quitter la démo' : 'Voir la démo'),
        h('a', { class: 'btn', href: TIO.href('/app/onboarding') }, 'Assistant de démarrage'), h('a', { class: 'btn', href: TIO.href('/app/exchanges') }, 'Mes exchanges')));
  }

  TIO.start(function (root) {
    const holder = h('div', { class: 'grid grid--2' });
    const build = () => ui.load(holder, () => Promise.all([TIO.get('/api/user/preferences'), TIO.demo ? null : TIO.get('/api/user/telegram').catch(() => null), TIO.demo ? null : TIO.get('/api/user/mail').catch(() => null), TIO.demo ? null : TIO.get('/api/user/notifications/settings').catch(() => null), TIO.demo ? [] : TIO.get('/api/user/notifications/settings/time-zones').catch(() => [])]), ([prefs, tg, mail, recap, zones]) => {
      const state = { prefs };
      return [displayCard(state, build), notificationsCard(state), recap ? recapCard(recap, zones, tg, mail) : null, tg ? telegramCard(tg) : null, mail ? mailCard(mail) : null, accountCard()].filter(Boolean);
    });
    build();
    TIO.mount(root, ui.pageHeader('Réglages utilisateur', 'Votre compte et votre affichage.'), ui.demoBanner(), ui.settingsTabs('user'), holder);
  });
})(window);
