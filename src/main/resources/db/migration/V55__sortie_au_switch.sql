-- V55 : origine SWITCH_EXIT (sortie totale au switch : escalier de tolerance, reliquat relance).
-- MODIFY idempotent (rejouable).
ALTER TABLE rainbow_live_order_plan_asset MODIFY COLUMN origin enum('RETURN','SWITCH_REBUY','SWITCH_EXIT') NULL;
