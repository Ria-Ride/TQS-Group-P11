package pt.ua.deti.tqs.p11.application.booking;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import pt.ua.deti.tqs.p11.application.ResultPage;
import pt.ua.deti.tqs.p11.application.billing.PaymentRepository;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.domain.billing.Payment;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;

/**
 * US07: the tourist's dashboard, their ongoing bookings (Active, Reserved) and one page of the past
 * ones, each with its vehicle, hubs, elapsed time and what happened to its deposit. Always the
 * caller's own bookings (BR23): the account comes from the access token, never from the request.
 *
 * <p>Read only. The deposits, hubs and vehicles of all the bookings shown are read once each, so
 * the dashboard costs the same few queries however many bookings it has. The elapsed time of the
 * active ride is taken from the injected clock.
 */
public class TouristDashboardUseCase {

  /** The most past bookings one page can have, so one request never reads the whole history. */
  public static final int MAX_PAGE_SIZE = 50;

  private final BookingRepository bookings;
  private final PaymentRepository payments;
  private final HubRepository hubs;
  private final VehicleRepository vehicles;
  private final Clock clock;

  public TouristDashboardUseCase(
      BookingRepository bookings,
      PaymentRepository payments,
      HubRepository hubs,
      VehicleRepository vehicles,
      Clock clock) {
    this.bookings = Objects.requireNonNull(bookings, "bookings");
    this.payments = Objects.requireNonNull(payments, "payments");
    this.hubs = Objects.requireNonNull(hubs, "hubs");
    this.vehicles = Objects.requireNonNull(vehicles, "vehicles");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * @param page the page of past bookings, from 0
   * @param size how many past bookings a page has, from 1 to {@link #MAX_PAGE_SIZE}
   * @throws IllegalArgumentException if the page or the size is out of range
   */
  public TouristDashboard dashboardOf(UUID accountId, int page, int size) {
    Objects.requireNonNull(accountId, "accountId");
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException(
          "page must be 0 or more and size from 1 to %d: page %d, size %d"
              .formatted(MAX_PAGE_SIZE, page, size));
    }
    List<Booking> ongoing = bookings.findOngoingByAccount(accountId);
    ResultPage<Booking> past = bookings.findPastByAccount(accountId, page, size);
    List<Booking> shown = Stream.concat(ongoing.stream(), past.items().stream()).toList();
    if (shown.isEmpty()) {
      // No booking to show: the page keeps the repository's total (a page past the end has some).
      return new TouristDashboard(
          List.of(), new ResultPage<>(List.of(), page, size, past.totalItems()));
    }
    Details details = detailsOf(shown);
    return new TouristDashboard(ongoing.stream().map(details::of).toList(), past.map(details::of));
  }

  /** The deposits, hubs and vehicles of these bookings, one read each. */
  private Details detailsOf(List<Booking> shown) {
    Set<UUID> bookingIds = new HashSet<>();
    Set<UUID> hubIds = new HashSet<>();
    Set<UUID> vehicleIds = new HashSet<>();
    for (Booking booking : shown) {
      bookingIds.add(booking.id());
      hubIds.add(booking.terms().startHubId());
      if (booking.endHubId() != null) {
        hubIds.add(booking.endHubId());
      }
      vehicleIds.add(booking.terms().vehicleId());
    }
    Map<UUID, Payment> deposits =
        payments.findDepositsOfBookings(bookingIds).stream()
            .filter(deposit -> deposit.booking() != null)
            .collect(Collectors.toMap(Payment::booking, Function.identity()));
    Map<UUID, Hub> hubsById =
        hubs.findAllById(hubIds).stream().collect(Collectors.toMap(Hub::id, Function.identity()));
    Map<UUID, Vehicle> vehiclesById =
        vehicles.findAllById(vehicleIds).stream()
            .collect(Collectors.toMap(Vehicle::id, Function.identity()));
    return new Details(deposits, hubsById, vehiclesById, clock.instant());
  }

  /** What the bookings shown point to, already read, and the moment of the request. */
  private record Details(
      Map<UUID, Payment> deposits, Map<UUID, Hub> hubs, Map<UUID, Vehicle> vehicles, Instant now) {

    DashboardBooking of(Booking booking) {
      UUID endHubId = booking.endHubId();
      return new DashboardBooking(
          booking,
          found(vehicles, booking.terms().vehicleId(), "vehicle"),
          found(hubs, booking.terms().startHubId(), "hub"),
          endHubId == null ? null : found(hubs, endHubId, "hub"),
          booking.elapsedAt(now).orElse(null),
          DepositOutcome.of(
              booking.rules().deposit(), Optional.ofNullable(deposits.get(booking.id()))));
    }

    /** Bookings point to their vehicle and hubs by foreign keys, so a missing one is a bug. */
    private static <T> T found(Map<UUID, T> byId, UUID id, String what) {
      T value = byId.get(id);
      if (value == null) {
        throw new IllegalStateException(
            "A booking points to a %s that does not exist: %s".formatted(what, id));
      }
      return value;
    }
  }
}
