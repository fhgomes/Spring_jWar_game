import { API_BASE_URL } from '@/lib/env';
import type { GuestAuthResponse, UserResponse } from '@/types/api';

/**
 * Guest session (contract §1): an opaque, non-expiring token kept in
 * `localStorage`. Uses `fetch` directly so it does not depend on the axios
 * client (which itself depends on the auth store).
 */
export const GUEST_TOKEN_KEY = 'jwar.guest.token';

export class GuestAuthError extends Error {
  constructor(
    message: string,
    public readonly code: string,
  ) {
    super(message);
    this.name = 'GuestAuthError';
  }
}

export function readGuestToken(): string | null {
  try {
    return window.localStorage.getItem(GUEST_TOKEN_KEY);
  } catch {
    return null; // storage blocked (private mode)
  }
}

function writeGuestToken(token: string): void {
  try {
    window.localStorage.setItem(GUEST_TOKEN_KEY, token);
  } catch {
    // Session then lives only in memory, for this page load.
  }
}

export function clearGuestToken(): void {
  try {
    window.localStorage.removeItem(GUEST_TOKEN_KEY);
  } catch {
    // nothing to clear
  }
}

async function readErrorEnvelope(res: Response): Promise<{ code?: string; message?: string }> {
  try {
    return (await res.json()) as { code?: string; message?: string };
  } catch {
    return {};
  }
}

/** `POST /api/auth/guest` — creates a new guest user and stores its token. */
export async function signInAsGuest(displayName: string): Promise<GuestAuthResponse> {
  let res: Response;
  try {
    res = await fetch(`${API_BASE_URL}/auth/guest`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ displayName }),
    });
  } catch {
    throw new GuestAuthError('Sem conexão com o servidor.', 'NETWORK_ERROR');
  }
  if (!res.ok) {
    const envelope = await readErrorEnvelope(res);
    throw new GuestAuthError(
      envelope.message ?? 'Não foi possível entrar. Tente novamente.',
      envelope.code ?? `HTTP_${res.status}`,
    );
  }
  const data = (await res.json()) as GuestAuthResponse;
  writeGuestToken(data.token);
  return data;
}

export type GuestRestoreResult =
  | { status: 'signed-out' }
  /** `user` is null when the server could not be reached; the token is kept. */
  | { status: 'signed-in'; token: string; user: UserResponse | null };

/** Restores the session from the stored token via `GET /api/me`. */
export async function restoreGuestSession(): Promise<GuestRestoreResult> {
  const token = readGuestToken();
  if (!token) return { status: 'signed-out' };

  try {
    const res = await fetch(`${API_BASE_URL}/me`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (res.status === 401 || res.status === 403) {
      clearGuestToken();
      return { status: 'signed-out' };
    }
    if (res.ok) {
      return { status: 'signed-in', token, user: (await res.json()) as UserResponse };
    }
  } catch {
    // Server unreachable: keep the token; the profile is retried by useCurrentUser.
  }
  return { status: 'signed-in', token, user: null };
}
