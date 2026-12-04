package fr.ses10doigts.tradeIO5.service.user.email;

import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.Role;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("AdminUserEmailService : compte technique")
class AdminUserEmailServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final EmailVerificationService verification = mock(EmailVerificationService.class);
    private final AdminUserEmailService service = new AdminUserEmailService(users,
            new EmailPolicy(EmailPolicy.DEFAULT_BLOCKED), verification, mock(AdminActionLogService.class));

    private User stored(String username) {
        Role role = new Role();
        role.setName(User.SYSTEM_USERNAME.equals(username) ? ERole.ROLE_SYS : ERole.ROLE_ADMIN);
        User user = User.builder().id(1L).username(username).email("old@example.com").roles(Set.of(role)).build();
        when(users.findById(1L)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    @DisplayName("compte autre que System : adresse modifiable")
    void otherAccountCanBeChanged() {
        User owner = stored("OKlm");
        when(verification.sendLink(owner)).thenReturn(LinkSendStatus.SENT);

        service.change("OKlm", 1L, "clem@mail.fr");

        verify(verification).assign(owner, "clem@mail.fr");
        verify(verification).sendLink(owner);
    }

    @Test
    @DisplayName("System : refusé")
    void systemIsRefused() {
        stored(User.SYSTEM_USERNAME);

        assertThatThrownBy(() -> service.change("OKlm", 1L, "clem@mail.fr")).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(verification);
    }
}
