package br.com.bnuuy.jwar.core.game.utils.objective;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;

/**
 * Everything the game knows about one kind of objective: whether it is completed, how it
 * reads, and what it asks of the board. The last part is for whoever plays for the
 * objective (the bots) and is only ever asked about the player's own card.
 */
public interface ObjectiveEvaluator {
    /**
     * Evaluates if the player has completed their objective.
     *
     * @param player the player to evaluate
     * @param objective the player's objective
     * @return true if the player has completed their objective, false otherwise
     */
    boolean hasCompletedObjective(ClassicGamePlayer player, EObjectiveCard objective);

    /**
     * Text of the objective as it currently applies to the player. Differs from the card
     * text only when the rules replace the objective (see the destroy-player evaluator).
     */
    default String describe(ClassicGamePlayer player, EObjectiveCard objective) {
        return objective.getDescription();
    }

    /**
     * How much holding {@code country} matters for the objective: 0 when it does not count,
     * 1 when it is exactly what the card asks for.
     */
    double interestIn(ClassicGamePlayer player, EObjectiveCard objective, ClassicGameCountry country);

    /** Territories the player still has to conquer; 0 when only holding what it has is left. */
    int conquestsMissing(ClassicGamePlayer player, EObjectiveCard objective);

    /** Armies the objective wants in each territory it counts; 1 when it does not care. */
    default int garrisonWanted(ClassicGamePlayer player, EObjectiveCard objective) {
        return 1;
    }
}