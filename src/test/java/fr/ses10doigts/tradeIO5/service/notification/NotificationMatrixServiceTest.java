package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationPreferenceRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRecipientResolver;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramBotsGateway;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramLinkService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("NotificationMatrixService : vue de la matrice, canaux non configurés")
class NotificationMatrixServiceTest {

    private final TelegramBotsGateway bots = mock(TelegramBotsGateway.class);
    private final MailGateway mail = mock(MailGateway.class);
    private final NotificationMatrixService service = new NotificationMatrixService(
            new NotificationPreferenceService(mock(NotificationPreferenceRepository.class)), bots, mock(TelegramLinkService.class), mail,
            mock(MailRecipientResolver.class));
    private final User user = User.builder().id(1L).username("alice").roles(Set.of()).build();

    @Test
    @DisplayName("bot disponible non lié, relais absent : colonnes non configurées et expliquées, cases conservées ; pas de section admin")
    void unconfigured() {
        when(bots.available(any(TelegramBotRole.class))).thenReturn(true);
        NotificationMatrixService.Matrix matrix = service.view(user);
        assertEquals(1, matrix.sections().size());
        NotificationMatrixService.Section section = matrix.sections().getFirst();
        for (NotificationMatrixService.Column column : section.columns()) {
            if (column.channel() == PreferenceChannel.TELEGRAM || column.channel() == PreferenceChannel.MAIL) {
                assertFalse(column.configured());
                assertNotNull(column.reason());
            } else {
                assertTrue(column.configured());
            }
        }
        NotificationMatrixService.Row first = section.groups().getFirst().rows().getFirst();
        assertTrue(first.cells().get(PreferenceChannel.TELEGRAM).enabled());
        assertTrue(first.cells().get(PreferenceChannel.ON_APP).locked());
        assertTrue(section.groups().stream().flatMap(g -> g.rows().stream()).noneMatch(r -> r.code().equals("MACRO_EVENT")));
    }
}
