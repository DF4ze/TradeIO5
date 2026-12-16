-- V44 : tokens d'acces MCP par utilisateur (seul le SHA-256 est stocke). Supprimes avec leur utilisateur.
-- Idempotent (rejouable) : CREATE TABLE IF NOT EXISTS (MySQL 8 / MariaDB 10.11).

CREATE TABLE IF NOT EXISTS mcp_token (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    name varchar(60) NOT NULL,
    token_hash varchar(64) NOT NULL,
    token_prefix varchar(16) NOT NULL,
    created_at datetime(6) NOT NULL,
    last_used_at datetime(6),
    revoked_at datetime(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_mcp_token_hash (token_hash),
    KEY idx_mcp_token_user (user_id),
    CONSTRAINT fk_mcp_token_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;
