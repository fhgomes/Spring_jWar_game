/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** `guest` or `firebase` (default). Decided at build time. */
  readonly VITE_AUTH_MODE?: 'guest' | 'firebase';
  /** Base path with trailing slash, e.g. `/jwar/`. Default `/`. */
  readonly VITE_BASE_PATH?: string;
  readonly VITE_FIREBASE_API_KEY?: string;
  readonly VITE_FIREBASE_AUTH_DOMAIN?: string;
  readonly VITE_FIREBASE_PROJECT_ID?: string;
  readonly VITE_FIREBASE_STORAGE_BUCKET?: string;
  readonly VITE_FIREBASE_MESSAGING_SENDER_ID?: string;
  readonly VITE_FIREBASE_APP_ID?: string;
  readonly VITE_API_BASE_URL?: string;
  readonly VITE_WS_BASE_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
