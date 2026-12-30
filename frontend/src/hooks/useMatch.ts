import { useCallback, useRef } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient, isApiError } from '@/lib/api';
import { useStompTopic } from '@/hooks/useStompTopic';
import type { GameStateSnapshot } from '@/types/api';

const POLL_INTERVAL_MS = 2500;
const FINISHED_POLL_INTERVAL_MS = 15_000;

/** The match no longer exists for us: polling it again cannot help. */
function isTerminalError(err: unknown): boolean {
  return isApiError(err) && [403, 404, 410].includes(err.httpStatus);
}

/**
 * Match snapshot from the caller's point of view (contract §5):
 * `GET /matches/{id}` polled every 2.5 s, plus a refetch on any STOMP event.
 *
 * `applySnapshot` puts the snapshot returned by an action straight into the
 * cache, so the board updates without waiting for the next poll.
 */
export function useMatch(matchId: string | undefined) {
  const queryClient = useQueryClient();
  /** Newest move of the snapshot in the cache: the next fetch only asks for what came after. */
  const movesAfter = () =>
    queryClient.getQueryData<GameStateSnapshot>(['match', matchId])?.lastMoveSeq;

  const query = useQuery<GameStateSnapshot>({
    queryKey: ['match', matchId],
    queryFn: async () => {
      const { data } = await apiClient.get<GameStateSnapshot>(`/matches/${matchId}`, {
        params: { movesAfter: movesAfter() },
      });
      return data;
    },
    enabled: !!matchId,
    refetchInterval: (q) => {
      if (isTerminalError(q.state.error)) return false;
      // A finished match only changes by disappearing (server restart).
      return q.state.data?.status === 'FINISHED' ? FINISHED_POLL_INTERVAL_MS : POLL_INTERVAL_MS;
    },
    retry: (failureCount, err) => !isTerminalError(err) && failureCount < 1,
    staleTime: 0,
  });

  // Bots send several events a second. One fetch at a time, and another one after it when
  // something happened meanwhile: restarting the fetch on every event would never finish it.
  const fetching = useRef(false);
  const again = useRef(false);
  const catchUp = useCallback(async () => {
    if (fetching.current) {
      again.current = true;
      return;
    }
    fetching.current = true;
    try {
      do {
        // A poll already on its way left before this event.
        again.current = queryClient.isFetching({ queryKey: ['match', matchId] }) > 0;
        await queryClient.refetchQueries({ queryKey: ['match', matchId] }, { cancelRefetch: false });
      } while (again.current);
    } finally {
      fetching.current = false;
    }
  }, [queryClient, matchId]);
  useStompTopic(matchId ? `/topic/matches/${matchId}` : null, () => void catchUp());

  const applySnapshot = useCallback(
    (snapshot: GameStateSnapshot) => {
      // A poll that left before the action must not overwrite its result.
      void queryClient.cancelQueries({ queryKey: ['match', matchId] });
      queryClient.setQueryData(['match', matchId], snapshot);
    },
    [queryClient, matchId],
  );

  const refresh = useCallback(() => {
    void queryClient.invalidateQueries({ queryKey: ['match', matchId] });
  }, [queryClient, matchId]);

  return { ...query, applySnapshot, refresh };
}
