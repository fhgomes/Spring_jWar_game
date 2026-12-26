import { useEffect, useState } from 'react';

/**
 * Layout of the match screen:
 *   - `short`    — landscape phone (e.g. 844 × 390): height is scarce, so the
 *                  contextual panel and the log sit beside the board;
 *   - `desktop`  — wide and tall enough for a permanent sidebar;
 *   - `portrait` — everything else (portrait phone, small tablet).
 *
 * Decided in JS, not CSS, so each control exists exactly once in the DOM.
 */
export type LayoutMode = 'portrait' | 'short' | 'desktop';

const SHORT_QUERY = '(max-height: 520px) and (orientation: landscape)';
const WIDE_QUERY = '(min-width: 1024px)';

function currentMode(): LayoutMode {
  if (window.matchMedia(SHORT_QUERY).matches) return 'short';
  return window.matchMedia(WIDE_QUERY).matches ? 'desktop' : 'portrait';
}

export function useLayoutMode(): LayoutMode {
  const [mode, setMode] = useState<LayoutMode>(currentMode);

  useEffect(() => {
    const queries = [window.matchMedia(SHORT_QUERY), window.matchMedia(WIDE_QUERY)];
    const update = () => setMode(currentMode());
    queries.forEach((q) => q.addEventListener('change', update));
    update();
    return () => queries.forEach((q) => q.removeEventListener('change', update));
  }, []);

  return mode;
}
