import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ArrowRight, Swords, X } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { clamp } from '@/lib/utils';
import { armyHex } from '@/types/game';
import { DiceRoll } from './DiceRoll';
import { Stepper } from './Stepper';
import type { ArmyColor, AttackResultDto, CountrySnapshot } from '@/types/api';

function CloseButton({ onClick, testId, label }: { onClick(): void; testId: string; label: string }) {
  return (
    <button
      type="button"
      data-testid={testId}
      onClick={onClick}
      aria-label={label}
      title={label}
      className="grid h-11 w-11 shrink-0 place-items-center rounded-md text-table-200 hover:bg-table-700 hover:text-army-white focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white"
    >
      <X className="h-5 w-5" aria-hidden="true" />
    </button>
  );
}

function CountryTag({
  country,
  color,
}: {
  country: CountrySnapshot;
  color: ArmyColor | null | undefined;
}) {
  return (
    <span className="inline-flex min-w-0 items-center gap-1.5">
      <span
        className="grid h-6 min-w-[1.5rem] shrink-0 place-items-center rounded-full border border-black/50 px-1 text-xs font-bold tabular-nums text-white"
        style={{ backgroundColor: armyHex(color) }}
      >
        {country.troops}
      </span>
      <span className="truncate font-semibold text-army-white">{country.name}</span>
    </span>
  );
}

// ---------------------------------------------------------------- ADD

interface DeployPanelProps {
  country: CountrySnapshot;
  color: ArmyColor | null | undefined;
  /** Troops still to place. */
  available: number;
  pending: boolean;
  onConfirm(qty: number): void;
  onCancel(): void;
}

/** ADD phase: how many troops to place on the selected territory (default 1). */
export function DeployPanel({ country, color, available, pending, onConfirm, onCancel }: DeployPanelProps) {
  const { t } = useTranslation();
  const [qty, setQty] = useState(1);

  // A new territory starts again at 1; fewer troops left pull the value down.
  useEffect(() => setQty(1), [country.key]);
  const value = clamp(qty, 1, Math.max(1, available));

  return (
    <div data-testid="deploy-panel" className="space-y-2">
      <div className="flex items-center justify-between gap-2">
        <p className="flex min-w-0 items-center gap-2 text-sm text-table-100">
          <span className="shrink-0">{t('match.deploy_on')}</span>
          <CountryTag country={country} color={color} />
        </p>
        <CloseButton onClick={onCancel} testId="deploy-close" label={t('common.cancel')} />
      </div>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Stepper
          value={value}
          min={1}
          max={Math.max(1, available)}
          onChange={setQty}
          disabled={pending}
          label={t('match.deploy_qty_label')}
        />
        <Button
          data-testid="deploy-go"
          size="lg"
          className="min-w-[8rem] flex-1"
          onClick={() => onConfirm(value)}
          loading={pending}
          disabled={available < 1}
        >
          {t('match.deploy_confirm', { count: value })}
        </Button>
      </div>
    </div>
  );
}

// ---------------------------------------------------------------- ATTACK

interface AttackPanelProps {
  source: CountrySnapshot;
  target: CountrySnapshot;
  sourceColor: ArmyColor | null | undefined;
  targetColor: ArmyColor | null | undefined;
  /** Result of the last roll against this target, if any. */
  result: AttackResultDto | null;
  /** Changes on every roll, to replay the dice animation. */
  rollId: number;
  /** The server would accept another attack from source to target. */
  canAttack: boolean;
  /** Name of the player wiped out by the last roll, if any. */
  destroyedPlayerName: string | null;
  pending: boolean;
  onAttack(): void;
  onClose(): void;
}

/**
 * ATTACK phase: one button. The server always rolls the maximum number of
 * dice (contract §5), so there is nothing to choose — the panel shows the
 * dice it rolled, the losses, and lets the player attack again.
 */
export function AttackPanel({
  source,
  target,
  sourceColor,
  targetColor,
  result,
  rollId,
  canAttack,
  destroyedPlayerName,
  pending,
  onAttack,
  onClose,
}: AttackPanelProps) {
  const { t } = useTranslation();

  return (
    <div data-testid="attack-panel" className="space-y-2">
      <div className="flex items-center justify-between gap-2">
        <p className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1 text-sm">
          <CountryTag country={source} color={sourceColor} />
          <Swords className="h-4 w-4 shrink-0 text-red-300" aria-label={t('match.attacks')} />
          <CountryTag country={target} color={targetColor} />
        </p>
        <CloseButton onClick={onClose} testId="attack-close" label={t('common.close')} />
      </div>

      {result && (
        <div data-testid="attack-result" data-conquered={result.conquered ? 'true' : 'false'} aria-live="polite">
          <div key={rollId} className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
            <DiceRoll values={result.attackers} variant="attack" label={t('match.dice_attack')} />
            <span className="text-lg font-bold text-table-200" aria-hidden="true">
              ×
            </span>
            <DiceRoll values={result.defense} variant="defense" label={t('match.dice_defense')} />
          </div>
          <p className="mt-1.5 text-sm text-table-100">
            {t('match.attack_losses', {
              atk: result.srcCountryLoss,
              def: result.targetCountryLoss,
            })}
          </p>
          {result.conquered && (
            <p className="mt-0.5 text-base font-bold text-army-yellow" data-testid="attack-conquered">
              {t('match.conquered', { country: target.name })}
              {destroyedPlayerName ? ` ${t('match.player_destroyed', { name: destroyedPlayerName })}` : ''}
            </p>
          )}
        </div>
      )}

      {canAttack ? (
        <Button data-testid="attack-go" size="lg" fullWidth onClick={onAttack} loading={pending}>
          {result ? t('match.attack_again') : t('match.attack')}
        </Button>
      ) : (
        !result?.conquered && (
          <p className="text-sm text-table-200" data-testid="attack-over">
            {t('match.attack_not_possible')}
          </p>
        )
      )}
    </div>
  );
}

// ---------------------------------------------------------------- MOVE

interface MovePanelProps {
  source: CountrySnapshot;
  target: CountrySnapshot;
  color: ArmyColor | null | undefined;
  pending: boolean;
  onConfirm(qty: number): void;
  onCancel(): void;
}

/** MOVE phase: how many troops go from source to target (1 .. troops − 1). */
export function MovePanel({ source, target, color, pending, onConfirm, onCancel }: MovePanelProps) {
  const { t } = useTranslation();
  const max = Math.max(1, source.troops - 1);
  const [qty, setQty] = useState(1);

  useEffect(() => setQty(1), [source.key, target.key]);
  const value = clamp(qty, 1, max);

  return (
    <div data-testid="move-panel" className="space-y-2">
      <div className="flex items-center justify-between gap-2">
        <p className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1 text-sm">
          <CountryTag country={source} color={color} />
          <ArrowRight className="h-4 w-4 shrink-0 text-green-300" aria-label={t('match.moves_to')} />
          <CountryTag country={target} color={color} />
        </p>
        <CloseButton onClick={onCancel} testId="move-close" label={t('common.cancel')} />
      </div>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Stepper
          value={value}
          min={1}
          max={max}
          onChange={setQty}
          disabled={pending}
          label={t('match.move_qty_label')}
        />
        <Button
          data-testid="move-go"
          size="lg"
          className="min-w-[8rem] flex-1"
          onClick={() => onConfirm(value)}
          loading={pending}
          disabled={source.troops < 2}
        >
          {t('match.move_confirm', { count: value })}
        </Button>
      </div>
    </div>
  );
}
