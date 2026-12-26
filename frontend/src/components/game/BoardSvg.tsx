import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { CELL, CONTINENTS, TERRITORIES, VIEWBOX } from './map-data';
import { TerritoryNode, type TerritoryHighlight } from './TerritoryNode';
import type { ContinentSnapshot, CountrySnapshot, PlayerSnapshot } from '@/types/api';

interface Props {
  /** Snapshot country of each cell, keyed by cell key (see `matchCountries`). */
  cellCountries: Map<string, CountrySnapshot>;
  continents: ContinentSnapshot[];
  players: PlayerSnapshot[];
  viewerId: string | undefined;
  highlights: Map<string, TerritoryHighlight>;
  /** Cells where a tap does something right now. */
  interactiveCells: Set<string>;
  onTerritoryTap(cellKey: string): void;
}

/** Continent backdrops, computed once from the static cell positions. */
const BACKDROPS = CONTINENTS.map((continent) => {
  const cells = TERRITORIES.filter((t) => t.continent === continent.key);
  const xs = cells.map((t) => t.centroid.x);
  const ys = cells.map((t) => t.centroid.y);
  const x0 = Math.min(...xs) - CELL.width / 2 - 12;
  const x1 = Math.max(...xs) + CELL.width / 2 + 12;
  const y0 = Math.min(...ys) - CELL.height / 2 - 30;
  const y1 = Math.max(...ys) + CELL.height / 2 + 12;
  return { continent, x: x0, y: y0, width: x1 - x0, height: y1 - y0 };
});

export function BoardSvg({
  cellCountries,
  continents,
  players,
  viewerId,
  highlights,
  interactiveCells,
  onTerritoryTap,
}: Props) {
  const { t } = useTranslation();

  const playerById = useMemo(() => new Map(players.map((p) => [p.userId, p])), [players]);
  const continentByKey = useMemo(() => new Map(continents.map((c) => [c.key, c])), [continents]);

  return (
    <svg
      viewBox={`0 0 ${VIEWBOX.width} ${VIEWBOX.height}`}
      role="group"
      aria-label={t('match.board_aria')}
      data-testid="board"
      className="block h-full w-full select-none"
      preserveAspectRatio="xMidYMid meet"
    >
      <defs>
        <radialGradient id="oceanGradient" cx="50%" cy="50%" r="80%">
          <stop offset="0%" stopColor="#16283f" />
          <stop offset="100%" stopColor="#0c1420" />
        </radialGradient>
      </defs>
      <rect width={VIEWBOX.width} height={VIEWBOX.height} fill="url(#oceanGradient)" />

      {BACKDROPS.map(({ continent, x, y, width, height }) => {
        const live = continentByKey.get(continent.key);
        const owner = live?.ownerUserId ? playerById.get(live.ownerUserId) : undefined;
        const reward = live?.reward ?? continent.reward;
        return (
          <g key={continent.key} pointerEvents="none">
            <rect
              x={x}
              y={y}
              width={width}
              height={height}
              rx={22}
              fill={continent.tint}
              fillOpacity={0.1}
              stroke={continent.tint}
              strokeOpacity={owner ? 0.9 : 0.35}
              strokeWidth={owner ? 4 : 1.5}
            />
            <text
              x={x + width / 2}
              y={y + 21}
              textAnchor="middle"
              fontSize={17}
              fontWeight={700}
              letterSpacing={1}
              fill={continent.tint}
              className="select-none"
            >
              {`${continent.name.toUpperCase()} +${reward}`}
              {owner ? ` · ${owner.displayName}` : ''}
            </text>
          </g>
        );
      })}

      {TERRITORIES.map((geom) => {
        const country = cellCountries.get(geom.key);
        const owner = country?.ownerUserId ? playerById.get(country.ownerUserId) : undefined;
        const mine = !!viewerId && country?.ownerUserId === viewerId;
        const name = country?.name ?? geom.name;
        return (
          <TerritoryNode
            key={geom.key}
            geometry={geom}
            code={country?.code ?? geom.code}
            name={name}
            ownerColor={owner?.color ?? null}
            ariaLabel={
              country
                ? t(mine ? 'match.territory_aria_mine' : 'match.territory_aria', {
                    name,
                    owner: owner?.displayName ?? '—',
                    count: country.troops,
                  })
                : name
            }
            troops={country?.troops ?? 0}
            mine={mine}
            highlight={highlights.get(geom.key) ?? 'none'}
            interactive={interactiveCells.has(geom.key)}
            missing={!country}
            onTap={onTerritoryTap}
          />
        );
      })}
    </svg>
  );
}
