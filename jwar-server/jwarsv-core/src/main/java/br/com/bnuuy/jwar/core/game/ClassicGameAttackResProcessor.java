package br.com.bnuuy.jwar.core.game;

import static java.lang.String.format;

import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ClassicGameAttackResProcessor {

	private static final String PLAYER_HAS_BEEN_ELIMINATED = "Player [%s] has been eliminated from the game by [%s]!";
	private static final String TRANSFER_CARDS_FROM_ELIMINATED_PLAYER =
		"Transferring [%d] cards from player [%s] to player [%s]";
	private static final String RETURN_REMAINING_CARDS_TO_DECK = "Returning [%d] remaining cards to the deck";

	private final Map<Integer, List<ClassicGameContinent>> continentOwners;
	private final List<EClassicCountryCard> cardsDeck;

	public ClassicGameAttackResProcessor(Map<Integer, List<ClassicGameContinent>> continentOwners,
										 List<EClassicCountryCard> cardsDeck) {
		this.continentOwners = continentOwners;
		this.cardsDeck = cardsDeck;
	}

	public AttackResultVO process(AttackResultVO result, ClassicGameCountry srcCountry, ClassicGameCountry tgtCountry) {
		// The conquest below changes the owner of the target, so both sides are read first.
		ClassicGamePlayer attackingPlayer = srcCountry.getOwner();
		ClassicGamePlayer defendingPlayer = tgtCountry.getOwner();

		implyDmg(result, srcCountry, tgtCountry);
		if (!result.isConquered()) {
			return result;
		}

		conquer(result, srcCountry, tgtCountry, attackingPlayer);

		if (defendingPlayer.getOwnedCountries().isEmpty()) {
			log.info(format(PLAYER_HAS_BEEN_ELIMINATED, defendingPlayer.getNickName(), attackingPlayer.getNickName()));
			result.setPlayerDestroyed(true);
			defendingPlayer.markEliminatedBy(attackingPlayer);
			transferCardsFromDefeatedPlayer(defendingPlayer, attackingPlayer);
		}

		return result;
	}

	/**
	 * Transfers cards from a defeated player to the attacking player.
	 * If the attacking player would exceed the maximum number of cards,
	 * only transfers enough cards to reach the maximum, and returns the rest to the deck.
	 *
	 * @param defeatedPlayer the player who was defeated
	 * @param attackingPlayer the player who defeated them
	 */
	private void transferCardsFromDefeatedPlayer(ClassicGamePlayer defeatedPlayer, ClassicGamePlayer attackingPlayer) {
		List<EClassicCountryCard> defeatedPlayerCards = defeatedPlayer.getCards();

		if (defeatedPlayerCards.isEmpty()) {
			return;
		}

		log.info(format(TRANSFER_CARDS_FROM_ELIMINATED_PLAYER,
			defeatedPlayerCards.size(), defeatedPlayer.getNickName(), attackingPlayer.getNickName()));

		int availableSlots = ClassicGameConstants.MAX_CARDS - attackingPlayer.getCardCount();
		int cardsToTransfer = Math.min(availableSlots, defeatedPlayerCards.size());

		for (int i = 0; i < cardsToTransfer; i++) {
			attackingPlayer.addCard(defeatedPlayerCards.remove(0));
		}

		if (!defeatedPlayerCards.isEmpty()) {
			log.info(format(RETURN_REMAINING_CARDS_TO_DECK, defeatedPlayerCards.size()));
			cardsDeck.addAll(defeatedPlayerCards);
			defeatedPlayerCards.clear();
		}

		defeatedPlayer.updateCanExchangeCards(false);
		attackingPlayer.updateCanExchangeCards(
			ExchangeCardsEvaluator.canPlayerExchangeCards(attackingPlayer.getCards()));
	}

	private void conquer(AttackResultVO result, ClassicGameCountry srcCountry, ClassicGameCountry tgtCountry,
						 ClassicGamePlayer attackingPlayer) {
		tgtCountry.changeOwner(attackingPlayer, srcCountry.getPlayerColor());

		// Manual §7: transfer attacker dice count troops into the conquered country.
		// The maximum equals the number of dice used in the last attack; minimum is 1.
		// Default to the maximum so the conquered territory never sits at 0 troops.
		int troopsToMove = Math.max(1, result.getAttackers() == null ? 1 : result.getAttackers().length);
		troopsToMove = Math.min(troopsToMove, srcCountry.getTroopsCount() - 1);
		if (troopsToMove < 1) {
			troopsToMove = 1; // last-ditch: never leave conquered country at 0
		}
		srcCountry.removeTroops(troopsToMove);
		tgtCountry.addTroops(troopsToMove);

		ClassicGameContinent continent = tgtCountry.getContinent();
		continent.checkAndUpdateOwnership();
		updateContinentOwnership(continent);
	}

	private void implyDmg(AttackResultVO result, ClassicGameCountry srcCountry, ClassicGameCountry tgtCountry) {
		srcCountry.removeTroops(result.getSrcCountryLoss());
		tgtCountry.removeTroops(result.getTargetCountryLoss());
		if (tgtCountry.getTroopsCount() < 1) {
			result.setConquered(true);
		}
	}

	/**
	 * Updates the continentOwners map when a continent's ownership changes
	 */
	private void updateContinentOwnership(ClassicGameContinent continent) {
		// First remove the continent from any player's list
		for (List<ClassicGameContinent> playerContinents : continentOwners.values()) {
			playerContinents.remove(continent);
		}

		// Then add it to the new owner's list if it has an owner
		int ownerCode = continent.getGamePlayerOwner();
		if (ownerCode > 0) {
			continentOwners.computeIfAbsent(ownerCode, k -> new ArrayList<>()).add(continent);
		}
	}
}
