import { useTranslation } from 'react-i18next';
import { ArrowLeft, Bot, Menu } from 'lucide-react';
import { cn } from '@/lib/utils';
import { armyHex, armyTextHex } from '@/types/game';
import { EndPhaseButton } from './EndPhaseButton';
import { ObjectiveCardIcon } from './ObjectiveCardIcon';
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
  /** The button of the turn is somewhere else on the screen (desktop: under the board). */
  hideEndPhase?: boolean;
  onBack(): void;
  /** Opens or closes the objective and the cards. */
  onToggleDrawer(): void;
  drawerOpen: boolean;
  /** Opens or closes the history. Omit when it is always visible. */
  onToggleLog?(): void;
  logOpen?: boolean;
  /** Attention mark on the drawer button (forced exchange). */
  drawerAlert?: boolean;
}

const ICON_BUTTON =
  'relative grid h-10 w-10 shrink-0 place-items-center rounded-md border text-army-white hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white';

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
  hideEndPhase,
  onBack,
  onToggleDrawer,
  drawerOpen,
  onToggleLog,
  logOpen,
  drawerAlert,
}: Props) {
  const { t } = useTranslation();
  const finished = snapshot.status === 'FINISHED';
  const phase = snapshot.currentPhase;
  const troopsLeft = snapshot.troopsToDeploy ?? 0;
  const cardCount = snapshot.myCards?.length ?? 0;

  const showsTroops = isMyTurn && phase === 'ADD' && snapshot.troopsToDeploy != null;
  // The viewer's turn is told in the colour of their own army, never in the one of somebody else.
  const mineStyle = { backgroundColor: armyHex(currentPlayer?.color), color: armyTextHex(currentPlayer?.color) };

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
            'shrink-0 rounded-md border px-2 py-0.5 font-semibold',
            troopsLeft > 0 ? 'border-army-white' : 'border-transparent bg-table-700 text-table-100',
          )}
          style={troopsLeft > 0 ? mineStyle : undefined}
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
            ? 'border-2 border-army-white font-bold uppercase tracking-wide'
            : 'bg-table-800 text-army-white',
        )}
        style={isMyTurn ? mineStyle : undefined}
      >
        {currentPlayer && !finished && !isMyTurn && (
          <span
            className="h-4 w-4 shrink-0 rounded-full border-2 border-white/50"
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
        {isPlayer && (
          <button
            type="button"
            data-testid="open-drawer"
            onClick={onToggleDrawer}
            aria-expanded={drawerOpen}
            aria-label={t('match.drawer_title')}
            title={t('match.drawer_title')}
            className={cn(
              ICON_BUTTON,
              drawerAlert
                ? 'border-army-yellow bg-army-yellow/20'
                : drawerOpen
                  ? 'border-army-white bg-table-700'
                  : 'border-table-600 bg-table-800',
            )}
          >
            <ObjectiveCardIcon className="h-7 w-5" />
            {cardCount > 0 && (
              <span
                data-testid="card-count"
                title={t('match.cards_count', { count: cardCount })}
                className="absolute -right-1.5 -top-1 grid h-5 min-w-[1.25rem] place-items-center rounded-full bg-army-white px-1 text-xs font-bold tabular-nums text-table-950"
              >
                {cardCount}
              </span>
            )}
          </button>
        )}
        {onToggleLog && (
          <button
            type="button"
            data-testid="open-log"
            onClick={onToggleLog}
            aria-expanded={!!logOpen}
            aria-label={t('match.log_title')}
            title={t('match.log_title')}
            className={cn(ICON_BUTTON, logOpen ? 'border-army-white bg-table-700' : 'border-table-600 bg-table-800')}
          >
            <Menu className="h-5 w-5" aria-hidden="true" />
          </button>
        )}
        {isMyTurn && !hideEndPhase && (
          <EndPhaseButton
            phase={phase}
            round={snapshot.round}
            blockedReason={endPhaseBlockedReason}
            loading={endingPhase}
            busy={busy}
            onEndPhase={onEndPhase}
            onBlocked={onEndPhaseBlocked}
          />
        )}
      </div>
    </header>
  );
}
