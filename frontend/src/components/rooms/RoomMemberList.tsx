import { useTranslation } from 'react-i18next';
import { Bot, Crown, User, X } from 'lucide-react';
import { cn } from '@/lib/utils';
import { armyHex } from '@/types/game';
import type { RoomMemberDto } from '@/types/api';

interface Props {
  members: RoomMemberDto[];
  currentUserId: string | undefined;
  hostUserId: string;
  /** Host only: called with the bot's userId. Omit to hide the remove buttons. */
  onRemoveBot?(userId: string): void;
  removingBotId?: string | null;
}

export function RoomMemberList({
  members,
  currentUserId,
  hostUserId,
  onRemoveBot,
  removingBotId,
}: Props) {
  const { t } = useTranslation();

  return (
    <ul
      className="divide-y divide-table-700 rounded-md border border-table-700 bg-table-800"
      data-testid="room-members"
    >
      {members.map((m) => {
        const isMe = m.userId === currentUserId;
        const isHost = m.userId === hostUserId || m.isHost;

        return (
          <li
            key={m.userId}
            data-testid="room-member"
            data-bot={m.bot ? 'true' : 'false'}
            data-bot-level={m.botLevel}
            className={cn('flex items-center gap-3 p-3', isMe && 'bg-table-700/40')}
          >
            <span
              className="grid h-9 w-9 shrink-0 place-items-center rounded-full border-2 border-table-900 text-white"
              style={{ backgroundColor: armyHex(m.color) }}
              title={m.color ? t(`colors.${m.color}`) : t('room.no_color')}
            >
              {m.bot ? (
                <Bot className="h-4 w-4" aria-hidden="true" />
              ) : (
                <User className="h-4 w-4" aria-hidden="true" />
              )}
            </span>

            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-medium text-army-white">{m.displayName}</p>
              <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs">
                <span className="text-table-200">
                  {m.color ? t(`colors.${m.color}`) : t('room.no_color')}
                </span>
                {m.bot && (
                  <span className="inline-flex items-center rounded-full bg-sky-500/20 px-2 py-0.5 font-medium text-sky-200">
                    {t('room.bot_tag')}
                    {m.botLevel && ` · ${t(`room.bot_level.${m.botLevel}`)}`}
                  </span>
                )}
                {isHost && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-army-yellow/20 px-2 py-0.5 text-yellow-200">
                    <Crown className="h-3 w-3" aria-hidden="true" />
                    {t('common.host')}
                  </span>
                )}
                {isMe && (
                  <span className="inline-flex items-center rounded-full bg-army-red/30 px-2 py-0.5 text-red-100">
                    {t('common.you')}
                  </span>
                )}
              </div>
            </div>

            {m.bot && onRemoveBot && (
              <button
                type="button"
                data-testid="remove-bot"
                onClick={() => onRemoveBot(m.userId)}
                disabled={removingBotId === m.userId}
                aria-label={t('room.remove_bot_aria', { name: m.displayName })}
                title={t('room.remove_bot')}
                className="grid h-10 w-10 shrink-0 place-items-center rounded-md text-table-200 transition-colors hover:bg-table-700 hover:text-army-white focus:outline-none focus-visible:ring-2 focus-visible:ring-army-red disabled:opacity-40"
              >
                <X className="h-5 w-5" aria-hidden="true" />
              </button>
            )}
          </li>
        );
      })}
    </ul>
  );
}
