-- V19 : adresse e-mail reelle et verification (users.email_verified*, jetons haches), redirection des e-mails pilotable, actions d'audit.
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE, CREATE TABLE IF NOT EXISTS (MySQL 8 / MariaDB 10.11).

ALTER TABLE users MODIFY COLUMN email varchar(254) NOT NULL;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'email_verified');
SET @s := IF(@c = 0, 'ALTER TABLE users ADD COLUMN email_verified bit NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'email_verified_at');
SET @s := IF(@c = 0, 'ALTER TABLE users ADD COLUMN email_verified_at datetime(6) NULL', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

UPDATE users SET email = LOWER(TRIM(email)) WHERE BINARY email <> BINARY LOWER(TRIM(email));

-- Comptes au placeholder : « verifie » sans date (jamais distribuable). Toute autre adresse existante reste a verifier.
UPDATE users SET email_verified = 1 WHERE email LIKE '%@tradeio.local' AND email_verified = 0;

CREATE TABLE IF NOT EXISTS email_verification_token (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    email varchar(254) NOT NULL,
    token_hash varchar(64) NOT NULL,
    created_at datetime(6) NOT NULL,
    expires_at datetime(6) NOT NULL,
    used_at datetime(6),
    revoked_at datetime(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_email_token_hash (token_hash),
    KEY ix_email_token_user (user_id, created_at),
    CONSTRAINT fk_email_token_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Redirection des e-mails (case a cocher Admin) : une seule ligne (id 1) ; absente = active si tradeio.mail.redirect-to est renseigne.
CREATE TABLE IF NOT EXISTS mail_redirect_setting (
    id bigint NOT NULL,
    enabled bit NOT NULL,
    updated_by varchar(64),
    updated_at datetime(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;

-- MODIFY avec la liste complete : naturellement rejouable.
ALTER TABLE admin_action_log MODIFY COLUMN action enum ('ARM_BINDING','AUTO_REENGAGE','BULK','CREDENTIAL_ENABLED','CREDENTIAL_STORED','DOCTOR','KILL_SWITCH','LIMITS','MODULATION','ORDER_READ','ORDER_SEND','ORDER_VALIDATE','PLAN','PRESET','PROVIDER','RECONCILE','RUN','SSH_ACCESS','USER_EMAIL','MAIL_REDIRECT') NOT NULL;
