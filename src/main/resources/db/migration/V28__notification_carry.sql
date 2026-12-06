-- V28 : type de notification CARRY (achat reporte sous le minimum du provider) : ajout de la valeur a l'enum natif notification.type.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'type' AND column_type LIKE '%''CARRY''%');
SET @s := IF(@c = 0, "ALTER TABLE notification MODIFY COLUMN type enum ('ASSET_TO_VALIDATE','BAND_LIMIT','BUY_BLOCKED','CARRY','CREDENTIAL_PROBLEM','DAILY_RECAP','DATA_UNAVAILABLE','DOCTOR_ALARM','LINK_SUSPENDED','NOT_TRADABLE','ORDER_CLAMPED','ORDER_UNKNOWN','PLAN_INCOMPLETE','PLAN_PROBLEM','REGIME_SWITCH','TRANSIT_STOCK') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
