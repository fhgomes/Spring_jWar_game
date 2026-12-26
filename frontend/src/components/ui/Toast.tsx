import type { ReactNode } from 'react';
import { useToastStore, type ToastVariant } from '@/stores/useToastStore';
import { cn } from '@/lib/utils';
import { CheckCircle, AlertTriangle, XCircle, Info, X } from 'lucide-react';

const VARIANT_CLASSES: Record<ToastVariant, string> = {
  info: 'border-blue-500 bg-blue-950/95',
  success: 'border-green-600 bg-green-950/95',
  warning: 'border-yellow-500 bg-yellow-950/95',
  error: 'border-red-600 bg-red-950/95',
};

const ICONS: Record<ToastVariant, ReactNode> = {
  info: <Info className="h-5 w-5 text-blue-400" aria-hidden="true" />,
  success: <CheckCircle className="h-5 w-5 text-green-400" aria-hidden="true" />,
  warning: <AlertTriangle className="h-5 w-5 text-yellow-400" aria-hidden="true" />,
  error: <XCircle className="h-5 w-5 text-red-400" aria-hidden="true" />,
};

export function ToastViewport() {
  const toasts = useToastStore((s) => s.toasts);
  const dismiss = useToastStore((s) => s.dismiss);

  return (
    // Centred below the top bar, where it never sits on a primary button; only
    // the dismiss button takes pointer events, so a toast cannot swallow a tap.
    <div
      aria-live="polite"
      aria-atomic="true"
      className="pointer-events-none fixed left-1/2 top-16 z-[60] flex w-[calc(100%-1.5rem)] max-w-xs -translate-x-1/2 flex-col gap-2 lg:max-w-sm"
    >
      {toasts.map((t) => (
        <div
          key={t.id}
          role="status"
          data-testid="toast"
          data-variant={t.variant}
          className={cn(
            'flex items-start gap-3 rounded-md border-l-4 p-3 shadow-strong',
            VARIANT_CLASSES[t.variant],
          )}
        >
          <div className="mt-0.5 shrink-0">{ICONS[t.variant]}</div>
          <div className="min-w-0 flex-1">
            <p className="text-sm font-medium text-army-white">{t.title}</p>
            {t.description && <p className="mt-0.5 text-xs text-table-200">{t.description}</p>}
          </div>
          <button
            type="button"
            aria-label="Dispensar notificação"
            onClick={() => dismiss(t.id)}
            className="pointer-events-auto shrink-0 rounded p-1 text-table-300 transition-colors hover:bg-table-700 hover:text-army-white focus:outline-none focus-visible:ring-2 focus-visible:ring-army-red"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      ))}
    </div>
  );
}
