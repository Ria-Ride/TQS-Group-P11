package pt.ua.deti.tqs.p11.application.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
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
import pt.ua.deti.tqs.p11.domain.billing.Money;
import pt.ua.deti.tqs.p11.domain.billing.Payment;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingState;
import pt.ua.deti.tqs.p11.domain.booking.CancelReason;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleStateChange;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;
import pt.ua.deti.tqs.p11.domain.kpi.HistoryTally;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.maintenance.TicketState;
import pt.ua.deti.tqs.p11.domain.pass.Pass;
import pt.ua.deti.tqs.p11.domain.pass.PassType;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.User;
import pt.ua.deti.tqs.p11.support.TestRules;
import tools.jackson.databind.json.JsonMapper;

/**
 * KAN-752: the demo history that makes the dashboards (US07, US12, US15) show something on a fresh
 * deploy. The fleet is the real demo fleet (demo/fleet.json), so the random draws are those of a
 * real start; ports are mocks that keep what is saved, and the KPIs are computed from it with the
 * real domain.
 */
class SeedDemoHistoryUseCaseTest {

  private static final Instant NOW = Instant.parse("2026-12-05T10:30:00Z");
  private static final Instant TODAY = Instant.parse("2026-12-05T00:00:00Z");
  private static final Instant FIRST_DAY = TODAY.minus(Duration.ofDays(14));
  private static final long SEED = 752L;
  private static final ServiceLevel SLA = new ServiceLevel(new BigDecimal("90.0"));
  private static final ServiceLevel HEALTHY = new ServiceLevel(new BigDecimal("93.0"));
  private static final PassType DAY_PASS =
      new PassType(
          UUID.fromString("9a000000-0000-4000-8000-000000000001"),
          "DAY",
          "Day pass",
          1,
          Money.of("8.00"),
          Set.of(VehicleType.E_BIKE, VehicleType.E_SCOOTER));
  private static final DemoTourist LENA =
      new DemoTourist("Lena Moura", "lena.moura@example.com", "Demo-pass-1");

  private final VehicleRepository vehicles = mock(VehicleRepository.class);
  private final HubRepository hubs = mock(HubRepository.class);
  private final VehicleStateChangeRepository history = mock(VehicleStateChangeRepository.class);
  private final BookingRepository bookings = mock(BookingRepository.class);
  private final PaymentRepository payments = mock(PaymentRepository.class);
  private final PassRepository passes = mock(PassRepository.class);
  private final PassTypeRepository passTypes = mock(PassTypeRepository.class);
  private final RulesOfUseRepository rules = mock(RulesOfUseRepository.class);
  private final TicketRepository tickets = mock(TicketRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final PasswordHasher hasher = mock(PasswordHasher.class);
  private final FaultReportListener faults = mock(FaultReportListener.class);

  private final List<Hub> fleetHubs = new ArrayList<>();
  private final List<Vehicle> fleetVehicles = new ArrayList<>();
  private final List<VehicleStateChange> savedHistory = new ArrayList<>();
  private final List<Booking> savedBookings = new ArrayList<>();
  private final List<Payment> savedPayments = new ArrayList<>();
  private final List<Pass> savedPasses = new ArrayList<>();
  private final List<MaintenanceTicket> savedTickets = new ArrayList<>();
  private final List<User> savedUsers = new ArrayList<>();

  /** The file the demo fleet is registered from, so the random draws are the real ones. */
  record DemoFleet(List<DemoHub> hubs, List<DemoVehicle> vehicles) {}

  record DemoHub(String code, String name, double latitude, double longitude, int capacity) {}

  record DemoVehicle(String code, VehicleType type, String hub) {}

  @BeforeEach
  void theDemoFleet() throws IOException {
    DemoFleet file;
    try (InputStream in = getClass().getResourceAsStream("/demo/fleet.json")) {
      file = JsonMapper.builder().build().readValue(in, DemoFleet.class);
    }
    for (DemoHub demo : file.hubs()) {
      fleetHubs.add(
          new Hub(
              UUID.nameUUIDFromBytes(demo.code().getBytes(StandardCharsets.UTF_8)),
              FleetCode.of(demo.code()),
              demo.name(),
              new GeoPosition(demo.latitude(), demo.longitude()),
              demo.capacity()));
    }
    for (DemoVehicle demo : file.vehicles()) {
      fleetVehicles.add(
          new Vehicle(
              UUID.nameUUIDFromBytes(demo.code().getBytes(StandardCharsets.UTF_8)),
              FleetCode.of(demo.code()),
              demo.type(),
              VehicleState.AVAILABLE,
              hub(demo.hub()).id()));
    }
    when(hubs.findAll()).thenReturn(fleetHubs);
    when(vehicles.findAll()).thenReturn(fleetVehicles);
    when(passTypes.findAll()).thenReturn(List.of(DAY_PASS));
    when(rules.findCurrent()).thenReturn(Optional.of(TestRules.bookingRules()));
    when(users.findByEmail(any())).thenReturn(Optional.empty());
    when(hasher.hash(any())).thenAnswer(call -> "hash:" + call.getArgument(0));
    keep(history, savedHistory, VehicleStateChange.class);
    doAnswer(call -> savedBookings.add(call.getArgument(0)) ? call.getArgument(0) : null)
        .when(bookings)
        .save(any());
    doAnswer(call -> savedPayments.add(call.getArgument(0))).when(payments).save(any());
    doAnswer(call -> savedPasses.add(call.getArgument(0)) ? call.getArgument(0) : null)
        .when(passes)
        .save(any());
    doAnswer(call -> savedTickets.add(call.getArgument(0)) ? call.getArgument(0) : null)
        .when(tickets)
        .save(any());
    doAnswer(call -> savedUsers.add(call.getArgument(0)) ? call.getArgument(0) : null)
        .when(users)
        .save(any());
  }

  private static <T> void keep(VehicleStateChangeRepository port, List<T> into, Class<T> type) {
    doAnswer(call -> into.add(type.cast(call.getArgument(0)))).when(port).save(any());
  }

  private SeedDemoHistoryUseCase useCase() {
    return new SeedDemoHistoryUseCase(
        new SeedDemoHistoryUseCase.Ports(
            vehicles, hubs, history, bookings, payments, passes, passTypes, rules, tickets, users,
            hasher, faults),
        Clock.fixed(NOW, ZoneOffset.UTC),
        UUID::randomUUID,
        SEED);
  }

  private Hub hub(String code) {
    return fleetHubs.stream().filter(h -> h.code().value().equals(code)).findFirst().orElseThrow();
  }

  /** What the KPIs would read from that instant to today: each vehicle's changes in time order. */
  private HistoryTally tally(Instant from) {
    List<VehicleStateChange> ordered =
        savedHistory.stream()
            .sorted(
                Comparator.comparing(VehicleStateChange::vehicleId)
                    .thenComparing(VehicleStateChange::at))
            .toList();
    return HistoryTally.of(ordered, from, TODAY);
  }

  // ------------------------------------------------------------- BR22 history

  @Test
  void seed_recordsFourteenDaysOfHistoryBeforeToday() {
    assertThat(useCase().seed(Optional.empty())).isTrue();

    assertThat(savedHistory).isNotEmpty();
    assertThat(savedHistory)
        .allSatisfy(change -> assertThat(change.at()).isBetween(FIRST_DAY, TODAY));
    assertThat(savedHistory).allSatisfy(change -> assertThat(change.hubId()).isNotNull());
  }

  /** Each vehicle's history ends Available, as it is now, so the next real change follows it. */
  @Test
  void seed_eachVehicleEndsAvailable() {
    useCase().seed(Optional.empty());

    assertThat(savedHistory).isNotEmpty();
    savedHistory.stream()
        .collect(
            Collectors.groupingBy(
                VehicleStateChange::vehicleId,
                Collectors.maxBy(Comparator.comparing(VehicleStateChange::at))))
        .values()
        .forEach(last -> assertThat(last.orElseThrow().to()).isEqualTo(VehicleState.AVAILABLE));
  }

  /**
   * Over the 14 days and over the last 7 (the KPI page's default), hub-06 is below the SLA and
   * every other hub is clearly above it, so chance never flags a second hub.
   */
  @ParameterizedTest(name = "last {0} days")
  @ValueSource(ints = {14, 7})
  void seed_hub06IsBelowTheSlaAndEveryOtherHubIsWellAbove(int days) {
    useCase().seed(Optional.empty());
    HistoryTally tally = tally(TODAY.minus(Duration.ofDays(days)));

    assertThat(tally.hub(hub("hub-06").id()).isBelow(SLA)).isTrue();
    fleetHubs.stream()
        .filter(h -> !h.code().value().equals("hub-06"))
        .forEach(
            h -> assertThat(tally.hub(h.id()).isBelow(HEALTHY)).as(h.code().value()).isFalse());
  }

  // ------------------------------------------------------------- bookings and payments

  @Test
  void seed_ridesEveryDayWithSomeOvertime() {
    useCase().seed(Optional.empty());

    List<Booking> completed =
        savedBookings.stream().filter(b -> b.state() == BookingState.COMPLETED).toList();
    assertThat(completed).hasSizeGreaterThan(14 * 6);
    assertThat(completed)
        .filteredOn(b -> b.lateBy().filter(late -> !late.isZero()).isPresent())
        .isNotEmpty();
    assertThat(completed)
        .filteredOn(b -> b.settlement().orElseThrow().captured().isZero())
        .isNotEmpty();
  }

  @Test
  void seed_twoReservationsAreCancelledByAFault() {
    useCase().seed(Optional.empty());

    assertThat(savedBookings)
        .filteredOn(b -> b.state() == BookingState.CANCELLED)
        .extracting(Booking::cancelReason)
        .containsExactly(CancelReason.VEHICLE_FAULT, CancelReason.VEHICLE_FAULT);
  }

  @Test
  void seed_everyBookingHasItsPassAndItsSettledDeposit() {
    useCase().seed(Optional.empty());

    Set<UUID> passIds = savedPasses.stream().map(Pass::id).collect(Collectors.toSet());
    Map<UUID, Payment> depositsByBooking =
        savedPayments.stream()
            .filter(p -> p.bookingId().isPresent())
            .collect(Collectors.toMap(p -> p.bookingId().orElseThrow(), Function.identity()));
    assertThat(savedBookings)
        .allSatisfy(booking -> {
          assertThat(passIds).contains(booking.terms().passId());
          assertThat(depositsByBooking).containsKey(booking.id());
        });
    assertThat(savedPayments).filteredOn(p -> p.passId().isPresent()).hasSameSizeAs(savedPasses);
  }

  // ------------------------------------------------------------- maintenance

  @Test
  void seed_closesTicketsWithRepairTimesOfHours() {
    useCase().seed(Optional.empty());

    assertThat(savedTickets).isNotEmpty();
    assertThat(savedTickets)
        .allSatisfy(ticket -> {
          assertThat(ticket.state()).isEqualTo(TicketState.CLOSED);
          assertThat(Duration.between(ticket.openedAt(), ticket.closedAt()))
              .isBetween(Duration.ofHours(1), Duration.ofHours(36));
        });
  }

  /**
   * US12: the operator dashboard shows open tickets; they are opened now, as the simulator would.
   */
  @Test
  void seed_reportsTwoFaultsNowAtTheStrugglingHub() {
    useCase().seed(Optional.empty());

    ArgumentCaptor<Vehicle> reported = ArgumentCaptor.forClass(Vehicle.class);
    verify(faults, times(2)).faultReported(reported.capture(), any());
    assertThat(reported.getAllValues()).extracting(Vehicle::hubId).containsOnly(hub("hub-06").id());
  }

  // ------------------------------------------------------------- tourists

  @Test
  void seed_withADemoTourist_givesThemALoginAndPastRides() {
    useCase().seed(Optional.of(LENA));

    User lena =
        savedUsers.stream()
            .filter(u -> u.email().equals(new EmailAddress(LENA.email())))
            .findFirst()
            .orElseThrow();
    assertThat(lena.passwordHash()).isEqualTo("hash:" + LENA.password());
    assertThat(savedBookings).filteredOn(b -> b.terms().accountId().equals(lena.id())).isNotEmpty();
  }

  @Test
  void seed_withoutADemoTourist_createsOnlyAccountsNobodyCanLogInTo() {
    useCase().seed(Optional.empty());

    assertThat(savedUsers).isNotEmpty();
    assertThat(savedUsers)
        .allSatisfy(user -> assertThat(user.email().value()).endsWith("@demo.example"));
  }

  // ------------------------------------------------------------- once, and the same each time

  @Test
  void seed_alreadySeeded_savesNothing() {
    when(users.findByEmail(any()))
        .thenReturn(
            Optional.of(
                User.guest(UUID.randomUUID(), "Someone", new EmailAddress("x@demo.example"), "h")));

    assertThat(useCase().seed(Optional.of(LENA))).isFalse();

    verify(history, never()).save(any());
    verify(bookings, never()).save(any());
    verify(faults, never()).faultReported(any(), any());
  }

  @Test
  void seed_noFleet_savesNothing() {
    when(vehicles.findAll()).thenReturn(List.of());

    assertThat(useCase().seed(Optional.empty())).isFalse();

    verify(history, never()).save(any());
  }

  @Test
  void seed_sameSeed_sameData() {
    useCase().seed(Optional.empty());
    List<String> first = shape();
    assertThat(first).isNotEmpty();
    clearSaved();

    useCase().seed(Optional.empty());

    assertThat(shape()).isEqualTo(first);
  }

  /** The data without its random ids. */
  private List<String> shape() {
    List<String> shape = new ArrayList<>();
    savedHistory.forEach(c -> shape.add(c.from() + ">" + c.to() + "@" + c.at()));
    savedBookings.forEach(b -> shape.add(b.state() + "@" + b.terms().plannedStart()));
    return shape;
  }

  private void clearSaved() {
    savedHistory.clear();
    savedBookings.clear();
    savedPayments.clear();
    savedPasses.clear();
    savedTickets.clear();
    savedUsers.clear();
  }
}
