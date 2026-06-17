# Game Ops System — Java Spring Boot Backend

## Tech Stack
- **Java 17** + **Spring Boot 3.2**
- **Maven** build
- In-memory store (prototype) → replace with PostgreSQL + Redis in production

## Run the project

```bash
# Prerequisites: Java 17+, Maven 3.8+

cd game-ops
mvn spring-boot:run
```

Server starts at **http://localhost:8080**
Sample data is seeded automatically on startup.

## Run unit tests

```bash
mvn test
```

---

## API Reference

### Submit match result
```
POST /api/v1/match/submit
Content-Type: application/json

{
  "playerId": "P013",
  "matchId":  "M007",
  "region":   "India",
  "device":   "Android",
  "ping":     55,
  "score":    3200,
  "kills":    18,
  "deaths":   4,
  "matchDurationSeconds": 420
}
```

### Global leaderboard
```
GET /api/v1/leaderboard
GET /api/v1/leaderboard?region=India
GET /api/v1/leaderboard?page=0&size=20
```

### Region leaderboards
```
GET /api/v1/leaderboard/regions
```

### Single player rank
```
GET /api/v1/players/P001/rank
```

### Flagged players
```
GET  /api/v1/flagged-players
POST /api/v1/flagged-players/P003/review   (admin: clear flag)
```

### Matchmaking groups
```
GET /api/v1/matchmaking/groups
GET /api/v1/matchmaking/group/P001
```

### Event stats
```
GET /api/v1/stats
```

### Season reset (admin)
```
POST /api/v1/leaderboard/reset
```

---

## Project Structure

```
src/main/java/com/gameops/
├── GameOpsApplication.java          ← Spring Boot entry point
├── config/
│   └── DataSeeder.java              ← Loads sample data on startup
├── controller/
│   └── GameOpsController.java       ← All REST endpoints
├── dto/
│   ├── ApiResponse.java             ← Generic response wrapper
│   └── SubmitMatchRequest.java      ← Match submission payload + validation
├── model/
│   ├── MatchEvent.java              ← Core domain entity
│   ├── LeaderboardEntry.java        ← Leaderboard row
│   └── MatchmakingGroup.java        ← Matchmaking lobby
└── service/
    ├── LeaderboardService.java      ← Ranking logic, in-memory store
    ├── MatchmakingService.java      ← Grouping by region/ping/skill
    └── SuspicionDetectionService.java ← 5 cheat detection rules

src/test/java/com/gameops/
└── SuspicionDetectionServiceTest.java  ← Unit tests (8 test cases)
```

## Leaderboard Ranking Rules
1. Higher **score** → better rank
2. Tie-break 1: fewer **deaths** → better rank
3. Tie-break 2: more **kills** → better rank
4. Suspicious players → excluded from leaderboard

## Cheat Detection Rules
| Rule | Condition | Threshold |
|------|-----------|-----------|
| R1 | Score per minute | > 2,000 pts/min |
| R2 | Kills per minute | > 10 kills/min |
| R3 | Zero deaths + many kills | deaths=0 AND kills >= 15 |
| R4 | High score in short match | score > 5,000 AND duration < 120s |
| R5 | Impossible K/D ratio | K/D > 12 |

## Matchmaking Algorithm
```
Region → Ping Bucket (LOW/MEDIUM/HIGH) → Skill Tier (BRONZE/SILVER/GOLD)
```
- Flagged players are isolated in separate groups (honeypot lobbies)
- Cross-region fallback when group has < 2 players (future enhancement)

## Production Scaling Notes
- Replace `ConcurrentHashMap` with **PostgreSQL** (match_events table)
- Replace leaderboard sort with **Redis ZSET** for O(log N) rank reads
- Wrap POST /match/submit with **Kafka** producer → async cheat detection consumer
- Add **Spring Security** (JWT) for admin endpoints
- Deploy with **Docker + Kubernetes** HPA for API pod autoscaling
