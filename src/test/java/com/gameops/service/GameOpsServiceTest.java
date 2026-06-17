package com.gameops.service;

import com.gameops.model.LeaderboardEntry;
import com.gameops.model.MatchEvent;
import com.gameops.model.MatchmakingGroup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration-style unit tests for LeaderboardService and MatchmakingService.
 * Uses no Spring context — plain Java instantiation.
 */
class GameOpsServiceTest {

    private SuspicionDetectionService suspicionService;
    private LeaderboardService        leaderboardService;
    private MatchmakingService        matchmakingService;

    @BeforeEach
    void setUp() {
        suspicionService  = new SuspicionDetectionService();
        leaderboardService = new LeaderboardService();
        matchmakingService = new MatchmakingService(leaderboardService);
        seedData();
    }

    private void seedData() {
        Object[][] rows = {
            {"P001","M001","India","Android", 55, 3200L, 18, 4, 420},
            {"P002","M001","India","Android", 70, 2800L, 14, 5, 430},
            {"P003","M002","SEA",  "iOS",     90,99000L,250, 0,  60},  // cheat
            {"P004","M002","India","PC",       40, 3500L, 20, 6, 460},
            {"P005","M003","Europe","Android",130, 1200L,  6, 8, 390},
            {"P006","M003","Europe","PC",      25, 4100L, 22, 3, 450},
        };
        for (Object[] r : rows) {
            MatchEvent e = MatchEvent.builder()
                .playerId((String) r[0]).matchId((String) r[1])
                .region((String) r[2]).device((String) r[3])
                .ping((int) r[4]).score((long) r[5])
                .kills((int) r[6]).deaths((int) r[7])
                .matchDurationSeconds((int) r[8]).build();
            suspicionService.evaluate(e);
            leaderboardService.addOrUpdate(e);
        }
    }

    // ── Leaderboard tests ────────────────────────────────────────────────────

    @Test
    void leaderboard_excludesSuspiciousPlayers() {
        List<LeaderboardEntry> lb = leaderboardService.getLeaderboard(null);
        lb.forEach(e -> assertNotEquals("P003", e.getPlayerId(),
            "Flagged player P003 must not appear in leaderboard"));
    }

    @Test
    void leaderboard_globalRankIsCorrect() {
        List<LeaderboardEntry> lb = leaderboardService.getLeaderboard(null);
        assertFalse(lb.isEmpty());
        assertEquals(1, lb.get(0).getGlobalRank());
        assertEquals("P006", lb.get(0).getPlayerId(), "P006 has highest score (4100)");
    }

    @Test
    void leaderboard_tieBreakByDeaths() {
        // Add two players with identical score, different deaths
        MatchEvent high = MatchEvent.builder().playerId("TX1").matchId("MX")
            .region("India").device("PC").ping(40).score(5000).kills(20).deaths(3)
            .matchDurationSeconds(400).build();
        MatchEvent low = MatchEvent.builder().playerId("TX2").matchId("MX")
            .region("India").device("PC").ping(40).score(5000).kills(20).deaths(6)
            .matchDurationSeconds(400).build();
        suspicionService.evaluate(high);
        suspicionService.evaluate(low);
        leaderboardService.addOrUpdate(high);
        leaderboardService.addOrUpdate(low);

        List<LeaderboardEntry> lb = leaderboardService.getLeaderboard(null);
        int rankTX1 = lb.stream().filter(e -> "TX1".equals(e.getPlayerId()))
            .mapToInt(LeaderboardEntry::getGlobalRank).findFirst().orElse(999);
        int rankTX2 = lb.stream().filter(e -> "TX2".equals(e.getPlayerId()))
            .mapToInt(LeaderboardEntry::getGlobalRank).findFirst().orElse(999);
        assertTrue(rankTX1 < rankTX2, "Fewer deaths should rank higher on a tie");
    }

    @Test
    void leaderboard_regionFilterWorks() {
        List<LeaderboardEntry> india = leaderboardService.getLeaderboard("India");
        india.forEach(e -> assertEquals("India", e.getRegion(),
            "Region filter must return only India players"));
    }

    @Test
    void leaderboard_playerRankLookup() {
        Optional<LeaderboardEntry> entry = leaderboardService.getPlayerRank("P004");
        assertTrue(entry.isPresent(), "P004 is a clean player and should be ranked");
        assertTrue(entry.get().getGlobalRank() > 0);
    }

    // ── Matchmaking tests ────────────────────────────────────────────────────

    @Test
    void matchmaking_groupsAreNotEmpty() {
        List<MatchmakingGroup> groups = matchmakingService.buildGroups();
        assertFalse(groups.isEmpty());
    }

    @Test
    void matchmaking_playersInSameRegionGroupedTogether() {
        Optional<MatchmakingGroup> g1 = matchmakingService.getGroupForPlayer("P001");
        Optional<MatchmakingGroup> g4 = matchmakingService.getGroupForPlayer("P004");
        assertTrue(g1.isPresent() && g4.isPresent());
        // Both India + low ping + silver tier → same group
        assertEquals(g1.get().getGroupId(), g4.get().getGroupId(),
            "P001 and P004 (same region/ping/tier) should be in the same group");
    }

    @Test
    void matchmaking_flaggedPlayerGroupMarked() {
        Optional<MatchmakingGroup> group = matchmakingService.getGroupForPlayer("P003");
        assertTrue(group.isPresent());
        assertTrue(group.get().isContainsFlaggedPlayers(),
            "Group containing P003 must be marked as having flagged players");
    }
}
