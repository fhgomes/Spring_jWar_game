import { useTranslation } from 'react-i18next';
import { Download, Share, X } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { cn } from '@/lib/utils';
import { dismissInstall, install, useInstallWay } from '@/lib/install';

/** Offers the game as an app on the home screen. Shows nothing where that is not possible or already done. */
export function InstallCard({ className }: { className?: string }) {
  const { t } = useTranslation();
  const way = useInstallWay();
  if (way === 'none') return null;

  return (
    <section
      data-testid="install-card"
      data-way={way}
      className={cn(
        'flex items-center gap-3 rounded-lg border border-table-600 bg-table-800 py-2 pl-3 pr-1 text-army-white',
        className,
      )}
    >
      <div className="min-w-0 flex-1">
        <p className="text-sm font-medium">{t('install.title')}</p>
        <p className="text-xs text-table-200">
          {way === 'ios' ? (
            <>
              {t('install.ios_before')}{' '}
              <Share className="inline h-4 w-4 align-text-bottom" aria-hidden="true" /> {t('install.ios_after')}
            </>
          ) : (
            t('install.prompt_text')
          )}
        </p>
      </div>
      {way === 'prompt' && (
        <Button
          data-testid="install-app"
          className="shrink-0"
          leftIcon={<Download className="h-4 w-4" aria-hidden="true" />}
          onClick={() => void install()}
        >
          {t('install.button')}
        </Button>
      )}
      <button
        type="button"
        data-testid="install-dismiss"
        aria-label={t('install.dismiss')}
        title={t('install.dismiss')}
        onClick={dismissInstall}
        className="grid h-10 w-10 shrink-0 place-items-center rounded text-table-200 transition-colors hover:bg-table-700 hover:text-army-white focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white"
      >
        <X className="h-4 w-4" aria-hidden="true" />
      </button>
    </section>
  );
}
