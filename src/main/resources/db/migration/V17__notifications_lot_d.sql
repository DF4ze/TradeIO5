-- V17 : notifications lot D : recap quotidien (heure, canaux, jalon), heures calmes (plage, report des remises), type LINK_SUSPENDED / DAILY_RECAP,
-- proprietaire utilisateur d'une alarme (notification user d'un lien suspendu).
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'recap_enabled');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN recap_enabled bit NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'recap_mail');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN recap_mail bit NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'recap_telegram');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN recap_telegram bit NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'recap_minute');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN recap_minute int NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'quiet_start_min');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN quiet_start_min int NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'quiet_end_min');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN quiet_end_min int NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'last_recap_at');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN last_recap_at datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification_delivery' AND column_name = 'defer_until');
SET @s := IF(@c = 0, 'ALTER TABLE notification_delivery ADD COLUMN defer_until datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'doctor_alarm' AND column_name = 'owner_user_id');
SET @s := IF(@c = 0, 'ALTER TABLE doctor_alarm ADD COLUMN owner_user_id bigint NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'type' AND column_type LIKE '%''DAILY_RECAP''%');
SET @s := IF(@c = 0, "ALTER TABLE notification MODIFY COLUMN type enum ('ASSET_TO_VALIDATE','BUY_BLOCKED','CREDENTIAL_PROBLEM','DAILY_RECAP','DATA_UNAVAILABLE','DOCTOR_ALARM','LINK_SUSPENDED','NOT_TRADABLE','PLAN_PROBLEM','TRANSIT_STOCK') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
