package fr.ses10doigts.tradeIO5.service.user.email;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Règles d'une adresse e-mail (source unique) : normalisation (trim, minuscules), format, longueur, domaines interdits
 * ({@code tradeio.users.email.blocked-domains}, sous-domaines compris ; le placeholder {@value #PLACEHOLDER_DOMAIN} l'est toujours).
 * L'unicité (insensible à la casse) se vérifie en base.
 */
@Component
public class EmailPolicy {

    /** Domaine du placeholder historique des comptes créés par l'admin (non distribuable). */
    public static final String PLACEHOLDER_DOMAIN = "tradeio.local";
    public static final String DEFAULT_BLOCKED = "example.com,example.org,localhost";
    public static final int MAX_LENGTH = 254;

    private static final Pattern FORMAT = Pattern.compile("^[a-z0-9!#$%&'*+/=?^_`{|}~.-]{1,64}@([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,}$");

    private final Set<String> blocked = new LinkedHashSet<>();

    public EmailPolicy(@Value("${tradeio.users.email.blocked-domains:" + DEFAULT_BLOCKED + "}") String blockedDomains) {
        blocked.add(PLACEHOLDER_DOMAIN);
        Arrays.stream(blockedDomains.split(",")).map(d -> d.trim().toLowerCase(Locale.ROOT)).filter(d -> !d.isEmpty()).forEach(blocked::add);
    }

    public static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isPlaceholder(String email) {
        return normalize(email).endsWith("@" + PLACEHOLDER_DOMAIN);
    }

    public boolean isBlocked(String email) {
        String e = normalize(email);
        String domain = e.substring(e.lastIndexOf('@') + 1);
        return blocked.stream().anyMatch(b -> domain.equals(b) || domain.endsWith("." + b));
    }

    /** @return l'adresse normalisée ; @throws IllegalArgumentException avec un message affichable */
    public String require(String email) {
        String e = normalize(email);
        if (e.isEmpty()) {
            throw new IllegalArgumentException("Adresse e-mail obligatoire");
        }
        if (e.length() > MAX_LENGTH || e.contains("..") || !FORMAT.matcher(e).matches()) {
            throw new IllegalArgumentException("Adresse e-mail invalide");
        }
        if (isBlocked(e)) {
            throw new IllegalArgumentException("Domaine d'adresse e-mail non autorisé");
        }
        return e;
    }
}
