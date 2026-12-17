import { describe, expect, it } from "vitest";
import { hubPositions } from "./hubPositions";

const at = (latitude: number, longitude: number) => ({ latitude, longitude });

describe("hub positions on the map", () => {
  it("puts north at the top and east on the right", () => {
    const [southWest, northEast] = hubPositions([at(40.63, -8.66), at(40.64, -8.65)]).points;

    expect(northEast.top).toBeLessThan(southWest.top);
    expect(northEast.left).toBeGreaterThan(southWest.left);
  });

  it("uses one scale for both directions, so distances are not stretched", () => {
    // At 60° north a degree of longitude is half as long as one of latitude.
    const [origin, north, east] = hubPositions([at(60, 10), at(60.01, 10), at(60, 10.02)]).points;

    expect(origin.top - north.top).toBeCloseTo(east.left - origin.left, 1);
  });

  it("keeps every hub inside the map", () => {
    const { points } = hubPositions([at(40.6443, -8.6455), at(40.6304, -8.6577), at(40.64, -8.65)]);

    for (const { left, top } of points) {
      expect(left).toBeGreaterThanOrEqual(10);
      expect(left).toBeLessThanOrEqual(90);
      expect(top).toBeGreaterThanOrEqual(10);
      expect(top).toBeLessThanOrEqual(90);
    }
  });

  it("puts hubs that share one place in the middle", () => {
    expect(hubPositions([at(40.64, -8.65), at(40.64, -8.65)]).points).toEqual([
      { left: 50, top: 50 },
      { left: 50, top: 50 },
    ]);
  });

  it("covers the whole map with street tiles", () => {
    const { tiles } = hubPositions([at(40.6443, -8.6455), at(40.6304, -8.6577)]);

    expect(Math.min(...tiles.map((tile) => tile.left))).toBeLessThanOrEqual(0);
    expect(Math.min(...tiles.map((tile) => tile.top))).toBeLessThanOrEqual(0);
    expect(Math.max(...tiles.map((tile) => tile.left + tile.size))).toBeGreaterThanOrEqual(100);
    expect(Math.max(...tiles.map((tile) => tile.top + tile.size))).toBeGreaterThanOrEqual(100);
    expect(tiles.length).toBeLessThanOrEqual(9);
  });

  it("puts a hub on the tile that OpenStreetMap has for its coordinates", () => {
    // The OpenStreetMap wiki's example: 35.6590699, 139.7006793 is on tile 18/232798/103246.
    const { points, tiles } = hubPositions([at(35.6590699, 139.7006793)]);
    const under = tiles.find(
      (tile) =>
        tile.left <= points[0].left &&
        points[0].left < tile.left + tile.size &&
        tile.top <= points[0].top &&
        points[0].top < tile.top + tile.size,
    );

    const zoomedOut = 2 ** (18 - (under?.zoom ?? 0));
    expect(under?.x).toBe(Math.floor(232798 / zoomedOut));
    expect(under?.y).toBe(Math.floor(103246 / zoomedOut));
  });

  it("stays close to the streets when the hubs are in one place", () => {
    expect(hubPositions([at(40.64, -8.65)]).widthMeters).toBeCloseTo(500, 0);
  });

  // KAN-2501: on a desktop the map is larger and wider than tall.
  describe("on a map wider than tall", () => {
    const hubs = [at(40.6443, -8.6455), at(40.6304, -8.6577), at(40.64, -8.65)];
    const wide = { aspect: 2, widthPx: 1000 };

    it("keeps every hub inside the map", () => {
      for (const { left, top } of hubPositions(hubs, wide).points) {
        expect(left).toBeGreaterThanOrEqual(10);
        expect(left).toBeLessThanOrEqual(90);
        expect(top).toBeGreaterThanOrEqual(10);
        expect(top).toBeLessThanOrEqual(90);
      }
    });

    it("still uses one scale for both directions", () => {
      const [origin, north, east] = hubPositions(
        [at(60, 10), at(60.01, 10), at(60, 10.02)],
        wide,
      ).points;

      // A percent of the height is half as long as a percent of the width.
      expect((origin.top - north.top) / wide.aspect).toBeCloseTo(east.left - origin.left, 1);
    });

    it("covers the whole map with square street tiles", () => {
      const { tiles } = hubPositions(hubs, wide);
      // The size of a tile is in percent of the width; in percent of the height it is twice that.
      const height = (tile: { size: number }) => tile.size * wide.aspect;

      expect(Math.min(...tiles.map((tile) => tile.left))).toBeLessThanOrEqual(0);
      expect(Math.min(...tiles.map((tile) => tile.top))).toBeLessThanOrEqual(0);
      expect(Math.max(...tiles.map((tile) => tile.left + tile.size))).toBeGreaterThanOrEqual(100);
      expect(Math.max(...tiles.map((tile) => tile.top + height(tile)))).toBeGreaterThanOrEqual(100);
    });

    it("puts a hub on the tile that OpenStreetMap has for its coordinates", () => {
      const { points, tiles } = hubPositions([at(35.6590699, 139.7006793)], wide);
      const under = tiles.find(
        (tile) =>
          tile.left <= points[0].left &&
          points[0].left < tile.left + tile.size &&
          tile.top <= points[0].top &&
          points[0].top < tile.top + tile.size * wide.aspect,
      );

      const zoomedOut = 2 ** (18 - (under?.zoom ?? 0));
      expect(under?.x).toBe(Math.floor(232798 / zoomedOut));
      expect(under?.y).toBe(Math.floor(103246 / zoomedOut));
    });
  });

  it("uses closer tiles on a larger map, so the streets stay sharp", () => {
    const hubs = [at(40.6443, -8.6455), at(40.6304, -8.6577)];
    const small = hubPositions(hubs).tiles[0].zoom;

    // Four times as many pixels across: two zoom levels closer.
    expect(hubPositions(hubs, { aspect: 1, widthPx: 1400 }).tiles[0].zoom).toBe(small + 2);
  });
});
