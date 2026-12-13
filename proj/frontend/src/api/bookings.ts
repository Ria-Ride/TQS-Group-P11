import { ApiError, requestJson } from "./client";
import type { VehicleType } from "./fleet";

/** A vehicle type and the deposit a ride on it holds (BR11), with cents ("30.00"). */
export interface VehicleTypeDeposit {
  type: VehicleType;
  depositAmount: string;
  currency: string;
}

/** plannedEnd is an ISO instant in UTC; paymentToken is a test card of the simulated gateway. */
export interface NewRide {
  vehicleId: string;
  plannedEnd: string;
  paymentToken: string;
}

/** US05: a booking for a later period; plannedStart must be in the future. */
export interface NewReservation extends NewRide {
  plannedStart: string;
}

export type BookingState = "RESERVED" | "ACTIVE" | "COMPLETED" | "CANCELLED" | "EXPIRED";

/**
 * A booking (US04, US05). Times are ISO instants in UTC. startedAt is null until it is started;
 * startWindowEndsAt is the last moment a Reserved booking can be started (BR7), null otherwise;
 * fullHubAttemptAt is the first refused end at a full hub (BR15); endedAt, endHubId and the
 * settlement (overtime charge, what the deposit paid and what was given back) are set once the
 * ride has ended (US06); cancelReason is set only when Cancelled, as a code (TOURIST,
 * VEHICLE_FAULT).
 */
export interface Booking {
  id: string;
  state: BookingState;
  vehicleId: string;
  passId: string;
  startHubId: string;
  plannedStart: string;
  plannedEnd: string;
  startWindowEndsAt: string | null;
  startedAt: string | null;
  fullHubAttemptAt: string | null;
  endedAt: string | null;
  endHubId: string | null;
  overtimeCharge: string | null;
  depositCaptured: string | null;
  depositReleased: string | null;
  cancelReason: CancelReason | null;
  deposit: string;
  currency: string;
}

/** The deposit of each vehicle type, from the rules of use in force. */
export function listVehicleTypes(token: string): Promise<VehicleTypeDeposit[]> {
  return requestJson<VehicleTypeDeposit[]>("/vehicle-types", { token });
}

/**
 * US04: starts using the vehicle now. The deposit is held first (BR11); the API refuses with the
 * rule that fails (400, 402, 409, 504) and then nothing is started.
 */
export function startRide(ride: NewRide, token: string): Promise<Booking> {
  return requestJson<Booking>("/bookings", { method: "POST", body: ride, token });
}

/**
 * US05: books the vehicle for a later period. The vehicle and the booking are Reserved and the
 * deposit is held (BR11) until the booking is started, cancelled or expires (BR7).
 */
export function bookForLater(reservation: NewReservation, token: string): Promise<Booking> {
  return requestJson<Booking>("/bookings", { method: "POST", body: reservation, token });
}

/** US07: where the deposit of a booking is, as the payments table records it (BR13). */
export type DepositStatus = "HELD" | "CAPTURED" | "RELEASED";

/** BR13, BR18: why a booking was cancelled, as a stable code the page translates (US16). */
export type CancelReason = "TOURIST" | "VEHICLE_FAULT";

/** A hub as the dashboard names it. */
export interface HubSummary {
  id: string;
  code: string;
  name: string;
}

/**
 * US07: one booking on the dashboard, with its vehicle and hubs. Times are ISO instants in UTC and
 * amounts strings with cents ("30.00"). elapsedSeconds is set only for an Active ride, as of the
 * request; lateMinutes and overtimeCharge only once Completed. The deposit is what the payments
 * table records: HELD (ongoing, or a settlement that did not go through yet), CAPTURED or
 * RELEASED; total is the amount captured.
 */
export interface DashboardBooking {
  id: string;
  state: BookingState;
  vehicle: { id: string; code: string; type: VehicleType };
  startHub: HubSummary;
  endHub: HubSummary | null;
  plannedStart: string;
  plannedEnd: string;
  startWindowEndsAt: string | null;
  startedAt: string | null;
  endedAt: string | null;
  elapsedSeconds: number | null;
  lateMinutes: number | null;
  overtimeCharge: string | null;
  cancelReason: CancelReason | null;
  deposit: { status: DepositStatus; amount: string; captured: string; released: string };
  total: string;
  currency: string;
}

/**
 * US07: the ongoing bookings (Active and Reserved) and one page of the past ones (Completed,
 * Cancelled, Expired), latest first. Pages are counted from 0.
 */
export interface TouristDashboard {
  ongoing: DashboardBooking[];
  past: {
    items: DashboardBooking[];
    page: number;
    size: number;
    totalItems: number;
    totalPages: number;
  };
}

/** How many past bookings one page of the dashboard has. */
export const DASHBOARD_PAGE_SIZE = 10;

/** US07: the tourist's dashboard, with one page of their history. */
export function loadDashboard(
  token: string,
  page = 0,
  size = DASHBOARD_PAGE_SIZE,
): Promise<TouristDashboard> {
  return requestJson<TouristDashboard>(`/users/me/bookings?page=${page}&size=${size}`, { token });
}

/** BR7: starts a Reserved booking inside its window; the vehicle is then unlocked. */
export function startBooking(id: string, token: string): Promise<Booking> {
  return requestJson<Booking>(`/bookings/${encodeURIComponent(id)}/start`, {
    method: "POST",
    body: {},
    token,
  });
}

/** BR13: cancels a Reserved booking; the whole deposit is given back. */
export function cancelBooking(id: string, token: string): Promise<Booking> {
  return requestJson<Booking>(`/bookings/${encodeURIComponent(id)}/cancel`, {
    method: "POST",
    body: {},
    token,
  });
}

/** BR15: a hub with room, suggested when the chosen one is full. */
export interface NearbyHub {
  id: string;
  code: string;
  name: string;
  freeSlots: number;
  distanceMeters: number;
}

/**
 * US06: ends the ride at a hub. The vehicle is locked first; the deposit then pays the overtime
 * (BR12, BR13). A full hub refuses with 409 and suggests hubs with room (see nearbyHubsOf).
 */
export function endRide(id: string, hubId: string, token: string): Promise<Booking> {
  return requestJson<Booking>(`/bookings/${encodeURIComponent(id)}/end`, {
    method: "POST",
    body: { hubId },
    token,
  });
}

/** The hubs a refused end at a full hub suggests, nearest first; empty for any other failure. */
export function nearbyHubsOf(failure: unknown): NearbyHub[] {
  if (!(failure instanceof ApiError) || !Array.isArray(failure.body.nearbyHubs)) {
    return [];
  }
  return failure.body.nearbyHubs as NearbyHub[];
}
