package br.com.bnuuy.jwar.core.game.utils.objective;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicContinents;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import br.com.bnuuy.jwar.core.game.map.EObjectiveType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluator for objectives that require conquering specific continents.
 */
public class ContinentObjectiveEvaluator implements ObjectiveEvaluator {

    /** The continent "of the player's choice" matters, but less than the ones named on the card. */
    private static final double CHOSEN_CONTINENT_INTEREST = 0.7;

    private final Map<Integer, List<ClassicGameContinent>> continentOwners;

    public ContinentObjectiveEvaluator(Map<Integer, List<ClassicGameContinent>> continentOwners) {
        this.continentOwners = continentOwners;
    }

    @Override
    public boolean hasCompletedObjective(ClassicGamePlayer player, EObjectiveCard objective) {
        if (objective.getType() != EObjectiveType.CONQUER_CONTINENTS &&
            objective.getType() != EObjectiveType.CONQUER_CONTINENTS_PLUS_ONE) {
            return false;
        }

        List<EClassicContinents> requiredContinents = objective.getContinents();
        if (requiredContinents == null || requiredContinents.isEmpty()) {
            return false;
        }

        // Get the continents owned by the player
        List<ClassicGameContinent> ownedContinents = continentOwners.get(player.getPlaySeq());
        if (ownedContinents == null || ownedContinents.isEmpty()) {
            return false;
        }

        // Check if the player owns all the required continents
        for (EClassicContinents requiredContinent : requiredContinents) {
            boolean ownsContinent = false;
            for (ClassicGameContinent ownedContinent : ownedContinents) {
                if (ownedContinent.getContinent() == requiredContinent) {
                    ownsContinent = true;
                    break;
                }
            }
            if (!ownsContinent) {
                return false;
            }
        }

        // If the objective requires an additional continent of the player's choice,
        // check if the player owns at least one more continent than the required ones
        if (objective.getType() == EObjectiveType.CONQUER_CONTINENTS_PLUS_ONE) {
            return ownedContinents.size() > requiredContinents.size();
        }

        // If we're here, the player owns all the required continents
        return true;
    }

    @Override
    public double interestIn(ClassicGamePlayer player, EObjectiveCard objective, ClassicGameCountry country) {
        EClassicContinents continent = country.getContinent().getContinent();
        if (objective.getContinents().contains(continent)) {
            return 1.0;
        }
        return continent == chosenContinent(player, objective) ? CHOSEN_CONTINENT_INTEREST : 0.0;
    }

    @Override
    public int conquestsMissing(ClassicGamePlayer player, EObjectiveCard objective) {
        Map<EClassicContinents, Integer> owned = ownedByContinent(player);
        int missing = 0;
        for (EClassicContinents continent : objective.getContinents()) {
            missing += continent.getCountries() - owned.getOrDefault(continent, 0);
        }
        if (objective.getType() == EObjectiveType.CONQUER_CONTINENTS_PLUS_ONE) {
            EClassicContinents chosen = chosenContinent(player, objective);
            missing += chosen == null
                ? smallestOtherContinent(objective)
                : chosen.getCountries() - owned.getOrDefault(chosen, 0);
        }
        return missing;
    }

    /**
     * The extra continent the player is best placed to take: the one, among those not named
     * on the card, where the fewest territories are missing. Null when the card names every
     * continent it needs or the player has no territory outside them.
     */
    private EClassicContinents chosenContinent(ClassicGamePlayer player, EObjectiveCard objective) {
        if (objective.getType() != EObjectiveType.CONQUER_CONTINENTS_PLUS_ONE) {
            return null;
        }
        EClassicContinents chosen = null;
        int fewestMissing = Integer.MAX_VALUE;
        for (Map.Entry<EClassicContinents, Integer> entry : ownedByContinent(player).entrySet()) {
            EClassicContinents continent = entry.getKey();
            int missing = continent.getCountries() - entry.getValue();
            if (!objective.getContinents().contains(continent) && missing < fewestMissing) {
                fewestMissing = missing;
                chosen = continent;
            }
        }
        return chosen;
    }

    private int smallestOtherContinent(EObjectiveCard objective) {
        int smallest = Integer.MAX_VALUE;
        for (EClassicContinents continent : EClassicContinents.values()) {
            if (!objective.getContinents().contains(continent)) {
                smallest = Math.min(smallest, continent.getCountries());
            }
        }
        return smallest;
    }

    private Map<EClassicContinents, Integer> ownedByContinent(ClassicGamePlayer player) {
        Map<EClassicContinents, Integer> owned = new EnumMap<>(EClassicContinents.class);
        for (ClassicGameCountry country : player.getOwnedCountries()) {
            owned.merge(country.getContinent().getContinent(), 1, Integer::sum);
        }
        return owned;
    }
}
