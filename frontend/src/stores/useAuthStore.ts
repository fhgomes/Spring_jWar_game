import { create } from 'zustand';
import type { User as FirebaseUser } from 'firebase/auth';
import { clearGuestToken, restoreGuestSession, signInAsGuest } from '@/auth/guestSession';
import type { UserResponse } from '@/types/api';

export type AuthStatus = 'loading' | 'signed-in' | 'signed-out';

/**
 * Single source of the session for the axios interceptor, the STOMP client
 * and the UI. Two providers sit behind it, chosen at build time by
 * `VITE_AUTH_MODE` (contract §1):
 *   - guest:    opaque token in localStorage (`@/auth/guestSession`);
 *   - firebase: Firebase ID token (`@/auth/firebaseSession`, loaded lazily).
 *
 * The mode checks below read `import.meta.env.VITE_AUTH_MODE` inline on
 * purpose: Vite replaces it with a literal, so the bundler drops the Firebase
 * `import()` from guest builds.
 */
interface AuthState {
  status: AuthStatus;
  /** Firebase mode only. */
  firebaseUser: FirebaseUser | null;
  /** Guest mode only. */
  guestToken: string | null;
  /** Backend profile (`GET /api/me`). */
  currentUser: UserResponse | null;

  setCurrentUser(user: UserResponse | null): void;
  /** Guest mode: `POST /api/auth/guest`, then signed in. */
  signInGuest(displayName: string): Promise<void>;
  signOut(): Promise<void>;
  /** Bearer token for REST and STOMP, or null when signed out. */
  getIdToken(): Promise<string | null>;
  /** Forces a new token where the provider supports it (Firebase). */
  refreshIdToken(): Promise<string | null>;
}

export const useAuthStore = create<AuthState>((set, get) => ({
  status: 'loading',
  firebaseUser: null,
  guestToken: null,
  currentUser: null,

  setCurrentUser(user) {
    set({ currentUser: user });
  },

  async signInGuest(displayName) {
    const { token, user } = await signInAsGuest(displayName);
    set({ guestToken: token, currentUser: user, status: 'signed-in' });
  },

  async signOut() {
    if (import.meta.env.VITE_AUTH_MODE === 'guest') {
      clearGuestToken();
    } else {
      const { firebaseSignOut } = await import('@/auth/firebaseSession');
      await firebaseSignOut();
    }
    set({ firebaseUser: null, guestToken: null, currentUser: null, status: 'signed-out' });
  },

  async getIdToken() {
    const { guestToken, firebaseUser } = get();
    if (guestToken) return guestToken;
    return firebaseUser ? firebaseUser.getIdToken(/* forceRefresh */ false) : null;
  },

  async refreshIdToken() {
    const { guestToken, firebaseUser } = get();
    if (guestToken) return guestToken; // guest tokens do not expire
    return firebaseUser ? firebaseUser.getIdToken(/* forceRefresh */ true) : null;
  },
}));

// One-time wiring, called by main.tsx before React renders.
let initialized = false;
export function initAuthListener(): void {
  if (initialized) return;
  initialized = true;

  if (import.meta.env.VITE_AUTH_MODE === 'guest') {
    void restoreGuestSession().then((result) => {
      if (result.status === 'signed-in') {
        useAuthStore.setState({
          status: 'signed-in',
          guestToken: result.token,
          currentUser: result.user,
        });
      } else {
        useAuthStore.setState({ status: 'signed-out', guestToken: null, currentUser: null });
      }
    });
    return;
  }

  void import('@/auth/firebaseSession')
    .then(({ subscribeFirebaseAuth }) => {
      subscribeFirebaseAuth((user) => {
        useAuthStore.setState(
          user
            ? { firebaseUser: user, status: 'signed-in' }
            : { firebaseUser: null, currentUser: null, status: 'signed-out' },
        );
      });
    })
    .catch((err: unknown) => {
      console.error('[auth] could not initialise Firebase', err);
      useAuthStore.setState({ status: 'signed-out' });
    });
}
