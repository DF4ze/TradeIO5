package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.CashAlertSetting;
import fr.ses10doigts.tradeIO5.repository.notification.CashAlertSettingRepository;
import fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class CashAlertSettingServiceTest {

    private final CashAlertSettingRepository repository = mock(CashAlertSettingRepository.class);
    private final CashAlertSettingService service =
            new CashAlertSettingService(repository, mock(AdminActionLogService.class), mock(DomainClock.class));

    @Test
    void defautsSansLigne() {
        assertEquals(List.of(30, 14, 7), service.tiers().days());
    }

    @Test
    void paliersStrictementDecroissants() {
        assertThrows(IllegalArgumentException.class, () -> service.update(new CashAlertSettingService.Tiers(30, 30, 7), "admin"));
        assertThrows(IllegalArgumentException.class, () -> service.update(new CashAlertSettingService.Tiers(30, 14, 0), "admin"));
        verify(repository, never()).save(any(CashAlertSetting.class));
        service.update(new CashAlertSettingService.Tiers(45, 20, 5), "admin");
        verify(repository).save(any(CashAlertSetting.class));
    }
}
