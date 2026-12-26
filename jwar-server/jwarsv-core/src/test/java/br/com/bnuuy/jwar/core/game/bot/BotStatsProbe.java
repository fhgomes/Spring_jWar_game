package br.com.bnuuy.jwar.core.game.bot;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.ClassicGamePActions;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class BotStatsProbe {
	@Test
	void stats() {
		for (int n = 3; n <= 6; n++) {
			int games = 300;
			int[] rounds = new int[games];
			int unfinished = 0;
			TreeMap<String, Integer> how = new TreeMap<>();
			int maxActions = 0;
			for (int g = 0; g < games; g++) {
				ClassicGame game = new ClassicGame(new ClassicGameDist());
				List<ClassicGamePlayer> lobby = new ArrayList<>();
				for (int i = 1; i <= n; i++) lobby.add(new ClassicGamePlayer("b" + i, "B" + i));
				game.startMatch(lobby);
				while (game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS && game.getRound() <= 2000) {
					int seq = game.getCurrentPlayer();
					int round = game.getRound();
					ClassicGameBot bot = new ClassicGameBot(game, seq);
					ClassicGamePActions a = new ClassicGamePActions(game);
					int issued = 0;
					while (game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS
						&& game.getCurrentPlayer() == seq && game.getRound() == round) {
						BotAction act = bot.nextAction();
						issued++;
						switch (act.type()) {
							case EXCHANGE_CARDS -> a.exchangeCards(seq, act.cardCodes());
							case PLACE_TROOPS -> a.placeTroops(seq, act.qty(), act.tgtCountry());
							case ATTACK -> a.attack(seq, act.srcCountry(), act.tgtCountry());
							case MOVE_TROOPS -> a.moveTroops(seq, act.srcCountry(), act.tgtCountry(), act.qty());
							case END_PHASE -> {
								if (game.getTurnPhase() == 1) a.endCurrentTurnAddPhase(seq);
								else if (game.getTurnPhase() == 2) a.endCurrentTurnAttackPhase(seq);
								else a.endCurrentTurnMovePhase(seq);
							}
						}
					}
					maxActions = Math.max(maxActions, issued);
				}
				rounds[g] = game.getRound();
				if (game.getMatchStatus() != ClassicGame.MatchStatus.FINISHED) unfinished++;
				else {
					String key = game.countActivePlayers() == 1 ? "survivor" : game.getWinner().getGameObjective().getType().name();
					how.merge(key, 1, Integer::sum);
				}
			}
			Arrays.sort(rounds);
			System.out.println("PROBE players=" + n + " unfinished=" + unfinished + " min=" + rounds[0]
				+ " median=" + rounds[games / 2] + " p95=" + rounds[games * 95 / 100] + " max=" + rounds[games - 1]
				+ " maxActionsPerTurn=" + maxActions + " how=" + how);
		}
	}
}
