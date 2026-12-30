/**
 * Build-time configuration (specs/013-dev-playable/contract.md §1 and §2).
 *
 * `import.meta.env.BASE_URL` is Vite's `base`, which `vite.config.ts` derives
 * from `VITE_BASE_PATH`; it always starts and ends with a slash.
 */
export type AuthMode = 'guest' | 'firebase';

export const AUTH_MODE: AuthMode = import.meta.env.VITE_AUTH_MODE === 'guest' ? 'guest' : 'firebase';
export const IS_GUEST = AUTH_MODE === 'guest';

/** "/" or "/jwar/". */
export const BASE_PATH: string = import.meta.env.BASE_URL;

/** react-router `basename`: "/" or "/jwar" (no trailing slash). */
export const ROUTER_BASENAME: string = BASE_PATH === '/' ? '/' : BASE_PATH.replace(/\/$/, '');

/** REST base: `${BASE}api`. */
export const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL ?? `${BASE_PATH}api`;

/** STOMP endpoint: `ws(s)://<host>${BASE}ws`. */
export function wsUrl(): string {
  const override = import.meta.env.VITE_WS_BASE_URL;
  if (override) return override;
  const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws';
  return `${scheme}://${window.location.host}${BASE_PATH}ws`;
}
