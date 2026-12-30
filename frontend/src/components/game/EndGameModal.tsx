import { useTranslation } from 'react-i18next';
import { Trophy } from 'lucide-react';
import { Modal } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';

interface Props {
  open: boolean;
  winnerName: string | null;
  winnerObjective: string | null;
  /** The viewer is the winner. */
  viewerWon: boolean;
  onViewFinalMap(): void;
  onBackToLobby(): void;
}

export function EndGameModal({
  open,
  winnerName,
  winnerObjective,
  viewerWon,
  onViewFinalMap,
  onBackToLobby,
}: Props) {
  const { t } = useTranslation();

  return (
    <Modal
      open={open}
      onClose={onViewFinalMap}
      hideCloseButton
      testId="endgame"
      title={
        <span className="flex items-center gap-2">
          <Trophy className="h-6 w-6 shrink-0 text-army-yellow" aria-hidden="true" />
          <span data-testid="endgame-winner">
            {viewerWon
              ? t('match.end_game_you_won')
              : t('match.end_game_title', { name: winnerName ?? '—' })}
          </span>
        </span>
      }
      size="md"
    >
      <div className="space-y-4">
        {winnerObjective && (
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-table-200">
              {t('match.end_game_objective')}
            </p>
            <p className="mt-1 text-sm leading-relaxed text-army-white" data-testid="endgame-objective">
              {winnerObjective}
            </p>
          </div>
        )}

        <div className="flex flex-col gap-2 sm:flex-row sm:justify-end">
          <Button variant="secondary" size="lg" data-testid="endgame-view-map" onClick={onViewFinalMap}>
            {t('match.view_final_map')}
          </Button>
          <Button size="lg" data-testid="endgame-lobby" onClick={onBackToLobby}>
            {t('match.back_to_lobby')}
          </Button>
        </div>
      </div>
    </Modal>
  );
}
