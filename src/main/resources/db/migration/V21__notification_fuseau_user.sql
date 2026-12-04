-- V21 : fuseau horaire par utilisateur (heures calmes, recap quotidien) ; NULL = Europe/Paris.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'time_zone');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN time_zone varchar(64) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
