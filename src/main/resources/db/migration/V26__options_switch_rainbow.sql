-- V26 : options de switch Bull / Bear du Rainbow ATR (desactivees par defaut) et etat moteur associe.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_preset' AND column_name = 'sell_all_on_bear_switch');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_preset ADD COLUMN sell_all_on_bear_switch bit NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_preset' AND column_name = 'bear_switch_cooldown_days');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_preset ADD COLUMN bear_switch_cooldown_days integer NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_preset' AND column_name = 'bull_switch_rebuy_cash_pct');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_preset ADD COLUMN bull_switch_rebuy_cash_pct float(53) NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'sell_all_on_bear_switch');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN sell_all_on_bear_switch bit NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'bear_switch_cooldown_days');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN bear_switch_cooldown_days integer NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'bull_switch_rebuy_cash_pct');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN bull_switch_rebuy_cash_pct float(53) NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_engine_state' AND column_name = 'switch_cooldown');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_engine_state ADD COLUMN switch_cooldown integer NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_engine_state' AND column_name = 'virtual_cash');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_engine_state ADD COLUMN virtual_cash float(53) NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
