package com.gameops.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * Request body for POST /api/v1/match/submit
 */
@Data
public class SubmitMatchRequest {

    @NotBlank(message = "playerId is required")
    private String playerId;

    @NotBlank(message = "matchId is required")
    private String matchId;

    @NotBlank(message = "region is required")
    private String region;

    @NotBlank(message = "device is required")
    private String device;

    @Min(value = 1,  message = "ping must be at least 1ms")
    @Max(value = 999, message = "ping must be below 999ms")
    private int ping;

    @Min(value = 0, message = "score cannot be negative")
    private long score;

    @Min(value = 0, message = "kills cannot be negative")
    private int kills;

    @Min(value = 0, message = "deaths cannot be negative")
    private int deaths;

    @Min(value = 1, message = "matchDurationSeconds must be at least 1")
    private int matchDurationSeconds;
}
