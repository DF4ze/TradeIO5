-- V38 : historique macro construit par l'application (une valeur par mesure et par jour, murs du carnet du jour). Idempotent.
CREATE TABLE IF NOT EXISTS macro_daily (
    id bigint NOT NULL AUTO_INCREMENT,
    metric varchar(40) NOT NULL,
    recorded_day date NOT NULL,
    metric_value float(53) NOT NULL,
    recorded_at datetime(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_macro_daily UNIQUE (metric, recorded_day)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS macro_wall (
    id bigint NOT NULL AUTO_INCREMENT,
    recorded_day date NOT NULL,
    side varchar(3) NOT NULL,
    price float(53) NOT NULL,
    amount float(53) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_macro_wall UNIQUE (recorded_day, side, price)
) ENGINE=InnoDB;
