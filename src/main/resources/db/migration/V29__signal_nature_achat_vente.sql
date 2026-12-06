-- V29 : nature du signal du jour persistee par run de preset : achat (buyKind NONE/ZONE/TRIGGERED, multZone = multiplicateur de zone, ex. x3 declenche)
-- et vente (sellKind NONE/SELL/MOON_STOP, sellFraction). Colonnes nullables : les jours deja joues restent sans valeur.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'signal_buy_kind');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN signal_buy_kind varchar(255) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'signal_mult_zone');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN signal_mult_zone float(53) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'signal_sell_kind');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN signal_sell_kind varchar(255) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_run' AND column_name = 'signal_sell_fraction');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_run ADD COLUMN signal_sell_fraction float(53) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
