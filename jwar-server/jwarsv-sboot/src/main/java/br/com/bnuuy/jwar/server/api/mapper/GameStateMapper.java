package br.com.bnuuy.jwar.server.api.mapper;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.ClassicGameConstants;
import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.domain.PendingConquestVO;
import br.com.bnuuy.jwar.core.game.domain.TurnCardVO;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.utils.ExchangeCardsEvaluator;
import br.com.bnuuy.jwar.server.domain.MatchStatus;
import br.com.bnuuy.jwar.server.dto.AttackResultDto;
import br.com.bnuuy.jwar.server.dto.CardSnapshot;
import br.com.bnuuy.jwar.server.dto.ContinentSnapshot;
import br.com.bnuuy.jwar.server.dto.CountrySnapshot;
import br.com.bnuuy.jwar.server.dto.GameStateSnapshot;
import br.com.bnuuy.jwar.server.dto.PendingConquestSnapshot;
import br.com.bnuuy.jwar.server.dto.PlayerSnapshot;
import br.com.bnuuy.jwar.server.dto.TurnCardSnapshot;
import br.com.bnuuy.jwar.server.service.MatchSession;
import br.com.bnuuy.jwar.server.service.MatchSession.PlayerInfo;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Translates a match in memory into the immutable DTOs of the HTTP layer
 * (specs/013-dev-playable/contract.md §5).
 */
@Component
public class GameStateMapper {

    /**
     * @param viewerUserId who is looking; {@code null}, or somebody who is not a player of
     *                     the match, gets only what everybody at the table can see
     */
    public GameStateSnapshot toSnapshot(MatchSession session, UUID viewerUserId) {
        return toSnapshot(session, viewerUserId, Long.MAX_VALUE);
    }

    /** @param movesAfter the snapshot brings the moves made after this one, for the screen to replay */
    public GameStateSnapshot toSnapshot(MatchSession session, UUID viewerUserId, long movesAfter) {
        session.getLock().lock();
        try {
            return build(session, viewerUserId, movesAfter);
        } finally {
            session.getLock().unlock();
        }
    }

    private GameStateSnapshot build(MatchSession session, UUID viewerUserId, long movesAfter) {
        ClassicGame game = session.getGame();

        List<PlayerSnapshot> players = game.getPlayers().stream()
            .map(player -> toPlayer(session, player))
            .toList();

        List<CountrySnapshot> countries = game.getCountries().stream()
            .sorted(Comparator.comparingInt((ClassicGameCountry country) -> country.getCountry().getCode()))
            .map(country -> toCountry(session, country))
            .toList();

        List<ContinentSnapshot> continents = game.getContinents().stream()
            .sorted(Comparator.comparingInt(ClassicGameContinent::getCode))
            .map(continent -> new ContinentSnapshot(
                continent.getCode(),
                continent.getContinent().name(),
                continent.getContinent().getName(),
                continent.getContinent().getReward(),
                session.userIdOf(continent.getGamePlayerOwner()),
                Math.max(0, continent.getAvailableTroopsCount())))
            .toList();

        ClassicGamePlayer winner = game.getWinner();
        UUID winnerUserId = winner == null ? null : session.userIdOf(winner.getPlaySeq());
        String winnerName = winner == null ? null : session.nameOf(winner.getPlaySeq());
        String winnerObjective = winner == null ? null : game.describeObjective(winner);

        PlayerInfo viewer = viewerUserId == null ? null : session.playerOf(viewerUserId).orElse(null);
        ClassicGamePlayer me = viewer == null ? null : game.getPlayer(viewer.seq());

        return new GameStateSnapshot(
            session.getMatchId(),
            session.getRoomId(),
            toServerMatchStatus(game.getMatchStatus()),
            session.currentTurnUserId(),
            phaseToString(game.getTurnPhase()),
            game.getRound(),
            ClassicGameConstants.FIRST_VICTORY_ROUND,
            players,
            countries,
            continents,
            session.logEntries(),
            session.getLastMoveSeq(),
            session.movesAfter(movesAfter),
            winnerUserId,
            winnerName,
            winnerObjective,
            toPendingConquest(game.getPendingConquest()),
            me == null ? null : game.describeObjective(me),
            me == null ? null : me.getCards().stream().map(this::toCard).toList(),
            me == null ? null : game.getTroopsToDeploy(me.getPlaySeq()),
            me == null ? null : game.mustExchangeCards(me.getPlaySeq()),
            me == null ? null : !ExchangeCardsEvaluator.findExchangeableCards(me.getCards()).isEmpty(),
            me == null ? null : game.getCardExchangeState().getCurrentPrize(),
            me == null ? null : game.isCardEarned(me.getPlaySeq()),
            me == null ? null : toTurnCard(me.getLastTurnCard())
        );
    }

    private TurnCardSnapshot toTurnCard(TurnCardVO turnCard) {
        return turnCard == null ? null
            : new TurnCardSnapshot(turnCard.round(), turnCard.outcome().name(),
                turnCard.card() == null ? null : toCard(turnCard.card()));
    }

    private PendingConquestSnapshot toPendingConquest(PendingConquestVO conquest) {
        return conquest == null ? null
            : new PendingConquestSnapshot(conquest.srcCountry(), conquest.tgtCountry(), conquest.maxExtra());
    }

    private PlayerSnapshot toPlayer(MatchSession session, ClassicGamePlayer player) {
        PlayerInfo info = session.player(player.getPlaySeq());
        int territories = player.getOwnedCountries().size();
        return new PlayerSnapshot(
            info.userId(),
            info.displayName(),
            player.getColor() == null ? null : player.getColor().name(),
            player.getPlaySeq(),
            info.bot(),
            info.botLevel() == null ? null : info.botLevel().name(),
            session.getGame().getTroopsToDeploy(player.getPlaySeq()),
            player.getCardCount(),
            territories,
            territories == 0
        );
    }

    private CountrySnapshot toCountry(MatchSession session, ClassicGameCountry country) {
        EClassicCountries place = country.getCountry();
        List<Integer> neighbors = CountriesBordersUtil.getBorders(place).stream()
            .map(EClassicCountries::getCode)
            .sorted()
            .toList();
        return new CountrySnapshot(
            place.getCode(),
            place.name(),
            place.getName(),
            place.getContinent().getCode(),
            session.userIdOf(country.getOwnerCode()),
            country.getTroopsCount(),
            neighbors
        );
    }

    private CardSnapshot toCard(EClassicCountryCard card) {
        return new CardSnapshot(
            card.getCode(),
            card.isJoker() ? null : card.getCountry().name(),
            card.isJoker() ? null : card.getCountry().getName(),
            card.getShape().name()
        );
    }

    public AttackResultDto toAttackResult(AttackResultVO vo) {
        return new AttackResultDto(
            vo.getSrcCountry(),
            vo.getTargetCountry(),
            vo.getAttackers(),
            vo.getDefense(),
            vo.getSrcCountryLoss(),
            vo.getTargetCountryLoss(),
            vo.isConquered(),
            vo.isPlayerDestroyed()
        );
    }

    public String phaseToString(int turnPhase) {
        return switch (turnPhase) {
            case ClassicGameConstants.TURN_PHASE_ADD -> "ADD";
            case ClassicGameConstants.TURN_PHASE_ATTACK -> "ATTACK";
            case ClassicGameConstants.TURN_PHASE_MOVE -> "MOVE";
            default -> "UNKNOWN";
        };
    }

    public MatchStatus toServerMatchStatus(ClassicGame.MatchStatus coreStatus) {
        if (coreStatus == null) {
            return MatchStatus.IN_PROGRESS;
        }
        return switch (coreStatus) {
            case LOBBY -> MatchStatus.LOBBY;
            case IN_PROGRESS -> MatchStatus.IN_PROGRESS;
            case FINISHED -> MatchStatus.FINISHED;
        };
    }
}
