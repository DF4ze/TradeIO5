package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.NotificationDtos.NotificationDto;
import fr.ses10doigts.tradeIO5.model.dto.NotificationDtos.NotificationPageDto;
import fr.ses10doigts.tradeIO5.model.dto.NotificationDtos.UnreadCountDto;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationRepository;
import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Notifications persistées : création à la <b>transition</b> (une notification par condition, tant qu'elle dure), clôture à la
 * disparition de la condition, lecture / marquage lu (canal On App). Flux USER : les événements du user sur ses propres actifs
 * (admin compris) ; flux ADMIN : alarmes SYSTEM du Docteur, créées uniquement pour les admins. Un user ne voit jamais le flux d'un autre.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final NotificationDeliveryRepository deliveries;
    private final UserRepository users;
    private final DomainClock clock;
    private final NotificationPreferenceService preferences;
    /** Canaux différés (Telegram) ; absents dans les tests unitaires. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private List<NotificationChannelEnqueuer> channels = List.of();

    /**
     * Notifie {@code recipient} si au moins un canal veut l'événement et si la condition n'a pas déjà de notification ouverte. Une gravité en hausse clôt l'ancienne et en crée
     * une nouvelle (escalade) ; une gravité égale ou plus basse ne change rien. @return true si une notification a été créée.
     */
    @Transactional
    public boolean publish(User recipient, NotificationEvent event) {
        Set<PreferenceChannel> wanted = wanted(recipient, event);
        if (wanted.isEmpty()) {
            return false;
        }
        Instant now = clock.now();
        Optional<Notification> open = notifications.findFirstByUserAndDedupKeyAndClearedAtIsNullOrderByIdDesc(recipient, event.dedupKey());
        if (open.isPresent()) {
            Notification current = open.get();
            if (event.severity().rank() <= current.getSeverity().rank()) {
                return false;
            }
            close(current, now);
            notifications.save(current);
        }
        Notification created = notifications.save(Notification.builder().user(recipient).flow(event.flow()).type(event.type())
                .severity(event.severity()).dedupKey(event.dedupKey()).message(cut(event.message())).assetSymbol(event.assetSymbol()).provider(event.provider())
                .createdAt(now).build());
        if (wanted.contains(PreferenceChannel.ON_APP)) {
            deliveries.save(NotificationDelivery.builder().notification(created).channel(DeliveryChannel.ON_APP).status(DeliveryStatus.SENT)
                    .attempts(1).sentAt(now).build());
        }
        for (NotificationChannelEnqueuer channel : channels) {
            try {
                channel.enqueue(created);
            } catch (RuntimeException e) {
                log.warn("Remise différée impossible pour la notification {} : {}", created.getId(), e.toString());
            }
        }
        log.info("Notification {} créée pour {} [{}] {}", event.type(), recipient.getUsername(), event.severity(), event.dedupKey());
        return true;
    }

    /**
     * Aligne le flux USER de {@code user} sur les conditions actuelles : notifie les nouvelles, clôt celles qui ont disparu ou que le user ne veut
     * plus sur aucun canal. Un événement ponctuel ({@link NotificationCatalog#oneShot()}) n'est clos que par péremption ou par un plus récent.
     */
    @Transactional
    public void syncUserFlow(User user, List<NotificationEvent> current) {
        Set<String> keys = new HashSet<>();
        for (NotificationEvent event : current) {
            if (!wanted(user, event).isEmpty()) {
                keys.add(event.dedupKey());
                publish(user, event);
            }
        }
        Instant now = clock.now();
        for (Notification open : notifications.findByUserAndFlowAndClearedAtIsNull(user, NotificationFlow.USER)) {
            // Le récap quotidien n'est pas une condition dérivée : il est remplacé par le suivant (DailyRecapService), jamais clos par l'alignement.
            // CASH_LOW : évalué une fois par jour par CashAlertService, qui seul la clôt.
            if (open.getType() == NotificationType.DAILY_RECAP || open.getType() == NotificationType.CASH_LOW
                    || keys.contains(open.getDedupKey())) {
                continue;
            }
            if (NotificationCatalog.of(open.getType(), open.getSeverity()).oneShot() && !outdated(open, keys, now)) {
                continue;
            }
            close(open, now);
            notifications.save(open);
            log.info("Notification {} clôturée pour {} (condition disparue) {}", open.getType(), user.getUsername(), open.getDedupKey());
        }
    }

    /** Notifications USER ouvertes d'un type (pour les conditions pilotées hors alignement). */
    @Transactional(readOnly = true)
    public List<Notification> openOf(User user, NotificationType type) {
        return notifications.findByUserAndFlowAndClearedAtIsNull(user, NotificationFlow.USER).stream()
                .filter(n -> n.getType() == type).toList();
    }

    /** Clôt une notification dont la condition a disparu. */
    @Transactional
    public void clear(Notification open) {
        close(open, clock.now());
        notifications.save(open);
    }

    /** Met à jour en silence (aucune nouvelle remise) la cible et le texte d'une notification ouverte. */
    @Transactional
    public void amend(Notification open, String dedupKey, String message) {
        open.setDedupKey(dedupKey);
        open.setMessage(cut(message));
        notifications.save(open);
    }

    /** Événement ponctuel périmé, ou remplacé par un autre de la même cible (clé identique hors dernier segment). */
    private static boolean outdated(Notification open, Set<String> keys, Instant now) {
        String target = open.getDedupKey().substring(0, open.getDedupKey().lastIndexOf(':') + 1);
        return open.getCreatedAt().isBefore(now.minus(Duration.ofDays(NotificationDefaults.ONE_SHOT_TTL_DAYS)))
                || keys.stream().anyMatch(k -> k.startsWith(target));
    }

    /** Clôt une notification : condition disparue => aussi marquée lue (le badge de la cloche ne compte plus que les conditions actives). */
    private static void close(Notification n, Instant now) {
        n.setClearedAt(now);
        if (n.getReadAt() == null) {
            n.setReadAt(now);
        }
    }

    private Set<PreferenceChannel> wanted(User user, NotificationEvent event) {
        return preferences.channels(user, NotificationCatalog.of(event.type(), event.severity()));
    }

    /** Notifie tous les admins (flux ADMIN). Transaction propre : un échec n'affecte pas l'appelant (cycle de vie des alarmes). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void publishToAdmins(NotificationEvent event) {
        for (User admin : users.findDistinctByRoles_NameAndEnabledTrueAndArchivedAtIsNull(ERole.ROLE_ADMIN)) {
            publish(admin, event);
        }
    }

    /** Clôt, chez tous les admins, la notification ouverte portant cette clé. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void clearForAdmins(String dedupKey) {
        Instant now = clock.now();
        for (Notification open : notifications.findByFlowAndDedupKeyAndClearedAtIsNull(NotificationFlow.ADMIN, dedupKey)) {
            close(open, now);
            notifications.save(open);
        }
    }

    @Transactional(readOnly = true)
    public NotificationPageDto list(User user, boolean unreadOnly, int page, int size) {
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), NotificationDefaults.PAGE_MAX));
        Set<NotificationFlow> flows = visibleFlows(user);
        Page<Notification> found = notifications.findOnApp(user, flows, unreadOnly, request);
        return new NotificationPageDto(found.getContent().stream().map(NotificationService::toDto).toList(), found.getTotalElements(),
                request.getPageNumber(), request.getPageSize());
    }

    @Transactional(readOnly = true)
    public UnreadCountDto unreadCount(User user) {
        long own = notifications.countUnreadOnApp(user, NotificationFlow.USER);
        long admin = NotificationPreferenceService.isAdmin(user) ? notifications.countUnreadOnApp(user, NotificationFlow.ADMIN) : 0;
        return new UnreadCountDto(own, admin, own + admin);
    }

    /** Marque lue une notification du user (404 si elle n'est pas la sienne ou si son flux ne lui est pas visible). */
    @Transactional
    public void markRead(User user, Long id) {
        Notification n = notifications.findByIdAndUser(id, user).filter(x -> visibleFlows(user).contains(x.getFlow()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "notification inconnue"));
        if (n.getReadAt() == null) {
            n.setReadAt(clock.now());
            notifications.save(n);
        }
    }

    @Transactional
    public int markAllRead(User user) {
        return notifications.markAllRead(user, visibleFlows(user), clock.now());
    }

    private static Set<NotificationFlow> visibleFlows(User user) {
        return NotificationPreferenceService.isAdmin(user) ? EnumSet.allOf(NotificationFlow.class) : EnumSet.of(NotificationFlow.USER);
    }

    private static NotificationDto toDto(Notification n) {
        return new NotificationDto(n.getId(), n.getFlow(), n.getType(), n.getSeverity(), n.getMessage(), n.getAssetSymbol(), n.getProvider(), n.getCreatedAt(),
                n.getReadAt(), n.getClearedAt() == null);
    }

    private static String cut(String text) {
        return text == null || text.length() <= Notification.TEXT_MAX ? text : text.substring(0, Notification.TEXT_MAX);
    }
}
