package pt.ua.deti.tqs.p11.adapter.in.demo;

import java.time.Clock;
import java.time.Duration;
import java.util.random.RandomGenerator;
import pt.ua.deti.tqs.p11.application.booking.EndUseUseCase;
import pt.ua.deti.tqs.p11.application.booking.ManageBookingUseCase;
import pt.ua.deti.tqs.p11.application.booking.StartUseUseCase;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleSearchUseCase;
import pt.ua.deti.tqs.p11.application.pass.PassPurchaseUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;

/** Not implemented yet (red step of KAN-2351). */
public class TouristPersona {

  /** What one call did. */
  public enum Step {
    NOTHING,
    STARTED,
    RIDING,
    ENDED
  }

  /** The use cases and repositories she works through. */
  public record Ports(
      UserRepository users,
      PassPurchaseUseCase passes,
      HubRepository hubs,
      VehicleSearchUseCase search,
      StartUseUseCase rides,
      ManageBookingUseCase bookings,
      EndUseUseCase ends,
      VehicleRepository vehicles) {}

  public TouristPersona(
      Ports ports,
      EmailAddress me,
      Clock clock,
      RandomGenerator random,
      Duration shortestRide,
      Duration longestRide,
      Duration interval) {
    // Not implemented yet.
  }

  public Step ride() {
    return Step.NOTHING;
  }
}
