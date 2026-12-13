-- V41 : lecture du marche (rapport journalier archive, version vulgarisee en cache). Idempotent.
CREATE TABLE IF NOT EXISTS market_report (
    id bigint NOT NULL AUTO_INCREMENT,
    recorded_day date NOT NULL,
    created_at datetime(6) NOT NULL,
    score float(53) NULL,
    sentiment varchar(10) NOT NULL,
    facts text NOT NULL,
    content text NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_market_report_day UNIQUE (recorded_day)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS market_brief (
    id bigint NOT NULL AUTO_INCREMENT,
    created_at datetime(6) NOT NULL,
    facts_hash varchar(64) NOT NULL,
    content text NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;
