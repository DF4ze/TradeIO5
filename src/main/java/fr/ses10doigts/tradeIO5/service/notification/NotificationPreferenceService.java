package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationPreference;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationPreferenceRepository;
import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Préférences de notification : une case par (user, événement, canal). Valeur effective = case non applicable : non ; verrouillée : oui ;
 * sinon la ligne du user, à défaut le défaut de {@link NotificationCatalog}. Les événements admin n'existent que pour un admin.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationPreferenceService {

    /** Case modifiée par le user. */
    public record Change(String code, PreferenceChannel channel, boolean enabled) {
    }

    private final NotificationPreferenceRepository repository;

    /** Canaux effectifs de chaque événement du catalogue pour ce user. */
    @Transactional(readOnly = true)
    public Map<NotificationCatalog, Set<PreferenceChannel>> matrix(User user) {
        Map<String, Map<PreferenceChannel, Boolean>> stored = new java.util.HashMap<>();
        for (NotificationPreference p : repository.findByUser(user)) {
            stored.computeIfAbsent(p.getEventCode(), k -> new EnumMap<>(PreferenceChannel.class)).put(p.getChannel(), p.isEnabled());
        }
        Map<NotificationCatalog, Set<PreferenceChannel>> out = new EnumMap<>(NotificationCatalog.class);
        for (NotificationCatalog event : NotificationCatalog.values()) {
            out.put(event, effective(user, event, stored.getOrDefault(event.name(), Map.of())));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Set<PreferenceChannel> channels(User user, NotificationCatalog event) {
        return matrix(user).get(event);
    }

    @Transactional(readOnly = true)
    public boolean wants(User user, NotificationCatalog event, PreferenceChannel channel) {
        return channels(user, event).contains(channel);
    }

    /**
     * Enregistre les cases modifiées. Événement inconnu, indisponible, non proposé à ce user ou case non applicable :
     * {@link IllegalArgumentException} (rien écrit). Une case verrouillée reste cochée quoi qu'on demande.
     */
    @Transactional
    public void update(User user, List<Change> changes) {
        if (changes == null) {
            return;
        }
        changes.forEach(c -> check(user, c));
        List<NotificationPreference> rows = repository.findByUser(user);
        for (Change change : changes) {
            NotificationCatalog event = NotificationCatalog.valueOf(change.code());
            if (event.locked().contains(change.channel())) {
                continue;
            }
            NotificationPreference row = rows.stream()
                    .filter(r -> r.getEventCode().equals(change.code()) && r.getChannel() == change.channel()).findFirst()
                    .orElseGet(() -> {
                        NotificationPreference created = NotificationPreference.builder().user(user).eventCode(change.code())
                                .channel(change.channel()).build();
                        rows.add(created);
                        return created;
                    });
            row.setEnabled(change.enabled());
            repository.save(row);
        }
    }

    /** Rétablit les défauts : supprime toutes les lignes du user. */
    @Transactional
    public void reset(User user) {
        long removed = repository.deleteByUser(user);
        log.info("Notifications : défauts rétablis pour {} ({} case(s) effacée(s))", user.getUsername(), removed);
    }

    public static boolean offered(User user, NotificationCatalog event) {
        return event.available() && (event.flow() == NotificationFlow.USER || isAdmin(user));
    }

    public static boolean isAdmin(User user) {
        return user.getRoles() != null && user.getRoles().stream().anyMatch(r -> r.getName() == ERole.ROLE_ADMIN);
    }

    private static Set<PreferenceChannel> effective(User user, NotificationCatalog event, Map<PreferenceChannel, Boolean> stored) {
        Set<PreferenceChannel> out = EnumSet.noneOf(PreferenceChannel.class);
        if (!offered(user, event)) {
            return out;
        }
        for (PreferenceChannel channel : event.applicable()) {
            if (event.locked().contains(channel) || stored.getOrDefault(channel, event.defaults().contains(channel))) {
                out.add(channel);
            }
        }
        return out;
    }

    private static void check(User user, Change change) {
        NotificationCatalog event = java.util.Arrays.stream(NotificationCatalog.values()).filter(e -> e.name().equals(change.code())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("événement inconnu : " + change.code()));
        if (!offered(user, event) || change.channel() == null || !event.applicable().contains(change.channel())) {
            throw new IllegalArgumentException("réglage non proposé : " + change.code() + " / " + change.channel());
        }
    }
}
