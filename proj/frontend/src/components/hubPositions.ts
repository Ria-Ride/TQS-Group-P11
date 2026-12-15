interface Place {
  latitude: number;
  longitude: number;
}

/** Where a hub is on a square map, in percent from its left and top edges. */
interface Point {
  left: number;
  top: number;
}

/** One square picture of the streets: its OpenStreetMap address, and its place in percent. */
export interface Tile extends Point {
  zoom: number;
  x: number;
  y: number;
  size: number;
}

/** Room left on each side, in percent, so that the marks at the edges fit. */
const MARGIN = 12;
const EARTH_METERS = 40_075_017;
/** The map never covers less than this, also when all hubs are in one place. */
const MIN_WIDTH_METERS = 500;
const MAX_ZOOM = 19;
/** How many tiles wide the map should be: tiles of 256 px on a map of about 350 px. */
const TILES_ACROSS = 1.4;

/**
 * Web Mercator, the projection of OpenStreetMap: the world as a square, x and y from 0 to 1 from
 * its north-west corner. See https://wiki.openstreetmap.org/wiki/Slippy_map_tilenames.
 */
function project({ latitude, longitude }: Place): { x: number; y: number } {
  const radians = (latitude * Math.PI) / 180;
  return {
    x: (longitude + 180) / 360,
    y: (1 - Math.asinh(Math.tan(radians)) / Math.PI) / 2,
  };
}

/**
 * The hubs on a square map, north up, and the street tiles that go under them. `widthMeters` is the
 * distance the whole map covers, for its scale.
 */
export function hubPositions(places: Place[]): {
  points: Point[];
  tiles: Tile[];
  widthMeters: number;
} {
  if (places.length === 0) return { points: [], tiles: [], widthMeters: 0 };
  const spots = places.map(project);
  const xs = spots.map((spot) => spot.x);
  const ys = spots.map((spot) => spot.y);
  const [west, east] = [Math.min(...xs), Math.max(...xs)];
  const [north, south] = [Math.min(...ys), Math.max(...ys)];

  // The projection stretches the world away from the equator, so a metre depends on the latitude.
  const worldMeters = EARTH_METERS * Math.cos((places[0].latitude * Math.PI) / 180);
  const span = Math.max(east - west, south - north);
  const width = Math.max(span / (1 - (2 * MARGIN) / 100), MIN_WIDTH_METERS / worldMeters);
  const middle = { x: (west + east) / 2, y: (north + south) / 2 };
  const percent = (distance: number) => (distance / width) * 100;

  return {
    points: spots.map((spot) => ({
      left: 50 + percent(spot.x - middle.x),
      top: 50 + percent(spot.y - middle.y),
    })),
    tiles: tilesUnder(middle.x - width / 2, middle.y - width / 2, width, percent),
    widthMeters: width * worldMeters,
  };
}

function tilesUnder(
  left: number,
  top: number,
  width: number,
  percent: (distance: number) => number,
): Tile[] {
  const zoom = Math.min(MAX_ZOOM, Math.max(0, Math.round(Math.log2(TILES_ACROSS / width))));
  const perSide = 2 ** zoom;
  const first = (start: number) => Math.max(0, Math.floor(start * perSide));
  const last = (start: number) => Math.min(perSide - 1, Math.floor((start + width) * perSide));
  const tiles: Tile[] = [];
  for (let y = first(top); y <= last(top); y++) {
    for (let x = first(left); x <= last(left); x++) {
      tiles.push({
        zoom,
        x,
        y,
        left: percent(x / perSide - left),
        top: percent(y / perSide - top),
        size: percent(1 / perSide),
      });
    }
  }
  return tiles;
}
