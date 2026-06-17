package com.gameops.repository;

import com.gameops.model.MatchEvent;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory store that simulates:
 *   - PostgreSQL  → matchEvents map (persistent match records)
 *   - Redis ZSET  → flaggedPlayerIds set
 *
 * In production, replace this with:
 *   - JpaRepository + PostgreSQL for matchEvents
 *   - RedisTemplate with ZADD/ZRANK for leaderboard sorted sets
 */
@Repository
public class InMemoryDataStore {

    // Simulates the match_events table (matchId+playerId → MatchEvent)
    private final Map<String, MatchEvent> matchEvents = new ConcurrentHashMap<>();

    // Simulates the suspicion_flags table / Redis flagged-player set
    private final Set<String> flaggedPlayerIds = ConcurrentHashMap.newKeySet();

    // ── Write ────────────────────────────────────────────────

    public void save(MatchEvent event) {
        String key = event.getPlayerId() + ":" + event.getMatchId();
        matchEvents.put(key, event);
    }

    public void flagPlayer(String playerId) {
        flaggedPlayerIds.add(playerId);
    }

    public void unflagPlayer(String playerId) {
        flaggedPlayerIds.remove(playerId);
    }

    // ── Read ─────────────────────────────────────────────────

    public List<MatchEvent> findAll() {
        return new ArrayList<>(matchEvents.values());
    }

    public List<MatchEvent> findClean() {
        return matchEvents.values().stream()
                .filter(e -> !flaggedPlayerIds.contains(e.getPlayerId()))
                .collect(Collectors.toList());
    }

    public List<MatchEvent> findFlagged() {
        return matchEvents.values().stream()
                .filter(e -> flaggedPlayerIds.contains(e.getPlayerId()))
                .collect(Collectors.toList());
    }

    public boolean isFlagged(String playerId) {
        return flaggedPlayerIds.contains(playerId);
    }

    public Set<String> getAllFlaggedPlayerIds() {
        return Collections.unmodifiableSet(flaggedPlayerIds);
    }

    public int getTotalCount()   { return matchEvents.size(); }
    public int getFlaggedCount() { return flaggedPlayerIds.size(); }
    public int getCleanCount()   { return matchEvents.values().stream()
            .map(MatchEvent::getPlayerId)
            .filter(id -> !flaggedPlayerIds.contains(id))
            .collect(Collectors.toSet()).size(); }
}
