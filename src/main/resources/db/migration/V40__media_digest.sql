-- V40 : resume global date des videos suivies (un par generation ; les anciens sont conserves).
-- Idempotent : CREATE TABLE IF NOT EXISTS (MySQL 8 / MariaDB 10.11).

CREATE TABLE IF NOT EXISTS media_digests (
    id bigint NOT NULL AUTO_INCREMENT,
    created_at datetime(6) NOT NULL,
    videos int NOT NULL,
    content text NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;
