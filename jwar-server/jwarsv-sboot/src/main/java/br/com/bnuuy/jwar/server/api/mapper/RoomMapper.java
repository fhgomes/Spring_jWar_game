package br.com.bnuuy.jwar.server.api.mapper;

import br.com.bnuuy.jwar.server.domain.Match;
import br.com.bnuuy.jwar.server.domain.MatchStatus;
import br.com.bnuuy.jwar.server.domain.Room;
import br.com.bnuuy.jwar.server.domain.RoomMember;
import br.com.bnuuy.jwar.server.domain.User;
import br.com.bnuuy.jwar.server.dto.RoomDetail;
import br.com.bnuuy.jwar.server.dto.RoomMemberDto;
import br.com.bnuuy.jwar.server.dto.RoomMessageDto;
import br.com.bnuuy.jwar.server.dto.RoomSummary;
import br.com.bnuuy.jwar.server.repository.MatchRepository;
import br.com.bnuuy.jwar.server.repository.UserRepository;
import br.com.bnuuy.jwar.server.service.BotDirectory;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RoomMapper {

    /** A room points at the match being played or, after it, at the last one that ended. */
    private static final List<MatchStatus> SHOWN_MATCHES = List.of(MatchStatus.IN_PROGRESS, MatchStatus.FINISHED);

    private final UserRepository userRepository;
    private final MatchRepository matchRepository;

    public RoomSummary toSummary(Room room) {
        String hostNick = userRepository.findById(room.getHostUserId())
            .map(User::getDisplayName)
            .orElse(null);
        return new RoomSummary(
            room.getId(),
            room.getName(),
            hostNick,
            room.getMembers().size(),
            room.getMaxPlayers(),
            room.getStatus(),
            room.hasPassword(),
            room.getCreatedAt()
        );
    }

    public RoomDetail toDetail(Room room) {
        List<UUID> memberIds = room.getMembers().stream().map(RoomMember::getUserId).toList();
        Map<UUID, User> usersById = userRepository.findAllById(memberIds).stream()
            .collect(Collectors.toMap(User::getId, u -> u));
        List<RoomMemberDto> members = room.getMembers().stream()
            .map(m -> new RoomMemberDto(
                m.getUserId(),
                usersById.containsKey(m.getUserId()) ? usersById.get(m.getUserId()).getDisplayName() : null,
                m.getColor(),
                m.isHost(),
                BotDirectory.isBot(usersById.get(m.getUserId())),
                m.getBotLevel() == null ? null : m.getBotLevel().name(),
                m.getJoinedAt()
            ))
            .toList();
        return new RoomDetail(
            room.getId(),
            room.getName(),
            room.getHostUserId(),
            room.getStatus(),
            room.getMaxPlayers(),
            members,
            room.hasPassword(),
            matchRepository.findFirstByRoomIdAndStatusInOrderByStartedAtDesc(room.getId(), SHOWN_MATCHES)
                .map(Match::getId)
                .orElse(null)
        );
    }

    public RoomMessageDto toMessageDto(br.com.bnuuy.jwar.server.domain.RoomMessage message, String senderName) {
        return new RoomMessageDto(
            message.getId(),
            message.getSenderUserId(),
            senderName,
            message.getText(),
            message.getSentAt()
        );
    }
}
