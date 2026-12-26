import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { apiClient, isApiError } from '@/lib/api';
import { useStompTopic } from '@/hooks/useStompTopic';
import type { RoomDetail } from '@/types/api';

/**
 * Polls /api/rooms/{id} and listens on /topic/rooms/{id}. Any room event
 * refreshes the room (and the chat); `MATCH_STARTED` takes every member to
 * the match.
 */
export function useRoom(roomId: string | undefined) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();

  const query = useQuery<RoomDetail>({
    queryKey: ['room', roomId],
    queryFn: async () => {
      const { data } = await apiClient.get<RoomDetail>(`/rooms/${roomId}`);
      return data;
    },
    enabled: !!roomId,
    // Stop polling a room that is gone or closed to us.
    refetchInterval: (q) => (isApiError(q.state.error) && q.state.error.httpStatus >= 400 ? false : 3000),
    staleTime: 1000,
  });

  useStompTopic(roomId ? `/topic/rooms/${roomId}` : null, (event) => {
    if (event.type === 'MATCH_STARTED') {
      const matchId = (event.payload as { matchId?: string } | null)?.matchId ?? event.matchId;
      if (matchId) {
        navigate(`/matches/${matchId}`);
        return;
      }
    }
    if (event.type === 'ROOM_MESSAGE') {
      void queryClient.invalidateQueries({ queryKey: ['room-messages', roomId] });
      return;
    }
    void queryClient.invalidateQueries({ queryKey: ['room', roomId] });
  });

  return query;
}
