import { memo } from 'react';
import { cn } from '@/lib/utils';
import { armyHex, armyTextHex } from '@/types/game';
import type { ArmyColor } from '@/types/api';
import type { TerritoryGeometry } from '@/types/game';

export type TerritoryHighlight = 'none' | 'selected' | 'attack-target' | 'move-target' | 'dimmed';

/** Radius of the army counter and of the tap area around it, in board units. */
export const BADGE_RADIUS = 15;
const TAP_RADIUS = 27;

const OUTLINE: Record<Exclude<TerritoryHighlight, 'none' | 'dimmed'>, string> = {
  selected: '#fde047',
  'attack-target': '#f87171',
  'move-target': '#4ade80',
};

interface ShapeProps {
  geometry: TerritoryGeometry;
  ownerColor: ArmyColor | null;
  /** Owned by the viewer. */
  mine: boolean;
  /** Dimmed: not a valid choice right now, or not in the snapshot at all. */
  faded: boolean;
  /** A tap does something right now. */
  interactive: boolean;
  onTap(cellKey: string): void;
}

/**
 * The land of a territory, painted with the colour of the army that holds it.
 * The viewer's own territories carry a white band along the inside of their
 * border; the groove between territories is drawn by the board, over all of them.
 */
function TerritoryShapeImpl({ geometry, ownerColor, mine, faded, interactive, onTap }: ShapeProps) {
  const clipId = `territory-clip-${geometry.key}`;
  return (
    <g className={cn('transition-opacity', faded && 'opacity-45')}>
      <path
        data-testid="territory-shape"
        data-key={geometry.key}
        d={geometry.pathD}
        fill={armyHex(ownerColor)}
        className={cn(interactive && 'cursor-pointer')}
        onClick={() => onTap(geometry.key)}
      />
      {mine && (
        <>
          <clipPath id={clipId}>
            <path d={geometry.pathD} />
          </clipPath>
          <path
            d={geometry.pathD}
            fill="none"
            stroke="#ffffff"
            strokeOpacity={0.92}
            strokeWidth={9}
            strokeLinejoin="round"
            clipPath={`url(#${clipId})`}
            pointerEvents="none"
          />
        </>
      )}
    </g>
  );
}

export const TerritoryShape = memo(TerritoryShapeImpl);

/** Outline drawn over every territory, so that a neighbour never hides it. */
export function TerritoryOutline({
  geometry,
  highlight,
}: {
  geometry: TerritoryGeometry;
  highlight: TerritoryHighlight;
}) {
  if (highlight === 'selected') {
    return (
      <path
        d={geometry.pathD}
        fill="none"
        stroke={OUTLINE.selected}
        strokeWidth={5}
        strokeLinejoin="round"
        pointerEvents="none"
      />
    );
  }
  if (highlight === 'attack-target' || highlight === 'move-target') {
    return (
      <path
        d={geometry.pathD}
        fill={OUTLINE[highlight]}
        fillOpacity={0.22}
        stroke={OUTLINE[highlight]}
        strokeWidth={4.5}
        strokeDasharray="10 6"
        strokeLinejoin="round"
        pointerEvents="none"
        className="territory-march"
      />
    );
  }
  return null;
}

interface BadgeProps {
  geometry: TerritoryGeometry;
  /** Code the server knows this territory by (falls back to the geometry code). */
  code: number;
  /** PT-BR name from the snapshot (falls back to the geometry name). */
  name: string;
  ownerColor: ArmyColor | null;
  /** Accessible description: name, owner, troops. */
  ariaLabel: string;
  troops: number;
  mine: boolean;
  highlight: TerritoryHighlight;
  interactive: boolean;
  /** Not in the snapshot at all. */
  missing: boolean;
  onTap(cellKey: string): void;
}

/**
 * Name and army counter of a territory. This is the element a player aims at:
 * it carries the state of the territory and a tap area of its own, because
 * some territories are thin strips of land.
 */
function TerritoryBadgeImpl({
  geometry,
  code,
  name,
  ownerColor,
  ariaLabel,
  troops,
  mine,
  highlight,
  interactive,
  missing,
  onTap,
}: BadgeProps) {
  const { x, y } = geometry.centroid;
  const ring = highlight === 'none' || highlight === 'dimmed' ? null : OUTLINE[highlight];

  return (
    <g
      data-testid="territory"
      data-code={code}
      data-key={geometry.key}
      data-mine={mine ? 'true' : 'false'}
      data-highlight={highlight}
      data-troops={troops}
      className={cn(
        'outline-none transition-opacity',
        interactive && 'cursor-pointer',
        (highlight === 'dimmed' || missing) && 'opacity-45',
      )}
      onClick={() => onTap(geometry.key)}
      role="button"
      tabIndex={interactive ? 0 : -1}
      aria-disabled={!interactive || undefined}
      aria-label={ariaLabel}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onTap(geometry.key);
        }
      }}
    >
      <circle cx={x} cy={y} r={TAP_RADIUS} fill="transparent" />
      <text
        x={x}
        y={y - BADGE_RADIUS - 5}
        textAnchor="middle"
        fontSize={12.5}
        fontWeight={700}
        fill="#ffffff"
        stroke="#14110a"
        strokeWidth={3.2}
        paintOrder="stroke"
        pointerEvents="none"
        className="select-none"
      >
        {name}
      </text>

      {!missing && (
        <g pointerEvents="none">
          {ring && <circle cx={x} cy={y} r={BADGE_RADIUS + 4.5} fill="none" stroke={ring} strokeWidth={3} />}
          {/* A game piece: its shadow on the board, the piece, the shine on top. */}
          <circle cx={x + 1.5} cy={y + 3} r={BADGE_RADIUS + 1} fill="#020617" fillOpacity={0.55} />
          <circle
            cx={x}
            cy={y}
            r={BADGE_RADIUS}
            fill={armyHex(ownerColor)}
            stroke={mine ? '#ffffff' : '#14110a'}
            strokeWidth={mine ? 2.6 : 2}
          />
          <ellipse cx={x} cy={y - 6.5} rx={9.5} ry={5} fill="#ffffff" fillOpacity={0.24} />
          <text
            x={x}
            y={y + 6}
            textAnchor="middle"
            fontSize={troops > 99 ? 13 : 17}
            fontWeight={800}
            fill={armyTextHex(ownerColor)}
            className="select-none"
          >
            {troops}
          </text>
        </g>
      )}
    </g>
  );
}

export const TerritoryBadge = memo(TerritoryBadgeImpl);
