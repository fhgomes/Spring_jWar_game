import { useTranslation } from 'react-i18next';
import { Minus, Plus } from 'lucide-react';
import { clamp } from '@/lib/utils';

interface Props {
  value: number;
  min: number;
  max: number;
  onChange(value: number): void;
  disabled?: boolean;
  /** What is being counted, for screen readers. */
  label: string;
}

const BUTTON =
  'grid h-11 w-11 shrink-0 place-items-center rounded-md border border-table-600 bg-table-800 text-army-white hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white disabled:opacity-40';

/** −/+ quantity control with thumb-sized buttons. */
export function Stepper({ value, min, max, onChange, disabled, label }: Props) {
  const { t } = useTranslation();
  const set = (next: number) => onChange(clamp(next, min, max));

  return (
    <div className="flex items-center gap-1" role="group" aria-label={label}>
      <button
        type="button"
        data-testid="qty-minus"
        className={BUTTON}
        aria-label={t('match.qty_less')}
        disabled={disabled || value <= min}
        onClick={() => set(value - 1)}
      >
        <Minus className="h-5 w-5" aria-hidden="true" />
      </button>
      <output
        data-testid="qty-value"
        aria-live="polite"
        className="w-10 text-center text-xl font-bold tabular-nums text-army-white"
      >
        {value}
      </output>
      <button
        type="button"
        data-testid="qty-plus"
        className={BUTTON}
        aria-label={t('match.qty_more')}
        disabled={disabled || value >= max}
        onClick={() => set(value + 1)}
      >
        <Plus className="h-5 w-5" aria-hidden="true" />
      </button>
      <button
        type="button"
        data-testid="qty-max"
        className="h-11 shrink-0 rounded-md border border-table-600 bg-table-800 px-3 text-sm font-medium text-army-white hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white disabled:opacity-40"
        disabled={disabled || value >= max}
        onClick={() => set(max)}
      >
        {t('match.qty_all')}
      </button>
    </div>
  );
}
