import { useCallback, useEffect, useLayoutEffect, useRef, useState, type ReactNode, type RefObject } from 'react';
import { useTranslation } from 'react-i18next';
import { Expand, Maximize2, Minus, Plus, Shrink } from 'lucide-react';
import { ALWAYS_FULLSCREEN } from '@/lib/install';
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
/** How close to the edge of the view (CSS px) a followed point may be. */
const FOLLOW_MARGIN = 56;

/**
 * Open sea around the board (CSS px): the edges scroll clear of the bars, of the screen
 * border and of the column of buttons on the right.
 */
interface Margin {
  x: number;
  y: number;
}
const MARGIN: Margin = { x: 56, y: 28 };
/** Whole board on a phone lying down: every pixel goes to the map. */
const TIGHT_MARGIN: Margin = { x: 10, y: 8 };
/** From the middle of an army counter to the panel next to it (board units). */
const FLOATING_GAP = 30;
const SEA = 'linear-gradient(#14508a, #0f4379 55%, #0b3360)';

interface Size {
  width: number;
  height: number;
}

/**
 * Scale at which the whole board fits the container — a hair under the exact
 * ratio, so rounding never leaves a one-pixel scrollbar.
 */
function fitScale(size: Size, margin: Margin): number {
  const width = Math.max(1, size.width - 2 * margin.x);
  const height = Math.max(1, size.height - 2 * margin.y);
  return Math.min(width / VIEWBOX.width, height / VIEWBOX.height) * 0.998;
}

/**
 * Default scale: the whole board when that is still comfortable to tap
 * (desktop, tablets); otherwise fill the longer axis of the container, so a
 * phone only has to pan along one axis, within comfortable bounds.
 */
function defaultScale(size: Size, margin: Margin): number {
  const fit = fitScale(size, margin);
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
  /**
   * Board points where something is happening. They are brought into view when they are out
   * of it; when there is nothing left to follow, the view goes back to where it was.
   */
  follow?: { x: number; y: number }[] | null;
  /** Opens with the whole board in view, however small, instead of at a scale made for tapping. */
  startWhole?: boolean;
  /** Panel laid over the board next to a point of it. */
  floating?: { point: { x: number; y: number }; content: ReactNode } | null;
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
export function BoardViewport({ children, initialFocus, top, bottom, follow, startWhole = false, floating }: Props) {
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
    if (document.fullscreenElement) {
      void document.exitFullscreen().catch(() => undefined);
      return;
    }
    // The board is wide: lying down, a phone shows all of it. Browsers only let a page turn
    // the screen while it is in full screen, and give it back when it leaves.
    const orientation = screen.orientation as
      | (ScreenOrientation & { lock?: (to: 'landscape') => Promise<void> })
      | undefined;
    void document.documentElement
      .requestFullscreen()
      .then(() => orientation?.lock?.('landscape'))
      .catch(() => undefined);
  };

  const margin = startWhole ? TIGHT_MARGIN : MARGIN;
  const fit = size ? fitScale(size, margin) : 1;
  const minScale = Math.min(fit, MIN_COMFORT_SCALE);
  const scale = size ? clamp(userScale ?? (startWhole ? fit : defaultScale(size, margin)), minScale, MAX_SCALE) : 1;

  const centreOn = useCallback((point: { x: number; y: number }, atScale: number) => {
    const el = scrollerRef.current;
    if (!el) return;
    // The middle of the view is the middle of what the bars leave uncovered.
    const clear = el.clientHeight - insetsRef.current.top - insetsRef.current.bottom;
    el.scrollLeft = margin.x + point.x * atScale - el.clientWidth / 2;
    el.scrollTop = margin.y + point.y * atScale - clear / 2;
  }, [margin]);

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

  // Follow the moves of the others, unless the player took hold of the map meanwhile.
  const home = useRef<{ left: number; top: number } | null>(null);
  const heldByHand = useRef(false);
  /** On the way back to where the view was, until about this time. */
  const goingHome = useRef<{ left: number; top: number; until: number } | null>(null);
  useEffect(() => {
    const el = scrollerRef.current;
    if (!el || !didInitialCentre.current) return;
    if (!follow) {
      if (home.current && !heldByHand.current) {
        goingHome.current = { ...home.current, until: performance.now() + 700 };
      }
      if (goingHome.current && performance.now() < goingHome.current.until) {
        const { left, top: y } = goingHome.current;
        el.scrollTo({ left, top: y, behavior: 'smooth' });
      }
      home.current = null;
      heldByHand.current = false;
      return;
    }
    goingHome.current = null;
    home.current ??= { left: el.scrollLeft, top: el.scrollTop };
    // Something with no place on the board (an exchange of cards) moves nothing.
    if (heldByHand.current || follow.length === 0) return;
    const clear = el.clientHeight - insetsRef.current.top - insetsRef.current.bottom;
    const inView = (p: { x: number; y: number }) => {
      const x = margin.x + p.x * scale - el.scrollLeft;
      const y = margin.y + p.y * scale - el.scrollTop;
      return x > FOLLOW_MARGIN && x < el.clientWidth - FOLLOW_MARGIN && y > FOLLOW_MARGIN && y < clear - FOLLOW_MARGIN;
    };
    if (follow.every(inView)) return;
    // Both ends of the move when they fit together, otherwise where it arrives.
    const xs = follow.map((p) => p.x);
    const ys = follow.map((p) => p.y);
    const fits =
      (Math.max(...xs) - Math.min(...xs)) * scale < el.clientWidth - 2 * FOLLOW_MARGIN &&
      (Math.max(...ys) - Math.min(...ys)) * scale < clear - 2 * FOLLOW_MARGIN;
    const arrival = follow[follow.length - 1];
    const x = fits ? (Math.max(...xs) + Math.min(...xs)) / 2 : arrival.x;
    const y = fits ? (Math.max(...ys) + Math.min(...ys)) / 2 : arrival.y;
    el.scrollTo({
      left: margin.x + x * scale - el.clientWidth / 2,
      top: margin.y + y * scale - clear / 2,
      behavior: 'smooth',
    });
    // The bar at the bottom changes height together with the first move and with the end of the
    // last one, and that stops a scroll on its way: start it again. A zoom, on the other hand,
    // keeps its own centre.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [follow, insets.bottom]);

  const holdByHand = () => {
    if (home.current) heldByHand.current = true;
    goingHome.current = null;
  };

  const zoomTo = (next: number) => {
    const el = scrollerRef.current;
    if (!el || !size) return;
    const clear = el.clientHeight - insetsRef.current.top - insetsRef.current.bottom;
    pendingCentre.current = {
      x: (el.scrollLeft + el.clientWidth / 2 - margin.x) / scale,
      y: (el.scrollTop + clear / 2 - margin.y) / scale,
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
        className="absolute inset-0 flex overflow-auto overscroll-contain bg-[#0f4379]"
        onTouchMove={holdByHand}
        onWheel={holdByHand}
        style={{ touchAction: 'pan-x pan-y', WebkitOverflowScrolling: 'touch' }}
      >
        <div
          className="m-auto shrink-0"
          style={{
            padding: `${insets.top + margin.y}px ${margin.x}px ${insets.bottom + margin.y}px`,
            background: SEA,
          }}
        >
          <div className="relative" style={{ width: VIEWBOX.width * scale, height: VIEWBOX.height * scale }}>
            {size && children}
            {size && floating && (
              <FloatingPanel
                scroller={scrollerRef}
                left={floating.point.x * scale}
                top={floating.point.y * scale}
                gap={FLOATING_GAP * scale}
              >
                {floating.content}
              </FloatingPanel>
            )}
          </div>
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
        {!ALWAYS_FULLSCREEN && document.fullscreenEnabled && (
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
          onClick={() => zoomTo(atFit && size ? Math.max(defaultScale(size, margin), MIN_COMFORT_SCALE) : fit)}
        >
          <Maximize2 className="h-5 w-5" aria-hidden="true" />
        </ZoomButton>
      </div>
    </div>
  );
}

/**
 * Under the point, or over it when there is no room, and always whole inside what is in view
 * when it opens. It belongs to the board: it scrolls with it.
 */
function FloatingPanel({
  scroller,
  left,
  top,
  gap,
  children,
}: {
  scroller: RefObject<HTMLDivElement>;
  left: number;
  top: number;
  gap: number;
  children: ReactNode;
}) {
  const ref = useRef<HTMLDivElement>(null);
  const [spot, setSpot] = useState<{ left: number; top: number } | null>(null);

  useLayoutEffect(() => {
    const panel = ref.current;
    const board = panel?.parentElement;
    const view = scroller.current?.getBoundingClientRect();
    if (!panel || !board || !view) return;
    const origin = board.getBoundingClientRect();
    const edge = 8;
    const { offsetWidth: width, offsetHeight: height } = panel;
    const minX = view.left - origin.left + edge;
    const maxX = view.right - origin.left - width - edge;
    const minY = view.top - origin.top + edge;
    const maxY = view.bottom - origin.top - height - edge;
    const under = top + gap;
    setSpot({
      left: clamp(left - width / 2, minX, Math.max(minX, maxX)),
      top: clamp(under <= maxY ? under : top - gap * 1.4 - height, minY, Math.max(minY, maxY)),
    });
  }, [scroller, left, top, gap]);

  return (
    <div
      ref={ref}
      data-testid="floating-panel"
      className="absolute z-10 w-max rounded-lg border border-table-500 bg-table-950/95 p-1.5 shadow-strong"
      style={spot ?? { left: 0, top: 0, visibility: 'hidden' }}
    >
      {children}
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
