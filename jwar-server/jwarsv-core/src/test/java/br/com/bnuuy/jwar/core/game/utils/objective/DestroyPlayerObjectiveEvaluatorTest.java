package br.com.bnuuy.jwar.core.game.utils.objective;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import br.com.bnuuy.jwar.core.game.utils.EndGameEvaluator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Objective -- destroy a player's army")
class DestroyPlayerObjectiveEvaluatorTest {

	private ClassicGamePlayer red;
	private ClassicGamePlayer blue;
	private ClassicGamePlayer green;
	private EndGameEvaluator evaluator;

	@BeforeEach
	void setUp() {
		red = player("r", 1, EGameColors.RED);
		blue = player("b", 2, EGameColors.BLUE);
		green = player("g", 3, EGameColors.GREEN);
		Map<EGameColors, ClassicGamePlayer> byColor = new EnumMap<>(EGameColors.class);
		for (ClassicGamePlayer p : new ClassicGamePlayer[] {red, blue, green}) {
			byColor.put(p.getColor(), p);
		}
		evaluator = new EndGameEvaluator(new HashMap<>(), byColor);
	}

	@Test
	@DisplayName("target alive: not completed, whatever the territory count")
	void targetAlive() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_BLUE);
		give(red, 24, 0);
		give(blue, 1, 24);

		assertFalse(evaluator.hasPlayerWon(red));
	}

	@Test
	@DisplayName("own colour: the objective becomes 24 territories")
	void ownColourFallsBackTo24Territories() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_RED);
		give(red, 23, 0);
		give(blue, 1, 23);
		assertFalse(evaluator.hasPlayerWon(red), "23 territories are not enough");

		give(red, 1, 24);
		assertTrue(evaluator.hasPlayerWon(red), "24 territories complete the fallback objective");
	}

	@Test
	@DisplayName("colour not in the match: the objective becomes 24 territories")
	void colourNotInMatchFallsBackTo24Territories() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_PURPLE);
		give(red, 23, 0);
		assertFalse(evaluator.hasPlayerWon(red));

		give(red, 1, 23);
		assertTrue(evaluator.hasPlayerWon(red));
	}

	@Test
	@DisplayName("whoever takes the target's last territory completes the objective")
	void eliminatingTheTargetWins() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_BLUE);
		give(red, 3, 0);
		blue.markEliminatedBy(red);

		assertTrue(evaluator.hasPlayerWon(red));
		assertEquals("Destruir totalmente o exército AZUL", evaluator.describeObjective(red));
	}

	@Test
	@DisplayName("target eliminated by somebody else: the objective becomes 24 territories")
	void targetEliminatedByAnotherPlayerFallsBackTo24Territories() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_BLUE);
		give(red, 23, 0);
		blue.markEliminatedBy(green);
		assertFalse(evaluator.hasPlayerWon(red));
		assertEquals("Conquistar 24 territórios (o exército AZUL foi destruído por outro jogador)",
			evaluator.describeObjective(red));

		give(red, 1, 23);
		assertTrue(evaluator.hasPlayerWon(red));
	}

	@Test
	@DisplayName("the objective text tells when the card was replaced")
	void describesTheEffectiveObjective() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_RED);
		blue.assignObjective(EObjectiveCard.DESTROY_PLAYER_PURPLE);
		green.assignObjective(EObjectiveCard.CONQUER_OCEANIA_ASIA);

		assertEquals("Conquistar 24 territórios (o exército VERMELHO é o seu)", evaluator.describeObjective(red));
		assertEquals("Conquistar 24 territórios (o exército ROXO não está na partida)",
			evaluator.describeObjective(blue));
		assertEquals("Conquistar a Oceania e a Ásia", evaluator.describeObjective(green));
	}

	private void give(ClassicGamePlayer owner, int howMany, int offset) {
		EClassicCountries[] all = EClassicCountries.values();
		for (int i = 0; i < howMany; i++) {
			EClassicCountries country = all[offset + i];
			ClassicGameCountry gameCountry = new ClassicGameCountry(country,
				new ClassicGameContinent(country.getContinent()), owner, owner.getColor());
			owner.earnCountry(gameCountry);
		}
	}

	private ClassicGamePlayer player(String id, int seq, EGameColors color) {
		ClassicGamePlayer p = new ClassicGamePlayer(id, id);
		p.setPlaySeq(seq);
		p.setColor(color);
		return p;
	}
}
