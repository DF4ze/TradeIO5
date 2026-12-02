package fr.ses10doigts.tradeIO5.repository.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramLink;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TelegramLinkRepository extends JpaRepository<TelegramLink, Long> {

    Optional<TelegramLink> findByUserAndBot(User user, TelegramBotRole bot);

    Optional<TelegramLink> findByChatIdAndBot(Long chatId, TelegramBotRole bot);

    List<TelegramLink> findByUser(User user);
}
