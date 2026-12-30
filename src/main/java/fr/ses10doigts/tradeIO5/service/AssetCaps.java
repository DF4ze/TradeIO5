package fr.ses10doigts.tradeIO5.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Plafonds par actif (% de l'exposition max) sous leur forme stockée {@code BTC:60.0,ETH:40.0}. */
public final class AssetCaps {

    private static final double MAX_PCT = 100.0;
    private static final int MAX_LENGTH = 1000;

    private AssetCaps() {
    }

    public static Map<String, Double> parse(String stored) {
        Map<String, Double> caps = new LinkedHashMap<>();
        if (stored != null && !stored.isBlank()) {
            for (String part : stored.split(",")) {
                String[] pair = part.split(":");
                caps.put(pair[0], Double.valueOf(pair[1]));
            }
        }
        return caps;
    }

    /** @return {@code null} sans plafond */
    public static String format(Map<String, Double> caps) {
        if (caps == null || caps.isEmpty()) {
            return null;
        }
        caps.forEach((asset, pct) -> {
            if (asset == null || !asset.matches("[A-Z0-9]{1,20}") || pct == null || !(pct >= 0 && pct <= MAX_PCT)) {
                throw new IllegalArgumentException("plafond par actif : symbole et pourcentage de 0 à 100 requis");
            }
        });
        String out = new TreeMap<>(caps).entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).collect(Collectors.joining(","));
        if (out.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("plafond par actif : trop d'actifs");
        }
        return out;
    }
}
