package br.com.bnuuy.jwar.server.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

public record PlayerSnapshot(
    UUID userId,
    String displayName,
    String color,
    int seq,
    boolean bot,
    /** EASY, MEDIUM or HARD for a bot; left out for a person. */
    @JsonInclude(JsonInclude.Include.NON_NULL) String botLevel,
    int troopsAvailable,
    int cardCount,
    int territoryCount,
    boolean eliminated
) {}
