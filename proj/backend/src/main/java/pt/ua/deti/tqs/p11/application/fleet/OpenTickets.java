package pt.ua.deti.tqs.p11.application.fleet;

import java.util.UUID;

/**
 * Port: the open maintenance tickets of a vehicle (BR16: activation needs none, retirement cancels
 * them). Owned by Fleet and implemented for Maintenance (US10), so Fleet does not depend on
 * Maintenance.
 */
public interface OpenTickets {

  boolean existFor(UUID vehicleId);

  /** Cancels every open ticket of the vehicle, which the caller has locked. */
  void cancelFor(UUID vehicleId);
}
