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

	private boolean safeHasBorder(EClassicCountries a, EClassicCountries b) {
		try {
			return CountriesBordersUtil.hasBorder(a, b);
		} catch (RuntimeException ex) {
			return false;
		}
	}
}
