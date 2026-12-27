package br.com.bnuuy.jwar.core.game.bot;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.ClassicGamePActions;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** A match played by bots through the regular player actions, the way the server drives them. */
final class BotMatch {

	final ClassicGame game = new ClassicGame(new ClassicGameDist());
	private final ClassicGamePActions actions = new ClassicGamePActions(game);
	/** Level of each seat, by playing order. */
	private final List<EBotLevel> levels;
	/** Told every command a bot issues, before it is applied: who plays and what. */
	BiConsumer<Integer, BotAction> observer = (seq, action) -> { };

	BotMatch(List<EBotLevel> levels) {
		this.levels = levels;
		List<ClassicGamePlayer> lobby = new ArrayList<>();
		for (int seat = 1; seat <= levels.size(); seat++) {
			lobby.add(new ClassicGamePlayer("bot-" + seat, "Bot " + seat));
		}
		game.startMatch(lobby);
	}

	static BotMatch ofLevel(EBotLevel level, int players) {
		List<EBotLevel> levels = new ArrayList<>();
		for (int seat = 0; seat < players; seat++) {
			levels.add(level);
		}
		return new BotMatch(levels);
	}

	EBotLevel levelOf(int playerSeq) {
		return levels.get(playerSeq - 1);
	}

	boolean inProgress() {
		return game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS;
	}

	void playUntilFinished(int maxRounds) {
		while (inProgress() && game.getRound() <= maxRounds) {
			playTurn();
		}
	}

	void playUntilRound(int round) {
		while (inProgress() && game.getRound() < round) {
			playTurn();
		}
	}

	/** Lets the bot of the current player issue commands until the turn passes on; returns how many it issued. */
	int playTurn() {
		int seq = game.getCurrentPlayer();
		int round = game.getRound();
		ClassicGameBot bot = new ClassicGameBot(game, seq, levelOf(seq));
		int issued = 0;
		while (inProgress() && game.getCurrentPlayer() == seq && game.getRound() == round) {
			BotAction action = bot.nextAction();
			observer.accept(seq, action);
			apply(seq, action);
			issued++;
			if (issued > bot.maxCommandsPerTurn()) {
				throw new IllegalStateException("bot never ended its turn: " + issued + " commands, limit "
					+ bot.maxCommandsPerTurn());
			}
		}
		return issued;
	}

	void apply(int seq, BotAction action) {
		switch (action.type()) {
			case EXCHANGE_CARDS -> actions.exchangeCards(seq, action.cardCodes());
			case PLACE_TROOPS -> actions.placeTroops(seq, action.qty(), action.tgtCountry());
			case ATTACK -> actions.attack(seq, action.srcCountry(), action.tgtCountry());
			case OCCUPY_CONQUEST -> actions.occupyConquest(seq, action.qty());
			case MOVE_TROOPS -> actions.moveTroops(seq, action.srcCountry(), action.tgtCountry(), action.qty());
			case END_PHASE -> endPhase(seq);
		}
	}

	void endPhase(int seq) {
		switch (game.getTurnPhase()) {
			case 1 -> actions.endCurrentTurnAddPhase(seq);
			case 2 -> actions.endCurrentTurnAttackPhase(seq);
			default -> actions.endCurrentTurnMovePhase(seq);
		}
	}
}
