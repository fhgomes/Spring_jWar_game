package br.com.bnuuy.jwar.core.game.utils.objective;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import br.com.bnuuy.jwar.core.game.utils.EndGameEvaluator;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Objective -- what each card asks of the board")
class ObjectiveDemandsTest {

	private static final double DELTA = 1e-9;

	private ClassicGamePlayer red;
	private ClassicGamePlayer blue;
	private ClassicGamePlayer green;
	private EndGameEvaluator evaluator;
	private final Map<EClassicContinents, ClassicGameContinent> continents = new EnumMap<>(EClassicContinents.class);
	private final Set<EClassicCountries> taken = EnumSet.noneOf(EClassicCountries.class);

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
	@DisplayName("24 territories: every territory counts the same, one army is enough")
	void territories() {
		red.assignObjective(EObjectiveCard.CONQUER_24_TERRITORIES);
		give(red, EClassicContinents.AMS, 4);
		ClassicGameCountry somewhere = give(blue, EClassicContinents.ASI, 1).get(0);

		assertEquals(1.0, evaluator.interestIn(red, somewhere), DELTA);
		assertEquals(20, evaluator.conquestsMissing(red));
		assertEquals(1, evaluator.garrisonWanted(red));
	}

	@Test
	@DisplayName("territories with armies: the card says how many armies each territory needs")
	void territoriesWithArmies() {
		give(red, EClassicContinents.AMN, 9);
		give(red, EClassicContinents.ASI, 12);

		red.assignObjective(EObjectiveCard.CONQUER_18_TERRITORIES_2_TROOPS);
		assertEquals(2, evaluator.garrisonWanted(red));
		assertEquals(0, evaluator.conquestsMissing(red), "21 territories held, 18 asked");

		red.assignObjective(EObjectiveCard.CONQUER_16_TERRITORIES_3_TROOPS);
		assertEquals(3, evaluator.garrisonWanted(red));
	}

	@Test
	@DisplayName("two continents: only their territories count, and all of them are missing at first")
	void continents() {
		red.assignObjective(EObjectiveCard.CONQUER_OCEANIA_ASIA);
		ClassicGameCountry inAsia = give(blue, EClassicContinents.ASI, 1).get(0);
		ClassicGameCountry inEurope = give(blue, EClassicContinents.EUR, 1).get(0);
		give(red, EClassicContinents.OCE, 3);
		give(red, EClassicContinents.AFR, 2);

		assertEquals(1.0, evaluator.interestIn(red, inAsia), DELTA);
		assertEquals(0.0, evaluator.interestIn(red, inEurope), DELTA);
		assertEquals(1 + 12, evaluator.conquestsMissing(red), "1 of Oceania and the whole of Asia");
	}

	@Test
	@DisplayName("two continents and one more: the one where the least is missing counts too, but less")
	void continentsPlusOne() {
		red.assignObjective(EObjectiveCard.CONQUER_EUROPE_SOUTH_AMERICA_ANY);
		assertEquals(7 + 4 + 4, evaluator.conquestsMissing(red),
			"nothing held: Europe, South America and the smallest continent left");

		ClassicGameCountry inOceania = give(red, EClassicContinents.OCE, 3).get(0);
		ClassicGameCountry inAfrica = give(red, EClassicContinents.AFR, 1).get(0);
		ClassicGameCountry inEurope = give(blue, EClassicContinents.EUR, 1).get(0);

		assertEquals(1.0, evaluator.interestIn(red, inEurope), DELTA);
		assertEquals(0.7, evaluator.interestIn(red, inOceania), DELTA);
		assertEquals(0.0, evaluator.interestIn(red, inAfrica), DELTA);
		assertEquals(7 + 4 + 1, evaluator.conquestsMissing(red));
	}

	@Test
	@DisplayName("destroy an army: only the target's territories count")
	void destroyPlayer() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_BLUE);
		ClassicGameCountry ofTheTarget = give(blue, EClassicContinents.EUR, 5).get(0);
		ClassicGameCountry ofSomebodyElse = give(green, EClassicContinents.AFR, 3).get(0);

		assertEquals(1.0, evaluator.interestIn(red, ofTheTarget), DELTA);
		assertEquals(0.0, evaluator.interestIn(red, ofSomebodyElse), DELTA);
		assertEquals(5, evaluator.conquestsMissing(red));
	}

	@Test
	@DisplayName("destroy an army that is the player's own: it plays for 24 territories instead")
	void destroyPlayerReplaced() {
		red.assignObjective(EObjectiveCard.DESTROY_PLAYER_RED);
		give(red, EClassicContinents.AMN, 9);
		ClassicGameCountry ofSomebodyElse = give(green, EClassicContinents.AFR, 3).get(0);

		assertEquals(1.0, evaluator.interestIn(red, ofSomebodyElse), DELTA);
		assertEquals(24 - 9, evaluator.conquestsMissing(red));
	}

	/** Hands the first {@code howMany} territories of the continent nobody holds yet to {@code owner}. */
	private List<ClassicGameCountry> give(ClassicGamePlayer owner, EClassicContinents continent, int howMany) {
		ClassicGameContinent gameContinent = continents.computeIfAbsent(continent, ClassicGameContinent::new);
		List<ClassicGameCountry> given = new ArrayList<>();
		for (EClassicCountries country : EClassicCountries.values()) {
			if (given.size() < howMany && country.getContinent() == continent && taken.add(country)) {
				ClassicGameCountry gameCountry = new ClassicGameCountry(country, gameContinent, owner, owner.getColor());
				gameContinent.addCountry(gameCountry);
				owner.earnCountry(gameCountry);
				given.add(gameCountry);
			}
		}
		assertEquals(howMany, given.size(), "not enough free territories in " + continent);
		return given;
	}

	private ClassicGamePlayer player(String id, int seq, EGameColors color) {
		ClassicGamePlayer p = new ClassicGamePlayer(id, id);
		p.setPlaySeq(seq);
		p.setColor(color);
		return p;
	}
}
