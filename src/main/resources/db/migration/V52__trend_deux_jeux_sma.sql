-- 2 SMA : un jeu SMA complet pour le Bull (JSON), remplace le type DOUBLE_SMA et sma_period_bull. Idempotent.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'bull_sma');
SET @s := IF(@c = 0, 'ALTER TABLE trend_preset ADD COLUMN bull_sma varchar(400) NULL', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'sma_period_bull');
SET @s := IF(@c = 1, 'UPDATE trend_preset SET bull_sma = JSON_OBJECT(''smaPeriod'', sma_period_bull, ''atrPeriod'', atr_period, ''bearMultiplier'', COALESCE(atr_multiplier_bear, atr_multiplier), ''bullMultiplier'', COALESCE(atr_multiplier_bull, atr_multiplier), ''wickDown'', IF(wick_down, CAST(''true'' AS JSON), CAST(''false'' AS JSON)), ''wickUp'', IF(wick_up, CAST(''true'' AS JSON), CAST(''false'' AS JSON)), ''confirmSmaBull'', confirm_sma_bull, ''confirmSmaBear'', confirm_sma_bear), trend_type = ''SMA_ONLY'' WHERE trend_type = ''DOUBLE_SMA''', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'trend_preset' AND column_name = 'sma_period_bull');
SET @s := IF(@c = 1, 'ALTER TABLE trend_preset DROP COLUMN sma_period_bull', 'DO 0');
PREPARE stmt FROM @s;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
