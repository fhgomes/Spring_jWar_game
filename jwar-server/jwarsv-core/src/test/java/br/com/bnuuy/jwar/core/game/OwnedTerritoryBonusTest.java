package br.com.bnuuy.jwar.core.game;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Exchange -- 2 extra armies on each own territory among the cards (Manual §10.3)")
class OwnedTerritoryBonusTest {

	@Test
	@DisplayName("two cards of own territories: 2 armies on each of them, none on the third")
	void bonusPerMatchingCard() {
		ClassicGame game = GameFixtures.startedGame(3);
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);
		ClassicGamePlayer other = game.getPlayer(seq % 3 + 1);
		ClassicGameCountry brazil = give(game, EClassicCountryCard.BRA, player);
		ClassicGameCountry argentina = give(game, EClassicCountryCard.ARG, player);
		ClassicGameCountry peru = give(game, EClassicCountryCard.PER, other);
		int brazilBefore = brazil.getTroopsCount();
		int argentinaBefore = argentina.getTroopsCount();
		int peruBefore = peru.getTroopsCount();

		new ClassicGamePActions(game).exchangeCards(seq, List.of(EClassicCountryCard.BRA.getCode(),
			EClassicCountryCard.ARG.getCode(), EClassicCountryCard.PER.getCode()));

		assertEquals(brazilBefore + 2, brazil.getTroopsCount());
		assertEquals(argentinaBefore + 2, argentina.getTroopsCount());
		assertEquals(peruBefore, peru.getTroopsCount());
	}

	private static ClassicGameCountry give(ClassicGame game, EClassicCountryCard card, ClassicGamePlayer owner) {
		game.getPlayer(game.getCurrentPlayer()).addCard(card);
		ClassicGameCountry country = game.getCountry(card.getCode());
		if (country.getOwner() != owner) {
			country.changeOwner(owner, owner.getColor());
		}
		return country;
	}
}
