package br.com.bnuuy.jwar.server.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * What the last finished turn of the caller brought: a card, or why none came.
 *
 * @param outcome {@code DRAWN}, {@code NO_CONQUEST} or {@code HAND_FULL}
 * @param card absent when no card came
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TurnCardSnapshot(int round, String outcome, CardSnapshot card) {}
