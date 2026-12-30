import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Check, Sparkles, Target } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { cn } from '@/lib/utils';
import type { CardSnapshot } from '@/types/api';
import { SHAPE_ICONS } from './card-shapes';

/** An exchange is always exactly three cards. */
const EXCHANGE_SIZE = 3;

interface Props {
  objective: string | null | undefined;
  /** Set while no objective ends the match yet: the first round in which one does. */
  victoryFromRound: number | null;
  cards: CardSnapshot[];
  /** Engine keys of the territories the viewer owns (card + territory = bonus). */
  ownedCountryKeys: Set<string>;
  mustExchange: boolean;
  canExchange: boolean;
  /** Troops awarded by the next exchange. */
  exchangePrize: number | undefined;
  /** It is the viewer's own ADD phase — the only moment an exchange is accepted. */
  exchangeAllowedNow: boolean;
  pending: boolean;
  onExchange(cardCodes: number[]): void;
}

/**
 * "Seu objetivo" and the viewer's cards: bottom sheet on phones, sidebar on
 * desktop. Which sets are valid is the server's call — an invalid selection
 * comes back as a rule message.
 */
export function ObjectiveCardsPanel({
  objective,
  victoryFromRound,
  cards,
  ownedCountryKeys,
  mustExchange,
  canExchange,
  exchangePrize,
  exchangeAllowedNow,
  pending,
  onExchange,
}: Props) {
  const { t } = useTranslation();
  /** Indexes into `cards`. */
  const [selected, setSelected] = useState<number[]>([]);

  // The hand changed (exchange, new card): any selection is void.
  const handSignature = cards.map((c) => c.code).join(',');
  useEffect(() => setSelected([]), [handSignature]);

  const toggle = (index: number) => {
    setSelected((prev) => {
      if (prev.includes(index)) return prev.filter((i) => i !== index);
      if (prev.length >= EXCHANGE_SIZE) return prev;
      return [...prev, index];
    });
  };

  const ready = selected.length === EXCHANGE_SIZE;
  const hint = !exchangeAllowedNow
    ? t('match.exchange_only_add')
    : cards.length < EXCHANGE_SIZE
      ? t('match.exchange_need_three')
      : !canExchange
        ? t('match.exchange_no_valid_set')
        : t('match.exchange_select');

  return (
    <div className="space-y-4 p-4" data-testid="objective-cards">
      <section aria-labelledby="objective-title">
        <h3
          id="objective-title"
          className="mb-1 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-table-200"
        >
          <Target className="h-3.5 w-3.5" aria-hidden="true" />
          {t('match.my_objective')}
        </h3>
        <p
          data-testid="my-objective"
          className="rounded-md border border-table-600 bg-table-900 p-3 text-sm leading-relaxed text-army-white"
        >
          {objective || t('match.objective_unknown')}
        </p>
        {victoryFromRound !== null && (
          <p className="mt-1 text-xs text-table-200" data-testid="victory-lock">
            {t('match.victory_from_round', { round: victoryFromRound })}
          </p>
        )}
      </section>

      <section aria-labelledby="cards-title">
        <h3
          id="cards-title"
          className="mb-1 text-xs font-semibold uppercase tracking-wide text-table-200"
        >
          {t('match.my_cards', { count: cards.length })}
        </h3>

        {mustExchange && (
          <p
            role="alert"
            data-testid="must-exchange"
            className="mb-2 rounded-md border border-army-yellow bg-army-yellow/15 p-3 text-sm text-yellow-100"
          >
            {t('match.must_exchange_explanation')}
          </p>
        )}

        {cards.length === 0 ? (
          <p className="py-3 text-sm text-table-300">{t('match.no_cards')}</p>
        ) : (
          <ul className="grid grid-cols-2 gap-2">
            {cards.map((card, index) => {
              const Icon = SHAPE_ICONS[card.shape] ?? Sparkles;
              const isSelected = selected.includes(index);
              const owns = !!card.countryKey && ownedCountryKeys.has(card.countryKey);
              return (
                <li key={card.code}>
                  <button
                    type="button"
                    data-testid="card"
                    data-code={card.code}
                    data-shape={card.shape}
                    onClick={() => toggle(index)}
                    aria-pressed={isSelected}
                    className={cn(
                      'relative flex min-h-[3.5rem] w-full items-center gap-2 rounded-md border-2 p-2 text-left transition-colors',
                      'focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white',
                      isSelected
                        ? 'border-army-yellow bg-army-yellow/15'
                        : 'border-table-600 bg-table-900 hover:bg-table-700',
                    )}
                  >
                    <Icon
                      className={cn('h-6 w-6 shrink-0', card.shape === 'JOKER' ? 'text-army-yellow' : 'text-army-white')}
                    />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-medium text-army-white">
                        {card.shape === 'JOKER'
                          ? t('match.card_joker')
                          : (card.countryName ?? card.countryKey ?? '—')}
                      </span>
                      <span className="block text-xs text-table-200">
                        {t(`match.shapes.${card.shape}`)}
                        {owns ? ` · ${t('match.card_owned')}` : ''}
                      </span>
                    </span>
                    {isSelected && (
                      <Check className="h-4 w-4 shrink-0 text-army-yellow" aria-hidden="true" />
                    )}
                  </button>
                </li>
              );
            })}
          </ul>
        )}

        <div className="mt-3 space-y-2">
          {exchangePrize != null && (
            <p className="text-sm text-table-100" data-testid="exchange-prize">
              {t('match.exchange_prize', { count: exchangePrize })}
            </p>
          )}
          <p className="text-xs text-table-200">{hint}</p>
          <Button
            data-testid="exchange-go"
            size="lg"
            fullWidth
            disabled={!ready || !exchangeAllowedNow}
            loading={pending}
            onClick={() => onExchange(selected.map((i) => cards[i].code))}
          >
            {t('match.exchange_button', { selected: selected.length, total: EXCHANGE_SIZE })}
          </Button>
        </div>
      </section>
    </div>
  );
}
