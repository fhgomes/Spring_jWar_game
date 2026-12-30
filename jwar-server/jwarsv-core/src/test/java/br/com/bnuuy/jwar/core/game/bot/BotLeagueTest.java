package br.com.bnuuy.jwar.core.game.bot;

import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Bot levels -- a better level wins more")
class BotLeagueTest {

	private static final int MAX_ROUNDS = 400;
	private static final int MIXED_MATCHES = 240;
	private static final int SAME_LEVEL_MATCHES = 60;
	private static final int FOCUS_MATCHES = 150;
	private static final int EARLY_UNTIL_ROUND = 3;
	private static final int LATE_UNTIL_ROUND = 12;

	@Test
	@DisplayName("one bot of each level at the table: hard wins the most, easy the least")
	void aBetterLevelWinsMore() throws IOException {
		Map<EBotLevel, Integer> wins = new EnumMap<>(EBotLevel.class);
		List<Integer> rounds = new ArrayList<>();
		List<EBotLevel> seats = new ArrayList<>(Arrays.asList(EBotLevel.values()));
		for (int match = 0; match < MIXED_MATCHES; match++) {
			// The first to play has an edge, so every level takes every seat as often.
			Collections.rotate(seats, 1);
			BotMatch botMatch = new BotMatch(new ArrayList<>(seats));
			botMatch.playUntilFinished(MAX_ROUNDS);
			assertTrue(!botMatch.inProgress(), "match did not finish in " + MAX_ROUNDS + " rounds");
			wins.merge(botMatch.levelOf(botMatch.game.getWinner().getPlaySeq()), 1, Integer::sum);
			rounds.add(botMatch.game.getRound());
		}

		StringBuilder report = new StringBuilder();
		report.append("one bot of each level, ").append(MIXED_MATCHES).append(" matches: wins ").append(wins)
			.append(", rounds ").append(summary(rounds)).append('\n');
		for (EBotLevel level : EBotLevel.values()) {
			for (int players : new int[] {3, 5}) {
				report.append(sameLevel(level, players)).append('\n');
			}
		}
		Path file = Path.of("build", "bot-league.txt");
		Files.createDirectories(file.getParent());
		Files.writeString(file, report);

		int easy = wins.getOrDefault(EBotLevel.EASY, 0);
		int medium = wins.getOrDefault(EBotLevel.MEDIUM, 0);
		int hard = wins.getOrDefault(EBotLevel.HARD, 0);
		assertTrue(hard > medium && medium > easy, "wins by level out of order: " + wins);
	}

	@Test
	@DisplayName("a hard bot with a card to destroy an army goes for the target more than for anybody else, once past the first rounds")
	void theObjectiveShowsOnTheBoard() throws IOException {
		int[] atTarget = new int[LATE_UNTIL_ROUND + 1];
		int[] atSomebodyElse = new int[LATE_UNTIL_ROUND + 1];
		int[] attacks = new int[LATE_UNTIL_ROUND + 1];
		for (int match = 0; match < FOCUS_MATCHES; match++) {
			BotMatch botMatch = BotMatch.ofLevel(EBotLevel.HARD, 4);
			ClassicGame game = botMatch.game;
			botMatch.observer = (seq, action) -> {
				ClassicGamePlayer target = targetOf(game, game.getPlayer(seq));
				if (action.type() != BotAction.Type.ATTACK || target == null || game.getRound() > LATE_UNTIL_ROUND) {
					return;
				}
				attacks[game.getRound()]++;
				ClassicGamePlayer attacked = game.getCountry(action.tgtCountry()).getOwner();
				if (attacked == target) {
					atTarget[game.getRound()]++;
				} else if (attacked == somebodyElse(game, game.getPlayer(seq), target)) {
					atSomebodyElse[game.getRound()]++;
				}
			};
			botMatch.playUntilFinished(MAX_ROUNDS);
		}
		double early = share(atTarget, attacks, 2, EARLY_UNTIL_ROUND);
		double late = share(atTarget, attacks, EARLY_UNTIL_ROUND + 1, LATE_UNTIL_ROUND);
		double lateAtSomebodyElse = share(atSomebodyElse, attacks, EARLY_UNTIL_ROUND + 1, LATE_UNTIL_ROUND);
		StringBuilder report = new StringBuilder(String.format(
			"hard bots with a card to destroy an army, 4 at the table, %d matches: attacks at the target "
				+ "%.0f%% up to round %d, %.0f%% from then to round %d (%.0f%% at one other given opponent); "
				+ "by round, target/other (attacks):",
			FOCUS_MATCHES, early * 100, EARLY_UNTIL_ROUND, late * 100, LATE_UNTIL_ROUND, lateAtSomebodyElse * 100));
		for (int round = 2; round <= LATE_UNTIL_ROUND; round++) {
			report.append(String.format(" %d=%.0f%%/%.0f%%(%d)", round, share(atTarget, attacks, round, round) * 100,
				share(atSomebodyElse, attacks, round, round) * 100, attacks[round]));
		}
		Files.createDirectories(Path.of("build"));
		Files.writeString(Path.of("build", "bot-focus.txt"), report.append('\n'));

		// Measured around 43% against 29%. The first rounds, when the objective weighs nothing, are only
		// reported: too few attacks to compare without the test failing by chance.
		assertTrue(late > lateAtSomebodyElse + 0.05,
			"attacks at the target " + late + ", at one other opponent " + lateAtSomebodyElse);
	}

	/** One fixed opponent that is not the target, to compare with. */
	private ClassicGamePlayer somebodyElse(ClassicGame game, ClassicGamePlayer player, ClassicGamePlayer target) {
		for (ClassicGamePlayer candidate : game.getPlayers()) {
			if (candidate != player && candidate != target) {
				return candidate;
			}
		}
		return null;
	}

	private double share(int[] atTarget, int[] attacks, int fromRound, int toRound) {
		int hits = 0;
		int all = 0;
		for (int round = fromRound; round <= toRound; round++) {
			hits += atTarget[round];
			all += attacks[round];
		}
		return all == 0 ? 0.0 : hits / (double) all;
	}

	/** The player whose army the card of {@code player} asks to destroy, while that is still what the card means. */
	private ClassicGamePlayer targetOf(ClassicGame game, ClassicGamePlayer player) {
		EGameColors color = player.getGameObjective().getTargetPlayerColor();
		if (color == null || color == player.getColor()) {
			return null;
		}
		for (ClassicGamePlayer candidate : game.getPlayers()) {
			if (candidate.getColor() == color) {
				return candidate.getOwnedCountries().isEmpty() ? null : candidate;
			}
		}
		return null;
	}

	private String sameLevel(EBotLevel level, int players) {
		List<Integer> rounds = new ArrayList<>();
		Map<EObjectiveType, Integer> winningCards = new EnumMap<>(EObjectiveType.class);
		for (int match = 0; match < SAME_LEVEL_MATCHES; match++) {
			BotMatch botMatch = BotMatch.ofLevel(level, players);
			botMatch.playUntilFinished(MAX_ROUNDS);
			assertTrue(!botMatch.inProgress(), "match of " + level + " did not finish in " + MAX_ROUNDS + " rounds");
			rounds.add(botMatch.game.getRound());
			winningCards.merge(botMatch.game.getWinner().getGameObjective().getType(), 1, Integer::sum);
		}
		return players + " x " + level + ", " + SAME_LEVEL_MATCHES + " matches: rounds " + summary(rounds)
			+ ", winning cards " + winningCards;
	}

	private String summary(List<Integer> values) {
		List<Integer> sorted = new ArrayList<>(values);
		Collections.sort(sorted);
		return "shortest " + sorted.get(0) + ", 10% within " + sorted.get(sorted.size() / 10)
			+ ", median " + sorted.get(sorted.size() / 2) + ", 90% within " + sorted.get(sorted.size() * 9 / 10)
			+ ", longest " + sorted.get(sorted.size() - 1);
	}
}
