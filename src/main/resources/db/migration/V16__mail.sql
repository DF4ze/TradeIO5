-- V16 : canal Mail (lot C) : types de notification envoyes par e-mail, par utilisateur (NULL = jamais regle : defauts du code).
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'mail_types');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN mail_types varchar(200) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
