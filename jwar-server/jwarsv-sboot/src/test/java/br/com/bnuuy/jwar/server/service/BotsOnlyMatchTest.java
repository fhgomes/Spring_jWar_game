package br.com.bnuuy.jwar.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bnuuy.jwar.core.game.bot.EBotLevel;
import br.com.bnuuy.jwar.server.domain.Match;
import br.com.bnuuy.jwar.server.domain.MatchStatus;
import br.com.bnuuy.jwar.server.domain.RoomStatus;
import br.com.bnuuy.jwar.server.domain.User;
import br.com.bnuuy.jwar.server.dto.CreateRoomRequest;
import br.com.bnuuy.jwar.server.dto.GameStateSnapshot;
import br.com.bnuuy.jwar.server.dto.RoomDetail;
import br.com.bnuuy.jwar.server.dto.RoomMemberDto;
import br.com.bnuuy.jwar.server.dto.RoomMessageDto;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.exception.ForbiddenException;
import br.com.bnuuy.jwar.server.exception.MatchLostException;
import br.com.bnuuy.jwar.server.exception.NotFoundException;
import br.com.bnuuy.jwar.server.repository.MatchRepository;
import br.com.bnuuy.jwar.server.repository.RoomRepository;
import br.com.bnuuy.jwar.server.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Rooms with bots and a whole match played by the server, through the services and the
 * database of the {@code test} profile (H2, bots without pause).
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Rooms with bots and a match played to the end by the server")
class BotsOnlyMatchTest {

    private static final long MATCH_DEADLINE_MS = 90_000;

    @Autowired
    private RoomService roomService;
    @Autowired
    private MatchService matchService;
    @Autowired
    private MatchStore matchStore;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private MatchRepository matchRepository;
    @Autowired
    private RoomRepository roomRepository;

    @Test
    @DisplayName("a match of three bots ends with a winner, in memory and in the database")
    void threeBotsPlayToTheEnd() throws InterruptedException {
        // The host is a bot too, so no turn waits for a person.
        User host = newUser("Bot Anfitrião", BotDirectory.PROVIDER);
        UUID roomId = roomService.createRoom(host.getId(), new CreateRoomRequest("Só bots", 3, null)).id();
        // One bot of each level: the host has none and plays at the standard one.
        roomService.addBot(roomId, host.getId(), EBotLevel.EASY);
        roomService.addBot(roomId, host.getId(), EBotLevel.HARD);

        UUID matchId = matchService.startMatch(roomId, host.getId());

        GameStateSnapshot end = awaitFinished(matchId);
        assertThat(end.status()).as("match finished within the deadline, round %s", end.round())
            .isEqualTo(MatchStatus.FINISHED);
        assertThat(end.winnerUserId()).isNotNull();
        assertThat(end.winnerDisplayName()).startsWith("Bot ");
        assertThat(end.winnerObjective()).isNotBlank();
        assertThat(end.players()).allSatisfy(player -> assertThat(player.bot()).isTrue());
        assertThat(end.players()).filteredOn(player -> player.userId().equals(end.winnerUserId()))
            .singleElement().satisfies(winner -> assertThat(winner.territoryCount()).isPositive());
        assertThat(end.log()).hasSizeLessThanOrEqualTo(40);
        assertThat(end.log().get(end.log().size() - 1).text()).contains("venceu a partida");

        Match stored = matchRepository.findById(matchId).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(MatchStatus.FINISHED);
        assertThat(stored.getWinnerUserId()).isEqualTo(end.winnerUserId());
        assertThat(stored.getFinishedAt()).isNotNull();
        assertThat(roomRepository.findById(roomId).orElseThrow().getStatus()).isEqualTo(RoomStatus.CLOSED);

        // The final map stays available, and a finished match takes no more commands.
        assertThat(matchService.getSnapshot(matchId, UUID.randomUUID(), null).status()).isEqualTo(MatchStatus.FINISHED);
        assertThat(roomService.getRoom(roomId, host.getId()).activeMatchId()).isEqualTo(matchId);
    }

    @Test
    @DisplayName("the host fills the room with named bots, each with a free colour, until it is full")
    void hostAddsAndRemovesBots() {
        User ana = newUser("Ana", "guest");
        User bia = newUser("Bia", "guest");
        UUID roomId = roomService.createRoom(ana.getId(), new CreateRoomRequest("Sala da Ana", 3, null)).id();

        assertThatThrownBy(() -> roomService.addBot(roomId, bia.getId(), EBotLevel.MEDIUM)).isInstanceOf(ForbiddenException.class);

        roomService.addBot(roomId, ana.getId(), EBotLevel.MEDIUM);
        RoomDetail full = roomService.addBot(roomId, ana.getId(), EBotLevel.MEDIUM);

        assertThat(full.status()).isEqualTo(RoomStatus.FULL);
        assertThat(full.activeMatchId()).isNull();
        assertThat(full.members()).extracting(RoomMemberDto::bot).containsExactly(false, true, true);
        assertThat(full.members()).extracting(RoomMemberDto::displayName)
            .containsExactly("Ana", "Bot Napoleão", "Bot Cleópatra");
        assertThat(full.members()).extracting(RoomMemberDto::color).doesNotHaveDuplicates();
        assertThatThrownBy(() -> roomService.addBot(roomId, ana.getId(), EBotLevel.MEDIUM))
            .isInstanceOf(BadRequestException.class)
            .extracting(ex -> ((BadRequestException) ex).getCode()).isEqualTo("ROOM_FULL");

        UUID napoleao = full.members().get(1).userId();
        assertThatThrownBy(() -> roomService.removeBot(roomId, ana.getId(), ana.getId()))
            .isInstanceOf(NotFoundException.class);
        RoomDetail afterRemoval = roomService.removeBot(roomId, ana.getId(), napoleao);

        assertThat(afterRemoval.status()).isEqualTo(RoomStatus.OPEN);
        assertThat(afterRemoval.members()).extracting(RoomMemberDto::displayName)
            .containsExactly("Ana", "Bot Cleópatra");

        // When the last person leaves, the bots do not keep the room open.
        roomService.leaveRoom(roomId, ana.getId());
        assertThat(roomRepository.findById(roomId).orElseThrow().getStatus()).isEqualTo(RoomStatus.CLOSED);
    }

    @Test
    @DisplayName("the room chat returns the 50 most recent messages, oldest first")
    void chatHistory() {
        User ana = newUser("Ana", "guest");
        UUID roomId = roomService.createRoom(ana.getId(), new CreateRoomRequest("Conversa", 3, null)).id();
        for (int i = 1; i <= 53; i++) {
            roomService.postMessage(roomId, ana.getId(), "mensagem " + i);
        }

        List<RoomMessageDto> messages = roomService.listMessages(roomId, ana.getId());

        assertThat(messages).hasSize(50);
        assertThat(messages.get(0).text()).isEqualTo("mensagem 4");
        assertThat(messages.get(49).text()).isEqualTo("mensagem 53");
        assertThat(messages.get(0).senderName()).isEqualTo("Ana");
        assertThatThrownBy(() -> roomService.listMessages(roomId, newUser("Bia", "guest").getId()))
            .isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("a match the server no longer has in memory is reported as lost and cleaned up on startup")
    void matchLostAfterRestart() {
        User ana = newUser("Ana", "guest");
        UUID roomId = roomService.createRoom(ana.getId(), new CreateRoomRequest("Antes do restart", 3, null)).id();
        // What a restart leaves behind: the row of a match in progress and nothing in memory.
        UUID lostMatchId = UUID.randomUUID();
        matchStore.create(lostMatchId, roomId, ana.getId(), "ADD");

        assertThatThrownBy(() -> matchService.getSnapshot(lostMatchId, ana.getId(), null))
            .isInstanceOf(MatchLostException.class);
        assertThatThrownBy(() -> matchService.endPhase(lostMatchId, ana.getId()))
            .isInstanceOf(MatchLostException.class);
        assertThatThrownBy(() -> matchService.getSnapshot(UUID.randomUUID(), ana.getId(), null))
            .isInstanceOf(NotFoundException.class);

        matchStore.abandonInterruptedMatches();

        assertThat(matchRepository.findById(lostMatchId).orElseThrow().getStatus()).isEqualTo(MatchStatus.ABANDONED);
        assertThat(roomRepository.findById(roomId).orElseThrow().getStatus()).isEqualTo(RoomStatus.CLOSED);
        assertThat(roomService.getRoom(roomId, ana.getId()).activeMatchId()).isNull();
    }

    private GameStateSnapshot awaitFinished(UUID matchId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + MATCH_DEADLINE_MS;
        GameStateSnapshot snapshot = matchService.getSnapshot(matchId, null, null);
        while (snapshot.status() != MatchStatus.FINISHED && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
            snapshot = matchService.getSnapshot(matchId, null, null);
        }
        return snapshot;
    }

    private User newUser(String displayName, String provider) {
        String uid = provider + "-test-" + UUID.randomUUID();
        Instant now = Instant.now();
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirebaseUid(uid);
        user.setEmail(uid + "@test.local");
        user.setEmailVerified(true);
        user.setDisplayName(displayName);
        user.setProvider(provider);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return userRepository.save(user);
    }
}
