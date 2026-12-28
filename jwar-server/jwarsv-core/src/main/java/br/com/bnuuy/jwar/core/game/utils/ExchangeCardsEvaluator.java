package br.com.bnuuy.jwar.core.game.utils;

import static java.lang.String.format;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.ClassicGameConstants;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.ECardShape;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

/**
 * Evaluator for card exchanges in the Classic War game.
 * Handles the rules for exchanging cards, calculating troop bonuses,
 * and processing card exchanges.
 */
@Slf4j
public class ExchangeCardsEvaluator {

    private static final int EXCHANGE_SIZE = 3;
    private static final String CARDS_PUT_ASIDE = "Put [%d] cards aside.";
    private static final String PLAYER_EXCHANGED_CARDS = "Player [%s] exchanged [%d] cards for [%d] troops (exchange #[%d]).";
    private static final String PLAYER_BONUS_TROOPS = "Player [%s] received [%d] bonus troops for owning country [%s] from exchanged card";

    private final Map<Integer, ClassicGameCountry> countries;
    private final List<EClassicCountryCard> discardPile;
    private final CardExchangeState cardExchangeState;

    /**
     * Creates a new ExchangeCardsEvaluator.
     *
     * @param countries the map of countries in the game
     * @param discardPile where the exchanged cards wait until the deck runs out (Manual §10.5)
     * @param cardExchangeState the state object tracking exchange count and prize
     */
    public ExchangeCardsEvaluator(Map<Integer, ClassicGameCountry> countries,
                                 List<EClassicCountryCard> discardPile,
                                 CardExchangeState cardExchangeState) {
        this.countries = countries;
        this.discardPile = discardPile;
        this.cardExchangeState = cardExchangeState;
    }

    /**
     * Processes a card exchange for the specified player.
     * Adds troops to the player based on the current exchange prize,
     * adds bonus troops for countries owned by the player,
     * removes the cards from the player's hand, and puts them aside.
     *
     * @param player the player exchanging cards
     * @param cardCodes the card codes to exchange
     * @return the number of troops gained from the exchange
     */
    public int processCardExchange(ClassicGamePlayer player, List<Integer> cardCodes) {
        // Get the current prize and increment the exchange count
        int troopsGained = cardExchangeState.incrementExchangeCount();

        // Add troops to the player
        player.addTroops(troopsGained);

		List<EClassicCountryCard> exchangedCards = new ArrayList<>();
		for (Integer cardCode : cardCodes) {
			EClassicCountryCard card = EClassicCountryCard.getByCode(cardCode);
			exchangedCards.add(card);

            // A joker has no country: its code is not on the board
            ClassicGameCountry gameCountry = countries.get(card.getCode());

            // If the player owns the country on the card, add bonus troops to that country
            if (gameCountry != null && gameCountry.getOwner() == player) {
                gameCountry.addTroops(ClassicGameConstants.COUNTRY_BONUS_TROOPS);
                log.info(format(PLAYER_BONUS_TROOPS, player.getNickName(),
                    ClassicGameConstants.COUNTRY_BONUS_TROOPS, gameCountry.getCountry().getName()));
            }
        }

        // Remove the cards from the player's hand
        player.removeExchangedCards(exchangedCards);

        discardPile.addAll(exchangedCards);
        log.info(format(CARDS_PUT_ASIDE, exchangedCards.size()));

        log.info(format(PLAYER_EXCHANGED_CARDS, player.getNickName(),
            exchangedCards.size(), troopsGained, cardExchangeState.getExchangeCount()));

        return troopsGained;
    }

    /**
     * Checks if the given cards can be exchanged.
     * Valid combinations are:
     * - 3 cards of the same shape
     * - 3 cards of different shapes
     * A joker counts as whatever shape is missing (Manual §10.4).
     *
     * @param cards the cards to check
     * @return true if the cards can be exchanged, false otherwise
     */
    public static boolean playerExchangeAvailable(List<EClassicCountryCard> cards) {
        if (cards == null || cards.size() != EXCHANGE_SIZE) {
            return false;
        }
        List<ECardShape> shapes = cards.stream()
            .filter(card -> !card.isJoker())
            .map(EClassicCountryCard::getShape)
            .toList();
        long distinct = shapes.stream().distinct().count();
        return distinct <= 1 || distinct == shapes.size();
    }

    /**
     * Validates that the given cards can be exchanged.
     * Throws a GameRulesException if the cards cannot be exchanged.
     *
     * @param player the cards to validate
     * @param cardCodes the cards codes to validate
     * @throws GameRulesException if the cards cannot be exchanged
     */
    public static void validateExchange(ClassicGamePlayer player, List<Integer> cardCodes) {
		if (cardCodes == null || cardCodes.size() != EXCHANGE_SIZE
			|| new HashSet<>(cardCodes).size() != EXCHANGE_SIZE) {
			throw new GameRulesException("A troca exige exatamente 3 cartas diferentes");
		}

		List<EClassicCountryCard> cards = new ArrayList<>();
		for (Integer cardCode : cardCodes) {
			EClassicCountryCard card = EClassicCountryCard.getByCode(cardCode);
			if (!player.getCards().contains(card)) {
				throw new GameRulesException("Você não tem esta carta: " + card.getName());
			}
			cards.add(card);
		}

        if (!playerExchangeAvailable(cards)) {
            throw new GameRulesException(
				"Combinação inválida: a troca exige 3 cartas com figuras iguais ou 3 com figuras diferentes");
        }
    }

    /**
     * Picks three cards of the hand that form a valid exchange, keeping the jokers for later
     * whenever the other cards are enough.
     *
     * @param playerCards the player's hand
     * @return the codes of the three cards, or an empty list when no exchange is possible
     */
    public static List<Integer> findExchangeableCards(List<EClassicCountryCard> playerCards) {
        if (playerCards == null) {
            return List.of();
        }
        List<EClassicCountryCard> best = List.of();
        long fewestJokers = Long.MAX_VALUE;
        for (int i = 0; i < playerCards.size(); i++) {
            for (int j = i + 1; j < playerCards.size(); j++) {
                for (int k = j + 1; k < playerCards.size(); k++) {
                    List<EClassicCountryCard> trio = List.of(playerCards.get(i), playerCards.get(j), playerCards.get(k));
                    long jokers = trio.stream().filter(EClassicCountryCard::isJoker).count();
                    if (jokers < fewestJokers && playerExchangeAvailable(trio)) {
                        best = trio;
                        fewestJokers = jokers;
                    }
                }
            }
        }
        return best.stream().map(EClassicCountryCard::getCode).toList();
    }

    /**
     * Checks if a player can exchange any combination of their cards.
     *
     * @param playerCards the player's cards
     * @return true if the player can exchange cards, false otherwise
     */
    public static boolean canPlayerExchangeCards(List<EClassicCountryCard> playerCards) {
        return !findExchangeableCards(playerCards).isEmpty();
    }
}
