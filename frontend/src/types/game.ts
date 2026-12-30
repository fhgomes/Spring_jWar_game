import type { ArmyColor } from './api';

/**
 * Static map metadata describing geometry (SVG centroids, polygon paths)
 * for the 42 territories of the WAR map. Lives in
 * `src/components/game/map-data.ts`; the type lives here.
 */
export interface TerritoryGeometry {
  /** Engine enum name — e.g., "BRA". */
  key: string;
  /** Engine numeric code. */
  code: number;
  /** Continent key — e.g., "AMS". */
  continent: ContinentKey;
  /** PT-BR name, used only when the snapshot has no such country. */
  name: string;
  /** Outline of the territory, as SVG path data. */
  pathD: string;
  /** Where the army counter sits, inside the territory. */
  centroid: { x: number; y: number };
}

export type ContinentKey = 'AMS' | 'AMN' | 'EUR' | 'AFR' | 'OCE' | 'ASI';

export interface ContinentMeta {
  key: ContinentKey;
  /** PT-BR display name. */
  name: string;
  /** Colour of the continent caption. */
  tint: string;
  /** Where the caption is written, out at sea. */
  caption: { x: number; y: number };
  /** Bonus troops when fully owned (the snapshot's `reward` wins when present). */
  reward: number;
}

/** The six engine colours (contract §3). */
export const ARMY_COLORS: readonly ArmyColor[] = ['RED', 'BLUE', 'GREEN', 'YELLOW', 'PURPLE', 'GRAY'];

export const ARMY_COLOR_HEX: Record<ArmyColor, string> = {
  RED: '#dc2626',
  BLUE: '#2563eb',
  GREEN: '#16a34a',
  YELLOW: '#eab308',
  PURPLE: '#9333ea',
  GRAY: '#3f444c',
};

/** Land nobody holds yet: a light gray no player has. */
const NEUTRAL_HEX = '#cbd0d8';

/** Fill for a player colour; tolerant of a missing or unknown value. */
export function armyHex(color: ArmyColor | null | undefined): string {
  return (color && ARMY_COLOR_HEX[color]) || NEUTRAL_HEX;
}

/** Text colour that stays readable on top of `armyHex(color)`. */
export function armyTextHex(color: ArmyColor | null | undefined): string {
  return color === 'YELLOW' || !color ? '#1a1810' : '#ffffff';
}
