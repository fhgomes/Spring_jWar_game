import { useTranslation } from 'react-i18next';
import { Bot, Layers, MapPin } from 'lucide-react';
import { cn } from '@/lib/utils';
import { armyHex } from '@/types/game';
import type { BotLevel, PlayerSnapshot } from '@/types/api';

interface Props {
  players: PlayerSnapshot[];
  currentTurnUserId: string;
  viewerId: string | undefined;
  /** `row`: horizontally scrollable chips. `column`: compact list. */
  orientation: 'row' | 'column';
}

/** Every player: colour, territories, cards, whose turn it is, who is out. */
export function PlayerStrip({ players, currentTurnUserId, viewerId, orientation }: Props) {
  const { t } = useTranslation();
  const botLabel = (level?: BotLevel) =>
    level ? `${t('room.bot_tag')} · ${t(`room.bot_level.${level}`)}` : t('room.bot_tag');
  const ordered = [...players].sort((a, b) => a.seq - b.seq);

  return (
    <ul
      data-testid="player-strip"
      aria-label={t('match.players')}
      className={cn(
        orientation === 'row'
          ? // `relative`: the chips' sr-only texts must scroll (and be clipped) with the row.
            'relative flex shrink-0 gap-1.5 overflow-x-auto border-b border-table-700 bg-table-900 px-2 py-1.5'
          : 'flex flex-col gap-1 border-b border-table-700 px-2 py-1.5',
      )}
    >
      {ordered.map((p) => {
        const isTurn = p.userId === currentTurnUserId && !p.eliminated;
        const isMe = p.userId === viewerId;
        return (
          <li
            key={p.userId}
            data-testid="player-chip"
            data-turn={isTurn ? 'true' : 'false'}
            data-eliminated={p.eliminated ? 'true' : 'false'}
            aria-current={isTurn ? 'true' : undefined}
            className={cn(
              'flex shrink-0 items-center gap-1.5 rounded-full border px-2 py-1 text-xs',
              isTurn
                ? 'border-army-white bg-table-700 text-army-white'
                : 'border-table-700 bg-table-800 text-table-100',
              p.eliminated && 'opacity-50',
            )}
          >
            <span
              className="h-3.5 w-3.5 shrink-0 rounded-full border border-white/50"
              style={{ backgroundColor: armyHex(p.color) }}
              aria-hidden="true"
            />
            <span className={cn('max-w-[7.5rem] truncate font-medium', p.eliminated && 'line-through')}>
              {p.displayName}
            </span>
            {isMe && <span className="font-semibold text-army-white">({t('common.you').toLowerCase()})</span>}
            {p.bot && (
              <span
                className="flex shrink-0 items-center gap-0.5 text-sky-300"
                title={botLabel(p.botLevel)}
                data-bot-level={p.botLevel}
              >
                <Bot className="h-3.5 w-3.5" aria-label={botLabel(p.botLevel)} />
                {p.botLevel && (
                  <span className="text-[0.65rem] font-semibold uppercase" aria-hidden="true">
                    {t(`room.bot_level.${p.botLevel}`).charAt(0)}
                  </span>
                )}
              </span>
            )}
            {p.eliminated ? (
              <span className="font-medium text-red-300">{t('match.eliminated')}</span>
            ) : (
              <span className="ml-auto flex items-center gap-1.5 pl-1 tabular-nums text-table-100">
                <span
                  className="flex items-center gap-0.5"
                  title={t('match.territories_count', { count: p.territoryCount })}
                >
                  <MapPin className="h-3 w-3" aria-hidden="true" />
                  <span className="sr-only">{t('match.territories')}: </span>
                  {p.territoryCount}
                </span>
                <span
                  className="flex items-center gap-0.5"
                  title={t('match.cards_count', { count: p.cardCount })}
                >
                  <Layers className="h-3 w-3" aria-hidden="true" />
                  <span className="sr-only">{t('match.cards')}: </span>
                  {p.cardCount}
                </span>
              </span>
            )}
          </li>
        );
      })}
    </ul>
  );
}
