import { lazy, Suspense } from 'react';
import { useTranslation } from 'react-i18next';
import { Card } from '@/components/ui/Card';
import { Spinner } from '@/components/ui/Spinner';
import { AuthHero } from '@/components/auth/AuthHero';
import { InstallCard } from '@/components/layout/InstallCard';
import { GuestLoginForm } from '@/components/auth/GuestLoginForm';

// The Firebase form (and the SDK behind it) is only loaded outside guest mode.
const FirebaseLoginForm =
  import.meta.env.VITE_AUTH_MODE === 'guest'
    ? null
    : lazy(() => import('@/components/auth/LoginForm').then((m) => ({ default: m.LoginForm })));

export default function LoginPage() {
  const { t } = useTranslation();

  return (
    <div className="safe-x grid min-h-screen grid-cols-1 bg-table-900 lg:grid-cols-2">
      <AuthHero />
      <main className="flex flex-col items-center justify-center gap-4 p-6">
        <Card className="w-full max-w-md p-6">
          {FirebaseLoginForm ? (
            <>
              <header className="mb-6 text-center">
                <h1 className="font-serif text-3xl text-army-white">{t('auth.login_title')}</h1>
              </header>
              <Suspense
                fallback={
                  <div className="grid place-items-center py-10">
                    <Spinner size="lg" />
                  </div>
                }
              >
                <FirebaseLoginForm />
              </Suspense>
            </>
          ) : (
            <>
              <header className="mb-6 text-center">
                <h1 className="font-serif text-4xl text-army-white">
                  <span className="text-army-red" aria-hidden="true">
                    ⚔
                  </span>{' '}
                  jWar
                </h1>
                <p className="mt-2 text-sm text-table-200">{t('guest.intro')}</p>
              </header>
              <GuestLoginForm />
            </>
          )}
        </Card>
        <InstallCard className="w-full max-w-md" />
      </main>
    </div>
  );
}
