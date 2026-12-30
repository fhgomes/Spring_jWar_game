package br.com.bnuuy.jwar.server.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

public record RoomMemberDto(
    UUID userId,
    String displayName,
    String color,
    boolean isHost,
    boolean bot,
    /** EASY, MEDIUM or HARD for a bot; left out for a person. */
    @JsonInclude(JsonInclude.Include.NON_NULL) String botLevel,
    Instant joinedAt
) {}
