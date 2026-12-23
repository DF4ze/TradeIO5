-- Trend Double SMA : période de la SMA suivie en Bull (sma_period = celle suivie en Bear). NULL hors DOUBLE_SMA. Idempotent.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'sma_period_bull');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN sma_period_bull int NULL', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
