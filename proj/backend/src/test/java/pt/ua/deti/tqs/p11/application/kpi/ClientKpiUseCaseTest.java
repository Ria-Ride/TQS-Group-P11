package pt.ua.deti.tqs.p11.application.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.application.booking.BookingRepository;
import pt.ua.deti.tqs.p11.application.fleet.HubNotFoundException;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleStateChangeRepository;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingRules;
import pt.ua.deti.tqs.p11.domain.booking.BookingTerms;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleStateChange;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;
import pt.ua.deti.tqs.p11.domain.maintenance.FaultCode;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.maintenance.TicketState;
import pt.ua.deti.tqs.p11.support.TestRules;

/**
 * US15: the business KPIs of a period (BR22 availability and utilization per hub and the SLA flag,
 * uses per day, average time to repair) and the technical metrics against the SLOs. The time
 * arithmetic is tested in HistoryTallyTest; here, what is read for which period and hub.
 */
class ClientKpiUseCaseTest {

  private static final Instant NOW = Instant.parse("2026-11-14T09:00:00Z");
  private static final Hub HUB_01 = hub("2b3c4d5e-0000-4000-8000-000000000101", "hub-01");
  private static final Hub HUB_02 = hub("2b3c4d5e-0000-4000-8000-000000000102", "hub-02");
  private static final UUID BIKE_1 = UUID.fromString("3c4d5e6f-0000-4000-8000-000000000001");
  private static final UUID BIKE_2 = UUID.fromString("3c4d5e6f-0000-4000-8000-000000000002");
  private static final LocalDate NOV_10 = LocalDate.of(2026, 11, 10);
  private static final LocalDate NOV_12 = LocalDate.of(2026, 11, 12);
  private static final BookingRules RULES =
      BookingRules.of(TestRules.bookingRules(), VehicleType.E_BIKE);
  private static final Slo SLO =
      new Slo(Duration.ofMillis(500), new BigDecimal("1.0"), Duration.ofSeconds(5));

  private final VehicleStateChangeRepository history = mock(VehicleStateChangeRepository.class);
  private final BookingRepository bookings = mock(BookingRepository.class);
  private final TicketRepository tickets = mock(TicketRepository.class);
  private final HubRepository hubs = mock(HubRepository.class);
  private final ServiceLevelRepository serviceLevels = mock(ServiceLevelRepository.class);
  private final TechnicalMetricsPort metrics = mock(TechnicalMetricsPort.class);
  private ClientKpiUseCase useCase;

  private static Hub hub(String id, String code) {
    return new Hub(
        UUID.fromString(id), FleetCode.of(code), code, new GeoPosition(40.64, -8.65), 10);
  }

  private static Instant at(String dateTime) {
    return Instant.parse(dateTime);
  }

  private static VehicleStateChange change(
      UUID vehicle, VehicleState from, VehicleState to, String at, Hub hub) {
    return new VehicleStateChange(vehicle, from, to, at(at), hub.id());
  }

  private static Booking startedAt(Hub hub, String at) {
    Instant start = at(at);
    BookingTerms terms =
        new BookingTerms(
            UUID.randomUUID(),
            BIKE_1,
            UUID.randomUUID(),
            hub.id(),
            start,
            start.plus(Duration.ofMinutes(30)));
    return Booking.startNow(UUID.randomUUID(), terms, RULES, "au_1");
  }

  private static MaintenanceTicket closed(UUID vehicle, String openedAt, String closedAt) {
    Instant opened = at(openedAt);
    return new MaintenanceTicket(
        UUID.randomUUID(),
        vehicle,
        new FaultCode("FLAT_TIRE"),
        null,
        TicketState.CLOSED,
        opened,
        opened.plus(Duration.ofHours(24)),
        null,
        UUID.randomUUID(),
        at(closedAt),
        "Replaced the tyre");
  }

  @BeforeEach
  void setUp() {
    when(hubs.findAll()).thenReturn(List.of(HUB_01, HUB_02));
    when(hubs.findById(HUB_01.id())).thenReturn(Optional.of(HUB_01));
    when(serviceLevels.current()).thenReturn(new ServiceLevel(new BigDecimal("90.0")));
    when(history.findAllBefore(any())).thenReturn(List.of());
    when(bookings.findStartedBetween(any(), any())).thenReturn(List.of());
    when(tickets.findClosedBetween(any(), any())).thenReturn(List.of());
    useCase =
        new ClientKpiUseCase(
            history,
            bookings,
            tickets,
            hubs,
            serviceLevels,
            metrics,
            SLO,
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  // ------------------------------------------------------------- the period

  @Test
  void business_noDates_coversTheLastSevenDaysUpToToday() {
    BusinessKpis kpis = useCase.business(null, null, null);

    assertThat(kpis.from()).isEqualTo(LocalDate.of(2026, 11, 8));
    assertThat(kpis.to()).isEqualTo(LocalDate.of(2026, 11, 14));
  }

  /** The days are UTC days, both ends included: Nov 10 00:00 up to Nov 13 00:00. */
  @Test
  void business_readsTheHistoryUpToTheEndOfTheLastDayAndTheUsesAndRepairsOfThePeriod() {
    useCase.business(NOV_10, NOV_12, null);

    verify(history).findAllBefore(at("2026-11-13T00:00:00Z"));
    verify(bookings).findStartedBetween(at("2026-11-10T00:00:00Z"), at("2026-11-13T00:00:00Z"));
    verify(tickets).findClosedBetween(at("2026-11-10T00:00:00Z"), at("2026-11-13T00:00:00Z"));
  }

  /** A period that includes today ends now: the time still to come does not count. */
  @Test
  void business_periodUpToToday_countsUntilNow() {
    when(history.findAllBefore(NOW))
        .thenReturn(
            List.of(
                change(
                    BIKE_1,
                    VehicleState.DEACTIVATED,
                    VehicleState.AVAILABLE,
                    "2026-11-14T00:00:00Z",
                    HUB_01),
                change(
                    BIKE_1,
                    VehicleState.AVAILABLE,
                    VehicleState.MAINTENANCE,
                    "2026-11-14T06:00:00Z",
                    HUB_01)));

    BusinessKpis kpis =
        useCase.business(LocalDate.of(2026, 11, 14), LocalDate.of(2026, 11, 14), null);

    // 6 h Available, 3 h Maintenance up to 09:00
    assertThat(kpis.hubs().get(0).tally().availabilityPercent()).contains(new BigDecimal("66.7"));
  }

  @Test
  void business_fromAfterTo_isRefused() {
    assertThatThrownBy(() -> useCase.business(NOV_12, NOV_10, null))
        .isInstanceOf(InvalidPeriodException.class);
  }

  @Test
  void business_onlyOneDateGiven_isRefused() {
    assertThatThrownBy(() -> useCase.business(NOV_10, null, null))
        .isInstanceOf(InvalidPeriodException.class);
  }

  /** At most a year (366 days), so one request never reads the whole history of a long service. */
  @Test
  void business_periodLongerThanAYear_isRefused() {
    LocalDate from = LocalDate.of(2025, 11, 1);

    assertThat(useCase.business(from, from.plusDays(365), null).to()).isEqualTo(from.plusDays(365));
    assertThatThrownBy(() -> useCase.business(from, from.plusDays(366), null))
        .isInstanceOf(InvalidPeriodException.class);
  }

  // ------------------------------------------------------------- BR22 per hub

  @Test
  void business_flagsEachHubBelowTheAvailabilityTarget() {
    when(history.findAllBefore(any()))
        .thenReturn(
            List.of(
                change(
                    BIKE_1,
                    VehicleState.DEACTIVATED,
                    VehicleState.AVAILABLE,
                    "2026-11-10T00:00:00Z",
                    HUB_01),
                change(
                    BIKE_2,
                    VehicleState.DEACTIVATED,
                    VehicleState.AVAILABLE,
                    "2026-11-10T00:00:00Z",
                    HUB_02),
                change(
                    BIKE_2,
                    VehicleState.AVAILABLE,
                    VehicleState.MAINTENANCE,
                    "2026-11-10T12:00:00Z",
                    HUB_02)));

    BusinessKpis kpis = useCase.business(NOV_10, NOV_10, null);

    assertThat(kpis.hubs())
        .extracting(hubKpis -> hubKpis.hub().code().value(), HubKpis::belowSla)
        .containsExactly(tuple("hub-01", false), tuple("hub-02", true));
    assertThat(kpis.serviceLevel().availabilityTarget()).isEqualByComparingTo("90.0");
  }

  @Test
  void business_hubWithoutCountedTime_isNotBelowTheSla() {
    BusinessKpis kpis = useCase.business(NOV_10, NOV_10, null);

    assertThat(kpis.hubs()).extracting(HubKpis::belowSla).containsOnly(false);
    assertThat(kpis.hubs().get(0).tally().availabilityPercent()).isEmpty();
  }

  @Test
  void business_withAHub_showsOnlyThatHub() {
    BusinessKpis kpis = useCase.business(NOV_10, NOV_10, HUB_01.id());

    assertThat(kpis.hubs()).extracting(HubKpis::hub).containsExactly(HUB_01);
  }

  @Test
  void business_unknownHub_isNotFound() {
    UUID unknown = UUID.fromString("2b3c4d5e-0000-4000-8000-000000000999");
    when(hubs.findById(unknown)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> useCase.business(NOV_10, NOV_10, unknown))
        .isInstanceOf(HubNotFoundException.class);
  }

  // ------------------------------------------------------------- uses per day

  @Test
  void business_countsTheUsesStartedEachDayIncludingDaysWithNone() {
    when(bookings.findStartedBetween(any(), any()))
        .thenReturn(
            List.of(
                startedAt(HUB_01, "2026-11-10T08:00:00Z"),
                startedAt(HUB_01, "2026-11-10T23:59:59Z"),
                startedAt(HUB_02, "2026-11-11T00:00:00Z")));

    BusinessKpis kpis = useCase.business(NOV_10, NOV_12, null);

    assertThat(kpis.usesPerDay())
        .containsExactly(
            new DailyUses(NOV_10, 2),
            new DailyUses(LocalDate.of(2026, 11, 11), 1),
            new DailyUses(NOV_12, 0));
  }

  @Test
  void business_withAHub_countsOnlyTheUsesStartedThere() {
    when(bookings.findStartedBetween(any(), any()))
        .thenReturn(
            List.of(
                startedAt(HUB_01, "2026-11-10T08:00:00Z"),
                startedAt(HUB_02, "2026-11-10T09:00:00Z")));

    BusinessKpis kpis = useCase.business(NOV_10, NOV_10, HUB_01.id());

    assertThat(kpis.usesPerDay()).containsExactly(new DailyUses(NOV_10, 1));
  }

  // ------------------------------------------------------------- time to repair

  @Test
  void business_averagesTheTimeToRepairOfTheTicketsClosedInThePeriod() {
    when(tickets.findClosedBetween(any(), any()))
        .thenReturn(
            List.of(
                closed(BIKE_1, "2026-11-10T08:00:00Z", "2026-11-10T12:00:00Z"),
                closed(BIKE_1, "2026-11-11T08:00:00Z", "2026-11-11T16:00:00Z")));

    BusinessKpis kpis = useCase.business(NOV_10, NOV_12, null);

    assertThat(kpis.averageTimeToRepair()).contains(Duration.ofHours(6));
  }

  @Test
  void business_noTicketClosed_hasNoAverageTimeToRepair() {
    assertThat(useCase.business(NOV_10, NOV_12, null).averageTimeToRepair()).isEmpty();
  }

  /** The hub of a repair is where the vehicle entered Maintenance, from the state history. */
  @Test
  void business_withAHub_averagesOnlyTheRepairsOfVehiclesThatEnteredMaintenanceThere() {
    when(history.findAllBefore(any()))
        .thenReturn(
            List.of(
                change(
                    BIKE_1,
                    VehicleState.AVAILABLE,
                    VehicleState.MAINTENANCE,
                    "2026-11-10T08:00:00Z",
                    HUB_01),
                change(
                    BIKE_1,
                    VehicleState.MAINTENANCE,
                    VehicleState.AVAILABLE,
                    "2026-11-10T12:00:00Z",
                    HUB_01),
                change(
                    BIKE_2,
                    VehicleState.AVAILABLE,
                    VehicleState.MAINTENANCE,
                    "2026-11-10T08:00:00Z",
                    HUB_02),
                change(
                    BIKE_2,
                    VehicleState.MAINTENANCE,
                    VehicleState.AVAILABLE,
                    "2026-11-10T20:00:00Z",
                    HUB_02)));
    when(tickets.findClosedBetween(any(), any()))
        .thenReturn(
            List.of(
                closed(BIKE_1, "2026-11-10T08:00:00Z", "2026-11-10T12:00:00Z"),
                closed(BIKE_2, "2026-11-10T08:00:00Z", "2026-11-10T20:00:00Z")));

    BusinessKpis kpis = useCase.business(NOV_10, NOV_10, HUB_01.id());

    assertThat(kpis.averageTimeToRepair()).contains(Duration.ofHours(4));
  }

  // ------------------------------------------------------------- technical metrics

  @Test
  void technical_showsEachMetricAgainstItsSlo() {
    TechnicalMetrics measured =
        new TechnicalMetrics(
            at("2026-11-14T08:00:00Z"),
            Optional.of(Duration.ofMillis(500)),
            Optional.of(new BigDecimal("1.5")),
            Optional.empty());
    when(metrics.read()).thenReturn(measured);

    TechnicalKpis kpis = useCase.technical();

    assertThat(kpis.measured()).isEqualTo(measured);
    assertThat(kpis.slo()).isEqualTo(SLO);
    assertThat(kpis.apiLatencyMet()).contains(true);
    assertThat(kpis.errorRateMet()).contains(false);
    assertThat(kpis.telemetryLagMet()).isEmpty();
  }

  @Test
  void technical_justOverTheSlo_isNotMet() {
    when(metrics.read())
        .thenReturn(
            new TechnicalMetrics(
                NOW,
                Optional.of(Duration.ofMillis(501)),
                Optional.of(new BigDecimal("1.0")),
                Optional.of(Duration.ofMillis(5001))));

    TechnicalKpis kpis = useCase.technical();

    assertThat(kpis.apiLatencyMet()).contains(false);
    assertThat(kpis.errorRateMet()).contains(true);
    assertThat(kpis.telemetryLagMet()).contains(false);
  }
}
