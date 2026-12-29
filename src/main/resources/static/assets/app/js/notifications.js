/**
 * Notifications de /app : mobile = cloche + pseudo dans la barre du haut ; PC = pseudo en bas du menu latéral (pas de cloche), le compteur de
 * non-lus est sur le pseudo et sur l'entrée « Notifications » du menu. Poll 60 s ; panneau (liste, non-lus seulement, tout marquer lu). API : /api/user/notifications (liste, unread-count, POST /{id}/read, POST /read-all). En mode démo (?demo=1) : jeu d'exemple local.
 */
(() => {
  'use strict';
  const bell = document.getElementById('tio-bell');
  if (!bell) { return; }
  const DEMO = /(^|[?&])demo=1/.test(location.search);
  const POLL_MS = 60000;
  const API = '/api/user/notifications';
  const panel = document.getElementById('tio-notif-panel');
  const userBtnMobile = document.getElementById('tio-user');
  const meBtn = document.getElementById('tio-me');
  const counts = ['tio-notif-count', 'tio-notif-count-pc', 'tio-menu-count'].map((id) => document.getElementById(id)).filter(Boolean);
  /** Bouton du pseudo visible : barre du haut (mobile) ou bas du menu latéral (PC). */
  const userBtn = () => (meBtn && meBtn.offsetParent !== null ? meBtn : userBtnMobile);
  const menu = document.getElementById('tio-user-menu');
  // Libellés propres au module : la page admin ne charge pas ui.js (TIO.labels absent).
  const LABELS = {
    BUY_BLOCKED: 'Achat bloqué', DATA_UNAVAILABLE: 'Données indisponibles', NOT_TRADABLE: 'Actif non tradable',
    CREDENTIAL_PROBLEM: 'Problème de clé', PLAN_PROBLEM: 'Plan bloqué ou en échec', PLAN_INCOMPLETE: 'Plan partiel ou expiré', ORDER_UNKNOWN: 'Ordre à l\'issue inconnue',
    REGIME_SWITCH: 'Changement de régime', BAND_LIMIT: 'Borne d\'exposition', ORDER_CLAMPED: 'Ordre limité', CARRY: 'Achat reporté', RETURN_DONE: 'Retour terminé', RETURN_CANCELLED: 'Retour annulé', RETURN_SIGNAL_OPPOSITE: 'Retour prioritaire', TRANSIT_STOCK: 'Stock en transit', LINK_SUSPENDED: 'Lien suspendu', DAILY_RECAP: 'Récap quotidien',
    DOCTOR_ALARM: 'Alarme système', ASSET_TO_VALIDATE: 'Actif à valider',
  };
  const state = { unreadOnly: false, items: [], total: 0 };

  const iso = (minutes) => new Date(Date.now() - minutes * 60000).toISOString();
  const demoItems = [
    { id: 1, flow: 'USER', type: 'BUY_BLOCKED', severity: 'WARNING', message: 'Achat BTC bloqué (cash insuffisant)', assetSymbol: 'BTC', createdAt: iso(12), readAt: null, active: true },
    { id: 2, flow: 'USER', type: 'PLAN_PROBLEM', severity: 'ERROR', message: 'Dernier plan d\'ordres PARTIAL', assetSymbol: null, createdAt: iso(300), readAt: null, active: true },
    { id: 3, flow: 'USER', type: 'TRANSIT_STOCK', severity: 'WARNING', message: 'Stock intermédiaire en transit pour ETH : jambe 2 en attente', assetSymbol: 'ETH', createdAt: iso(2880), readAt: iso(2000), active: false }];
  const demoApi = async (method, url) => {
    if (method === 'POST' && url.endsWith('/read-all')) { demoItems.forEach((n) => { n.readAt = n.readAt || iso(0); }); return { updated: 0 }; }
    if (method === 'POST') { const n = demoItems.find((x) => url.includes('/' + x.id + '/')); if (n) { n.readAt = n.readAt || iso(0); } return null; }
    if (url.includes('unread-count')) { const u = demoItems.filter((n) => !n.readAt).length; return { user: u, admin: 0, total: u }; }
    const items = url.includes('unread=true') ? demoItems.filter((n) => !n.readAt) : demoItems;
    return { items, total: items.length, page: 0, size: 30 };
  };
  const api = async (method, url) => {
    if (DEMO) { return demoApi(method, url); }
    const headers = { Accept: 'application/json' };
    if (url.endsWith('/unread-count')) { headers['X-Tio-Background'] = '1'; } // poller : ne prolonge pas la session
    const res = await fetch(url, { method, credentials: 'same-origin', headers });
    if (!res.ok) { throw new Error('HTTP ' + res.status); }
    return res.status === 204 ? null : res.json();
  };
  const el = (tag, attrs, ...kids) => {
    const n = document.createElement(tag);
    Object.entries(attrs || {}).forEach(([k, v]) => { if (v !== null && v !== undefined && v !== false) { n.setAttribute(k, v === true ? '' : v); } });
    kids.flat().forEach((k) => { if (k !== null && k !== undefined) { n.append(k); } });
    return n;
  };
  const ago = (iso) => {
    const s = Math.max(0, (Date.now() - new Date(iso).getTime()) / 1000);
    if (s < 60) { return 'à l\'instant'; }
    if (s < 3600) { return 'il y a ' + Math.floor(s / 60) + ' min'; }
    if (s < 86400) { return 'il y a ' + Math.floor(s / 3600) + ' h'; }
    return 'il y a ' + Math.floor(s / 86400) + ' j';
  };

  function setBadge(count) {
    const n = count.total || 0;
    counts.forEach((b) => { b.hidden = n === 0; b.dataset.sev = 'warn'; b.textContent = n > 99 ? '99+' : String(n); });
    const label = n ? 'Notifications, ' + n + ' non lue(s)' : 'Notifications';
    bell.setAttribute('aria-label', label);
    if (meBtn) { meBtn.setAttribute('aria-label', (document.body.dataset.user || '') + (n ? ', ' + n + ' notification(s) non lue(s)' : '')); }
  }
  async function refreshCount() {
    try { setBadge(await api('GET', API + '/unread-count')); } catch (e) { /* silencieux */ }
  }

  function target(n) {
    // flux admin : actif à valider -> onglet Actifs ; alarmes SYSTEM -> onglet Diagnostic
    if (n.flow === 'ADMIN') { return n.type === 'ASSET_TO_VALIDATE' ? '/admin#assets' : '/admin#doctor'; }
    return n.assetSymbol ? '/app/assets/' + encodeURIComponent(n.assetSymbol) : null;
  }
  async function open(n) {
    if (!n.readAt) { try { await api('POST', API + '/' + n.id + '/read'); } catch (e) { /* silencieux */ } }
    const url = target(n);
    if (url && url.startsWith('/admin#')) {
      const tab = document.querySelector('[data-adm-tab="' + url.split('#')[1] + '"]');
      if (tab) { close('panel', false); tab.click(); return; }  // déjà sur /admin : bascule d'onglet sans recharger
    }
    if (url) { location.href = url + (DEMO ? '?demo=1' : ''); return; }
    await load();
    refreshCount();
  }

  function render() {
    const list = el('ul', { class: 'np-list' });
    state.items.forEach((n) => {
      const unread = !n.readAt;
      const btn = el('button', { type: 'button', class: 'np-item', 'data-unread': String(unread), 'data-sev': n.severity },
        el('span', { class: 'np-dot', 'aria-hidden': 'true' }),
        el('span', { class: 'np-body' },
          el('span', { class: 'np-title' }, (LABELS[n.type] || n.type) + (n.assetSymbol ? ' · ' + n.assetSymbol : '') + (n.provider ? ' · ' + TIO.providerName(n.provider) : '')),
          el('span', { class: 'np-msg' }, n.message || ''),
          el('span', { class: 'np-meta' }, n.flow === 'ADMIN' ? el('span', { class: 'np-tag' }, 'Admin') : null, ago(n.createdAt) + (n.active ? '' : ' · terminé'))));
      btn.setAttribute('aria-label', (unread ? 'Non lue. ' : '') + (LABELS[n.type] || n.type) + '. ' + (n.message || ''));
      btn.addEventListener('click', () => open(n));
      list.append(el('li', null, btn));
    });
    const filter = el('button', { type: 'button', 'aria-pressed': String(state.unreadOnly) }, 'Non lues');
    filter.addEventListener('click', () => { state.unreadOnly = !state.unreadOnly; load(); });
    const all = el('button', { type: 'button' }, 'Tout marquer lu');
    all.addEventListener('click', async () => { try { await api('POST', API + '/read-all'); } catch (e) { /* silencieux */ } await load(); refreshCount(); });
    panel.replaceChildren(
      el('div', { class: 'np-head' }, el('h2', null, 'Notifications'), el('div', { class: 'np-actions' }, filter, all)),
      state.items.length ? list : el('div', { class: 'np-empty' }, state.unreadOnly ? 'Aucune notification non lue.' : 'Aucune notification.'));
  }
  async function load() {
    try {
      const page = await api('GET', API + '?size=30' + (state.unreadOnly ? '&unread=true' : ''));
      state.items = page.items; state.total = page.total;
      render();
    } catch (e) {
      panel.replaceChildren(el('div', { class: 'np-empty' }, 'Notifications indisponibles.'));
    }
  }

  /** Le panneau s'ouvre depuis la cloche (mobile) ou depuis le menu du pseudo (PC, pas de cloche). */
  const panelBtn = () => (bell.offsetParent !== null ? bell : userBtn());

  function close(which, restoreFocus) {
    const [pop, btn] = which === 'menu' ? [menu, userBtn()] : [panel, panelBtn()];
    if (pop.hidden) { return; }
    pop.hidden = true; btn.setAttribute('aria-expanded', 'false');
    if (restoreFocus) { btn.focus(); }
  }
  function toggle(which) {
    const [pop, btn, other] = which === 'menu' ? [menu, userBtn(), 'panel'] : [panel, panelBtn(), 'menu'];
    if (!pop.hidden) { close(which, true); return; }
    close(other, false);
    pop.hidden = false; btn.setAttribute('aria-expanded', 'true');
    if (which === 'panel') { load().then(refreshCount); } else { menu.querySelector('a,button').focus(); }
  }

  bell.addEventListener('click', () => toggle('panel'));
  [userBtnMobile, meBtn].filter(Boolean).forEach((b) => b.addEventListener('click', () => toggle('menu')));
  document.getElementById('tio-menu-notifs').addEventListener('click', () => { close('menu', false); toggle('panel'); });
  document.addEventListener('click', (e) => {
    if (!panel.hidden && !panel.contains(e.target) && !bell.contains(e.target) && !menu.contains(e.target)) { close('panel', false); }
    if (!menu.hidden && !menu.contains(e.target) && ![userBtnMobile, meBtn].some((b) => b && b.contains(e.target))) { close('menu', false); }
  });
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') { close('panel', true); close('menu', true); }
  });
  document.addEventListener('visibilitychange', () => { if (!document.hidden) { refreshCount(); } });
  refreshCount();
  setInterval(refreshCount, POLL_MS);
  // Lien d'un digest Telegram / e-mail (?notifications=1) : ouvre le panneau, puis retire le paramètre.
  const query = new URLSearchParams(location.search);
  if (query.get('notifications') === '1') {
    query.delete('notifications');
    history.replaceState(null, '', location.pathname + (query.toString() ? '?' + query : '') + location.hash);
    toggle('panel');
  }
})();
