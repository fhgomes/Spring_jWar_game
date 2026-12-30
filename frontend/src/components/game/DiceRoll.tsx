import { cn } from '@/lib/utils';

interface DiceRollProps {
  values: number[];
  variant: 'attack' | 'defense';
  label: string;
}

/** The dice of one side of an attack, as rolled by the server. */
export function DiceRoll({ values, variant, label }: DiceRollProps) {
  return (
    <div
      className="flex items-center gap-1.5"
      role="img"
      aria-label={`${label}: ${values.join(', ')}`}
      data-testid={`dice-${variant}`}
      data-values={values.join(',')}
    >
      {values.map((v, i) => (
        <span
          // Dice have no identity beyond their position in the roll.
          key={i}
          className={cn(
            'grid h-9 w-9 animate-dice-roll place-items-center rounded-md border text-lg font-bold tabular-nums shadow-soft',
            variant === 'attack'
              ? 'border-red-300 bg-army-red text-white'
              : 'border-table-300 bg-table-100 text-table-950',
          )}
          style={{ animationDelay: `${i * 60}ms` }}
          aria-hidden="true"
        >
          {v}
        </span>
      ))}
    </div>
  );
}
