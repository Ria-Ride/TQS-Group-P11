package pt.ua.deti.tqs.p11.application.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.application.ResultPage;
import pt.ua.deti.tqs.p11.application.billing.PaymentRepository;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.domain.billing.Money;
import pt.ua.deti.tqs.p11.domain.billing.Payment;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingRules;
import pt.ua.deti.tqs.p11.domain.booking.BookingTerms;
import pt.ua.deti.tqs.p11.domain.booking.CancelReason;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;
import pt.ua.deti.tqs.p11.support.TestRules;

/**
 * US07: the tourist's dashboard, their ongoing bookings and a page of the past ones, each with its
 * vehicle, hubs and what happened to its deposit. The deposits, hubs and vehicles are read once for
 * the whole dashboard, never once per booking.
 */
@ExtendWith(MockitoExtension.class)
class TouristDashboardUseCaseTest {

  private static final UUID ANA = UUID.randomUUID();
  private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
  private static final Money DEPOSIT = Money.of("30.00");
  private static final BookingRules RULES =
      BookingRules.of(TestRules.bookingRules(), VehicleType.E_BIKE);

  private static final Hub HUB_03 =
      new Hub(
          UUID.randomUUID(),
          FleetCode.of("hub-03"),
          "Canal Central",
          new GeoPosition(40.6405, -8.6538),
          10);
  private static final Hub HUB_05 =
      new Hub(
          UUID.randomUUID(),
          FleetCode.of("hub-05"),
          "Hotel Ria Azul",
          new GeoPosition(40.6432, -8.6538),
          10);
  private static final Vehicle BIKE =
      new Vehicle(
          UUID.randomUUID(),
          FleetCode.of("bike-0001"),
          VehicleType.E_BIKE,
          VehicleState.IN_USE,
          null);

  @Mock private BookingRepository bookings;
  @Mock private PaymentRepository payments;
  @Mock private HubRepository hubs;
  @Mock private VehicleRepository vehicles;

  private TouristDashboardUseCase useCase;

  @BeforeEach
  void setUp() {
    useCase = at(NOW);
  }

  private TouristDashboardUseCase at(Instant now) {
    return new TouristDashboardUseCase(
        bookings, payments, hubs, vehicles, Clock.fixed(now, ZoneOffset.UTC));
  }

  // ------------------------------------------------------------- bookings and their rows

  private static BookingTerms terms(Instant start, Duration length) {
    return new BookingTerms(
        ANA, BIKE.id(), UUID.randomUUID(), HUB_03.id(), start, start.plus(length));
  }

  private static Booking active(Instant start) {
    return Booking.startNow(UUID.randomUUID(), terms(start, Duration.ofMinutes(30)), RULES, "au_1");
  }

  private static Booking reserved(Instant start) {
    return Booking.reserve(UUID.randomUUID(), terms(start, Duration.ofMinutes(60)), RULES, "au_2");
  }

  /** Planned for 5 minutes from NOW and ended at hub-05 this many minutes late. */
  private static Booking completed(long minutesLate) {
    Booking riding =
        Booking.startNow(UUID.randomUUID(), terms(NOW, Duration.ofMinutes(5)), RULES, "au_3");
    return riding.complete(HUB_05.id(), NOW.plus(Duration.ofMinutes(5 + minutesLate)));
  }

  private static Payment held(Booking booking) {
    return Payment.depositAuthorized(UUID.randomUUID(), ANA, DEPOSIT, "au", booking.id(), NOW);
  }

  private static Payment captured(Booking booking, String taken) {
    return Payment.depositCaptured(
        UUID.randomUUID(), ANA, DEPOSIT, Money.of(taken), "au", booking.id(), NOW);
  }

  private static Payment released(Booking booking) {
    return Payment.depositReleased(UUID.randomUUID(), ANA, DEPOSIT, "au", booking.id(), NOW);
  }

  /** The account has these ongoing bookings and this first page of 10 past ones. */
  private void given(List<Booking> ongoing, List<Booking> past, List<Payment> deposits) {
    when(bookings.findOngoingByAccount(ANA)).thenReturn(ongoing);
    when(bookings.findPastByAccount(ANA, 0, 10))
        .thenReturn(new ResultPage<>(past, 0, 10, past.size()));
    when(payments.findDepositsOfBookings(any())).thenReturn(deposits);
    when(hubs.findAllById(any())).thenReturn(List.of(HUB_03, HUB_05));
    when(vehicles.findAllById(any())).thenReturn(List.of(BIKE));
  }

  // ------------------------------------------------------------- ongoing (Active, Reserved)

  /**
   * US07: vehicle, start hub and elapsed time, from the injected clock (12 min, as the Gherkin).
   */
  @Test
  void activeBooking_isOngoingWithItsVehicleStartHubAndElapsedTime() {
    Booking riding = active(NOW);
    given(List.of(riding), List.of(), List.of(held(riding)));

    TouristDashboard dashboard = at(NOW.plus(Duration.ofMinutes(12))).dashboardOf(ANA, 0, 10);

    assertThat(dashboard.ongoing()).hasSize(1);
    DashboardBooking shown = dashboard.ongoing().getFirst();
    assertThat(shown.booking()).isEqualTo(riding);
    assertThat(shown.vehicle()).isEqualTo(BIKE);
    assertThat(shown.startHub()).isEqualTo(HUB_03);
    assertThat(shown.endHub()).isNull();
    assertThat(shown.elapsed()).isEqualTo(Duration.ofMinutes(12));
    assertThat(shown.deposit().status()).isEqualTo(DepositStatus.HELD);
    assertThat(dashboard.past().items()).isEmpty();
  }

  @Test
  void reservedBooking_isOngoingWithoutAnElapsedTime() {
    Booking later = reserved(NOW.plus(Duration.ofHours(1)));
    given(List.of(later), List.of(), List.of(held(later)));

    DashboardBooking shown = useCase.dashboardOf(ANA, 0, 10).ongoing().getFirst();

    assertThat(shown.booking()).isEqualTo(later);
    assertThat(shown.elapsed()).isNull();
  }

  // ------------------------------------------------------------- past, with the deposit

  /** BR12, BR13: 26 min late, 4.00 captured and 26.00 released, as recorded in payments. */
  @Test
  void completedBooking_showsItsHubsAndTheSettlementRecordedInPayments() {
    Booking ended = completed(26);
    given(List.of(), List.of(ended), List.of(captured(ended, "4.00")));

    DashboardBooking shown = useCase.dashboardOf(ANA, 0, 10).past().items().getFirst();

    assertThat(shown.startHub()).isEqualTo(HUB_03);
    assertThat(shown.endHub()).isEqualTo(HUB_05);
    assertThat(shown.elapsed()).isNull();
    assertThat(shown.deposit())
        .isEqualTo(
            new DepositOutcome(
                DepositStatus.CAPTURED, DEPOSIT, Money.of("4.00"), Money.of("26.00")));
  }

  /** A settlement the gateway did not do leaves the deposit held; the dashboard says so. */
  @Test
  void completedBooking_whoseSettlementDidNotGoThrough_showsTheDepositStillHeld() {
    Booking ended = completed(26);
    given(List.of(), List.of(ended), List.of(held(ended)));

    DashboardBooking shown = useCase.dashboardOf(ANA, 0, 10).past().items().getFirst();

    assertThat(shown.deposit())
        .isEqualTo(new DepositOutcome(DepositStatus.HELD, DEPOSIT, Money.ZERO, Money.ZERO));
  }

  /** BR18: the reason is kept and the whole deposit was given back. */
  @Test
  void bookingCancelledByAVehicleFault_showsTheReasonAndTheReleasedDeposit() {
    Booking cancelled = reserved(NOW.plus(Duration.ofHours(1))).cancel(CancelReason.VEHICLE_FAULT);
    given(List.of(), List.of(cancelled), List.of(released(cancelled)));

    DashboardBooking shown = useCase.dashboardOf(ANA, 0, 10).past().items().getFirst();

    assertThat(shown.booking().cancelReason()).isEqualTo(CancelReason.VEHICLE_FAULT);
    assertThat(shown.endHub()).isNull();
    assertThat(shown.deposit())
        .isEqualTo(new DepositOutcome(DepositStatus.RELEASED, DEPOSIT, Money.ZERO, DEPOSIT));
  }

  @Test
  void pastBookings_keepThePageAndTheTotalOfTheRepository() {
    Booking ended = completed(0);
    when(bookings.findOngoingByAccount(ANA)).thenReturn(List.of());
    when(bookings.findPastByAccount(ANA, 1, 2))
        .thenReturn(new ResultPage<>(List.of(ended), 1, 2, 3));
    when(payments.findDepositsOfBookings(any())).thenReturn(List.of(released(ended)));
    when(hubs.findAllById(any())).thenReturn(List.of(HUB_03, HUB_05));
    when(vehicles.findAllById(any())).thenReturn(List.of(BIKE));

    ResultPage<DashboardBooking> past = useCase.dashboardOf(ANA, 1, 2).past();

    assertThat(past.page()).isEqualTo(1);
    assertThat(past.size()).isEqualTo(2);
    assertThat(past.totalItems()).isEqualTo(3);
    assertThat(past.items()).extracting(DashboardBooking::booking).containsExactly(ended);
  }

  // ------------------------------------------------------------- reads

  /** One read of deposits, hubs and vehicles for all the bookings shown, ongoing and past. */
  @Test
  void deposits_hubsAndVehicles_areReadOnceForTheWholeDashboard() {
    Booking riding = active(NOW);
    Booking ended = completed(26);
    Booking cancelled = reserved(NOW.plus(Duration.ofHours(1))).cancel(CancelReason.TOURIST);
    given(
        List.of(riding),
        List.of(ended, cancelled),
        List.of(held(riding), captured(ended, "4.00"), released(cancelled)));

    useCase.dashboardOf(ANA, 0, 10);

    verify(payments)
        .findDepositsOfBookings(
            argThat(ids -> sameIds(ids, Set.of(riding.id(), ended.id(), cancelled.id()))));
    verify(hubs).findAllById(argThat(ids -> sameIds(ids, Set.of(HUB_03.id(), HUB_05.id()))));
    verify(vehicles).findAllById(argThat(ids -> sameIds(ids, Set.of(BIKE.id()))));
  }

  private static boolean sameIds(Collection<UUID> ids, Set<UUID> expected) {
    return ids.size() == expected.size() && Set.copyOf(ids).equals(expected);
  }

  @Test
  void accountWithoutBookings_hasAnEmptyDashboardAndReadsNothingElse() {
    when(bookings.findOngoingByAccount(ANA)).thenReturn(List.of());
    when(bookings.findPastByAccount(ANA, 0, 10)).thenReturn(new ResultPage<>(List.of(), 0, 10, 0));

    TouristDashboard dashboard = useCase.dashboardOf(ANA, 0, 10);

    assertThat(dashboard.ongoing()).isEmpty();
    assertThat(dashboard.past()).isEqualTo(new ResultPage<>(List.of(), 0, 10, 0));
    verifyNoInteractions(payments, hubs, vehicles);
  }

  /** A page past the end shows no booking, but still how many there are in all. */
  @Test
  void pageAfterTheEnd_isEmptyButKeepsTheTotal() {
    when(bookings.findOngoingByAccount(ANA)).thenReturn(List.of());
    when(bookings.findPastByAccount(ANA, 5, 10)).thenReturn(new ResultPage<>(List.of(), 5, 10, 3));

    ResultPage<DashboardBooking> past = useCase.dashboardOf(ANA, 5, 10).past();

    assertThat(past).isEqualTo(new ResultPage<>(List.of(), 5, 10, 3));
    verifyNoInteractions(payments, hubs, vehicles);
  }

  // ------------------------------------------------------------- invalid pages

  /**
   * Pages from 0; between 1 and 50 bookings a page, so one request never reads the whole history.
   */
  @ParameterizedTest(name = "page {0}, size {1}")
  @CsvSource({"-1, 10", "0, 0", "0, 51"})
  void invalidPageOrSize_isRefusedBeforeReadingAnything(int page, int size) {
    assertThatThrownBy(() -> useCase.dashboardOf(ANA, page, size))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(bookings, payments, hubs, vehicles);
  }

  @Test
  void largestPageSize_isAccepted() {
    when(bookings.findOngoingByAccount(ANA)).thenReturn(List.of());
    when(bookings.findPastByAccount(ANA, 0, TouristDashboardUseCase.MAX_PAGE_SIZE))
        .thenReturn(new ResultPage<>(List.of(), 0, TouristDashboardUseCase.MAX_PAGE_SIZE, 0));

    assertThat(useCase.dashboardOf(ANA, 0, TouristDashboardUseCase.MAX_PAGE_SIZE).past().size())
        .isEqualTo(50);
    verify(bookings).findPastByAccount(any(), anyInt(), anyInt());
  }
}
