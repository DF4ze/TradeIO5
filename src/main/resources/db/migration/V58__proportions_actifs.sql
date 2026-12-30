-- V58 : plafonds par actif de l'utilisateur et motif de blocage ASSET_CAP.
-- Idempotent (rejouable) : information_schema/PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'user_trading_settings' AND column_name = 'asset_caps');
SET @s := IF(@c = 0, 'ALTER TABLE user_trading_settings ADD COLUMN asset_caps varchar(1000) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

ALTER TABLE rainbow_live_binding_run MODIFY COLUMN live_block_reason enum('ASSET_CAP','BAND_LIMIT','EXPOSURE_UNKNOWN','INSUFFICIENT_CASH','NONE','NOT_TRADABLE_WITHOUT_FIAT','UNAVAILABLE') NULL;
