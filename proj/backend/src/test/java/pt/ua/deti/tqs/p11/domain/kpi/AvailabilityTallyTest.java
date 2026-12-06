package pt.ua.deti.tqs.p11.domain.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;

/** BR22: availability, utilization and the SLA check from the time spent in each state. */
class AvailabilityTallyTest {

  private static final ServiceLevel TARGET_90 = new ServiceLevel(new BigDecimal("90.0"));

  private static AvailabilityTally tally(VehicleState state, long minutes) {
    return AvailabilityTally.EMPTY.plus(state, Duration.ofMinutes(minutes));
  }

  @Test
  void availabilityAndUtilization_countAvailableReservedInUseOverThemPlusMaintenance() {
    AvailabilityTally tally =
        tally(VehicleState.AVAILABLE, 300)
            .plus(VehicleState.RESERVED, Duration.ofMinutes(300))
            .plus(VehicleState.IN_USE, Duration.ofMinutes(360))
            .plus(VehicleState.MAINTENANCE, Duration.ofMinutes(240));

    assertThat(tally.availabilityPercent()).contains(new BigDecimal("80.0"));
    assertThat(tally.utilizationPercent()).contains(new BigDecimal("30.0"));
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource({"DEACTIVATED", "IN_TRANSIT", "RETIRED"})
  void statesOutOfService_areLeftOutOfBoth(VehicleState state) {
    AvailabilityTally tally = tally(VehicleState.AVAILABLE, 60).plus(state, Duration.ofHours(10));

    assertThat(tally.availabilityPercent()).contains(new BigDecimal("100.0"));
    assertThat(tally.utilizationPercent()).contains(new BigDecimal("0.0"));
  }

  @Test
  void noCountedTime_hasNoAvailabilityAndIsNotBelowTheSla() {
    AvailabilityTally tally = tally(VehicleState.DEACTIVATED, 60);

    assertThat(tally.availabilityPercent()).isEmpty();
    assertThat(tally.utilizationPercent()).isEmpty();
    assertThat(tally.isBelow(TARGET_90)).isFalse();
  }

  /** BR22 boundary: 90.0 % complies, 89.9 % is a breach. */
  @ParameterizedTest(name = "{0} of 1000 minutes available -> below: {2}")
  @CsvSource({"900, 90.0, false", "899, 89.9, true", "1000, 100.0, false", "0, 0.0, true"})
  void isBelow_comparesWithTheTarget(long availableMinutes, String shown, boolean below) {
    AvailabilityTally tally =
        tally(VehicleState.AVAILABLE, availableMinutes)
            .plus(VehicleState.MAINTENANCE, Duration.ofMinutes(1000 - availableMinutes));

    assertThat(tally.availabilityPercent()).contains(new BigDecimal(shown));
    assertThat(tally.isBelow(TARGET_90)).isEqualTo(below);
  }

  /** The SLA check uses the exact value; only what is shown is rounded. */
  @Test
  void isBelow_justUnderTheTarget_isBelowEvenIfShownRoundedToIt() {
    // 17999 of 20000 minutes = 89.995 %, shown as 90.0
    AvailabilityTally tally =
        tally(VehicleState.AVAILABLE, 17999)
            .plus(VehicleState.MAINTENANCE, Duration.ofMinutes(2001));

    assertThat(tally.availabilityPercent()).contains(new BigDecimal("90.0"));
    assertThat(tally.isBelow(TARGET_90)).isTrue();
  }

  @Test
  void percent_isRoundedHalfUpToOneDecimal() {
    // 5 of 11 hours = 45.4545... %
    AvailabilityTally tally =
        tally(VehicleState.AVAILABLE, 300).plus(VehicleState.MAINTENANCE, Duration.ofMinutes(360));

    assertThat(tally.availabilityPercent()).contains(new BigDecimal("45.5"));
  }

  @Test
  void plus_addsTwoTallies() {
    AvailabilityTally sum =
        tally(VehicleState.AVAILABLE, 60).plus(tally(VehicleState.MAINTENANCE, 60));

    assertThat(sum.availabilityPercent()).contains(new BigDecimal("50.0"));
  }
}
