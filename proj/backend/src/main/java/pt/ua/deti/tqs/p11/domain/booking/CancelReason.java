package pt.ua.deti.tqs.p11.domain.booking;

/**
 * Why a booking was cancelled, as a stable code: it is what the database keeps and what the API
 * returns, and the frontend translates it into the tourist's language (US07, US16). Never rename a
 * value: the rows and the translation files use these names.
 */
public enum CancelReason {
  /** BR13: the tourist cancelled their reservation; the whole deposit is given back. */
  TOURIST,
  /** BR18: the reserved vehicle reported a fault; the whole deposit is given back. */
  VEHICLE_FAULT
}
