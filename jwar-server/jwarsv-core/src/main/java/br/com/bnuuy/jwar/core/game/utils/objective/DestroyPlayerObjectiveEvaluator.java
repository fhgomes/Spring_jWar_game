package br.com.bnuuy.jwar.core.game.utils.objective;

import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.map.EObjectiveCard;
import br.com.bnuuy.jwar.core.game.map.EObjectiveType;

import java.util.Map;

/**
 * Evaluator for objectives that require destroying a specific player's army.
 *
 * <p>The objective is completed by whoever takes the target's last territory. It is
 * replaced by "conquer 24 territories" when it cannot be completed any more: the target
 * is the player's own colour, the colour is not in the match, or another player
 * eliminated the target first.</p>
 */
public class DestroyPlayerObjectiveEvaluator implements ObjectiveEvaluator {

    private static final EObjectiveCard FALLBACK = EObjectiveCard.CONQUER_24_TERRITORIES;

    private final Map<EGameColors, ClassicGamePlayer> playersByColor;
    private final TerritoryObjectiveEvaluator fallbackEvaluator = new TerritoryObjectiveEvaluator();

    public DestroyPlayerObjectiveEvaluator(Map<EGameColors, ClassicGamePlayer> playersByColor) {
        this.playersByColor = playersByColor;
    }

    @Override
    public boolean hasCompletedObjective(ClassicGamePlayer player, EObjectiveCard objective) {
        if (objective.getType() != EObjectiveType.DESTROY_PLAYER) {
            return false;
        }
        if (fallbackReason(player, objective) != null) {
            return fallbackEvaluator.hasCompletedObjective(player, FALLBACK);
        }
        ClassicGamePlayer target = playersByColor.get(objective.getTargetPlayerColor());
        return target.getEliminatedBy() == player;
    }

    @Override
    public String describe(ClassicGamePlayer player, EObjectiveCard objective) {
        String reason = fallbackReason(player, objective);
        if (reason == null) {
            return objective.getDescription();
        }
        return FALLBACK.getDescription() + " (" + reason + ")";
    }

    /** Only the target's territories count; with the card replaced, any territory does. */
    @Override
    public double interestIn(ClassicGamePlayer player, EObjectiveCard objective, ClassicGameCountry country) {
        if (fallbackReason(player, objective) != null) {
            return fallbackEvaluator.interestIn(player, FALLBACK, country);
        }
        return country.getOwner() == playersByColor.get(objective.getTargetPlayerColor()) ? 1.0 : 0.0;
    }

    @Override
    public int conquestsMissing(ClassicGamePlayer player, EObjectiveCard objective) {
        if (fallbackReason(player, objective) != null) {
            return fallbackEvaluator.conquestsMissing(player, FALLBACK);
        }
        return playersByColor.get(objective.getTargetPlayerColor()).getOwnedCountries().size();
    }

    /** Why the card no longer applies, or null while the target can still be destroyed by the player. */
    private String fallbackReason(ClassicGamePlayer player, EObjectiveCard objective) {
        EGameColors targetColor = objective.getTargetPlayerColor();
        String army = "o exército " + targetColor.getName().toUpperCase();
        ClassicGamePlayer target = playersByColor.get(targetColor);
        if (target == null) {
            return army + " não está na partida";
        }
        if (target == player) {
            return army + " é o seu";
        }
        ClassicGamePlayer eliminatedBy = target.getEliminatedBy();
        if (eliminatedBy != null && eliminatedBy != player) {
            return army + " foi destruído por outro jogador";
        }
        return null;
    }
}
