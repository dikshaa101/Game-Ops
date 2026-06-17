package com.gameops.service;

import com.gameops.model.MatchEvent;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based cheat / anomaly detection service.
 *
 * Each rule is independent. Multiple rules can fire for one player.
 * All triggered rule descriptions are stored on the MatchEvent.
 *
 * Thresholds are configurable constants — in production these would
 * live in application.properties or a config DB for hot-reload.
 */
@Service
public class SuspicionDetectionService {

    // ── Configurable thresholds ────────────────────────────────────────────────

    /** Max realistic score per minute (pts/min). Above this = suspicious. */
    private static final double MAX_SCORE_PER_MINUTE = 2000.0;

    /** Max realistic kills per minute. Above this = suspicious. */
    private static final double MAX_KILLS_PER_MINUTE = 10.0;

    /** Max realistic kill/death ratio. Above this = suspicious. */
    private static final double MAX_KD_RATIO = 12.0;

    /** A match shorter than this (seconds) with a very high score is suspicious. */
    private static final int MIN_REALISTIC_MATCH_DURATION_SEC = 120;

    /** Score threshold that triggers suspicion when combined with a very short match. */
    private static final long HIGH_SCORE_THRESHOLD = 5000L;

    /** Kills >= this value with zero deaths is a strong cheat signal. */
    private static final int ZERO_DEATH_KILL_THRESHOLD = 15;

    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Evaluate all rules against the given MatchEvent.
     * Sets event.suspicious and event.suspicionReasons in-place.
     *
     * @param event the match submission to evaluate
     */
    public void evaluate(MatchEvent event) {
        List<String> reasons = new ArrayList<>();

        checkScorePerMinute(event, reasons);
        checkKillsPerMinute(event, reasons);
        checkZeroDeathsWithHighKills(event, reasons);
        checkHighScoreShortMatch(event, reasons);
        checkKdRatio(event, reasons);

        event.setSuspicious(!reasons.isEmpty());
        event.setSuspicionReasons(String.join("; ", reasons));
    }

    // ── Individual rule checks ────────────────────────────────────────────────

    /** R1 — Score earned per minute exceeds realistic human cap. */
    private void checkScorePerMinute(MatchEvent e, List<String> reasons) {
        double spm = e.getScorePerMinute();
        if (spm > MAX_SCORE_PER_MINUTE) {
            reasons.add(String.format(
                "R1: Score/min=%.0f exceeds limit of %.0f", spm, MAX_SCORE_PER_MINUTE));
        }
    }

    /** R2 — Kills per minute exceeds realistic human cap. */
    private void checkKillsPerMinute(MatchEvent e, List<String> reasons) {
        double kpm = e.getKillsPerMinute();
        if (kpm > MAX_KILLS_PER_MINUTE) {
            reasons.add(String.format(
                "R2: Kills/min=%.1f exceeds limit of %.1f", kpm, MAX_KILLS_PER_MINUTE));
        }
    }

    /** R3 — Zero deaths combined with a very high kill count (invincibility exploit or aimbot). */
    private void checkZeroDeathsWithHighKills(MatchEvent e, List<String> reasons) {
        if (e.getDeaths() == 0 && e.getKills() >= ZERO_DEATH_KILL_THRESHOLD) {
            reasons.add(String.format(
                "R3: 0 deaths with %d kills (threshold %d)", e.getKills(), ZERO_DEATH_KILL_THRESHOLD));
        }
    }

    /** R4 — Very high score achieved in an impossibly short match window. */
    private void checkHighScoreShortMatch(MatchEvent e, List<String> reasons) {
        if (e.getMatchDurationSeconds() < MIN_REALISTIC_MATCH_DURATION_SEC
                && e.getScore() > HIGH_SCORE_THRESHOLD) {
            reasons.add(String.format(
                "R4: Score=%d in only %ds (min duration=%ds for scores >%d)",
                e.getScore(), e.getMatchDurationSeconds(),
                MIN_REALISTIC_MATCH_DURATION_SEC, HIGH_SCORE_THRESHOLD));
        }
    }

    /** R5 — K/D ratio beyond any realistic top-player performance. */
    private void checkKdRatio(MatchEvent e, List<String> reasons) {
        double kd = e.getKdRatio();
        if (kd > MAX_KD_RATIO) {
            reasons.add(String.format(
                "R5: K/D=%.2f exceeds limit of %.1f", kd, MAX_KD_RATIO));
        }
    }
}
