package fr.ses10doigts.tradeIO5.service.user;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Temporisation des liens redemandés par un utilisateur : {@link #DELAYS}, puis blocage jusqu'à repasser sous le quota sur {@link #WINDOW}. */
public final class LinkThrottle {

    public static final Duration WINDOW = Duration.ofDays(1);
    /** Attente après le n-ième lien de la fenêtre ; au-delà, quota atteint ({@code taille + 1} liens). */
    public static final List<Duration> DELAYS = List.of(Duration.ofMinutes(5), Duration.ofMinutes(30));

    private LinkThrottle() {
    }

    /** @param issued émissions de la fenêtre, la plus récente d'abord ; @return fin de temporisation, nulle si un envoi est possible */
    public static Instant nextSendAt(List<Instant> issued, Instant now) {
        Instant next = null;
        if (issued.size() > DELAYS.size()) {
            next = issued.get(DELAYS.size()).plus(WINDOW);
        } else if (!issued.isEmpty()) {
            next = issued.getFirst().plus(DELAYS.get(issued.size() - 1));
        }
        return next != null && next.isAfter(now) ? next : null;
    }
}
