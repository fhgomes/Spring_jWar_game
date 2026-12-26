package br.com.bnuuy.jwar.server.dto;

import java.time.Instant;

/** One line of the match history, in PT-BR and ready to be shown. */
public record MatchLogEntry(long seq, Instant at, String text) {}
