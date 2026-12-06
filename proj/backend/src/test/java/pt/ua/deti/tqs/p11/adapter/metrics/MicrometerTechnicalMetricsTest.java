package pt.ua.deti.tqs.p11.adapter.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.application.kpi.TechnicalMetrics;

/** US15: the technical metrics measured with Micrometer and read back for the client manager. */
class MicrometerTechnicalMetricsTest {

  private static final Instant STARTED = Instant.parse("2026-11-14T08:00:00Z");

  private final MicrometerTechnicalMetrics metrics =
      new MicrometerTechnicalMetrics(
          new SimpleMeterRegistry(), Clock.fixed(STARTED, ZoneOffset.UTC));

  @Test
  void read_nothingMeasuredYet_hasNoValues() {
    TechnicalMetrics read = metrics.read();

    assertThat(read.since()).isEqualTo(STARTED);
    assertThat(read.apiLatencyP95()).isEmpty();
    assertThat(read.errorRatePercent()).isEmpty();
    assertThat(read.telemetryLagP95()).isEmpty();
  }

  /** p95 is approximate (Micrometer keeps a histogram), so it is checked within a few percent. */
  @Test
  void read_apiLatencyP95_isTheTimeUnderWhich95PercentOfTheRequestsAnswered() {
    for (int ms = 1; ms <= 100; ms++) {
      metrics.recordApiRequest(Duration.ofMillis(ms), 200);
    }

    assertThat(metrics.read().apiLatencyP95())
        .hasValueSatisfying(p95 -> assertThat(p95.toMillis()).isBetween(90L, 100L));
  }

  @Test
  void read_errorRate_isTheShareOfServerErrors() {
    for (int i = 0; i < 197; i++) {
      metrics.recordApiRequest(Duration.ofMillis(10), 200);
    }
    metrics.recordApiRequest(Duration.ofMillis(10), 404);
    metrics.recordApiRequest(Duration.ofMillis(10), 500);
    metrics.recordApiRequest(Duration.ofMillis(10), 503);

    // 2 server errors in 200 requests; a 404 is the client's error, not the platform's
    assertThat(metrics.read().errorRatePercent()).contains(new BigDecimal("1.00"));
  }

  @Test
  void read_telemetryLagP95_comesFromTheRecordedLags() {
    for (int i = 0; i < 20; i++) {
      metrics.recordTelemetryLag(Duration.ofSeconds(2));
    }

    assertThat(metrics.read().telemetryLagP95())
        .hasValueSatisfying(p95 -> assertThat(p95.toMillis()).isBetween(1900L, 2100L));
  }

  /** A reading stamped in the future (clocks out of step) is not a negative lag. */
  @Test
  void recordTelemetryLag_negative_countsAsZero() {
    metrics.recordTelemetryLag(Duration.ofSeconds(-3));

    assertThat(metrics.read().telemetryLagP95()).contains(Duration.ZERO);
  }
}
