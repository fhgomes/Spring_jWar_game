import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from '@/components/layout/AppShell';
import { ProtectedRoute, PublicOnlyRoute } from '@/components/auth/ProtectedRoute';
import { Spinner } from '@/components/ui/Spinner';
import HomePage from '@/pages/HomePage';
import LoginPage from '@/pages/LoginPage';
import LobbyPage from '@/pages/LobbyPage';
import RoomPage from '@/pages/RoomPage';
import MatchPage from '@/pages/MatchPage';
import AccountSettingsPage from '@/pages/AccountSettingsPage';
import GoodbyePage from '@/pages/GoodbyePage';
import NotFoundPage from '@/pages/NotFoundPage';

// Sign-up exists only with Firebase; guest builds never load it (contract §1).
const SignupPage =
  import.meta.env.VITE_AUTH_MODE === 'guest' ? null : lazy(() => import('@/pages/SignupPage'));

export function App() {
  return (
    <Routes>
      <Route path="/" element={<HomePage />} />
      <Route
        path="/login"
        element={
          <PublicOnlyRoute>
            <LoginPage />
          </PublicOnlyRoute>
        }
      />
      <Route
        path="/signup"
        element={
          SignupPage ? (
            <PublicOnlyRoute>
              <Suspense fallback={<FullScreenSpinner />}>
                <SignupPage />
              </Suspense>
            </PublicOnlyRoute>
          ) : (
            <Navigate to="/login" replace />
          )
        }
      />
      <Route path="/goodbye" element={<GoodbyePage />} />

      <Route
        element={
          <ProtectedRoute>
            <AppShell />
          </ProtectedRoute>
        }
      >
        <Route path="/lobby" element={<LobbyPage />} />
        <Route path="/rooms/:roomId" element={<RoomPage />} />
        <Route path="/me/settings" element={<AccountSettingsPage />} />
      </Route>

      {/* The match owns the whole screen (phone first): no top navigation. */}
      <Route
        path="/matches/:matchId"
        element={
          <ProtectedRoute>
            <MatchPage />
          </ProtectedRoute>
        }
      />

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}

function FullScreenSpinner() {
  return (
    <div className="grid min-h-screen place-items-center bg-table-900">
      <Spinner size="lg" />
    </div>
  );
}
