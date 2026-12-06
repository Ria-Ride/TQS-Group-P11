package pt.ua.deti.tqs.p11.application.kpi;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * The technical metrics as measured since the backend started (US15). A metric is empty while
 * nothing has been measured yet (no request, no reading).
 *
 * @param since when the measuring started
 */
public record TechnicalMetrics(
    Instant since,
    Optional<Duration> apiLatencyP95,
    Optional<BigDecimal> errorRatePercent,
    Optional<Duration> telemetryLagP95) {

  public TechnicalMetrics {
    Objects.requireNonNull(since, "since");
    Objects.requireNonNull(apiLatencyP95, "apiLatencyP95");
    Objects.requireNonNull(errorRatePercent, "errorRatePercent");
    Objects.requireNonNull(telemetryLagP95, "telemetryLagP95");
  }
}
