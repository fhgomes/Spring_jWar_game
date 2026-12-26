import { useEffect, type ReactNode } from 'react';
import { X } from 'lucide-react';

interface Props {
  open: boolean;
  onClose(): void;
  title: string;
  children: ReactNode;
  testId?: string;
}

/**
 * Drawer anchored to the bottom of the screen (phones). Closes on backdrop
 * tap, the close button or Escape.
 */
export function BottomSheet({ open, onClose, title, children, testId }: Props) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-40" role="dialog" aria-modal="true" aria-label={title}>
      <button
        type="button"
        aria-label="Fechar"
        tabIndex={-1}
        onClick={onClose}
        className="absolute inset-0 h-full w-full cursor-default bg-black/60"
      />
      <div
        data-testid={testId}
        className="absolute inset-x-0 bottom-0 mx-auto flex max-h-[85dvh] w-full max-w-xl flex-col rounded-t-2xl border border-b-0 border-table-600 bg-table-800 shadow-strong"
        style={{ paddingBottom: 'env(safe-area-inset-bottom)' }}
      >
        <header className="flex shrink-0 items-center justify-between gap-2 border-b border-table-700 py-1 pl-4 pr-1">
          <h2 className="text-base font-semibold text-army-white">{title}</h2>
          <button
            type="button"
            data-testid={testId ? `${testId}-close` : undefined}
            aria-label="Fechar"
            onClick={onClose}
            className="grid h-11 w-11 place-items-center rounded-md text-table-200 hover:bg-table-700 hover:text-army-white focus:outline-none focus-visible:ring-2 focus-visible:ring-army-red"
          >
            <X className="h-5 w-5" aria-hidden="true" />
          </button>
        </header>
        <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain">{children}</div>
      </div>
    </div>
  );
}
