import { useCallback, useEffect, useLayoutEffect, useMemo, useReducer, useState } from 'react';
import type { ContinentSnapshot, CountrySnapshot, GameStateSnapshot, MatchMove } from '@/types/api';

export const REPLAY_SPEEDS = [1, 2, 4] as const;
export type ReplaySpeed = (typeof REPLAY_SPEEDS)[number];
const SPEED_KEY = 'jwar.replay.speed';

/** A move being shown: first what is being tried, then (`done`) what came out of it. */
export interface ReplayStep {
  move: MatchMove;
  done: boolean;
  /** Who held the target before the move. */
  targetOwnerId: string | null;
}

interface State {
  latest: GameStateSnapshot | null;
  /** The board on screen, which may be a few moves behind `latest`. */
  countries: CountrySnapshot[];
  /** Last move already on the board on screen. */
  seq: number;
  queue: MatchMove[];
  active: ReplayStep | null;
  /** Last move shown; stays on the panel while the others keep playing. */
  last: ReplayStep | null;
  /** The viewer asked not to see the moves until the next turn of their own. */
  skipping: boolean;
}

type Action =
  | { type: 'snapshot'; snapshot: GameStateSnapshot; viewerId: string | undefined }
  | { type: 'advance' }
  | { type: 'skip' }
  | { type: 'resume' };

const INITIAL: State = {
  latest: null,
  countries: [],
  seq: 0,
  queue: [],
  active: null,
  last: null,
  skipping: false,
};

function applyMove(countries: CountrySnapshot[], move: MatchMove): CountrySnapshot[] {
  if (move.changes.length === 0) return countries;
  const changes = new Map(move.changes.map((c) => [c.code, c]));
  return countries.map((country) => {
    const change = changes.get(country.code);
    return change ? { ...country, ownerUserId: change.ownerUserId, troops: change.troops } : country;
  });
}

/** Straight to the newest board, showing nothing. */
function jump(state: State, latest: GameStateSnapshot): State {
  return {
    ...state,
    latest,
    countries: latest.countries,
    seq: latest.lastMoveSeq,
    queue: [],
    active: null,
  };
}

/** Starts the next move of the queue or, with none left, settles on the newest board. */
function next(state: State): State {
  const [move, ...queue] = state.queue;
  if (!move) return state.latest ? jump(state, state.latest) : state;
  const target = state.countries.find((c) => c.code === move.tgtCountryCode);
  return { ...state, queue, active: { move, done: false, targetOwnerId: target?.ownerUserId ?? null } };
}

function reducer(state: State, action: Action): State {
  switch (action.type) {
    case 'snapshot': {
      const { snapshot, viewerId } = action;
      if (!state.latest || state.latest.matchId !== snapshot.matchId) {
        return jump({ ...INITIAL }, snapshot);
      }
      // An answer that was overtaken on the way.
      if (snapshot.lastMoveSeq < state.latest.lastMoveSeq) return state;

      // The turn came back to the viewer (or it is over): showing the moves is on again.
      const caughtUp = snapshot.status === 'FINISHED' || snapshot.currentTurnUserId === viewerId;
      if (state.skipping) {
        return { ...jump(state, snapshot), last: null, skipping: !caughtUp };
      }

      const known = state.queue.at(-1)?.seq ?? Math.max(state.seq, state.active?.move.seq ?? 0);
      const fresh = (snapshot.moves ?? []).filter((m) => m.seq > known);
      const missed = snapshot.lastMoveSeq > known && fresh[0]?.seq !== known + 1;
      if (missed) return { ...jump(state, snapshot), last: null };

      let current: State = { ...state, latest: snapshot, queue: [...state.queue, ...fresh] };
      if (current.active) return current;
      // The viewer saw their own moves as they made them.
      while (current.queue[0] && current.queue[0].userId === viewerId) {
        const [own, ...queue] = current.queue;
        current = { ...current, queue, countries: applyMove(current.countries, own), seq: own.seq };
      }
      current = next(current);
      return !current.active && caughtUp ? { ...current, last: null } : current;
    }
    case 'advance': {
      const { active } = state;
      if (!active) return state;
      if (!active.done) {
        const done = { ...active, done: true };
        return {
          ...state,
          active: done,
          last: done,
          countries: applyMove(state.countries, active.move),
          seq: active.move.seq,
        };
      }
      return next(state);
    }
    case 'skip':
      return state.latest ? { ...jump(state, state.latest), last: null, skipping: true } : state;
    case 'resume':
      return { ...state, skipping: false };
  }
}

/** How long each half of a move stays on screen at normal speed: the try and the result. */
function stepMs({ move, done }: ReplayStep): number {
  switch (move.type) {
    case 'PLACE':
      // The first half gives the map time to get there before the territory lights up.
      return done ? 700 : 350;
    case 'ATTACK':
      // The dice roll long enough to wonder, and the result stays long enough to be read.
      return done ? (move.attack?.conquered ? 2000 : 1700) : 1300;
    case 'OCCUPY':
      return done ? 350 : 350;
    case 'MOVE':
      return done ? 500 : 550;
    case 'EXCHANGE':
      return done ? 1000 : 100;
  }
}

function ownersOf(continents: ContinentSnapshot[], countries: CountrySnapshot[]): ContinentSnapshot[] {
  return continents.map((continent) => {
    const inside = countries.filter((c) => c.continentCode === continent.code);
    const owner = inside[0]?.ownerUserId ?? null;
    const whole = owner !== null && inside.every((c) => c.ownerUserId === owner);
    return { ...continent, ownerUserId: whole ? owner : null };
  });
}

function savedSpeed(): ReplaySpeed {
  try {
    const saved = Number(localStorage.getItem(SPEED_KEY));
    return REPLAY_SPEEDS.find((s) => s === saved) ?? 1;
  } catch {
    return 1;
  }
}

/**
 * Shows the moves of the other players one at a time.
 *
 * The server plays at its own pace; this keeps the board on screen a few moves behind and
 * brings it up to date move by move, at the speed the viewer chose. `view` is the match as
 * it should be drawn now: until the last move was shown, it is still the turn of whoever
 * made it, and the match is not over.
 */
export function useMatchReplay(data: GameStateSnapshot | undefined, viewerId: string | undefined) {
  const [state, dispatch] = useReducer(reducer, INITIAL);
  const [speed, setSpeed] = useState<ReplaySpeed>(savedSpeed);

  // Before the paint, so that the result of a move is never seen ahead of the move.
  useLayoutEffect(() => {
    if (data) dispatch({ type: 'snapshot', snapshot: data, viewerId });
  }, [data, viewerId]);

  const { latest, countries, active, skipping } = state;

  useEffect(() => {
    if (!active) return;
    const timer = window.setTimeout(() => dispatch({ type: 'advance' }), stepMs(active) / speed);
    return () => window.clearTimeout(timer);
  }, [active, speed]);

  const view = useMemo<GameStateSnapshot | undefined>(() => {
    if (!latest) return undefined;
    if (!active) return latest;
    const { move } = active;
    const held = new Map<string, number>();
    for (const c of countries) {
      if (c.ownerUserId) held.set(c.ownerUserId, (held.get(c.ownerUserId) ?? 0) + 1);
    }
    return {
      ...latest,
      status: 'IN_PROGRESS',
      winnerUserId: null,
      winnerDisplayName: null,
      winnerObjective: null,
      pendingConquest: undefined,
      currentTurnUserId: move.userId,
      currentPhase:
        move.type === 'MOVE' ? 'MOVE' : move.type === 'PLACE' || move.type === 'EXCHANGE' ? 'ADD' : 'ATTACK',
      round: move.round,
      countries,
      continents: ownersOf(latest.continents, countries),
      players: latest.players.map((p) => {
        const territoryCount = held.get(p.userId) ?? 0;
        return { ...p, territoryCount, eliminated: territoryCount === 0 };
      }),
      log: latest.log.filter((entry) => entry.seq <= move.logSeq - (active.done ? 0 : 1)),
    };
  }, [latest, countries, active]);

  const cycleSpeed = useCallback(() => {
    setSpeed((current) => {
      const following = REPLAY_SPEEDS[(REPLAY_SPEEDS.indexOf(current) + 1) % REPLAY_SPEEDS.length];
      try {
        localStorage.setItem(SPEED_KEY, String(following));
      } catch {
        // Private mode: the choice lasts while the page is open.
      }
      return following;
    });
  }, []);

  return {
    view,
    /** Move on screen, or the last one shown while the others keep playing. */
    step: active ?? state.last,
    /** A move is being shown right now. */
    replaying: !!active,
    speed,
    cycleSpeed,
    skipping,
    skip: useCallback(() => dispatch({ type: 'skip' }), []),
    resume: useCallback(() => dispatch({ type: 'resume' }), []),
  };
}
