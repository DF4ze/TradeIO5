-- V25 : source de bougies ONE_TRADING dans les colonnes enum MarketDataSource.
-- Valeur ajoutee en fin d'enum (pas de reconstruction de la table candle ; ddl-auto=validate ignore l'ordre).
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'asset_provider' AND column_name = 'source' AND column_type LIKE '%''ONE_TRADING''%');
SET @s := IF(@c = 0, "ALTER TABLE asset_provider MODIFY COLUMN source enum ('BINANCE','CHAINLINK','COINBASE','DATABASE','FILE','KRAKEN','MEMORY','OKX','REVOLUT_X','SUSHISWAP','UNISWAP','ONE_TRADING') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'candle' AND column_name = 'source' AND column_type LIKE '%''ONE_TRADING''%');
SET @s := IF(@c = 0, "ALTER TABLE candle MODIFY COLUMN source enum ('BINANCE','CHAINLINK','COINBASE','DATABASE','FILE','KRAKEN','MEMORY','OKX','REVOLUT_X','SUSHISWAP','UNISWAP','ONE_TRADING') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_binding_run' AND column_name = 'live_candle_source' AND column_type LIKE '%''ONE_TRADING''%');
SET @s := IF(@c = 0, "ALTER TABLE rainbow_live_binding_run MODIFY COLUMN live_candle_source enum ('BINANCE','CHAINLINK','COINBASE','DATABASE','FILE','KRAKEN','MEMORY','OKX','REVOLUT_X','SUSHISWAP','UNISWAP','ONE_TRADING') NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
