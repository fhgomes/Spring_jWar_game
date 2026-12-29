import { useSyncExternalStore } from 'react';

/** Chrome, Edge and Samsung Internet: the browser's own "install this app" question, kept for our button. */
interface InstallPromptEvent extends Event {
  prompt(): Promise<void>;
  readonly userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

/**
 * How this browser installs the game: `prompt` through our button, `ios` by hand in the share
 * menu, `none` when it is installed already or cannot be.
 */
export type InstallWay = 'prompt' | 'ios' | 'none';

const DISMISSED_KEY = 'jwar.install-dismissed';

// Read once, as the page opens: later on `display-mode: fullscreen` is also true for a page that
// only entered full screen.
const OPENED_FULLSCREEN = window.matchMedia('(display-mode: fullscreen)').matches;
const OPENED_AS_APP =
  OPENED_FULLSCREEN ||
  window.matchMedia('(display-mode: standalone)').matches ||
  (navigator as Navigator & { standalone?: boolean }).standalone === true;

/** The installed game that already takes the whole screen has no use for a full screen button. */
export const ALWAYS_FULLSCREEN = OPENED_FULLSCREEN;

// An iPad says it is a Mac; no Mac has a touch screen.
const IS_IOS =
  /iPhone|iPad|iPod/.test(navigator.userAgent) ||
  (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1);

let promptEvent: InstallPromptEvent | null = null;
let dismissed = readDismissed();
const listeners = new Set<() => void>();

function readDismissed(): boolean {
  try {
    return localStorage.getItem(DISMISSED_KEY) === '1';
  } catch {
    return false;
  }
}

function changed() {
  listeners.forEach((listener) => listener());
}

// The browser asks once, soon after the page opens: this module is loaded by main.tsx.
window.addEventListener('beforeinstallprompt', (event) => {
  event.preventDefault();
  promptEvent = event as InstallPromptEvent;
  changed();
});
window.addEventListener('appinstalled', () => {
  promptEvent = null;
  changed();
});

function currentWay(): InstallWay {
  if (OPENED_AS_APP || dismissed) return 'none';
  if (promptEvent) return 'prompt';
  return IS_IOS ? 'ios' : 'none';
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useInstallWay(): InstallWay {
  return useSyncExternalStore(subscribe, currentWay);
}

export async function install(): Promise<void> {
  const event = promptEvent;
  if (!event) return;
  // The event answers only once; the browser sends another one if it is still possible.
  promptEvent = null;
  await event.prompt().catch(() => undefined);
  changed();
}

export function dismissInstall(): void {
  dismissed = true;
  try {
    localStorage.setItem(DISMISSED_KEY, '1');
  } catch {
    // Private window: the notice comes back next time.
  }
  changed();
}
