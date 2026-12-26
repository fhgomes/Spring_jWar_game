import { useCallback } from 'react';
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

  const query = useQuery<GameStateSnapshot>({
    queryKey: ['match', matchId],
    queryFn: async () => {
      const { data } = await apiClient.get<GameStateSnapshot>(`/matches/${matchId}`);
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

  useStompTopic(matchId ? `/topic/matches/${matchId}` : null, () => {
    void queryClient.invalidateQueries({ queryKey: ['match', matchId] });
  });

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
