package com.gameops.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A matchmaking lobby group.
 * Players are grouped by: Region → Ping Bucket → Skill Tier.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MatchmakingGroup {

    private String       groupId;
    private String       region;
    private PingBucket   pingBucket;   // LOW, MEDIUM, HIGH
    private SkillTier    skillTier;    // BRONZE, SILVER, GOLD
    private List<String> playerIds;
    private double       averagePing;
    private double       averageScore;
    private int          playerCount;
    private boolean      containsFlaggedPlayers;

    public enum PingBucket {
        LOW,      // 0–70 ms
        MEDIUM,   // 71–110 ms
        HIGH      // > 110 ms
    }

    public enum SkillTier {
        BRONZE,   // score <= 2000
        SILVER,   // 2001–3500
        GOLD      // > 3500
    }
}
