package br.com.bnuuy.jwar.server.service;

import br.com.bnuuy.jwar.core.game.bot.BotAction;
import jakarta.annotation.PreDestroy;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Plays the turns of the bots. Whenever the player of the turn is a bot, one command of
 * it runs after a pause, off the request thread, and the next is scheduled: people see the
 * bot playing move by move.
 *
 * <p>A bot never holds a match: a command that fails ends its turn, and a bot that cannot
 * even pass the turn stops being scheduled instead of spinning.</p>
 */
@Component
@Slf4j
public class BotTurnRunner {

    private static final int MAX_FAILURES_IN_A_ROW = 3;

    private final MatchRegistry matchRegistry;
    private final MatchCommands commands;
    private final long actionDelayMs;
    private final Set<UUID> scheduled = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "jwar-bots");
        thread.setDaemon(true);
        return thread;
    });

    public BotTurnRunner(MatchRegistry matchRegistry, MatchCommands commands,
                         @Value("${app.bots.action-delay-ms:600}") long actionDelayMs) {
        this.matchRegistry = matchRegistry;
        this.commands = commands;
        this.actionDelayMs = Math.max(0, actionDelayMs);
    }

    /** Called when a match starts and after every command: schedules the next bot move, if it is a bot's turn. */
    public void nudge(UUID matchId) {
        MatchSession session = matchRegistry.get(matchId);
        if (session == null || !isBotTurn(session)) {
            return;
        }
        if (scheduled.add(matchId)) {
            try {
                scheduler.schedule(() -> step(matchId), actionDelayMs, TimeUnit.MILLISECONDS);
            } catch (RejectedExecutionException shuttingDown) {
                scheduled.remove(matchId);
            }
        }
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }

    private boolean isBotTurn(MatchSession session) {
        session.getLock().lock();
        try {
            return session.isBotTurn() && session.getBotFailures() < MAX_FAILURES_IN_A_ROW;
        } finally {
            session.getLock().unlock();
        }
    }

    private void step(UUID matchId) {
        scheduled.remove(matchId);
        MatchSession session = matchRegistry.get(matchId);
        if (session == null) {
            return;
        }
        try {
            playOneCommand(session);
        } catch (RuntimeException ex) {
            session.botFailed();
            log.error("Bot could not even pass the turn in match {}", matchId, ex);
        } finally {
            nudge(matchId);
        }
    }

    private void playOneCommand(MatchSession session) {
        session.getLock().lock();
        try {
            if (!session.isBotTurn()) {
                return;
            }
            int seq = session.getGame().getCurrentPlayer();
            try {
                apply(session, seq, session.nextBotAction());
            } catch (RuntimeException ex) {
                log.warn("Bot {} failed in match {}, its turn ends here: {}",
                    session.nameOf(seq), session.getMatchId(), ex.toString());
                commands.forceEndTurn(session, seq);
            }
            session.botPlayed();
        } finally {
            session.getLock().unlock();
        }
    }

    private void apply(MatchSession session, int seq, BotAction action) {
        switch (action.type()) {
            case EXCHANGE_CARDS -> commands.exchangeCards(session, seq, action.cardCodes());
            case PLACE_TROOPS -> commands.placeTroops(session, seq, action.tgtCountry(), action.qty());
            case ATTACK -> commands.attack(session, seq, action.srcCountry(), action.tgtCountry());
            case OCCUPY_CONQUEST -> commands.occupyConquest(session, seq, action.qty());
            case MOVE_TROOPS -> commands.moveTroops(session, seq, action.srcCountry(), action.tgtCountry(),
                action.qty());
            case END_PHASE -> commands.endPhase(session, seq);
        }
    }
}
