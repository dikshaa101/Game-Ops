package com.gameops;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Game Ops System — Spring Boot Entry Point
 *
 * Endpoints:
 *   POST /api/v1/match/submit
 *   GET  /api/v1/leaderboard?region=India
 *   GET  /api/v1/leaderboard/regions
 *   GET  /api/v1/players/{id}/rank
 *   GET  /api/v1/flagged-players
 *   POST /api/v1/flagged-players/{id}/review
 *   GET  /api/v1/matchmaking/groups
 *   GET  /api/v1/matchmaking/group/{playerId}
 *   POST /api/v1/leaderboard/reset
 *   GET  /api/v1/stats
 */
@SpringBootApplication
public class GameOpsApplication {
    public static void main(String[] args) {
        SpringApplication.run(GameOpsApplication.class, args);
    }
}
