package pt.ua.deti.tqs.p11.domain.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleStateChange;

/** BR22: the time each vehicle spent in each state in a period, split by hub. */
class HistoryTallyTest {

  private static final UUID BIKE_1 = UUID.fromString("3c4d5e6f-0000-4000-8000-000000000001");
  private static final UUID BIKE_2 = UUID.fromString("3c4d5e6f-0000-4000-8000-000000000002");
  private static final UUID HUB_1 = UUID.fromString("2b3c4d5e-0000-4000-8000-000000000101");
  private static final UUID HUB_2 = UUID.fromString("2b3c4d5e-0000-4000-8000-000000000102");
  private static final Instant FROM = Instant.parse("2026-11-10T00:00:00Z");
  private static final Instant TO = Instant.parse("2026-11-11T00:00:00Z");

  private static Instant at(String time) {
    return Instant.parse("2026-11-10T" + time + ":00Z");
  }

  private static VehicleStateChange change(
      UUID vehicle, VehicleState from, VehicleState to, Instant at, UUID hub) {
    return new VehicleStateChange(vehicle, from, to, at, hub);
  }

  private static BigDecimal percent(String value) {
    return new BigDecimal(value);
  }

  @Test
  void of_oneVehicleOneDay_countsEachStateUntilTheNextChangeAndTheLastUntilTheEnd() {
    List<VehicleStateChange> history =
        List.of(
            change(BIKE_1, VehicleState.DEACTIVATED, VehicleState.AVAILABLE, at("00:00"), HUB_1),
            change(BIKE_1, VehicleState.AVAILABLE, VehicleState.IN_USE, at("10:00"), HUB_1),
            change(BIKE_1, VehicleState.IN_USE, VehicleState.MAINTENANCE, at("16:00"), HUB_1),
            change(BIKE_1, VehicleState.MAINTENANCE, VehicleState.DEACTIVATED, at("20:00"), HUB_1));

    HistoryTally tally = HistoryTally.of(history, FROM, TO);

    assertThat(tally.hub(HUB_1).availabilityPercent()).contains(percent("80.0"));
    assertThat(tally.hub(HUB_1).utilizationPercent()).contains(percent("30.0"));
    assertThat(tally.fleet().availabilityPercent()).contains(percent("80.0"));
  }

  /** The state a vehicle was in when the period starts counts from the start, not from before. */
  @Test
  void of_changeBeforeThePeriod_countsOnlyFromTheStart() {
    List<VehicleStateChange> history =
        List.of(
            change(
                BIKE_1,
                VehicleState.AVAILABLE,
                VehicleState.MAINTENANCE,
                Instant.parse("2026-11-01T00:00:00Z"),
                HUB_1),
            change(BIKE_1, VehicleState.MAINTENANCE, VehicleState.AVAILABLE, at("06:00"), HUB_1));

    HistoryTally tally = HistoryTally.of(history, FROM, TO);

    // 6 h Maintenance in the period, 18 h Available
    assertThat(tally.hub(HUB_1).availabilityPercent()).contains(percent("75.0"));
  }

  @Test
  void of_changeAfterThePeriod_isIgnored() {
    List<VehicleStateChange> history =
        List.of(
            change(BIKE_1, VehicleState.DEACTIVATED, VehicleState.AVAILABLE, at("12:00"), HUB_1),
            change(
                BIKE_1,
                VehicleState.AVAILABLE,
                VehicleState.MAINTENANCE,
                Instant.parse("2026-11-12T00:00:00Z"),
                HUB_1));

    HistoryTally tally = HistoryTally.of(history, FROM, TO);

    assertThat(tally.hub(HUB_1).availabilityPercent()).contains(percent("100.0"));
  }

  /** A vehicle moved to another hub counts for each hub only while it was there. */
  @Test
  void of_vehicleMovedBetweenHubs_splitsItsTimeByHub() {
    List<VehicleStateChange> history =
        List.of(
            change(BIKE_1, VehicleState.DEACTIVATED, VehicleState.AVAILABLE, at("00:00"), HUB_1),
            change(BIKE_1, VehicleState.AVAILABLE, VehicleState.IN_TRANSIT, at("12:00"), HUB_1),
            change(BIKE_1, VehicleState.IN_TRANSIT, VehicleState.AVAILABLE, at("13:00"), HUB_2),
            change(BIKE_1, VehicleState.AVAILABLE, VehicleState.MAINTENANCE, at("18:00"), HUB_2));

    HistoryTally tally = HistoryTally.of(history, FROM, TO);

    assertThat(tally.hub(HUB_1).availabilityPercent()).contains(percent("100.0"));
    assertThat(tally.hub(HUB_2).availabilityPercent()).contains(percent("45.5"));
    // fleet: 17 h available of 23 h counted
    assertThat(tally.fleet().availabilityPercent()).contains(percent("73.9"));
  }

  @Test
  void of_severalVehicles_addsTheirTimes() {
    List<VehicleStateChange> history =
        List.of(
            change(BIKE_1, VehicleState.DEACTIVATED, VehicleState.AVAILABLE, at("00:00"), HUB_1),
            change(BIKE_2, VehicleState.DEACTIVATED, VehicleState.MAINTENANCE, at("00:00"), HUB_1));

    HistoryTally tally = HistoryTally.of(history, FROM, TO);

    assertThat(tally.hub(HUB_1).availabilityPercent()).contains(percent("50.0"));
  }

  /** Rows recorded before the hub was kept: they count for the fleet only. */
  @Test
  void of_changeWithoutHub_countsForTheFleetOnly() {
    List<VehicleStateChange> history =
        List.of(
            change(BIKE_1, VehicleState.DEACTIVATED, VehicleState.AVAILABLE, at("00:00"), null),
            change(BIKE_2, VehicleState.DEACTIVATED, VehicleState.MAINTENANCE, at("00:00"), HUB_1));

    HistoryTally tally = HistoryTally.of(history, FROM, TO);

    assertThat(tally.hub(HUB_1).availabilityPercent()).contains(percent("0.0"));
    assertThat(tally.fleet().availabilityPercent()).contains(percent("50.0"));
  }

  @Test
  void hub_withNoHistory_isEmpty() {
    HistoryTally tally = HistoryTally.of(List.of(), FROM, TO);

    assertThat(tally.hub(HUB_1)).isEqualTo(AvailabilityTally.EMPTY);
    assertThat(tally.fleet()).isEqualTo(AvailabilityTally.EMPTY);
  }
}
