import { useCallback, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Expand, Maximize2, Minus, Plus, Shrink } from 'lucide-react';
import { clamp } from '@/lib/utils';
import { VIEWBOX } from './map-data';

/**
 * Smallest scale (CSS px per board unit) at which the army counters are still
 * comfortable to read and to tap: their tap area (54 units) is then 32 px.
 */
const MIN_COMFORT_SCALE = 0.6;
const MAX_DEFAULT_SCALE = 0.9;
const MAX_SCALE = 1.6;
const ZOOM_STEP = 1.25;

interface Size {
  width: number;
  height: number;
}

/**
 * Scale at which the whole board fits the container — a hair under the exact
 * ratio, so rounding never leaves a one-pixel scrollbar.
 */
function fitScale(size: Size): number {
  return Math.min(size.width / VIEWBOX.width, size.height / VIEWBOX.height) * 0.998;
}

/**
 * Default scale: the whole board when that is still comfortable to tap
 * (desktop, tablets); otherwise fill the longer axis of the container, so a
 * phone only has to pan along one axis, within comfortable bounds.
 */
function defaultScale(size: Size): number {
  const fit = fitScale(size);
  if (fit >= MIN_COMFORT_SCALE) return Math.min(fit, 1.2);
  const fill = Math.max(size.width / VIEWBOX.width, size.height / VIEWBOX.height);
  return clamp(fill, MIN_COMFORT_SCALE, MAX_DEFAULT_SCALE);
}

interface Props {
  children: ReactNode;
  /** Board point (viewBox units) to centre on when the board first appears. */
  initialFocus?: { x: number; y: number } | null;
  /**
   * Bars laid over the top and the bottom of the board instead of taking room
   * from it. The board scrolls clear of them, so nothing stays hidden.
   */
  top?: ReactNode;
  bottom?: ReactNode;
}

interface Insets {
  top: number;
  bottom: number;
}

const NO_INSETS: Insets = { top: 0, bottom: 0 };

/**
 * Pan/zoom container for the board. Panning is the browser's own touch
 * scrolling on both axes (`touch-action: pan-x pan-y`, so a tap is still a
 * click); zooming is done with the −/+ and "fit" buttons.
 */
export function BoardViewport({ children, initialFocus, top, bottom }: Props) {
  const { t } = useTranslation();
  const scrollerRef = useRef<HTMLDivElement>(null);
  const topRef = useRef<HTMLDivElement>(null);
  const bottomRef = useRef<HTMLDivElement>(null);
  const [size, setSize] = useState<Size | null>(null);
  /** Height of the bars over the board. */
  const [insets, setInsets] = useState<Insets>(NO_INSETS);
  const insetsRef = useRef<Insets>(NO_INSETS);
  const [fullscreen, setFullscreen] = useState(false);
  /** null = follow the default for the current container size. */
  const [userScale, setUserScale] = useState<number | null>(null);
  /** Board point to keep at the centre of the view after the next scale change. */
  const pendingCentre = useRef<{ x: number; y: number } | null>(null);
  const didInitialCentre = useRef(false);

  useEffect(() => {
    const el = scrollerRef.current;
    if (!el) return;
    const measure = () => {
      const next = {
        top: topRef.current?.offsetHeight ?? 0,
        bottom: bottomRef.current?.offsetHeight ?? 0,
      };
      insetsRef.current = next;
      setInsets((prev) => (prev.top === next.top && prev.bottom === next.bottom ? prev : next));
      setSize((prev) =>
        prev && prev.width === el.clientWidth && prev.height === el.clientHeight
          ? prev
          : { width: el.clientWidth, height: el.clientHeight },
      );
    };
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(el);
    if (topRef.current) observer.observe(topRef.current);
    if (bottomRef.current) observer.observe(bottomRef.current);
    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    const sync = () => setFullscreen(!!document.fullscreenElement);
    sync();
    document.addEventListener('fullscreenchange', sync);
    return () => document.removeEventListener('fullscreenchange', sync);
  }, []);

  const toggleFullscreen = () => {
    // Refused by the browser (no permission, not supported): the game goes on as it is.
    if (document.fullscreenElement) void document.exitFullscreen().catch(() => undefined);
    else void document.documentElement.requestFullscreen().catch(() => undefined);
  };

  const fit = size ? fitScale(size) : 1;
  const minScale = Math.min(fit, MIN_COMFORT_SCALE);
  const scale = size ? clamp(userScale ?? defaultScale(size), minScale, MAX_SCALE) : 1;

  const centreOn = useCallback((point: { x: number; y: number }, atScale: number) => {
    const el = scrollerRef.current;
    if (!el) return;
    // The middle of the view is the middle of what the bars leave uncovered.
    const clear = el.clientHeight - insetsRef.current.top - insetsRef.current.bottom;
    el.scrollLeft = point.x * atScale - el.clientWidth / 2;
    el.scrollTop = point.y * atScale - clear / 2;
  }, []);

  // First layout: centre on the viewer's territories (or the middle of the board).
  useLayoutEffect(() => {
    if (!size || didInitialCentre.current) return;
    didInitialCentre.current = true;
    centreOn(initialFocus ?? { x: VIEWBOX.width / 2, y: VIEWBOX.height / 2 }, scale);
  }, [size, scale, initialFocus, centreOn]);

  // The bar at the bottom grew or shrank (a panel opened or closed): move the board by as
  // much, so that what was just above the bar stays just above it.
  const lastBottom = useRef(0);
  useLayoutEffect(() => {
    const el = scrollerRef.current;
    if (el && didInitialCentre.current) el.scrollTop += insets.bottom - lastBottom.current;
    lastBottom.current = insets.bottom;
  }, [insets.bottom]);

  // After a zoom: keep the same board point in the middle of the view.
  useLayoutEffect(() => {
    if (!pendingCentre.current) return;
    centreOn(pendingCentre.current, scale);
    pendingCentre.current = null;
  }, [scale, centreOn]);

  const zoomTo = (next: number) => {
    const el = scrollerRef.current;
    if (!el || !size) return;
    const clear = el.clientHeight - insetsRef.current.top - insetsRef.current.bottom;
    pendingCentre.current = {
      x: (el.scrollLeft + el.clientWidth / 2) / scale,
      y: (el.scrollTop + clear / 2) / scale,
    };
    setUserScale(clamp(next, minScale, MAX_SCALE));
  };

  const atFit = Math.abs(scale - fit) < 0.005;

  return (
    <div className="relative min-h-0 flex-1 bg-[#0c1420]">
      <div
        ref={scrollerRef}
        data-testid="board-scroller"
        data-scale={scale.toFixed(3)}
        className="absolute inset-0 flex overflow-auto overscroll-contain"
        style={{ touchAction: 'pan-x pan-y', WebkitOverflowScrolling: 'touch' }}
      >
        <div className="m-auto shrink-0" style={{ paddingTop: insets.top, paddingBottom: insets.bottom }}>
          <div style={{ width: VIEWBOX.width * scale, height: VIEWBOX.height * scale }}>{size && children}</div>
        </div>
      </div>

      {top && (
        <div ref={topRef} data-testid="board-top" className="absolute inset-x-0 top-0 z-10">
          {top}
        </div>
      )}
      {bottom && (
        <div ref={bottomRef} data-testid="board-bottom" className="absolute inset-x-0 bottom-0 z-10">
          {bottom}
        </div>
      )}

      <div
        className="pointer-events-none absolute right-2 z-10 flex flex-col gap-1.5"
        style={{ bottom: insets.bottom + 8 }}
      >
        {typeof document !== 'undefined' && document.fullscreenEnabled && (
          <ZoomButton
            testId="fullscreen-toggle"
            label={fullscreen ? t('match.fullscreen_exit') : t('match.fullscreen_enter')}
            onClick={toggleFullscreen}
          >
            {fullscreen ? (
              <Shrink className="h-5 w-5" aria-hidden="true" />
            ) : (
              <Expand className="h-5 w-5" aria-hidden="true" />
            )}
          </ZoomButton>
        )}
        <ZoomButton
          testId="zoom-in"
          label={t('match.zoom_in')}
          disabled={scale >= MAX_SCALE - 0.005}
          onClick={() => zoomTo(scale * ZOOM_STEP)}
        >
          <Plus className="h-5 w-5" aria-hidden="true" />
        </ZoomButton>
        <ZoomButton
          testId="zoom-out"
          label={t('match.zoom_out')}
          disabled={scale <= minScale + 0.005}
          onClick={() => zoomTo(scale / ZOOM_STEP)}
        >
          <Minus className="h-5 w-5" aria-hidden="true" />
        </ZoomButton>
        <ZoomButton
          testId="zoom-fit"
          label={atFit ? t('match.zoom_default') : t('match.zoom_fit')}
          // Toggles between "whole map" and the comfortable default.
          onClick={() => zoomTo(atFit && size ? defaultScale(size) : fit)}
        >
          <Maximize2 className="h-5 w-5" aria-hidden="true" />
        </ZoomButton>
      </div>
    </div>
  );
}

function ZoomButton({
  testId,
  label,
  disabled,
  onClick,
  children,
}: {
  testId: string;
  label: string;
  disabled?: boolean;
  onClick(): void;
  children: ReactNode;
}) {
  return (
    <button
      type="button"
      data-testid={testId}
      aria-label={label}
      title={label}
      disabled={disabled}
      onClick={onClick}
      className="pointer-events-auto grid h-10 w-10 place-items-center rounded-full border border-table-600 bg-table-900/90 text-army-white shadow-soft transition-colors hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white disabled:opacity-40"
    >
      {children}
    </button>
  );
}
