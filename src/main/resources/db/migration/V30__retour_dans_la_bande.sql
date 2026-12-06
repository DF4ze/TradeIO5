-- V30 : retour dans la bande d'exposition (lot 1). Demandes (jamais supprimees) + journal par jour (cliquet fMax) ;
-- interrupteur et plafonds dedies dans execution_control ; origine RETURN sur la ligne d'actif du plan d'ordres.
-- Idempotent (rejouable) : CREATE TABLE IF NOT EXISTS + information_schema/PREPARE/EXECUTE.

CREATE TABLE IF NOT EXISTS return_request (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    wallet_id bigint NOT NULL,
    direction enum ('BUY','SELL') NOT NULL,
    mode enum ('IMMEDIATE','LIMIT_PRICE') NOT NULL,
    status enum ('ACTIVE','DONE','CANCELLED') NOT NULL,
    band_min double NOT NULL,
    band_max double NOT NULL,
    limit_pct double,
    start_day date NOT NULL,
    legs_json varchar(4000),
    created_at datetime(6) NOT NULL,
    ended_at datetime(6),
    end_reason varchar(64),
    PRIMARY KEY (id),
    KEY ix_return_request_wallet (user_id, wallet_id, status)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS return_request_day (
    id bigint NOT NULL AUTO_INCREMENT,
    request_id bigint NOT NULL,
    run_day date NOT NULL,
    fmax_json varchar(1000),
    amount_usd double,
    PRIMARY KEY (id),
    UNIQUE KEY ux_return_request_day (request_id, run_day)
) ENGINE=InnoDB;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'return_enabled');
SET @s := IF(@c = 0, 'ALTER TABLE execution_control ADD COLUMN return_enabled bit NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'return_max_order_usd');
SET @s := IF(@c = 0, 'ALTER TABLE execution_control ADD COLUMN return_max_order_usd decimal(19,4) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'execution_control' AND column_name = 'return_max_day_usd');
SET @s := IF(@c = 0, 'ALTER TABLE execution_control ADD COLUMN return_max_day_usd decimal(19,4) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_order_plan_asset' AND column_name = 'origin');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_order_plan_asset ADD COLUMN origin enum (''RETURN'') NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
