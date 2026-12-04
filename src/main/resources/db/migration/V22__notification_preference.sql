-- V22 : matrice de preferences de notification (une case = user, evenement, canal ; table creuse) et nouveaux types de notification.
-- Idempotent (rejouable) : CREATE TABLE IF NOT EXISTS, information_schema + PREPARE/EXECUTE.

CREATE TABLE IF NOT EXISTS notification_preference (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    event_code varchar(40) NOT NULL,
    channel varchar(10) NOT NULL,
    enabled bit NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notification_pref (user_id, event_code, channel),
    CONSTRAINT fk_notification_pref_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'type' AND column_type LIKE '%''ORDER_UNKNOWN''%');
SET @s := IF(@c = 0, "ALTER TABLE notification MODIFY COLUMN type enum ('ASSET_TO_VALIDATE','BAND_LIMIT','BUY_BLOCKED','CREDENTIAL_PROBLEM','DAILY_RECAP','DATA_UNAVAILABLE','DOCTOR_ALARM','LINK_SUSPENDED','NOT_TRADABLE','ORDER_CLAMPED','ORDER_UNKNOWN','PLAN_INCOMPLETE','PLAN_PROBLEM','REGIME_SWITCH','TRANSIT_STOCK') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
