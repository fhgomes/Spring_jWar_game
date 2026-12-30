package br.com.bnuuy.jwar.server.service;

import br.com.bnuuy.jwar.core.game.ClassicGame;
import br.com.bnuuy.jwar.core.game.ClassicGameLobby;
import br.com.bnuuy.jwar.core.game.bot.EBotLevel;
import br.com.bnuuy.jwar.core.game.domain.AttackResultVO;
import br.com.bnuuy.jwar.core.game.domain.ClassicGamePlayer;
import br.com.bnuuy.jwar.core.game.map.EGameColors;
import br.com.bnuuy.jwar.core.game.utils.ClassicGameDist;
import br.com.bnuuy.jwar.server.api.mapper.GameStateMapper;
import br.com.bnuuy.jwar.server.domain.Match;
import br.com.bnuuy.jwar.server.domain.Room;
import br.com.bnuuy.jwar.server.domain.RoomMember;
import br.com.bnuuy.jwar.server.domain.RoomStatus;
import br.com.bnuuy.jwar.server.domain.User;
import br.com.bnuuy.jwar.server.dto.AttackResponse;
import br.com.bnuuy.jwar.server.dto.ExchangeCardsResponse;
import br.com.bnuuy.jwar.server.dto.GameEventType;
import br.com.bnuuy.jwar.server.dto.GameStateSnapshot;
import br.com.bnuuy.jwar.server.dto.MatchSummary;
import br.com.bnuuy.jwar.server.dto.StartMatchResponse;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.exception.ForbiddenException;
import br.com.bnuuy.jwar.server.exception.MatchLostException;
import br.com.bnuuy.jwar.server.exception.NotFoundException;
import br.com.bnuuy.jwar.server.repository.MatchRepository;
import br.com.bnuuy.jwar.server.repository.RoomRepository;
import br.com.bnuuy.jwar.server.repository.UserRepository;
import br.com.bnuuy.jwar.server.service.MatchSession.PlayerInfo;
import br.com.bnuuy.jwar.server.ws.GameEventPublisher;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What a person can do with a match: start it, look at it and play their own turn
 * (specs/013-dev-playable/contract.md §5). The rules are the engine's; the commands
 * themselves are in {@link MatchCommands}, shared with the bots.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MatchService {

    private static final String UNNAMED_PLAYER = "Jogador";
    private static final int MOVES_WITH_COMMAND = 5;

    private final RoomRepository roomRepository;
    private final MatchRepository matchRepository;
    private final UserRepository userRepository;
    private final MatchRegistry matchRegistry;
    private final MatchStore matchStore;
    private final MatchCommands commands;
    private final BotTurnRunner botTurnRunner;
    private final RoomService roomService;
    private final GameStateMapper gameStateMapper;
    private final GameEventPublisher eventPublisher;

    /** @return the id of the match that started */
    public UUID startMatch(UUID roomId, UUID actingUserId) {
        Room room = roomService.loadRoom(roomId);
        roomService.ensureHost(room, actingUserId);
        if (room.getStatus() != RoomStatus.OPEN && room.getStatus() != RoomStatus.FULL) {
            throw new BadRequestException("Sala não está apta a iniciar partida", "ROOM_NOT_READY");
        }
        int memberCount = room.getMembers().size();
        if (memberCount < 3) {
            throw new BadRequestException("Partida exige ao menos 3 jogadores", "NOT_ENOUGH_PLAYERS");
        }
        if (memberCount > 6) {
            throw new BadRequestException("Partida não pode ter mais de 6 jogadores", "TOO_MANY_PLAYERS");
        }

        List<UUID> memberIds = room.getMembers().stream().map(RoomMember::getUserId).toList();
        Map<UUID, User> usersById = userRepository.findAllById(memberIds).stream()
            .collect(Collectors.toMap(User::getId, user -> user));

        ClassicGame game = new ClassicGame(new ClassicGameDist());
        ClassicGameLobby lobby = new ClassicGameLobby(game);
        for (RoomMember member : room.getMembers()) {
            User user = usersById.get(member.getUserId());
            if (user == null) {
                throw new NotFoundException("Usuário do membro não encontrado");
            }
            ClassicGamePlayer player = new ClassicGamePlayer(user.getId().toString(), displayName(user));
            // The colour picked in the room is the colour on the board: the engine only draws for who has none.
            player.setColor(EGameColors.valueOf(member.getColor()));
            lobby.joinLobby(player);
        }
        lobby.startMatch();

        Map<UUID, EBotLevel> botLevels = new HashMap<>();
        room.getMembers().stream()
            .filter(member -> member.getBotLevel() != null)
            .forEach(member -> botLevels.put(member.getUserId(), member.getBotLevel()));
        List<PlayerInfo> players = new ArrayList<>();
        for (ClassicGamePlayer player : game.getPlayers()) {
            User user = usersById.get(UUID.fromString(player.getUserId()));
            boolean bot = BotDirectory.isBot(user);
            // A bot seated before levels existed has none: it plays at the standard one.
            EBotLevel level = bot ? botLevels.getOrDefault(user.getId(), EBotLevel.standard()) : null;
            players.add(new PlayerInfo(player.getPlaySeq(), user.getId(), displayName(user), bot, level));
        }
        MatchSession session = new MatchSession(roomId, game, players);
        session.log("A partida começou. Na primeira rodada cada jogador só coloca exércitos.");
        session.log("Vez de " + session.nameOf(game.getCurrentPlayer()) + " (rodada " + game.getRound() + ").");

        UUID matchId = session.getMatchId();
        UUID turnUserId = session.currentTurnUserId();
        String phase = gameStateMapper.phaseToString(game.getTurnPhase());
        matchStore.create(matchId, roomId, turnUserId, phase);
        session.progressPersisted(turnUserId, phase);
        matchRegistry.register(session);

        eventPublisher.publishRoomEvent(roomId, GameEventType.MATCH_STARTED, new StartMatchResponse(matchId));
        eventPublisher.publishMatchEvent(matchId, GameEventType.MATCH_STARTED,
            gameStateMapper.toSnapshot(session, null));
        log.info("Match started id={} room={}", matchId, roomId);
        botTurnRunner.nudge(matchId);
        return matchId;
    }

    /**
     * Anyone signed in may watch a match; what is private to a player only goes to that player.
     *
     * @param movesAfter last move the caller already knows; null when it only wants the board
     */
    public GameStateSnapshot getSnapshot(UUID matchId, UUID userId, Long movesAfter) {
        return gameStateMapper.toSnapshot(requireSession(matchId), userId,
            movesAfter == null ? Long.MAX_VALUE : movesAfter);
    }

    public GameStateSnapshot addTroops(UUID matchId, UUID userId, int countryCode, int qty) {
        MatchSession session = requireSession(matchId);
        commands.placeTroops(session, requirePlayer(session, userId), countryCode, qty);
        return stateAfterCommand(session, userId);
    }

    public AttackResponse attack(UUID matchId, UUID userId, int srcCountryCode, int tgtCountryCode) {
        MatchSession session = requireSession(matchId);
        AttackResultVO result = commands.attack(session, requirePlayer(session, userId),
            srcCountryCode, tgtCountryCode);
        return new AttackResponse(gameStateMapper.toAttackResult(result), stateAfterCommand(session, userId));
    }

    public GameStateSnapshot occupyConquest(UUID matchId, UUID userId, int extra) {
        MatchSession session = requireSession(matchId);
        commands.occupyConquest(session, requirePlayer(session, userId), extra);
        return stateAfterCommand(session, userId);
    }

    public GameStateSnapshot moveTroops(UUID matchId, UUID userId, int srcCountryCode, int tgtCountryCode, int qty) {
        MatchSession session = requireSession(matchId);
        commands.moveTroops(session, requirePlayer(session, userId), srcCountryCode, tgtCountryCode, qty);
        return stateAfterCommand(session, userId);
    }

    public GameStateSnapshot endPhase(UUID matchId, UUID userId) {
        MatchSession session = requireSession(matchId);
        commands.endPhase(session, requirePlayer(session, userId));
        return stateAfterCommand(session, userId);
    }

    public ExchangeCardsResponse exchangeCards(UUID matchId, UUID userId, List<Integer> cardCodes) {
        MatchSession session = requireSession(matchId);
        int troops = commands.exchangeCards(session, requirePlayer(session, userId), cardCodes);
        return new ExchangeCardsResponse(troops, stateAfterCommand(session, userId));
    }

    @Transactional(readOnly = true)
    public List<MatchSummary> listMyMatches(UUID userId) {
        List<Match> matches = matchRepository.findByParticipantUserId(userId);
        Map<UUID, String> roomNames = roomRepository
            .findAllById(matches.stream().map(Match::getRoomId).distinct().toList()).stream()
            .collect(Collectors.toMap(Room::getId, Room::getName));
        return matches.stream()
            .map(match -> new MatchSummary(
                match.getId(),
                match.getRoomId(),
                roomNames.get(match.getRoomId()),
                match.getStatus(),
                match.getStartedAt(),
                match.getFinishedAt(),
                match.getWinnerUserId(),
                match.getCurrentTurnUserId(),
                match.getCurrentPhase()
            )).toList();
    }

    /* ----- helpers ----- */

    private GameStateSnapshot stateAfterCommand(MatchSession session, UUID userId) {
        // The command may have handed the turn to a bot.
        botTurnRunner.nudge(session.getMatchId());
        // The move just made and, at most, what a quick bot did right after it.
        return gameStateMapper.toSnapshot(session, userId, session.getLastMoveSeq() - MOVES_WITH_COMMAND);
    }

    private MatchSession requireSession(UUID matchId) {
        MatchSession session = matchRegistry.get(matchId);
        if (session != null) {
            return session;
        }
        if (matchRepository.existsById(matchId)) {
            throw new MatchLostException("Esta partida se perdeu quando o servidor reiniciou");
        }
        throw new NotFoundException("Partida não encontrada");
    }

    private int requirePlayer(MatchSession session, UUID userId) {
        return session.playerOf(userId)
            .map(PlayerInfo::seq)
            .orElseThrow(() -> new ForbiddenException("Você não é participante desta partida"));
    }

    private static String displayName(User user) {
        String name = user.getDisplayName();
        return name == null || name.isBlank() ? UNNAMED_PLAYER : name;
    }
}
