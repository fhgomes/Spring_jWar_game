package br.com.bnuuy.jwar.core.game.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.ClassicGamePActions;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("ClassicGameBot -- bots play whole matches")
class ClassicGameBotTest {

	/** Far above anything observed (the longest of 60 sampled matches took 104 rounds), far below "never". */
	private static final int MAX_ROUNDS = 400;
	private static final int MATCHES_PER_SIZE = 10;

	@ParameterizedTest(name = "{0} bots")
	@ValueSource(ints = {3, 4, 5, 6})
	@DisplayName("a match played only by bots ends with a winner")
	void botsOnlyMatchFinishes(int qtdPlayers) {
		for (int match = 0; match < MATCHES_PER_SIZE; match++) {
			ClassicGame game = startedGame(qtdPlayers);

			playUntilFinished(game);

			assertEquals(ClassicGame.MatchStatus.FINISHED, game.getMatchStatus(),
				"match did not finish in " + MAX_ROUNDS + " rounds");
			assertNotNull(game.getWinner());
			assertTrue(!game.getWinner().getOwnedCountries().isEmpty());
		}
	}

	@Test
	@DisplayName("a bot turn always ends within a bounded number of commands")
	void botTurnIsBounded() {
		ClassicGame game = startedGame(3);
		for (int turn = 0; turn < 30 && game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS; turn++) {
			int limit = new ClassicGameBot(game, game.getCurrentPlayer()).maxCommandsPerTurn();
			int actions = playTurn(game);
			assertTrue(actions <= limit, "turn took " + actions + " commands, limit " + limit);
		}
	}

	private void playUntilFinished(ClassicGame game) {
		while (game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS && game.getRound() <= MAX_ROUNDS) {
			playTurn(game);
		}
	}

	/** Lets the bot of the current player issue commands until the turn passes on. */
	private int playTurn(ClassicGame game) {
		int seq = game.getCurrentPlayer();
		int round = game.getRound();
		ClassicGameBot bot = new ClassicGameBot(game, seq);
		ClassicGamePActions actions = new ClassicGamePActions(game);
		int issued = 0;
		while (game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS
			&& game.getCurrentPlayer() == seq && game.getRound() == round) {
			apply(game, actions, seq, bot.nextAction());
			issued++;
			assertTrue(issued <= bot.maxCommandsPerTurn(), "bot never ended its turn");
		}
		return issued;
	}

	private void apply(ClassicGame game, ClassicGamePActions actions, int seq, BotAction action) {
		switch (action.type()) {
			case EXCHANGE_CARDS -> actions.exchangeCards(seq, action.cardCodes());
			case PLACE_TROOPS -> actions.placeTroops(seq, action.qty(), action.tgtCountry());
			case ATTACK -> actions.attack(seq, action.srcCountry(), action.tgtCountry());
			case MOVE_TROOPS -> actions.moveTroops(seq, action.srcCountry(), action.tgtCountry(), action.qty());
			case END_PHASE -> endPhase(game, actions, seq);
		}
	}

	private void endPhase(ClassicGame game, ClassicGamePActions actions, int seq) {
		switch (game.getTurnPhase()) {
			case 1 -> actions.endCurrentTurnAddPhase(seq);
			case 2 -> actions.endCurrentTurnAttackPhase(seq);
			default -> actions.endCurrentTurnMovePhase(seq);
		}
	}

	private ClassicGame startedGame(int qtdPlayers) {
		ClassicGame game = new ClassicGame(new ClassicGameDist());
		List<ClassicGamePlayer> lobby = new ArrayList<>();
		for (int i = 1; i <= qtdPlayers; i++) {
			lobby.add(new ClassicGamePlayer("bot-" + i, "Bot " + i));
		}
		game.startMatch(lobby);
		return game;
	}
}
