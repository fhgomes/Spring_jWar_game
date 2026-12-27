#!/usr/bin/env python3
"""Builds the board geometry (frontend/src/components/game/map-geometry.ts).

The 42 territories are cut out of Natural Earth 1:50m (public domain,
naturalearthdata.com): whole countries where a territory is a group of
countries, states/provinces where one country is shared by several territories
(Canada, the USA, Russia, Indonesia).

The projection is a plain latitude/longitude grid stretched in bands, so that
Europe and the islands are large enough to tap on a phone while every coast
keeps its real shape.

Usage (needs shapely >= 2):
    python build-map.py <dir with the two Natural Earth geojson files> [preview.svg]

    ne_50m_admin_0_countries.geojson
    ne_50m_admin_1_states_provinces.geojson
"""
import json
import sys
from itertools import combinations
from pathlib import Path

import shapely
from shapely import affinity
from shapely.geometry import LineString, MultiPolygon, Polygon, box, shape
from shapely.ops import nearest_points, polylabel, unary_union

VIEW_W, VIEW_H = 1600, 900
# Sea left around the land on each side, in view units.
PAD_LEFT, PAD_RIGHT, PAD_TOP, PAD_BOTTOM = 14, 14, 44, 24

# --- projection: longitude and latitude stretched band by band -----------------------------
LON_BANDS = [(-170, -130, 1.0), (-130, -30, 1.4), (-30, -12, 1.0), (-12, 45, 1.75),
             (45, 60, 1.4), (60, 150, 1.3), (150, 192, 0.9)]
LAT_BANDS = [(84, 72, 0.4), (72, 35, 1.6), (35, 10, 1.15), (10, -40, 1.0), (-40, -57, 0.7)]


def _warp(value, bands, descending=False):
    total = 0.0
    for start, end, weight in bands:
        lo, hi = (end, start) if descending else (start, end)
        if descending:
            if value >= hi:
                return total
            if value > lo:
                return total + (hi - value) * weight
        else:
            if value <= lo:
                return total
            if value < hi:
                return total + (value - lo) * weight
        total += (hi - lo) * weight
    return total


X_SPAN = _warp(999, LON_BANDS)
Y_SPAN = _warp(-999, LAT_BANDS, descending=True)
SX = (VIEW_W - PAD_LEFT - PAD_RIGHT) / X_SPAN
SY = (VIEW_H - PAD_TOP - PAD_BOTTOM) / Y_SPAN


def project(coords):
    return [(PAD_LEFT + _warp(lon, LON_BANDS) * SX, PAD_TOP + _warp(lat, LAT_BANDS, descending=True) * SY)
            for lon, lat in coords]


# --- which land belongs to which territory ------------------------------------------------
COUNTRIES = {
    'GRO': ['GRL'],
    'MEX': ['MEX', 'BLZ', 'GTM', 'HND', 'SLV', 'NIC', 'CRI', 'PAN', 'CUB', 'HTI', 'DOM', 'JAM', 'PRI', 'BHS'],
    'VEN': ['COL', 'VEN', 'GUY', 'SUR', 'TTO'],
    'PER': ['ECU', 'PER', 'BOL'],
    'BRA': ['BRA'],
    'ARG': ['ARG', 'CHL', 'URY', 'PRY', 'FLK'],
    'ISL': ['ISL'],
    'ENG': ['GBR', 'IRL', 'IMN'],
    'SWD': ['NOR', 'SWE', 'FIN'],
    'ALE': ['DEU', 'DNK', 'NLD', 'BEL', 'LUX', 'CHE', 'AUT', 'CZE', 'LIE'],
    'FRA': ['FRA', 'ESP', 'PRT', 'AND', 'MCO', 'ITA', 'SMR', 'VAT', 'MLT'],
    'POL': ['POL', 'SVK', 'HUN', 'ROU', 'BGR', 'SVN', 'HRV', 'BIH', 'SRB', 'MNE', 'KOS', 'ALB', 'MKD', 'GRC',
            'UKR', 'MDA'],
    'MOS': ['BLR', 'EST', 'LVA', 'LTU'],
    'ARL': ['MAR', 'SAH', 'DZA', 'TUN', 'MRT', 'MLI', 'SEN', 'GMB', 'GNB', 'GIN', 'SLE', 'LBR', 'CIV', 'BFA',
            'GHA', 'TGO', 'BEN', 'NER', 'NGA'],
    'EGY': ['LBY', 'EGY'],
    'SUD': ['SDN', 'SDS', 'TCD', 'ERI', 'ETH', 'DJI', 'SOM', 'SOL', 'KEN', 'UGA', 'TZA'],
    'CON': ['CMR', 'CAF', 'GNQ', 'GAB', 'COG', 'COD', 'AGO', 'RWA', 'BDI'],
    'ADS': ['ZAF', 'LSO', 'SWZ', 'NAM', 'BWA', 'ZWE', 'ZMB', 'MWI', 'MOZ'],
    'MAD': ['MDG'],
    'ORI': ['TUR', 'CYP', 'CYN', 'SYR', 'LBN', 'ISR', 'PSX', 'JOR', 'IRQ', 'KWT', 'SAU', 'YEM', 'OMN', 'ARE',
            'QAT', 'BHR', 'IRN', 'GEO', 'ARM', 'AZE'],
    'ARA': ['KAZ', 'UZB', 'TKM', 'KGZ', 'TJK', 'AFG'],
    'IND': ['PAK', 'IND', 'NPL', 'BTN', 'BGD', 'LKA', 'KAS'],
    'VIE': ['MMR', 'THA', 'LAO', 'KHM', 'VNM', 'SGP'],
    'CHI': ['CHN', 'TWN', 'HKG', 'MAC', 'PRK', 'KOR'],
    'MON': ['MNG'],
    'JAP': ['JPN'],
    'BOR': ['BRN', 'PHL'],
    'NVG': ['PNG', 'SLB'],
    'SUM': ['TLS'],
    'AUS': ['AUS', 'NZL'],
}

# States and provinces, by ISO 3166-2 code.
STATES = {
    'ALA': ['US-AK'],
    'CAL': ['US-WA', 'US-OR', 'US-CA', 'US-NV', 'US-ID', 'US-MT', 'US-WY', 'US-UT', 'US-CO', 'US-AZ', 'US-NM',
            'US-ND', 'US-SD', 'US-NE'],
    'MAC': ['CA-YT', 'CA-NT', 'CA-NU'],
    'VAN': ['CA-BC', 'CA-AB', 'CA-SK'],
    'OTW': ['CA-MB', 'CA-ON'],
    'LAB': ['CA-QC', 'CA-NL', 'CA-NB', 'CA-NS', 'CA-PE'],
    'OMK': ['RU-KGN', 'RU-CHE', 'RU-SVE', 'RU-TYU', 'RU-KHM', 'RU-YAN', 'RU-OMS', 'RU-NVS', 'RU-TOM', 'RU-ALT',
            'RU-AL', 'RU-KEM'],
    'DUD': ['RU-KYA', 'RU-KK', 'RU-TY'],
    'CHT': ['RU-IRK', 'RU-BU', 'RU-ZAB', 'RU-AMU'],
    'SIB': ['RU-SA'],
    'VLD': ['RU-KHA', 'RU-PRI', 'RU-YEV', 'RU-SAK', 'RU-MAG', 'RU-KAM', 'RU-CHU'],
    'POL': ['UA-43', 'UA-40'],
}
# Whatever is left of these countries goes to one territory.
STATES_REST = {'USA': 'NVA', 'RUS': 'MOS'}
STATES_SKIP = {'US-HI'}

CONTINENT_OF = {
    'AMS': ['VEN', 'PER', 'BRA', 'ARG'],
    'AMN': ['ALA', 'MAC', 'GRO', 'VAN', 'OTW', 'LAB', 'CAL', 'NVA', 'MEX'],
    'EUR': ['ISL', 'ENG', 'SWD', 'ALE', 'FRA', 'POL', 'MOS'],
    'AFR': ['ARL', 'EGY', 'SUD', 'CON', 'ADS', 'MAD'],
    'OCE': ['SUM', 'BOR', 'NVG', 'AUS'],
    'ASI': ['ORI', 'ARA', 'IND', 'VIE', 'CHI', 'MON', 'JAP', 'OMK', 'DUD', 'CHT', 'SIB', 'VLD'],
}

# Borders of the game (CountriesBordersUtil in the engine), each pair once.
BORDERS = """
BRA-ARG BRA-PER BRA-VEN ARG-PER PER-VEN VEN-MEX MEX-CAL MEX-NVA CAL-NVA CAL-OTW CAL-VAN NVA-OTW NVA-LAB
VAN-OTW VAN-MAC VAN-ALA OTW-LAB OTW-MAC LAB-GRO GRO-MAC GRO-ISL MAC-ALA ISL-ENG ENG-ALE ENG-FRA ENG-SWD
ALE-FRA ALE-POL FRA-POL FRA-ARL FRA-EGY SWD-MOS POL-MOS POL-EGY POL-ORI MOS-OMK MOS-ARA MOS-ORI ARL-BRA
ARL-EGY ARL-SUD ARL-CON EGY-ORI EGY-SUD SUD-CON SUD-MAD SUD-ADS CON-ADS ADS-MAD AUS-SUM AUS-BOR AUS-NVG
NVG-BOR BOR-VIE SUM-IND VLD-ALA VLD-SIB VLD-CHI VLD-CHT VLD-JAP SIB-CHT SIB-DUD JAP-CHI CHT-DUD CHT-MON
CHT-CHI CHI-VIE CHI-IND CHI-ARA CHI-MON CHI-OMK VIE-IND IND-ARA IND-ORI ORI-ARA ARA-OMK OMK-MON OMK-DUD
MON-DUD
""".split()

# Small islands drawn larger than life, so that they can be read and tapped.
ENLARGE = {'ISL': 1.7, 'MAD': 1.2, 'JAP': 1.15, 'ENG': 1.1}
# Where the army counter sits, when the automatic spot is a poor one (view units).
BADGE_AT = {'FRA': (751, 300), 'ENG': (722, 236), 'ALE': (812, 255), 'SUM': (1243, 593), 'BOR': (1321, 589)}
# Land smaller than this (view units²) is not drawn.
MIN_ISLAND_AREA = 14
SIMPLIFY = 1.6
# Every outline is snapped to this grid (view units) before the borders are matched.
GRID = 0.2
TOUCHING = 0.9


def parts(geom):
    if geom.is_empty:
        return []
    if isinstance(geom, Polygon):
        return [geom]
    return [g for g in geom.geoms if isinstance(g, Polygon)]


def keep_parts(geom, predicate):
    return unary_union([p for p in parts(geom) if predicate(p.representative_point())])


def unwrap(geom):
    """Land east of the 180° meridian is stored with negative longitudes: bring it back."""
    def shift(coords):
        coords = coords.copy()
        coords[coords[:, 0] < -168.5, 0] += 360
        return coords
    return shapely.transform(geom, shift)


def load(data_dir):
    countries = {}
    for feature in json.load(open(data_dir / 'ne_50m_admin_0_countries.geojson'))['features']:
        countries[feature['properties']['ADM0_A3']] = shape(feature['geometry']).buffer(0)
    states = {}
    for feature in json.load(open(data_dir / 'ne_50m_admin_1_states_provinces.geojson'))['features']:
        props = feature['properties']
        states[props['iso_3166_2']] = (props['adm0_a3'], shape(feature['geometry']).buffer(0))
    return countries, states


def indonesia(point):
    if point.x > 126:
        return 'NVG'
    if point.y < -5.5 and point.x > 104.5:
        return 'SUM'
    return 'SUM' if point.x < 108.5 else 'BOR'


def build_lonlat(countries, states):
    land = {key: [] for keys in CONTINENT_OF.values() for key in keys}

    trims = {
        'FRA': lambda p: -6 < p.x < 10 and 41 < p.y < 52,
        'NOR': lambda p: p.y < 72 and p.x > 0,
        'NLD': lambda p: p.x > 0,
        'ESP': lambda p: p.y > 35.5,
        'PRT': lambda p: p.x > -12,
        'CHL': lambda p: p.x > -80,
        'ECU': lambda p: p.x > -85,
        'AUS': lambda p: p.x > 110 and p.y > -45,
        'NZL': lambda p: p.x > 160 and p.y > -48,
        'COL': lambda p: p.x > -80,
        'JPN': lambda p: p.y > 30,
        'GBR': lambda p: p.y < 59.5,
        'DNK': lambda p: 0 < p.x < 10.9,
        'IND': lambda p: p.x < 90 or p.y > 20,
        'ZAF': lambda p: p.y > -36,
        'YEM': lambda p: p.x < 52,
        'GNQ': lambda p: p.y > 0,
    }
    for key, codes in COUNTRIES.items():
        for code in codes:
            geom = countries[code]
            if code in trims:
                geom = keep_parts(geom, trims[code])
            land[key].append(geom)
    # French Guiana and the two halves of Malaysia.
    land['VEN'].append(keep_parts(countries['FRA'], lambda p: -56 < p.x < -50 and 0 < p.y < 7))
    land['VIE'].append(keep_parts(countries['MYS'], lambda p: p.x < 106))
    land['BOR'].append(keep_parts(countries['MYS'], lambda p: p.x >= 106))

    assigned = {code: key for key, codes in STATES.items() for code in codes}
    for code, (country, geom) in states.items():
        if code in STATES_SKIP:
            continue
        if code in assigned:
            key = assigned[code]
        elif country in STATES_REST:
            key = STATES_REST[country]
        elif country == 'IDN':
            key = indonesia(geom.representative_point())
        else:
            continue
        if country == 'RUS':
            geom = unwrap(geom)
        if code == 'US-AK':
            geom = keep_parts(geom, lambda p: p.x < -129.5 and p.x > -169)
        land[key].append(geom)

    world = box(-170, -56.5, 192, 83.8)
    result = {}
    for key, geoms in land.items():
        # A hair of buffer closes the seams between states and at the 180° meridian.
        result[key] = unary_union([g.buffer(0.02) for g in geoms]).buffer(-0.02).intersection(world)
    return result


def to_view(lonlat):
    shapes = {}
    for key, geom in lonlat.items():
        dense = shapely.segmentize(geom, 1.0)
        projected = shapely.transform(dense, project)
        if key in ENLARGE:
            projected = affinity.scale(projected, ENLARGE[key], ENLARGE[key], origin='centroid')
        shapes[key] = projected
    return shapes


def carve(shapes):
    """Makes the territories a clean partition: no overlap, every border shared point by point.

    The outlines come from two files that do not agree to the last decimal, so all of them
    are noded together on a fine grid and the faces that come out are handed back to the
    territory that covers them. Only then can the borders be simplified as one drawing.
    """
    keys = list(shapes)
    outlines = [shapely.set_precision(shapes[k].boundary, GRID) for k in keys]
    faces = parts(shapely.polygonize([shapely.unary_union(outlines, grid_size=GRID)]))
    tree = shapely.STRtree([shapes[k] for k in keys])
    owned = {k: [] for k in keys}
    for face in faces:
        best, best_area = None, 0.0
        for index in tree.query(face):
            area = shapes[keys[index]].intersection(face).area
            if area > best_area:
                best, best_area = keys[index], area
        if best is not None and best_area >= face.area * 0.5:
            owned[best].append(face)
        elif face.area < MIN_ISLAND_AREA / 4:
            # A sliver between two outlines (or a pond): give it to the closest territory.
            nearest = min(keys, key=lambda k: shapes[k].distance(face.representative_point()))
            if shapes[nearest].distance(face) < GRID * 4:
                owned[nearest].append(face)
    clean = [shapely.unary_union(owned[k], grid_size=GRID) for k in keys]
    simplified = shapely.coverage_simplify(clean, SIMPLIFY)
    result = {}
    for key, geom in zip(keys, simplified):
        polygons = sorted(parts(geom), key=lambda p: p.area, reverse=True)
        kept = [p for i, p in enumerate(polygons) if i == 0 or p.area >= MIN_ISLAND_AREA]
        kept = [Polygon(p.exterior, [h for h in p.interiors if Polygon(h).area >= MIN_ISLAND_AREA]) for p in kept]
        result[key] = MultiPolygon(kept)
    return result


def fmt(value):
    text = f'{value:.1f}'
    return text[:-2] if text.endswith('.0') else text


def path_d(geom):
    out = []
    for polygon in parts(geom):
        for ring in [polygon.exterior, *polygon.interiors]:
            coords = list(ring.coords)[:-1]
            out.append('M' + 'L'.join(f'{fmt(x)} {fmt(y)}' for x, y in coords) + 'Z')
    return ''.join(out)


def badge_spot(key, geom):
    if key in BADGE_AT:
        return BADGE_AT[key]
    largest = max(parts(geom), key=lambda p: p.area)
    spot = polylabel(largest, tolerance=1.0)
    return (round(spot.x), round(spot.y))


def sea_routes(shapes):
    routes = []
    for pair in BORDERS:
        a, b = pair.split('-')
        if shapes[a].distance(shapes[b]) <= TOUCHING:
            continue
        if {a, b} == {'ALA', 'VLD'}:
            # Across the edge of the map: one stub on each side.
            pa = nearest_points(shapes['ALA'], LineString([(0, 150), (0, 400)]))[0]
            pv = nearest_points(shapes['VLD'], LineString([(VIEW_W, 150), (VIEW_W, 400)]))[0]
            y = (pa.y + pv.y) / 2
            routes.append((a, b, f'M{fmt(pa.x)} {fmt(pa.y)}L0 {fmt(y)}M{fmt(pv.x)} {fmt(pv.y)}L{VIEW_W} {fmt(y)}'))
            continue
        pa, pb = nearest_points(shapes[a], shapes[b])
        routes.append((a, b, f'M{fmt(pa.x)} {fmt(pa.y)}L{fmt(pb.x)} {fmt(pb.y)}'))
    return routes


def check_borders(shapes):
    declared = {frozenset(pair.split('-')) for pair in BORDERS}
    problems = []
    for a, b in combinations(shapes, 2):
        if frozenset((a, b)) not in declared and shapes[a].distance(shapes[b]) <= TOUCHING:
            problems.append(f'{a}-{b} touch on the map but are not neighbours in the game')
    return problems


def main():
    data_dir = Path(sys.argv[1])
    countries, states = load(data_dir)
    shapes = carve(to_view(build_lonlat(countries, states)))

    for problem in check_borders(shapes):
        print('WARNING', problem)

    continent_of = {key: continent for continent, keys in CONTINENT_OF.items() for key in keys}
    routes = sea_routes(shapes)
    lines = [
        '// Generated by frontend/scripts/build-map.py from Natural Earth 1:50m (public domain).',
        '// Do not edit by hand: change the script and run it again.',
        '',
        "import type { ContinentKey } from '@/types/game';",
        '',
        'export interface TerritoryShape {',
        '  continent: ContinentKey;',
        '  /** Outline of the territory, in board units. */',
        '  d: string;',
        '  /** Where the army counter sits. */',
        '  x: number;',
        '  y: number;',
        '}',
        '',
        f'export const BOARD_SIZE = {{ width: {VIEW_W}, height: {VIEW_H} }} as const;',
        '',
        'export const TERRITORY_SHAPES: Record<string, TerritoryShape> = {',
    ]
    for continent, keys in CONTINENT_OF.items():
        for key in keys:
            x, y = badge_spot(key, shapes[key])
            lines.append(f"  {key}: {{ continent: '{continent}', x: {x}, y: {y}, d: '{path_d(shapes[key])}' }},")
    lines += ['};', '', '/** Outline of each continent, all its territories together. */',
              'export const CONTINENT_SHAPES: Record<ContinentKey, string> = {']
    for continent, keys in CONTINENT_OF.items():
        outline = unary_union([shapes[k] for k in keys])
        outline = MultiPolygon([Polygon(p.exterior) for p in parts(outline)])
        lines.append(f"  {continent}: '{path_d(outline)}',")
    lines += ['};', '', '/** Borders across the sea: neighbours in the game with water in between. */',
              'export const SEA_ROUTES: { a: string; b: string; d: string }[] = [']
    for a, b, d in routes:
        lines.append(f"  {{ a: '{a}', b: '{b}', d: '{d}' }},")
    lines += ['];', '']

    target = Path(__file__).resolve().parent.parent / 'src' / 'components' / 'game' / 'map-geometry.ts'
    target.write_text('\n'.join(lines))
    points = sum(len(p.exterior.coords) for g in shapes.values() for p in parts(g))
    print(f'{target.name}: {len(shapes)} territories, {points} points, {target.stat().st_size // 1024} KiB, '
          f'{len(routes)} sea routes: {" ".join(a + "-" + b for a, b, _ in routes)}')

    if len(sys.argv) > 2:
        preview(Path(sys.argv[2]), shapes, routes, continent_of)


def preview(target, shapes, routes, continent_of):
    tint = {'AMS': '#facc15', 'AMN': '#22c55e', 'EUR': '#ef4444', 'AFR': '#3b82f6', 'OCE': '#a855f7',
            'ASI': '#f97316'}
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {VIEW_W} {VIEW_H}" width="{VIEW_W}" '
           f'height="{VIEW_H}"><rect width="100%" height="100%" fill="#10233a"/>']
    for a, b, d in routes:
        out.append(f'<path d="{d}" stroke="#cbd5e1" stroke-width="2" stroke-dasharray="5 5" fill="none"/>')
    for key, geom in shapes.items():
        out.append(f'<path d="{path_d(geom)}" fill="{tint[continent_of[key]]}" fill-opacity="0.75" '
                   f'stroke="#0b0f14" stroke-width="1.4" stroke-linejoin="round"/>')
    for key, geom in shapes.items():
        x, y = badge_spot(key, geom)
        out.append(f'<circle cx="{x}" cy="{y}" r="15" fill="#111827" stroke="#fff" stroke-width="2"/>'
                   f'<text x="{x}" y="{y + 4}" font-size="11" fill="#fff" text-anchor="middle" '
                   f'font-family="sans-serif">{key}</text>')
    out.append('</svg>')
    target.write_text('\n'.join(out))


if __name__ == '__main__':
    main()
