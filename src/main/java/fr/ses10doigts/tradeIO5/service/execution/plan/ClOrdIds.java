package fr.ses10doigts.tradeIO5.service.execution.plan;


import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Identifiant client déterministe d'une étape : {@code t5} + longueur et valeur du userId (base 36) + longueur et valeur du
 * walletId (base 36) + actif + {@code yyyyMMdd} + rang sur 2 chiffres. Les longueurs lèvent
 * toute ambiguïté entre userId et walletId. Alphanumérique, 32 caractères maximum (limite OKX) ; mêmes entrées => même
 * identifiant ; deux wallets du même actif => identifiants distincts.
 */
public final class ClOrdIds {

    public static final int MAX_LENGTH = 32;
    private static final String PREFIX = "t5";
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private ClOrdIds() {
    }

    public static String of(long userId, long walletId, String assetSymbol, LocalDate day, int rank) {
        String id = PREFIX + base36(userId) + base36(walletId) + assetSymbol.toLowerCase() + DAY.format(day) + String.format("%02d", rank);
        if (id.length() > MAX_LENGTH || !id.chars().allMatch(c -> Character.isLetterOrDigit(c) && c < 128)) {
            throw new IllegalStateException("clOrdId invalide : " + id);
        }
        return id;
    }

    /**
     * Identifiant du n-ième envoi d'une même étape (retry de la jambe 2) : l'identifiant de base pour le 1er envoi, puis
     * {@code <base>r<n>}. Un ordre IOC refusé ou annulé ne peut pas être renvoyé sous le même identifiant.
     */
    public static String attempt(String base, int attempt) {
        if (attempt <= 1) {
            return base;
        }
        String id = base + "r" + attempt;
        if (id.length() > MAX_LENGTH) {
            throw new IllegalStateException("clOrdId de retry invalide : " + id);
        }
        return id;
    }

    /** Identifiant de base d'un identifiant d'essai (suffixe {@code r<n>} après le rang à 2 chiffres retiré). */
    public static String baseOf(String id) {
        return id.replaceFirst("(?<=\\d{2})r\\d+$", "");
    }

    /** Numéro d'essai porté par un identifiant (1 sans suffixe). */
    public static int attemptOf(String id) {
        String base = baseOf(id);
        return base.equals(id) ? 1 : Integer.parseInt(id.substring(base.length() + 1));
    }

    /** Longueur (1 caractère base 36) puis valeur en base 36. */
    private static String base36(long value) {
        String digits = Long.toString(value, 36);
        return Integer.toString(digits.length(), 36) + digits;
    }
}
