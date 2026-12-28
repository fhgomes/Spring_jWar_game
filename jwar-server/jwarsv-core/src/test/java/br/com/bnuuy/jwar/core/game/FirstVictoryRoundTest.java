package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.FIRST_VICTORY_ROUND;
import static br.com.bnuuy.jwar.core.game.GameFixtures.playTurn;
import static br.com.bnuuy.jwar.core.game.GameFixtures.startedGame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("House rule -- no objective wins before round 4")
class FirstVictoryRoundTest {

	@Test
	@DisplayName("an objective completed early waits, and wins at the end of the turn in round 4")
	void earlyObjectiveWaits() {
		ClassicGame game = startedGame(3);
		game.getPlayers().forEach(player -> player.assignObjective(EObjectiveCard.CONQUER_24_TERRITORIES));
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);
		for (ClassicGameCountry country : List.copyOf(game.getCountries())) {
			if (player.getOwnedCountries().size() < 24 && country.getOwner() != player
				&& country.getOwner().getOwnedCountries().size() > 1) {
				country.changeOwner(player, player.getColor());
			}
		}

		while (game.getRound() < FIRST_VICTORY_ROUND) {
			playTurn(game);
			assertEquals(ClassicGame.MatchStatus.IN_PROGRESS, game.getMatchStatus());
		}
		playTurn(game);

		assertEquals(ClassicGame.MatchStatus.FINISHED, game.getMatchStatus());
		assertSame(player, game.getWinner());
	}
}
