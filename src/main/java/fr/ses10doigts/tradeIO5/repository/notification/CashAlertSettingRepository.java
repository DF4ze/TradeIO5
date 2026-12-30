package fr.ses10doigts.tradeIO5.repository.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.CashAlertSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashAlertSettingRepository extends JpaRepository<CashAlertSetting, Long> {
}
