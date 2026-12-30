package br.com.bnuuy.jwar.server.dto;

import jakarta.validation.constraints.NotNull;

/** The server always rolls the maximum number of dice allowed, so there is nothing else to choose. */
public record AttackRequest(
    @NotNull(message = "País de origem é obrigatório")
    Integer srcCountryCode,
    @NotNull(message = "País de destino é obrigatório")
    Integer tgtCountryCode
) {}
