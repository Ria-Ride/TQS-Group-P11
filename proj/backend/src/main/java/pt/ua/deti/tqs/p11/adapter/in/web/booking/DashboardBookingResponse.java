package pt.ua.deti.tqs.p11.adapter.in.web.booking;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import pt.ua.deti.tqs.p11.application.booking.DashboardBooking;
import pt.ua.deti.tqs.p11.application.booking.DepositOutcome;
import pt.ua.deti.tqs.p11.domain.billing.Money;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingState;
import pt.ua.deti.tqs.p11.domain.booking.Settlement;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;

/**
 * One booking on the tourist's dashboard (US07). Amounts are strings with cents ("30.00") in
 * currency; times are in UTC; states, reasons and deposit statuses are stable codes the frontend
 * translates (US16).
 *
 * <ul>
 *   <li>startWindowEndsAt: the last moment a Reserved booking can be started (BR7); null otherwise.
 *   <li>startedAt, endedAt, endHub: as far as the booking got; null before that.
 *   <li>elapsedSeconds: how long an Active ride has been going; null for any other state.
 *   <li>lateMinutes, overtimeCharge: only once Completed. Late minutes count from the planned end,
 *       a started minute as a whole one, until the moment the charge counts until (BR12, BR15).
 *   <li>cancelReason: only when Cancelled: TOURIST (BR13) or VEHICLE_FAULT (BR18).
 *   <li>deposit: as the payments table records it: HELD, CAPTURED or RELEASED, with what was
 *       captured and released (BR13). total is what the use cost: the amount captured.
 * </ul>
 */
record DashboardBookingResponse(
    UUID id,
    String state,
    VehicleSummary vehicle,
    HubSummary startHub,
    HubSummary endHub,
    Instant plannedStart,
    Instant plannedEnd,
    Instant startWindowEndsAt,
    Instant startedAt,
    Instant endedAt,
    Long elapsedSeconds,
    Long lateMinutes,
    String overtimeCharge,
    String cancelReason,
    DepositSummary deposit,
    String total,
    String currency) {

  record VehicleSummary(UUID id, String code, String type) {}

  record HubSummary(UUID id, String code, String name) {}

  record DepositSummary(String status, String amount, String captured, String released) {}

  private static final long SECONDS_PER_MINUTE = 60;

  static DashboardBookingResponse from(DashboardBooking shown) {
    Booking booking = shown.booking();
    Settlement settlement = booking.settlement().orElse(null);
    DepositOutcome deposit = shown.deposit();
    return new DashboardBookingResponse(
        booking.id(),
        booking.state().name(),
        new VehicleSummary(
            shown.vehicle().id(), shown.vehicle().code().value(), shown.vehicle().type().name()),
        hub(shown.startHub()),
        shown.endHub() == null ? null : hub(shown.endHub()),
        booking.terms().plannedStart(),
        booking.terms().plannedEnd(),
        booking.state() == BookingState.RESERVED ? booking.startWindowEnd() : null,
        booking.startedAt(),
        booking.endedAt(),
        shown.elapsed() == null ? null : shown.elapsed().toSeconds(),
        booking.lateBy().map(DashboardBookingResponse::startedMinutes).orElse(null),
        settlement == null ? null : settlement.charge().toString(),
        booking.cancelReason() == null ? null : booking.cancelReason().name(),
        new DepositSummary(
            deposit.status().name(),
            deposit.deposit().toString(),
            deposit.captured().toString(),
            deposit.released().toString()),
        deposit.total().toString(),
        Money.CURRENCY);
  }

  private static HubSummary hub(Hub hub) {
    return new HubSummary(hub.id(), hub.code().value(), hub.name());
  }

  /** A started minute counts as a whole one: 1 s late is 1 minute, 61 s are 2. */
  private static long startedMinutes(Duration late) {
    return Math.ceilDiv(late.toSeconds(), SECONDS_PER_MINUTE);
  }
}
