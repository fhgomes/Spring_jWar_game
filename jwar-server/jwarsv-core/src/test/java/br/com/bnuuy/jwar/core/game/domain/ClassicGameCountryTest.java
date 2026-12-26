package br.com.bnuuy.jwar.core.game.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ClassicGameCountry -- ownership")
class ClassicGameCountryTest {

	@Test
	@DisplayName("changeOwner moves the country from the old owner's list to the new owner's list")
	void changeOwnerMovesCountryBetweenOwnerLists() {
		ClassicGamePlayer oldOwner = player("a", 1, EGameColors.RED);
		ClassicGamePlayer newOwner = player("b", 2, EGameColors.BLUE);
		ClassicGameCountry brasil = new ClassicGameCountry(EClassicCountries.BRA,
			new ClassicGameContinent(EClassicContinents.AMS), oldOwner, oldOwner.getColor());
		oldOwner.earnCountry(brasil);

		brasil.changeOwner(newOwner, newOwner.getColor());

		assertFalse(oldOwner.getOwnedCountries().contains(brasil));
		assertTrue(newOwner.getOwnedCountries().contains(brasil));
		assertEquals(1, newOwner.getOwnedCountries().size());
		assertSame(newOwner, brasil.getOwner());
		assertEquals(2, brasil.getOwnerCode());
		assertEquals(EGameColors.BLUE, brasil.getPlayerColor());
	}

	@Test
	@DisplayName("earnCountry registers the country exactly once")
	void earnCountryRegistersOnce() {
		ClassicGamePlayer owner = player("a", 1, EGameColors.RED);
		ClassicGameCountry brasil = new ClassicGameCountry(EClassicCountries.BRA,
			new ClassicGameContinent(EClassicContinents.AMS), owner, owner.getColor());

		owner.earnCountry(brasil);

		assertEquals(1, owner.getOwnedCountries().size());
	}

	private ClassicGamePlayer player(String id, int seq, EGameColors color) {
		ClassicGamePlayer p = new ClassicGamePlayer(id, id);
		p.setPlaySeq(seq);
		p.setColor(color);
		return p;
	}
}
