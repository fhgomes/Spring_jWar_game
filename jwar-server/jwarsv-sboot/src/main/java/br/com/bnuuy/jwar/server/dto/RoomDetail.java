package br.com.bnuuy.jwar.server.dto;

import br.com.bnuuy.jwar.server.domain.RoomStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;

public record RoomDetail(
    UUID id,
    String name,
    UUID hostUserId,
    RoomStatus status,
    int maxPlayers,
    List<RoomMemberDto> members,
    boolean hasPassword,
    /** The match being played in the room or, failing that, the last one that ended. Absent before the first. */
    @JsonInclude(JsonInclude.Include.NON_NULL) UUID activeMatchId
) {}
