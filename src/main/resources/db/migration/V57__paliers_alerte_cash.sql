-- V57 : paliers (jours d'autonomie) de l'alerte cash bas, réglés par l'admin. Ligne absente = défauts applicatifs.
-- Idempotent (rejouable).

CREATE TABLE IF NOT EXISTS cash_alert_setting (
    id          bigint       NOT NULL,
    early_days  int          NOT NULL,
    mid_days    int          NOT NULL,
    urgent_days int          NOT NULL,
    updated_by  varchar(64)  NULL,
    updated_at  datetime(6)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
