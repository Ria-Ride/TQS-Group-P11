interface Place {
  latitude: number;
  longitude: number;
}

/** Where a hub is on the map: in percent of the width from the left, of the height from the top. */
interface Point {
  left: number;
  top: number;
}

/**
 * One square picture of the streets: its OpenStreetMap address, and its place in percent. Its size
 * is in percent of the map's width, like its width on the page; its height follows from it.
 */
export interface Tile extends Point {
  zoom: number;
  x: number;
  y: number;
  size: number;
}

/** The map on the page: its width divided by its height, and its width in pixels. */
export interface MapShape {
  aspect: number;
  widthPx: number;
}

/** A square of about 350 px, the map in the filter column before KAN-2501. */
const SQUARE: MapShape = { aspect: 1, widthPx: 350 };

/** Room left on each side, in percent, so that the marks at the edges fit. */
const MARGIN = 12;
const EARTH_METERS = 40_075_017;
/** The map never covers less than this, also when all hubs are in one place. */
const MIN_WIDTH_METERS = 500;
const MAX_ZOOM = 19;
/** OpenStreetMap tiles are 256 px wide; the zoom is chosen so they are shown at about that size. */
const TILE_PX = 256;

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
 * The hubs on a map of the given shape, north up, and the street tiles that go under them.
 * `widthMeters` is the distance the map's width covers, for its scale. A metre is as long across
 * as up, whatever the shape, so the streets are not stretched.
 */
export function hubPositions(
  places: Place[],
  shape: MapShape = SQUARE,
): {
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
  // The hubs must fit across and up, with the margin on each side.
  const room = 1 - (2 * MARGIN) / 100;
  const width = Math.max(
    (east - west) / room,
    ((south - north) / room) * shape.aspect,
    MIN_WIDTH_METERS / worldMeters,
  );
  const height = width / shape.aspect;
  const middle = { x: (west + east) / 2, y: (north + south) / 2 };
  const area: Area = { left: middle.x - width / 2, top: middle.y - height / 2, width, height };

  return {
    // From the middle, so hubs in one place are exactly in the middle of the map.
    points: spots.map((spot) => ({
      left: 50 + ((spot.x - middle.x) / width) * 100,
      top: 50 + ((spot.y - middle.y) / height) * 100,
    })),
    tiles: tilesUnder(area, shape.widthPx),
    widthMeters: width * worldMeters,
  };
}

/** The part of the world the map shows, in the units of {@link project}. */
interface Area {
  left: number;
  top: number;
  width: number;
  height: number;
}

function tilesUnder(area: Area, widthPx: number): Tile[] {
  const tilesAcross = widthPx / TILE_PX;
  const zoom = Math.min(MAX_ZOOM, Math.max(0, Math.round(Math.log2(tilesAcross / area.width))));
  const perSide = 2 ** zoom;
  const first = (start: number) => Math.max(0, Math.floor(start * perSide));
  const last = (start: number, length: number) =>
    Math.min(perSide - 1, Math.floor((start + length) * perSide));
  const tiles: Tile[] = [];
  for (let y = first(area.top); y <= last(area.top, area.height); y++) {
    for (let x = first(area.left); x <= last(area.left, area.width); x++) {
      tiles.push({
        zoom,
        x,
        y,
        left: ((x / perSide - area.left) / area.width) * 100,
        top: ((y / perSide - area.top) / area.height) * 100,
        size: (1 / perSide / area.width) * 100,
      });
    }
  }
  return tiles;
}
