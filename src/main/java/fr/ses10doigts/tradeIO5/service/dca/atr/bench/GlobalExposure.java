package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Exposition globale d'un utilisateur au début d'une passe : somme des positions ÷ (positions + cash USDC) de tous ses wallets.
 * Un wallet illisible est remplacé par son dernier instantané exploitable s'il a au plus
 * {@link ModulationDefaults#WALLET_FALLBACK_MAX_AGE_DAYS} jours, sinon les achats sont bloqués (de même si un actif détenu n'a
 * pas de prix). Une réponse vide d'un wallet dont le dernier instantané est nul (ou absent) compte pour 0.
 *
 * @param ledger   ledger global, mis à jour par les actions de la passe
 * @param readings lectures exploitables telles quelles, par wallet (le remplacement par instantané n'en fait pas partie)
 * @param statuses lecture à historiser par wallet (vide comptée 0 ⇒ {@code OK} ; sinon indisponible)
 */
@Slf4j
record GlobalExposure(ExposureLedger ledger, Map<Long, PortfolioReading> readings, Map<Long, PortfolioReading> statuses) {

    /** Dernier instantané {@code OK} et valorisé d'un wallet. */
    record Fallback(LocalDate day, double cash, double assets, Map<String, Double> byAsset) {
        Fallback(LocalDate day, double cash, double assets) {
            this(day, cash, assets, Map.of());
        }
    }

    /** @param price cours d'un actif détenu sur un wallet ({@code null} = inconnu) */
    static GlobalExposure of(Long userId, List<WalletBalance> balances, Map<Long, Fallback> fallbacks, LocalDate day,
                             BiFunction<String, WalletBalance, Double> price) {
        Map<Long, PortfolioReading> readings = new LinkedHashMap<>();
        Map<Long, PortfolioReading> statuses = new LinkedHashMap<>();
        double assets = 0.0;
        double cash = 0.0;
        Map<String, Double> byAsset = new LinkedHashMap<>();
        boolean blocked = false;
        for (WalletBalance balance : balances) {
            Long walletId = balance.wallet().getId();
            PortfolioReading reading = balance.reading();
            Fallback last = fallbacks.get(walletId);
            boolean zero = balance.empty() && (last == null || last.cash() + last.assets() <= 0.0);
            if (reading.isOk() && (!balance.empty() || zero)) {
                readings.put(walletId, reading);
                statuses.put(walletId, reading);
                cash += reading.cash();
                for (Map.Entry<String, Double> position : reading.positions().entrySet()) {
                    if (position.getValue() <= 0.0) {
                        continue;
                    }
                    Double close = price.apply(position.getKey(), balance);
                    if (close == null || !(close > 0.0)) {
                        log.warn("Exposition globale user={} : prix manquant pour {} (wallet {}), achats bloqués", userId,
                                position.getKey(), walletId);
                        blocked = true;
                    } else {
                        assets += position.getValue() * close;
                        byAsset.merge(position.getKey(), position.getValue() * close, Double::sum);
                    }
                }
                continue;
            }
            statuses.put(walletId, PortfolioReading.unavailable(walletId, reading.fetchedAt()));
            if (last != null && !last.day().isBefore(day.minusDays(ModulationDefaults.WALLET_FALLBACK_MAX_AGE_DAYS))) {
                log.warn("Exposition globale user={} : wallet {} illisible, instantané du {} utilisé", userId, walletId, last.day());
                cash += last.cash();
                assets += last.assets();
                last.byAsset().forEach((asset, value) -> byAsset.merge(asset, value, Double::sum));
            } else {
                log.warn("Exposition globale user={} : wallet {} illisible sans instantané récent, achats bloqués", userId, walletId);
                blocked = true;
            }
        }
        ExposureLedger ledger = blocked ? ExposureLedger.buysBlocked() : ExposureLedger.ofValues(assets, assets + cash, byAsset);
        return new GlobalExposure(ledger, readings, statuses);
    }
}
