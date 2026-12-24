package fr.ses10doigts.tradeIO5.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BuildLabelTest {

    @Test
    void formatsCommitInParisTime() {
        assertEquals("v5.1.1 · be9a5ba · 23/12 18:40",
                BuildLabel.format("5.1.1", "be9a5ba", false, "2026-12-23T17:40:00Z"));
    }

    @Test
    void marksUncommittedCode() {
        assertEquals("v5.1.1 · be9a5ba* · 23/12 18:40",
                BuildLabel.format("5.1.1", "be9a5ba", true, "2026-12-23T18:40:00+01:00"));
    }

    @Test
    void emptyWhenCommitUnknown() {
        assertTrue(BuildLabel.format("5.1.1", null, false, null).isEmpty());
        assertTrue(BuildLabel.format("5.1.1", "be9a5ba", false, "n/a").isEmpty());
    }
}
