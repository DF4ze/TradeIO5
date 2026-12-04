package fr.ses10doigts.tradeIO5.repository.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.MailRedirectSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MailRedirectSettingRepository extends JpaRepository<MailRedirectSetting, Long> {
}
