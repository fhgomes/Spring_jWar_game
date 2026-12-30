package br.com.bnuuy.jwar.core.game.domain;

/**
 * A territory just conquered whose attacker still has to say how many more armies go in
 * (Manual §7). One army is already there; up to {@code maxExtra} others may follow it, so
 * that no more armies enter than took part in the last attack.
 */
public record PendingConquestVO(int srcCountry, int tgtCountry, int maxExtra) {
}
