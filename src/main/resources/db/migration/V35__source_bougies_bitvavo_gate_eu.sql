-- V35 : sources de bougies BITVAVO et GATE_EU dans les colonnes enum MarketDataSource.
-- Valeurs ajoutees en fin d'enum (pas de reconstruction de la table candle ; ddl-auto=validate ignore l'ordre).
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'asset_provider' AND column_name = 'source' AND column_type LIKE '%''GATE_EU''%');
SET @s := IF(@c = 0, "ALTER TABLE asset_provider MODIFY COLUMN source enum ('BINANCE','CHAINLINK','COINBASE','DATABASE','FILE','KRAKEN','MEMORY','OKX','REVOLUT_X','SUSHISWAP','UNISWAP','ONE_TRADING','BITVAVO','GATE_EU') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'candle' AND column_name = 'source' AND column_type LIKE '%''GATE_EU''%');
SET @s := IF(@c = 0, "ALTER TABLE candle MODIFY COLUMN source enum ('BINANCE','CHAINLINK','COINBASE','DATABASE','FILE','KRAKEN','MEMORY','OKX','REVOLUT_X','SUSHISWAP','UNISWAP','ONE_TRADING','BITVAVO','GATE_EU') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_binding_run' AND column_name = 'live_candle_source' AND column_type LIKE '%''GATE_EU''%');
SET @s := IF(@c = 0, "ALTER TABLE rainbow_live_binding_run MODIFY COLUMN live_candle_source enum ('BINANCE','CHAINLINK','COINBASE','DATABASE','FILE','KRAKEN','MEMORY','OKX','REVOLUT_X','SUSHISWAP','UNISWAP','ONE_TRADING','BITVAVO','GATE_EU') NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
