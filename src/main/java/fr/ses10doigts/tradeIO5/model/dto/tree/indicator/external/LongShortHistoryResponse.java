package fr.ses10doigts.tradeIO5.model.dto.tree.indicator.external;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Coinalyze {@code /long-short-ratio-history} : {@code r} = ratio, {@code l} / {@code s} = parts longue / courte. */
@Data
@NoArgsConstructor
public class LongShortHistoryResponse {

    private List<Entry> entries;
    private boolean valid = true;

    public static LongShortHistoryResponse invalid() {
        LongShortHistoryResponse response = new LongShortHistoryResponse();
        response.setValid(false);
        return response;
    }

    @Data
    @NoArgsConstructor
    public static class Entry {
        private String symbol;
        private List<HistoryPoint> history;
    }

    @Data
    @NoArgsConstructor
    public static class HistoryPoint {
        private long t;
        private double r;
        private double l;
        private double s;
    }
}
