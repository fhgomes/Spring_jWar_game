package br.com.bnuuy.jwar.server.service;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.bot.BotAction;
import br.com.bnuuy.jwar.core.game.bot.ClassicGameBot;
import br.com.bnuuy.jwar.core.game.bot.EBotLevel;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.server.dto.MatchLogEntry;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import lombok.Getter;

/**
 * A match while it lives in memory: the engine, who sits at each playing position, the
 * history shown on screen and the lock that serialises every command, human or bot.
 *
 * <p>Nothing here is thread-safe by itself: whoever reads or changes a session holds
 * {@link #getLock()}.</p>
 */
public class MatchSession {

    static final int LOG_CAPACITY = 40;

    /** Who plays at a position. Captured when the match starts, so no database is needed to show a match. */
    /** {@code botLevel} is how well a bot plays; null for a person. */
    public record PlayerInfo(int seq, UUID userId, String displayName, boolean bot, EBotLevel botLevel) {}

    @Getter
    private final UUID matchId;
    @Getter
    private final UUID roomId;
    @Getter
    private final ClassicGame game;
    @Getter
    private final ReentrantLock lock = new ReentrantLock();

    private final Map<Integer, PlayerInfo> playersBySeq = new LinkedHashMap<>();
    private final Deque<MatchLogEntry> log = new ArrayDeque<>();
    private long logSeq;

    // Last placement written to the log, to turn "1 army on X" repeated ten times into one line.
    private long placementLogSeq = -1;
    private int placementPlayer;
    private int placementCountry;
    private int placementQty;

    // What the matches table already knows, to write only when it changes.
    private UUID persistedTurnUserId;
    private String persistedPhase;
    private boolean finishRecorded;

    // The bot of the turn being played, if the current player is one.
    private ClassicGameBot bot;
    private int botSeq;
    private int botRound;
    private int botCommands;
    @Getter
    private int botFailures;

    public MatchSession(UUID roomId, ClassicGame game, List<PlayerInfo> players) {
        this.matchId = game.getMatchId();
        this.roomId = roomId;
        this.game = game;
        players.forEach(player -> playersBySeq.put(player.seq(), player));
    }

    public PlayerInfo player(int seq) {
        return playersBySeq.get(seq);
    }

    public Optional<PlayerInfo> playerOf(UUID userId) {
        return playersBySeq.values().stream().filter(player -> player.userId().equals(userId)).findFirst();
    }

    public UUID userIdOf(int seq) {
        PlayerInfo player = playersBySeq.get(seq);
        return player == null ? null : player.userId();
    }

    public String nameOf(int seq) {
        PlayerInfo player = playersBySeq.get(seq);
        return player == null ? "?" : player.displayName();
    }

    public UUID currentTurnUserId() {
        return userIdOf(game.getCurrentPlayer());
    }

    public boolean isBotTurn() {
        PlayerInfo current = playersBySeq.get(game.getCurrentPlayer());
        return game.getMatchStatus() == ClassicGame.MatchStatus.IN_PROGRESS && current != null && current.bot();
    }

    /* ----- history ----- */

    public void log(String text) {
        log.addLast(new MatchLogEntry(++logSeq, Instant.now(), text));
        while (log.size() > LOG_CAPACITY) {
            log.removeFirst();
        }
    }

    /** Placements in a row by the same player on the same territory are summed into one line. */
    public void logPlacement(int playerSeq, ClassicGameCountry country, int qty) {
        int code = country.getCountry().getCode();
        int total = qty;
        boolean continuesLast = !log.isEmpty() && log.peekLast().seq() == placementLogSeq
            && placementPlayer == playerSeq && placementCountry == code;
        if (continuesLast) {
            total += placementQty;
            log.removeLast();
        }
        log(nameOf(playerSeq) + " colocou " + armies(total) + " em " + country.getCountry().getName() + ".");
        placementLogSeq = logSeq;
        placementPlayer = playerSeq;
        placementCountry = code;
        placementQty = total;
    }

    public List<MatchLogEntry> logEntries() {
        return new ArrayList<>(log);
    }

    public static String armies(int qty) {
        return qty == 1 ? "1 exército" : qty + " exércitos";
    }

    /* ----- what is already in the database ----- */

    public boolean progressChanged(UUID turnUserId, String phase) {
        return !java.util.Objects.equals(turnUserId, persistedTurnUserId)
            || !java.util.Objects.equals(phase, persistedPhase);
    }

    public void progressPersisted(UUID turnUserId, String phase) {
        persistedTurnUserId = turnUserId;
        persistedPhase = phase;
    }

    /** True only the first time it is called: the end of a match is recorded once. */
    public boolean recordFinish() {
        if (finishRecorded) {
            return false;
        }
        finishRecorded = true;
        return true;
    }

    /* ----- bot of the turn ----- */

    /**
     * Next command of the bot playing the current turn. A bot lives for one turn, and a turn
     * that asks for more commands than the bot itself says it needs is cut.
     */
    public BotAction nextBotAction() {
        int seq = game.getCurrentPlayer();
        if (bot == null || botSeq != seq || botRound != game.getRound()) {
            EBotLevel level = playersBySeq.get(seq).botLevel();
            bot = new ClassicGameBot(game, seq, level == null ? EBotLevel.standard() : level);
            botSeq = seq;
            botRound = game.getRound();
            botCommands = 0;
        }
        if (++botCommands > bot.maxCommandsPerTurn()) {
            throw new IllegalStateException("bot passed the command limit of a turn");
        }
        return bot.nextAction();
    }

    public void botFailed() {
        botFailures++;
    }

    public void botPlayed() {
        botFailures = 0;
    }
}
