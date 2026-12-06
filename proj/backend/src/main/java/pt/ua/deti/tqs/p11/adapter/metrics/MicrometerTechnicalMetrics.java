package pt.ua.deti.tqs.p11.adapter.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import pt.ua.deti.tqs.p11.application.kpi.TechnicalMetrics;
import pt.ua.deti.tqs.p11.application.kpi.TechnicalMetricsPort;

/**
 * TechnicalMetricsPort backed by Micrometer (US15). It owns three meters, also visible at
 * /actuator/metrics: the API latency (a timer with its 95th percentile), the API server errors (a
 * counter of 5xx answers) and the telemetry lag (a timer with its 95th percentile).
 *
 * <p>The error rate is over every request since start-up. The percentiles are over a sliding window
 * of the last {@link #PERCENTILE_WINDOW} (Micrometer's decaying histogram), so they show how the
 * platform behaves now, not an average diluted by hours of quiet. A percentile is empty until the
 * first value is recorded.
 */
public class MicrometerTechnicalMetrics implements TechnicalMetricsPort {

  static final String API_LATENCY = "p11.api.latency";
  static final String API_SERVER_ERRORS = "p11.api.server.errors";
  static final String TELEMETRY_LAG = "p11.telemetry.lag";

  /** How far back the percentiles look. */
  static final Duration PERCENTILE_WINDOW = Duration.ofMinutes(5);

  private static final double P95 = 0.95;
  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  private final Timer apiLatency;
  private final Counter apiServerErrors;
  private final Timer telemetryLag;
  private final Instant since;

  public MicrometerTechnicalMetrics(MeterRegistry registry, Clock clock) {
    this.apiLatency =
        percentileTimer(API_LATENCY, "Time to answer an API request (US15)").register(registry);
    this.apiServerErrors =
        Counter.builder(API_SERVER_ERRORS)
            .description("API requests answered with a server error, 5xx (US15)")
            .register(registry);
    this.telemetryLag =
        percentileTimer(TELEMETRY_LAG, "Time from a telemetry reading to its processing (US15)")
            .register(registry);
    this.since = clock.instant();
  }

  private static Timer.Builder percentileTimer(String name, String description) {
    return Timer.builder(name)
        .description(description)
        .publishPercentiles(P95)
        .distributionStatisticExpiry(PERCENTILE_WINDOW);
  }

  /** One API request: how long it took and the status it was answered with. */
  public void recordApiRequest(Duration took, int status) {
    apiLatency.record(took);
    if (status >= 500) {
      apiServerErrors.increment();
    }
  }

  /** The lag of one reading; a negative lag (clocks out of step) counts as zero. */
  public void recordTelemetryLag(Duration lag) {
    telemetryLag.record(lag.isNegative() ? Duration.ZERO : lag);
  }

  @Override
  public TechnicalMetrics read() {
    return new TechnicalMetrics(since, p95(apiLatency), errorRate(), p95(telemetryLag));
  }

  private Optional<BigDecimal> errorRate() {
    long requests = apiLatency.count();
    if (requests == 0) {
      return Optional.empty();
    }
    return Optional.of(
        BigDecimal.valueOf(apiServerErrors.count())
            .multiply(HUNDRED)
            .divide(BigDecimal.valueOf(requests), 2, RoundingMode.HALF_UP));
  }

  private static Optional<Duration> p95(Timer timer) {
    if (timer.count() == 0) {
      return Optional.empty();
    }
    return Arrays.stream(timer.takeSnapshot().percentileValues())
        .filter(value -> value.percentile() == P95)
        .findFirst()
        .map(value -> Duration.ofNanos((long) value.value(TimeUnit.NANOSECONDS)));
  }
}
