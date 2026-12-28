package br.com.bnuuy.jwar.server.dto;

import br.com.bnuuy.jwar.server.domain.MatchStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;

/**
 * State of a match as seen by one caller (specs/013-dev-playable/contract.md §5).
 *
 * <p>The fields from {@code myObjective} on are private to the caller and stay {@code null}
 * (absent in the JSON) for anyone who is not a player of the match, and in the copies
 * broadcast over STOMP.</p>
 */
public record GameStateSnapshot(
    UUID matchId,
    UUID roomId,
    MatchStatus status,
    UUID currentTurnUserId,
    String currentPhase,
    int round,
    int firstVictoryRound,
    List<PlayerSnapshot> players,
    List<CountrySnapshot> countries,
    List<ContinentSnapshot> continents,
    List<MatchLogEntry> log,
    long lastMoveSeq,
    List<MatchMove> moves,
    UUID winnerUserId,
    String winnerDisplayName,
    String winnerObjective,
    @JsonInclude(JsonInclude.Include.NON_NULL) PendingConquestSnapshot pendingConquest,
    @JsonInclude(JsonInclude.Include.NON_NULL) String myObjective,
    @JsonInclude(JsonInclude.Include.NON_NULL) List<CardSnapshot> myCards,
    @JsonInclude(JsonInclude.Include.NON_NULL) Integer troopsToDeploy,
    @JsonInclude(JsonInclude.Include.NON_NULL) Boolean mustExchange,
    @JsonInclude(JsonInclude.Include.NON_NULL) Boolean canExchange,
    @JsonInclude(JsonInclude.Include.NON_NULL) Integer exchangePrize,
    @JsonInclude(JsonInclude.Include.NON_NULL) Boolean cardEarned,
    @JsonInclude(JsonInclude.Include.NON_NULL) TurnCardSnapshot lastTurnCard
) {}
