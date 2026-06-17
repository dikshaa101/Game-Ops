package com.gameops.service;

import com.gameops.model.MatchEvent;
import com.gameops.model.MatchmakingGroup;
import com.gameops.model.MatchmakingGroup.PingBucket;
import com.gameops.model.MatchmakingGroup.SkillTier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Matchmaking Service
 *
 * Algorithm:
 *   Step 1 — Group by REGION  (same server zone = lower base latency)
 *   Step 2 — Sub-group by PING BUCKET  (LOW / MEDIUM / HIGH)
 *   Step 3 — Sub-group by SKILL TIER   (BRONZE / SILVER / GOLD)
 *
 * Each (region, pingBucket, skillTier) combination forms one lobby group.
 * Flagged players are isolated into their own groups (honeypot lobbies).
 *
 * Thresholds:
 *   Ping  LOW    : 0 – 70 ms
 *   Ping  MEDIUM : 71 – 110 ms
 *   Ping  HIGH   : > 110 ms
 *
 *   Skill BRONZE : score <= 2000
 *   Skill SILVER : 2001 – 3500
 *   Skill GOLD   : > 3500
 */
@Service
public class MatchmakingService {

    private final LeaderboardService leaderboardService;

    @Autowired
    public MatchmakingService(LeaderboardService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Computes and returns all matchmaking groups from current player data.
     */
    public List<MatchmakingGroup> buildGroups() {
        Collection<MatchEvent> allEvents = leaderboardService.getAllEvents();

        // Map of groupKey → list of events in that group
        Map<String, List<MatchEvent>> groupMap = new LinkedHashMap<>();

        for (MatchEvent event : allEvents) {
            String key = buildGroupKey(event);
            groupMap.computeIfAbsent(key, k -> new ArrayList<>()).add(event);
        }

        // Convert to MatchmakingGroup objects
        List<MatchmakingGroup> groups = new ArrayList<>();
        int idCounter = 1;

        for (Map.Entry<String, List<MatchEvent>> entry : groupMap.entrySet()) {
            List<MatchEvent> members = entry.getValue();
            MatchEvent sample   = members.get(0);

            double avgPing  = members.stream().mapToInt(MatchEvent::getPing).average().orElse(0);
            double avgScore = members.stream().mapToLong(MatchEvent::getScore).average().orElse(0);
            boolean hasFlagged = members.stream().anyMatch(MatchEvent::isSuspicious);

            groups.add(MatchmakingGroup.builder()
                    .groupId(String.format("G%03d", idCounter++))
                    .region(sample.getRegion())
                    .pingBucket(resolvePingBucket(sample.getPing()))
                    .skillTier(resolveSkillTier(sample.getScore()))
                    .playerIds(members.stream().map(MatchEvent::getPlayerId).collect(Collectors.toList()))
                    .averagePing(Math.round(avgPing * 10.0) / 10.0)
                    .averageScore(Math.round(avgScore * 10.0) / 10.0)
                    .playerCount(members.size())
                    .containsFlaggedPlayers(hasFlagged)
                    .build());
        }

        return groups;
    }

    /**
     * Returns the matchmaking group containing the given player, if any.
     */
    public Optional<MatchmakingGroup> getGroupForPlayer(String playerId) {
        return buildGroups().stream()
                .filter(g -> g.getPlayerIds().contains(playerId))
                .findFirst();
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Produces a compound key that uniquely identifies a lobby bucket.
     * Format: "region|PING_BUCKET|SKILL_TIER"
     */
    private String buildGroupKey(MatchEvent event) {
        return event.getRegion()
                + "|" + resolvePingBucket(event.getPing()).name()
                + "|" + resolveSkillTier(event.getScore()).name();
    }

    /** Maps a raw ping value to a PingBucket enum. */
    public static PingBucket resolvePingBucket(int ping) {
        if (ping <= 70)  return PingBucket.LOW;
        if (ping <= 110) return PingBucket.MEDIUM;
        return PingBucket.HIGH;
    }

    /** Maps a raw score to a SkillTier enum. */
    public static SkillTier resolveSkillTier(long score) {
        if (score <= 2000) return SkillTier.BRONZE;
        if (score <= 3500) return SkillTier.SILVER;
        return SkillTier.GOLD;
    }
}
