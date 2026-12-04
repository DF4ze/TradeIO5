package fr.ses10doigts.tradeIO5.service.user.password;

import java.nio.charset.StandardCharsets;

/** Règles d'un mot de passe choisi par l'utilisateur (changement et réinitialisation). */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    /** Limite BCrypt : les octets au-delà seraient ignorés. */
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    /** @throws IllegalArgumentException avec un message affichable */
    public static void require(String password, String confirmation) {
        if (password == null || password.length() < MIN_LENGTH || password.isBlank()) {
            throw new IllegalArgumentException("Le mot de passe doit contenir au moins " + MIN_LENGTH + " caractères");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalArgumentException("Mot de passe trop long");
        }
        if (!password.equals(confirmation)) {
            throw new IllegalArgumentException("Les deux saisies ne correspondent pas");
        }
    }
}
