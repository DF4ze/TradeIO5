-- Le type Trend Mix à bande symétrique disparaît : le multiplicateur commun est copié sur les deux seuils
-- (résultat identique). Idempotent.

UPDATE trend_preset
SET atr_multiplier_bear = atr_multiplier,
    atr_multiplier_bull = atr_multiplier,
    trend_type = 'MIX_ASYMMETRIC'
WHERE trend_type = 'MIX';
