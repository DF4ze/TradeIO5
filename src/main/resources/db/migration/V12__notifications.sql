-- V12 : notifications (lot A) : notification persistee par destinataire (lu / non lu, condition a l'origine) + remise par canal.
-- Idempotent (rejouable) : CREATE TABLE IF NOT EXISTS. Les remises partent en cascade avec la notification, qui part avec l'utilisateur.

CREATE TABLE IF NOT EXISTS notification (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    flow enum ('ADMIN','USER') NOT NULL,
    type enum ('BUY_BLOCKED','CREDENTIAL_PROBLEM','DATA_UNAVAILABLE','DOCTOR_ALARM','NOT_TRADABLE','PLAN_PROBLEM','TRANSIT_STOCK') NOT NULL,
    severity enum ('ERROR','INFO','WARNING') NOT NULL,
    dedup_key varchar(200) NOT NULL,
    message varchar(500),
    asset_symbol varchar(16),
    created_at datetime(6) NOT NULL,
    read_at datetime(6),
    cleared_at datetime(6),
    PRIMARY KEY (id),
    KEY ix_notification_user_read (user_id, read_at),
    KEY ix_notification_user_key (user_id, dedup_key, cleared_at),
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS notification_delivery (
    id bigint NOT NULL AUTO_INCREMENT,
    notification_id bigint NOT NULL,
    channel enum ('MAIL','ON_APP','TELEGRAM') NOT NULL,
    status enum ('FAILED','PENDING','SENT','SKIPPED') NOT NULL,
    attempts integer NOT NULL,
    sent_at datetime(6),
    error varchar(500),
    PRIMARY KEY (id),
    KEY ix_delivery_notification (notification_id),
    CONSTRAINT fk_delivery_notification FOREIGN KEY (notification_id) REFERENCES notification (id) ON DELETE CASCADE
) ENGINE=InnoDB;
