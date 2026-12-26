package br.com.bnuuy.jwar.core.game.bot;

import java.util.Arrays;

/**
 * The odds of an attack carried on until the territory falls or the attacker runs out of
 * armies to attack with, by the rules of the dice: up to three dice a side, compared from
 * the highest down, a tie going to the defender.
 */
final class AttackOdds {

	/** Biggest stack with exact figures; bigger fights are scaled down keeping their proportion. */
	static final int EXACT_UP_TO = 40;

	private static final int MAX_DICE = 3;
	private static final int DIE_FACES = 6;

	/** [attack dice][defence dice][armies the defender loses] -> probability, for one roll. */
	private static final double[][][] ROLL = rollTable();
	/** [armies in the attacking territory][defenders] */
	private static final double[][] WIN = new double[EXACT_UP_TO + 1][EXACT_UP_TO + 1];
	private static final double[][] LOSSES = new double[EXACT_UP_TO + 1][EXACT_UP_TO + 1];

	static {
		for (int attackers = 0; attackers <= EXACT_UP_TO; attackers++) {
			for (int defenders = 0; defenders <= EXACT_UP_TO; defenders++) {
				fill(attackers, defenders);
			}
		}
	}

	private AttackOdds() {
	}

	/**
	 * Chance of conquering a territory with {@code defenders} armies attacking from one with
	 * {@code attackers} armies, the occupation army that never attacks included.
	 */
	static double winChance(int attackers, int defenders) {
		if (defenders <= 0) {
			return 1.0;
		}
		if (attackers <= 1) {
			return 0.0;
		}
		double scale = scale(attackers, defenders);
		return WIN[scaled(attackers, scale, 2)][scaled(defenders, scale, 1)];
	}

	/** Armies the attacker expects to lose in that same attack. */
	static double expectedLosses(int attackers, int defenders) {
		if (defenders <= 0 || attackers <= 1) {
			return 0.0;
		}
		double scale = scale(attackers, defenders);
		return LOSSES[scaled(attackers, scale, 2)][scaled(defenders, scale, 1)] / scale;
	}

	private static double scale(int attackers, int defenders) {
		int biggest = Math.max(attackers, defenders);
		return biggest <= EXACT_UP_TO ? 1.0 : EXACT_UP_TO / (double) biggest;
	}

	private static int scaled(int armies, double scale, int atLeast) {
		return Math.max(atLeast, (int) Math.round(armies * scale));
	}

	private static void fill(int attackers, int defenders) {
		if (defenders == 0) {
			WIN[attackers][defenders] = 1.0;
			return;
		}
		if (attackers <= 1) {
			return;
		}
		int attackDice = Math.min(MAX_DICE, attackers - 1);
		int defenceDice = Math.min(MAX_DICE, defenders);
		int compared = Math.min(attackDice, defenceDice);
		double win = 0;
		double losses = 0;
		for (int defenderLoses = 0; defenderLoses <= compared; defenderLoses++) {
			double probability = ROLL[attackDice][defenceDice][defenderLoses];
			int attackerLoses = compared - defenderLoses;
			win += probability * WIN[attackers - attackerLoses][defenders - defenderLoses];
			losses += probability * (attackerLoses + LOSSES[attackers - attackerLoses][defenders - defenderLoses]);
		}
		WIN[attackers][defenders] = win;
		LOSSES[attackers][defenders] = losses;
	}

	private static double[][][] rollTable() {
		double[][][] table = new double[MAX_DICE + 1][MAX_DICE + 1][MAX_DICE + 1];
		for (int attackDice = 1; attackDice <= MAX_DICE; attackDice++) {
			for (int defenceDice = 1; defenceDice <= MAX_DICE; defenceDice++) {
				int[] dice = new int[attackDice + defenceDice];
				long rolls = Math.round(Math.pow(DIE_FACES, dice.length));
				for (long roll = 0; roll < rolls; roll++) {
					long rest = roll;
					for (int die = 0; die < dice.length; die++) {
						dice[die] = (int) (rest % DIE_FACES) + 1;
						rest /= DIE_FACES;
					}
					table[attackDice][defenceDice][defenderLosses(dice, attackDice)] += 1.0 / rolls;
				}
			}
		}
		return table;
	}

	private static int defenderLosses(int[] dice, int attackDice) {
		int[] attack = sortedDescending(dice, 0, attackDice);
		int[] defence = sortedDescending(dice, attackDice, dice.length);
		int losses = 0;
		for (int pair = 0; pair < Math.min(attack.length, defence.length); pair++) {
			if (attack[pair] > defence[pair]) {
				losses++;
			}
		}
		return losses;
	}

	private static int[] sortedDescending(int[] dice, int from, int to) {
		int[] sorted = Arrays.copyOfRange(dice, from, to);
		Arrays.sort(sorted);
		for (int i = 0; i < sorted.length / 2; i++) {
			int swap = sorted[i];
			sorted[i] = sorted[sorted.length - 1 - i];
			sorted[sorted.length - 1 - i] = swap;
		}
		return sorted;
	}
}
