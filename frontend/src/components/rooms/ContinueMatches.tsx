import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import { ChevronRight, Swords } from 'lucide-react';
import { useMyMatches } from '@/hooks/useRooms';

interface Props {
  currentUserId: string;
}

/** "Continuar partida": the caller's matches still in progress (`GET /api/me/matches`). */
export function ContinueMatches({ currentUserId }: Props) {
  const { t } = useTranslation();
  const { data: matches } = useMyMatches();

  const inProgress = (matches ?? []).filter((m) => m.status === 'IN_PROGRESS');
  if (inProgress.length === 0) return null;

  return (
    <section className="mb-6" aria-labelledby="continue-title" data-testid="continue-matches">
      <h2
        id="continue-title"
        className="mb-2 text-sm font-semibold uppercase tracking-wide text-table-200"
      >
        {t('lobby.continue_title')}
      </h2>
      <ul className="grid grid-cols-1 gap-2 md:grid-cols-2 lg:grid-cols-3">
        {inProgress.map((m) => (
          <li key={m.matchId}>
            <Link
              to={`/matches/${m.matchId}`}
              data-testid="continue-match"
              className="flex min-h-[3.5rem] items-center gap-3 rounded-lg border border-army-yellow/50 bg-army-yellow/10 px-4 py-3 text-army-white transition-colors hover:bg-army-yellow/20 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-yellow"
            >
              <Swords className="h-5 w-5 shrink-0 text-army-yellow" aria-hidden="true" />
              <span className="min-w-0 flex-1">
                <span className="block truncate font-medium">
                  {m.roomName || t('lobby.continue_unnamed')}
                </span>
                <span className="block text-xs text-table-200">
                  {m.currentTurnUserId === currentUserId
                    ? t('lobby.continue_your_turn')
                    : t('lobby.continue_in_progress')}
                </span>
              </span>
              <ChevronRight className="h-5 w-5 shrink-0 text-table-200" aria-hidden="true" />
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
