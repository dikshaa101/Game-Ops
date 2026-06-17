package com.gameops.config;

import com.gameops.model.MatchEvent;
import com.gameops.service.LeaderboardService;
import com.gameops.service.SuspicionDetectionService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

/**
 * Loads sample match data on startup so the API works immediately without
 * needing to POST data first.
 *
 * In production, remove this class — data comes from real match submissions.
 */
@Configuration
public class DataSeeder {

    @Bean
    CommandLineRunner seedData(LeaderboardService leaderboardService,
                               SuspicionDetectionService suspicionService) {
        return args -> {
            Object[][] rows = {
                // playerId, matchId, region,   device,    ping, score,  kills, deaths, duration
                {"P001", "M001", "India",  "Android",  55,  3200L,  18,  4, 420},
                {"P002", "M001", "India",  "Android",  70,  2800L,  14,  5, 430},
                {"P003", "M002", "SEA",    "iOS",      90,  99000L,250,  0,  60},   // cheat
                {"P004", "M002", "India",  "PC",       40,  3500L,  20,  6, 460},
                {"P005", "M003", "Europe", "Android", 130,  1200L,   6,  8, 390},
                {"P006", "M003", "Europe", "PC",       25,  4100L,  22,  3, 450},
                {"P007", "M004", "SEA",    "Console",  80,  2500L,  12,  7, 400},
                {"P008", "M004", "India",  "Android",  65,  3100L,  17,  5, 415},
                {"P009", "M005", "India",  "PC",       30,  4800L,  25,  2, 480},
                {"P010", "M005", "SEA",    "Android",  95,  1800L,   9,  9, 360},
                {"P011", "M006", "Europe", "iOS",     110,  88000L,200,  0,  90},   // cheat
                {"P012", "M006", "India",  "Android",  60,  2600L,  13,  6, 405},
            };

            for (Object[] row : rows) {
                MatchEvent event = MatchEvent.builder()
                        .playerId((String)  row[0])
                        .matchId ((String)  row[1])
                        .region  ((String)  row[2])
                        .device  ((String)  row[3])
                        .ping    ((int)     row[4])
                        .score   ((long)    row[5])
                        .kills   ((int)     row[6])
                        .deaths  ((int)     row[7])
                        .matchDurationSeconds((int) row[8])
                        .submittedAt(LocalDateTime.now())
                        .build();

                suspicionService.evaluate(event);
                leaderboardService.addOrUpdate(event);
            }

            System.out.println("=================================================");
            System.out.println(" Game Ops API running — sample data loaded");
            System.out.println(" http://localhost:8080/api/v1/leaderboard");
            System.out.println(" http://localhost:8080/api/v1/flagged-players");
            System.out.println(" http://localhost:8080/api/v1/matchmaking/groups");
            System.out.println(" http://localhost:8080/api/v1/stats");
            System.out.println("=================================================");
        };
    }
}
