import axios, { type AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios';
import { API_BASE_URL } from '@/lib/env';
import { useAuthStore } from '@/stores/useAuthStore';
import { useToastStore } from '@/stores/useToastStore';

/**
 * Typed error from the backend envelope `{ code, message, ... }`.
 * `message` is PT-BR text the server means to be shown (e.g. `GAME_RULE`).
 */
export class ApiError extends Error {
  public readonly code: string;
  public readonly httpStatus: number;

  constructor(code: string, message: string, httpStatus: number) {
    super(message);
    this.code = code;
    this.httpStatus = httpStatus;
    this.name = 'ApiError';
  }
}

interface BackendErrorEnvelope {
  code?: string;
  message?: string;
}

const pkgVersion = '0.1.0';

export const apiClient: AxiosInstance = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15_000,
  headers: {
    'X-Client-Version': pkgVersion,
  },
});

// Request interceptor — attach the session token (guest token or Firebase ID token).
apiClient.interceptors.request.use(async (config: InternalAxiosRequestConfig) => {
  const token = await useAuthStore.getState().getIdToken();
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`);
  }
  return config;
});

/** Polling keeps failing while offline: show the "no connection" toast at most this often. */
const NETWORK_TOAST_INTERVAL_MS = 15_000;
let lastNetworkToastAt = 0;

type RetriableConfig = InternalAxiosRequestConfig & { _retriedAfterRefresh?: boolean };

// Response interceptor — convert errors to ApiError; on 401 refresh once, then sign out.
apiClient.interceptors.response.use(
  (resp) => resp,
  async (error: AxiosError<BackendErrorEnvelope>) => {
    // Network / timeout — no `response` object
    if (!error.response) {
      const now = Date.now();
      if (now - lastNetworkToastAt > NETWORK_TOAST_INTERVAL_MS) {
        lastNetworkToastAt = now;
        useToastStore.getState().push({
          variant: 'error',
          title: 'Sem conexão com o servidor.',
        });
      }
      return Promise.reject(new ApiError('NETWORK_ERROR', 'Sem conexão com o servidor.', 0));
    }

    const status = error.response.status;
    const data = error.response.data;
    const config = error.config as RetriableConfig | undefined;

    if (status === 401) {
      const auth = useAuthStore.getState();
      // Firebase ID tokens expire: refresh once and replay. Guest tokens do not.
      if (auth.firebaseUser && config && !config._retriedAfterRefresh) {
        config._retriedAfterRefresh = true;
        try {
          await auth.refreshIdToken();
          return await apiClient.request(config);
        } catch (retryError) {
          if (retryError instanceof ApiError && retryError.httpStatus !== 401) {
            return Promise.reject(retryError);
          }
          // still unauthorised — fall through to sign-out
        }
      }
      if (useAuthStore.getState().status === 'signed-in') {
        await auth.signOut();
        useToastStore.getState().push({
          variant: 'warning',
          title: 'Sua sessão expirou. Entre novamente.',
        });
      }
    }

    return Promise.reject(
      new ApiError(
        data?.code ?? 'UNKNOWN_ERROR',
        data?.message ?? error.message ?? 'Erro desconhecido.',
        status,
      ),
    );
  },
);

export function isApiError(err: unknown): err is ApiError {
  return err instanceof ApiError;
}

/** Message fit for a toast: the server's PT-BR text when there is one. */
export function errorMessage(err: unknown, fallback: string): string {
  return isApiError(err) && err.message ? err.message : fallback;
}
