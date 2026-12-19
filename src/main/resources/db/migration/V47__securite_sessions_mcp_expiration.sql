-- V47 : sécurité des sessions et des tokens MCP : repère de révocation des sessions web par utilisateur, expiration des tokens MCP.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE. NULL = pas de révocation / token sans expiration (existants).

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'sessions_valid_after');
SET @s := IF(@c = 0, 'ALTER TABLE users ADD COLUMN sessions_valid_after datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'mcp_token' AND column_name = 'expires_at');
SET @s := IF(@c = 0, 'ALTER TABLE mcp_token ADD COLUMN expires_at datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
