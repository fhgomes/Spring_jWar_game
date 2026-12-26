package br.com.bnuuy.jwar.server.dto;

import java.util.UUID;

public record ContinentSnapshot(
    int code,
    String key,
    String name,
    int reward,
    UUID ownerUserId
) {}
