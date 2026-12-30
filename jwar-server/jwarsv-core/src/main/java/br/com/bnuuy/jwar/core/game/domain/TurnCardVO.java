package br.com.bnuuy.jwar.core.game.domain;

import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;

/**
 * What a player got at the end of a turn (Manual §9).
 *
 * @param round the round of that turn
 * @param outcome whether a card came and, if not, why
 * @param card the card drawn, null when none came
 */
public record TurnCardVO(int round, EOutcome outcome, EClassicCountryCard card) {

	public enum EOutcome {
		DRAWN,
		/** Nothing was conquered in the turn. */
		NO_CONQUEST,
		/** The hand already had the maximum of cards. */
		HAND_FULL
	}
}
