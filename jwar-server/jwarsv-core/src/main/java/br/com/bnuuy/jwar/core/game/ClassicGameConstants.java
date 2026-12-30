package br.com.bnuuy.jwar.core.game;

public class ClassicGameConstants {
	public static final int TURN_PHASE_ADD = 1;
	public static final int TURN_PHASE_ATTACK = 2;
	public static final int TURN_PHASE_MOVE = 3;

	// Maximum number of cards a player can hold
	public static final int MAX_CARDS = 5;

	// Card exchange constants
	public static final int INITIAL_EXCHANGE_TROOPS = 4;
	// TABELA II: 4, 6, 8, 10, 12, then 15, 20, 25 and so on
	public static final int EXCHANGE_INCREMENT_UNTIL_THRESHOLD = 2;
	public static final int EXCHANGE_INCREMENT_THRESHOLD = 12;
	public static final int EXCHANGE_TROOPS_PAST_THRESHOLD = 15;
	public static final int EXCHANGE_INCREMENT_AFTER_THRESHOLD = 5;
	public static final int COUNTRY_BONUS_TROOPS = 2;

	/**
	 * House rule: nobody wins by objective before this round, so that everybody gets to play.
	 * Being the last one standing still wins at any time.
	 */
	public static final int FIRST_VICTORY_ROUND = 4;

	private ClassicGameConstants() {}

}
