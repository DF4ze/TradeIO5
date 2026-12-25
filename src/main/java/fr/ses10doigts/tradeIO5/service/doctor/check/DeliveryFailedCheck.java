package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Un message Telegram ou e-mail n'est pas parti sur la fenêtre : un résultat par canal externe. */
@Component
@RequiredArgsConstructor
public class DeliveryFailedCheck implements DoctorCheck {

    private final NotificationDeliveryRepository deliveries;
    private final DomainClock clock;

    @Override
    public String id() {
        return "DELIVERY_FAILED";
    }

    @Override
    public String label() {
        return "Messages Telegram / e-mail non partis";
    }

    @Override
    public DoctorFamily family() {
        return DoctorFamily.INFRA;
    }

    @Override
    public DoctorImpact impact() {
        return DoctorImpact.INFO;
    }

    @Override
    public AlarmCategory category() {
        return AlarmCategory.SYSTEM;
    }

    @Override
    public List<CheckResult> run() {
        List<NotificationDelivery> undelivered = deliveries.findUndelivered(clock.now().minus(DoctorDefaults.DELIVERY_FAILED_WINDOW),
                DeliveryStatus.FAILED, DeliveryStatus.SKIPPED);
        List<CheckResult> results = new ArrayList<>();
        for (DeliveryChannel channel : List.of(DeliveryChannel.TELEGRAM, DeliveryChannel.MAIL)) {
            List<NotificationDelivery> found = undelivered.stream().filter(d -> d.getChannel() == channel).toList();
            String subject = "canal " + channel;
            results.add(found.isEmpty() ? CheckResult.ok(subject, "aucun message perdu sur 24 h")
                    : CheckResult.warn(subject, found.size() + " message(s) non parti(s) sur 24 h ; dernier : " + found.getLast().getError()));
        }
        return results;
    }
}
