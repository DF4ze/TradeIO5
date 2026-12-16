-- V45 : alerte « cash bas » : type de notification CASH_LOW et seuil d'autonomie par user (jours ; NULL = defaut).
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'type' AND column_type LIKE '%''CASH_LOW''%');
SET @s := IF(@c = 0, "ALTER TABLE notification MODIFY COLUMN type enum ('ASSET_TO_VALIDATE','BAND_LIMIT','BUY_BLOCKED','CARRY','CASH_LOW','CREDENTIAL_PROBLEM','DAILY_RECAP','DATA_UNAVAILABLE','DOCTOR_ALARM','LINK_SUSPENDED','NOT_TRADABLE','ORDER_CLAMPED','ORDER_UNKNOWN','PLAN_INCOMPLETE','PLAN_PROBLEM','REGIME_SWITCH','RETURN_CANCELLED','RETURN_DONE','RETURN_SIGNAL_OPPOSITE','TRANSIT_STOCK') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'cash_alert_days');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN cash_alert_days int NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
