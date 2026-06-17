package com.gameops.controller;

import com.gameops.dto.ApiResponse;
import com.gameops.dto.SubmitMatchRequest;
import com.gameops.model.LeaderboardEntry;
import com.gameops.model.MatchEvent;
import com.gameops.model.MatchmakingGroup;
import com.gameops.service.LeaderboardService;
import com.gameops.service.MatchmakingService;
import com.gameops.service.SuspicionDetectionService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Main REST Controller for the Game Ops System.
 *
 * Base path: /api/v1
 *
 * All responses are wrapped in ApiResponse<T> for consistent structure:
 *   { "success": true/false, "message": "...", "data": {...}, "timestamp": "..." }
 */
@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "*")   // Allow any origin for demo; restrict in production
public class GameOpsController {

    private final LeaderboardService        leaderboardService;
    private final SuspicionDetectionService suspicionService;
    private final MatchmakingService        matchmakingService;

    @Autowired
    public GameOpsController(LeaderboardService leaderboardService,
                              SuspicionDetectionService suspicionService,
                              MatchmakingService matchmakingService) {
        this.leaderboardService  = leaderboardService;
        this.suspicionService    = suspicionService;
        this.matchmakingService  = matchmakingService;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MATCH SUBMISSION
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * POST /api/v1/match/submit
     *
     * Accepts a match result, runs cheat detection, updates leaderboard.
     * Returns 202 Accepted (async pattern — in production, queued via Kafka).
     *
     * Body example:
     * {
     *   "playerId": "P013",
     *   "matchId":  "M007",
     *   "region":   "India",
     *   "device":   "Android",
     *   "ping":     55,
     *   "score":    3200,
     *   "kills":    18,
     *   "deaths":   4,
     *   "matchDurationSeconds": 420
     * }
     */
    @PostMapping("/match/submit")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitMatch(
            @Valid @RequestBody SubmitMatchRequest req) {

        // Build domain object
        MatchEvent event = MatchEvent.builder()
                .playerId(req.getPlayerId())
                .matchId(req.getMatchId())
                .region(req.getRegion())
                .device(req.getDevice())
                .ping(req.getPing())
                .score(req.getScore())
                .kills(req.getKills())
                .deaths(req.getDeaths())
                .matchDurationSeconds(req.getMatchDurationSeconds())
                .submittedAt(LocalDateTime.now())
                .build();

        // Run cheat detection
        suspicionService.evaluate(event);

        // Persist (in-memory; Redis + PostgreSQL in production)
        leaderboardService.addOrUpdate(event);

        // Build response payload
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("playerId",  event.getPlayerId());
        payload.put("matchId",   event.getMatchId());
        payload.put("flagged",   event.isSuspicious());
        payload.put("reasons",   event.getSuspicionReasons());

        String message = event.isSuspicious()
                ? "Match submitted — player flagged for review: " + event.getSuspicionReasons()
                : "Match submitted and leaderboard updated";

        return ResponseEntity.accepted()
                .body(ApiResponse.ok(message, payload));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // LEADERBOARD
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/v1/leaderboard?region=India&page=0&size=50
     *
     * Returns paginated global leaderboard (clean players only).
     * Optional ?region filter returns region-specific ranking.
     */
    @GetMapping("/leaderboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getLeaderboard(
            @RequestParam(required = false) String region,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "50") int size) {

        List<LeaderboardEntry> all = leaderboardService.getLeaderboard(region);

        // Simple pagination
        int total      = all.size();
        int fromIndex  = Math.min(page * size, total);
        int toIndex    = Math.min(fromIndex + size, total);
        List<LeaderboardEntry> paged = all.subList(fromIndex, toIndex);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("region",      region != null ? region : "Global");
        payload.put("totalPlayers",total);
        payload.put("page",        page);
        payload.put("pageSize",    size);
        payload.put("entries",     paged);

        return ResponseEntity.ok(ApiResponse.ok("Leaderboard fetched", payload));
    }

    /**
     * GET /api/v1/leaderboard/regions
     *
     * Returns one leaderboard per region.
     */
    @GetMapping("/leaderboard/regions")
    public ResponseEntity<ApiResponse<Map<String, List<LeaderboardEntry>>>> getRegionLeaderboards() {
        Map<String, List<LeaderboardEntry>> data = leaderboardService.getRegionLeaderboards();
        return ResponseEntity.ok(ApiResponse.ok("Region leaderboards fetched", data));
    }

    /**
     * GET /api/v1/players/{playerId}/rank
     *
     * Returns global rank and region rank for a single player.
     */
    @GetMapping("/players/{playerId}/rank")
    public ResponseEntity<ApiResponse<LeaderboardEntry>> getPlayerRank(@PathVariable String playerId) {
        Optional<LeaderboardEntry> entry = leaderboardService.getPlayerRank(playerId);

        if (entry.isEmpty()) {
            // Check if player exists but is flagged
            boolean flagged = leaderboardService.getFlaggedPlayers().stream()
                    .anyMatch(e -> e.getPlayerId().equals(playerId));
            String msg = flagged
                    ? "Player is currently flagged and excluded from the leaderboard"
                    : "Player not found";
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(msg));
        }

        return ResponseEntity.ok(ApiResponse.ok("Player rank fetched", entry.get()));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // FLAGGED PLAYERS
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/v1/flagged-players
     *
     * Returns all players currently flagged as suspicious.
     * In production: admin-only endpoint (JWT + role check).
     */
    @GetMapping("/flagged-players")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFlaggedPlayers() {
        List<MatchEvent> flagged = leaderboardService.getFlaggedPlayers();

        // Build a clean response list (avoid exposing full MatchEvent internals)
        List<Map<String, Object>> list = new ArrayList<>();
        for (MatchEvent e : flagged) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("playerId",        e.getPlayerId());
            row.put("matchId",         e.getMatchId());
            row.put("region",          e.getRegion());
            row.put("score",           e.getScore());
            row.put("kills",           e.getKills());
            row.put("deaths",          e.getDeaths());
            row.put("kdRatio",         Math.round(e.getKdRatio() * 100.0) / 100.0);
            row.put("matchDurationSec",e.getMatchDurationSeconds());
            row.put("scorePerMinute",  Math.round(e.getScorePerMinute() * 10.0) / 10.0);
            row.put("rulesTriggered",  e.getSuspicionReasons());
            row.put("submittedAt",     e.getSubmittedAt());
            list.add(row);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("totalFlagged", flagged.size());
        payload.put("players",      list);

        return ResponseEntity.ok(ApiResponse.ok("Flagged players fetched", payload));
    }

    /**
     * POST /api/v1/flagged-players/{playerId}/review
     *
     * Admin action: clears a player's suspicion flag after manual review.
     * Returns 404 if player not found.
     */
    @PostMapping("/flagged-players/{playerId}/review")
    public ResponseEntity<ApiResponse<Void>> reviewFlaggedPlayer(@PathVariable String playerId) {
        boolean cleared = leaderboardService.clearFlag(playerId);
        if (!cleared) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("Player not found: " + playerId));
        }
        return ResponseEntity.ok(ApiResponse.ok(
                "Flag cleared for player " + playerId + " — now visible on leaderboard", null));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MATCHMAKING
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/v1/matchmaking/groups
     *
     * Returns all computed matchmaking groups.
     */
    @GetMapping("/matchmaking/groups")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMatchmakingGroups() {
        List<MatchmakingGroup> groups = matchmakingService.buildGroups();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("totalGroups", groups.size());
        payload.put("groups",      groups);

        return ResponseEntity.ok(ApiResponse.ok("Matchmaking groups computed", payload));
    }

    /**
     * GET /api/v1/matchmaking/group/{playerId}
     *
     * Returns the specific matchmaking group a player belongs to.
     */
    @GetMapping("/matchmaking/group/{playerId}")
    public ResponseEntity<ApiResponse<MatchmakingGroup>> getGroupForPlayer(@PathVariable String playerId) {
        Optional<MatchmakingGroup> group = matchmakingService.getGroupForPlayer(playerId);

        if (group.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("No matchmaking group found for player: " + playerId));
        }

        return ResponseEntity.ok(ApiResponse.ok("Matchmaking group found", group.get()));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ADMIN / SEASON MANAGEMENT
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * POST /api/v1/leaderboard/reset
     *
     * Archives the current season's data and resets the leaderboard.
     * In production: this would archive to a seasons table, not just delete.
     */
    @PostMapping("/leaderboard/reset")
    public ResponseEntity<ApiResponse<Void>> resetLeaderboard() {
        leaderboardService.reset();
        return ResponseEntity.ok(ApiResponse.ok(
                "Leaderboard reset — season archived. Ready for new season.", null));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // STATS SUMMARY
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/v1/stats
     *
     * Event summary — total players, flagged count, region breakdown, group count.
     */
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats() {
        List<LeaderboardEntry> clean   = leaderboardService.getLeaderboard(null);
        List<MatchEvent>       flagged = leaderboardService.getFlaggedPlayers();
        List<MatchmakingGroup> groups  = matchmakingService.buildGroups();

        // Region player count breakdown
        Map<String, Long> byRegion = new LinkedHashMap<>();
        leaderboardService.getAllEvents().forEach(e ->
            byRegion.merge(e.getRegion(), 1L, Long::sum));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("totalPlayers",       leaderboardService.getTotalCount());
        payload.put("cleanPlayers",       clean.size());
        payload.put("flaggedPlayers",     flagged.size());
        payload.put("matchmakingGroups",  groups.size());
        payload.put("playersByRegion",    byRegion);

        return ResponseEntity.ok(ApiResponse.ok("Stats fetched", payload));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GLOBAL ERROR HANDLER
    // ─────────────────────────────────────────────────────────────────────────

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(
            org.springframework.web.bind.MethodArgumentNotValidException ex) {

        String message = ex.getBindingResult()
                .getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .findFirst()
                .orElse("Validation error");

        return ResponseEntity.badRequest().body(ApiResponse.error(message));
    }
}
