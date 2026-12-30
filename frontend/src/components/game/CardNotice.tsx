import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Layers } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { TurnCardSnapshot } from '@/types/api';
import { SHAPE_ICONS } from './card-shapes';

const VISIBLE_MS = 5000;

export interface CardNews extends TurnCardSnapshot {
  /** Cards in hand after the turn. */
  handSize: number;
  canExchange: boolean;
}

interface Props {
  news: CardNews;
  onClose(): void;
}

/** Says, when the viewer's turn ends, which card came or why none did. A tap closes it. */
export function CardNotice({ news, onClose }: Props) {
  const { t } = useTranslation();

  useEffect(() => {
    const timer = window.setTimeout(onClose, VISIBLE_MS);
    return () => window.clearTimeout(timer);
  }, [news, onClose]);

  const { card, outcome, round, handSize, canExchange } = news;
  const Icon = card ? SHAPE_ICONS[card.shape] : Layers;
  const name = card ? (card.shape === 'JOKER' ? t('match.card_joker') : card.countryName) : null;

  const title = card
    ? t('match.card_news.drawn', { card: name })
    : t(outcome === 'HAND_FULL' ? 'match.card_news.hand_full' : 'match.card_news.none');
  const detail = card
    ? `${t(`match.shapes.${card.shape}`)} · ${t('match.card_news.hand', { count: handSize })}${
        canExchange ? ` ${t('match.card_news.can_exchange')}` : ''
      }`
    : outcome === 'HAND_FULL'
      ? t('match.card_news.hand_full_detail')
      : t(round <= 1 ? 'match.card_news.none_first_round' : 'match.card_news.none_detail');

  return (
    <div className="pointer-events-none absolute inset-x-0 top-40 z-20 flex justify-center px-4">
      <button
        type="button"
        data-testid="card-notice"
        data-outcome={outcome}
        onClick={onClose}
        className={cn(
          'pointer-events-auto flex max-w-sm items-center gap-3 rounded-lg border-2 bg-table-950 p-3 text-left',
          'focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white',
          card ? 'border-army-yellow' : 'border-table-600',
        )}
      >
        <span
          className={cn(
            'grid h-14 w-10 shrink-0 place-items-center rounded border-2',
            card ? 'border-army-yellow bg-army-white text-table-950' : 'border-table-600 text-table-300',
          )}
        >
          <Icon className="h-6 w-6" />
        </span>
        <span className="min-w-0" role="status">
          <span className="block font-bold text-army-white">{title}</span>
          <span className="block text-sm text-table-100">{detail}</span>
        </span>
      </button>
    </div>
  );
}
