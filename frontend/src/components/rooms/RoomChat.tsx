import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowDown, Send } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { cn, formatRelative } from '@/lib/utils';
import { apiClient, errorMessage, isApiError } from '@/lib/api';
import { useToastStore } from '@/stores/useToastStore';
import type { RoomMessageDto } from '@/types/api';

/** Server limit (`SendMessageRequest`). */
const MAX_LENGTH = 280;

interface Props {
  roomId: string;
  currentUserId: string | undefined;
}

/**
 * Room chat: `GET /rooms/{id}/messages` (50 latest, chronological), polled;
 * `useRoom` also invalidates it on the `ROOM_MESSAGE` event.
 */
export function RoomChat({ roomId, currentUserId }: Props) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const toast = useToastStore((s) => s.push);
  const scrollRef = useRef<HTMLDivElement>(null);
  const [text, setText] = useState('');
  const [showJumpToBottom, setShowJumpToBottom] = useState(false);

  const { data: messages = [] } = useQuery<RoomMessageDto[]>({
    queryKey: ['room-messages', roomId],
    queryFn: async () => {
      const { data } = await apiClient.get<RoomMessageDto[]>(`/rooms/${roomId}/messages`);
      return data;
    },
    refetchInterval: 4000,
    staleTime: 1000,
  });

  const sendMutation = useMutation({
    mutationFn: async (body: string) => {
      const { data } = await apiClient.post<RoomMessageDto>(`/rooms/${roomId}/messages`, {
        text: body,
      });
      return data;
    },
    onSuccess: (sent) => {
      queryClient.setQueryData<RoomMessageDto[]>(['room-messages', roomId], (prev = []) =>
        prev.some((m) => m.id === sent.id) ? prev : [...prev, sent],
      );
      setText('');
    },
    onError: (err) => {
      if (!isApiError(err) || err.code !== 'NETWORK_ERROR') {
        toast({ variant: 'error', title: errorMessage(err, t('chat.send_failed')) });
      }
    },
  });

  const lastMessageId = messages.length > 0 ? messages[messages.length - 1].id : null;
  useEffect(() => {
    const el = scrollRef.current;
    if (!el) return;
    const nearBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 120;
    if (nearBottom) {
      el.scrollTop = el.scrollHeight;
      setShowJumpToBottom(false);
    } else {
      setShowJumpToBottom(true);
    }
  }, [lastMessageId]);

  const send = () => {
    const trimmed = text.trim();
    if (!trimmed || sendMutation.isPending) return;
    sendMutation.mutate(trimmed);
  };

  const onKey = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      send();
    }
  };

  return (
    <div className="flex h-full flex-col">
      <header className="border-b border-table-700 px-3 py-2 font-medium text-army-white">
        {t('chat.title')}
      </header>

      <div
        ref={scrollRef}
        onScroll={(e) => {
          const el = e.currentTarget;
          if (el.scrollHeight - el.scrollTop - el.clientHeight < 120) setShowJumpToBottom(false);
        }}
        className="relative flex-1 overflow-y-auto px-3 py-2"
      >
        {messages.length === 0 ? (
          <p className="py-8 text-center text-sm text-table-300">{t('chat.empty')}</p>
        ) : (
          <ul className="space-y-3">
            {messages.map((m) => {
              const isMine = m.senderId === currentUserId;
              return (
                <li key={m.id} className={cn('flex flex-col', isMine ? 'items-end' : 'items-start')}>
                  <p className="text-xs text-table-300">
                    <span className="font-medium text-army-white">{m.senderName}</span> ·{' '}
                    {formatRelative(m.sentAt)}
                  </p>
                  <p
                    className={cn(
                      'mt-0.5 max-w-[85%] whitespace-pre-wrap break-words rounded-md px-3 py-1.5 text-sm text-army-white',
                      isMine ? 'bg-army-red/30' : 'bg-table-700',
                    )}
                  >
                    {m.text}
                  </p>
                </li>
              );
            })}
          </ul>
        )}

        {showJumpToBottom && (
          <button
            type="button"
            onClick={() => {
              const el = scrollRef.current;
              if (el) el.scrollTop = el.scrollHeight;
              setShowJumpToBottom(false);
            }}
            className="sticky bottom-1 left-full flex items-center gap-1.5 rounded-full bg-army-red px-3 py-1.5 text-xs text-army-white shadow-strong hover:bg-red-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white"
          >
            <ArrowDown className="h-3 w-3" /> {t('chat.new_messages')}
          </button>
        )}
      </div>

      <div className="border-t border-table-700 p-2">
        <div className="flex items-end gap-2">
          <textarea
            value={text}
            onChange={(e) => setText(e.target.value.slice(0, MAX_LENGTH))}
            onKeyDown={onKey}
            rows={1}
            placeholder={t('chat.placeholder')}
            aria-label={t('chat.placeholder')}
            className="min-h-[2.75rem] flex-1 resize-none rounded-md border border-table-600 bg-table-800 px-3 py-2.5 text-base text-army-white placeholder:text-table-300 focus:border-army-red focus:outline-none focus-visible:ring-2 focus-visible:ring-army-red"
          />
          <Button
            type="button"
            size="lg"
            className="px-4"
            onClick={send}
            disabled={!text.trim()}
            loading={sendMutation.isPending}
            aria-label={t('chat.send')}
          >
            <Send className="h-4 w-4" />
          </Button>
        </div>
        <p className="mt-1 text-right text-xs text-table-300">
          {t('chat.char_counter', { count: text.length, max: MAX_LENGTH })}
        </p>
      </div>
    </div>
  );
}
