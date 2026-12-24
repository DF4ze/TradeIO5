-- Plafonds sur les achats seulement : multiplicateurs et plafonds journaliers retirés ; plafond fixe par ordre.
-- Les plafonds de retour héritent des valeurs en cours avant le relèvement.
UPDATE execution_control SET return_max_order_usd = COALESCE(return_max_order_usd, absolute_max_order_usd, 30);
SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'absolute_max_day_usd');
SET @s := IF(@c = 1, 'UPDATE execution_control SET return_max_day_usd = COALESCE(return_max_day_usd, absolute_max_day_usd, 100)', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

-- 30 USD = valeur de la phase de test ; une valeur réglée par l'admin est conservée.
UPDATE execution_control SET absolute_max_order_usd = 500 WHERE absolute_max_order_usd IS NULL OR absolute_max_order_usd = 30;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'max_order_multiplier');
SET @s := IF(@c = 1, 'ALTER TABLE execution_control DROP COLUMN max_order_multiplier', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'max_day_multiplier');
SET @s := IF(@c = 1, 'ALTER TABLE execution_control DROP COLUMN max_day_multiplier', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'absolute_max_day_usd');
SET @s := IF(@c = 1, 'ALTER TABLE execution_control DROP COLUMN absolute_max_day_usd', 'DO 0');
PREPARE st FROM @s;
EXECUTE st;
DEALLOCATE PREPARE st;

ALTER TABLE rainbow_live_order_plan_asset MODIFY COLUMN origin enum('RETURN','SWITCH_REBUY') NULL;
