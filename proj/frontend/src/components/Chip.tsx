import type { BookingState } from "../api/bookings";
import type { ReactNode } from "react";
import type { VehicleState } from "../api/fleet";
import type { TicketState } from "../api/maintenance";

export type Tone = "good" | "info" | "busy" | "warn" | "bad" | "idle";

export const VEHICLE_TONES: Record<VehicleState, Tone> = {
  AVAILABLE: "good",
  RESERVED: "info",
  IN_USE: "busy",
  IN_TRANSIT: "info",
  MAINTENANCE: "warn",
  DEACTIVATED: "idle",
  RETIRED: "idle",
};

export const TICKET_TONES: Record<TicketState, Tone> = {
  OPEN: "warn",
  ASSIGNED: "info",
  IN_PROGRESS: "busy",
  CLOSED: "good",
  CANCELLED: "idle",
};

/** A short status. The words carry the meaning; the colour only helps to find it. */
export function Chip({ tone, children }: { tone: Tone; children: ReactNode }) {
  return <span className={`chip chip-${tone}`}>{children}</span>;
}

export const BOOKING_TONES: Record<BookingState, Tone> = {
  RESERVED: "info",
  ACTIVE: "good",
  COMPLETED: "idle",
  CANCELLED: "idle",
  EXPIRED: "warn",
};
