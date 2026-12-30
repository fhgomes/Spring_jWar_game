package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ADD;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import java.util.ArrayList;
import java.util.List;

/** Shared set-up helpers for engine tests that need a started match. */
final class GameFixtures {

	private GameFixtures() {}

	static ClassicGame startedGame(int qtdPlayers) {
		ClassicGame game = new ClassicGame(new ClassicGameDist());
		List<ClassicGamePlayer> lobby = new ArrayList<>();
		for (int i = 1; i <= qtdPlayers; i++) {
			lobby.add(new ClassicGamePlayer("user-" + i, "Jogador " + i));
		}
		game.startMatch(lobby);
		return game;
	}

	/** Places every troop the current player has to place and ends the turn. */
	static void playTurn(ClassicGame game) {
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int seq = game.getCurrentPlayer();
		ClassicGamePlayer player = game.getPlayer(seq);

		if (game.getTurnPhase() == TURN_PHASE_ADD && !player.getOwnedCountries().isEmpty()) {
			for (EClassicContinents continentEnum : EClassicContinents.values()) {
				ClassicGameContinent continent = game.getContinent(continentEnum.getCode());
				if (continent.getGamePlayerOwner() == seq && continent.getAvailableTroopsCount() > 0) {
					actions.addContinentTroops(seq, continent.getAvailableTroopsCount(),
						continent.getCountries().get(0).getCountry().getCode());
				}
			}
			if (player.getAvailableTroops() > 0) {
				actions.addTroops(seq, player.getAvailableTroops(),
					player.getOwnedCountries().get(0).getCountry().getCode());
			}
		}

		int guard = 0;
		while (game.getCurrentPlayer() == seq
			&& game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS && guard++ < 4) {
			if (game.getTurnPhase() == TURN_PHASE_ADD) {
				actions.endCurrentTurnAddPhase(seq);
			} else if (game.getTurnPhase() == TURN_PHASE_ATTACK) {
				actions.endCurrentTurnAttackPhase(seq);
			} else {
				actions.endCurrentTurnMovePhase(seq);
			}
		}
	}

	static void playTurns(ClassicGame game, int turns) {
		for (int i = 0; i < turns; i++) {
			playTurn(game);
		}
	}

	/** Hands every territory of {@code from} to {@code to}, keeping the troops on the board. */
	static void giveAllCountries(ClassicGame game, ClassicGamePlayer from, ClassicGamePlayer to) {
		for (EClassicCountries countryEnum : EClassicCountries.values()) {
			ClassicGameCountry country = game.getCountry(countryEnum.getCode());
			if (country != null && country.getOwner() == from) {
				country.changeOwner(to, to.getColor());
			}
		}
	}
}
