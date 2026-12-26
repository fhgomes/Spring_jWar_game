package br.com.bnuuy.jwar.core.game.bot;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ADD;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Plays one turn for a player, one command at a time: exchanges cards whenever a valid
 * trio is in hand, puts every new army on the front where it is strongest against a
 * neighbour, attacks while the attacking armies outnumber the defenders (easiest target
 * first), walks its armies to where they have something to attack and ends the turn.
 *
 * <p>Left alone, bots that only attack when ahead end up each with one huge stack that
 * nobody dares to touch, trading the same border territories for ever. Two things keep a
 * match moving: a stack with nothing weaker around leaves the front it is stuck at and
 * goes after weaker territories, and from round {@value #RECKLESS_FROM_ROUND} on a bot
 * attacks whatever it can reach, odds or no odds, so stacks get spent instead of
 * growing.</p>
 *
 * <p>An instance lives for a single turn: it counts the attacks and moves it already
 * asked for, so a turn always ends after a bounded number of commands.</p>
 */
public class ClassicGameBot {

	static final int BASE_ATTACKS_PER_TURN = 15;
	static final int MAX_MOVES_PER_TURN = 2;
	static final int RECKLESS_FROM_ROUND = 30;

	private final ClassicGame game;
	private final int playerSeq;
	private final int maxAttacks;
	private final boolean reckless;
	private int attacksAsked;
	private int movesAsked;

	public ClassicGameBot(ClassicGame game, int playerSeq) {
		this.game = game;
		this.playerSeq = playerSeq;
		// Later rounds have bigger stacks, which take more rolls to be worn down.
		this.maxAttacks = BASE_ATTACKS_PER_TURN + 2 * game.getRound();
		this.reckless = game.getRound() >= RECKLESS_FROM_ROUND;
	}

	/** Upper bound of commands this bot issues in its turn, whatever happens on the board. */
	public int maxCommandsPerTurn() {
		// one exchange per 3 cards in a full hand, one placement per continent plus the free armies,
		// the attacks, the moves and the three phase ends
		return 2 + 7 + maxAttacks + MAX_MOVES_PER_TURN + 3;
	}

	public BotAction nextAction() {
		if (game.getTurnPhase() == TURN_PHASE_ADD) {
			return nextAddAction();
		}
		if (game.getTurnPhase() == TURN_PHASE_ATTACK) {
			return nextAttackAction();
		}
		return nextMoveAction();
	}

	private BotAction nextAddAction() {
		ClassicGamePlayer me = game.getPlayer(playerSeq);

		List<Integer> exchangeable = ExchangeCardsEvaluator.findExchangeableCards(me.getCards());
		if (!exchangeable.isEmpty()) {
			return BotAction.exchangeCards(exchangeable);
		}

		for (ClassicGameContinent continent : game.getContinents()) {
			if (continent.getGamePlayerOwner() == playerSeq && continent.getAvailableTroopsCount() > 0) {
				ClassicGameCountry target = strongestFront(continent.getCountries());
				return BotAction.placeTroops(target.getCountry().getCode(), continent.getAvailableTroopsCount());
			}
		}

		if (me.getAvailableTroops() > 0 && !me.getOwnedCountries().isEmpty()) {
			ClassicGameCountry target = strongestFront(me.getOwnedCountries());
			return BotAction.placeTroops(target.getCountry().getCode(), me.getAvailableTroops());
		}

		return BotAction.endPhase();
	}

	/** The easiest conquest first: fewest defenders, attacked from the biggest stack that reaches them. */
	private BotAction nextAttackAction() {
		if (attacksAsked >= maxAttacks) {
			return BotAction.endPhase();
		}

		ClassicGameCountry bestSrc = null;
		ClassicGameCountry bestTgt = null;
		for (ClassicGameCountry src : game.getPlayer(playerSeq).getOwnedCountries()) {
			for (ClassicGameCountry tgt : enemyNeighbors(src)) {
				if (!worthAttacking(src.getTroopsCount(), tgt)) {
					continue;
				}
				boolean better = bestTgt == null
					|| tgt.getTroopsCount() < bestTgt.getTroopsCount()
					|| (tgt.getTroopsCount() == bestTgt.getTroopsCount()
						&& src.getTroopsCount() > bestSrc.getTroopsCount());
				if (better) {
					bestSrc = src;
					bestTgt = tgt;
				}
			}
		}

		if (bestSrc == null) {
			return BotAction.endPhase();
		}
		attacksAsked++;
		return BotAction.attack(bestSrc.getCountry().getCode(), bestTgt.getCountry().getCode());
	}

	/**
	 * The occupation army never attacks, so only the others count against the defenders.
	 * A reckless bot attacks with anything that can roll a die.
	 */
	private boolean worthAttacking(int attackerTroops, ClassicGameCountry target) {
		if (reckless) {
			return attackerTroops >= 2;
		}
		return attackerTroops - 1 > target.getTroopsCount();
	}

	/**
	 * Walks the biggest idle stacks one step towards the nearest own territory from which
	 * they would have something to attack. A stack that already has a target stays.
	 */
	private BotAction nextMoveAction() {
		if (movesAsked >= MAX_MOVES_PER_TURN) {
			return BotAction.endPhase();
		}

		List<ClassicGameCountry> stacks = new ArrayList<>(game.getPlayer(playerSeq).getOwnedCountries());
		stacks.removeIf(country -> country.getTroopsCount() < 2
			|| game.hasMovedIntoThisTurn(country.getCountry().getCode()));
		stacks.sort((a, b) -> Integer.compare(b.getTroopsCount(), a.getTroopsCount()));

		for (ClassicGameCountry src : stacks) {
			int stack = src.getTroopsCount();
			Map<ClassicGameCountry, Integer> distance = distanceTo(country -> hasPreyFor(country, stack));
			if (distance.isEmpty()) {
				distance = distanceTo(country -> !enemyNeighbors(country).isEmpty());
			}
			Integer srcDistance = distance.get(src);
			if (srcDistance == null || srcDistance == 0) {
				continue;
			}
			for (ClassicGameCountry neighbor : ownNeighbors(src)) {
				Integer neighborDistance = distance.get(neighbor);
				if (neighborDistance != null && neighborDistance < srcDistance) {
					movesAsked++;
					return BotAction.moveTroops(src.getCountry().getCode(), neighbor.getCountry().getCode(),
						stack - 1);
				}
			}
		}

		return BotAction.endPhase();
	}

	private boolean hasPreyFor(ClassicGameCountry country, int stack) {
		return enemyNeighbors(country).stream().anyMatch(enemy -> worthAttacking(stack, enemy));
	}

	/**
	 * The territory where one more army weighs the most: the one already strongest against
	 * its weakest enemy neighbour. Without any front among the candidates, the one closest
	 * to a front.
	 */
	private ClassicGameCountry strongestFront(Collection<ClassicGameCountry> candidates) {
		ClassicGameCountry best = null;
		int bestScore = Integer.MIN_VALUE;
		for (ClassicGameCountry candidate : candidates) {
			List<ClassicGameCountry> enemies = enemyNeighbors(candidate);
			if (enemies.isEmpty()) {
				continue;
			}
			int weakestEnemy = enemies.stream().mapToInt(ClassicGameCountry::getTroopsCount).min().orElse(0);
			int score = candidate.getTroopsCount() - weakestEnemy;
			if (score > bestScore) {
				bestScore = score;
				best = candidate;
			}
		}
		if (best != null) {
			return best;
		}

		Map<ClassicGameCountry, Integer> distanceToFront = distanceToFront();
		int bestDistance = Integer.MAX_VALUE;
		for (ClassicGameCountry candidate : candidates) {
			int distance = distanceToFront.getOrDefault(candidate, Integer.MAX_VALUE - 1);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = candidate;
			}
		}
		return best;
	}

	private Map<ClassicGameCountry, Integer> distanceToFront() {
		return distanceTo(country -> !enemyNeighbors(country).isEmpty());
	}

	/** Steps, through own territories only, from each own territory to the nearest one that is a goal. */
	private Map<ClassicGameCountry, Integer> distanceTo(Predicate<ClassicGameCountry> goal) {
		Map<ClassicGameCountry, Integer> distance = new HashMap<>();
		Deque<ClassicGameCountry> queue = new ArrayDeque<>();
		for (ClassicGameCountry country : game.getPlayer(playerSeq).getOwnedCountries()) {
			if (goal.test(country)) {
				distance.put(country, 0);
				queue.add(country);
			}
		}
		while (!queue.isEmpty()) {
			ClassicGameCountry current = queue.poll();
			for (ClassicGameCountry neighbor : ownNeighbors(current)) {
				if (!distance.containsKey(neighbor)) {
					distance.put(neighbor, distance.get(current) + 1);
					queue.add(neighbor);
				}
			}
		}
		return distance;
	}

	private List<ClassicGameCountry> enemyNeighbors(ClassicGameCountry country) {
		return neighbors(country, false);
	}

	private List<ClassicGameCountry> ownNeighbors(ClassicGameCountry country) {
		return neighbors(country, true);
	}

	private List<ClassicGameCountry> neighbors(ClassicGameCountry country, boolean own) {
		List<ClassicGameCountry> result = new ArrayList<>();
		for (EClassicCountries border : CountriesBordersUtil.getBorders(country.getCountry())) {
			ClassicGameCountry neighbor = game.getCountry(border.getCode());
			if (neighbor != null && (neighbor.getOwnerCode() == playerSeq) == own) {
				result.add(neighbor);
			}
		}
		return result;
	}
}
