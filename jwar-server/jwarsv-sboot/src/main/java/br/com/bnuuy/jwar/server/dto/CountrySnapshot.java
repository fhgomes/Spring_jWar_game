package br.com.bnuuy.jwar.server.dto;

import java.util.List;
import java.util.UUID;

public record CountrySnapshot(
    int code,
    String key,
    String name,
    int continentCode,
    UUID ownerUserId,
    int troops,
    List<Integer> neighbors
) {}
