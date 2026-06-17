package com.gameops.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Represents one player's result from a single match.
 * This is the core data entity persisted (in-memory for prototype).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MatchEvent {

    private String playerId;
    private String matchId;
    private String region;       // e.g. India, SEA, Europe, NA
    private String device;       // Android, iOS, PC, Console
    private int    ping;         // milliseconds
    private long   score;
    private int    kills;
    private int    deaths;
    private int    matchDurationSeconds;

    // Computed at ingest time
    private boolean suspicious;
    private String  suspicionReasons;   // semicolon-separated list of triggered rules
    private LocalDateTime submittedAt;

    // ── Derived helpers ────────────────────────────────────────────────────────

    /** Kill-to-death ratio. Guards against division by zero. */
    public double getKdRatio() {
        return deaths == 0 ? kills : (double) kills / deaths;
    }

    /** Score earned per minute of match time. */
    public double getScorePerMinute() {
        return matchDurationSeconds == 0 ? 0 : (score / (matchDurationSeconds / 60.0));
    }

    /** Kills per minute of match time. */
    public double getKillsPerMinute() {
        return matchDurationSeconds == 0 ? 0 : (kills / (matchDurationSeconds / 60.0));
    }
}
