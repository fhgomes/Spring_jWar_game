import { useEffect, useState } from 'react';
import { cn } from '@/lib/utils';

const VISIBLE_MS = 1800;

interface Props {
  /** The banner shows up again every time this changes. */
  announceKey: string;
  title: string;
  detail: string;
  /** The viewer has to act now. */
  mine: boolean;
}

/** Says for a moment, over the board, whose turn or which step began. It never takes a tap. */
export function TurnBanner({ announceKey, title, detail, mine }: Props) {
  const [visible, setVisible] = useState(true);
  // What was true when it was announced: the numbers may change while it is on screen.
  const [said, setSaid] = useState({ title, detail });

  useEffect(() => {
    setVisible(true);
    setSaid({ title, detail });
    const timer = window.setTimeout(() => setVisible(false), VISIBLE_MS);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [announceKey]);

  if (!visible) return null;
  return (
    <div className="pointer-events-none absolute inset-x-0 top-20 z-20 flex justify-center px-4">
      <div
        data-testid="turn-banner"
        role="status"
        className={cn(
          'max-w-full rounded-lg border px-5 py-2.5 text-center',
          mine
            ? 'border-army-yellow bg-army-yellow text-table-950'
            : 'border-table-600 bg-table-950/90 text-army-white',
        )}
      >
        <p className={cn('truncate font-bold', mine ? 'text-xl' : 'text-base')}>{said.title}</p>
        <p className="text-sm">{said.detail}</p>
      </div>
    </div>
  );
}
