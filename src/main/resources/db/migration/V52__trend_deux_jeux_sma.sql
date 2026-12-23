-- 2 SMA : un jeu SMA complet pour le Bull (JSON), remplace le type DOUBLE_SMA et sma_period_bull. Idempotent.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'bull_sma');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN bull_sma varchar(400) NULL', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'sma_period_bull');
SET @s := IF(@c = 1, 'ALTER TABLE trend_preset DROP COLUMN sma_period_bull', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
