package pt.ua.deti.tqs.p11.domain.kpi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;

/**
 * BR22: how long vehicles spent in the states the KPIs count. Availability is the time in service
 * (Available, Reserved, InUse) over that time plus the time in Maintenance; utilization is the time
 * InUse over the same. Deactivated, InTransit and Retired time counts for neither. Immutable: plus
 * returns a new tally.
 *
 * @param inService time in Available, Reserved or InUse (InUse included)
 * @param inUse time in InUse
 * @param inMaintenance time in Maintenance
 */
public record AvailabilityTally(Duration inService, Duration inUse, Duration inMaintenance) {

  public static final AvailabilityTally EMPTY =
      new AvailabilityTally(Duration.ZERO, Duration.ZERO, Duration.ZERO);

  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  public AvailabilityTally {
    Objects.requireNonNull(inService, "inService");
    Objects.requireNonNull(inUse, "inUse");
    Objects.requireNonNull(inMaintenance, "inMaintenance");
  }

  /** This tally plus time spent in one state; states the KPIs leave out change nothing. */
  public AvailabilityTally plus(VehicleState state, Duration time) {
    return switch (state) {
      case AVAILABLE, RESERVED -> new AvailabilityTally(inService.plus(time), inUse, inMaintenance);
      case IN_USE -> new AvailabilityTally(inService.plus(time), inUse.plus(time), inMaintenance);
      case MAINTENANCE -> new AvailabilityTally(inService, inUse, inMaintenance.plus(time));
      case DEACTIVATED, IN_TRANSIT, RETIRED -> this;
    };
  }

  public AvailabilityTally plus(AvailabilityTally other) {
    return new AvailabilityTally(
        inService.plus(other.inService),
        inUse.plus(other.inUse),
        inMaintenance.plus(other.inMaintenance));
  }

  /** Availability, rounded half up to one decimal; empty when no time counts. */
  public Optional<BigDecimal> availabilityPercent() {
    return percentOf(inService);
  }

  /** Utilization, rounded half up to one decimal; empty when no time counts. */
  public Optional<BigDecimal> utilizationPercent() {
    return percentOf(inUse);
  }

  /**
   * BR22: whether availability is under the target. Compared exactly, not rounded, so 89.95 % is
   * below a 90.0 % target even though it is shown as 90.0. No counted time is not below.
   */
  public boolean isBelow(ServiceLevel serviceLevel) {
    long counted = counted().toMillis();
    if (counted == 0) {
      return false;
    }
    // inService / counted < target / 100  <=>  inService * 100 < target * counted
    BigDecimal left = BigDecimal.valueOf(inService.toMillis()).multiply(HUNDRED);
    BigDecimal right = serviceLevel.availabilityTarget().multiply(BigDecimal.valueOf(counted));
    return left.compareTo(right) < 0;
  }

  private Duration counted() {
    return inService.plus(inMaintenance);
  }

  private Optional<BigDecimal> percentOf(Duration part) {
    long counted = counted().toMillis();
    if (counted == 0) {
      return Optional.empty();
    }
    return Optional.of(
        BigDecimal.valueOf(part.toMillis())
            .multiply(HUNDRED)
            .divide(BigDecimal.valueOf(counted), 1, RoundingMode.HALF_UP));
  }
}
