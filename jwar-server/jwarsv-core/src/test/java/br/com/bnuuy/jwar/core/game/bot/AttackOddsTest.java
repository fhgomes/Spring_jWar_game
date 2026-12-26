package br.com.bnuuy.jwar.core.game.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AttackOdds -- chance of conquering by the rules of the dice")
class AttackOddsTest {

	private static final double DELTA = 1e-3;

	@Test
	@DisplayName("one die against one: the attacker needs the higher die, a tie is the defender's")
	void oneAgainstOne() {
		assertEquals(15.0 / 36.0, AttackOdds.winChance(2, 1), DELTA);
	}

	@Test
	@DisplayName("three attacking armies against one defender: three dice, then two, then one")
	void threeDiceAgainstOne() {
		double threeDice = 1 - 441.0 / 1296.0;
		double twoDice = 1 - 91.0 / 216.0;
		double oneDie = 15.0 / 36.0;
		double expected = threeDice + (1 - threeDice) * (twoDice + (1 - twoDice) * oneDie);
		assertEquals(expected, AttackOdds.winChance(4, 1), DELTA);
	}

	@Test
	@DisplayName("the occupation army never attacks, and an empty territory is already taken")
	void edges() {
		assertEquals(0.0, AttackOdds.winChance(1, 5), DELTA);
		assertEquals(1.0, AttackOdds.winChance(5, 0), DELTA);
		assertEquals(0.0, AttackOdds.expectedLosses(1, 5), DELTA);
	}

	@Test
	@DisplayName("more attackers never hurt, more defenders never help")
	void monotonic() {
		for (int attackers = 2; attackers < 30; attackers++) {
			for (int defenders = 1; defenders < 30; defenders++) {
				assertTrue(AttackOdds.winChance(attackers + 1, defenders) >= AttackOdds.winChance(attackers, defenders));
				assertTrue(AttackOdds.winChance(attackers, defenders + 1) <= AttackOdds.winChance(attackers, defenders));
			}
		}
	}

	@Test
	@DisplayName("with the same armies on both sides the defender is ahead")
	void defenderIsFavoured() {
		assertTrue(AttackOdds.winChance(11, 10) < 0.5);
		assertTrue(AttackOdds.expectedLosses(11, 10) > 0);
	}

	@Test
	@DisplayName("stacks beyond the exact table are judged by their proportion")
	void hugeStacks() {
		assertTrue(AttackOdds.winChance(300, 20) > 0.99);
		assertTrue(AttackOdds.winChance(20, 300) < 0.01);
		assertEquals(2 * AttackOdds.expectedLosses(40, 20), AttackOdds.expectedLosses(80, 40), DELTA);
	}
}
