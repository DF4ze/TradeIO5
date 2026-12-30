package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshot;
import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Part des AUTRES wallets de l'utilisateur dans l'exposition globale pendant le rejeu d'un wallet : constante en rejeu libre,
 * imposée jour par jour (instantanés) en parité.
 */
public record OutsideWallets(Outside constant, Map<LocalDate, Outside> byDay) {

    public static final OutsideWallets NONE = new OutsideWallets(Outside.ZERO, Map.of());

    public record Outside(double cash, double assetsValue, Map<String, Double> byAsset) {
        public static final Outside ZERO = new Outside(0.0, 0.0);

        public Outside(double cash, double assetsValue) {
            this(cash, assetsValue, Map.of());
        }

        Outside plus(PortfolioSnapshot s) {
            double c = s.getCashUsd() == null ? 0.0 : s.getCashUsd();
            Map<String, Double> held = new HashMap<>(byAsset);
            s.getAssets().stream().filter(a -> a.getValue() != null).forEach(a -> held.merge(a.getAssetSymbol(), a.getValue(), Double::sum));
            return new Outside(cash + c, assetsValue + s.getTotalValue() - c, held);
        }
    }

    Outside at(LocalDate day) {
        return byDay.getOrDefault(day, constant);
    }

    /** @param latest dernier instantané valorisé de chaque wallet (le wallet rejoué est ignoré) */
    public static OutsideWallets constant(List<PortfolioSnapshot> latest, Long walletId) {
        LocalDate newest = latest.stream().map(PortfolioSnapshot::getDay).max(Comparator.naturalOrder()).orElse(null);
        Outside sum = Outside.ZERO;
        for (PortfolioSnapshot s : latest) {
            if (!s.getWallet().getId().equals(walletId) && s.getTotalValue() != null
                    && !s.getDay().isBefore(newest.minusDays(ModulationDefaults.WALLET_FALLBACK_MAX_AGE_DAYS))) {
                sum = sum.plus(s);
            }
        }
        return new OutsideWallets(sum, Map.of());
    }

    /**
     * Jour par jour : dernier instantané valorisé de chaque autre wallet, au plus
     * {@link ModulationDefaults#WALLET_FALLBACK_MAX_AGE_DAYS} jours en arrière (même repli que le live).
     */
    public static OutsideWallets daily(List<PortfolioSnapshot> history, Long walletId, LocalDate from, LocalDate to) {
        Map<Long, List<PortfolioSnapshot>> byWallet = history.stream()
                .filter(s -> !s.getWallet().getId().equals(walletId) && s.getTotalValue() != null)
                .collect(Collectors.groupingBy(s -> s.getWallet().getId()));
        Map<LocalDate, Outside> out = new HashMap<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            Outside sum = Outside.ZERO;
            for (List<PortfolioSnapshot> snapshots : byWallet.values()) {
                LocalDate d = day;
                PortfolioSnapshot last = snapshots.stream()
                        .filter(s -> !s.getDay().isAfter(d)
                                && !s.getDay().isBefore(d.minusDays(ModulationDefaults.WALLET_FALLBACK_MAX_AGE_DAYS)))
                        .max(Comparator.comparing(PortfolioSnapshot::getDay)).orElse(null);
                if (last != null) {
                    sum = sum.plus(last);
                }
            }
            out.put(day, sum);
        }
        return new OutsideWallets(Outside.ZERO, out);
    }
}
