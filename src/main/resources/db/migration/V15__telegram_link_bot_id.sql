-- V15 : identite Telegram du bot (getMe) enregistree a la liaison : un changement de token vers un autre bot invalide les liaisons existantes.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'telegram_link' AND column_name = 'bot_user_id');
SET @s := IF(@c = 0, 'ALTER TABLE telegram_link ADD COLUMN bot_user_id bigint NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
