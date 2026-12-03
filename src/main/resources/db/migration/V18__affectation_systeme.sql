-- V18 : definition globale de l'Affectation Systeme par actif (modifiable par l'admin : nom, Trend, Rainbow Up, Rainbow Down).
-- Une ligne par actif ; les lignes asset_affectation Systeme de chaque utilisateur la suivent (propagation en place par le service).
-- Absence de ligne = comportement d'avant : trio des presets de base, nom « <actif> Systeme ».
-- Idempotent (rejouable) : CREATE TABLE IF NOT EXISTS (MySQL 8 / MariaDB 10.11).

CREATE TABLE IF NOT EXISTS system_affectation (
    id bigint NOT NULL AUTO_INCREMENT,
    asset_symbol varchar(16) NOT NULL,
    name varchar(64) NOT NULL,
    trend_preset_id bigint NOT NULL,
    rainbow_up_id bigint NOT NULL,
    rainbow_down_id bigint NOT NULL,
    updated_by varchar(64),
    updated_at datetime(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_system_affectation_asset (asset_symbol),
    CONSTRAINT fk_system_affectation_trend FOREIGN KEY (trend_preset_id) REFERENCES trend_preset (id),
    CONSTRAINT fk_system_affectation_up FOREIGN KEY (rainbow_up_id) REFERENCES rainbow_preset (id),
    CONSTRAINT fk_system_affectation_down FOREIGN KEY (rainbow_down_id) REFERENCES rainbow_preset (id)
) ENGINE=InnoDB;
