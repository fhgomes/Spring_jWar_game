import { useTranslation } from 'react-i18next';
import { cn } from '@/lib/utils';
import type { BotLevel } from '@/types/api';

const BOT_LEVELS: BotLevel[] = ['EASY', 'MEDIUM', 'HARD'];

interface Props {
  value: BotLevel;
  onChange(level: BotLevel): void;
  disabled?: boolean;
}

/** The level the next bot will play at, with one line on how that level plays. */
export function BotLevelPicker({ value, onChange, disabled }: Props) {
  const { t } = useTranslation();

  return (
    <div className="min-w-0">
      <p id="bot-level-label" className="mb-1.5 text-xs font-medium uppercase tracking-wide text-table-200">
        {t('room.bot_level_label')}
      </p>
      <div
        role="radiogroup"
        aria-labelledby="bot-level-label"
        className="grid grid-cols-3 overflow-hidden rounded-md border border-table-600"
      >
        {BOT_LEVELS.map((level) => {
          const selected = level === value;
          return (
            <button
              key={level}
              type="button"
              role="radio"
              aria-checked={selected}
              data-testid={`bot-level-${level}`}
              disabled={disabled}
              onClick={() => onChange(level)}
              className={cn(
                'min-h-11 px-2 text-sm font-medium transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-army-red disabled:opacity-50',
                selected
                  ? 'bg-sky-500/25 text-army-white'
                  : 'bg-table-800 text-table-200 hover:bg-table-700 hover:text-army-white',
              )}
            >
              {t(`room.bot_level.${level}`)}
            </button>
          );
        })}
      </div>
      <p className="mt-1.5 text-xs leading-snug text-table-200" data-testid="bot-level-hint">
        {t(`room.bot_level_hint.${value}`)}
      </p>
    </div>
  );
}
