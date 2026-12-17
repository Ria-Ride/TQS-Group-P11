import { requestJson } from "./client";

export type VehicleType = "E_BIKE" | "E_SCOOTER";
export type VehicleState =
  "DEACTIVATED" | "AVAILABLE" | "RESERVED" | "IN_USE" | "MAINTENANCE" | "IN_TRANSIT" | "RETIRED";
export type VehicleAction = "ACTIVATE" | "DEACTIVATE" | "START_MOVE" | "CONFIRM_ARRIVAL" | "RETIRE";

/**
 * A hub, how many vehicles it holds now (BR14) and how many of them a tourist can book now, as the
 * search of its vehicles says (KAN-2400).
 */
export interface Hub {
  id: string;
  code: string;
  name: string;
  latitude: number;
  longitude: number;
  capacity: number;
  vehiclesHeld: number;
  vehiclesAvailable: number;
}

/** Numbers are null when the field was left empty, so the server reports it as missing. */
export interface NewHub {
  code: string;
  name: string;
  latitude: number | null;
  longitude: number | null;
  capacity: number | null;
}

/** hubId is null while the vehicle is in use, in transit or retired. */
export interface Vehicle {
  id: string;
  code: string;
  type: VehicleType;
  state: VehicleState;
  hubId: string | null;
}

/** Why a vehicle in the search result cannot be booked (BR1, BR2). */
export type UnbookableReason =
  "NOT_AVAILABLE" | "NO_BATTERY_READING" | "LOW_BATTERY" | "INSUFFICIENT_FOR_DURATION";

/**
 * A vehicle in the search result of a hub (US02). batteryPercent is null before the first report.
 * requiredBatteryPercent is what the ride asked for needs (the minimum when no length was given);
 * it can be above 100 for a ride no battery can do.
 */
export interface HubVehicle {
  id: string;
  code: string;
  type: VehicleType;
  state: VehicleState;
  batteryPercent: number | null;
  requiredBatteryPercent: number;
  bookable: boolean;
  unbookableReason: UnbookableReason | null;
}

/** Null means "not set": the parameter is left out of the request. */
export interface SearchFilters {
  type: VehicleType | null;
  minutes: number | null;
}

export interface NewVehicle {
  code: string;
  type: VehicleType;
  hubId: string;
}

/** One entry of a vehicle's state history (BR16); from is null for the registration. */
export interface StateChange {
  from: VehicleState | null;
  to: VehicleState;
  at: string;
}

/**
 * US12: one hub in the fleet overview. vehiclesByState only has the states of a vehicle at a hub
 * (BR14). nearlyEmpty: its Available vehicles are at most 20 % of its capacity (BR24); full: it
 * holds as many vehicles as its capacity (BR14). Both can be true.
 */
export interface HubStatus {
  id: string;
  code: string;
  name: string;
  capacity: number;
  vehiclesHeld: number;
  vehiclesByState: Partial<Record<VehicleState, number>>;
  nearlyEmpty: boolean;
  full: boolean;
}

/**
 * US12: the fleet status of the operator dashboard. vehiclesByState has every state, zero included,
 * in lifecycle order; hubs are ordered by code.
 */
export interface FleetOverview {
  vehiclesByState: Record<VehicleState, number>;
  hubs: HubStatus[];
}

/** US08: hubs and vehicles, for operators (the API answers 403 to roles that may not change them). */
export function listHubs(token: string): Promise<Hub[]> {
  return requestJson<Hub[]>("/hubs", { token });
}

export function registerHub(input: NewHub, token: string): Promise<Hub> {
  return requestJson<Hub>("/hubs", { method: "POST", body: input, token });
}

/** BR14: refused (409) below the vehicles the hub holds. */
export function changeCapacity(
  hubId: string,
  capacity: number | null,
  token: string,
): Promise<Hub> {
  return requestJson<Hub>(`/hubs/${encodeURIComponent(hubId)}`, {
    method: "PATCH",
    body: { capacity },
    token,
  });
}

export function listVehicles(token: string): Promise<Vehicle[]> {
  return requestJson<Vehicle[]>("/vehicles", { token });
}

export function registerVehicle(input: NewVehicle, token: string): Promise<Vehicle> {
  return requestJson<Vehicle>("/vehicles", { method: "POST", body: input, token });
}

/** BR16. hubId is only sent to confirm an arrival: the API refuses it on any other action. */
export function transition(
  vehicleId: string,
  action: VehicleAction,
  token: string,
  hubId?: string,
): Promise<Vehicle> {
  return requestJson<Vehicle>(`/vehicles/${encodeURIComponent(vehicleId)}/transitions`, {
    method: "POST",
    body: hubId === undefined ? { action } : { action, hubId },
    token,
  });
}

export function vehicleHistory(vehicleId: string, token: string): Promise<StateChange[]> {
  return requestJson<StateChange[]>(`/vehicles/${encodeURIComponent(vehicleId)}/history`, {
    token,
  });
}

/** US02: the vehicles a hub holds, each with whether it can be booked, for any logged-in role. */
export function searchHubVehicles(
  hubId: string,
  filters: SearchFilters,
  token: string,
): Promise<HubVehicle[]> {
  const query = new URLSearchParams();
  if (filters.type !== null) query.set("type", filters.type);
  if (filters.minutes !== null) query.set("minutes", String(filters.minutes));
  const suffix = query.size === 0 ? "" : `?${query.toString()}`;
  return requestJson<HubVehicle[]>(`/hubs/${encodeURIComponent(hubId)}/vehicles${suffix}`, {
    token,
  });
}

/** US12: the fleet status for the operator dashboard (the API answers 403 to other roles, BR23). */
export function getFleetOverview(token: string): Promise<FleetOverview> {
  return requestJson<FleetOverview>("/fleet/overview", { token });
}
