import { useTranslation } from 'react-i18next';
import { ArrowRight } from 'lucide-react';
import { Button, type ButtonSize } from '@/components/ui/Button';
import type { GamePhase } from '@/types/api';

interface Props {
  phase: GamePhase;
  round: number;
  /** Why it is refused right now, or null when it is allowed. */
  blockedReason: string | null;
  loading: boolean;
  busy: boolean;
  size?: ButtonSize;
  /** Another button is the one to press now (a panel is open). */
  quiet?: boolean;
  onEndPhase(): void;
  /** Tapped while refused: say why. */
  onBlocked(reason: string): void;
}

/** Goes on to the next step of the turn, or passes the turn. It says where it leads. */
export function EndPhaseButton({
  phase,
  round,
  blockedReason,
  loading,
  busy,
  size,
  quiet,
  onEndPhase,
  onBlocked,
}: Props) {
  const { t } = useTranslation();
  // Ending ADD in the first round, or MOVE in any round, passes the turn.
  const passesTurn = phase === 'MOVE' || (phase === 'ADD' && round <= 1);

  return (
    <Button
      data-testid="end-phase"
      size={size}
      variant={blockedReason || quiet ? 'secondary' : 'primary'}
      onClick={() => (blockedReason ? onBlocked(blockedReason) : onEndPhase())}
      disabled={busy}
      aria-disabled={busy || !!blockedReason || undefined}
      loading={loading}
      title={blockedReason ?? undefined}
      className="shrink-0 px-3"
      rightIcon={<ArrowRight className="h-4 w-4" aria-hidden="true" />}
    >
      {passesTurn ? t('match.end_turn') : t(phase === 'ADD' ? 'match.go_attack' : 'match.go_move')}
    </Button>
  );
}
