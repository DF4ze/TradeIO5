-- V23 : reprise des anciens reglages de notification dans la matrice, sans changement de comportement pour les users existants (seuls les
-- evenements critiques sont forces dans l'app ; les evenements nouveaux : app et recap). Les anciennes colonnes de user_trading_settings ne sont
-- plus lues. SQL portable (teste sur H2), idempotent (NOT EXISTS).

-- Evenements du flux user : heritage de l'ancien type (legacy).
INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, e.code, 'ON_APP', CASE WHEN e.locked = TRUE OR e.legacy IS NULL OR CONCAT(',', COALESCE(s.alerts_disabled, ''), ',') NOT LIKE CONCAT('%,', e.legacy, ',%') THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
CROSS JOIN (
    SELECT 'CREDENTIAL_PROBLEM' AS code, 'CREDENTIAL_PROBLEM' AS legacy, TRUE AS locked
    UNION ALL SELECT 'PLAN_PROBLEM', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'ORDER_UNKNOWN', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'PLAN_INCOMPLETE', 'PLAN_PROBLEM', FALSE
    UNION ALL SELECT 'TRANSIT_STOCK', 'TRANSIT_STOCK', FALSE
    UNION ALL SELECT 'LINK_SUSPENDED', 'LINK_SUSPENDED', FALSE
    UNION ALL SELECT 'BUY_BLOCKED', 'BUY_BLOCKED', FALSE
    UNION ALL SELECT 'NOT_TRADABLE', 'NOT_TRADABLE', FALSE
    UNION ALL SELECT 'DATA_UNAVAILABLE', 'DATA_UNAVAILABLE', FALSE
    UNION ALL SELECT 'REGIME_SWITCH', NULL, FALSE
    UNION ALL SELECT 'BAND_LIMIT', NULL, FALSE
    UNION ALL SELECT 'ORDER_CLAMPED', NULL, FALSE
) e
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = e.code AND p.channel = 'ON_APP');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, e.code, 'RECAP', CASE WHEN e.legacy IS NULL OR CONCAT(',', COALESCE(s.alerts_disabled, ''), ',') NOT LIKE CONCAT('%,', e.legacy, ',%') THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
CROSS JOIN (
    SELECT 'CREDENTIAL_PROBLEM' AS code, 'CREDENTIAL_PROBLEM' AS legacy, TRUE AS locked
    UNION ALL SELECT 'PLAN_PROBLEM', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'ORDER_UNKNOWN', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'PLAN_INCOMPLETE', 'PLAN_PROBLEM', FALSE
    UNION ALL SELECT 'TRANSIT_STOCK', 'TRANSIT_STOCK', FALSE
    UNION ALL SELECT 'LINK_SUSPENDED', 'LINK_SUSPENDED', FALSE
    UNION ALL SELECT 'BUY_BLOCKED', 'BUY_BLOCKED', FALSE
    UNION ALL SELECT 'NOT_TRADABLE', 'NOT_TRADABLE', FALSE
    UNION ALL SELECT 'DATA_UNAVAILABLE', 'DATA_UNAVAILABLE', FALSE
    UNION ALL SELECT 'REGIME_SWITCH', NULL, FALSE
    UNION ALL SELECT 'BAND_LIMIT', NULL, FALSE
    UNION ALL SELECT 'ORDER_CLAMPED', NULL, FALSE
) e
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = e.code AND p.channel = 'RECAP');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, e.code, 'TELEGRAM', CASE WHEN e.legacy IS NOT NULL AND CONCAT(',', COALESCE(s.alerts_disabled, ''), ',') NOT LIKE CONCAT('%,', e.legacy, ',%')
    AND CONCAT(',', COALESCE(s.telegram_types, 'CREDENTIAL_PROBLEM,PLAN_PROBLEM'), ',') LIKE CONCAT('%,', e.legacy, ',%') THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
CROSS JOIN (
    SELECT 'CREDENTIAL_PROBLEM' AS code, 'CREDENTIAL_PROBLEM' AS legacy, TRUE AS locked
    UNION ALL SELECT 'PLAN_PROBLEM', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'ORDER_UNKNOWN', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'PLAN_INCOMPLETE', 'PLAN_PROBLEM', FALSE
    UNION ALL SELECT 'TRANSIT_STOCK', 'TRANSIT_STOCK', FALSE
    UNION ALL SELECT 'LINK_SUSPENDED', 'LINK_SUSPENDED', FALSE
    UNION ALL SELECT 'BUY_BLOCKED', 'BUY_BLOCKED', FALSE
    UNION ALL SELECT 'NOT_TRADABLE', 'NOT_TRADABLE', FALSE
    UNION ALL SELECT 'DATA_UNAVAILABLE', 'DATA_UNAVAILABLE', FALSE
    UNION ALL SELECT 'REGIME_SWITCH', NULL, FALSE
    UNION ALL SELECT 'BAND_LIMIT', NULL, FALSE
    UNION ALL SELECT 'ORDER_CLAMPED', NULL, FALSE
) e
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = e.code AND p.channel = 'TELEGRAM');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, e.code, 'MAIL', CASE WHEN e.legacy IS NOT NULL AND CONCAT(',', COALESCE(s.alerts_disabled, ''), ',') NOT LIKE CONCAT('%,', e.legacy, ',%')
    AND CONCAT(',', COALESCE(s.mail_types, 'CREDENTIAL_PROBLEM,PLAN_PROBLEM'), ',') LIKE CONCAT('%,', e.legacy, ',%') THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
CROSS JOIN (
    SELECT 'CREDENTIAL_PROBLEM' AS code, 'CREDENTIAL_PROBLEM' AS legacy, TRUE AS locked
    UNION ALL SELECT 'PLAN_PROBLEM', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'ORDER_UNKNOWN', 'PLAN_PROBLEM', TRUE
    UNION ALL SELECT 'PLAN_INCOMPLETE', 'PLAN_PROBLEM', FALSE
    UNION ALL SELECT 'TRANSIT_STOCK', 'TRANSIT_STOCK', FALSE
    UNION ALL SELECT 'LINK_SUSPENDED', 'LINK_SUSPENDED', FALSE
    UNION ALL SELECT 'BUY_BLOCKED', 'BUY_BLOCKED', FALSE
    UNION ALL SELECT 'NOT_TRADABLE', 'NOT_TRADABLE', FALSE
    UNION ALL SELECT 'DATA_UNAVAILABLE', 'DATA_UNAVAILABLE', FALSE
    UNION ALL SELECT 'REGIME_SWITCH', NULL, FALSE
    UNION ALL SELECT 'BAND_LIMIT', NULL, FALSE
    UNION ALL SELECT 'ORDER_CLAMPED', NULL, FALSE
) e
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = e.code AND p.channel = 'MAIL');

-- Synthese : ordres executes (recap seul) et recap quotidien (ancienne activation et canaux).
INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'ORDERS_EXECUTED', 'RECAP', CASE WHEN 1 = 1 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'ORDERS_EXECUTED' AND p.channel = 'RECAP');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'DAILY_RECAP', 'ON_APP', CASE WHEN COALESCE(s.recap_enabled, TRUE) = TRUE THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'DAILY_RECAP' AND p.channel = 'ON_APP');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'DAILY_RECAP', 'TELEGRAM', CASE WHEN COALESCE(s.recap_enabled, TRUE) = TRUE AND COALESCE(s.recap_telegram, TRUE) = TRUE THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'DAILY_RECAP' AND p.channel = 'TELEGRAM');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'DAILY_RECAP', 'MAIL', CASE WHEN COALESCE(s.recap_enabled, TRUE) = TRUE AND COALESCE(s.recap_mail, TRUE) = TRUE THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'DAILY_RECAP' AND p.channel = 'MAIL');

-- Flux admin : alarme systeme scindee (CRIT : ancienne DOCTOR_ALARM ; WARN : app seule, comme avant) et actif a valider.
INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'SYSTEM_CRIT', 'ON_APP', CASE WHEN 1 = 1 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'SYSTEM_CRIT' AND p.channel = 'ON_APP');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'SYSTEM_CRIT', 'TELEGRAM', CASE WHEN 1 = 1 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'SYSTEM_CRIT' AND p.channel = 'TELEGRAM');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'SYSTEM_CRIT', 'MAIL', CASE WHEN CONCAT(',', COALESCE(s.mail_types, 'DOCTOR_ALARM,ASSET_TO_VALIDATE'), ',') LIKE '%,DOCTOR_ALARM,%' THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'SYSTEM_CRIT' AND p.channel = 'MAIL');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'SYSTEM_WARN', 'ON_APP', CASE WHEN 1 = 1 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'SYSTEM_WARN' AND p.channel = 'ON_APP');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'SYSTEM_WARN', 'TELEGRAM', CASE WHEN 1 = 0 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'SYSTEM_WARN' AND p.channel = 'TELEGRAM');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'SYSTEM_WARN', 'MAIL', CASE WHEN 1 = 0 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'SYSTEM_WARN' AND p.channel = 'MAIL');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'ASSET_TO_VALIDATE', 'ON_APP', CASE WHEN 1 = 1 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'ASSET_TO_VALIDATE' AND p.channel = 'ON_APP');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'ASSET_TO_VALIDATE', 'TELEGRAM', CASE WHEN 1 = 1 THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'ASSET_TO_VALIDATE' AND p.channel = 'TELEGRAM');

INSERT INTO notification_preference (user_id, event_code, channel, enabled)
SELECT u.id, 'ASSET_TO_VALIDATE', 'MAIL', CASE WHEN CONCAT(',', COALESCE(s.mail_types, 'DOCTOR_ALARM,ASSET_TO_VALIDATE'), ',') LIKE '%,ASSET_TO_VALIDATE,%' THEN TRUE ELSE FALSE END
FROM users u
LEFT JOIN user_trading_settings s ON s.user_id = u.id
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id AND r.name = 'ROLE_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM notification_preference p WHERE p.user_id = u.id AND p.event_code = 'ASSET_TO_VALIDATE' AND p.channel = 'MAIL');

-- Alertes ouvertes d'un plan partiel : elles changent de type (sinon closes puis recreees, donc renvoyees).
UPDATE notification SET type = 'PLAN_INCOMPLETE', dedup_key = CONCAT('PLAN_INCOMPLETE', SUBSTRING(dedup_key, 13))
WHERE type = 'PLAN_PROBLEM' AND cleared_at IS NULL AND message LIKE 'Dernier plan d''ordres PARTIAL%';
