package fr.ses10doigts.tradeIO5.service.connector.balance;

import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Neutralise les poussières d'une lecture de soldes : un actif valant moins d'un dollar est ramené à zéro (la clé reste
 * présente, la lecture n'est donc pas « vide »). Appliqué par {@link BalanceCacheManager}, point de passage de tous les
 * exchanges.
 */
@FunctionalInterface
public interface DustFilter {

    /** Aucun filtrage (tests). */
    DustFilter NONE = (balances, credential) -> balances;

    Map<String, BigDecimal> apply(Map<String, BigDecimal> balances, ApiCredential credential);
}
