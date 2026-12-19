package fr.ses10doigts.tradeIO5.service.help;

/**
 * Page d'aide utilisateur lue dans {@code docs/user/} (embarquée sous {@code help/} dans le jar).
 *
 * @param id       identifiant stable (ancre de la page Aide, argument de {@code get_help})
 * @param titre    titre affiché
 * @param groupe   menu auquel la page appartient
 * @param ordre    rang dans le sommaire (1 = Comment démarrer ?)
 * @param resume   une phrase
 * @param isPublic {@code false} = brouillon, jamais servi
 * @param markdown contenu
 */
public record HelpPage(String id, String titre, String groupe, int ordre, String resume, boolean isPublic, String markdown) {
}
