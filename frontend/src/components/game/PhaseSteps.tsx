import { useTranslation } from 'react-i18next';
import { ChevronRight } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { GamePhase } from '@/types/api';

const STEPS: GamePhase[] = ['ADD', 'ATTACK', 'MOVE'];

/** The three steps of a turn with the current one lit, so it is clear what comes next. */
export function PhaseSteps({ phase, round }: { phase: GamePhase; round: number }) {
  const { t } = useTranslation();
  const current = STEPS.indexOf(phase);

  return (
    <ol data-testid="hud-phase" data-phase={phase} className="flex shrink-0 items-center text-xs">
      {STEPS.map((step, index) => {
        // Armies are only placed in the first round: there is no attack and no move.
        const skipped = round <= 1 && step !== 'ADD';
        return (
          <li key={step} className="flex items-center" aria-current={step === phase ? 'step' : undefined}>
            {index > 0 && <ChevronRight className="h-3 w-3 shrink-0 text-table-400" aria-hidden="true" />}
            <span
              className={cn(
                'rounded-md px-1.5 py-0.5',
                step === phase
                  ? 'bg-army-white text-sm font-bold text-table-950'
                  : index < current
                    ? 'text-table-400'
                    : 'text-table-200',
                skipped && 'line-through opacity-50',
              )}
            >
              {t(`phases_short.${step}`)}
            </span>
          </li>
        );
      })}
    </ol>
  );
}
