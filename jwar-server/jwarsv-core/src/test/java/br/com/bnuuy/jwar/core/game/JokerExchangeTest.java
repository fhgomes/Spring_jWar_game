package br.com.bnuuy.jwar.core.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** BRA, VEN and NVA are triangles, ARG a circle, PER a square. */
@DisplayName("Jokers -- two in the deck, each standing for any shape (Manual §1 and §10.4)")
class JokerExchangeTest {

	@Test
	@DisplayName("the deck has 44 cards, two of them jokers")
	void deckHasTwoJokers() {
		List<EClassicCountryCard> deck = new ArrayList<>();
		new ClassicGameDist().initializeRoundCardsDeck(deck);

		assertEquals(44, deck.size());
		assertEquals(2, deck.stream().filter(EClassicCountryCard::isJoker).count());
		assertEquals(44, deck.stream().mapToInt(EClassicCountryCard::getCode).distinct().count());
	}

	@Test
	@DisplayName("a joker completes three equal shapes or three different ones")
	void jokerSubstitutesForMissingShape() {
		assertTrue(valid(EClassicCountryCard.JOKER_1, EClassicCountryCard.BRA, EClassicCountryCard.VEN));
		assertTrue(valid(EClassicCountryCard.JOKER_1, EClassicCountryCard.BRA, EClassicCountryCard.ARG));
		assertTrue(valid(EClassicCountryCard.JOKER_1, EClassicCountryCard.JOKER_2, EClassicCountryCard.PER));
		assertFalse(valid(EClassicCountryCard.BRA, EClassicCountryCard.VEN, EClassicCountryCard.ARG));
	}

	@Test
	@DisplayName("two cards are not an exchange, not even with a joker")
	void stillThreeCards() {
		assertFalse(valid(EClassicCountryCard.JOKER_1, EClassicCountryCard.JOKER_2));
	}

	@Test
	@DisplayName("an exchange with a joker pays the prize, takes the cards and gives no bonus for the joker")
	void exchangeWithJoker() {
		ClassicGame game = GameFixtures.startedGame(3);
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);
		player.addCard(EClassicCountryCard.JOKER_1);
		player.addCard(EClassicCountryCard.BRA);
		player.addCard(EClassicCountryCard.ARG);
		int toDeploy = game.getTroopsToDeploy(seq);
		int onBoard = armiesOf(player);
		int owned = (int) List.of(EClassicCountryCard.BRA, EClassicCountryCard.ARG).stream()
			.filter(card -> game.getCountry(card.getCode()).getOwner() == player).count();

		int troops = new ClassicGamePActions(game).exchangeCards(seq, List.of(
			EClassicCountryCard.JOKER_1.getCode(), EClassicCountryCard.BRA.getCode(), EClassicCountryCard.ARG.getCode()));

		assertEquals(4, troops);
		assertEquals(toDeploy + 4, game.getTroopsToDeploy(seq));
		assertEquals(onBoard + 2 * owned, armiesOf(player));
		assertTrue(player.getCards().isEmpty());
	}

	@Test
	@DisplayName("the exchange picked for a bot keeps the joker when the other cards are enough")
	void jokerIsKeptWhenNotNeeded() {
		List<Integer> picked = ExchangeCardsEvaluator.findExchangeableCards(List.of(EClassicCountryCard.JOKER_1,
			EClassicCountryCard.BRA, EClassicCountryCard.VEN, EClassicCountryCard.NVA));

		assertEquals(List.of(EClassicCountryCard.BRA.getCode(), EClassicCountryCard.VEN.getCode(),
			EClassicCountryCard.NVA.getCode()), picked);
	}

	private static int armiesOf(ClassicGamePlayer player) {
		return player.getOwnedCountries().stream().mapToInt(ClassicGameCountry::getTroopsCount).sum();
	}

	private static boolean valid(EClassicCountryCard... cards) {
		return ExchangeCardsEvaluator.playerExchangeAvailable(List.of(cards));
	}
}
