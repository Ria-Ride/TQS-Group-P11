package pt.ua.deti.tqs.p11.application.kpi;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;

/**
 * The service level objectives of the platform (US15): what the technical metrics are compared
 * with. Set in configuration (app.slo.*), not by the client.
 *
 * @param apiLatencyP95 the 95th percentile of API response time must be at most this
 * @param errorRatePercent the share of API responses that are server errors (5xx), at most this
 * @param telemetryLagP95 the 95th percentile of the delay from a reading to its processing
 */
public record Slo(Duration apiLatencyP95, BigDecimal errorRatePercent, Duration telemetryLagP95) {

  public Slo {
    Objects.requireNonNull(apiLatencyP95, "apiLatencyP95");
    Objects.requireNonNull(errorRatePercent, "errorRatePercent");
    Objects.requireNonNull(telemetryLagP95, "telemetryLagP95");
  }
}
