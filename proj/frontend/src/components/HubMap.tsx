import { useEffect, useRef, useState, type RefObject } from "react";
import { useTranslation } from "react-i18next";
import type { Hub } from "../api/fleet";
import { hubPositions, type MapShape } from "./hubPositions";

/** The lengths the scale can show; the longest one that fits a third of the map is used. */
const SCALE_METERS = [10_000, 5_000, 2_000, 1_000, 500, 200, 100, 50];

interface HubMapProps {
  hubs: Hub[];
  selectedId: string;
  onSelect: (hubId: string) => void;
}

/**
 * The hubs on the streets of OpenStreetMap, with the vehicles a tourist can book at each one. The
 * map shows all hubs at once and does not move, so it needs no map library. Without the tiles
 * (offline) the hubs are still in their places. The hub list next to it does the same.
 */
export function HubMap({ hubs, selectedId, onSelect }: HubMapProps) {
  const { t } = useTranslation();
  const area = useRef<HTMLDivElement>(null);
  const { points, tiles, widthMeters } = hubPositions(hubs, useShapeOf(area));
  const scale = SCALE_METERS.find((meters) => meters <= widthMeters / 3);

  return (
    <div className="hub-map" role="group" aria-label={t("search.map")}>
      <div className="hub-area" ref={area}>
        <div className="hub-tiles">
          {tiles.map(({ zoom, x, y, left, top, size }) => (
            <img
              key={`${zoom}/${x}/${y}`}
              src={`https://tile.openstreetmap.org/${zoom}/${x}/${y}.png`}
              crossOrigin="anonymous" // our Cross-Origin-Embedder-Policy refuses it otherwise
              alt=""
              onError={(event) => {
                event.currentTarget.hidden = true;
              }}
              draggable={false}
              style={{ left: `${left}%`, top: `${top}%`, width: `${size}%` }}
            />
          ))}
        </div>
        {hubs.map((hub, index) => (
          <button
            key={hub.id}
            type="button"
            className="hub-mark"
            style={{ left: `${points[index].left}%`, top: `${points[index].top}%` }}
            aria-label={t("search.mapHub", { name: hub.name, count: hub.vehiclesAvailable })}
            aria-pressed={hub.id === selectedId}
            onClick={() => onSelect(hub.id)}
          >
            {/* The name first, as in the label: voice control matches what is seen (WCAG 2.5.3). */}
            <span className={points[index].left > 50 ? "hub-name hub-name-left" : "hub-name"}>
              {hub.name}
            </span>{" "}
            {hub.vehiclesAvailable}
          </button>
        ))}
      </div>
      <div className="hub-map-foot">
        {scale !== undefined && (
          <span className="hub-scale" style={{ width: `${(scale / widthMeters) * 100}%` }}>
            {scale >= 1_000 ? `${scale / 1_000} km` : `${scale} m`}
          </span>
        )}
        <a href="https://www.openstreetmap.org/copyright">© OpenStreetMap</a>
      </div>
    </div>
  );
}

/**
 * KAN-2501: the shape of the map as the page lays it out (the CSS decides its size on each
 * screen), followed when the window is resized. Until it is known, and where the browser cannot
 * report it, the map is drawn as the square of about 350 px it used to be.
 */
function useShapeOf(area: RefObject<HTMLDivElement | null>): MapShape | undefined {
  const [shape, setShape] = useState<MapShape>();
  useEffect(() => {
    const element = area.current;
    if (element === null || typeof ResizeObserver === "undefined") return;
    const observer = new ResizeObserver(([entry]) => {
      const { width, height } = entry.contentRect;
      // A hidden map has no size; keep the last one rather than divide by zero.
      if (width > 0 && height > 0) setShape({ aspect: width / height, widthPx: width });
    });
    observer.observe(element);
    return () => observer.disconnect();
  }, [area]);
  return shape;
}
