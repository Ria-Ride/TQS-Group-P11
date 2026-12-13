package pt.ua.deti.tqs.p11.adapter.in.demo;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pt.ua.deti.tqs.p11.application.booking.EndUseUseCase;
import pt.ua.deti.tqs.p11.application.booking.ManageBookingUseCase;
import pt.ua.deti.tqs.p11.application.booking.Requester;
import pt.ua.deti.tqs.p11.application.booking.StartUseCommand;
import pt.ua.deti.tqs.p11.application.booking.StartUseUseCase;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.SearchedVehicle;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleSearchUseCase;
import pt.ua.deti.tqs.p11.application.pass.BuyPassCommand;
import pt.ua.deti.tqs.p11.application.pass.PassPurchaseUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingState;
import pt.ua.deti.tqs.p11.domain.fleet.Bookability;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;
import pt.ua.deti.tqs.p11.domain.pass.Pass;
import pt.ua.deti.tqs.p11.domain.pass.PassType;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * Martha Keller, the tourist of the demo (KAN-2351). A driving adapter that uses the same use cases
 * a tourist does: every so often she takes a bookable vehicle at a hub chosen at random (US04),
 * buying first a pass that covers the ride if she has none (US03), and when her planned ride time
 * is over she ends it at the hub where the vehicle is (US06).
 *
 * <p>The simulator takes an unlocked vehicle to another hub. The lock answer does not say which
 * one, so she ends at the hub nearest to the vehicle's last reported position, when it is within
 * {@value #AT_HUB_METERS} m; until then, or if the vehicle does not lock, she rides on and tries
 * again on the next call. Payments use the simulated gateway's approving test card.
 */
public class TouristPersona {

  private static final Logger LOG = LoggerFactory.getLogger(TouristPersona.class);

  /** How close to a hub a vehicle must be reported to count as there. */
  static final double AT_HUB_METERS = 30;

  /** The simulated gateway's card that always approves. */
  static final String PAYMENT_TOKEN = "tok_approve";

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
      VehicleRepository vehicles) {

    public Ports {
      Objects.requireNonNull(users, "users");
      Objects.requireNonNull(passes, "passes");
      Objects.requireNonNull(hubs, "hubs");
      Objects.requireNonNull(search, "search");
      Objects.requireNonNull(rides, "rides");
      Objects.requireNonNull(bookings, "bookings");
      Objects.requireNonNull(ends, "ends");
      Objects.requireNonNull(vehicles, "vehicles");
    }
  }

  private final Ports ports;
  private final EmailAddress me;
  private final Clock clock;
  private final RandomGenerator random;
  private final Duration shortestRide;
  private final Duration longestRide;
  private final Duration interval;
  private Instant nextRideAt = Instant.MIN;

  /**
   * @param interval how long she waits after a ride before the next one
   * @throws IllegalArgumentException if the shortest ride is not positive, the longest is shorter
   *     than it, or the interval is negative
   */
  public TouristPersona(
      Ports ports,
      EmailAddress me,
      Clock clock,
      RandomGenerator random,
      Duration shortestRide,
      Duration longestRide,
      Duration interval) {
    this.ports = Objects.requireNonNull(ports, "ports");
    this.me = Objects.requireNonNull(me, "me");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.random = Objects.requireNonNull(random, "random");
    this.shortestRide = Objects.requireNonNull(shortestRide, "shortestRide");
    this.longestRide = Objects.requireNonNull(longestRide, "longestRide");
    this.interval = Objects.requireNonNull(interval, "interval");
    if (shortestRide.isNegative() || shortestRide.isZero()) {
      throw new IllegalArgumentException("A ride takes some time: " + shortestRide);
    }
    if (longestRide.compareTo(shortestRide) < 0) {
      throw new IllegalArgumentException(
          "The longest ride (%s) is shorter than the shortest (%s)"
              .formatted(longestRide, shortestRide));
    }
    if (interval.isNegative()) {
      throw new IllegalArgumentException("The interval cannot be negative: " + interval);
    }
  }

  /** One call: goes on with the ride she is on, or starts one when it is time. */
  public synchronized Step ride() {
    Optional<User> account = ports.users().findByEmail(me);
    if (account.isEmpty()) {
      LOG.warn("Demo tourist {} has no account: no ride", me.value());
      return Step.NOTHING;
    }
    UUID myId = account.get().id();
    Instant now = clock.instant();
    Optional<Booking> active =
        ports.bookings().listOf(myId).stream()
            .filter(booking -> booking.state() == BookingState.ACTIVE)
            .findFirst();
    if (active.isPresent()) {
      return goOn(active.get(), myId, now);
    }
    if (now.isBefore(nextRideAt)) {
      return Step.NOTHING;
    }
    return start(myId, now);
  }

  private Step goOn(Booking ride, UUID myId, Instant now) {
    if (now.isBefore(ride.terms().plannedEnd())) {
      return Step.RIDING;
    }
    Optional<Hub> hub =
        ports
            .vehicles()
            .findById(ride.terms().vehicleId())
            .flatMap(Vehicle::lastPosition)
            .flatMap(this::hubAt);
    if (hub.isEmpty()) {
      return Step.RIDING;
    }
    try {
      ports.ends().end(ride.id(), hub.get().id(), new Requester(myId, false));
    } catch (RuntimeException e) {
      LOG.info("Demo tourist could not end ride {} yet: {}", ride.id(), e.getMessage());
      return Step.RIDING;
    }
    nextRideAt = now.plus(interval);
    LOG.info("Demo tourist ended ride {} at {}", ride.id(), hub.get().code().value());
    return Step.ENDED;
  }

  private Optional<Hub> hubAt(GeoPosition position) {
    return ports.hubs().findAll().stream()
        .filter(hub -> hub.position().distanceInMetersTo(position) <= AT_HUB_METERS)
        .min(Comparator.comparingDouble(hub -> hub.position().distanceInMetersTo(position)));
  }

  private Step start(UUID myId, Instant now) {
    Instant plannedEnd = now.plus(rideTime());
    Optional<Vehicle> vehicle = bookableVehicle();
    if (vehicle.isEmpty()) {
      LOG.info("Demo tourist found no bookable vehicle");
      return Step.NOTHING;
    }
    try {
      ensurePass(myId, vehicle.get().type(), plannedEnd);
      ports.rides().start(new StartUseCommand(myId, vehicle.get().id(), plannedEnd, PAYMENT_TOKEN));
    } catch (RuntimeException e) {
      LOG.info("Demo tourist could not start a ride: {}", e.getMessage());
      return Step.NOTHING;
    }
    LOG.info("Demo tourist started a ride on {}", vehicle.get().code().value());
    return Step.STARTED;
  }

  /** A bookable vehicle at the first hub that has one, the hubs visited in random order. */
  private Optional<Vehicle> bookableVehicle() {
    List<Hub> hubs = new ArrayList<>(ports.hubs().findAll());
    Collections.shuffle(hubs, Random.from(random));
    for (Hub hub : hubs) {
      Optional<Vehicle> found =
          ports.search().search(hub.id()).stream()
              .filter(searched -> searched.bookability() == Bookability.BOOKABLE)
              .map(SearchedVehicle::vehicle)
              .findFirst();
      if (found.isPresent()) {
        return found;
      }
    }
    return Optional.empty();
  }

  /** Buys the longest pass that allows the vehicle, unless one she has covers the whole ride. */
  private void ensurePass(UUID myId, VehicleType type, Instant plannedEnd) {
    List<PassType> types = ports.passes().passTypes();
    boolean covered =
        ports.passes().passesOf(myId).stream()
            .filter(pass -> !pass.validTo().isBefore(plannedEnd))
            .anyMatch(pass -> allows(types, pass, type));
    if (covered) {
      return;
    }
    types.stream()
        .filter(passType -> passType.vehicleTypes().contains(type))
        .max(Comparator.comparingInt(PassType::validityDays))
        .ifPresent(passType ->
            ports.passes().buy(new BuyPassCommand(myId, passType.id(), null, PAYMENT_TOKEN)));
  }

  private static boolean allows(List<PassType> types, Pass pass, VehicleType type) {
    return types.stream()
        .anyMatch(passType ->
            passType.id().equals(pass.passTypeId()) && passType.vehicleTypes().contains(type));
  }

  private Duration rideTime() {
    long spread = longestRide.minus(shortestRide).toSeconds();
    return shortestRide.plusSeconds(spread == 0 ? 0 : random.nextLong(spread + 1));
  }
}
