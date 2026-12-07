-- V32 : seuil des petits montants du retour dans la bande (valeur tradable minimale d'un lien, USD) sur execution_control. Idempotent.
-- Nul => defaut applicatif (ModulationDefaults.RETURN_MIN_LINK_VALUE_USD), complete par ExecutionControlInitializer.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'return_min_link_value_usd');
SET @s := IF(@c = 0, 'ALTER TABLE execution_control ADD COLUMN return_min_link_value_usd decimal(19,4) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
