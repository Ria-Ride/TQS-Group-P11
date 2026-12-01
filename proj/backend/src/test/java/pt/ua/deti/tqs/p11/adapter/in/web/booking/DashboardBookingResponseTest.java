package pt.ua.deti.tqs.p11.adapter.in.web.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pt.ua.deti.tqs.p11.application.booking.DashboardBooking;
import pt.ua.deti.tqs.p11.application.booking.DepositOutcome;
import pt.ua.deti.tqs.p11.application.booking.DepositStatus;
import pt.ua.deti.tqs.p11.domain.billing.Money;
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

/** US07: how one dashboard booking is written in the API: codes, amounts with cents, minutes. */
class DashboardBookingResponseTest {

  private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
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
  private static final DepositOutcome HELD =
      new DepositOutcome(DepositStatus.HELD, Money.of("30.00"), Money.ZERO, Money.ZERO);

  private static BookingTerms terms(Instant start, Duration length) {
    return new BookingTerms(
        UUID.randomUUID(), BIKE.id(), UUID.randomUUID(), HUB_03.id(), start, start.plus(length));
  }

  /** Planned for 5 minutes from NOW, ended at hub-05 that many seconds after the planned end. */
  private static Booking endedLate(long seconds) {
    return Booking.startNow(UUID.randomUUID(), terms(NOW, Duration.ofMinutes(5)), RULES, "au_1")
        .complete(HUB_05.id(), NOW.plus(Duration.ofMinutes(5)).plusSeconds(seconds));
  }

  @Test
  void activeBooking_hasItsVehicleStartHubAndElapsedSeconds() {
    Booking riding =
        Booking.startNow(UUID.randomUUID(), terms(NOW, Duration.ofMinutes(30)), RULES, "au_1");

    DashboardBookingResponse response =
        DashboardBookingResponse.from(
            new DashboardBooking(riding, BIKE, HUB_03, null, Duration.ofMinutes(12), HELD));

    assertThat(response.state()).isEqualTo("ACTIVE");
    assertThat(response.vehicle())
        .isEqualTo(new DashboardBookingResponse.VehicleSummary(BIKE.id(), "bike-0001", "E_BIKE"));
    assertThat(response.startHub())
        .isEqualTo(new DashboardBookingResponse.HubSummary(HUB_03.id(), "hub-03", "Canal Central"));
    assertThat(response.endHub()).isNull();
    assertThat(response.elapsedSeconds()).isEqualTo(720L);
    assertThat(response.lateMinutes()).isNull();
    assertThat(response.overtimeCharge()).isNull();
    assertThat(response.deposit())
        .isEqualTo(new DashboardBookingResponse.DepositSummary("HELD", "30.00", "0.00", "0.00"));
    assertThat(response.total()).isEqualTo("0.00");
    assertThat(response.currency()).isEqualTo("EUR");
  }

  /** BR12, BR13 as in US06: 26 min late, 4.00 overtime, 4.00 captured and 26.00 released. */
  @Test
  void completedBooking_hasItsHubsLateMinutesOvertimeAndDeposit() {
    DepositOutcome captured =
        new DepositOutcome(
            DepositStatus.CAPTURED, Money.of("30.00"), Money.of("4.00"), Money.of("26.00"));

    DashboardBookingResponse response =
        DashboardBookingResponse.from(
            new DashboardBooking(endedLate(26 * 60), BIKE, HUB_03, HUB_05, null, captured));

    assertThat(response.state()).isEqualTo("COMPLETED");
    assertThat(response.endHub().code()).isEqualTo("hub-05");
    assertThat(response.startedAt()).isEqualTo(NOW);
    assertThat(response.endedAt()).isEqualTo(NOW.plus(Duration.ofMinutes(31)));
    assertThat(response.lateMinutes()).isEqualTo(26L);
    assertThat(response.overtimeCharge()).isEqualTo("4.00");
    assertThat(response.deposit())
        .isEqualTo(
            new DashboardBookingResponse.DepositSummary("CAPTURED", "30.00", "4.00", "26.00"));
    assertThat(response.total()).isEqualTo("4.00");
    assertThat(response.elapsedSeconds()).isNull();
  }

  /** A started minute counts as a whole one, so 1 s late shows 1 minute, never 0. */
  @ParameterizedTest(name = "{0} s late: {1} min")
  @CsvSource({"0, 0", "1, 1", "60, 1", "61, 2", "1560, 26"})
  void lateMinutes_roundsUp(long secondsLate, long minutes) {
    DashboardBookingResponse response =
        DashboardBookingResponse.from(
            new DashboardBooking(endedLate(secondsLate), BIKE, HUB_03, HUB_05, null, HELD));

    assertThat(response.lateMinutes()).isEqualTo(minutes);
  }

  /** BR18: the reason as its stable code, translated by the frontend (US16). */
  @Test
  void bookingCancelledByAVehicleFault_hasTheReasonCodeAndTheReleasedDeposit() {
    Booking cancelled =
        Booking.reserve(
                UUID.randomUUID(),
                terms(NOW.plus(Duration.ofHours(1)), Duration.ofHours(1)),
                RULES,
                "au_1")
            .cancel(CancelReason.VEHICLE_FAULT);
    DepositOutcome released =
        new DepositOutcome(
            DepositStatus.RELEASED, Money.of("30.00"), Money.ZERO, Money.of("30.00"));

    DashboardBookingResponse response =
        DashboardBookingResponse.from(
            new DashboardBooking(cancelled, BIKE, HUB_03, null, null, released));

    assertThat(response.state()).isEqualTo("CANCELLED");
    assertThat(response.cancelReason()).isEqualTo("VEHICLE_FAULT");
    assertThat(response.plannedStart()).isEqualTo(NOW.plus(Duration.ofHours(1)));
    assertThat(response.startedAt()).isNull();
    assertThat(response.lateMinutes()).isNull();
    assertThat(response.deposit())
        .isEqualTo(
            new DashboardBookingResponse.DepositSummary("RELEASED", "30.00", "0.00", "30.00"));
    assertThat(response.total()).isEqualTo("0.00");
  }
}
