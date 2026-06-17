package com.gameops.service;

import com.gameops.model.LeaderboardEntry;
import com.gameops.model.MatchEvent;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Leaderboard Service
 *
 * Maintains an in-memory store of all match events.
 * In production this would be backed by PostgreSQL + Redis ZSET.
 *
 * Ranking rules (applied in order):
 *   1. Higher score → better rank.
 *   2. Tie-break 1: fewer deaths → better rank.
 *   3. Tie-break 2: more kills → better rank.
 *   4. Suspicious players are excluded from the clean leaderboard.
 */
@Service
public class LeaderboardService {

    /**
     * In-memory event store: playerId → latest MatchEvent.
     * Only the most recent match per player is ranked (last-write-wins).
     * In production: append all events to PostgreSQL; aggregate by player for ranking.
     */
    private final Map<String, MatchEvent> eventStore = new ConcurrentHashMap<>();

    // ─────────────────────────────────────────────────────────────────────────

    /** Store or overwrite a player's match result. */
    public void addOrUpdate(MatchEvent event) {
        eventStore.put(event.getPlayerId(), event);
    }

    /**
     * Returns the global leaderboard (clean players only, sorted by ranking rules).
     *
     * @param region optional region filter — null or blank means all regions
     */
    public List<LeaderboardEntry> getLeaderboard(String region) {
        // 1. Start with all non-suspicious events
        List<MatchEvent> clean = eventStore.values().stream()
                .filter(e -> !e.isSuspicious())
                .collect(Collectors.toList());

        // 2. Apply region filter if provided
        if (region != null && !region.isBlank()) {
            clean = clean.stream()
                    .filter(e -> e.getRegion().equalsIgnoreCase(region))
                    .collect(Collectors.toList());
        }

        // 3. Sort: score DESC, deaths ASC, kills DESC
        clean.sort(leaderboardComparator());

        // 4. Compute region ranks in a separate pass
        Map<String, Integer> regionRankMap = computeRegionRanks();

        // 5. Build LeaderboardEntry list with global rank
        List<LeaderboardEntry> result = new ArrayList<>();
        for (int i = 0; i < clean.size(); i++) {
            MatchEvent e = clean.get(i);
            result.add(LeaderboardEntry.builder()
                    .globalRank(i + 1)
                    .regionRank(regionRankMap.getOrDefault(e.getPlayerId(), 0))
                    .playerId(e.getPlayerId())
                    .region(e.getRegion())
                    .device(e.getDevice())
                    .score(e.getScore())
                    .kills(e.getKills())
                    .deaths(e.getDeaths())
                    .kdRatio(roundTwo(e.getKdRatio()))
                    .ping(e.getPing())
                    .scorePerMinute(roundTwo(e.getScorePerMinute()))
                    .build());
        }
        return result;
    }

    /**
     * Returns the region-wise leaderboard for all regions.
     * Map key = region name, value = ranked list for that region.
     */
    public Map<String, List<LeaderboardEntry>> getRegionLeaderboards() {
        Map<String, Integer> regionRankMap = computeRegionRanks();

        // Group clean events by region
        Map<String, List<MatchEvent>> byRegion = eventStore.values().stream()
                .filter(e -> !e.isSuspicious())
                .collect(Collectors.groupingBy(MatchEvent::getRegion));

        Map<String, List<LeaderboardEntry>> result = new LinkedHashMap<>();

        byRegion.forEach((region, events) -> {
            events.sort(leaderboardComparator());
            List<LeaderboardEntry> entries = new ArrayList<>();
            for (int i = 0; i < events.size(); i++) {
                MatchEvent e = events.get(i);
                entries.add(LeaderboardEntry.builder()
                        .globalRank(0)       // not computed per-region view
                        .regionRank(i + 1)
                        .playerId(e.getPlayerId())
                        .region(e.getRegion())
                        .device(e.getDevice())
                        .score(e.getScore())
                        .kills(e.getKills())
                        .deaths(e.getDeaths())
                        .kdRatio(roundTwo(e.getKdRatio()))
                        .ping(e.getPing())
                        .scorePerMinute(roundTwo(e.getScorePerMinute()))
                        .build());
            }
            result.put(region, entries);
        });

        return result;
    }

    /**
     * Returns a single player's leaderboard entry, or empty if not found / flagged.
     */
    public Optional<LeaderboardEntry> getPlayerRank(String playerId) {
        return getLeaderboard(null).stream()
                .filter(e -> e.getPlayerId().equals(playerId))
                .findFirst();
    }

    /** Returns all flagged / suspicious match events. */
    public List<MatchEvent> getFlaggedPlayers() {
        return eventStore.values().stream()
                .filter(MatchEvent::isSuspicious)
                .sorted(Comparator.comparingLong(MatchEvent::getScore).reversed())
                .collect(Collectors.toList());
    }

    /** Admin action: clear a player's suspicion flag for manual review approval. */
    public boolean clearFlag(String playerId) {
        MatchEvent event = eventStore.get(playerId);
        if (event == null) return false;
        event.setSuspicious(false);
        event.setSuspicionReasons("Cleared by admin review");
        return true;
    }

    /** Wipes all data. Used for season resets. */
    public void reset() {
        eventStore.clear();
    }

    /** Returns total count of all players (clean + flagged). */
    public int getTotalCount() {
        return eventStore.size();
    }

    /** Returns all match events (for matchmaking service use). */
    public Collection<MatchEvent> getAllEvents() {
        return eventStore.values();
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Comparator encoding the three-level ranking rule:
     *   score DESC → deaths ASC → kills DESC
     */
    private Comparator<MatchEvent> leaderboardComparator() {
        return Comparator
                .comparingLong(MatchEvent::getScore).reversed()
                .thenComparingInt(MatchEvent::getDeaths)
                .thenComparingInt(MatchEvent::getKills).reversed();
    }

    /**
     * Computes region rank for every clean player.
     * Returns map of playerId → regionRank.
     */
    private Map<String, Integer> computeRegionRanks() {
        Map<String, Integer> rankMap = new HashMap<>();

        // Group by region, sort each region, assign rank
        Map<String, List<MatchEvent>> byRegion = eventStore.values().stream()
                .filter(e -> !e.isSuspicious())
                .collect(Collectors.groupingBy(MatchEvent::getRegion));

        byRegion.forEach((region, events) -> {
            events.sort(leaderboardComparator());
            for (int i = 0; i < events.size(); i++) {
                rankMap.put(events.get(i).getPlayerId(), i + 1);
            }
        });

        return rankMap;
    }

    private double roundTwo(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
