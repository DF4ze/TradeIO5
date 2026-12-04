-- V24 : mot de passe : date du dernier changement (invalide les sessions anterieures) et jetons de reinitialisation haches.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE, CREATE TABLE IF NOT EXISTS (MySQL 8 / MariaDB 10.11).

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'password_changed_at');
SET @s := IF(@c = 0, 'ALTER TABLE users ADD COLUMN password_changed_at datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

CREATE TABLE IF NOT EXISTS password_reset_token (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    email varchar(254) NOT NULL,
    token_hash varchar(64) NOT NULL,
    created_at datetime(6) NOT NULL,
    expires_at datetime(6) NOT NULL,
    used_at datetime(6),
    revoked_at datetime(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_password_token_hash (token_hash),
    KEY ix_password_token_user (user_id, created_at),
    CONSTRAINT fk_password_token_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;
