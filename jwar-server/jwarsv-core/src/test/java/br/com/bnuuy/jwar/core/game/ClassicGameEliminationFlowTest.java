package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;
import static br.com.bnuuy.jwar.core.game.GameFixtures.giveAllCountries;
import static br.com.bnuuy.jwar.core.game.GameFixtures.playTurn;
import static br.com.bnuuy.jwar.core.game.GameFixtures.playTurns;
import static br.com.bnuuy.jwar.core.game.GameFixtures.startedGame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ClassicGame -- turn order with eliminated players")
class ClassicGameEliminationFlowTest {

	@Test
	@DisplayName("a player without territories never gets the turn again")
	void eliminatedPlayerIsSkipped() {
		ClassicGame game = startedGame(4);
		playTurns(game, 4);
		giveAllCountries(game, game.getPlayer(3), game.getPlayer(1));

		Set<Integer> whoPlayed = new HashSet<>();
		for (int turn = 0; turn < 3; turn++) {
			whoPlayed.add(game.getCurrentPlayer());
			playTurn(game);
		}

		assertFalse(whoPlayed.contains(3), "eliminated player got a turn: " + whoPlayed);
		assertEquals(3, whoPlayed.size());
	}

	@Test
	@DisplayName("regular rounds work for players that own no continent")
	void threeRoundsWithoutContinentOwner() {
		ClassicGame game = startedGame(3);

		playTurns(game, 9);

		assertEquals(ClassicGame.MatchStatus.IN_PROGRESS, game.getMatchStatus());
	}

	@Test
	@DisplayName("the last player standing wins, whatever their objective")
	void lastPlayerStandingWins() {
		ClassicGame game = startedGame(3);
		playTurns(game, 3);
		ClassicGamePlayer survivor = game.getPlayer(1);
		ClassicGamePlayer lastEnemy = game.getPlayer(2);
		survivor.assignObjective(EObjectiveCard.CONQUER_OCEANIA_ASIA);

		giveAllCountries(game, game.getPlayer(3), survivor);
		giveAllCountries(game, lastEnemy, survivor);
		ClassicGameCountry brasil = game.getCountry(EClassicCountries.BRA.getCode());
		ClassicGameCountry argentina = game.getCountry(EClassicCountries.ARG.getCode());
		brasil.changeOwner(lastEnemy, lastEnemy.getColor());
		argentina.addTroops(200);

		game.setCurrentPlayer(survivor.getPlaySeq());
		game.setTurnPhase(TURN_PHASE_ATTACK);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int guard = 0;
		while (brasil.getOwner() != survivor && guard++ < 150) {
			actions.attack(survivor.getPlaySeq(), argentina.getCountry().getCode(), brasil.getCountry().getCode());
		}

		assertSame(survivor, brasil.getOwner());
		assertEquals(ClassicGame.MatchStatus.FINISHED, game.getMatchStatus());
		assertSame(survivor, game.getWinner());
	}
}
