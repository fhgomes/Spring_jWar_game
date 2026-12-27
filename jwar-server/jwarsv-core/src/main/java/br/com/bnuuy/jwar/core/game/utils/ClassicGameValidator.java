package br.com.bnuuy.jwar.core.game.utils;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ADD;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_MOVE;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import java.util.HashSet;
import java.util.List;

public class ClassicGameValidator {

	private static final String NOT_ENOUGH_TROOPS_IN_CONTINENT =
		"Não é possível adicionar tropas, excede o bônus disponível do continente";


	private ClassicGameValidator() {}

	public static void validatePlayersToStart(List<ClassicGamePlayer> players) {
		if (players == null || players.isEmpty() || players.size() < 3) {
			throw new GameRulesException("Não é possível iniciar um jogo clássico com menos de 3 players");
		}

		if (players.size() > 6) {
			throw new GameRulesException("Não é possível iniciar um jogo clássico com mais de 6 players");
		}

		if (new HashSet<>(players).size() != players.size()) {
			throw new GameRulesException("Não é possível iniciar um jogo clássico jogadores repetidos");
		}
	}

	public static void isCountryOwner(int srcPlayer, ClassicGameCountry classicGameCountry) {
		if (classicGameCountry.getOwnerCode() != srcPlayer) {
			throw new GameRulesException(String.format(
				"Não é possível executar a ação, o território %s não pertence a você",
				classicGameCountry.getCountry().getName()));
		}
	}

	public static void isContinentOwner(int srcPlayer, ClassicGameContinent continent) {
		if (continent.getGamePlayerOwner() != srcPlayer) {
			throw new GameRulesException(String.format(
				"O bônus de %s só pode ser colocado por quem domina o continente inteiro",
				continent.getContinent().getName()));
		}
	}

	public static void isMatchInProgress(boolean inProgress) {
		if (!inProgress) {
			throw new GameRulesException("A partida não está em andamento");
		}
	}

	public static void isNotFirstRound(boolean firstRound) {
		if (firstRound) {
			throw new GameRulesException("Na primeira rodada só é permitido colocar exércitos");
		}
	}

	/** Manual §7: the armies go into a conquered territory before anything else happens. */
	public static void noConquestPending(ClassicGame game) {
		if (game.getPendingConquest() != null) {
			throw new GameRulesException(String.format("Antes de continuar, escolha quantos exércitos ficam em %s",
				game.requireCountry(game.getPendingConquest().tgtCountry()).getCountry().getName()));
		}
	}

	public static void isPositiveQuantity(int qtdTroops) {
		if (qtdTroops < 1) {
			throw new GameRulesException("A quantidade de exércitos deve ser maior que zero");
		}
	}

	public static void playerHasAvailableTroopsToAdd(ClassicGamePlayer player, int qtdTroops) {
		if (player.getAvailableTroops() < qtdTroops)
			throw new GameRulesException("Não é possível adicionar tropas, excede o limite disponível");
	}
	public static void continentHasAvailableTroopsToAdd(ClassicGameContinent continent, int qtdTroops) {

		if (qtdTroops > continent.getAvailableTroopsCount()) {
			throw new GameRulesException(NOT_ENOUGH_TROOPS_IN_CONTINENT);
		}
	}

	public static void isMyTurn(int srcPlayer, int currentPlayer) {
		if (srcPlayer != currentPlayer) {
			throw new GameRulesException("Não é possível executar esta ação fora do seu turno");
		}
	}

	public static void countryCanBeTarget(ClassicGameCountry src, ClassicGameCountry target) {
		if (src.getOwnerCode() == target.getOwnerCode()) {
			throw new GameRulesException("Não é possível atacar um país que te pertence");
		}
		if (!CountriesBordersUtil.hasBorder(src.getCountry(), target.getCountry())) {
			throw new GameRulesException(String.format("Não é possível atacar: %s e %s não fazem fronteira",
				src.getCountry().getName(), target.getCountry().getName()));
		}
	}

	public static void countryHasAttackTroops(ClassicGameCountry country) {
		if (country.getTroopsCount() < 2) {
			throw new GameRulesException("Não é possível atacar de um país com apenas 1 soldado");
		}
	}

	public static void isMovePhase(int turnPhase) {
		if (turnPhase != TURN_PHASE_MOVE) {
			throw new GameRulesException("Não é possível mover tropas fora da fase de movimento");
		}
	}

	public static void isAddPhase(int turnPhase) {
		if (turnPhase != TURN_PHASE_ADD) {
			throw new GameRulesException("Não é possível adicionar tropas fora da fase de adição");
		}
	}

	public static void isAttackPhase(int turnPhase) {
		if (turnPhase != TURN_PHASE_ATTACK) {
			throw new GameRulesException("Não é possível atacar fora da fase de ataques");
		}
	}
}
