-- V39 : resume, niveaux cles et scenarios par video (JSON) ; rejeu des videos des 14 derniers jours deja traitees ou ecartees.
-- Idempotent (MySQL 8 / MariaDB 10.11) : colonne ajoutee si absente, rejeu limite aux videos sans digest.

SET @col := (SELECT COUNT(*) FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'video_contents' AND column_name = 'digest');
SET @ddl := IF(@col = 0, 'ALTER TABLE video_contents ADD COLUMN digest TEXT NULL', 'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE video_contents SET status = 'PENDING'
WHERE status IN ('PROCESSED', 'IRRELEVANT') AND digest IS NULL
  AND published_at >= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 14 DAY);
