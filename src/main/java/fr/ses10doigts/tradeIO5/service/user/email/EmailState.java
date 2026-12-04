package fr.ses10doigts.tradeIO5.service.user.email;

import fr.ses10doigts.tradeIO5.security.model.User;

/** État d'affichage de l'adresse d'un utilisateur. */
public enum EmailState {
    PLACEHOLDER, UNVERIFIED, VERIFIED;

    public static EmailState of(User user) {
        if (EmailPolicy.isPlaceholder(user.getEmail())) {
            return PLACEHOLDER;
        }
        return user.isEmailVerified() ? VERIFIED : UNVERIFIED;
    }
}
