package br.com.bnuuy.jwar.server.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;

/**
 * Something a player did on the board, with what it changed, so that the screens of the
 * others can show it happening one step at a time instead of only its final result.
 *
 * <p>{@code changes} holds every country whose owner or armies are different after the move:
 * applying the moves in order to an older board gives the newer one. {@code logSeq} is the
 * last line of the history when the move was over.</p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MatchMove(
    long seq,
    Type type,
    UUID userId,
    int round,
    Integer srcCountryCode,
    Integer tgtCountryCode,
    Integer qty,
    AttackResultDto attack,
    long logSeq,
    List<CountryChange> changes
) {
    public enum Type { PLACE, ATTACK, OCCUPY, MOVE, EXCHANGE }

    public record CountryChange(int code, UUID ownerUserId, int troops) {}
}
