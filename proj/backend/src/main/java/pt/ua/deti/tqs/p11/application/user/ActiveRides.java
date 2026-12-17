package pt.ua.deti.tqs.p11.application.user;

import java.util.UUID;

/**
 * Port: whether a tourist has a ride in progress, an Active booking (KAN-2397). Owned by the
 * accounts and implemented for Booking (US04 to US06), so the accounts do not depend on Booking.
 */
public interface ActiveRides {

  boolean existFor(UUID touristId);
}
