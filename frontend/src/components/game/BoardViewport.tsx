import { useCallback, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Maximize2, Minus, Plus } from 'lucide-react';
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
}

/**
 * Pan/zoom container for the board. Panning is the browser's own touch
 * scrolling on both axes (`touch-action: pan-x pan-y`, so a tap is still a
 * click); zooming is done with the −/+ and "fit" buttons.
 */
export function BoardViewport({ children, initialFocus }: Props) {
  const { t } = useTranslation();
  const scrollerRef = useRef<HTMLDivElement>(null);
  const [size, setSize] = useState<Size | null>(null);
  /** null = follow the default for the current container size. */
  const [userScale, setUserScale] = useState<number | null>(null);
  /** Board point to keep at the centre of the view after the next scale change. */
  const pendingCentre = useRef<{ x: number; y: number } | null>(null);
  const didInitialCentre = useRef(false);

  useEffect(() => {
    const el = scrollerRef.current;
    if (!el) return;
    const measure = () =>
      setSize((prev) =>
        prev && prev.width === el.clientWidth && prev.height === el.clientHeight
          ? prev
          : { width: el.clientWidth, height: el.clientHeight },
      );
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  const fit = size ? fitScale(size) : 1;
  const minScale = Math.min(fit, MIN_COMFORT_SCALE);
  const scale = size ? clamp(userScale ?? defaultScale(size), minScale, MAX_SCALE) : 1;

  const centreOn = useCallback((point: { x: number; y: number }, atScale: number) => {
    const el = scrollerRef.current;
    if (!el) return;
    el.scrollLeft = point.x * atScale - el.clientWidth / 2;
    el.scrollTop = point.y * atScale - el.clientHeight / 2;
  }, []);

  // First layout: centre on the viewer's territories (or the middle of the board).
  useLayoutEffect(() => {
    if (!size || didInitialCentre.current) return;
    didInitialCentre.current = true;
    centreOn(initialFocus ?? { x: VIEWBOX.width / 2, y: VIEWBOX.height / 2 }, scale);
  }, [size, scale, initialFocus, centreOn]);

  // After a zoom: keep the same board point in the middle of the view.
  useLayoutEffect(() => {
    if (!pendingCentre.current) return;
    centreOn(pendingCentre.current, scale);
    pendingCentre.current = null;
  }, [scale, centreOn]);

  const zoomTo = (next: number) => {
    const el = scrollerRef.current;
    if (!el || !size) return;
    pendingCentre.current = {
      x: (el.scrollLeft + el.clientWidth / 2) / scale,
      y: (el.scrollTop + el.clientHeight / 2) / scale,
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
        <div
          className="m-auto shrink-0"
          style={{ width: VIEWBOX.width * scale, height: VIEWBOX.height * scale }}
        >
          {size && children}
        </div>
      </div>

      <div className="pointer-events-none absolute bottom-2 right-2 flex flex-col gap-1.5">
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
      className="pointer-events-auto grid h-11 w-11 place-items-center rounded-full border border-table-600 bg-table-900/90 text-army-white shadow-soft transition-colors hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-white disabled:opacity-40"
    >
      {children}
    </button>
  );
}
