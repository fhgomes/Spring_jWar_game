import { memo } from 'react';

/**
 * Drawings that make the board a place: a compass rose, ships and sea creatures
 * on the water, a small landmark on the larger territories. None of them takes
 * a tap, and all of them are original line art.
 */

const INK = '#0b1220';

interface Spot {
  x: number;
  y: number;
  /** Size relative to the 24-unit box each drawing is made in. */
  scale?: number;
}

function at({ x, y, scale = 1 }: Spot): string {
  return `translate(${x} ${y}) scale(${scale})`;
}

function CompassRose({ x, y, scale }: Spot) {
  const points = [0, 45, 90, 135, 180, 225, 270, 315];
  return (
    <g transform={at({ x, y, scale })}>
      <circle r={30} fill="#0b1220" fillOpacity={0.35} stroke="#e2e8f0" strokeOpacity={0.55} strokeWidth={1.2} />
      <circle r={24} fill="none" stroke="#e2e8f0" strokeOpacity={0.35} strokeWidth={0.8} strokeDasharray="1.5 3" />
      {points.map((angle) => {
        const long = angle % 90 === 0;
        const reach = long ? 38 : 21;
        const half = long ? 5.5 : 4;
        return (
          <g key={angle} transform={`rotate(${angle})`}>
            <path d={`M0 ${-reach}L${half} 0L0 0Z`} fill="#f8fafc" fillOpacity={0.92} />
            <path d={`M0 ${-reach}L${-half} 0L0 0Z`} fill={angle === 0 ? '#ef4444' : '#94a3b8'} fillOpacity={0.92} />
          </g>
        );
      })}
      <circle r={3} fill="#fde047" stroke={INK} strokeWidth={0.8} />
      <text
        y={-43}
        textAnchor="middle"
        fontSize={13}
        fontWeight={800}
        fill="#f8fafc"
        stroke={INK}
        strokeWidth={2.4}
        paintOrder="stroke"
      >
        N
      </text>
    </g>
  );
}

function Ripples({ width }: { width: number }) {
  const half = width / 2;
  return (
    <path
      d={`M${-half} 12q${half / 4} -3 ${half / 2} 0t${half / 2} 0t${half / 2} 0t${half / 2} 0`}
      fill="none"
      stroke="#e0f2fe"
      strokeOpacity={0.75}
      strokeWidth={1.3}
      strokeLinecap="round"
    />
  );
}

function Ship({ x, y, scale, flag }: Spot & { flag: string }) {
  return (
    <g transform={at({ x, y, scale })}>
      <g className="board-bob">
        <path d="M-5 4V-17M7 4V-12" stroke={INK} strokeWidth={1.4} strokeLinecap="round" />
        <path d="M-4 -15C4 -12 4 -4 -4 -1Z" fill="#f8fafc" stroke={INK} strokeWidth={1} strokeLinejoin="round" />
        <path d="M-6 -14C-14 -10 -14 -4 -6 -2Z" fill="#e2e8f0" stroke={INK} strokeWidth={1} strokeLinejoin="round" />
        <path d="M8 -11C14 -9 14 -3 8 -1Z" fill="#f8fafc" stroke={INK} strokeWidth={1} strokeLinejoin="round" />
        <path d="M-5 -17l6 -1.8l-6 -1.8Z" fill={flag} stroke={INK} strokeWidth={0.7} strokeLinejoin="round" />
        <path d="M-17 3H17L12 11H-12Z" fill="#a16207" stroke={INK} strokeWidth={1.1} strokeLinejoin="round" />
        <path d="M-15 6H15" stroke="#fde68a" strokeWidth={1} strokeOpacity={0.8} />
      </g>
      <Ripples width={40} />
    </g>
  );
}

function Whale({ x, y, scale }: Spot) {
  return (
    <g transform={at({ x, y, scale })}>
      <g className="board-spout">
        <path
          d="M-8 -9C-8 -15 -13 -16 -14 -12M-8 -9C-8 -15 -3 -16 -2 -12M-8 -9V-17"
          fill="none"
          stroke="#e0f2fe"
          strokeWidth={1.4}
          strokeLinecap="round"
        />
      </g>
      <g className="board-bob">
        <path
          d="M-17 3C-15 -8 4 -9 12 -2C15 -4 18 -7 21 -10C21 -4 20 0 15 3C8 8 -11 9 -17 3Z"
          fill="#64748b"
          stroke={INK}
          strokeWidth={1.1}
          strokeLinejoin="round"
        />
        <path d="M-16 4C-9 8 6 8 13 4C6 6 -8 6 -16 4Z" fill="#e2e8f0" />
        <circle cx={-10.5} cy={-0.5} r={1.1} fill={INK} />
      </g>
      <Ripples width={44} />
    </g>
  );
}

function SeaSerpent({ x, y, scale }: Spot) {
  const body = { fill: 'none', stroke: '#16a34a', strokeWidth: 5, strokeLinecap: 'round' as const };
  const outline = { fill: 'none', stroke: INK, strokeWidth: 7.2, strokeLinecap: 'round' as const };
  const humps = 'M-30 9C-30 2 -27 -2 -24 -4M-19 9A6.5 8 0 0 1 -6 9M-1 9A6.5 9 0 0 1 12 9M17 9C17 -4 19 -11 25 -12';
  return (
    <g transform={at({ x, y, scale })}>
      <g className="board-bob">
        <path d={humps} {...outline} />
        <path d={humps} {...body} />
        <ellipse cx={27} cy={-12.5} rx={5.2} ry={3.6} fill="#16a34a" stroke={INK} strokeWidth={1.1} />
        <circle cx={28.4} cy={-13.4} r={0.9} fill="#fef08a" />
        <path d="M32 -12l4 -1.2l-3.6 2.4" fill="none" stroke="#ef4444" strokeWidth={0.9} strokeLinecap="round" />
      </g>
      <Ripples width={70} />
    </g>
  );
}

function Cloud({ x, y, scale, slow }: Spot & { slow?: boolean }) {
  return (
    <g className={slow ? 'board-drift-slow' : 'board-drift'}>
      <g transform={at({ x, y, scale })} fill="#ffffff" fillOpacity={0.16}>
        <ellipse cx={0} cy={0} rx={34} ry={11} />
        <ellipse cx={-14} cy={-8} rx={15} ry={10} />
        <ellipse cx={8} cy={-11} rx={18} ry={13} />
        <ellipse cx={26} cy={-4} rx={12} ry={8} />
      </g>
    </g>
  );
}

/** Everything that floats: drawn over the sea, under the land. */
function SeaDecorImpl() {
  return (
    <g pointerEvents="none" data-testid="board-sea-decor">
      <CompassRose x={122} y={668} scale={1.05} />
      <Ship x={552} y={398} scale={1.25} flag="#ef4444" />
      <Ship x={1086} y={716} scale={1.1} flag="#fde047" />
      <Ship x={1496} y={520} scale={0.95} flag="#38bdf8" />
      <Whale x={246} y={604} scale={1.1} />
      <SeaSerpent x={640} y={836} scale={1} />
      <Whale x={1060} y={842} scale={0.85} />
    </g>
  );
}

export const SeaDecor = memo(SeaDecorImpl);

/** Clouds that cross the whole board, over the land as well. */
function SkyDecorImpl() {
  return (
    <g pointerEvents="none" data-testid="board-sky-decor">
      <Cloud x={-120} y={150} scale={1.5} />
      <Cloud x={-700} y={520} scale={1.9} slow />
      <Cloud x={-1100} y={300} scale={1.2} />
      <Cloud x={-1500} y={760} scale={1.6} slow />
    </g>
  );
}

export const SkyDecor = memo(SkyDecorImpl);

const LANDMARK_PATHS: Record<string, string> = {
  pine: 'M0 -11L6 -2H3L8 6H1.5V11H-1.5V6H-8L-3 -2H-6Z',
  palm:
    'M-1 11Q0 2 2 -4L4 -4Q2 3 2 11ZM3 -4Q-4 -10 -10 -5Q-4 -7 3 -4ZM3 -4Q10 -10 14 -3Q9 -6 3 -4Z' +
    'M3 -4Q-2 -12 -6 -12Q0 -9 3 -4ZM3 -4Q8 -13 12 -11Q7 -9 3 -4Z',
  pyramid: 'M-13 9L-4 -8L5 9ZM1 9L8 -3L14 9Z',
  igloo: 'M-11 8A11 11 0 0 1 11 8ZM-3 8V3.5A3 3 0 0 1 3 3.5V8Z',
  dome: 'M-5 10V0H5V10ZM0 -9C-9 -4 -6 0 -5 0H5C6 0 9 -4 0 -9ZM-0.7 -13H0.7V-9H-0.7Z',
  pagoda: 'M-9 10H9V6H-9ZM-13 6L0 1L13 6ZM-6 1H6V-3H-6ZM-10 -3L0 -8L10 -3ZM-0.7 -12H0.7V-8H-0.7Z',
  cactus:
    'M-2 11V-9A2 2 0 0 1 2 -9V11ZM2 2H6V-4A1.5 1.5 0 0 1 9 -4V5H2ZM-2 6H-9V0A1.5 1.5 0 0 1 -6 0V3H-2Z',
  skyline: 'M-11 10V1H-6V10ZM-5 10V-7H0V10ZM1 10V-2H5V10ZM6 10V-9L8 -12L10 -9V10Z',
  palace: 'M-10 10V3H10V10ZM0 -8C-7 -6 -6 1 -5 3H5C6 1 7 -6 0 -8ZM-12.7 10V-3H-11.3V10ZM11.3 10V-3H12.7V10Z',
  rock: 'M-13 8C-11 -2 -6 -5 0 -5C7 -5 11 -1 13 8Z',
  yurt: 'M-10 9V1L0 -7L10 1V9ZM-2 9V3H2V9Z',
  peaks: 'M-13 9L-4 -8L1 0L5 -5L13 9Z',
  dunes: 'M-14 8Q-7 -3 0 5Q6 -5 14 8Z',
};

/**
 * Which landmark each territory shows, and where, from its army counter. Only the
 * territories with room for one: the drawing stays on its own land, clear of every
 * name and counter.
 */
const LANDMARKS: { key: string; kind: keyof typeof LANDMARK_PATHS; dx: number; dy: number; scale?: number }[] = [
  { key: 'MAC', kind: 'pine', dx: 52, dy: -8 },
  { key: 'GRO', kind: 'igloo', dx: -14, dy: 34 },
  { key: 'VAN', kind: 'peaks', dx: -44, dy: 4 },
  { key: 'OTW', kind: 'pine', dx: -34, dy: 6 },
  { key: 'CAL', kind: 'cactus', dx: 40, dy: 6 },
  { key: 'NVA', kind: 'skyline', dx: 0, dy: -50 },
  { key: 'BRA', kind: 'palm', dx: -44, dy: -34 },
  { key: 'ARG', kind: 'peaks', dx: -18, dy: 50, scale: 0.8 },
  { key: 'ARL', kind: 'dunes', dx: 44, dy: 26 },
  { key: 'EGY', kind: 'pyramid', dx: 42, dy: 6, scale: 0.85 },
  { key: 'SUD', kind: 'palm', dx: 44, dy: 18 },
  { key: 'CON', kind: 'palm', dx: 28, dy: 34, scale: 0.9 },
  { key: 'ADS', kind: 'rock', dx: -34, dy: -2, scale: 0.8 },
  { key: 'MOS', kind: 'dome', dx: -52, dy: 22 },
  { key: 'SWD', kind: 'pine', dx: 46, dy: -54, scale: 0.85 },
  { key: 'OMK', kind: 'pine', dx: -30, dy: 28 },
  { key: 'DUD', kind: 'pine', dx: 28, dy: 34 },
  { key: 'SIB', kind: 'pine', dx: 60, dy: -4 },
  { key: 'VLD', kind: 'peaks', dx: -58, dy: 30, scale: 0.9 },
  { key: 'ARA', kind: 'yurt', dx: -30, dy: 38 },
  { key: 'CHI', kind: 'pagoda', dx: -52, dy: 16 },
  { key: 'IND', kind: 'palace', dx: -10, dy: 36, scale: 0.85 },
  { key: 'ORI', kind: 'dunes', dx: 10, dy: 50 },
  { key: 'AUS', kind: 'rock', dx: 40, dy: 34 },
];

interface LandDecorProps {
  /** Where the army counter of each territory sits, by territory key. */
  spots: Map<string, { x: number; y: number }>;
}

/** One small landmark on the larger territories, drawn over the land. */
function LandDecorImpl({ spots }: LandDecorProps) {
  return (
    <g pointerEvents="none" data-testid="board-land-decor">
      {LANDMARKS.map(({ key, kind, dx, dy, scale = 1 }) => {
        const spot = spots.get(key);
        if (!spot) return null;
        return (
          <path
            key={key}
            d={LANDMARK_PATHS[kind]}
            transform={at({ x: spot.x + dx, y: spot.y + dy, scale: scale * 1.3 })}
            fill="#f8fafc"
            fillOpacity={0.9}
            stroke={INK}
            strokeWidth={1.3}
            strokeLinejoin="round"
            paintOrder="stroke"
          />
        );
      })}
    </g>
  );
}

export const LandDecor = memo(LandDecorImpl);
