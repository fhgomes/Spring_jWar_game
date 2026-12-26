package br.com.bnuuy.jwar.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameContinent;
import br.com.bnuuy.jwar.core.game.domain.ClassicGameCountry;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EClassicCountryCard;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import br.com.bnuuy.jwar.server.api.mapper.GameStateMapper;
import br.com.bnuuy.jwar.server.dto.GameEventType;
import br.com.bnuuy.jwar.server.dto.GameStateSnapshot;
import br.com.bnuuy.jwar.server.dto.MatchLogEntry;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.service.MatchSession.PlayerInfo;
import br.com.bnuuy.jwar.server.ws.GameEventPublisher;
import java.util.ArrayList;
import java.util.List;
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
