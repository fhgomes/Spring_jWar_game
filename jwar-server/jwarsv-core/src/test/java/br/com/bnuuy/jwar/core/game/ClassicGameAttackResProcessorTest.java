package br.com.bnuuy.jwar.core.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Regression guards for {@code ClassicGameAttackResProcessor} -- the stage that runs
 * after dice are resolved and applies the outcome to the game state (troop deltas,
 * conquests, card transfers, player elimination, continent ownership).
 */
@DisplayName("ClassicGameAttackResProcessor -- post-dice resolution")
class ClassicGameAttackResProcessorTest {

	private ClassicGamePlayer attacker;
	private ClassicGamePlayer defender;
	private ClassicGameContinent southAmerica;
	private Map<Integer, List<ClassicGameContinent>> continentOwners;
	private List<EClassicCountryCard> discardPile;
	private ClassicGameAttackResProcessor processor;

	@BeforeEach
	void setUp() {
		attacker = player("atk", 1, EGameColors.RED);
		defender = player("def", 2, EGameColors.BLUE);
		attacker.assignObjective(EObjectiveCard.CONQUER_OCEANIA_ASIA);
		defender.assignObjective(EObjectiveCard.CONQUER_OCEANIA_ASIA);
		southAmerica = new ClassicGameContinent(EClassicContinents.AMS);
		continentOwners = new HashMap<>();
		discardPile = new ArrayList<>();
		processor = new ClassicGameAttackResProcessor(continentOwners, discardPile);
	}

	@Nested
	@DisplayName("conquest")
	class Conquest {

		@Test
		@DisplayName("conquering takes one army in, whatever the dice: the rest is the choice of the attacker")
		void conquestTakesOneArmyIn() {
			ClassicGameCountry src = country(EClassicCountries.ARG, attacker, 6);
			ClassicGameCountry tgt = country(EClassicCountries.BRA, defender, 2);
			country(EClassicCountries.PER, defender, 1);

			AttackResultVO result = processor.process(
				roll(src, tgt, new int[] {6, 5, 4}, new int[] {3, 2}, 0, 2), src, tgt);

			assertTrue(result.isConquered());
			assertSame(attacker, tgt.getOwner());
			assertEquals(1, tgt.getTroopsCount());
			assertEquals(5, src.getTroopsCount());
		}

		@Test
		@DisplayName("a lost roll only removes troops")
		void lostRollOnlyRemovesTroops() {
			ClassicGameCountry src = country(EClassicCountries.ARG, attacker, 4);
			ClassicGameCountry tgt = country(EClassicCountries.BRA, defender, 2);

			AttackResultVO result = processor.process(
				roll(src, tgt, new int[] {3, 2, 1}, new int[] {6, 5}, 2, 0), src, tgt);

			assertFalse(result.isConquered());
			assertFalse(result.isPlayerDestroyed());
			assertSame(defender, tgt.getOwner());
			assertEquals(2, src.getTroopsCount());
			assertEquals(2, tgt.getTroopsCount());
		}

		@Test
		@DisplayName("the conquered territory counts for the new owner and no longer for the old one")
		void conqueredTerritoryChangesLists() {
			ClassicGameCountry src = country(EClassicCountries.ARG, attacker, 3);
			ClassicGameCountry tgt = country(EClassicCountries.BRA, defender, 1);
			country(EClassicCountries.PER, defender, 1);

			processor.process(roll(src, tgt, new int[] {6, 5}, new int[] {1}, 0, 1), src, tgt);

			assertEquals(2, attacker.getOwnedCountries().size());
			assertEquals(1, defender.getOwnedCountries().size());
		}
	}

	@Nested
	@DisplayName("player elimination")
	class PlayerElimination {

		@Test
		@DisplayName("taking the defender's last territory eliminates the defender, not the attacker")
		void eliminationIsEvaluatedAgainstTheDefender() {
			ClassicGameCountry src = country(EClassicCountries.ARG, attacker, 3);
			ClassicGameCountry tgt = country(EClassicCountries.BRA, defender, 1);

			AttackResultVO result = processor.process(
				roll(src, tgt, new int[] {6, 5}, new int[] {1}, 0, 1), src, tgt);

			assertTrue(result.isConquered());
			assertTrue(result.isPlayerDestroyed());
			assertTrue(defender.getOwnedCountries().isEmpty());
			assertSame(attacker, defender.getEliminatedBy());
			assertNull(attacker.getEliminatedBy());
		}

		@Test
		@DisplayName("attacker inherits the eliminated player's hand")
		void cardsTransferOnElimination() {
			ClassicGameCountry src = country(EClassicCountries.ARG, attacker, 3);
			ClassicGameCountry tgt = country(EClassicCountries.BRA, defender, 1);
			defender.addCard(EClassicCountryCard.MEX);
			defender.addCard(EClassicCountryCard.CAL);

			processor.process(roll(src, tgt, new int[] {6, 5}, new int[] {1}, 0, 1), src, tgt);

			assertEquals(List.of(EClassicCountryCard.MEX, EClassicCountryCard.CAL), attacker.getCards());
			assertTrue(defender.getCards().isEmpty());
		}

		@Test
		@DisplayName("a hand that would pass five cards stops there, and the rest is put aside")
		void inheritedHandStopsAtFive() {
			ClassicGameCountry src = country(EClassicCountries.ARG, attacker, 3);
			ClassicGameCountry tgt = country(EClassicCountries.BRA, defender, 1);
			List.of(EClassicCountryCard.PER, EClassicCountryCard.VEN, EClassicCountryCard.ALA)
				.forEach(attacker::addCard);
			List.of(EClassicCountryCard.MEX, EClassicCountryCard.CAL, EClassicCountryCard.JOKER_1)
				.forEach(defender::addCard);

			processor.process(roll(src, tgt, new int[] {6, 5}, new int[] {1}, 0, 1), src, tgt);

			assertEquals(5, attacker.getCardCount());
			assertTrue(defender.getCards().isEmpty());
			assertEquals(1, discardPile.size());
			assertFalse(attacker.getCards().contains(discardPile.get(0)));
		}

		@Test
		@DisplayName("no elimination while the defender still owns a territory")
		void defenderWithTerritoriesLeftIsNotEliminated() {
			ClassicGameCountry src = country(EClassicCountries.ARG, attacker, 3);
			ClassicGameCountry tgt = country(EClassicCountries.BRA, defender, 1);
			country(EClassicCountries.PER, defender, 1);
			defender.addCard(EClassicCountryCard.MEX);

			AttackResultVO result = processor.process(
				roll(src, tgt, new int[] {6, 5}, new int[] {1}, 0, 1), src, tgt);

			assertTrue(result.isConquered());
			assertFalse(result.isPlayerDestroyed());
			assertEquals(1, defender.getCardCount());
			assertTrue(attacker.getCards().isEmpty());
		}
	}

	@Nested
	@DisplayName("continents")
	class Continents {

		@Test
		@DisplayName("a continent that changes hands loses its unspent bonus pool")
		void unspentPoolIsClearedWhenContinentChangesOwner() {
			ClassicGameCountry src = country(EClassicCountries.MEX, attacker, 3);
			ClassicGameCountry tgt = country(EClassicCountries.VEN, defender, 1);
			country(EClassicCountries.BRA, defender, 1);
			country(EClassicCountries.ARG, defender, 1);
			country(EClassicCountries.PER, defender, 1);
			southAmerica.checkAndUpdateOwnership();
			southAmerica.addRoundTroops();
			assertEquals(2, southAmerica.getGamePlayerOwner());
			assertEquals(2, southAmerica.getAvailableTroopsCount());

			processor.process(roll(src, tgt, new int[] {6, 5}, new int[] {1}, 0, 1), src, tgt);

			assertEquals(0, southAmerica.getGamePlayerOwner());
			assertEquals(0, southAmerica.getAvailableTroopsCount());
		}

		@Test
		@DisplayName("conquering the last territory of a continent makes the attacker its owner")
		void conqueringWholeContinentUpdatesOwnership() {
			ClassicGameCountry src = country(EClassicCountries.BRA, attacker, 3);
			country(EClassicCountries.ARG, attacker, 1);
			country(EClassicCountries.PER, attacker, 1);
			ClassicGameCountry tgt = country(EClassicCountries.VEN, defender, 1);
			country(EClassicCountries.MEX, defender, 1);

			processor.process(roll(src, tgt, new int[] {6, 5}, new int[] {1}, 0, 1), src, tgt);

			assertEquals(1, southAmerica.getGamePlayerOwner());
			assertEquals(List.of(southAmerica), continentOwners.get(1));
		}
	}

	private AttackResultVO roll(ClassicGameCountry src, ClassicGameCountry tgt, int[] attackDice, int[] defenseDice,
								int srcLoss, int tgtLoss) {
		return AttackResultVO.builder()
			.srcCountry(src.getCountry().getCode())
			.targetCountry(tgt.getCountry().getCode())
			.attackers(attackDice)
			.defense(defenseDice)
			.srcCountryLoss(srcLoss)
			.targetCountryLoss(tgtLoss)
			.build();
	}

	private ClassicGameCountry country(EClassicCountries countryEnum, ClassicGamePlayer owner, int troops) {
		ClassicGameContinent continent = countryEnum.getContinent() == EClassicContinents.AMS
			? southAmerica : new ClassicGameContinent(countryEnum.getContinent());
		ClassicGameCountry country = new ClassicGameCountry(countryEnum, continent, owner, owner.getColor());
		owner.earnCountry(country);
		continent.addCountry(country);
		country.addTroops(troops - 1);
		return country;
	}

	private ClassicGamePlayer player(String id, int seq, EGameColors color) {
		ClassicGamePlayer p = new ClassicGamePlayer(id, id);
		p.setPlaySeq(seq);
		p.setColor(color);
		return p;
	}
}
