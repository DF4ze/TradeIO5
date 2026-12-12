package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.model.dto.expert.ExpertSimulationDtos.ResultLineDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.DrawdownDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.DrawdownMeasureDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultTableTest {

    private static final LocalDate DAY = LocalDate.of(2026, 1, 1);

    @Test
    @DisplayName("Détail par actif : Σ actifs = total ; capital sans détail")
    void perAssetSumsToTotal() {
        // BTC : 100 USDC -> 1 unité à 100, cours 100 ; ETH : 200 USDC -> 4 unités à 50, cours 50 ; DCA fixe identique
        List<MultiLinkReplayEngine.TradeDay> trades = List.of(
                new MultiLinkReplayEngine.TradeDay(1L, "BTC", DAY, 1, "UP", 100, 1, -100, 0, 1, -100, 0),
                new MultiLinkReplayEngine.TradeDay(2L, "ETH", DAY, 1, "UP", 50, 4, -200, 0, 4, -200, 0));
        MultiLinkReplayEngine.WalletDay wallet = new MultiLinkReplayEngine.WalletDay(DAY, 700, Map.of("BTC", 1.0, "ETH", 4.0),
                Map.of("BTC", 100.0, "ETH", 200.0), 300, 1000, 700, Map.of("BTC", 1.0, "ETH", 4.0), 1000);
        MultiLinkReplayEngine.Result result = new MultiLinkReplayEngine.Result(List.of(), List.of(wallet), 1000, Map.of(), 1000, 1000,
                List.of(), 0, 0, trades, List.of(), List.of(), null, List.of());
        DrawdownMeasureDto measure = new DrawdownMeasureDto(0, DAY, DAY, null, 0, 0);
        DrawdownDto drawdown = new DrawdownDto(List.of(), List.of(), measure, measure, List.of(), null, null);

        List<ResultLineDto> lines = ResultTable.build(result, drawdown, false);

        assertTrue(line(lines, "capital").assets().isEmpty());
        assertEquals(100.0, line(lines, "final").assets().get("BTC").value());
        assertEquals(300.0, line(lines, "bought").value());
        assertEquals(20.0, line(lines, "finalExposure").assets().get("ETH").value());
        assertEquals(50.0, line(lines, "avgBuy").assets().get("ETH").value());
        assertEquals(0.0, line(lines, "gain").assets().get("BTC").value());
    }

    private static ResultLineDto line(List<ResultLineDto> lines, String key) {
        return lines.stream().filter(l -> l.key().equals(key)).findFirst().orElseThrow();
    }
}
