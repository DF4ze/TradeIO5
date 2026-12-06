package fr.ses10doigts.tradeIO5.service.connector.apiclient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;
import fr.ses10doigts.tradeIO5.model.enumerate.TradeSide;
import fr.ses10doigts.tradeIO5.service.connector.balance.BalanceUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.balance.CredentialRejectedException;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.KrakenFillReader.LedgerEntry;
import fr.ses10doigts.tradeIO5.service.connector.trades.ImportedFill;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class KrakenFillReaderLedgerTest {

    private static final Instant T = Instant.parse("2026-11-08T10:00:00Z");

    private static LedgerEntry e(String ref, String type, String asset, String amount, String fee) {
        return new LedgerEntry(ref, type, asset, new BigDecimal(amount), new BigDecimal(fee), T);
    }

    @Test
    void achatDcaFiatEstUnAchat() {
        List<ImportedFill> fills = KrakenFillReader.toFills(List.of(
                e("R1", "spend", "ZEUR", "-100", "1"), e("R1", "receive", "PAXG", "0.025", "0")));
        assertEquals(1, fills.size());
        ImportedFill f = fills.getFirst();
        assertEquals("ledger-R1", f.tradeId());
        assertEquals("PAXG", f.base());
        assertEquals("EUR", f.quote());
        assertEquals(TradeSide.BUY, f.side());
        assertEquals(0, new BigDecimal("4000").compareTo(f.px()));
        assertEquals(0, new BigDecimal("0.025").compareTo(f.sz()));
        assertEquals(0, BigDecimal.ONE.compareTo(f.fee()));
    }

    @Test
    void venteContreStableEtIgnoreOrphelinsEtCryptoCrypto() {
        List<ImportedFill> fills = KrakenFillReader.toFills(List.of(
                e("S1", "spend", "PAXG", "-0.01", "0"), e("S1", "receive", "USDC", "40", "0.2"),
                e("O1", "spend", "ZEUR", "-50", "0"),
                e("C1", "spend", "XXBT", "-0.001", "0"), e("C1", "receive", "XETH", "0.03", "0")));
        assertEquals(1, fills.size());
        assertEquals(TradeSide.SELL, fills.getFirst().side());
        assertEquals("PAXG", fills.getFirst().base());
        assertEquals("USDC", fills.getFirst().quote());
    }

    private static LedgerEntry at(String ref, String type, String asset, String amount, String fee, String iso) {
        return new LedgerEntry(ref, type, asset, new BigDecimal(amount), new BigDecimal(fee), Instant.parse(iso));
    }

    @Test
    void achatQuotidienAHeureFixeEstMarqueRecurrent() {
        List<ImportedFill> fills = KrakenFillReader.toFills(List.of(
                at("D1", "spend", "USDC", "-9.9", "0.1", "2026-11-06T13:19:01Z"), at("D1", "receive", "PAXG", "0.00242807", "0", "2026-11-06T13:19:01Z"),
                at("D2", "spend", "USDC", "-9.9", "0.1", "2026-11-07T13:19:01Z"), at("D2", "receive", "PAXG", "0.00241455", "0", "2026-11-07T13:19:01Z"),
                at("M1", "spend", "USDC", "-9.9", "0.1", "2026-11-08T16:02:30Z"), at("M1", "receive", "PAXG", "0.0024", "0", "2026-11-08T16:02:30Z"),
                at("M2", "spend", "USDC", "-50", "0.5", "2026-11-08T17:00:00Z"), at("M2", "receive", "PAXG", "0.0125", "0", "2026-11-08T17:00:00Z")));
        java.util.Map<String, Boolean> rec = new java.util.HashMap<>();
        fills.forEach(f -> rec.put(f.tradeId(), f.recurring()));
        assertTrue(rec.get("ledger-D1"));
        assertTrue(rec.get("ledger-D2"));
        assertFalse(rec.get("ledger-M1"));   // même montant mais autre heure : manuel
        assertFalse(rec.get("ledger-M2"));
    }

    @Test
    void ventesDuCarnetNeSontPasReimporteesDepuisLeLedger() {
        ImportedFill book = new ImportedFill("STLNKDW-TBHYV-BMBFHY", "OXXX", null, "PAXG", "USDC", TradeSide.SELL,
                new BigDecimal("3830.0979"), new BigDecimal("0.05243839"), new BigDecimal("1.60675"), "USDC", Instant.parse("2026-11-14T19:08:08Z"));
        List<ImportedFill> ledger = KrakenFillReader.toFills(List.of(
                at("TZAHZ5", "spend", "PAXG", "-0.05243839", "0", "2026-11-14T19:08:08Z"), at("TZAHZ5", "receive", "USDC", "200.84", "1.60675", "2026-11-14T19:08:08Z"),
                at("OTHER", "spend", "PAXG", "-0.01", "0", "2026-11-14T21:00:00Z"), at("OTHER", "receive", "USDC", "38.3", "0.3", "2026-11-14T21:00:00Z")));
        List<ImportedFill> kept = KrakenFillReader.withoutBookTrades(ledger, List.of(book));
        assertEquals(1, kept.size());
        assertEquals("ledger-OTHER", kept.getFirst().tradeId());
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode json(String raw) throws Exception {
        return MAPPER.readTree(raw);
    }

    @Test
    void filtreClientNeGardeQueSpendEtReceive() throws Exception {
        Optional<LedgerEntry> spend = KrakenFillReader.ledgerEntry("L1", json(
                "{\"refid\":\"R1\",\"time\":1764691200.5,\"type\":\"spend\",\"asset\":\"USDC\",\"amount\":\"-9.9\",\"fee\":\"0.1\"}"));
        Optional<LedgerEntry> receive = KrakenFillReader.ledgerEntry("L2", json(
                "{\"refid\":\"R1\",\"time\":1764691200.5,\"type\":\"receive\",\"asset\":\"PAXG\",\"amount\":\"0.0024\",\"fee\":\"0\"}"));
        assertTrue(spend.isPresent());
        assertEquals("R1", spend.get().refid());
        assertEquals("USDC", spend.get().asset());
        assertTrue(receive.isPresent());
        for (String other : List.of("trade", "deposit", "withdrawal", "staking", "transfer", "margin", "conversion", "")) {
            assertTrue(KrakenFillReader.ledgerEntry("X", json("{\"refid\":\"R\",\"type\":\"" + other + "\",\"asset\":\"USDC\",\"amount\":\"-1\"}")).isEmpty(), other);
        }
    }

    @Test
    void ecritureIllisibleLeveUneErreurAvecLaMethode() {
        BalanceUnavailableException e = assertThrows(BalanceUnavailableException.class, () -> KrakenFillReader.ledgerEntry("L9", json(
                "{\"refid\":\"R\",\"type\":\"spend\",\"asset\":\"USDC\",\"amount\":\"abc\"}")));
        assertTrue(e.getMessage().contains("Ledgers"));
    }

    private static final ImportedFill BOOK = new ImportedFill("T1", "O1", null, "PAXG", "USDC", TradeSide.BUY,
            new BigDecimal("4000"), new BigDecimal("0.01"), new BigDecimal("0.1"), "USDC", T);

    private static KrakenFillReader readerWithLedger(RuntimeException ledgerFailure) {
        return new KrakenFillReader(() -> T) {
            @Override
            List<ImportedFill> fetchBookFills(ApiCredential credential, Instant since) {
                return List.of(BOOK);
            }

            @Override
            List<ImportedFill> fetchLedgerFills(ApiCredential credential, Instant since) {
                throw ledgerFailure;
            }
        };
    }

    @Test
    void echecApiDuLedgerConserveLesTradesDuCarnet() {
        List<ImportedFill> fills = readerWithLedger(new BalanceUnavailableException("Kraken : Ledgers erreur API [\"EGeneral:Invalid arguments\"]"))
                .fetchFills(null, T.minusSeconds(3600));
        assertEquals(List.of(BOOK), fills);
    }

    @Test
    void permissionLedgerRefuseeConserveLesTradesDuCarnet() {
        List<ImportedFill> fills = readerWithLedger(new CredentialRejectedException("Kraken : Ledgers erreur API [\"EGeneral:Permission denied\"]"))
                .fetchFills(null, null);
        assertEquals(List.of(BOOK), fills);
    }

    @Test
    void echecDuCarnetRemonteToujours() {
        KrakenFillReader reader = new KrakenFillReader(() -> T) {
            @Override
            List<ImportedFill> fetchBookFills(ApiCredential credential, Instant since) {
                throw new BalanceUnavailableException("Kraken : TradesHistory erreur API [\"EGeneral:Invalid arguments\"]");
            }
        };
        assertThrows(BalanceUnavailableException.class, () -> reader.fetchFills(null, null));
    }
}
