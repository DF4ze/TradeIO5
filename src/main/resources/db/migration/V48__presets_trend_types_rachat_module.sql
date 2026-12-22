-- Presets Trend typés (bande asymétrique, confirmation Bull / Bear) et rachat au retour Bull modulé par le score.
-- Défauts = comportement historique (MIX, 1 / 1, rachat fixe). Idempotent.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'trend_type');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN trend_type varchar(16) NOT NULL DEFAULT ''MIX''', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'atr_multiplier_bear');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN atr_multiplier_bear float(53) NULL', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'atr_multiplier_bull');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN atr_multiplier_bull float(53) NULL', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'confirm_bull');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN confirm_bull int NOT NULL DEFAULT 1', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'confirm_bear');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN confirm_bear int NOT NULL DEFAULT 1', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_preset' AND column_name = 'bull_switch_rebuy_modulated');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_preset ADD COLUMN bull_switch_rebuy_modulated bit(1) NOT NULL DEFAULT 0', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_preset' AND column_name = 'bull_switch_rebuy_variation_pct');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_preset ADD COLUMN bull_switch_rebuy_variation_pct float(53) NOT NULL DEFAULT 0', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'bull_switch_rebuy_modulated');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN bull_switch_rebuy_modulated bit(1) NOT NULL DEFAULT 0', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'bull_switch_rebuy_variation_pct');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN bull_switch_rebuy_variation_pct float(53) NOT NULL DEFAULT 0', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
