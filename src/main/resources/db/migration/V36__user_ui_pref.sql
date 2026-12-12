-- V36 : preferences d'affichage synchronisees entre appareils (une ligne par utilisateur et par cle ; aujourd'hui `home.layout`, disposition de l'accueil).
-- Absence de ligne = modele par defaut du mode d'affichage cote front. Les utilisateurs sont archives, jamais supprimes : pas de cascade.
-- Idempotent (rejouable) : CREATE TABLE IF NOT EXISTS (MySQL 8 / MariaDB 10.11).

CREATE TABLE IF NOT EXISTS user_ui_pref (
    id bigint NOT NULL AUTO_INCREMENT,
    user_id bigint NOT NULL,
    pref_key varchar(64) NOT NULL,
    value_json varchar(8192) NOT NULL,
    updated_at datetime(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_ui_pref_user_key (user_id, pref_key),
    CONSTRAINT fk_user_ui_pref_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB;
