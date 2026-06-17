package com.gameops;

import com.gameops.model.MatchEvent;
import com.gameops.service.SuspicionDetectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the SuspicionDetectionService.
 * Run with: mvn test
 */
class SuspicionDetectionServiceTest {

    private SuspicionDetectionService service;

    @BeforeEach
    void setUp() {
        service = new SuspicionDetectionService();
    }

    private MatchEvent normal() {
        return MatchEvent.builder()
                .playerId("P001").matchId("M001")
                .region("India").device("Android")
                .ping(55).score(3200).kills(18).deaths(4)
                .matchDurationSeconds(420).build();
    }

    // ── Normal player should NOT be flagged ──────────────────────────────────

    @Test
    void normalPlayer_shouldNotBeFlagged() {
        MatchEvent e = normal();
        service.evaluate(e);
        assertFalse(e.isSuspicious(), "Normal player should not be flagged");
    }

    // ── R1: Score per minute ─────────────────────────────────────────────────

    @Test
    void r1_highScorePerMinute_shouldFlag() {
        MatchEvent e = normal();
        e.setScore(99000);
        e.setMatchDurationSeconds(60);
        service.evaluate(e);
        assertTrue(e.isSuspicious());
        assertTrue(e.getSuspicionReasons().contains("R1"));
    }

    // ── R2: Kills per minute ─────────────────────────────────────────────────

    @Test
    void r2_highKillsPerMinute_shouldFlag() {
        MatchEvent e = normal();
        e.setKills(250);
        e.setMatchDurationSeconds(60);
        service.evaluate(e);
        assertTrue(e.isSuspicious());
        assertTrue(e.getSuspicionReasons().contains("R2"));
    }

    // ── R3: Zero deaths + high kills ─────────────────────────────────────────

    @Test
    void r3_zeroDeathsHighKills_shouldFlag() {
        MatchEvent e = normal();
        e.setDeaths(0);
        e.setKills(20);
        service.evaluate(e);
        assertTrue(e.isSuspicious());
        assertTrue(e.getSuspicionReasons().contains("R3"));
    }

    @Test
    void r3_zeroDeathsLowKills_shouldNotFlag() {
        MatchEvent e = normal();
        e.setDeaths(0);
        e.setKills(5);  // below threshold
        service.evaluate(e);
        // May or may not be suspicious depending on other rules,
        // but R3 specifically should not fire
        assertFalse(e.getSuspicionReasons() != null
                && e.getSuspicionReasons().contains("R3"));
    }

    // ── R4: High score short match ────────────────────────────────────────────

    @Test
    void r4_highScoreShortMatch_shouldFlag() {
        MatchEvent e = normal();
        e.setScore(6000);
        e.setMatchDurationSeconds(90);
        service.evaluate(e);
        assertTrue(e.isSuspicious());
        assertTrue(e.getSuspicionReasons().contains("R4"));
    }

    // ── R5: K/D ratio ────────────────────────────────────────────────────────

    @Test
    void r5_impossibleKdRatio_shouldFlag() {
        MatchEvent e = normal();
        e.setKills(50);
        e.setDeaths(1);  // KD = 50 → exceeds limit of 12
        service.evaluate(e);
        assertTrue(e.isSuspicious());
        assertTrue(e.getSuspicionReasons().contains("R5"));
    }

    @Test
    void r5_borderKdRatio_shouldNotFlag() {
        MatchEvent e = normal();
        e.setKills(12);
        e.setDeaths(1);  // KD = 12 → exactly at limit, not above
        service.evaluate(e);
        String reasons = e.getSuspicionReasons() != null ? e.getSuspicionReasons() : "";
        assertFalse(reasons.contains("R5"), "Exactly at KD limit should not trigger R5");
    }

    // ── Known cheat from sample data ─────────────────────────────────────────

    @Test
    void p003_knownCheat_shouldTriggerAllFiveRules() {
        MatchEvent e = MatchEvent.builder()
                .playerId("P003").matchId("M002")
                .region("SEA").device("iOS")
                .ping(90).score(99000).kills(250).deaths(0)
                .matchDurationSeconds(60).build();
        service.evaluate(e);
        assertTrue(e.isSuspicious());
        assertTrue(e.getSuspicionReasons().contains("R1"));
        assertTrue(e.getSuspicionReasons().contains("R2"));
        assertTrue(e.getSuspicionReasons().contains("R3"));
        assertTrue(e.getSuspicionReasons().contains("R4"));
        assertTrue(e.getSuspicionReasons().contains("R5"));
    }
}
