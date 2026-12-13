/* Accueil personnalisable : logique pure du layout (liste ordonnée de widgets × taille S / M / L) et persistance.
   Le layout est une liste, pas des coordonnées : la grille dense réassemble seule. Sans layout enregistré : template du mode d'affichage.
   Stockage : base (GET / PUT / DELETE /api/user/ui-prefs/home.layout), copie locale pour un affichage immédiat. */
(function (g) {
  'use strict';
  const TIO = g.TIO = g.TIO || {};

  const KEY = 'home.layout';
  const URL = '/api/user/ui-prefs/' + KEY;
  const SIZES = ['S', 'M', 'L'];
  const MAX_WIDGETS = 30;

  /** Template commun par mode (l'accueil de départ). Seul le mode Avancé ajoute les widgets de modulation. */
  const TEMPLATES = {
    simple: [['patrimoine', 'L'], ['profits', 'L'], ['holdings', 'M'], ['exposure', 'S'], ['price', 'M'], ['decisions', 'S'], ['journal', 'M'], ['cash', 'S'],
      ['transactions', 'L'], ['fees', 'L']],
    advanced: [['patrimoine', 'L'], ['profits', 'L'], ['holdings', 'M'], ['exposure', 'S'], ['price', 'M'], ['decisions', 'S'], ['journal', 'M'], ['cash', 'S'],
      ['freezone', 'S'], ['power', 'S'], ['bias', 'S'], ['carry', 'S'], ['macro', 'M'], ['transactions', 'L'], ['fees', 'L']],
  };

  const entry = (pair) => ({ id: pair[0], size: pair[1] });
  /** Template du mode ('simple' | 'advanced' | 'expert' → avancé). */
  function template(advanced) {
    return { version: 1, widgets: TEMPLATES[advanced ? 'advanced' : 'simple'].map(entry) };
  }

  /**
   * Nettoie un layout lu (serveur, cache) : ids connus, taille supportée (sinon taille par défaut du widget), sans doublon, ≤ 30.
   * meta = { id: { sizes: ['S','M'], defaultSize: 'M' } }. Renvoie null si le contenu est inutilisable (→ template).
   */
  function sanitize(raw, meta) {
    if (!raw || typeof raw !== 'object' || raw.version !== 1 || !Array.isArray(raw.widgets)) return null;
    const seen = new Set();
    const widgets = [];
    for (const w of raw.widgets) {
      if (!w || typeof w.id !== 'string' || !meta[w.id] || seen.has(w.id) || widgets.length >= MAX_WIDGETS) continue;
      seen.add(w.id);
      const m = meta[w.id];
      const out = { id: w.id, size: m.sizes.includes(w.size) ? w.size : m.defaultSize };
      if (w.params && typeof w.params === 'object' && !Array.isArray(w.params)) {
        const params = {};
        Object.keys(w.params).slice(0, 8).forEach((k) => {
          const v = w.params[k];
          if (/^[a-zA-Z]{1,24}$/.test(k) && (typeof v === 'boolean' || (typeof v === 'number' && Number.isFinite(v)) || (typeof v === 'string' && v.length <= 32))) params[k] = v;
        });
        if (Object.keys(params).length) out.params = params;
      }
      widgets.push(out);
    }
    return { version: 1, widgets };
  }

  /** Copie profonde minimale d'une liste de widgets. */
  const clone = (widgets) => widgets.map((w) => Object.assign({}, w, w.params ? { params: Object.assign({}, w.params) } : {}));

  /** Déplace l'entrée `id` à l'index `to` (index dans la liste sans l'entrée déplacée). Renvoie une nouvelle liste. */
  function move(widgets, id, to) {
    const list = widgets.filter((w) => w.id !== id), item = widgets.find((w) => w.id === id);
    if (!item) return widgets;
    list.splice(TIO.clamp(to, 0, list.length), 0, item);
    return list;
  }
  const without = (widgets, id) => widgets.filter((w) => w.id !== id);
  const resized = (widgets, id, size) => widgets.map((w) => (w.id === id ? Object.assign({}, w, { size }) : w));
  const withParam = (widgets, id, key, value) => widgets.map((w) => (w.id === id ? Object.assign({}, w, { params: Object.assign({}, w.params, { [key]: value }) }) : w));
  const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);

  // ---------- persistance ----------
  const cacheKey = () => 'tio.home.layout.v1.' + (document.body.dataset.user || '');
  function readCache() {
    try { return JSON.parse(g.localStorage.getItem(cacheKey())); } catch (e) { return null; }
  }
  function writeCache(layout) {
    try { if (layout) g.localStorage.setItem(cacheKey(), JSON.stringify(layout)); else g.localStorage.removeItem(cacheKey()); } catch (e) { /* stockage indisponible : sans effet */ }
  }
  /** Layout du serveur, ou null s'il n'y en a pas (404 = jamais personnalisé). Les autres erreurs remontent. */
  async function load() {
    try {
      const res = await TIO.get(URL);
      return res && res.value ? res.value : null;
    } catch (e) {
      if (e && e.status === 404) return null;
      throw e;
    }
  }
  async function save(layout) { await TIO.put(URL, { value: layout }); writeCache(layout); }
  async function reset() { await TIO.api('DELETE', URL); writeCache(null); }

  TIO.homeLayout = { KEY, SIZES, MAX_WIDGETS, TEMPLATES, template, sanitize, clone, move, without, resized, withParam, same, readCache, writeCache, load, save, reset };
})(window);
