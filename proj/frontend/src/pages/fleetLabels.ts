import type { Hub, VehicleAction, VehicleState, VehicleType } from "../api/fleet";

export const TYPE_LABELS: Record<VehicleType, string> = {
  E_BIKE: "E-bike",
  E_SCOOTER: "E-scooter",
};

export const VEHICLE_TYPES: VehicleType[] = ["E_BIKE", "E_SCOOTER"];

/**
 * The operator actions of the vehicle lifecycle (BR16, Product Specs 3.3), so the page only offers
 * buttons that can work. The server stays the authority: it refuses anything else with 409.
 */
export const ACTIONS_BY_STATE: Record<VehicleState, VehicleAction[]> = {
  DEACTIVATED: ["ACTIVATE", "RETIRE"],
  AVAILABLE: ["DEACTIVATE", "START_MOVE", "RETIRE"],
  RESERVED: [],
  IN_USE: [],
  MAINTENANCE: ["RETIRE"],
  IN_TRANSIT: ["CONFIRM_ARRIVAL"],
  RETIRED: [],
};

/** "hub-05 · Hotel Ria Azul", for hub choices. */
export function hubLabel(hub: Hub): string {
  return `${hub.code} · ${hub.name}`;
}

/** An empty or non-numeric field is sent as null, so the server reports it as missing. */
export function parseNumber(text: string): number | null {
  if (text.trim() === "") {
    return null;
  }
  const value = Number(text);
  return Number.isNaN(value) ? null : value;
}
