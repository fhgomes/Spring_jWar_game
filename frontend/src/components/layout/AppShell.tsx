import { lazy, Suspense } from 'react';
import { Outlet } from 'react-router-dom';
import { TopNav } from './TopNav';

// E-mail verification is a Firebase concept; guest builds never load it.
const VerifyEmailBanner =
  import.meta.env.VITE_AUTH_MODE === 'guest'
    ? null
    : lazy(() =>
        import('@/components/auth/VerifyEmailBanner').then((m) => ({
          default: m.VerifyEmailBanner,
        })),
      );

export function AppShell() {
  return (
    <div className="safe-x flex min-h-screen flex-col bg-table-900">
      <TopNav />
      {VerifyEmailBanner && (
        <Suspense fallback={null}>
          <VerifyEmailBanner />
        </Suspense>
      )}
      <main className="flex-1">
        <Outlet />
      </main>
    </div>
  );
}
