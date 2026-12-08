-- V33 : tag UP / DOWN des presets Rainbow (rainbow_preset.regime). Idempotent. Nul = non tagué (accepté sur les deux emplacements).
-- Reprise : presets de base d'après leur rôle ; autres presets d'après leur usage (UP seul => UP, DOWN seul => DOWN, les deux ou aucun => nul).

SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_preset' AND column_name = 'regime');
SET @s := IF(@c = 0, "ALTER TABLE rainbow_preset ADD COLUMN regime enum ('DOWN','UP') NULL", 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

UPDATE rainbow_preset SET regime = 'UP' WHERE regime IS NULL AND base_role = 'RAINBOW_BULL';
UPDATE rainbow_preset SET regime = 'DOWN' WHERE regime IS NULL AND base_role = 'RAINBOW_BEAR';

UPDATE rainbow_preset p SET p.regime = 'UP'
WHERE p.regime IS NULL
  AND (EXISTS (SELECT 1 FROM asset_affectation a WHERE a.rainbow_up_id = p.id) OR EXISTS (SELECT 1 FROM system_affectation s WHERE s.rainbow_up_id = p.id))
  AND NOT EXISTS (SELECT 1 FROM asset_affectation a WHERE a.rainbow_down_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM system_affectation s WHERE s.rainbow_down_id = p.id);

UPDATE rainbow_preset p SET p.regime = 'DOWN'
WHERE p.regime IS NULL
  AND (EXISTS (SELECT 1 FROM asset_affectation a WHERE a.rainbow_down_id = p.id) OR EXISTS (SELECT 1 FROM system_affectation s WHERE s.rainbow_down_id = p.id))
  AND NOT EXISTS (SELECT 1 FROM asset_affectation a WHERE a.rainbow_up_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM system_affectation s WHERE s.rainbow_up_id = p.id);
