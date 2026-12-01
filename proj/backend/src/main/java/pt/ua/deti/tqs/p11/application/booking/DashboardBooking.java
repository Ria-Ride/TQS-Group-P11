package pt.ua.deti.tqs.p11.application.booking;

import java.time.Duration;
import java.util.Objects;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;

/**
 * US07: one booking as the tourist's dashboard shows it, with what the booking alone does not have:
 * its vehicle and hubs, how long it has been going, and what happened to its deposit.
 *
 * @param endHub the hub the ride ended at; null until the booking is Completed
 * @param elapsed how long an Active ride has been going; null for any other state
 */
public record DashboardBooking(
    Booking booking,
    Vehicle vehicle,
    Hub startHub,
    Hub endHub,
    Duration elapsed,
    DepositOutcome deposit) {

  public DashboardBooking {
    Objects.requireNonNull(booking, "booking");
    Objects.requireNonNull(vehicle, "vehicle");
    Objects.requireNonNull(startHub, "startHub");
    Objects.requireNonNull(deposit, "deposit");
  }
}
