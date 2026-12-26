package br.com.bnuuy.jwar.server.dto;

import java.util.UUID;

public record PlayerSnapshot(
    UUID userId,
    String displayName,
    String color,
    int seq,
    boolean bot,
    int troopsAvailable,
    int cardCount,
    int territoryCount,
    boolean eliminated
) {}
