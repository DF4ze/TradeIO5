package fr.ses10doigts.tradeIO5.model.entity.notification;

import fr.ses10doigts.tradeIO5.security.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Liaison d'un user à un chat Telegram pour un bot donné. Un user a au plus une liaison par bot ; un chat n'est lié qu'à un user par bot. */
@Entity
@Table(name = "telegram_link", uniqueConstraints = {
        @UniqueConstraint(name = "uq_telegram_link_user_bot", columnNames = {"user_id", "bot"}),
        @UniqueConstraint(name = "uq_telegram_link_chat_bot", columnNames = {"chat_id", "bot"})})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TelegramLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private TelegramBotRole bot;

    @Column(name = "chat_id", nullable = false)
    private Long chatId;

    @Column(nullable = false)
    private Instant linkedAt;

    /** Identifiant Telegram du bot au moment de la liaison (getMe) ; si le token change pour un autre bot, la liaison n'est plus valable. Nul = inconnu (adopté au prochain contrôle). */
    private Long botUserId;
}
