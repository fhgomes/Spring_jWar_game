import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { CONTINENTS, TERRITORIES, VIEWBOX } from './map-data';
import { CONTINENT_SHAPES, SEA_ROUTES } from './map-geometry';
import {
  TerritoryBadge,
  TerritoryOutline,
  TerritoryShape,
  type TerritoryHighlight,
} from './TerritoryNode';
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

/** Parallels and meridians of the sea chart, one every `step` board units. */
function chartLines(step: number): string {
  const lines: string[] = [];
  for (let x = step; x < VIEWBOX.width; x += step) lines.push(`M${x} 0V${VIEWBOX.height}`);
  for (let y = step; y < VIEWBOX.height; y += step) lines.push(`M0 ${y}H${VIEWBOX.width}`);
  return lines.join('');
}

const CHART = chartLines(100);
const ALL_LAND = TERRITORIES.map((t) => t.pathD).join('');

/**
 * The board, bottom to top: sea, shadow of the land, coast of each continent,
 * borders across the sea, the territories, the outlines of the current choice
 * and, over everything, names and army counters.
 */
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

  const cells = TERRITORIES.map((geom) => {
    const country = cellCountries.get(geom.key);
    const owner = country?.ownerUserId ? playerById.get(country.ownerUserId) : undefined;
    return {
      geom,
      country,
      owner,
      mine: !!viewerId && country?.ownerUserId === viewerId,
      highlight: highlights.get(geom.key) ?? ('none' as TerritoryHighlight),
    };
  });
  // The viewer's territories go last, so that no neighbour covers their white border.
  const paintOrder = [...cells].sort((a, b) => Number(a.mine) - Number(b.mine));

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
        <radialGradient id="oceanGradient" cx="50%" cy="45%" r="75%">
          <stop offset="0%" stopColor="#1b3a5c" />
          <stop offset="100%" stopColor="#0b1626" />
        </radialGradient>
      </defs>
      <rect width={VIEWBOX.width} height={VIEWBOX.height} fill="url(#oceanGradient)" />
      <path d={CHART} stroke="#7dd3fc" strokeOpacity={0.07} strokeWidth={1} fill="none" pointerEvents="none" />

      <path d={ALL_LAND} fill="#020617" fillOpacity={0.55} transform="translate(4 6)" pointerEvents="none" />

      <g pointerEvents="none">
        {CONTINENTS.map((continent) => {
          const owned = !!continentByKey.get(continent.key)?.ownerUserId;
          return (
            <path
              key={continent.key}
              data-testid="continent-coast"
              data-key={continent.key}
              d={CONTINENT_SHAPES[continent.key]}
              fill="none"
              stroke={continent.tint}
              strokeOpacity={owned ? 0.95 : 0.4}
              strokeWidth={owned ? 9 : 6}
              strokeLinejoin="round"
            />
          );
        })}
        {SEA_ROUTES.map((route) => (
          <path
            key={`${route.a}-${route.b}`}
            d={route.d}
            fill="none"
            stroke="#e2e8f0"
            strokeOpacity={0.7}
            strokeWidth={2}
            strokeDasharray="2 6"
            strokeLinecap="round"
          />
        ))}
      </g>

      {paintOrder.map(({ geom, country, owner, mine, highlight }) => (
        <TerritoryShape
          key={geom.key}
          geometry={geom}
          ownerColor={owner?.color ?? null}
          mine={mine}
          faded={highlight === 'dimmed' || !country}
          interactive={interactiveCells.has(geom.key)}
          onTap={onTerritoryTap}
        />
      ))}

      {cells.map(({ geom, highlight }) => (
        <TerritoryOutline key={geom.key} geometry={geom} highlight={highlight} />
      ))}

      <g pointerEvents="none">
        {CONTINENTS.map((continent) => {
          const live = continentByKey.get(continent.key);
          const owner = live?.ownerUserId ? playerById.get(live.ownerUserId) : undefined;
          const reward = live?.reward ?? continent.reward;
          return (
            <text
              key={continent.key}
              data-testid="continent-caption"
              data-key={continent.key}
              x={continent.caption.x}
              y={continent.caption.y}
              textAnchor="middle"
              fontSize={14}
              fontWeight={700}
              letterSpacing={1.2}
              fill={continent.tint}
              stroke="#0b1626"
              strokeWidth={3}
              paintOrder="stroke"
              className="select-none"
            >
              <tspan x={continent.caption.x}>{`${continent.name.toUpperCase()} +${reward}`}</tspan>
              {owner && (
                <tspan x={continent.caption.x} dy={17} fontSize={13}>
                  {owner.displayName}
                </tspan>
              )}
            </text>
          );
        })}
      </g>

      {cells.map(({ geom, country, owner, mine, highlight }) => {
        const name = country?.name ?? geom.name;
        return (
          <TerritoryBadge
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
            highlight={highlight}
            interactive={interactiveCells.has(geom.key)}
            missing={!country}
            onTap={onTerritoryTap}
          />
        );
      })}
    </svg>
  );
}
