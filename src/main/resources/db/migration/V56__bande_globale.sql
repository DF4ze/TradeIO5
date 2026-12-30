-- V56 : bande d'exposition globale. Frein cash (diviseur), motif EXPOSURE_UNKNOWN, retour dans la bande par utilisateur.
-- Idempotent (rejouable) : information_schema/PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_modulation_control' AND column_name = 'cash_brake_divisor');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_modulation_control ADD COLUMN cash_brake_divisor decimal(10,4) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

ALTER TABLE rainbow_live_binding_run MODIFY COLUMN live_block_reason enum('BAND_LIMIT','EXPOSURE_UNKNOWN','INSUFFICIENT_CASH','NONE','NOT_TRADABLE_WITHOUT_FIAT','UNAVAILABLE') NULL;

-- Les demandes en cours portaient sur un wallet : annulées.
UPDATE return_request SET status = 'CANCELLED', ended_at = UTC_TIMESTAMP(6), end_reason = 'BAND_CHANGED' WHERE status = 'ACTIVE';

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'return_request' AND column_name = 'wallet_id' AND is_nullable = 'NO');
SET @s := IF(@c = 1, 'ALTER TABLE return_request MODIFY COLUMN wallet_id bigint NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'return_request' AND index_name = 'ix_return_request_user');
SET @s := IF(@c = 0, 'ALTER TABLE return_request ADD INDEX ix_return_request_user (user_id, status)', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'return_request' AND index_name = 'ix_return_request_wallet');
SET @s := IF(@c > 0, 'ALTER TABLE return_request DROP INDEX ix_return_request_wallet', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
