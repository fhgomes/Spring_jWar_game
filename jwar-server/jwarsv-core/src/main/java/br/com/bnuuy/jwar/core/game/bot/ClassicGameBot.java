package br.com.bnuuy.jwar.core.game.bot;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ADD;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Plays one turn for a player, one command at a time, at the given {@link EBotLevel}.
 *
 * <p>The bot plays for its own objective card, the way a person would: every territory it
 * could attack is worth something by itself (income, the card of the turn), more if it
 * finishes a continent, breaks someone else's or stops a player who is about to complete
 * some card, and more still if its own objective asks for it. It then fights where worth times the chance
 * of conquering, minus the armies it expects to lose, is highest. New armies go to the
 * borders of the continents it holds and to the front it most wants to attack from.</p>
 *
 * <p>The objective does not rule from the first round, or the card would be an open
 * secret: it weighs nothing in the first attacks, more with every round and the most when
 * the objective is within reach. The more it weighs, the more the bot saves its armies for
 * it instead of spending them on whatever is at hand. Once it has conquered a territory, and
 * with it the card of the turn, it only goes on for something better than one more territory. A bot never looks at anything hidden from a person at the table: not the
 * cards in other hands, not the objectives of the others.</p>
 *
 * <p>Left alone, cautious players end up each with one huge stack that nobody dares to
 * touch. From round {@value #LATE_FROM_ROUND} on the bots accept worse and worse odds, until
 * at round {@value #LATE_FULL_ROUND} they attack with anything that can roll a die, so the
 * stacks get spent and a match always ends.</p>
 *
 * <p>An instance lives for a single turn: it counts the attacks and moves it already asked
 * for, so a turn always ends after a bounded number of commands.</p>
 */
public class ClassicGameBot {

	static final int LATE_FROM_ROUND = 18;
	static final int LATE_FULL_ROUND = 38;
	/** A bot that only counts armies turns reckless at once, at this round. */
	static final int RECKLESS_FROM_ROUND = 30;

	/** What a territory the objective asks for is worth, next to the 1 of any territory. */
	private static final double OBJECTIVE_GAIN = 4.0;
	/** A territory on the way to the ones the objective asks for: worth this, divided by the steps to get there. */
	private static final double APPROACH_GAIN = 0.5;
	/**
	 * What an attack has to be worth for the bot to spend armies on it, at full weight of the
	 * objective: below that the armies are worth more kept for what the card asks.
	 */
	private static final double RESERVE = 1.0;
	/** Nobody attacks in the first round, so the weight starts growing from the second. */
	private static final int FIRST_ATTACK_ROUND = 2;
	/** With the objective within reach it weighs this many times the level's weight. */
	private static final double CLOSING_BOOST = 1.5;
	private static final double CLOSING_RISK = 0.12;
	private static final double CARD_OF_THE_TURN_GAIN = 1.0;
	/** What stopping a player about to win is worth, for each conquest closer than {@link #THREAT_REACH} they are. */
	private static final double THREAT_GAIN = 1.5;
	/** A player this many conquests away from completing some card is somebody to stop. */
	private static final int THREAT_REACH = 3;
	private static final double BREAK_CONTINENT_GAIN = 0.5;
	private static final double FINISH_CONTINENT_GAIN = 0.5;
	private static final double CARD_OF_THE_ELIMINATED_GAIN = 0.7;
	private static final int ALMOST_OUT_TERRITORIES = 2;
	/** Armies wanted on a guarded border, as a share of the biggest enemy stack next to it. */
	private static final double GUARD_RATIO = 0.7;
	private static final int MAX_GUARDED_BORDERS = 3;
	private static final int MAX_GARRISON_TOP_UPS = 8;
	private static final int CONTINENTS = 6;
	private static final double SECOND_ATTACK_SHARE = 0.5;

	private final ClassicGame game;
	private final int playerSeq;
	private final EBotLevel level;
	private final Random random;
	private final ClassicGamePlayer me;
	private final int maxAttacks;
	/** 0 before the late game, 1 when the bots stop weighing odds at all. */
	private final double lateness;
	private final boolean reckless;
	private final Map<Integer, Double> jitterByCountry = new HashMap<>();
	private Deque<BotAction> placements;
	/** What the bot worked out about the board for the command it is choosing; forgotten at the next one. */
	private Map<ClassicGameCountry, Integer> stepsToObjective;
	private Boolean closing;
	private Threat threat;
	private boolean threatKnown;
	private int attacksAsked;
	private int movesAsked;

	public ClassicGameBot(ClassicGame game, int playerSeq, EBotLevel level) {
		this(game, playerSeq, level, new Random());
	}

	ClassicGameBot(ClassicGame game, int playerSeq, EBotLevel level, Random random) {
		this.game = game;
		this.playerSeq = playerSeq;
		this.level = level;
		this.random = random;
		this.me = game.getPlayer(playerSeq);
		// Later rounds have bigger stacks, which take more rolls to be worn down.
		this.maxAttacks = level.getBaseAttacks() + (int) (level.getAttacksPerRound() * game.getRound());
		this.lateness = Math.min(1.0, Math.max(0.0,
			(game.getRound() - LATE_FROM_ROUND) / (double) (LATE_FULL_ROUND - LATE_FROM_ROUND)));
		this.reckless = game.getRound() >= RECKLESS_FROM_ROUND;
	}

	/** Upper bound of commands this bot issues in its turn, whatever happens on the board. */
	public int maxCommandsPerTurn() {
		// one exchange per 3 cards in a full hand; one placement per continent bonus, garrison
		// top-up, guarded border and front; the attacks, each with the conquest it may bring, the
		// moves and the three phase ends
		int placementsAtMost = CONTINENTS + MAX_GARRISON_TOP_UPS + MAX_GUARDED_BORDERS + level.getFronts();
		return 2 + placementsAtMost + 2 * maxAttacks + level.getMaxMoves() + 3;
	}

	public BotAction nextAction() {
		// The previous command changed the board.
		stepsToObjective = null;
		closing = null;
		threatKnown = false;
		if (game.getPendingConquest() != null) {
			// The stack goes on fighting from the territory it took, so everybody who can go in does.
			return BotAction.occupyConquest(game.getPendingConquest().maxExtra());
		}
		if (game.getTurnPhase() == TURN_PHASE_ADD) {
			return nextAddAction();
		}
		if (game.getTurnPhase() == TURN_PHASE_ATTACK) {
			return nextAttackAction();
		}
		return nextMoveAction();
	}

	/* ----- new armies ----- */

	private BotAction nextAddAction() {
		List<Integer> exchangeable = ExchangeCardsEvaluator.findExchangeableCards(me.getCards());
		if (!exchangeable.isEmpty()) {
			return BotAction.exchangeCards(exchangeable);
		}
		if (placements == null) {
			placements = planPlacements();
		}
		BotAction next = placements.poll();
		return next != null ? next : BotAction.endPhase();
	}

	/** Where every army waiting to be placed goes, one command per territory. */
	private Deque<BotAction> planPlacements() {
		Map<ClassicGameCountry, Integer> planned = new LinkedHashMap<>();
		if (me.getOwnedCountries().isEmpty()) {
			return new ArrayDeque<>();
		}

		// A continent bonus can only be placed inside its continent.
		for (ClassicGameContinent continent : game.getContinents()) {
			if (continent.getGamePlayerOwner() == playerSeq && continent.getAvailableTroopsCount() > 0) {
				int bonus = continent.getAvailableTroopsCount();
				planned.merge(bestFront(continent.getCountries(), bonus, planned), bonus, Integer::sum);
			}
		}

		int free = me.getAvailableTroops();
		free -= planGarrison(free, planned);
		free -= planGuards(free, planned);

		// What is left goes out in shares, each one to the front where it adds the most.
		int shares = Math.max(1, Math.min(level.getFronts(), free));
		for (int share = 0; share < shares && free > 0; share++) {
			int armies = share == shares - 1 ? free : (free + shares - share - 1) / (shares - share);
			planned.merge(bestFront(me.getOwnedCountries(), armies, planned), armies, Integer::sum);
			free -= armies;
		}

		Deque<BotAction> plan = new ArrayDeque<>();
		planned.forEach((country, armies) -> plan.add(BotAction.placeTroops(country.getCountry().getCode(), armies)));
		return plan;
	}

	/**
	 * With an objective that asks for armies in every territory and the territories almost
	 * all taken, brings the thinnest ones up to what the card asks, the cheapest first.
	 */
	private int planGarrison(int free, Map<ClassicGameCountry, Integer> planned) {
		int wanted = game.objectiveGarrison(me);
		free = garrisonBudget(free);
		if (wanted <= 1 || free <= 0) {
			return 0;
		}
		List<ClassicGameCountry> thin = new ArrayList<>(me.getOwnedCountries());
		thin.removeIf(country -> country.getTroopsCount() + planned.getOrDefault(country, 0) >= wanted);
		thin.sort(Comparator.comparingInt(ClassicGameCountry::getTroopsCount).reversed());

		int used = 0;
		for (ClassicGameCountry country : thin.subList(0, Math.min(thin.size(), MAX_GARRISON_TOP_UPS))) {
			int need = wanted - country.getTroopsCount() - planned.getOrDefault(country, 0);
			if (need > free - used) {
				break;
			}
			planned.merge(country, need, Integer::sum);
			used += need;
		}
		return used;
	}

	/**
	 * How many of {@code free} new armies may go into filling territories for the objective.
	 * Filling every territory from the first round gives the card away as much as attacking
	 * the same player every turn, and at a table of three wins before anybody can react: the
	 * share follows the weight of the objective, and is everything once the bot is closing.
	 */
	int garrisonBudget(int free) {
		if (!level.isJudgesOdds() || game.objectiveConquestsMissing(me) > level.getClosingReach()) {
			return 0;
		}
		if (closing()) {
			return free;
		}
		return (int) (free * objectiveWeight() / level.getObjectiveWeight());
	}

	/** Part of the new armies goes to the borders of the continents the bot holds, where they are thinnest. */
	private int planGuards(int free, Map<ClassicGameCountry, Integer> planned) {
		int budget = (int) (free * level.getDefenceShare());
		if (budget <= 0) {
			return 0;
		}
		Map<ClassicGameCountry, Integer> deficits = new HashMap<>();
		for (ClassicGameCountry country : me.getOwnedCountries()) {
			if (!guardsContinent(country)) {
				continue;
			}
			int biggestThreat = enemyNeighbors(country).stream().mapToInt(ClassicGameCountry::getTroopsCount).max().orElse(0);
			int deficit = (int) Math.ceil(biggestThreat * GUARD_RATIO)
				- country.getTroopsCount() - planned.getOrDefault(country, 0);
			if (deficit > 0) {
				deficits.put(country, deficit);
			}
		}
		List<ClassicGameCountry> thinnest = new ArrayList<>(deficits.keySet());
		thinnest.sort(Comparator.comparingInt((ClassicGameCountry country) -> deficits.get(country)).reversed()
			.thenComparingInt(country -> country.getCountry().getCode()));

		int used = 0;
		for (ClassicGameCountry country : thinnest.subList(0, Math.min(thinnest.size(), MAX_GUARDED_BORDERS))) {
			int armies = Math.min(deficits.get(country), budget - used);
			if (armies <= 0) {
				break;
			}
			planned.merge(country, armies, Integer::sum);
			used += armies;
		}
		return used;
	}

	/** A territory on the edge of a continent the bot holds whole: losing it loses the bonus. */
	private boolean guardsContinent(ClassicGameCountry country) {
		return level.getDefenceShare() > 0
			&& country.getContinent().getGamePlayerOwner() == playerSeq
			&& !enemyNeighbors(country).isEmpty();
	}

	/**
	 * Among {@code candidates}, the territory where {@code armies} more add the most to what
	 * the bot can attack from there. Without any front among the candidates, the one closest
	 * to a front.
	 */
	private ClassicGameCountry bestFront(Collection<ClassicGameCountry> candidates, int armies,
										 Map<ClassicGameCountry, Integer> planned) {
		ClassicGameCountry best = null;
		double bestGain = Double.NEGATIVE_INFINITY;
		for (ClassicGameCountry candidate : candidates) {
			List<ClassicGameCountry> enemies = enemyNeighbors(candidate);
			if (enemies.isEmpty()) {
				continue;
			}
			// A bot that only counts armies does not think about where to put them: it just picks fronts.
			double gain = random.nextDouble();
			if (level.isJudgesOdds()) {
				int stack = candidate.getTroopsCount() + planned.getOrDefault(candidate, 0);
				gain = frontWorth(stack + armies, enemies) - frontWorth(stack, enemies);
			}
			if (gain > bestGain) {
				bestGain = gain;
				best = candidate;
			}
		}
		if (best != null) {
			return best;
		}

		Map<ClassicGameCountry, Integer> distanceToFront = distanceTo(country -> !enemyNeighbors(country).isEmpty());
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

	/**
	 * What a stack of {@code stack} armies can get from where it stands: its best attack and
	 * half of the next one, since a stack seldom has armies for more than that in a turn.
	 */
	private double frontWorth(int stack, List<ClassicGameCountry> enemies) {
		double bar = Math.max(0.0, worthTheArmies());
		double best = 0.0;
		double second = 0.0;
		for (ClassicGameCountry enemy : enemies) {
			double score = willingToAttack(stack, enemy.getTroopsCount()) ? attackScore(stack, enemy) - bar : 0.0;
			if (score > best) {
				second = best;
				best = score;
			} else if (score > second) {
				second = score;
			}
		}
		return best + SECOND_ATTACK_SHARE * second;
	}

	/* ----- attacks ----- */

	private BotAction nextAttackAction() {
		if (attacksAsked >= maxAttacks || holdsForGarrison()) {
			return BotAction.endPhase();
		}

		ClassicGameCountry bestSrc = null;
		ClassicGameCountry bestTgt = null;
		double bestScore = Math.max(worthTheArmies(), restraint());
		for (ClassicGameCountry src : me.getOwnedCountries()) {
			for (ClassicGameCountry tgt : enemyNeighbors(src)) {
				if (!willingToAttack(src.getTroopsCount(), tgt.getTroopsCount())) {
					continue;
				}
				double score = attackScore(src.getTroopsCount(), tgt);
				if (score > bestScore) {
					bestScore = score;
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
	 * The score an attack has to beat. A bot that knows the odds does not attack at a loss,
	 * and the more the objective weighs, the more it saves its armies for it: one cheap
	 * territory for the card of the turn, whatever the objective asks, and little else.
	 */
	private double worthTheArmies() {
		if (!level.isJudgesOdds()) {
			return Double.NEGATIVE_INFINITY;
		}
		return RESERVE * objectiveWeight() * (1.0 - lateness);
	}

	/**
	 * With the card of the turn in hand, one more ordinary territory is not worth thinning
	 * the armies for. Wears off in the late game, or the stacks would never be spent.
	 */
	private double restraint() {
		if (!level.isJudgesOdds() || !game.isHasConqueredCountryThisTurn()) {
			return Double.NEGATIVE_INFINITY;
		}
		return level.getRestraint() * (1.0 - lateness);
	}

	/**
	 * With every territory the card asks for already taken and only a few still short of
	 * armies, an attack would only thin the territories the bot has to fill.
	 */
	private boolean holdsForGarrison() {
		return level.isJudgesOdds() && game.objectiveGarrison(me) > 1
			&& game.objectiveConquestsMissing(me) == 0 && closing();
	}

	/** The occupation army never attacks, so a territory needs two armies to attack at all. */
	private boolean willingToAttack(int attackers, int defenders) {
		if (attackers < 2) {
			return false;
		}
		if (!level.isJudgesOdds()) {
			return reckless || attackers - 1 > defenders;
		}
		return winChance(attackers, defenders) >= minWinChance();
	}

	private double minWinChance() {
		double chance = level.getMinWinChance() - (closing() ? CLOSING_RISK : 0.0);
		return Math.max(0.0, chance) * (1.0 - lateness);
	}

	private double winChance(int attackers, int defenders) {
		if (level.isJudgesOdds()) {
			return AttackOdds.winChance(attackers, defenders);
		}
		// What counting armies tells: more than the defender looks good, anything else looks bad.
		return attackers - 1 > defenders ? 0.75 : 0.25;
	}

	/** What an attack is expected to bring: the worth of the target by the chance of taking it, minus the armies it costs. */
	double attackScore(int attackers, ClassicGameCountry target) {
		int defenders = target.getTroopsCount();
		double cost = level.isJudgesOdds() ? AttackOdds.expectedLosses(attackers, defenders) : defenders;
		return winChance(attackers, defenders) * targetWorth(target) - level.getCostWeight() * (1.0 - lateness) * cost;
	}

	/** What conquering {@code target} is worth to this bot right now. */
	double targetWorth(ClassicGameCountry target) {
		double worth = 1.0
			+ objectiveWeight() * OBJECTIVE_GAIN * objectivePull(target)
			+ level.getBoardSense() * boardWorth(target);
		return (worth + threatWorth(target)) * (1.0 + jitter(target));
	}

	/**
	 * How much the objective pulls towards {@code target}: in full when the card asks for it,
	 * a little when it is on the way to a territory the card asks for.
	 */
	double objectivePull(ClassicGameCountry target) {
		double interest = game.objectiveInterest(me, target);
		if (interest > 0) {
			return interest;
		}
		Integer steps = stepsToObjective().get(target);
		return steps == null || steps == 0 ? 0.0 : APPROACH_GAIN / steps;
	}

	/** The weight of the objective this turn: growing with the rounds, blunt when the objective is within reach. */
	double objectiveWeight() {
		if (closing()) {
			return level.getObjectiveWeight() * CLOSING_BOOST;
		}
		// Squared: nothing in the first attacks, when every target looks the same and any preference
		// would give the card away, little for a few rounds and then climbing fast.
		double progress = (game.getRound() - FIRST_ATTACK_ROUND) / (double) level.getRampRounds();
		progress = Math.min(1.0, Math.max(0.0, progress));
		return level.getObjectiveWeight() * progress * progress;
	}

	/**
	 * Whether the objective is within reach: few territories left to conquer and, when the
	 * card asks for armies in each, few left to fill.
	 */
	private boolean closing() {
		if (closing == null) {
			int toGo = Math.max(game.objectiveConquestsMissing(me), shortOfGarrison(me, me.getGameObjective()));
			closing = toGo <= level.getClosingReach();
		}
		return closing;
	}

	/** What a territory is worth whatever the objective: a continent to finish or to break, the card of the turn, a player to eliminate. */
	private double boardWorth(ClassicGameCountry target) {
		double worth = 0.0;
		ClassicGameContinent continent = target.getContinent();
		int size = continent.getCountries().size();
		long mine = continent.getCountries().stream().filter(country -> country.getOwnerCode() == playerSeq).count();
		double share = mine / (double) size;
		int reward = continent.getContinent().getReward();
		worth += reward * share * share * share;
		if (mine == size - 1) {
			worth += reward * FINISH_CONTINENT_GAIN;
		}
		if (continent.getGamePlayerOwner() == target.getOwnerCode() && continent.getGamePlayerOwner() != 0) {
			worth += reward * BREAK_CONTINENT_GAIN;
		}
		if (!game.isHasConqueredCountryThisTurn()) {
			worth += CARD_OF_THE_TURN_GAIN;
		}
		ClassicGamePlayer owner = target.getOwner();
		if (owner != null && owner.getOwnedCountries().size() <= ALMOST_OUT_TERRITORIES) {
			worth += 1.0 + owner.getCardCount() * CARD_OF_THE_ELIMINATED_GAIN;
		}
		return worth;
	}

	/** A player close to completing a card, the card and how many conquests away they are. */
	private record Threat(ClassicGamePlayer player, EObjectiveCard card, int missing) {
	}

	/**
	 * What taking {@code target} is worth as a way of stopping a player about to win: it has
	 * to be theirs and to count for the card they seem to be completing.
	 */
	private double threatWorth(ClassicGameCountry target) {
		Threat danger = threat();
		if (danger == null || target.getOwner() != danger.player()) {
			return 0.0;
		}
		int urgency = THREAT_REACH + 1 - danger.missing();
		return THREAT_GAIN * urgency * game.objectiveInterest(danger.player(), danger.card(), target);
	}

	/**
	 * The player closest to completing some card, by what the whole table can see: the board
	 * and the list of cards, never the card the player actually holds. Null while nobody is
	 * within {@value #THREAT_REACH} conquests of any card, and for a bot that does not watch.
	 */
	private Threat threat() {
		if (!threatKnown) {
			threat = level.isWatchesLeader() ? findThreat() : null;
			threatKnown = true;
		}
		return threat;
	}

	private Threat findThreat() {
		Threat closest = null;
		for (ClassicGamePlayer player : game.getPlayers()) {
			if (player == me || player.getOwnedCountries().isEmpty()) {
				continue;
			}
			for (EObjectiveCard card : EObjectiveCard.values()) {
				// The bot holds its own card, so nobody else does. A card to destroy an army shows on
				// the board as that army dying, which the worth of eliminating a player already covers.
				if (card == me.getGameObjective() || card.getTargetPlayerColor() != null) {
					continue;
				}
				int missing = Math.max(game.objectiveConquestsMissing(player, card), shortOfGarrison(player, card));
				if (missing <= THREAT_REACH && (closest == null || missing < closest.missing())) {
					closest = new Threat(player, card, missing);
				}
			}
		}
		return closest;
	}

	/** Territories {@code player} still has to fill with the armies {@code card} asks for; 0 when it asks for none. */
	private int shortOfGarrison(ClassicGamePlayer player, EObjectiveCard card) {
		int wanted = game.objectiveGarrison(player, card);
		if (wanted <= 1) {
			return 0;
		}
		long filled = player.getOwnedCountries().stream().filter(country -> country.getTroopsCount() >= wanted).count();
		return (int) Math.max(0, card.getTerritoryCount() - filled);
	}

	/** The same random spread for a territory during the whole turn, or the bot would change target at every roll. */
	private double jitter(ClassicGameCountry target) {
		return jitterByCountry.computeIfAbsent(target.getCountry().getCode(),
			code -> (random.nextDouble() * 2.0 - 1.0) * level.getJitter());
	}

	/** Steps, across any territory, from each territory to the nearest one the objective asks for and the bot does not hold. */
	private Map<ClassicGameCountry, Integer> stepsToObjective() {
		if (stepsToObjective == null) {
			stepsToObjective = findStepsToObjective();
		}
		return stepsToObjective;
	}

	private Map<ClassicGameCountry, Integer> findStepsToObjective() {
		Map<ClassicGameCountry, Integer> steps = new HashMap<>();
		Deque<ClassicGameCountry> queue = new ArrayDeque<>();
		for (ClassicGameCountry country : game.getCountries()) {
			if (country.getOwnerCode() != playerSeq && game.objectiveInterest(me, country) > 0) {
				steps.put(country, 0);
				queue.add(country);
			}
		}
		while (!queue.isEmpty()) {
			ClassicGameCountry current = queue.poll();
			for (EClassicCountries border : CountriesBordersUtil.getBorders(current.getCountry())) {
				ClassicGameCountry neighbor = game.getCountry(border.getCode());
				if (neighbor != null && !steps.containsKey(neighbor)) {
					steps.put(neighbor, steps.get(current) + 1);
					queue.add(neighbor);
				}
			}
		}
		return steps;
	}

	/* ----- moves ----- */

	/**
	 * Walks the biggest idle stacks one step towards the nearest own territory from which
	 * they would have something to attack. A stack that already has a target stays, and so
	 * does one guarding the border of a continent the bot holds.
	 */
	private BotAction nextMoveAction() {
		if (movesAsked >= level.getMaxMoves()) {
			return BotAction.endPhase();
		}
		int stayBehind = holdsForGarrison() ? game.objectiveGarrison(me) : 1;

		List<ClassicGameCountry> stacks = new ArrayList<>(me.getOwnedCountries());
		stacks.removeIf(country -> country.getTroopsCount() <= stayBehind
			|| game.hasMovedIntoThisTurn(country.getCountry().getCode())
			|| guardsContinent(country));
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
						stack - stayBehind);
				}
			}
		}

		return BotAction.endPhase();
	}

	private boolean hasPreyFor(ClassicGameCountry country, int stack) {
		return enemyNeighbors(country).stream()
			.anyMatch(enemy -> willingToAttack(stack, enemy.getTroopsCount())
				&& attackScore(stack, enemy) > worthTheArmies());
	}

	/* ----- the board ----- */

	/** Steps, through own territories only, from each own territory to the nearest one that is a goal. */
	private Map<ClassicGameCountry, Integer> distanceTo(Predicate<ClassicGameCountry> goal) {
		Map<ClassicGameCountry, Integer> distance = new HashMap<>();
		Deque<ClassicGameCountry> queue = new ArrayDeque<>();
		for (ClassicGameCountry country : me.getOwnedCountries()) {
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
