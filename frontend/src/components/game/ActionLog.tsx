import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ChevronDown, ChevronUp, ScrollText } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { LogEntry } from '@/types/api';

interface Props {
  /** Chronological, as sent by the server (last 40). */
  entries: LogEntry[];
  /**
   * `collapsible`: one line (the newest entry) that expands on tap — phones.
   * `full`: fills the space it is given, newest at the bottom.
   * `plain`: the same without a title, for a panel that already has one.
   */
  variant: 'collapsible' | 'full' | 'plain';
}

/** Action log from `snapshot.log`; the newest entry is always in view. */
export function ActionLog({ entries, variant }: Props) {
  const { t } = useTranslation();
  const [expanded, setExpanded] = useState(false);
  const listRef = useRef<HTMLOListElement>(null);
  const last = entries.length > 0 ? entries[entries.length - 1] : null;
  const showList = variant !== 'collapsible' || expanded;

  useEffect(() => {
    const el = listRef.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [last?.seq, showList]);

  const list = (
    <ol
      ref={listRef}
      data-testid="log-list"
      className={cn(
        'space-y-1 overflow-y-auto overscroll-contain px-3 py-2 text-xs leading-snug text-table-100',
        variant !== 'collapsible' ? 'min-h-0 flex-1' : 'max-h-40',
      )}
    >
      {entries.length === 0 ? (
        <li className="text-table-300">{t('match.log_empty')}</li>
      ) : (
        entries.map((e, i) => (
          <li
            key={e.seq}
            className={cn(i === entries.length - 1 && 'font-medium text-army-white')}
          >
            {e.text}
          </li>
        ))
      )}
    </ol>
  );

  if (variant === 'plain') return list;

  if (variant === 'full') {
    return (
      <section data-testid="log" className="flex min-h-0 flex-1 flex-col" aria-label={t('match.log_title')}>
        <h2 className="flex shrink-0 items-center gap-1.5 border-b border-table-700 px-3 py-1.5 text-xs font-semibold uppercase tracking-wide text-table-200">
          <ScrollText className="h-3.5 w-3.5" aria-hidden="true" />
          {t('match.log_title')}
        </h2>
        {list}
      </section>
    );
  }

  return (
    <section
      data-testid="log"
      className="shrink-0 border-t border-table-700 bg-table-950"
      aria-label={t('match.log_title')}
    >
      {expanded && list}
      <button
        type="button"
        data-testid="log-toggle"
        onClick={() => setExpanded((v) => !v)}
        aria-expanded={expanded}
        className="flex min-h-[2.5rem] w-full items-center gap-2 px-3 py-1.5 text-left text-xs text-table-100 hover:bg-table-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-army-white"
      >
        <ScrollText className="h-3.5 w-3.5 shrink-0 text-table-300" aria-hidden="true" />
        <span data-testid="log-last" className={cn('min-w-0 flex-1', !expanded && 'truncate')}>
          {expanded ? t('match.log_title') : (last?.text ?? t('match.log_empty'))}
        </span>
        {expanded ? (
          <ChevronDown className="h-4 w-4 shrink-0" aria-hidden="true" />
        ) : (
          <ChevronUp className="h-4 w-4 shrink-0" aria-hidden="true" />
        )}
      </button>
    </section>
  );
}
