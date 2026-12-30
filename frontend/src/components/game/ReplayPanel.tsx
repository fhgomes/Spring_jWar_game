import { useEffect, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FastForward, SkipForward } from 'lucide-react';
import { cn } from '@/lib/utils';
import { armyHex } from '@/types/game';
import type { ReplaySpeed, ReplayStep } from '@/hooks/useMatchReplay';
import type { CountrySnapshot, PlayerSnapshot } from '@/types/api';
import { DiceRoll } from './DiceRoll';

const FACE_MS = 140;

/** Dice still in the air: faces that keep changing until the result is shown. */
function RollingDice({ count, variant }: { count: number; variant: 'attack' | 'defense' }) {
  const [tick, setTick] = useState(0);
  useEffect(() => {
    const timer = window.setInterval(() => setTick((n) => n + 1), FACE_MS);
    return () => window.clearInterval(timer);
  }, []);

  return (
    <div className="flex items-center gap-1.5" aria-hidden="true" data-testid={`rolling-${variant}`}>
      {Array.from({ length: count }, (_, i) => (
        <span
          key={i}
          className={cn(
            'grid h-9 w-9 place-items-center rounded-md border text-lg font-bold tabular-nums',
            variant === 'attack'
              ? 'border-red-300 bg-army-red text-white'
              : 'border-table-300 bg-table-100 text-table-950',
          )}
          style={{ transform: `rotate(${((tick + i) % 4) * 12 - 18}deg)` }}
        >
          {((tick * 5 + i * 2 + (variant === 'attack' ? 0 : 3)) % 6) + 1}
        </span>
      ))}
    </div>
  );
}

interface Props {
  step: ReplayStep;
  countries: CountrySnapshot[];
  players: PlayerSnapshot[];
  viewerId: string | undefined;
  speed: ReplaySpeed;
  onSpeed(): void;
  onSkip(): void;
}

/** What another player is doing, in words and dice, with the speed of the show. */
export function ReplayPanel({ step, countries, players, viewerId, speed, onSpeed, onSkip }: Props) {
  const { t } = useTranslation();
  const { move, done, targetOwnerId } = step;
  const actor = players.find((p) => p.userId === move.userId);
  const nameOf = (code: number | undefined) => countries.find((c) => c.code === code)?.name ?? '—';
  const names = {
    name: actor?.displayName ?? '—',
    source: nameOf(move.srcCountryCode),
    target: nameOf(move.tgtCountryCode),
    count: move.qty ?? 0,
  };
  const { attack } = move;
  const againstMe = move.type === 'ATTACK' && !!viewerId && targetOwnerId === viewerId;
  const defender = players.find((p) => p.userId === targetOwnerId)?.displayName ?? '—';

  let result: ReactNode = null;
  if (attack && done) {
    result = attack.conquered
      ? t(againstMe ? 'match.replay.conquered_yours' : 'match.replay.conquered', names)
      : t('match.replay.losses', { atk: attack.srcCountryLoss, def: attack.targetCountryLoss });
  }

  return (
    <div data-testid="replay-panel" data-move-seq={move.seq} data-done={done ? 'true' : 'false'}>
      <p className="flex min-h-[2.5rem] items-center gap-2 text-sm text-army-white" aria-live="polite">
        <span
          className="h-4 w-4 shrink-0 rounded-full border-2 border-white/50"
          style={{ backgroundColor: armyHex(actor?.color) }}
          aria-hidden="true"
        />
        <span className="line-clamp-2">
          {move.type === 'ATTACK'
            ? t(againstMe ? 'match.replay.ATTACK_you' : 'match.replay.ATTACK', { ...names, defender })
            : t(`match.replay.${move.type}`, names)}
        </span>
      </p>
      <div className="replay-layer flex h-9 items-center gap-2">
        {attack && (
          <>
            {done ? (
              <DiceRoll key={`a${move.seq}`} values={attack.attackers} variant="attack" label={t('match.dice_attack')} />
            ) : (
              <RollingDice key={`ra${move.seq}`} count={attack.attackers.length} variant="attack" />
            )}
            <span className="text-lg font-bold text-table-200" aria-hidden="true">
              ×
            </span>
            {done ? (
              <DiceRoll key={`d${move.seq}`} values={attack.defense} variant="defense" label={t('match.dice_defense')} />
            ) : (
              <RollingDice key={`rd${move.seq}`} count={attack.defense.length} variant="defense" />
            )}
          </>
        )}
      </div>
      <div className="mt-1 flex h-11 items-center justify-between gap-2">
        <p
          data-testid="replay-result"
          className={cn(
            'line-clamp-2 min-w-0 text-sm',
            attack?.conquered ? 'font-bold text-army-yellow' : 'text-table-100',
          )}
        >
          {result}
        </p>
        <div className="flex shrink-0 gap-1.5">
          <ControlButton testId="replay-speed" label={t('match.replay.speed', { speed })} onClick={onSpeed}>
            <FastForward className="h-4 w-4" aria-hidden="true" />
            <span className="tabular-nums">{speed}x</span>
          </ControlButton>
          <ControlButton testId="replay-skip" label={t('match.replay.skip_aria')} onClick={onSkip}>
            <SkipForward className="h-4 w-4" aria-hidden="true" />
            {t('match.replay.skip')}
          </ControlButton>
        </div>
      </div>
    </div>
  );
}

function ControlButton({
  testId,
  label,
  onClick,
  children,
}: {
  testId: string;
  label: string;
  onClick(): void;
  children: ReactNode;
}) {
  return (
    <button
      type="button"
      data-testid={testId}
      aria-label={label}
      title={label}
      onClick={onClick}
      className="flex h-11 items-center gap-1.5 rounded-md border border-table-500 bg-table-700 px-3 text-sm font-medium text-army-white hover:bg-table-600 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white"
    >
      {children}
    </button>
  );
}
