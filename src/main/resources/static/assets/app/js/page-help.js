/* Aide : sommaire à gauche (groupes, n° 1 = « Comment démarrer ? »), page sélectionnée à droite. Source unique : GET /api/help
 * (docs/user/, pages publiques). Le markdown est rendu par marked (vendor/marked.umd.js) ; il vient du dépôt, jamais d'un
 * utilisateur, et le serveur refuse tout HTML brut et tout lien hors ancre #id / https. L'ancre de l'URL (#id) choisit la page. */
(function (g) {
  'use strict';
  const TIO = g.TIO, h = TIO.h, ui = TIO.ui;

  /** Sommaire groupé, dans l'ordre reçu (ordre croissant). */
  function menu(pages, current, onPick) {
    const groups = [];
    pages.forEach((p) => {
      let grp = groups.find((x) => x.name === p.groupe);
      if (!grp) { grp = { name: p.groupe, items: [] }; groups.push(grp); }
      grp.items.push(p);
    });
    let n = 0;
    return h('nav', { class: 'help-toc', 'aria-label': "Sommaire de l'aide" }, groups.map((grp) => h('div', null,
      h('span', { class: 'help-group' }, grp.name),
      grp.items.map((p) => {
        n += 1;
        return h('a', { href: '#' + p.id, class: 'help-link', 'aria-current': p.id === current ? 'page' : null,
          onclick: (e) => { e.preventDefault(); onPick(p.id); } }, h('span', { class: 'help-n', 'aria-hidden': 'true' }, String(n)), h('span', null, p.titre));
      }))));
  }

  function article(page) {
    const box = h('article', { class: 'help-body card' });
    // Document inerte (DOMParser) puis déplacement des nœuds : pas d'API HTML directe. Le markdown est filtré côté serveur
    // (HelpParser : pas de HTML brut, liens limités à « #id » et « https:// »).
    const doc = new g.DOMParser().parseFromString(g.marked.parse(page.markdown, { gfm: true, breaks: false }), 'text/html');
    box.append(...doc.body.childNodes);
    // Ancres internes : « #id » charge la page demandée sans recharger.
    box.querySelectorAll('a[href^="#"]').forEach((a) => a.addEventListener('click', (e) => {
      e.preventDefault();
      g.location.hash = a.getAttribute('href');
    }));
    box.querySelectorAll('a[href^="https://"]').forEach((a) => { a.target = '_blank'; a.rel = 'noopener noreferrer'; });
    return box;
  }

  TIO.start((root) => {
    const content = h('div', { class: 'help-content' });
    const side = h('div', { class: 'help-side' });
    let pages = [];

    const show = (id) => {
      const page = pages.find((p) => p.id === id) || pages[0];
      if (!page) return;
      TIO.mount(side, menu(pages, page.id, (pick) => { g.location.hash = '#' + pick; }));
      ui.load(content, () => TIO.get('/api/help/' + encodeURIComponent(page.id)), (data) => article(data));
      g.scrollTo({ top: 0 });
    };

    TIO.mount(root, ui.pageHeader('Aide'), h('div', { class: 'help-layout' }, side, content));
    ui.load(side, () => TIO.get('/api/help'), (list) => {
      pages = list;
      if (!list.length) return ui.empty("Aide en préparation", "Les pages d'aide arrivent bientôt.");
      setTimeout(() => show(g.location.hash.slice(1)), 0);
      return h('div');
    });
    g.addEventListener('hashchange', () => show(g.location.hash.slice(1)));
  });
})(window);
