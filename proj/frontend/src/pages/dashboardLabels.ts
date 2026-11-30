import type { BookingState, CancelReason } from "../api/bookings";

/**
 * US07: the words for the codes the dashboard receives (states, cancellation reasons), kept in one
 * place so the translations of US16 replace this file and nothing else.
 */
export const STATE_LABELS: Record<BookingState, string> = {
  RESERVED: "Reserved",
  ACTIVE: "In progress",
  COMPLETED: "Ended",
  CANCELLED: "Cancelled",
  EXPIRED: "Expired",
};

/** BR13, BR18. */
export const CANCEL_REASON_LABELS: Record<CancelReason, string> = {
  TOURIST: "You cancelled it.",
  VEHICLE_FAULT: "The vehicle reported a fault.",
};

export const NOT_STARTED_IN_TIME = "Not started in time.";
export const NO_RIDES = "No rides yet.";
export const NOTHING_NOW = "No ride in progress or booked.";
export const OVERTIME_MAY_APPLY = "Past the planned end: overtime may apply.";

export function depositReleased(amount: string, currency: string): string {
  return `Your deposit of ${amount} ${currency} was released in full.`;
}

/** A settlement the gateway did not do yet: the deposit is still held (BR13). */
export function settlementPending(amount: string, currency: string): string {
  return `Settlement pending: your deposit of ${amount} ${currency} is still held.`;
}

/** The elapsed time of a ride as h:mm:ss; never negative. */
export function formatElapsed(seconds: number): string {
  const total = Math.max(0, Math.floor(seconds));
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const rest = total % 60;
  return `${hours}:${String(minutes).padStart(2, "0")}:${String(rest).padStart(2, "0")}`;
}