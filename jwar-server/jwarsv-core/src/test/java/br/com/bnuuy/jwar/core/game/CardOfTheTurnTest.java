package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;
import static br.com.bnuuy.jwar.core.game.GameFixtures.playTurns;
import static br.com.bnuuy.jwar.core.game.GameFixtures.startedGame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.domain.TurnCardVO.EOutcome;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import br.com.bnuuy.jwar.core.game.utils.CardExchangeState;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("The card of the turn, the deck and the prize table (Manual §9 and §10)")
class CardOfTheTurnTest {

	private ClassicGame game;
	private ClassicGamePActions actions;
	private int seq;
	private ClassicGamePlayer player;

	@BeforeEach
	void attackPhaseOfTheSecondRound() {
		game = startedGame(3);
		playTurns(game, 3);
		actions = new ClassicGamePActions(game);
		seq = game.getCurrentPlayer();
		player = game.getPlayer(seq);
		player.assignObjective(EObjectiveCard.CONQUER_24_TERRITORIES);
		game.setTurnPhase(TURN_PHASE_ATTACK);
	}

	@Test
	@DisplayName("two conquests in the turn: one card, when the turn is over, and the player is told which")
	void oneCardHoweverManyConquests() {
		conquerSomething();
		conquerSomething();
		assertTrue(game.isCardEarned(seq));
		assertEquals(0, player.getCardCount());

		endTurn();

		assertEquals(1, player.getCardCount());
		assertEquals(2, player.getLastTurnCard().round());
		assertEquals(EOutcome.DRAWN, player.getLastTurnCard().outcome());
		assertEquals(player.getCards().get(0), player.getLastTurnCard().card());
	}

	@Test
	@DisplayName("no conquest, no card, and the player is told so")
	void noConquestNoCard() {
		assertFalse(game.isCardEarned(seq));

		endTurn();

		assertEquals(0, player.getCardCount());
		assertEquals(EOutcome.NO_CONQUEST, player.getLastTurnCard().outcome());
		assertNull(player.getLastTurnCard().card());
	}

	@Test
	@DisplayName("a hand of five takes no sixth card")
	void fullHand() {
		for (EClassicCountryCard card : List.of(EClassicCountryCard.BRA, EClassicCountryCard.ARG,
			EClassicCountryCard.PER, EClassicCountryCard.VEN, EClassicCountryCard.MEX)) {
			player.addCard(card);
		}
		conquerSomething();
		assertFalse(game.isCardEarned(seq));

		endTurn();

		assertEquals(5, player.getCardCount());
		assertEquals(EOutcome.HAND_FULL, player.getLastTurnCard().outcome());
	}

	@Test
	@DisplayName("when the deck runs out, the cards put aside become the new one")
	void deckIsRebuiltFromTheCardsPutAside() {
		List<EClassicCountryCard> deck = new ArrayList<>();
		List<EClassicCountryCard> aside = new ArrayList<>(List.of(EClassicCountryCard.BRA, EClassicCountryCard.JOKER_1));

		EClassicCountryCard drawn = new ClassicGameDist().drawCardForPlayer(deck, aside, player);

		assertEquals(List.of(drawn), player.getCards());
		assertEquals(1, deck.size());
		assertTrue(aside.isEmpty());
	}

	@Test
	@DisplayName("exchanges are worth 4, 6, 8, 10, 12, 15, 20, 25, 30")
	void prizeTable() {
		CardExchangeState state = new CardExchangeState();

		assertEquals(List.of(4, 6, 8, 10, 12, 15, 20, 25, 30),
			IntStream.range(0, 9).mapToObj(exchange -> state.incrementExchangeCount()).toList());
	}

	private void endTurn() {
		actions.endCurrentTurnAttackPhase(seq);
		actions.endCurrentTurnMovePhase(seq);
	}

	private void conquerSomething() {
		for (ClassicGameCountry source : List.copyOf(player.getOwnedCountries())) {
			for (EClassicCountries border : CountriesBordersUtil.getBorders(source.getCountry())) {
				ClassicGameCountry target = game.getCountry(border.getCode());
				if (target.getOwner() == player) {
					continue;
				}
				while (target.getOwner() != player) {
					source.addTroops(10);
					actions.attack(seq, source.getCountry().getCode(), border.getCode());
				}
				actions.occupyConquest(seq, 0);
				return;
			}
		}
		throw new AssertionError("no border with an enemy");
	}
}
