import { Client } from '@stomp/stompjs';
import { wsUrl } from '@/lib/env';
import { useAuthStore } from '@/stores/useAuthStore';

/**
 * Builds a STOMP client for `${BASE}ws`. The session token is read from the
 * auth store on every (re)connect, so an expired token is never replayed and
 * guest and Firebase sessions share the same path.
 */
export function createStompClient(): Client {
  const client = new Client({
    brokerURL: wsUrl(),
    reconnectDelay: 5000,
    heartbeatIncoming: 10_000,
    heartbeatOutgoing: 10_000,
    beforeConnect: async () => {
      const token = await useAuthStore.getState().getIdToken();
      client.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
    },
  });
  return client;
}
