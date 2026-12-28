package br.com.bnuuy.jwar.core.game;

import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_ATTACK;
import static br.com.bnuuy.jwar.core.game.ClassicGameConstants.TURN_PHASE_MOVE;
import static br.com.bnuuy.jwar.core.game.GameFixtures.playTurns;
import static br.com.bnuuy.jwar.core.game.GameFixtures.startedGame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.domain.PendingConquestVO;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Conquest -- the attacker chooses how many armies go into the territory (Manual §7)")
class ConquestOccupationTest {

	private ClassicGame game;
	private ClassicGamePActions actions;
	private int seq;
	private ClassicGameCountry source;
	private ClassicGameCountry target;

	@BeforeEach
	void attackPhaseOfTheSecondRound() {
		game = startedGame(3);
		playTurns(game, 3);
		actions = new ClassicGamePActions(game);
		seq = game.getCurrentPlayer();
		game.getPlayer(seq).assignObjective(EObjectiveCard.CONQUER_24_TERRITORIES);
		game.setTurnPhase(TURN_PHASE_ATTACK);
		findFront();
	}

	@ParameterizedTest(name = "{0} more")
	@ValueSource(ints = {0, 1, 2})
	@DisplayName("with three dice, one army goes in and the attacker adds none, one or two")
	void choosesHowManyFollow(int extra) {
		conquerWithThreeDice();
		int sourceBefore = source.getTroopsCount();
		assertEquals(1, target.getTroopsCount());
		assertEquals(new PendingConquestVO(code(source), code(target), 2), game.getPendingConquest());

		actions.occupyConquest(seq, extra);

		assertEquals(1 + extra, target.getTroopsCount());
		assertEquals(sourceBefore - extra, source.getTroopsCount());
		assertNull(game.getPendingConquest());
	}

	@Test
	@DisplayName("nothing else happens before the choice: no attack, no end of phase")
	void theChoiceComesFirst() {
		conquerWithThreeDice();

		assertThrows(GameRulesException.class, () -> actions.attack(seq, code(source), code(target)));
		assertThrows(GameRulesException.class, () -> actions.endCurrentTurnAttackPhase(seq));
		assertEquals(TURN_PHASE_ATTACK, game.getTurnPhase());

		actions.occupyConquest(seq, 0);
		actions.endCurrentTurnAttackPhase(seq);
		assertEquals(TURN_PHASE_MOVE, game.getTurnPhase());
	}

	@Test
	@DisplayName("no more armies than took part in the last attack, and never a negative number")
	void choiceOutOfRange() {
		conquerWithThreeDice();

		assertThrows(GameRulesException.class, () -> actions.occupyConquest(seq, 3));
		assertThrows(GameRulesException.class, () -> actions.occupyConquest(seq, -1));
		assertNotNull(game.getPendingConquest());
		assertEquals(1, target.getTroopsCount());
	}

	@Test
	@DisplayName("without a conquest there is nothing to occupy")
	void nothingToOccupy() {
		assertThrows(GameRulesException.class, () -> actions.occupyConquest(seq, 0));
	}

	@Test
	@DisplayName("a conquest with a single die leaves nothing to choose")
	void singleDieLeavesNoChoice() {
		int guard = 0;
		while (target.getOwnerCode() != seq && guard++ < 1000) {
			setTroops(source, 2);
			setTroops(target, 1);
			actions.attack(seq, code(source), code(target));
		}

		assertEquals(seq, target.getOwnerCode());
		assertNull(game.getPendingConquest());
		assertEquals(1, source.getTroopsCount());
		assertEquals(1, target.getTroopsCount());
	}

	@Test
	@DisplayName("a turn taken away from the player drops the choice")
	void forcedEndOfTurnDropsTheChoice() {
		conquerWithThreeDice();

		game.turnToNextPlayer();

		assertNull(game.getPendingConquest());
	}

	@Test
	@DisplayName("the armies that go in may complete an objective that asks for armies in every territory")
	void occupyingCanWin() {
		ClassicGamePlayer player = game.getPlayer(seq);
		player.assignObjective(EObjectiveCard.CONQUER_18_TERRITORIES_2_TROOPS);
		game.setRound(ClassicGameConstants.FIRST_VICTORY_ROUND);
		for (ClassicGameCountry country : List.copyOf(game.getCountries())) {
			if (player.getOwnedCountries().size() < 17 && country.getOwner() != player && country != target) {
				country.changeOwner(player, player.getColor());
			}
		}
		player.getOwnedCountries().forEach(country -> setTroops(country, 2));
		conquerWithThreeDice();
		assertEquals(ClassicGame.MatchStatus.IN_PROGRESS, game.getMatchStatus());

		actions.occupyConquest(seq, 1);

		assertEquals(ClassicGame.MatchStatus.FINISHED, game.getMatchStatus());
		assertSame(player, game.getWinner());
	}

	private void conquerWithThreeDice() {
		int guard = 0;
		while (target.getOwnerCode() != seq && guard++ < 1000) {
			setTroops(source, 10);
			setTroops(target, 1);
			actions.attack(seq, code(source), code(target));
		}
		assertEquals(seq, target.getOwnerCode());
	}

	private void findFront() {
		for (ClassicGameCountry own : game.getPlayer(seq).getOwnedCountries()) {
			for (EClassicCountries border : CountriesBordersUtil.getBorders(own.getCountry())) {
				if (game.getCountry(border.getCode()).getOwnerCode() != seq) {
					source = own;
					target = game.getCountry(border.getCode());
					return;
				}
			}
		}
		throw new AssertionError("player " + seq + " has no border with an enemy");
	}

	private static void setTroops(ClassicGameCountry country, int troops) {
		country.addTroops(troops);
		country.removeTroops(country.getTroopsCount() - troops);
	}

	private static int code(ClassicGameCountry country) {
		return country.getCountry().getCode();
	}
}
