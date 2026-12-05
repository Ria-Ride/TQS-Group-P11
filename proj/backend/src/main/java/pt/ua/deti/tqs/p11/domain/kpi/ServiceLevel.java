package pt.ua.deti.tqs.p11.domain.kpi;

import java.math.BigDecimal;

/**
 * The service level the client contracted (US15): the availability target a hub must reach not to
 * be below the SLA (BR22). A percentage from 0.0 to 100.0 with at most one decimal; seeded at 90.0
 * and changed by the client manager.
 */
public record ServiceLevel(BigDecimal availabilityTarget) {

  private static final BigDecimal MAX = BigDecimal.valueOf(100);

  public ServiceLevel {
    if (availabilityTarget == null) {
      throw new InvalidServiceLevelException("The availability target is missing");
    }
    if (availabilityTarget.signum() < 0 || availabilityTarget.compareTo(MAX) > 0) {
      throw new InvalidServiceLevelException(
          "The availability target must be from 0.0 to 100.0: " + availabilityTarget);
    }
    if (availabilityTarget.stripTrailingZeros().scale() > 1) {
      throw new InvalidServiceLevelException(
          "The availability target has at most one decimal: " + availabilityTarget);
    }
  }
}
