-- 2 SMA : option « bascule seulement si les 2 SMA sont d'accord ». Idempotent.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'sma_agree');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN sma_agree bit NOT NULL DEFAULT 0', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
