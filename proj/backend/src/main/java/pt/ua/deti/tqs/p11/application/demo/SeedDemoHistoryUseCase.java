package pt.ua.deti.tqs.p11.application.demo;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pt.ua.deti.tqs.p11.application.billing.PaymentRepository;
import pt.ua.deti.tqs.p11.application.booking.BookingRepository;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleStateChangeRepository;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;
import pt.ua.deti.tqs.p11.application.pass.PassRepository;
import pt.ua.deti.tqs.p11.application.pass.PassTypeRepository;
import pt.ua.deti.tqs.p11.application.rules.RulesOfUseRepository;
import pt.ua.deti.tqs.p11.application.telemetry.FaultReportListener;
import pt.ua.deti.tqs.p11.application.user.PasswordHasher;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.billing.Payment;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingRules;
import pt.ua.deti.tqs.p11.domain.booking.BookingTerms;
import pt.ua.deti.tqs.p11.domain.booking.CancelReason;
import pt.ua.deti.tqs.p11.domain.booking.Settlement;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleStateChange;
import pt.ua.deti.tqs.p11.domain.maintenance.FaultCode;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.pass.Pass;
import pt.ua.deti.tqs.p11.domain.pass.PassType;
import pt.ua.deti.tqs.p11.domain.rules.RulesOfUse;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.Role;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * KAN-752: makes a fresh deploy look like a service in operation, so the dashboards (US07, US12,
 * US15) show meaningful values. For the {@link #DAYS} days before today (UTC) it records, for each
 * Available vehicle of the fleet, a timeline of rides (some reserved first, some late, so overtime
 * is charged), repairs with their closed tickets, and two reservations cancelled by a fault. The
 * vehicles of {@link #STRUGGLING_HUB} are repaired more often and for longer, so that hub is below
 * the SLA (BR22). Two faults are then reported now at that hub, so the operator sees open tickets.
 *
 * <p>Everything is built with the domain's own factories and saved through the ports, so the data
 * obeys the same rules as data made through the API. The data is synthetic: fictional names and
 * emails at demo.example, with passwords nobody knows; only the optional {@link DemoTourist}, given
 * from the environment, can log in.
 *
 * <p>The same seed gives the same data (only ids and the day it is relative to differ). It runs
 * once: if the first synthetic tourist exists, nothing is done.
 */
public class SeedDemoHistoryUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(SeedDemoHistoryUseCase.class);

  /** How many days of history, before today. */
  static final int DAYS = 14;

  /** The hub that is below the SLA. */
  static final String STRUGGLING_HUB = "hub-06";

  static final String DEMO_DOMAIN = "@demo.example";

  /** Fictional tourists; the first is also the marker that the history was seeded. */
  private static final List<String> TOURISTS =
      List.of(
          "Inês Valente",
          "Tomás Sequeira",
          "Marta Lobo",
          "Hugo Abreu",
          "Clara Teles",
          "Rafael Pinho",
          "Sara Gouveia",
          "Duarte Viana");

  private static final String TECHNICIAN = "Vasco Meireles";
  private static final List<FaultCode> FAULTS =
      List.of(
          new FaultCode("FLAT_TIRE"), new FaultCode("BRAKE_WEAR"), new FaultCode("LOW_BATTERY"));
  private static final Duration REPAIR_SLA = Duration.ofHours(24);

  /** The longest repair at a hub that is not struggling. */
  private static final Duration LONGEST_REPAIR = Duration.ofHours(8);

  private static final int FAULT_CANCELLATIONS = 2;
  private static final int FAULTS_NOW = 2;

  /** The ports the seeder writes through; grouped so the constructor stays readable. */
  public record Ports(
      VehicleRepository vehicles,
      HubRepository hubs,
      VehicleStateChangeRepository history,
      BookingRepository bookings,
      PaymentRepository payments,
      PassRepository passes,
      PassTypeRepository passTypes,
      RulesOfUseRepository rules,
      TicketRepository tickets,
      UserRepository users,
      PasswordHasher passwordHasher,
      FaultReportListener faults) {}

  private final Ports ports;
  private final Clock clock;
  private final Supplier<UUID> ids;
  private final long seed;

  public SeedDemoHistoryUseCase(Ports ports, Clock clock, Supplier<UUID> ids, long seed) {
    this.ports = Objects.requireNonNull(ports, "ports");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.seed = seed;
  }

  /**
   * @param demoTourist the tourist who can log in, or empty for none
   * @return true if the history was seeded; false if it already was, or there is no fleet
   */
  public boolean seed(Optional<DemoTourist> demoTourist) {
    if (ports.users().findByEmail(touristEmail(0)).isPresent()) {
      LOG.info("Demo history: already seeded");
      return false;
    }
    List<Vehicle> fleet =
        ports.vehicles().findAll().stream()
            .filter(vehicle -> vehicle.state() == VehicleState.AVAILABLE)
            .sorted(Comparator.comparing(vehicle -> vehicle.code().value()))
            .toList();
    if (fleet.isEmpty()) {
      LOG.warn("Demo history: no Available vehicle, nothing seeded");
      return false;
    }
    RulesOfUse rules =
        ports.rules().findCurrent().orElseThrow(() -> new IllegalStateException("No rules of use"));
    Map<UUID, Hub> hubs =
        ports.hubs().findAll().stream().collect(Collectors.toMap(Hub::id, Function.identity()));

    Instant today =
        LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant();
    Run run = new Run(new Random(seed), rules, accounts(demoTourist), today);
    for (Vehicle vehicle : fleet) {
      run.timeline(vehicle, isStruggling(hubs.get(vehicle.hubId())));
    }
    reportFaultsNow(fleet, hubs);
    LOG.info(
        "Demo history: {} days, {} bookings, {} closed tickets", DAYS, run.bookings, run.repairs);
    return true;
  }

  private static boolean isStruggling(Hub hub) {
    return hub != null && STRUGGLING_HUB.equals(hub.code().value());
  }

  private static EmailAddress touristEmail(int index) {
    String name = TOURISTS.get(index).toLowerCase().replace(' ', '.');
    String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return new EmailAddress(ascii + DEMO_DOMAIN);
  }

  /** The tourists rides are shared among, and the technician who closes the tickets. */
  private Accounts accounts(Optional<DemoTourist> demoTourist) {
    List<User> tourists = new ArrayList<>();
    for (int i = 0; i < TOURISTS.size(); i++) {
      tourists.add(
          ports
              .users()
              .save(User.guest(ids.get(), TOURISTS.get(i), touristEmail(i), unusablePassword())));
    }
    demoTourist.ifPresent(demo -> {
      EmailAddress email = new EmailAddress(demo.email());
      User user =
          ports
              .users()
              .findByEmail(email)
              .orElseGet(() ->
                  ports
                      .users()
                      .save(
                          User.guest(
                              ids.get(),
                              demo.name(),
                              email,
                              ports.passwordHasher().hash(demo.password()))));
      tourists.add(user);
    });
    User technician =
        ports
            .users()
            .save(
                User.account(
                    ids.get(),
                    TECHNICIAN,
                    new EmailAddress("vasco.meireles" + DEMO_DOMAIN),
                    unusablePassword(),
                    Role.OPERATOR,
                    true));
    return new Accounts(tourists, technician);
  }

  /** The hash of a random secret nobody is told, so the account cannot be logged in to. */
  private String unusablePassword() {
    return ports.passwordHasher().hash(UUID.randomUUID().toString());
  }

  /** US12: open tickets now, through the same path as the simulator's fault readings (BR18). */
  private void reportFaultsNow(List<Vehicle> fleet, Map<UUID, Hub> hubs) {
    fleet.stream()
        .filter(vehicle -> isStruggling(hubs.get(vehicle.hubId())))
        .limit(FAULTS_NOW)
        .forEach(vehicle -> ports.faults().faultReported(vehicle, FAULTS.get(1)));
  }

  private record Accounts(List<User> tourists, User technician) {}

  /** One seeding: the random source, what every booking needs, and what was made. */
  private final class Run {

    private final Random random;
    private final RulesOfUse rules;
    private final Accounts accounts;
    private final Instant start;
    private final Instant end;
    private int cancellationsLeft = FAULT_CANCELLATIONS;
    private int bookings;
    private int repairs;

    private Run(Random random, RulesOfUse rules, Accounts accounts, Instant today) {
      this.random = random;
      this.rules = rules;
      this.accounts = accounts;
      this.start = today.minus(Duration.ofDays(DAYS));
      this.end = today;
    }

    /**
     * The vehicle's days, one event after another: a pause, then a ride or a repair. It starts
     * Available at the first instant and ends Available before today; an event that would not end
     * before today is not started.
     */
    private void timeline(Vehicle vehicle, boolean struggling) {
      UUID hub = vehicle.hubId();
      record(vehicle, VehicleState.DEACTIVATED, VehicleState.AVAILABLE, start);
      Instant at = start;
      while (true) {
        at = at.plus(minutes(45, 360));
        boolean repair = random.nextDouble() < (struggling ? 0.22 : 0.012);
        Instant done =
            repair
                ? repairFrom(vehicle, VehicleState.AVAILABLE, at, struggling)
                : ride(vehicle, hub, at);
        if (done == null) {
          return;
        }
        at = done;
      }
    }

    /**
     * Available, maybe Reserved for a while, InUse, Available again. Some tourists are late, so
     * overtime is charged from the deposit (BR12); the rest of the deposit is released.
     *
     * @return when the vehicle is Available again, or null if the ride would not end before today
     */
    private Instant ride(Vehicle vehicle, UUID hub, Instant at) {
      boolean reserved = random.nextDouble() < 0.25;
      Duration waiting = reserved ? minutes(5, 20) : Duration.ZERO;
      Duration planned = minutes(30, 120);
      Duration late = random.nextDouble() < 0.18 ? minutes(5, 70) : Duration.ZERO;
      Instant startUse = at.plus(waiting);
      Instant endUse = startUse.plus(planned).plus(late);
      if (!endUse.isBefore(end)) {
        return null;
      }
      User tourist = accounts.tourists().get(random.nextInt(accounts.tourists().size()));
      BookingTerms terms = terms(tourist, vehicle, hub, at, startUse, planned);
      BookingRules bookingRules = BookingRules.of(rules, vehicle.type());

      if (reserved && cancellationsLeft > 0 && random.nextDouble() < 0.5) {
        return cancelledByFault(vehicle, tourist, terms, bookingRules, at);
      }

      Booking booking =
          reserved
              ? Booking.reserve(ids.get(), terms, bookingRules, depositReference()).start(startUse)
              : Booking.startNow(ids.get(), terms, bookingRules, depositReference());
      if (reserved) {
        record(vehicle, VehicleState.AVAILABLE, VehicleState.RESERVED, at);
        record(vehicle, VehicleState.RESERVED, VehicleState.IN_USE, startUse);
      } else {
        record(vehicle, VehicleState.AVAILABLE, VehicleState.IN_USE, startUse);
      }
      Booking completed = booking.complete(hub, endUse);
      record(vehicle, VehicleState.IN_USE, VehicleState.AVAILABLE, endUse);
      ports.bookings().save(completed);
      settleDeposit(completed, tourist, endUse);
      bookings++;
      return endUse;
    }

    /**
     * BR18: the vehicle breaks while Reserved; the booking is cancelled and the deposit released.
     */
    private Instant cancelledByFault(
        Vehicle vehicle, User tourist, BookingTerms terms, BookingRules bookingRules, Instant at) {
      Instant faultAt = at.plus(minutes(3, 10));
      if (!faultAt.plus(LONGEST_REPAIR).isBefore(end)) {
        return null; // the repair could run past today: leave the vehicle Available
      }
      Booking cancelled =
          Booking.reserve(ids.get(), terms, bookingRules, depositReference())
              .cancel(CancelReason.VEHICLE_FAULT);
      record(vehicle, VehicleState.AVAILABLE, VehicleState.RESERVED, at);
      Instant repaired = repairFrom(vehicle, VehicleState.RESERVED, faultAt, false);
      ports.bookings().save(cancelled);
      ports
          .payments()
          .save(
              Payment.depositReleased(
                  ids.get(),
                  tourist.id(),
                  bookingRules.deposit(),
                  cancelled.depositReference(),
                  cancelled.id(),
                  faultAt));
      cancellationsLeft--;
      bookings++;
      return repaired;
    }

    /**
     * Maintenance from a fault, then back to service when the ticket is closed (BR18, BR20).
     *
     * @return when the vehicle is Available again, or null if the repair would not end before today
     */
    private Instant repairFrom(Vehicle vehicle, VehicleState from, Instant at, boolean struggling) {
      Duration repairTime = struggling ? hours(10, 34) : hours(2, (int) LONGEST_REPAIR.toHours());
      Instant closed = at.plus(repairTime);
      if (!closed.isBefore(end)) {
        return null;
      }
      FaultCode fault = FAULTS.get(random.nextInt(FAULTS.size()));
      User technician = accounts.technician();
      MaintenanceTicket ticket =
          MaintenanceTicket.openFromFault(ids.get(), vehicle.id(), fault, at, REPAIR_SLA)
              .assignTo(technician)
              .start(technician.id())
              .close(
                  technician.id(),
                  "Fixed " + fault.value().toLowerCase().replace('_', ' '),
                  closed);
      record(vehicle, from, VehicleState.MAINTENANCE, at);
      record(vehicle, VehicleState.MAINTENANCE, VehicleState.AVAILABLE, closed);
      ports.tickets().save(ticket);
      repairs++;
      return closed;
    }

    /** A pass bought just before the booking, and its payment (US03). */
    private BookingTerms terms(
        User tourist,
        Vehicle vehicle,
        UUID hub,
        Instant bookedAt,
        Instant startUse,
        Duration planned) {
      PassType type = passTypeFor(vehicle);
      Instant paidAt = bookedAt.minus(minutes(2, 15));
      Pass pass =
          ports
              .passes()
              .save(Pass.issue(ids.get(), tourist.id(), type, null, type.basePrice(), paidAt));
      ports
          .payments()
          .save(
              Payment.captured(
                  ids.get(), tourist.id(), pass.price(), "demo-pass", pass.id(), paidAt));
      return new BookingTerms(
          tourist.id(), vehicle.id(), pass.id(), hub, startUse, startUse.plus(planned));
    }

    /**
     * The first pass type, by code, that allows the vehicle; not random, so it never shifts the
     * random draws when the client adds pass types.
     */
    private PassType passTypeFor(Vehicle vehicle) {
      return ports.passTypes().findAll().stream()
          .filter(type -> type.vehicleTypes().contains(vehicle.type()))
          .min(Comparator.comparing(PassType::code))
          .orElseThrow(() -> new IllegalStateException("No pass type allows " + vehicle.type()));
    }

    /** BR12, BR13: as DepositSettlement does at the end of a ride, without the gateway. */
    private void settleDeposit(Booking completed, User tourist, Instant at) {
      Settlement settlement = completed.settlement().orElseThrow();
      Payment deposit =
          settlement.captured().isZero()
              ? Payment.depositReleased(
                  ids.get(),
                  tourist.id(),
                  completed.rules().deposit(),
                  completed.depositReference(),
                  completed.id(),
                  at)
              : Payment.depositCaptured(
                  ids.get(),
                  tourist.id(),
                  completed.rules().deposit(),
                  settlement.captured(),
                  completed.depositReference(),
                  completed.id(),
                  at);
      ports.payments().save(deposit);
    }

    private String depositReference() {
      return "demo-" + ids.get();
    }

    private void record(Vehicle vehicle, VehicleState from, VehicleState to, Instant at) {
      ports.history().save(new VehicleStateChange(vehicle.id(), from, to, at, vehicle.hubId()));
    }

    private Duration minutes(int from, int to) {
      return Duration.ofMinutes(from + random.nextInt(to - from + 1));
    }

    private Duration hours(int from, int to) {
      return Duration.ofMinutes(60L * from + random.nextInt(60 * (to - from) + 1));
    }
  }
}
