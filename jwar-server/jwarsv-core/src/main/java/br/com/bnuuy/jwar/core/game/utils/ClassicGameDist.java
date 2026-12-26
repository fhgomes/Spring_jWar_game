package br.com.bnuuy.jwar.core.game.utils;

import static br.com.bnuuy.jwar.core.game.utils.ShufflerUtil.shuffleColors;
import static br.com.bnuuy.jwar.core.game.utils.ShufflerUtil.shuffleCountries;
import static br.com.bnuuy.jwar.core.game.utils.ShufflerUtil.shufflePlayers;
import static java.lang.String.format;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.ClassicGameConstants;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ClassicGameDist {

	private static final int MIN_ROUND_TROOPS = 3;

	private static final String PLAYER_POSITION =
		"Player: [%s] will play in position: [%s]";

	private static final String PLAYER_COLOR =
		"Player: [%s] will play as color: [%s]";

	private static final String PLAYER_COUNTRY =
		"Player: [%s] has earned the country: [%s]";

	private static final String CARDS_DECK_INITIALIZED =
		"Country cards deck initialized and shuffled with [%d] cards";

	private static final String CANNOT_DRAW_EMPTY_DECK =
		"Cannot draw card: deck is empty";

	private static final String CANNOT_DRAW_MAX_CARDS =
		"[Ignored] Cannot draw card: player [%s] already has the maximum number of cards";

	private static final String PLAYER_DREW_CARD =
		"Player [%s] drew card for country [%s]";

	private static final String CARDS_RETURNED_TO_DECK =
		"Returned [%d] cards to the deck and shuffled.";

	private static final String PLAYER_EXCHANGED_CARDS =
		"Player [%s] exchanged [%d] cards for [%d] troops (exchange #[%d]).";

	private static final String PLAYER_BONUS_TROOPS =
		"Player [%s] received [%d] bonus troops for owning country [%s] from exchanged card";

	private static final String OBJECTIVE_CARDS_INITIALIZED =
		"Objective cards deck initialized and shuffled with [%d] cards";

	private static final String CANNOT_DISTRIBUTE_OBJECTIVES =
		"Cannot distribute objective cards: deck is empty";

	private static final String PLAYER_ASSIGNED_OBJECTIVE =
		"Player [%s] assigned objective: [%s]";


	public ClassicGameDist() {
	}

	public void distributeSeq(Map<Integer, ClassicGamePlayer> gamePlayers, List<ClassicGamePlayer> players) {
		List<ClassicGamePlayer> shufledPlayers = shufflePlayers(players);

		for (int i = 0; i < shufledPlayers.size(); i++) {
			int assignPlaySeq = i + 1;
			ClassicGamePlayer player = shufledPlayers.get(i);
			player.setPlaySeq(assignPlaySeq);
			gamePlayers.put(assignPlaySeq, player);

			log.info(format(PLAYER_POSITION, player.getNickName(), player.getPlaySeq()));
		}
	}

	/**
	 * A colour chosen before the match (in the room) is kept; only players without one
	 * draw from the colours nobody picked.
	 */
	public void distributeColors(List<ClassicGamePlayer> players) {
		List<EGameColors> freeColors = shuffleColors();
		players.forEach(player -> freeColors.remove(player.getColor()));

		for (ClassicGamePlayer player : players) {
			if (player.getColor() == null) {
				player.setColor(freeColors.remove(0));
			}
			log.info(format(PLAYER_COLOR, player.getNickName(), player.getColor().getName()));
		}
	}

	public void initializeContinents(Map<Integer, ClassicGameContinent> continents) {
		// Initialize continents
		for (EClassicContinents continentEnum : EClassicContinents.values()) {
			ClassicGameContinent continent = new ClassicGameContinent(continentEnum);
			continents.put(continentEnum.getCode(), continent);
		}
	}

	public void distributeCountries(Map<Integer, ClassicGameCountry> gameCountries,
									Map<Integer, ClassicGameContinent> continents,
									List<ClassicGamePlayer> players) {
		List<ClassicGamePlayer> sortedPlayers = new ArrayList<>(players);
		sortedPlayers.sort(Comparator.comparingInt(ClassicGamePlayer::getPlaySeq));
		List<EClassicCountries> shuffledCountries = shuffleCountries();

		int distributed = 0;
		int ip = sortedPlayers.size()-1;

		for (int ic = 0; ic < shuffledCountries.size(); ic++) {
			EClassicCountries unassignedCountry = shuffledCountries.get(ic);
			ClassicGamePlayer player = sortedPlayers.get(ip);

			// Get the continent for this country
			ClassicGameContinent continent = continents.get(unassignedCountry.getContinent().getCode());

			// Create the country with its continent
			ClassicGameCountry gameCountry =
				new ClassicGameCountry(unassignedCountry, continent, player, player.getColor());

			// Add the country to the player and to the game's countries map
			player.earnCountry(gameCountry);
			gameCountries.put(gameCountry.getCountry().getCode(), gameCountry);

			// Add the country to its continent
			continent.addCountry(gameCountry);

			distributed++;

			log.info(format(PLAYER_COUNTRY, player.getNickName(), gameCountry.getCountry().getName()));
			if (distributed == shuffledCountries.size()) {
				return;
			}
			if (ip == 0) {
				ip = sortedPlayers.size()-1;
			} else {
				ip--;
			}
		}
	}

	/**
	 * Manual §4: half the owned territories (never less than 3) to place anywhere, plus the
	 * bonus of every whole continent, which goes to that continent's own pool.
	 *
	 * @param classicGameContinents the continents the player owns entirely; null when none
	 */
	public void distributeRoundTroops(ClassicGamePlayer player, List<ClassicGameContinent> classicGameContinents) {
		int troopsNewRound = Math.max(MIN_ROUND_TROOPS, player.getOwnedCountries().size() / 2);
		player.addTroops(troopsNewRound);
		if (classicGameContinents != null) {
			classicGameContinents.forEach(ClassicGameContinent::addRoundTroops);
		}
	}

	/**
	 * Initializes the continentOwners map based on the current continent ownership
	 */
	public void initializeContinentOwners(Map<Integer, ClassicGameContinent> continents,
										 Map<Integer, List<ClassicGameContinent>> continentOwners) {
		// Clear the map first
		continentOwners.clear();

		// Update continent ownership and track in continentOwners map
		for (ClassicGameContinent continent : continents.values()) {
			continent.checkAndUpdateOwnership();

			// Update continentOwners map
			int ownerCode = continent.getGamePlayerOwner();
			if (ownerCode > 0) {
				if (!continentOwners.containsKey(ownerCode)) {
					continentOwners.put(ownerCode, new ArrayList<>());
				}
				continentOwners.get(ownerCode).add(continent);
			}
		}
	}

	/**
	 * Initializes and shuffles the country cards deck.
	 *
	 * @param cardsDeck the deck to initialize and shuffle
	 */
	public void initializeRoundCardsDeck(List<EClassicCountryCard> cardsDeck) {
		// Clear the deck first
		cardsDeck.clear();

		// Add all country cards to the deck
		cardsDeck.addAll(Arrays.asList(EClassicCountryCard.values()));

		// Shuffle the deck
		Collections.shuffle(cardsDeck);

		log.info(format(CARDS_DECK_INITIALIZED, cardsDeck.size()));
	}

	/**
	 * Draws a card from the deck and gives it to the player.
	 * If the deck is empty, it throws a GameRulesException.
	 * If the player already has the maximum number of cards, it throws a GameRulesException.
	 *
	 * @param cardsDeck the deck to draw from
	 * @param player the player to give the card to
	 * @return true when a card was drawn; false when the player's hand is already full
	 * @throws GameRulesException if the deck is empty
	 */
	public boolean drawCardForPlayer(List<EClassicCountryCard> cardsDeck, ClassicGamePlayer player) {
		if (cardsDeck.isEmpty()) {
			log.info(format(CANNOT_DRAW_EMPTY_DECK));
			throw new GameRulesException(CANNOT_DRAW_EMPTY_DECK);
		}

		if (player.hasMaxCards()) {
			log.info(format(CANNOT_DRAW_MAX_CARDS, player.getNickName()));
			return false;
		}

		EClassicCountryCard card = cardsDeck.remove(0);
		player.addCard(card);

		// Update the player's canExchangeCards flag
		boolean canExchange = CardExchangeEvaluator.canPlayerExchangeCards(player.getCards());
		player.updateCanExchangeCards(canExchange);

		log.info(format(PLAYER_DREW_CARD, player.getNickName(), card.getCountry().getName()));
		return true;
	}

	/**
	 * Returns the specified cards to the deck and shuffles the deck.
	 *
	 * @param cardsDeck the deck to return the cards to
	 * @param cards the cards to return to the deck
	 */
	public void returnCardsToDeckAndShuffle(List<EClassicCountryCard> cardsDeck, List<EClassicCountryCard> cards) {
		if (cards != null && !cards.isEmpty()) {
			cardsDeck.addAll(cards);
			Collections.shuffle(cardsDeck);
			log.info(format(CARDS_RETURNED_TO_DECK, cards.size()));
		}
	}

	/**
	 * Processes a card exchange for the specified player.
	 * Adds bonus troops for countries owned by the player and removes the cards from the player's hand.
	 *
	 * @param player the player exchanging cards
	 * @param cardsToExchange the cards to exchange
	 * @param countries the map of countries in the game
	 * @param cardsDeck the deck to return the cards to
	 * @param cardExchangeState the number of card exchanges and current exchange prize so far
	 */
	public void processCardExchange(ClassicGamePlayer player, List<EClassicCountryCard> cardsToExchange,
									Map<Integer, ClassicGameCountry> countries, List<EClassicCountryCard> cardsDeck,
									CardExchangeState cardExchangeState) {
		// Add troops to the player
		player.addTroops(cardExchangeState.getCurrentPrize());

		// Add bonus troops for countries owned by the player
		for (EClassicCountryCard card : cardsToExchange) {
			EClassicCountries cardCountry = card.getCountry();
			ClassicGameCountry gameCountry = countries.get(cardCountry.getCode());

			// If the player owns the country on the card, add bonus troops to that country
			if (gameCountry != null && gameCountry.getOwner() == player) {
				gameCountry.addTroops(ClassicGameConstants.COUNTRY_BONUS_TROOPS);
				log.info(format(PLAYER_BONUS_TROOPS, player.getNickName(),
					ClassicGameConstants.COUNTRY_BONUS_TROOPS, gameCountry.getCountry().getName()));
			}
		}

		// Remove the cards from the player's hand
		player.removeExchangedCards(cardsToExchange);

		// Return the cards to the deck and shuffle
		returnCardsToDeckAndShuffle(cardsDeck, cardsToExchange);

		log.info(format(PLAYER_EXCHANGED_CARDS, player.getNickName(),
			cardsToExchange.size(), cardExchangeState.getCurrentPrize(), cardExchangeState.getExchangeCount()));

		cardExchangeState.incrementExchangeCount();
	}

	/**
	 * Initializes, shuffles, and distributes objective cards to players.
	 * This method combines initializeAndShuffleObjectiveCardsDeck and distributeObjectiveCards.
	 *
	 * @param players the players to distribute cards to
	 */
	public void distributeObjectiveCards(List<ClassicGamePlayer> players) {
		List<EObjectiveCard> objectiveCardsDeck = initializeObjectiveCardsDeck();

		// Manual §2.2: objectives about armies that are not in the match leave the draw.
		Set<EGameColors> colorsInMatch = new HashSet<>();
		players.forEach(player -> colorsInMatch.add(player.getColor()));
		objectiveCardsDeck.removeIf(card -> card.getTargetPlayerColor() != null
			&& !colorsInMatch.contains(card.getTargetPlayerColor()));

		if (objectiveCardsDeck.isEmpty()) {
			log.info(format(CANNOT_DISTRIBUTE_OBJECTIVES));
			throw new GameRulesException(CANNOT_DISTRIBUTE_OBJECTIVES);
		}

		// Distribute one objective card to each player
		for (ClassicGamePlayer player : players) {
			EObjectiveCard card = objectiveCardsDeck.remove(0);
			player.assignObjective(card);
			log.info(format(PLAYER_ASSIGNED_OBJECTIVE, player.getNickName(), card.getDescription()));
		}
	}

	/**
	 * Initializes and shuffles the objective cards deck.
	 *
	 * @return objectiveCardsDeck the deck initialized and shuffled
	 */
	private List<EObjectiveCard> initializeObjectiveCardsDeck() {
		// Add all objective cards to the deck
		List<EObjectiveCard> objectiveCardsDeck = new ArrayList<>(List.of(EObjectiveCard.values()));

		// Shuffle the deck
		Collections.shuffle(objectiveCardsDeck);

		return objectiveCardsDeck;
	}
}
