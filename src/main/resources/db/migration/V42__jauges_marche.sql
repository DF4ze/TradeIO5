-- V42 : jauges continues Macro et Crypto archivees avec le rapport journalier. Idempotent.
SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'market_report' AND column_name = 'macro_score');
SET @s := IF(@c = 0, "ALTER TABLE market_report ADD COLUMN macro_score float(53) NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'market_report' AND column_name = 'crypto_score');
SET @s := IF(@c = 0, "ALTER TABLE market_report ADD COLUMN crypto_score float(53) NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
