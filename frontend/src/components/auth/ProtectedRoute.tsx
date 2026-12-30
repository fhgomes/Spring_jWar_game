import { type ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuthStore } from '@/stores/useAuthStore';
import { useCurrentUser } from '@/hooks/useCurrentUser';
import { Button } from '@/components/ui/Button';
import { Spinner } from '@/components/ui/Spinner';

interface Props {
  children: ReactNode;
}

function FullScreenSpinner() {
  return (
    <div className="grid min-h-screen place-items-center bg-table-900">
      <Spinner size="lg" />
    </div>
  );
}

/**
 * Renders its children only for a signed-in session whose backend profile is
 * loaded, so every protected page can rely on `currentUser`.
 */
export function ProtectedRoute({ children }: Props) {
  const { t } = useTranslation();
  const status = useAuthStore((s) => s.status);
  const currentUser = useAuthStore((s) => s.currentUser);
  const signOut = useAuthStore((s) => s.signOut);
  const location = useLocation();
  const profile = useCurrentUser();

  if (status === 'loading') return <FullScreenSpinner />;

  if (status === 'signed-out') {
    const next = encodeURIComponent(location.pathname + location.search);
    return <Navigate to={`/login?next=${next}`} replace />;
  }

  if (!currentUser) {
    if (!profile.isError) return <FullScreenSpinner />;
    return (
      <div className="grid min-h-screen place-items-center bg-table-900 p-6 text-center">
        <div className="space-y-4">
          <p className="text-table-100">{t('auth.errors.profile_load_failed')}</p>
          <div className="flex justify-center gap-2">
            <Button onClick={() => void profile.refetch()} loading={profile.isFetching}>
              {t('common.retry')}
            </Button>
            <Button variant="ghost" onClick={() => void signOut()}>
              {t('nav.logout')}
            </Button>
          </div>
        </div>
      </div>
    );
  }

  return <>{children}</>;
}

export function PublicOnlyRoute({ children }: Props) {
  const status = useAuthStore((s) => s.status);
  const location = useLocation();

  if (status === 'loading') return <FullScreenSpinner />;

  if (status === 'signed-in') {
    // Honour `?next=` (set by ProtectedRoute) when it is an in-app path.
    const next = new URLSearchParams(location.search).get('next');
    const target = next && next.startsWith('/') && !next.startsWith('//') ? next : '/lobby';
    return <Navigate to={target} replace />;
  }

  return <>{children}</>;
}
