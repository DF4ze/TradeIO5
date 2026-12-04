-- V20 : ROLE_SYS reserve au compte technique System (retire a tout autre compte, dont le proprietaire).
-- Idempotent (rejouable, MySQL 8 / MariaDB 10.11).

DELETE FROM user_roles
WHERE role_id IN (SELECT id FROM roles WHERE name = 'ROLE_SYS')
  AND user_id IN (SELECT id FROM users WHERE username <> 'System');
