package br.com.bnuuy.jwar.server.service;

import br.com.bnuuy.jwar.server.domain.Match;
import br.com.bnuuy.jwar.server.domain.MatchStatus;
import br.com.bnuuy.jwar.server.domain.Room;
import br.com.bnuuy.jwar.server.domain.RoomStatus;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.exception.NotFoundException;
import br.com.bnuuy.jwar.server.repository.MatchRepository;
import br.com.bnuuy.jwar.server.repository.RoomRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the database keeps about a match: that it exists, whose turn it is and how it ended.
 * The board itself lives only in memory ({@link MatchRegistry}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MatchStore {

    private final MatchRepository matchRepository;
    private final RoomRepository roomRepository;

    @Transactional
    public void create(UUID matchId, UUID roomId, UUID turnUserId, String phase) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new NotFoundException("Sala não encontrada"));
        if (room.getStatus() != RoomStatus.OPEN && room.getStatus() != RoomStatus.FULL) {
            throw new BadRequestException("Sala não está apta a iniciar partida", "ROOM_NOT_READY");
        }
        Instant now = Instant.now();
        Match match = new Match();
        match.setId(matchId);
        match.setRoomId(roomId);
        match.setStatus(MatchStatus.IN_PROGRESS);
        match.setStartedAt(now);
        match.setCurrentTurnUserId(turnUserId);
        match.setCurrentPhase(phase);
        matchRepository.save(match);

        room.setStatus(RoomStatus.IN_PROGRESS);
        room.setStartedAt(now);
        room.setUpdatedAt(now);
        roomRepository.save(room);
    }

    @Transactional
    public void saveProgress(UUID matchId, UUID turnUserId, String phase) {
        matchRepository.findById(matchId).ifPresent(match -> {
            match.setCurrentTurnUserId(turnUserId);
            match.setCurrentPhase(phase);
            matchRepository.save(match);
        });
    }

    @Transactional
    public void finish(UUID matchId, UUID winnerUserId) {
        matchRepository.findById(matchId).ifPresent(match -> {
            match.setStatus(MatchStatus.FINISHED);
            match.setFinishedAt(Instant.now());
            match.setWinnerUserId(winnerUserId);
            matchRepository.save(match);
            closeRoom(match.getRoomId());
        });
    }

    /**
     * A match found IN_PROGRESS when the server comes up was being played by a process that
     * no longer exists, so nobody can continue it: it is marked abandoned and its room is
     * closed, which frees the players to open another one.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void abandonInterruptedMatches() {
        List<Match> interrupted = matchRepository.findByStatusOrderByStartedAtDesc(MatchStatus.IN_PROGRESS);
        for (Match match : interrupted) {
            match.setStatus(MatchStatus.ABANDONED);
            match.setFinishedAt(Instant.now());
            matchRepository.save(match);
            closeRoom(match.getRoomId());
        }
        if (!interrupted.isEmpty()) {
            log.warn("{} match(es) interrupted by a restart were marked as abandoned", interrupted.size());
        }
    }

    private void closeRoom(UUID roomId) {
        roomRepository.findById(roomId).ifPresent(room -> {
            Instant now = Instant.now();
            room.setStatus(RoomStatus.CLOSED);
            room.setEndedAt(now);
            room.setUpdatedAt(now);
            roomRepository.save(room);
        });
    }
}
