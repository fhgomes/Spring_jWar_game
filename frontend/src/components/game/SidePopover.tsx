import { useEffect, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { X } from 'lucide-react';

interface Props {
  title: string;
  onClose(): void;
  children: ReactNode;
  testId: string;
}

/** Panel over the corner of the board, on wide screens. The game goes on while it is open. */
export function SidePopover({ title, onClose, children, testId }: Props) {
  const { t } = useTranslation();
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  return (
    <section
      data-testid={testId}
      aria-label={title}
      className="absolute right-3 top-3 z-20 flex max-h-[70%] w-80 flex-col rounded-lg border border-table-600 bg-table-800 shadow-strong"
    >
      <header className="flex shrink-0 items-center justify-between border-b border-table-700 py-0.5 pl-4 pr-1">
        <h2 className="text-sm font-semibold text-army-white">{title}</h2>
        <button
          type="button"
          data-testid={`${testId}-close`}
          aria-label={t('common.close')}
          onClick={onClose}
          className="grid h-10 w-10 place-items-center rounded-md text-table-200 hover:bg-table-700 hover:text-army-white focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white"
        >
          <X className="h-5 w-5" aria-hidden="true" />
        </button>
      </header>
      <div className="flex min-h-0 flex-1 flex-col overflow-y-auto overscroll-contain">{children}</div>
    </section>
  );
}
