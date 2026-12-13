package pt.ua.deti.tqs.p11.adapter.in.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.application.booking.EndUseUseCase;
import pt.ua.deti.tqs.p11.application.booking.ManageBookingUseCase;
import pt.ua.deti.tqs.p11.application.booking.Requester;
import pt.ua.deti.tqs.p11.application.booking.StartUseCommand;
import pt.ua.deti.tqs.p11.application.booking.StartUseUseCase;
import pt.ua.deti.tqs.p11.application.booking.VehicleNotLockedException;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.SearchedVehicle;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleSearchUseCase;
import pt.ua.deti.tqs.p11.application.pass.BuyPassCommand;
import pt.ua.deti.tqs.p11.application.pass.PassPurchaseUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.billing.Money;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingRules;
import pt.ua.deti.tqs.p11.domain.booking.BookingTerms;
import pt.ua.deti.tqs.p11.domain.fleet.BatteryLevel;
import pt.ua.deti.tqs.p11.domain.fleet.Bookability;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.LockState;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;
import pt.ua.deti.tqs.p11.domain.pass.Pass;
import pt.ua.deti.tqs.p11.domain.pass.PassType;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.Role;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * Martha, the tourist persona (KAN-2351): she rides a vehicle from one hub to another every so
 * often, with a pass that covers the ride, and ends it at the hub where the vehicle arrived.
 */
@ExtendWith(MockitoExtension.class)
class TouristPersonaTest {

  private static final Instant NOW = Instant.parse("2026-12-09T18:00:00Z");
  private static final Duration RIDE = Duration.ofMinutes(10);
  private static final Duration INTERVAL = Duration.ofMinutes(15);
  private static final EmailAddress MARTHA_EMAIL = new EmailAddress("martha.keller@demo.example");
  private static final UUID MARTHA_ID = UUID.fromString("00000000-0000-4000-8000-000000000004");
  private static final User MARTHA =
      User.account(MARTHA_ID, "Martha Keller", MARTHA_EMAIL, "x", Role.END_USER, false);
  private static final Hub STATION =
      new Hub(
          new UUID(2, 1), FleetCode.of("hub-01"), "Estação", new GeoPosition(40.6443, -8.6455), 10);
  private static final Hub FORUM =
      new Hub(
          new UUID(2, 2), FleetCode.of("hub-02"), "Fórum", new GeoPosition(40.6412, -8.6501), 10);
  private static final PassType ONE_DAY =
      new PassType(
          new UUID(3, 1),
          "ONE_DAY",
          "Day pass",
          1,
          Money.of("8.00"),
          Set.of(VehicleType.E_BIKE, VehicleType.E_SCOOTER));
  private static final PassType THREE_DAYS =
      new PassType(
          new UUID(3, 3),
          "MULTI_DAY",
          "Multi-day pass",
          3,
          Money.of("20.00"),
          Set.of(VehicleType.E_BIKE, VehicleType.E_SCOOTER));
  private static final PassType SCOOTERS_ONLY =
      new PassType(
          new UUID(3, 7),
          "SCOOTER_WEEK",
          "Scooter week",
          7,
          Money.of("30.00"),
          Set.of(VehicleType.E_SCOOTER));

  @Mock private UserRepository users;
  @Mock private PassPurchaseUseCase passes;
  @Mock private HubRepository hubs;
  @Mock private VehicleSearchUseCase search;
  @Mock private StartUseUseCase rides;
  @Mock private ManageBookingUseCase bookings;
  @Mock private EndUseUseCase ends;
  @Mock private VehicleRepository vehicles;

  private final MutableClock clock = new MutableClock(NOW);

  /** Lenient: the account is not looked up in every test. */
  @BeforeEach
  void marthaHasAnAccount() {
    lenient().when(users.findByEmail(MARTHA_EMAIL)).thenReturn(Optional.of(MARTHA));
  }

  /** A persona whose rides all last exactly RIDE. */
  private TouristPersona martha() {
    return martha(RIDE, RIDE);
  }

  private TouristPersona martha(Duration shortest, Duration longest) {
    return new TouristPersona(
        new TouristPersona.Ports(users, passes, hubs, search, rides, bookings, ends, vehicles),
        MARTHA_EMAIL,
        clock,
        new Random(7),
        shortest,
        longest,
        INTERVAL);
  }

  private static Vehicle bike(VehicleState state, Hub hub, GeoPosition reportedAt) {
    Vehicle vehicle =
        new Vehicle(
            new UUID(4, 6),
            FleetCode.of("bike-0006"),
            VehicleType.E_BIKE,
            state,
            hub == null ? null : hub.id());
    return reportedAt == null
        ? vehicle
        : vehicle.withReading(
            BatteryLevel.of(90), LockState.UNLOCKED, reportedAt, NOW.minusSeconds(5));
  }

  private void onlyBookableBikeIsAt(Hub hub) {
    when(hubs.findAll()).thenReturn(List.of(STATION, FORUM));
    lenient().when(search.search(any(UUID.class))).thenReturn(List.of());
    when(search.search(hub.id()))
        .thenReturn(
            List.of(
                new SearchedVehicle(
                    bike(VehicleState.AVAILABLE, hub, null), Bookability.BOOKABLE, 20)));
  }

  private static Pass passOf(PassType type, Instant paidAt) {
    return Pass.issue(new UUID(5, 1), MARTHA_ID, type, null, type.basePrice(), paidAt);
  }

  private static Booking activeRide(Instant plannedEnd) {
    return Booking.startNow(
        new UUID(6, 1),
        new BookingTerms(MARTHA_ID, new UUID(4, 6), new UUID(5, 1), STATION.id(), NOW, plannedEnd),
        new BookingRules(
            Money.of("30.00"),
            Duration.ofMinutes(15),
            Duration.ofMinutes(15),
            Duration.ofMinutes(10),
            Duration.ofMinutes(15),
            Money.of("2.00")),
        "dep-1");
  }

  // ------------------------------------------------------------- starting a ride

  @Test
  void ride_withoutAPass_buysTheLongestThatAllowsTheVehicle_thenStartsTheRide() {
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of());
    onlyBookableBikeIsAt(FORUM);
    when(passes.passesOf(MARTHA_ID)).thenReturn(List.of());
    when(passes.passTypes()).thenReturn(List.of(ONE_DAY, THREE_DAYS, SCOOTERS_ONLY));

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.STARTED);

    verify(passes).buy(new BuyPassCommand(MARTHA_ID, THREE_DAYS.id(), null, "tok_approve"));
    verify(rides)
        .start(new StartUseCommand(MARTHA_ID, new UUID(4, 6), NOW.plus(RIDE), "tok_approve"));
  }

  @Test
  void ride_withAPassThatCoversTheRide_doesNotBuyAnother() {
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of());
    onlyBookableBikeIsAt(STATION);
    when(passes.passesOf(MARTHA_ID)).thenReturn(List.of(passOf(ONE_DAY, NOW.minusSeconds(3600))));
    when(passes.passTypes()).thenReturn(List.of(ONE_DAY, THREE_DAYS));

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.STARTED);

    verify(passes, never()).buy(any());
    verify(rides).start(any());
  }

  /** Boundary: a pass that ends one second before the ride would end does not cover it. */
  @Test
  void ride_withAPassThatEndsBeforeTheRide_buysANewOne() {
    Instant paidAt = NOW.plus(RIDE).minus(Duration.ofHours(24)).minusSeconds(1);
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of());
    onlyBookableBikeIsAt(STATION);
    when(passes.passesOf(MARTHA_ID)).thenReturn(List.of(passOf(ONE_DAY, paidAt)));
    when(passes.passTypes()).thenReturn(List.of(ONE_DAY, THREE_DAYS));

    martha().ride();

    verify(passes).buy(new BuyPassCommand(MARTHA_ID, THREE_DAYS.id(), null, "tok_approve"));
  }

  @Test
  void ride_noBookableVehicleAnywhere_startsNothing() {
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of());
    when(hubs.findAll()).thenReturn(List.of(STATION, FORUM));
    when(search.search(any(UUID.class))).thenReturn(List.of());

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.NOTHING);
    verify(rides, never()).start(any());
    verify(passes, never()).buy(any());
  }

  @Test
  void ride_plannedEnd_isARideTimeBetweenTheShortestAndTheLongest() {
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of());
    onlyBookableBikeIsAt(STATION);
    when(passes.passesOf(MARTHA_ID)).thenReturn(List.of(passOf(THREE_DAYS, NOW)));
    when(passes.passTypes()).thenReturn(List.of(THREE_DAYS));

    martha(Duration.ofMinutes(5), Duration.ofMinutes(20)).ride();

    ArgumentCaptor<StartUseCommand> command = ArgumentCaptor.forClass(StartUseCommand.class);
    verify(rides).start(command.capture());
    assertThat(command.getValue().plannedEnd())
        .isBetween(NOW.plus(Duration.ofMinutes(5)), NOW.plus(Duration.ofMinutes(20)));
  }

  // ------------------------------------------------------------- during and after a ride

  @Test
  void ride_beforeThePlannedEnd_keepsRiding() {
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of(activeRide(NOW.plus(RIDE))));
    clock.set(NOW.plus(RIDE).minusSeconds(1));

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.RIDING);
    verify(ends, never()).end(any(), any(), any());
  }

  @Test
  void ride_afterThePlannedEnd_endsAtTheHubWhereTheVehicleIs() {
    Booking ride = activeRide(NOW.plus(RIDE));
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of(ride));
    when(hubs.findAll()).thenReturn(List.of(STATION, FORUM));
    when(vehicles.findById(new UUID(4, 6)))
        .thenReturn(Optional.of(bike(VehicleState.IN_USE, null, FORUM.position())));
    clock.set(NOW.plus(RIDE));

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.ENDED);
    verify(ends).end(ride.id(), FORUM.id(), new Requester(MARTHA_ID, false));
  }

  @Test
  void ride_afterThePlannedEnd_vehicleStillBetweenHubs_keepsRiding() {
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of(activeRide(NOW.plus(RIDE))));
    when(hubs.findAll()).thenReturn(List.of(STATION, FORUM));
    GeoPosition betweenThem = new GeoPosition(40.6428, -8.6478);
    when(vehicles.findById(new UUID(4, 6)))
        .thenReturn(Optional.of(bike(VehicleState.IN_USE, null, betweenThem)));
    clock.set(NOW.plus(RIDE));

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.RIDING);
    verify(ends, never()).end(any(), any(), any());
  }

  @Test
  void ride_vehicleRefusesToLock_keepsRidingAndTriesAgainLater() {
    Booking ride = activeRide(NOW.plus(RIDE));
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of(ride));
    when(hubs.findAll()).thenReturn(List.of(STATION, FORUM));
    when(vehicles.findById(new UUID(4, 6)))
        .thenReturn(Optional.of(bike(VehicleState.IN_USE, null, FORUM.position())));
    when(ends.end(eq(ride.id()), eq(FORUM.id()), any()))
        .thenThrow(new VehicleNotLockedException("NOT_AT_HUB"));
    clock.set(NOW.plus(RIDE));

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.RIDING);
  }

  /** After a ride she waits the interval before the next one. */
  @Test
  void ride_afterEndingARide_startsNoOtherBeforeTheInterval() {
    TouristPersona persona = martha();
    Booking ride = activeRide(NOW.plus(RIDE));
    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of(ride));
    when(hubs.findAll()).thenReturn(List.of(STATION, FORUM));
    when(vehicles.findById(new UUID(4, 6)))
        .thenReturn(Optional.of(bike(VehicleState.IN_USE, null, FORUM.position())));
    clock.set(NOW.plus(RIDE));
    persona.ride();

    when(bookings.listOf(MARTHA_ID)).thenReturn(List.of());
    clock.set(NOW.plus(RIDE).plus(INTERVAL).minusSeconds(1));

    assertThat(persona.ride()).isEqualTo(TouristPersona.Step.NOTHING);
    verify(rides, never()).start(any());
  }

  @Test
  void ride_withoutHerAccount_doesNothing() {
    when(users.findByEmail(MARTHA_EMAIL)).thenReturn(Optional.empty());

    assertThat(martha().ride()).isEqualTo(TouristPersona.Step.NOTHING);
    verify(bookings, never()).listOf(any());
  }

  /** A clock the test moves by hand. */
  private static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    void set(Instant instant) {
      now = instant;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
