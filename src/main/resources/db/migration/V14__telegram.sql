-- V14 : canal Telegram (lot B) : liaisons user <-> chat par bot, jetons de liaison a usage unique (haches), remise differee (prochain essai, anti-doublon)
-- et types d'alertes Telegram par utilisateur. Idempotent (rejouable) : CREATE TABLE IF NOT EXISTS, information_schema + PREPARE/EXECUTE.

CREATE TABLE IF NOT EXISTS telegram_link (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    bot enum ('SYSTEM','USER') NOT NULL,
    chat_id bigint NOT NULL,
    linked_at datetime(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_telegram_link_user_bot UNIQUE (user_id, bot),
    CONSTRAINT uq_telegram_link_chat_bot UNIQUE (chat_id, bot),
    CONSTRAINT fk_telegram_link_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS telegram_link_token (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    bot enum ('SYSTEM','USER') NOT NULL,
    token_hash varchar(64) NOT NULL,
    expires_at datetime(6) NOT NULL,
    used_at datetime(6),
    PRIMARY KEY (id),
    KEY ix_telegram_token_hash (token_hash),
    CONSTRAINT fk_telegram_token_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification_delivery' AND column_name = 'next_attempt_at');
SET @s := IF(@c = 0, 'ALTER TABLE notification_delivery ADD COLUMN next_attempt_at datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'notification_delivery' AND index_name = 'ix_delivery_due');
SET @s := IF(@c = 0, 'CREATE INDEX ix_delivery_due ON notification_delivery (channel, status, next_attempt_at)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'notification_delivery' AND index_name = 'uq_delivery_notification_channel');
SET @s := IF(@c = 0, 'ALTER TABLE notification_delivery ADD CONSTRAINT uq_delivery_notification_channel UNIQUE (notification_id, channel)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'telegram_types');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN telegram_types varchar(200) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
