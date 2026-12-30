package br.com.bnuuy.jwar.server.dto;

import java.util.UUID;

public record ContinentSnapshot(
    int code,
    String key,
    String name,
    int reward,
    UUID ownerUserId,
    /** Bonus troops of this continent its owner still has to place; they only fit inside it. */
    int troopsPending
) {}
