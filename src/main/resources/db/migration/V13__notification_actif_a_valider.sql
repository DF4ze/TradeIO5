-- V13 : type de notification ASSET_TO_VALIDATE (actif a valider, flux admin) : ajout de la valeur a l'enum natif notification.type.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'type' AND column_type LIKE '%''ASSET_TO_VALIDATE''%');
SET @s := IF(@c = 0, "ALTER TABLE notification MODIFY COLUMN type enum ('ASSET_TO_VALIDATE','BUY_BLOCKED','CREDENTIAL_PROBLEM','DATA_UNAVAILABLE','DOCTOR_ALARM','NOT_TRADABLE','PLAN_PROBLEM','TRANSIT_STOCK') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
