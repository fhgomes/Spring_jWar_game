package br.com.bnuuy.jwar.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.ClassicGameConstants;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.CountriesBordersUtil;
import br.com.bnuuy.jwar.core.game.map.EClassicCountries;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import br.com.bnuuy.jwar.server.api.mapper.GameStateMapper;
import br.com.bnuuy.jwar.server.dto.CardSnapshot;
import br.com.bnuuy.jwar.server.dto.GameEventType;
import br.com.bnuuy.jwar.server.dto.GameStateSnapshot;
import br.com.bnuuy.jwar.server.dto.MatchLogEntry;
import br.com.bnuuy.jwar.server.dto.MatchMove;
import br.com.bnuuy.jwar.server.dto.MatchMove.CountryChange;
import br.com.bnuuy.jwar.server.dto.PendingConquestSnapshot;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.service.MatchSession.PlayerInfo;
import br.com.bnuuy.jwar.server.ws.GameEventPublisher;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MatchCommands -- turn rules, history and events of a match in memory")
class MatchCommandsTest {

    private final MatchStore matchStore = mock(MatchStore.class);
    private final GameEventPublisher publisher = mock(GameEventPublisher.class);
    private final GameStateMapper mapper = new GameStateMapper();
    private final MatchCommands commands = new MatchCommands(matchStore, mapper, publisher);

    private ClassicGame game;
    private MatchSession session;

    @BeforeEach
    void startMatchOfThreePeople() {
        game = new ClassicGame(new ClassicGameDist());
        List<ClassicGamePlayer> lobby = new ArrayList<>();
        for (String name : List.of("Ana", "Bia", "Caio")) {
            lobby.add(new ClassicGamePlayer(UUID.randomUUID().toString(), name));
        }
        game.startMatch(lobby);
        List<PlayerInfo> players = game.getPlayers().stream()
            .map(p -> new PlayerInfo(p.getPlaySeq(), UUID.fromString(p.getUserId()), p.getNickName(), false, null))
            .toList();
        session = new MatchSession(UUID.randomUUID(), game, players);
    }

    @Test
    @DisplayName("a command out of turn is refused with NOT_YOUR_TURN")
    void outOfTurn() {
        int other = game.getCurrentPlayer() == 1 ? 2 : 1;

        assertThatThrownBy(() -> commands.endPhase(session, other))
            .isInstanceOf(BadRequestException.class)
            .extracting(ex -> ((BadRequestException) ex).getCode())
            .isEqualTo("NOT_YOUR_TURN");
    }

    @Test
    @DisplayName("ending ADD with armies still to place is refused with TROOPS_REMAINING")
    void troopsRemaining() {
        int seq = game.getCurrentPlayer();

        assertThatThrownBy(() -> commands.endPhase(session, seq))
            .isInstanceOf(BadRequestException.class)
            .extracting(ex -> ((BadRequestException) ex).getCode())
            .isEqualTo("TROOPS_REMAINING");
    }

    @Test
    @DisplayName("ending ADD with 5 cards in hand is refused with MUST_EXCHANGE")
    void mustExchange() {
        int seq = game.getCurrentPlayer();
        ClassicGamePlayer player = game.getPlayer(seq);
        for (EClassicCountryCard card : List.of(EClassicCountryCard.BRA, EClassicCountryCard.ARG,
            EClassicCountryCard.PER, EClassicCountryCard.VEN, EClassicCountryCard.MEX)) {
            player.addCard(card);
        }

        assertThatThrownBy(() -> commands.endPhase(session, seq))
            .isInstanceOf(BadRequestException.class)
            .extracting(ex -> ((BadRequestException) ex).getCode())
            .isEqualTo("MUST_EXCHANGE");
    }

    @Test
    @DisplayName("the end of a turn with a conquest tells the table that a card came, and only its owner which one")
    void cardOfTheTurn() {
        int seq = game.getCurrentPlayer();
        game.setTurnPhase(ClassicGameConstants.TURN_PHASE_MOVE);
        game.setHasConqueredCountryThisTurn(true);
        assertThat(snapshotOf(seq).cardEarned()).isTrue();

        commands.endPhase(session, seq);

        GameStateSnapshot mine = snapshotOf(seq);
        assertThat(mine.lastTurnCard().outcome()).isEqualTo("DRAWN");
        assertThat(mine.lastTurnCard().card()).isEqualTo(mine.myCards().get(0));
        assertThat(mine.cardEarned()).isFalse();
        assertThat(snapshotOf(game.getCurrentPlayer()).lastTurnCard()).isNull();
        assertThat(mapper.toSnapshot(session, null).lastTurnCard()).isNull();
        assertThat(session.logEntries()).anyMatch(entry -> entry.text().endsWith(" ganhou uma carta."));
    }

    @Test
    @DisplayName("a joker goes to the screen with its own code, no country and shape JOKER")
    void jokerInTheSnapshot() {
        int seq = game.getCurrentPlayer();
        game.getPlayer(seq).addCard(EClassicCountryCard.JOKER_2);

        assertThat(snapshotOf(seq).myCards()).containsExactly(new CardSnapshot(102, null, null, "JOKER"));
    }

    private GameStateSnapshot snapshotOf(int seq) {
        return mapper.toSnapshot(session, session.userIdOf(seq));
    }

    @Test
    @DisplayName("an attack in the first round is a rule violation of the engine")
    void attackInFirstRound() {
        int seq = game.getCurrentPlayer();
        ClassicGameCountry mine = game.getPlayer(seq).getOwnedCountries().get(0);
        ClassicGameCountry theirs = game.getCountries().stream()
            .filter(country -> country.getOwnerCode() != seq)
            .findFirst().orElseThrow();

        assertThatThrownBy(() -> commands.attack(session, seq,
            mine.getCountry().getCode(), theirs.getCountry().getCode()))
            .isInstanceOf(GameRulesException.class);
    }

    @Test
    @DisplayName("placements in a row on the same territory become one line of history")
    void placementsAreSummed() {
        int seq = game.getCurrentPlayer();
        ClassicGameCountry mine = game.getPlayer(seq).getOwnedCountries().get(0);
        int code = mine.getCountry().getCode();

        commands.placeTroops(session, seq, code, 1);
        commands.placeTroops(session, seq, code, 2);

        List<MatchLogEntry> log = session.logEntries();
        assertThat(log).hasSize(1);
        assertThat(log.get(0).text())
            .isEqualTo(session.nameOf(seq) + " colocou 3 exércitos em " + mine.getCountry().getName() + ".");
        assertThat(mine.getTroopsCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("the history keeps only the 40 most recent lines, numbered in sequence")
    void historyIsBounded() {
        for (int i = 1; i <= 55; i++) {
            session.log("linha " + i);
        }

        List<MatchLogEntry> log = session.logEntries();
        assertThat(log).hasSize(40);
        assertThat(log.get(0).text()).isEqualTo("linha 16");
        assertThat(log.get(39).seq()).isEqualTo(55);
    }

    @Test
    @DisplayName("placing everything and ending ADD in round 1 passes the turn, tells the table and saves whose turn it is")
    void firstRoundTurnPasses() {
        int seq = game.getCurrentPlayer();
        placeEverything(seq);

        commands.endPhase(session, seq);

        int next = game.getCurrentPlayer();
        assertThat(next).isNotEqualTo(seq);
        assertThat(session.logEntries().get(session.logEntries().size() - 1).text())
            .isEqualTo("Vez de " + session.nameOf(next) + " (rodada 1).");
        verify(publisher).publishMatchEvent(eq(session.getMatchId()), eq(GameEventType.TURN_CHANGED), any());
        verify(matchStore).saveProgress(session.getMatchId(), session.userIdOf(next), "ADD");
    }

    /** The bonus of a continent dealt whole to the player only goes inside it; the rest goes anywhere. */
    private void placeEverything(int seq) {
        game.getContinents().stream()
            .filter(continent -> continent.getGamePlayerOwner() == seq && continent.getAvailableTroopsCount() > 0)
            .forEach(continent -> commands.placeTroops(session, seq,
                continent.getCountries().get(0).getCountry().getCode(), continent.getAvailableTroopsCount()));
        int free = game.getPlayer(seq).getAvailableTroops();
        if (free > 0) {
            int anywhere = game.getPlayer(seq).getOwnedCountries().get(0).getCountry().getCode();
            commands.placeTroops(session, seq, anywhere, free);
        }
    }

    @Test
    @DisplayName("a conquest shows up in the snapshot until the player says how many armies go in, and the history tells it")
    void conquestWaitsForTheChoice() {
        for (int turn = 0; turn < 3; turn++) {
            int playing = game.getCurrentPlayer();
            placeEverything(playing);
            commands.endPhase(session, playing);
        }
        int seq = game.getCurrentPlayer();
        placeEverything(seq);
        commands.endPhase(session, seq);
        ClassicGameCountry[] front = frontOf(seq);
        int source = front[0].getCountry().getCode();
        int target = front[1].getCountry().getCode();
        front[0].addTroops(300);
        int guard = 0;
        while (front[1].getOwnerCode() != seq && guard++ < 100) {
            commands.attack(session, seq, source, target);
        }

        assertThat(mapper.toSnapshot(session, null).pendingConquest())
            .isEqualTo(new PendingConquestSnapshot(source, target, 2));
        assertThatThrownBy(() -> commands.endPhase(session, seq)).isInstanceOf(GameRulesException.class);

        commands.occupyConquest(session, seq, 2);

        assertThat(mapper.toSnapshot(session, null).pendingConquest()).isNull();
        assertThat(front[1].getTroopsCount()).isEqualTo(3);
        assertThat(session.logEntries().get(session.logEntries().size() - 1).text()).isEqualTo(
            session.nameOf(seq) + " levou mais 2 exércitos para " + front[1].getCountry().getName() + ".");
    }

    @Test
    @DisplayName("the moves, applied in order to an older board, give the board of now")
    void movesReplayTheBoard() {
        while (game.getRound() == 1) {
            int playing = game.getCurrentPlayer();
            placeEverything(playing);
            commands.endPhase(session, playing);
        }
        int seq = game.getCurrentPlayer();
        placeEverything(seq);
        commands.endPhase(session, seq);
        ClassicGameCountry[] front = frontOf(seq);
        // Not a move: the board to start from has these armies already.
        long known = session.getLastMoveSeq();
        front[0].addTroops(300);
        Map<Integer, CountryChange> board = session.board();
        int source = front[0].getCountry().getCode();
        int target = front[1].getCountry().getCode();
        int guard = 0;
        while (front[1].getOwnerCode() != seq && guard++ < 100) {
            commands.attack(session, seq, source, target);
        }
        commands.occupyConquest(session, seq, 1);
        commands.endPhase(session, seq);
        commands.moveTroops(session, seq, source, target, 4);

        GameStateSnapshot snapshot = mapper.toSnapshot(session, null, known);
        List<MatchMove> moves = snapshot.moves();
        for (MatchMove move : moves) {
            for (CountryChange change : move.changes()) {
                board.put(change.code(), change);
            }
        }

        assertThat(board).isEqualTo(session.board());
        assertThat(moves).extracting(MatchMove::userId).containsOnly(session.userIdOf(seq));
        assertThat(moves.get(0).type()).isEqualTo(MatchMove.Type.ATTACK);
        assertThat(moves.get(0).attack().attackers()).hasSize(3);
        assertThat(moves).extracting(MatchMove::type)
            .endsWith(MatchMove.Type.OCCUPY, MatchMove.Type.MOVE);
        assertThat(snapshot.lastMoveSeq()).isEqualTo(moves.get(moves.size() - 1).seq());
        assertThat(mapper.toSnapshot(session, null).moves()).isEmpty();
    }

    /** An own territory and a neighbour of it held by somebody else: {own, enemy}. */
    private ClassicGameCountry[] frontOf(int seq) {
        for (ClassicGameCountry own : game.getPlayer(seq).getOwnedCountries()) {
            for (EClassicCountries border : CountriesBordersUtil.getBorders(own.getCountry())) {
                if (game.getCountry(border.getCode()).getOwnerCode() != seq) {
                    return new ClassicGameCountry[] {own, game.getCountry(border.getCode())};
                }
            }
        }
        throw new AssertionError("no border with an enemy");
    }

    @Test
    @DisplayName("a forced end of turn hands the match to the next player")
    void forcedEndOfTurn() {
        int seq = game.getCurrentPlayer();

        commands.forceEndTurn(session, seq);

        assertThat(game.getCurrentPlayer()).isNotEqualTo(seq);
        assertThat(session.logEntries()).extracting(MatchLogEntry::text)
            .contains(session.nameOf(seq) + " passou a vez.");
    }

    @Test
    @DisplayName("the snapshot says how much of a continent's bonus is still to be placed, so the screen can cap the amount")
    void continentBonusStillToPlace() {
        int seq = game.getCurrentPlayer();
        UUID me = session.userIdOf(seq);
        int free = game.getPlayer(seq).getAvailableTroops();
        ClassicGameContinent mineNow = game.getContinents().stream()
            .filter(continent -> continent.getGamePlayerOwner() != seq)
            .findFirst().orElseThrow();
        mineNow.changeOwner(seq);
        mineNow.addRoundTroops();
        int reward = mineNow.getContinent().getReward();

        GameStateSnapshot snapshot = mapper.toSnapshot(session, me);

        assertThat(snapshot.continents())
            .filteredOn(continent -> continent.code() == mineNow.getCode())
            .singleElement()
            .satisfies(continent -> {
                assertThat(continent.ownerUserId()).isEqualTo(me);
                assertThat(continent.troopsPending()).isEqualTo(reward);
            });
        assertThat(snapshot.continents())
            .filteredOn(continent -> !me.equals(continent.ownerUserId()))
            .allSatisfy(continent -> assertThat(continent.troopsPending()).isZero());
        int boundToContinents = snapshot.continents().stream()
            .filter(continent -> me.equals(continent.ownerUserId()))
            .mapToInt(continent -> continent.troopsPending())
            .sum();
        assertThat(snapshot.troopsToDeploy()).isEqualTo(free + boundToContinents);
    }

    @Test
    @DisplayName("what is private to a player only appears in that player's snapshot")
    void privateFieldsOnlyForThePlayer() {
        int seq = game.getCurrentPlayer();
        UUID me = session.userIdOf(seq);

        GameStateSnapshot mine = mapper.toSnapshot(session, me);
        GameStateSnapshot publicView = mapper.toSnapshot(session, null);
        GameStateSnapshot stranger = mapper.toSnapshot(session, UUID.randomUUID());

        assertThat(mine.myObjective()).isNotBlank();
        assertThat(mine.myCards()).isEmpty();
        assertThat(mine.troopsToDeploy()).isEqualTo(game.getTroopsToDeploy(seq)).isPositive();
        assertThat(mine.mustExchange()).isFalse();
        assertThat(mine.canExchange()).isFalse();
        assertThat(mine.exchangePrize()).isEqualTo(4);
        for (GameStateSnapshot other : List.of(publicView, stranger)) {
            assertThat(other.myObjective()).isNull();
            assertThat(other.myCards()).isNull();
            assertThat(other.troopsToDeploy()).isNull();
            assertThat(other.mustExchange()).isNull();
            assertThat(other.canExchange()).isNull();
            assertThat(other.exchangePrize()).isNull();
        }
        assertThat(mine.currentPhase()).isEqualTo("ADD");
        assertThat(mine.round()).isEqualTo(1);
        assertThat(mine.currentTurnUserId()).isEqualTo(me);
        assertThat(mine.countries()).hasSize(42)
            .allSatisfy(country -> {
                assertThat(country.key()).isNotBlank();
                assertThat(country.neighbors()).isNotEmpty();
                assertThat(country.ownerUserId()).isNotNull();
            });
        assertThat(mine.continents()).hasSize(6)
            .allSatisfy(continent -> assertThat(continent.reward()).isPositive());
        assertThat(mine.players()).hasSize(3)
            .allSatisfy(player -> {
                assertThat(player.territoryCount()).isEqualTo(14);
                assertThat(player.eliminated()).isFalse();
                assertThat(player.bot()).isFalse();
            });
    }
}
