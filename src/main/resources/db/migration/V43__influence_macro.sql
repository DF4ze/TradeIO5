-- Influence de la jauge Macro sur le Rainbow (réglage utilisateur, interrupteur admin, historique).
-- Idempotente (information_schema + PREPARE : compatible MySQL 8 et MariaDB).

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_trading_settings' AND COLUMN_NAME = 'macro_mode') = 0,
  'ALTER TABLE user_trading_settings ADD COLUMN macro_mode VARCHAR(16) NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_trading_settings' AND COLUMN_NAME = 'macro_intensity') = 0,
  'ALTER TABLE user_trading_settings ADD COLUMN macro_intensity DOUBLE NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'rainbow_modulation_control' AND COLUMN_NAME = 'macro_state') = 0,
  'ALTER TABLE rainbow_modulation_control ADD COLUMN macro_state VARCHAR(16) NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'rainbow_modulation_control' AND COLUMN_NAME = 'macro_intensity_max') = 0,
  'ALTER TABLE rainbow_modulation_control ADD COLUMN macro_intensity_max DECIMAL(10, 4) NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_modulation_history' AND COLUMN_NAME = 'before_macro_mode') = 0,
  'ALTER TABLE user_modulation_history ADD COLUMN before_macro_mode VARCHAR(16) NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_modulation_history' AND COLUMN_NAME = 'before_macro_intensity') = 0,
  'ALTER TABLE user_modulation_history ADD COLUMN before_macro_intensity DOUBLE NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_modulation_history' AND COLUMN_NAME = 'after_macro_mode') = 0,
  'ALTER TABLE user_modulation_history ADD COLUMN after_macro_mode VARCHAR(16) NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;

SET @s := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_modulation_history' AND COLUMN_NAME = 'after_macro_intensity') = 0,
  'ALTER TABLE user_modulation_history ADD COLUMN after_macro_intensity DOUBLE NULL', 'SELECT 1');
PREPARE p FROM @s; EXECUTE p; DEALLOCATE PREPARE p;
