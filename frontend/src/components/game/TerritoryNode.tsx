import { memo } from 'react';
import { cn } from '@/lib/utils';
import { armyHex, armyTextHex } from '@/types/game';
import { CELL } from './map-data';
import type { ArmyColor } from '@/types/api';
import type { TerritoryGeometry } from '@/types/game';

export type TerritoryHighlight = 'none' | 'selected' | 'attack-target' | 'move-target' | 'dimmed';

interface Props {
  geometry: TerritoryGeometry;
  /** Code the server knows this territory by (falls back to the geometry code). */
  code: number;
  /** PT-BR name from the snapshot (falls back to the geometry name). */
  name: string;
  ownerColor: ArmyColor | null;
  ownerName: string | null;
  troops: number;
  /** Owned by the viewer. */
  mine: boolean;
  highlight: TerritoryHighlight;
  /** A tap does something right now. */
  interactive: boolean;
  /** Not in the snapshot at all. */
  missing: boolean;
  onTap(cellKey: string): void;
}

/** Splits long two-word names ("África do Sul") into two lines. */
function nameLines(name: string): string[] {
  if (name.length <= 10 || !name.includes(' ')) return [name];
  const words = name.split(' ');
  let best = 1;
  let bestDiff = Infinity;
  for (let i = 1; i < words.length; i += 1) {
    const diff = Math.abs(words.slice(0, i).join(' ').length - words.slice(i).join(' ').length);
    if (diff < bestDiff) {
      bestDiff = diff;
      best = i;
    }
  }
  return [words.slice(0, best).join(' '), words.slice(best).join(' ')];
}

const OUTLINE: Record<Exclude<TerritoryHighlight, 'none' | 'dimmed'>, string> = {
  selected: '#fde047',
  'attack-target': '#f87171',
  'move-target': '#4ade80',
};

function TerritoryNodeImpl({
  geometry,
  code,
  name,
  ownerColor,
  ownerName,
  troops,
  mine,
  highlight,
  interactive,
  missing,
  onTap,
}: Props) {
  const { x, y } = geometry.centroid;
  const lines = nameLines(name);
  const isTarget = highlight === 'attack-target' || highlight === 'move-target';
  const badgeY = y + 14;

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
        (highlight === 'dimmed' || missing) && 'opacity-40',
      )}
      onClick={() => onTap(geometry.key)}
      role="button"
      tabIndex={interactive ? 0 : -1}
      aria-disabled={!interactive || undefined}
      aria-label={
        missing ? name : `${name}, ${ownerName ?? '—'}, ${troops}${mine ? ' (seu)' : ''}`
      }
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onTap(geometry.key);
        }
      }}
    >
      {/* Forgiving tap area: slightly larger than the cell itself. */}
      <rect
        x={x - CELL.width / 2 - 2}
        y={y - CELL.height / 2 - 4}
        width={CELL.width + 4}
        height={CELL.height + 8}
        fill="transparent"
      />
      <path
        d={geometry.pathD}
        fill={armyHex(ownerColor)}
        fillOpacity={mine ? 0.7 : 0.5}
        stroke={mine ? '#ffffff' : '#0f0d08'}
        strokeWidth={mine ? 4 : 1.5}
        strokeLinejoin="round"
      />
      {highlight === 'selected' && (
        <path
          d={geometry.pathD}
          fill="none"
          stroke={OUTLINE.selected}
          strokeWidth={7}
          strokeLinejoin="round"
          pointerEvents="none"
        />
      )}
      {isTarget && (
        <path
          d={geometry.pathD}
          fill={OUTLINE[highlight]}
          fillOpacity={0.18}
          stroke={OUTLINE[highlight]}
          strokeWidth={6}
          strokeDasharray="12 7"
          strokeLinejoin="round"
          pointerEvents="none"
          className="territory-march"
        />
      )}

      <text
        textAnchor="middle"
        fontSize={14}
        fontWeight={600}
        fill="#ffffff"
        stroke="#0f0d08"
        strokeWidth={3.5}
        paintOrder="stroke"
        pointerEvents="none"
        className="select-none"
      >
        {lines.map((line, i) => (
          <tspan key={line} x={x} y={y - (lines.length === 2 ? 22 : 16) + i * 14}>
            {line}
          </tspan>
        ))}
      </text>

      {!missing && (
        <g pointerEvents="none">
          <circle
            cx={x}
            cy={badgeY}
            r={17}
            fill={armyHex(ownerColor)}
            stroke={mine ? '#ffffff' : '#0f0d08'}
            strokeWidth={mine ? 3 : 2}
          />
          <text
            x={x}
            y={badgeY + 7}
            textAnchor="middle"
            fontSize={troops > 99 ? 15 : 20}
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

export const TerritoryNode = memo(TerritoryNodeImpl);
