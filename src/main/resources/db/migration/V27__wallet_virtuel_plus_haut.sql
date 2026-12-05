-- Plus haut du wallet virtuel : base du rachat au switch sans wallet réel (cash restant = plus haut - actif du jour).
SET @c := (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'rainbow_live_engine_state' AND column_name = 'wallet_peak');
SET @s := IF(@c = 0, 'ALTER TABLE rainbow_live_engine_state ADD COLUMN wallet_peak float(53) NOT NULL DEFAULT 0', 'DO 0');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
