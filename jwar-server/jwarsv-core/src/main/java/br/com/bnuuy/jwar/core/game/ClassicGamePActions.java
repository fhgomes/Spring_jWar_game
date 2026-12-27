package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.continentHasAvailableTroopsToAdd;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.countryCanBeTarget;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.countryHasAttackTroops;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isAddPhase;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isAttackPhase;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isContinentOwner;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isCountryOwner;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isMatchInProgress;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isMovePhase;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isMyTurn;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isNotFirstRound;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.isPositiveQuantity;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.noConquestPending;
import static br.com.bnuuy.jwar.core.game.utils.ClassicGameValidator.playerHasAvailableTroopsToAdd;
import static java.lang.String.format;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.domain.PendingConquestVO;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import java.util.Arrays;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ClassicGamePActions {

	private final ClassicGame classicGame;

	public ClassicGamePActions(ClassicGame classicGame) {
		this.classicGame = classicGame;
	}

	/**
	 * Attacks a bordering enemy territory with as many dice as the source allows.
	 *
	 * @return the outcome, dice included
	 * @throws GameRulesException if validation fails
	 */
	public AttackResultVO attack(int srcPlayer, int srcCountryId, int tgtCountryId) {
		isMyTurnInProgress(srcPlayer);
		isNotFirstRound(classicGame.isFirstRound());
		isAttackPhase(classicGame.getTurnPhase());
		noConquestPending(classicGame);

		ClassicGameCountry srcCountry = classicGame.requireCountry(srcCountryId);
		isCountryOwner(srcPlayer, srcCountry);
		countryHasAttackTroops(srcCountry);

		ClassicGameCountry tgtCountry = classicGame.requireCountry(tgtCountryId);
		countryCanBeTarget(srcCountry, tgtCountry);

		AttackResultVO attackRes = classicGame.attack(srcCountry, tgtCountry);

		log.info("Attack rolled: "+ Arrays.toString(attackRes.getAttackers()));
		log.info("Defense rolled: "+ Arrays.toString(attackRes.getDefense()));

		return attackRes;
	}

	public void endCurrentTurnAttackPhase(int srcPlayer) {
		isMyTurnInProgress(srcPlayer);
		isAttackPhase(classicGame.getTurnPhase());
		noConquestPending(classicGame);
		classicGame.endTurnAttackPhase();
	}

	/**
	 * Says how many more armies follow the first one into the territory just conquered
	 * (Manual §7). Nothing else can be done in the turn before this.
	 *
	 * @param extraTroops from 0 (only the occupation army stays there) to the maximum of
	 *                    {@link ClassicGame#getPendingConquest()}
	 * @throws GameRulesException if there is no conquest to occupy or the number is out of range
	 */
	public void occupyConquest(int srcPlayer, int extraTroops) {
		isMyTurnInProgress(srcPlayer);
		PendingConquestVO conquest = classicGame.getPendingConquest();
		if (conquest == null) {
			throw new GameRulesException("Não há território recém-conquistado esperando exércitos");
		}
		if (extraTroops < 0 || extraTroops > conquest.maxExtra()) {
			throw new GameRulesException(format(
				"Só dá para levar de 0 a %d exército(s) a mais para o território conquistado", conquest.maxExtra()));
		}
		classicGame.occupyConquest(extraTroops);
	}

	/**
	 * Closes the ADD phase. Every received army must be on the board first, and a hand of
	 * 5 cards must be exchanged before (Manual §4 and §10.2).
	 */
	public void endCurrentTurnAddPhase(int srcPlayer) {
		isMyTurnInProgress(srcPlayer);
		isAddPhase(classicGame.getTurnPhase());

		if (classicGame.mustExchangeCards(srcPlayer)) {
			throw new GameRulesException("Com 5 cartas na mão é obrigatório trocar 3 delas antes de continuar");
		}
		int troopsToDeploy = classicGame.getTroopsToDeploy(srcPlayer);
		if (troopsToDeploy > 0) {
			throw new GameRulesException(format("Ainda há %d exército(s) para colocar no tabuleiro", troopsToDeploy));
		}

		classicGame.endTurnAddPhase();
	}

	public void endCurrentTurnMovePhase(int srcPlayer) {
		isMyTurnInProgress(srcPlayer);
		isMovePhase(classicGame.getTurnPhase());
		classicGame.endTurnMovePhase();
	}

	/**
	 * Moves troops between two contiguous own territories during the MOVE phase.
	 * Manual §8: source must keep at least 1 occupation troop; each troop may be
	 * moved only once per turn (territories that received troops cannot then be sources).
	 *
	 * @param srcPlayer the acting player
	 * @param srcCountryId source country code
	 * @param tgtCountryId target country code
	 * @param qtdTroops number of troops to move (>= 1)
	 * @throws GameRulesException if validation fails
	 */
	public void moveTroops(int srcPlayer, int srcCountryId, int tgtCountryId, int qtdTroops) {
		isMyTurnInProgress(srcPlayer);
		isNotFirstRound(classicGame.isFirstRound());
		isMovePhase(classicGame.getTurnPhase());

		if (qtdTroops < 1) {
			throw new GameRulesException("Quantidade de tropas a mover deve ser maior que zero");
		}
		if (srcCountryId == tgtCountryId) {
			throw new GameRulesException("Origem e destino do movimento devem ser diferentes");
		}

		ClassicGameCountry srcCountry = classicGame.requireCountry(srcCountryId);
		ClassicGameCountry tgtCountry = classicGame.requireCountry(tgtCountryId);
		isCountryOwner(srcPlayer, srcCountry);
		isCountryOwner(srcPlayer, tgtCountry);

		if (!CountriesBordersUtil.hasBorder(srcCountry.getCountry(), tgtCountry.getCountry())) {
			throw new GameRulesException("Não é possível mover tropas entre territórios não contíguos");
		}

		if (srcCountry.getTroopsCount() - qtdTroops < 1) {
			throw new GameRulesException("É preciso manter ao menos 1 exército de ocupação no território de origem");
		}

		if (classicGame.hasMovedIntoThisTurn(srcCountryId)) {
			throw new GameRulesException(
				"Um exército pode ser deslocado uma única vez no mesmo turno (Manual §8)");
		}

		srcCountry.removeTroops(qtdTroops);
		tgtCountry.addTroops(qtdTroops);
		classicGame.markMovedInto(tgtCountryId);

		log.info(format("Player [%d] moved [%d] troops from [%d] to [%d]",
			srcPlayer, qtdTroops, srcCountryId, tgtCountryId));
	}

	/**
	 * Places troops on an own territory during the ADD phase. When the territory belongs
	 * to a continent the player owns entirely, the bonus of that continent is spent first
	 * (those armies may only go there, Manual §4.2) and the rest comes from the armies
	 * that may go anywhere.
	 *
	 * @throws GameRulesException if validation fails
	 */
	public void placeTroops(int srcPlayer, int qtdTroops, int tgtCountry) {
		isMyTurnInProgress(srcPlayer);
		isAddPhase(classicGame.getTurnPhase());
		isPositiveQuantity(qtdTroops);

		ClassicGameCountry country = classicGame.requireCountry(tgtCountry);
		isCountryOwner(srcPlayer, country);

		ClassicGamePlayer player = classicGame.getPlayer(srcPlayer);
		ClassicGameContinent continent = country.getContinent();
		int continentPool = continent.getGamePlayerOwner() == srcPlayer ? continent.getAvailableTroopsCount() : 0;
		int fromContinent = Math.min(qtdTroops, continentPool);
		int fromPlayer = qtdTroops - fromContinent;

		if (player.getAvailableTroops() < fromPlayer) {
			int boundElsewhere =
				classicGame.getTroopsToDeploy(srcPlayer) - player.getAvailableTroops() - continentPool;
			if (boundElsewhere > 0) {
				throw new GameRulesException(format(
					"Não é possível adicionar tropas: %d exército(s) restante(s) são bônus de continente e só "
						+ "podem ser colocados no próprio continente", boundElsewhere));
			}
			playerHasAvailableTroopsToAdd(player, fromPlayer);
		}

		continent.deduceTroops(fromContinent);
		player.deduceTroops(fromPlayer);
		country.addTroops(qtdTroops);
	}

	public void addTroops(int srcPlayer, int qtdTroops, int tgtCountry) {
		isMyTurnInProgress(srcPlayer);
		isAddPhase(classicGame.getTurnPhase());
		isPositiveQuantity(qtdTroops);

		ClassicGameCountry country = classicGame.requireCountry(tgtCountry);
		isCountryOwner(srcPlayer, country);

		ClassicGamePlayer player = classicGame.getPlayer(srcPlayer);
		playerHasAvailableTroopsToAdd(player, qtdTroops);

		player.deduceTroops(qtdTroops);
		country.addTroops(qtdTroops);
	}

	public void addContinentTroops(int srcPlayer, int qtdTroops, int tgtCountry) {
		isMyTurnInProgress(srcPlayer);
		isAddPhase(classicGame.getTurnPhase());
		isPositiveQuantity(qtdTroops);

		ClassicGameCountry country = classicGame.requireCountry(tgtCountry);
		isCountryOwner(srcPlayer, country);

		ClassicGameContinent continent = country.getContinent();
		isContinentOwner(srcPlayer, continent);
		continentHasAvailableTroopsToAdd(continent, qtdTroops);

		continent.deduceTroops(qtdTroops);
		country.addTroops(qtdTroops);
	}

	/**
	 * Exchanges cards for troops during the add phase.
	 * The player must hand in exactly 3 cards forming a valid combination
	 * (3 of the same shape or 3 different shapes).
	 *
	 * @param srcPlayer the player exchanging cards
	 * @param countryCodes the country codes of the cards to exchange
	 * @return the troops received for the exchange (bonus on owned territories not included)
	 * @throws GameRulesException if the exchange is invalid
	 */
	public int exchangeCards(int srcPlayer, List<Integer> countryCodes) {
		isMyTurnInProgress(srcPlayer);
		isAddPhase(classicGame.getTurnPhase());

		ClassicGamePlayer player = classicGame.getPlayer(srcPlayer);

		ExchangeCardsEvaluator.validateExchange(player, countryCodes);

		int troopsGained = classicGame.exchangeCards(player, countryCodes);
		log.info(format("Player [%s] exchanged cards for [%d] troops", player.getNickName(), troopsGained));
		return troopsGained;
	}

	private void isMyTurnInProgress(int srcPlayer) {
		isMatchInProgress(classicGame.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS);
		isMyTurn(srcPlayer, classicGame.getCurrentPlayer());
	}

}
