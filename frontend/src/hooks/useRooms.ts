import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { useStompTopic } from '@/hooks/useStompTopic';
import type { MatchSummary, RoomSummary } from '@/types/api';

/**
 * Polls /api/rooms?status=open and subscribes to /topic/lobby for invalidation.
 */
export function useRooms() {
  const queryClient = useQueryClient();

  const query = useQuery<RoomSummary[]>({
    queryKey: ['rooms', 'open'],
    queryFn: async () => {
      const { data } = await apiClient.get<RoomSummary[]>('/rooms', {
        params: { status: 'open' },
      });
      return data;
    },
    refetchInterval: 5000,
    staleTime: 2000,
  });

  useStompTopic('/topic/lobby', () => {
    void queryClient.invalidateQueries({ queryKey: ['rooms', 'open'] });
  });

  return query;
}

/** `GET /api/me/matches` — the caller's matches, for "Continuar partida". */
export function useMyMatches() {
  return useQuery<MatchSummary[]>({
    queryKey: ['me', 'matches'],
    queryFn: async () => {
      const { data } = await apiClient.get<MatchSummary[]>('/me/matches');
      return data;
    },
    refetchInterval: 10_000,
    staleTime: 2000,
  });
}
