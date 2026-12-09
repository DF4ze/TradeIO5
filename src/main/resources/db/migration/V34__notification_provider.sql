-- V34 : provider cite par une notification (colonne facultative, a cote de asset_symbol).
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'provider');
SET @s := IF(@c = 0, "ALTER TABLE notification ADD COLUMN provider varchar(24) NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
