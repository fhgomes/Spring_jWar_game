package br.com.bnuuy.jwar.core.game.map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Classic map -- continents, territories and borders")
class ClassicMapTest {

	@Test
	@DisplayName("continents carry their PT-BR names")
	void continentNames() {
		assertAll(
			() -> assertEquals("América do Sul", EClassicContinents.AMS.getName()),
			() -> assertEquals("América do Norte", EClassicContinents.AMN.getName()),
			() -> assertEquals("Europa", EClassicContinents.EUR.getName()),
			() -> assertEquals("África", EClassicContinents.AFR.getName()),
			() -> assertEquals("Oceania", EClassicContinents.OCE.getName()),
			() -> assertEquals("Ásia", EClassicContinents.ASI.getName())
		);
	}

	@Test
	@DisplayName("there are 42 territories and every one has its own numeric code")
	void countryCodesAreUnique() {
		Set<Integer> codes = new HashSet<>();
		List<String> duplicated = new ArrayList<>();
		for (EClassicCountries country : EClassicCountries.values()) {
			if (!codes.add(country.getCode())) {
				duplicated.add(country.name() + "=" + country.getCode());
			}
		}
		assertEquals(42, EClassicCountries.values().length);
		assertTrue(duplicated.isEmpty(), "duplicated codes: " + duplicated);
	}

	@Test
	@DisplayName("each continent declares as many territories as the enum assigns to it")
	void continentSizesMatch() {
		for (EClassicContinents continent : EClassicContinents.values()) {
			long inEnum = java.util.Arrays.stream(EClassicCountries.values())
				.filter(c -> c.getContinent() == continent).count();
			assertEquals(inEnum, ContinentCountriesUtil.getCountries(continent).size(), continent.name());
			assertEquals(inEnum, continent.getCountries(), continent.name() + " declared size");
		}
	}

	@Test
	@DisplayName("every territory has borders, none with itself")
	void everyCountryHasBorders() {
		List<String> problems = new ArrayList<>();
		for (EClassicCountries country : EClassicCountries.values()) {
			try {
				boolean any = false;
				for (EClassicCountries other : EClassicCountries.values()) {
					if (CountriesBordersUtil.hasBorder(country, other)) {
						any = true;
						if (other == country) {
							problems.add(country + " borders itself");
						}
					}
				}
				if (!any) {
					problems.add(country + " has no borders");
				}
			} catch (RuntimeException ex) {
				problems.add(country + " -> " + ex);
			}
		}
		assertTrue(problems.isEmpty(), problems.toString());
	}

	@Test
	@DisplayName("borders are symmetric")
	void bordersAreSymmetric() {
		List<String> asymmetric = new ArrayList<>();
		for (EClassicCountries a : EClassicCountries.values()) {
			for (EClassicCountries b : EClassicCountries.values()) {
				if (safeHasBorder(a, b) && !safeHasBorder(b, a)) {
					asymmetric.add(a + "->" + b);
				}
			}
		}
		assertTrue(asymmetric.isEmpty(), "one-way borders: " + asymmetric);
	}

	@Test
	@DisplayName("every territory is reachable from any other")
	void mapIsConnected() {
		Set<EClassicCountries> seen = EnumSet.noneOf(EClassicCountries.class);
		Deque<EClassicCountries> queue = new ArrayDeque<>();
		queue.add(EClassicCountries.BRA);
		seen.add(EClassicCountries.BRA);
		while (!queue.isEmpty()) {
			EClassicCountries current = queue.poll();
			for (EClassicCountries other : EClassicCountries.values()) {
				if (safeHasBorder(current, other) && seen.add(other)) {
					queue.add(other);
				}
			}
		}
		Set<EClassicCountries> unreachable = EnumSet.allOf(EClassicCountries.class);
		unreachable.removeAll(seen);
		assertTrue(unreachable.isEmpty(), "unreachable: " + unreachable);
		assertFalse(seen.isEmpty());
	}

	/**
	 * The borders of the board, each pair once. The map on the screen is drawn from the same
	 * list (frontend/scripts/build-map.py): a pair added or removed here changes the game and
	 * has to change the drawing with it.
	 */
	private static final String BOARD_BORDERS = """
		BRA-ARG BRA-PER BRA-VEN ARG-PER PER-VEN VEN-MEX MEX-CAL MEX-NVA CAL-NVA CAL-OTW CAL-VAN NVA-OTW NVA-LAB
		VAN-OTW VAN-MAC VAN-ALA OTW-LAB OTW-MAC LAB-GRO GRO-MAC GRO-ISL MAC-ALA ISL-ENG ENG-ALE ENG-FRA ENG-SWD
		ALE-FRA ALE-POL FRA-POL FRA-ARL FRA-EGY SWD-MOS POL-MOS POL-EGY POL-ORI MOS-OMK MOS-ARA MOS-ORI ARL-BRA
		ARL-EGY ARL-SUD ARL-CON EGY-ORI EGY-SUD SUD-CON SUD-MAD SUD-ADS CON-ADS ADS-MAD AUS-SUM AUS-BOR AUS-NVG
		NVG-BOR BOR-VIE SUM-IND VLD-ALA VLD-SIB VLD-CHI VLD-CHT VLD-JAP SIB-CHT SIB-DUD JAP-CHI CHT-DUD CHT-MON
		CHT-CHI CHI-VIE CHI-IND CHI-ARA CHI-MON CHI-OMK VIE-IND IND-ARA IND-ORI ORI-ARA ARA-OMK OMK-MON OMK-DUD
		MON-DUD
		""";

	@Test
	@DisplayName("the borders are the 79 of the board, no more and no less")
	void bordersAreTheOnesOfTheBoard() {
		Set<String> expected = new HashSet<>();
		for (String pair : BOARD_BORDERS.trim().split("\\s+")) {
			String[] ends = pair.split("-");
			expected.add(pairKey(EClassicCountries.valueOf(ends[0]), EClassicCountries.valueOf(ends[1])));
		}
		Set<String> actual = new HashSet<>();
		for (EClassicCountries country : EClassicCountries.values()) {
			for (EClassicCountries neighbor : CountriesBordersUtil.getBorders(country)) {
				actual.add(pairKey(country, neighbor));
			}
		}
		Set<String> missing = new HashSet<>(expected);
		missing.removeAll(actual);
		Set<String> extra = new HashSet<>(actual);
		extra.removeAll(expected);

		assertEquals(79, expected.size());
		assertTrue(missing.isEmpty(), "borders of the board the engine does not know: " + missing);
		assertTrue(extra.isEmpty(), "borders the board does not have: " + extra);
	}

	@Test
	@DisplayName("Vancouver does not reach Greenland or Labrador, and New Guinea does not reach India")
	void noBordersAcrossTheBoard() {
		assertAll(
			() -> assertFalse(CountriesBordersUtil.hasBorder(EClassicCountries.VAN, EClassicCountries.GRO)),
			() -> assertFalse(CountriesBordersUtil.hasBorder(EClassicCountries.VAN, EClassicCountries.LAB)),
			() -> assertFalse(CountriesBordersUtil.hasBorder(EClassicCountries.NVG, EClassicCountries.IND)),
			() -> assertTrue(CountriesBordersUtil.hasBorder(EClassicCountries.NVG, EClassicCountries.BOR))
		);
	}

	private static String pairKey(EClassicCountries a, EClassicCountries b) {
		return a.compareTo(b) < 0 ? a + "-" + b : b + "-" + a;
	}

	private boolean safeHasBorder(EClassicCountries a, EClassicCountries b) {
		try {
			return CountriesBordersUtil.hasBorder(a, b);
		} catch (RuntimeException ex) {
			return false;
		}
	}
}
