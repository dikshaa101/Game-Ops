package com.gameops.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A single row in the leaderboard response.
 * Built from MatchEvent data after filtering out suspicious players.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaderboardEntry {

    private int    globalRank;
    private int    regionRank;
    private String playerId;
    private String region;
    private String device;
    private long   score;
    private int    kills;
    private int    deaths;
    private double kdRatio;
    private int    ping;
    private double scorePerMinute;
}
