-- V46 : carry (reliquat d'exécution + reset) : plafond appliqué et montant dépensé par ligne d'actif du plan, repère de reset du carry par lien.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_order_plan_asset' AND column_name = 'cap_usd');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_order_plan_asset ADD COLUMN cap_usd decimal(24,8) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_order_plan_asset' AND column_name = 'spent_usd');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_order_plan_asset ADD COLUMN spent_usd decimal(24,8) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_binding' AND column_name = 'carry_reset_at');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_binding ADD COLUMN carry_reset_at datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
