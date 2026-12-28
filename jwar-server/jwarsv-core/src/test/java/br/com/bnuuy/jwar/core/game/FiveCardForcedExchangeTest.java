package br.com.bnuuy.jwar.core.game;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Five cards force an exchange, four do not (Manual §10.2)")
class FiveCardForcedExchangeTest {

	@Test
	@DisplayName("the exchange is mandatory from the fifth card on")
	void mandatoryAtFive() {
		ClassicGame game = GameFixtures.startedGame(3);
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);
		for (EClassicCountryCard card : List.of(EClassicCountryCard.BRA, EClassicCountryCard.ARG,
			EClassicCountryCard.PER, EClassicCountryCard.VEN)) {
			player.addCard(card);
		}
		assertFalse(game.mustExchangeCards(seq));

		player.addCard(EClassicCountryCard.JOKER_1);

		assertTrue(game.mustExchangeCards(seq));
	}

	@Test
	@DisplayName("any five cards of the deck hold a valid exchange, so nobody gets stuck")
	void fiveCardsAlwaysExchange() {
		List<EClassicCountryCard> oneOfEach = List.of(EClassicCountryCard.BRA, EClassicCountryCard.VEN,
			EClassicCountryCard.NVA, EClassicCountryCard.ARG, EClassicCountryCard.MEX, EClassicCountryCard.VAN,
			EClassicCountryCard.PER, EClassicCountryCard.CAL, EClassicCountryCard.GRO,
			EClassicCountryCard.JOKER_1, EClassicCountryCard.JOKER_2);
		for (int mask = 0; mask < 1 << oneOfEach.size(); mask++) {
			if (Integer.bitCount(mask) != 5) {
				continue;
			}
			List<EClassicCountryCard> hand = new ArrayList<>();
			for (int i = 0; i < oneOfEach.size(); i++) {
				if ((mask & 1 << i) != 0) {
					hand.add(oneOfEach.get(i));
				}
			}
			assertTrue(ExchangeCardsEvaluator.canPlayerExchangeCards(hand), "stuck with " + hand);
		}
	}
}
