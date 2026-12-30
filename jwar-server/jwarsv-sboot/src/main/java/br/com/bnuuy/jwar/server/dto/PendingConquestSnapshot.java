package br.com.bnuuy.jwar.server.dto;

/** A country just conquered whose attacker still has to choose how many more armies go in (0 to maxExtra). */
public record PendingConquestSnapshot(int srcCountryCode, int tgtCountryCode, int maxExtra) {}
