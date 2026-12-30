package br.com.bnuuy.jwar.server.dto;

import jakarta.validation.constraints.NotNull;

/** Armies that follow the first one into the country just conquered; 0 is a valid choice. */
public record OccupyRequest(
    @NotNull(message = "Informe quantos exércitos a mais vão para o território conquistado")
    Integer extra
) {}
