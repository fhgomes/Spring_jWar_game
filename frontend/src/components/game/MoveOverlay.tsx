import type { CSSProperties, ReactNode } from 'react';
import type { ReplayStep } from '@/hooks/useMatchReplay';
import { TERRITORY_BY_KEY, VIEWBOX } from './map-data';

interface Point {
  x: number;
  y: number;
}
interface Box extends Point {
  width: number;
  height: number;
}

const PAD = 14;
const ATTACK = '#ef4444';
const MOVE = '#22c55e';

const boxes = new Map<string, Box>();
/** Bounding box of a territory. The outlines only have absolute points (`x y` pairs). */
function territoryBox(key: string): Box {
  let box = boxes.get(key);
  if (!box) {
    const numbers = (TERRITORY_BY_KEY[key].pathD.match(/-?\d+(\.\d+)?/g) ?? []).map(Number);
    const xs = numbers.filter((_, i) => i % 2 === 0);
    const ys = numbers.filter((_, i) => i % 2 === 1);
    box = around([
      { x: Math.min(...xs), y: Math.min(...ys) },
      { x: Math.max(...xs), y: Math.max(...ys) },
    ]);
    boxes.set(key, box);
  }
  return box;
}

function around(points: Point[]): Box {
  const x = Math.min(...points.map((p) => p.x)) - PAD;
  const y = Math.min(...points.map((p) => p.y)) - PAD;
  return {
    x,
    y,
    width: Math.max(...points.map((p) => p.x)) + PAD - x,
    height: Math.max(...points.map((p) => p.y)) + PAD - y,
  };
}

const percent = (value: number, total: number) => `${(value / total) * 100}%`;

function place(box: Box): CSSProperties {
  return {
    left: percent(box.x, VIEWBOX.width),
    top: percent(box.y, VIEWBOX.height),
    width: percent(box.width, VIEWBOX.width),
    height: percent(box.height, VIEWBOX.height),
  };
}

/** A small drawing of its own over the board: only this piece is repainted, never the map. */
function Patch({ box, className, children }: { box: Box; className?: string; children: ReactNode }) {
  return (
    <svg
      viewBox={`${box.x} ${box.y} ${box.width} ${box.height}`}
      className={`absolute overflow-visible ${className ?? ''}`}
      style={place(box)}
      aria-hidden="true"
    >
      {children}
    </svg>
  );
}

function Flash({ cellKey, color }: { cellKey: string; color: string }) {
  return (
    <Patch box={territoryBox(cellKey)} className="replay-flash">
      <path
        d={TERRITORY_BY_KEY[cellKey].pathD}
        fill={color}
        fillOpacity={0.6}
        stroke="#ffffff"
        strokeWidth={4}
        strokeLinejoin="round"
      />
    </Patch>
  );
}

function Label({ at, color, children }: { at: Point; color: string; children: ReactNode }) {
  return (
    <span
      className="replay-pop absolute rounded-full border-2 border-white px-2 text-lg font-extrabold leading-6 tabular-nums text-white"
      style={{
        left: percent(at.x, VIEWBOX.width),
        top: percent(at.y, VIEWBOX.height),
        backgroundColor: color,
      }}
    >
      {children}
    </span>
  );
}

/** Two borders of the board touch (Alaska and Vladivostok): the way between them leaves by one side. */
function segments(from: Point, to: Point): [Point, Point][] {
  const width = VIEWBOX.width;
  if (Math.abs(to.x - from.x) < width / 2) return [[from, to]];
  const shift = to.x > from.x ? -width : width;
  return [
    [from, { x: to.x + shift, y: to.y }],
    [{ x: from.x - shift, y: from.y }, to],
  ];
}

function Arrow({ from, to, color }: { from: Point; to: Point; color: string }) {
  const dx = to.x - from.x;
  const dy = to.y - from.y;
  const length = Math.hypot(dx, dy) || 1;
  const unit = { x: dx / length, y: dy / length };
  // From the edge of one army counter to the edge of the other, bent a little.
  const gap = Math.min(19, length / 4);
  const start = { x: from.x + unit.x * gap, y: from.y + unit.y * gap };
  const tip = { x: to.x - unit.x * gap, y: to.y - unit.y * gap };
  const bend = Math.min(30, length * 0.16);
  const middle = { x: (start.x + tip.x) / 2 + unit.y * bend, y: (start.y + tip.y) / 2 - unit.x * bend };
  const inLength = Math.hypot(tip.x - middle.x, tip.y - middle.y) || 1;
  const aim = { x: (tip.x - middle.x) / inLength, y: (tip.y - middle.y) / inLength };
  const neck = { x: tip.x - aim.x * 13, y: tip.y - aim.y * 13 };
  const line = `M${start.x} ${start.y}Q${middle.x} ${middle.y} ${neck.x} ${neck.y}`;
  const head = `M${tip.x} ${tip.y}L${neck.x - aim.y * 10} ${neck.y + aim.x * 10}L${neck.x + aim.y * 10} ${neck.y - aim.x * 10}Z`;

  return (
    <Patch box={around([start, middle, tip])} className="replay-layer">
      <path d={line} pathLength={1} className="replay-arrow" fill="none" stroke="#ffffff" strokeWidth={10} />
      <path d={line} pathLength={1} className="replay-arrow" fill="none" stroke={color} strokeWidth={6} />
      <path d={head} className="replay-head" fill={color} stroke="#ffffff" strokeWidth={2} strokeLinejoin="round" />
    </Patch>
  );
}

interface Props {
  step: ReplayStep;
  /** Cells of the board the move happens on. */
  sourceKey: string | null;
  targetKey: string | null;
  /** Colour of the army that is playing. */
  color: string;
}

/**
 * The move of another player drawn over the board: a territory lights up when it gets
 * armies, an arrow goes from where an attack or a move leaves to where it arrives, and the
 * losses pop up over the armies that had them.
 *
 * Every piece plays once and stands still: the board under it is not repainted.
 */
export function MoveOverlay({ step, sourceKey, targetKey, color }: Props) {
  const { move, done } = step;
  const source = sourceKey ? TERRITORY_BY_KEY[sourceKey].centroid : null;
  const target = targetKey ? TERRITORY_BY_KEY[targetKey].centroid : null;
  const beside = (p: Point): Point => ({ x: p.x + 32, y: p.y + 14 });
  const attack = move.type === 'ATTACK' ? move.attack : undefined;

  return (
    <div
      className="pointer-events-none absolute inset-0"
      data-testid="move-overlay"
      data-move-type={move.type}
      data-move-seq={move.seq}
    >
      {move.type === 'PLACE' && done && targetKey && target && (
        <>
          <Flash key={`flash-${move.seq}`} cellKey={targetKey} color={color} />
          <Label key={`qty-${move.seq}`} at={beside(target)} color="#15803d">+{move.qty}</Label>
        </>
      )}
      {source &&
        target &&
        segments(source, target).map(([from, to], index) => (
          <Arrow key={`arrow-${move.seq}-${index}`} from={from} to={to} color={attack ? ATTACK : MOVE} />
        ))}
      {attack && done && targetKey && attack.conquered && (
        <Flash key={`won-${move.seq}`} cellKey={targetKey} color={color} />
      )}
      {attack && done && source && attack.srcCountryLoss > 0 && (
        <Label key={`src-${move.seq}`} at={beside(source)} color="#b91c1c">−{attack.srcCountryLoss}</Label>
      )}
      {attack && done && target && attack.targetCountryLoss > 0 && (
        <Label key={`tgt-${move.seq}`} at={beside(target)} color="#b91c1c">−{attack.targetCountryLoss}</Label>
      )}
      {!attack && source && target && done && (
        <Label key={`in-${move.seq}`} at={beside(target)} color="#15803d">+{move.qty}</Label>
      )}
    </div>
  );
}
