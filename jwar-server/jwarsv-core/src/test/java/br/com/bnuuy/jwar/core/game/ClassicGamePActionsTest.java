package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ADD;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;
import static br.com.bnuuy.jwar.core.game.GameFixtures.playTurns;
import static br.com.bnuuy.jwar.core.game.GameFixtures.startedGame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ClassicGamePActions -- what a player may do in each moment of the turn")
class ClassicGamePActionsTest {

	@Test
	@DisplayName("in the first round a player only places armies: no attack, and ending ADD passes the turn")
	void firstRoundIsOnlyPlacement() {
		ClassicGame game = startedGame(3);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int seq = game.getCurrentPlayer();
		ClassicGameCountry[] front = frontOf(game, seq);

		assertThrows(GameRulesException.class, () -> actions.attack(seq,
			front[0].getCountry().getCode(), front[1].getCountry().getCode()));

		placeEverything(game, actions, seq, front[0]);
		actions.endCurrentTurnAddPhase(seq);

		assertNotEquals(seq, game.getCurrentPlayer());
		assertEquals(TURN_PHASE_ADD, game.getTurnPhase());
		assertEquals(1, game.getRound());
	}

	@Test
	@DisplayName("the round counter advances when the turn comes back to the first player")
	void roundAdvancesAfterEveryPlayerHasPlayed() {
		ClassicGame game = startedGame(3);

		playTurns(game, 3);

		assertEquals(2, game.getRound());
		assertEquals(1, game.getCurrentPlayer());
	}

	@Test
	@DisplayName("ADD cannot be closed while there are armies to place")
	void addPhaseNeedsEveryArmyPlaced() {
		ClassicGame game = startedGame(3);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int seq = game.getCurrentPlayer();

		assertTrue(game.getTroopsToDeploy(seq) > 0);
		assertThrows(GameRulesException.class, () -> actions.endCurrentTurnAddPhase(seq));
		assertEquals(seq, game.getCurrentPlayer());
	}

	@Test
	@DisplayName("ADD cannot be closed with 5 cards in hand: the exchange is mandatory")
	void addPhaseNeedsTheMandatoryExchange() {
		ClassicGame game = startedGame(3);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);
		placeEverything(game, actions, seq, player.getOwnedCountries().get(0));
		for (EClassicCountryCard card : List.of(EClassicCountryCard.BRA, EClassicCountryCard.VEN,
			EClassicCountryCard.NVA, EClassicCountryCard.ARG, EClassicCountryCard.PER)) {
			player.addCard(card);
		}

		assertTrue(game.mustExchangeCards(seq));
		assertThrows(GameRulesException.class, () -> actions.endCurrentTurnAddPhase(seq));

		// BRA, VEN and NVA are three triangles.
		int troops = actions.exchangeCards(seq, List.of(EClassicCountries.BRA.getCode(),
			EClassicCountries.VEN.getCode(), EClassicCountries.NVA.getCode()));

		assertEquals(4, troops, "the first exchange of a match is worth 4 armies");
		assertEquals(2, player.getCardCount());
		assertEquals(4, game.getTroopsToDeploy(seq));
	}

	@Test
	@DisplayName("an exchange takes exactly three cards")
	void exchangeTakesThreeCards() {
		ClassicGame game = startedGame(3);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);
		for (EClassicCountryCard card : List.of(EClassicCountryCard.BRA, EClassicCountryCard.VEN,
			EClassicCountryCard.NVA, EClassicCountryCard.MAC)) {
			player.addCard(card);
		}

		assertThrows(GameRulesException.class, () -> actions.exchangeCards(seq, List.of(
			EClassicCountries.BRA.getCode(), EClassicCountries.VEN.getCode(),
			EClassicCountries.NVA.getCode(), EClassicCountries.MAC.getCode())));
		assertThrows(GameRulesException.class, () -> actions.exchangeCards(seq, List.of(
			EClassicCountries.BRA.getCode(), EClassicCountries.VEN.getCode())));
		assertEquals(4, player.getCardCount());
	}

	@Test
	@DisplayName("an attack returns the dice that were rolled and the losses they caused")
	void attackReturnsTheDice() {
		ClassicGame game = startedGame(3);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		playTurns(game, 3);
		int seq = game.getCurrentPlayer();
		ClassicGameCountry[] front = frontOf(game, seq);
		ClassicGameCountry source = front[0];
		ClassicGameCountry target = front[1];
		placeEverything(game, actions, seq, source);
		actions.endCurrentTurnAddPhase(seq);
		assertEquals(TURN_PHASE_ATTACK, game.getTurnPhase());
		int sourceBefore = source.getTroopsCount();
		int targetBefore = target.getTroopsCount();

		AttackResultVO result = actions.attack(seq, source.getCountry().getCode(), target.getCountry().getCode());

		assertEquals(Math.min(3, sourceBefore - 1), result.getAttackers().length);
		assertEquals(Math.min(3, targetBefore), result.getDefense().length);
		for (int die : result.getAttackers()) {
			assertTrue(die >= 1 && die <= 6);
		}
		for (int die : result.getDefense()) {
			assertTrue(die >= 1 && die <= 6);
		}
		assertEquals(Math.min(result.getAttackers().length, result.getDefense().length),
			result.getSrcCountryLoss() + result.getTargetCountryLoss());
		assertEquals(result.isConquered(), target.getOwnerCode() == seq);
		if (!result.isConquered()) {
			assertEquals(sourceBefore - result.getSrcCountryLoss(), source.getTroopsCount());
			assertEquals(targetBefore - result.getTargetCountryLoss(), target.getTroopsCount());
		}
	}

	@Test
	@DisplayName("armies placed inside an own continent spend that continent's bonus first")
	void placementSpendsTheContinentBonusFirst() {
		ClassicGame game = startedGame(3);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);
		// Oceania whole in the player's hands, with its bonus of 2 waiting to be placed.
		ClassicGameContinent oceania = game.getContinent(EClassicCountries.AUS.getContinent().getCode());
		for (ClassicGameCountry country : oceania.getCountries()) {
			if (country.getOwner() != player) {
				country.changeOwner(player, player.getColor());
			}
		}
		oceania.checkAndUpdateOwnership();
		oceania.deduceTroops(oceania.getAvailableTroopsCount());
		oceania.addRoundTroops();
		int free = player.getAvailableTroops();
		ClassicGameCountry australia = game.getCountry(EClassicCountries.AUS.getCode());
		int troopsBefore = australia.getTroopsCount();

		actions.placeTroops(seq, 3, EClassicCountries.AUS.getCode());

		assertEquals(0, oceania.getAvailableTroopsCount());
		assertEquals(free - 1, player.getAvailableTroops());
		assertEquals(troopsBefore + 3, australia.getTroopsCount());
	}

	/** An own territory and a neighbour of it held by somebody else: {own, enemy}. */
	private ClassicGameCountry[] frontOf(ClassicGame game, int seq) {
		for (ClassicGameCountry own : game.getPlayer(seq).getOwnedCountries()) {
			for (EClassicCountries border : CountriesBordersUtil.getBorders(own.getCountry())) {
				ClassicGameCountry neighbor = game.getCountry(border.getCode());
				if (neighbor.getOwnerCode() != seq) {
					return new ClassicGameCountry[] {own, neighbor};
				}
			}
		}
		throw new AssertionError("player " + seq + " has no border with an enemy");
	}

	/** The bonus of each own continent goes inside it; every other army goes on {@code preferred}. */
	private void placeEverything(ClassicGame game, ClassicGamePActions actions, int seq, ClassicGameCountry preferred) {
		for (ClassicGameContinent continent : game.getContinents()) {
			if (continent.getGamePlayerOwner() == seq && continent.getAvailableTroopsCount() > 0) {
				actions.placeTroops(seq, continent.getAvailableTroopsCount(),
					continent.getCountries().get(0).getCountry().getCode());
			}
		}
		int free = game.getPlayer(seq).getAvailableTroops();
		if (free > 0) {
			actions.placeTroops(seq, free, preferred.getCountry().getCode());
		}
	}
}
