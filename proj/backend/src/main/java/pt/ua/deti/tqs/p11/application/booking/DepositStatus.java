package pt.ua.deti.tqs.p11.application.booking;

/**
 * US07: where the deposit of a booking is, as the payments table records it (BR11, BR13). A stable
 * code: the API returns it and the frontend translates it.
 */
public enum DepositStatus {
  /** Held on the card: the booking is ongoing, or its settlement did not go through yet. */
  HELD,
  /** The overtime charge was taken from it and the rest given back. */
  CAPTURED,
  /** Given back whole. */
  RELEASED
}
