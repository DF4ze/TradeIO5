-- Confirmation Bull / Bear du seul signal SMA du Trend. Défauts 1 / 1 = comportement inchangé. Idempotent.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'confirm_sma_bull');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN confirm_sma_bull int NOT NULL DEFAULT 1', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'confirm_sma_bear');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN confirm_sma_bear int NOT NULL DEFAULT 1', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
