import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ArrowRight, Swords, X } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { clamp, cn } from '@/lib/utils';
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
        className="grid h-6 min-w-[1.5rem] shrink-0 place-items-center rounded-full border border-white/50 px-1 text-xs font-bold tabular-nums text-white"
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
  /** Chosen amount; another tap on the territory also adds to it. */
  qty: number;
  onQty(qty: number): void;
  /** One row, for the panel over the board: the territory it is next to says the rest. */
  compact?: boolean;
  pending: boolean;
  onConfirm(qty: number): void;
  onCancel(): void;
}

/** ADD phase: how many troops to place on the selected territory (starts at 1). */
export function DeployPanel({ country, color, available, qty, onQty, compact, pending, onConfirm, onCancel }: DeployPanelProps) {
  const { t } = useTranslation();
  // Fewer troops left pull the value down.
  const value = clamp(qty, 1, Math.max(1, available));

  const close = <CloseButton onClick={onCancel} testId="deploy-close" label={t('common.cancel')} />;

  return (
    <div
      data-testid="deploy-panel"
      role="group"
      aria-label={`${t('match.deploy_on')} ${country.name}`}
      className={compact ? 'flex items-center gap-1' : 'space-y-2'}
    >
      {!compact && (
        <div className="flex items-center justify-between gap-2">
          <p className="flex min-w-0 items-center gap-2 text-sm text-table-100">
            <span className="shrink-0">{t('match.deploy_on')}</span>
            <CountryTag country={country} color={color} />
          </p>
          {close}
        </div>
      )}
      <div className={cn('flex items-center justify-between gap-2', !compact && 'flex-wrap')}>
        <Stepper
          value={value}
          min={1}
          max={Math.max(1, available)}
          onChange={onQty}
          disabled={pending}
          label={t('match.deploy_qty_label')}
        />
        <Button
          data-testid="deploy-go"
          size={compact ? 'md' : 'lg'}
          className={compact ? 'h-11 whitespace-nowrap' : 'min-w-[8rem] flex-1'}
          onClick={() => onConfirm(value)}
          loading={pending}
          disabled={available < 1}
        >
          {t('match.deploy_confirm', { count: value })}
        </Button>
      </div>
      {compact && close}
    </div>
  );
}

// ---------------------------------------------------------------- ATTACK

/** The dice of the last roll, the losses and, when it is the case, the conquest. */
function AttackResult({
  result,
  rollId,
  targetName,
  destroyedPlayerName,
}: {
  result: AttackResultDto;
  rollId: number;
  targetName: string;
  destroyedPlayerName: string | null;
}) {
  const { t } = useTranslation();
  return (
    <div data-testid="attack-result" data-conquered={result.conquered ? 'true' : 'false'} aria-live="polite">
      <div key={rollId} className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
        <DiceRoll values={result.attackers} variant="attack" label={t('match.dice_attack')} />
        <span className="text-lg font-bold text-table-200" aria-hidden="true">
          ×
        </span>
        <DiceRoll values={result.defense} variant="defense" label={t('match.dice_defense')} />
      </div>
      <p className="mt-1.5 text-sm text-table-100">
        {t('match.attack_losses', { atk: result.srcCountryLoss, def: result.targetCountryLoss })}
      </p>
      {result.conquered && (
        <p className="mt-0.5 text-base font-bold text-army-yellow" data-testid="attack-conquered">
          {t('match.conquered', { country: targetName })}
          {destroyedPlayerName ? ` ${t('match.player_destroyed', { name: destroyedPlayerName })}` : ''}
        </p>
      )}
    </div>
  );
}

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
        <AttackResult
          result={result}
          rollId={rollId}
          targetName={target.name}
          destroyedPlayerName={destroyedPlayerName}
        />
      )}

      {canAttack ? (
        <Button data-testid="attack-go" size="lg" fullWidth onClick={onAttack} loading={pending}>
          {result ? t('match.attack_again') : t('match.attack')}
        </Button>
      ) : (
        <p className="text-sm text-table-200" data-testid="attack-over">
          {result?.conquered ? t('match.conquered_single_die') : t('match.attack_not_possible')}
        </p>
      )}
    </div>
  );
}

// ---------------------------------------------------------------- CONQUEST

interface OccupyPanelProps {
  source: CountrySnapshot;
  /** The territory just conquered, with one army already in it. */
  target: CountrySnapshot;
  color: ArmyColor | null | undefined;
  /** Armies that may follow the first one. */
  maxExtra: number;
  /** Last roll; missing when the page was reloaded before the choice. */
  result: AttackResultDto | null;
  rollId: number;
  destroyedPlayerName: string | null;
  pending: boolean;
  onChoose(extra: number): void;
}

/**
 * Right after a conquest: how many armies stay in the territory, one button for each
 * possible total (at most three). There is no way out without choosing.
 */
export function OccupyPanel({
  source,
  target,
  color,
  maxExtra,
  result,
  rollId,
  destroyedPlayerName,
  pending,
  onChoose,
}: OccupyPanelProps) {
  const { t } = useTranslation();
  const choices = Array.from({ length: maxExtra + 1 }, (_, extra) => extra);

  return (
    <div data-testid="occupy-panel" className="space-y-2">
      <p className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1 text-sm">
        <CountryTag country={source} color={color} />
        <ArrowRight className="h-4 w-4 shrink-0 text-green-300" aria-label={t('match.moves_to')} />
        <CountryTag country={target} color={color} />
      </p>
      {result ? (
        <AttackResult
          result={result}
          rollId={rollId}
          targetName={target.name}
          destroyedPlayerName={destroyedPlayerName}
        />
      ) : (
        <p className="text-base font-bold text-army-yellow">{t('match.conquered', { country: target.name })}</p>
      )}
      <p className="text-sm font-semibold text-army-white">
        {t('match.occupy_question', { country: target.name })}
      </p>
      <div className="flex gap-2">
        {choices.map((extra) => (
          <button
            key={extra}
            type="button"
            data-testid={`occupy-${extra}`}
            disabled={pending}
            onClick={() => onChoose(extra)}
            className="flex min-h-[3.5rem] min-w-0 flex-1 flex-col items-center justify-center rounded-md border border-table-500 bg-table-700 px-1 py-1 text-army-white hover:bg-table-600 active:bg-table-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white disabled:opacity-50"
          >
            <span className="text-xl font-bold tabular-nums leading-6">{target.troops + extra}</span>
            <span className="text-xs text-table-100">
              {extra === 0 ? t('match.occupy_none') : t('match.occupy_extra', { count: extra })}
            </span>
          </button>
        ))}
      </div>
      <p className="text-xs text-table-200">
        {t('match.occupy_source_keeps', {
          country: source.name,
          list: choices.map((extra) => source.troops - extra).join(', '),
        })}
      </p>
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
