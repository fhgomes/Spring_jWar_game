import { useEffect, useRef } from 'react';
import { createStompClient } from '@/lib/stomp';
import type { GameEvent } from '@/types/api';

/**
 * Subscribes to one STOMP topic for the lifetime of the component.
 *
 * The WebSocket is an optimisation only (contract §5): every screen that uses
 * this also polls, so connection failures are deliberately silent.
 */
export function useStompTopic(topic: string | null, onEvent: (event: GameEvent) => void): void {
  const handlerRef = useRef(onEvent);
  handlerRef.current = onEvent;

  useEffect(() => {
    if (!topic) return;

    const client = createStompClient();
    client.onConnect = () => {
      client.subscribe(topic, (msg) => {
        let event: GameEvent;
        try {
          event = JSON.parse(msg.body) as GameEvent;
        } catch {
          event = { type: 'UNKNOWN', payload: null, timestamp: new Date().toISOString() };
        }
        handlerRef.current(event);
      });
    };
    client.activate();

    return () => {
      void client.deactivate();
    };
  }, [topic]);
}
