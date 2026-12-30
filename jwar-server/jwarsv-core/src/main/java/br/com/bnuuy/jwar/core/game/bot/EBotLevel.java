package br.com.bnuuy.jwar.core.game.bot;

import lombok.Getter;

/**
 * How well a bot plays. Every level reads only what a person at the table could: the
 * board, how many cards each player holds and its own objective card.
 *
 * <p>The levels differ in how much the objective steers them, how well they judge an attack
 * and how much of the rest of the board they take into account. None of them goes straight
 * for the objective from the first round: the pull of the objective grows with the rounds
 * and only becomes blunt when the objective is within reach, the way a person hides the
 * card until it is time to close the match.</p>
 */
@Getter
public enum EBotLevel {

	EASY(
		0.25,  // objectiveWeight: the card barely steers it
		12,    // rampRounds
		1,     // closingReach
		false, // judgesOdds: attacks whenever it has more armies, whatever the dice say
		0.0,   // minWinChance (unused without odds)
		0.0,   // restraint (unused without odds)
		0.08,  // costWeight
		0.60,  // jitter: often picks a worse target
		5, 0.5, // attacks per turn: base, per round
		1,     // maxMoves
		0.0,   // defenceShare: never reinforces a border
		0.3,   // boardSense
		false, // watchesLeader
		3),    // fronts: spreads the new armies
	MEDIUM(
		0.65,  // objectiveWeight: the card counts, but it is easily distracted
		8,     // rampRounds
		2,     // closingReach
		true,  // judgesOdds
		0.55,  // minWinChance: no fight it is more likely to lose, so never two armies against one
		1.5,   // restraint: with the card of the turn earned, it wants a reason to go on
		0.03,  // costWeight: barely counts the armies it spends
		0.40,  // jitter
		10, 1.0,
		2,     // maxMoves
		0.0,   // defenceShare: leaves its continents open
		0.6,   // boardSense
		false, // watchesLeader
		2),    // fronts: splits the new armies in two
	HARD(
		1.0,   // objectiveWeight: plays for the card
		6,     // rampRounds
		4,     // closingReach: sees the end of the match from further away
		true,
		0.55,  // minWinChance
		2.0,   // restraint
		0.06,  // costWeight
		0.10,
		15, 2.0,
		4,
		0.40,  // defenceShare: protects the continents it holds
		1.0,
		true,  // goes after whoever is about to win
		4);

	/** How much the objective weighs when choosing where to fight, at full strength. */
	private final double objectiveWeight;
	/** Rounds until the objective weighs in full; before that the bot looks like any expanding player. */
	private final int rampRounds;
	/** Conquests missing at which the bot drops the disguise and goes for the objective. */
	private final int closingReach;
	/** Whether it knows the real odds of the dice or just counts armies. */
	private final boolean judgesOdds;
	/** Smallest chance of conquering at which it starts or keeps up an attack. */
	private final double minWinChance;
	/**
	 * What an attack has to be worth once the card of the turn is earned. An ordinary
	 * territory is worth 1: from there on only a continent, the objective or a player to
	 * stop is reason enough to spend more armies.
	 */
	private final double restraint;
	/** How much each army it expects to lose counts against an attack. */
	private final double costWeight;
	/** Random spread on how much a target is worth, as a fraction of the worth. */
	private final double jitter;
	private final int baseAttacks;
	private final double attacksPerRound;
	private final int maxMoves;
	/** Share of the new armies that may go to the borders of continents it holds. */
	private final double defenceShare;
	/** How much it values finishing a continent, breaking someone else's, earning the card of the turn and eliminating a player. */
	private final double boardSense;
	/** Whether it turns on a player who is running away with the match. */
	private final boolean watchesLeader;
	/**
	 * In how many shares it hands out the new armies. A bot that judges odds puts each share
	 * where it adds the most; one that does not picks a front at random for each.
	 */
	private final int fronts;

	EBotLevel(double objectiveWeight, int rampRounds, int closingReach, boolean judgesOdds,
			  double minWinChance, double restraint, double costWeight, double jitter, int baseAttacks, double attacksPerRound,
			  int maxMoves, double defenceShare, double boardSense, boolean watchesLeader, int fronts) {
		this.objectiveWeight = objectiveWeight;
		this.rampRounds = rampRounds;
		this.closingReach = closingReach;
		this.judgesOdds = judgesOdds;
		this.minWinChance = minWinChance;
		this.restraint = restraint;
		this.costWeight = costWeight;
		this.jitter = jitter;
		this.baseAttacks = baseAttacks;
		this.attacksPerRound = attacksPerRound;
		this.maxMoves = maxMoves;
		this.defenceShare = defenceShare;
		this.boardSense = boardSense;
		this.watchesLeader = watchesLeader;
		this.fronts = fronts;
	}

	/** The level of a bot nobody chose a level for. */
	public static EBotLevel standard() {
		return MEDIUM;
	}
}
