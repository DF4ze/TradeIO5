package fr.ses10doigts.tradeIO5.service.modulation;

import fr.ses10doigts.tradeIO5.model.enumerate.MacroState;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.repository.modulation.RainbowModulationControlRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Accès à la ligne globale {@link RainbowModulationControl}. Aucune mise en cache : chaque appel relit la base. Ligne absente
 * => défauts en constantes. Toute écriture est validée contre les bornes absolues de {@link ModulationDefaults}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RainbowModulationControlService {

    /** Jeu complet des paramètres de modulation (un PUT remplace tout). Les taux de base et la marge k ne font pas partie du jeu : onglet « Taux de base ». */
    public record Params(BigDecimal regulationMarginPct, BigDecimal sellBoostMax, BigDecimal biasMax, BigDecimal powerMin,
                         BigDecimal powerMax, BigDecimal minBandWidthPts, BigDecimal modulationProductMax,
                         Integer autonomyDays, BigDecimal drawdownCapPrudentPct, BigDecimal drawdownCapBalancedPct,
                         BigDecimal drawdownCapDynamicPct, BigDecimal drawdownCapFullPct, BigDecimal cashBrakeDivisor) {

        /** Jeu sans frein d'achat : la valeur en base est conservée. */
        public Params(BigDecimal regulationMarginPct, BigDecimal sellBoostMax, BigDecimal biasMax, BigDecimal powerMin,
                      BigDecimal powerMax, BigDecimal minBandWidthPts, BigDecimal modulationProductMax, Integer autonomyDays,
                      BigDecimal drawdownCapPrudentPct, BigDecimal drawdownCapBalancedPct, BigDecimal drawdownCapDynamicPct,
                      BigDecimal drawdownCapFullPct) {
            this(regulationMarginPct, sellBoostMax, biasMax, powerMin, powerMax, minBandWidthPts, modulationProductMax,
                    autonomyDays, drawdownCapPrudentPct, drawdownCapBalancedPct, drawdownCapDynamicPct, drawdownCapFullPct, null);
        }

        /** Jeu sans plafonds de drawdown : ils prennent leurs défauts (usage Java ; un PUT JSON doit les fournir). */
        public Params(BigDecimal regulationMarginPct, BigDecimal sellBoostMax, BigDecimal biasMax, BigDecimal powerMin,
                      BigDecimal powerMax, BigDecimal minBandWidthPts, BigDecimal modulationProductMax, Integer autonomyDays) {
            this(regulationMarginPct, sellBoostMax, biasMax, powerMin, powerMax, minBandWidthPts, modulationProductMax,
                    autonomyDays, defaultOf(ModulationDefaults.DRAWDOWN_CAP_PRUDENT_PCT),
                    defaultOf(ModulationDefaults.DRAWDOWN_CAP_BALANCED_PCT), defaultOf(ModulationDefaults.DRAWDOWN_CAP_DYNAMIC_PCT),
                    defaultOf(ModulationDefaults.DRAWDOWN_CAP_FULL_PCT));
        }

        private static BigDecimal defaultOf(String name) {
            return ModulationDefaults.limit(name).defaultValue();
        }

        public static Params of(RainbowModulationControl c) {
            return new Params(c.getRegulationMarginPct(), c.getSellBoostMax(), c.getBiasMax(), c.getPowerMin(),
                    c.getPowerMax(), c.getMinBandWidthPts(), c.getModulationProductMax(),
                    c.getAutonomyDays(), c.getDrawdownCapPrudentPct(), c.getDrawdownCapBalancedPct(),
                    c.getDrawdownCapDynamicPct(), c.getDrawdownCapFullPct(),
                    BigDecimal.valueOf(c.effectiveCashBrakeDivisor()));
        }
    }

    private final RainbowModulationControlRepository repository;
    private final DomainClock clock;

    @Transactional(readOnly = true)
    public RainbowModulationControl current() {
        return repository.findById(RainbowModulationControl.SINGLETON_ID)
                .orElseGet(() -> RainbowModulationControl.defaults(Instant.EPOCH, null));
    }

    /** Remplace les paramètres après validation ; {@link IllegalArgumentException} (rien écrit) si une valeur est invalide. */
    @Transactional
    public RainbowModulationControl update(Params params, String by) {
        validate(params);
        RainbowModulationControl control = repository.findById(RainbowModulationControl.SINGLETON_ID)
                .orElseGet(() -> RainbowModulationControl.defaults(clock.now(), by));
        control.setRegulationMarginPct(params.regulationMarginPct());
        control.setSellBoostMax(params.sellBoostMax());
        control.setBiasMax(params.biasMax());
        control.setPowerMin(params.powerMin());
        control.setPowerMax(params.powerMax());
        control.setMinBandWidthPts(params.minBandWidthPts());
        control.setModulationProductMax(params.modulationProductMax());
        control.setAutonomyDays(params.autonomyDays());
        control.setDrawdownCapPrudentPct(params.drawdownCapPrudentPct());
        control.setDrawdownCapBalancedPct(params.drawdownCapBalancedPct());
        control.setDrawdownCapDynamicPct(params.drawdownCapDynamicPct());
        control.setDrawdownCapFullPct(params.drawdownCapFullPct());
        if (params.cashBrakeDivisor() != null) {
            control.setCashBrakeDivisor(params.cashBrakeDivisor());
        }
        control.setUpdatedAt(clock.now());
        control.setUpdatedBy(by);
        RainbowModulationControl saved = repository.save(control);
        log.info("Paramètres de modulation Rainbow mis à jour par {}", by);
        return saved;
    }

    /** Marge k du calage des taux (information) : seule écriture de k, depuis l'onglet « Taux de base ». Bornes absolues de {@link ModulationDefaults}. */
    @Transactional
    public RainbowModulationControl updateMarginK(BigDecimal marginK, String by) {
        check(ModulationDefaults.BASE_RATE_MARGIN_K, marginK);
        RainbowModulationControl control = repository.findById(RainbowModulationControl.SINGLETON_ID)
                .orElseGet(() -> RainbowModulationControl.defaults(clock.now(), by));
        control.setBaseRateMarginK(marginK);
        control.setUpdatedAt(clock.now());
        control.setUpdatedBy(by);
        RainbowModulationControl saved = repository.save(control);
        log.info("Marge k du calage des taux de base mise à jour par {} : {}", by, marginK.toPlainString());
        return saved;
    }

    /** Interrupteur et plafond de l'influence macro (hors du jeu {@link Params}). */
    @Transactional
    public RainbowModulationControl updateMacro(MacroState state, BigDecimal intensityMax, String by) {
        if (state == null || intensityMax == null || intensityMax.signum() < 0 || intensityMax.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Influence macro : état obligatoire et intensité maximale dans [0, 1]");
        }
        RainbowModulationControl control = repository.findById(RainbowModulationControl.SINGLETON_ID)
                .orElseGet(() -> RainbowModulationControl.defaults(clock.now(), by));
        control.setMacroState(state);
        control.setMacroIntensityMax(intensityMax);
        control.setUpdatedAt(clock.now());
        control.setUpdatedBy(by);
        RainbowModulationControl saved = repository.save(control);
        log.info("Influence macro mise à jour par {} : {} max {}", by, state, intensityMax.toPlainString());
        return saved;
    }

    static void validate(Params p) {
        if (p == null) {
            throw new IllegalArgumentException("Paramètres de modulation absents");
        }
        check(ModulationDefaults.REGULATION_MARGIN_PCT, p.regulationMarginPct());
        check(ModulationDefaults.SELL_BOOST_MAX, p.sellBoostMax());
        check(ModulationDefaults.BIAS_MAX, p.biasMax());
        check(ModulationDefaults.POWER_MIN, p.powerMin());
        check(ModulationDefaults.POWER_MAX, p.powerMax());
        check(ModulationDefaults.MIN_BAND_WIDTH_PTS, p.minBandWidthPts());
        check(ModulationDefaults.MODULATION_PRODUCT_MAX, p.modulationProductMax());
        if (p.autonomyDays() == null) {
            throw new IllegalArgumentException(ModulationDefaults.AUTONOMY_DAYS + " est obligatoire");
        }
        check(ModulationDefaults.AUTONOMY_DAYS, BigDecimal.valueOf(p.autonomyDays()));
        check(ModulationDefaults.DRAWDOWN_CAP_PRUDENT_PCT, p.drawdownCapPrudentPct());
        check(ModulationDefaults.DRAWDOWN_CAP_BALANCED_PCT, p.drawdownCapBalancedPct());
        check(ModulationDefaults.DRAWDOWN_CAP_DYNAMIC_PCT, p.drawdownCapDynamicPct());
        check(ModulationDefaults.DRAWDOWN_CAP_FULL_PCT, p.drawdownCapFullPct());
        if (p.cashBrakeDivisor() != null) {
            check(ModulationDefaults.CASH_BRAKE_DIVISOR, p.cashBrakeDivisor());
        }
        if (p.drawdownCapPrudentPct().compareTo(p.drawdownCapBalancedPct()) < 0
                || p.drawdownCapBalancedPct().compareTo(p.drawdownCapDynamicPct()) < 0
                || p.drawdownCapDynamicPct().compareTo(p.drawdownCapFullPct()) < 0) {
            throw new IllegalArgumentException("Plafonds de drawdown : Prudent ≤ Équilibré ≤ Dynamique ≤ Full en amplitude requis, reçu "
                    + p.drawdownCapPrudentPct().toPlainString() + " / " + p.drawdownCapBalancedPct().toPlainString() + " / "
                    + p.drawdownCapDynamicPct().toPlainString() + " / " + p.drawdownCapFullPct().toPlainString());
        }
        if (p.powerMin().compareTo(BigDecimal.ONE) > 0 || p.powerMax().compareTo(BigDecimal.ONE) < 0) {
            throw new IllegalArgumentException("powerMin ≤ 1 ≤ powerMax requis, reçu " + p.powerMin() + " / " + p.powerMax());
        }
    }

    private static void check(String name, BigDecimal value) {
        if (value == null) {
            throw new IllegalArgumentException(name + " est obligatoire");
        }
        ModulationDefaults.Limit limit = ModulationDefaults.limit(name);
        if (!limit.contains(value)) {
            throw new IllegalArgumentException(name + " doit être dans [" + limit.min().toPlainString() + ", "
                    + limit.max().toPlainString() + "], reçu " + value.toPlainString());
        }
    }
}
