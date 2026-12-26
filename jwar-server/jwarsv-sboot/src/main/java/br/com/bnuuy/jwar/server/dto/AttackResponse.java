package br.com.bnuuy.jwar.server.dto;

public record AttackResponse(AttackResultDto result, GameStateSnapshot state) {}
