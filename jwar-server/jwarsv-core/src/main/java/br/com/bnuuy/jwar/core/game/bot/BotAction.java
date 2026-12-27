package br.com.bnuuy.jwar.core.game.bot;

import java.util.List;

/**
 * One command a bot wants to issue. It carries the same arguments a human command does,
 * so whoever drives the bot applies it through the regular player actions.
 */
public record BotAction(Type type, int srcCountry, int tgtCountry, int qty, List<Integer> cardCodes) {

	public enum Type { EXCHANGE_CARDS, PLACE_TROOPS, ATTACK, OCCUPY_CONQUEST, MOVE_TROOPS, END_PHASE }

	static BotAction exchangeCards(List<Integer> cardCodes) {
		return new BotAction(Type.EXCHANGE_CARDS, 0, 0, 0, cardCodes);
	}

	static BotAction placeTroops(int country, int qty) {
		return new BotAction(Type.PLACE_TROOPS, 0, country, qty, List.of());
	}

	static BotAction attack(int srcCountry, int tgtCountry) {
		return new BotAction(Type.ATTACK, srcCountry, tgtCountry, 0, List.of());
	}

	static BotAction occupyConquest(int extraTroops) {
		return new BotAction(Type.OCCUPY_CONQUEST, 0, 0, extraTroops, List.of());
	}

	static BotAction moveTroops(int srcCountry, int tgtCountry, int qty) {
		return new BotAction(Type.MOVE_TROOPS, srcCountry, tgtCountry, qty, List.of());
	}

	static BotAction endPhase() {
		return new BotAction(Type.END_PHASE, 0, 0, 0, List.of());
	}
}
