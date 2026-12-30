package br.com.bnuuy.jwar.server.service;

import static br.com.bnuuy.jwar.server.service.MatchSession.armies;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.ClassicGameConstants;
import br.com.bnuuy.jwar.core.game.ClassicGamePActions;
import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.domain.PendingConquestVO;
import br.com.bnuuy.jwar.core.game.domain.TurnCardVO;
import br.com.bnuuy.jwar.server.api.mapper.GameStateMapper;
import br.com.bnuuy.jwar.server.dto.GameEventType;
import br.com.bnuuy.jwar.server.dto.GameStateSnapshot;
import br.com.bnuuy.jwar.server.dto.MatchMove;
import br.com.bnuuy.jwar.server.dto.MatchMove.CountryChange;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.service.MatchSession.Play;
import br.com.bnuuy.jwar.server.ws.GameEventPublisher;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The commands of a match, by playing position. People (through {@link MatchService}) and
 * bots (through {@link BotTurnRunner}) come through here, so both take the same lock, write
 * the same history and send the same events.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MatchCommands {

    private final MatchStore matchStore;
    private final GameStateMapper gameStateMapper;
    private final GameEventPublisher eventPublisher;

    /** Puts armies on a territory, spending first the bonus of its continent when the player owns it. */
    public void placeTroops(MatchSession session, int seq, int countryCode, int qty) {
        run(session, seq, GameEventType.TROOPS_ADDED, game -> {
            new ClassicGamePActions(game).placeTroops(seq, qty, countryCode);
            session.logPlacement(seq, game.requireCountry(countryCode), qty);
            return null;
        }, done -> new Play(MatchMove.Type.PLACE, null, countryCode, qty, null));
    }

    public AttackResultVO attack(MatchSession session, int seq, int srcCountryCode, int tgtCountryCode) {
        return run(session, seq, GameEventType.ATTACK_RESULT, game -> {
            ClassicGameCountry source = game.requireCountry(srcCountryCode);
            ClassicGameCountry target = game.requireCountry(tgtCountryCode);
            ClassicGamePlayer defender = target.getOwner();

            AttackResultVO result = new ClassicGamePActions(game).attack(seq, srcCountryCode, tgtCountryCode);

            String outcome = result.isConquered()
                ? " e conquistou o território."
                : ": perdeu " + armies(result.getSrcCountryLoss())
                    + ", a defesa perdeu " + result.getTargetCountryLoss() + ".";
            session.log(session.nameOf(seq) + " atacou " + target.getCountry().getName()
                + " a partir de " + source.getCountry().getName()
                + " (" + dice(result.getAttackers()) + " × " + dice(result.getDefense()) + ")" + outcome);
            if (result.isPlayerDestroyed() && defender != null) {
                session.log(session.nameOf(defender.getPlaySeq()) + " foi eliminado por "
                    + session.nameOf(seq) + ".");
            }
            return result;
        }, result -> new Play(MatchMove.Type.ATTACK, srcCountryCode, tgtCountryCode, null,
            gameStateMapper.toAttackResult(result)));
    }

    /** Sends {@code extra} more armies after the first one into the territory just conquered. */
    public void occupyConquest(MatchSession session, int seq, int extra) {
        run(session, seq, GameEventType.TROOPS_MOVED, game -> {
            PendingConquestVO conquest = game.getPendingConquest();
            new ClassicGamePActions(game).occupyConquest(seq, extra);
            if (extra > 0) {
                session.log(session.nameOf(seq) + " levou mais " + armies(extra) + " para "
                    + game.requireCountry(conquest.tgtCountry()).getCountry().getName() + ".");
            }
            return conquest;
        }, conquest -> extra == 0 ? null
            : new Play(MatchMove.Type.OCCUPY, conquest.srcCountry(), conquest.tgtCountry(), extra, null));
    }

    public void moveTroops(MatchSession session, int seq, int srcCountryCode, int tgtCountryCode, int qty) {
        run(session, seq, GameEventType.TROOPS_MOVED, game -> {
            new ClassicGamePActions(game).moveTroops(seq, srcCountryCode, tgtCountryCode, qty);
            session.log(session.nameOf(seq) + " moveu " + armies(qty)
                + " de " + game.requireCountry(srcCountryCode).getCountry().getName()
                + " para " + game.requireCountry(tgtCountryCode).getCountry().getName() + ".");
            return null;
        }, done -> new Play(MatchMove.Type.MOVE, srcCountryCode, tgtCountryCode, qty, null));
    }

    /** @return the armies received for the exchange */
    public int exchangeCards(MatchSession session, int seq, List<Integer> cardCodes) {
        return run(session, seq, GameEventType.CARDS_EXCHANGED, game -> {
            int troops = new ClassicGamePActions(game).exchangeCards(seq, cardCodes);
            session.log(session.nameOf(seq) + " trocou 3 cartas por " + armies(troops) + ".");
            return troops;
        }, troops -> new Play(MatchMove.Type.EXCHANGE, null, null, troops, null));
    }

    public void endPhase(MatchSession session, int seq) {
        run(session, seq, GameEventType.PHASE_ENDED, game -> {
            ClassicGamePActions actions = new ClassicGamePActions(game);
            switch (game.getTurnPhase()) {
                case ClassicGameConstants.TURN_PHASE_ADD -> {
                    if (game.mustExchangeCards(seq)) {
                        throw new BadRequestException(
                            "Você tem 5 cartas na mão: troque cartas antes de continuar", "MUST_EXCHANGE");
                    }
                    if (game.getTroopsToDeploy(seq) > 0) {
                        throw new BadRequestException(
                            "Ainda há exércitos para colocar no mapa", "TROOPS_REMAINING");
                    }
                    actions.endCurrentTurnAddPhase(seq);
                }
                case ClassicGameConstants.TURN_PHASE_ATTACK -> actions.endCurrentTurnAttackPhase(seq);
                default -> actions.endCurrentTurnMovePhase(seq);
            }
            return null;
        }, done -> null);
    }

    /**
     * Takes the turn away from a player that cannot go on (a bot that failed), skipping what
     * was left of it. Armies not placed stay with the player for the next turn.
     */
    public void forceEndTurn(MatchSession session, int seq) {
        run(session, seq, GameEventType.TURN_CHANGED, game -> {
            game.turnToNextPlayer();
            session.log(session.nameOf(seq) + " passou a vez.");
            return null;
        }, done -> null);
    }

    /** @param play what to tell the other screens about the result of the command; null for nothing */
    private <T> T run(MatchSession session, int seq, GameEventType eventType, Function<ClassicGame, T> command,
                      Function<T, Play> play) {
        session.getLock().lock();
        try {
            ClassicGame game = session.getGame();
            if (game.getMatchStatus() != ClassicGame.MatchStatus.IN_PROGRESS) {
                throw new GameRulesException("A partida já terminou");
            }
            if (game.getCurrentPlayer() != seq) {
                throw new BadRequestException("Não é a sua vez de jogar", "NOT_YOUR_TURN");
            }
            int playerBefore = game.getCurrentPlayer();
            int roundBefore = game.getRound();
            Map<Integer, CountryChange> boardBefore = session.board();

            TurnCardVO cardBefore = game.getPlayer(seq).getLastTurnCard();

            T result = command.apply(game);
            Play played = play.apply(result);
            if (played != null) {
                session.recordMove(played, seq, roundBefore, boardBefore);
            }

            boolean turnChanged = game.getCurrentPlayer() != playerBefore || game.getRound() != roundBefore;
            // Everybody sees that a card was drawn; only its owner sees which one.
            TurnCardVO turnCard = game.getPlayer(seq).getLastTurnCard();
            if (turnCard != cardBefore && turnCard.outcome() == TurnCardVO.EOutcome.DRAWN) {
                session.log(session.nameOf(seq) + " ganhou uma carta.");
            }
            afterCommand(session, turnChanged ? GameEventType.TURN_CHANGED : eventType, turnChanged);
            return result;
        } finally {
            session.getLock().unlock();
        }
    }

    private void afterCommand(MatchSession session, GameEventType eventType, boolean turnChanged) {
        ClassicGame game = session.getGame();
        UUID matchId = session.getMatchId();

        if (game.getMatchStatus() == ClassicGame.MatchStatus.FINISHED) {
            if (session.recordFinish()) {
                ClassicGamePlayer winner = game.getWinner();
                UUID winnerUserId = winner == null ? null : session.userIdOf(winner.getPlaySeq());
                if (winner != null) {
                    session.log(session.nameOf(winner.getPlaySeq()) + " venceu a partida! Objetivo: "
                        + game.describeObjective(winner));
                }
                persist("finish", () -> matchStore.finish(matchId, winnerUserId));
                log.info("Match finished id={} winner={}", matchId, winnerUserId);
            }
            GameStateSnapshot snapshot = gameStateMapper.toSnapshot(session, null);
            eventPublisher.publishMatchEvent(matchId, eventType, snapshot);
            eventPublisher.publishMatchEvent(matchId, GameEventType.MATCH_FINISHED, snapshot);
            return;
        }

        if (turnChanged) {
            session.log("Vez de " + session.nameOf(game.getCurrentPlayer())
                + " (rodada " + game.getRound() + ").");
        }
        UUID turnUserId = session.currentTurnUserId();
        String phase = gameStateMapper.phaseToString(game.getTurnPhase());
        if (session.progressChanged(turnUserId, phase)) {
            persist("progress", () -> matchStore.saveProgress(matchId, turnUserId, phase));
            session.progressPersisted(turnUserId, phase);
        }
        eventPublisher.publishMatchEvent(matchId, eventType, gameStateMapper.toSnapshot(session, null));
    }

    /** The board in memory is the truth of a match; a failed write of its summary must not break a move. */
    private void persist(String what, Runnable write) {
        try {
            write.run();
        } catch (RuntimeException ex) {
            log.error("Could not persist match {}: {}", what, ex.getMessage(), ex);
        }
    }

    private static String dice(int[] values) {
        return Arrays.stream(values).mapToObj(Integer::toString).collect(Collectors.joining(", "));
    }
}
