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

/**
 * Plays one turn for a player, one command at a time: exchanges cards whenever a valid
 * trio is in hand, puts every new army on the front where it is strongest against a
 * neighbour, attacks while the attacking armies outnumber the defenders, brings idle
 * armies closer to the front and ends the turn.
 *
 * <p>An instance lives for a single turn: it counts the attacks and moves it already
 * asked for, so a turn always ends after a bounded number of commands.</p>
 */
public class ClassicGameBot {

	static final int MAX_ATTACKS_PER_TURN = 15;
	static final int MAX_MOVES_PER_TURN = 2;

	private final ClassicGame game;
	private final int playerSeq;
	private int attacksAsked;
	private int movesAsked;

	public ClassicGameBot(ClassicGame game, int playerSeq) {
		this.game = game;
		this.playerSeq = playerSeq;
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

	private BotAction nextAttackAction() {
		if (attacksAsked >= MAX_ATTACKS_PER_TURN) {
			return BotAction.endPhase();
		}

		ClassicGameCountry bestSrc = null;
		ClassicGameCountry bestTgt = null;
		int bestAdvantage = 0;
		for (ClassicGameCountry src : game.getPlayer(playerSeq).getOwnedCountries()) {
			for (ClassicGameCountry tgt : enemyNeighbors(src)) {
				// The occupation army never attacks, so only the others count against the defenders.
				int advantage = src.getTroopsCount() - 1 - tgt.getTroopsCount();
				if (advantage > bestAdvantage) {
					bestAdvantage = advantage;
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

	private BotAction nextMoveAction() {
		if (movesAsked >= MAX_MOVES_PER_TURN) {
			return BotAction.endPhase();
		}

		Map<ClassicGameCountry, Integer> distanceToFront = distanceToFront();
		ClassicGameCountry bestSrc = null;
		ClassicGameCountry bestTgt = null;
		for (ClassicGameCountry src : game.getPlayer(playerSeq).getOwnedCountries()) {
			Integer srcDistance = distanceToFront.get(src);
			if (srcDistance == null || srcDistance == 0 || src.getTroopsCount() < 2
				|| game.hasMovedIntoThisTurn(src.getCountry().getCode())) {
				continue;
			}
			if (bestSrc != null && src.getTroopsCount() <= bestSrc.getTroopsCount()) {
				continue;
			}
			for (ClassicGameCountry neighbor : ownNeighbors(src)) {
				Integer neighborDistance = distanceToFront.get(neighbor);
				if (neighborDistance != null && neighborDistance < srcDistance) {
					bestSrc = src;
					bestTgt = neighbor;
					break;
				}
			}
		}

		if (bestSrc == null) {
			return BotAction.endPhase();
		}
		movesAsked++;
		return BotAction.moveTroops(bestSrc.getCountry().getCode(), bestTgt.getCountry().getCode(),
			bestSrc.getTroopsCount() - 1);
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

	/** Steps, through own territories only, from each own territory to one that touches an enemy. */
	private Map<ClassicGameCountry, Integer> distanceToFront() {
		Map<ClassicGameCountry, Integer> distance = new HashMap<>();
		Deque<ClassicGameCountry> queue = new ArrayDeque<>();
		for (ClassicGameCountry country : game.getPlayer(playerSeq).getOwnedCountries()) {
			if (!enemyNeighbors(country).isEmpty()) {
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
