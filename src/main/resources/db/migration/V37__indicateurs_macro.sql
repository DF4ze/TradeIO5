-- V37 : indicateurs macro VIX et REAL_YIELD, provider FRED. Valeurs ajoutees en fin d'enum.
-- Idempotent : information_schema + PREPARE/EXECUTE.

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'exchange_instrument' AND column_name = 'provider' AND column_type LIKE '%''FRED''%');
SET @s := IF(@c = 0, "ALTER TABLE exchange_instrument MODIFY COLUMN provider enum ('BINANCE','BINANCE_TESTNET','BITVAVO','COINALYZE','COINSTATS','DEFILLAMA','FARSIDE','FINNHUB','FOREXFACTORY','GATE_EU','KRAKEN','LEDGER','METAMASK','OKX','ONE_TRADING','REVOLUT_X','SOSOVALUE','TWELVE_DATA','YAHOO_FINANCE','YOUTUBE','FRED') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'indicator_parameter_set' AND column_name = 'indicator_code' AND column_type LIKE '%''REAL_YIELD''%');
SET @s := IF(@c = 0, "ALTER TABLE indicator_parameter_set MODIFY COLUMN indicator_code enum ('ADX','ATR','BOLLINGER','DXY','EMA','ETF_FLOW','FEAR_GREED','FUNDING_RATE','LINEAR_REGRESSION','LIQUIDATIONS','MACD','NASDAQ','OBV','OPEN_INTEREST','ORDER_BOOK','RAINBOW','RAINBOW_ATR','REJECTION_ZONE','RSI','SMA','SP500','STABLECOIN_MARKET_CAP','SWING_STRUCTURE','VIX','REAL_YIELD') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'provider' AND column_name = 'code' AND column_type LIKE '%''FRED''%');
SET @s := IF(@c = 0, "ALTER TABLE provider MODIFY COLUMN code enum ('BINANCE','BINANCE_TESTNET','BITVAVO','COINALYZE','COINSTATS','DEFILLAMA','FARSIDE','FINNHUB','FOREXFACTORY','GATE_EU','KRAKEN','LEDGER','METAMASK','OKX','ONE_TRADING','REVOLUT_X','SOSOVALUE','TWELVE_DATA','YAHOO_FINANCE','YOUTUBE','FRED') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'wallet' AND column_name = 'web_provider_code' AND column_type LIKE '%''FRED''%');
SET @s := IF(@c = 0, "ALTER TABLE wallet MODIFY COLUMN web_provider_code enum ('BINANCE','BINANCE_TESTNET','BITVAVO','COINALYZE','COINSTATS','DEFILLAMA','FARSIDE','FINNHUB','FOREXFACTORY','GATE_EU','KRAKEN','LEDGER','METAMASK','OKX','ONE_TRADING','REVOLUT_X','SOSOVALUE','TWELVE_DATA','YAHOO_FINANCE','YOUTUBE','FRED') NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
