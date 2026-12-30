// Backend DTO contract — the source of truth is
// specs/013-dev-playable/contract.md (it wins over older specs and code).

export type RoomStatus = 'OPEN' | 'FULL' | 'IN_PROGRESS' | 'FINISHED' | 'CLOSED';
export type MatchStatus = 'LOBBY' | 'IN_PROGRESS' | 'FINISHED';
export type GamePhase = 'ADD' | 'ATTACK' | 'MOVE';

/** The six engine colours (contract §3). */
export type ArmyColor = 'RED' | 'BLUE' | 'GREEN' | 'YELLOW' | 'PURPLE' | 'GRAY';

// ---------------- Auth / user ----------------------------------------

/** `GET /api/me`. `email`/`firebaseUid` may be synthetic in guest mode and are not shown. */
export interface UserResponse {
  id: string;
  displayName: string;
  /** "guest", "email", "google"... */
  provider: string;
  createdAt: string;
  email?: string | null;
  firebaseUid?: string | null;
  photoUrl?: string | null;
}

/** `POST /api/auth/guest` → 201. */
export interface GuestAuthResponse {
  token: string;
  user: UserResponse;
}

export interface UpdateUserRequest {
  displayName?: string;
  photoUrl?: string | null;
}

// ---------------- Rooms -----------------------------------------------

/** Row of `GET /api/rooms?status=open`. */
export interface RoomSummary {
  id: string;
  name: string;
  hostNickname: string;
  memberCount: number;
  maxPlayers: number;
  status: RoomStatus;
  hasPassword: boolean;
  createdAt: string;
}

/** How well a bot plays. */
export type BotLevel = 'EASY' | 'MEDIUM' | 'HARD';

export interface RoomMemberDto {
  userId: string;
  displayName: string;
  color: ArmyColor | null;
  isHost: boolean;
  bot: boolean;
  /** Only for bots. */
  botLevel?: BotLevel;
  joinedAt: string;
}

export interface RoomDetail {
  id: string;
  name: string;
  hostUserId: string;
  status: RoomStatus;
  maxPlayers: number;
  members: RoomMemberDto[];
  hasPassword: boolean;
  /** Match in progress, or the last finished one, of this room. */
  activeMatchId?: string | null;
}

export interface CreateRoomRequest {
  name: string;
  /** 3 to 6. */
  maxPlayers: number;
  password?: string;
}

export interface RoomMessageDto {
  id: string;
  senderId: string;
  senderName: string;
  text: string;
  sentAt: string;
}

/** `POST /api/rooms/{id}/start`. */
export interface StartMatchResponse {
  matchId: string;
}

/** Row of `GET /api/me/matches`. */
export interface MatchSummary {
  matchId: string;
  roomId: string;
  roomName: string;
  status: MatchStatus;
  startedAt: string | null;
  finishedAt: string | null;
  winnerUserId: string | null;
  currentTurnUserId: string | null;
  currentPhase: GamePhase | null;
}

// ---------------- Match / Game ---------------------------------------

export interface PlayerSnapshot {
  userId: string;
  displayName: string;
  color: ArmyColor;
  seq: number;
  bot: boolean;
  /** Only for bots. */
  botLevel?: BotLevel;
  troopsAvailable: number;
  cardCount: number;
  territoryCount: number;
  eliminated: boolean;
}

export interface CountrySnapshot {
  /** Numeric engine code — what the action endpoints take. */
  code: number;
  /** Engine enum name (`EClassicCountries.name()`). */
  key: string;
  /** PT-BR display name, ready to show. */
  name: string;
  continentCode: number;
  ownerUserId: string | null;
  troops: number;
  /** Codes of the bordering countries. */
  neighbors: number[];
}

export interface ContinentSnapshot {
  code: number;
  key: string;
  name: string;
  reward: number;
  ownerUserId: string | null;
  /** Bonus troops of this continent its owner still has to place; they only fit inside it. */
  troopsPending?: number;
}

export interface LogEntry {
  seq: number;
  at: string;
  /** PT-BR, ready to show. */
  text: string;
}

export type CardShape = 'CIRCLE' | 'TRIANGLE' | 'SQUARE' | 'JOKER';

export interface CardSnapshot {
  code: number;
  /** null for jokers. */
  countryKey: string | null;
  countryName: string | null;
  shape: CardShape;
}

/** What the last finished turn of the caller brought. */
export interface TurnCardSnapshot {
  round: number;
  outcome: 'DRAWN' | 'NO_CONQUEST' | 'HAND_FULL';
  /** Only when one was drawn. */
  card?: CardSnapshot;
}

/** Something a player did on the board and what it changed. */
export interface MatchMove {
  seq: number;
  type: 'PLACE' | 'ATTACK' | 'OCCUPY' | 'MOVE' | 'EXCHANGE';
  userId: string;
  round: number;
  srcCountryCode?: number;
  tgtCountryCode?: number;
  /** Armies placed, moved or received. */
  qty?: number;
  attack?: AttackResultDto;
  /** Last line of the log when the move was over. */
  logSeq: number;
  /** Every country whose owner or armies changed, as it is after the move. */
  changes: { code: number; ownerUserId: string | null; troops: number }[];
}

export interface PendingConquest {
  srcCountryCode: number;
  tgtCountryCode: number;
  /** Armies that may follow the one already there: 0 to this. */
  maxExtra: number;
}

export interface GameStateSnapshot {
  matchId: string;
  roomId: string;
  status: MatchStatus;
  currentTurnUserId: string;
  currentPhase: GamePhase;
  /** Starts at 1. */
  round: number;
  /** Before this round a completed objective does not end the match. */
  firstVictoryRound: number;
  players: PlayerSnapshot[];
  countries: CountrySnapshot[];
  continents: ContinentSnapshot[];
  /** Last 40 entries, chronological. */
  log: LogEntry[];
  /** Number of the last move made in the match. */
  lastMoveSeq: number;
  /** Moves after the one asked for in `?movesAfter=`; actions bring the last few. */
  moves?: MatchMove[];
  winnerUserId: string | null;
  winnerDisplayName: string | null;
  winnerObjective: string | null;
  /** Just conquered: the attacker must choose how many more armies go in before anything else. */
  pendingConquest?: PendingConquest;

  // Caller's point of view — absent when the caller is not a player.
  myObjective?: string | null;
  myCards?: CardSnapshot[];
  /** Troops the caller still has to place (general + continent bonus). */
  troopsToDeploy?: number;
  /** 5 cards in hand during the caller's own ADD phase. */
  mustExchange?: boolean;
  /** At least one valid exchange in hand. */
  canExchange?: boolean;
  /** Troops awarded by the next exchange. */
  exchangePrize?: number;
  /** The turn the caller is in already earned the card that comes at its end. */
  cardEarned?: boolean;
  lastTurnCard?: TurnCardSnapshot;
}

export interface AttackResultDto {
  srcCountry: number;
  targetCountry: number;
  /** Attacker dice, as rolled by the server (always the maximum allowed). */
  attackers: number[];
  defense: number[];
  srcCountryLoss: number;
  targetCountryLoss: number;
  conquered: boolean;
  playerDestroyed: boolean;
}

/** `POST /api/matches/{id}/attack`. */
export interface AttackResponse {
  result: AttackResultDto;
  state: GameStateSnapshot;
}

/** `POST /api/matches/{id}/exchange-cards`. */
export interface ExchangeCardsResponse {
  troopsAwarded: number;
  state: GameStateSnapshot;
}

/** STOMP envelope on `/topic/rooms/{id}` and `/topic/matches/{id}`. */
export interface GameEvent<T = unknown> {
  type: string;
  matchId?: string | null;
  payload: T;
  timestamp: string;
}
