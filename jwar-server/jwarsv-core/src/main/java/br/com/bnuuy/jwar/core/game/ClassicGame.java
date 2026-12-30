package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ADD;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_MOVE;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.validatePlayersToStart;
import static java.lang.String.format;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.domain.PendingConquestVO;
import br.com.bnuuy.jwar.core.game.domain.TurnCardVO;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import br.com.bnuuy.jwar.core.game.utils.CardExchangeState;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import br.com.bnuuy.jwar.core.game.utils.EndGameEvaluator;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ClassicGame {

	public enum MatchStatus { LOBBY, IN_PROGRESS, FINISHED }

	private final ClassicGameDist classicGameDist;

	private final Map<Integer, ClassicGamePlayer> players;
	private final Map<Integer, ClassicGameCountry> countries;
	private final Map<Integer, ClassicGameContinent> continents;
	private final Map<Integer, List<ClassicGameContinent>> continentOwners;
	private final Map<EGameColors, ClassicGamePlayer> playersByColor;

	private ClassicGameAttackResProcessor attackResProcessor;

	// Objective cards and end game evaluation
	private EndGameEvaluator endGameEvaluator;

	// Card exchange evaluator
	private ExchangeCardsEvaluator exchangeCardsEvaluator;

	// Country cards deck
	private final List<EClassicCountryCard> cardsDeck;

	/** Cards already exchanged, out of the match until the deck runs out (Manual §10.5). */
	private final List<EClassicCountryCard> discardPile;

	// Flag to track if the current player has conquered a country during their turn
	@Getter
	@Setter
	private boolean hasConqueredCountryThisTurn;

	@Getter
	private final CardExchangeState cardExchangeState;

	@Getter
	private final UUID matchId;

	@Getter
	private int qtdPlayers;

	/**
	 * Round being played, starting at 1. A round ends when the turn passes from the last
	 * player in the sequence back to the first one.
	 */
	@Getter
	@Setter
	private int round;

	@Getter
	@Setter
	private int currentPlayer;

	@Getter
	@Setter
	private int turnPhase;

	@Getter
	private MatchStatus matchStatus;

	@Getter
	private ClassicGamePlayer winner;

	/**
	 * Territories that have RECEIVED troops via the move action during the current
	 * player's move phase. Manual §8: each troop may move only once per turn —
	 * we enforce this by forbidding such territories from being a source of another
	 * move in the same phase.
	 */
	private final Set<Integer> movedTroopsInto;

	/** Conquest waiting for the attacker to say how many armies go in, or null. */
	@Getter
	private PendingConquestVO pendingConquest;


	public ClassicGame(ClassicGameDist classicGameDist) {
		this.classicGameDist = classicGameDist;
		this.countries = new HashMap<>();
		this.players = new HashMap<>();
		this.continents = new HashMap<>();
		this.continentOwners = new HashMap<>();
		this.playersByColor = new HashMap<>();
		this.cardsDeck = new ArrayList<>();
		this.discardPile = new ArrayList<>();
		this.hasConqueredCountryThisTurn = false;
		this.cardExchangeState = new CardExchangeState();
		this.round = 0;
		this.turnPhase = TURN_PHASE_ADD;
		this.matchId = UUID.randomUUID();
		this.matchStatus = MatchStatus.LOBBY;
		this.winner = null;
		this.movedTroopsInto = new HashSet<>();
	}

	public void startMatch(List<ClassicGamePlayer> lobbyPlayers) {
		validatePlayersToStart(lobbyPlayers);

		qtdPlayers = lobbyPlayers.size();

		// Reset card exchange count and prize
		cardExchangeState.reset();

		// Initialize and shuffle the country cards deck
		classicGameDist.initializeRoundCardsDeck(cardsDeck);
		discardPile.clear();

		// Initialize the end game evaluator
		endGameEvaluator = new EndGameEvaluator(continentOwners, playersByColor);

		// Initialize attack result processor
		attackResProcessor = new ClassicGameAttackResProcessor(continentOwners, discardPile);

		// Initialize the card exchange evaluator
		exchangeCardsEvaluator = new ExchangeCardsEvaluator(countries, discardPile, cardExchangeState);

		// Initialize continents using the distributor
		classicGameDist.initializeContinents(continents);

		classicGameDist.distributeSeq(players, lobbyPlayers);
		classicGameDist.distributeColors(lobbyPlayers);
		// Map players by color for objective evaluation
		playersByColor.clear();
		for (ClassicGamePlayer player : lobbyPlayers) {
			playersByColor.put(player.getColor(), player);
		}

		// Initialize, shuffle, and distribute objective cards to players
		classicGameDist.distributeObjectiveCards(lobbyPlayers);

		// Distribute countries to players with continent references
		classicGameDist.distributeCountries(countries, continents, lobbyPlayers);

		// Initialize continent ownership and continentOwners map
		classicGameDist.initializeContinentOwners(continents, continentOwners);

		matchStatus = MatchStatus.IN_PROGRESS;
		round = 1;
		currentPlayer = 1;
		startTurn();
	}

	/**
	 * Ends the current player's turn and hands the turn to the next player still in the match.
	 */
	public void turnToNextPlayer() {
		if (matchStatus != MatchStatus.IN_PROGRESS) {
			return;
		}

		// Check if the current player has won at the end of their turn
		ClassicGamePlayer currentPlayerObj = players.get(currentPlayer);
		if (hasWon(currentPlayerObj)) {
			log.info(format("Player [%s] has won the game by completing their objective at the end of their turn!",
				currentPlayerObj.getNickName()));
			finishMatch(currentPlayerObj);
			return;
		}

		currentPlayerObj.recordTurnCard(cardOfTheTurn(currentPlayerObj));

		setNextPlayer();
		startTurn();
	}

	/** Manual §9: one card per turn in which at least one territory was conquered. */
	private TurnCardVO cardOfTheTurn(ClassicGamePlayer player) {
		if (!hasConqueredCountryThisTurn) {
			return new TurnCardVO(round, TurnCardVO.EOutcome.NO_CONQUEST, null);
		}
		EClassicCountryCard card = classicGameDist.drawCardForPlayer(cardsDeck, discardPile, player);
		return new TurnCardVO(round,
			card == null ? TurnCardVO.EOutcome.HAND_FULL : TurnCardVO.EOutcome.DRAWN, card);
	}

	/**
	 * The objective only wins from {@link ClassicGameConstants#FIRST_VICTORY_ROUND} on. Completed
	 * before that, it wins at the end of the first turn of that round in which it still holds.
	 */
	private boolean hasWon(ClassicGamePlayer player) {
		return round >= ClassicGameConstants.FIRST_VICTORY_ROUND && endGameEvaluator.hasPlayerWon(player);
	}

	/**
	 * Opens the turn of the current player: back to the ADD phase with the troops of
	 * Manual §4 (territories and whole continents) waiting to be placed.
	 */
	private void startTurn() {
		hasConqueredCountryThisTurn = false;
		// New turn — reset per-turn move tracking (Manual §8)
		movedTroopsInto.clear();
		pendingConquest = null;
		this.turnPhase = TURN_PHASE_ADD;
		List<ClassicGameContinent> ownedContinents = continents.values().stream()
			.filter(continent -> continent.getGamePlayerOwner() == currentPlayer)
			.toList();
		classicGameDist.distributeRoundTroops(players.get(currentPlayer), ownedContinents);
	}

	/**
	 * Transitions the match to FINISHED with the given winner.
	 * Called from turnToNextPlayer / attack when EndGameEvaluator detects victory.
	 */
	private void finishMatch(ClassicGamePlayer winner) {
		this.winner = winner;
		this.matchStatus = MatchStatus.FINISHED;
		log.info(format("Match [%s] finished. Winner: [%s].", matchId, winner.getNickName()));
	}

	/** Moves to the next player that still owns territories; eliminated players are skipped. */
	private void setNextPlayer() {
		int next = currentPlayer;
		do {
			next = next == qtdPlayers ? 1 : next + 1;
			if (next == 1) {
				round++;
			}
		} while (next != currentPlayer && players.get(next).getOwnedCountries().isEmpty());
		currentPlayer = next;
	}

	public boolean isFirstRound() {
		return round == 1;
	}

	public ClassicGameCountry getCountry(int tgtCountry) {
		return countries.get(tgtCountry);
	}

	public ClassicGameCountry requireCountry(int countryCode) {
		ClassicGameCountry country = countries.get(countryCode);
		if (country == null) {
			throw new GameRulesException(format("Território de código [%d] não existe", countryCode));
		}
		return country;
	}

	public Collection<ClassicGameCountry> getCountries() {
		return countries.values();
	}

	public ClassicGameContinent getContinent(int tgtCont) {
		return continents.get(tgtCont);
	}

	public Collection<ClassicGameContinent> getContinents() {
		return continents.values();
	}

	public ClassicGamePlayer getPlayer(int tgtPlayer) {
		return players.get(tgtPlayer);
	}

	/** All players of the match, eliminated ones included, in playing order. */
	public List<ClassicGamePlayer> getPlayers() {
		List<ClassicGamePlayer> ordered = new ArrayList<>(players.values());
		ordered.sort(Comparator.comparingInt(ClassicGamePlayer::getPlaySeq));
		return ordered;
	}

	public long countActivePlayers() {
		return players.values().stream().filter(player -> !player.getOwnedCountries().isEmpty()).count();
	}

	/**
	 * Troops the player still has to place: the ones that may go anywhere plus the unspent
	 * bonus of every continent the player owns.
	 */
	public int getTroopsToDeploy(int playerSeq) {
		ClassicGamePlayer player = players.get(playerSeq);
		if (player == null) {
			return 0;
		}
		int continentBonus = continents.values().stream()
			.filter(continent -> continent.getGamePlayerOwner() == playerSeq)
			.mapToInt(ClassicGameContinent::getAvailableTroopsCount)
			.sum();
		return player.getAvailableTroops() + continentBonus;
	}

	/** Manual §10.2: with 5 cards in hand the player must exchange in their own turn. */
	public boolean mustExchangeCards(int playerSeq) {
		ClassicGamePlayer player = players.get(playerSeq);
		return player != null
			&& matchStatus == MatchStatus.IN_PROGRESS
			&& playerSeq == currentPlayer
			&& turnPhase == TURN_PHASE_ADD
			&& player.hasMaxCards();
	}

	/** Whether the turn the player is in already earned the card that comes at its end. */
	public boolean isCardEarned(int playerSeq) {
		ClassicGamePlayer player = players.get(playerSeq);
		return player != null
			&& matchStatus == MatchStatus.IN_PROGRESS
			&& playerSeq == currentPlayer
			&& hasConqueredCountryThisTurn
			&& !player.hasMaxCards();
	}

	/** The objective as it applies to the player right now, in PT-BR. */
	public String describeObjective(ClassicGamePlayer player) {
		if (endGameEvaluator == null) {
			EObjectiveCard objective = player.getGameObjective();
			return objective == null ? null : objective.getDescription();
		}
		return endGameEvaluator.describeObjective(player);
	}

	/** How much {@code country} matters for the player's own objective, from 0 (nothing) to 1. */
	public double objectiveInterest(ClassicGamePlayer player, ClassicGameCountry country) {
		return objectiveInterest(player, player.getGameObjective(), country);
	}

	/** Territories the player still has to conquer for the objective. */
	public int objectiveConquestsMissing(ClassicGamePlayer player) {
		return objectiveConquestsMissing(player, player.getGameObjective());
	}

	/** Armies the player's objective wants in each territory; 1 when it does not care. */
	public int objectiveGarrison(ClassicGamePlayer player) {
		return objectiveGarrison(player, player.getGameObjective());
	}

	/**
	 * The same three questions about a card that may or may not be the player's: what
	 * anybody at the table can work out from the board and the list of cards.
	 */
	public double objectiveInterest(ClassicGamePlayer player, EObjectiveCard card, ClassicGameCountry country) {
		return endGameEvaluator == null ? 0.0 : endGameEvaluator.interestIn(player, card, country);
	}

	public int objectiveConquestsMissing(ClassicGamePlayer player, EObjectiveCard card) {
		return endGameEvaluator == null ? Integer.MAX_VALUE : endGameEvaluator.conquestsMissing(player, card);
	}

	public int objectiveGarrison(ClassicGamePlayer player, EObjectiveCard card) {
		return endGameEvaluator == null ? 1 : endGameEvaluator.garrisonWanted(player, card);
	}

	/**
	 * Closes the ADD phase. In the first round the turn ends here: the manual only allows
	 * placing armies in it, attacks and moves start in the second round.
	 */
	public void endTurnAddPhase() {
		if (isFirstRound()) {
			turnToNextPlayer();
			return;
		}
		this.turnPhase = TURN_PHASE_ATTACK;
	}

	public void endTurnAttackPhase() {
		this.turnPhase = TURN_PHASE_MOVE;
	}

	public void endTurnMovePhase() {
		// Move phase is the last in a turn — advance to next player
		turnToNextPlayer();
	}

	/**
	 * Tracks that the given country received troops during the current move phase,
	 * preventing it from being a source for another move in the same turn
	 * (Manual §8 — "Um exército pode ser deslocado uma única vez").
	 */
	public void markMovedInto(int countryCode) {
		movedTroopsInto.add(countryCode);
	}

	public boolean hasMovedIntoThisTurn(int countryCode) {
		return movedTroopsInto.contains(countryCode);
	}

	/**
	 * Processes an attack between two countries.
	 *
	 * @param srcCountry the attacking country
	 * @param tgtCountry the defending country
	 * @return the result of the attack
	 */
	public AttackResultVO attack(ClassicGameCountry srcCountry, ClassicGameCountry tgtCountry) {
		ClassicGamePlayer attackingPlayer = srcCountry.getOwner();
		AttackResultVO attackRes = ClassicGameAttacker.attack(srcCountry, tgtCountry);

		// Use the instance of attackResProcessor to process the attack result
		attackResProcessor.process(attackRes, srcCountry, tgtCountry);

		// If the attack resulted in a conquest, set the flag
		if (attackRes.isConquered()) {
			hasConqueredCountryThisTurn = true;

			if (hasWon(attackingPlayer)) {
				log.info(format("Player [%s] has won the game by completing their objective after conquering [%s]!",
					attackingPlayer.getNickName(), tgtCountry.getCountry().getName()));
				finishMatch(attackingPlayer);
			} else if (countActivePlayers() == 1) {
				log.info(format("Player [%s] is the last one standing.", attackingPlayer.getNickName()));
				finishMatch(attackingPlayer);
			} else {
				openConquestChoice(attackRes, srcCountry, tgtCountry);
			}
		}

		return attackRes;
	}

	/**
	 * Manual §7: the armies that go into a conquered territory are at most the ones that
	 * took part in the last attack. The first is already in; with none left to follow it
	 * there is nothing to choose.
	 */
	private void openConquestChoice(AttackResultVO attackRes, ClassicGameCountry srcCountry,
									ClassicGameCountry tgtCountry) {
		int maxExtra = Math.min(attackRes.getAttackers().length - 1, srcCountry.getTroopsCount() - 1);
		if (maxExtra > 0) {
			pendingConquest = new PendingConquestVO(
				srcCountry.getCountry().getCode(), tgtCountry.getCountry().getCode(), maxExtra);
		}
	}

	/**
	 * Sends {@code extraTroops} more armies into the territory just conquered and closes the
	 * choice. They may complete an objective that asks for armies in every territory.
	 */
	public void occupyConquest(int extraTroops) {
		ClassicGameCountry srcCountry = requireCountry(pendingConquest.srcCountry());
		ClassicGameCountry tgtCountry = requireCountry(pendingConquest.tgtCountry());
		pendingConquest = null;
		if (extraTroops == 0) {
			return;
		}
		srcCountry.removeTroops(extraTroops);
		tgtCountry.addTroops(extraTroops);

		ClassicGamePlayer player = tgtCountry.getOwner();
		if (hasWon(player)) {
			log.info(format("Player [%s] has won the game by completing their objective after occupying [%s]!",
				player.getNickName(), tgtCountry.getCountry().getName()));
			finishMatch(player);
		}
	}

	/**
	 * Processes a card exchange for the specified player.
	 *
	 * @param player the player exchanging cards
	 * @param cardsToExchange the card codes to exchange
	 * @return the number of troops gained from the exchange
	 */
	public int exchangeCards(ClassicGamePlayer player, List<Integer> cardsToExchange) {
		// Process the card exchange using the evaluator
		return exchangeCardsEvaluator.processCardExchange(player, cardsToExchange);
	}


}
