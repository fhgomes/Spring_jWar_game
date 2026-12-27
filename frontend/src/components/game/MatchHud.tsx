import { useTranslation } from 'react-i18next';
import { ArrowLeft, ArrowRight, Bot, Layers } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { cn } from '@/lib/utils';
import { armyHex } from '@/types/game';
import { PhaseSteps } from './PhaseSteps';
import type { GameStateSnapshot, PlayerSnapshot } from '@/types/api';

interface Props {
  snapshot: GameStateSnapshot;
  currentPlayer: PlayerSnapshot | undefined;
  /** The viewer plays in this match (not a spectator). */
  isPlayer: boolean;
  isMyTurn: boolean;
  /** Two rows on a portrait phone, one row otherwise. */
  compact: boolean;
  /** Why "end phase" is refused right now, or null when it is allowed. */
  endPhaseBlockedReason: string | null;
  endingPhase: boolean;
  busy: boolean;
  onEndPhase(): void;
  /** The button was tapped while "end phase" is refused: say why. */
  onEndPhaseBlocked(reason: string): void;
  onBack(): void;
  /** Opens the objective/cards drawer. Omit when they are always visible. */
  onOpenDrawer?(): void;
  /** Attention mark on the drawer button (forced exchange). */
  drawerAlert?: boolean;
}

/**
 * Always-visible strip: whose turn, which phase, how many troops are left to
 * place, and the primary button of the turn.
 */
export function MatchHud({
  snapshot,
  currentPlayer,
  isPlayer,
  isMyTurn,
  compact,
  endPhaseBlockedReason,
  endingPhase,
  busy,
  onEndPhase,
  onEndPhaseBlocked,
  onBack,
  onOpenDrawer,
  drawerAlert,
}: Props) {
  const { t } = useTranslation();
  const finished = snapshot.status === 'FINISHED';
  const phase = snapshot.currentPhase;
  const troopsLeft = snapshot.troopsToDeploy ?? 0;
  const cardCount = snapshot.myCards?.length ?? 0;

  // Ending ADD in the first round, or MOVE in any round, passes the turn.
  const passesTurn = phase === 'MOVE' || (phase === 'ADD' && snapshot.round <= 1);
  const showsTroops = isMyTurn && phase === 'ADD' && snapshot.troopsToDeploy != null;
  // The button says where it leads, not just that something ends.
  const endLabel = passesTurn
    ? t('match.end_turn')
    : t(phase === 'ADD' ? 'match.go_attack' : 'match.go_move');

  // The phase pill already says the match is over; this one says who won.
  const turnText = finished
    ? snapshot.winnerDisplayName
      ? t('match.end_game_title', { name: snapshot.winnerDisplayName })
      : t('match.match_ended')
    : isMyTurn
      ? t('match.your_turn')
      : t('match.turn_of', { name: currentPlayer?.displayName ?? '…' });

  const phaseBlock = (
    <div
      className={cn(
        'flex min-w-0 items-center gap-2 text-sm',
        compact && 'order-last basis-full pl-1',
      )}
    >
      {finished ? (
        <span
          data-testid="hud-phase"
          data-phase={phase}
          className="shrink-0 rounded-md bg-table-700 px-2 py-0.5 font-semibold text-army-white"
        >
          {t('match.match_ended')}
        </span>
      ) : (
        <PhaseSteps phase={phase} round={snapshot.round} />
      )}
      {/* On a phone the armies to place need this room; the banner of the turn tells the round. */}
      {!(compact && showsTroops) && (
        <span className="shrink-0 text-xs text-table-200" data-testid="hud-round">
          {t('match.round', { count: snapshot.round })}
        </span>
      )}
      {showsTroops && (
        <span
          className={cn(
            'shrink-0 rounded-md px-2 py-0.5 font-semibold',
            troopsLeft > 0
              ? 'bg-army-yellow text-table-950'
              : 'bg-table-700 text-table-100',
          )}
        >
          <span data-testid="hud-troops" className="tabular-nums">
            {troopsLeft}
          </span>{' '}
          {t('match.troops_left', { count: troopsLeft })}
        </span>
      )}
    </div>
  );

  return (
    <header
      data-testid="hud"
      className="z-20 flex shrink-0 flex-wrap items-center gap-x-2 gap-y-1 border-b border-table-700 bg-table-950 px-3 py-1.5"
    >
      <button
        type="button"
        data-testid="match-back"
        onClick={onBack}
        aria-label={t('match.back_to_lobby')}
        title={t('match.back_to_lobby')}
        className="grid h-10 w-9 shrink-0 place-items-center rounded-md text-table-100 hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white"
      >
        <ArrowLeft className="h-5 w-5" aria-hidden="true" />
      </button>

      <div
        data-testid="hud-turn"
        data-my-turn={isMyTurn ? 'true' : 'false'}
        aria-live="polite"
        className={cn(
          'flex h-10 min-w-0 items-center gap-2 rounded-md px-2.5 text-sm',
          compact && 'flex-1',
          isMyTurn
            ? 'bg-army-yellow font-bold uppercase tracking-wide text-table-950 shadow-[0_0_0_2px_rgba(253,224,71,0.45)]'
            : 'bg-table-800 text-army-white',
        )}
      >
        {currentPlayer && !finished && (
          <span
            className="h-4 w-4 shrink-0 rounded-full border-2 border-black/60"
            style={{ backgroundColor: armyHex(currentPlayer.color) }}
            aria-hidden="true"
          />
        )}
        <span className="truncate">{turnText}</span>
        {currentPlayer?.bot && !finished && (
          <Bot className="h-4 w-4 shrink-0 text-sky-300" aria-hidden="true" />
        )}
      </div>

      {phaseBlock}

      <div className={cn('flex shrink-0 items-center gap-1.5', !compact && 'ml-auto')}>
        {onOpenDrawer && isPlayer && (
          <button
            type="button"
            data-testid="open-drawer"
            onClick={onOpenDrawer}
            aria-label={t('match.drawer_title')}
            title={t('match.drawer_title')}
            className={cn(
              'relative flex h-10 shrink-0 items-center gap-1 rounded-md border px-2.5 text-sm font-medium text-army-white hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white',
              drawerAlert ? 'border-army-yellow bg-army-yellow/20' : 'border-table-600 bg-table-800',
            )}
          >
            <Layers className="h-4 w-4" aria-hidden="true" />
            <span className="tabular-nums">{cardCount}</span>
          </button>
        )}
        {isMyTurn && (
          <Button
            data-testid="end-phase"
            onClick={() =>
              endPhaseBlockedReason ? onEndPhaseBlocked(endPhaseBlockedReason) : onEndPhase()
            }
            disabled={busy}
            aria-disabled={busy || !!endPhaseBlockedReason || undefined}
            loading={endingPhase}
            title={endPhaseBlockedReason ?? undefined}
            className={cn('shrink-0 px-3', endPhaseBlockedReason && 'opacity-50')}
            rightIcon={<ArrowRight className="h-4 w-4" aria-hidden="true" />}
          >
            {endLabel}
          </Button>
        )}
      </div>
    </header>
  );
}
