package pt.ua.deti.tqs.p11.adapter.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** US15: every API request is timed and its status counted; the actuator is left out. */
class ApiMetricsFilterTest {

  private final MicrometerTechnicalMetrics metrics =
      new MicrometerTechnicalMetrics(new SimpleMeterRegistry(), Clock.systemUTC());

  /** A clock that gives the next instant each time it is read. */
  private static Clock ticking(Instant... instants) {
    Deque<Instant> next = new ArrayDeque<>(List.of(instants));
    return new Clock() {
      @Override
      public ZoneId getZone() {
        return ZoneOffset.UTC;
      }

      @Override
      public Clock withZone(ZoneId zone) {
        return this;
      }

      @Override
      public Instant instant() {
        return next.removeFirst();
      }
    };
  }

  @Test
  void doFilter_recordsHowLongTheRequestTookAndItsStatus() throws Exception {
    Instant start = Instant.parse("2026-11-14T09:00:00Z");
    ApiMetricsFilter filter = new ApiMetricsFilter(metrics, ticking(start, start.plusMillis(120)));
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/hubs");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, (req, res) -> ((HttpServletResponse) res).setStatus(503));

    assertThat(metrics.read().apiLatencyP95())
        .hasValueSatisfying(
            p95 -> assertThat(p95).isBetween(Duration.ofMillis(115), Duration.ofMillis(125)));
    assertThat(metrics.read().errorRatePercent()).contains(new BigDecimal("100.00"));
  }

  /** An exception that escapes the application is answered with 500 by the server. */
  @Test
  void doFilter_requestThatThrows_countsAsAServerError() {
    Instant start = Instant.parse("2026-11-14T09:00:00Z");
    ApiMetricsFilter filter = new ApiMetricsFilter(metrics, ticking(start, start.plusMillis(5)));

    assertThatThrownBy(() ->
            filter.doFilter(
                new MockHttpServletRequest("GET", "/hubs"),
                new MockHttpServletResponse(),
                (req, res) -> {
                  throw new IllegalStateException("boom");
                }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(metrics.read().errorRatePercent()).contains(new BigDecimal("100.00"));
  }

  @Test
  void doFilter_actuatorRequest_isNotRecorded() throws Exception {
    ApiMetricsFilter filter = new ApiMetricsFilter(metrics, Clock.systemUTC());

    filter.doFilter(
        new MockHttpServletRequest("GET", "/actuator/health"),
        new MockHttpServletResponse(),
        (req, res) -> {});

    assertThat(metrics.read().apiLatencyP95()).isEmpty();
  }
}
