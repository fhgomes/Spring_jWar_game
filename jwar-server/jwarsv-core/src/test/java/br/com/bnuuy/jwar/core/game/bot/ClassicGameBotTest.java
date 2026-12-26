package br.com.bnuuy.jwar.core.game.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("ClassicGameBot -- bots play whole matches, for their objective")
class ClassicGameBotTest {

	/** Far above anything observed (the longest of 360 sampled matches took 164 rounds), far below "never". */
	private static final int MAX_ROUNDS = 400;
	private static final int MATCHES_PER_TABLE = 5;
	private static final double DELTA = 1e-9;

	@ParameterizedTest(name = "{1} bots of level {0}")
	@MethodSource("tables")
	@DisplayName("a match played only by bots ends with a winner")
	void botsOnlyMatchFinishes(EBotLevel level, int players) {
		for (int match = 0; match < MATCHES_PER_TABLE; match++) {
			BotMatch botMatch = BotMatch.ofLevel(level, players);
			botMatch.playUntilFinished(MAX_ROUNDS);
			ClassicGame game = botMatch.game;
			assertEquals(ClassicGame.MatchStatus.FINISHED, game.getMatchStatus(),
				"match did not finish in " + MAX_ROUNDS + " rounds");
			assertNotNull(game.getWinner());
			assertTrue(!game.getWinner().getOwnedCountries().isEmpty());
		}
	}

	static Stream<Arguments> tables() {
		List<Arguments> tables = new ArrayList<>();
		for (EBotLevel level : EBotLevel.values()) {
			for (int players = 3; players <= 6; players++) {
				tables.add(Arguments.of(level, players));
			}
		}
		return tables.stream();
	}

	@ParameterizedTest(name = "level {0}")
	@EnumSource(EBotLevel.class)
	@DisplayName("a bot turn always ends within a bounded number of commands")
	void botTurnIsBounded(EBotLevel level) {
		BotMatch botMatch = BotMatch.ofLevel(level, 3);
		for (int turn = 0; turn < 60 && botMatch.inProgress(); turn++) {
			// playTurn fails when the bot goes over the limit it announces
			botMatch.playTurn();
		}
	}

	@Test
	@DisplayName("card to destroy an army: the target's territories pull in full, the others only as a way there")
	void destroyCardPullsTowardsTheTarget() {
		ClassicGame game = BotMatch.ofLevel(EBotLevel.MEDIUM, 3).game;
		ClassicGamePlayer me = game.getPlayer(1);
		ClassicGamePlayer target = game.getPlayer(2);
		me.assignObjective(cardAgainst(target.getColor()));
		ClassicGameBot bot = new ClassicGameBot(game, 1, EBotLevel.HARD, new Random(1));

		for (ClassicGameCountry country : target.getOwnedCountries()) {
			assertEquals(1.0, bot.objectivePull(country), DELTA);
		}
		for (ClassicGameCountry country : game.getPlayer(3).getOwnedCountries()) {
			double pull = bot.objectivePull(country);
			assertTrue(pull > 0 && pull <= 0.5, "a territory of somebody else pulled " + pull);
		}
	}

	@Test
	@DisplayName("card of continents: their territories pull in full, the rest of the board only as a way there")
	void continentCardPullsTowardsItsContinents() {
		ClassicGame game = BotMatch.ofLevel(EBotLevel.MEDIUM, 3).game;
		ClassicGamePlayer me = game.getPlayer(1);
		me.assignObjective(EObjectiveCard.CONQUER_OCEANIA_ASIA);
		ClassicGameBot bot = new ClassicGameBot(game, 1, EBotLevel.HARD, new Random(1));

		for (ClassicGameCountry country : game.getCountries()) {
			if (country.getOwner() == me) {
				continue;
			}
			EClassicContinents continent = country.getContinent().getContinent();
			double pull = bot.objectivePull(country);
			if (continent == EClassicContinents.OCE || continent == EClassicContinents.ASI) {
				assertEquals(1.0, pull, DELTA);
			} else {
				assertTrue(pull > 0 && pull <= 0.5, country.getCountry().getName() + " pulled " + pull);
			}
		}
	}

	@Test
	@DisplayName("the objective weighs nothing at first, grows with the rounds and weighs the most once within reach")
	void objectiveIsHiddenUntilItIsWithinReach() {
		BotMatch botMatch = BotMatch.ofLevel(EBotLevel.MEDIUM, 3);
		ClassicGame game = botMatch.game;
		ClassicGamePlayer me = game.getPlayer(1);
		ClassicGamePlayer target = game.getPlayer(2);
		ClassicGamePlayer other = game.getPlayer(3);
		me.assignObjective(cardAgainst(target.getColor()));

		assertEquals(0.0, new ClassicGameBot(game, 1, EBotLevel.HARD).objectiveWeight(), DELTA);

		// Round 1 has no attacks, so the board is the same in round 2: still nothing to give the card away.
		botMatch.playUntilRound(2);
		assertEquals(0.0, new ClassicGameBot(game, 1, EBotLevel.HARD).objectiveWeight(), DELTA);

		// The target is down to its last territories: no point in hiding the card any longer.
		List<ClassicGameCountry> ofTheTarget = new ArrayList<>(target.getOwnedCountries());
		ofTheTarget.subList(4, ofTheTarget.size()).forEach(country -> country.changeOwner(other, other.getColor()));

		assertEquals(1.5, new ClassicGameBot(game, 1, EBotLevel.HARD).objectiveWeight(), DELTA);
		assertEquals(0.0, new ClassicGameBot(game, 1, EBotLevel.EASY).objectiveWeight(), DELTA,
			"an easy bot only notices with a single territory to go");
	}

	private EObjectiveCard cardAgainst(EGameColors color) {
		for (EObjectiveCard card : EObjectiveCard.values()) {
			if (card.getTargetPlayerColor() == color) {
				return card;
			}
		}
		throw new IllegalArgumentException("no card against " + color);
	}
}
