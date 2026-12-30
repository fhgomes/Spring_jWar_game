import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { useAuthStore } from '@/stores/useAuthStore';
import type { UserResponse } from '@/types/api';

/**
 * Fetches the backend profile via GET /api/me once the session is signed in
 * and mirrors it into `useAuthStore.currentUser`. In guest mode the store
 * already holds the profile (from sign-in or session restore), which seeds
 * the query.
 */
export function useCurrentUser() {
  const status = useAuthStore((s) => s.status);
  const storedUser = useAuthStore((s) => s.currentUser);
  const setCurrentUser = useAuthStore((s) => s.setCurrentUser);

  const query = useQuery<UserResponse>({
    queryKey: ['me'],
    queryFn: async () => {
      const { data } = await apiClient.get<UserResponse>('/me');
      return data;
    },
    enabled: status === 'signed-in',
    initialData: storedUser ?? undefined,
    staleTime: 60_000,
    retry: 1,
  });

  useEffect(() => {
    if (query.data && query.data !== storedUser) {
      setCurrentUser(query.data);
    }
  }, [query.data, storedUser, setCurrentUser]);

  return query;
}
