package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.GameFixtures.startedGame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Continent bonus pool")
class ClassicGameContinentPoolTest {

	@Test
	@DisplayName("only the owner of the whole continent may place its bonus troops")
	void poolIsOnlyUsableByContinentOwner() {
		ClassicGame game = startedGame(3);
		int seq = game.getCurrentPlayer();
		ClassicGameCountry ownedInForeignContinent = null;
		for (EClassicContinents continentEnum : EClassicContinents.values()) {
			ClassicGameContinent continent = game.getContinent(continentEnum.getCode());
			if (continent.getGamePlayerOwner() == seq) {
				continue;
			}
			for (ClassicGameCountry country : continent.getCountries()) {
				if (country.getOwnerCode() == seq) {
					ownedInForeignContinent = country;
				}
			}
		}
		assertNotNull(ownedInForeignContinent);
		ClassicGameContinent continent = ownedInForeignContinent.getContinent();
		continent.addRoundTroops();
		int troopsBefore = ownedInForeignContinent.getTroopsCount();
		int code = ownedInForeignContinent.getCountry().getCode();

		ClassicGamePActions actions = new ClassicGamePActions(game);
		assertThrows(GameRulesException.class, () -> actions.addContinentTroops(seq, 1, code));
		assertEquals(troopsBefore, ownedInForeignContinent.getTroopsCount());
	}
}
