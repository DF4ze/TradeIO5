-- V11 : categorie des alarmes du Docteur (SYSTEM = fonctionnement, STRATEGY = deroulement de la strategie) + severite INFO.
-- 1) doctor_alarm.category enum ('STRATEGY','SYSTEM') NOT NULL, defaut SYSTEM (toutes les alarmes existantes sont SYSTEM sauf rattrapage ci-dessous).
-- 2) doctor_alarm.severity : ajout de la valeur INFO (alarme visible, jamais comptee). Enum natif => ALTER ... MODIFY.
-- 3) Rattrapage de l'historique : NEW_ASSET_PROPOSAL et LINK_SUSPENDED => STRATEGY ; PLAN_PROBLEMS « plan partiel » / « plan expire » / « CLAMPED »
--    sans motif technique (bloque, etat inconnu, echec, rejete) => STRATEGY, rebaptisees PLAN_STRATEGY (check_id + alarm_key) pour que leur
--    acquittement survive au premier passage du Docteur apres deploiement (sinon elles seraient resolues puis recreees non acquittees).
-- Idempotent (rejouable) : information_schema + PREPARE/EXECUTE ; les UPDATE ne rejouent rien une fois appliques (conditions sur l'etat d'origine).

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'doctor_alarm' AND column_name = 'category');
SET @s := IF(@c = 0, "ALTER TABLE doctor_alarm ADD COLUMN category enum ('STRATEGY','SYSTEM') NOT NULL DEFAULT 'SYSTEM'", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'doctor_alarm' AND column_name = 'severity' AND column_type LIKE '%''INFO''%');
SET @s := IF(@c = 0, "ALTER TABLE doctor_alarm MODIFY COLUMN severity enum ('CRIT','INFO','OK','UNKNOWN','WARN') NOT NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

UPDATE doctor_alarm SET category = 'STRATEGY' WHERE check_id IN ('NEW_ASSET_PROPOSAL', 'LINK_SUSPENDED', 'PLAN_STRATEGY');

UPDATE doctor_alarm
SET category = 'STRATEGY',
    check_id = 'PLAN_STRATEGY',
    alarm_key = CONCAT('PLAN_STRATEGY:', SUBSTRING(alarm_key, LENGTH('PLAN_PROBLEMS:') + 1))
WHERE check_id = 'PLAN_PROBLEMS'
  AND (message LIKE '%plan partiel%' OR message LIKE '%plan expiré%' OR message LIKE '%CLAMPED%')
  AND message NOT LIKE '%bloqué%' AND message NOT LIKE '%état inconnu%' AND message NOT LIKE '%en échec%' AND message NOT LIKE '%rejeté%';
